package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hız kadranı tik adımını ve majör aralık sayısını döndürür;
 * ibrenin bölündüğü tepe ölçek (`step * majors`) her zaman kadran üzerindeki rakamlarla 1:1 örtüşür.
 */
internal fun speedDialGeometry(speedMaxKmh: Int): Pair<Int, Int> {
    val clamped = speedMaxKmh.coerceIn(100, 360)
    return when {
        clamped <= 220 -> {
            val step = 20
            val majors = ((clamped + step - 1) / step).coerceIn(5, 11)
            step to majors
        }
        clamped <= 300 -> {
            val step = 30
            val majors = ((clamped + step - 1) / step).coerceIn(6, 10)
            step to majors
        }
        else -> {
            val step = 20
            val majors = ((clamped + step - 1) / step).coerceIn(10, 18)
            step to majors
        }
    }
}

private fun formatSpeedDialTick(idx: Int, stepKmh: Int, sMajor: Int, speedMaxKmh: Int): String {
    val kmh = idx * stepKmh
    return if (speedMaxKmh > 300) {
        if (idx % 2 == 0 || idx == sMajor) "$kmh" else ""
    } else {
        "$kmh"
    }
}

/** Fiziksel bezel/çerçeve malzemesi katmanı. */
internal fun DrawScope.drawExactBezel(
    cx: Float,
    cy: Float,
    outerR: Float,
    bezel: OemBezelMaterial,
    accent: Color,
) {
    val ringW = outerR * 0.085f
    val tint = when (bezel) {
        OemBezelMaterial.CHROME_RING -> Color(0xFFE4EAF2)
        OemBezelMaterial.BRUSHED_ALUMINUM -> Color(0xFFB4C0CE)
        OemBezelMaterial.CARBON_MATTE -> Color(0xFF39424E)
        OemBezelMaterial.BLACK_ANODIZED -> Color(0xFF282F3A)
        OemBezelMaterial.SATIN_TITANIUM -> Color(0xFF8C97A6)
        OemBezelMaterial.FLUSH_TFT_BONDED -> accent.copy(alpha = 0.55f)
    }
    drawMetallicDialBezel(cx, cy, outerR, ringW, tint)
    if (bezel == OemBezelMaterial.CARBON_MATTE) {
        drawCircle(Color(0xFF14181E), outerR - ringW * 0.35f, Offset(cx, cy), style = Stroke(ringW * 0.3f))
    }
}

/** 8 gerçek donanım vites/redline uyarı lambası düzeni. */
internal fun DrawScope.drawExactShiftHardware(
    cx: Float,
    cy: Float,
    span: Float,
    ctx: GaugeContext,
    exact: OemExactModelSpec,
) {
    val t = ctx.telemetry
    val flash = t.shiftFlashPhaseOn
    val r = ctx.rpmRatio.coerceIn(0f, 1.05f)
    val stage2 = t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW ||
        t.shiftLightState == ShiftLightState.OVER_REV_LIMITER
    val ledR = max(5f, ctx.u * 1.45f)

    when (exact.shiftHardware) {
        OemShiftHardware.NONE -> Unit
        OemShiftHardware.SINGLE_AMBER_RED_LAMP -> {
            val lit = r >= 0.84f || (stage2 && flash)
            val col = if (r >= 0.93f) RL_RED else RL_AMBER
            drawPhysicalShiftLed(cx, cy, ledR * 1.2f, lit, col)
        }
        OemShiftHardware.HEX_LENS_RED_LAMP -> {
            val lit = r >= 0.85f || (stage2 && flash)
            val col = if (r >= 0.94f) RL_RED else Color(0xFFFF6D00)
            val hr = ledR * 1.35f
            val hex = Path().apply {
                for (k in 0 until 6) {
                    val p = polar(cx, cy, hr, (60 * k - 30).toFloat())
                    if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
                close()
            }
            drawPath(hex, Color(0xFF0A0D12))
            drawPath(hex, Color(0xFF3A4454), style = Stroke(1.4f))
            if (lit) drawPath(hex, col.copy(alpha = 0.88f))
        }
        OemShiftHardware.CONVERGING_5_LEDS -> {
            val step = span / 5f
            for (i in 0 until 5) {
                val distFromCenter = abs(i - 2)
                val thr = 0.88f - distFromCenter * 0.055f
                val lit = r >= thr || (stage2 && flash)
                val col = if (i == 2) RL_RED else if (distFromCenter == 1) RL_AMBER else Color.White
                drawPhysicalShiftLed(cx + (i - 2) * step, cy, ledR * 0.95f, lit, col)
            }
        }
        OemShiftHardware.SEQUENTIAL_6_WHITE_LEDS -> {
            val step = span / 6f
            val x0 = cx - span * 0.5f + step * 0.5f
            for (i in 0 until 6) {
                val lit = r >= (0.68f + i * 0.052f) || (stage2 && flash)
                val col = if (i >= 4) RL_RED else Color.White
                drawPhysicalShiftLed(x0 + i * step, cy, ledR * 0.9f, lit, col)
            }
        }
        OemShiftHardware.TRIUMPH_7_BLUE_LEDS -> {
            val step = span / 7f
            val x0 = cx - span * 0.5f + step * 0.5f
            for (i in 0 until 7) {
                val lit = r >= (0.66f + i * 0.048f) || (stage2 && flash)
                drawPhysicalShiftLed(x0 + i * step, cy, ledR * 0.88f, lit, Color(0xFF1D9BF0))
            }
        }
        OemShiftHardware.KAWASAKI_LED_ARCH -> {
            val segs = 5
            val segW = (span * 0.86f) / segs
            val x0 = cx - (segs * segW) * 0.5f
            for (i in 0 until segs) {
                val lit = r >= (0.72f + i * 0.055f) || (stage2 && flash)
                val col = if (i >= 3) RL_RED else Color(0xFF4ADE80)
                val colUse = if (lit) col else Color(0xFF19222C)
                drawRoundRect(
                    color = colUse,
                    topLeft = Offset(x0 + i * segW + 2f, cy - ledR * 0.65f),
                    size = Size((segW - 4f).coerceAtLeast(4f), ledR * 1.3f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
            }
        }
        OemShiftHardware.DUAL_SIDE_LIGHTNING -> {
            val lit = r >= 0.86f || (stage2 && flash)
            drawPhysicalShiftLed(cx - span * 0.42f, cy, ledR * 1.1f, lit, Color(0xFF00D4FF))
            drawPhysicalShiftLed(cx + span * 0.42f, cy, ledR * 1.1f, lit, RL_RED)
        }
        OemShiftHardware.MULTI_BAR_SHIFT_FLASH -> {
            val col = if (r >= 0.90f && flash) RL_RED else Color(exact.lcdAccentHex)
            if (r >= 0.82f) {
                drawRoundRect(
                    color = col.copy(alpha = 0.85f),
                    topLeft = Offset(cx - span * 0.35f, cy - 3f),
                    size = Size(span * 0.70f, 6f),
                    cornerRadius = CornerRadius(3f, 3f),
                )
            }
        }
    }
}

/** Gömülü OEM LCD penceresi (kutu içi polarite ve çerçeve derinliği). */
internal fun DrawScope.drawExactLcdInset(
    left: Float,
    top: Float,
    w: Float,
    h: Float,
    exact: OemExactModelSpec,
    cornerPx: Float = 8f,
): Color {
    val bgCol = Color(exact.lcdBgHex)
    val accent = Color(exact.lcdAccentHex)
    val lightLcd = exact.lcdPolarity == OemLcdPolarity.POSITIVE_AMBER ||
        exact.lcdPolarity == OemLcdPolarity.POSITIVE_SILVER ||
        exact.lcdPolarity == OemLcdPolarity.POSITIVE_GREEN
    val borderCol = if (lightLcd) Color(0xFF2B3440) else accent.copy(alpha = 0.55f)

    drawRoundRect(Color(0xFF090C10), Offset(left - 3f, top - 3f), Size(w + 6f, h + 6f), CornerRadius(cornerPx + 2f, cornerPx + 2f))
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(bgCol, lerp(bgCol, Color.Black, if (lightLcd) 0.08f else 0.25f)), top, top + h),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
    )
    drawRoundRect(borderCol, Offset(left, top), Size(w, h), CornerRadius(cornerPx, cornerPx), style = Stroke(1.6f))
    return Color(exact.lcdFgHex)
}

/** Registry tag adı (`ODO`, `TRIP A`, `FUEL`, `GEAR`, `COOLANT`, `CLOCK`, `TCS`, vb.) için canlı değer döndürür. */
internal fun formatExactPodTag(tag: String, ctx: GaugeContext, exact: OemExactModelSpec): String {
    val t = ctx.telemetry
    val up = tag.uppercase()
    return when {
        up.contains("ODO") -> ctx.formatOdometer()
        up.contains("TRIP B") -> ctx.formatTripB()
        up.contains("TRIP") -> ctx.formatTrip()
        up.contains("FUEL") || up == "E-F" -> "${(t.fuelLevelRatio * 100f).roundToInt()}%"
        up.contains("RANGE") || up == "DTE" -> ctx.formatRange()
        up.contains("GEAR") -> ctx.gearText
        up.contains("COOL") || up.contains("TEMP") -> formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)
        up.contains("CLOCK") || up.contains("TIME") -> clusterClockText(ctx.clock24h)
        up.contains("VOLT") || up.contains("BATT") -> ctx.formatBattery()
        up.contains("LEAN") -> "${abs(t.leanAngleDeg).roundToInt()}°"
        up.contains("HRS") -> "${(ctx.rideTimeSeconds / 3600.0).let { String.format(java.util.Locale.US, "%.1fh", it) }}"
        up.contains("RPM") -> "${ctx.mappedRpm.roundToInt()}"
        up.contains("SPEED") || up == "MAX" -> ctx.formatPeakSpeed()
        up.contains("MODE") || up.contains("D-MODE") -> exact.modeTag
        else -> exact.modeTag.take(8)
    }
}

/* =====================================================================================
 *  1) HAYABUSA GEN 1 (340 km/h) / GEN 2 (300 km/h + S-DMS) — BİRLEŞİK 4 ANALOG + LCD
 * ===================================================================================== */
internal fun DrawScope.drawHayabusaGen12QuadAnalog(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val fg = Color(exact.lcdFgHex)
    val accent = Color(exact.lcdAccentHex)
    val lightFace = (exact.dialFaceHex and 0x00FFFFFFL) > 0x00888888L
    val tickCol = if (lightFace) Color(0xFF1A1F26) else Color(0xFFF2F6FA)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val (stepKmh, sMajor) = speedDialGeometry(exact.speedMaxKmh)
    val spdRatio = (ctx.speedValue.toFloat() / (stepKmh * sMajor).toFloat()).coerceIn(0f, 1f)

    drawExactShiftHardware(ctx.w * 0.5f, ctx.h * 0.05f, ctx.w * 0.42f, ctx, exact)

    val cy = ctx.h * 0.425f
    val smallR = min(ctx.h * 0.175f, ctx.w * 0.082f)
    val bigR = min(ctx.h * 0.305f, ctx.w * 0.155f)

    // Hayabusa'nın karakteristik birleşik koyu titanyum 4-kadran köprü gövdesi
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF1A2029), Color(0xFF0A0D12)), cy - bigR * 0.92f, cy + bigR * 0.96f),
        topLeft = Offset(ctx.w * 0.04f, cy - bigR * 0.84f),
        size = Size(ctx.w * 0.92f, bigR * 1.72f),
        cornerRadius = CornerRadius(bigR * 0.65f, bigR * 0.65f),
    )
    drawRoundRect(
        color = Color(0xFF313B4A),
        topLeft = Offset(ctx.w * 0.04f, cy - bigR * 0.84f),
        size = Size(ctx.w * 0.92f, bigR * 1.72f),
        cornerRadius = CornerRadius(bigR * 0.65f, bigR * 0.65f),
        style = Stroke(1.6f),
    )

    // Sol küçük Fuel analog saati (0.095w ± 0.082w = 0.013..0.177w)
    val fCx = ctx.w * 0.095f
    drawExactBezel(fCx, cy, smallR, exact.bezel, accent)
    drawRecessedDialFace(fCx, cy, smallR * 0.90f, dialFace)
    drawTickRing(fCx, cy, smallR * 0.84f, 200f, 140f, 4, 2, tickCol, 0.99f, u * 0.78f, false)
    drawTaperedNeedle(fCx, cy, smallR * 0.66f, smallR * 0.16f, u * 0.46f, 200f + 140f * t.fuelLevelRatio, needle)
    gText("E", fCx - smallR * 0.44f, cy + smallR * 0.28f, smallR * 0.20f, RL_AMBER, Paint.Align.CENTER, ctx.type.label, true)
    gText("F", fCx + smallR * 0.44f, cy + smallR * 0.28f, smallR * 0.20f, tickCol, Paint.Align.CENTER, ctx.type.label, true)
    gText("FUEL", fCx, cy + smallR * 0.58f, smallR * 0.17f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // İç sol büyük Devir (Tach) saati (0.345w ± 0.155w = 0.190..0.500w)
    val tCx = ctx.w * 0.345f
    drawExactBezel(tCx, cy, bigR, exact.bezel, accent)
    drawRecessedDialFace(tCx, cy, bigR * 0.91f, dialFace)
    drawTickRing(tCx, cy, bigR * 0.85f, 135f, 270f, exact.tachMaxK.coerceIn(6, 16), 2, tickCol, redRatio, u * 0.95f, true, ctx.type.digits, bigR * 0.11f)
    drawTaperedNeedle(tCx, cy, bigR * 0.74f, bigR * 0.18f, u * 0.65f, 135f + 270f * rpmRatio, needle)
    gText("x1000 RPM", tCx, cy + bigR * 0.52f, bigR * 0.085f, tickCol.copy(alpha = 0.72f), Paint.Align.CENTER, ctx.type.label, true)

    // İç sağ büyük Hız (Speedo) saati (0.655w ± 0.155w = 0.500..0.810w)
    val sCx = ctx.w * 0.655f
    drawExactBezel(sCx, cy, bigR, exact.bezel, accent)
    drawRecessedDialFace(sCx, cy, bigR * 0.91f, dialFace)
    drawTickRing(sCx, cy, bigR * 0.85f, 135f, 270f, sMajor, 2, tickCol, 0.92f, u * 0.95f, true, ctx.type.digits, bigR * 0.098f) {
        formatSpeedDialTick(it, stepKmh, sMajor, exact.speedMaxKmh)
    }
    drawTaperedNeedle(sCx, cy, bigR * 0.74f, bigR * 0.18f, u * 0.65f, 135f + 270f * spdRatio, needle)
    gText(if (exact.speedMaxKmh >= 340) "340 KM/H" else ctx.speedUnit.uppercase(), sCx, cy + bigR * 0.52f, bigR * 0.085f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Sağ küçük Hararet (Temp) analog saati (0.905w ± 0.082w = 0.823..0.987w)
    val hCx = ctx.w * 0.905f
    val tempNorm = ((t.coolantTempCelsius - 45.0) / 75.0).toFloat().coerceIn(0f, 1f)
    drawExactBezel(hCx, cy, smallR, exact.bezel, accent)
    drawRecessedDialFace(hCx, cy, smallR * 0.90f, dialFace)
    drawTickRing(hCx, cy, smallR * 0.84f, 200f, 140f, 4, 2, tickCol, 0.85f, u * 0.78f, false)
    drawTaperedNeedle(hCx, cy, smallR * 0.66f, smallR * 0.16f, u * 0.46f, 200f + 140f * tempNorm, needle)
    gText("C", hCx - smallR * 0.44f, cy + smallR * 0.28f, smallR * 0.20f, RL_CYAN, Paint.Align.CENTER, ctx.type.label, true)
    gText("H", hCx + smallR * 0.44f, cy + smallR * 0.28f, smallR * 0.20f, RL_RED, Paint.Align.CENTER, ctx.type.label, true)
    gText("TEMP", hCx, cy + smallR * 0.58f, smallR * 0.17f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Alt merkez gömülü dijital Gear / S-DMS / ODO LCD (0.755h..0.890h: saatlerle sıfır çakışma)
    val lcdW = ctx.w * 0.44f
    val lcdH = ctx.h * 0.135f
    val lcdLeft = ctx.w * 0.5f - lcdW * 0.5f
    val lcdTop = ctx.h * 0.755f
    val lFg = drawExactLcdInset(lcdLeft, lcdTop, lcdW, lcdH, exact)
    val isGen2 = exact.skinId.contains("gen2")
    drawGearPod(lcdLeft + lcdW * 0.12f, lcdTop + lcdH * 0.50f, min(lcdH * 0.72f, u * 6.5f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    val topLine = if (isGen2) "S-DMS A · ODO ${ctx.formatOdometer()} · T1 ${ctx.formatTrip()}" else "ODO ${ctx.formatOdometer()} · TRIP ${ctx.formatTrip()} · ${clusterClockText(ctx.clock24h)}"
    gText(topLine, lcdLeft + lcdW * 0.57f, lcdTop + lcdH * 0.44f, min(lcdH * 0.25f, u * 1.35f), lFg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${exact.brandEmblem} · ${exact.modeTag}", lcdLeft + lcdW * 0.57f, lcdTop + lcdH * 0.78f, min(lcdH * 0.22f, u * 1.2f), accent, Paint.Align.CENTER, ctx.type.label, true)
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  2) TWIN ANALOG + MERKEZ EKRAN — Çift Yuvarlak Saat + Çakışmasız Orta TFT/LCD
 * ===================================================================================== */
internal fun DrawScope.drawTwinAnalogCenterScreen(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val accent = Color(exact.lcdAccentHex)
    val lightFace = (exact.dialFaceHex and 0x00FFFFFFL) > 0x00888888L
    val tickCol = if (lightFace) Color(0xFF1A1F26) else Color(0xFFF2F6FA)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val (stepKmh, sMajor) = speedDialGeometry(exact.speedMaxKmh)
    val spdRatio = (ctx.speedValue.toFloat() / (stepKmh * sMajor).toFloat()).coerceIn(0f, 1f)

    drawExactShiftHardware(ctx.w * 0.5f, ctx.h * 0.055f, ctx.w * 0.34f, ctx, exact)

    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.33f, ctx.w * 0.168f)

    // İkiz pod + orta ekranı birbirine bağlayan koyu köprü gövdesi
    drawRoundRect(
        color = Color(0xFF10151D),
        topLeft = Offset(ctx.w * 0.10f, cy - r * 0.78f),
        size = Size(ctx.w * 0.80f, r * 1.56f),
        cornerRadius = CornerRadius(r * 0.55f, r * 0.55f),
    )

    // Sol büyük Devir Saati (0.215w ± 0.168w = 0.047..0.383w)
    val lCx = ctx.w * 0.215f
    drawExactBezel(lCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(lCx, cy, r * 0.91f, dialFace)
    drawTickRing(lCx, cy, r * 0.85f, 135f, 270f, exact.tachMaxK.coerceIn(6, 16), 2, tickCol, redRatio, u, true, ctx.type.digits, r * 0.11f)
    drawTaperedNeedle(lCx, cy, r * 0.74f, r * 0.18f, u * 0.62f, 135f + 270f * rpmRatio, needle)
    gText("x1000 RPM", lCx, cy + r * 0.54f, r * 0.088f, tickCol.copy(alpha = 0.68f), Paint.Align.CENTER, ctx.type.label, true)

    // Sağ büyük Hız Saati (0.785w ± 0.168w = 0.617..0.953w)
    val rCx = ctx.w * 0.785f
    drawExactBezel(rCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(rCx, cy, r * 0.91f, dialFace)
    drawTickRing(rCx, cy, r * 0.85f, 135f, 270f, sMajor, 2, tickCol, 0.92f, u, true, ctx.type.digits, r * 0.105f) {
        formatSpeedDialTick(it, stepKmh, sMajor, exact.speedMaxKmh)
    }
    drawTaperedNeedle(rCx, cy, r * 0.74f, r * 0.18f, u * 0.62f, 135f + 270f * spdRatio, needle)
    gText(ctx.speedUnit.uppercase(), rCx, cy + r * 0.54f, r * 0.088f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Orta gömülü TFT/LCD Panel (0.405w..0.595w: her iki yanda %2.2 temiz boşluk)
    val midW = ctx.w * 0.19f
    val midH = ctx.h * 0.56f
    val midLeft = ctx.w * 0.50f - midW * 0.5f
    val midTop = ctx.h * 0.19f
    val lFg = drawExactLcdInset(midLeft, midTop, midW, midH, exact)
    gText(exact.brandEmblem, midLeft + midW * 0.5f, midTop + midH * 0.10f, min(midW * 0.085f, u * 1.15f), accent, Paint.Align.CENTER, ctx.type.label, true)
    drawGearPod(midLeft + midW * 0.5f, midTop + midH * 0.32f, min(midW * 0.36f, u * 8.0f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("${ctx.speedValue} ${ctx.speedUnit}", midLeft + midW * 0.5f, midTop + midH * 0.54f, min(midW * 0.16f, u * 2.6f), lFg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", midLeft + midW * 0.5f, midTop + midH * 0.69f, min(midW * 0.088f, u * 1.25f), lFg.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", midLeft + midW * 0.5f, midTop + midH * 0.81f, min(midW * 0.085f, u * 1.2f), accent, Paint.Align.CENTER, ctx.type.digits, true)
    gText(ctx.formatOdometer(), midLeft + midW * 0.5f, midTop + midH * 0.92f, min(midW * 0.080f, u * 1.1f), lFg.copy(alpha = 0.82f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  3) TWIN BULLET RETRO ANALOG — Çift Krom/Alüminyum Yuvarlak Saat + Alt Küçük LCD
 * ===================================================================================== */
internal fun DrawScope.drawTwinBulletRetroAnalog(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val accent = Color(exact.lcdAccentHex)
    val lightFace = (exact.dialFaceHex and 0x00FFFFFFL) > 0x00888888L
    val tickCol = if (lightFace) Color(0xFF1A1F26) else Color(0xFFF2F6FA)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val (stepKmh, sMajor) = speedDialGeometry(exact.speedMaxKmh)
    val spdRatio = (ctx.speedValue.toFloat() / (stepKmh * sMajor).toFloat()).coerceIn(0f, 1f)
    val isModernColorTwin = exact.lcdPolarity == OemLcdPolarity.COLOR_TFT

    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.36f, ctx.w * 0.22f)

    // Sol Mermi Kasa: Hız
    val lCx = ctx.w * 0.29f
    drawExactBezel(lCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(lCx, cy, r * 0.91f, dialFace)
    if (isModernColorTwin) {
        drawCircle(accent.copy(alpha = 0.28f), r * 0.66f, Offset(lCx, cy), style = Stroke(1.8f))
    }
    drawTickRing(lCx, cy, r * 0.86f, 135f, 270f, sMajor, 2, tickCol, 0.92f, u, true, ctx.type.digits, r * 0.105f) {
        formatSpeedDialTick(it, stepKmh, sMajor, exact.speedMaxKmh)
    }
    drawTaperedNeedle(lCx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 270f * spdRatio, needle)
    val lFg = drawExactLcdInset(lCx - r * 0.42f, cy + r * 0.32f, r * 0.84f, r * 0.26f, exact, 5f)
    gText(ctx.formatOdometer(), lCx, cy + r * 0.48f, r * 0.11f, lFg, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Mermi Kasa: Devir + Vites/Saat penceresi
    val rCx = ctx.w * 0.71f
    drawExactBezel(rCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(rCx, cy, r * 0.91f, dialFace)
    if (isModernColorTwin) {
        drawCircle(accent.copy(alpha = 0.28f), r * 0.66f, Offset(rCx, cy), style = Stroke(1.8f))
    }
    drawTickRing(rCx, cy, r * 0.86f, 135f, 270f, exact.tachMaxK.coerceIn(6, 15), 2, tickCol, redRatio, u, true, ctx.type.digits, r * 0.115f)
    drawTaperedNeedle(rCx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 270f * rpmRatio, needle)
    val rFg = drawExactLcdInset(rCx - r * 0.42f, cy + r * 0.32f, r * 0.84f, r * 0.26f, exact, 5f)
    gText("G:${ctx.gearText}  ${(t.fuelLevelRatio * 100f).roundToInt()}%", rCx, cy + r * 0.48f, r * 0.11f, rFg, Paint.Align.CENTER, ctx.type.digits, true)

    gText(exact.brandEmblem, ctx.w * 0.50f, ctx.h * 0.11f, u * 1.9f, accent, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.14f)
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  4) SINGLE CHROME DIAL LOWER LCD (+ ROYAL ENFIELD TRIPPER POD)
 * ===================================================================================== */
internal fun DrawScope.drawSingleChromeDialLowerLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val accent = Color(exact.lcdAccentHex)
    val lightFace = (exact.dialFaceHex and 0x00FFFFFFL) > 0x00888888L
    val tickCol = if (lightFace) Color(0xFF1A1F26) else Color(0xFFF2F6FA)

    val cy = ctx.h * 0.46f
    val mainCx = if (exact.hasTripperPod) ctx.w * 0.38f else ctx.w * 0.50f
    val r = min(ctx.h * 0.39f, ctx.w * 0.26f)
    val (stepKmh, sMajor) = speedDialGeometry(exact.speedMaxKmh)
    val spdRatio = (ctx.speedValue.toFloat() / (stepKmh * sMajor).toFloat()).coerceIn(0f, 1f)

    drawExactBezel(mainCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(mainCx, cy, r * 0.91f, dialFace)
    drawTickRing(mainCx, cy, r * 0.86f, 135f, 270f, sMajor, 2, tickCol, 0.94f, u, true, ctx.type.digits, r * 0.105f) {
        formatSpeedDialTick(it, stepKmh, sMajor, exact.speedMaxKmh)
    }
    drawTaperedNeedle(mainCx, cy, r * 0.74f, r * 0.18f, u * 0.7f, 135f + 270f * spdRatio, needle)
    gText(exact.brandEmblem, mainCx, cy - r * 0.36f, r * 0.105f, accent, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.10f)

    // Alt gömülü LCD penceresi
    val lFg = drawExactLcdInset(mainCx - r * 0.44f, cy + r * 0.28f, r * 0.88f, r * 0.30f, exact, 6f)
    gText("G ${ctx.gearText} · ${ctx.formatOdometer()}", mainCx, cy + r * 0.42f, r * 0.105f, lFg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${clusterClockText(ctx.clock24h)}", mainCx, cy + r * 0.54f, r * 0.088f, lFg.copy(alpha = 0.82f), Paint.Align.CENTER, ctx.type.digits, true)

    // Royal Enfield yuvarlak uydu Tripper podu (gerçek canlı saat/hız & pusula halkası)
    if (exact.hasTripperPod) {
        val podCx = ctx.w * 0.74f
        val podR = r * 0.52f
        drawExactBezel(podCx, cy, podR, OemBezelMaterial.BLACK_ANODIZED, Color(0xFF00D4FF))
        drawRecessedDialFace(podCx, cy, podR * 0.90f, Color(0xFF0B1117))
        drawCircle(Color(0xFF00D4FF).copy(alpha = 0.25f), podR * 0.76f, Offset(podCx, cy), style = Stroke(1.4f))
        gText("TRIPPER", podCx, cy - podR * 0.46f, podR * 0.125f, Color(0xFF00D4FF), Paint.Align.CENTER, ctx.type.label, true)
        gText("▲", podCx, cy - podR * 0.04f, podR * 0.44f, Color.White, Paint.Align.CENTER, ctx.type.label, true)
        gText(clusterClockText(ctx.clock24h), podCx, cy + podR * 0.34f, podR * 0.23f, accent, Paint.Align.CENTER, ctx.type.digits, true)
        gText("TRIP ${ctx.formatTrip()}", podCx, cy + podR * 0.56f, podR * 0.135f, Color(0xFF94A3B8), Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  5) COWL TACH + DEPO KONSOLLU CRUISER — Intruder M1800R & Yamaha VMAX 1700 Birebir Ayrımı
 * ===================================================================================== */
internal fun DrawScope.drawCowlTachTankConsole(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val needle = Color(exact.needleHex)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val (stepKmh, sMajor) = speedDialGeometry(exact.speedMaxKmh)
    val spdRatio = (ctx.speedValue.toFloat() / (stepKmh * sMajor).toFloat()).coerceIn(0f, 1f)
    val isVmax = exact.skinId.contains("vmax")

    if (isVmax) {
        // YAMAHA VMAX 1700: Üstte yuvarlak 11k analog devir saati + büyük shift lensi, altta geniş OLED depo ekranı
        val cx = ctx.w * 0.50f
        val cy = ctx.h * 0.34f
        val r = min(ctx.h * 0.28f, ctx.w * 0.21f)
        drawExactShiftHardware(cx, cy - r * 0.96f, r * 1.1f, ctx, exact)
        drawExactBezel(cx, cy, r, exact.bezel, accent)
        drawRecessedDialFace(cx, cy, r * 0.90f, Color(exact.dialFaceHex))
        drawTickRing(cx, cy, r * 0.84f, 135f, 270f, exact.tachMaxK.coerceIn(8, 12), 2, Color.White, redRatio, u * 0.9f, true, ctx.type.digits, r * 0.115f)
        drawTaperedNeedle(cx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 270f * rpmRatio, needle)
        gText("VMAX", cx, cy + r * 0.48f, r * 0.13f, accent, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.14f)

        // Alt geniş OLED Depo Konsolu (Hız + Vites + Gaz % barı + Hararet)
        val tankLeft = ctx.w * 0.14f
        val tankW = ctx.w * 0.72f
        val tankTop = ctx.h * 0.65f
        val tankH = ctx.h * 0.23f
        val fg = drawExactLcdInset(tankLeft, tankTop, tankW, tankH, exact, 12f)
        val loadRatio = (ctx.rpmRatio * 0.82f + t.longitudinalG.toFloat().coerceIn(0f, 0.5f) * 0.36f).coerceIn(0f, 1f)
        gText("TANK OLED · LOAD ${(loadRatio * 100f).roundToInt()}%", tankLeft + tankW * 0.04f, tankTop + tankH * 0.24f, u * 1.25f, accent, Paint.Align.LEFT, ctx.type.label, true)
        drawLinearBar(tankLeft + tankW * 0.04f, tankTop + tankH * 0.34f, tankW * 0.30f, tankH * 0.16f, loadRatio, accent, Color(0xFF1A222D))
        gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", tankLeft + tankW * 0.04f, tankTop + tankH * 0.78f, u * 1.3f, fg.copy(alpha = 0.85f), Paint.Align.LEFT, ctx.type.digits, true)
        drawSpeed(ctx.speedValue, ctx.speedUnit, tankLeft + tankW * 0.56f, tankTop + tankH * 0.68f, tankH * 0.58f, fg, accent, ctx.type.digits)
        drawGearPod(tankLeft + tankW * 0.86f, tankTop + tankH * 0.52f, min(tankH * 0.68f, u * 7.8f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    } else {
        // SUZUKI INTRUDER M1800R / M109R: Üst far kapağında yatay dijital LED devir barı + vites, altta krom analog hız saati
        val cowlLeft = ctx.w * 0.16f
        val cowlW = ctx.w * 0.68f
        val cowlTop = ctx.h * 0.06f
        val cowlH = ctx.h * 0.21f
        val cFg = drawExactLcdInset(cowlLeft, cowlTop, cowlW, cowlH, exact, 18f)
        drawExactShiftHardware(cowlLeft + cowlW * 0.50f, cowlTop + cowlH * 0.14f, cowlW * 0.36f, ctx, exact)
        val segs = 28
        val step = (cowlW * 0.72f) / segs
        for (i in 0 until segs) {
            val f = i.toFloat() / (segs - 1)
            val lit = rpmRatio >= f
            val col = if (lit) (if (f >= 0.84f) RL_RED else accent) else Color(0xFF1A2434)
            drawRect(col, Offset(cowlLeft + cowlW * 0.05f + i * step, cowlTop + cowlH * 0.34f), Size((step * 0.72f).coerceAtLeast(3f), cowlH * 0.36f))
        }
        gText("${ctx.mappedRpm.roundToInt()} RPM", cowlLeft + cowlW * 0.06f, cowlTop + cowlH * 0.88f, u * 1.25f, cFg.copy(alpha = 0.85f), Paint.Align.LEFT, ctx.type.digits, true)
        drawGearPod(cowlLeft + cowlW * 0.88f, cowlTop + cowlH * 0.54f, min(cowlH * 0.68f, u * 7.0f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)

        // Alt büyük krom yuvarlak Depo Analog Hız Saati
        val cx = ctx.w * 0.50f
        val cy = ctx.h * 0.59f
        val r = min(ctx.h * 0.29f, ctx.w * 0.23f)
        drawExactBezel(cx, cy, r, OemBezelMaterial.CHROME_RING, accent)
        drawRecessedDialFace(cx, cy, r * 0.90f, Color(exact.dialFaceHex))
        drawTickRing(cx, cy, r * 0.84f, 135f, 270f, sMajor, 2, Color.White, 0.92f, u * 0.9f, true, ctx.type.digits, r * 0.115f) {
            formatSpeedDialTick(it, stepKmh, sMajor, exact.speedMaxKmh)
        }
        drawTaperedNeedle(cx, cy, r * 0.72f, r * 0.17f, u * 0.65f, 135f + 270f * spdRatio, needle)
        gText(exact.brandEmblem, cx, cy - r * 0.34f, r * 0.105f, accent, Paint.Align.CENTER, ctx.type.label, true)
        val tkFg = drawExactLcdInset(cx - r * 0.42f, cy + r * 0.28f, r * 0.84f, r * 0.26f, exact, 6f)
        gText("ODO ${ctx.formatOdometer()} · ${(t.fuelLevelRatio * 100f).roundToInt()}%", cx, cy + r * 0.45f, r * 0.10f, tkFg, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  6) RACE ANALOG + ASİMETRİK LCD POD — R6 / CBR600RR / ZX-6R / GSX-R K5-L6 / S1000RR K46
 * ===================================================================================== */
internal fun DrawScope.drawRaceAnalogRightLcdPod(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val accent = Color(exact.lcdAccentHex)
    val lightFace = (exact.dialFaceHex and 0x00FFFFFFL) > 0x00888888L
    val tickCol = if (lightFace) Color(0xFF1A1F26) else Color(0xFFF2F6FA)
    val stepK = if (exact.tachMaxK >= 14) 2 else 1
    val majors = ((exact.tachMaxK + stepK - 1) / stepK).coerceIn(5, 14)
    val dialScaleMax = majors * stepK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val isK46 = exact.skinId.contains("s1000rr_k46")

    drawExactShiftHardware(ctx.w * 0.5f, ctx.h * 0.055f, ctx.w * 0.38f, ctx, exact)
    if (isK46) {
        val litK46 = rpmRatio >= redRatio - 0.04f && (!t.shiftFlashPhaseOn || rpmRatio < redRatio)
        drawPhysicalShiftLed(ctx.w * 0.11f, ctx.h * 0.12f, u * 2.1f, litK46, Color.White)
    }

    val cy = ctx.h * 0.49f
    val dialCx: Float
    val dialR: Float
    val podLeft: Float
    val podW: Float
    when (exact.analogLayout) {
        OemAnalogSideLayout.RIGHT_DIAL_LEFT_LCD -> {
            dialCx = ctx.w * 0.70f
            dialR = min(ctx.h * 0.35f, ctx.w * 0.225f)
            podLeft = ctx.w * 0.04f
            podW = ctx.w * 0.405f
        }
        OemAnalogSideLayout.CENTER_DIAL_FLANK_WINGS -> {
            dialCx = ctx.w * 0.50f
            dialR = min(ctx.h * 0.35f, ctx.w * 0.215f)
            podLeft = ctx.w * 0.745f
            podW = ctx.w * 0.225f
            // Sol kanat modülü (0.03w..0.255w: merkez saatle %3 temiz boşluk)
            val wingLeft = ctx.w * 0.03f
            val wingW = ctx.w * 0.225f
            val wFg = drawExactLcdInset(wingLeft, ctx.h * 0.20f, wingW, ctx.h * 0.56f, exact)
            exact.leftPodTags.take(3).forEachIndexed { i, tag ->
                val yBase = ctx.h * (0.29f + i * 0.165f)
                gText(tag, wingLeft + wingW * 0.10f, yBase, min(wingW * 0.085f, u * 1.1f), accent, Paint.Align.LEFT, ctx.type.label, true)
                gText(formatExactPodTag(tag, ctx, exact), wingLeft + wingW * 0.90f, yBase + u * 2.1f, min(wingW * 0.125f, u * 1.65f), wFg, Paint.Align.RIGHT, ctx.type.digits, true)
            }
        }
        else -> {
            dialCx = ctx.w * 0.30f
            dialR = min(ctx.h * 0.36f, ctx.w * 0.225f)
            podLeft = ctx.w * 0.555f
            podW = ctx.w * 0.405f
        }
    }

    drawExactBezel(dialCx, cy, dialR, exact.bezel, accent)
    drawRecessedDialFace(dialCx, cy, dialR * 0.91f, dialFace)
    drawTickRing(dialCx, cy, dialR * 0.85f, 130f, 275f, majors, stepK * 2, tickCol, redRatio, u, true, ctx.type.digits, dialR * 0.108f) { "${it * stepK}" }
    drawTaperedNeedle(dialCx, cy, dialR * 0.75f, dialR * 0.18f, u * 0.65f, 130f + 275f * rpmRatio, needle)
    gText(exact.brandEmblem, dialCx, cy - dialR * 0.30f, dialR * 0.095f, accent, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.08f)
    gText("x1000 r/min", dialCx, cy + dialR * 0.55f, dialR * 0.09f, tickCol.copy(alpha = 0.65f), Paint.Align.CENTER, ctx.type.label, true)

    // Ana LCD/Vites Podu (dar kanatta dikey istifleme, geniş podda yakıt/hararet barları)
    val podTop = ctx.h * 0.17f
    val podH = ctx.h * 0.64f
    val lFg = drawExactLcdInset(podLeft, podTop, podW, podH, exact)
    val narrowPod = podW < ctx.w * 0.28f
    gText(exact.modeTag, podLeft + podW * 0.08f, podTop + podH * 0.11f, min(podW * 0.075f, u * 1.2f), accent, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), podLeft + podW * 0.92f, podTop + podH * 0.11f, min(podW * 0.072f, u * 1.15f), lFg.copy(alpha = 0.78f), Paint.Align.RIGHT, ctx.type.digits, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, podLeft + podW * 0.50f, podTop + podH * 0.36f, min(u * 9.0f, podW * 0.34f), lFg, accent, ctx.type.digits)
    if (narrowPod) {
        drawGearPod(podLeft + podW * 0.50f, podTop + podH * 0.58f, min(u * 6.5f, podW * 0.30f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
        gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ${(t.fuelLevelRatio * 100f).roundToInt()}%", podLeft + podW * 0.50f, podTop + podH * 0.80f, min(podW * 0.095f, u * 1.35f), accent, Paint.Align.CENTER, ctx.type.digits, true)
        gText(ctx.formatOdometer(), podLeft + podW * 0.50f, podTop + podH * 0.91f, min(podW * 0.085f, u * 1.15f), lFg.copy(alpha = 0.88f), Paint.Align.CENTER, ctx.type.digits, true)
    } else {
        drawGearPod(podLeft + podW * 0.24f, podTop + podH * 0.63f, min(u * 7.2f, podW * 0.22f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
        // Sağ tarafta gerçekçi parçalı FUEL barı + hararet
        val fuelLvl = (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6)
        gText("F", podLeft + podW * 0.54f, podTop + podH * 0.54f, u * 1.1f, accent, Paint.Align.CENTER, ctx.type.label, true)
        drawSteppedLevelBars(podLeft + podW * 0.50f, podTop + podH * 0.56f, podW * 0.08f, podH * 0.20f, fuelLvl, 6, accent)
        gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), podLeft + podW * 0.92f, podTop + podH * 0.61f, u * 1.7f, lFg, Paint.Align.RIGHT, ctx.type.digits, true)
        gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", podLeft + podW * 0.92f, podTop + podH * 0.72f, u * 1.35f, accent, Paint.Align.RIGHT, ctx.type.digits, true)
        gText("ODO ${ctx.formatOdometer()} · T1 ${ctx.formatTrip()}", podLeft + podW * 0.50f, podTop + podH * 0.90f, u * 1.3f, lFg.copy(alpha = 0.88f), Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 *  7) BAJAJ PULSAR 3-POD — Çakışmasız Sol İkaz Podu + Orta Analog Devir + Sağ LCD
 * ===================================================================================== */
internal fun DrawScope.drawBajajPulsarTriplePod(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val needle = Color(exact.needleHex)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)

    // Sol kanat ikaz/telemetri podu (0.03w..0.235w)
    val leftPod = ctx.w * 0.03f
    val leftW = ctx.w * 0.205f
    val lFg = drawExactLcdInset(leftPod, ctx.h * 0.22f, leftW, ctx.h * 0.50f, exact, 10f)
    exact.leftPodTags.take(3).forEachIndexed { i, tag ->
        val yRow = ctx.h * (0.31f + i * 0.145f)
        gText(tag, leftPod + leftW * 0.10f, yRow, min(leftW * 0.09f, u * 1.1f), accent, Paint.Align.LEFT, ctx.type.label, true)
        gText(formatExactPodTag(tag, ctx, exact), leftPod + leftW * 0.90f, yRow + u * 2.0f, min(leftW * 0.12f, u * 1.55f), lFg, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    // Merkez Pulsar Devir Podu (0.445w ± 0.180w = 0.265..0.625w -> %3 temiz boşluk)
    val cx = ctx.w * 0.445f
    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.33f, ctx.w * 0.180f)
    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.91f, Color(exact.dialFaceHex))
    drawTickRing(cx, cy, r * 0.85f, 135f, 260f, exact.tachMaxK.coerceIn(6, 14), 2, Color.White, redRatio, u * 0.92f, true, ctx.type.digits, r * 0.11f)
    drawTaperedNeedle(cx, cy, r * 0.74f, r * 0.18f, u * 0.62f, 135f + 260f * rpmRatio, needle)
    gText(exact.brandEmblem, cx, cy + r * 0.44f, r * 0.10f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Sağ Dot-Matrix Hız / Vites LCD Podu (0.655w..0.965w -> %3 temiz boşluk)
    val rightLeft = ctx.w * 0.655f
    val rightW = ctx.w * 0.31f
    val rFg = drawExactLcdInset(rightLeft, ctx.h * 0.20f, rightW, ctx.h * 0.54f, exact, 10f)
    gText(exact.modeTag, rightLeft + rightW * 0.08f, ctx.h * 0.27f, u * 1.25f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), rightLeft + rightW * 0.92f, ctx.h * 0.27f, u * 1.15f, rFg.copy(alpha = 0.8f), Paint.Align.RIGHT, ctx.type.digits, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, rightLeft + rightW * 0.40f, ctx.h * 0.48f, min(u * 8.6f, rightW * 0.34f), rFg, accent, ctx.type.digits)
    drawGearPod(rightLeft + rightW * 0.82f, ctx.h * 0.47f, min(u * 6.4f, rightW * 0.22f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    drawLinearBar(rightLeft + rightW * 0.08f, ctx.h * 0.59f, rightW * 0.84f, ctx.h * 0.032f, t.fuelLevelRatio, accent, rFg.copy(alpha = 0.18f), redlineRatio = 1.1f)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", rightLeft + rightW * 0.50f, ctx.h * 0.69f, u * 1.25f, rFg, Paint.Align.CENTER, ctx.type.digits, true)

    if (exact.hasDualTankLcd) {
        val tkFg = drawExactLcdInset(ctx.w * 0.30f, ctx.h * 0.78f, ctx.w * 0.40f, ctx.h * 0.105f, exact, 6f)
        gText("TANK CONSOLE · ${clusterClockText(ctx.clock24h)} · TRIP ${ctx.formatTrip()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.50f, ctx.h * 0.845f, u * 1.3f, tkFg, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.LCD)
}
