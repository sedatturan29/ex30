package com.ex30.track.app

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.*
import android.location.*
import android.os.*
import com.ex30.track.hud.*
import com.ex30.track.model.*
import com.ex30.track.timing.DeviceSession
import com.ex30.track.timing.FixRate
import java.util.Locale
import kotlin.math.sqrt

enum class Source { SIM, GPS, GPS_IMU }

fun hasImu(context: Context): Boolean {
    val sensors = context.getSystemService(SensorManager::class.java) ?: return false
    return sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null &&
        sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
}

/** All callbacks run on the main looper. No storage, network or background service. */
class DeviceFeed(private val context: Context, settings: SimSettings, private val emit: (HudUi) -> Unit) :
    LocationListener, SensorEventListener {
    private val location = context.getSystemService(LocationManager::class.java)
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val session = DeviceSession(settings.miniSectors, settings.reference.toChoice())
    private val presenter = HudPresenter(DeltaBarModel(settings.scale))
    private val imu = settings.source == Source.GPS_IMU
    private var map: TrackMapModel? = null
    private val rate = FixRate()
    private var satellites = "—"
    private var statusTime = 0L
    private var accuracy = 0f
    private var fixTime = 0L
    private var acceleration = "—"
    private var rotation = "—"
    private var accelerationTime = 0L
    private var rotationTime = 0L
    private var active = false
    private var enabled = true
    private val status = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(s: GnssStatus) {
            statusTime = SystemClock.elapsedRealtimeNanos()
            satellites = "${(0 until s.satelliteCount).count { s.usedInFix(it) }}/${s.satelliteCount}"
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val manager = location ?: return false
        return try {
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) return false
            if (imu) {
                val sm = sensors ?: return false
                for (type in listOf(Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_GYROSCOPE)) {
                    val sensor = sm.getDefaultSensor(type) ?: return false
                    if (!sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME, handler)) return false
                }
            }
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, this, handler.looper)
            runCatching { manager.registerGnssStatusCallback(status, handler) }
            active = true
            update()
            true
        } catch (_: SecurityException) { false }
          catch (_: IllegalArgumentException) { false }
    }

    fun close() {
        active = false
        handler.removeCallbacksAndMessages(null)
        runCatching { location?.removeUpdates(this) }
        runCatching { location?.unregisterGnssStatusCallback(status) }
        sensors?.unregisterListener(this)
    }

    override fun onLocationChanged(l: Location) {
        val time = l.elapsedRealtimeNanos
        val now = SystemClock.elapsedRealtimeNanos()
        if (!active || !enabled || time <= fixTime || now - time !in 0L..DeviceSession.GAP_NS) return
        rate.add(time)
        fixTime = time
        accuracy = if (l.hasAccuracy()) l.accuracy else Float.NaN
        session.accept(GpsSample(time, null, l.latitude, l.longitude,
            speedMps = if (l.hasSpeed()) l.speed.toDouble() else null,
            headingDeg = if (l.hasBearing()) l.bearing.toDouble() else null,
            fix = if (l.hasAltitude()) FixQuality.FIX_3D else FixQuality.FIX_2D,
            source = DataSource.PHONE_GPS), accuracy, now)
    }

    override fun onProviderDisabled(provider: String) { enabled = false; statusTime = 0L }
    override fun onProviderEnabled(provider: String) { enabled = true }
    @Deprecated("Android legacy callback")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        val value = "%.2f".format(Locale.ROOT, sqrt(x*x + y*y + z*z))
        if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION) {
            acceleration = value
            accelerationTime = event.timestamp
        } else {
            rotation = value
            rotationTime = event.timestamp
        }
    }

    private fun update() {
        if (!active) return
        val now = SystemClock.elapsedRealtimeNanos()
        fun fresh(t: Long) = t > 0 && now - t <= DeviceSession.GAP_NS
        fun number(v: Double?) = v?.let { "%.1f".format(Locale.ROOT, it) } ?: "—"
        val usable = enabled && fresh(session.last?.timeNanos ?: 0L)
        val sat = if (fresh(statusTime)) satellites else "—"
        val error = if (fresh(fixTime) && accuracy.isFinite()) number(accuracy.toDouble()) else "—"
        val details = if (!enabled) context.getString(R.string.gps_disabled) else context.getString(R.string.gps_stats, number(rate.hz(now)), number(rate.peakHz), sat, error) +
            if (imu) " · IMU ${if (fresh(accelerationTime)) acceleration else "—"} m/s²  ${if (fresh(rotationTime)) rotation else "—"} rad/s" else ""
        val engine = session.engine
        if (engine == null) {
            val message = when {
                !enabled -> R.string.gps_settings
                !usable -> R.string.gps_wait
                session.learning -> R.string.gps_learn
                else -> R.string.gps_ready
            }
            emit(HudUi(null, null, null, details, context.getString(message),
                HudFormat.speedKmh(session.last?.speedMps.takeIf { usable })))
        } else {
            if (map == null) map = TrackMapModel.from(engine.geometry)
            engine.onTick(now)
            val snap = engine.snapshot(now)
            val hud = presenter.present(snap, now, DataSource.PHONE_GPS, false)
            emit(HudUi(if (usable) hud else hud.copy(speedKmh = "—"),
                snap.positionLocal?.takeIf { usable }?.let { map?.normalize(it) }, map, details))
        }
        handler.postDelayed(::update, 100L)
    }
}
