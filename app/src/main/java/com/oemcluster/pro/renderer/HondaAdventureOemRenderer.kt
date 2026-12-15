package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class AfricaTwinTheme { GOLD, SILVER, BRONZE }

internal fun africaTwinThemeFor(subMode: String, subModeIndex: Int): AfricaTwinTheme {
    val s = subMode.lowercase()
    return when {
        s.contains("gold") || s.contains("tour") -> AfricaTwinTheme.GOLD
        s.contains("silver") || s.contains("sport") || s.contains("urban") -> AfricaTwinTheme.SILVER
        s.contains("bronze") || s.contains("gravel") || s.contains("off") -> AfricaTwinTheme.BRONZE
        else -> AfricaTwinTheme.entries[subModeIndex.mod(AfricaTwinTheme.entries.size)]
    }
}

private val AT_BG = Color(0xFF090D14)
private val AT_PANEL = Color(0xFF121823)
private val AT_BEZEL = Color(0xFF1F2735)
private val AT_LCD_BG = Color(0xFF05080D)
private val AT_GOLD = Color(0xFFFFC107)
private val AT_SILVER = Color(0xFF00C2FF)
private val AT_BRONZE = Color(0xFFFF7A2F)
private val AT_HRC_RED = Color(0xFFE60012)
private val AT_INK = Color(0xFFF5F8FC)
private val AT_DIM = Color(0xFF8C97A8)

/**
 * 1:1 Honda Africa Twin CRF1100L / Transalp 750 / NT1100 (6.5" Üst TFT + Alt Negatif LCD).
 * GOLD (Touring tam telemetri), SILVER (Dengeli yol) ve BRONZE (Off-Road sade) temaları.
 */
internal fun DrawScope.drawHondaAfricaTwinOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val theme = africaTwinThemeFor(ctx.subMode, ctx.subModeIndex)
    val accent = when (theme) {
        AfricaTwinTheme.GOLD -> AT_GOLD
        AfricaTwinTheme.SILVER -> AT_SILVER
        AfricaTwinTheme.BRONZE -> AT_BRONZE
    }

    // Dış gövde + üst 6.5" TFT bölümü
    drawRect(AT_BG, Offset.Zero, Size(w, h))
    val tftX = w * 0.025f
    val tftY = h * 0.028f
    val tftW = w * 0.950f
    val tftH = h * 0.625f
    drawRoundRect(Color(0xFF0C111A), Offset(tftX, tftY), Size(tftW, tftH), CornerRadius(h * 0.018f))
    drawRoundRect(AT_BEZEL, Offset(tftX, tftY), Size(tftW, tftH), CornerRadius(h * 0.018f), style = Stroke(h * 0.004f))

    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(AT_HRC_RED.copy(alpha = 0.25f), Offset(tftX, tftY), Size(tftW, h * 0.055f))
    }

    // Üst şerit: Sürüş modu + Tema rozeti + Saat + Motor sıcaklığı
    val modeName = when (theme) {
        AfricaTwinTheme.GOLD -> "TOUR // GOLD"
        AfricaTwinTheme.SILVER -> "URBAN // SILVER"
        AfricaTwinTheme.BRONZE -> "GRAVEL // BRONZE"
    }
    drawRoundRect(accent, Offset(tftX + w * 0.02f, tftY + h * 0.025f), Size(w * 0.18f, h * 0.052f), CornerRadius(h * 0.008f))
    gText(modeName, tftX + w * 0.11f, tftY + h * 0.060f, h * 0.024f, Color.Black, Paint.Align.CENTER, ctx.type.label, true)
    gText("HONDA CRF1100L", w * 0.48f, tftY + h * 0.060f, h * 0.027f, AT_INK, Paint.Align.CENTER, ctx.type.label, true)
    gText(
        "${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}",
        tftX + tftW - w * 0.022f,
        tftY + h * 0.060f,
        h * 0.028f,
        AT_INK,
        Paint.Align.RIGHT,
        ctx.type.digits,
        true
    )

    // 6.5" Üst TFT Devir Barı (0..10 x1000 RPM)
    val rpmX = tftX + w * 0.025f
    val rpmY = tftY + h * 0.112f
    val rpmW = tftW - w * 0.050f
    val rpmH = h * 0.095f
    val rpmSegs = 36
    val gap = w * 0.0045f
    val segW = (rpmW - gap * (rpmSegs - 1)) / rpmSegs
    for (i in 0 until rpmSegs) {
        val ratio = i.toFloat() / (rpmSegs - 1)
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> AT_HRC_RED.copy(alpha = 0.28f)
            !lit -> Color(0xFF202938)
            inRed -> AT_HRC_RED
            ratio >= 0.78f -> AT_GOLD
            else -> accent
        }
        val barTopOffset = if (ratio < 0.25f) (0.25f - ratio) * h * 0.04f else 0f
        drawRect(col, Offset(rpmX + i * (segW + gap), rpmY + barTopOffset), Size(segW, rpmH - barTopOffset))
    }
    for (k in 0..9) {
        val kx = rpmX + (k / 9f) * rpmW
        gText("$k", kx, rpmY + rpmH + h * 0.036f, h * 0.025f, if (k >= 8) AT_HRC_RED else AT_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    }

    // Tema Bazlı Orta Bölge
    val midY = tftY + h * 0.295f
    val midH = h * 0.295f
    when (theme) {
        AfricaTwinTheme.GOLD -> {
            // Sol kart: Honda P / EB / T / W Elektronik Matrisi
            drawRoundRect(AT_PANEL, Offset(rpmX, midY), Size(w * 0.42f, midH), CornerRadius(h * 0.012f))
            gText("HSTC / WHEELIE / EB", rpmX + w * 0.018f, midY + h * 0.042f, h * 0.022f, accent, Paint.Align.LEFT, ctx.type.label, true)
            val cols = listOf(
                "P" to "1",
                "EB" to "2",
                "T" to if (t.isTcLampFlashing()) "ACT" else "3",
                "W" to "2"
            )
            cols.forEachIndexed { idx, (k, v) ->
                val cx = rpmX + w * 0.055f + idx * w * 0.095f
                gText(k, cx, midY + h * 0.115f, h * 0.026f, AT_DIM, Paint.Align.CENTER, ctx.type.label, true)
                drawRoundRect(Color(0xFF1D2736), Offset(cx - w * 0.036f, midY + h * 0.140f), Size(w * 0.072f, h * 0.110f), CornerRadius(h * 0.008f))
                gText(v, cx, midY + h * 0.218f, h * 0.046f, if (v == "ACT") RL_AMBER else AT_INK, Paint.Align.CENTER, ctx.type.digits, true)
            }
            // Sağ kart: Pusula + RANGE + TRIP A + YATIŞ
            val rx = rpmX + w * 0.445f
            val rw = rpmW - w * 0.445f
            drawRoundRect(AT_PANEL, Offset(rx, midY), Size(rw, midH), CornerRadius(h * 0.012f))
            gText("TRIP A  ${ctx.formatTrip()}", rx + w * 0.02f, midY + h * 0.068f, h * 0.032f, AT_INK, Paint.Align.LEFT, ctx.type.digits, true)
            gText("RANGE   ${ctx.formatRange()}", rx + w * 0.02f, midY + h * 0.145f, h * 0.032f, accent, Paint.Align.LEFT, ctx.type.digits, true)
            gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}°   •   ${t.gpsSatelliteCount} SAT", rx + w * 0.02f, midY + h * 0.225f, h * 0.028f, AT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
        }
        AfricaTwinTheme.SILVER -> {
            drawRoundRect(AT_PANEL, Offset(rpmX, midY), Size(rpmW, midH), CornerRadius(h * 0.012f))
            gText("URBAN / DYNAMIC TELEMETRY", rpmX + w * 0.022f, midY + h * 0.050f, h * 0.024f, accent, Paint.Align.LEFT, ctx.type.label, true)
            gText("RANGE ${ctx.formatRange()}", rpmX + w * 0.022f, midY + h * 0.145f, h * 0.046f, AT_INK, Paint.Align.LEFT, ctx.type.digits, true)
            gText("TRIP A ${ctx.formatTrip()}", rpmX + w * 0.022f, midY + h * 0.232f, h * 0.032f, AT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
            gText("HSTC ${if (t.isTcLampFlashing()) "ACT" else "3"}", rpmX + rpmW - w * 0.022f, midY + h * 0.135f, h * 0.040f, if (t.isTcLampFlashing()) RL_AMBER else RL_GREEN, Paint.Align.RIGHT, ctx.type.label, true)
            gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°  •  QS ${if (t.isQuickshifterActive()) "ON" else "RDY"}", rpmX + rpmW - w * 0.022f, midY + h * 0.232f, h * 0.028f, AT_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        }
        AfricaTwinTheme.BRONZE -> {
            drawRoundRect(AT_PANEL, Offset(rpmX, midY), Size(rpmW, midH), CornerRadius(h * 0.012f))
            gText("OFF-ROAD / GRAVEL — REAR ABS OFF · G-SWITCH ON", rpmX + w * 0.022f, midY + h * 0.052f, h * 0.024f, accent, Paint.Align.LEFT, ctx.type.label, true)
            gText("HSTC 1", rpmX + w * 0.022f, midY + h * 0.175f, h * 0.070f, accent, Paint.Align.LEFT, ctx.type.digits, true)
            gText("WHEELIE ${t.wheelieAngleDeg.roundToInt()}°   •   RANGE ${ctx.formatRange()}", rpmX + rpmW - w * 0.022f, midY + h * 0.180f, h * 0.036f, AT_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        }
    }

    // Alt Fiziksel Olarak Ayrılmış Negatif LCD Gösterge Şeridi (Speed + Gear + Fuel + ODO)
    val lcdY = h * 0.678f
    val lcdH = h * 0.292f
    drawRoundRect(AT_LCD_BG, Offset(tftX, lcdY), Size(tftW, lcdH), CornerRadius(h * 0.018f))
    drawRoundRect(Color(0xFF2D3849), Offset(tftX, lcdY), Size(tftW, lcdH), CornerRadius(h * 0.018f), style = Stroke(h * 0.005f))

    // Sol İkazlar (ABS / HSTC / TEMP)
    gText(if (t.isAbsLampOn()) "ABS !" else "ABS OK", tftX + w * 0.025f, lcdY + lcdH * 0.34f, h * 0.026f, if (t.isAbsLampOn()) RL_AMBER else AT_DIM, Paint.Align.LEFT, ctx.type.label, true)
    gText(if (t.isTcLampFlashing()) "TC ACT" else "HSTC ON", tftX + w * 0.025f, lcdY + lcdH * 0.68f, h * 0.026f, if (t.isTcLampFlashing()) RL_AMBER else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)

    // Orta Sol: Büyük Negatif-LCD Hız
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.38f, lcdY + lcdH * 0.68f, h * 0.175f, Color.White, AT_DIM, ctx.type.digits, Paint.Align.CENTER)

    // Orta Sağ: Kutulu Vites
    val gx = w * 0.565f
    val gy = lcdY + lcdH * 0.14f
    val gw = w * 0.115f
    val gh = lcdH * 0.72f
    val gearColor = if (ctx.isNeutral) RL_GREEN else Color.White
    drawRoundRect(Color(0xFF0E1520), Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else AT_HRC_RED, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f), style = Stroke(h * 0.005f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.76f, gh * 0.78f, gearColor, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ: Yakıt Segmentleri + ODO
    val fx = w * 0.725f
    val fy = lcdY + lcdH * 0.24f
    gText("FUEL", fx, fy + h * 0.015f, h * 0.022f, AT_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val fuelSegs = 6
    val litFuel = (t.fuelLevelRatio * fuelSegs).roundToInt().coerceIn(0, fuelSegs)
    for (s in 0 until fuelSegs) {
        val sx = fx + w * 0.058f + s * w * 0.028f
        val active = s < litFuel
        drawRect(if (active) (if (s == 0 && litFuel == 1) AT_HRC_RED else Color.White) else Color(0xFF1F2937), Offset(sx, fy - h * 0.008f), Size(w * 0.021f, h * 0.036f))
    }
    val odoText = if (ctx.useMph) "${(ctx.odometerKm * 0.621371).roundToInt()} mi" else "${ctx.odometerKm.roundToInt()} km"
    gText("ODO  $odoText", fx, lcdY + lcdH * 0.76f, h * 0.032f, Color.White, Paint.Align.LEFT, ctx.type.digits, true)
}
