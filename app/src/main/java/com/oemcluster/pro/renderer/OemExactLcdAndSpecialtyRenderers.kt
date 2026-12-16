package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import kotlin.math.roundToInt

/** İnce piksel segment ızgaralı gerçekçi OEM LCD cam modülü. */
internal fun DrawScope.drawLcdGlassModule(
    left: Float,
    top: Float,
    w: Float,
    h: Float,
    exact: OemExactModelSpec,
    cornerPx: Float = 10f,
): Color {
    val fg = drawExactLcdInset(left, top, w, h, exact, cornerPx)
    // Yatay ince LCD cam yansıması + karakter ayırıcı çizgileri
    drawLine(fg.copy(alpha = 0.08f), Offset(left + w * 0.04f, top + h * 0.42f), Offset(left + w * 0.96f, top + h * 0.42f), 1.0f)
    drawLine(fg.copy(alpha = 0.08f), Offset(left + w * 0.04f, top + h * 0.76f), Offset(left + w * 0.96f, top + h * 0.76f), 1.0f)
    return fg
}

/* =====================================================================================
 *  8) TRIUMPH TRIDENT / TIGER 660 HALFMOON TFT — Üst Beyaz/Siyah Yarımay + Alt Renkli TFT
 * ===================================================================================== */
internal fun DrawScope.drawTriumphTridentHalfmoonTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val cx = ctx.w * 0.50f
    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.41f, ctx.w * 0.30f)
    val accent = Color(exact.lcdAccentHex)
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)

    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.92f, Color(0xFF0A0D12))

    // Üst yarı-ay monokrom LCD yay + dev hız
    drawSegmentedArc(cx, cy, r * 0.78f, 190f, 160f, 24, rpmRatio, r * 0.085f, Color.White, Color(0xFF1D2430), 0.85f, RL_RED)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy - r * 0.06f, r * 0.46f, Color.White, Color(0xFF94A3B8), ctx.type.digits)

    // Yatay ayırıcı & alt renkli TFT yarı-ayı
    drawLine(Color(0xFF283242), Offset(cx - r * 0.86f, cy + r * 0.08f), Offset(cx + r * 0.86f, cy + r * 0.08f), 2f)
    drawBeveledModule(cx - r * 0.62f, cy + r * 0.16f, r * 1.24f, r * 0.52f, cornerPx = 12f, accentTop = accent, border = Color(0xFF253244), fillTop = Color(0xFF101926), fillBot = Color(0xFF080D14))
    drawGearPod(cx - r * 0.34f, cy + r * 0.42f, r * 0.28f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
    gText(exact.modeTag, cx + r * 0.16f, cy + r * 0.34f, r * 0.11f, accent, Paint.Align.CENTER, ctx.type.label, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${ctx.formatOdometer()}", cx + r * 0.16f, cy + r * 0.53f, r * 0.095f, Color(0xFFDCE4EE), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  9) DUCATI 1199 / 1299 SUPERQUADRO TFT — Kemerli Üst Devir + Sağ DTC/DQS/EBC Matrisi
 * ===================================================================================== */
internal fun DrawScope.drawDucatiSuperquadro1199Tft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)

    drawBeveledModule(ctx.w * 0.04f, ctx.h * 0.05f, ctx.w * 0.92f, ctx.h * 0.81f, cornerPx = 14f, accentTop = accent, border = Color(0xFF2C3542), fillTop = Color(0xFF0E1319), fillBot = Color(0xFF05070A))
    drawExactShiftHardware(ctx.w * 0.50f, ctx.h * 0.085f, ctx.w * 0.36f, ctx, exact)

    // Sol-üst kemerli Devir Çubuğu
    val segs = 40
    val barX0 = ctx.w * 0.08f
    val barW = ctx.w * 0.84f
    val step = barW / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val yArc = ctx.h * (0.28f - 0.11f * kotlin.math.sin(f * kotlin.math.PI * 0.75).toFloat())
        val lit = rpmRatio >= f
        val col = when {
            !lit && f >= 0.85f -> RL_RED.copy(alpha = 0.20f)
            !lit -> Color(0xFF1A222D)
            f >= 0.85f -> RL_RED
            else -> Color(0xFFF4F7FA)
        }
        drawRect(col, Offset(barX0 + i * step, yArc), Size((step * 0.72f).coerceAtLeast(3f), ctx.h * (0.06f + 0.04f * f)))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.36f, ctx.h * 0.62f, ctx.u * 13.5f, Color.White, accent, ctx.type.digits, italic = true)
    drawGearPod(ctx.w * 0.62f, ctx.h * 0.54f, ctx.u * 11f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)

    // Sağ Ducati Elektronik Matrisi
    val mLeft = ctx.w * 0.75f
    listOf("DTC 3", "DWC 2", "EBC 2", "DQS UP/DW").forEachIndexed { idx, tag ->
        val y = ctx.h * (0.40f + idx * 0.095f)
        gText(tag, mLeft, y, u * 1.45f, if (idx == 0) accent else Color(0xFFD0D9E6), Paint.Align.LEFT, ctx.type.label, true)
    }
    gText("${exact.brandEmblem} · ${exact.modeTag} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.50f, ctx.h * 0.80f, u * 1.55f, accent, Paint.Align.CENTER, ctx.type.label, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 * 10) TVS APACHE RTR 310 DİNAMİK 5" TFT
 * ===================================================================================== */
internal fun DrawScope.drawTvsRtr310DynamicTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val fg = Color(exact.lcdFgHex)
    drawBeveledModule(ctx.w * 0.05f, ctx.h * 0.06f, ctx.w * 0.90f, ctx.h * 0.80f, cornerPx = 12f, accentTop = accent, border = accent.copy(alpha = 0.5f), fillTop = Color(0xFF0E141E), fillBot = Color(0xFF06090D))

    val segs = 36
    val barX0 = ctx.w * 0.09f
    val step = (ctx.w * 0.82f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.86f) RL_RED else accent) else Color(0xFF1D2733)
        drawRect(col, Offset(barX0 + i * step, ctx.h * 0.14f), Size((step * 0.72f).coerceAtLeast(3f), ctx.h * 0.11f))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.32f, ctx.h * 0.58f, ctx.u * 12.5f, fg, accent, ctx.type.digits, italic = true)
    drawGearPod(ctx.w * 0.57f, ctx.h * 0.53f, ctx.u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
    gText("${exact.modeTag} MODE", ctx.w * 0.78f, ctx.h * 0.39f, u * 1.6f, accent, Paint.Align.CENTER, ctx.type.label, true)
    gText("TPMS 2.2 / 2.5 BAR", ctx.w * 0.78f, ctx.h * 0.51f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.78f, ctx.h * 0.63f, u * 1.4f, RL_AMBER, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 * 11) YAMAHA MT-07 / R3 / R7 NEGATİF LCD
 * ===================================================================================== */
internal fun DrawScope.drawYamahaM1NegativeLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.08f
    val top = ctx.h * 0.08f
    val w = ctx.w * 0.84f
    val h = ctx.h * 0.77f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.40f, ctx, exact)

    // Yatay adım-basamaklı Yamaha LCD devir barı
    val segs = 34
    val step = (w * 0.88f) / segs
    val bx0 = left + w * 0.06f
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.85f) RL_RED else fg) else fg.copy(alpha = 0.14f)
        val bH = h * (0.09f + 0.07f * f)
        drawRect(col, Offset(bx0 + i * step, top + h * 0.34f - bH), Size((step * 0.70f).coerceAtLeast(3f), bH))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.34f, top + h * 0.68f, u * 12.5f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.63f, top + h * 0.59f, u * 9.0f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText(exact.brandEmblem, left + w * 0.84f, top + h * 0.51f, u * 1.45f, accent, Paint.Align.CENTER, ctx.type.label, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", left + w * 0.84f, top + h * 0.62f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("ODO ${ctx.formatOdometer()} · TRIP ${ctx.formatTrip()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", left + w * 0.50f, top + h * 0.90f, u * 1.45f, fg.copy(alpha = 0.88f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 12) HONDA CB650R / CBR500R / GROM INVERTED SPORT LCD
 * ===================================================================================== */
internal fun DrawScope.drawHondaInvertedSportLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.07f
    val top = ctx.h * 0.08f
    val w = ctx.w * 0.86f
    val h = ctx.h * 0.77f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.38f, ctx, exact)

    val segs = 32
    val step = (w * 0.88f) / segs
    val bx0 = left + w * 0.06f
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.86f) RL_RED else accent) else fg.copy(alpha = 0.14f)
        drawRect(col, Offset(bx0 + i * step, top + h * 0.16f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.14f))
    }

    gText(exact.brandEmblem, left + w * 0.12f, top + h * 0.49f, u * 1.4f, accent, Paint.Align.LEFT, ctx.type.label, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.39f, top + h * 0.69f, u * 12.0f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.74f, top + h * 0.58f, u * 9.2f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
    gText("REV ${ctx.mappedRpm.roundToInt()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ${clusterClockText(ctx.clock24h)}", left + w * 0.50f, top + h * 0.90f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 13) KAWASAKI EXACT LCD — Ninja 400 / Z650 / Versys / Z1000SX LCD
 * ===================================================================================== */
internal fun DrawScope.drawKawasakiExactLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.07f
    val top = ctx.h * 0.08f
    val w = ctx.w * 0.86f
    val h = ctx.h * 0.77f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.36f, ctx, exact)

    val segs = 30
    val step = (w * 0.86f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.84f) RL_RED else accent) else fg.copy(alpha = 0.16f)
        drawRect(col, Offset(left + w * 0.07f + i * step, top + h * (0.28f - 0.10f * f)), Size((step * 0.72f).coerceAtLeast(3f), h * 0.13f))
    }
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.35f, top + h * 0.68f, u * 12.2f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.66f, top + h * 0.58f, u * 9.0f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
    gText(if (ctx.rpmRatio < 0.45f) "ECO" else exact.modeTag, left + w * 0.85f, top + h * 0.54f, u * 1.55f, RL_GREEN, Paint.Align.CENTER, ctx.type.label, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.90f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 14) SUZUKI EXACT LCD — GSX-R1000R L7 / GSX-S1000 / SV650 / V-Strom
 * ===================================================================================== */
internal fun DrawScope.drawSuzukiExactLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.06f
    val top = ctx.h * 0.08f
    val w = ctx.w * 0.88f
    val h = ctx.h * 0.77f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 10f)
    val accent = Color(exact.lcdAccentHex)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.40f, ctx, exact)

    val segs = 34
    val step = (w * 0.88f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.85f) RL_RED else accent) else fg.copy(alpha = 0.14f)
        drawRect(col, Offset(left + w * 0.06f + i * step, top + h * 0.16f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.14f))
    }

    gText("S-DMS A · TC 2", left + w * 0.14f, top + h * 0.52f, u * 1.5f, accent, Paint.Align.LEFT, ctx.type.label, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.42f, top + h * 0.69f, u * 12.2f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.74f, top + h * 0.58f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("${exact.brandEmblem} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.90f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 15) EURO EXACT LCD — KTM Duke Gen1 Turuncu LCD / BMW G310 / Ducati Monster LCD / Aprilia RS125
 * ===================================================================================== */
internal fun DrawScope.drawEuroExactLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.08f
    val top = ctx.h * 0.08f
    val w = ctx.w * 0.84f
    val h = ctx.h * 0.77f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 10f)
    val accent = Color(exact.lcdAccentHex)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.36f, ctx, exact)

    val segs = 28
    val step = (w * 0.86f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.86f) RL_RED else fg) else fg.copy(alpha = 0.16f)
        drawRect(col, Offset(left + w * 0.07f + i * step, top + h * 0.16f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.14f))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.34f, top + h * 0.68f, u * 12.2f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.63f, top + h * 0.58f, u * 8.8f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
    exact.rightPodTags.take(2).forEachIndexed { idx, tag ->
        gText("${tag.take(5)} ${formatExactPodTag(tag, ctx, exact)}", left + w * 0.93f, top + h * (0.50f + idx * 0.14f), u * 1.35f, fg, Paint.Align.RIGHT, ctx.type.digits, true)
    }
    gText("${exact.brandEmblem} · ${exact.modeTag} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.90f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 16) SINGLE ROUND NEGATIVE LCD — Scrambler / XSR700 / Rebel 500-1100 / Svartpilen LCD
 * ===================================================================================== */
internal fun DrawScope.drawSingleRoundNegativeLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val cx = ctx.w * 0.50f
    val cy = ctx.h * 0.47f
    val r = min(ctx.h * 0.41f, ctx.w * 0.30f)
    val accent = Color(exact.lcdAccentHex)
    val fg = Color(exact.lcdFgHex)
    val bg = Color(exact.lcdBgHex)

    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.92f, bg)
    drawSegmentedArc(cx, cy, r * 0.78f, 145f, 250f, 30, ctx.rpmRatio, r * 0.085f, accent, fg.copy(alpha = 0.16f), 0.85f, RL_RED)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx - r * 0.10f, cy + r * 0.08f, r * 0.42f, fg, accent, ctx.type.digits)
    drawGearPod(cx + r * 0.32f, cy + r * 0.02f, r * 0.25f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
    gText(exact.brandEmblem, cx, cy - r * 0.42f, r * 0.11f, accent, Paint.Align.CENTER, ctx.type.label, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", cx, cy + r * 0.44f, r * 0.10f, fg.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 17) COMPACT SPORT LCD — 125-500cc Hafif Sport / Commuter Dijital Göstergeler
 * ===================================================================================== */
internal fun DrawScope.drawCompactSportLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.08f
    val top = ctx.h * 0.08f
    val w = ctx.w * 0.84f
    val h = ctx.h * 0.77f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.34f, ctx, exact)
    val segs = 26
    val step = (w * 0.84f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= 0.86f) RL_RED else accent) else fg.copy(alpha = 0.16f)
        drawRect(col, Offset(left + w * 0.08f + i * step, top + h * 0.17f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.12f))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.34f, top + h * 0.67f, u * 11.8f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.64f, top + h * 0.57f, u * 8.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("${exact.displacementCc} cc", left + w * 0.86f, top + h * 0.51f, u * 1.55f, accent, Paint.Align.CENTER, ctx.type.digits, true)
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", left + w * 0.86f, top + h * 0.63f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${exact.brandEmblem} · ${exact.modeTag} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.90f, u * 1.4f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 18) ENDURO / COMPACT MOTOCROSS MINIMAL LCD — EXC / FE / CRF-L / WR / KLX / Beta
 * ===================================================================================== */
internal fun DrawScope.drawEnduroCompMinimalLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val u = ctx.u
    val left = ctx.w * 0.14f
    val top = ctx.h * 0.10f
    val w = ctx.w * 0.72f
    val h = ctx.h * 0.74f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 14f)
    val accent = Color(exact.lcdAccentHex)

    gText("${exact.brandEmblem} · ${exact.modeTag}", left + w * 0.08f, top + h * 0.14f, u * 1.5f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), left + w * 0.92f, top + h * 0.14f, u * 1.5f, fg, Paint.Align.RIGHT, ctx.type.digits, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.50f, top + h * 0.56f, u * 14.5f, fg, accent, ctx.type.digits)
    val hrs = String.format(java.util.Locale.US, "%.1f HRS", (ctx.rideTimeSeconds / 3600.0).coerceAtLeast(12.4))
    gText("$hrs · TRIP ${ctx.formatTrip()} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.86f, u * 1.55f, fg.copy(alpha = 0.9f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}
