package com.ex30.track.hud

import com.ex30.track.model.DataSource
import com.ex30.track.sim.SimCircuit
import com.ex30.track.timing.RecordBook
import com.ex30.track.timing.SessionEngine
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HudFormatTest {
    private val ms = 1_000_000L

    @Test fun lapTimes() {
        assertEquals("1:23.456", HudFormat.lapTime(83_456 * ms))
        assertEquals("38.214", HudFormat.lapTime(38_214 * ms))
        assertEquals("0.000", HudFormat.lapTime(0))
        assertEquals(HudFormat.DASH, HudFormat.lapTime(null))
    }

    @Test fun deltaSigns() {
        assertEquals("−0.428", HudFormat.delta(-428 * ms))
        assertEquals("+0.312", HudFormat.delta(312 * ms))
        assertEquals("±0.000", HudFormat.delta(0))
        assertEquals(HudFormat.DASH, HudFormat.delta(null))
    }

    @Test fun turkishLocaleStillUsesDot() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("+1.250", HudFormat.delta(1250 * ms))
            assertEquals("1:02.005", HudFormat.lapTime(62_005 * ms))
        } finally { Locale.setDefault(old) }
    }

    @Test fun predictedIsMarkedAsEstimate() {
        assertEquals("~1:10.000", HudFormat.predicted(70_000 * ms))
    }

    @Test fun speed() = assertEquals("180", HudFormat.speedKmh(50.0))
}

class DeltaBarTest {
    private val ms = 1_000_000L
    private val s = 1_000_000_000L

    @Test fun gainGrowsRightLossGrowsLeft() {
        val bar = DeltaBarModel(DeltaScale.S1)
        assertEquals(0.5f, bar.fraction(-500 * ms, 0)!!, 1e-6f)
        assertEquals(-0.25f, bar.fraction(250 * ms, 0)!!, 1e-6f)
        assertEquals(1f, bar.fraction(-3 * s, 0)!!, 1e-6f)
        assertNull(bar.fraction(null, 0))
    }

    @Test fun tones() {
        assertEquals(DeltaTone.GAIN, DeltaTones.of(-428 * ms))
        assertEquals(DeltaTone.LOSS, DeltaTones.of(312 * ms))
        assertEquals(DeltaTone.NEUTRAL, DeltaTones.of(30 * ms))
        assertEquals(DeltaTone.NONE, DeltaTones.of(null))
    }

    @Test fun autoScaleGrowsImmediatelyAndShrinksWithHysteresis() {
        val bar = DeltaBarModel()
        bar.fraction(1_500 * ms, 0)
        assertEquals(DeltaScale.S2, bar.scale)
        bar.fraction(4 * s, 0)
        assertEquals(DeltaScale.S5, bar.scale)
        bar.fraction(200 * ms, 1 * s)
        assertEquals(DeltaScale.S5, bar.scale, "hemen küçülmez")
        bar.fraction(200 * ms, 4_100 * ms)
        assertEquals(DeltaScale.S2, bar.scale)
    }

    @Test fun fixedScalesAvailable() {
        assertEquals(listOf(0.5, 1.0, 2.0, 5.0), DeltaScale.entries.map { it.seconds })
    }
}

class HudLayoutTest {
    @Test fun classes() {
        assertEquals(HudLayoutClass.TALL_PORTRAIT, HudLayouts.classify(800f, 1280f))
        assertEquals(HudLayoutClass.PORTRAIT, HudLayouts.classify(411f, 891f))
        assertEquals(HudLayoutClass.LANDSCAPE, HudLayouts.classify(891f, 411f))
    }
}

class HudPresenterTest {
    @Test fun dashesBeforeAnyData() {
        val engine = SessionEngine(SimCircuit.layout, "car", RecordBook())
        val st = HudPresenter().present(engine.snapshot(0), 0, DataSource.SIMULATION, recording = true)
        assertEquals(HudFormat.DASH, st.delta)
        assertEquals(HudFormat.DASH, st.personalBest)
        assertEquals(HudFormat.DASH, st.predicted)
        assertTrue(st.simulated)
        assertEquals(3, st.sectors.size)
        assertTrue(st.sectors.all { it.time == HudFormat.DASH })
    }
}

class TrackMapModelTest {
    @Test fun normalizedAndSectored() {
        val g = com.ex30.track.timing.TrackGeometry(SimCircuit.layout)
        val m = TrackMapModel.from(g)
        assertTrue(m.xs.all { it in 0f..1f } && m.ys.all { it in 0f..1f })
        assertEquals(setOf(0, 1, 2), m.sectorOfPoint.toSet())
        // Sektörler yaklaşık eşit uzunlukta (simülasyon pistinde üçte birler)
        val counts = m.sectorOfPoint.groupBy { it }.mapValues { it.value.size }
        assertTrue(counts.values.all { it > m.size / 5 }, "sektör dağılımı: $counts")
    }
}
