package com.ex30.track.timing

import com.ex30.track.model.*
import kotlin.math.*
import kotlin.test.*

class DeviceSessionTest {
    private val projection = LocalProjection(LatLon(0.0, 0.0))
    private fun sample(i: Int): GpsSample {
        val angle = i * PI / 20
        val p = projection.toLatLon(Vec2(100 * sin(angle), 100 * (1 - cos(angle))))
        return GpsSample(i * 1_000_000_000L, null, p.lat, p.lon,
            speedMps = 15.7, source = DataSource.PHONE_GPS)
    }

    @Test fun learnsThenTimesOneHzLaps() {
        val session = DeviceSession()
        for (i in 0..82) {
            val s = sample(i)
            session.accept(s, 5f, s.timeNanos)
            if (i < 40) assertNull(session.engine)
        }
        val engine = assertNotNull(session.engine)
        assertEquals(Provenance.USER_DEFINED, engine.layout.provenance)
        val lap = engine.completedLaps.last()
        assertTrue(lap.valid)
        assertEquals(40_000_000_000L, lap.lapNanos)
        engine.onTick(85_000_000_000L)
        assertEquals(GpsQuality.LOST, engine.snapshot(85_000_000_000L).gpsQuality)
    }

    @Test fun rejectsStaleInaccurateDuplicateAndStationaryStarts() {
        val session = DeviceSession()
        session.accept(sample(0), 5f, 3_000_000_000L)
        session.accept(sample(1), 22f, 1_000_000_000L)
        assertNull(session.last)
        session.accept(sample(2).copy(speedMps = 0.0), 5f, 2_000_000_000L)
        session.accept(sample(2), 5f, 2_000_000_000L)
        assertFalse(session.learning)
    }

    @Test fun timesLapsWithoutReportedSpeed() {
        val session = DeviceSession()
        for (i in 0..85) {
            val s = sample(i).copy(speedMps = null)
            session.accept(s, 4f, s.timeNanos)
        }
        assertNull(session.last?.speedMps)
        assertEquals(40_000_000_000L, assertNotNull(session.engine).completedLaps.last().lapNanos)
    }

    @Test fun noFalseStartsFromNoiseOrSignalGaps() {
        val session = DeviceSession()
        for (i in listOf(0, 1, 5, 6)) {
            val s = sample(i).copy(speedMps = null)
            session.accept(s, 12f, s.timeNanos)
            assertFalse(session.learning)
        }
    }

    @Test fun rateUsesUniqueMonotonicFixesAndExpires() {
        val rate = FixRate()
        repeat(11) { rate.add(it * 100_000_000L) }
        rate.add(1_000_000_000L)
        assertEquals(10.0, rate.hz(1_000_000_000L))
        assertNull(rate.hz(4_000_000_000L))
        rate.add(4_000_000_000L)
        rate.add(5_000_000_000L)
        assertEquals(1.0, rate.hz(5_000_000_000L))
        assertEquals(10.0, rate.peakHz)
    }

    @Test fun nmeaChecksChecksumAndConvertsKnots() {
        val frame = "$" + "GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A"
        val sample = assertNotNull(NmeaRmc.decode(frame, 99))
        assertEquals(48.1173, sample.latitude, 0.00001)
        assertEquals(11.5236, sample.speedMps!!, 0.001)
        assertNull(NmeaRmc.decode(frame.replace("022", "021"), 99))
    }
}
