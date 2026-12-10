package com.ex30.track.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.Dispatchers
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
    val reference: RefOption = RefOption.SB,
    val scale: DeltaScale? = null, // null = otomatik
    val miniSectors: Int = 20,
    val speed: Int = 1,
    val gpsDropout: Boolean = false,
)

data class HudUi(val state: HudState, val car: Pair<Float, Float>?)

/**
 * SİMÜLASYON oturumunu çalıştırır: sentetik pistte 25 Hz örnek üretir, zamanlama motorundan geçirir
 * ve HUD durumunu yayınlar. Motor tek iş parçacığında çalışır (limitedParallelism(1)).
 * Rekorlar uygulama açık kaldığı sürece bellekte tutulur (kalıcı kayıt: Faz 4).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HudViewModel : ViewModel() {
    private val records = RecordBook()
    private val engineThread = Dispatchers.Default.limitedParallelism(1)
    private var job: Job? = null

    val map: TrackMapModel = TrackMapModel.from(TrackGeometry(SimCircuit.layout))

    var settings by mutableStateOf(SimSettings())

    private val _hud = MutableStateFlow<HudUi?>(null)
    val hud: StateFlow<HudUi?> = _hud

    fun start() {
        stop()
        val s = settings
        job = viewModelScope.launch(engineThread) {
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
                    _hud.value = HudUi(
                        presenter.present(snap, simNow, DataSource.SIMULATION, recording = false),
                        snap.positionLocal?.let(map::normalize),
                    )
                }
                simNow += dt
                tick++
                next += period
                val waitMs = (next - System.nanoTime()) / 1_000_000
                if (waitMs > 0) delay(waitMs)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _hud.value = null
    }

    companion object {
        const val CAR_PROFILE_SIM = "sim-ex30"
    }
}
