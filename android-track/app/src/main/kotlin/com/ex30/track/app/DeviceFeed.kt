package com.ex30.track.app

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.*
import android.location.*
import android.os.*
import com.ex30.track.hud.*
import com.ex30.track.model.*
import com.ex30.track.timing.*

import java.util.Locale
import kotlin.math.sqrt

enum class Source { SIM, GPS, GPS_IMU }

fun hasImu(context: Context): Boolean {
    val sensors = context.getSystemService(SensorManager::class.java) ?: return false
    return sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null &&
        sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
}

/** All callbacks run on the main looper. Recordings stay in app-private storage. */
class DeviceFeed(private val context: Context, private val settings: SimSettings, private val sprint: Boolean, private val emit: (HudUi) -> Unit) :
    LocationListener, SensorEventListener {
    private val location = context.getSystemService(LocationManager::class.java)
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val session = if (sprint) null else DeviceSession(settings.miniSectors,
        settings.reference.toChoice(), Circuits.layout(settings.circuit))
    private var journal: Journal? = null
    private var performance: Performance? = null
    private val results = linkedMapOf<String,RunResult>()
    private var armedAt = 0L
    private var origin = 0L
    private var speed: Double? = null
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
            armedAt = SystemClock.elapsedRealtimeNanos()
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, this, handler.looper)
            runCatching { manager.registerGnssStatusCallback(status, handler) }
            journal = Journal(context, if (sprint) "sprint" else settings.circuit, settings.source)
            if (sprint) performance = Performance()
            active = true
            update()
            true
        } catch (_: SecurityException) { false }
          catch (_: IllegalArgumentException) { false }
    }

    fun close() {
        active = false
        journal?.close()
        journal = null
        performance = null
        handler.removeCallbacksAndMessages(null)
        runCatching { location?.removeUpdates(this) }
        runCatching { location?.unregisterGnssStatusCallback(status) }
        sensors?.unregisterListener(this)
    }

    override fun onLocationChanged(l: Location) {
        val time = l.elapsedRealtimeNanos
        val now = SystemClock.elapsedRealtimeNanos()
        if (!active || !enabled || time < armedAt || time <= fixTime || now - time !in 0L..DeviceSession.GAP_NS) return
        rate.add(time)
        fixTime = time
        accuracy = if (l.hasAccuracy()) l.accuracy else Float.NaN
        speed = if (l.hasSpeed() && l.speed.isFinite() && l.speed >= 0) l.speed.toDouble() else null
        val logger = journal ?: return
        if (accuracy !in 0f..15f || logger.failed && sprint) {
            performance?.interrupt()
            return
        }
        if (origin == 0L) origin = time
        val altitude = if (l.hasAltitude() && l.altitude.isFinite() &&
            (!l.hasVerticalAccuracy() || l.verticalAccuracyMeters in 0f..10f)) l.altitude else null
        val sample = GpsSample(time, null, l.latitude, l.longitude, altitude, speed,
            headingDeg = if (l.hasBearing()) l.bearing.toDouble() else null,
            fix = if (l.hasAltitude()) FixQuality.FIX_3D else FixQuality.FIX_2D,
            source = DataSource.PHONE_GPS)
        session?.accept(sample, accuracy, now)
        val completed = performance?.add(time,speed,altitude).orEmpty()
        completed.forEach { results[it.name] = it }
        val snap = session?.engine?.snapshot(time)
        fun current(t: Long, value: String) = if (t > 0 && now-t <= DeviceSession.GAP_NS) value else "—"
        logger.write(Frame((time-origin)/1000000, l.latitude, l.longitude, speed, altitude, accuracy,
            current(statusTime,satellites), current(accelerationTime,acceleration), current(rotationTime,rotation),
            snap?.lapNumber ?: 0, snap?.currentLapNanos, snap?.deltaNanos, performance?.grade,
            snap?.lastLapNanos, snap?.lastLapValid == true), completed)
    }

    override fun onProviderDisabled(provider: String) {
        enabled = false; statusTime = 0L; fixTime = 0L; performance?.interrupt()
    }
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
        val usable = enabled && fresh(fixTime) && accuracy in 0f..15f
        val sat = if (fresh(statusTime)) satellites else "—"
        val error = if (fresh(fixTime) && accuracy.isFinite()) number(accuracy.toDouble()) else "—"
        val stats = if (!enabled) context.getString(R.string.gps_disabled) else context.getString(R.string.gps_stats, number(rate.hz(now)), number(rate.peakHz), sat, error) +
            if (imu) " · IMU ${if (fresh(accelerationTime)) acceleration else "—"} m/s²  ${if (fresh(rotationTime)) rotation else "—"} rad/s" else ""
        val hz = rate.hz(now)
        val quality = if (!enabled || fixTime == 0L || !fresh(fixTime)) Signal.LOST else signal((now-fixTime)/1000000,accuracy,hz,speed)
        val interval = if (hz != null && hz > 0 && speed != null && usable) " · "+number(speed!!/hz)+" m" else ""
        val log = journal
        val rec = if (log == null || log.failed) "KAYIT HATASI" else "REC "+sizeText(log.bytes)
        val label = when (quality) {
            Signal.LOST -> "Sinyal yok"
            Signal.WARMING -> "Hazırlanıyor"
            Signal.INACCURATE -> "Düşük doğruluk"
            Signal.SPARSE -> "Seyrek"
            Signal.READY -> "Hazır"
        }
        val course = if (sprint) "" else when(settings.circuit) {
            "istanbul" -> "İstanbul Park   ·   "
            "korfez" -> "Körfez / sanal çizgi   ·   "
            else -> ""
        }
        val details = "$course$rec   ·   $stats   ·   $label$interval"
        if (sprint) {
            val message = when {
                log?.failed != false -> "Depolama hatası · Ölçüm durdu"
                !usable -> context.getString(R.string.gps_wait)
                speed == null -> "GPS hız verisi bekleniyor"
                else -> "PERFORMANS"
            }
            emit(HudUi(null,null,null,details,message,HudFormat.speedKmh(speed.takeIf { usable }),
                true,results.values.toList(),performance?.grade.takeIf { usable }))
            handler.postDelayed(::update,100L)
            return
        }
        val session = checkNotNull(session)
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
            val hud = presenter.present(snap, now, DataSource.PHONE_GPS, log?.failed == false).copy(
                gpsQuality = when (quality) {
                    Signal.LOST -> GpsQuality.LOST
                    Signal.READY -> GpsQuality.GOOD
                    Signal.WARMING -> GpsQuality.FAIR
                    else -> GpsQuality.POOR
                })
            emit(HudUi(if (usable) hud else hud.copy(speedKmh = "—"),
                snap.positionLocal?.takeIf { usable }?.let { map?.normalize(it) }, map, details))
        }
        handler.postDelayed(::update, 100L)
    }
}
