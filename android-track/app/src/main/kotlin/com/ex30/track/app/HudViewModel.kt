package com.ex30.track.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.ex30.track.hud.DeltaBarModel
import com.ex30.track.hud.DeltaScale
import com.ex30.track.hud.HudPresenter
import com.ex30.track.hud.HudState
import com.ex30.track.hud.TrackMapModel
import com.ex30.track.model.DataSource
import com.ex30.track.sim.SimCircuit
import com.ex30.track.sim.SimulatedGpsSource
import com.ex30.track.timing.RecordBook
import com.ex30.track.timing.ReferenceChoice
import com.ex30.track.timing.SessionEngine
import com.ex30.track.timing.TimingConfig
import com.ex30.track.timing.TrackGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RefOption { PB, SB, LAST, OPT, SOPT;
    fun toChoice(): ReferenceChoice = when (this) {
        PB -> ReferenceChoice.AllTimeBest
        SB -> ReferenceChoice.SessionBest
        LAST -> ReferenceChoice.LastLap
        OPT -> ReferenceChoice.Optimal
        SOPT -> ReferenceChoice.SessionOptimal
    }
}

data class SimSettings(
    val source: Source = Source.GPS,
    val circuit: String = "learn",
    val reference: RefOption = RefOption.SB,
    val scale: DeltaScale? = null, // null = otomatik
    val miniSectors: Int = 20,
    val speed: Int = 1,
    val gpsDropout: Boolean = false,
)

data class HudUi(
    val state: HudState?,
    val car: Pair<Float, Float>?,
    val map: TrackMapModel?,
    val details: String? = null,
    val message: String = "",
    val speed: String = "—",
    val sprint: Boolean = false,
    val results: List<com.ex30.track.timing.RunResult> = emptyList(),
    val grade: Double? = null,
)

/**
 * Cihaz GPS oturumunu veya 25 Hz simülasyonu çalıştırır
 * ve HUD durumunu yayınlar. Uygulama genelinde tektir: telefon/park ekranı (MainActivity) ve orta ekranın
 * sürüş yüzeyi (car paketi) aynı oturumu gösterir. Motor tek iş parçacığında çalışır (limitedParallelism(1)).
 * Rekorlar uygulama açık kaldığı sürece bellekte tutulur (kalıcı kayıt: Faz 4).
 */
@OptIn(ExperimentalCoroutinesApi::class)
object TrackSessionController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val records = RecordBook()
    private var job: Job? = null

    private val map: TrackMapModel by lazy { TrackMapModel.from(TrackGeometry(SimCircuit.layout)) }

    var settings by mutableStateOf(SimSettings())

    private val _hud = MutableStateFlow<HudUi?>(null)
    /** null = pist modu kapalı. */
    val hud: StateFlow<HudUi?> = _hud

    private var restored = false
    fun restoreSource(context: Context) {
        if (restored) return
        val saved = context.getSharedPreferences("track", Context.MODE_PRIVATE).getString("source", null)
        val choice = Source.entries.firstOrNull { it.name == saved } ?: Source.GPS
        val circuit = context.getSharedPreferences("track",0).getString("circuit",null)
        settings = settings.copy(circuit = circuit?.takeIf { it in listOf("istanbul","korfez") } ?: "learn", source = if (choice == Source.GPS_IMU && !hasImu(context)) Source.GPS else choice)
        restored = true
    }

    fun selectSource(context: Context, source: Source) {
        settings = settings.copy(source = source)
        context.getSharedPreferences("track", Context.MODE_PRIVATE).edit().putString("source", source.name).apply()
    }

    fun startSelected(context: Context, sprint: Boolean = false): Int? {
        if (sprint && settings.source == Source.SIM) return R.string.gps_permission
        if (settings.source == Source.SIM) { start(); return null }
        if (context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) return R.string.gps_permission
        val manager = context.getSystemService(android.location.LocationManager::class.java)
        val gps = android.location.LocationManager.GPS_PROVIDER
        if (manager == null || gps !in manager.allProviders) return R.string.gps_missing
        if (!manager.isProviderEnabled(gps)) return R.string.gps_disabled
        return if (startGps(context,sprint)) null else R.string.gps_off
    }

    private var device: DeviceFeed? = null
    val running: Boolean get() = device != null || job?.isActive == true
    private var screens = 0
    fun show() { screens++ }
    fun hide(changingConfiguration: Boolean = false) {
        screens--
        if (screens == 0 && device != null) {
            if (!changingConfiguration) stop()
            else android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (screens == 0 && device != null) stop()
            }, 1500L)
        }
    }

    private fun startGps(context: Context, sprint: Boolean): Boolean {
        stop()
        val feed = DeviceFeed(context.applicationContext, settings, sprint) { _hud.value = it }
        device = feed
        if (feed.start()) return true
        stop()
        return false
    }

    fun start() {
        stop()
        val s = settings
        job = scope.launch {
            val layout = SimCircuit.layout
            val dt = 1_000_000_000L / 25
            // 4. turun ortasında 2.5 sn GPS kaybı (out lap ~15 sn + 3 tur × ~44 sn + 20 sn)
            val dropouts = if (s.gpsDropout) listOf(167_000_000_000L..169_500_000_000L) else emptyList()
            val source = SimulatedGpsSource(layout, seed = System.nanoTime(), dropouts = dropouts)
            val engine = SessionEngine(layout, CAR_PROFILE_SIM, records, TimingConfig(miniSectorCount = s.miniSectors), s.reference.toChoice())
            val presenter = HudPresenter(DeltaBarModel(s.scale))
            val period = dt / s.speed
            var simNow = 0L
            var tick = 0L
            var next = System.nanoTime()
            while (isActive) {
                source.next()?.let { engine.onSample(it) }
                engine.onTick(simNow)
                if (tick % s.speed == 0L) {
                    val snap = engine.snapshot(simNow)
                    val frame = HudUi(
                        presenter.present(snap, simNow, DataSource.SIMULATION, recording = false),
                        snap.positionLocal?.let(map::normalize), map,
                    )
                    synchronized(TrackSessionController) { if (isActive) _hud.value = frame }
                }
                simNow += dt
                tick++
                next += period
                val waitMs = (next - System.nanoTime()) / 1_000_000
                if (waitMs > 0) delay(waitMs)
            }
        }
    }

    @Synchronized fun stop() {
        device?.close()
        device = null
        job?.cancel()
        job = null
        _hud.value = null
    }

    const val CAR_PROFILE_SIM = "sim-ex30"
}

/** Ekran tarafı: oturum ekran dönse de sürer; Geri ile kapatılır. */
class HudViewModel : ViewModel() {
    var settings: SimSettings
        get() = TrackSessionController.settings
        set(v) { TrackSessionController.settings = v }
    val hud: StateFlow<HudUi?> = TrackSessionController.hud
    fun start() = TrackSessionController.start()
    fun stop() = TrackSessionController.stop()
}
