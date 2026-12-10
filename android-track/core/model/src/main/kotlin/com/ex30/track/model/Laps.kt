package com.ex30.track.model

/** Performans rengi. Renkler UI katmanında (core:hud) tanımlıdır. */
enum class PerfColor { PURPLE, GREEN, YELLOW, GRAY, RED }

enum class LapKind { OUT, TIMED, IN }

enum class InvalidReason { GPS_LOST, POOR_GPS, WRONG_DIRECTION, MISSED_SECTOR, PIT_LANE, OFF_TRACK }

/**
 * Bir turun mesafe–zaman izi. distancesM kesin artan; elapsedNanos tur başından geçen süre.
 * Canlı delta bu iz üzerinde doğrusal interpolasyonla hesaplanır.
 */
class LapTrace(val distancesM: DoubleArray, val elapsedNanos: LongArray) {
    init {
        require(distancesM.size == elapsedNanos.size)
        for (i in 1 until distancesM.size) require(distancesM[i] > distancesM[i - 1]) { "Mesafe kesin artan olmalı" }
    }

    val size: Int get() = distancesM.size
    val maxDistanceM: Double get() = if (size == 0) 0.0 else distancesM[size - 1]

    /** Verilen tur mesafesindeki geçen süre; iz dışında ise null. */
    fun elapsedAt(distanceM: Double): Long? {
        if (size < 2 || distanceM < distancesM[0] || distanceM > distancesM[size - 1]) return null
        var lo = 0
        var hi = size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) ushr 1
            if (distancesM[mid] <= distanceM) lo = mid else hi = mid
        }
        val f = (distanceM - distancesM[lo]) / (distancesM[hi] - distancesM[lo])
        return elapsedNanos[lo] + ((elapsedNanos[hi] - elapsedNanos[lo]) * f).toLong()
    }

    class Builder {
        private val d = ArrayList<Double>()
        private val t = ArrayList<Long>()
        val lastDistance: Double? get() = d.lastOrNull()
        val lastElapsed: Long? get() = t.lastOrNull()

        /** Geri giden (GPS gürültüsü) ya da tekrarlanan mesafeler atlanır. */
        fun add(distanceM: Double, elapsedNanos: Long) {
            val last = d.lastOrNull()
            if (last != null && distanceM <= last) return
            d += distanceM
            t += elapsedNanos
        }

        fun build() = LapTrace(d.toDoubleArray(), t.toLongArray())
    }

    companion object {
        val EMPTY = LapTrace(DoubleArray(0), LongArray(0))
    }
}

/** Tamamlanmış bir tur. sectorNanos[i] null ise o sektör ölçülemedi. */
data class LapResult(
    val number: Int,
    val kind: LapKind,
    val lapNanos: Long,
    val valid: Boolean,
    val invalidReason: InvalidReason?,
    val sectorNanos: List<Long?>,
    val sectorValid: List<Boolean>,
    val trace: LapTrace,
    val color: PerfColor,
)

/** Referans olarak kullanılabilecek bir tur (kayıtlı, içe aktarılmış ya da optimal bileşik). */
data class ReferenceLap(
    val label: String,
    val lapNanos: Long,
    val sectorNanos: List<Long>,
    val trace: LapTrace,
    val key: ComparisonKey?,
)
