package com.ex30.track.ui.hud

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ex30.track.hud.DeltaTone
import com.ex30.track.hud.HudColors
import com.ex30.track.hud.HudLayoutClass
import com.ex30.track.hud.HudLayouts
import com.ex30.track.hud.HudState
import com.ex30.track.hud.SectorView
import com.ex30.track.hud.TrackMapModel
import com.ex30.track.model.GpsQuality
import com.ex30.track.model.PerfColor
import com.ex30.track.timing.DeltaTrend

private val NumStyle = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
private fun col(argb: Long) = Color(argb)
private val TextMain = col(HudColors.TEXT)
private val TextDim = col(HudColors.TEXT_DIM)
private val Surface = col(HudColors.SURFACE)

/**
 * Racing HUD. Yalnızca gösterim yapar; durum [HudState] olarak dışarıdan gelir.
 * Pist modunda menü/buton yoktur. Sistem çubukları ve aracın göstergeleri gizlenmez:
 * bileşen kendisine verilen alanı kullanır.
 *
 * @param u Ölçek birimi: ekranın kısa kenarına göre hesaplanır; bütün yazı ve boşluklar bununla büyür.
 */
@Composable
fun RacingHud(
    state: HudState,
    map: TrackMapModel?,
    carPosition: Pair<Float, Float>?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        val w = maxWidth.value
        val h = maxHeight.value
        when (HudLayouts.classify(w, h)) {
            HudLayoutClass.LANDSCAPE -> {
                // Yatay telefonda yükseklik dar: ölçek yüksekliğe göre sınırlanır (h × 0.85), yoksa sol sütun taşar
                // ve en alttaki öğe (mini sektör çubuğu) kırpılırdı. Mini sektörler delta çubuğunun hemen altında.
                val u = minOf(w / 2f, h * 0.85f) / 100f
                Row(Modifier.fillMaxSize().padding((u * 3).dp), horizontalArrangement = Arrangement.spacedBy((u * 4).dp)) {
                    Column(Modifier.weight(1.15f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy((u * 2f).dp)) {
                        StatusRow(state, u)
                        LapTimeBlock(state, u)
                        DeltaBlock(state, u)
                        DeltaBar(state.deltaFraction, state.deltaTone, state.deltaScaleSeconds, u)
                        MiniSectorStrip(state.miniSectors, u)
                        SectorRow(state.sectors, u)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy((u * 2.5f).dp)) {
                        TrackMap(map, state.sectorColorsOnMap, carPosition, Modifier.weight(1f).fillMaxWidth())
                        TimesGrid(state, u)
                    }
                }
            }
            HudLayoutClass.TALL_PORTRAIT, HudLayoutClass.PORTRAIT -> {
                val u = minOf(w, h * 0.6f) / 100f
                Column(Modifier.fillMaxSize().padding((u * 3).dp), verticalArrangement = Arrangement.spacedBy((u * 2.5f).dp)) {
                    StatusRow(state, u)
                    LapTimeBlock(state, u)
                    DeltaBlock(state, u)
                    DeltaBar(state.deltaFraction, state.deltaTone, state.deltaScaleSeconds, u)
                    SectorRow(state.sectors, u)
                    MiniSectorStrip(state.miniSectors, u)
                    TimesGrid(state, u)
                    TrackMap(map, state.sectorColorsOnMap, carPosition, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Num(
    text: String,
    size: TextUnit,
    color: Color = TextMain,
    weight: FontWeight = FontWeight.SemiBold,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
) {
    Text(
        text = text, modifier = modifier, color = color, fontSize = size, fontWeight = weight,
        textAlign = align, maxLines = 1, style = NumStyle,
    )
}

@Composable
private fun Label(text: String, u: Float, color: Color = TextDim) {
    Text(text = text, color = color, fontSize = (u * 3f).sp, fontWeight = FontWeight.Medium, maxLines = 1, letterSpacing = (u * 0.15f).sp)
}

@Composable
private fun Chip(text: String, color: Color, u: Float, filled: Boolean = false) {
    Row(
        Modifier
            .clip(RoundedCornerShape((u * 1.2f).dp))
            .background(if (filled) color.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape((u * 1.2f).dp))
            .padding(horizontal = (u * 1.6f).dp, vertical = (u * 0.6f).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size((u * 1.6f).dp).clip(CircleShape).background(color))
        Spacer(Modifier.width((u * 1f).dp))
        Text(text = text, color = color, fontSize = (u * 2.8f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun StatusRow(state: HudState, u: Float) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((u * 1.5f).dp)) {
        Num(state.lapLabel, (u * 5.5f).sp, weight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        val (gpsText, gpsColor) = when (state.gpsQuality) {
            GpsQuality.GOOD -> stringResource(R.string.hud_gps_good) to col(HudColors.GREEN)
            GpsQuality.FAIR -> stringResource(R.string.hud_gps_fair) to col(HudColors.YELLOW)
            GpsQuality.POOR -> stringResource(R.string.hud_gps_poor) to col(HudColors.RED)
            GpsQuality.LOST -> stringResource(R.string.hud_gps_lost) to col(HudColors.RED)
        }
        Chip(gpsText, gpsColor, u, filled = state.gpsQuality == GpsQuality.LOST)
        if (state.recording) Chip(stringResource(R.string.hud_rec_on), col(HudColors.RED), u)
        else Chip(stringResource(R.string.hud_rec_off), TextDim, u)
        if (state.simulated) Chip(stringResource(R.string.hud_simulation), col(HudColors.YELLOW), u, filled = true)
        Row(verticalAlignment = Alignment.Bottom) {
            Num(state.speedKmh, (u * 5.5f).sp, weight = FontWeight.Bold)
            Spacer(Modifier.width((u * 0.8f).dp))
            Label(stringResource(R.string.hud_speed_unit), u)
        }
    }
}

@Composable
private fun LapTimeBlock(state: HudState, u: Float) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(R.string.hud_current_lap), u)
            if (!state.lapValid) {
                Spacer(Modifier.width((u * 2).dp))
                Chip(stringResource(R.string.hud_invalid) + " ✕", col(HudColors.RED), u, filled = true)
            }
        }
        Num(state.lapTime, (u * 15f).sp, weight = FontWeight.Bold)
    }
}

@Composable
private fun DeltaBlock(state: HudState, u: Float) {
    val deltaColor = col(HudColors.delta(state.deltaTone))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(stringResource(R.string.hud_delta) + " · " + stringResource(R.string.hud_reference) + " " + state.referenceLabel, u)
            Num(state.delta, (u * 19f).sp, color = deltaColor, weight = FontWeight.Bold)
        }
        TrendIndicator(state.trend, u)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Label(stringResource(R.string.hud_predicted), u)
        Spacer(Modifier.width((u * 2).dp))
        Num(state.predicted, (u * 6f).sp, color = TextDim)
    }
}

@Composable
private fun TrendIndicator(trend: DeltaTrend, u: Float) {
    val (arrow, label, color) = when (trend) {
        DeltaTrend.GAINING -> Triple("▼", stringResource(R.string.hud_trend_gaining), col(HudColors.GREEN))
        DeltaTrend.LOSING -> Triple("▲", stringResource(R.string.hud_trend_losing), col(HudColors.RED))
        DeltaTrend.STEADY -> Triple("■", stringResource(R.string.hud_trend_steady), col(HudColors.NEUTRAL))
        DeltaTrend.UNKNOWN -> Triple("—", "", TextDim)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width((u * 22).dp)) {
        Text(text = arrow, color = color, fontSize = (u * 10f).sp, maxLines = 1)
        Label(label, u, color)
    }
}

/**
 * Ortası sıfır yatay delta çubuğu: kazanç sağa yeşil, kayıp sola kırmızı.
 * Animasyon 90 ms doğrusal: akıcı ama gecikmesiz.
 */
@Composable
private fun DeltaBar(fraction: Float?, tone: DeltaTone, scaleSeconds: Double, u: Float) {
    val animated by animateFloatAsState(fraction ?: 0f, tween(90, easing = LinearEasing), label = "delta")
    val fill = col(HudColors.delta(tone))
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height((u * 7f).dp)) {
            val r = CornerRadius(size.height * 0.2f)
            drawRoundRect(color = Surface, cornerRadius = r)
            val cx = size.width / 2f
            if (fraction != null) {
                val wFill = animated * cx
                if (wFill >= 0f) drawRect(fill, topLeft = Offset(cx, 0f), size = Size(wFill, size.height))
                else drawRect(fill, topLeft = Offset(cx + wFill, 0f), size = Size(-wFill, size.height))
            }
            for (k in listOf(-0.5f, 0.5f)) {
                val x = cx + k * cx
                drawLine(TextDim.copy(alpha = 0.5f), Offset(x, size.height * 0.7f), Offset(x, size.height), strokeWidth = 2f)
            }
            drawLine(TextMain, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 4f)
        }
        Row(Modifier.fillMaxWidth()) {
            val s = if (scaleSeconds < 1) "%.1f".format(java.util.Locale.ROOT, scaleSeconds) else scaleSeconds.toInt().toString()
            Num("+$s", (u * 3f).sp, color = col(HudColors.RED))
            Spacer(Modifier.weight(1f))
            Label(stringResource(R.string.hud_scale, s), u)
            Spacer(Modifier.weight(1f))
            Num("−$s", (u * 3f).sp, color = col(HudColors.GREEN))
        }
    }
}

@Composable
private fun SectorRow(sectors: List<SectorView>, u: Float) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((u * 1.5f).dp)) {
        for (s in sectors) SectorCard(s, u, Modifier.weight(1f))
    }
}

/** Formula tarzı sektör kartı: renk şeridi + simge + süre + referans farkı. */
@Composable
private fun SectorCard(v: SectorView, u: Float, modifier: Modifier) {
    val c = col(HudColors.perf(v.color))
    val shape = RoundedCornerShape((u * 1.5f).dp)
    Column(modifier.clip(shape).background(Surface).border(1.dp, c.copy(alpha = 0.55f), shape)) {
        Box(Modifier.fillMaxWidth().height((u * 1.4f).dp).background(c))
        Column(Modifier.padding(horizontal = (u * 1.8f).dp, vertical = (u * 1.2f).dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Num(v.label, (u * 3.6f).sp, color = TextDim)
                Spacer(Modifier.weight(1f))
                Text(text = v.symbol, color = c, fontSize = (u * 3.6f).sp, maxLines = 1)
            }
            Num(v.time, (u * 5.6f).sp, weight = FontWeight.Bold)
            val diffColor = when {
                v.diff.startsWith("−") -> col(HudColors.GREEN)
                v.diff.startsWith("+") -> col(HudColors.RED)
                else -> TextDim
            }
            Num(v.diff, (u * 3.8f).sp, color = diffColor)
        }
    }
}

@Composable
private fun MiniSectorStrip(minis: List<PerfColor>, u: Float) {
    if (minis.isEmpty()) return
    Row(Modifier.fillMaxWidth().height((u * 2f).dp)) {
        for (m in minis) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 1.dp).background(col(HudColors.perf(m))))
        }
    }
}

@Composable
private fun TimesGrid(state: HudState, u: Float) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((u * 1.5f).dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((u * 1.5f).dp)) {
            TimeCell(stringResource(R.string.hud_pb), state.personalBest, col(HudColors.PURPLE), u, Modifier.weight(1f))
            TimeCell(stringResource(R.string.hud_sb), state.sessionBest, col(HudColors.GREEN), u, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((u * 1.5f).dp)) {
            TimeCell(
                stringResource(R.string.hud_last) + if (!state.lastLapValid && state.lastLap != "—") " ✕" else "",
                state.lastLap, if (state.lastLapValid) TextDim else col(HudColors.RED), u, Modifier.weight(1f),
            )
            TimeCell(stringResource(R.string.hud_optimal), state.optimal, TextDim, u, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TimeCell(label: String, value: String, accent: Color, u: Float, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape((u * 1.2f).dp)).background(Surface).padding(horizontal = (u * 2f).dp, vertical = (u * 1.2f).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width((u * 0.8f).dp).height((u * 6f).dp).background(accent))
        Spacer(Modifier.width((u * 1.5f).dp))
        Column {
            Label(label, u)
            Num(value, (u * 5f).sp)
        }
    }
}

/** Pist haritası: sektörler kendi performans renkleriyle, araç beyaz nokta. */
@Composable
private fun TrackMap(map: TrackMapModel?, sectorColors: List<PerfColor>, car: Pair<Float, Float>?, modifier: Modifier) {
    Canvas(modifier) {
        if (map == null || map.size < 2) return@Canvas
        val pad = 0.06f
        val s = minOf(size.width, size.height) * (1 - 2 * pad)
        val ox = (size.width - s) / 2f
        val oy = (size.height - s) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)
        val stroke = minOf(size.width, size.height) * 0.022f
        for (i in 0 until map.size) {
            val j = (i + 1) % map.size
            val sector = map.sectorOfPoint[i]
            val c = col(HudColors.perf(sectorColors.getOrNull(sector) ?: PerfColor.GRAY))
            drawLine(c, p(map.xs[i], map.ys[i]), p(map.xs[j], map.ys[j]), strokeWidth = stroke, cap = StrokeCap.Round)
        }
        val sf = map.startFinish
        drawCircle(Color.White, radius = stroke * 0.9f, center = p(sf.first, sf.second))
        drawCircle(Color.Black, radius = stroke * 0.45f, center = p(sf.first, sf.second))
        if (car != null) {
            drawCircle(Color.Black, radius = stroke * 1.5f, center = p(car.first, car.second))
            drawCircle(Color.White, radius = stroke * 1.1f, center = p(car.first, car.second))
        }
    }
}
