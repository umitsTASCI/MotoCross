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
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class DucatiV4Mode { TRACK_EVO, ROAD }

internal fun ducatiV4ModeFor(subMode: String, subModeIndex: Int): DucatiV4Mode {
    val label = subMode.lowercase()
    return when {
        label.contains("road") || label.contains("street") || label.contains("tour") -> DucatiV4Mode.ROAD
        label.contains("track") || label.contains("race") || label.contains("evo") -> DucatiV4Mode.TRACK_EVO
        subModeIndex % 2 == 1 -> DucatiV4Mode.ROAD
        else -> DucatiV4Mode.TRACK_EVO
    }
}

private val DUC_RED = Color(0xFFFF1E27)
private val DUC_AMBER = Color(0xFFFFB000)
private val DUC_INK = Color(0xFFF6F8FC)
private val DUC_DIM = Color(0xFF8C96A6)
private val DUC_GREEN = Color(0xFF16E07B)
private val DUC_CORSE_GREEN = Color(0xFF009246)
private val DUC_LINE = Color(0xFF28313F)

/**
 * 1:1 Ducati Panigale V4 / Streetfighter V4S 6.9" TFT Kokpit Renderlayıcı.
 * - TRACK EVO: Üstte 5 fiziksel shift-LED + MotoGP hokey-çubuğu devir eğrisi;
 *   solda Lap Chrono + Split Delta + Yatış Silüeti; merkezde dev yamuk GEAR kapsülü;
 *   sağda renkli rozetli DTC/DWC/DSC/EBC/DQS sütunu; altta tam genişlik Hız + Sıcaklık + Yakıt bandı.
 * - ROAD: 3B metalik çerçeveli & iç-boş çevre ibreli klasik Panigale kadranı.
 */
internal fun DrawScope.drawDucatiV4OemCluster(ctx: GaugeContext) {
    drawTftOpticalBackdrop(Color(0xFF0B0E14), Color(0xFF05070A), DUC_RED, ctx.w, ctx.h)
    val mode = ducatiV4ModeFor(ctx.subMode, ctx.subModeIndex)
    drawDucatiHeader(ctx, mode)
    when (mode) {
        DucatiV4Mode.TRACK_EVO -> drawDucatiTrackEvoLayout(ctx)
        DucatiV4Mode.ROAD -> drawDucatiRoadDialLayout(ctx)
    }
    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawDucatiHeader(ctx: GaugeContext, mode: DucatiV4Mode) {
    val w = ctx.w
    val h = ctx.h

    // Üst Ducati Corse Tricolore & gömülü 5 fiziksel shift-LED barı
    val triW = w * 0.11f
    val triX = w * 0.045f
    drawRect(DUC_CORSE_GREEN, Offset(triX, h * 0.014f), Size(triW * 0.333f, h * 0.007f))
    drawRect(Color.White, Offset(triX + triW * 0.333f, h * 0.014f), Size(triW * 0.334f, h * 0.007f))
    drawRect(DUC_RED, Offset(triX + triW * 0.667f, h * 0.014f), Size(triW * 0.333f, h * 0.007f))

    drawRoundRect(Color(0xFF07090D), Offset(w * 0.36f, h * 0.010f), Size(w * 0.28f, h * 0.056f), CornerRadius(8f, 8f))
    drawRoundRect(DUC_LINE, Offset(w * 0.36f, h * 0.010f), Size(w * 0.28f, h * 0.056f), CornerRadius(8f, 8f), style = Stroke(1f))
    for (i in 0 until 5) {
        val lx = w * 0.41f + i * (w * 0.045f)
        val lit = ctx.rpmRatio >= 0.74f + i * 0.048f
        val ledCol = if (i >= 3) DUC_RED else if (i >= 2) DUC_AMBER else DUC_GREEN
        drawPhysicalShiftLed(lx, h * 0.038f, h * 0.013f, lit, ledCol)
    }

    val modeLabel = when {
        ctx.spec.skinId.contains("gp24") -> "GP24 · MOTOGP"
        ctx.spec.skinId.contains("2025") -> "PANIGALE V4 · 2025"
        ctx.spec.skinId.contains("superleggera") -> "SUPERLEGGERA V4"
        ctx.spec.skinId.contains("streetfighter") -> "STREETFIGHTER V4"
        ctx.spec.skinId.contains("hypermotard") -> "HYPERMOTARD · RACE"
        mode == DucatiV4Mode.TRACK_EVO -> "RACE A · TRACK EVO"
        else -> "ROAD · SPORT"
    }
    drawBeveledModule(w * 0.045f, h * 0.034f, w * 0.215f, h * 0.048f, cornerPx = 4f, accentTop = DUC_RED, border = DUC_RED.copy(alpha = 0.7f), fillTop = Color(0xFF280B0E), fillBot = Color(0xFF140608))
    gText(modeLabel, w * 0.152f, h * 0.068f, h * 0.022f, DUC_INK, Paint.Align.CENTER, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.034f, DUC_INK, Paint.Align.RIGHT, ctx.type.digits, true)
}

private fun DrawScope.drawDucatiTrackEvoLayout(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val digits = ctx.type.digits
    val labels = ctx.type.label

    // 1) Desmosedici sürekli hokey-çubuğu devir eğrisi (sıkıştırılmış 0..6, genişletilmiş 6..max)
    val segCount = 54
    val maxScaleK = (ctx.maxRpm / 1000.0).coerceIn(10.0, 20.0).toFloat()
    val startX = w * 0.050f
    val spanX = w * 0.900f
    val stepX = spanX / segCount
    val slant = w * 0.008f

    for (i in 0 until segCount) {
        val ratio = i.toFloat() / (segCount - 1).coerceAtLeast(1)
        val x0 = startX + i * stepX
        val curve = if (ratio < 0.25f) ratio * 0.14f else 0.035f + ((ratio - 0.25f) / 0.75f)
        val lift = curve * h * 0.105f
        val barH = h * (0.034f + curve * 0.064f)
        val topY = h * 0.298f - lift - barH

        val inRed = ratio >= ctx.redlineRatio
        val lit = ctx.rpmRatio >= ratio
        val segColor = when {
            !lit && inRed -> DUC_RED.copy(alpha = 0.24f)
            !lit -> Color(0xFF1F2530)
            inRed -> DUC_RED
            ratio >= 0.78f -> DUC_AMBER
            else -> DUC_INK
        }
        val path = Path().apply {
            moveTo(x0 + slant, topY)
            lineTo(x0 + stepX * 0.80f + slant, topY)
            lineTo(x0 + stepX * 0.80f, topY + barH)
            lineTo(x0, topY + barH)
            close()
        }
        drawPath(path, segColor)
    }

    if (ctx.peakRatio in 0.05f..1f) {
        val px = startX + ctx.peakRatio * (spanX - stepX)
        val pCurve = if (ctx.peakRatio < 0.25f) ctx.peakRatio * 0.14f else 0.035f + ((ctx.peakRatio - 0.25f) / 0.75f)
        val pTop = h * 0.298f - pCurve * h * 0.105f - h * (0.034f + pCurve * 0.064f)
        drawLine(Color.White, Offset(px + slant, pTop - 3f), Offset(px, pTop + h * 0.080f), strokeWidth = 3f)
    }

    val stepK = if (maxScaleK > 12f) 2 else 1
    var k = 0
    while (k <= maxScaleK.toInt()) {
        val r = (k / maxKClamp(maxScaleK)).coerceIn(0f, 1f)
        val curve = if (r < 0.25f) r * 0.14f else 0.035f + ((r - 0.25f) / 0.75f)
        val lx = startX + r * (spanX - stepX)
        val ly = h * 0.298f - curve * h * 0.105f - h * (0.034f + curve * 0.064f) - h * 0.011f
        gText(k.toString(), lx, ly, h * 0.029f, if (r >= ctx.redlineRatio) DUC_RED else DUC_INK, Paint.Align.CENTER, digits, true, italic = true)
        k += stepK
    }

    // 2) Sol MotoGP Lap Chrono + Split Delta + Canlı Yatış Silüeti
    drawBeveledModule(w * 0.045f, h * 0.340f, w * 0.310f, h * 0.390f, accentTop = DUC_RED, border = DUC_LINE)
    gText("LAP 01", w * 0.062f, h * 0.390f, h * 0.025f, DUC_DIM, Paint.Align.LEFT, labels, true)
    drawRoundRect(DUC_GREEN.copy(alpha = 0.20f), Offset(w * 0.225f, h * 0.360f), Size(w * 0.115f, h * 0.042f), CornerRadius(4f, 4f))
    gText("-0.24 s", w * 0.282f, h * 0.390f, h * 0.024f, DUC_GREEN, Paint.Align.CENTER, digits, true)

    gText("01'42\"18", w * 0.062f, h * 0.478f, h * 0.070f, DUC_INK, Paint.Align.LEFT, digits, true)
    gText("BEST  01'41\"94", w * 0.062f, h * 0.525f, h * 0.025f, DUC_AMBER, Paint.Align.LEFT, digits, true)

    drawLine(DUC_LINE, Offset(w * 0.062f, h * 0.550f), Offset(w * 0.340f, h * 0.550f), 1.2f)
    drawMotorcycleLeanSilhouette(w * 0.125f, h * 0.642f, h * 0.088f, ctx.telemetry.leanAngleDeg.toFloat(), DUC_RED, DUC_DIM)
    val leanDeg = abs(ctx.telemetry.leanAngleDeg).roundToInt()
    val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
    gText("LEAN  ${leanDeg}°", w * 0.205f, h * 0.635f, h * 0.032f, DUC_INK, Paint.Align.LEFT, digits, true)
    gText("MAX   ${peak}°", w * 0.205f, h * 0.688f, h * 0.026f, DUC_DIM, Paint.Align.LEFT, digits, true)

    // 3) Merkez Dev Yamuk Ducati GEAR Kapsülü
    val gx = w * 0.405f
    val gy = h * 0.355f
    val gw = w * 0.185f
    val gh = h * 0.365f
    val gearSlant = w * 0.022f
    val gearBorder = when {
        ctx.telemetry.isQuickshifterActive() -> RL_CYAN
        ctx.isNeutral -> DUC_GREEN
        ctx.telemetry.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW -> DUC_RED
        else -> DUC_INK
    }
    val gPath = Path().apply {
        moveTo(gx + gearSlant, gy)
        lineTo(gx + gw + gearSlant, gy)
        lineTo(gx + gw, gy + gh)
        lineTo(gx, gy + gh)
        close()
    }
    drawPath(gPath, Brush.verticalGradient(listOf(Color(0xFF1A202B), Color(0xFF0A0D13)), gy, gy + gh))
    drawPath(gPath, gearBorder, style = Stroke(width = 4.2f))
    val gearStr = if (ctx.isNeutral) "N" else ctx.telemetry.currentGear.coerceIn(1, 8).toString()
    val gearColor = if (ctx.isNeutral) DUC_GREEN else DUC_INK
    gText("GEAR", gx + gw * 0.56f, gy + gh * 0.16f, h * 0.024f, DUC_DIM, Paint.Align.CENTER, labels, true)
    gText(gearStr, gx + gw * 0.52f, gy + gh * 0.80f, h * 0.235f, gearColor, Paint.Align.CENTER, digits, true, italic = true)

    // 4) Sağ Ducati Corse Renkli Elektronik Sütunu
    drawDucatiElectronicsMatrix(ctx, w * 0.640f, h * 0.340f, w * 0.315f, h * 0.390f)

    // 5) Alt Tam Genişlik Hız + Sıcaklık + Yakıt (veya V4 2025 PWR/TRQ) Durum Bandı
    drawBeveledModule(w * 0.045f, h * 0.760f, w * 0.910f, h * 0.125f, cornerPx = 6f, border = DUC_LINE)
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.235f, h * 0.858f, h * 0.105f, DUC_INK, DUC_DIM, digits, Paint.Align.RIGHT, italic = true)
    drawLine(DUC_LINE, Offset(w * 0.320f, h * 0.780f), Offset(w * 0.320f, h * 0.865f), 1.4f)
    if (ctx.spec.skinId == "ducati_panigale_v4_2025") {
        val pwrPct = (ctx.rpmRatio * 100f).roundToInt().coerceIn(0, 100)
        val trqPct = ((ctx.telemetry.throttlePositionRatio * 100.0).takeIf { it > 1.0 } ?: (ctx.rpmRatio * 88.0)).roundToInt().coerceIn(0, 100)
        gText("PWR $pwrPct%  ·  TRQ $trqPct%", w * 0.350f, h * 0.815f, h * 0.026f, DUC_GREEN, Paint.Align.LEFT, digits, true)
    } else {
        gText("ENG TEMP  ${formatTemp(ctx.telemetry.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.350f, h * 0.815f, h * 0.026f, DUC_INK, Paint.Align.LEFT, digits, true)
    }
    gText("TRIP  ${ctx.formatTrip()}  ·  RNG ${ctx.formatRange()}", w * 0.350f, h * 0.860f, h * 0.024f, DUC_DIM, Paint.Align.LEFT, digits, true)
    drawDucatiFuelStrip(ctx, w * 0.720f, h * 0.805f, w * 0.205f, h * 0.032f)
}

private fun maxKClamp(v: Float): Float = if (v <= 0.1f) 10f else v

private fun DrawScope.drawDucatiRoadDialLayout(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val cx = w * 0.46f
    val cy = h * 0.52f
    val r = min(w * 0.21f, h * 0.365f)
    val maxK = (ctx.maxRpm / 1000.0).coerceIn(10.0, 20.0).toFloat()

    drawMetallicDialBezel(cx, cy, r * 1.07f, r * 0.085f, Color(0xFFD0D8E4))
    drawRecessedDialFace(cx, cy, r * 0.985f, Color(0xFF1A202B))
    drawTickRing(cx, cy, r * 0.89f, 135f, 270f, maxK.roundToInt(), 2, DUC_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, r * 0.12f) {
        it.toString()
    }
    val needleAngle = 135f + 270f * ctx.rpmRatio.coerceIn(0f, 1f)
    // İçi boş çevre ibresi: ortadaki vites rozetini asla kesmez!
    drawHollowPerimeterNeedle(cx, cy, r * 0.56f, r * 0.91f, needleAngle, DUC_RED, r * 0.032f, DUC_RED, DUC_LINE)
    drawGearBadge(ctx, cx, cy + r * 0.14f, r * 0.44f, DUC_RED, DUC_INK, ctx.type.digits)

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.20f, h * 0.52f, h * 0.20f, DUC_INK, DUC_DIM, ctx.type.digits, Paint.Align.RIGHT, italic = true)
    gText("TRIP ${ctx.formatTrip()}", w * 0.045f, h * 0.74f, h * 0.032f, DUC_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("ODO ${ctx.formatOdometer()}", w * 0.045f, h * 0.80f, h * 0.028f, DUC_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    drawDucatiElectronicsMatrix(ctx, w * 0.71f, h * 0.24f, w * 0.25f, h * 0.56f)
}

private fun DrawScope.drawDucatiFuelStrip(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    gText("E", x, y + h, h * 0.95f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val segs = 6
    val segStart = x + w * 0.14f
    val segW = (w * 0.72f) / segs
    val fuel = ctx.telemetry.fuelLevelRatio.coerceIn(0f, 1f)
    for (i in 0 until segs) {
        val thr = (i + 1).toFloat() / segs
        val lit = fuel >= thr - 0.08f
        val col = if (lit) (if (i == 0 && fuel <= 0.16f) DUC_AMBER else DUC_INK) else Color(0xFF1F2631)
        drawRect(col, Offset(segStart + i * segW, y), Size((segW - 2.5f).coerceAtLeast(2f), h))
    }
    gText("F", x + w * 0.90f, y + h, h * 0.95f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
}

private fun DrawScope.drawDucatiElectronicsMatrix(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    val t = ctx.telemetry
    val items = listOf(
        Triple("DTC", if (t.isTcLampFlashing()) "ACT" else "2", t.isTcLampFlashing()),
        Triple("DWC", if (t.wheelieAngleDeg > 5.0) "ACT" else "2", t.wheelieAngleDeg > 5.0),
        Triple("DSC", "1", false),
        Triple("EBC", "2", false),
        Triple("DQS", if (t.isQuickshifterActive()) "SHFT" else "U/D", t.isQuickshifterActive()),
    )
    val rowH = (h - 5f * (items.size - 1)) / items.size
    items.forEachIndexed { idx, (name, valStr, alert) ->
        val top = y + idx * (rowH + 5f)
        drawBeveledModule(x, top, w, rowH, cornerPx = 5f, accentTop = if (alert) DUC_AMBER else null, border = if (alert) DUC_AMBER else DUC_LINE)
        drawCircle(if (alert) DUC_AMBER else DUC_CORSE_GREEN, rowH * 0.09f, Offset(x + w * 0.07f, top + rowH * 0.52f))
        gText(name, x + w * 0.15f, top + rowH * 0.68f, rowH * 0.46f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        val pillW = w * 0.26f
        val pillX = x + w * 0.70f
        drawRoundRect(
            color = if (alert) DUC_AMBER.copy(alpha = 0.25f) else DUC_RED.copy(alpha = 0.16f),
            topLeft = Offset(pillX, top + rowH * 0.16f),
            size = Size(pillW, rowH * 0.68f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        gText(valStr, pillX + pillW * 0.5f, top + rowH * 0.67f, rowH * 0.46f, if (alert) DUC_AMBER else DUC_INK, Paint.Align.CENTER, ctx.type.digits, true)
    }
}
