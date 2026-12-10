package com.ex30.track.timing

import com.ex30.track.model.Vec2
import com.ex30.track.model.headingDifferenceDeg

/**
 * GPS noktasını pist orta hattına eşleştirir.
 *
 * Birbirine yakın pist bölümlerinde (paralel düzlükler, firketeler) yanlış eşleşmeyi önlemek için:
 *  1. Son eşleşmenin hız × süre kadar ilerisinde dar bir pencerede arar (süreklilik).
 *  2. Segment yönü ile GPS hareket yönü arasındaki farkı sınırlar (ters yöndeki komşu bölüm elenir).
 *  3. Pencerede uygun segment yoksa tüm pistte yön süzgeciyle yeniden arar (yeniden yakalama).
 */
class TrackMatcher(
    private val geometry: TrackGeometry,
    private val searchWindowM: Double = 60.0,
    private val maxLateralM: Double = 30.0,
    private val headingToleranceDeg: Double = 70.0,
    private val minSpeedForHeadingMps: Double = 3.0,
) {
    private var lastDistance: Double? = null

    fun reset() { lastDistance = null }

    data class Match(val distanceM: Double, val lateralM: Double, val reacquired: Boolean)

    fun match(p: Vec2, headingDeg: Double?, speedMps: Double?, dtSec: Double): Match? {
        val useHeading = headingDeg != null && (speedMps ?: 0.0) >= minSpeedForHeadingMps
        val last = lastDistance
        if (last != null) {
            val predicted = last + (speedMps ?: 0.0) * dtSec
            val local = best(p, headingDeg, useHeading) { s ->
                kotlin.math.abs(geometry.signedDelta(predicted, s)) <= searchWindowM
            }
            if (local != null) {
                lastDistance = local.distanceM
                return Match(local.distanceM, local.lateralM, reacquired = false)
            }
        }
        val global = best(p, headingDeg, useHeading) { true } ?: run {
            lastDistance = null
            return null
        }
        lastDistance = global.distanceM
        return Match(global.distanceM, global.lateralM, reacquired = last != null)
    }

    private inline fun best(
        p: Vec2,
        headingDeg: Double?,
        useHeading: Boolean,
        accept: (Double) -> Boolean,
    ): TrackGeometry.Projection? {
        var best: TrackGeometry.Projection? = null
        for (i in 0 until geometry.segmentCount) {
            if (useHeading && headingDifferenceDeg(geometry.segHeadingDeg(i), headingDeg!!) > headingToleranceDeg) continue
            val pr = geometry.projectOnSegment(p, i)
            if (pr.lateralM > maxLateralM || !accept(pr.distanceM)) continue
            if (best == null || pr.lateralM < best.lateralM) best = pr
        }
        return best
    }
}
