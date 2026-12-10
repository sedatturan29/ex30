package com.ex30.track.model

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

/** WGS84 enlem/boylam (derece). */
data class LatLon(val lat: Double, val lon: Double)

/** Yerel düzlemde metre cinsinden nokta/vektör (x = doğu, y = kuzey). */
data class Vec2(val x: Double, val y: Double) {
    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(k: Double) = Vec2(x * k, y * k)
    infix fun dot(o: Vec2) = x * o.x + y * o.y
    infix fun cross(o: Vec2) = x * o.y - y * o.x
    val length: Double get() = hypot(x, y)

    /** Pusula yönü (0 = kuzey, saat yönünde derece). */
    val headingDeg: Double get() = ((atan2(x, y) * 180.0 / PI) + 360.0) % 360.0
}

/**
 * Pist ölçeğinde (birkaç km) yeterli doğrulukta eşdikdörtgen yerel izdüşüm.
 * Tek bir başlangıç noktası çevresinde enlem/boylamı metreye çevirir.
 */
class LocalProjection(val origin: LatLon) {
    private val cosLat = cos(origin.lat * PI / 180.0)

    fun toLocal(p: LatLon): Vec2 = Vec2(
        x = (p.lon - origin.lon) * PI / 180.0 * EARTH_RADIUS_M * cosLat,
        y = (p.lat - origin.lat) * PI / 180.0 * EARTH_RADIUS_M,
    )

    fun toLatLon(v: Vec2): LatLon = LatLon(
        lat = origin.lat + v.y / EARTH_RADIUS_M * 180.0 / PI,
        lon = origin.lon + v.x / (EARTH_RADIUS_M * cosLat) * 180.0 / PI,
    )

    companion object {
        const val EARTH_RADIUS_M = 6_371_008.8
    }
}

/** İki pusula yönü arasındaki en küçük fark (0..180 derece). */
fun headingDifferenceDeg(a: Double, b: Double): Double {
    val d = ((a - b) % 360.0 + 360.0) % 360.0
    return if (d > 180.0) 360.0 - d else d
}
