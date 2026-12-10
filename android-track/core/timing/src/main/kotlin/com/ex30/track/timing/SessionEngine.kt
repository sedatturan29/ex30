package com.ex30.track.timing

import com.ex30.track.model.ComparisonKey
import com.ex30.track.model.FixQuality
import com.ex30.track.model.GpsQuality
import com.ex30.track.model.GpsQualityRules
import com.ex30.track.model.GpsSample
import com.ex30.track.model.InvalidReason
import com.ex30.track.model.LapKind
import com.ex30.track.model.LapResult
import com.ex30.track.model.LapTrace
import com.ex30.track.model.PerfColor
import com.ex30.track.model.ReferenceLap
import com.ex30.track.model.TrackLayout
import com.ex30.track.model.Vec2

data class TimingConfig(
    /** Bu süreden kısa başlangıç/bitiş geçişleri tur saymaz (GPS titremesi, ters dönüş). */
    val minLapNanos: Long = 20_000_000_000L,
    /** Kullanılabilir iki örnek arası bundan uzunsa GPS kaybı sayılır; tur geçersiz olur. */
    val maxGapNanos: Long = 500_000_000L,
    /** Bundan kötü HDOP'lu örnek zamanlamada kullanılmaz. */
    val maxHdop: Double = 5.0,
    /** 0 = kapalı; 10, 20 ya da 40 mini sektör. */
    val miniSectorCount: Int = 0,
)

sealed interface TimingEvent {
    data class LapStarted(val number: Int, val referenceLabel: String?) : TimingEvent
    data class SectorCompleted(
        val lap: Int, val index: Int, val nanos: Long?, val valid: Boolean,
        val color: PerfColor, val diffToReferenceNanos: Long?,
    ) : TimingEvent
    data class MiniSectorCompleted(val lap: Int, val index: Int, val color: PerfColor) : TimingEvent
    data class LapCompleted(val lap: LapResult, val personalBest: Boolean, val sessionBest: Boolean) : TimingEvent
    data class LapInvalidated(val lap: Int, val reason: InvalidReason) : TimingEvent
    data object GpsLost : TimingEvent
    data object GpsRecovered : TimingEvent
    data object PitEntry : TimingEvent
    data object PitExit : TimingEvent
    data object SessionEnded : TimingEvent
}

data class SectorCell(val index: Int, val nanos: Long?, val diffNanos: Long?, val color: PerfColor)

/** HUD'un bir anda göstereceği her şey. null = gösterilecek güvenilir değer yok (çizgi gösterilir). */
data class TimingSnapshot(
    val lapNumber: Int,
    val lapKind: LapKind,
    val currentLapNanos: Long?,
    val currentLapValid: Boolean,
    val invalidReason: InvalidReason?,
    val lapDistanceM: Double?,
    val trackDistanceM: Double?,
    val positionLocal: Vec2?,
    val deltaNanos: Long?,
    val trend: DeltaTrend,
    val predictedNanos: Long?,
    val referenceLabel: String?,
    val referenceLapNanos: Long?,
    val sectors: List<SectorCell>,
    val miniSectors: List<PerfColor>,
    val lastLapNanos: Long?,
    val lastLapValid: Boolean,
    val sessionBestNanos: Long?,
    val personalBestNanos: Long?,
    val optimalNanos: Long?,
    val sessionOptimalNanos: Long?,
    val speedMps: Double?,
    val gpsQuality: GpsQuality,
    val inPit: Boolean,
    val completedLaps: Int,
)

/**
 * Pist seansının tur, sektör, mini sektör ve canlı delta motoru.
 * Örnekler zaman sırasıyla [onSample] ile verilir; [onTick] veri gelmese de GPS kaybını yakalar.
 * Tüm zamanlama GpsSample.timeNanos (monotonik) ile yapılır.
 */
class SessionEngine(
    val layout: TrackLayout,
    carProfileId: String,
    records: RecordBook,
    private val config: TimingConfig = TimingConfig(),
    initialReference: ReferenceChoice = ReferenceChoice.SessionBest,
) {
    val geometry = TrackGeometry(layout)
    val key = ComparisonKey(layout.trackId, layout.layoutId, layout.direction, carProfileId)
    private val matcher = TrackMatcher(geometry)
    private val sectorCount = layout.sectorCount
    private val allTime: BestSet = records.forKey(key, sectorCount)
    private val session = BestSet(sectorCount)

    private val sfA = geometry.toLocal(layout.startFinish.a)
    private val sfB = geometry.toLocal(layout.startFinish.b)
    private val sfForward: Vec2 = geometry.forwardAt(geometry.projectOnSegment((sfA + sfB) * 0.5, nearestSegment((sfA + sfB) * 0.5)).distanceM)
    private val splits: List<Pair<Vec2, Vec2>> = layout.sectorSplits.map { geometry.toLocal(it.a) to geometry.toLocal(it.b) }
    private val splitForward: List<Vec2> = splits.map { (a, b) ->
        val mid = (a + b) * 0.5
        geometry.forwardAt(geometry.projectOnSegment(mid, nearestSegment(mid)).distanceM)
    }
    private val pitPolygon: List<Vec2>? = layout.pitLane?.map(geometry::toLocal)

    // --- örnek durumu
    private var prevPos: Vec2? = null
    private var prevTime: Long = 0
    private var prevProgress: Double? = null
    private var progress: Double? = null
    private var lastMatchDistance: Double? = null
    private var lastSample: GpsSample? = null
    private var lastSampleNanos: Long? = null
    private var lastUsableNanos: Long? = null
    private var gpsLost = false
    private var inPit = false
    private var position: Vec2? = null

    // --- tur durumu
    private var lapActive = false
    private var lapNumber = 0
    private var lapKind = LapKind.OUT
    private var outLapStartNanos: Long? = null
    private var lapStart = 0L
    private var lapStartProgress = 0.0
    private var nextSplit = 0
    private var sectorStart = 0L
    private var sectorTimes = arrayOfNulls<Long>(sectorCount)
    private var sectorValid = BooleanArray(sectorCount) { true }
    private var sectorCells = MutableList(sectorCount) { SectorCell(it, null, null, PerfColor.GRAY) }
    private var currentSectorValid = true
    private var lapValid = true
    private var invalidReason: InvalidReason? = null
    private var trace = LapTrace.Builder()
    private var sectorTrace = LapTrace.Builder()
    private var lapDistance: Double? = null

    // --- mini sektörler
    private val miniCount = config.miniSectorCount
    private var miniIndex = 0
    private var miniStart = 0L
    private var miniColors = MutableList(miniCount) { PerfColor.GRAY }
    private var miniTimes = LongArray(miniCount)
    private var sessionMini: LongArray? = null

    // --- referans ve delta
    private var choice: ReferenceChoice = initialReference
    private var pendingChoice: ReferenceChoice? = null
    private var reference: ReferenceLap? = null
    private var delta: Long? = null
    private val trend = DeltaTrendTracker()

    private var lastLap: LapResult? = null
    private var lastValidLapRef: ReferenceLap? = null
    private val laps = ArrayList<LapResult>()
    val completedLaps: List<LapResult> get() = laps

    /** Referans seçimi; mevcut tur sırasında değişmez, bir sonraki turda uygulanır. */
    fun setReference(newChoice: ReferenceChoice) {
        if (lapActive) pendingChoice = newChoice else { choice = newChoice; pendingChoice = null }
    }

    fun onSample(s: GpsSample): List<TimingEvent> {
        val events = ArrayList<TimingEvent>(2)
        val now = s.timeNanos
        lastSample = s
        lastSampleNanos = now
        val usable = s.fix != FixQuality.NONE && (s.hdop ?: 0.0) <= config.maxHdop
        if (!usable) return events

        val p = geometry.toLocal(s.position)
        position = p
        val prevP = prevPos
        val gap = lastUsableNanos != null && now - lastUsableNanos!! > config.maxGapNanos
        if (gap) {
            if (lapActive) invalidate(InvalidReason.GPS_LOST, events)
        }
        if (gpsLost) { gpsLost = false; events += TimingEvent.GpsRecovered }
        lastUsableNanos = now

        // Pist eşleştirme ve kesintisiz ilerleme (tur sınırında sarmayı önler)
        val dtSec = if (prevP == null) 0.0 else (now - prevTime) / 1e9
        val m = matcher.match(p, s.headingDeg, s.speedMps, dtSec)
        prevProgress = progress
        if (m != null) {
            val lm = lastMatchDistance
            progress = if (lm == null || progress == null) m.distanceM else progress!! + geometry.signedDelta(lm, m.distanceM)
            lastMatchDistance = m.distanceM
        }

        // Pit yolu
        val nowInPit = pitPolygon?.let { pointInPolygon(p, it) } ?: false
        if (nowInPit && !inPit) {
            inPit = true
            events += TimingEvent.PitEntry
            if (lapActive) finishAsInLap(now, events)
        } else if (!nowInPit && inPit) {
            inPit = false
            events += TimingEvent.PitExit
            outLapStartNanos = now
            lapKind = LapKind.OUT
        }

        if (prevP != null) {
            // Sektör çizgileri (yalnızca aktif turda, sıradaki ya da atlanmış olanlar)
            if (lapActive) checkSplits(prevP, p, prevTime, now, events)
            // Başlangıç/bitiş
            val f = LineCrossing.fraction(prevP, p, sfA, sfB)
            if (f != null && !inPit) {
                val forward = ((p - prevP) dot sfForward) > 0
                val tc = LineCrossing.interpolateTime(prevTime, now, f)
                val pc = interpProgress(f)
                if (!forward) {
                    if (lapActive) invalidate(InvalidReason.WRONG_DIRECTION, events)
                } else if (!lapActive) {
                    recordOutLap(tc)
                    startLap(tc, pc, gap, events)
                } else if (tc - lapStart >= config.minLapNanos) {
                    completeLap(tc, pc, events)
                    startLap(tc, pc, gap, events)
                }
            }
        } else if (outLapStartNanos == null) {
            outLapStartNanos = now
        }

        // İz, mini sektör ve delta
        if (lapActive && m != null && progress != null) {
            val d = progress!! - lapStartProgress
            val e = now - lapStart
            val prevD = trace.lastDistance
            val prevE = trace.lastElapsed
            trace.add(d, e)
            sectorTrace.add(d, now - sectorStart)
            lapDistance = d
            if (prevD != null && prevE != null) advanceMini(prevD, prevE, d, e, events)
            updateDelta(now, d, e)
        } else {
            lapDistance = null
            delta = null
        }

        prevPos = p
        prevTime = now
        return events
    }

    /** Veri gelmese de çağrılır (ör. 10 Hz). GPS kaybında güvenilmez delta/tur süresi üretmez. */
    fun onTick(nowNanos: Long): List<TimingEvent> {
        val last = lastUsableNanos ?: return emptyList()
        if (!gpsLost && nowNanos - last > config.maxGapNanos) {
            gpsLost = true
            delta = null
            trend.reset()
            val ev = ArrayList<TimingEvent>()
            ev += TimingEvent.GpsLost
            if (lapActive) invalidate(InvalidReason.GPS_LOST, ev)
            return ev
        }
        return emptyList()
    }

    fun endSession(): List<TimingEvent> {
        lapActive = false
        delta = null
        return listOf(TimingEvent.SessionEnded)
    }

    fun snapshot(nowNanos: Long): TimingSnapshot {
        val ref = reference
        val since = lastSampleNanos?.let { (nowNanos - it) / 1e9 }
        val quality = if (gpsLost) GpsQuality.LOST else GpsQualityRules.classify(lastSample, since, config.maxGapNanos / 1e9)
        val current = if (lapActive) nowNanos - lapStart else outLapStartNanos?.let { nowNanos - it }
        val showDelta = lapActive && !gpsLost && delta != null && lapValidForDelta()
        return TimingSnapshot(
            lapNumber = lapNumber,
            lapKind = if (lapActive) LapKind.TIMED else lapKind,
            currentLapNanos = if (gpsLost) null else current,
            currentLapValid = lapActive && lapValid,
            invalidReason = invalidReason,
            lapDistanceM = lapDistance,
            trackDistanceM = lastMatchDistance,
            positionLocal = position,
            deltaNanos = if (showDelta) delta else null,
            trend = if (showDelta) trend.trend() else DeltaTrend.UNKNOWN,
            predictedNanos = if (showDelta && ref != null) ref.lapNanos + delta!! else null,
            referenceLabel = ref?.label,
            referenceLapNanos = ref?.lapNanos,
            sectors = sectorCells.toList(),
            miniSectors = miniColors.toList(),
            lastLapNanos = lastLap?.lapNanos,
            lastLapValid = lastLap?.valid ?: false,
            sessionBestNanos = session.bestLap?.lapNanos,
            personalBestNanos = allTime.bestLap?.lapNanos,
            optimalNanos = allTime.optimalNanos(),
            sessionOptimalNanos = session.optimalNanos(),
            speedMps = lastSample?.speedMps,
            gpsQuality = quality,
            inPit = inPit,
            completedLaps = laps.count { it.kind == LapKind.TIMED },
        )
    }

    // ------------------------------------------------------------------

    private fun lapValidForDelta() = invalidReason != InvalidReason.GPS_LOST && invalidReason != InvalidReason.POOR_GPS

    private fun interpProgress(f: Double): Double {
        val a = prevProgress ?: progress ?: 0.0
        val b = progress ?: a
        return a + (b - a) * f
    }

    private fun checkSplits(p0: Vec2, p1: Vec2, t0: Long, t1: Long, events: MutableList<TimingEvent>) {
        if (nextSplit >= splits.size) return
        for (j in nextSplit until splits.size) {
            val (a, b) = splits[j]
            val f = LineCrossing.fraction(p0, p1, a, b) ?: continue
            if (((p1 - p0) dot splitForward[j]) <= 0) continue
            val tc = LineCrossing.interpolateTime(t0, t1, f)
            val pc = interpProgress(f)
            if (j > nextSplit) {
                // Arada sektör çizgisi kaçırıldı: o sektörler ölçülemez
                for (k in nextSplit until j) markSectorMissed(k, events)
                currentSectorValid = false
                invalidate(InvalidReason.MISSED_SECTOR, events)
            }
            completeSector(j, tc, pc - lapStartProgress, events)
            nextSplit = j + 1
            return
        }
    }

    private fun markSectorMissed(i: Int, events: MutableList<TimingEvent>) {
        sectorValid[i] = false
        sectorTimes[i] = null
        sectorCells[i] = SectorCell(i, null, null, PerfColor.RED)
        events += TimingEvent.SectorCompleted(lapNumber, i, null, false, PerfColor.RED, null)
    }

    private fun completeSector(i: Int, tc: Long, lapDistAtCross: Double, events: MutableList<TimingEvent>) {
        val nanos = tc - sectorStart
        val valid = currentSectorValid
        sectorTrace.add(lapDistAtCross, nanos)
        // Renk, rekorlar güncellenmeden ÖNCE hesaplanır
        val color = PerfClassifier.classify(nanos, valid, allTime.bestSectors[i]?.nanos, session.bestSectors[i]?.nanos)
        val diff = reference?.sectorNanos?.getOrNull(i)?.let { nanos - it }
        sectorTimes[i] = nanos
        sectorValid[i] = valid
        sectorCells[i] = SectorCell(i, nanos, diff, color)
        if (valid) {
            val t = sectorTrace.build()
            val best = SectorBest(nanos, SectorTrace(t.distancesM, t.elapsedNanos))
            if (allTime.bestSectors[i].let { it == null || nanos < it.nanos }) allTime.bestSectors[i] = best
            if (session.bestSectors[i].let { it == null || nanos < it.nanos }) session.bestSectors[i] = best
        }
        events += TimingEvent.SectorCompleted(lapNumber, i, nanos, valid, color, diff)
        sectorStart = tc
        sectorTrace = LapTrace.Builder().also { it.add(lapDistAtCross, 0) }
        // GPS kesintisi yalnızca içinde olduğu sektörü geçersiz kılar; sonraki sektör temiz başlar.
        currentSectorValid = true
    }

    private fun completeLap(tc: Long, pc: Double, events: MutableList<TimingEvent>) {
        val lapDistC = pc - lapStartProgress
        val last = sectorCount - 1
        if (nextSplit < splits.size) {
            for (k in nextSplit until splits.size) markSectorMissed(k, events)
            currentSectorValid = false
            invalidate(InvalidReason.MISSED_SECTOR, events)
        }
        completeSector(last, tc, lapDistC, events)
        val lapNanos = tc - lapStart
        trace.add(lapDistC, lapNanos)
        if (miniCount > 0 && miniIndex < miniCount) closeMini(miniIndex, tc, events)
        val valid = lapValid && sectorValid.all { it }
        val color = PerfClassifier.classify(lapNanos, valid, allTime.bestLap?.lapNanos, session.bestLap?.lapNanos)
        val result = LapResult(
            number = lapNumber, kind = LapKind.TIMED, lapNanos = lapNanos, valid = valid,
            invalidReason = invalidReason, sectorNanos = sectorTimes.toList(), sectorValid = sectorValid.toList(),
            trace = trace.build(), color = color,
        )
        laps += result
        lastLap = result
        if (valid) {
            val ref = ReferenceLap("", lapNanos, sectorTimes.map { it!! }, result.trace, key)
            lastValidLapRef = ref.copy(label = LABEL_LAST)
            if (allTime.bestLap.let { it == null || lapNanos < it.lapNanos }) allTime.bestLap = ref.copy(label = LABEL_PB)
            if (session.bestLap.let { it == null || lapNanos < it.lapNanos }) session.bestLap = ref.copy(label = LABEL_SESSION_BEST)
            if (miniCount > 0) updateMiniBests()
        }
        events += TimingEvent.LapCompleted(result, personalBest = color == PerfColor.PURPLE, sessionBest = color == PerfColor.PURPLE || color == PerfColor.GREEN)
    }

    private fun startLap(tc: Long, pc: Double, startsAfterGap: Boolean, events: MutableList<TimingEvent>) {
        lapActive = true
        lapNumber++
        lapKind = LapKind.TIMED
        lapStart = tc
        lapStartProgress = pc
        nextSplit = 0
        sectorStart = tc
        sectorTimes = arrayOfNulls(sectorCount)
        sectorValid = BooleanArray(sectorCount) { true }
        sectorCells = MutableList(sectorCount) { SectorCell(it, null, null, PerfColor.GRAY) }
        lapValid = true
        invalidReason = null
        currentSectorValid = true
        trace = LapTrace.Builder().also { it.add(0.0, 0) }
        sectorTrace = LapTrace.Builder().also { it.add(0.0, 0) }
        miniIndex = 0
        miniStart = tc
        miniColors = MutableList(miniCount) { PerfColor.GRAY }
        miniTimes = LongArray(miniCount)
        pendingChoice?.let { choice = it; pendingChoice = null }
        reference = resolve(choice)
        delta = null
        trend.reset()
        if (startsAfterGap) invalidate(InvalidReason.GPS_LOST, events)
        events += TimingEvent.LapStarted(lapNumber, reference?.label)
    }

    private fun recordOutLap(tc: Long) {
        val start = outLapStartNanos ?: return
        laps += LapResult(lapNumber, LapKind.OUT, tc - start, false, null, List(sectorCount) { null }, List(sectorCount) { false }, LapTrace.EMPTY, PerfColor.GRAY)
        outLapStartNanos = null
    }

    private fun finishAsInLap(now: Long, events: MutableList<TimingEvent>) {
        invalidate(InvalidReason.PIT_LANE, events)
        val result = LapResult(lapNumber, LapKind.IN, now - lapStart, false, InvalidReason.PIT_LANE, sectorTimes.toList(), sectorValid.toList(), trace.build(), PerfColor.RED)
        laps += result
        lapActive = false
        lapKind = LapKind.IN
        delta = null
    }

    private fun invalidate(reason: InvalidReason, events: MutableList<TimingEvent>) {
        if (reason == InvalidReason.GPS_LOST || reason == InvalidReason.POOR_GPS) {
            currentSectorValid = false
            if (miniCount > 0 && miniIndex < miniCount) miniColors[miniIndex] = PerfColor.RED
        }
        if (!lapValid && invalidReason == reason) return
        lapValid = false
        if (invalidReason == null || reason == InvalidReason.GPS_LOST) invalidReason = reason
        events += TimingEvent.LapInvalidated(lapNumber, reason)
    }

    private fun updateDelta(now: Long, lapDist: Double, elapsed: Long) {
        val ref = reference
        val refE = ref?.trace?.elapsedAt(lapDist.coerceAtMost(ref.trace.maxDistanceM))
        if (refE == null || !lapValidForDelta()) { delta = null; return }
        val d = elapsed - refE
        delta = d
        trend.add(now, d)
    }

    // --- mini sektörler
    private fun advanceMini(prevD: Double, prevE: Long, d: Double, e: Long, events: MutableList<TimingEvent>) {
        if (miniCount == 0) return
        val len = geometry.lengthM
        while (miniIndex < miniCount - 1) {
            val boundary = (miniIndex + 1) * len / miniCount
            if (d < boundary) break
            val f = if (d == prevD) 1.0 else ((boundary - prevD) / (d - prevD)).coerceIn(0.0, 1.0)
            val tb = lapStart + prevE + ((e - prevE) * f).toLong()
            closeMini(miniIndex, tb, events)
        }
    }

    private fun closeMini(i: Int, tb: Long, events: MutableList<TimingEvent>) {
        val nanos = tb - miniStart
        val valid = miniColors[i] != PerfColor.RED
        val color = PerfClassifier.classify(nanos, valid, allTime.bestMiniNanos?.get(i)?.takeIf { it > 0 }, sessionMini?.get(i)?.takeIf { it > 0 })
        miniColors[i] = color
        miniTimes[i] = if (valid) nanos else -1
        events += TimingEvent.MiniSectorCompleted(lapNumber, i, color)
        miniIndex = i + 1
        miniStart = tb
    }

    private fun updateMiniBests() {
        val at = allTime.bestMiniNanos ?: LongArray(miniCount).also { allTime.bestMiniNanos = it }
        val ss = sessionMini ?: LongArray(miniCount).also { sessionMini = it }
        for (i in 0 until miniCount) {
            val t = miniTimes[i]
            if (t <= 0) continue
            if (at[i] <= 0 || t < at[i]) at[i] = t
            if (ss[i] <= 0 || t < ss[i]) ss[i] = t
        }
    }

    private fun resolve(c: ReferenceChoice): ReferenceLap? = when (c) {
        ReferenceChoice.AllTimeBest -> allTime.bestLap
        ReferenceChoice.SessionBest -> session.bestLap
        ReferenceChoice.LastLap -> lastValidLapRef
        ReferenceChoice.Optimal -> allTime.optimalReference(LABEL_OPTIMAL, key)
        ReferenceChoice.SessionOptimal -> session.optimalReference(LABEL_SESSION_OPTIMAL, key)
        is ReferenceChoice.Fixed -> c.lap
    }

    private fun nearestSegment(p: Vec2): Int =
        (0 until geometry.segmentCount).minBy { geometry.projectOnSegment(p, it).lateralM }

    companion object {
        const val LABEL_PB = "PB"
        const val LABEL_SESSION_BEST = "SB"
        const val LABEL_LAST = "LAST"
        const val LABEL_OPTIMAL = "OPT"
        const val LABEL_SESSION_OPTIMAL = "SOPT"

        fun pointInPolygon(p: Vec2, poly: List<Vec2>): Boolean {
            var inside = false
            var j = poly.size - 1
            for (i in poly.indices) {
                val a = poly[i]; val b = poly[j]
                if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
                j = i
            }
            return inside
        }
    }
}
