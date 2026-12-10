package com.ex30.track.timing

import com.ex30.track.model.ReferenceLap

/** Delta referansı seçimi. Seçim değişikliği bir sonraki turun başında uygulanır. */
sealed interface ReferenceChoice {
    data object AllTimeBest : ReferenceChoice
    data object SessionBest : ReferenceChoice
    data object LastLap : ReferenceChoice
    data object Optimal : ReferenceChoice
    data object SessionOptimal : ReferenceChoice
    /** Kullanıcının seçtiği kayıtlı ya da içe aktarılmış tur. */
    data class Fixed(val lap: ReferenceLap) : ReferenceChoice
}

enum class DeltaTrend { GAINING, STEADY, LOSING, UNKNOWN }

/**
 * Anlık zaman kazanıp kaybetmeyi gösterir: deltanın son ~1 sn'deki eğimi (sn/sn).
 * Toplam delta negatifken bile eğim pozitifse şu an zaman kaybediliyordur.
 */
class DeltaTrendTracker(
    private val windowNanos: Long = 1_000_000_000L,
    private val thresholdPerSec: Double = 0.02,
) {
    private val times = ArrayDeque<Long>()
    private val deltas = ArrayDeque<Long>()

    fun reset() { times.clear(); deltas.clear() }

    fun add(timeNanos: Long, deltaNanos: Long) {
        times.addLast(timeNanos); deltas.addLast(deltaNanos)
        while (times.size > 2 && timeNanos - times.first() > windowNanos) { times.removeFirst(); deltas.removeFirst() }
    }

    /** sn/sn eğim; yetersiz veri varsa null. */
    fun slope(): Double? {
        if (times.size < 3) return null
        val span = times.last() - times.first()
        if (span < windowNanos / 2) return null
        // En küçük kareler eğimi
        val n = times.size
        val t0 = times.first()
        var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
        for (i in 0 until n) {
            val x = (times[i] - t0) / 1e9
            val y = deltas[i] / 1e9
            sx += x; sy += y; sxx += x * x; sxy += x * y
        }
        val den = n * sxx - sx * sx
        return if (den == 0.0) null else (n * sxy - sx * sy) / den
    }

    fun trend(): DeltaTrend {
        val s = slope() ?: return DeltaTrend.UNKNOWN
        return when {
            s < -thresholdPerSec -> DeltaTrend.GAINING
            s > thresholdPerSec -> DeltaTrend.LOSING
            else -> DeltaTrend.STEADY
        }
    }
}
