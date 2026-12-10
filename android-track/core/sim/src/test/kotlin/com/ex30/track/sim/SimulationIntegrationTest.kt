package com.ex30.track.sim

import com.ex30.track.model.DataSource
import com.ex30.track.model.LapKind
import com.ex30.track.model.PerfColor
import com.ex30.track.model.Provenance
import com.ex30.track.timing.RecordBook
import com.ex30.track.timing.SessionEngine
import com.ex30.track.timing.TimingConfig
import com.ex30.track.timing.TimingEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SimulationIntegrationTest {
    private val layout = SimCircuit.layout

    @Test fun simulatedTrackIsMarkedAsSimulation() {
        assertEquals(Provenance.SIMULATED, layout.provenance)
        assertTrue(layout.name.contains("SIM"))
        assertEquals(3, layout.sectorCount)
    }

    @Test fun carLapsAndProducesAllSectorColoursAndChangingDelta() {
        val src = SimulatedGpsSource(layout, seed = 30)
        val engine = SessionEngine(layout, "sim-car", RecordBook(), TimingConfig(miniSectorCount = 20))
        val colors = HashSet<PerfColor>()
        val deltas = ArrayList<Long>()
        var t = 0L
        repeat(25 * 60 * 10) { // 10 dakika
            val s = src.next() ?: return@repeat
            assertEquals(DataSource.SIMULATION, s.source)
            t = s.timeNanos
            for (e in engine.onSample(s)) if (e is TimingEvent.SectorCompleted && e.lap >= 2) colors += e.color
            engine.snapshot(t).deltaNanos?.let(deltas::add)
        }
        val timed = engine.completedLaps.filter { it.kind == LapKind.TIMED }
        assertTrue(timed.size >= 6, "10 dakikada en az 6 tur, bulunan ${timed.size}")
        assertTrue(timed.all { it.valid })
        val times = timed.map { it.lapNanos / 1e9 }
        assertTrue(times.all { it in 40.0..120.0 }, "makul tur süreleri: $times")
        println("SIM tur süreleri: $times")
        assertTrue(PerfColor.PURPLE in colors, "renkler: $colors")
        assertTrue(PerfColor.YELLOW in colors, "renkler: $colors")
        assertTrue(deltas.any { it < 0 } && deltas.any { it > 0 }, "delta iki yöne de değişmeli")
    }

    @Test fun secondSessionShowsGreenSectors() {
        // Yeşil = seansın en iyisi ama tüm zamanların en iyisinden yavaş: ancak ikinci seansta görülebilir
        val book = RecordBook()
        val colors = HashSet<PerfColor>()
        for ((i, seed) in listOf(1L, 2L).withIndex()) {
            val src = SimulatedGpsSource(layout, seed = seed)
            val engine = SessionEngine(layout, "sim-car", book)
            repeat(25 * 60 * 5) {
                val s = src.next() ?: return@repeat
                for (e in engine.onSample(s)) if (i == 1 && e is TimingEvent.SectorCompleted) colors += e.color
            }
        }
        assertTrue(PerfColor.GREEN in colors, "renkler: $colors")
        assertTrue(PerfColor.YELLOW in colors, "renkler: $colors")
    }

    @Test fun deterministicForSameSeed() {
        val a = SimulatedGpsSource(layout, seed = 7)
        val b = SimulatedGpsSource(layout, seed = 7)
        repeat(500) { assertEquals(a.next(), b.next()) }
    }

    @Test fun dropoutProducesNoSamples() {
        val src = SimulatedGpsSource(layout, dropouts = listOf(1_000_000_000L..2_000_000_000L))
        val samples = (0 until 75).map { src.next() }
        assertTrue(samples.subList(25, 50).all { it == null })
        assertTrue(samples.subList(51, 75).all { it != null })
    }
}
