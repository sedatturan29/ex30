package com.ex30.track.timing

import com.ex30.track.model.*

/** Transport-independent NMEA 0183 RMC. Caller supplies the monotonic arrival time. */
object NmeaRmc {
    fun decode(line: String, timeNanos: Long): GpsSample? {
        val frame = line.trimEnd()
        if (!frame.startsWith('$') || frame.lastIndexOf('*') != frame.length - 3 || frame.length < 10) return null
        val body = frame.substring(1, frame.length - 3)
        if (body.fold(0) { crc, c -> crc xor c.code } != frame.takeLast(2).toIntOrNull(16)) return null
        val f = body.split(',')
        if (f.size < 10 || !f[0].matches(Regex("[A-Z]{2}RMC")) || f[2] != "A" || f.getOrNull(12) == "N") return null
        fun coordinate(field: String, side: String, lat: Boolean): Double? {
            val digits = if (lat) 2 else 3
            val deg = field.take(digits).toIntOrNull() ?: return null
            val minutes = field.drop(digits).toDoubleOrNull() ?: return null
            if (!(minutes >= 0 && minutes < 60)) return null
            val value = deg + minutes / 60
            if (value !in 0.0..(if (lat) 90.0 else 180.0)) return null
            return when (side) {
                if (lat) "N" else "E" -> value
                if (lat) "S" else "W" -> -value
                else -> null
            }
        }
        return GpsSample(timeNanos, null,
            coordinate(f[3], f[4], true) ?: return null,
            coordinate(f[5], f[6], false) ?: return null,
            speedMps = f[7].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.times(1852.0 / 3600),
            headingDeg = f[8].toDoubleOrNull()?.takeIf { it in 0.0..360.0 },
            fix = FixQuality.FIX_2D, source = DataSource.NMEA)
    }
}
