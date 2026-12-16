package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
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

private val HRC_RED = Color(0xFFE60012)
private val HRC_BLUE = Color(0xFF005BAC)
private val HRC_GOLD = Color(0xFFFFB300)
private val HRC_INK = Color(0xFFF6F9FC)
private val HRC_DIM = Color(0xFF8C97A8)

private val KRT_GREEN = Color(0xFF76FF03)
private val KRT_EMERALD = Color(0xFF00E676)
private val KRT_AMBER = Color(0xFFFFAB00)
private val KRT_RED = Color(0xFFFF1E27)
private val KRT_INK = Color(0xFFF4F8F5)
private val KRT_DIM = Color(0xFF8A9A8E)

/**
 * 1:1 Honda CBR1000RR-R Fireblade SP 5" HRC TFT Kokpit Renderlayıcı.
 * - CIRCUIT: 5 fiziksel HRC LED + kavisli HRC yarış barı; sol Hız + Öhlins Smart EC rozeti;
 *   orta kırmızı yamuk GEAR; sağ Lap Chrono + Yatış + THR/BRK; altta kademeli çubuklu P/T/W/EB/QS.
 * - STREET: 3B metalik kadran + iç-boş çevre ibresi.
 */
internal fun DrawScope.drawHondaFirebladeOemCluster(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val mode = hondaModeFor(ctx.subMode, ctx.subModeIndex)
    drawTftOpticalBackdrop(Color(0xFF0A0E16), Color(0xFF05070B), HRC_BLUE, w, h)

    // Gömülü üst HRC vizör + 5 fiziksel yuvarlak shift-LED
    drawRoundRect(Color(0xFF030508), Offset(w * 0.30f, h * 0.008f), Size(w * 0.40f, h * 0.056f), CornerRadius(6f, 6f))
    for (i in 0 until 5) {
        val lx = w * 0.36f + i * (w * 0.07f)
        val lit = ctx.rpmRatio >= 0.72f + i * 0.055f
        val ledColor = when {
            i == 4 -> HRC_RED
            i >= 2 -> HRC_GOLD
            else -> Color.White
        }
        drawPhysicalShiftLed(lx, h * 0.036f, h * 0.015f, lit, ledColor)
    }

    drawRect(HRC_RED, Offset(w * 0.045f, h * 0.014f), Size(w * 0.04f, h * 0.006f))
    drawRect(HRC_BLUE, Offset(w * 0.088f, h * 0.014f), Size(w * 0.04f, h * 0.006f))
    gText("HRC · ${mode.name}", w * 0.045f, h * 0.068f, h * 0.030f, HRC_RED, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.032f, HRC_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    if (mode == HondaFirebladeMode.CIRCUIT) {
        val segs = 48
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
                !lit -> Color(0xFF1D2432)
                inRed -> HRC_RED
                norm >= 0.78f -> HRC_GOLD
                else -> HRC_INK
            }
            drawRect(col, Offset(barStart + i * stepX, topY - barH), Size((stepX * 0.78f).coerceAtLeast(2f), barH))
        }
        drawRect(HRC_BLUE, Offset(barStart, h * 0.305f), Size(barSpan, h * 0.005f))

        val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(8, 16)
        var k = 0
        while (k <= maxK) {
            val r = (k / maxK.toFloat()).coerceIn(0f, 1f)
            val arch = sin(r * PI * 0.75).toFloat()
            gText(k.toString(), barStart + r * (barSpan - stepX), h * (0.285f - arch * 0.115f) + h * 0.034f, h * 0.025f, if (r >= ctx.redlineRatio) HRC_RED else HRC_DIM, Paint.Align.CENTER, ctx.type.digits, true)
            k += if (maxK > 12) 2 else 1
        }

        drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.340f, h * 0.565f, h * 0.220f, HRC_INK, HRC_DIM, ctx.type.digits, Paint.Align.RIGHT, italic = true)
        drawBeveledModule(w * 0.045f, h * 0.620f, w * 0.310f, h * 0.088f, cornerPx = 4f, accentTop = HRC_GOLD)
        val suspTitle = when {
            ctx.spec.skinId.contains("cbr1000rrr_sp") -> "ÖHLINS SMART EC 2.0"
            ctx.spec.skinId.contains("cbr600rr") -> "SHOWA BPF · HRC"
            else -> "SHOWA BPF · SC77"
        }
        val suspMode = if (ctx.spec.skinId.contains("cbr1000rrr_sp")) "A1 · TRACK" else ctx.subMode.uppercase().ifBlank { "TRACK" }
        gText(suspTitle, w * 0.062f, h * 0.656f, h * 0.020f, HRC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(suspMode, w * 0.338f, h * 0.684f, h * 0.028f, HRC_GOLD, Paint.Align.RIGHT, ctx.type.digits, true)

        val gx = w * 0.420f
        val gy = h * 0.380f
        val gw = w * 0.145f
        val gh = h * 0.320f
        val slant = w * 0.016f
        val gPath = Path().apply {
            moveTo(gx + slant, gy); lineTo(gx + gw + slant, gy); lineTo(gx + gw, gy + gh); lineTo(gx, gy + gh); close()
        }
        drawPath(gPath, Brush.verticalGradient(listOf(Color(0xFF171E2C), Color(0xFF0A0E16)), gy, gy + gh))
        drawPath(gPath, if (ctx.isNeutral) Color(0xFF16E07B) else HRC_RED, style = Stroke(width = 3.5f))
        gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString(), gx + gw * 0.52f, gy + gh * 0.78f, h * 0.20f, if (ctx.isNeutral) Color(0xFF16E07B) else HRC_INK, Paint.Align.CENTER, ctx.type.digits, true, italic = true)

        val rx = w * 0.620f
        val rw = w * 0.335f
        drawBeveledModule(rx, h * 0.370f, rw, h * 0.338f, accentTop = HRC_BLUE)
        drawMotorcycleLeanSilhouette(rx + rw * 0.20f, h * 0.500f, h * 0.100f, t.leanAngleDeg.toFloat(), HRC_RED, HRC_DIM)
        gText("LAP 01  01'44\"12", rx + rw * 0.40f, h * 0.445f, h * 0.029f, HRC_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}° · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", rx + rw * 0.40f, h * 0.515f, h * 0.025f, HRC_GOLD, Paint.Align.LEFT, ctx.type.digits, true)
        // THR / BRK yatay mikro-barlar
        gText("THR", rx + rw * 0.40f, h * 0.590f, h * 0.020f, HRC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        drawRect(Color(0xFF1B2432), Offset(rx + rw * 0.54f, h * 0.570f), Size(rw * 0.40f, h * 0.022f))
        drawRect(HRC_BLUE, Offset(rx + rw * 0.54f, h * 0.570f), Size(rw * 0.40f * ctx.rpmRatio.coerceIn(0f, 1f), h * 0.022f))
        gText("BRK", rx + rw * 0.40f, h * 0.650f, h * 0.020f, HRC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        val brk = ((-t.longitudinalG).coerceAtLeast(0.0) / 1.2).toFloat().coerceIn(0f, 1f)
        drawRect(Color(0xFF1B2432), Offset(rx + rw * 0.54f, h * 0.630f), Size(rw * 0.40f, h * 0.022f))
        drawRect(HRC_RED, Offset(rx + rw * 0.54f, h * 0.630f), Size(rw * 0.40f * brk, h * 0.022f))
    } else {
        val cx = w * 0.48f
        val cy = h * 0.44f
        val r = min(w * 0.21f, h * 0.32f)
        val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 16)
        drawMetallicDialBezel(cx, cy, r * 1.07f, r * 0.085f, Color(0xFFB8C6D8))
        drawRecessedDialFace(cx, cy, r * 0.985f, Color(0xFF18202C))
        drawTickRing(cx, cy, r * 0.89f, 135f, 270f, maxK, 2, HRC_INK, ctx.redlineRatio, ctx.u, true, ctx.type.digits, r * 0.12f) {
            if (it % 2 == 0) it.toString() else ""
        }
        drawHollowPerimeterNeedle(cx, cy, r * 0.54f, r * 0.90f, 135f + 270f * ctx.rpmRatio.coerceIn(0f, 1f), HRC_RED, r * 0.028f, HRC_RED)
        drawGearBadge(ctx, cx, cy, r * 0.42f, HRC_BLUE, HRC_INK, ctx.type.digits)
        drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.21f, h * 0.50f, h * 0.20f, HRC_INK, HRC_DIM, ctx.type.digits, Paint.Align.RIGHT, italic = true)
        drawBeveledModule(w * 0.74f, h * 0.24f, w * 0.215f, h * 0.44f, accentTop = HRC_BLUE)
        gText("RANGE ${ctx.formatRange()}", w * 0.76f, h * 0.42f, h * 0.028f, HRC_GOLD, Paint.Align.LEFT, ctx.type.digits, true)
        gText("TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", w * 0.76f, h * 0.52f, h * 0.028f, HRC_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    }

    // Alt HRC Elektronik Şeridi: MODE 1 + kademeli çubuk göstergeli P/T/W/EB/QS
    drawBeveledModule(w * 0.045f, h * 0.755f, w * 0.140f, h * 0.125f, cornerPx = 4f, accentTop = HRC_RED, border = HRC_RED.copy(alpha = 0.7f))
    gText("MODE", w * 0.062f, h * 0.798f, h * 0.022f, HRC_DIM, Paint.Align.LEFT, ctx.type.label, true)
    gText("1", w * 0.165f, h * 0.855f, h * 0.056f, HRC_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    val hrcCells = listOf(
        Triple("P", 1, 5),
        Triple("T", 3, 9),
        Triple("W", 1, 3),
        Triple("EB", 2, 3),
        Triple("QS", 1, 3),
    )
    val startCellX = w * 0.195f
    val cellGap = 6f
    val cellW = (w * 0.760f - cellGap * (hrcCells.size - 1)) / hrcCells.size
    hrcCells.forEachIndexed { idx, (kName, lvl, maxLvl) ->
        val px = startCellX + idx * (cellW + cellGap)
        val alert = (kName == "T" && t.isTcLampFlashing()) || (kName == "W" && t.wheelieAngleDeg > 5.0)
        drawBeveledModule(px, h * 0.755f, cellW, h * 0.125f, cornerPx = 4f, accentTop = if (alert) HRC_GOLD else HRC_BLUE, border = if (alert) HRC_GOLD else Color(0xFF283242))
        gText(kName, px + cellW * 0.12f, h * 0.805f, h * 0.026f, HRC_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(lvl.toString(), px + cellW * 0.14f, h * 0.862f, h * 0.040f, if (alert) HRC_GOLD else HRC_INK, Paint.Align.LEFT, ctx.type.digits, true)
        drawSteppedLevelBars(px + cellW * 0.56f, h * 0.774f, cellW * 0.34f, h * 0.088f, lvl, maxLvl, if (alert) HRC_GOLD else HRC_BLUE)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

/**
 * 1:1 Kawasaki Ninja ZX-10R / Z H2 / Ninja H2 4.3" TFT Kokpit Renderlayıcı.
 * İmzalı 45°-dirsekli Kawasaki kılıç devir şeridi + H2 için dereceli 3B BOOST kadranı / ZX-10R için WorldSBK pist telemetrisi.
 */
internal fun DrawScope.drawKawasakiRaceBoostOemCluster(ctx: GaugeContext, supercharged: Boolean) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    drawTftOpticalBackdrop(Color(0xFF070C09), Color(0xFF040605), KRT_EMERALD, w, h)

    val skin = ctx.spec.skinId
    val isBimota = skin.contains("bimota")
    if (isBimota) {
        drawRect(Color(0xFF009246), Offset(w * 0.045f, h * 0.020f), Size(w * 0.036f, h * 0.008f))
        drawRect(Color.White, Offset(w * 0.081f, h * 0.020f), Size(w * 0.036f, h * 0.008f))
        drawRect(KRT_RED, Offset(w * 0.117f, h * 0.020f), Size(w * 0.036f, h * 0.008f))
    }
    val title = when {
        isBimota -> "BIMOTA TESI H2 · CARBON"
        skin.contains("z_h2") -> "Z H2 · SUPERCHARGED"
        supercharged -> "NINJA H2 · SUPERCHARGED"
        skin.contains("zx4rr") -> "ZX-4RR · 18K"
        skin.contains("zx6r") -> "ZX-6R · KRT"
        else -> "ZX-10R · KRT"
    }
    gText("$title · ${ctx.subMode.uppercase()}", w * 0.045f, h * 0.068f, h * 0.028f, if (isBimota) Color.White else KRT_EMERALD, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), w * 0.955f, h * 0.068f, h * 0.032f, KRT_INK, Paint.Align.RIGHT, ctx.type.digits, true)

    // Kawasaki imza 45°-dirsekli açılı kılıç devir şeridi
    val segs = 44
    val startX = w * 0.045f
    val spanX = w * 0.910f
    val segW = spanX / segs
    val slant = w * 0.009f
    for (i in 0 until segs) {
        val ratio = i.toFloat() / (segs - 1)
        val climb = (ratio / 0.32f).coerceIn(0f, 1f)
        val barTop = h * (0.265f - climb * 0.115f)
        val barH = h * (0.045f + climb * 0.032f)
        val x0 = startX + i * segW
        val lit = ctx.rpmRatio >= ratio
        val inRed = ratio >= ctx.redlineRatio
        val col = when {
            !lit && inRed -> KRT_RED.copy(alpha = 0.25f)
            !lit -> Color(0xFF1A251E)
            inRed -> KRT_RED
            ratio >= 0.72f -> KRT_AMBER
            else -> KRT_GREEN
        }
        val path = Path().apply {
            moveTo(x0 + slant, barTop); lineTo(x0 + segW * 0.78f + slant, barTop)
            lineTo(x0 + segW * 0.78f, barTop + barH); lineTo(x0, barTop + barH); close()
        }
        drawPath(path, col)
    }

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(10, 18)
    var k = 0
    while (k <= maxK) {
        val r = (k / maxK.toFloat()).coerceIn(0f, 1f)
        val climb = (r / 0.32f).coerceIn(0f, 1f)
        val yNum = h * (0.265f - climb * 0.115f) + h * (0.045f + climb * 0.032f) + h * 0.030f
        gText(k.toString(), startX + r * (spanX - segW), yNum, h * 0.023f, if (r >= ctx.redlineRatio) KRT_RED else KRT_DIM, Paint.Align.CENTER, ctx.type.digits, true)
        k += 2
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.285f, h * 0.590f, h * 0.230f, KRT_INK, KRT_DIM, ctx.type.digits, Paint.Align.RIGHT, italic = true)

    val gx = w * 0.355f
    val gy = h * 0.395f
    val gw = w * 0.135f
    val gh = h * 0.300f
    drawBeveledModule(gx, gy, gw, gh, cornerPx = 6f, accentTop = if (ctx.isNeutral) KRT_EMERALD else KRT_GREEN, border = if (ctx.isNeutral) KRT_EMERALD else KRT_GREEN)
    gText("GEAR", gx + gw * 0.5f, gy + gh * 0.16f, h * 0.024f, KRT_DIM, Paint.Align.CENTER, ctx.type.label, true)
    gText(if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString(), gx + gw * 0.5f, gy + gh * 0.80f, h * 0.19f, if (ctx.isNeutral) KRT_EMERALD else KRT_INK, Paint.Align.CENTER, ctx.type.digits, true, italic = true)

    val rx = w * 0.545f
    val rw = w * 0.410f
    drawBeveledModule(rx, h * 0.365f, rw, h * 0.350f, cornerPx = 6f, accentTop = KRT_EMERALD, border = KRT_EMERALD.copy(alpha = 0.55f))
    if (supercharged) {
        val boostBar = ((ctx.rpmRatio * 1.15f + (t.wheelieAngleDeg / 50.0).toFloat()) * 1.1f).coerceIn(0f, 1.25f)
        val bCx = rx + rw * 0.28f
        val bCy = h * 0.540f
        val bR = h * 0.135f
        drawMetallicDialBezel(bCx, bCy, bR * 1.08f, bR * 0.09f, KRT_EMERALD)
        drawRecessedDialFace(bCx, bCy, bR * 0.99f, Color(0xFF0E1813))
        drawTickRing(bCx, bCy, bR * 0.88f, 135f, 270f, 6, 1, KRT_INK, 0.80f, ctx.u, false, ctx.type.digits, bR * 0.10f) { "" }
        val boostNorm = (boostBar / 1.25f).coerceIn(0f, 1f)
        drawArc(KRT_EMERALD, 135f, 270f * boostNorm, false, Offset(bCx - bR * 0.72f, bCy - bR * 0.72f), Size(bR * 1.44f, bR * 1.44f), style = Stroke(bR * 0.11f))
        drawTaperedNeedle(bCx, bCy, bR * 0.72f, bR * 0.16f, bR * 0.03f, 135f + 270f * boostNorm, KRT_GREEN, KRT_EMERALD)
        gText("BOOST", bCx, bCy + bR * 0.56f, h * 0.022f, KRT_GREEN, Paint.Align.CENTER, ctx.type.label, true)

        gText("BOOST PRESSURE", rx + rw * 0.54f, h * 0.440f, h * 0.024f, KRT_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText("+${"%.2f".format(boostBar)} BAR", rx + rw * 0.54f, h * 0.515f, h * 0.042f, KRT_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("INTAKE ${formatTemp(t.coolantTempCelsius - 28.0, ctx.useFahrenheit)}", rx + rw * 0.54f, h * 0.595f, h * 0.025f, KRT_EMERALD, Paint.Align.LEFT, ctx.type.digits, true)
        gText("COOL ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", rx + rw * 0.54f, h * 0.655f, h * 0.025f, KRT_DIM, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        // ZX-10R WorldSBK Pist Yatış Ölçeği & Lap Kronometresi
        gText("LAP 01  01'39\"14", rx + rw * 0.08f, h * 0.435f, h * 0.036f, KRT_INK, Paint.Align.LEFT, ctx.type.digits, true)
        gText("BEST    01'38\"62", rx + rw * 0.08f, h * 0.495f, h * 0.026f, KRT_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
        // L 55° .. R 55° yatay banka ölçeği
        val scaleY = h * 0.585f
        val sLeft = rx + rw * 0.12f
        val sW = rw * 0.76f
        drawRect(Color(0xFF1A251E), Offset(sLeft, scaleY), Size(sW, h * 0.022f))
        val bankNorm = ((t.leanAngleDeg.toFloat().coerceIn(-55f, 55f) + 55f) / 110f)
        drawCircle(KRT_GREEN, h * 0.016f, Offset(sLeft + sW * bankNorm, scaleY + h * 0.011f))
        gText("L", rx + rw * 0.06f, scaleY + h * 0.020f, h * 0.022f, KRT_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText("R", rx + rw * 0.94f, scaleY + h * 0.020f, h * 0.022f, KRT_DIM, Paint.Align.RIGHT, ctx.type.label, true)
        gText("BANK ${abs(t.leanAngleDeg).roundToInt()}° · TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", rx + rw * 0.50f, h * 0.675f, h * 0.024f, KRT_INK, Paint.Align.CENTER, ctx.type.digits, true)
    }

    val kawaItems = listOf("POWER" to "FULL", "KTRC" to if (t.isTcLampFlashing()) "ACT" else "1", "KEBC" to "LIGHT", "KLCM" to "OFF", "KQS" to if (t.isQuickshifterActive()) "SHFT" else "ON")
    val kw = (w * 0.91f - 6f * 4) / 5f
    kawaItems.forEachIndexed { idx, (kName, vStr) ->
        val kx = w * 0.045f + idx * (kw + 6f)
        val active = vStr == "ACT" || vStr == "SHFT"
        drawBeveledModule(kx, h * 0.765f, kw, h * 0.115f, cornerPx = 4f, accentTop = if (active) KRT_AMBER else KRT_EMERALD, border = if (active) KRT_AMBER else Color(0xFF223027))
        gText(kName, kx + kw * 0.12f, h * 0.840f, h * 0.025f, KRT_DIM, Paint.Align.LEFT, ctx.type.label, true)
        gText(vStr, kx + kw * 0.88f, h * 0.844f, h * 0.032f, if (active) KRT_AMBER else KRT_EMERALD, Paint.Align.RIGHT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
