package com.ex30.track.sim

import com.ex30.track.model.DataSource
import com.ex30.track.model.FixQuality
import com.ex30.track.model.GpsSample
import com.ex30.track.model.TrackLayout
import com.ex30.track.timing.TrackGeometry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * SİMÜLASYON veri kaynağı: sanal bir araç pistte tur atar ve 25 Hz GPS örnekleri üretir.
 * Tüm örnekler DataSource.SIMULATION ile işaretlidir. Deterministiktir (aynı seed → aynı veri).
 *
 * Sürücü her tur ve her sektörde biraz farklı hızlanır (seed'li rastgele + ilk turlarda öğrenme),
 * böylece mor/yeşil/sarı sektörler ve değişen delta oluşur.
 */
class SimulatedGpsSource(
    layout: TrackLayout,
    seed: Long = 30L,
    val rateHz: Int = 25,
    private val startNanos: Long = 0L,
    /** Başlangıç/bitişten bu kadar metre önce başlar (out lap). */
    startBeforeLineM: Double = 400.0,
    private val sectorSpread: Double = 0.012,
    /** Bu zaman aralıklarında örnek üretilmez (GPS kaybı senaryosu). */
    private val dropouts: List<LongRange> = emptyList(),
    private val positionNoiseM: Double = 0.3,
) {
    private val geometry = TrackGeometry(layout)
    private val rnd = Random(seed)
    private val dtNanos = 1_000_000_000L / rateHz
    private val sfDistance = geometry.projectOnSegment(
        (geometry.toLocal(layout.startFinish.a) + geometry.toLocal(layout.startFinish.b)) * 0.5,
        nearest(layout),
    ).distanceM
    private val profile: DoubleArray = buildSpeedProfile()
    private val profileStep = geometry.lengthM / profile.size

    private var s = sfDistance - startBeforeLineM // kesintisiz pist mesafesi
    private var tick = 0L
    private var lapFactors = DoubleArray(layout.sectorCount) { 1.0 }
    private var currentLapIndex = Int.MIN_VALUE

    val trackLengthM: Double get() = geometry.lengthM

    /** Bir sonraki örnek; GPS kaybı aralığındaysa null (zaman yine ilerler). */
    fun next(): GpsSample? {
        val t = startNanos + tick * dtNanos
        tick++
        val lapIdx = kotlin.math.floor((s - sfDistance) / geometry.lengthM).toInt()
        if (lapIdx != currentLapIndex) { currentLapIndex = lapIdx; rollLapFactors(lapIdx) }
        val lapDist = geometry.wrap(s - sfDistance)
        val sector = min(lapFactors.size - 1, (lapDist / geometry.lengthM * lapFactors.size).toInt())
        val v = speedAt(s) * lapFactors[sector]
        val pos = geometry.pointAt(s)
        val heading = geometry.forwardAt(s).headingDeg
        s += v * dtNanos / 1e9
        if (dropouts.any { t in it }) return null
        val noisy = pos + com.ex30.track.model.Vec2(gauss() * positionNoiseM, gauss() * positionNoiseM)
        val ll = geometry.projection.toLatLon(noisy)
        return GpsSample(
            timeNanos = t,
            gpsEpochMillis = null, // simülasyon: GPS UTC zamanı yok
            latitude = ll.lat, longitude = ll.lon,
            altitudeM = 100.0 + 5.0 * kotlin.math.sin(lapDist / geometry.lengthM * 2 * Math.PI),
            speedMps = v + gauss() * 0.1,
            headingDeg = heading,
            fix = FixQuality.FIX_3D,
            satellites = 18,
            hdop = 0.7,
            source = DataSource.SIMULATION,
        )
    }

    private fun rollLapFactors(lap: Int) {
        // Out lap yavaş; sonraki turlarda sürücü ısınır ve tutarlılık artar
        val base = if (lap < 0) 0.75 else 1.0 - 0.02 / (1 + max(0, lap))
        lapFactors = DoubleArray(lapFactors.size) { base * (1.0 + gauss() * sectorSpread) }
    }

    private fun speedAt(dist: Double): Double {
        val x = geometry.wrap(dist) / profileStep
        val i = x.toInt() % profile.size
        val j = (i + 1) % profile.size
        val f = x - x.toInt()
        return profile[i] * (1 - f) + profile[j] * f
    }

    /** Eğriliğe göre köşe hızı, ardından hızlanma/frenleme sınırları (ileri ve geri geçiş). */
    private fun buildSpeedProfile(): DoubleArray {
        val n = max(200, (geometry.lengthM / 2.0).toInt())
        val step = geometry.lengthM / n
        val vMax = 52.0; val aLat = 11.0; val aAcc = 4.0; val aBrk = 9.0
        val v = DoubleArray(n) { i ->
            val d = i * step
            val h0 = geometry.forwardAt(d - 12.0).headingDeg
            val h1 = geometry.forwardAt(d + 12.0).headingDeg
            var dh = abs(h1 - h0); if (dh > 180) dh = 360 - dh
            val k = Math.toRadians(dh) / 24.0
            if (k < 1e-4) vMax else min(vMax, sqrt(aLat / k))
        }
        repeat(2) {
            for (i in 1 until 2 * n) { val a = (i - 1) % n; val b = i % n; v[b] = min(v[b], sqrt(v[a] * v[a] + 2 * aAcc * step)) }
            for (i in 2 * n - 2 downTo 0) { val a = (i + 1) % n; val b = i % n; v[b] = min(v[b], sqrt(v[a] * v[a] + 2 * aBrk * step)) }
        }
        return v
    }

    private fun gauss(): Double {
        var u = 0.0; var w = 0.0
        while (u == 0.0) u = rnd.nextDouble()
        while (w == 0.0) w = rnd.nextDouble()
        return sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * w)
    }

    private fun nearest(layout: TrackLayout): Int {
        val mid = (geometry.toLocal(layout.startFinish.a) + geometry.toLocal(layout.startFinish.b)) * 0.5
        return (0 until geometry.segmentCount).minBy { geometry.projectOnSegment(mid, it).lateralM }
    }
}
