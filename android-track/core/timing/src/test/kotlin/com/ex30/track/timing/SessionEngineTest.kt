package com.ex30.track.timing

import com.ex30.track.model.GpsSample
import com.ex30.track.model.InvalidReason
import com.ex30.track.model.LapKind
import com.ex30.track.model.PerfColor
import com.ex30.track.model.Vec2
import com.ex30.track.timing.TestTracks.RECT_LENGTH
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionEngineTest {
    private val layout = TestTracks.rectangle()
    private val ms = 1_000_000L
    private val sec = 1_000_000_000L

    private fun run(engine: SessionEngine, samples: List<GpsSample>, onEach: (GpsSample, List<TimingEvent>) -> Unit = { _, _ -> }): List<TimingEvent> {
        val all = ArrayList<TimingEvent>()
        for (s in samples) { val e = engine.onSample(s); all += e; onEach(s, e) }
        return all
    }

    private fun timed(engine: SessionEngine) = engine.completedLaps.filter { it.kind == LapKind.TIMED }

    /** Tur başına sektör hız çarpanları: speeds[lap][sector]. */
    private fun sectorSpeeds(speeds: List<DoubleArray>, base: Double = 30.0): (Int, Double) -> Double = { lap, d ->
        val sector = when { d < 400.0 -> 0; d < 900.0 -> 1; else -> 2 }
        base * (speeds.getOrNull(lap)?.get(sector) ?: 1.0)
    }

    @Test fun constantSpeedLapTimeIsExactWithInterpolation() {
        // Örnek fazı 25 Hz ızgarasına denk gelmeyecek şekilde kaydırıldı
        for (phase in listOf(0L, 7 * ms, 13 * ms, 33 * ms)) {
            val e = SessionEngine(layout, "car", RecordBook())
            run(e, TestTracks.drive(layout, 50.0, 3 * RECT_LENGTH / 30.0 + 3, phaseNanos = phase) { _, _ -> 30.0 })
            val laps = timed(e)
            assertTrue(laps.size >= 2, "en az iki tur")
            for (l in laps) {
                val expected = RECT_LENGTH / 30.0 * 1e9
                assertTrue(abs(l.lapNanos - expected) < 1 * ms, "faz $phase: ${l.lapNanos} ≈ $expected")
                assertTrue(l.valid)
                assertEquals(l.lapNanos, l.sectorNanos.sumOf { it!! }, "sektörlerin toplamı tur süresi")
            }
        }
    }

    @Test fun sectorTimesMatchGeometry() {
        val e = SessionEngine(layout, "car", RecordBook())
        run(e, TestTracks.drive(layout, 50.0, 2 * RECT_LENGTH / 20.0 + 3) { _, _ -> 20.0 })
        val l = timed(e).first()
        // S1: 100→500 = 400 m, S2: 500→1000 = 500 m, S3: 1000→1500 = 500 m
        assertEquals(20_000.0, l.sectorNanos[0]!! / 1e6, 1.0)
        assertEquals(25_000.0, l.sectorNanos[1]!! / 1e6, 1.0)
        assertEquals(25_000.0, l.sectorNanos[2]!! / 1e6, 1.0)
    }

    @Test fun outLapIsRecordedSeparatelyAndNotTimed() {
        val e = SessionEngine(layout, "car", RecordBook())
        run(e, TestTracks.drive(layout, 0.0, RECT_LENGTH / 30.0 - 1) { _, _ -> 30.0 })
        val out = e.completedLaps.first()
        assertEquals(LapKind.OUT, out.kind)
        assertFalse(out.valid)
        assertEquals(1, e.snapshot(0).lapNumber)
    }

    @Test fun minimumLapTimeRejectsShortCrossings() {
        val e = SessionEngine(layout, "car", RecordBook(), TimingConfig(minLapNanos = 60 * sec))
        // 30 m/s ile tur ~46.7 sn < 60 sn: ikinci geçiş tur saymaz
        run(e, TestTracks.drive(layout, 50.0, RECT_LENGTH / 30.0 * 1.5) { _, _ -> 30.0 })
        assertEquals(0, timed(e).size)
    }

    @Test fun reverseDirectionNeverStartsALap() {
        val e = SessionEngine(layout, "car", RecordBook())
        run(e, TestTracks.drive(layout, 150.0, RECT_LENGTH / 30.0 * 2.2, reverse = true) { _, _ -> 30.0 })
        assertEquals(0, timed(e).size)
        assertEquals(0, e.snapshot(0).lapNumber)
    }

    @Test fun firstEverSectorsArePurpleBecauseCheckHappensBeforeUpdate() {
        val e = SessionEngine(layout, "car", RecordBook())
        val events = run(e, TestTracks.drive(layout, 50.0, RECT_LENGTH / 30.0 + 3) { _, _ -> 30.0 })
        val sectors = events.filterIsInstance<TimingEvent.SectorCompleted>()
        assertEquals(3, sectors.size)
        assertTrue(sectors.all { it.color == PerfColor.PURPLE })
        val lap = events.filterIsInstance<TimingEvent.LapCompleted>().single()
        assertTrue(lap.personalBest && lap.sessionBest)
    }

    @Test fun purpleGreenYellowAcrossSessions() {
        val book = RecordBook()
        // Seans 1: tur 0 hızlı
        val s1 = SessionEngine(layout, "car", book)
        run(s1, TestTracks.drive(layout, 50.0, RECT_LENGTH / 30.0 + 3, speed = sectorSpeeds(listOf(doubleArrayOf(1.2, 1.2, 1.2)))))
        // Seans 2 (aynı rekor defteri): tur 0 yavaş, tur 1'de S1 seansın en iyisi ama tüm zamanlardan yavaş
        val s2 = SessionEngine(layout, "car", book)
        val events = run(s2, TestTracks.drive(layout, 50.0, 2 * RECT_LENGTH / 25.0 + 3, speed = sectorSpeeds(listOf(
            doubleArrayOf(0.8, 0.8, 0.8),
            doubleArrayOf(1.0, 0.7, 1.3), // S1 yeşil, S2 sarı, S3 mor
        ))))
        val lap2 = events.filterIsInstance<TimingEvent.SectorCompleted>().filter { it.lap == 2 }.associate { it.index to it.color }
        assertEquals(PerfColor.GREEN, lap2[0])
        assertEquals(PerfColor.YELLOW, lap2[1])
        assertEquals(PerfColor.PURPLE, lap2[2])
        val lap1 = events.filterIsInstance<TimingEvent.SectorCompleted>().filter { it.lap == 1 }
        assertTrue(lap1.all { it.color == PerfColor.GREEN }, "seansın ilk turu: tüm zamanlardan yavaş, seansın en iyisi")
    }

    @Test fun recordsAreSeparatePerCarProfile() {
        val book = RecordBook()
        run(SessionEngine(layout, "carA", book), TestTracks.drive(layout, 50.0, RECT_LENGTH / 40.0 + 3) { _, _ -> 40.0 })
        val b = SessionEngine(layout, "carB", book)
        val events = run(b, TestTracks.drive(layout, 50.0, RECT_LENGTH / 20.0 + 3) { _, _ -> 20.0 })
        assertTrue(events.filterIsInstance<TimingEvent.SectorCompleted>().all { it.color == PerfColor.PURPLE })
    }

    @Test fun deltaIsDashUntilReferenceExistsThenSignedCorrectly() {
        val e = SessionEngine(layout, "car", RecordBook())
        // Tur 1: 30 m/s, tur 2: %10 yavaş, tur 3: %10 hızlı (referans = seansın en iyisi = tur 1)
        val samples = TestTracks.drive(layout, 50.0, 46.7 + 51.9 + 42.5 + 3, speed = sectorSpeeds(listOf(
            doubleArrayOf(1.0, 1.0, 1.0), doubleArrayOf(1 / 1.1, 1 / 1.1, 1 / 1.1), doubleArrayOf(1 / 0.9, 1 / 0.9, 1 / 0.9),
        )))
        var sawDashInLap1 = false
        val lap2Deltas = ArrayList<Long>()
        val lap3Deltas = ArrayList<Long>()
        run(e, samples) { s, _ ->
            val snap = e.snapshot(s.timeNanos)
            when (snap.lapNumber) {
                1 -> if (snap.deltaNanos == null) sawDashInLap1 = true else error("referans yokken delta olmamalı")
                2 -> snap.deltaNanos?.let(lap2Deltas::add)
                3 -> snap.deltaNanos?.let(lap3Deltas::add)
            }
        }
        assertTrue(sawDashInLap1)
        assertTrue(lap2Deltas.size > 100 && lap2Deltas.drop(10).all { it > 0 }, "yavaş tur: delta pozitif")
        assertTrue(lap3Deltas.size > 100 && lap3Deltas.drop(10).all { it < 0 }, "hızlı tur: delta negatif")
        // Turun sonunda delta ≈ tur süresi farkı (46.667 × 0.1 = 4.667 sn)
        assertEquals(4.667, lap2Deltas.last() / 1e9, 0.05)
    }

    @Test fun predictedLapIsReferencePlusDelta() {
        val e = SessionEngine(layout, "car", RecordBook())
        val samples = TestTracks.drive(layout, 50.0, 1.7 + 46.7 + 30) { lap, _ -> if (lap == 0) 30.0 else 28.0 }
        run(e, samples)
        val snap = e.snapshot(samples.last().timeNanos)
        assertEquals(2, snap.lapNumber)
        val delta = assertNotNull(snap.deltaNanos)
        assertEquals(snap.referenceLapNanos!! + delta, snap.predictedNanos)
    }

    @Test fun referenceChangeAppliesOnNextLapOnly() {
        val e = SessionEngine(layout, "car", RecordBook(), initialReference = ReferenceChoice.SessionBest)
        val samples = TestTracks.drive(layout, 50.0, 3 * 46.7 + 10) { lap, _ -> if (lap == 1) 25.0 else 30.0 }
        var changed = false
        run(e, samples) { s, _ ->
            val snap = e.snapshot(s.timeNanos)
            if (snap.lapNumber == 3 && !changed) {
                assertEquals(SessionEngine.LABEL_SESSION_BEST, snap.referenceLabel)
                e.setReference(ReferenceChoice.LastLap)
                changed = true
            }
            if (snap.lapNumber == 3) assertEquals(SessionEngine.LABEL_SESSION_BEST, snap.referenceLabel, "tur içinde referans değişmez")
            if (snap.lapNumber == 4) assertEquals(SessionEngine.LABEL_LAST, snap.referenceLabel)
        }
        assertTrue(changed)
    }

    @Test fun trendShowsLosingWhileTotalDeltaIsStillNegative() {
        val e = SessionEngine(layout, "car", RecordBook())
        // Tur 2 ilk yarıda çok hızlı (delta negatif), sonra referanstan yavaş (zaman kaybediliyor)
        val samples = TestTracks.drive(layout, 50.0, 46.7 + 40) { lap, d ->
            if (lap == 1) (if (d < 600) 40.0 else 25.0) else 30.0
        }
        var found = false
        run(e, samples) { s, _ ->
            val snap = e.snapshot(s.timeNanos)
            val dl = snap.lapDistanceM
            if (snap.lapNumber == 2 && dl != null && dl in 750.0..800.0) {
                assertTrue(snap.deltaNanos!! < 0, "toplam delta hâlâ negatif")
                assertEquals(DeltaTrend.LOSING, snap.trend)
                found = true
            }
        }
        assertTrue(found)
    }

    @Test fun gpsLossInvalidatesLapAndHidesDelta() {
        val e = SessionEngine(layout, "car", RecordBook())
        val lap1 = (RECT_LENGTH / 30.0 + 50.0 / 30.0) // ~48.3 sn'de tur 2 başlar
        val dropStart = ((lap1 + 10) * 1e9).toLong()
        val samples = TestTracks.drive(layout, 50.0, 2 * 46.7 + 5, dropouts = listOf(dropStart..dropStart + 2 * sec)) { _, _ -> 30.0 }
        var lostEvent = false
        var deltaDuringGap: Long? = 1
        for (s in samples) {
            if (s.timeNanos > dropStart) {
                val ev = e.onTick(dropStart + 700 * ms)
                if (ev.contains(TimingEvent.GpsLost)) {
                    lostEvent = true
                    deltaDuringGap = e.snapshot(dropStart + 700 * ms).deltaNanos
                }
            }
            e.onSample(s)
        }
        assertTrue(lostEvent)
        assertNull(deltaDuringGap)
        val lap2 = timed(e)[1]
        assertFalse(lap2.valid)
        assertEquals(InvalidReason.GPS_LOST, lap2.invalidReason)
        assertEquals(timed(e)[0].lapNanos, e.snapshot(0).personalBestNanos, "geçersiz tur rekor olmaz")
    }

    @Test fun optimalLapIsSumOfBestSectorsAndUsableAsReference() {
        val e = SessionEngine(layout, "car", RecordBook())
        run(e, TestTracks.drive(layout, 50.0, 150.0, speed = sectorSpeeds(listOf(
            doubleArrayOf(1.1, 0.9, 0.9), doubleArrayOf(0.9, 1.1, 0.9), doubleArrayOf(0.9, 0.9, 1.1),
        ))))
        val laps = timed(e)
        assertEquals(3, laps.size)
        val expected = (0..2).sumOf { i -> laps.minOf { it.sectorNanos[i]!! } }
        val snap = e.snapshot(0)
        assertEquals(expected, snap.optimalNanos)
        assertEquals(expected, snap.sessionOptimalNanos)
        assertTrue(expected < laps.minOf { it.lapNanos })
    }

    @Test fun optimalReferenceTraceIsComposite() {
        val set = BestSet(2)
        set.bestSectors[0] = SectorBest(10 * sec, SectorTrace(doubleArrayOf(0.0, 100.0), longArrayOf(0, 10 * sec)))
        set.bestSectors[1] = SectorBest(12 * sec, SectorTrace(doubleArrayOf(100.0, 250.0), longArrayOf(0, 12 * sec)))
        val ref = assertNotNull(set.optimalReference("OPT", null))
        assertEquals(22 * sec, ref.lapNanos)
        assertEquals(10 * sec, ref.trace.elapsedAt(100.0))
        assertEquals(16 * sec, ref.trace.elapsedAt(175.0))
    }

    @Test fun skippedSectorLineInvalidatesLap() {
        // S1/S2 çizgisini kapatan bir yerleşim: çizgi pistin dışına kaydırılmış
        val broken = layout.copy(sectorSplits = listOf(
            com.ex30.track.model.Gate(TestTracks.proj.toLatLon(Vec2(500.0, 200.0)), TestTracks.proj.toLatLon(Vec2(500.0, 230.0))),
            layout.sectorSplits[1],
        ))
        val e = SessionEngine(broken, "car", RecordBook())
        run(e, TestTracks.drive(broken, 50.0, RECT_LENGTH / 30.0 + 3) { _, _ -> 30.0 })
        val l = timed(e).single()
        assertFalse(l.valid)
        assertEquals(InvalidReason.MISSED_SECTOR, l.invalidReason)
        assertNull(l.sectorNanos[0])
    }

    @Test fun pitLaneProducesInLapThenOutLap() {
        // Pit çokgeni üst düzlükte x 150..250 (gerçekte pit ayrı yol olurdu; burada mantık sınanıyor)
        val pitLayout = TestTracks.rectangle(pit = listOf(Vec2(150.0, 90.0), Vec2(250.0, 90.0), Vec2(250.0, 110.0), Vec2(150.0, 110.0)))
        val e = SessionEngine(pitLayout, "car", RecordBook())
        val events = run(e, TestTracks.drive(pitLayout, 50.0, 2 * RECT_LENGTH / 30.0 + 5) { _, _ -> 30.0 })
        assertTrue(events.contains(TimingEvent.PitEntry))
        assertTrue(events.contains(TimingEvent.PitExit))
        assertTrue(e.completedLaps.any { it.kind == LapKind.IN })
        assertTrue(timed(e).isEmpty(), "pite giren tur zamanlı tur sayılmaz")
        // Pit çıkışından sonraki ilk geçiş yeni zamanlı tur başlatır
        assertEquals(LapKind.TIMED, e.snapshot(0).lapKind)
    }

    @Test fun miniSectorsAreColoured() {
        val e = SessionEngine(layout, "car", RecordBook(), TimingConfig(miniSectorCount = 10))
        val events = run(e, TestTracks.drive(layout, 50.0, 2 * 46.7 + 3) { lap, d -> if (lap == 1 && d < 700) 33.0 else 30.0 })
        val minis = events.filterIsInstance<TimingEvent.MiniSectorCompleted>()
        assertEquals(10, minis.count { it.lap == 1 })
        assertTrue(minis.filter { it.lap == 1 }.all { it.color == PerfColor.PURPLE })
        val lap2 = minis.filter { it.lap == 2 }
        assertEquals(10, lap2.size)
        assertTrue(lap2.take(4).all { it.color == PerfColor.PURPLE }, "hızlı ilk yarı mor")
        assertTrue(lap2.drop(6).all { it.color == PerfColor.YELLOW }, "aynı hızdaki ikinci yarı sarı")
    }
}

class OptimalReferenceInEngineTest {
    @Test fun sessionOptimalBecomesReferenceOnNextLap() {
        val layout = TestTracks.rectangle()
        val e = SessionEngine(layout, "car", RecordBook())
        val samples = TestTracks.drive(layout, 50.0, 1.7 + 49.2 + 48.5 + 20) { lap, d ->
            val sector = when { d < 400.0 -> 0; d < 900.0 -> 1; else -> 2 }
            30.0 * when (lap) { 0 -> if (sector == 0) 1.1 else 0.9; 1 -> if (sector == 0) 0.9 else 1.1; else -> 1.0 }
        }
        var setDone = false
        var sawOptimal = false
        for (s in samples) {
            e.onSample(s)
            val snap = e.snapshot(s.timeNanos)
            if (snap.lapNumber == 2 && !setDone) { e.setReference(ReferenceChoice.SessionOptimal); setDone = true }
            if (snap.lapNumber == 3) {
                assertEquals(SessionEngine.LABEL_SESSION_OPTIMAL, snap.referenceLabel)
                assertEquals(snap.sessionOptimalNanos, snap.referenceLapNanos)
                if (snap.deltaNanos != null) sawOptimal = true
            }
        }
        assertTrue(sawOptimal)
    }
}
