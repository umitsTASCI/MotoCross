package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.abs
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

private val R1_BG = Color(0xFF05070A)
private val R1_PANEL = Color(0xFF0F141C)
private val R1_SLOT = Color(0xFF1F2734)
private val R1_INK = Color(0xFFF6F9FC)
private val R1_DIM = Color(0xFF8C97A8)
private val R1_CYAN = Color(0xFF00E5FF)
private val R1_GREEN = Color(0xFF1AE67A)
private val R1_YELLOW = Color(0xFFFFD600)
private val R1_ORANGE = Color(0xFFFF7A00)
private val R1_RED = Color(0xFFFF1E27)
private val R1_LINE = Color(0xFF283242)

/**
 * 1:1 Yamaha YZF-R1 / R1M 4.2" TFT Kokpit Renderlayıcı.
 * - TRACK: Sıkıştırılmış 0–8k taban + yükselen renk bloklu 8–16k yarış devir eğrisi,
 *          çift FR BRAKE / ACCEL barları, 7-hücreli YRC matrisi + büyük kutulu vites
 * - STREET: Lineer 0–16k devir yayı + cadde yol bilgisayarı (TRIP / RANGE / TEMP)
 */
internal fun DrawScope.drawYamahaR1OemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val mode = yamahaR1ModeFor(ctx.subMode, ctx.subModeIndex)
    val t = ctx.telemetry

    drawRect(R1_BG, Offset.Zero, Size(w, h))

    // Üst beyaz shift flash barı (R1 gerçek vites flaşı)
    val flashShift = t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn
    if (flashShift) {
        drawRect(R1_INK, Offset(w * 0.04f, h * 0.015f), Size(w * 0.92f, h * 0.032f))
    } else {
        drawRect(R1_SLOT, Offset(w * 0.04f, h * 0.018f), Size(w * 0.92f, h * 0.014f))
    }

    drawR1SteppedTach(ctx, mode)

    // Sol Hız + Mod Başlığı
    val modeTag = if (mode == YamahaR1Mode.TRACK) "TRACK · MODE A" else "STREET · MODE B"
    gText(modeTag, w * 0.045f, h * 0.115f, h * 0.032f, R1_CYAN, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.115f, h * 0.034f, R1_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    drawSpeed(
        speedValue = ctx.speedValue,
        unit = ctx.speedUnit,
        x = w * 0.34f,
        y = h * 0.56f,
        digitSize = h * 0.23f,
        fg = R1_INK,
        muted = R1_DIM,
        family = ctx.type.digits,
        align = Paint.Align.RIGHT,
    )

    if (mode == YamahaR1Mode.TRACK) {
        gText("LAP 01  0:00.0", w * 0.045f, h * 0.695f, h * 0.030f, R1_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("BEST   --:--.-", w * 0.045f, h * 0.745f, h * 0.026f, R1_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        gText("TRIP ${ctx.formatTrip()}", w * 0.045f, h * 0.695f, h * 0.030f, R1_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE ${ctx.formatRange()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.045f, h * 0.745f, h * 0.026f, R1_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    }

    // Merkez Büyük R1 Vites Kutusu
    drawR1GearBox(ctx, w * 0.43f, h * 0.385f, w * 0.135f, h * 0.29f)

    // Sağ Çift FR BRAKE / ACCEL Telemetri Barları
    drawR1TelemetryBars(ctx, w * 0.62f, h * 0.37f, w * 0.335f, h * 0.36f)

    // Alt 7-Hücreli YRC Elektronik Matrisi
    drawYrcBottomMatrix(ctx, w * 0.045f, h * 0.785f, w * 0.910f, h * 0.110f)

    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawR1SteppedTach(ctx: GaugeContext, mode: YamahaR1Mode) {
    val w = ctx.w
    val h = ctx.h
    val bars = 42
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val stepX = spanX / bars
    val gap = (stepX * 0.18f).coerceAtLeast(2f)

    for (i in 0 until bars) {
        val norm = i.toFloat() / (bars - 1).coerceAtLeast(1)
        val x = startX + i * stepX
        val curve = if (mode == YamahaR1Mode.TRACK) {
            if (norm < 0.28f) 0f else ((norm - 0.28f) / 0.72f)
        } else {
            norm * 0.65f
        }
        val lift = curve * h * 0.115f
        val barH = h * (0.040f + curve * 0.068f)
        val topY = h * 0.325f - lift - barH

        val inRed = norm >= ctx.redlineRatio
        val lit = ctx.rpmRatio >= norm
        val col = when {
            !lit && inRed -> R1_RED.copy(alpha = 0.25f)
            !lit -> R1_SLOT
            norm >= ctx.redlineRatio -> R1_RED
            norm >= 0.78f -> R1_ORANGE
            norm >= 0.62f -> R1_YELLOW
            norm >= 0.42f -> R1_GREEN
            else -> R1_CYAN
        }
        drawRect(col, Offset(x, topY), Size((stepX - gap).coerceAtLeast(2f), barH))
    }

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(8, 16)
    var k = 0
    while (k <= maxK) {
        val ratio = (k / maxK.toFloat()).coerceIn(0f, 1f)
        val curve = if (mode == YamahaR1Mode.TRACK) {
            if (ratio < 0.28f) 0f else ((ratio - 0.28f) / 0.72f)
        } else {
            ratio * 0.65f
        }
        val lx = startX + ratio * (spanX - stepX)
        val ly = h * 0.325f - curve * h * 0.115f - h * (0.040f + curve * 0.068f) - h * 0.015f
        gText(k.toString(), lx, ly, h * 0.028f, if (ratio >= ctx.redlineRatio) R1_RED else R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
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
    drawRoundRect(R1_PANEL, Offset(x, y), Size(w, h), CornerRadius(6f, 6f))
    drawRoundRect(border, Offset(x, y), Size(w, h), CornerRadius(6f, 6f), style = Stroke(width = 3.5f))
    gText("GEAR", x + w * 0.5f, y + h * 0.14f, h * 0.095f, R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
    val label = if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString()
    val color = if (ctx.isNeutral) R1_GREEN else R1_INK
    gText(label, x + w * 0.5f, y + h * 0.80f, h * 0.66f, color, Paint.Align.CENTER, ctx.type.digits, true)
}

private fun DrawScope.drawR1TelemetryBars(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    val t = ctx.telemetry
    val brakeRatio = ((-t.longitudinalG).coerceAtLeast(0.0) / 1.2).toFloat().coerceIn(0f, 1f)
    val accelRatio = max((t.longitudinalG.coerceAtLeast(0.0) / 1.1).toFloat(), ctx.rpmRatio * 0.45f).coerceIn(0f, 1f)

    drawRoundRect(R1_PANEL, Offset(x, y), Size(w, h), CornerRadius(6f, 6f))
    drawRoundRect(R1_LINE, Offset(x, y), Size(w, h), CornerRadius(6f, 6f), style = Stroke(width = 1.5f))

    val halfW = w * 0.44f
    drawVerticalBarCell(x + w * 0.04f, y + h * 0.08f, halfW, h * 0.84f, "FR BRAKE", brakeRatio, R1_ORANGE, ctx)
    drawVerticalBarCell(x + w * 0.52f, y + h * 0.08f, halfW, h * 0.84f, "ACCEL / G", accelRatio, R1_GREEN, ctx)
}

private fun DrawScope.drawVerticalBarCell(
    x: Float, y: Float, w: Float, h: Float, title: String, ratio: Float, fillColor: Color, ctx: GaugeContext,
) {
    gText(title, x + w * 0.5f, y + h * 0.14f, h * 0.09f, R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
    val trackTop = y + h * 0.22f
    val trackH = h * 0.72f
    val segs = 10
    val segH = trackH / segs
    for (i in 0 until segs) {
        val thr = (i + 1).toFloat() / segs
        val lit = ratio >= thr - 0.06f
        val sy = trackTop + trackH - (i + 1) * segH
        drawRect(if (lit) fillColor else R1_SLOT, Offset(x + w * 0.16f, sy + 2f), Size(w * 0.68f, (segH - 4f).coerceAtLeast(2f)))
    }
}

private fun DrawScope.drawYrcBottomMatrix(ctx: GaugeContext, x: Float, y: Float, w: Float, h: Float) {
    val t = ctx.telemetry
    val cells = listOf(
        Triple("PWR", "1", false),
        Triple("TCS", if (t.isTcLampFlashing()) "ACT" else "3", t.isTcLampFlashing()),
        Triple("SCS", "2", false),
        Triple("LIF", if (t.wheelieAngleDeg > 5.0) "ACT" else "2", t.wheelieAngleDeg > 5.0),
        Triple("QSS", if (t.isQuickshifterActive()) "SHFT" else "1", t.isQuickshifterActive()),
        Triple("EBM", "2", false),
        Triple("BC", if (t.isAbsLampOn()) "ACT" else "1", t.isAbsLampOn()),
    )
    val cellW = (w - 6f * (cells.size - 1)) / cells.size
    cells.forEachIndexed { i, (label, value, alert) ->
        val cx = x + i * (cellW + 6f)
        val border = if (alert) R1_YELLOW else R1_LINE
        drawRoundRect(if (alert) R1_YELLOW.copy(alpha = 0.2f) else R1_PANEL, Offset(cx, y), Size(cellW, h), CornerRadius(4f, 4f))
        drawRoundRect(border, Offset(cx, y), Size(cellW, h), CornerRadius(4f, 4f), style = Stroke(width = 1.5f))
        gText(label, cx + cellW * 0.5f, y + h * 0.38f, h * 0.24f, R1_DIM, Paint.Align.CENTER, ctx.type.label, true)
        gText(value, cx + cellW * 0.5f, y + h * 0.80f, h * 0.36f, if (alert) R1_YELLOW else R1_INK, Paint.Align.CENTER, ctx.type.digits, true)
    }
}
