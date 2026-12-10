package com.ex30.track.hud

import com.ex30.track.model.PerfColor

/** Tasarım dilindeki renkler (ARGB). Renkler her zaman sayı ve simgeyle birlikte kullanılır. */
object HudColors {
    const val BACKGROUND = 0xFF000000L // OLED siyah
    const val SURFACE = 0xFF0E0E10L
    const val TEXT = 0xFFF2F2F7L
    const val TEXT_DIM = 0xFF8E8E93L
    const val PURPLE = 0xFFBF5AF2L
    const val GREEN = 0xFF30D158L
    const val YELLOW = 0xFFFFD60AL
    const val GRAY = 0xFF636366L
    const val RED = 0xFFFF453AL
    const val NEUTRAL = 0xFFE5E5EAL

    fun perf(c: PerfColor): Long = when (c) {
        PerfColor.PURPLE -> PURPLE
        PerfColor.GREEN -> GREEN
        PerfColor.YELLOW -> YELLOW
        PerfColor.GRAY -> GRAY
        PerfColor.RED -> RED
    }

    fun delta(t: DeltaTone): Long = when (t) {
        DeltaTone.GAIN -> GREEN
        DeltaTone.LOSS -> RED
        DeltaTone.NEUTRAL -> NEUTRAL
        DeltaTone.NONE -> TEXT_DIM
    }
}

/** Renk körlüğüne karşı her performans renginin bir simgesi de vardır. */
object HudSymbols {
    fun perf(c: PerfColor): String = when (c) {
        PerfColor.PURPLE -> "★"   // tüm zamanların en iyisi
        PerfColor.GREEN -> "▲"    // seansın en iyisi
        PerfColor.YELLOW -> "●"   // daha yavaş
        PerfColor.GRAY -> "○"     // tamamlanmadı
        PerfColor.RED -> "✕"      // geçersiz
    }
}

/** Ekran sınıfı: EX30 dikey orta ekran, telefon dikey, yatay. */
enum class HudLayoutClass { TALL_PORTRAIT, PORTRAIT, LANDSCAPE }

object HudLayouts {
    /** dp cinsinden genişlik/yükseklik. EX30 orta ekranı ~ 0.6 en/boy oranında dikeydir. */
    fun classify(widthDp: Float, heightDp: Float): HudLayoutClass = when {
        widthDp > heightDp -> HudLayoutClass.LANDSCAPE
        widthDp >= 600f -> HudLayoutClass.TALL_PORTRAIT
        else -> HudLayoutClass.PORTRAIT
    }
}
