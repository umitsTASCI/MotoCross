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
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/* =====================================================================================
 *  NORTON V4SV — İngiliz 6" Karbon Superbike TFT (Ducati'den tamamen bağımsız!)
 * ===================================================================================== */
internal fun DrawScope.drawNortonV4SvCarbonTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val silver = Color(0xFFD8E0EA)
    val gold = Color(0xFFD4AF37)
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawBeveledModule(
        ctx.w * 0.03f, ctx.h * 0.05f, ctx.w * 0.94f, ctx.h * 0.82f,
        cornerPx = 14f, accentTop = gold, border = Color(0xFF343D4A),
        fillTop = Color(0xFF101318), fillBot = Color(0xFF050608),
    )
    drawExactShiftHardware(ctx.w * 0.50f, ctx.h * 0.09f, ctx.w * 0.38f, ctx, exact)

    // Sol üst Norton İngiliz gümüş/altın rozeti
    gText("NORTON", ctx.w * 0.07f, ctx.h * 0.12f, u * 1.9f, silver, Paint.Align.LEFT, ctx.type.label, true, spacing = 0.16f)
    gText("V4SV · ${exact.modeTag}", ctx.w * 0.93f, ctx.h * 0.12f, u * 1.35f, gold, Paint.Align.RIGHT, ctx.type.label, true)

    // Üst geniş 42-segmentli karbon-gümüş devir şeridi + dinamik ölçek sayıları
    val segs = 42
    val bx0 = ctx.w * 0.07f
    val bw = ctx.w * 0.86f
    val step = bw / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = rpmRatio >= f
        val col = when {
            !lit && f >= redRatio -> RL_RED.copy(alpha = 0.22f)
            !lit -> Color(0xFF1D2430)
            f >= redRatio -> RL_RED
            f >= 0.72f -> gold
            else -> silver
        }
        val barH = ctx.h * (0.065f + 0.05f * f)
        drawRect(col, Offset(bx0 + i * step, ctx.h * 0.29f - barH), Size((step * 0.72f).coerceAtLeast(3f), barH))
    }
    val maxK = exact.tachMaxK.coerceIn(10, 16)
    val kStep = if (maxK >= 15) 3 else 2
    for (k in kStep..maxK step kStep) {
        val f = (k / maxK.toFloat()).coerceIn(0f, 1f)
        gText("$k", bx0 + bw * f, ctx.h * 0.34f, u * 1.25f, if (f >= redRatio) RL_RED else silver.copy(alpha = 0.72f), Paint.Align.CENTER, ctx.type.digits, true)
    }

    // Sol yatış & telemetri kartı
    drawBeveledModule(ctx.w * 0.07f, ctx.h * 0.40f, ctx.w * 0.22f, ctx.h * 0.34f, cornerPx = 8f, accentTop = silver, border = Color(0xFF28313E), fillTop = Color(0xFF12171F), fillBot = Color(0xFF090C11))
    gText("LEAN ANGLE", ctx.w * 0.18f, ctx.h * 0.46f, u * 1.15f, gold, Paint.Align.CENTER, ctx.type.label, true)
    gText("${abs(t.leanAngleDeg).roundToInt()}°", ctx.w * 0.18f, ctx.h * 0.60f, u * 4.4f, Color.White, Paint.Align.CENTER, ctx.type.digits, true)
    gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.18f, ctx.h * 0.70f, u * 1.25f, silver.copy(alpha = 0.82f), Paint.Align.CENTER, ctx.type.digits, true)

    // Orta büyük hız + sağda vites & Britanya elektronik sütunu
    drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.45f, ctx.h * 0.63f, u * 13.5f, Color.White, gold, ctx.type.digits, italic = true)
    drawGearPod(ctx.w * 0.67f, ctx.h * 0.56f, u * 10.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)

    val rx = ctx.w * 0.79f
    listOf("MODE PRO-RACE", "TC  LEVEL 2", "WC  ACTIVE", "QS  UP / DN").forEachIndexed { idx, tag ->
        gText(tag, rx, ctx.h * (0.44f + idx * 0.085f), u * 1.3f, if (idx == 0) gold else silver, Paint.Align.LEFT, ctx.type.label, true)
    }
    gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()} · ${clusterClockText(ctx.clock24h)}", ctx.w * 0.50f, ctx.h * 0.82f, u * 1.35f, silver.copy(alpha = 0.84f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  HARLEY-DAVIDSON PAN AMERICA 1250 — 6.8" Dokunmatik Macera TFT
 * ===================================================================================== */
internal fun DrawScope.drawHarleyPanAmerica68Tft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val orange = Color(0xFFFF6A00)
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)

    drawBeveledModule(
        ctx.w * 0.05f, ctx.h * 0.05f, ctx.w * 0.90f, ctx.h * 0.82f,
        cornerPx = 16f, accentTop = orange, border = Color(0xFF2E3744),
        fillTop = Color(0xFF10151C), fillBot = Color(0xFF070A0F),
    )

    // Sol üst mod + sağ üst ARH (Adaptive Ride Height) & TPMS
    gText("PAN AMERICA 1250", ctx.w * 0.09f, ctx.h * 0.12f, u * 1.55f, orange, Paint.Align.LEFT, ctx.type.label, true)
    gText("OFF-ROAD+ · ARH AUTO", ctx.w * 0.91f, ctx.h * 0.12f, u * 1.3f, Color(0xFF38BDF8), Paint.Align.RIGHT, ctx.type.label, true)

    // Merkezde yarım daire macera devir yayı + büyük hız + vites
    val cx = ctx.w * 0.45f
    val cy = ctx.h * 0.54f
    val r = min(ctx.h * 0.34f, ctx.w * 0.26f)
    drawSegmentedArc(cx, cy, r, 155f, 230f, 34, rpmRatio, r * 0.12f, orange, Color(0xFF1D2532), ctx.redlineRatio.coerceIn(0.65f, 0.96f), RL_RED)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.02f, r * 0.52f, Color.White, orange, ctx.type.digits)
    drawGearPod(cx, cy + r * 0.52f, r * 0.30f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)

    // Sağ dikey macera telemetri sütunu (TPMS, Yakıt, Hararet, Yatış)
    val panelX = ctx.w * 0.72f
    val panelW = ctx.w * 0.19f
    drawBeveledModule(panelX, ctx.h * 0.19f, panelW, ctx.h * 0.58f, cornerPx = 10f, accentTop = orange, border = Color(0xFF283240), fillTop = Color(0xFF131A24), fillBot = Color(0xFF0B0F15))
    listOf(
        "TPMS F" to "2.5 BAR",
        "TPMS R" to "2.9 BAR",
        "LEAN" to "${abs(t.leanAngleDeg).roundToInt()}°",
        "TEMP" to formatTemp(t.coolantTempCelsius, ctx.useFahrenheit),
        "FUEL" to "${(t.fuelLevelRatio * 100f).roundToInt()}%",
    ).forEachIndexed { i, (k, v) ->
        val y = ctx.h * (0.26f + i * 0.105f)
        gText(k, panelX + panelW * 0.10f, y, u * 1.15f, Color(0xFF94A3B8), Paint.Align.LEFT, ctx.type.label, true)
        gText(v, panelX + panelW * 0.90f, y, u * 1.35f, if (i == 4) orange else Color.White, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    gText("ODO ${ctx.formatOdometer()} · RANGE ${ctx.formatRange()} · ${clusterClockText(ctx.clock24h)}", ctx.w * 0.50f, ctx.h * 0.83f, u * 1.35f, Color(0xFFD0D9E6), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  HARLEY-DAVIDSON SOFTAIL STREET BOB — 2.14" Gidon Yükseltici Hap Negatif LCD
 * ===================================================================================== */
internal fun DrawScope.drawHarleyRiserPillLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val accent = Color(exact.lcdAccentHex)
    val pillW = ctx.w * 0.74f
    val pillH = ctx.h * 0.38f
    val left = ctx.w * 0.50f - pillW * 0.5f
    val top = ctx.h * 0.28f

    // Siyah anotlu gidon yükseltici kıskaç gövdesi + ince negatif LCD kapsülü
    drawRoundRect(
        color = Color(0xFF14181F),
        topLeft = Offset(left - 18f, top - 16f),
        size = Size(pillW + 36f, pillH + 32f),
        cornerRadius = CornerRadius(pillH * 0.45f, pillH * 0.45f),
    )
    drawRoundRect(
        color = Color(0xFF333C49),
        topLeft = Offset(left - 18f, top - 16f),
        size = Size(pillW + 36f, pillH + 32f),
        cornerRadius = CornerRadius(pillH * 0.45f, pillH * 0.45f),
        style = Stroke(2.2f),
    )
    val fg = drawExactLcdInset(left, top, pillW, pillH, exact, pillH * 0.36f)

    // İnce üst yatay devir çizgisi (6000 RPM V-Twin)
    drawLinearBar(left + pillW * 0.14f, top + pillH * 0.14f, pillW * 0.72f, pillH * 0.08f, ctx.rpmRatio, accent, fg.copy(alpha = 0.16f))

    // Sol dikey yakıt segmenti
    drawSteppedLevelBars(left + pillW * 0.09f, top + pillH * 0.30f, pillW * 0.055f, pillH * 0.48f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)

    // Merkez büyük net hız
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + pillW * 0.46f, top + pillH * 0.68f, pillH * 0.52f, fg, accent, ctx.type.digits)

    // Sağda Vites & ODO/Saat
    drawGearPod(left + pillW * 0.76f, top + pillH * 0.54f, min(pillH * 0.44f, u * 7.8f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
    gText(clusterClockText(ctx.clock24h), left + pillW * 0.89f, top + pillH * 0.44f, u * 1.4f, fg.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)
    gText(ctx.formatOdometer(), left + pillW * 0.89f, top + pillH * 0.68f, u * 1.25f, accent, Paint.Align.CENTER, ctx.type.digits, true)

    gText("HARLEY-DAVIDSON · STREET BOB 114", ctx.w * 0.50f, top + pillH + ctx.h * 0.09f, u * 1.45f, Color(0xFF94A3B8), Paint.Align.CENTER, ctx.type.label, true, spacing = 0.12f)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 *  DUCATI DESERTX — 5" Dikey Rally Kulesi TFT (Roadbook Trip Master + Dik Yay)
 * ===================================================================================== */
internal fun DrawScope.drawDucatiDesertXRallyTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val ducatiRed = Color(0xFFFF1E27)
    val rallyAmber = Color(0xFFFFB020)
    val tw = min(ctx.w * 0.54f, ctx.h * 0.76f)
    val th = ctx.h * 0.82f
    val left = ctx.w * 0.50f - tw * 0.5f
    val top = ctx.h * 0.05f

    drawBeveledModule(left, top, tw, th, cornerPx = 14f, accentTop = ducatiRed, border = Color(0xFF313B49), fillTop = Color(0xFF0E131A), fillBot = Color(0xFF06080C))

    // Üst Ducati Rally Mod & Trip Master başlığı
    gText("DESERTX · RALLY", left + tw * 0.07f, top + th * 0.08f, u * 1.45f, rallyAmber, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), left + tw * 0.93f, top + th * 0.08f, u * 1.35f, Color.White, Paint.Align.RIGHT, ctx.type.digits, true)

    // Üst dikey kule devir yayı
    val cx = left + tw * 0.50f
    val cy = top + th * 0.34f
    val r = min(tw * 0.38f, th * 0.24f)
    drawSegmentedArc(cx, cy, r, 155f, 230f, 30, ctx.rpmRatio, r * 0.13f, Color.White, Color(0xFF1E2632), ctx.redlineRatio.coerceIn(0.65f, 0.96f), ducatiRed)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.08f, r * 0.54f, Color.White, rallyAmber, ctx.type.digits, italic = true)

    // Orta Roadbook Trip Master bölümü + Büyük Vites
    drawBeveledModule(left + tw * 0.07f, top + th * 0.55f, tw * 0.86f, th * 0.22f, cornerPx = 8f, accentTop = rallyAmber, border = Color(0xFF283242), fillTop = Color(0xFF131A24), fillBot = Color(0xFF0A0E14))
    gText("TRIP MASTER", left + tw * 0.12f, top + th * 0.61f, u * 1.15f, rallyAmber, Paint.Align.LEFT, ctx.type.label, true)
    gText(ctx.formatTrip(), left + tw * 0.12f, top + th * 0.72f, u * 2.6f, Color.White, Paint.Align.LEFT, ctx.type.digits, true)
    drawGearPod(left + tw * 0.78f, top + th * 0.66f, min(th * 0.16f, u * 8.2f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)

    // Alt Rally Elektronik Şeridi (DTC / ABS OFF-ROAD / FUEL / TEMP)
    gText("DTC 2 · ABS OFF · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", cx, top + th * 0.90f, u * 1.25f, Color(0xFFD0D9E6), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  VOGE 300 RALLY — Dikey Dakar Negatif LCD Kulesi
 * ===================================================================================== */
internal fun DrawScope.drawVoge300RallyVerticalLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val tw = min(ctx.w * 0.50f, ctx.h * 0.72f)
    val th = ctx.h * 0.80f
    val left = ctx.w * 0.50f - tw * 0.5f
    val top = ctx.h * 0.06f
    val fg = drawLcdGlassModule(left, top, tw, th, exact, 12f)
    val accent = Color(exact.lcdAccentHex)

    gText("VOGE 300 RALLY", left + tw * 0.50f, top + th * 0.08f, u * 1.35f, accent, Paint.Align.CENTER, ctx.type.label, true)
    // Üst 24-segmentli Dakar LCD devir çubuğu
    val segs = 24
    val step = (tw * 0.84f) / segs
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val col = if (ctx.rpmRatio >= f) (if (f >= redRatio) RL_RED else accent) else fg.copy(alpha = 0.16f)
        drawRect(col, Offset(left + tw * 0.08f + i * step, top + th * 0.14f), Size((step * 0.72f).coerceAtLeast(3f), th * 0.09f))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, left + tw * 0.50f, top + th * 0.44f, u * 12.0f, fg, accent, ctx.type.digits)
    drawGearPod(left + tw * 0.28f, top + th * 0.67f, min(tw * 0.24f, u * 8.0f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    drawSteppedLevelBars(left + tw * 0.56f, top + th * 0.57f, tw * 0.12f, th * 0.19f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
    gText("FUEL", left + tw * 0.62f, top + th * 0.80f, u * 1.05f, accent, Paint.Align.CENTER, ctx.type.label, true)
    gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), left + tw * 0.82f, top + th * 0.68f, u * 1.45f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("TRIP ${ctx.formatTrip()} · ODO ${ctx.formatOdometer()}", left + tw * 0.50f, top + th * 0.91f, u * 1.3f, fg.copy(alpha = 0.88f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}
