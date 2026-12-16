package com.ex30.track.timing

import kotlin.math.*

enum class Signal { LOST, INACCURATE, WARMING, SPARSE, READY }

fun signal(ageMs: Long, accuracy: Float, hz: Double?, speed: Double?): Signal = when {
    ageMs !in 0..2500 -> Signal.LOST
    accuracy !in 0f..15f -> Signal.INACCURATE
    hz == null || hz <= 0 -> Signal.WARMING
    hz < 1.0 || (speed ?: 0.0) / hz > 10 -> Signal.SPARSE
    else -> Signal.READY
}

data class RunResult(val name: String, val seconds: Double, val metres: Double,
                     val rise: Double?, val grade: Double?, val sparse: Boolean)

/** Created exclusively by a manually armed performance recording. */
class Performance {
    private data class Point(val t: Double, val v: Double, val d: Double, val z: Double?, val poor: Int)
    private var last: Point? = null
    private var launch: Point? = null
    private var rolling: Point? = null
    private var braking: Point? = null
    private var hundred = false
    private var stopped = false
    private var distance = 0.0
    var grade: Double? = null
        private set
    private val profile = ArrayDeque<Point>()

    fun interrupt() {
        last = null; launch = null; rolling = null; braking = null; stopped = false
        profile.clear(); grade = null
    }

    fun add(ns: Long, speed: Double?, altitude: Double?): List<RunResult> {
        if (speed == null || !speed.isFinite() || speed !in 0.0..120.0) {
            interrupt(); return emptyList()
        }
        val t = ns / 1e9
        if (last != null && t <= last!!.t) return emptyList()
        if (last != null && t - last!!.t > 2.5) interrupt()
        val a = last
        val dt = if (a == null) 0.0 else t - a.t
        val step = ((a?.v ?: speed) + speed) * dt / 2
        distance += step
        val b = Point(t, speed, distance, altitude?.takeIf { it.isFinite() },
            (a?.poor ?: 0) + if (dt > 0.25 || step > 10) 1 else 0)
        last = b
        if (b.z == null) { profile.clear(); grade = null }
        else {
            if (profile.isEmpty() || b.d - profile.last().d >= 1) profile.addLast(b)
            while (profile.size > 1 && b.d - profile[1].d >= 100) profile.removeFirst()
            val first = profile.first()
            grade = if (b.d - first.d >= 50) (b.z - first.z!!) * 100 / (b.d - first.d) else null
        }
        if (a == null) { stopped = speed <= 0.5; return emptyList() }
        val results = mutableListOf<RunResult>()
        fun point(f: Double): Point {
            val z = if (a.z != null && b.z != null) a.z + (b.z - a.z)*f else null
            return Point(a.t + dt*f, a.v + (b.v-a.v)*f,
                a.d + dt*f*(a.v + (b.v-a.v)*f/2), z, if (f < 1) a.poor else b.poor)
        }
        fun crossing(v: Double) = point((v-a.v)/(b.v-a.v))
        fun finish(name: String, start: Point, end: Point) {
            val d = end.d - start.d
            val rise = if (end.z != null && start.z != null) end.z - start.z else null
            results += RunResult(name, end.t-start.t, d, rise,
                if (rise != null && d >= 20) rise*100/d else null, b.poor > start.poor)
        }
        val v100 = 100/3.6
        val v200 = 200/3.6
        if (stopped && speed > 0.5) { launch = a; hundred = false; stopped = false }
        if (a.v < v100 && speed >= v100) {
            val p = crossing(v100)
            rolling = p; braking = null
            if (!hundred) launch?.let { finish("0–100", it, p); hundred = true }
        }
        if (a.v < v200 && speed >= v200) {
            rolling?.let { finish("100–200", it, crossing(v200)) }
            rolling = null
        }
        if (a.v >= v100 && speed < v100) { braking = crossing(v100); rolling = null }
        launch?.let { start ->
            if (b.d-start.d >= 400) {
                var lo = 0.0; var hi = 1.0
                repeat(30) { val mid = (lo+hi)/2; if (point(mid).d-start.d < 400) lo=mid else hi=mid }
                finish("400 m", start, point(hi)); launch = null
            }
        }
        if (speed <= 0.5) {
            braking?.let { finish("100–0", it, crossing(0.5)) }
            braking = null; launch = null; stopped = true
        }
        return results
    }
}
