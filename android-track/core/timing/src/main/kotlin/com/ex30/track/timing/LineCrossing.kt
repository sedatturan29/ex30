package com.ex30.track.timing

import com.ex30.track.model.Vec2

/** İki ardışık GPS örneği arasındaki hareketin bir zamanlama çizgisini kesip kesmediği. */
object LineCrossing {
    /**
     * p0→p1 hareketi a–b çizgisini kesiyorsa hareket boyunca kesişim oranı (0..1), kesmiyorsa null.
     * Geçiş zamanı = t0 + oran × (t1 − t0): 25 Hz örnekler arasında (40 ms) doğrusal interpolasyon.
     */
    fun fraction(p0: Vec2, p1: Vec2, a: Vec2, b: Vec2): Double? {
        val r = p1 - p0
        val s = b - a
        val denom = r cross s
        if (denom == 0.0) return null // paralel
        val qp = a - p0
        val t = (qp cross s) / denom
        val u = (qp cross r) / denom
        if (t < 0.0 || t > 1.0 || u < 0.0 || u > 1.0) return null
        return t
    }

    fun interpolateTime(t0: Long, t1: Long, fraction: Double): Long = t0 + ((t1 - t0) * fraction).toLong()
}
