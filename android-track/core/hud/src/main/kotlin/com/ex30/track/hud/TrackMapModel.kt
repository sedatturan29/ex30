package com.ex30.track.hud

import com.ex30.track.model.Vec2
import com.ex30.track.timing.TrackGeometry
import kotlin.math.max

/**
 * Pist haritası çizimi için normalize edilmiş (0..1, en/boy korunmuş) orta hat.
 * sectorOfPoint[i]: noktanın bulunduğu sektör (haritada sektör renkleri için).
 * Kuzey yukarıdadır; y ekseni ekran için ters çevrilmiştir.
 */
class TrackMapModel(
    val xs: FloatArray,
    val ys: FloatArray,
    val sectorOfPoint: IntArray,
    val startFinish: Pair<Float, Float>,
    private val minX: Double,
    private val maxY: Double,
    private val scale: Double,
    private val offX: Double,
    private val offY: Double,
) {
    val size: Int get() = xs.size

    /** Yerel koordinatı haritadaki normalize noktaya çevirir. */
    fun normalize(p: Vec2): Pair<Float, Float> =
        ((p.x - minX) * scale + offX).toFloat() to ((maxY - p.y) * scale + offY).toFloat()

    companion object {
        fun from(geometry: TrackGeometry): TrackMapModel {
            val pts = geometry.points
            val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
            val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
            val w = maxX - minX; val h = maxY - minY
            val scale = 1.0 / max(w, h)
            val offX = (1.0 - w * scale) / 2
            val offY = (1.0 - h * scale) / 2
            val layout = geometry.layout
            fun gateDistance(a: Vec2, b: Vec2): Double {
                val mid = (a + b) * 0.5
                return (0 until geometry.segmentCount).map { geometry.projectOnSegment(mid, it) }.minBy { it.lateralM }.distanceM
            }
            val sf = gateDistance(geometry.toLocal(layout.startFinish.a), geometry.toLocal(layout.startFinish.b))
            val splits = layout.sectorSplits.map { geometry.wrap(gateDistance(geometry.toLocal(it.a), geometry.toLocal(it.b)) - sf) }
            val sectors = IntArray(pts.size) { i ->
                val lapD = geometry.wrap(geometry.cumulative[i] - sf)
                splits.count { lapD >= it }
            }
            val m = TrackMapModel(
                FloatArray(pts.size) { ((pts[it].x - minX) * scale + offX).toFloat() },
                FloatArray(pts.size) { ((maxY - pts[it].y) * scale + offY).toFloat() },
                sectors, 0f to 0f, minX, maxY, scale, offX, offY,
            )
            val sfPoint = m.normalize(geometry.pointAt(sf))
            return TrackMapModel(m.xs, m.ys, sectors, sfPoint, minX, maxY, scale, offX, offY)
        }
    }
}
