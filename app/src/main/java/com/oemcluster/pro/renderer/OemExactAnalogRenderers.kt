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
 *  1) HAYABUSA GEN 1 / GEN 2 — 4 ANALOG SAAT + MERKEZ VİTES/ODO LCD
 * ===================================================================================== */
internal fun DrawScope.drawHayabusaGen12QuadAnalog(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val fg = Color(exact.lcdFgHex)
    val accent = Color(exact.lcdAccentHex)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val spdRatio = (ctx.speedValue.toFloat() / exact.speedMaxKmh.coerceAtLeast(180)).coerceIn(0f, 1f)

    drawExactShiftHardware(ctx.w * 0.5f, ctx.h * 0.055f, ctx.w * 0.42f, ctx, exact)

    val cy = ctx.h * 0.46f
    val smallR = min(ctx.h * 0.22f, ctx.w * 0.115f)
    val bigR = min(ctx.h * 0.33f, ctx.w * 0.185f)

    // Sol küçük Fuel analog saati
    val fCx = ctx.w * 0.12f
    drawExactBezel(fCx, cy, smallR, exact.bezel, accent)
    drawRecessedDialFace(fCx, cy, smallR * 0.91f, dialFace)
    drawTickRing(fCx, cy, smallR * 0.86f, 200f, 140f, 4, 2, fg, 0.99f, u * 0.85f, false)
    drawTaperedNeedle(fCx, cy, smallR * 0.68f, smallR * 0.16f, u * 0.5f, 200f + 140f * t.fuelLevelRatio, needle)
    gText("E", fCx - smallR * 0.48f, cy + smallR * 0.28f, u * 1.4f, RL_AMBER, Paint.Align.CENTER, ctx.type.label, true)
    gText("F", fCx + smallR * 0.48f, cy + smallR * 0.28f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.label, true)
    gText("FUEL", fCx, cy + smallR * 0.60f, u * 1.15f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // İç sol büyük devir (Tach) saati
    val tCx = ctx.w * 0.34f
    drawExactBezel(tCx, cy, bigR, exact.bezel, accent)
    drawRecessedDialFace(tCx, cy, bigR * 0.91f, dialFace)
    drawTickRing(tCx, cy, bigR * 0.86f, 135f, 270f, exact.tachMaxK.coerceIn(6, 16), 2, fg, redRatio, u, true, ctx.type.digits, bigR * 0.115f)
    drawTaperedNeedle(tCx, cy, bigR * 0.74f, bigR * 0.18f, u * 0.7f, 135f + 270f * rpmRatio, needle)
    gText("x1000 RPM", tCx, cy + bigR * 0.52f, u * 1.35f, fg.copy(alpha = 0.7f), Paint.Align.CENTER, ctx.type.label, true)

    // İç sağ büyük hız (Speedo) saati
    val sCx = ctx.w * 0.66f
    val sMajor = (exact.speedMaxKmh / 40).coerceIn(4, 10)
    drawExactBezel(sCx, cy, bigR, exact.bezel, accent)
    drawRecessedDialFace(sCx, cy, bigR * 0.91f, dialFace)
    drawTickRing(sCx, cy, bigR * 0.86f, 135f, 270f, sMajor, 2, fg, 0.92f, u, true, ctx.type.digits, bigR * 0.11f) { "${it * 40}" }
    drawTaperedNeedle(sCx, cy, bigR * 0.74f, bigR * 0.18f, u * 0.7f, 135f + 270f * spdRatio, needle)
    gText(ctx.speedUnit.uppercase(), sCx, cy + bigR * 0.52f, u * 1.35f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Sağ küçük hararet (Temp) analog saati
    val hCx = ctx.w * 0.88f
    val tempNorm = ((t.coolantTempCelsius - 45.0) / 75.0).toFloat().coerceIn(0f, 1f)
    drawExactBezel(hCx, cy, smallR, exact.bezel, accent)
    drawRecessedDialFace(hCx, cy, smallR * 0.91f, dialFace)
    drawTickRing(hCx, cy, smallR * 0.86f, 200f, 140f, 4, 2, fg, 0.85f, u * 0.85f, false)
    drawTaperedNeedle(hCx, cy, smallR * 0.68f, smallR * 0.16f, u * 0.5f, 200f + 140f * tempNorm, needle)
    gText("C", hCx - smallR * 0.48f, cy + smallR * 0.28f, u * 1.4f, RL_CYAN, Paint.Align.CENTER, ctx.type.label, true)
    gText("H", hCx + smallR * 0.48f, cy + smallR * 0.28f, u * 1.4f, RL_RED, Paint.Align.CENTER, ctx.type.label, true)
    gText("TEMP", hCx, cy + smallR * 0.60f, u * 1.15f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Alt merkez gömülü dijital gear/ODO LCD
    val lcdW = ctx.w * 0.34f
    val lcdH = ctx.h * 0.145f
    val lcdLeft = ctx.w * 0.5f - lcdW * 0.5f
    val lcdTop = ctx.h * 0.745f
    val lFg = drawExactLcdInset(lcdLeft, lcdTop, lcdW, lcdH, exact)
    drawGearPod(lcdLeft + lcdW * 0.16f, lcdTop + lcdH * 0.50f, min(lcdH * 0.72f, u * 7f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("ODO ${ctx.formatOdometer()} · T1 ${ctx.formatTrip()}", lcdLeft + lcdW * 0.62f, lcdTop + lcdH * 0.44f, u * 1.45f, lFg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${exact.brandEmblem} · ${exact.modeTag}", lcdLeft + lcdW * 0.62f, lcdTop + lcdH * 0.76f, u * 1.25f, accent, Paint.Align.CENTER, ctx.type.label, true)
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  2) TWIN ANALOG + MERKEZ EKRAN — Çift Yuvarlak Saat + Orta TFT/LCD
 * ===================================================================================== */
internal fun DrawScope.drawTwinAnalogCenterScreen(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val dialFace = Color(exact.dialFaceHex)
    val needle = Color(exact.needleHex)
    val fg = Color(exact.lcdFgHex)
    val accent = Color(exact.lcdAccentHex)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)
    val spdRatio = (ctx.speedValue.toFloat() / exact.speedMaxKmh.coerceAtLeast(180)).coerceIn(0f, 1f)

    drawExactShiftHardware(ctx.w * 0.5f, ctx.h * 0.06f, ctx.w * 0.34f, ctx, exact)

    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.34f, ctx.w * 0.21f)

    // Sol büyük Devir Saati
    val lCx = ctx.w * 0.24f
    drawExactBezel(lCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(lCx, cy, r * 0.91f, dialFace)
    drawTickRing(lCx, cy, r * 0.86f, 135f, 270f, exact.tachMaxK.coerceIn(6, 16), 2, Color.White, redRatio, u, true, ctx.type.digits, r * 0.115f)
    drawTaperedNeedle(lCx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 270f * rpmRatio, needle)
    gText("x1000 RPM", lCx, cy + r * 0.54f, u * 1.25f, Color(0xFF94A3B8), Paint.Align.CENTER, ctx.type.label, true)

    // Sağ büyük Hız Saati
    val rCx = ctx.w * 0.76f
    val sMajor = (exact.speedMaxKmh / 40).coerceIn(4, 10)
    drawExactBezel(rCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(rCx, cy, r * 0.91f, dialFace)
    drawTickRing(rCx, cy, r * 0.86f, 135f, 270f, sMajor, 2, Color.White, 0.92f, u, true, ctx.type.digits, r * 0.11f) { "${it * 40}" }
    drawTaperedNeedle(rCx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 270f * spdRatio, needle)
    gText(ctx.speedUnit.uppercase(), rCx, cy + r * 0.54f, u * 1.25f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Orta gömülü TFT/LCD Panel
    val midW = ctx.w * 0.22f
    val midH = ctx.h * 0.56f
    val midLeft = ctx.w * 0.50f - midW * 0.5f
    val midTop = ctx.h * 0.19f
    val lFg = drawExactLcdInset(midLeft, midTop, midW, midH, exact)
    gText(exact.brandEmblem, midLeft + midW * 0.5f, midTop + midH * 0.11f, u * 1.3f, accent, Paint.Align.CENTER, ctx.type.label, true)
    drawGearPod(midLeft + midW * 0.5f, midTop + midH * 0.34f, min(midW * 0.38f, u * 9f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("${ctx.speedValue} ${ctx.speedUnit}", midLeft + midW * 0.5f, midTop + midH * 0.56f, min(midW * 0.18f, u * 3.0f), lFg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${exact.rightPodTags.getOrElse(1) { "TEMP" }} ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", midLeft + midW * 0.5f, midTop + midH * 0.72f, u * 1.35f, lFg.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", midLeft + midW * 0.5f, midTop + midH * 0.87f, u * 1.2f, accent, Paint.Align.CENTER, ctx.type.digits, true)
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
    val spdRatio = (ctx.speedValue.toFloat() / exact.speedMaxKmh.coerceAtLeast(160)).coerceIn(0f, 1f)

    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.36f, ctx.w * 0.22f)

    // Sol Mermi Kasa: Hız
    val lCx = ctx.w * 0.29f
    val sMajor = (exact.speedMaxKmh / 40).coerceIn(4, 9)
    drawExactBezel(lCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(lCx, cy, r * 0.91f, dialFace)
    drawTickRing(lCx, cy, r * 0.86f, 135f, 270f, sMajor, 2, tickCol, 0.92f, u, true, ctx.type.digits, r * 0.11f) { "${it * 40}" }
    drawTaperedNeedle(lCx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 270f * spdRatio, needle)
    val lFg = drawExactLcdInset(lCx - r * 0.42f, cy + r * 0.32f, r * 0.84f, r * 0.26f, exact, 5f)
    gText(ctx.formatOdometer(), lCx, cy + r * 0.48f, r * 0.11f, lFg, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Mermi Kasa: Devir + Vites/Saat penceresi
    val rCx = ctx.w * 0.71f
    drawExactBezel(rCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(rCx, cy, r * 0.91f, dialFace)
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
    val spdRatio = (ctx.speedValue.toFloat() / exact.speedMaxKmh.coerceAtLeast(140)).coerceIn(0f, 1f)
    val sMajor = (exact.speedMaxKmh / 20).coerceIn(5, 11)

    drawExactBezel(mainCx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(mainCx, cy, r * 0.91f, dialFace)
    drawTickRing(mainCx, cy, r * 0.86f, 135f, 270f, sMajor, 2, tickCol, 0.94f, u, true, ctx.type.digits, r * 0.105f) { "${it * 20}" }
    drawTaperedNeedle(mainCx, cy, r * 0.74f, r * 0.18f, u * 0.7f, 135f + 270f * spdRatio, needle)
    gText(exact.brandEmblem, mainCx, cy - r * 0.36f, r * 0.105f, accent, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.10f)

    // Alt gömülü LCD penceresi
    val lFg = drawExactLcdInset(mainCx - r * 0.44f, cy + r * 0.28f, r * 0.88f, r * 0.30f, exact, 6f)
    gText("G ${ctx.gearText} · ${ctx.formatOdometer()}", mainCx, cy + r * 0.42f, r * 0.105f, lFg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${clusterClockText(ctx.clock24h)}", mainCx, cy + r * 0.54f, r * 0.088f, lFg.copy(alpha = 0.82f), Paint.Align.CENTER, ctx.type.digits, true)

    // Royal Enfield yuvarlak uydu Tripper Turn-by-Turn podu
    if (exact.hasTripperPod) {
        val podCx = ctx.w * 0.74f
        val podR = r * 0.52f
        drawExactBezel(podCx, cy, podR, OemBezelMaterial.BLACK_ANODIZED, Color(0xFF00D4FF))
        drawRecessedDialFace(podCx, cy, podR * 0.90f, Color(0xFF0B1117))
        gText("TRIPPER NAV", podCx, cy - podR * 0.48f, podR * 0.12f, Color(0xFF00D4FF), Paint.Align.CENTER, ctx.type.label, true)
        gText("↑", podCx, cy - podR * 0.02f, podR * 0.58f, Color.White, Paint.Align.CENTER, ctx.type.label, true)
        gText("950 m", podCx, cy + podR * 0.38f, podR * 0.24f, accent, Paint.Align.CENTER, ctx.type.digits, true)
        gText("SAĞA DÖN", podCx, cy + podR * 0.58f, podR * 0.14f, Color(0xFF94A3B8), Paint.Align.CENTER, ctx.type.label, true)
    }
    drawStatusRail(ctx, RailStyle.CLASSIC)
}

/* =====================================================================================
 *  5) COWL TACH + DEPO KONSOLLU CRUISER — Üst Gidon Podu + Alt Depo Ekranı
 * ===================================================================================== */
internal fun DrawScope.drawCowlTachTankConsole(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)

    // Üst gidon şerit podu
    val topLeft = ctx.w * 0.24f
    val topW = ctx.w * 0.52f
    val topY = ctx.h * 0.07f
    val topH = ctx.h * 0.22f
    val topFg = drawExactLcdInset(topLeft, topY, topW, topH, exact, 12f)
    gText("${ctx.speedValue}", topLeft + topW * 0.36f, topY + topH * 0.68f, topH * 0.62f, topFg, Paint.Align.RIGHT, ctx.type.digits, true)
    gText(ctx.speedUnit.uppercase(), topLeft + topW * 0.38f, topY + topH * 0.66f, topH * 0.22f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText("${ctx.mappedRpm.roundToInt()} RPM", topLeft + topW * 0.88f, topY + topH * 0.64f, topH * 0.24f, RL_AMBER, Paint.Align.RIGHT, ctx.type.digits, true)

    // Alt büyük yuvarlak Depo Konsolu (Diavel / V-Rod / Rocket / Fat Bob)
    val cx = ctx.w * 0.50f
    val cy = ctx.h * 0.59f
    val r = min(ctx.h * 0.30f, ctx.w * 0.24f)
    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.91f, Color(exact.lcdBgHex))
    drawSegmentedArc(cx, cy, r * 0.78f, 145f, 250f, 32, rpmRatio, r * 0.10f, accent, Color(0xFF1D2430), 0.84f, RL_RED)
    gText(exact.brandEmblem, cx, cy - r * 0.34f, r * 0.13f, accent, Paint.Align.CENTER, ctx.type.label, true)
    drawGearBadge(ctx, cx, cy + r * 0.04f, r * 0.52f, accent, topFg, ctx.type.digits)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${exact.modeTag}", cx, cy + r * 0.54f, r * 0.13f, topFg, Paint.Align.CENTER, ctx.type.label, true)
    drawStatusRail(ctx, RailStyle.TFT)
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
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)

    drawExactShiftHardware(ctx.w * 0.5f, ctx.h * 0.06f, ctx.w * 0.38f, ctx, exact)

    val cy = ctx.h * 0.49f
    val dialCx: Float
    val dialR: Float
    val podLeft: Float
    val podW: Float
    when (exact.analogLayout) {
        OemAnalogSideLayout.RIGHT_DIAL_LEFT_LCD -> {
            dialCx = ctx.w * 0.65f
            dialR = min(ctx.h * 0.36f, ctx.w * 0.24f)
            podLeft = ctx.w * 0.04f
            podW = ctx.w * 0.31f
        }
        OemAnalogSideLayout.CENTER_DIAL_FLANK_WINGS -> {
            dialCx = ctx.w * 0.50f
            dialR = min(ctx.h * 0.37f, ctx.w * 0.24f)
            podLeft = ctx.w * 0.75f
            podW = ctx.w * 0.22f
            // Sol kanat modülü (LAP / TEMP / TRIP)
            val wingLeft = ctx.w * 0.03f
            val wFg = drawExactLcdInset(wingLeft, ctx.h * 0.22f, ctx.w * 0.22f, ctx.h * 0.52f, exact)
            exact.leftPodTags.take(3).forEachIndexed { i, tag ->
                val yBase = ctx.h * (0.31f + i * 0.16f)
                gText(tag, wingLeft + ctx.w * 0.025f, yBase, u * 1.1f, accent, Paint.Align.LEFT, ctx.type.label, true)
                gText(formatExactPodTag(tag, ctx, exact), wingLeft + ctx.w * 0.195f, yBase + u * 2.1f, u * 1.75f, wFg, Paint.Align.RIGHT, ctx.type.digits, true)
            }
        }
        else -> {
            dialCx = ctx.w * 0.33f
            dialR = min(ctx.h * 0.37f, ctx.w * 0.24f)
            podLeft = ctx.w * 0.63f
            podW = ctx.w * 0.33f
        }
    }

    drawExactBezel(dialCx, cy, dialR, exact.bezel, accent)
    drawRecessedDialFace(dialCx, cy, dialR * 0.91f, dialFace)
    val stepK = if (exact.tachMaxK >= 14) 2 else 1
    val majors = (exact.tachMaxK / stepK).coerceIn(5, 14)
    drawTickRing(dialCx, cy, dialR * 0.86f, 130f, 275f, majors, stepK * 2, tickCol, redRatio, u, true, ctx.type.digits, dialR * 0.11f) { "${it * stepK}" }
    drawTaperedNeedle(dialCx, cy, dialR * 0.76f, dialR * 0.19f, u * 0.68f, 130f + 275f * rpmRatio, needle)
    gText(exact.brandEmblem, dialCx, cy - dialR * 0.30f, dialR * 0.10f, accent, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.08f)
    gText("x1000 r/min", dialCx, cy + dialR * 0.56f, dialR * 0.095f, tickCol.copy(alpha = 0.65f), Paint.Align.CENTER, ctx.type.label, true)

    // Ana LCD/Vites Podu
    val podTop = ctx.h * 0.17f
    val podH = ctx.h * 0.64f
    val lFg = drawExactLcdInset(podLeft, podTop, podW, podH, exact)
    gText(exact.modeTag, podLeft + podW * 0.08f, podTop + podH * 0.11f, u * 1.25f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), podLeft + podW * 0.92f, podTop + podH * 0.11f, u * 1.2f, lFg.copy(alpha = 0.78f), Paint.Align.RIGHT, ctx.type.digits, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, podLeft + podW * 0.50f, podTop + podH * 0.39f, min(u * 9.5f, podW * 0.36f), lFg, accent, ctx.type.digits)
    drawGearPod(podLeft + podW * 0.28f, podTop + podH * 0.64f, min(u * 7.2f, podW * 0.25f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), podLeft + podW * 0.90f, podTop + podH * 0.62f, u * 1.75f, lFg, Paint.Align.RIGHT, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", podLeft + podW * 0.90f, podTop + podH * 0.72f, u * 1.45f, accent, Paint.Align.RIGHT, ctx.type.digits, true)
    gText("ODO ${ctx.formatOdometer()} · T1 ${ctx.formatTrip()}", podLeft + podW * 0.50f, podTop + podH * 0.90f, u * 1.3f, lFg.copy(alpha = 0.88f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 *  7) BAJAJ PULSAR / DOMINAR 3-POD + DEPO EKRANI
 * ===================================================================================== */
internal fun DrawScope.drawBajajPulsarTriplePod(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val needle = Color(exact.needleHex)
    val dialScaleMax = exact.tachMaxK * 1000.0
    val rpmRatio = (ctx.mappedRpm / dialScaleMax).toFloat().coerceIn(0f, 1f)
    val redRatio = (ctx.redlineRpm / dialScaleMax).toFloat().coerceIn(0.65f, 0.96f)

    // Sol kanat ikaz podu
    val leftPod = ctx.w * 0.04f
    val lFg = drawExactLcdInset(leftPod, ctx.h * 0.23f, ctx.w * 0.21f, ctx.h * 0.48f, exact, 10f)
    exact.leftPodTags.take(3).forEachIndexed { i, tag ->
        val yRow = ctx.h * (0.33f + i * 0.14f)
        gText(tag, leftPod + ctx.w * 0.02f, yRow, u * 1.15f, accent, Paint.Align.LEFT, ctx.type.label, true)
        gText(formatExactPodTag(tag, ctx, exact), leftPod + ctx.w * 0.19f, yRow + u * 2.1f, u * 1.6f, lFg, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    // Merkez Pulsar Devir Podu
    val cx = ctx.w * 0.44f
    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.34f, ctx.w * 0.21f)
    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.91f, Color(exact.dialFaceHex))
    drawTickRing(cx, cy, r * 0.85f, 135f, 260f, exact.tachMaxK.coerceIn(6, 14), 2, Color.White, redRatio, u, true, ctx.type.digits, r * 0.115f)
    drawTaperedNeedle(cx, cy, r * 0.74f, r * 0.18f, u * 0.65f, 135f + 260f * rpmRatio, needle)
    gText(exact.brandEmblem, cx, cy + r * 0.44f, r * 0.105f, accent, Paint.Align.CENTER, ctx.type.label, true)

    // Sağ Dot-Matrix Hız / Vites LCD Podu
    val rightLeft = ctx.w * 0.64f
    val rightW = ctx.w * 0.31f
    val rFg = drawExactLcdInset(rightLeft, ctx.h * 0.20f, rightW, ctx.h * 0.54f, exact, 10f)
    gText(exact.modeTag, rightLeft + rightW * 0.08f, ctx.h * 0.27f, u * 1.3f, accent, Paint.Align.LEFT, ctx.type.label, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, rightLeft + rightW * 0.48f, ctx.h * 0.46f, min(u * 9.0f, rightW * 0.36f), rFg, accent, ctx.type.digits)
    drawGearPod(rightLeft + rightW * 0.82f, ctx.h * 0.46f, u * 6.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", rightLeft + rightW * 0.50f, ctx.h * 0.68f, u * 1.3f, rFg, Paint.Align.CENTER, ctx.type.digits, true)

    if (exact.hasDualTankLcd) {
        val tkFg = drawExactLcdInset(ctx.w * 0.30f, ctx.h * 0.77f, ctx.w * 0.40f, ctx.h * 0.11f, exact, 6f)
        gText("TANK CONSOLE · ${clusterClockText(ctx.clock24h)} · TRIP ${ctx.formatTrip()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.50f, ctx.h * 0.84f, u * 1.35f, tkFg, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.LCD)
}
