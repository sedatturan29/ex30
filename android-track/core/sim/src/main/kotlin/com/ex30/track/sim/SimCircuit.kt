package com.ex30.track.sim

import com.ex30.track.model.Gate
import com.ex30.track.model.LatLon
import com.ex30.track.model.LocalProjection
import com.ex30.track.model.Provenance
import com.ex30.track.model.TrackDirection
import com.ex30.track.model.TrackLayout
import com.ex30.track.model.Vec2
import com.ex30.track.timing.TrackGeometry

/**
 * SİMÜLASYON — gerçek bir piste ait DEĞİLDİR.
 *
 * Elle çizilmiş kontrol noktalarından üretilmiş sentetik bir pist. Koordinatlar bilerek okyanus
 * ortasındaki (0°, 0°) noktasına yerleştirilmiştir; gerçek bir yerle karıştırılamaz.
 * Firkete ve birbirine yakın bölümler, pist eşleştirmesini sınamak için bilerek vardır.
 */
object SimCircuit {
    const val TRACK_ID = "sim-synthetic"
    const val LAYOUT_ID = "sim-gp"
    val ORIGIN = LatLon(0.0, 0.0)

    /** Kontrol noktaları (metre, x = doğu, y = kuzey), sürüş yönünde. */
    private val control = listOf(
        Vec2(0.0, 0.0), Vec2(350.0, 0.0), Vec2(450.0, 30.0), Vec2(480.0, 120.0),
        Vec2(430.0, 200.0), Vec2(330.0, 210.0), Vec2(260.0, 150.0), Vec2(200.0, 140.0),
        Vec2(150.0, 200.0), Vec2(60.0, 230.0), Vec2(-60.0, 200.0), Vec2(-120.0, 120.0),
        Vec2(-100.0, 40.0),
    )

    val layout: TrackLayout by lazy { build() }

    private fun build(): TrackLayout {
        val proj = LocalProjection(ORIGIN)
        val local = catmullRomClosed(control, stepM = 4.0)
        val centerline = local.map(proj::toLatLon)
        val provisional = TrackLayout(
            trackId = TRACK_ID, layoutId = LAYOUT_ID, name = "SIM",
            centerline = centerline, startFinish = Gate(centerline[0], centerline[0]),
            sectorSplits = emptyList(), direction = TrackDirection.COUNTER_CLOCKWISE,
            provenance = Provenance.SIMULATED,
        )
        val g = TrackGeometry(provisional)
        // Başlangıç/bitiş ana düzlüğün ortasında; sektörler pist uzunluğunun üçte birlerinde
        val sf = 150.0
        fun gate(d: Double): Gate {
            val c = g.pointAt(d)
            val f = g.forwardAt(d)
            val n = Vec2(-f.y, f.x) * 15.0
            return Gate(g.projection.toLatLon(c + n), g.projection.toLatLon(c - n))
        }
        return provisional.copy(
            name = "SIM — Sentetik Pist (gerçek değil)",
            startFinish = gate(sf),
            sectorSplits = listOf(gate(sf + g.lengthM / 3), gate(sf + 2 * g.lengthM / 3)),
        )
    }

    /** Kapalı Catmull-Rom eğrisi, yaklaşık stepM aralıklı noktalar. */
    internal fun catmullRomClosed(p: List<Vec2>, stepM: Double): List<Vec2> {
        val out = ArrayList<Vec2>()
        val n = p.size
        for (i in 0 until n) {
            val p0 = p[(i - 1 + n) % n]; val p1 = p[i]; val p2 = p[(i + 1) % n]; val p3 = p[(i + 2) % n]
            val steps = maxOf(2, ((p2 - p1).length / stepM).toInt())
            for (k in 0 until steps) {
                val t = k.toDouble() / steps
                val t2 = t * t; val t3 = t2 * t
                out += (p1 * 2.0 + (p2 - p0) * t + (p0 * 2.0 - p1 * 5.0 + p2 * 4.0 - p3) * t2 + (p1 * 3.0 - p0 - p2 * 3.0 + p3) * t3) * 0.5
            }
        }
        return out
    }
}
