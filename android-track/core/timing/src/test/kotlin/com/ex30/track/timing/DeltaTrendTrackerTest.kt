package com.ex30.track.timing

import kotlin.test.Test
import kotlin.test.assertEquals

class DeltaTrendTrackerTest {
    private fun feed(slopePerSec: Double): DeltaTrendTracker {
        val t = DeltaTrendTracker()
        for (i in 0..50) {
            val time = i * 40_000_000L
            t.add(time, (-500_000_000 + slopePerSec * time).toLong())
        }
        return t
    }

    @Test fun gaining() = assertEquals(DeltaTrend.GAINING, feed(-0.1).trend())
    @Test fun losing() = assertEquals(DeltaTrend.LOSING, feed(0.1).trend())
    @Test fun steady() = assertEquals(DeltaTrend.STEADY, feed(0.0).trend())
    @Test fun unknownWithoutData() = assertEquals(DeltaTrend.UNKNOWN, DeltaTrendTracker().trend())
}
