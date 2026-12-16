package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.roundToInt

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

private val IT_LINE = Color(0xFF283142)
private val IT_INK = Color(0xFFF6F8FC)
private val IT_DIM = Color(0xFF8C97A8)
private val DUC_RED = Color(0xFFFF1E27)
private val MV_CRIMSON = Color(0xFFD50000)
private val MV_GOLD = Color(0xFFFFD54F)

/**
 * 1:1 Ducati Multistrada V4 / DesertX / V4 Rally (3B Metalik Halka + İçi Boş İbre + Canlı ACC/BSD Radar Şeridi).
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

    drawTftOpticalBackdrop(Color(0xFF0A0E16), Color(0xFF04060A), accent, w, h)

    val isV2 = ctx.spec.skinId.contains("multistrada_v2")
    val headerTitle = when {
        ctx.spec.skinId.contains("rally") -> "DUCATI MULTISTRADA V4 RALLY · ${mode.name}"
        isV2 -> "DUCATI MULTISTRADA V2 · ${mode.name}"
        else -> "DUCATI MULTISTRADA V4 · ${mode.name}"
    }
    drawRect(DUC_RED, Offset(w * 0.03f, h * 0.022f), Size(w * 0.94f, h * 0.004f))
    gText(headerTitle, w * 0.035f, h * 0.068f, h * 0.028f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", w * 0.965f, h * 0.068f, h * 0.030f, IT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Sol Yarım Küre: 3B Metalik Çerçeveli + İçi Boş Çevre İbreli V4/V2 Devir Halkası
    val cx = w * (if (ctx.wide) 0.265f else 0.50f)
    val cy = h * (if (ctx.wide) 0.54f else 0.45f)
    val r = minOf(w * (if (ctx.wide) 0.21f else 0.36f), h * 0.37f)
    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 14)

    drawMetallicDialBezel(cx, cy, r * 1.07f, r * 0.075f, Color(0xFFC2CDDD))
    drawRecessedDialFace(cx, cy, r * 0.995f, Color(0xFF141B25))
    drawTickRing(cx, cy, r * 0.90f, 138f, 264f, maxK, 2, IT_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, r * 0.115f) {
        it.toString()
    }
    // İçi boş çevre ibresi: ortadaki 128 KM/H rakamını ve 12 redline yazısını asla kesmez!
    drawHollowPerimeterNeedle(cx, cy, r * 0.56f, r * 0.90f, 138f + 264f * ctx.rpmRatio.coerceIn(0f, 1f), DUC_RED, r * 0.032f, accent, IT_LINE)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + h * 0.008f, h * 0.155f, IT_INK, IT_DIM, ctx.type.digits, Paint.Align.CENTER, italic = true)

    val gx = cx - w * 0.048f
    val gy = cy + r * 0.27f
    val gw = w * 0.096f
    val gh = h * 0.145f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 8f, accentTop = if (ctx.isNeutral) RL_GREEN else DUC_RED, border = if (ctx.isNeutral) RL_GREEN else DUC_RED)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), cx, gy + gh * 0.78f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else IT_INK, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Bölme: Canlı ACC / BSD Perspektif Şerit, Öndeki Araç Silüeti & Radar Grafiği + Skyhook DSS
    val rx = w * 0.525f
    val ry = h * 0.125f
    val rw = w * 0.440f
    val rh = h * 0.825f
    drawBeveledModule(rx, ry, rw, rh, cornerPx = 10f, accentTop = accent, border = IT_LINE)

    gText(if (isV2) "SKYHOOK DSS · TOURING" else "ACC / BSD RADAR · ARAS", rx + w * 0.020f, ry + h * 0.055f, h * 0.023f, accent, Paint.Align.LEFT, ctx.type.label, true)
    val radarX = rx + w * 0.020f
    val radarY = ry + h * 0.088f
    val radarW = rw - w * 0.040f
    val radarH = h * 0.205f
    drawBeveledModule(radarX, radarY, radarW, radarH, cornerPx = 6f, border = IT_LINE, fillTop = Color(0xFF161F2D), fillBot = Color(0xFF0B1018))
    if (isV2) {
        gText("TOURING MAP · V2 TWIN", rx + w * 0.040f, ry + h * 0.165f, h * 0.030f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("CRUISE SET  ·  ${t.gpsSatelliteCount} SAT FIX", rx + w * 0.040f, ry + h * 0.235f, h * 0.024f, RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    } else {
        val laneW = w * 0.125f
        drawRadarHighwayGraphic(radarX + w * 0.010f, radarY + h * 0.008f, laneW, radarH - h * 0.016f, gapBars = 3, accent = accent, bsdLeft = t.isTcLampFlashing(), bsdRight = false)
        // Öndeki araç radar hedefi silüeti
        drawRoundRect(Color(0xFFCBD5E1), Offset(radarX + w * 0.056f, radarY + h * 0.032f), Size(w * 0.033f, h * 0.026f), CornerRadius(3f, 3f))
        gText("ACC READY · GAP 2", rx + w * 0.165f, ry + h * 0.165f, h * 0.030f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("BSD CLEAR · ${t.gpsSatelliteCount} SAT", rx + w * 0.165f, ry + h * 0.235f, h * 0.024f, RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    }

    gText("SKYHOOK DSS EVO", rx + w * 0.020f, ry + h * 0.350f, h * 0.022f, IT_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val suspTxt = when (mode) {
        MultistradaMode.ENDURO -> "OFF-ROAD · +2 PRELOAD"
        MultistradaMode.SPORT -> "FIRM · TRACK DAMPING"
        else -> "AUTO · RIDER + LUGGAGE"
    }
    gText(suspTxt, rx + w * 0.020f, ry + h * 0.415f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.label, true)
    drawLine(IT_LINE, Offset(rx + w * 0.020f, ry + h * 0.460f), Offset(rx + rw - w * 0.020f, ry + h * 0.460f), h * 0.002f)

    listOf(
        "DTC" to if (t.isTcLampFlashing()) "ACT" else "3",
        "DWC" to "2",
        "ABS" to if (t.isAbsLampOn()) "ACT" else "3",
        "DQS" to if (t.isQuickshifterActive()) "SHF" else "UP/DN",
    ).forEachIndexed { idx, (k, v) ->
        val cxCard = rx + w * 0.068f + idx * w * 0.102f
        gText(k, cxCard, ry + h * 0.535f, h * 0.022f, IT_DIM, Paint.Align.CENTER, ctx.type.label, true)
        gText(v, cxCard, ry + h * 0.600f, h * 0.030f, if (v == "ACT" || v == "SHF") RL_AMBER else IT_INK, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawLine(IT_LINE, Offset(rx + w * 0.020f, ry + h * 0.645f), Offset(rx + rw - w * 0.020f, ry + h * 0.645f), h * 0.002f)

    gText("RANGE  ${ctx.formatRange()}", rx + w * 0.020f, ry + h * 0.720f, h * 0.030f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TRIP A  ${ctx.formatTrip()}   ·   LEAN ${abs(t.leanAngleDeg).roundToInt()}°", rx + w * 0.020f, ry + h * 0.790f, h * 0.026f, IT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
}

/**
 * 1:1 MV Agusta Brutale 1000 / Superveloce / F3 (Altın Çerçeveli Halka + İçi Boş İbre + MVICS 2.1).
 */
internal fun DrawScope.drawMvAgustaOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry

    drawTftOpticalBackdrop(Color(0xFF110A0C), Color(0xFF050608), MV_CRIMSON, w, h)

    val mvHeader = if (ctx.spec.skinId.contains("rush")) "MV AGUSTA RUSH 1000 // BEAST" else "MV AGUSTA // MOTORCYCLE ART"
    gText(mvHeader, w * 0.50f, h * 0.070f, h * 0.028f, MV_GOLD, Paint.Align.CENTER, ctx.type.label, true)
    gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), w * 0.045f, h * 0.070f, h * 0.028f, IT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.070f, h * 0.030f, IT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    val cx = w * 0.50f
    val cy = h * 0.535f
    val r = minOf(w * 0.245f, h * 0.385f)
    val mvMaxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(12, 16)
    drawMetallicDialBezel(cx, cy, r * 1.07f, r * 0.075f, MV_GOLD)
    drawRecessedDialFace(cx, cy, r * 0.995f, Color(0xFF171216))
    drawTickRing(cx, cy, r * 0.90f, 135f, 270f, mvMaxK, 2, IT_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, r * 0.11f) {
        if (it % 2 == 0) it.toString() else ""
    }
    drawHollowPerimeterNeedle(cx, cy, r * 0.56f, r * 0.90f, 135f + 270f * ctx.rpmRatio.coerceIn(0f, 1f), MV_CRIMSON, r * 0.032f, MV_GOLD, MV_GOLD.copy(alpha = 0.5f))

    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + h * 0.015f, h * 0.165f, IT_INK, IT_DIM, ctx.type.digits, Paint.Align.CENTER, italic = true)
    val gx = cx - w * 0.048f
    val gy = cy + r * 0.28f
    val gw = w * 0.096f
    val gh = h * 0.145f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 8f, accentTop = if (ctx.isNeutral) RL_GREEN else MV_GOLD, border = if (ctx.isNeutral) RL_GREEN else MV_GOLD)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), cx, gy + gh * 0.78f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else MV_GOLD, Paint.Align.CENTER, ctx.type.digits, true)

    val lx = w * 0.030f
    val rw = w * 0.215f
    val py = h * 0.18f
    val ph = h * 0.68f
    drawBeveledModule(lx, py, rw, ph, cornerPx = 10f, accentTop = MV_CRIMSON, border = MV_CRIMSON.copy(alpha = 0.65f))
    gText("MVICS 2.1", lx + w * 0.018f, py + h * 0.070f, h * 0.024f, MV_GOLD, Paint.Align.LEFT, ctx.type.label, true)
    gText("MAP  ${ctx.subMode.ifBlank { "RACE" }.uppercase()}", lx + w * 0.018f, py + h * 0.185f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.label, true)
    gText("TC   ${if (t.isTcLampFlashing()) "ACT" else "4/8"}", lx + w * 0.018f, py + h * 0.295f, h * 0.028f, if (t.isTcLampFlashing()) RL_AMBER else IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("EAS  ${if (t.isQuickshifterActive()) "SHIFT" else "3.0"}", lx + w * 0.018f, py + h * 0.405f, h * 0.028f, if (t.isQuickshifterActive()) RL_CYAN else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°", lx + w * 0.018f, py + h * 0.525f, h * 0.034f, MV_CRIMSON, Paint.Align.LEFT, ctx.type.digits, true)

    val rx = w * 0.755f
    drawBeveledModule(rx, py, rw, ph, cornerPx = 10f, accentTop = MV_GOLD, border = IT_LINE)
    gText("TELEMETRY", rx + w * 0.018f, py + h * 0.070f, h * 0.024f, MV_CRIMSON, Paint.Align.LEFT, ctx.type.label, true)
    gText("RANGE  ${ctx.formatRange()}", rx + w * 0.018f, py + h * 0.195f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TRIP A ${ctx.formatTrip()}", rx + w * 0.018f, py + h * 0.315f, h * 0.028f, MV_GOLD, Paint.Align.LEFT, ctx.type.digits, true)
    gText("FUEL   ${(t.fuelLevelRatio * 100f).roundToInt()}%", rx + w * 0.018f, py + h * 0.435f, h * 0.028f, IT_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("SAT    ${t.gpsSatelliteCount} FIX", rx + w * 0.018f, py + h * 0.555f, h * 0.026f, RL_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
}
