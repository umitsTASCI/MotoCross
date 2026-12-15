package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class MultistradaMode { TOURING, SPORT, ENDURO, URBAN }

internal fun multistradaModeFor(subMode: String, subModeIndex: Int): MultistradaMode {
    val s = subMode.lowercase()
    return when {
        s.contains("sport") || s.contains("race") -> MultistradaMode.SPORT
        s.contains("enduro") || s.contains("off") -> MultistradaMode.ENDURO
        s.contains("urban") || s.contains("rain") || s.contains("city") -> MultistradaMode.URBAN
        s.contains("tour") -> MultistradaMode.TOURING
        else -> MultistradaMode.entries[subModeIndex.mod(MultistradaMode.entries.size)]
    }
}

private val IT_BG = Color(0xFF07090D)
private val IT_PANEL = Color(0xFF10141D)
private val IT_LINE = Color(0xFF283142)
private val IT_INK = Color(0xFFF6F8FC)
private val IT_DIM = Color(0xFF8C97A8)
private val DUC_RED = Color(0xFFFF1E27)
private val MV_CRIMSON = Color(0xFFD50000)
private val MV_GOLD = Color(0xFFFFD54F)

/**
 * 1:1 Ducati Multistrada V4 / DesertX / V4 Rally (6.5" Radar & Skyhook DSS TFT).
 */
internal fun DrawScope.drawDucatiMultistradaOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = multistradaModeFor(ctx.subMode, ctx.subModeIndex)
    val accent = when (mode) {
        MultistradaMode.SPORT -> DUC_RED
        MultistradaMode.ENDURO -> RL_AMBER
        MultistradaMode.URBAN -> RL_CYAN
        MultistradaMode.TOURING -> Color(0xFF38BDF8)
    }

    drawRect(IT_BG, Offset.Zero, Size(w, h))
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(DUC_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }

    // Üst Ducati Corsa kırmızı hat + Başlık
    drawRect(DUC_RED, Offset(w * 0.03f, h * 0.022f), Size(w * 0.94f, h * 0.004f))
    gText("DUCATI MULTISTRADA V4 · ${mode.name}", w * 0.035f, h * 0.068f, h * 0.030f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", w * 0.965f, h * 0.068f, h * 0.030f, IT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Sol Yarım Küre: Dairesel V4 Devir Halkası + Hız + Kutulu Vites
    val cx = w * (if (ctx.wide) 0.27f else 0.50f)
    val cy = h * (if (ctx.wide) 0.54f else 0.45f)
    val r = minOf(w * (if (ctx.wide) 0.21f else 0.36f), h * 0.37f)

    drawCircle(IT_PANEL, r * 1.03f, Offset(cx, cy))
    drawCircle(IT_LINE, r * 1.03f, Offset(cx, cy), style = Stroke(h * 0.004f))

    val segs = 44
    for (i in 0 until segs) {
        val norm = i.toFloat() / (segs - 1)
        val angDeg = 138f + norm * 264f
        val rad = angDeg * PI / 180.0
        val lit = ctx.rpmRatio >= norm
        val inRed = norm >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> DUC_RED.copy(alpha = 0.26f)
            !lit -> Color(0xFF1F2735)
            inRed -> DUC_RED
            norm >= 0.80f -> RL_AMBER
            else -> accent
        }
        val p1 = Offset(cx + cos(rad).toFloat() * (r * 0.84f), cy + sin(rad).toFloat() * (r * 0.84f))
        val p2 = Offset(cx + cos(rad).toFloat() * (r * 0.97f), cy + sin(rad).toFloat() * (r * 0.97f))
        drawLine(col, p1, p2, strokeWidth = h * 0.022f)
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + h * 0.02f, h * 0.175f, IT_INK, IT_DIM, ctx.type.digits, Paint.Align.CENTER)

    val gx = cx - w * 0.048f
    val gy = cy + r * 0.26f
    val gw = w * 0.096f
    val gh = h * 0.145f
    drawRoundRect(Color(0xFF0A0E16), Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else DUC_RED, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f), style = Stroke(h * 0.005f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), cx, gy + gh * 0.78f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else IT_INK, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Bölme: ACC / BSD Radar + Ducati Skyhook Suspension (DSS) + Elektronik Matris
    val rx = w * 0.525f
    val ry = h * 0.125f
    val rw = w * 0.440f
    val rh = h * 0.825f
    drawRoundRect(IT_PANEL, Offset(rx, ry), Size(rw, rh), CornerRadius(h * 0.014f))
    drawRoundRect(IT_LINE, Offset(rx, ry), Size(rw, rh), CornerRadius(h * 0.014f), style = Stroke(h * 0.003f))

    // ACC & BSD Radar Bölümü
    gText("ACC / BSD RADAR · ARAS", rx + w * 0.020f, ry + h * 0.060f, h * 0.024f, accent, Paint.Align.LEFT, ctx.type.label, true)
    drawRoundRect(Color(0xFF161D2A), Offset(rx + w * 0.020f, ry + h * 0.095f), Size(rw - w * 0.040f, h * 0.175f), CornerRadius(h * 0.010f))
    gText("ACC READY · GAP 2", rx + w * 0.036f, ry + h * 0.165f, h * 0.032f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("BSD  CLEAR   ·   ${t.gpsSatelliteCount} SAT", rx + w * 0.036f, ry + h * 0.235f, h * 0.025f, RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)

    // Skyhook DSS Evo Süspansiyon Kartı
    gText("SKYHOOK DSS EVO", rx + w * 0.020f, ry + h * 0.340f, h * 0.022f, IT_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val suspTxt = when (mode) {
        MultistradaMode.ENDURO -> "OFF-ROAD · +2 PRELOAD"
        MultistradaMode.SPORT -> "FIRM · TRACK DAMPING"
        else -> "AUTO · RIDER + LUGGAGE"
    }
    gText(suspTxt, rx + w * 0.020f, ry + h * 0.405f, h * 0.029f, IT_INK, Paint.Align.LEFT, ctx.type.label, true)
    drawLine(IT_LINE, Offset(rx + w * 0.020f, ry + h * 0.450f), Offset(rx + rw - w * 0.020f, ry + h * 0.450f), h * 0.002f)

    // Elektronik Güvenlik Paketi (DTC / DWC / ABS / DQS)
    val riders = listOf(
        "DTC" to if (t.isTcLampFlashing()) "ACT" else "3",
        "DWC" to "2",
        "ABS" to if (t.isAbsLampOn()) "ACT" else "3",
        "DQS" to if (t.isQuickshifterActive()) "SHF" else "UP/DN"
    )
    riders.forEachIndexed { idx, (k, v) ->
        val cxCard = rx + w * 0.068f + idx * w * 0.102f
        gText(k, cxCard, ry + h * 0.525f, h * 0.022f, IT_DIM, Paint.Align.CENTER, ctx.type.label, true)
        gText(v, cxCard, ry + h * 0.590f, h * 0.030f, if (v == "ACT") RL_AMBER else IT_INK, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawLine(IT_LINE, Offset(rx + w * 0.020f, ry + h * 0.635f), Offset(rx + rw - w * 0.020f, ry + h * 0.635f), h * 0.002f)

    gText("RANGE  ${ctx.formatRange()}", rx + w * 0.020f, ry + h * 0.710f, h * 0.030f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TRIP A  ${ctx.formatTrip()}   ·   LEAN ${abs(t.leanAngleDeg).roundToInt()}°", rx + w * 0.020f, ry + h * 0.780f, h * 0.026f, IT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
}

/**
 * 1:1 MV Agusta Brutale 1000 / Superveloce / F3 / Turismo Veloce (5.5" Ring + MVICS 2.1).
 */
internal fun DrawScope.drawMvAgustaOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry

    drawRect(Color(0xFF06070A), Offset.Zero, Size(w, h))
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(MV_CRIMSON.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }

    gText("MV AGUSTA // MOTORCYCLE ART", w * 0.50f, h * 0.072f, h * 0.030f, MV_GOLD, Paint.Align.CENTER, ctx.type.label, true)
    gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), w * 0.045f, h * 0.072f, h * 0.028f, IT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.072f, h * 0.030f, IT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    val cx = w * 0.50f
    val cy = h * 0.53f
    val r = minOf(w * 0.25f, h * 0.39f)
    drawCircle(IT_PANEL, r * 1.03f, Offset(cx, cy))
    drawCircle(MV_GOLD.copy(alpha = 0.45f), r * 1.03f, Offset(cx, cy), style = Stroke(h * 0.004f))

    val segs = 48
    for (i in 0 until segs) {
        val norm = i.toFloat() / (segs - 1)
        val angDeg = 135f + norm * 270f
        val rad = angDeg * PI / 180.0
        val lit = ctx.rpmRatio >= norm
        val inRed = norm >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> MV_CRIMSON.copy(alpha = 0.26f)
            !lit -> Color(0xFF202633)
            inRed -> MV_CRIMSON
            norm >= 0.80f -> MV_GOLD
            else -> IT_INK
        }
        val p1 = Offset(cx + cos(rad).toFloat() * (r * 0.84f), cy + sin(rad).toFloat() * (r * 0.84f))
        val p2 = Offset(cx + cos(rad).toFloat() * (r * 0.97f), cy + sin(rad).toFloat() * (r * 0.97f))
        drawLine(col, p1, p2, strokeWidth = h * 0.020f)
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + h * 0.02f, h * 0.185f, IT_INK, IT_DIM, ctx.type.digits, Paint.Align.CENTER)
    val gx = cx - w * 0.048f
    val gy = cy + r * 0.28f
    val gw = w * 0.096f
    val gh = h * 0.145f
    drawRoundRect(Color(0xFF0A0D13), Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else MV_GOLD, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f), style = Stroke(h * 0.005f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), cx, gy + gh * 0.78f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else MV_GOLD, Paint.Align.CENTER, ctx.type.digits, true)

    // Sol MVICS 2.1 Kartı
    val lx = w * 0.030f
    val rw = w * 0.215f
    val py = h * 0.18f
    val ph = h * 0.68f
    drawRoundRect(IT_PANEL, Offset(lx, py), Size(rw, ph), CornerRadius(h * 0.014f))
    drawRoundRect(MV_CRIMSON.copy(alpha = 0.65f), Offset(lx, py), Size(rw, ph), CornerRadius(h * 0.014f), style = Stroke(h * 0.003f))
    gText("MVICS 2.1", lx + w * 0.018f, py + h * 0.070f, h * 0.024f, MV_GOLD, Paint.Align.LEFT, ctx.type.label, true)
    gText("MAP  ${ctx.subMode.ifBlank { "RACE" }.uppercase()}", lx + w * 0.018f, py + h * 0.185f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.label, true)
    gText("TC   ${if (t.isTcLampFlashing()) "ACT" else "4/8"}", lx + w * 0.018f, py + h * 0.295f, h * 0.028f, if (t.isTcLampFlashing()) RL_AMBER else IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("EAS  ${if (t.isQuickshifterActive()) "SHIFT" else "3.0"}", lx + w * 0.018f, py + h * 0.405f, h * 0.028f, if (t.isQuickshifterActive()) RL_CYAN else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°", lx + w * 0.018f, py + h * 0.525f, h * 0.034f, MV_CRIMSON, Paint.Align.LEFT, ctx.type.digits, true)

    // Sağ Performans / Telemetri Kartı
    val rx = w * 0.755f
    drawRoundRect(IT_PANEL, Offset(rx, py), Size(rw, ph), CornerRadius(h * 0.014f))
    drawRoundRect(IT_LINE, Offset(rx, py), Size(rw, ph), CornerRadius(h * 0.014f), style = Stroke(h * 0.003f))
    gText("TELEMETRY", rx + w * 0.018f, py + h * 0.070f, h * 0.024f, MV_CRIMSON, Paint.Align.LEFT, ctx.type.label, true)
    gText("RANGE  ${ctx.formatRange()}", rx + w * 0.018f, py + h * 0.195f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TRIP A ${ctx.formatTrip()}", rx + w * 0.018f, py + h * 0.315f, h * 0.028f, MV_GOLD, Paint.Align.LEFT, ctx.type.digits, true)
    gText("FUEL   ${(t.fuelLevelRatio * 100f).roundToInt()}%", rx + w * 0.018f, py + h * 0.435f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("SAT    ${t.gpsSatelliteCount} FIX", rx + w * 0.018f, py + h * 0.555f, h * 0.026f, RL_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
}
