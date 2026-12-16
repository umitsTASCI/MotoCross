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

private val KTM_ORANGE = Color(0xFFFF6600)
private val KTM_LINE = Color(0xFF28303E)
private val KTM_INK = Color(0xFFF6F8FC)
private val KTM_DIM = Color(0xFF8C97A8)

private val HQV_YELLOW = Color(0xFFE6FF00)
private val HQV_INK = Color(0xFFEFF5FC)
private val HQV_DIM = Color(0xFF8CA0B5)

/**
 * 1:1 KTM 1290 Super Adventure S / R & 890 Adventure (7" 3-Bölmeli Optik TFT).
 */
internal fun DrawScope.drawKtmAdventureOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = ktmAdventureModeFor(ctx.subMode, ctx.subModeIndex)

    drawTftOpticalBackdrop(Color(0xFF100B08), Color(0xFF050608), KTM_ORANGE, w, h)
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(RL_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }

    val skin = ctx.spec.skinId
    val advHeader = when {
        skin.contains("1390") -> "KTM 1390 SUPER ADV S EVO · AMT // ${mode.name}"
        skin.contains("890") -> "KTM 890 ADVENTURE // ${mode.name}"
        skin.contains("790") -> "KTM 790 ADVENTURE // ${mode.name}"
        skin.contains("390") -> "KTM 390 ADVENTURE // ${mode.name}"
        else -> "KTM 1290 SUPER ADVENTURE // ${mode.name}"
    }
    drawRect(KTM_ORANGE, Offset(w * 0.03f, h * 0.022f), Size(w * 0.94f, h * 0.005f))
    gText(advHeader, w * 0.035f, h * 0.068f, h * 0.026f, KTM_ORANGE, Paint.Align.LEFT, ctx.type.label, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", w * 0.965f, h * 0.068f, h * 0.030f, KTM_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Sol Bölmeli Kartlar (TPMS Şasi Şeması / WP SAT / MTC-ABS / Yakıt)
    val lx = w * 0.030f
    val lw = w * 0.255f
    val topY = h * 0.115f
    val deckH = h * 0.840f
    drawBeveledModule(lx, topY, lw, deckH, cornerPx = 8f, accentTop = KTM_ORANGE, border = KTM_LINE)

    gText("TPMS BAR", lx + w * 0.016f, topY + h * 0.055f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    // Macera motosikleti yan silüeti + ön/arka tekerlek TPMS basınç baloncukları
    val fWheel = Offset(lx + w * 0.055f, topY + h * 0.118f)
    val rWheel = Offset(lx + w * 0.195f, topY + h * 0.118f)
    drawLine(Color(0xFF64748B), Offset(fWheel.x + 4f, topY + h * 0.095f), Offset(rWheel.x - 4f, topY + h * 0.092f), strokeWidth = 3f)
    drawLine(KTM_ORANGE, Offset(lx + w * 0.095f, topY + h * 0.072f), Offset(lx + w * 0.155f, topY + h * 0.088f), strokeWidth = 4f)
    drawCircle(KTM_ORANGE, h * 0.020f, fWheel, style = Stroke(3.2f))
    drawCircle(KTM_ORANGE, h * 0.020f, rWheel, style = Stroke(3.2f))
    gText("2.5", fWheel.x, topY + h * 0.170f, h * 0.026f, KTM_INK, Paint.Align.CENTER, ctx.type.digits, true)
    gText("2.9", rWheel.x, topY + h * 0.170f, h * 0.026f, KTM_INK, Paint.Align.CENTER, ctx.type.digits, true)
    drawLine(KTM_LINE, Offset(lx + w * 0.014f, topY + h * 0.188f), Offset(lx + lw - w * 0.014f, topY + h * 0.188f), h * 0.002f)

    val isSuperAdv = skin.contains("1290") || skin.contains("1390")
    gText(if (isSuperAdv) "WP SAT SUSP" else "WP APEX SUSP", lx + w * 0.016f, topY + h * 0.240f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    val suspLabel = when (mode) {
        KtmAdventureMode.RALLY, KtmAdventureMode.OFFROAD -> "OFFROAD"
        KtmAdventureMode.SPORT -> "SPORT"
        KtmAdventureMode.STREET -> "AUTO"
    }
    gText(suspLabel, lx + w * 0.016f, topY + h * 0.295f, h * 0.034f, KTM_ORANGE, Paint.Align.LEFT, ctx.type.label, true)
    drawLine(KTM_LINE, Offset(lx + w * 0.014f, topY + h * 0.330f), Offset(lx + lw - w * 0.014f, topY + h * 0.330f), h * 0.002f)

    gText("MTC / ABS", lx + w * 0.016f, topY + h * 0.375f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    gText("${if (t.isTcLampFlashing()) "TC ACT" else "MTC ON"}  ·  ${if (mode == KtmAdventureMode.OFFROAD) "OFF" else "ROAD"}", lx + w * 0.016f, topY + h * 0.435f, h * 0.026f, if (t.isTcLampFlashing()) KTM_ORANGE else KTM_INK, Paint.Align.LEFT, ctx.type.label, true)
    drawLine(KTM_LINE, Offset(lx + w * 0.014f, topY + h * 0.475f), Offset(lx + lw - w * 0.014f, topY + h * 0.475f), h * 0.002f)

    gText("RANGE  ${ctx.formatRange()}", lx + w * 0.016f, topY + h * 0.545f, h * 0.028f, KTM_INK, Paint.Align.LEFT, ctx.type.digits, true)
    gText("TRIP   ${ctx.formatTrip()}", lx + w * 0.016f, topY + h * 0.625f, h * 0.028f, KTM_DIM, Paint.Align.LEFT, ctx.type.digits, true)

    val fY = topY + h * 0.720f
    val litFuel = (t.fuelLevelRatio * 8f).roundToInt().coerceIn(0, 8)
    gText("FUEL", lx + w * 0.016f, fY - h * 0.020f, h * 0.020f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    for (s in 0 until 8) {
        drawRect(if (s < litFuel) (if (s == 0 && litFuel <= 1) RL_RED else KTM_ORANGE) else Color(0xFF232B38), Offset(lx + w * 0.016f + s * w * 0.027f, fY), Size(w * 0.022f, h * 0.036f))
    }

    // Orta Optik Kemerli Kadran + Rakamlar + Hız + Kutulu Vites
    val midX = w * 0.515f
    val arcCy = h * 0.50f
    val arcR = minOf(w * 0.205f, h * 0.37f)
    drawRecessedDialFace(midX, arcCy, arcR * 0.90f, Color(0xFF151922))
    val arcSegs = 28
    for (i in 0 until arcSegs) {
        val norm = i.toFloat() / (arcSegs - 1)
        val rad = (140f + norm * 260f) * PI / 180.0
        val lit = ctx.rpmRatio >= norm
        val inRed = norm >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> RL_RED.copy(alpha = 0.25f)
            !lit -> Color(0xFF222936)
            inRed -> RL_RED
            else -> KTM_ORANGE
        }
        drawLine(col, Offset(midX + cos(rad).toFloat() * (arcR * 0.85f), arcCy + sin(rad).toFloat() * (arcR * 0.85f)), Offset(midX + cos(rad).toFloat() * arcR, arcCy + sin(rad).toFloat() * arcR), strokeWidth = h * 0.026f)
    }
    val advMaxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 12)
    for (k in 0..advMaxK step 2) {
        val f = k.toFloat() / advMaxK
        val rad = (140f + f * 260f) * PI / 180.0
        gText(k.toString(), midX + cos(rad).toFloat() * (arcR * 0.72f), arcCy + sin(rad).toFloat() * (arcR * 0.72f), h * 0.022f, if (f >= ctx.redlineRatio) RL_RED else KTM_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawSpeed(ctx.speedValue, ctx.speedUnit, midX, h * 0.495f, h * 0.195f, KTM_INK, KTM_DIM, ctx.type.digits, Paint.Align.CENTER, italic = true)

    val gx = midX - w * 0.052f
    val gy = h * 0.555f
    val gw = w * 0.104f
    val gh = h * 0.165f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 8f, accentTop = if (ctx.isNeutral) RL_GREEN else KTM_ORANGE, border = if (ctx.isNeutral) RL_GREEN else KTM_ORANGE)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), midX, gy + gh * 0.77f, gh * 0.76f, if (ctx.isNeutral) RL_GREEN else KTM_INK, Paint.Align.CENTER, ctx.type.digits, true)
    gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°", midX, h * 0.835f, h * 0.029f, KTM_DIM, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Ride Mode Seçicisi
    val rx = w * 0.745f
    val rw = w * 0.225f
    drawBeveledModule(rx, topY, rw, deckH, cornerPx = 8f, accentTop = KTM_ORANGE, border = KTM_LINE)
    gText("RIDE MODE", rx + w * 0.018f, topY + h * 0.055f, h * 0.022f, KTM_DIM, Paint.Align.LEFT, ctx.type.label, true)
    KtmAdventureMode.entries.forEachIndexed { idx, m ->
        val rowY = topY + h * 0.105f + idx * h * 0.125f
        val selected = m == mode
        if (selected) drawRoundRect(KTM_ORANGE, Offset(rx + w * 0.012f, rowY), Size(rw - w * 0.024f, h * 0.092f), CornerRadius(6f, 6f))
        gText(m.name, rx + w * 0.028f, rowY + h * 0.060f, h * 0.032f, if (selected) Color.Black else KTM_INK, Paint.Align.LEFT, ctx.type.label, true)
    }
    gText("QS+ ${if (t.isQuickshifterActive()) "ACTIVE" else "READY"}", rx + w * 0.018f, topY + h * 0.74f, h * 0.026f, if (t.isQuickshifterActive()) RL_CYAN else RL_GREEN, Paint.Align.LEFT, ctx.type.label, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/**
 * 1:1 Husqvarna Norden 901 / Expedition (Optik Nordic Split TFT + 9-Seviyeli MTC Slip Bar).
 */
internal fun DrawScope.drawHusqvarnaNordenOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = nordenRideModeFor(ctx.subMode, ctx.subModeIndex)

    drawTftOpticalBackdrop(Color(0xFF0E1721), Color(0xFF060B10), HQV_YELLOW, w, h)
    if (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW && t.shiftFlashPhaseOn) {
        drawRect(RL_RED.copy(alpha = 0.25f), Offset.Zero, Size(w, h * 0.065f))
    }

    gText("HUSQVARNA NORDEN 901 · ${mode.name}", w * 0.04f, h * 0.070f, h * 0.030f, HQV_YELLOW, Paint.Align.LEFT, ctx.type.label, true)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}   ${clusterClockText(ctx.clock24h)}", w * 0.96f, h * 0.070f, h * 0.032f, HQV_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    val barX = w * 0.04f
    val barY = h * 0.125f
    val barW = w * 0.66f
    val segs = 32
    val gap = w * 0.0045f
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

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.27f, h * 0.56f, h * 0.230f, HQV_INK, HQV_DIM, ctx.type.digits, Paint.Align.CENTER, italic = true)

    val gx = w * 0.51f
    val gy = h * 0.355f
    val gw = w * 0.135f
    val gh = h * 0.250f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 8f, accentTop = if (ctx.isNeutral) RL_GREEN else HQV_YELLOW, border = if (ctx.isNeutral) RL_GREEN else HQV_YELLOW)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 6).toString(), gx + gw * 0.5f, gy + gh * 0.77f, gh * 0.78f, if (ctx.isNeutral) RL_GREEN else HQV_YELLOW, Paint.Align.CENTER, ctx.type.digits, true)

    // Sağ Nordic 9-Kademeli MTC Slip Merdiveni + Aktif İşaretçi Üçgeni
    val sx = w * 0.72f
    val sy = h * 0.125f
    val sw = w * 0.24f
    val sh = h * 0.56f
    drawBeveledModule(sx, sy, sw, sh, cornerPx = 8f, accentTop = HQV_YELLOW)
    gText("MTC SLIP (1–9)", sx + sw * 0.5f, sy + h * 0.050f, h * 0.024f, HQV_YELLOW, Paint.Align.CENTER, ctx.type.label, true)
    val activeSlip = when (mode) {
        NordenRideMode.EXPLORER -> 4; NordenRideMode.OFFROAD -> 3; NordenRideMode.STREET -> 6; NordenRideMode.RAIN -> 8
    }
    for (lvl in 9 downTo 1) {
        val row = 9 - lvl
        val ry = sy + h * 0.082f + row * h * 0.048f
        val isSel = lvl == activeSlip
        drawRoundRect(if (isSel) HQV_YELLOW else Color(0xFF1E2B38), Offset(sx + w * 0.025f, ry), Size(sw - w * 0.050f, h * 0.036f), CornerRadius(4f, 4f))
        if (isSel) {
            val tri = Path().apply { moveTo(sx + w * 0.012f, ry + h * 0.008f); lineTo(sx + w * 0.023f, ry + h * 0.018f); lineTo(sx + w * 0.012f, ry + h * 0.028f); close() }
            drawPath(tri, HQV_YELLOW)
        }
        gText("$lvl", sx + sw * 0.5f, ry + h * 0.027f, h * 0.024f, if (isSel) Color.Black else HQV_DIM, Paint.Align.CENTER, ctx.type.digits, true)
    }

    val botY = h * 0.73f
    val botH = h * 0.22f
    val cardW = w * 0.295f
    listOf("ABS MODE" to if (mode == NordenRideMode.OFFROAD || mode == NordenRideMode.EXPLORER) "OFFROAD" else "ROAD", "RANGE" to ctx.formatRange(), "LEAN / TRIP" to "${abs(t.leanAngleDeg).roundToInt()}° · ${ctx.formatTrip()}").forEachIndexed { i, (lbl, valTxt) ->
        val cx = w * 0.04f + i * (cardW + w * 0.017f)
        drawBeveledModule(cx, botY, cardW, botH, cornerPx = 8f, accentTop = HQV_YELLOW)
        gText(lbl, cx + w * 0.018f, botY + h * 0.068f, h * 0.023f, HQV_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(valTxt, cx + w * 0.018f, botY + h * 0.158f, h * 0.036f, HQV_INK, Paint.Align.LEFT, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.TFT)
}
