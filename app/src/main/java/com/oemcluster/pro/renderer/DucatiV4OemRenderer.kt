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

private val DUC_BG = Color(0xFF050608)
private val DUC_PANEL = Color(0xFF101318)
private val DUC_SLOT = Color(0xFF232832)
private val DUC_RED = Color(0xFFFF1E27)
private val DUC_AMBER = Color(0xFFFFA800)
private val DUC_INK = Color(0xFFF6F8FB)
private val DUC_DIM = Color(0xFF8C96A6)
private val DUC_GREEN = Color(0xFF009246)
private val DUC_LINE = Color(0xFF2B323E)

/**
 * 1:1 Ducati Panigale V4 / Streetfighter V4S 6.9" TFT Kokpit Renderlayıcı.
 * - TRACK EVO: MotoGP yükselen eğri RPM şeridi, kutulu vites, eğim yayı ve DTC/DWC/DSC/EBC/DQS matrisi
 * - ROAD: Klasik Ducati dairesel devir kadranı + cadde yol bilgisayarı
 */
internal fun DrawScope.drawDucatiV4OemCluster(ctx: GaugeContext) {
    drawRect(DUC_BG, Offset.Zero, Size(ctx.w, ctx.h))
    val mode = ducatiV4ModeFor(ctx.subMode, ctx.subModeIndex)
    drawDucatiTricoloreHeader(ctx)
    when (mode) {
        DucatiV4Mode.TRACK_EVO -> drawDucatiTrackEvoLayout(ctx)
        DucatiV4Mode.ROAD -> drawDucatiRoadDialLayout(ctx)
    }
    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawDucatiTricoloreHeader(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val flashRed = t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn
    if (flashRed) {
        drawRect(DUC_RED.copy(alpha = 0.28f), Offset.Zero, Size(w, h * 0.085f))
    }

    val triW = w * 0.14f
    val triX = w * 0.5f - triW * 0.5f
    drawRect(DUC_GREEN, Offset(triX, h * 0.012f), Size(triW * 0.333f, h * 0.008f))
    drawRect(Color.White, Offset(triX + triW * 0.333f, h * 0.012f), Size(triW * 0.334f, h * 0.008f))
    drawRect(DUC_RED, Offset(triX + triW * 0.667f, h * 0.012f), Size(triW * 0.333f, h * 0.008f))

    val modeLabel = ctx.subMode.ifBlank { "RACE A" }.uppercase()
    gText(modeLabel, w * 0.045f, h * 0.068f, h * 0.034f, DUC_RED, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.036f, DUC_INK, Paint.Align.RIGHT, ctx.type.digits, true)
}

private fun DrawScope.drawDucatiTrackEvoLayout(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val digits = ctx.type.digits
    val labels = ctx.type.label

    // 1) Panigale V4 yükselen kavisli devir şeridi (0..16 x1000 RPM)
    val segCount = 48
    val maxScaleK = (ctx.maxRpm / 1000.0).coerceIn(10.0, 17.0).toFloat()
    val startX = w * 0.055f
    val spanX = w * 0.890f
    val gap = spanX * 0.004f
    val stepX = spanX / segCount

    for (i in 0 until segCount) {
        val ratio = i.toFloat() / (segCount - 1).coerceAtLeast(1)
        val x = startX + i * stepX
        // 0..35% tabanda alçak yatay, 35..100% MotoGP açılı yükselme + genişleyen yükseklik
        val lift = if (ratio < 0.32f) 0f else ((ratio - 0.32f) / 0.68f) * h * 0.095f
        val barH = h * (0.042f + (if (ratio < 0.32f) 0.008f else ((ratio - 0.32f) / 0.68f) * 0.065f))
        val topY = h * 0.255f - lift - barH

        val inRedline = ratio >= ctx.redlineRatio
        val lit = ctx.rpmRatio >= ratio
        val segColor = when {
            !lit && inRedline -> DUC_RED.copy(alpha = 0.24f)
            !lit -> DUC_SLOT
            inRedline -> DUC_RED
            ratio >= 0.78f -> DUC_AMBER
            else -> DUC_INK
        }
        drawRect(segColor, Offset(x, topY), Size((stepX - gap).coerceAtLeast(2f), barH))
    }

    // RPM ölçek rakamları
    val stepK = if (maxScaleK > 12f) 2 else 1
    var k = 0
    while (k <= maxScaleK.toInt()) {
        val r = (k / maxScaleK).coerceIn(0f, 1f)
        val lx = startX + r * (spanX - stepX * 0.5f)
        val lift = if (r < 0.32f) 0f else ((r - 0.32f) / 0.68f) * h * 0.095f
        val barH = h * (0.042f + (if (r < 0.32f) 0.008f else ((r - 0.32f) / 0.68f) * 0.065f))
        val ly = h * 0.255f - lift - barH - h * 0.016f
        val col = if (r >= ctx.redlineRatio) DUC_RED else DUC_INK
        gText(k.toString(), lx, ly, h * 0.032f, col, Paint.Align.CENTER, digits, true)
        k += stepK
    }
    gText("x1000 RPM", w * 0.055f, h * 0.295f, h * 0.024f, DUC_DIM, Paint.Align.LEFT, labels, true)

    // 2) Orta blok: Hız (sol-orta) + büyük vites kutusu (orta)
    val midY = h * 0.585f
    drawSpeed(
        speedValue = ctx.speedValue,
        unit = ctx.speedUnit,
        x = w * 0.34f,
        y = midY,
        digitSize = h * 0.23f,
        fg = DUC_INK,
        muted = DUC_DIM,
        family = digits,
        align = Paint.Align.RIGHT,
        italic = false,
    )

    val boxW = w * 0.135f
    val boxH = h * 0.275f
    val boxX = w * 0.44f
    val boxY = h * 0.405f
    val gearBorder = when {
        ctx.telemetry.isQuickshifterActive() -> RL_CYAN
        ctx.isNeutral -> Color(0xFF1CE076)
        ctx.telemetry.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW -> DUC_RED
        else -> DUC_LINE
    }
    drawRoundRect(DUC_PANEL, Offset(boxX, boxY), Size(boxW, boxH), CornerRadius(8f, 8f))
    drawRoundRect(gearBorder, Offset(boxX, boxY), Size(boxW, boxH), CornerRadius(8f, 8f), style = Stroke(width = 3.5f))
    gText("GEAR", boxX + boxW * 0.5f, boxY + h * 0.038f, h * 0.025f, DUC_DIM, Paint.Align.CENTER, labels, true)
    val gearStr = if (ctx.isNeutral) "N" else ctx.telemetry.currentGear.coerceIn(1, 8).toString()
    val gearColor = if (ctx.isNeutral) Color(0xFF1CE076) else DUC_INK
    gText(gearStr, boxX + boxW * 0.5f, boxY + boxH * 0.78f, h * 0.185f, gearColor, Paint.Align.CENTER, digits, true)

    // 3) Sol Telemetri Sütunu: Lap, Eğim, Soğutma Suyu, Yakıt
    gText("LAP  01   0:00.0", w * 0.045f, h * 0.735f, h * 0.032f, DUC_INK, Paint.Align.LEFT, digits, true)
    gText("TEMP ${formatTemp(ctx.telemetry.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.045f, h * 0.790f, h * 0.030f, DUC_DIM, Paint.Align.LEFT, digits, true)
    drawDucatiLeanBadge(ctx, w * 0.16f, h * 0.42f, h * 0.085f)
    drawDucatiFuelStrip(ctx, w * 0.045f, h * 0.835f, w * 0.24f, h * 0.024f)

    // 4) Sağ Ducati Corse Elektronik Matrisi (DTC / DWC / DSC / EBC / DQS)
    drawDucatiElectronicsMatrix(ctx, w * 0.625f, h * 0.365f, w * 0.330f, h * 0.485f)
}

private fun DrawScope.drawDucatiRoadDialLayout(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val cx = w * 0.46f
    val cy = h * 0.52f
    val r = min(w * 0.22f, h * 0.36f)
    val maxK = (ctx.maxRpm / 1000.0).coerceIn(10.0, 17.0).toFloat()

    drawDialFace(cx, cy, r, ctx.palette, chrome = false, cream = false, u = ctx.u)
    drawTickRing(cx, cy, r * 0.92f, 135f, 270f, maxK.roundToInt(), 2, DUC_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, r * 0.12f) {
        it.toString()
    }
    drawNeedle(cx, cy, 135f + 270f * ctx.rpmRatio.coerceIn(0f, 1f), r * 0.78f, ctx.u, DUC_RED)
    drawGearBadge(ctx, cx, cy + r * 0.46f, r * 0.42f, DUC_RED, DUC_INK, ctx.type.digits)

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.19f, h * 0.52f, h * 0.19f, DUC_INK, DUC_DIM, ctx.type.digits, Paint.Align.RIGHT)
    gText("TRIP ${ctx.formatTrip()}", w * 0.045f, h * 0.74f, h * 0.032f, DUC_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("ODO ${ctx.formatOdometer()}", w * 0.045f, h * 0.80f, h * 0.028f, DUC_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    drawDucatiElectronicsMatrix(ctx, w * 0.70f, h * 0.24f, w * 0.26f, h * 0.56f)
}

private fun DrawScope.drawDucatiLeanBadge(ctx: GaugeContext, cx: Float, cy: Float, r: Float) {
    drawArc(DUC_LINE, 180f, 180f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(width = 4f))
    val lean = ctx.telemetry.leanAngleDeg.roundToInt()
    val rad = (-90.0 + ctx.telemetry.leanAngleDeg.coerceIn(-60.0, 60.0)) * PI / 180.0
    drawCircle(DUC_RED, 5f, Offset(cx + (r * cos(rad)).toFloat(), cy + (r * sin(rad)).toFloat()))
    gText("${abs(lean).toString().padStart(2, '0')}°", cx, cy - r * 0.10f, r * 0.62f, DUC_INK, Paint.Align.CENTER, ctx.type.digits, true)
    val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
    gText("MAX ${peak}°", cx, cy + r * 0.34f, r * 0.28f, DUC_DIM, Paint.Align.CENTER, ctx.type.label, true)
}

private fun DrawScope.drawDucatiFuelStrip(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    gText("E", x, y + h, h * 1.0f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val segs = 8
    val segStart = x + w * 0.10f
    val segW = (w * 0.80f) / segs
    val fuel = ctx.telemetry.fuelLevelRatio.coerceIn(0f, 1f)
    for (i in 0 until segs) {
        val thr = (i + 1).toFloat() / segs
        val lit = fuel >= thr - 0.08f
        val col = if (lit) (if (i == 0 && fuel <= 0.16f) DUC_AMBER else DUC_INK) else DUC_SLOT
        drawRect(col, Offset(segStart + i * segW, y), Size((segW - 3f).coerceAtLeast(2f), h))
    }
    gText("F", x + w * 0.94f, y + h, h * 1.0f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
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
    val rowH = (h - 4f * (items.size - 1)) / items.size
    items.forEachIndexed { idx, (name, valStr, alert) ->
        val top = y + idx * (rowH + 4f)
        drawRoundRect(
            color = if (alert) DUC_AMBER.copy(alpha = 0.22f) else DUC_PANEL,
            topLeft = Offset(x, top),
            size = Size(w, rowH),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
            color = if (alert) DUC_AMBER else DUC_LINE,
            topLeft = Offset(x, top),
            size = Size(w, rowH),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 1.5f),
        )
        gText(name, x + w * 0.10f, top + rowH * 0.68f, rowH * 0.48f, DUC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(valStr, x + w * 0.90f, top + rowH * 0.68f, rowH * 0.52f, if (alert) DUC_AMBER else DUC_INK, Paint.Align.RIGHT, ctx.type.digits, true)
    }
}
