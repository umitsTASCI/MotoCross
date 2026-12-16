package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * 1:1 Aprilia RSV4 Factory / Tuono V4 / RS 660 (Noale 5" A-PRC TFT).
 * Üstte 6 fiziksel LED + dik tırmanan Aprilia devir kanadı;
 * solda Hız + Lap Chrono + Yatış; ortada kırmızı yamuk Vites; sağda dikey 5-kademeli a-PRC sütunu.
 */
internal fun DrawScope.drawApriliaRsv4OemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = apriliaModeFor(ctx.subMode, ctx.subModeIndex)

    drawTftOpticalBackdrop(Color(0xFF0E090B), Color(0xFF050608), AP_RED, w, h)

    drawRoundRect(Color(0xFF07080C), Offset(w * 0.30f, h * 0.010f), Size(w * 0.40f, h * 0.052f), CornerRadius(6f, 6f))
    for (i in 0 until 6) {
        val lx = w * 0.35f + i * (w * 0.060f)
        val lit = ctx.rpmRatio >= 0.70f + i * 0.05f
        drawPhysicalShiftLed(lx, h * 0.036f, h * 0.013f, lit, if (i >= 4) AP_RED else Color.White)
    }

    val skin = ctx.spec.skinId
    val modeTag = if (mode == ApriliaMode.TRACK) "RACE" else "ROAD"
    val apHeader = when {
        skin.contains("rs457") -> "RS 457 · $modeTag"
        skin.contains("dorsoduro") -> "DORSODURO 900"
        skin.contains("660") -> "RS 660 · a-PRC"
        else -> "APRILIA · $modeTag"
    }
    drawBeveledModule(w * 0.045f, h * 0.032f, w * 0.195f, h * 0.046f, cornerPx = 4f, accentTop = AP_RED, border = AP_RED.copy(alpha = 0.65f), fillTop = Color(0xFF280B0E), fillBot = Color(0xFF140608))
    gText(apHeader, w * 0.142f, h * 0.064f, h * 0.022f, AP_INK, Paint.Align.CENTER, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.064f, h * 0.032f, AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Aprilia eğimli dik tırmanan devir kanadı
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

    // Sol Panel: Büyük Hız + Lap / Yatış kartı (Dikey bölünmüş Aprilia Racing mimarisi)
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.335f, h * 0.540f, h * 0.215f, AP_INK, AP_DIM, ctx.type.digits, Paint.Align.RIGHT, italic = true)
    drawBeveledModule(w * 0.045f, h * 0.605f, w * 0.355f, h * 0.275f, cornerPx = 6f, accentTop = AP_RED, border = AP_LINE)
    if (mode == ApriliaMode.TRACK) {
        drawMotorcycleLeanSilhouette(w * 0.115f, h * 0.720f, h * 0.095f, t.leanAngleDeg.toFloat(), AP_RED, AP_DIM)
        val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
        gText("LAP 01  01'41\"55", w * 0.195f, h * 0.680f, h * 0.032f, AP_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° (MAX ${peak}°)", w * 0.195f, h * 0.758f, h * 0.027f, AP_ORANGE, Paint.Align.LEFT, ctx.type.digits, true)
        gText("AQS ${if (t.isQuickshifterActive()) "SHFT" else "U/D"} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.195f, h * 0.832f, h * 0.024f, AP_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        gText("TRIP   ${ctx.formatTrip()}", w * 0.068f, h * 0.680f, h * 0.030f, AP_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE  ${ctx.formatRange()}", w * 0.068f, h * 0.758f, h * 0.028f, AP_ORANGE, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TEMP   ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · MIA READY", w * 0.068f, h * 0.832f, h * 0.025f, AP_DIM, Paint.Align.LEFT, ctx.type.label, true)
    }

    // Merkez-Orta Büyük Kırmızı Yamuk Vites Kapsülü
    val gx = w * 0.435f
    val gy = h * 0.365f
    val gw = w * 0.175f
    val gh = h * 0.515f
    val gearSlant = w * 0.020f
    val gPath = Path().apply {
        moveTo(gx + gearSlant, gy); lineTo(gx + gw + gearSlant, gy); lineTo(gx + gw, gy + gh); lineTo(gx, gy + gh); close()
    }
    drawPath(gPath, Brush.verticalGradient(listOf(Color(0xFF191D26), Color(0xFF0A0C11)), gy, gy + gh))
    drawPath(gPath, if (ctx.isNeutral) RL_GREEN else AP_RED, style = Stroke(width = 3.8f))
    gText("GEAR", gx + gw * 0.54f, gy + gh * 0.14f, h * 0.025f, AP_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.52f, gy + gh * 0.76f, h * 0.275f, if (ctx.isNeutral) RL_GREEN else AP_INK, Paint.Align.CENTER, ctx.type.digits, true, italic = true)

    // Sağ Dikey a-PRC Yan Çubuğu (Model bazlı gerçek elektronik kanallar)
    val sx = w * 0.650f
    val sw = w * 0.305f
    val sy = h * 0.355f
    val sh = h * 0.525f
    val aprc = when {
        skin.contains("rs457") -> listOf(
            Triple("ATC", if (t.isTcLampFlashing()) "ACT" else "2", t.isTcLampFlashing() to 2),
            Triple("ABS", if (t.isAbsLampOn()) "ACT" else "1", t.isAbsLampOn() to 1),
            Triple("MAP", if (mode == ApriliaMode.TRACK) "SPT" else "ECO", false to 3),
        )
        skin.contains("dorsoduro") -> listOf(
            Triple("ATC", if (t.isTcLampFlashing()) "ACT" else "2", t.isTcLampFlashing() to 2),
            Triple("MAP", if (mode == ApriliaMode.TRACK) "SPT" else "TRG", false to 3),
            Triple("ABS", if (t.isAbsLampOn()) "ACT" else "ON", t.isAbsLampOn() to 2),
        )
        else -> listOf(
            Triple("ATC", if (t.isTcLampFlashing()) "ACT" else "3", t.isTcLampFlashing() to 3),
            Triple("AWC", if (t.wheelieAngleDeg > 5.0) "ACT" else "2", (t.wheelieAngleDeg > 5.0) to 2),
            Triple("AEB", "2", false to 2),
            Triple("AEM", "1", false to 3),
            Triple("ALC", "OFF", false to 0),
        )
    }
    val rowGap = 5f
    val rowH = (sh - rowGap * (aprc.size - 1)) / aprc.size
    aprc.forEachIndexed { idx, (kName, vStr, meta) ->
        val (alert, lvl) = meta
        val top = sy + idx * (rowH + 5f)
        drawBeveledModule(sx, top, sw, rowH, cornerPx = 4f, accentTop = if (alert) AP_ORANGE else null, border = if (alert) AP_ORANGE else AP_LINE)
        gText(kName, sx + sw * 0.08f, top + rowH * 0.66f, rowH * 0.44f, AP_DIM, Paint.Align.LEFT, ctx.type.label, true)
        drawSteppedLevelBars(sx + sw * 0.38f, top + rowH * 0.16f, sw * 0.24f, rowH * 0.68f, lvl, 4, if (alert) AP_ORANGE else AP_RED)
        gText(vStr, sx + sw * 0.92f, top + rowH * 0.68f, rowH * 0.48f, if (alert) AP_ORANGE else AP_INK, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
