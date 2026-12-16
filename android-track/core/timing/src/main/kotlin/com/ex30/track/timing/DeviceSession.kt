package com.ex30.track.timing

import com.ex30.track.model.*

/** Learns one closed circuit in memory, then uses the normal lap engine. */
class DeviceSession(
    private val miniSectors: Int = 20,
    private val reference: ReferenceChoice = ReferenceChoice.SessionBest,
    layout: TrackLayout? = null,
) {
    companion object {
        const val GAP_NS = 2_500_000_000L // allow ordinary 1 Hz receivers
    }

    var engine: SessionEngine? = layout?.let {
        SessionEngine(it, "gps", RecordBook(), TimingConfig(maxGapNanos = GAP_NS, miniSectorCount = miniSectors), reference)
    }
        private set
    var last: GpsSample? = null
        private set
    private var projection: LocalProjection? = null
    private val points = mutableListOf<Vec2>()
    private var motionAnchor: GpsSample? = null
    private var anchorAccuracy = 0f

    // Some AAOS receivers supply positions without Doppler speed. Require movement
    // beyond both accuracy radii over a usable interval before learning a line.
    private fun moving(s: GpsSample, accuracy: Float): Boolean {
        s.speedMps?.let { motionAnchor = null; return it >= 3.0 }
        val a = motionAnchor
        val dt = if (a == null) 0L else s.timeNanos - a.timeNanos
        if (a != null && dt < 1_000_000_000L) return false
        motionAnchor = s
        val uncertainty = anchorAccuracy + accuracy
        anchorAccuracy = accuracy
        if (a == null || dt > GAP_NS) return false
        val distance = LocalProjection(a.position).toLocal(s.position).length
        return distance > uncertainty && distance / (dt / 1e9) in 3.0..100.0
    }

    private var started = 0L
    private var leftStart = false
    val learning get() = points.isNotEmpty()

    fun accept(s: GpsSample, accuracyM: Float, now: Long) {
        if (s.source != DataSource.PHONE_GPS || s.fix == FixQuality.NONE ||
            accuracyM !in 0f..15f || now - s.timeNanos !in 0L..GAP_NS) return
        val prev = last
        if (prev != null && prev.timeNanos >= s.timeNanos) return
        last = s
        engine?.let { it.onSample(s); return }
        if (prev == null || s.timeNanos - prev.timeNanos > GAP_NS || points.size >= 6000) {
            points.clear()
            motionAnchor = null
            leftStart = false
        }
        if (points.isEmpty()) {
            if (!moving(s, accuracyM)) return
            motionAnchor = null
            projection = LocalProjection(s.position)
            started = s.timeNanos
            points += Vec2(0.0, 0.0)
            return
        }
        val geo = projection!!
        val p = geo.toLocal(s.position)
        if (p.length > 100) leftStart = true
        if (leftStart && points.size >= 6 && s.timeNanos - started >= 20_000_000_000L) {
            val before = geo.toLocal(prev!!.position)
            val forward = points[1]
            val normal = Vec2(-forward.y, forward.x) * (20.0 / forward.length)
            val origin = points.first()
            if (((p - before) dot forward) > 0 &&
                LineCrossing.fraction(before, p, origin - normal, origin + normal) != null) {
                val area = points.zipWithNext().sumOf { (a, b) -> a cross b }
                val layout = TrackLayout(
                    "device", "learned", "GPS", points.map(geo::toLatLon),
                    Gate(geo.toLatLon(origin - normal), geo.toLatLon(origin + normal)),
                    emptyList(),
                    if (area < 0) TrackDirection.CLOCKWISE else TrackDirection.COUNTER_CLOCKWISE,
                    provenance = Provenance.USER_DEFINED,
                )
                engine = SessionEngine(layout, "gps", RecordBook(),
                    TimingConfig(maxGapNanos = GAP_NS, miniSectorCount = miniSectors), reference
                ).also {
                    it.onSample(prev)
                    it.onSample(s)
                }
                points.clear()
                return
            }
        }
        if ((p - points.last()).length >= 8.0) points += p
    }
}
