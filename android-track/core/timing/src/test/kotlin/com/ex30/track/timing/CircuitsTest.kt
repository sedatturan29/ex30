package com.ex30.track.timing

import com.ex30.track.model.LatLon
import com.ex30.track.model.TrackDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CircuitsTest {
    @Test fun mappedLoopsAndGates() {
        assertNull(Circuits.layout("custom"))
        for (id in listOf("istanbul", "korfez")) {
            val layout = requireNotNull(Circuits.layout(id))
            val g = TrackGeometry(layout)
            val ist = id == "istanbul"
            assertEquals(if (ist) LatLon(40.95222, 29.4063884) else LatLon(40.7443456, 29.7859785), layout.centerline.first())
            assertTrue(g.lengthM in (if (ist) 5300.0..5400.0 else 1800.0..1850.0))
            val area = g.points.indices.sumOf { g.segStart(it) cross g.segEnd(it) }
            assertEquals(area > 0, layout.direction == TrackDirection.COUNTER_CLOCKWISE)
            val a = g.toLocal(layout.startFinish.a)
            val b = g.toLocal(layout.startFinish.b)
            assertEquals(0.5, requireNotNull(LineCrossing.fraction(g.pointAt(-10.0), g.pointAt(10.0), a, b)), 0.001)
            for (i in 1 until g.segmentCount - 1) {
                assertNull(LineCrossing.fraction(g.segStart(i), g.segEnd(i), a, b))
            }
        }
    }
}
