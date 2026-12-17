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
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class HayabusaCenterMode { SDMS_ALPHA, ACTIVE_DATA }
internal enum class SuzukiTftTheme { NIGHT, DAY }

internal fun hayabusaCenterModeFor(subMode: String, subModeIndex: Int): HayabusaCenterMode {
    val s = subMode.lowercase()
    return when {
        s.contains("sdms") -> HayabusaCenterMode.SDMS_ALPHA
        s.contains("active") || s.contains("data") || s.contains("lean") -> HayabusaCenterMode.ACTIVE_DATA
        subModeIndex % 2 == 1 -> HayabusaCenterMode.ACTIVE_DATA
        else -> HayabusaCenterMode.SDMS_ALPHA
    }
}

internal fun suzukiTftThemeFor(subMode: String, subModeIndex: Int): SuzukiTftTheme {
    val s = subMode.lowercase()
    return when {
        s.contains("day") || s.contains("white") || s.contains("light") -> SuzukiTftTheme.DAY
        s.contains("night") || s.contains("dark") -> SuzukiTftTheme.NIGHT
        subModeIndex % 2 == 1 -> SuzukiTftTheme.DAY
        else -> SuzukiTftTheme.NIGHT
    }
}

private val BUSA_CHROME = Color(0xFF9BA6B8)
private val BUSA_NEEDLE = Color(0xFFFF381C)
private val BUSA_INK = Color(0xFFF5F8FC)
private val BUSA_DIM = Color(0xFF8C97A8)
private val BUSA_BLUE = Color(0xFF0091EA)

/**
 * 1:1 Suzuki Hayabusa Gen 3 (ve Gen1 340 km/h) 3B Krom Halkalı 4-Analog + Merkez Kare TFT.
 * Gerçek yerleşim: Sol küçük YAKIT, Sol büyük DEViR (x1000 RPM), Merkez Kare TFT, Sağ büyük HIZ (KM/H), Sağ küçük HARARET.
 */
internal fun DrawScope.drawSuzukiHayabusaOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = hayabusaCenterModeFor(ctx.subMode, ctx.subModeIndex)

    drawTftOpticalBackdrop(Color(0xFF0A0D13), Color(0xFF040507), BUSA_BLUE, w, h)

    // Tek parça heykeltraş dark-titanyum/karbon kadran gövde köprüsü (4 saati fiziksel birleştirir)
    val mainCy = h * 0.50f
    val mainR = h * 0.278f
    val auxCy = h * 0.56f
    val auxR = h * 0.120f
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF171D27), Color(0xFF0A0D13)), mainCy - mainR, mainCy + mainR),
        topLeft = Offset(w * 0.025f, mainCy - mainR * 0.92f),
        size = Size(w * 0.950f, mainR * 1.84f),
        cornerRadius = CornerRadius(h * 0.18f, h * 0.18f),
    )
    drawRoundRect(
        color = BUSA_CHROME.copy(alpha = 0.22f),
        topLeft = Offset(w * 0.025f, mainCy - mainR * 0.92f),
        size = Size(w * 0.950f, mainR * 1.84f),
        cornerRadius = CornerRadius(h * 0.18f, h * 0.18f),
        style = Stroke(1.8f),
    )

    // Hayabusa imza ikiz yan vites flaş LED'leri
    val flashLit = ctx.rpmRatio >= ctx.redlineRatio * 0.92f
    val flashCol = if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) RL_RED else Color.White
    drawPhysicalShiftLed(w * 0.36f, h * 0.135f, h * 0.015f, flashLit, flashCol)
    drawPhysicalShiftLed(w * 0.64f, h * 0.135f, h * 0.015f, flashLit, flashCol)

    // 1) Dış Sol Küçük Yakıt Kadranı (E - F)
    drawHayabusaAuxDial(w * 0.080f, auxCy, auxR, t.fuelLevelRatio.coerceIn(0f, 1f), "E", "F", "FUEL", 0.0f, 0.22f, ctx)

    // 2) Büyük SOL Analog DEViR Kadranı (0..13 x1000 RPM)
    val tachCx = w * 0.278f
    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 14)
    drawMetallicDialBezel(tachCx, mainCy, mainR * 1.07f, mainR * 0.085f, BUSA_CHROME)
    drawRecessedDialFace(tachCx, mainCy, mainR * 0.985f, Color(0xFF161C26))
    drawTickRing(tachCx, mainCy, mainR * 0.90f, 145f, 250f, maxK, 2, BUSA_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, mainR * 0.135f) {
        it.toString()
    }
    gText("x1000 RPM", tachCx, mainCy + mainR * 0.45f, mainR * 0.105f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    drawTaperedNeedle(tachCx, mainCy, mainR * 0.77f, mainR * 0.18f, mainR * 0.024f, 145f + 250f * ctx.rpmRatio.coerceIn(0f, 1f), BUSA_NEEDLE, BUSA_NEEDLE)

    // 3) Büyük SAĞ Analog HIZ Kadranı (0..300 veya Gen1 340)
    val speedMax = if (ctx.spec.skinId.contains("340")) 340f else 300f
    val speedRatio = (ctx.speedValue / speedMax).coerceIn(0f, 1f)
    val speedCx = w * 0.722f
    drawMetallicDialBezel(speedCx, mainCy, mainR * 1.07f, mainR * 0.085f, BUSA_CHROME)
    drawRecessedDialFace(speedCx, mainCy, mainR * 0.985f, Color(0xFF161C26))
    drawTickRing(speedCx, mainCy, mainR * 0.90f, 145f, 250f, if (speedMax > 310f) 17 else 15, 2, BUSA_INK, 1.05f, ctx.u, true, ctx.type.digits, mainR * 0.125f) {
        (it * 20).toString()
    }
    gText(ctx.speedUnit.uppercase(), speedCx, mainCy + mainR * 0.45f, mainR * 0.11f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    drawTaperedNeedle(speedCx, mainCy, mainR * 0.77f, mainR * 0.18f, mainR * 0.024f, 145f + 250f * speedRatio, BUSA_NEEDLE, BUSA_NEEDLE)

    // 4) Dış Sağ Küçük Hararet Kadranı (C - H)
    val tempRatio = ((t.coolantTempCelsius - 45.0) / 75.0).toFloat().coerceIn(0f, 1f)
    drawHayabusaAuxDial(w * 0.920f, auxCy, auxR, tempRatio, "C", "H", "TEMP", 0.78f, 1.0f, ctx)

    // 5) Merkez Kare TFT Panel (SDMS-α veya Active Data + G-Force / Yatış Zirve İzi)
    drawBusaCenterTft(w * 0.415f, h * 0.155f, w * 0.170f, h * 0.690f, mode, ctx)
    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawHayabusaAuxDial(
    cx: Float, cy: Float, r: Float, ratio: Float,
    lowLabel: String, highLabel: String, caption: String,
    reserveStart: Float, reserveEnd: Float, ctx: GaugeContext,
) {
    drawMetallicDialBezel(cx, cy, r * 1.07f, r * 0.09f, BUSA_CHROME)
    drawRecessedDialFace(cx, cy, r * 0.98f, Color(0xFF151B24))
    val start = 140f
    val sweep = 260f
    drawArc(Color(0xFF28303D), start, sweep, false, Offset(cx - r * 0.78f, cy - r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(r * 0.10f))
    drawArc(RL_RED.copy(alpha = 0.85f), start + sweep * reserveStart, sweep * (reserveEnd - reserveStart), false, Offset(cx - r * 0.78f, cy - r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(r * 0.12f))
    gText(lowLabel, cx - r * 0.45f, cy + r * 0.54f, r * 0.25f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(highLabel, cx + r * 0.45f, cy + r * 0.54f, r * 0.25f, RL_RED, Paint.Align.CENTER, ctx.type.label, true)
    gText(caption, cx, cy - r * 0.34f, r * 0.22f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    drawTaperedNeedle(cx, cy, r * 0.70f, r * 0.16f, r * 0.036f, start + sweep * ratio, BUSA_NEEDLE, BUSA_NEEDLE)
}

private fun DrawScope.drawBusaCenterTft(
    x: Float, y: Float, w: Float, h: Float, mode: HayabusaCenterMode, ctx: GaugeContext,
) {
    val t = ctx.telemetry
    drawBeveledModule(x, y, w, h, cornerPx = 10f, accentTop = BUSA_BLUE, border = BUSA_CHROME.copy(alpha = 0.65f))
    gText(clusterClockText(ctx.clock24h), x + w * 0.10f, y + h * 0.082f, h * 0.046f, BUSA_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("隼 HAYABUSA", x + w * 0.90f, y + h * 0.082f, h * 0.038f, BUSA_BLUE, Paint.Align.RIGHT, ctx.type.label, true)

    val gBoxY = y + h * 0.115f
    val gBoxH = h * 0.24f
    drawRoundRect(Color(0xFF131A24), Offset(x + w * 0.14f, gBoxY), Size(w * 0.72f, gBoxH), CornerRadius(6f, 6f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else BUSA_BLUE, Offset(x + w * 0.14f, gBoxY), Size(w * 0.72f, gBoxH), CornerRadius(6f, 6f), style = Stroke(2f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), x + w * 0.50f, gBoxY + gBoxH * 0.78f, gBoxH * 0.68f, if (ctx.isNeutral) RL_GREEN else BUSA_INK, Paint.Align.CENTER, ctx.type.digits, true)

    if (mode == HayabusaCenterMode.SDMS_ALPHA) {
        gText("SDMS-α  MODE A", x + w * 0.50f, y + h * 0.44f, h * 0.044f, BUSA_BLUE, Paint.Align.CENTER, ctx.type.label, true)
        val rows = listOf(
            "PW" to "1",
            "TC" to if (t.isTcLampFlashing()) "ACT" else "3",
            "LF" to if (t.wheelieAngleDeg > 5.0) "ACT" else "2",
            "EB" to "2",
            "QS" to if (t.isQuickshifterActive()) "SHFT" else "1",
        )
        rows.forEachIndexed { idx, (k, v) ->
            val ry = y + h * (0.525f + idx * 0.072f)
            gText(k, x + w * 0.16f, ry, h * 0.044f, BUSA_DIM, Paint.Align.LEFT, ctx.type.label, true)
            gText(v, x + w * 0.84f, ry, h * 0.048f, if (v == "ACT" || v == "SHFT") RL_AMBER else BUSA_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        }
        // Alt mini yatış göstergesi
        gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° · TRIP ${ctx.formatTrip()}", x + w * 0.50f, y + h * 0.92f, h * 0.034f, BUSA_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    } else {
        // ACTIVE DATA: Yatış Yayı + Zirve İzi + Boylamsal G / Fren & Gaz Çubuğu
        val lean = abs(t.leanAngleDeg).roundToInt()
        val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
        drawMotorcycleLeanSilhouette(x + w * 0.50f, y + h * 0.51f, h * 0.11f, t.leanAngleDeg.toFloat(), BUSA_BLUE, BUSA_DIM)
        gText("LEAN ${lean}° (PK ${peak}°)", x + w * 0.50f, y + h * 0.665f, h * 0.038f, BUSA_INK, Paint.Align.CENTER, ctx.type.digits, true)

        // G-Force yatay bar (-1.2 .. +1.2G)
        val gNorm = ((t.longitudinalG.toFloat().coerceIn(-1.2f, 1.2f) + 1.2f) / 2.4f)
        gText("G-FORCE", x + w * 0.12f, y + h * 0.745f, h * 0.032f, BUSA_DIM, Paint.Align.LEFT, ctx.type.label, true)
        drawRect(Color(0xFF1F2735), Offset(x + w * 0.12f, y + h * 0.765f), Size(w * 0.76f, h * 0.028f))
        drawCircle(BUSA_BLUE, h * 0.018f, Offset(x + w * (0.12f + 0.76f * gNorm), y + h * 0.779f))

        // THR / BRK alt barları
        gText("THR", x + w * 0.12f, y + h * 0.855f, h * 0.030f, RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
        drawRect(Color(0xFF1F2735), Offset(x + w * 0.34f, y + h * 0.835f), Size(w * 0.54f, h * 0.022f))
        drawRect(RL_GREEN, Offset(x + w * 0.34f, y + h * 0.835f), Size(w * 0.54f * ctx.rpmRatio.coerceIn(0f, 1f), h * 0.022f))
        gText("BRK", x + w * 0.12f, y + h * 0.915f, h * 0.030f, BUSA_NEEDLE, Paint.Align.LEFT, ctx.type.label, true)
        val brkRatio = ((-t.longitudinalG).coerceAtLeast(0.0) / 1.2).toFloat().coerceIn(0f, 1f)
        drawRect(Color(0xFF1F2735), Offset(x + w * 0.34f, y + h * 0.895f), Size(w * 0.54f, h * 0.022f))
        drawRect(BUSA_NEEDLE, Offset(x + w * 0.34f, y + h * 0.895f), Size(w * 0.54f * brkRatio, h * 0.022f))
    }
}

/**
 * 1:1 Suzuki GSX-8S / GSX-S1000GT Day/Night TFT + Kavisli Kurdele + S.I.R.S. Renderlayıcı.
 */
internal fun DrawScope.drawSuzukiGsxTftOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val theme = suzukiTftThemeFor(ctx.subMode, ctx.subModeIndex)
    val isDay = theme == SuzukiTftTheme.DAY

    val bgTop = if (isDay) Color(0xFFF3F6FA) else Color(0xFF0B1018)
    val bgBot = if (isDay) Color(0xFFE2E8F0) else Color(0xFF04060A)
    val panelTop = if (isDay) Color(0xFFE2E8F0) else Color(0xFF141C27)
    val panelBot = if (isDay) Color(0xFFD0D9E6) else Color(0xFF0B1017)
    val ink = if (isDay) Color(0xFF0D1219) else Color(0xFFF5F8FC)
    val dim = if (isDay) Color(0xFF475569) else Color(0xFF8C97A8)
    val blue = if (isDay) Color(0xFF005EB8) else Color(0xFF0091EA)
    val slot = if (isDay) Color(0xFFC2CBD8) else Color(0xFF1E2632)

    drawRect(Brush.verticalGradient(listOf(bgTop, bgBot), 0f, h), Offset.Zero, Size(w, h))

    gText("SDMS · ${if (isDay) "DAY" else "NIGHT"}  (${ctx.subMode.uppercase()})", w * 0.045f, h * 0.072f, h * 0.030f, blue, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.072f, h * 0.032f, ink, Paint.Align.RIGHT, ctx.type.digits, true)

    val segs = 40
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val stepX = spanX / segs
    val slant = w * 0.008f
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val arch = sin(ratio * PI * 0.72).toFloat() * h * 0.060f
        val barTop = h * 0.215f - arch
        val barH = h * (0.045f + ratio * 0.035f)
        val x0 = startX + i * stepX
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> RL_RED.copy(alpha = 0.25f)
            !lit -> slot
            inRed -> RL_RED
            ratio >= 0.78f -> RL_AMBER
            else -> blue
        }
        val path = Path().apply {
            moveTo(x0 + slant, barTop); lineTo(x0 + stepX * 0.78f + slant, barTop)
            lineTo(x0 + stepX * 0.78f, barTop + barH); lineTo(x0, barTop + barH); close()
        }
        drawPath(path, col)
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.42f, h * 0.56f, h * 0.23f, ink, dim, ctx.type.digits, Paint.Align.RIGHT, italic = true)

    val gx = w * 0.49f
    val gy = h * 0.37f
    val gw = w * 0.135f
    val gh = h * 0.29f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 6f, accentTop = if (ctx.isNeutral) RL_GREEN else blue, border = if (ctx.isNeutral) RL_GREEN else blue, fillTop = panelTop, fillBot = panelBot)
    gText("GEAR", gx + gw * 0.5f, gy + gh * 0.16f, h * 0.024f, dim, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.80f, h * 0.18f, if (ctx.isNeutral) RL_GREEN else ink, Paint.Align.CENTER, ctx.type.digits, true)

    val rx = w * 0.675f
    val rw = w * 0.28f
    drawBeveledModule(rx, h * 0.33f, rw, h * 0.44f, cornerPx = 6f, accentTop = blue, border = blue.copy(alpha = 0.55f), fillTop = panelTop, fillBot = panelBot)
    gText("S.I.R.S.", rx + rw * 0.08f, h * 0.39f, h * 0.028f, blue, Paint.Align.LEFT, ctx.type.label, true)
    val sirsRows = listOf("SDMS" to "A", "STCS" to if (t.isTcLampFlashing()) "ACT" else "2", "BI-QS" to if (t.isQuickshifterActive()) "SHFT" else "ON", "RANGE" to ctx.formatRange())
    sirsRows.forEachIndexed { idx, (k, v) ->
        val ry = h * (0.47f + idx * 0.075f)
        gText(k, rx + rw * 0.08f, ry, h * 0.028f, dim, Paint.Align.LEFT, ctx.type.label, true)
        gText(v, rx + rw * 0.92f, ry, h * 0.032f, if (v == "ACT" || v == "SHFT") RL_AMBER else ink, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · TRIP ${ctx.formatTrip()} · FUEL ${ctx.formatAvgFuel()}", w * 0.045f, h * 0.83f, h * 0.030f, dim, Paint.Align.LEFT, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}
