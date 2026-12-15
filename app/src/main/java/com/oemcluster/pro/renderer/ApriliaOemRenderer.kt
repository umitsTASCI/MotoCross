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
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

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

private val AP_BG = Color(0xFF06070A)
private val AP_PANEL = Color(0xFF101319)
private val AP_SLOT = Color(0xFF222834)
private val AP_RED = Color(0xFFFF1E27)
private val AP_ORANGE = Color(0xFFFF6D00)
private val AP_INK = Color(0xFFF6F9FC)
private val AP_DIM = Color(0xFF8C97A8)
private val AP_LINE = Color(0xFF2B3240)

/**
 * 1:1 Aprilia RSV4 Factory / Tuono V4 / RS 660 (5" A-PRC TFT).
 * TRACK (Race/Lap/APRC 4x) & ROAD (Dynamic/MIA/Trip) yerleşimleri.
 */
internal fun DrawScope.drawApriliaRsv4OemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = apriliaModeFor(ctx.subMode, ctx.subModeIndex)

    drawRect(AP_BG, Offset.Zero, Size(w, h))

    // Üst 6'lı Aprilia shift LED barı
    val flash = t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn
    if (flash) drawRect(AP_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    for (i in 0 until 6) {
        val lx = w * 0.34f + i * (w * 0.064f)
        val lit = ctx.rpmRatio >= 0.70f + i * 0.05f
        drawRect(if (lit) (if (i >= 4) AP_RED else Color.White) else AP_SLOT, Offset(lx, h * 0.022f), Size(w * 0.044f, h * 0.016f))
    }

    val badgeText = if (mode == ApriliaMode.TRACK) "APRILIA RACING · TRACK" else "APRILIA · ROAD"
    gText(badgeText, w * 0.045f, h * 0.072f, h * 0.032f, AP_RED, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.072f, h * 0.034f, AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Aprilia eğimli yamuk devir blokları
    val segs = 40
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val stepX = spanX / segs
    val slant = w * 0.007f
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val lift = if (ratio < 0.28f) (ratio / 0.28f) * h * 0.075f else h * 0.075f
        val barH = h * (0.042f + ratio * 0.038f)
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
            moveTo(x0 + slant, topY)
            lineTo(x0 + stepX * 0.80f + slant, topY)
            lineTo(x0 + stepX * 0.80f, topY + barH)
            lineTo(x0, topY + barH)
            close()
        }
        drawPath(path, col)
    }

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(8, 16)
    var k = 0
    while (k <= maxK) {
        val r = (k / maxK.toFloat()).coerceIn(0f, 1f)
        gText(k.toString(), startX + r * (spanX - stepX), h * 0.305f, h * 0.025f, if (r >= ctx.redlineRatio) AP_RED else AP_DIM, Paint.Align.CENTER, ctx.type.digits, true)
        k += if (maxK > 12) 2 else 1
    }

    // Merkez Sol: Büyük Hız + Merkez Büyük Vites
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.31f, h * 0.56f, h * 0.225f, AP_INK, AP_DIM, ctx.type.digits, Paint.Align.RIGHT)

    val gx = w * 0.405f
    val gy = h * 0.375f
    val gw = w * 0.145f
    val gh = h * 0.30f
    drawRoundRect(AP_PANEL, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else AP_RED, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f), style = Stroke(3f))
    gText("GEAR", gx + gw * 0.5f, gy + gh * 0.16f, h * 0.024f, AP_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.80f, h * 0.18f, if (ctx.isNeutral) RL_GREEN else AP_INK, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Bölge: Track (Lap + Lean) veya Road (Trip/Range/Fuel)
    val rx = w * 0.605f
    val rw = w * 0.350f
    drawRoundRect(AP_PANEL, Offset(rx, h * 0.365f), Size(rw, h * 0.32f), CornerRadius(6f, 6f))
    drawRoundRect(AP_LINE, Offset(rx, h * 0.365f), Size(rw, h * 0.32f), CornerRadius(6f, 6f), style = Stroke(1.5f))
    if (mode == ApriliaMode.TRACK) {
        gText("LAP  01", rx + rw * 0.08f, h * 0.44f, h * 0.028f, AP_ORANGE, Paint.Align.LEFT, ctx.type.label, true)
        gText("0:00.00", rx + rw * 0.92f, h * 0.445f, h * 0.044f, AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
        gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}°   (MAX ${peak}°)", rx + rw * 0.08f, h * 0.545f, h * 0.030f, AP_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · QS ${if (t.isQuickshifterActive()) "SHFT" else "UP/DN"}", rx + rw * 0.08f, h * 0.635f, h * 0.026f, AP_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        gText("TRIP   ${ctx.formatTrip()}", rx + rw * 0.08f, h * 0.45f, h * 0.032f, AP_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE  ${ctx.formatRange()}", rx + rw * 0.08f, h * 0.54f, h * 0.030f, AP_ORANGE, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TEMP   ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · MIA READY", rx + rw * 0.08f, h * 0.63f, h * 0.026f, AP_DIM, Paint.Align.LEFT, ctx.type.label, true)
    }

    // Alt 4'lü APRC Elektronik Matrisi (ATC / AWC / AEB / AEM)
    val aprc = listOf(
        Triple("ATC", if (t.isTcLampFlashing()) "ACT" else "3", t.isTcLampFlashing()),
        Triple("AWC", if (t.wheelieAngleDeg > 5.0) "ACT" else "2", t.wheelieAngleDeg > 5.0),
        Triple("AEB", "2", false),
        Triple("AEM", "1", false),
    )
    val cw = (w * 0.910f - 8f * 3) / 4f
    aprc.forEachIndexed { idx, (kName, vStr, alert) ->
        val cx = w * 0.045f + idx * (cw + 8f)
        drawRoundRect(if (alert) AP_ORANGE.copy(alpha = 0.22f) else AP_PANEL, Offset(cx, h * 0.755f), Size(cw, h * 0.125f), CornerRadius(4f, 4f))
        drawRoundRect(if (alert) AP_ORANGE else AP_LINE, Offset(cx, h * 0.755f), Size(cw, h * 0.125f), CornerRadius(4f, 4f), style = Stroke(1.5f))
        gText(kName, cx + cw * 0.16f, h * 0.835f, h * 0.032f, AP_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(vStr, cx + cw * 0.84f, h * 0.838f, h * 0.040f, if (alert) AP_ORANGE else AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
