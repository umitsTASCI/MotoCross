package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class TriumphTheme { COBALT, FURNACE }

internal fun triumphThemeFor(subMode: String, subModeIndex: Int): TriumphTheme {
    val s = subMode.lowercase()
    return when {
        s.contains("furnace") || s.contains("track") || s.contains("sport") || s.contains("race") -> TriumphTheme.FURNACE
        s.contains("cobalt") || s.contains("road") || s.contains("rain") -> TriumphTheme.COBALT
        subModeIndex % 2 == 1 -> TriumphTheme.FURNACE
        else -> TriumphTheme.COBALT
    }
}

/**
 * 1:1 Triumph Speed Triple 1200 RS / Street Triple 765 RS (5" MyTriumph TFT).
 * Alttan yukarı simetrik parıltılı kıskaç kanatları + gömülü merkez hız podu + yan kavisli E-F / C-H yayları.
 */
internal fun DrawScope.drawTriumphMyTriumphOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val theme = triumphThemeFor(ctx.subMode, ctx.subModeIndex)
    val isFurnace = theme == TriumphTheme.FURNACE

    val bgTop = if (isFurnace) Color(0xFF14080A) else Color(0xFF09111B)
    val bgBot = if (isFurnace) Color(0xFF060304) else Color(0xFF04070C)
    val accent = if (isFurnace) Color(0xFFFF4A1C) else Color(0xFF1E90FF)
    val slot = if (isFurnace) Color(0xFF2B1C20) else Color(0xFF1B2638)
    val ink = Color(0xFFF5F8FC)
    val dim = Color(0xFF8C97A8)

    drawTftOpticalBackdrop(bgTop, bgBot, accent, w, h)

    val modeTitle = ctx.subMode.ifBlank { if (isFurnace) "TRACK" else "ROAD" }.uppercase()
    drawRoundRect(accent.copy(alpha = 0.16f), Offset(w * 0.045f, h * 0.032f), Size(w * 0.19f, h * 0.050f), CornerRadius(6f, 6f))
    drawRoundRect(accent.copy(alpha = 0.65f), Offset(w * 0.045f, h * 0.032f), Size(w * 0.19f, h * 0.050f), CornerRadius(6f, 6f), style = Stroke(1.4f))
    gText("TRIUMPH · $modeTitle", w * 0.14f, h * 0.068f, h * 0.025f, accent, Paint.Align.CENTER, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.032f, ink, Paint.Align.RIGHT, ctx.type.digits, true)

    // Çift Kanatlı Pincer (Kıskaç) Simetrik Devir Yayları + İnce İç Çentikler
    val segs = 30
    val wingSpanDeg = 126f
    val arcR = minOf(w * 0.28f, h * 0.35f)
    val leftCx = w * 0.43f
    val rightCx = w * 0.57f
    val cy = h * 0.49f

    for (i in 0 until segs) {
        val norm = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= norm
        val inRed = norm >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> RL_RED.copy(alpha = 0.24f)
            !lit -> slot
            inRed -> RL_RED
            norm >= 0.78f -> RL_AMBER
            else -> accent
        }
        val thick = h * (0.026f + norm * 0.018f)
        val lAngle = (132f + norm * wingSpanDeg) * PI / 180.0
        drawTriumphWingBlock(leftCx, cy, arcR, lAngle, col, thick, lit)
        val rAngle = (48f - norm * wingSpanDeg) * PI / 180.0
        drawTriumphWingBlock(rightCx, cy, arcR, rAngle, col, thick, lit)
    }

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 14)
    listOf(0.15f, 0.45f, 0.75f, 0.96f).forEach { frac ->
        val num = (frac * maxK).roundToInt().toString()
        val lAng = (132f + frac * wingSpanDeg) * PI / 180.0
        val rAng = (48f - frac * wingSpanDeg) * PI / 180.0
        val ir = arcR * 0.76f
        val col = if (frac >= ctx.redlineRatio) RL_RED else dim
        gText(num, leftCx + (ir * cos(lAng)).toFloat(), cy + (ir * sin(lAng)).toFloat() + h * 0.01f, h * 0.022f, col, Paint.Align.CENTER, ctx.type.digits, true)
        gText(num, rightCx + (ir * cos(rAng)).toFloat(), cy + (ir * sin(rAng)).toFloat() + h * 0.01f, h * 0.022f, col, Paint.Align.CENTER, ctx.type.digits, true)
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.50f, h * 0.465f, h * 0.210f, ink, dim, ctx.type.digits, Paint.Align.CENTER, italic = true)

    val gx = w * 0.445f
    val gy = h * 0.545f
    val gw = w * 0.110f
    val gh = h * 0.195f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 6f, accentTop = if (ctx.isNeutral) RL_GREEN else accent, border = if (ctx.isNeutral) RL_GREEN else accent)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.76f, gh * 0.68f, if (ctx.isNeutral) RL_GREEN else ink, Paint.Align.CENTER, ctx.type.digits, true)

    // Sol Yakıt & Sağ Hararet Kavisli Ergonomik Yan Yaylar
    drawTriumphSideArc(w * 0.17f, h * 0.50f, h * 0.30f, isLeft = true, ratio = t.fuelLevelRatio.coerceIn(0f, 1f), "E", "F", accent, slot, dim, ctx)
    drawTriumphSideArc(w * 0.83f, h * 0.50f, h * 0.30f, isLeft = false, ratio = ((t.coolantTempCelsius - 45.0) / 75.0).toFloat().coerceIn(0f, 1f), "C", "H", RL_AMBER, slot, dim, ctx)

    drawBeveledModule(w * 0.09f, h * 0.790f, w * 0.82f, h * 0.092f, cornerPx = 4f, accentTop = accent)
    gText("TRIP ${ctx.formatTrip()}   ·   RANGE ${ctx.formatRange()}   ·   TC ${if (t.isTcLampFlashing()) "ACT" else "ON"}   ·   LEAN ${abs(t.leanAngleDeg).roundToInt()}°   ·   LAP 01", w * 0.50f, h * 0.848f, h * 0.027f, ink, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawTriumphWingBlock(cx: Float, cy: Float, r: Float, rad: Double, col: Color, thickness: Float, lit: Boolean) {
    val p1 = Offset(cx + ((r - thickness * 0.5f) * cos(rad)).toFloat(), cy + ((r - thickness * 0.5f) * sin(rad)).toFloat())
    val p2 = Offset(cx + ((r + thickness * 0.5f) * cos(rad)).toFloat(), cy + ((r + thickness * 0.5f) * sin(rad)).toFloat())
    if (lit) drawLine(col.copy(alpha = 0.28f), p1, p2, strokeWidth = 14f, cap = StrokeCap.Round)
    drawLine(col, p1, p2, strokeWidth = 8.5f, cap = StrokeCap.Butt)
}

private fun DrawScope.drawTriumphSideArc(
    cx: Float, cy: Float, r: Float, isLeft: Boolean, ratio: Float,
    lowLbl: String, highLbl: String, fill: Color, slot: Color, dim: Color, ctx: GaugeContext,
) {
    val segs = 10
    val start = if (isLeft) 138f else 42f
    val stepDeg = if (isLeft) 9.2f else -9.2f
    for (i in 0 until segs) {
        val deg = (start + i * stepDeg) * PI / 180.0
        val thr = (i + 1).toFloat() / segs
        val col = if (ratio >= thr - 0.06f) fill else slot
        val p1 = Offset(cx + (r * 0.88f * cos(deg)).toFloat(), cy + (r * 0.88f * sin(deg)).toFloat())
        val p2 = Offset(cx + (r * 1.00f * cos(deg)).toFloat(), cy + (r * 1.00f * sin(deg)).toFloat())
        drawLine(col, p1, p2, strokeWidth = 10f, cap = StrokeCap.Butt)
    }
    val lowDeg = (start - 8f * (if (isLeft) 1f else -1f)) * PI / 180.0
    val highDeg = (start + segs * stepDeg) * PI / 180.0
    gText(lowLbl, cx + (r * 0.94f * cos(lowDeg)).toFloat(), cy + (r * 0.94f * sin(lowDeg)).toFloat(), r * 0.11f, dim, Paint.Align.CENTER, ctx.type.label, true)
    gText(highLbl, cx + (r * 0.94f * cos(highDeg)).toFloat(), cy + (r * 0.94f * sin(highDeg)).toFloat(), r * 0.11f, dim, Paint.Align.CENTER, ctx.type.label, true)
}
