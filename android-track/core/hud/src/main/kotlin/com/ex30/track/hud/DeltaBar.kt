package com.ex30.track.hud

import kotlin.math.abs

enum class DeltaScale(val seconds: Double) { S0_5(0.5), S1(1.0), S2(2.0), S5(5.0) }

/** Delta rengi: kazanç yeşil, kayıp kırmızı, sıfıra yakın nötr. */
enum class DeltaTone { GAIN, LOSS, NEUTRAL, NONE }

object DeltaTones {
    const val NEUTRAL_BAND_NANOS = 50_000_000L // ±0.050 sn

    fun of(deltaNanos: Long?): DeltaTone = when {
        deltaNanos == null -> DeltaTone.NONE
        abs(deltaNanos) <= NEUTRAL_BAND_NANOS -> DeltaTone.NEUTRAL
        deltaNanos < 0 -> DeltaTone.GAIN
        else -> DeltaTone.LOSS
    }
}

/**
 * Ortası sıfır olan yatay delta çubuğu.
 * fraction: −1..+1. Pozitif = zaman KAZANILDI (çubuk sağa, yeşil); negatif = kaybedildi (sola, kırmızı).
 * Yani fraction = −delta / ölçek.
 */
class DeltaBarModel(private var fixed: DeltaScale? = null) {
    var scale: DeltaScale = fixed ?: DeltaScale.S1
        private set
    private var belowSinceNanos: Long? = null

    fun setFixedScale(s: DeltaScale?) { fixed = s; if (s != null) scale = s }

    /**
     * Otomatik ölçek: delta ölçeğin %90'ını aşınca hemen büyür; 3 sn boyunca bir küçük ölçeğin
     * %60'ının altında kalırsa küçülür (titremeyi önleyen histerezis).
     */
    fun fraction(deltaNanos: Long?, nowNanos: Long): Float? {
        if (deltaNanos == null) return null
        val d = abs(deltaNanos) / 1e9
        if (fixed == null) {
            val entries = DeltaScale.entries
            while (d > scale.seconds * 0.9 && scale.ordinal < entries.size - 1) { scale = entries[scale.ordinal + 1]; belowSinceNanos = null }
            val smaller = entries.getOrNull(scale.ordinal - 1)
            if (smaller != null && d < smaller.seconds * 0.6) {
                val since = belowSinceNanos ?: nowNanos.also { belowSinceNanos = it }
                if (nowNanos - since >= 3_000_000_000L) { scale = smaller; belowSinceNanos = null }
            } else belowSinceNanos = null
        }
        return (-deltaNanos / 1e9 / scale.seconds).coerceIn(-1.0, 1.0).toFloat()
    }
}
