package com.ex30.track.timing

/** Observed location cadence, independent of GNSS status and inertial sensor callbacks. */
class FixRate {
    private val timestamps = ArrayDeque<Long>()
    var peakHz: Double? = null
        private set

    fun add(time: Long) {
        val last = timestamps.lastOrNull()
        if (last != null && time <= last) return
        if (last != null && time - last > DeviceSession.GAP_NS) timestamps.clear()
        timestamps.addLast(time)
        while (time - timestamps.first() > 5_000_000_000L) timestamps.removeFirst()
        hz(time)?.let { peakHz = maxOf(peakHz ?: 0.0, it) }
    }

    fun hz(now: Long): Double? {
        if (timestamps.size < 2 || now - timestamps.last() > DeviceSession.GAP_NS) return null
        val span = timestamps.last() - timestamps.first()
        return if (span < 1_000_000_000L) null else (timestamps.size - 1) * 1e9 / span
    }
}
