package com.ex30.track.timing

import com.ex30.track.model.DataSource
import com.ex30.track.model.Gate
import com.ex30.track.model.GpsSample
import com.ex30.track.model.LatLon
import com.ex30.track.model.LocalProjection
import com.ex30.track.model.Provenance
import com.ex30.track.model.TrackDirection
import com.ex30.track.model.TrackLayout
import com.ex30.track.model.Vec2

/** Testler için elle tanımlı geometri (gerçek pist değil). */
object TestTracks {
    val proj = LocalProjection(LatLon(0.0, 0.0))
    private fun ll(x: Double, y: Double) = proj.toLatLon(Vec2(x, y))
    private fun gateAcrossX(x: Double, y: Double) = Gate(ll(x, y - 15), ll(x, y + 15))

    /**
     * 600 × 100 m dikdörtgen, saat yönünün tersine. Uzunluk 1400 m.
     * Başlangıç/bitiş alt düzlükte x=100 (mesafe 100), S1/S2 sınırı x=500 alt (500), S2/S3 sınırı üstte x=300 (1000).
     */
    fun rectangle(pit: List<Vec2>? = null) = TrackLayout(
        trackId = "test-rect", layoutId = "full", name = "TEST",
        centerline = listOf(ll(0.0, 0.0), ll(600.0, 0.0), ll(600.0, 100.0), ll(0.0, 100.0)),
        startFinish = gateAcrossX(100.0, 0.0),
        sectorSplits = listOf(gateAcrossX(500.0, 0.0), gateAcrossX(300.0, 100.0)),
        direction = TrackDirection.COUNTER_CLOCKWISE,
        pitLane = pit?.map { proj.toLatLon(it) },
        provenance = Provenance.USER_DEFINED,
    )

    const val RECT_LENGTH = 1400.0
    const val SF = 100.0

    /**
     * Orta hat üzerinde sabit 25 Hz sürüş üretir.
     * speed(lapIndex, lapDistance): lapIndex = başlangıç/bitişe göre tur (−1 = out lap).
     */
    fun drive(
        layout: TrackLayout,
        startDistance: Double,
        durationSec: Double,
        rateHz: Int = 25,
        phaseNanos: Long = 0,
        dropouts: List<LongRange> = emptyList(),
        reverse: Boolean = false,
        speed: (Int, Double) -> Double,
    ): List<GpsSample> {
        val g = TrackGeometry(layout)
        val out = ArrayList<GpsSample>()
        val dt = 1_000_000_000L / rateHz
        var s = startDistance
        var t = phaseNanos
        val end = phaseNanos + (durationSec * 1e9).toLong()
        while (t <= end) {
            val lap = kotlin.math.floor((s - SF) / g.lengthM).toInt()
            val v = speed(lap, g.wrap(s - SF))
            val p = g.pointAt(s)
            var h = g.forwardAt(s).headingDeg
            if (reverse) h = (h + 180) % 360
            if (dropouts.none { t in it }) {
                val l = g.projection.toLatLon(p)
                out += GpsSample(t, null, l.lat, l.lon, 0.0, v, h, satellites = 16, hdop = 0.8, source = DataSource.SIMULATION)
            }
            s += (if (reverse) -v else v) * dt / 1e9
            t += dt
        }
        return out
    }
}
