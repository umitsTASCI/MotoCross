package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class ApriliaMode { TRACK, ROAD }

internal fun apriliaModeFor(subMode: String, subModeIndex: Int): ApriliaMode {
    val s = subMode.lowercase()
    return when {
        s.contains("road") || s.contains("commute") || s.contains("street") || s.contains("dynamic") -> ApriliaMode.ROAD
        s.contains("track") || s.contains("race") || s.contains("time") -> ApriliaMode.TRACK
        subModeIndex % 2 == 1 -> ApriliaMode.ROAD
        else -> ApriliaMode.TRACK
    }
}

private val AP_SLOT = Color(0xFF1F2633)
private val AP_RED = Color(0xFFFF1E27)
private val AP_ORANGE = Color(0xFFFF6D00)
private val AP_INK = Color(0xFFF6F9FC)
private val AP_DIM = Color(0xFF8C97A8)
private val AP_LINE = Color(0xFF2B3240)

/**
 * 1:1 Aprilia RSV4 Factory / Tuono V4 / RS 660 (5" A-PRC TFT).
 * 6 fiziksel vites LED'i + eğik yamuk bloklu Aprilia devir + canlı yatış silüeti + A-PRC 5-modül bar.
 */
internal fun DrawScope.drawApriliaRsv4OemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = apriliaModeFor(ctx.subMode, ctx.subModeIndex)

    drawTftOpticalBackdrop(Color(0xFF0E090B), Color(0xFF050608), AP_RED, w, h)

    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(AP_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }
    for (i in 0 until 6) {
        val lx = w * 0.35f + i * (w * 0.060f)
        val lit = ctx.rpmRatio >= 0.70f + i * 0.05f
        drawPhysicalShiftLed(lx, h * 0.036f, h * 0.013f, lit, if (i >= 4) AP_RED else Color.White)
    }

    drawBeveledModule(w * 0.045f, h * 0.036f, w * 0.165f, h * 0.046f, cornerPx = 4f, accentTop = AP_RED, border = AP_RED.copy(alpha = 0.65f), fillTop = Color(0xFF280B0E), fillBot = Color(0xFF140608))
    gText(if (mode == ApriliaMode.TRACK) "APRILIA · TRACK" else "APRILIA · ROAD", w * 0.127f, h * 0.068f, h * 0.024f, AP_INK, Paint.Align.CENTER, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.032f, AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Aprilia eğimli yamuk devir blokları + Peak Hold çubuğu
    val segs = 44
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val stepX = spanX / segs
    val slant = w * 0.008f
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val lift = if (ratio < 0.28f) (ratio / 0.28f) * h * 0.080f else h * 0.080f
        val barH = h * (0.042f + ratio * 0.040f)
        val topY = h * 0.275f - lift - barH
        val x0 = startX + i * stepX
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> AP_RED.copy(alpha = 0.25f)
            !lit -> AP_SLOT
            inRed -> AP_RED
            ratio >= 0.75f -> AP_ORANGE
            else -> AP_INK
        }
        val path = Path().apply {
            moveTo(x0 + slant, topY); lineTo(x0 + stepX * 0.80f + slant, topY)
            lineTo(x0 + stepX * 0.80f, topY + barH); lineTo(x0, topY + barH); close()
        }
        drawPath(path, col)
    }

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(8, 16)
    var k = 0
    while (k <= maxK) {
        val r = (k / maxK.toFloat()).coerceIn(0f, 1f)
        gText(k.toString(), startX + r * (spanX - stepX), h * 0.305f, h * 0.025f, if (r >= ctx.redlineRatio) AP_RED else AP_DIM, Paint.Align.CENTER, ctx.type.digits, true, italic = true)
        k += if (maxK > 12) 2 else 1
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.315f, h * 0.565f, h * 0.230f, AP_INK, AP_DIM, ctx.type.digits, Paint.Align.RIGHT, italic = true)

    // Yamuk Aprilia Racing Vites Kapsülü
    val gx = w * 0.385f
    val gy = h * 0.370f
    val gw = w * 0.145f
    val gh = h * 0.310f
    val gearSlant = w * 0.016f
    val gPath = Path().apply {
        moveTo(gx + gearSlant, gy); lineTo(gx + gw + gearSlant, gy); lineTo(gx + gw, gy + gh); lineTo(gx, gy + gh); close()
    }
    drawPath(gPath, Brush.verticalGradient(listOf(Color(0xFF191D26), Color(0xFF0A0C11)), gy, gy + gh))
    drawPath(gPath, if (ctx.isNeutral) RL_GREEN else AP_RED, style = Stroke(width = 3.5f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.52f, gy + gh * 0.78f, h * 0.20f, if (ctx.isNeutral) RL_GREEN else AP_INK, Paint.Align.CENTER, ctx.type.digits, true, italic = true)

    val rx = w * 0.580f
    val rw = w * 0.375f
    drawBeveledModule(rx, h * 0.360f, rw, h * 0.330f, cornerPx = 6f, accentTop = AP_RED, border = AP_LINE)
    if (mode == ApriliaMode.TRACK) {
        drawMotorcycleLeanSilhouette(rx + rw * 0.20f, h * 0.515f, h * 0.105f, t.leanAngleDeg.toFloat(), AP_RED, AP_DIM)
        val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
        gText("LAP  01 · 0:00.00", rx + rw * 0.42f, h * 0.445f, h * 0.030f, AP_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° (MAX ${peak}°)", rx + rw * 0.42f, h * 0.540f, h * 0.027f, AP_ORANGE, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · AQS ${if (t.isQuickshifterActive()) "SHFT" else "U/D"}", rx + rw * 0.42f, h * 0.630f, h * 0.024f, AP_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        gText("TRIP   ${ctx.formatTrip()}", rx + rw * 0.08f, h * 0.450f, h * 0.032f, AP_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE  ${ctx.formatRange()}", rx + rw * 0.08f, h * 0.540f, h * 0.030f, AP_ORANGE, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TEMP   ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · MIA READY", rx + rw * 0.08f, h * 0.630f, h * 0.026f, AP_DIM, Paint.Align.LEFT, ctx.type.label, true)
    }

    val aprc = listOf(
        Triple("ATC", if (t.isTcLampFlashing()) "ACT" else "3", t.isTcLampFlashing()),
        Triple("AWC", if (t.wheelieAngleDeg > 5.0) "ACT" else "2", t.wheelieAngleDeg > 5.0),
        Triple("AEB", "2", false),
        Triple("AEM", "1", false),
        Triple("ALC", "OFF", false),
    )
    val cw = (w * 0.910f - 6f * 4) / 5f
    aprc.forEachIndexed { idx, (kName, vStr, alert) ->
        val cx = w * 0.045f + idx * (cw + 6f)
        drawBeveledModule(cx, h * 0.755f, cw, h * 0.120f, cornerPx = 4f, accentTop = if (alert) AP_ORANGE else AP_RED, border = if (alert) AP_ORANGE else AP_LINE)
        gText(kName, cx + cw * 0.16f, h * 0.832f, h * 0.028f, AP_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(vStr, cx + cw * 0.84f, h * 0.836f, h * 0.036f, if (alert) AP_ORANGE else AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
