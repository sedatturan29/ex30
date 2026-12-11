package com.ex30.track.model

/** Verinin nereden geldiği. Simülasyon verisi her zaman SIMULATION olarak işaretlenir. */
enum class DataSource { SIMULATION, DRAGY_PRO, PHONE_GPS, REMOTE_PHONE, NMEA }

enum class FixQuality { NONE, FIX_2D, FIX_3D, DGPS }

/**
 * Tek bir GPS örneği.
 *
 * @property timeNanos Zamanlamada kullanılan monotonik saat (Android'de elapsedRealtimeNanos ya da
 *   doğrulanmış GPS zamanından türetilmiş monotonik değer). Sistem saati değişse de geri gitmez.
 * @property gpsEpochMillis Doğrulanmış GPS UTC zamanı; bilinmiyorsa null. Yalnızca kayıt/eşleştirme için.
 */
data class GpsSample(
    val timeNanos: Long,
    val gpsEpochMillis: Long?,
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double? = null,
    val speedMps: Double? = null,
    val headingDeg: Double? = null,
    val fix: FixQuality = FixQuality.FIX_3D,
    val satellites: Int? = null,
    val hdop: Double? = null,
    val source: DataSource,
) {
    val position: LatLon get() = LatLon(latitude, longitude)
}

/** IMU örneği (g cinsinden). Kaynak desteklemiyorsa hiç üretilmez; tahmin edilmez. */
data class ImuSample(
    val timeNanos: Long,
    val longitudinalG: Double,
    val lateralG: Double,
    val verticalG: Double,
    val source: DataSource,
)

/** Kullanıcıya gösterilen GPS kalitesi. */
enum class GpsQuality { GOOD, FAIR, POOR, LOST }

object GpsQualityRules {
    fun classify(sample: GpsSample?, sinceLastSampleSec: Double?, maxGapSec: Double): GpsQuality {
        if (sample == null || sinceLastSampleSec == null || sinceLastSampleSec > maxGapSec) return GpsQuality.LOST
        if (sample.fix == FixQuality.NONE) return GpsQuality.LOST
        if (sample.fix == FixQuality.FIX_2D) return GpsQuality.POOR
        val hdop = sample.hdop ?: return GpsQuality.FAIR
        val sats = sample.satellites ?: 0
        return when {
            hdop <= 1.2 && sats >= 10 -> GpsQuality.GOOD
            hdop <= 2.5 -> GpsQuality.FAIR
            else -> GpsQuality.POOR
        }
    }
}
