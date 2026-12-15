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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 1:1 Avrupa OEM Gösterge Ailesi (Tam Ekran / Çerçevesiz):
 * - BMW Motorrad (M-Track Core Screen, 6.5" Connectivity)
 * - Ducati (Multistrada V4 Radar/Nav, Panigale/Streetfighter Track Evo)
 * - KTM (390/1390 Gen 3 Bonded Glass Sniper TFT, 250 Duke 2024+ Negatif LCD, Adventure Split)
 * - Husqvarna & GasGas (Svartpilen/Vitpilen 4" Round Puck, Norden 901 Adventure)
 * - Aprilia (RSV4 / Tuono / RS 660 MIA Wing TFT)
 * - MV Agusta (Brutale / Superveloce Circular Ring & Turismo Veloce)
 * - Triumph (Rocket 3 Twin-Pod / Bonneville Heritage)
 */

// =========================================================================
// 1. BMW MOTORRAD — M1000RR / S1000RR "CORE SCREEN RACE BAR" (1:1 OEM PARİTE)
// =========================================================================
internal fun DrawScope.drawBmwMTrackRibbonTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val mBlue = Color(0xFF0066B1)
    val mCyan = Color(0xFF00A0E1)
    val mRed = Color(0xFFE4002B)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f
    val workH = ctx.h - railH

    // Üst başlık barı: M tricolor, büyük hız, TRIP 1 / RACE ve çerçeveli vites kutusu
    val stripeX = ctx.w * 0.03f
    val stripeY = workH * 0.045f
    val stripeW = u * 7.2f
    val stripeH = u * 0.9f
    drawRect(mCyan, Offset(stripeX, stripeY), Size(stripeW * 0.33f, stripeH))
    drawRect(mBlue, Offset(stripeX + stripeW * 0.33f, stripeY), Size(stripeW * 0.33f, stripeH))
    drawRect(mRed, Offset(stripeX + stripeW * 0.66f, stripeY), Size(stripeW * 0.34f, stripeH))

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.50f, u * 2.2f, ctx.w * 0.30f, u, count = 9)

    drawSpeed(
        speedValue = ctx.speedValue,
        unit = ctx.speedUnit,
        x = ctx.w * 0.27f,
        y = workH * 0.175f,
        digitSize = u * 13.5f,
        fg = p.fg,
        muted = p.muted,
        family = ctx.type.digits,
        italic = true
    )

    gText("TRIP 1", ctx.w * 0.56f, workH * 0.105f, u * 1.9f, p.fg, Paint.Align.LEFT, ctx.type.label, true)
    gText(ctx.formatTrip(), ctx.w * 0.77f, workH * 0.105f, u * 2.15f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)
    gText(ctx.subMode.uppercase(), ctx.w * 0.67f, workH * 0.185f, u * 2.6f, mCyan, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.10f)

    // Sağ üst çerçeveli vites kutusu (N yeşil, 1-6 beyaz/kırmızı)
    val gBoxSize = u * 11.5f
    val gBoxX = ctx.w * 0.84f
    val gBoxY = workH * 0.045f
    val gearCol = when {
        ctx.isNeutral -> RL_GREEN
        t.shiftLightState != ShiftLightState.NORMAL -> mRed
        else -> p.fg
    }
    drawRoundRect(p.panel, Offset(gBoxX, gBoxY), Size(gBoxSize, gBoxSize), CornerRadius(u * 0.9f))
    drawRoundRect(gearCol.copy(alpha = 0.45f), Offset(gBoxX, gBoxY), Size(gBoxSize, gBoxSize), CornerRadius(u * 0.9f), style = Stroke(u * 0.35f))
    gTextCenter(ctx.gearText, gBoxX + gBoxSize * 0.5f, gBoxY + gBoxSize * 0.53f, u * 8.6f, gearCol, ctx.type.digits, true)

    drawLine(p.fg.copy(alpha = 0.18f), Offset(ctx.w * 0.03f, workH * 0.24f), Offset(ctx.w * 0.97f, workH * 0.24f), strokeWidth = u * 0.25f)

    // Sol DTC 10/20/30/40% merdiven grafiği
    val dtcX = ctx.w * 0.055f
    gText("DTC", dtcX, workH * 0.34f, u * 3.2f, p.fg, Paint.Align.LEFT, ctx.type.label, true)
    val dtcSteps = listOf("10", "20", "30", "40", "%")
    val barX = ctx.w * 0.145f
    val barW = ctx.w * 0.095f
    val activeDtc = if (t.isTcLampFlashing()) 7 else 2
    for (i in 0 until 8) {
        val by = workH * (0.285f + i * 0.030f)
        val segFraction = (i + 1) / 8f
        val fillCol = if (i >= 8 - activeDtc && t.isTcLampFlashing()) RL_AMBER else p.track
        drawRect(fillCol, Offset(barX + barW * (1f - segFraction) * 0.5f, by), Size(barW * segFraction, workH * 0.020f))
    }
    dtcSteps.forEachIndexed { idx, lbl ->
        gText(lbl, barX + barW + u * 1.1f, workH * (0.31f + idx * 0.048f), u * 1.45f, p.muted, Paint.Align.LEFT, ctx.type.digits, true)
    }

    // İkonik BMW RACE rampa + 8..16 devir şeridi
    val rampLeft = ctx.w * 0.22f
    val rampKneeX = ctx.w * 0.31f
    val scaleRight = ctx.w * 0.93f
    val baseLineY = workH * 0.625f
    val topLineY = workH * 0.375f
    val redStartX = rampKneeX + (scaleRight - rampKneeX) * (6f / 8.2f)

    // Aktif devir alanı dolgusu (rampa altında)
    val totalRpmSpan = scaleRight - rampLeft
    val fillX = (rampLeft + totalRpmSpan * ctx.rpmRatio.coerceIn(0f, 1f)).coerceIn(rampLeft, scaleRight)
    val fillPath = Path().apply {
        moveTo(rampKneeX * 0.85f + rampLeft * 0.15f, baseLineY)
        if (fillX <= rampKneeX) {
            val k = ((fillX - rampLeft) / (rampKneeX - rampLeft)).coerceIn(0f, 1f)
            val yAt = baseLineY - (baseLineY - topLineY) * k
            lineTo(fillX, yAt)
            lineTo(fillX, baseLineY)
        } else {
            lineTo(rampKneeX, topLineY)
            lineTo(fillX, topLineY)
            lineTo(fillX - u * 4.5f, baseLineY)
        }
        close()
    }
    drawPath(fillPath, p.fg.copy(alpha = 0.20f))

    // Alt taban çizgisi & rampa konturu
    val tracePath = Path().apply {
        moveTo(ctx.w * 0.04f, baseLineY)
        lineTo(rampLeft, baseLineY)
        lineTo(rampKneeX, topLineY)
        lineTo(redStartX, topLineY)
    }
    drawPath(tracePath, p.fg, style = Stroke(width = u * 0.95f, cap = StrokeCap.Square))
    drawLine(mRed, Offset(redStartX, topLineY), Offset(scaleRight, topLineY), strokeWidth = u * 1.1f)

    // Redline kama dolgusu (14..16)
    val redWedge = Path().apply {
        moveTo(redStartX, topLineY + u * 0.7f)
        lineTo(scaleRight, topLineY + u * 0.7f)
        lineTo(scaleRight * 0.985f, topLineY + u * 3.2f)
        lineTo(redStartX - u * 2.2f, baseLineY)
        lineTo(redStartX - u * 2.8f, baseLineY)
        close()
    }
    drawPath(redWedge, mRed.copy(alpha = 0.65f))

    // 8..16 büyük rakamlar + ince ölçek çentikleri
    for (k in 8..16) {
        val x = rampKneeX + (scaleRight - rampKneeX) * ((k - 8) / 8.2f)
        val col = if (k >= 14) mRed else p.fg
        drawLine(col, Offset(x, topLineY), Offset(x, topLineY + u * 1.6f), strokeWidth = u * 0.45f)
        gText(k.toString(), x, topLineY - u * 1.5f, u * 2.35f, col, Paint.Align.CENTER, ctx.type.digits, true, italic = true)
        if (k < 16) {
            for (sub in 1..4) {
                val sx = x + (scaleRight - rampKneeX) * (sub * 0.2f / 8.2f)
                drawLine(col.copy(alpha = 0.75f), Offset(sx, topLineY + u * 0.3f), Offset(sx, topLineY + u * 1.0f), strokeWidth = u * 0.25f)
            }
        }
    }
    gText("RPM x 1000", ctx.w * 0.145f, workH * 0.68f, u * 1.55f, p.muted, Paint.Align.LEFT, ctx.type.label, true)

    // Sağ yatış açısı podu (00° MAX)
    val leanCx = ctx.w * 0.855f
    val leanCy = workH * 0.585f
    val leanR = u * 9.5f
    drawLeanArc(leanCx, leanCy, leanR, t.leanAngleDeg, mCyan, p.track, u)
    gText("${abs(t.leanAngleDeg).roundToInt().toString().padStart(2, '0')}°", leanCx, leanCy + u * 2.2f, u * 3.6f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)
    gText("MAX", leanCx, leanCy + u * 5.6f, u * 1.45f, mCyan, Paint.Align.CENTER, ctx.type.label, true)
    gText("${ctx.peakLeanLeftDeg.roundToInt().toString().padStart(2, '0')}°", leanCx - leanR * 1.05f, leanCy + u * 5.4f, u * 2.1f, mCyan, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${ctx.peakLeanRightDeg.roundToInt().toString().padStart(2, '0')}°", leanCx + leanR * 1.05f, leanCy + u * 5.4f, u * 2.1f, mCyan, Paint.Align.CENTER, ctx.type.digits, true)

    // Alt LAP / BEST zamanlama şeridi
    val lapY = workH * 0.72f
    val lapH = u * 5.8f
    drawRoundRect(p.panel, Offset(ctx.w * 0.16f, lapY), Size(ctx.w * 0.24f, lapH), CornerRadius(u * 0.7f))
    drawRoundRect(mCyan.copy(alpha = 0.7f), Offset(ctx.w * 0.16f, lapY), Size(ctx.w * 0.24f, lapH), CornerRadius(u * 0.7f), style = Stroke(u * 0.28f))
    gText("Δ± --:--", ctx.w * 0.28f, lapY + lapH * 0.68f, u * 2.15f, mCyan, Paint.Align.CENTER, ctx.type.digits, true)

    drawRoundRect(p.fg.copy(alpha = 0.90f), Offset(ctx.w * 0.415f, lapY), Size(ctx.w * 0.22f, lapH), CornerRadius(u * 0.7f))
    gText(ctx.formatRideTime(), ctx.w * 0.525f, lapY + lapH * 0.68f, u * 2.2f, Color(0xFF07090C), Paint.Align.CENTER, ctx.type.digits, true)

    drawRoundRect(p.panel, Offset(ctx.w * 0.65f, lapY), Size(ctx.w * 0.18f, lapH), CornerRadius(u * 0.7f))
    gText(ctx.formatBest0to100(), ctx.w * 0.74f, lapY + lapH * 0.68f, u * 2.0f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)

    gText("LAP", ctx.w * 0.16f, lapY + lapH + u * 2.3f, u * 1.4f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
    gText("BEST", ctx.w * 0.74f, lapY + lapH + u * 2.3f, u * 1.4f, p.muted, Paint.Align.CENTER, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.96f, workH * 0.87f, u * 3.1f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 2. DUCATI — Multistrada V4 / DesertX Touring Radar & Map TFT
// =========================================================================
internal fun DrawScope.drawDucatiMultistradaTouringTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val ducRed = Color(0xFFFF1E27)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.6f, ctx.w * 0.28f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.075f, u * 4.2f, u, ducRed)
    gText("${ctx.spec.modelName.uppercase()}  •  RADAR TOURING", ctx.w * 0.11f, ctx.h * 0.082f, u * 1.65f, ducRed, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.965f, ctx.h * 0.082f, u * 2.1f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    if (ctx.wide) {
        val cx = ctx.w * 0.27f
        val cy = ctx.h * 0.49f
        val r = min(ctx.w * 0.21f, ctx.h * 0.36f)
        drawSegmentedArc(cx, cy, r, 138f, 264f, 44, ctx.rpmRatio, u * 3.6f, ducRed, p.track, ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 1.0f)
        drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + u * 2.5f, u * 15.0f, p.fg, p.muted, ctx.type.digits)
        drawGearBadge(ctx, cx, cy + r * 0.58f, u * 10.5f, ducRed, p.fg, ctx.type.digits)

        val mx = ctx.w * 0.52f
        val mw = ctx.w * 0.45f
        val my = ctx.h * 0.16f
        val mh = ctx.h * 0.67f
        drawPanel(mx, my, mw, mh, p, accentEdge = true)
        drawCompassStrip(ctx, my + u * 1.8f, u * 4.2f)
        gText("BSD / ACC RADAR  •  SKYHOOK EVO", mx + u * 2.2f, my + u * 9.0f, u * 1.55f, ducRed, Paint.Align.LEFT, ctx.type.label, true)
        gText("RANGE     ${ctx.formatRange()}", mx + u * 2.2f, my + u * 14.5f, u * 2.3f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("CONSUMP   ${ctx.formatInstantFuel()}  (AVG ${ctx.formatAvgFuel()})", mx + u * 2.2f, my + u * 19.5f, u * 1.75f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
        gText("TRIP A    ${ctx.formatTrip()}   |   TRIP B  ${ctx.formatTripB()}", mx + u * 2.2f, my + u * 24.5f, u * 1.85f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("DTC ${if (t.isTcLampFlashing()) "ACT" else "3"}  •  DWC 2  •  ABS ${if (t.isAbsLampOn()) "ACT" else "3"}  •  ${t.gpsSatelliteCount} SAT", mx + u * 2.2f, my + mh - u * 3.0f, u * 1.55f, RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    } else {
        drawCircularRingTft(ctx)
        return
    }

    drawSubModeChip(ctx, ctx.w * 0.055f, ctx.h - railH - u * 3.2f)
    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 3. KTM — 390/990/1390 Gen 3 "SNIPER" Tam Ekran Bonded Glass TFT (ÇERÇEVESİZ)
// =========================================================================
internal fun DrawScope.drawKtmSniperGen3Tft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val ktmOrange = Color(0xFFFF6600)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f
    val skin = ctx.spec.skinId

    // "READY TO RACE" boomerang çerçevesi Super Duke ailesine aittir;
    // 390 Duke Gen 3 kendi bonded-glass TFT düzenini (ref-01.jpg 1:1) kullanır.
    if (skin.contains("390_duke_gen3")) {
        drawKtm390DukeGen3Real(ctx, ktmOrange)
        return
    }
    val superDuke = skin.contains("1290_super_duke") || skin.contains("1390_super_duke")
    if (!superDuke) {
        drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.36f, u)
        drawLcdHeader(ctx, ktmOrange, "READY TO RACE // ${ctx.spec.modelName.substringBefore(" (").uppercase()}")
        val form = when {
            skin.contains("390_duke_gen2") -> LcdForm.ARC_LEFT
            skin.contains("rc_390") -> LcdForm.VERTICAL_LEFT
            skin.contains("890_duke_r") -> LcdForm.DUAL_VERTICAL
            skin.contains("690_duke") -> LcdForm.STAIRCASE
            skin.contains("125_duke") -> LcdForm.BAR_BOTTOM
            else -> ctx.formOf(LcdForm.ARC_LEFT, LcdForm.BAR_TOP, LcdForm.VERTICAL_LEFT)
        }
        drawLcdForm(ctx, form, ktmOrange)
        drawStatusRail(ctx, RailStyle.TFT)
        return
    }

    // Tam ekran KTM Gen 3 düzeni (ekstra dış kutu/çerçeve yok!)
    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.36f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.08f, u * 4.4f, u, ktmOrange)
    gText("READY TO RACE // ${ctx.spec.modelName.uppercase()}", ctx.w * 0.11f, ctx.h * 0.088f, u * 1.75f, ktmOrange, Paint.Align.LEFT, ctx.type.label, true, spacing = 0.08f)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.965f, ctx.h * 0.088f, u * 2.3f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    val curvePts = rememberBoomerangCurve(
        Offset(ctx.w * 0.045f, ctx.h * 0.72f),
        Offset(ctx.w * 0.125f, ctx.h * 0.19f),
        Offset(ctx.w * 0.955f, ctx.h * 0.19f)
    )
    val barCol = when (t.shiftLightState) {
        ShiftLightState.NORMAL -> ktmOrange
        ShiftLightState.STAGE_1_APPROACHING -> Color(0xFFFFAB00)
        else -> if (t.shiftFlashPhaseOn) RL_RED else Color.White
    }
    drawPolylineBar(
        points = curvePts,
        segments = 48,
        filled = ctx.rpmRatio,
        width = u * 5.0f,
        color = barCol,
        track = p.track,
        redlineRatio = ctx.redlineRatio,
        peakRatio = ctx.peakRatio,
        u = u
    )

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(6, 14)
    for (k in 0..maxK step (if (maxK > 11) 2 else 1)) {
        val f = (k * 1000.0 / ctx.maxRpm).toFloat().coerceIn(0f, 1f)
        val (pt, nrm) = pointAndNormalAt(curvePts, f)
        gText(
            text = k.toString(),
            x = pt.x - nrm.x * u * 4.6f,
            y = pt.y - nrm.y * u * 4.6f + u * 0.8f,
            size = u * 2.15f,
            color = if (f >= ctx.redlineRatio) RL_RED else p.fg,
            align = Paint.Align.CENTER,
            family = ctx.type.digits,
            bold = true
        )
    }

    if (ctx.wide) {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.42f, ctx.h * 0.58f, u * 23.0f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.68f, ctx.h * 0.48f, u * 14.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)

        val sx = ctx.w * 0.78f
        val sw = ctx.w * 0.19f
        val pills = listOf(
            "MODE" to ctx.subMode.uppercase(),
            "MTC" to (if (t.isTcLampFlashing()) "ACTIVE" else "ON"),
            "ABS" to (if (ctx.subMode.contains("Supermoto", true) || ctx.subMode.contains("Track", true)) "SUPERMOTO" else if (t.isAbsLampOn()) "CHECK/ACT" else "CORNERING"),
            "LAUNCH" to (if (ctx.subMode.contains("Track", true)) "READY" else "STBY"),
            "RANGE" to ctx.formatRange()
        )
        pills.forEachIndexed { idx, (kName, vVal) ->
            val py = ctx.h * (0.29f + idx * 0.10f)
            val activeAlert = vVal == "ACTIVE" || vVal == "CHECK/ACT"
            drawRoundRect(
                color = if (activeAlert) RL_AMBER.copy(alpha = 0.22f) else p.panel,
                topLeft = Offset(sx, py),
                size = Size(sw, u * 6.0f),
                cornerRadius = CornerRadius(u * 0.9f, u * 0.9f)
            )
            drawRoundRect(
                color = if (idx == 0 || activeAlert) ktmOrange.copy(alpha = 0.8f) else p.fg.copy(alpha = 0.14f),
                topLeft = Offset(sx, py),
                size = Size(sw, u * 6.0f),
                cornerRadius = CornerRadius(u * 0.9f, u * 0.9f),
                style = Stroke(width = u * 0.28f)
            )
            gText(kName, sx + u * 1.4f, py + u * 2.2f, u * 1.25f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
            gText(vVal, sx + u * 1.4f, py + u * 4.9f, u * 1.75f, if (idx == 0 || activeAlert) ktmOrange else p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        }

        gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°   •   0-100 ${ctx.formatBest0to100()}   •   ${ctx.formatInstantFuel()}", ctx.w * 0.16f, ctx.h * 0.77f, u * 1.8f, p.fg.copy(alpha = 0.9f), Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.50f, ctx.h * 0.50f, u * 21.5f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.50f, ctx.h * 0.67f, u * 12.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)
        gText("${ctx.subMode.uppercase()}  •  MTC  •  RANGE ${ctx.formatRange()}", ctx.w * 0.50f, ctx.h * 0.80f, u * 1.8f, ktmOrange, Paint.Align.CENTER, ctx.type.label, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

/** KTM 390 Duke Gen 3 (2024–2026) Bonded Glass TFT — ref-01.jpg ile 1:1 parite. */
private fun DrawScope.drawKtm390DukeGen3Real(ctx: GaugeContext, ktmOrange: Color) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f
    val workH = ctx.h - railH

    // Sol üst: büyük vites (N yeşil / 1–6 beyaz) + saat & hararet
    val gearCol = when {
        ctx.isNeutral -> RL_GREEN
        t.shiftLightState != ShiftLightState.NORMAL -> ktmOrange
        else -> p.fg
    }
    gTextCenter(ctx.gearText, ctx.w * 0.115f, workH * 0.19f, u * 16.5f, gearCol, ctx.type.digits, true)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.21f, workH * 0.145f, u * 2.35f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
    gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), ctx.w * 0.21f, workH * 0.215f, u * 2.15f, p.fg.copy(alpha = 0.85f), Paint.Align.LEFT, ctx.type.digits, true)

    // Sol çapraz yakıt çubuğu (N altında eğik çubuk + pompa ikonu)
    val fStart = Offset(ctx.w * 0.075f, workH * 0.56f)
    val fEnd = Offset(ctx.w * 0.185f, workH * 0.34f)
    drawLine(p.track, fStart, fEnd, strokeWidth = u * 1.6f, cap = StrokeCap.Butt)
    val fuelFill = t.fuelLevelRatio.coerceIn(0f, 1f)
    if (fuelFill > 0.02f) {
        val fCur = Offset(fStart.x + (fEnd.x - fStart.x) * fuelFill, fStart.y + (fEnd.y - fStart.y) * fuelFill)
        val fuelCol = if (fuelFill <= 0.15f) RL_RED else p.fg
        drawLine(fuelCol, fStart, fCur, strokeWidth = u * 1.6f, cap = StrokeCap.Butt)
    }
    drawRoundRect(p.muted, Offset(ctx.w * 0.048f, workH * 0.44f), Size(u * 1.9f, u * 2.4f), CornerRadius(u * 0.3f), style = Stroke(u * 0.28f))

    // İkonik yumuşak eğimli KTM 390 boomerang eğrisi (1..10k)
    val curvePts = rememberBoomerangCurve(
        Offset(ctx.w * 0.145f, workH * 0.625f),
        Offset(ctx.w * 0.295f, workH * 0.245f),
        Offset(ctx.w * 0.885f, workH * 0.245f)
    )
    // Eğri altındaki hafif mat alan
    val areaPath = Path().apply {
        moveTo(curvePts.first().x, workH * 0.65f)
        curvePts.forEach { lineTo(it.x, it.y + u * 2.5f) }
        lineTo(curvePts.last().x, workH * 0.65f)
        close()
    }
    drawPath(areaPath, Brush.verticalGradient(listOf(p.fg.copy(alpha = 0.08f), Color.Transparent), workH * 0.24f, workH * 0.66f))

    val barCol = when (t.shiftLightState) {
        ShiftLightState.NORMAL -> ktmOrange
        ShiftLightState.STAGE_1_APPROACHING -> Color(0xFFFFAB00)
        else -> if (t.shiftFlashPhaseOn) RL_RED else Color.White
    }
    drawPolylineBar(
        points = curvePts,
        segments = 40,
        filled = ctx.rpmRatio,
        width = u * 2.4f,
        color = barCol,
        track = p.track,
        redlineRatio = ctx.redlineRatio,
        peakRatio = ctx.peakRatio,
        u = u
    )
    // 9..10k üstündeki ince turuncu redline şeridi (ref-01.jpg sağ üst, rakamların üstünde)
    val redStartPt = pointAndNormalAt(curvePts, ctx.redlineRatio.coerceIn(0.75f, 0.92f)).first
    drawLine(ktmOrange, Offset(redStartPt.x, workH * 0.165f), Offset(curvePts.last().x, workH * 0.165f), strokeWidth = u * 0.7f)

    for (k in 1..10) {
        val f = (k / 10f).coerceIn(0f, 1f)
        val (pt, nrm) = pointAndNormalAt(curvePts, f)
        gText(
            text = k.toString(),
            x = pt.x + nrm.x * u * 3.4f,
            y = pt.y + nrm.y * u * 3.4f + u * 0.7f,
            size = u * 2.15f,
            color = if (k == 10) ktmOrange else p.muted,
            align = Paint.Align.CENTER,
            family = ctx.type.digits,
            bold = true
        )
    }

    // Sağ orta: büyük geometrik hız rakamı + km/h
    drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.76f, workH * 0.56f, u * 23.0f, p.fg, p.muted, ctx.type.digits)

    // Alt 4 sütunlu motorsport durum barı + KTM turuncu ince yatay çizgi
    val rowTop = workH * 0.665f
    val rowH = workH * 0.295f
    drawLine(p.fg.copy(alpha = 0.18f), Offset(ctx.w * 0.04f, rowTop), Offset(ctx.w * 0.96f, rowTop), strokeWidth = u * 0.25f)
    val orangeY = rowTop + rowH * 0.44f
    drawLine(ktmOrange.copy(alpha = 0.85f), Offset(ctx.w * 0.04f, orangeY), Offset(ctx.w * 0.96f, orangeY), strokeWidth = u * 0.38f)

    val cols = listOf(ctx.w * 0.04f, ctx.w * 0.22f, ctx.w * 0.40f, ctx.w * 0.77f, ctx.w * 0.96f)
    for (cIdx in 1..3) {
        drawLine(p.fg.copy(alpha = 0.18f), Offset(cols[cIdx], rowTop), Offset(cols[cIdx], rowTop + rowH), strokeWidth = u * 0.22f)
    }
    val topMidY = rowTop + rowH * 0.28f
    val botMidY = rowTop + rowH * 0.76f
    gText("ABS", (cols[0] + cols[1]) * 0.5f, topMidY, u * 1.75f, p.muted, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (ctx.subMode.contains("Track", true)) "SUPERMOTO" else "ROAD", (cols[0] + cols[1]) * 0.5f, botMidY, u * 2.15f, p.fg, Paint.Align.CENTER, ctx.type.label, true)

    gText("MTC", (cols[1] + cols[2]) * 0.5f, topMidY, u * 1.75f, p.muted, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (t.isTcLampFlashing()) "ACTIVE" else "ON", (cols[1] + cols[2]) * 0.5f, botMidY, u * 2.25f, if (t.isTcLampFlashing()) ktmOrange else p.fg, Paint.Align.CENTER, ctx.type.label, true)

    gText("CHRONO", (cols[2] + cols[3]) * 0.5f, topMidY, u * 1.65f, p.muted, Paint.Align.CENTER, ctx.type.label, true)
    gText(ctx.formatRideTime(), (cols[2] + cols[3]) * 0.5f, botMidY, u * 2.75f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)

    gText("LAP", (cols[3] + cols[4]) * 0.5f, topMidY, u * 1.75f, p.muted, Paint.Align.CENTER, ctx.type.label, true)
    gText("1", (cols[3] + cols[4]) * 0.5f, botMidY, u * 2.75f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)

    drawStatusRail(ctx, RailStyle.TFT)
}

internal fun DrawScope.drawKtm250Duke2024Lcd(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val ktmOrange = Color(0xFFFF6600)
    val skin = ctx.spec.skinId

    // 250 Duke 2024 nokta matris, RC 200 dikey bar, 250 Adventure split çerçeve kullanır.
    val form = when {
        skin.contains("rc_200") -> LcdForm.VERTICAL_LEFT
        skin.contains("250_adventure") -> LcdForm.SPLIT_COLUMNS
        skin.contains("250_duke") -> LcdForm.DOT_MATRIX
        else -> ctx.formOf(LcdForm.DOT_MATRIX, LcdForm.VERTICAL_LEFT, LcdForm.SPLIT_COLUMNS)
    }

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.28f, u)
    drawLcdHeader(ctx, ktmOrange, "KTM // ${ctx.spec.modelName.substringBefore(" (").uppercase()}  •  ${ctx.subMode.uppercase()}")
    drawLcdForm(ctx, form, ktmOrange)
    drawStatusRail(ctx, RailStyle.LCD)
}

internal fun DrawScope.drawKtmAdventureSplitTft(ctx: GaugeContext) {
    drawPanoramicSplit(ctx)
}

// =========================================================================
// 4. HUSQVARNA & GASGAS — 4" Round Puck & Norden Adventure
// =========================================================================
internal fun DrawScope.drawHusqvarnaRoundPuckTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val hqvYellow = Color(0xFFE6FF00)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    val cx = ctx.w * (if (ctx.wide) 0.44f else 0.50f)
    val cy = ctx.h * (if (ctx.wide) 0.49f else 0.44f)
    val r = min(ctx.w * (if (ctx.wide) 0.30f else 0.42f), (ctx.h - railH) * 0.44f)

    drawCircle(Color(0xFF0E1117), r * 1.05f, Offset(cx, cy))
    drawCircle(hqvYellow.copy(alpha = 0.75f), r * 1.05f, Offset(cx, cy), style = Stroke(width = u * 0.65f))
    drawSegmentedArc(cx, cy, r * 0.90f, 135f, 270f, 42, ctx.rpmRatio, u * 3.6f, hqvYellow, p.track, ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 1.1f)

    drawBrandMark(ctx.spec, p, cx, cy - r * 0.52f, u * 4.0f, u, hqvYellow)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + u * 2.0f, u * 16.5f, Color.White, Color(0xFF9AA4B2), ctx.type.digits)
    drawGearBadge(ctx, cx, cy + r * 0.56f, u * 11.5f, hqvYellow, Color.White, ctx.type.digits)

    if (ctx.wide) {
        val rx = ctx.w * 0.76f
        val rw = ctx.w * 0.21f
        drawPanel(rx, ctx.h * 0.22f, rw, ctx.h * 0.54f, p, accentEdge = true)
        gText(ctx.spec.brand.uppercase(), rx + u * 1.8f, ctx.h * 0.28f, u * 1.45f, hqvYellow, Paint.Align.LEFT, ctx.type.label, true)
        gText("MODE  ${ctx.subMode.uppercase()}", rx + u * 1.8f, ctx.h * 0.36f, u * 1.8f, p.fg, Paint.Align.LEFT, ctx.type.label, true)
        gText("EASY SHIFT  ${if (t.isQuickshifterActive()) "ACT" else "ON"}", rx + u * 1.8f, ctx.h * 0.44f, u * 1.6f, if (t.isQuickshifterActive()) RL_CYAN else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
        gText("RANGE  ${ctx.formatRange()}", rx + u * 1.8f, ctx.h * 0.54f, u * 1.85f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("LEAN   ${abs(t.leanAngleDeg).roundToInt()}°", rx + u * 1.8f, ctx.h * 0.63f, u * 1.85f, hqvYellow, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        gText("${ctx.subMode.uppercase()}  •  EASY SHIFT  •  RANGE ${ctx.formatRange()}", ctx.w * 0.50f, ctx.h * 0.78f, u * 1.75f, hqvYellow, Paint.Align.CENTER, ctx.type.label, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

internal fun DrawScope.drawHusqvarnaNordenAdventureTft(ctx: GaugeContext) {
    drawPanoramicSplit(ctx)
}

// =========================================================================
// 5. APRILIA — RSV4 / Tuono V4 / RS 660 "A-PRC MIA WING" TFT
// =========================================================================
internal fun DrawScope.drawApriliaMiaWingTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val apRed = Color(0xFFFF1E27)
    val apOrange = Color(0xFFFF6D00)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.34f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.075f, u * 4.2f, u, apRed)
    gText("APRILIA A-PRC // ${ctx.subMode.uppercase()}", ctx.w * 0.115f, ctx.h * 0.082f, u * 1.75f, apRed, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.96f, ctx.h * 0.082f, u * 2.1f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    val wingPts = List(30) { i ->
        val f = i / 29f
        val x = ctx.w * (0.04f + f * 0.92f)
        val y = if (f < 0.25f) {
            ctx.h * (0.34f - (f / 0.25f) * 0.17f)
        } else {
            ctx.h * (0.17f + ((f - 0.25f) / 0.75f) * 0.03f)
        }
        Offset(x, y)
    }
    drawPolylineBar(wingPts, 46, ctx.rpmRatio, u * 4.5f, apOrange, p.track, ctx.redlineRatio, ctx.peakRatio, u)

    if (ctx.wide) {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.36f, ctx.h * 0.56f, u * 21.0f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.60f, ctx.h * 0.49f, u * 14.0f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)

        val ax = ctx.w * 0.73f
        val aw = ctx.w * 0.24f
        drawPanel(ax, ctx.h * 0.28f, aw, ctx.h * 0.50f, p, accentEdge = true)
        gText("A-PRC TELEMETRY", ax + u * 1.8f, ctx.h * 0.335f, u * 1.45f, apRed, Paint.Align.LEFT, ctx.type.label, true)
        val rows = listOf(
            "ATC (TRACTION)" to (if (t.isTcLampFlashing()) "ACT" else "3"),
            "AWC (WHEELIE)" to (if (t.wheelieAngleDeg > 5.0) "ACT" else "2"),
            "AEB (ENG BRAKE)" to "2",
            "AEM (ENGINE MAP)" to "1",
            "LEAN ANGLE" to "${abs(t.leanAngleDeg).roundToInt()}°"
        )
        rows.forEachIndexed { idx, (lbl, v) ->
            val ry = ctx.h * (0.41f + idx * 0.072f)
            gText(lbl, ax + u * 1.8f, ry, u * 1.45f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
            gText(v, ax + aw - u * 1.8f, ry, u * 1.75f, if (v == "ACT") RL_AMBER else apOrange, Paint.Align.RIGHT, ctx.type.digits, true)
        }
    } else {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.50f, ctx.h * 0.49f, u * 20.5f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.50f, ctx.h * 0.66f, u * 12.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)
        gText("ATC • AWC • AEB  |  LEAN ${abs(t.leanAngleDeg).roundToInt()}°", ctx.w * 0.50f, ctx.h * 0.79f, u * 1.75f, apRed, Paint.Align.CENTER, ctx.type.label, true)
    }

    drawSubModeChip(ctx, ctx.w * 0.055f, ctx.h - railH - u * 3.0f)
    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 6. MV AGUSTA — Brutale / Superveloce / F3 Circular Ring TFT
// =========================================================================
internal fun DrawScope.drawMvAgustaTurismoRingTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val mvRed = Color(0xFFD50000)
    val mvGold = Color(0xFFFFD54F)

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.30f, u)
    gText("MV AGUSTA // MOTORCYCLE ART", ctx.w * 0.50f, ctx.h * 0.085f, u * 1.75f, mvGold, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.16f)

    val cx = ctx.w * 0.50f
    val cy = ctx.h * (if (ctx.wide) 0.50f else 0.44f)
    val r = min(ctx.w * (if (ctx.wide) 0.29f else 0.41f), ctx.h * 0.37f)

    drawSegmentedArc(cx, cy, r, 135f, 270f, 50, ctx.rpmRatio, u * 3.8f, mvRed, p.track, ctx.redlineRatio, mvGold, ctx.peakRatio, Color.White, 1.0f)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + u * 2.5f, u * 17.5f, p.fg, p.muted, ctx.type.digits)
    drawGearBadge(ctx, cx, cy + r * 0.58f, u * 11.5f, mvGold, p.fg, ctx.type.digits)

    if (ctx.wide) {
        drawPanel(ctx.w * 0.025f, ctx.h * 0.26f, ctx.w * 0.19f, ctx.h * 0.48f, p, accentEdge = true)
        gText("MVICS 2.1", ctx.w * 0.045f, ctx.h * 0.32f, u * 1.45f, mvGold, Paint.Align.LEFT, ctx.type.label, true)
        gText("MODE   ${ctx.subMode.uppercase()}", ctx.w * 0.045f, ctx.h * 0.40f, u * 1.7f, p.fg, Paint.Align.LEFT, ctx.type.label, true)
        gText("LEAN   ${abs(t.leanAngleDeg).roundToInt()}°", ctx.w * 0.045f, ctx.h * 0.48f, u * 1.9f, mvRed, Paint.Align.LEFT, ctx.type.digits, true)
        gText("FLC    ACTIVE", ctx.w * 0.045f, ctx.h * 0.56f, u * 1.6f, RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
        gText("EAS 3.0 ${if (t.isQuickshifterActive()) "SHIFT" else "BI-DIR"}", ctx.w * 0.045f, ctx.h * 0.64f, u * 1.6f, if (t.isQuickshifterActive()) RL_CYAN else p.muted, Paint.Align.LEFT, ctx.type.label, true)

        drawPanel(ctx.w * 0.785f, ctx.h * 0.26f, ctx.w * 0.19f, ctx.h * 0.48f, p)
        gText("PERFORMANCE", ctx.w * 0.805f, ctx.h * 0.32f, u * 1.45f, mvRed, Paint.Align.LEFT, ctx.type.label, true)
        gText("0-100  ${ctx.formatBest0to100()}", ctx.w * 0.805f, ctx.h * 0.41f, u * 1.85f, RL_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
        gText("PEAK   ${ctx.formatPeakSpeed()}", ctx.w * 0.805f, ctx.h * 0.50f, u * 1.75f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE  ${ctx.formatRange()}", ctx.w * 0.805f, ctx.h * 0.59f, u * 1.75f, mvGold, Paint.Align.LEFT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 7. TRIUMPH — Rocket 3 R / GT Twin-Pod Round Chronograph TFT
// =========================================================================
internal fun DrawScope.drawTriumphRocket3TwinPodTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val triGold = Color(0xFFD4AF37)
    val triRed = Color(0xFFE63946)

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.28f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.50f, ctx.h * 0.09f, u * 4.6f, u, triGold)
    gText("ROCKET 3 // 2500CC TRIPLE", ctx.w * 0.50f, ctx.h * 0.145f, u * 1.65f, triGold, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.14f)

    if (ctx.wide) {
        val r = min(ctx.w * 0.22f, ctx.h * 0.34f)
        val cy = ctx.h * 0.51f
        val leftCx = ctx.w * 0.28f
        val rightCx = ctx.w * 0.72f

        drawDialFace(leftCx, cy, r, p, chrome = true, cream = false, u = u)
        drawSegmentedArc(leftCx, cy, r - u * 1.8f, 135f, 270f, 36, ctx.rpmRatio, u * 3.2f, triRed, p.track, ctx.redlineRatio, RL_RED, ctx.peakRatio, triGold, 1.1f)
        drawNeedle(leftCx, cy, 135f + 270f * ctx.rpmRatio, r - u * 3.0f, u, triRed)
        gText("${ctx.mappedRpm.roundToInt()} RPM", leftCx, cy + r * 0.52f, u * 1.9f, triGold, Paint.Align.CENTER, ctx.type.digits, true)

        drawDialFace(rightCx, cy, r, p, chrome = true, cream = false, u = u)
        drawSpeed(ctx.speedValue, ctx.speedUnit, rightCx, cy + u * 2.0f, u * 15.5f, p.fg, p.muted, ctx.type.digits)
        drawGearBadge(ctx, rightCx, cy + r * 0.52f, u * 10.5f, triGold, p.fg, ctx.type.digits)

        gText("TORQUE ${t.estimatedWheelTorqueNm.roundToInt()} Nm   •   0-60 ${ctx.formatBest0to60()}   •   RANGE ${ctx.formatRange()}", ctx.w * 0.50f, ctx.h * 0.86f, u * 1.75f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)
    } else {
        drawCircularRingTft(ctx)
        return
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
