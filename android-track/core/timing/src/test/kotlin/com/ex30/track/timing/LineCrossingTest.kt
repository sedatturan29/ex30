package com.ex30.track.timing

import com.ex30.track.model.Vec2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LineCrossingTest {
    private val a = Vec2(10.0, -5.0)
    private val b = Vec2(10.0, 5.0)

    @Test fun crossingInMiddle() {
        assertEquals(0.5, LineCrossing.fraction(Vec2(9.0, 0.0), Vec2(11.0, 0.0), a, b)!!, 1e-12)
    }

    @Test fun crossingNearEnd() {
        assertEquals(0.9, LineCrossing.fraction(Vec2(1.0, 0.0), Vec2(11.0, 0.0), a, b)!!, 1e-12)
    }

    @Test fun noCrossingWhenShort() {
        assertNull(LineCrossing.fraction(Vec2(0.0, 0.0), Vec2(9.9, 0.0), a, b))
    }

    @Test fun noCrossingOutsideGateWidth() {
        assertNull(LineCrossing.fraction(Vec2(9.0, 6.0), Vec2(11.0, 6.0), a, b))
    }

    @Test fun parallelMovementNeverCrosses() {
        assertNull(LineCrossing.fraction(Vec2(10.0, -10.0), Vec2(10.0, 10.0), a, b))
    }

    @Test fun interpolatedTimeBetween25HzSamples() {
        // 40 ms arayla iki örnek; çizgi %25 noktasında → 10 ms sonra
        assertEquals(1_010_000_000L, LineCrossing.interpolateTime(1_000_000_000L, 1_040_000_000L, 0.25))
    }
}
