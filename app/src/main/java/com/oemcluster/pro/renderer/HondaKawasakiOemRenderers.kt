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

internal enum class HondaFirebladeMode { CIRCUIT, STREET }

internal fun hondaModeFor(subMode: String, subModeIndex: Int): HondaFirebladeMode {
    val s = subMode.lowercase()
    return when {
        s.contains("street") || s.contains("road") || s.contains("tour") -> HondaFirebladeMode.STREET
        s.contains("circuit") || s.contains("track") || s.contains("race") -> HondaFirebladeMode.CIRCUIT
        subModeIndex % 2 == 1 -> HondaFirebladeMode.STREET
        else -> HondaFirebladeMode.CIRCUIT
    }
}

internal fun isKawasakiSuperchargedSpec(skinId: String, modelName: String): Boolean {
    val s = "$skinId $modelName".lowercase()
    return s.contains("zh2") || s.contains("z_h2") || s.contains("z h2") ||
        s.contains("ninja_h2") || s.contains("ninja h2") || s.contains("h2r") || s.contains("h2 ")
}

private val HRC_BG = Color(0xFF06080C)
private val HRC_PANEL = Color(0xFF0E131B)
private val HRC_SLOT = Color(0xFF202735)
private val HRC_RED = Color(0xFFE60012)
private val HRC_BLUE = Color(0xFF005BAC)
private val HRC_GOLD = Color(0xFFFFB300)
private val HRC_INK = Color(0xFFF6F9FC)
private val HRC_DIM = Color(0xFF8C97A8)

private val KRT_BG = Color(0xFF050806)
private val KRT_PANEL = Color(0xFF0C120E)
private val KRT_SLOT = Color(0xFF1C271F)
private val KRT_GREEN = Color(0xFF00E676)
private val KRT_LIME = Color(0xFF64DD17)
private val KRT_AMBER = Color(0xFFFFAB00)
private val KRT_RED = Color(0xFFFF1E27)
private val KRT_INK = Color(0xFFF4F8F5)
private val KRT_DIM = Color(0xFF8A9A8E)

/**
 * 1:1 Honda CBR1000RR-R Fireblade SP 5" HRC TFT Kokpit Renderlayıcı.
 */
internal fun DrawScope.drawHondaFirebladeOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = hondaModeFor(ctx.subMode, ctx.subModeIndex)
    drawRect(HRC_BG, Offset.Zero, Size(w, h))

    // Üst 5'li HRC yuvarlak shift-light LED kapsülleri
    for (i in 0 until 5) {
        val lx = w * 0.36f + i * (w * 0.07f)
        val ly = h * 0.042f
        val threshold = 0.72f + i * 0.055f
        val lit = ctx.rpmRatio >= threshold
        val ledColor = when {
            !lit -> HRC_SLOT
            i == 4 -> HRC_RED
            i >= 2 -> HRC_GOLD
            else -> Color.White
        }
        drawCircle(ledColor, radius = h * 0.017f, center = Offset(lx, ly))
    }

    gText("HRC · ${mode.name}", w * 0.045f, h * 0.072f, h * 0.032f, HRC_RED, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.072f, h * 0.034f, HRC_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Eğimli Honda Fireblade devir barı (0–16 x1000 RPM)
    val segs = 44
    val barStart = w * 0.045f
    val barSpan = w * 0.910f
    val stepX = barSpan / segs
    for (i in 0 until segs) {
        val norm = i.toFloat() / (segs - 1)
        val arch = sin(norm * PI * 0.75).toFloat()
        val topY = h * (0.285f - arch * 0.115f)
        val barH = h * (0.042f + norm * 0.042f)
        val lit = ctx.rpmRatio >= norm
        val inRed = norm >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> HRC_RED.copy(alpha = 0.25f)
            !lit -> HRC_SLOT
            inRed -> HRC_RED
            norm >= 0.78f -> HRC_GOLD
            else -> HRC_INK
        }
        drawRect(col, Offset(barStart + i * stepX, topY - barH), Size((stepX * 0.78f).coerceAtLeast(2f), barH))
    }
    drawRect(HRC_BLUE.copy(alpha = 0.7f), Offset(barStart, h * 0.305f), Size(barSpan, h * 0.005f))

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(8, 16)
    var k = 0
    while (k <= maxK) {
        val ratio = (k / maxK.toFloat()).coerceIn(0f, 1f)
        val arch = sin(ratio * PI * 0.75).toFloat()
        val lx = barStart + ratio * (barSpan - stepX)
        val ly = h * (0.285f - arch * 0.115f) + h * 0.036f
        gText(k.toString(), lx, ly, h * 0.026f, if (ratio >= ctx.redlineRatio) HRC_RED else HRC_DIM, Paint.Align.CENTER, ctx.type.digits, true)
        k += if (maxK > 12) 2 else 1
    }

    // Orta: Büyük Hız + Sağ-Orta HRC Vites Kutusu + Sağ Telemetri
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.33f, h * 0.59f, h * 0.23f, HRC_INK, HRC_DIM, ctx.type.digits, Paint.Align.RIGHT)

    val gx = w * 0.43f
    val gy = h * 0.40f
    val gw = w * 0.14f
    val gh = h * 0.29f
    val gBorder = if (ctx.isNeutral) Color(0xFF16E07B) else HRC_RED
    drawRoundRect(HRC_PANEL, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f))
    drawRoundRect(gBorder, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f), style = Stroke(width = 3f))
    gText("GEAR", gx + gw * 0.5f, gy + gh * 0.16f, h * 0.024f, HRC_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(
        if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString(),
        gx + gw * 0.5f,
        gy + gh * 0.80f,
        h * 0.18f,
        if (ctx.isNeutral) Color(0xFF16E07B) else HRC_INK,
        Paint.Align.CENTER,
        ctx.type.digits,
        true,
    )

    val rightX = w * 0.63f
    val rightW = w * 0.325f
    drawRoundRect(HRC_PANEL, Offset(rightX, h * 0.39f), Size(rightW, h * 0.31f), CornerRadius(6f, 6f))
    val metricLine = if (mode == HondaFirebladeMode.CIRCUIT) "LAP 01  0:00.0" else "RANGE ${ctx.formatRange()}"
    gText(metricLine, rightX + rightW * 0.08f, h * 0.47f, h * 0.032f, HRC_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}° (MAX ${max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()}°)", rightX + rightW * 0.08f, h * 0.55f, h * 0.028f, HRC_GOLD, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TEMP  ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   BAT ${ctx.formatBattery()}", rightX + rightW * 0.08f, h * 0.63f, h * 0.027f, HRC_DIM, Paint.Align.LEFT, ctx.type.digits, true)

    // Alt 5'li HRC Parametre Kutuları (P / T / W / EB / QS)
    val hrcPills = listOf(
        Triple("P", "1", false),
        Triple("T", if (t.isTcLampFlashing()) "ACT" else "3", t.isTcLampFlashing()),
        Triple("W", if (t.wheelieAngleDeg > 5.0) "ACT" else "1", t.wheelieAngleDeg > 5.0),
        Triple("EB", "2", false),
        Triple("QS", if (t.isQuickshifterActive()) "SHFT" else "1", t.isQuickshifterActive()),
    )
    val pW = (w * 0.91f - 6f * 4) / 5f
    hrcPills.forEachIndexed { idx, (kName, vStr, active) ->
        val px = w * 0.045f + idx * (pW + 6f)
        drawRoundRect(if (active) HRC_GOLD.copy(alpha = 0.22f) else HRC_PANEL, Offset(px, h * 0.77f), Size(pW, h * 0.115f), CornerRadius(4f, 4f))
        drawRoundRect(if (active) HRC_GOLD else Color(0xFF283242), Offset(px, h * 0.77f), Size(pW, h * 0.115f), CornerRadius(4f, 4f), style = Stroke(1.5f))
        gText(kName, px + pW * 0.26f, h * 0.845f, h * 0.032f, HRC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(vStr, px + pW * 0.80f, h * 0.848f, h * 0.038f, if (active) HRC_GOLD else HRC_INK, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

/**
 * 1:1 Kawasaki Ninja ZX-10R / Z H2 / Ninja H2 4.3" TFT Kokpit Renderlayıcı.
 */
internal fun DrawScope.drawKawasakiRaceBoostOemCluster(ctx: GaugeContext, supercharged: Boolean) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    drawRect(KRT_BG, Offset.Zero, Size(w, h))

    val flash = t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn
    if (flash) drawRect(KRT_RED.copy(alpha = 0.22f), Offset.Zero, Size(w, h * 0.075f))

    val title = if (supercharged) "SUPERCHARGED · ${ctx.subMode.uppercase()}" else "KAWASAKI · ${ctx.subMode.uppercase()}"
    gText(title, w * 0.045f, h * 0.068f, h * 0.032f, KRT_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.034f, KRT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Kawasaki imza kavisli paralelkenar segment devir barı (0–15 x1000 RPM)
    val segs = 40
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val segW = spanX / segs
    val slant = w * 0.008f
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val curve = sin(ratio * PI * 0.82).toFloat() * h * 0.095f
        val barTop = h * 0.255f - curve
        val barH = h * 0.075f
        val x0 = startX + i * segW
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> KRT_RED.copy(alpha = 0.25f)
            !lit -> KRT_SLOT
            inRed -> KRT_RED
            ratio >= 0.72f -> KRT_AMBER
            else -> KRT_GREEN
        }
        val path = Path().apply {
            moveTo(x0 + slant, barTop)
            lineTo(x0 + segW * 0.80f + slant, barTop)
            lineTo(x0 + segW * 0.80f, barTop + barH)
            lineTo(x0, barTop + barH)
            close()
        }
        drawPath(path, col)
    }

    // Orta: Büyük hız + Altıgen/Kare Vites + Sağ (Boost veya Yatış G-Wing)
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.30f, h * 0.59f, h * 0.225f, KRT_INK, KRT_DIM, ctx.type.digits, Paint.Align.RIGHT)

    val gx = w * 0.39f
    val gy = h * 0.405f
    val gw = w * 0.14f
    val gh = h * 0.285f
    drawRoundRect(KRT_PANEL, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f))
    drawRoundRect(if (ctx.isNeutral) KRT_GREEN else KRT_LIME, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f), style = Stroke(3f))
    gText("GEAR", gx + gw * 0.5f, gy + gh * 0.16f, h * 0.024f, KRT_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(
        if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString(),
        gx + gw * 0.5f,
        gy + gh * 0.80f,
        h * 0.18f,
        if (ctx.isNeutral) KRT_GREEN else KRT_INK,
        Paint.Align.CENTER,
        ctx.type.digits,
        true,
    )

    val rx = w * 0.58f
    val rw = w * 0.375f
    drawRoundRect(KRT_PANEL, Offset(rx, h * 0.38f), Size(rw, h * 0.32f), CornerRadius(6f, 6f))
    drawRoundRect(KRT_GREEN.copy(alpha = 0.45f), Offset(rx, h * 0.38f), Size(rw, h * 0.32f), CornerRadius(6f, 6f), style = Stroke(1.5f))
    if (supercharged) {
        val boostBar = ((ctx.rpmRatio * 1.15f + (t.wheelieAngleDeg / 50.0).toFloat()) * 1.1f).coerceIn(0f, 1.25f)
        gText("BOOST PRESSURE", rx + rw * 0.06f, h * 0.445f, h * 0.026f, KRT_GREEN, Paint.Align.LEFT, ctx.type.label, true)
        gText("+${"%.2f".format(boostBar)} BAR", rx + rw * 0.94f, h * 0.448f, h * 0.036f, KRT_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        drawLinearBar(rx + rw * 0.06f, h * 0.485f, rw * 0.88f, h * 0.048f, (boostBar / 1.25f).coerceIn(0f, 1f), KRT_GREEN, KRT_SLOT, 0.82f, KRT_RED, ctx.u * 0.4f)
        gText("INTAKE ${formatTemp(t.coolantTempCelsius - 28.0, ctx.useFahrenheit)} · COOLANT ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", rx + rw * 0.06f, h * 0.64f, h * 0.025f, KRT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        val leanCx = rx + rw * 0.25f
        val leanCy = h * 0.54f
        val leanR = h * 0.11f
        drawArc(KRT_SLOT, 180f, 180f, false, Offset(leanCx - leanR, leanCy - leanR), Size(leanR * 2f, leanR * 2f), style = Stroke(4f))
        val rad = (-90.0 + t.leanAngleDeg.coerceIn(-60.0, 60.0)) * PI / 180.0
        drawCircle(KRT_GREEN, 5f, Offset(leanCx + (leanR * cos(rad)).toFloat(), leanCy + (leanR * sin(rad)).toFloat()))
        gText("${abs(t.leanAngleDeg).roundToInt()}°", leanCx, leanCy + h * 0.035f, h * 0.046f, KRT_INK, Paint.Align.CENTER, ctx.type.digits, true)
        gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", rx + rw * 0.52f, h * 0.485f, h * 0.028f, KRT_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE ${ctx.formatRange()}", rx + rw * 0.52f, h * 0.56f, h * 0.028f, KRT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TRIP ${ctx.formatTrip()}", rx + rw * 0.52f, h * 0.635f, h * 0.026f, KRT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    }

    // Alt Kawasaki KTRC / KEBC / KLCM / KQS / POWER şeridi
    val kawaItems = listOf(
        "POWER" to "FULL",
        "KTRC" to if (t.isTcLampFlashing()) "ACT" else "1",
        "KEBC" to "LIGHT",
        "KLCM" to "OFF",
        "KQS" to if (t.isQuickshifterActive()) "SHFT" else "ON",
    )
    val kw = (w * 0.91f - 6f * 4) / 5f
    kawaItems.forEachIndexed { idx, (kName, vStr) ->
        val kx = w * 0.045f + idx * (kw + 6f)
        val active = vStr == "ACT" || vStr == "SHFT"
        drawRoundRect(if (active) KRT_AMBER.copy(alpha = 0.2f) else KRT_PANEL, Offset(kx, h * 0.77f), Size(kw, h * 0.115f), CornerRadius(4f, 4f))
        drawRoundRect(if (active) KRT_AMBER else KRT_SLOT, Offset(kx, h * 0.77f), Size(kw, h * 0.115f), CornerRadius(4f, 4f), style = Stroke(1.5f))
        gText(kName, kx + kw * 0.12f, h * 0.845f, h * 0.026f, KRT_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(vStr, kx + kw * 0.88f, h * 0.848f, h * 0.032f, if (active) KRT_AMBER else KRT_GREEN, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
