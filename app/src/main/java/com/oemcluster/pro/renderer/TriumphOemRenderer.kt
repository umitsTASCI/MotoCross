package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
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
 * İmza çift kanatlı içe birleşen kıskaç devir yayı + Cobalt/Furnace tema.
 */
internal fun DrawScope.drawTriumphMyTriumphOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val theme = triumphThemeFor(ctx.subMode, ctx.subModeIndex)
    val isFurnace = theme == TriumphTheme.FURNACE

    val bg = if (isFurnace) Color(0xFF0A0708) else Color(0xFF070B11)
    val panel = if (isFurnace) Color(0xFF171012) else Color(0xFF0F1622)
    val accent = if (isFurnace) Color(0xFFFF4A1C) else Color(0xFF1E90FF)
    val slot = if (isFurnace) Color(0xFF2B1C20) else Color(0xFF1D293B)
    val ink = Color(0xFFF5F8FC)
    val dim = Color(0xFF8C97A8)

    drawRect(bg, Offset.Zero, Size(w, h))

    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(RL_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.07f))
    }

    val modeTitle = ctx.subMode.ifBlank { if (isFurnace) "TRACK" else "ROAD" }.uppercase()
    gText("TRIUMPH · $modeTitle", w * 0.045f, h * 0.072f, h * 0.032f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.072f, h * 0.034f, ink, Paint.Align.RIGHT, ctx.type.digits, true)

    // Çift Kanatlı Pincer (Kıskaç) Simetrik Devir Yayları (Alttan yukarı-içe doğru simetrik dolar)
    val segs = 28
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
            !lit && inRed -> RL_RED.copy(alpha = 0.25f)
            !lit -> slot
            inRed -> RL_RED
            norm >= 0.80f -> RL_AMBER
            else -> accent
        }
        // Sol kanat: alttan (132°) yukarı-içe (258°)
        val lAngle = (132f + norm * wingSpanDeg) * PI / 180.0
        drawTriumphWingBlock(leftCx, cy, arcR, lAngle, col, h * 0.036f)
        // Sağ kanat: alttan (48°) yukarı-içe (-78° / 282°)
        val rAngle = (48f - norm * wingSpanDeg) * PI / 180.0
        drawTriumphWingBlock(rightCx, cy, arcR, rAngle, col, h * 0.036f)
    }

    // Merkez: Büyük Tabular Hız + Kutulu Vites
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.50f, h * 0.47f, h * 0.205f, ink, dim, ctx.type.digits, Paint.Align.CENTER)

    val gx = w * 0.445f
    val gy = h * 0.545f
    val gw = w * 0.110f
    val gh = h * 0.195f
    drawRoundRect(panel, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else accent, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f), style = Stroke(2.5f))
    gText(
        if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(),
        gx + gw * 0.5f,
        gy + gh * 0.76f,
        gh * 0.68f,
        if (ctx.isNeutral) RL_GREEN else ink,
        Paint.Align.CENTER,
        ctx.type.digits,
        true,
    )

    // Sol Dikey Yakıt Barı & Sağ Dikey Hararet Barı
    drawEdgeLadder(w * 0.045f, h * 0.22f, w * 0.022f, h * 0.52f, "E", "F", t.fuelLevelRatio.coerceIn(0f, 1f), accent, slot, dim, ctx)
    drawEdgeLadder(w * 0.933f, h * 0.22f, w * 0.022f, h * 0.52f, "C", "H", ((t.coolantTempCelsius - 45.0) / 75.0).toFloat().coerceIn(0f, 1f), RL_AMBER, slot, dim, ctx)

    // Alt Telemetri Şeridi
    drawRoundRect(panel, Offset(w * 0.09f, h * 0.785f), Size(w * 0.82f, h * 0.095f), CornerRadius(4f, 4f))
    gText(
        "TRIP ${ctx.formatTrip()}   ·   RANGE ${ctx.formatRange()}   ·   TC ${if (t.isTcLampFlashing()) "ACT" else "ON"}   ·   LEAN ${abs(t.leanAngleDeg).roundToInt()}°   ·   LAP 01",
        w * 0.50f,
        h * 0.845f,
        h * 0.028f,
        ink,
        Paint.Align.CENTER,
        ctx.type.digits,
        true,
    )
    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawTriumphWingBlock(cx: Float, cy: Float, r: Float, rad: Double, col: Color, thickness: Float) {
    val p1 = Offset(cx + ((r - thickness * 0.5f) * cos(rad)).toFloat(), cy + ((r - thickness * 0.5f) * sin(rad)).toFloat())
    val p2 = Offset(cx + ((r + thickness * 0.5f) * cos(rad)).toFloat(), cy + ((r + thickness * 0.5f) * sin(rad)).toFloat())
    drawLine(col, p1, p2, strokeWidth = 8f)
}

private fun DrawScope.drawEdgeLadder(
    x: Float, y: Float, w: Float, h: Float, low: String, high: String, ratio: Float, fill: Color, slot: Color, dim: Color, ctx: GaugeContext,
) {
    val segs = 10
    val segH = h / segs
    gText(high, x + w * 0.5f, y - 8f, h * 0.048f, dim, Paint.Align.CENTER, ctx.type.label, true)
    for (i in 0 until segs) {
        val thr = (i + 1).toFloat() / segs
        val sy = y + h - (i + 1) * segH
        drawRect(if (ratio >= thr - 0.06f) fill else slot, Offset(x, sy + 2f), Size(w, (segH - 4f).coerceAtLeast(2f)))
    }
    gText(low, x + w * 0.5f, y + h + h * 0.065f, h * 0.048f, dim, Paint.Align.CENTER, ctx.type.label, true)
}
