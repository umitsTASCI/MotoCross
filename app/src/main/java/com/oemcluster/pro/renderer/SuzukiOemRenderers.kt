package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

private val BUSA_BG = Color(0xFF07090C)
private val BUSA_CHROME = Color(0xFF8A94A3)
private val BUSA_CHROME_DARK = Color(0xFF282E38)
private val BUSA_NEEDLE = Color(0xFFFF3D1F)
private val BUSA_TFT_BG = Color(0xFF0D1219)
private val BUSA_INK = Color(0xFFF5F8FC)
private val BUSA_DIM = Color(0xFF8C97A8)
private val BUSA_BLUE = Color(0xFF0091EA)

/**
 * 1:1 Suzuki Hayabusa Gen 3 (ve Gen1 340 km/h) 4-Analog + Merkez Kare TFT Kokpit Renderlayıcı.
 */
internal fun DrawScope.drawSuzukiHayabusaOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = hayabusaCenterModeFor(ctx.subMode, ctx.subModeIndex)

    drawRect(BUSA_BG, Offset.Zero, Size(w, h))

    // Üst çift şerit shift-light (Hayabusa yan flaş)
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(RL_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.06f))
    }

    // 1) Dış Sol Küçük Yakıt Kadranı (E - F)
    val fuelCx = w * 0.076f
    val auxCy = h * 0.56f
    val auxR = h * 0.122f
    drawHayabusaAuxDial(
        cx = fuelCx,
        cy = auxCy,
        r = auxR,
        ratio = t.fuelLevelRatio.coerceIn(0f, 1f),
        lowLabel = "E",
        highLabel = "F",
        caption = "FUEL",
        reserveZoneStart = 0.0f,
        reserveZoneEnd = 0.22f,
        ctx = ctx,
    )

    // 2) Büyük Sol Analog Hız Kadranı (0..300 veya Gen1 340)
    val speedMax = if (ctx.spec.skinId.contains("340")) 340f else 300f
    val speedRatio = (ctx.speedValue / speedMax).coerceIn(0f, 1f)
    val speedCx = w * 0.276f
    val mainCy = h * 0.49f
    val mainR = h * 0.278f
    drawBusaBezel(speedCx, mainCy, mainR)
    drawTickRing(
        cx = speedCx,
        cy = mainCy,
        radius = mainR * 0.90f,
        startAngle = 145f,
        sweepAngle = 250f,
        majorCount = if (speedMax > 310f) 17 else 15,
        minorPerMajor = 2,
        fg = BUSA_INK,
        redlineRatio = 1.05f,
        u = ctx.u,
        labels = true,
        labelFamily = ctx.type.digits,
        labelSize = mainR * 0.125f,
    ) { idx -> (idx * 20).toString() }
    gText(ctx.speedUnit.uppercase(), speedCx, mainCy + mainR * 0.45f, mainR * 0.11f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    drawBusaNeedle(speedCx, mainCy, 145f + 250f * speedRatio, mainR * 0.78f)

    // 3) Büyük Sağ Analog Devir Kadranı (0..13 x1000 RPM)
    val tachCx = w * 0.724f
    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 14)
    drawBusaBezel(tachCx, mainCy, mainR)
    drawTickRing(
        cx = tachCx,
        cy = mainCy,
        radius = mainR * 0.90f,
        startAngle = 145f,
        sweepAngle = 250f,
        majorCount = maxK,
        minorPerMajor = 2,
        fg = BUSA_INK,
        redlineRatio = ctx.redlineRatio,
        u = ctx.u,
        labels = true,
        labelFamily = ctx.type.digits,
        labelSize = mainR * 0.135f,
    ) { it.toString() }
    gText("x1000 RPM", tachCx, mainCy + mainR * 0.45f, mainR * 0.105f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    drawBusaNeedle(tachCx, mainCy, 145f + 250f * ctx.rpmRatio.coerceIn(0f, 1f), mainR * 0.78f)

    // 4) Dış Sağ Küçük Hararet Kadranı (C - H)
    val tempCx = w * 0.924f
    val tempRatio = ((t.coolantTempCelsius - 45.0) / 75.0).toFloat().coerceIn(0f, 1f)
    drawHayabusaAuxDial(
        cx = tempCx,
        cy = auxCy,
        r = auxR,
        ratio = tempRatio,
        lowLabel = "C",
        highLabel = "H",
        caption = "TEMP",
        reserveZoneStart = 0.78f,
        reserveZoneEnd = 1.0f,
        ctx = ctx,
    )

    // 5) Merkez Kare TFT Panel (SDMS-α veya Active Data Telemetri)
    val tftX = w * 0.415f
    val tftW = w * 0.170f
    val tftY = h * 0.155f
    val tftH = h * 0.690f
    drawBusaCenterTft(tftX, tftY, tftW, tftH, mode, ctx)

    drawStatusRail(ctx, RailStyle.TFT)
}

private fun DrawScope.drawBusaBezel(cx: Float, cy: Float, r: Float) {
    drawCircle(BUSA_TFT_BG, radius = r, center = Offset(cx, cy))
    drawCircle(
        brush = Brush.sweepGradient(listOf(BUSA_CHROME, BUSA_CHROME_DARK, BUSA_CHROME, BUSA_CHROME_DARK, BUSA_CHROME), Offset(cx, cy)),
        radius = r,
        center = Offset(cx, cy),
        style = Stroke(width = r * 0.055f),
    )
}

private fun DrawScope.drawBusaNeedle(cx: Float, cy: Float, angleDeg: Float, length: Float) {
    val rad = angleDeg * PI / 180.0
    val tip = Offset(cx + (length * cos(rad)).toFloat(), cy + (length * sin(rad)).toFloat())
    val tail = Offset(cx - (length * 0.20f * cos(rad)).toFloat(), cy - (length * 0.20f * sin(rad)).toFloat())
    drawLine(BUSA_NEEDLE, tail, tip, strokeWidth = length * 0.048f, cap = StrokeCap.Round)
    drawCircle(BUSA_CHROME_DARK, radius = length * 0.11f, center = Offset(cx, cy))
    drawCircle(BUSA_CHROME, radius = length * 0.06f, center = Offset(cx, cy))
}

private fun DrawScope.drawHayabusaAuxDial(
    cx: Float,
    cy: Float,
    r: Float,
    ratio: Float,
    lowLabel: String,
    highLabel: String,
    caption: String,
    reserveZoneStart: Float,
    reserveZoneEnd: Float,
    ctx: GaugeContext,
) {
    drawBusaBezel(cx, cy, r)
    val start = 140f
    val sweep = 260f
    drawArc(BUSA_CHROME_DARK, start, sweep, false, Offset(cx - r * 0.78f, cy - r * 0.78f), Size(r * 1.56f, r * 1.56f), style = Stroke(r * 0.10f))
    drawArc(
        RL_RED.copy(alpha = 0.85f),
        start + sweep * reserveZoneStart,
        sweep * (reserveZoneEnd - reserveZoneStart),
        false,
        Offset(cx - r * 0.78f, cy - r * 0.78f),
        Size(r * 1.56f, r * 1.56f),
        style = Stroke(r * 0.12f),
    )
    gText(lowLabel, cx - r * 0.45f, cy + r * 0.54f, r * 0.25f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(highLabel, cx + r * 0.45f, cy + r * 0.54f, r * 0.25f, RL_RED, Paint.Align.CENTER, ctx.type.label, true)
    gText(caption, cx, cy - r * 0.34f, r * 0.22f, BUSA_DIM, Paint.Align.CENTER, ctx.type.label, true)
    drawBusaNeedle(cx, cy, start + sweep * ratio, r * 0.72f)
}

private fun DrawScope.drawBusaCenterTft(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    mode: HayabusaCenterMode,
    ctx: GaugeContext,
) {
    val t = ctx.telemetry
    drawRoundRect(BUSA_TFT_BG, Offset(x, y), Size(w, h), CornerRadius(10f, 10f))
    drawRoundRect(BUSA_CHROME.copy(alpha = 0.65f), Offset(x, y), Size(w, h), CornerRadius(10f, 10f), style = Stroke(width = 2.5f))

    gText(clusterClockText(ctx.clock24h), x + w * 0.12f, y + h * 0.085f, h * 0.048f, BUSA_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("隼 HAYABUSA", x + w * 0.90f, y + h * 0.085f, h * 0.040f, BUSA_BLUE, Paint.Align.RIGHT, ctx.type.label, true)

    // Vites Kutusu
    val gBoxY = y + h * 0.12f
    val gBoxH = h * 0.26f
    drawRoundRect(Color(0xFF131A24), Offset(x + w * 0.14f, gBoxY), Size(w * 0.72f, gBoxH), CornerRadius(6f, 6f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else BUSA_BLUE, Offset(x + w * 0.14f, gBoxY), Size(w * 0.72f, gBoxH), CornerRadius(6f, 6f), style = Stroke(2f))
    val gTextStr = if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString()
    gText(gTextStr, x + w * 0.50f, gBoxY + gBoxH * 0.78f, gBoxH * 0.68f, if (ctx.isNeutral) RL_GREEN else BUSA_INK, Paint.Align.CENTER, ctx.type.digits, true)

    if (mode == HayabusaCenterMode.SDMS_ALPHA) {
        gText("SDMS-α  MODE A", x + w * 0.50f, y + h * 0.47f, h * 0.044f, BUSA_BLUE, Paint.Align.CENTER, ctx.type.label, true)
        val rows = listOf(
            "PW" to "1",
            "TC" to if (t.isTcLampFlashing()) "ACT" else "3",
            "LF" to if (t.wheelieAngleDeg > 5.0) "ACT" else "2",
            "EB" to "2",
            "QS" to if (t.isQuickshifterActive()) "SHFT" else "1",
        )
        rows.forEachIndexed { idx, (k, v) ->
            val ry = y + h * (0.55f + idx * 0.072f)
            gText(k, x + w * 0.16f, ry, h * 0.046f, BUSA_DIM, Paint.Align.LEFT, ctx.type.label, true)
            gText(v, x + w * 0.84f, ry, h * 0.050f, if (v == "ACT" || v == "SHFT") RL_AMBER else BUSA_INK, Paint.Align.RIGHT, ctx.type.digits, true)
        }
    } else {
        gText("ACTIVE DATA", x + w * 0.50f, y + h * 0.46f, h * 0.044f, BUSA_BLUE, Paint.Align.CENTER, ctx.type.label, true)
        val lean = abs(t.leanAngleDeg).roundToInt()
        val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
        gText("LEAN ${lean}°", x + w * 0.50f, y + h * 0.58f, h * 0.072f, BUSA_INK, Paint.Align.CENTER, ctx.type.digits, true)
        gText("MAX ${peak}°", x + w * 0.50f, y + h * 0.65f, h * 0.042f, BUSA_BLUE, Paint.Align.CENTER, ctx.type.digits, true)
        gText("TRIP ${ctx.formatTrip()}", x + w * 0.50f, y + h * 0.78f, h * 0.044f, BUSA_INK, Paint.Align.CENTER, ctx.type.digits, true)
        gText("RANGE ${ctx.formatRange()}", x + w * 0.50f, y + h * 0.86f, h * 0.040f, BUSA_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    }
}

/**
 * 1:1 Suzuki GSX-8S / GSX-S1000GT Day/Night TFT + S.I.R.S. Renderlayıcı.
 */
internal fun DrawScope.drawSuzukiGsxTftOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val theme = suzukiTftThemeFor(ctx.subMode, ctx.subModeIndex)
    val isDay = theme == SuzukiTftTheme.DAY

    val bg = if (isDay) Color(0xFFEDF1F6) else Color(0xFF06090E)
    val panel = if (isDay) Color(0xFFDCE3EC) else Color(0xFF0E141D)
    val ink = if (isDay) Color(0xFF0D1219) else Color(0xFFF5F8FC)
    val dim = if (isDay) Color(0xFF4A5565) else Color(0xFF8C97A8)
    val blue = if (isDay) Color(0xFF0064B8) else Color(0xFF0091EA)
    val slot = if (isDay) Color(0xFFC2CBD8) else Color(0xFF1E2632)

    drawRect(bg, Offset.Zero, Size(w, h))

    // Üst başlık: SDMS modu + saat
    gText("SDMS · ${if (isDay) "DAY" else "NIGHT"}  (${ctx.subMode.uppercase()})", w * 0.045f, h * 0.072f, h * 0.032f, blue, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.072f, h * 0.034f, ink, Paint.Align.RIGHT, ctx.type.digits, true)

    // Yatay segmentli devir barı (0..12 x1000 RPM)
    val segs = 38
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val stepX = spanX / segs
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> RL_RED.copy(alpha = 0.25f)
            !lit -> slot
            inRed -> RL_RED
            ratio >= 0.78f -> RL_AMBER
            else -> blue
        }
        drawRect(col, Offset(startX + i * stepX, h * 0.13f), Size((stepX * 0.78f).coerceAtLeast(2f), h * 0.075f))
    }

    // Orta: Sol yakıt/temp paneli + Büyük Hız + Büyük Vites + Sağ S.I.R.S. paneli
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.42f, h * 0.56f, h * 0.23f, ink, dim, ctx.type.digits, Paint.Align.RIGHT)

    val gx = w * 0.49f
    val gy = h * 0.37f
    val gw = w * 0.135f
    val gh = h * 0.29f
    drawRoundRect(panel, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else blue, Offset(gx, gy), Size(gw, gh), CornerRadius(6f, 6f), style = Stroke(3f))
    gText("GEAR", gx + gw * 0.5f, gy + gh * 0.16f, h * 0.024f, dim, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.80f, h * 0.18f, if (ctx.isNeutral) RL_GREEN else ink, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ S.I.R.S. Elektronik Kartı
    val rx = w * 0.675f
    val rw = w * 0.28f
    drawRoundRect(panel, Offset(rx, h * 0.33f), Size(rw, h * 0.44f), CornerRadius(6f, 6f))
    drawRoundRect(blue.copy(alpha = 0.5f), Offset(rx, h * 0.33f), Size(rw, h * 0.44f), CornerRadius(6f, 6f), style = Stroke(1.5f))
    gText("S.I.R.S.", rx + rw * 0.08f, h * 0.39f, h * 0.028f, blue, Paint.Align.LEFT, ctx.type.label, true)
    val sirsRows = listOf(
        "SDMS" to "A",
        "STCS" to if (t.isTcLampFlashing()) "ACT" else "2",
        "BI-QS" to if (t.isQuickshifterActive()) "SHFT" else "ON",
        "RANGE" to ctx.formatRange(),
    )
    sirsRows.forEachIndexed { idx, (k, v) ->
        val ry = h * (0.47f + idx * 0.075f)
        gText(k, rx + rw * 0.08f, ry, h * 0.028f, dim, Paint.Align.LEFT, ctx.type.label, true)
        gText(v, rx + rw * 0.92f, ry, h * 0.032f, if (v == "ACT" || v == "SHFT") RL_AMBER else ink, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · TRIP ${ctx.formatTrip()} · FUEL ${ctx.formatAvgFuel()}", w * 0.045f, h * 0.83f, h * 0.030f, dim, Paint.Align.LEFT, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}
