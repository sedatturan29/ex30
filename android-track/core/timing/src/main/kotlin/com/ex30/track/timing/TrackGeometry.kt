package com.ex30.track.timing

import com.ex30.track.model.LatLon
import com.ex30.track.model.LocalProjection
import com.ex30.track.model.TrackLayout
import com.ex30.track.model.Vec2

/**
 * Pist orta hattının yerel düzlemdeki hâli: kümülatif mesafe, segment yönleri ve nokta–segment izdüşümü.
 * Orta hat kapalı döngüdür: son noktadan ilk noktaya giden segment de pistin parçasıdır.
 */
class TrackGeometry(val layout: TrackLayout) {
    val projection = LocalProjection(layout.centerline.first())
    val points: List<Vec2> = layout.centerline.map(projection::toLocal)
    val segmentCount: Int = points.size
    /** cumulative[i] = i. noktanın döngü başından mesafesi; cumulative[segmentCount] = pist uzunluğu. */
    val cumulative: DoubleArray
    val lengthM: Double

    init {
        cumulative = DoubleArray(segmentCount + 1)
        for (i in 0 until segmentCount) {
            cumulative[i + 1] = cumulative[i] + (segEnd(i) - points[i]).length
        }
        lengthM = cumulative[segmentCount]
    }

    fun segStart(i: Int): Vec2 = points[i]
    fun segEnd(i: Int): Vec2 = points[(i + 1) % segmentCount]
    fun segDirection(i: Int): Vec2 {
        val d = segEnd(i) - segStart(i)
        val l = d.length
        return if (l == 0.0) Vec2(0.0, 0.0) else d * (1.0 / l)
    }
    fun segHeadingDeg(i: Int): Double = (segEnd(i) - segStart(i)).headingDeg

    fun toLocal(p: LatLon): Vec2 = projection.toLocal(p)

    /** Noktanın i. segmente izdüşümü: (pist mesafesi, yanal uzaklık). */
    fun projectOnSegment(p: Vec2, i: Int): Projection {
        val a = segStart(i)
        val ab = segEnd(i) - a
        val len2 = ab dot ab
        val t = if (len2 == 0.0) 0.0 else (((p - a) dot ab) / len2).coerceIn(0.0, 1.0)
        val foot = a + ab * t
        return Projection(
            distanceM = wrap(cumulative[i] + t * kotlin.math.sqrt(len2)),
            lateralM = (p - foot).length,
            segment = i,
        )
    }

    /** Pist mesafesindeki ileri yön birim vektörü. */
    fun forwardAt(distanceM: Double): Vec2 = segDirection(segmentAt(distanceM))

    fun pointAt(distanceM: Double): Vec2 {
        val i = segmentAt(distanceM)
        val segLen = cumulative[i + 1] - cumulative[i]
        val t = if (segLen == 0.0) 0.0 else (wrap(distanceM) - cumulative[i]) / segLen
        return segStart(i) + (segEnd(i) - segStart(i)) * t
    }

    fun segmentAt(distanceM: Double): Int {
        val d = wrap(distanceM)
        var lo = 0
        var hi = segmentCount
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (cumulative[mid] <= d) lo = mid else hi = mid
        }
        return lo
    }

    fun wrap(distanceM: Double): Double {
        val r = distanceM % lengthM
        return if (r < 0) r + lengthM else r
    }

    /** a'dan b'ye ileri yöndeki işaretli en kısa fark (-L/2..L/2). */
    fun signedDelta(from: Double, to: Double): Double {
        var d = wrap(to) - wrap(from)
        if (d > lengthM / 2) d -= lengthM
        if (d < -lengthM / 2) d += lengthM
        return d
    }

    data class Projection(val distanceM: Double, val lateralM: Double, val segment: Int)
}
