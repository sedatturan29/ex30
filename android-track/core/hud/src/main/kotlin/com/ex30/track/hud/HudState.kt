package com.ex30.track.hud

import com.ex30.track.model.DataSource
import com.ex30.track.model.GpsQuality
import com.ex30.track.model.LapKind
import com.ex30.track.model.PerfColor
import com.ex30.track.timing.DeltaTrend
import com.ex30.track.timing.TimingSnapshot

data class SectorView(val label: String, val time: String, val diff: String, val color: PerfColor, val symbol: String)

/** UI'nin doğrudan çizdiği, biçimlenmiş HUD durumu. */
data class HudState(
    val lapTime: String,
    val lapLabel: String,
    val lapValid: Boolean,
    val delta: String,
    val deltaTone: DeltaTone,
    val deltaFraction: Float?,
    val deltaScaleSeconds: Double,
    val trend: DeltaTrend,
    val predicted: String,
    val referenceLabel: String,
    val sectors: List<SectorView>,
    val miniSectors: List<PerfColor>,
    val personalBest: String,
    val sessionBest: String,
    val lastLap: String,
    val lastLapValid: Boolean,
    val optimal: String,
    val speedKmh: String,
    val gpsQuality: GpsQuality,
    val recording: Boolean,
    val simulated: Boolean,
    val trackPositionM: Double?,
    val sectorColorsOnMap: List<PerfColor>,
)

/** TimingSnapshot → HudState. Delta çubuğu ölçeği burada (durumlu) tutulur. */
class HudPresenter(private val bar: DeltaBarModel = DeltaBarModel()) {
    fun present(s: TimingSnapshot, nowNanos: Long, source: DataSource?, recording: Boolean): HudState {
        val sectors = s.sectors.map {
            SectorView(
                label = "S${it.index + 1}",
                time = HudFormat.lapTime(it.nanos),
                diff = HudFormat.delta(it.diffNanos),
                color = it.color,
                symbol = HudSymbols.perf(it.color),
            )
        }
        val fraction = bar.fraction(s.deltaNanos, nowNanos)
        return HudState(
            lapTime = HudFormat.lapTime(s.currentLapNanos),
            lapLabel = when {
                s.inPit -> "PIT"
                s.lapKind == LapKind.OUT -> "OUT"
                s.lapKind == LapKind.IN -> "IN"
                else -> "L${s.lapNumber}"
            },
            lapValid = s.currentLapValid || s.lapKind != LapKind.TIMED,
            delta = HudFormat.delta(s.deltaNanos),
            deltaTone = DeltaTones.of(s.deltaNanos),
            deltaFraction = fraction,
            deltaScaleSeconds = bar.scale.seconds,
            trend = s.trend,
            predicted = HudFormat.predicted(s.predictedNanos),
            referenceLabel = s.referenceLabel ?: HudFormat.DASH,
            sectors = sectors,
            miniSectors = s.miniSectors,
            personalBest = HudFormat.lapTime(s.personalBestNanos),
            sessionBest = HudFormat.lapTime(s.sessionBestNanos),
            lastLap = HudFormat.lapTime(s.lastLapNanos),
            lastLapValid = s.lastLapValid,
            optimal = HudFormat.lapTime(s.optimalNanos),
            speedKmh = HudFormat.speedKmh(s.speedMps),
            gpsQuality = s.gpsQuality,
            recording = recording,
            simulated = source == DataSource.SIMULATION,
            trackPositionM = s.trackDistanceM,
            sectorColorsOnMap = s.sectors.map { it.color },
        )
    }
}
