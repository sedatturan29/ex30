package com.ex30.track.timing

import com.ex30.track.model.Gate
import com.ex30.track.model.LatLon
import com.ex30.track.model.LocalProjection
import com.ex30.track.model.Provenance
import com.ex30.track.model.TrackDirection
import com.ex30.track.model.TrackLayout
import com.ex30.track.model.Vec2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TrackMatcherTest {
    private val proj = LocalProjection(LatLon(0.0, 0.0))

    /** Uzun firkete: doğuya giden alt düz (y=0) ile batıya dönen üst düz (y=12) birbirine çok yakın. */
    private val hairpin = TrackLayout(
        "t", "l", "hairpin",
        listOf(Vec2(0.0, 0.0), Vec2(500.0, 0.0), Vec2(500.0, 12.0), Vec2(0.0, 12.0)).map(proj::toLatLon),
        Gate(proj.toLatLon(Vec2(50.0, -5.0)), proj.toLatLon(Vec2(50.0, 5.0))), emptyList(),
        TrackDirection.CLOCKWISE, provenance = Provenance.USER_DEFINED,
    )
    private val g = TrackGeometry(hairpin)

    @Test fun headingSelectsCorrectParallelStraight() {
        val m = TrackMatcher(g)
        // Üst düzlüğe daha yakın (y=7) ama doğuya gidiyor → alt düzlük (mesafe ~200)
        val r = assertNotNull(m.match(Vec2(200.0, 7.0), headingDeg = 90.0, speedMps = 30.0, dtSec = 0.04))
        assertEquals(200.0, r.distanceM, 1e-6)
    }

    @Test fun continuityKeepsMatchOnSameStraightWithoutHeading() {
        val m = TrackMatcher(g)
        m.match(Vec2(200.0, 0.0), 90.0, 30.0, 0.04)
        // Düşük hız → yön yok sayılır; pencere sayesinde yine alt düzlük
        val r = assertNotNull(m.match(Vec2(201.0, 7.0), headingDeg = null, speedMps = 1.0, dtSec = 1.0))
        assertTrue(r.distanceM in 195.0..210.0, "beklenen alt düzlük, bulunan ${r.distanceM}")
    }

    @Test fun reacquiresAfterJump() {
        val m = TrackMatcher(g)
        m.match(Vec2(100.0, 0.0), 90.0, 30.0, 0.04)
        val r = assertNotNull(m.match(Vec2(300.0, 12.0), 270.0, 30.0, 0.04))
        assertTrue(r.reacquired)
        assertEquals(512.0 + 200.0, r.distanceM, 1e-6)
    }

    @Test fun offTrackReturnsNull() {
        val m = TrackMatcher(g)
        kotlin.test.assertNull(m.match(Vec2(200.0, 200.0), 90.0, 30.0, 0.04))
    }

    @Test fun signedDeltaWrapsAroundLap() {
        assertEquals(10.0, g.signedDelta(g.lengthM - 5.0, 5.0), 1e-9)
        assertEquals(-10.0, g.signedDelta(5.0, g.lengthM - 5.0), 1e-9)
    }
}
