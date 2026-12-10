package com.ex30.track.hud

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** HUD sayı biçimleri. Değer yoksa her zaman tek bir çizgi gösterilir; uydurulmuş sayı yoktur. */
object HudFormat {
    const val DASH = "—"
    const val MINUS = "−" // U+2212: tablo rakamlarıyla aynı genişlikte

    /** 83.456 sn → "1:23.456"; 38.2 sn → "38.200". */
    fun lapTime(nanos: Long?): String {
        if (nanos == null || nanos < 0) return DASH
        val ms = (nanos / 1_000_000.0).roundToLong()
        val minutes = ms / 60_000
        val sec = (ms % 60_000) / 1000
        val milli = ms % 1000
        return if (minutes > 0) "%d:%02d.%03d".format(Locale.ROOT, minutes, sec, milli) else "%d.%03d".format(Locale.ROOT, sec, milli)
    }

    /** −0.428 / +0.312; sıfır "±0.000". */
    fun delta(nanos: Long?, decimals: Int = 3): String {
        if (nanos == null) return DASH
        val ms = (nanos / 1_000_000.0).roundToLong()
        val sign = when { ms < 0 -> MINUS; ms > 0 -> "+"; else -> "±" }
        val v = abs(ms) / 1000.0
        return sign + String.format(Locale.ROOT, "%.${decimals}f", v)
    }

    /** Tahmini tur: kesin olmadığını belirtmek için "~" ile. */
    fun predicted(nanos: Long?): String = if (nanos == null) DASH else "~" + lapTime(nanos)

    fun speedKmh(mps: Double?): String = if (mps == null) DASH else "%d".format(Locale.ROOT, (mps * 3.6).roundToLong())
}
