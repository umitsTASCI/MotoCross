package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class KtmAdventureMode { RALLY, STREET, SPORT, OFFROAD }

internal fun ktmAdventureModeFor(subMode: String, subModeIndex: Int): KtmAdventureMode {
    val s = subMode.lowercase()
    return when {
        s.contains("rally") -> KtmAdventureMode.RALLY
        s.contains("off") || s.contains("enduro") -> KtmAdventureMode.OFFROAD
        s.contains("sport") -> KtmAdventureMode.SPORT
        s.contains("street") || s.contains("road") -> KtmAdventureMode.STREET
        else -> KtmAdventureMode.entries[subModeIndex.mod(KtmAdventureMode.entries.size)]
    }
}

internal enum class NordenRideMode { EXPLORER, STREET, OFFROAD, RAIN }

internal fun nordenRideModeFor(subMode: String, subModeIndex: Int): NordenRideMode {
    val s = subMode.lowercase()
    return when {
        s.contains("explor") || s.contains("rally") -> NordenRideMode.EXPLORER
        s.contains("off") -> NordenRideMode.OFFROAD
        s.contains("rain") -> NordenRideMode.RAIN
        s.contains("street") || s.contains("road") -> NordenRideMode.STREET
        else -> NordenRideMode.entries[subModeIndex.mod(NordenRideMode.entries.size)]
    }
}

private val KTM_BG = Color(0xFF06070A)
private val KTM_PANEL = Color(0xFF10131A)
private val KTM_ORANGE = Color(0xFFFF6600)
private val KTM_LINE = Color(0xFF28303E)
private val KTM_INK = Color(0xFFF6F8FC)
private val KTM_DIM = Color(0xFF8C97A8)

private val HQV_BG = Color(0xFF0A1118)
private val HQV_PANEL = Color(0xFF131D28)
private val HQV_YELLOW = Color(0xFFE6FF00)
private val HQV_INK = Color(0xFFEFF5FC)
private val HQV_DIM = Color(0xFF8CA0B5)

/**
 * 1:1 KTM 1290 Super Adventure S / R & 890 Adventure (7" 3-Bölmeli TFT).
 * Sol: TPMS / WP SAT / Cruise / Yakıt · Orta: Devir Yayı + Hız + Vites · Sağ: Mod Listesi.
 */
internal fun DrawScope.drawKtmAdventureOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = ktmAdventureModeFor(ctx.subMode, ctx.subModeIndex)

    drawRect(KTM_BG, Offset.Zero, Size(w, h))
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(RL_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }

    // Üst KTM turuncu imza şeridi + Başlık
    drawRect(KTM_ORANGE, Offset(w * 0.03f, h * 0.022f), Size(w * 0.94f, h * 0.005f))
    gText("KTM SUPER ADVENTURE // ${mode.name}", w * 0.035f, h * 0.068f, h * 0.030f, KTM_ORANGE, Paint.Align.LEFT, ctx.type.label, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", w * 0.965f, h * 0.068f, h * 0.030f, KTM_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Sol Bölmeli Kartlar (TPMS / WP SAT Süspansiyon / Cruise / Fuel)
    val lx = w * 0.030f
    val lw = w * 0.255f
    val topY = h * 0.115f
    val deckH = h * 0.840f
    drawRoundRect(KTM_PANEL, Offset(lx, topY), Size(lw, deckH), CornerRadius(h * 0.012f))
    drawRoundRect(KTM_LINE, Offset(lx, topY), Size(lw, deckH), CornerRadius(h * 0.012f), style = Stroke(h * 0.003f))

    gText("TPMS BAR", lx + w * 0.016f, topY + h * 0.055f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    gText("F 2.5  ·  R 2.9", lx + w * 0.016f, topY + h * 0.115f, h * 0.032f, KTM_INK, Paint.Align.LEFT, ctx.type.digits, true)
    drawLine(KTM_LINE, Offset(lx + w * 0.014f, topY + h * 0.155f), Offset(lx + lw - w * 0.014f, topY + h * 0.155f), h * 0.002f)

    gText("WP SAT SUSP", lx + w * 0.016f, topY + h * 0.215f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val suspLabel = when (mode) {
        KtmAdventureMode.RALLY, KtmAdventureMode.OFFROAD -> "OFFROAD"
        KtmAdventureMode.SPORT -> "SPORT"
        KtmAdventureMode.STREET -> "AUTO"
    }
    gText(suspLabel, lx + w * 0.016f, topY + h * 0.275f, h * 0.034f, KTM_ORANGE, Paint.Align.LEFT, ctx.type.label, true)
    drawLine(KTM_LINE, Offset(lx + w * 0.014f, topY + h * 0.315f), Offset(lx + lw - w * 0.014f, topY + h * 0.315f), h * 0.002f)

    gText("MTC / ABS", lx + w * 0.016f, topY + h * 0.375f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    gText(
        "${if (t.isTcLampFlashing()) "TC ACT" else "MTC ON"}  ·  ${if (mode == KtmAdventureMode.OFFROAD) "OFF" else "ROAD"}",
        lx + w * 0.016f,
        topY + h * 0.435f,
        h * 0.028f,
        if (t.isTcLampFlashing()) KTM_ORANGE else KTM_INK,
        Paint.Align.LEFT,
        ctx.type.label,
        true
    )
    drawLine(KTM_LINE, Offset(lx + w * 0.014f, topY + h * 0.475f), Offset(lx + lw - w * 0.014f, topY + h * 0.475f), h * 0.002f)

    gText("RANGE  ${ctx.formatRange()}", lx + w * 0.016f, topY + h * 0.545f, h * 0.028f, KTM_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TRIP   ${ctx.formatTrip()}", lx + w * 0.016f, topY + h * 0.625f, h * 0.028f, KTM_DIM, Paint.Align.LEFT, ctx.type.digits, true)

    // Fuel bar at bottom of left panel
    val fY = topY + h * 0.720f
    val fuelSegs = 8
    val litFuel = (t.fuelLevelRatio * fuelSegs).roundToInt().coerceIn(0, fuelSegs)
    gText("FUEL", lx + w * 0.016f, fY - h * 0.020f, h * 0.020f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    for (s in 0 until fuelSegs) {
        val sx = lx + w * 0.016f + s * w * 0.027f
        drawRect(if (s < litFuel) (if (s == 0 && litFuel <= 1) RL_RED else KTM_ORANGE) else Color(0xFF232B38), Offset(sx, fY), Size(w * 0.022f, h * 0.036f))
    }

    // Orta Ana Gösterge (Kemerli Devir Yayı + Büyük Hız + Kutulu Vites + Yatış)
    val midX = w * 0.515f
    val arcCy = h * 0.50f
    val arcR = minOf(w * 0.21f, h * 0.38f)
    val arcSegs = 28
    for (i in 0 until arcSegs) {
        val norm = i.toFloat() / (arcSegs - 1)
        val angDeg = 140f + norm * 260f
        val rad = angDeg * PI / 180.0
        val lit = ctx.rpmRatio >= norm
        val inRed = norm >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> RL_RED.copy(alpha = 0.25f)
            !lit -> Color(0xFF222936)
            inRed -> RL_RED
            else -> KTM_ORANGE
        }
        val p1 = Offset(midX + cos(rad).toFloat() * (arcR * 0.84f), arcCy + sin(rad).toFloat() * (arcR * 0.84f))
        val p2 = Offset(midX + cos(rad).toFloat() * arcR, arcCy + sin(rad).toFloat() * arcR)
        drawLine(col, p1, p2, strokeWidth = h * 0.026f)
    }
    drawSpeed(ctx.speedValue, ctx.speedUnit, midX, h * 0.50f, h * 0.195f, KTM_INK, KTM_DIM, ctx.type.digits, Paint.Align.CENTER)

    val gx = midX - w * 0.052f
    val gy = h * 0.56f
    val gw = w * 0.104f
    val gh = h * 0.165f
    val gearColor = if (ctx.isNeutral) RL_GREEN else KTM_INK
    drawRoundRect(KTM_PANEL, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else KTM_ORANGE, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.012f), style = Stroke(h * 0.005f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), midX, gy + gh * 0.77f, gh * 0.76f, gearColor, Paint.Align.CENTER, ctx.type.digits, true)
    gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}°", midX, h * 0.84f, h * 0.030f, KTM_DIM, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Sütun: Ride Mode Seçim Listesi
    val rx = w * 0.745f
    val rw = w * 0.225f
    drawRoundRect(KTM_PANEL, Offset(rx, topY), Size(rw, deckH), CornerRadius(h * 0.012f))
    drawRoundRect(KTM_LINE, Offset(rx, topY), Size(rw, deckH), CornerRadius(h * 0.012f), style = Stroke(h * 0.003f))
    gText("RIDE MODE", rx + w * 0.018f, topY + h * 0.055f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    KtmAdventureMode.entries.forEachIndexed { idx, m ->
        val rowY = topY + h * 0.105f + idx * h * 0.125f
        val selected = m == mode
        if (selected) {
            drawRoundRect(KTM_ORANGE, Offset(rx + w * 0.012f, rowY), Size(rw - w * 0.024f, h * 0.092f), CornerRadius(h * 0.008f))
        }
        gText(m.name, rx + w * 0.028f, rowY + h * 0.060f, h * 0.032f, if (selected) Color.Black else KTM_INK, Paint.Align.LEFT, ctx.type.label, true)
    }
    gText("QS+  ${if (t.isQuickshifterActive()) "ACTIVE" else "READY"}", rx + w * 0.018f, topY + h * 0.74f, h * 0.026f, if (t.isQuickshifterActive()) RL_CYAN else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
}

/**
 * 1:1 Husqvarna Norden 901 / Expedition (5" Nordic Split TFT + 9-Seviyeli MTC Slip Bar).
 */
internal fun DrawScope.drawHusqvarnaNordenOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = nordenRideModeFor(ctx.subMode, ctx.subModeIndex)

    drawRect(HQV_BG, Offset.Zero, Size(w, h))
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(RL_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }

    gText("HUSQVARNA NORDEN 901 · ${mode.name}", w * 0.04f, h * 0.072f, h * 0.032f, HQV_YELLOW, Paint.Align.LEFT, ctx.type.label, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", w * 0.96f, h * 0.072f, h * 0.032f, HQV_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Üst Nordic Devir Şeridi (0..10 x1000)
    val barX = w * 0.04f
    val barY = h * 0.125f
    val barW = w * 0.66f
    val segs = 30
    val gap = w * 0.005f
    val segW = (barW - gap * (segs - 1)) / segs
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> RL_RED.copy(alpha = 0.28f)
            !lit -> Color(0xFF1F2B38)
            inRed -> RL_RED
            ratio >= 0.78f -> HQV_YELLOW
            else -> HQV_INK
        }
        val extraH = ratio * h * 0.045f
        drawRect(col, Offset(barX + i * (segW + gap), barY + h * 0.045f - extraH), Size(segW, h * 0.055f + extraH))
    }

    // Orta Sol: Büyük Nordic Hız + Sağında Volt-Yellow Çerçeveli Vites
    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.28f, h * 0.56f, h * 0.230f, HQV_INK, HQV_DIM, ctx.type.digits, Paint.Align.CENTER)

    val gx = w * 0.52f
    val gy = h * 0.36f
    val gw = w * 0.135f
    val gh = h * 0.245f
    drawRoundRect(HQV_PANEL, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.014f))
    drawRoundRect(if (ctx.isNeutral) RL_GREEN else HQV_YELLOW, Offset(gx, gy), Size(gw, gh), CornerRadius(h * 0.014f), style = Stroke(h * 0.006f))
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.77f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else HQV_YELLOW, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Sütun: Norden İmza 9-Kademeli MTC Slip Merdiveni
    val sx = w * 0.73f
    val sy = h * 0.13f
    val sw = w * 0.23f
    val sh = h * 0.55f
    drawRoundRect(HQV_PANEL, Offset(sx, sy), Size(sw, sh), CornerRadius(h * 0.014f))
    gText("MTC SLIP (1–9)", sx + sw * 0.5f, sy + h * 0.050f, h * 0.024f, HQV_YELLOW, Paint.Align.CENTER, ctx.type.label, true)
    val activeSlip = when (mode) {
        NordenRideMode.EXPLORER -> 4
        NordenRideMode.OFFROAD -> 3
        NordenRideMode.STREET -> 6
        NordenRideMode.RAIN -> 8
    }
    for (lvl in 9 downTo 1) {
        val row = 9 - lvl
        val ry = sy + h * 0.082f + row * h * 0.048f
        val isSel = lvl == activeSlip
        drawRoundRect(if (isSel) HQV_YELLOW else Color(0xFF1E2B38), Offset(sx + w * 0.025f, ry), Size(sw - w * 0.050f, h * 0.036f), CornerRadius(h * 0.006f))
        gText("$lvl", sx + sw * 0.5f, ry + h * 0.027f, h * 0.024f, if (isSel) Color.Black else HQV_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    }

    // Alt 3 Nordic Veri Kartı
    val botY = h * 0.73f
    val botH = h * 0.22f
    val cardW = w * 0.295f
    val cards = listOf(
        "ABS MODE" to if (mode == NordenRideMode.OFFROAD || mode == NordenRideMode.EXPLORER) "OFFROAD" else "ROAD",
        "RANGE" to ctx.formatRange(),
        "LEAN / TRIP" to "${abs(t.leanAngleDeg).roundToInt()}° · ${ctx.formatTrip()}"
    )
    cards.forEachIndexed { i, (lbl, valTxt) ->
        val cx = w * 0.04f + i * (cardW + w * 0.017f)
        drawRoundRect(HQV_PANEL, Offset(cx, botY), Size(cardW, botH), CornerRadius(h * 0.012f))
        gText(lbl, cx + w * 0.018f, botY + h * 0.068f, h * 0.023f, HQV_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(valTxt, cx + w * 0.018f, botY + h * 0.158f, h * 0.036f, HQV_INK, Paint.Align.LEFT, ctx.type.digits, true)
    }
}
