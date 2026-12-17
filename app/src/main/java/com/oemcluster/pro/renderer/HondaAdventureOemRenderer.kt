package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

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

private val AT_BEZEL = Color(0xFF283344)
private val AT_GOLD = Color(0xFFFFC107)
private val AT_SILVER = Color(0xFF00C2FF)
private val AT_BRONZE = Color(0xFFFF7A2F)
private val AT_HRC_RED = Color(0xFFE60012)
private val AT_INK = Color(0xFFF5F8FC)
private val AT_DIM = Color(0xFF8C97A8)

/**
 * 1:1 Honda Africa Twin CRF1100L / Transalp 750 / NT1100 (Optik Camlı 6.5" Üst TFT + Alüminyum Ayırıcı + Alt Negatif LCD).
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

    drawTftOpticalBackdrop(Color(0xFF0A0F17), Color(0xFF04060A), accent, w, h)
    val tftX = w * 0.025f
    val tftY = h * 0.022f
    val tftW = w * 0.950f
    val tftH = h * 0.625f
    drawBeveledModule(tftX, tftY, tftW, tftH, cornerPx = h * 0.016f, accentTop = accent, border = AT_BEZEL, fillTop = Color(0xFF0E1521), fillBot = Color(0xFF070B12))

    val modeName = when (theme) {
        AfricaTwinTheme.GOLD -> "TOUR // GOLD"
        AfricaTwinTheme.SILVER -> "URBAN // SILVER"
        AfricaTwinTheme.BRONZE -> "GRAVEL // BRONZE"
    }
    drawRoundRect(accent, Offset(tftX + w * 0.02f, tftY + h * 0.022f), Size(w * 0.175f, h * 0.050f), CornerRadius(4f, 4f))
    gText(modeName, tftX + w * 0.107f, tftY + h * 0.056f, h * 0.023f, Color.Black, Paint.Align.CENTER, ctx.type.label, true)
    gText("W   ·   NW   ·   ▲ N   ·   NE   ·   E", w * 0.52f, tftY + h * 0.055f, h * 0.022f, AT_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", tftX + tftW - w * 0.022f, tftY + h * 0.056f, h * 0.027f, AT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // 6.5" Üst TFT Eğimli Paralelkenar Devir Barı
    val rpmX = tftX + w * 0.025f
    val rpmY = tftY + h * 0.105f
    val rpmW = tftW - w * 0.050f
    val rpmH = h * 0.090f
    val rpmSegs = 40
    val segStep = rpmW / rpmSegs
    val slant = w * 0.007f
    for (i in 0 until rpmSegs) {
        val ratio = i.toFloat() / (rpmSegs - 1)
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> AT_HRC_RED.copy(alpha = 0.28f)
            !lit -> Color(0xFF1F2837)
            inRed -> AT_HRC_RED
            ratio >= 0.78f -> AT_GOLD
            else -> accent
        }
        val archLift = sin(ratio * PI * 0.75).toFloat() * h * 0.022f
        val x0 = rpmX + i * segStep
        val topY = rpmY + (h * 0.025f - archLift)
        val bH = rpmH - (h * 0.025f - archLift)
        val pth = Path().apply {
            moveTo(x0 + slant, topY); lineTo(x0 + segStep * 0.78f + slant, topY)
            lineTo(x0 + segStep * 0.78f, topY + bH); lineTo(x0, topY + bH); close()
        }
        drawPath(pth, col)
    }
    for (k in 0..9) {
        gText("$k", rpmX + (k / 9f) * rpmW, rpmY + rpmH + h * 0.036f, h * 0.025f, if (k >= 8) AT_HRC_RED else AT_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    }

    val midY = tftY + h * 0.285f
    val midH = h * 0.300f
    when (theme) {
        AfricaTwinTheme.GOLD -> {
            drawBeveledModule(rpmX, midY, w * 0.44f, midH, accentTop = accent)
            gText("HSTC / WHEELIE / EB", rpmX + w * 0.018f, midY + h * 0.044f, h * 0.022f, accent, Paint.Align.LEFT, ctx.type.label, true)
            listOf(
                Triple("P", 1, 4),
                Triple("EB", 2, 3),
                Triple("T", 3, 7),
                Triple("W", 2, 3),
            ).forEachIndexed { idx, (k, lvl, maxL) ->
                val cx = rpmX + w * 0.062f + idx * w * 0.098f
                gText(k, cx, midY + h * 0.105f, h * 0.024f, AT_DIM, Paint.Align.CENTER, ctx.type.label, true)
                drawBeveledModule(cx - w * 0.038f, midY + h * 0.125f, w * 0.076f, h * 0.125f, cornerPx = 6f, accentTop = accent)
                gText(lvl.toString(), cx - w * 0.016f, midY + h * 0.205f, h * 0.040f, AT_INK, Paint.Align.CENTER, ctx.type.digits, true)
                drawSteppedLevelBars(cx + w * 0.004f, midY + h * 0.145f, w * 0.026f, h * 0.090f, lvl, maxL, accent)
            }
            val rx = rpmX + w * 0.465f
            val rw = rpmW - w * 0.465f
            drawBeveledModule(rx, midY, rw, midH, accentTop = accent)
            drawMotorcycleLeanSilhouette(rx + rw * 0.80f, midY + midH * 0.46f, h * 0.095f, t.leanAngleDeg.toFloat(), accent, AT_DIM)
            gText("TRIP A  ${ctx.formatTrip()}", rx + w * 0.02f, midY + h * 0.072f, h * 0.032f, AT_INK, Paint.Align.LEFT, ctx.type.digits, true)
            gText("RANGE   ${ctx.formatRange()}", rx + w * 0.02f, midY + h * 0.152f, h * 0.032f, accent, Paint.Align.LEFT, ctx.type.digits, true)
            gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° · ${t.gpsSatelliteCount} SAT", rx + w * 0.02f, midY + h * 0.232f, h * 0.027f, AT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
        }
        AfricaTwinTheme.SILVER -> {
            drawBeveledModule(rpmX, midY, rpmW, midH, accentTop = accent)
            gText("URBAN / DYNAMIC TELEMETRY", rpmX + w * 0.022f, midY + h * 0.052f, h * 0.024f, accent, Paint.Align.LEFT, ctx.type.label, true)
            gText("RANGE ${ctx.formatRange()}", rpmX + w * 0.022f, midY + h * 0.145f, h * 0.046f, AT_INK, Paint.Align.LEFT, ctx.type.digits, true)
            gText("TRIP A ${ctx.formatTrip()}", rpmX + w * 0.022f, midY + h * 0.232f, h * 0.032f, AT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
            gText("HSTC ${if (t.isTcLampFlashing()) "ACT" else "3"}", rpmX + rpmW - w * 0.022f, midY + h * 0.135f, h * 0.040f, if (t.isTcLampFlashing()) RL_AMBER else RL_GREEN, Paint.Align.RIGHT, ctx.type.label, true)
            gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° · QS ${if (t.isQuickshifterActive()) "ON" else "RDY"}", rpmX + rpmW - w * 0.022f, midY + h * 0.232f, h * 0.028f, AT_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        }
        AfricaTwinTheme.BRONZE -> {
            drawBeveledModule(rpmX, midY, rpmW, midH, accentTop = accent)
            gText("OFF-ROAD / GRAVEL — REAR ABS OFF · G-SWITCH ON", rpmX + w * 0.022f, midY + h * 0.052f, h * 0.024f, accent, Paint.Align.LEFT, ctx.type.label, true)
            gText("HSTC 1", rpmX + w * 0.022f, midY + h * 0.175f, h * 0.070f, accent, Paint.Align.LEFT, ctx.type.digits, true)
            gText("WHEELIE ${t.wheelieAngleDeg.roundToInt()}° · RANGE ${ctx.formatRange()}", rpmX + rpmW - w * 0.022f, midY + h * 0.180f, h * 0.036f, AT_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        }
    }

    // Fırçalanmış alüminyum 2 ekran ayırıcı donanım köprüsü
    drawRect(Color(0xFF334155), Offset(tftX + w * 0.01f, h * 0.656f), Size(tftW - w * 0.02f, h * 0.012f))

    // Alt Fiziksel Ayrılmış Koyu-Lacivert Negatif LCD Şeridi
    val lcdY = h * 0.678f
    val lcdH = h * 0.292f
    drawBeveledModule(tftX, lcdY, tftW, lcdH, cornerPx = h * 0.016f, border = Color(0xFF334155), fillTop = Color(0xFF070C14), fillBot = Color(0xFF030508))
    gText(if (t.isAbsLampOn()) "ABS !" else "ABS OK", tftX + w * 0.025f, lcdY + lcdH * 0.34f, h * 0.026f, if (t.isAbsLampOn()) RL_AMBER else AT_DIM, Paint.Align.LEFT, ctx.type.label, true)
    gText(if (t.isTcLampFlashing()) "TC ACT" else "HSTC ON", tftX + w * 0.025f, lcdY + lcdH * 0.68f, h * 0.026f, if (t.isTcLampFlashing()) RL_AMBER else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.38f, lcdY + lcdH * 0.68f, h * 0.175f, Color.White, AT_DIM, ctx.type.digits, Paint.Align.CENTER)

    val gx = w * 0.565f
    val gy = lcdY + lcdH * 0.14f
    val gw = w * 0.115f
    val gh = lcdH * 0.72f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 8f, accentTop = if (ctx.isNeutral) RL_GREEN else AT_HRC_RED, border = if (ctx.isNeutral) RL_GREEN else AT_HRC_RED)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.76f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else Color.White, Paint.Align.CENTER, ctx.type.digits, true)

    val fx = w * 0.725f
    val fy = lcdY + lcdH * 0.24f
    gText("FUEL", fx, fy + h * 0.015f, h * 0.022f, AT_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val litFuel = (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6)
    for (s in 0 until 6) {
        drawRect(if (s < litFuel) (if (s == 0 && litFuel == 1) AT_HRC_RED else Color.White) else Color(0xFF1F2937), Offset(fx + w * 0.058f + s * w * 0.028f, fy - h * 0.008f), Size(w * 0.021f, h * 0.036f))
    }
    val odoText = if (ctx.useMph) "${(ctx.odometerKm * 0.621371).roundToInt()} mi" else "${ctx.odometerKm.roundToInt()} km"
    gText("ODO  $odoText", fx, lcdY + lcdH * 0.76f, h * 0.032f, Color.White, Paint.Align.LEFT, ctx.type.digits, true)
}
