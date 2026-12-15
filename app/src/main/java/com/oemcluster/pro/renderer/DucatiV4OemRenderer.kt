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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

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
private val DUC_GREEN = Color(0xFF009246)
private val DUC_LINE = Color(0xFF28313F)

/**
 * 1:1 Ducati Panigale V4 / Streetfighter V4S 6.9" TFT Kokpit Renderlayıcı.
 * - TRACK EVO: 5 fiziksel shift-LED, MotoGP Desmosedici hokey-çubuğu devir eğrisi,
 *   eğimli paralelkenar sağ-orta vites kapsülü, canlı yatış silüeti ve DTC/DWC/DSC/EBC/DQS
 * - ROAD: 3B metalik çerçeveli & konik ibreli klasik Panigale dairesel kadranı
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
    val t = ctx.telemetry
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(DUC_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.08f))
    }

    // Üst Ducati Corse Tricolore & 5 fiziksel shift-LED kapsülü
    val triW = w * 0.11f
    val triX = w * 0.045f
    drawRect(DUC_GREEN, Offset(triX, h * 0.014f), Size(triW * 0.333f, h * 0.007f))
    drawRect(Color.White, Offset(triX + triW * 0.333f, h * 0.014f), Size(triW * 0.334f, h * 0.007f))
    drawRect(DUC_RED, Offset(triX + triW * 0.667f, h * 0.014f), Size(triW * 0.333f, h * 0.007f))

    for (i in 0 until 5) {
        val lx = w * 0.42f + i * (w * 0.040f)
        val lit = ctx.rpmRatio >= 0.74f + i * 0.048f
        val ledCol = if (i >= 3) DUC_RED else if (i >= 2) DUC_AMBER else Color.White
        drawPhysicalShiftLed(lx, h * 0.040f, h * 0.013f, lit, ledCol)
    }

    // Kırmızı pahlı Riding Mode rozeti
    val modeLabel = ctx.subMode.ifBlank { if (mode == DucatiV4Mode.TRACK_EVO) "RACE A" else "ROAD" }.uppercase()
    drawBeveledModule(w * 0.045f, h * 0.036f, w * 0.125f, h * 0.048f, cornerPx = 4f, accentTop = DUC_RED, border = DUC_RED.copy(alpha = 0.7f), fillTop = Color(0xFF280B0E), fillBot = Color(0xFF140608))
    gText(modeLabel, w * 0.107f, h * 0.070f, h * 0.028f, DUC_INK, Paint.Align.CENTER, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.034f, DUC_INK, Paint.Align.RIGHT, ctx.type.digits, true)
}

private fun DrawScope.drawDucatiTrackEvoLayout(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val digits = ctx.type.digits
    val labels = ctx.type.label

    // 1) Desmosedici sürekli hokey-çubuğu devir eğrisi (0..16 x1000 RPM)
    val segCount = 52
    val maxScaleK = (ctx.maxRpm / 1000.0).coerceIn(10.0, 17.0).toFloat()
    val startX = w * 0.050f
    val spanX = w * 0.900f
    val stepX = spanX / segCount
    val slant = w * 0.008f

    for (i in 0 until segCount) {
        val ratio = i.toFloat() / (segCount - 1).coerceAtLeast(1)
        val x0 = startX + i * stepX
        val curve = if (ratio < 0.25f) ratio * 0.15f else 0.0375f + ((ratio - 0.25f) / 0.75f)
        val lift = curve * h * 0.115f
        val barH = h * (0.036f + curve * 0.068f)
        val topY = h * 0.275f - lift - barH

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

    // Tepe Devir İzi (Peak Hold İnce Çubuk)
    if (ctx.peakRatio in 0.05f..1f) {
        val px = startX + ctx.peakRatio * (spanX - stepX)
        val pCurve = if (ctx.peakRatio < 0.25f) ctx.peakRatio * 0.15f else 0.0375f + ((ctx.peakRatio - 0.25f) / 0.75f)
        val pTop = h * 0.275f - pCurve * h * 0.115f - h * (0.036f + pCurve * 0.068f)
        drawLine(Color.White, Offset(px + slant, pTop - 3f), Offset(px, pTop + h * 0.085f), strokeWidth = 3f)
    }

    val stepK = if (maxScaleK > 12f) 2 else 1
    var k = 0
    while (k <= maxScaleK.toInt()) {
        val r = (k / maxScaleK).coerceIn(0f, 1f)
        val curve = if (r < 0.25f) r * 0.15f else 0.0375f + ((r - 0.25f) / 0.75f)
        val lx = startX + r * (spanX - stepX)
        val ly = h * 0.275f - curve * h * 0.115f - h * (0.036f + curve * 0.068f) - h * 0.014f
        gText(k.toString(), lx, ly, h * 0.030f, if (r >= ctx.redlineRatio) DUC_RED else DUC_INK, Paint.Align.CENTER, digits, true, italic = true)
        k += stepK
    }

    // 2) Sol Alt: Canlı Spor Motosiklet Yatış Silüeti + Lap Chrono + Yakıt Barı
    drawBeveledModule(w * 0.045f, h * 0.355f, w * 0.165f, h * 0.515f, border = DUC_LINE)
    drawMotorcycleLeanSilhouette(w * 0.127f, h * 0.455f, h * 0.115f, ctx.telemetry.leanAngleDeg.toFloat(), DUC_RED, DUC_DIM)
    val leanDeg = abs(ctx.telemetry.leanAngleDeg).roundToInt()
    val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
    gText("${leanDeg}°  MAX ${peak}°", w * 0.127f, h * 0.590f, h * 0.025f, DUC_INK, Paint.Align.CENTER, digits, true)
    gText("LAP 01  0:00.0", w * 0.060f, h * 0.675f, h * 0.027f, DUC_INK, Paint.Align.LEFT, digits, true)
    gText("TEMP ${formatTemp(ctx.telemetry.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.060f, h * 0.740f, h * 0.025f, DUC_DIM, Paint.Align.LEFT, digits, true)
    drawDucatiFuelStrip(ctx, w * 0.060f, h * 0.795f, w * 0.135f, h * 0.024f)

    // 3) Orta-Sol Büyük İtalik Hız + Sağ-Orta Eğimli Ducati Paralelkenar Vites Kapsülü
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.415f, h * 0.615f, h * 0.245f, DUC_INK, DUC_DIM, digits, Paint.Align.RIGHT, italic = true)

    val gx = w * 0.455f
    val gy = h * 0.395f
    val gw = w * 0.140f
    val gh = h * 0.320f
    val gearSlant = w * 0.018f
    val gearBorder = when {
        ctx.telemetry.isQuickshifterActive() -> RL_CYAN
        ctx.isNeutral -> Color(0xFF1CE076)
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
    drawPath(gPath, Brush.verticalGradient(listOf(Color(0xFF181D26), Color(0xFF0B0E14)), gy, gy + gh))
    drawPath(gPath, gearBorder, style = Stroke(width = 4f))
    val gearStr = if (ctx.isNeutral) "N" else ctx.telemetry.currentGear.coerceIn(1, 8).toString()
    val gearColor = if (ctx.isNeutral) Color(0xFF1CE076) else DUC_INK
    gText(gearStr, gx + gw * 0.52f, gy + gh * 0.78f, h * 0.215f, gearColor, Paint.Align.CENTER, digits, true, italic = true)

    // 4) Sağ Ducati Corse Elektronik Matrisi
    drawDucatiElectronicsMatrix(ctx, w * 0.640f, h * 0.355f, w * 0.315f, h * 0.515f)
}

private fun DrawScope.drawDucatiRoadDialLayout(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val cx = w * 0.46f
    val cy = h * 0.52f
    val r = min(w * 0.21f, h * 0.365f)
    val maxK = (ctx.maxRpm / 1000.0).coerceIn(10.0, 17.0).toFloat()

    drawMetallicDialBezel(cx, cy, r * 1.07f, r * 0.085f, Color(0xFFD0D8E4))
    drawRecessedDialFace(cx, cy, r * 0.985f, Color(0xFF1A202B))
    drawTickRing(cx, cy, r * 0.89f, 135f, 270f, maxK.roundToInt(), 2, DUC_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, r * 0.12f) {
        it.toString()
    }
    val needleAngle = 135f + 270f * ctx.rpmRatio.coerceIn(0f, 1f)
    drawTaperedNeedle(cx, cy, r * 0.76f, r * 0.18f, r * 0.025f, needleAngle, DUC_RED, DUC_RED)
    drawGearBadge(ctx, cx, cy + r * 0.48f, r * 0.40f, DUC_RED, DUC_INK, ctx.type.digits)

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
        drawCircle(if (alert) DUC_AMBER else DUC_GREEN, rowH * 0.09f, Offset(x + w * 0.07f, top + rowH * 0.52f))
        gText(name, x + w * 0.15f, top + rowH * 0.68f, rowH * 0.48f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(valStr, x + w * 0.92f, top + rowH * 0.68f, rowH * 0.52f, if (alert) DUC_AMBER else DUC_INK, Paint.Align.RIGHT, ctx.type.digits, true)
    }
}
