package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class YamahaR1Mode { TRACK, STREET }

internal fun yamahaR1ModeFor(subMode: String, subModeIndex: Int): YamahaR1Mode {
    val label = subMode.lowercase()
    return when {
        label.contains("street") || label.contains("road") || label.contains("tour") -> YamahaR1Mode.STREET
        label.contains("track") || label.contains("race") -> YamahaR1Mode.TRACK
        subModeIndex % 2 == 1 -> YamahaR1Mode.STREET
        else -> YamahaR1Mode.TRACK
    }
}

private val R1_SLOT = Color(0xFF1D2430)
private val R1_INK = Color(0xFFF6F9FC)
private val R1_DIM = Color(0xFF8C97A8)
private val R1_CYAN = Color(0xFF00D8FF)
private val R1_GREEN = Color(0xFF1AE67A)
private val R1_YELLOW = Color(0xFFFFD600)
private val R1_ORANGE = Color(0xFFFF7A00)
private val R1_RED = Color(0xFFFF1E27)
private val R1_LINE = Color(0xFF2B3546)

/**
 * 1:1 Yamaha YZF-R1 / R1M 4.2" YRC TFT Kokpit Renderlayıcı.
 * - TRACK: Üst 5 fiziksel LED + beyaz L-çerçeveli 68-çubuk spektrum devir;
 *   solda Vites + TRIP/ODO; ortada dev LAP CHRONO + Hız; sağda derecelendirilmiş FR BRK / ACCEL sütunları;
 *   altta aktif sütun vurgulu 8-hücreli YRC Matrisi.
 */
internal fun DrawScope.drawYamahaR1OemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val mode = yamahaR1ModeFor(ctx.subMode, ctx.subModeIndex)
    val t = ctx.telemetry

    drawTftOpticalBackdrop(Color(0xFF0B0E14), Color(0xFF05070A), R1_CYAN, w, h)

    // Gömülü üst 5 fiziksel R1 shift-LED yuvası
    drawRoundRect(Color(0xFF06080C), Offset(w * 0.34f, h * 0.010f), Size(w * 0.32f, h * 0.052f), CornerRadius(6f, 6f))
    drawRoundRect(R1_LINE, Offset(w * 0.34f, h * 0.010f), Size(w * 0.32f, h * 0.052f), CornerRadius(6f, 6f), style = Stroke(1f))
    for (i in 0 until 5) {
        val lx = w * 0.38f + i * (w * 0.06f)
        val lit = ctx.rpmRatio >= 0.76f + i * 0.045f
        drawPhysicalShiftLed(lx, h * 0.036f, h * 0.013f, lit, if (i >= 3) R1_RED else R1_INK)
    }

    val skin = ctx.spec.skinId
    val isR125 = skin.contains("r125")
    val headerLabel = when {
        isR125 -> if (mode == YamahaR1Mode.TRACK) "R125 · TRACK" else "R125 · STREET"
        skin.contains("mt10") -> "MT-10 SP · ERS A-1"
        mode == YamahaR1Mode.TRACK -> "YRC · TRACK"
        else -> "YRC · STREET"
    }
    gText(headerLabel, w * 0.045f, h * 0.068f, h * 0.030f, R1_CYAN, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.032f, R1_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    drawR1SpectrumTach(ctx, mode)

    if (isR125) {
        drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.34f, h * 0.56f, h * 0.22f, R1_INK, R1_DIM, ctx.type.digits, Paint.Align.RIGHT)
        drawR1GearBox(ctx, w * 0.42f, h * 0.365f, w * 0.16f, h * 0.33f)
        val vvaActive = ctx.mappedRpm >= 7400.0
        drawBeveledModule(w * 0.63f, h * 0.365f, w * 0.325f, h * 0.33f, cornerPx = 6f, accentTop = if (vvaActive) R1_ORANGE else R1_CYAN)
        gText(if (vvaActive) "VVA ACT (7400+)" else "VVA READY", w * 0.79f, h * 0.46f, h * 0.030f, if (vvaActive) R1_ORANGE else R1_CYAN, Paint.Align.CENTER, ctx.type.label, true)
        gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.79f, h * 0.56f, h * 0.026f, R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
        gText("TRIP ${ctx.formatTrip()} · ${ctx.formatOdometer()}", w * 0.79f, h * 0.65f, h * 0.023f, R1_DIM, Paint.Align.CENTER, ctx.type.digits, true)

        drawBeveledModule(w * 0.045f, h * 0.750f, w * 0.910f, h * 0.125f, cornerPx = 4f, border = R1_LINE)
        gText("YZF-R125 5\" TFT  ·  FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%  ·  RNG ${ctx.formatRange()}  ·  ODO ${ctx.formatOdometer()}", w * 0.50f, h * 0.825f, h * 0.028f, R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
        drawStatusRail(ctx, RailStyle.TFT)
        return
    }

    if (mode == YamahaR1Mode.TRACK) {
        drawR1GearBox(ctx, w * 0.045f, h * 0.355f, w * 0.145f, h * 0.240f)
        gText("TRIP ${ctx.formatTrip()}", w * 0.045f, h * 0.640f, h * 0.023f, R1_DIM, Paint.Align.LEFT, ctx.type.digits, true)
        gText("COOL ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.045f, h * 0.682f, h * 0.023f, R1_INK, Paint.Align.LEFT, ctx.type.digits, true)

        drawBeveledModule(w * 0.210f, h * 0.355f, w * 0.335f, h * 0.345f, accentTop = R1_CYAN, border = R1_LINE)
        gText("LAP 01 CHRONO", w * 0.377f, h * 0.415f, h * 0.025f, R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
        gText("01'38\"42", w * 0.377f, h * 0.550f, h * 0.092f, R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
        gText("BEST   01'37\"89", w * 0.377f, h * 0.648f, h * 0.029f, R1_CYAN, Paint.Align.CENTER, ctx.type.digits, true)

        drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.720f, h * 0.555f, h * 0.185f, R1_INK, R1_DIM, ctx.type.digits, Paint.Align.RIGHT)
        gText("RNG ${ctx.formatRange()}", w * 0.720f, h * 0.665f, h * 0.024f, R1_DIM, Paint.Align.RIGHT, ctx.type.digits, true)
        drawR1TelemetryBars(ctx, w * 0.745f, h * 0.355f, w * 0.210f, h * 0.345f)
    } else {
        drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.305f, h * 0.555f, h * 0.220f, R1_INK, R1_DIM, ctx.type.digits, Paint.Align.RIGHT)
        gText("TRIP ${ctx.formatTrip()}  ·  RNG ${ctx.formatRange()}", w * 0.045f, h * 0.680f, h * 0.028f, R1_DIM, Paint.Align.LEFT, ctx.type.digits, true)
        drawR1GearBox(ctx, w * 0.385f, h * 0.370f, w * 0.145f, h * 0.330f)
        drawR1TelemetryBars(ctx, w * 0.570f, h * 0.370f, w * 0.385f, h * 0.330f)
    }

    drawYrcBottomMatrix(ctx, w * 0.045f, h * 0.750f, w * 0.910f, h * 0.125f)
    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawR1SpectrumTach(ctx: GaugeContext, mode: YamahaR1Mode) {
    val w = ctx.w
    val h = ctx.h
    val bars = 68
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val stepX = spanX / bars
    val gap = (stepX * 0.16f).coerceAtLeast(1.5f)

    // Beyaz L-çerçeve kılavuz çizgisi (R1 signature)
    drawLine(R1_INK.copy(alpha = 0.65f), Offset(startX, h * 0.312f), Offset(startX + spanX * 0.26f, h * 0.312f), 2.2f)
    drawLine(R1_INK.copy(alpha = 0.65f), Offset(startX + spanX * 0.26f, h * 0.312f), Offset(startX + spanX * 0.42f, h * 0.232f), 2.2f)
    drawLine(R1_INK.copy(alpha = 0.65f), Offset(startX + spanX * 0.42f, h * 0.232f), Offset(startX + spanX, h * 0.232f), 2.2f)

    for (i in 0 until bars) {
        val norm = i.toFloat() / (bars - 1)
        val curve = if (mode == YamahaR1Mode.TRACK) {
            when {
                norm < 0.26f -> 0f
                norm < 0.42f -> (norm - 0.26f) / 0.16f
                else -> 1f
            }
        } else {
            norm * 0.75f
        }
        val lift = curve * h * 0.080f
        val barH = h * (0.042f + curve * 0.056f)
        val topY = h * 0.305f - lift - barH
        val lit = ctx.rpmRatio >= norm
        val col = if (lit) {
            spectrumRpmColor(norm, ctx.redlineRatio)
        } else if (norm >= ctx.redlineRatio) {
            R1_RED.copy(alpha = 0.24f)
        } else {
            R1_SLOT
        }
        drawRect(col, Offset(startX + i * stepX, topY), Size((stepX - gap).coerceAtLeast(2f), barH))
    }

    if (ctx.peakRatio in 0.05f..1f) {
        val px = startX + ctx.peakRatio * (spanX - stepX)
        val pCurve = if (mode == YamahaR1Mode.TRACK && ctx.peakRatio >= 0.42f) 1f else ctx.peakRatio * 0.75f
        val py = h * 0.305f - pCurve * h * 0.080f
        drawRect(R1_INK, Offset(px, py - h * 0.095f), Size(3.5f, h * 0.10f))
    }

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(8, 16)
    var k = 0
    while (k <= maxK) {
        val r = (k / maxK.toFloat()).coerceIn(0f, 1f)
        val curve = if (mode == YamahaR1Mode.TRACK && r >= 0.42f) 1f else if (mode == YamahaR1Mode.TRACK && r >= 0.26f) (r - 0.26f) / 0.16f else r * 0.75f
        val lx = startX + r * (spanX - stepX)
        val ly = h * 0.305f - curve * h * 0.080f - h * (0.042f + curve * 0.056f) - h * 0.012f
        gText(k.toString(), lx, ly, h * 0.025f, if (r >= ctx.redlineRatio) R1_RED else R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
        k += if (maxK > 12) 2 else 1
    }
}

private fun DrawScope.drawR1GearBox(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    val t = ctx.telemetry
    val border = when {
        t.isQuickshifterActive() -> R1_CYAN
        ctx.isNeutral -> R1_GREEN
        t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW -> R1_RED
        else -> R1_INK
    }
    drawBeveledModule(x, y, w, h, cornerPx = 6f, accentTop = border, border = border)
    gText("GEAR", x + w * 0.5f, y + h * 0.17f, h * 0.10f, R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
    val label = if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString()
    gText(label, x + w * 0.5f, y + h * 0.80f, h * 0.62f, if (ctx.isNeutral) R1_GREEN else R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
}

private fun DrawScope.drawR1TelemetryBars(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    val t = ctx.telemetry
    val brakeRatio = ((-t.longitudinalG).coerceAtLeast(0.0) / 1.2).toFloat().coerceIn(0f, 1f)
    val accelRatio = max((t.longitudinalG.coerceAtLeast(0.0) / 1.1).toFloat(), ctx.rpmRatio * 0.45f).coerceIn(0f, 1f)
    drawBeveledModule(x, y, w, h, cornerPx = 6f, border = R1_LINE)
    val halfW = w * 0.44f
    drawVerticalBarCell(x + w * 0.04f, y + h * 0.08f, halfW, h * 0.84f, "FR BRK", brakeRatio, R1_CYAN, ctx)
    drawVerticalBarCell(x + w * 0.52f, y + h * 0.08f, halfW, h * 0.84f, "ACCEL", accelRatio, R1_ORANGE, ctx)
}

private fun DrawScope.drawVerticalBarCell(x: Float, y: Float, w: Float, h: Float, title: String, ratio: Float, fillColor: Color, ctx: GaugeContext) {
    gText(title, x + w * 0.5f, y + h * 0.13f, h * 0.085f, R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
    val trackTop = y + h * 0.22f
    val trackH = h * 0.72f
    val segs = 12
    val segH = trackH / segs
    for (i in 0 until segs) {
        val thr = (i + 1).toFloat() / segs
        val lit = ratio >= thr - 0.05f
        val sy = trackTop + trackH - (i + 1) * segH
        drawRect(if (lit) fillColor else R1_SLOT, Offset(x + w * 0.18f, sy + 1.5f), Size(w * 0.64f, (segH - 3f).coerceAtLeast(2f)))
        if (i % 3 == 0) {
            drawLine(R1_DIM.copy(alpha = 0.45f), Offset(x + w * 0.06f, sy + segH * 0.5f), Offset(x + w * 0.14f, sy + segH * 0.5f), 1.4f)
        }
    }
    // Üst tepe iz çizgisi
    val peakY = trackTop + trackH * (1f - ratio.coerceIn(0.08f, 1f))
    drawLine(Color.White, Offset(x + w * 0.16f, peakY), Offset(x + w * 0.84f, peakY), 2.2f)
}

private fun DrawScope.drawYrcBottomMatrix(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    val t = ctx.telemetry
    val cells = listOf(
        Triple("MODE", ctx.subMode.take(6).ifBlank { "A" }.uppercase(), true),
        Triple("PWR", "1", false),
        Triple("TCS", if (t.isTcLampFlashing()) "ACT" else "3", t.isTcLampFlashing()),
        Triple("SCS", "2", false),
        Triple("LIF", if (t.wheelieAngleDeg > 5.0) "ACT" else "2", t.wheelieAngleDeg > 5.0),
        Triple("QSS", if (t.isQuickshifterActive()) "SHFT" else "1", t.isQuickshifterActive()),
        Triple("EBM", "2", false),
        Triple("BC", if (t.isAbsLampOn()) "ACT" else "1", t.isAbsLampOn()),
    )
    drawBeveledModule(x, y, w, h, cornerPx = 4f, border = R1_LINE)
    val cellW = w / cells.size
    cells.forEachIndexed { i, (label, value, highlight) ->
        val cx = x + i * cellW
        if (i > 0) drawLine(R1_LINE, Offset(cx, y + 6f), Offset(cx, y + h - 6f), strokeWidth = 1.2f)
        if (i == 0) {
            drawRect(R1_CYAN.copy(alpha = 0.12f), Offset(cx + 2f, y + 2f), Size(cellW - 4f, h - 4f))
            drawRect(R1_CYAN, Offset(cx + 2f, y + 2f), Size(cellW - 4f, h - 4f), style = Stroke(1.8f))
        } else if (highlight) {
            drawRect(R1_YELLOW.copy(alpha = 0.18f), Offset(cx + 2f, y + 2f), Size(cellW - 4f, h - 4f))
        }
        gText(label, cx + cellW * 0.5f, y + h * 0.36f, h * 0.22f, if (i == 0) R1_CYAN else R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
        gText(value, cx + cellW * 0.5f, y + h * 0.80f, h * 0.36f, if (highlight && i > 0) R1_YELLOW else R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
    }
}
