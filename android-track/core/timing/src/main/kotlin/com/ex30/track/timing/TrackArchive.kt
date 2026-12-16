package com.ex30.track.timing

import java.io.File
import java.time.*

enum class Retention(val count: Int, val unit: String) {
    NEVER(0,""), DAY(1,"d"), THREE_DAYS(3,"d"), WEEK(1,"w"), TWO_WEEKS(2,"w"),
    MONTH(1,"m"), QUARTER(3,"m"), HALF_YEAR(6,"m"), YEAR(1,"y"), TWO_YEARS(2,"y");
    fun expired(modified: Long, now: ZonedDateTime): Boolean {
        val date = Instant.ofEpochMilli(modified).atZone(now.zone)
        val n = count.toLong()
        return when (unit) {
            "d" -> date.plusDays(n)
            "w" -> date.plusWeeks(n)
            "m" -> date.plusMonths(n)
            "y" -> date.plusYears(n)
            else -> return false
        } <= now
    }
}

data class Frame(val ms: Long, val lat: Double, val lon: Double, val speed: Double?, val altitude: Double?,
    val accuracy: Float, val sats: String, val accel: String, val gyro: String, val lap: Int,
    val elapsed: Long?, val delta: Long?, val grade: Double?, val lastLap: Long?, val valid: Boolean) {
    fun line() = listOf(ms,lat,lon,speed,altitude,accuracy,sats,accel,gyro,lap,elapsed,delta,grade,lastLap,valid).joinToString("|")
    companion object {
        fun parse(v: List<String>) = Frame(v[0].toLong(), v[1].toDouble(), v[2].toDouble(), v[3].toDoubleOrNull(),
            v[4].toDoubleOrNull(),v[5].toFloat(),v[6],v[7],v[8],v[9].toInt(),v[10].toLongOrNull(),
            v[11].toLongOrNull(),v[12].toDoubleOrNull(),v[13].toLongOrNull(),v[14].toBooleanStrict())
    }
}

fun RunResult.line(ms: Long) = listOf("R",ms,name,seconds,metres,rise,grade,sparse).joinToString("|")
data class Replay(val frames: List<Frame>, val runs: List<Pair<Long, RunResult>>, val laps: List<Pair<Int, Frame>>)

object TrackArchive {
    fun files(dir: File) = dir.listFiles().orEmpty().filter { it.isFile &&
        it.name.matches(Regex("[0-9]+_(learn|istanbul|korfez|sprint)_(GPS|GPS_IMU)[.]trk")) }.sortedByDescending { it.lastModified() }
    fun clean(dir: File, policy: Retention, active: File?, now: ZonedDateTime = ZonedDateTime.now()) {
        if (policy != Retention.NEVER) files(dir).filter { it != active && policy.expired(it.lastModified(),now) }.forEach { it.delete() }
    }
    // Keep the complete file on disk. Bound the map and seek index on long sessions.
    fun read(file: File): Replay {
        val frames = ArrayList<Frame>()
        val runs = mutableListOf<Pair<Long, RunResult>>()
        val laps = mutableListOf<Pair<Int, Frame>>()
        var last: Frame? = null
        var i = 0
        var stride = 1
        file.forEachLine { line ->
            val v = line.split('|')
            if (v.first()=="R") {
                runCatching { runs += v[1].toLong() to RunResult(v[2],v[3].toDouble(),v[4].toDouble(),
                    v[5].toDoubleOrNull(),v[6].toDoubleOrNull(),v[7].toBooleanStrict()) }
            } else {
                val f = runCatching { Frame.parse(v) }.getOrNull() ?: return@forEachLine
                if (f.lastLap != null && last?.lap != f.lap) laps += f.lap-1 to f
                last = f
                if (i++ % stride == 0) frames += f
                if (frames.size >= 24000) {
                    for (j in 0 until 12000) frames[j] = frames[j*2]
                    frames.subList(12000, frames.size).clear()
                    stride *= 2
                }
            }
        }
        last?.let { if (frames.lastOrNull() != it) frames += it }
        return Replay(frames,runs,laps)
    }
}
