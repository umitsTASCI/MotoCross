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
    drawLcdGhostGrid(left, top, w, h, fg)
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
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.92f, Color(0xFF0A0D12))

    // Üst yarı-ay monokrom LCD yay + dev hız
    drawSegmentedArc(cx, cy, r * 0.78f, 190f, 160f, 24, rpmRatio, r * 0.085f, Color.White, Color(0xFF1D2430), redRatio, RL_RED)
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
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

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
            !lit && f >= redRatio -> RL_RED.copy(alpha = 0.20f)
            !lit -> Color(0xFF1A222D)
            f >= redRatio -> RL_RED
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
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)
    drawBeveledModule(ctx.w * 0.05f, ctx.h * 0.06f, ctx.w * 0.90f, ctx.h * 0.80f, cornerPx = 12f, accentTop = accent, border = accent.copy(alpha = 0.5f), fillTop = Color(0xFF0E141E), fillBot = Color(0xFF06090D))

    val segs = 36
    val barX0 = ctx.w * 0.09f
    val step = (ctx.w * 0.82f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= redRatio) RL_RED else accent) else Color(0xFF1D2733)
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
 * 11) YAMAHA LCD AİLESİ — MT-07 Alt Yatay Bar / MT-09 Asimetrik / R25-R3-R15-R7 M1 LCD
 * ===================================================================================== */
internal fun DrawScope.drawYamahaM1NegativeLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.07f
    val top = ctx.h * 0.07f
    val w = ctx.w * 0.86f
    val h = ctx.h * 0.78f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)
    val skin = exact.skinId
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    when {
        // MT-07 Klasik (2014–2022): İkonik ALT YATAY devir barı + sol FUEL sütunu + merkez hız + sağ GEAR
        skin.contains("mt07_classic") -> {
            gText("MT-07 · ${clusterClockText(ctx.clock24h)}", left + w * 0.50f, top + h * 0.11f, u * 1.45f, accent, Paint.Align.CENTER, ctx.type.label, true)
            // Sol dikey yakıt sütunu
            gText("F", left + w * 0.10f, top + h * 0.22f, u * 1.2f, fg, Paint.Align.CENTER, ctx.type.label, true)
            drawSteppedLevelBars(left + w * 0.06f, top + h * 0.26f, w * 0.08f, h * 0.36f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, fg)
            gText("E", left + w * 0.10f, top + h * 0.67f, u * 1.2f, RL_AMBER, Paint.Align.CENTER, ctx.type.label, true)

            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.44f, top + h * 0.50f, u * 13.5f, fg, accent, ctx.type.digits)
            drawGearPod(left + w * 0.80f, top + h * 0.42f, u * 9.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), left + w * 0.80f, top + h * 0.64f, u * 1.5f, fg, Paint.Align.CENTER, ctx.type.digits, true)

            // Alt tam genişlikte MT-07 yatay devir barı
            val segs = 36
            val step = (w * 0.88f) / segs
            val bx0 = left + w * 0.06f
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val lit = ctx.rpmRatio >= f
                val col = if (lit) (if (f >= redRatio) RL_RED else fg) else fg.copy(alpha = 0.15f)
                drawRect(col, Offset(bx0 + i * step, top + h * 0.76f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.11f))
            }
            val maxK = exact.tachMaxK.coerceIn(8, 12)
            for (k in 2..maxK step 2) {
                val f = (k / maxK.toFloat()).coerceIn(0f, 1f)
                gText("$k", bx0 + w * 0.88f * f, top + h * 0.94f, u * 1.2f, if (f >= redRatio) RL_RED else fg.copy(alpha = 0.78f), Paint.Align.CENTER, ctx.type.digits, true)
            }
        }

        // MT-09 Gen 1/2: Asimetrik sağ-ağır blok, sol dikey FUEL, sağ D-MODE (STD/A/B) + TCS + GEAR
        skin.contains("mt09_gen1") -> {
            drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.36f, ctx, exact)
            val segs = 32
            val step = (w * 0.84f) / segs
            val bx0 = left + w * 0.08f
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val lit = ctx.rpmRatio >= f
                val col = if (lit) (if (f >= redRatio) RL_RED else fg) else fg.copy(alpha = 0.16f)
                drawRect(col, Offset(bx0 + i * step, top + h * 0.14f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.12f))
            }
            drawSteppedLevelBars(left + w * 0.07f, top + h * 0.34f, w * 0.065f, h * 0.42f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
            gText("FUEL", left + w * 0.10f, top + h * 0.82f, u * 1.15f, accent, Paint.Align.CENTER, ctx.type.label, true)

            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.42f, top + h * 0.64f, u * 13.0f, fg, accent, ctx.type.digits)
            drawGearPod(left + w * 0.71f, top + h * 0.52f, u * 8.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            gText("D-MODE A", left + w * 0.88f, top + h * 0.44f, u * 1.4f, accent, Paint.Align.CENTER, ctx.type.label, true)
            gText("TCS 1", left + w * 0.88f, top + h * 0.56f, u * 1.35f, RL_AMBER, Paint.Align.CENTER, ctx.type.label, true)
            gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), left + w * 0.88f, top + h * 0.68f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
            gText("ODO ${ctx.formatOdometer()} · TRIP ${ctx.formatTrip()}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)
        }

        // YZF-R25 / R3 Gen 2 / R15 V4 / MT-03 / MT-25 / MT-15 / R7 / Tracer 7: M1 Yükselen Basamaklı Numaralı Bar
        else -> {
            drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.40f, ctx, exact)
            val segs = 36
            val step = (w * 0.88f) / segs
            val bx0 = left + w * 0.06f
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val lit = ctx.rpmRatio >= f
                val col = if (lit) (if (f >= redRatio) RL_RED else fg) else fg.copy(alpha = 0.14f)
                val bH = h * (0.08f + 0.09f * f)
                drawRect(col, Offset(bx0 + i * step, top + h * 0.30f - bH), Size((step * 0.70f).coerceAtLeast(3f), bH))
            }
            val maxK = exact.tachMaxK.coerceIn(10, 15)
            for (k in 2..maxK step 2) {
                val f = k.toFloat() / maxK
                gText("$k", bx0 + w * 0.88f * f, top + h * 0.36f, u * 1.2f, if (f >= redRatio) RL_RED else fg.copy(alpha = 0.72f), Paint.Align.CENTER, ctx.type.digits, true)
            }
            // Sol FUEL + TEMP dikey barları
            drawSteppedLevelBars(left + w * 0.06f, top + h * 0.44f, w * 0.055f, h * 0.32f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
            val tempLvl = (((t.coolantTempCelsius - 45.0) / 75.0).coerceIn(0.0, 1.0) * 6.0).roundToInt()
            drawSteppedLevelBars(left + w * 0.14f, top + h * 0.44f, w * 0.055f, h * 0.32f, tempLvl, 6, RL_AMBER)
            gText("F   T", left + w * 0.125f, top + h * 0.81f, u * 1.15f, fg.copy(alpha = 0.75f), Paint.Align.CENTER, ctx.type.label, true)

            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.45f, top + h * 0.68f, u * 12.8f, fg, accent, ctx.type.digits, italic = skin.contains("r7") || skin.contains("r15"))
            drawGearPod(left + w * 0.73f, top + h * 0.60f, u * 9.0f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            val badge = when {
                skin.contains("r15") -> if (ctx.rpmRatio >= 0.56f) "VVA ON" else "TRACK"
                skin.contains("r7") -> "QS READY"
                else -> exact.modeTag
            }
            gText(badge, left + w * 0.89f, top + h * 0.56f, u * 1.35f, accent, Paint.Align.CENTER, ctx.type.label, true)
            gText("ODO ${ctx.formatOdometer()} · TRIP ${ctx.formatTrip()} · ${clusterClockText(ctx.clock24h)}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg.copy(alpha = 0.88f), Paint.Align.CENTER, ctx.type.digits, true)
        }
    }
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 12) HONDA INVERTED SPORT LCD — CBR250RR MC51 (16k Hokey) & CB650R/CB500/CB300R/CB125R/NC750X
 * ===================================================================================== */
internal fun DrawScope.drawHondaInvertedSportLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.06f
    val top = ctx.h * 0.07f
    val w = ctx.w * 0.88f
    val h = ctx.h * 0.78f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)
    val isMc51 = exact.skinId.contains("cbr250rr")
    val isNc750 = exact.skinId.contains("nc750")
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.38f, ctx, exact)

    val segs = if (isMc51) 36 else 32
    val step = (w * 0.88f) / segs
    val bx0 = left + w * 0.06f
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= redRatio) RL_RED else accent) else fg.copy(alpha = 0.14f)
        val yBar = if (isMc51) top + h * (0.28f - 0.13f * kotlin.math.min(1f, f * 1.8f)) else top + h * 0.15f
        val barH = if (isMc51) h * (0.09f + 0.05f * f) else h * 0.12f
        drawRect(col, Offset(bx0 + i * step, yBar), Size((step * 0.72f).coerceAtLeast(3f), barH))
    }
    val maxK = exact.tachMaxK.coerceIn(8, 16)
    val kStep = 2
    for (k in 2..maxK step kStep) {
        val f = k.toFloat() / maxK
        gText("$k", bx0 + w * 0.88f * f, top + h * 0.34f, u * 1.15f, if (f >= redRatio) RL_RED else fg.copy(alpha = 0.72f), Paint.Align.CENTER, ctx.type.digits, true)
    }

    // Sol dikey yakıt barı
    drawSteppedLevelBars(left + w * 0.06f, top + h * 0.42f, w * 0.055f, h * 0.36f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
    gText("FUEL", left + w * 0.088f, top + h * 0.83f, u * 1.1f, accent, Paint.Align.CENTER, ctx.type.label, true)

    val hondaBadge = when {
        isMc51 -> "SPORT+ · LAP 01:42.8"
        isNc750 -> "DCT · S2 · HSTC"
        exact.skinId.contains("cbr650r") -> "${exact.brandEmblem} · HSTC"
        else -> "${exact.brandEmblem} · ${exact.modeTag}"
    }
    gText(hondaBadge, left + w * 0.17f, top + h * 0.46f, u * 1.35f, if (isMc51) RL_AMBER else accent, Paint.Align.LEFT, ctx.type.label, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.45f, top + h * 0.70f, u * 12.2f, fg, accent, ctx.type.digits, italic = isMc51)
    drawGearPod(left + w * 0.79f, top + h * 0.59f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    gText("REV ${ctx.mappedRpm.roundToInt()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ${clusterClockText(ctx.clock24h)}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 13) KAWASAKI EXACT LCD — ZX-10R LED Kemer / Z900-Z400 C-Halka / Ninja 125 & KLR 650
 * ===================================================================================== */
internal fun DrawScope.drawKawasakiExactLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val skin = exact.skinId
    val accent = Color(exact.lcdAccentHex)
    val lime = Color(0xFF4ADE80)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    when {
        // ZX-10R (2011–2020): Üstte kıvrımlı FİZİKSEL YEŞİL-SARI-KIRMIZI LED KEMERİ + Altta yarış LCD
        skin.contains("zx10r_led_arch") -> {
            // Kıvrımlı fiziksel LED kemeri (22 parça)
            val archSegs = 22
            for (i in 0 until archSegs) {
                val f = i.toFloat() / (archSegs - 1)
                val x = ctx.w * (0.10f + 0.80f * f)
                val y = ctx.h * (0.21f - 0.12f * kotlin.math.sin(f * kotlin.math.PI).toFloat())
                val lit = ctx.rpmRatio >= f
                val col = when {
                    !lit -> Color(0xFF1A232D)
                    f >= redRatio -> RL_RED
                    f >= redRatio * 0.72f -> RL_AMBER
                    else -> lime
                }
                drawRoundRect(col, Offset(x - 10f, y), Size(20f, ctx.h * 0.065f), CornerRadius(4f, 4f))
            }
            // Alt gömülü yarış LCD kutusu
            val left = ctx.w * 0.09f
            val top = ctx.h * 0.30f
            val w = ctx.w * 0.82f
            val h = ctx.h * 0.55f
            val fg = drawLcdGlassModule(left, top, w, h, exact, 10f)
            gText("KTRC 3 · POWER F · KLCM", left + w * 0.06f, top + h * 0.17f, u * 1.45f, lime, Paint.Align.LEFT, ctx.type.label, true)
            gText("LAP 01:41.2", left + w * 0.94f, top + h * 0.17f, u * 1.4f, RL_AMBER, Paint.Align.RIGHT, ctx.type.digits, true)
            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.38f, top + h * 0.68f, u * 12.2f, fg, lime, ctx.type.digits, italic = true)
            drawGearPod(left + w * 0.72f, top + h * 0.58f, u * 9.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.91f, u * 1.35f, fg.copy(alpha = 0.86f), Paint.Align.CENTER, ctx.type.digits, true)
        }

        // Z900 (2017–2019) & Z400: İkonik C-Şekilli Dairesel Negatif LCD Devir Halkası + Merkez Vites
        skin.contains("c_ring") || skin.contains("z400") -> {
            val left = ctx.w * 0.06f
            val top = ctx.h * 0.07f
            val w = ctx.w * 0.88f
            val h = ctx.h * 0.78f
            val fg = drawLcdGlassModule(left, top, w, h, exact, 14f)
            val cx = left + w * 0.34f
            val cy = top + h * 0.50f
            val r = min(h * 0.39f, w * 0.25f)
            drawSegmentedArc(cx, cy, r, 130f, 250f, 30, ctx.rpmRatio, r * 0.16f, lime, fg.copy(alpha = 0.16f), redRatio, RL_RED)
            drawGearPod(cx, cy, r * 0.52f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText("x1000 RPM", cx, cy + r * 0.74f, u * 1.15f, fg.copy(alpha = 0.72f), Paint.Align.CENTER, ctx.type.label, true)

            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.74f, top + h * 0.45f, u * 12.0f, fg, lime, ctx.type.digits)
            if (ctx.rpmRatio < 0.45f) {
                gText("ECO", left + w * 0.74f, top + h * 0.18f, u * 1.6f, lime, Paint.Align.CENTER, ctx.type.label, true)
            }
            drawLinearBar(left + w * 0.58f, top + h * 0.64f, w * 0.32f, h * 0.06f, t.fuelLevelRatio, lime, fg.copy(alpha = 0.16f), redlineRatio = 1.1f)
            gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", left + w * 0.74f, top + h * 0.84f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }

        // Ninja 125 / KLR 650: Yükselen Kawasaki negatif LCD + ECO rozeti + sol yakıt
        else -> {
            val left = ctx.w * 0.07f
            val top = ctx.h * 0.08f
            val w = ctx.w * 0.86f
            val h = ctx.h * 0.77f
            val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
            drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.36f, ctx, exact)
            val segs = 30
            val step = (w * 0.86f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val lit = ctx.rpmRatio >= f
                val col = if (lit) (if (f >= redRatio) RL_RED else lime) else fg.copy(alpha = 0.16f)
                drawRect(col, Offset(left + w * 0.07f + i * step, top + h * (0.27f - 0.09f * f)), Size((step * 0.72f).coerceAtLeast(3f), h * 0.13f))
            }
            drawSteppedLevelBars(left + w * 0.07f, top + h * 0.45f, w * 0.055f, h * 0.32f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, lime)
            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.41f, top + h * 0.68f, u * 12.2f, fg, lime, ctx.type.digits)
            drawGearPod(left + w * 0.70f, top + h * 0.58f, u * 9.0f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText(if (ctx.rpmRatio < 0.45f) "ECO" else exact.modeTag, left + w * 0.87f, top + h * 0.54f, u * 1.5f, lime, Paint.Align.CENTER, ctx.type.label, true)
            gText("${exact.brandEmblem} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.90f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }
    }
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 14) SUZUKI EXACT LCD — GSX-R1000R L7 (10-Kademeli MTCS) & Katana / SV650 / GSX250R / DR-Z4S
 * ===================================================================================== */
internal fun DrawScope.drawSuzukiExactLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.06f
    val top = ctx.h * 0.07f
    val w = ctx.w * 0.88f
    val h = ctx.h * 0.78f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 10f)
    val accent = Color(exact.lcdAccentHex)
    val isGsxrL7 = exact.skinId.contains("gsxr1000r_l7")
    val isKatana = exact.skinId.contains("katana")
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.40f, ctx, exact)

    val segs = 36
    val step = (w * 0.88f) / segs
    val bx0 = left + w * 0.06f
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = if (lit) (if (f >= redRatio) RL_RED else accent) else fg.copy(alpha = 0.14f)
        drawRect(col, Offset(bx0 + i * step, top + h * 0.15f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.12f))
    }
    val maxK = exact.tachMaxK.coerceIn(10, 16)
    for (k in 3..maxK step 3) {
        val f = k.toFloat() / maxK
        gText("$k", bx0 + w * 0.88f * f, top + h * 0.33f, u * 1.15f, if (f >= redRatio) RL_RED else fg.copy(alpha = 0.72f), Paint.Align.CENTER, ctx.type.digits, true)
    }

    if (isGsxrL7) {
        // GSX-R1000R L7: Sol 10-seviyeli MTCS çekiş barı + S-DMS A + QS + LAP
        gText("MTCS 3", left + w * 0.11f, top + h * 0.44f, u * 1.3f, accent, Paint.Align.CENTER, ctx.type.label, true)
        drawSteppedLevelBars(left + w * 0.065f, top + h * 0.47f, w * 0.09f, h * 0.30f, 3, 10, accent)
        gText("S-DMS A · QS", left + w * 0.21f, top + h * 0.47f, u * 1.35f, RL_AMBER, Paint.Align.LEFT, ctx.type.label, true)
        drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.46f, top + h * 0.70f, u * 12.6f, fg, accent, ctx.type.digits, italic = true)
        drawGearPod(left + w * 0.78f, top + h * 0.59f, u * 10.2f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    } else {
        drawSteppedLevelBars(left + w * 0.06f, top + h * 0.44f, w * 0.055f, h * 0.32f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
        val tempLvl = (((t.coolantTempCelsius - 45.0) / 75.0).coerceIn(0.0, 1.0) * 6.0).roundToInt()
        drawSteppedLevelBars(left + w * 0.135f, top + h * 0.44f, w * 0.055f, h * 0.32f, tempLvl, 6, RL_AMBER)
        gText(if (isKatana) "KATANA · S-DMS A · TC 2" else "${exact.brandEmblem} · ${exact.modeTag}", left + w * 0.23f, top + h * 0.46f, u * 1.35f, accent, Paint.Align.LEFT, ctx.type.label, true)
        drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.46f, top + h * 0.70f, u * 12.2f, fg, accent, ctx.type.digits)
        drawGearPod(left + w * 0.79f, top + h * 0.59f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    }
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 15) EURO EXACT LCD — Ducati Digitek / KTM Gen1 Turuncu / KTM 250 Koyu / BMW G310 / MV MVICS
 * ===================================================================================== */
internal fun DrawScope.drawEuroExactLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.07f
    val top = ctx.h * 0.07f
    val w = ctx.w * 0.86f
    val h = ctx.h * 0.78f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 10f)
    val accent = Color(exact.lcdAccentHex)
    val skin = exact.skinId
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.36f, ctx, exact)

    when {
        // Ducati 1098/1198/899/Monster 696 Digitek Corse: Kavisli MotoGP LCD devir yayı + model-özgü üst rozet
        skin.contains("ducati") -> {
            val segs = 34
            val step = (w * 0.86f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val yArc = top + h * (0.28f - 0.13f * kotlin.math.sin(f * kotlin.math.PI * 0.78).toFloat())
                val col = if (ctx.rpmRatio >= f) (if (f >= redRatio) RL_RED else fg) else fg.copy(alpha = 0.16f)
                drawRect(col, Offset(left + w * 0.07f + i * step, yArc), Size((step * 0.72f).coerceAtLeast(3f), h * 0.10f))
            }
            val ducBadge = if (skin.contains("monster_696")) "MONSTER 696 · DIGITEK · OIL" else "DTC 3 · DQS · LAP 01:44.6"
            gText(ducBadge, left + w * 0.08f, top + h * 0.45f, u * 1.35f, accent, Paint.Align.LEFT, ctx.type.label, true)
            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.38f, top + h * 0.70f, u * 12.6f, fg, accent, ctx.type.digits, italic = true)
            drawGearPod(left + w * 0.74f, top + h * 0.59f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            gText("${exact.brandEmblem} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }

        // KTM Duke Gen 1 Turuncu Monokrom LCD: Sol FUEL sütunu + Sağ TEMP sütunu + Alt READY TO RACE
        skin.contains("ktm_duke_gen1") -> {
            val segs = 30
            val step = (w * 0.76f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val col = if (ctx.rpmRatio >= f) fg else fg.copy(alpha = 0.16f)
                drawRect(col, Offset(left + w * 0.12f + i * step, top + h * (0.24f - 0.08f * f)), Size((step * 0.72f).coerceAtLeast(3f), h * 0.11f))
            }
            // Sol dikey FUEL, Sağ dikey TEMP
            drawSteppedLevelBars(left + w * 0.05f, top + h * 0.34f, w * 0.055f, h * 0.40f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, fg)
            val tempLvl = (((t.coolantTempCelsius - 45.0) / 75.0).coerceIn(0.0, 1.0) * 6.0).roundToInt()
            drawSteppedLevelBars(left + w * 0.895f, top + h * 0.34f, w * 0.055f, h * 0.40f, tempLvl, 6, fg)
            gText("F", left + w * 0.077f, top + h * 0.80f, u * 1.2f, fg, Paint.Align.CENTER, ctx.type.label, true)
            gText("T", left + w * 0.922f, top + h * 0.80f, u * 1.2f, fg, Paint.Align.CENTER, ctx.type.label, true)
            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.42f, top + h * 0.64f, u * 12.6f, fg, fg, ctx.type.digits)
            drawGearPod(left + w * 0.72f, top + h * 0.56f, u * 8.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText("READY TO RACE · ODO ${ctx.formatOdometer()} · ${clusterClockText(ctx.clock24h)}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }

        // MV Agusta F4 RR / Brutale 800 RR / F3 800: MVICS + TC 1–8 sütunu
        skin.contains("mv_agusta") -> {
            val segs = 32
            val step = (w * 0.86f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val col = if (ctx.rpmRatio >= f) (if (f >= redRatio) RL_RED else fg) else fg.copy(alpha = 0.16f)
                val bH = h * (0.08f + 0.07f * f)
                drawRect(col, Offset(left + w * 0.07f + i * step, top + h * 0.30f - bH), Size((step * 0.72f).coerceAtLeast(3f), bH))
            }
            gText("MVICS · SPORT", left + w * 0.08f, top + h * 0.46f, u * 1.4f, accent, Paint.Align.LEFT, ctx.type.label, true)
            gText("TC 3/8", left + w * 0.08f, top + h * 0.56f, u * 1.25f, fg, Paint.Align.LEFT, ctx.type.label, true)
            drawSteppedLevelBars(left + w * 0.08f, top + h * 0.60f, w * 0.10f, h * 0.22f, 3, 8, accent)
            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.45f, top + h * 0.69f, u * 12.6f, fg, accent, ctx.type.digits, italic = true)
            drawGearPod(left + w * 0.78f, top + h * 0.59f, u * 9.2f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText("${exact.brandEmblem} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }

        // BMW G310R/GS & KTM 250 Duke/Adv/RC 125-200: Sağ eğimli/yatay bar + sol yakıt + büyük hız + sağ vites
        else -> {
            val isKtmDark = skin.contains("ktm_")
            val segs = 28
            val step = (w * 0.86f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val lit = ctx.rpmRatio >= f
                val col = if (lit) (if (f >= redRatio) RL_RED else if (isKtmDark) accent else fg) else fg.copy(alpha = 0.16f)
                val yB = if (isKtmDark) top + h * (0.26f - 0.09f * f) else top + h * 0.16f
                drawRect(col, Offset(left + w * 0.07f + i * step, yB), Size((step * 0.72f).coerceAtLeast(3f), h * 0.12f))
            }
            drawSteppedLevelBars(left + w * 0.07f, top + h * 0.43f, w * 0.055f, h * 0.34f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
            drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.42f, top + h * 0.68f, u * 12.4f, fg, accent, ctx.type.digits)
            drawGearPod(left + w * 0.71f, top + h * 0.58f, u * 8.8f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText(exact.modeTag, left + w * 0.88f, top + h * 0.53f, u * 1.3f, accent, Paint.Align.CENTER, ctx.type.label, true)
            gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), left + w * 0.88f, top + h * 0.66f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
            gText("${exact.brandEmblem} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.92f, u * 1.35f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }
    }
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 16) SINGLE ROUND NEGATIVE LCD — Çakışmasız Merkez Hız + Alt Vites (Rebel/Bolt/XSR/Svartpilen/Scrambler)
 * ===================================================================================== */
internal fun DrawScope.drawSingleRoundNegativeLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val cx = ctx.w * 0.50f
    val cy = ctx.h * 0.46f
    val r = min(ctx.h * 0.40f, ctx.w * 0.29f)
    val accent = Color(exact.lcdAccentHex)
    val fg = Color(exact.lcdFgHex)
    val bg = Color(exact.lcdBgHex)
    val tachlessCruiser = exact.skinId.contains("rebel") || exact.skinId.contains("bolt") || exact.skinId.contains("avenger")
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawExactBezel(cx, cy, r, exact.bezel, accent)
    drawRecessedDialFace(cx, cy, r * 0.92f, bg)
    if (!tachlessCruiser) {
        drawSegmentedArc(cx, cy, r * 0.79f, 145f, 250f, 30, ctx.rpmRatio, r * 0.085f, accent, fg.copy(alpha = 0.16f), redRatio, RL_RED)
    } else {
        drawCircle(accent.copy(alpha = 0.24f), r * 0.82f, Offset(cx, cy), style = Stroke(2f))
    }

    // 3 haneli hızda sıfır çakışma: Üstte marka, ortada hız, altta vites + yatay yakıt barı
    gText(exact.brandEmblem, cx, cy - r * 0.42f, r * 0.105f, accent, Paint.Align.CENTER, ctx.type.label, true)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.02f, r * 0.38f, fg, accent, ctx.type.digits)
    drawGearPod(cx, cy + r * 0.30f, r * 0.22f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
    drawLinearBar(cx - r * 0.34f, cy + r * 0.48f, r * 0.68f, r * 0.065f, t.fuelLevelRatio, accent, fg.copy(alpha = 0.18f), redlineRatio = 1.1f)
    gText("ODO ${ctx.formatOdometer()} · ${clusterClockText(ctx.clock24h)}", cx, cy + r * 0.65f, r * 0.095f, fg.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)

    if (exact.hasDualTankLcd) {
        val tkFg = drawExactLcdInset(ctx.w * 0.32f, ctx.h * 0.86f, ctx.w * 0.36f, ctx.h * 0.08f, exact, 6f)
        gText("TANK CONSOLE · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · TRIP ${ctx.formatTrip()}", ctx.w * 0.50f, ctx.h * 0.91f, u * 1.15f, tkFg, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 17) COMPACT SPORT LCD — Dominar Çift Ekran / TVS SmartXonnect / Hero X-TBT / Global 125–500
 * ===================================================================================== */
internal fun DrawScope.drawCompactSportLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val hasTank = exact.hasDualTankLcd
    val left = ctx.w * 0.07f
    val top = ctx.h * 0.06f
    val w = ctx.w * 0.86f
    val h = if (hasTank) ctx.h * 0.64f else ctx.h * 0.78f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 12f)
    val accent = Color(exact.lcdAccentHex)
    val skin = exact.skinId
    val isTvs = skin.contains("tvs_")
    val isHero = skin.contains("hero_")
    val isRaider = skin.contains("raider")
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    drawExactShiftHardware(ctx.w * 0.50f, top + h * 0.06f, w * 0.34f, ctx, exact)
    val segs = 28
    val step = (w * 0.86f) / segs
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val lit = ctx.rpmRatio >= f
        val col = when {
            !lit -> fg.copy(alpha = 0.16f)
            f >= redRatio -> RL_RED
            isRaider && f >= 0.55f -> Color(0xFFFFB020)
            isRaider -> Color(0xFF00E5FF)
            else -> accent
        }
        drawRect(col, Offset(left + w * 0.07f + i * step, top + h * 0.16f), Size((step * 0.72f).coerceAtLeast(3f), h * 0.12f))
    }

    drawSteppedLevelBars(left + w * 0.07f, top + h * 0.38f, w * 0.055f, h * 0.36f, (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6), 6, accent)
    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.40f, top + h * 0.66f, min(h * 0.32f, u * 12.0f), fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.67f, top + h * 0.56f, min(h * 0.24f, u * 8.6f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)

    // Marka-özgü sağ telemetri sütunu
    when {
        isTvs -> {
            gText("SPORT MODE", left + w * 0.86f, top + h * 0.45f, u * 1.3f, accent, Paint.Align.CENTER, ctx.type.label, true)
            gText("0-60  3.9s", left + w * 0.86f, top + h * 0.58f, u * 1.35f, RL_AMBER, Paint.Align.CENTER, ctx.type.digits, true)
            gText("SMARTXONNECT", left + w * 0.86f, top + h * 0.70f, u * 1.05f, fg.copy(alpha = 0.78f), Paint.Align.CENTER, ctx.type.label, true)
        }
        isHero -> {
            gText("↑ TBT NAV", left + w * 0.86f, top + h * 0.45f, u * 1.3f, Color(0xFF00D4FF), Paint.Align.CENTER, ctx.type.label, true)
            gText(if (ctx.rpmRatio < 0.45f) "ECO" else "PWR", left + w * 0.86f, top + h * 0.58f, u * 1.45f, accent, Paint.Align.CENTER, ctx.type.label, true)
            gText("${exact.displacementCc} cc", left + w * 0.86f, top + h * 0.70f, u * 1.2f, fg, Paint.Align.CENTER, ctx.type.digits, true)
        }
        else -> {
            gText(exact.modeTag, left + w * 0.86f, top + h * 0.47f, u * 1.25f, accent, Paint.Align.CENTER, ctx.type.label, true)
            gText("${exact.displacementCc} cc", left + w * 0.86f, top + h * 0.60f, u * 1.45f, fg, Paint.Align.CENTER, ctx.type.digits, true)
            gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", left + w * 0.86f, top + h * 0.72f, u * 1.25f, fg.copy(alpha = 0.84f), Paint.Align.CENTER, ctx.type.digits, true)
        }
    }
    gText("${exact.brandEmblem} · ODO ${ctx.formatOdometer()} · ${clusterClockText(ctx.clock24h)}", left + w * 0.50f, top + h * 0.90f, u * 1.3f, fg, Paint.Align.CENTER, ctx.type.digits, true)

    // Bajaj Dominar 400 / 250 İkonik İkinci Depo Ekranı (Tank Console)
    if (hasTank) {
        val tkTop = top + h + ctx.h * 0.025f
        val tkH = ctx.h * 0.13f
        val tkFg = drawExactLcdInset(ctx.w * 0.24f, tkTop, ctx.w * 0.52f, tkH, exact, 10f)
        gText("TANK LCD · GEAR ${ctx.gearText} · ${clusterClockText(ctx.clock24h)} · TRIP ${ctx.formatTrip()}", ctx.w * 0.50f, tkTop + tkH * 0.62f, u * 1.35f, tkFg, Paint.Align.CENTER, ctx.type.digits, true)
    }
    drawStatusRail(ctx, RailStyle.LCD)
}

/* =====================================================================================
 * 18) ENDURO / SUPERMOTO MINIMAL LCD — Yan Fiziksel LED'li (EXC / 690 / 701 / CRF-L / KLX / Beta)
 * ===================================================================================== */
internal fun DrawScope.drawEnduroCompMinimalLcd(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val left = ctx.w * 0.15f
    val top = ctx.h * 0.10f
    val w = ctx.w * 0.70f
    val h = ctx.h * 0.74f
    val fg = drawLcdGlassModule(left, top, w, h, exact, 14f)
    val accent = Color(exact.lcdAccentHex)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    // Sol ve sağ fiziksel enduro ikaz LED sütunları (FI / N / HI / ABS-TC)
    drawPhysicalShiftLed(ctx.w * 0.085f, ctx.h * 0.28f, u * 1.55f, ctx.isNeutral, RL_GREEN)
    gText("N", ctx.w * 0.085f, ctx.h * 0.36f, u * 1.15f, RL_GREEN, Paint.Align.CENTER, ctx.type.label, true)
    drawPhysicalShiftLed(ctx.w * 0.085f, ctx.h * 0.54f, u * 1.55f, t.coolantTempCelsius > 102.0, RL_AMBER)
    gText("FI", ctx.w * 0.085f, ctx.h * 0.62f, u * 1.15f, RL_AMBER, Paint.Align.CENTER, ctx.type.label, true)
    drawPhysicalShiftLed(ctx.w * 0.915f, ctx.h * 0.28f, u * 1.55f, ctx.rpmRatio >= redRatio, RL_RED)
    gText("REV", ctx.w * 0.915f, ctx.h * 0.36f, u * 1.1f, RL_RED, Paint.Align.CENTER, ctx.type.label, true)
    drawPhysicalShiftLed(ctx.w * 0.915f, ctx.h * 0.54f, u * 1.55f, t.isTcLampFlashing(), Color(0xFF00D4FF))
    gText("ABS", ctx.w * 0.915f, ctx.h * 0.62f, u * 1.1f, Color(0xFF00D4FF), Paint.Align.CENTER, ctx.type.label, true)

    gText("${exact.brandEmblem} · ${exact.modeTag}", left + w * 0.07f, top + h * 0.13f, u * 1.4f, accent, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), left + w * 0.93f, top + h * 0.13f, u * 1.4f, fg, Paint.Align.RIGHT, ctx.type.digits, true)

    // Dual-sport & supermoto (690/701/CRF300L) için ince üst mikro devir şeridi
    drawLinearBar(left + w * 0.07f, top + h * 0.20f, w * 0.86f, h * 0.055f, ctx.rpmRatio, fg, fg.copy(alpha = 0.16f), redlineRatio = redRatio)

    drawSpeed(ctx.speedValue, ctx.speedUnit, left + w * 0.44f, top + h * 0.60f, u * 14.0f, fg, accent, ctx.type.digits)
    drawGearPod(left + w * 0.81f, top + h * 0.54f, u * 8.2f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
    val hrs = String.format(java.util.Locale.US, "%.1f HRS", (ctx.rideTimeSeconds / 3600.0).coerceAtLeast(12.4))
    gText("$hrs · TRIP ${ctx.formatTrip()} · ODO ${ctx.formatOdometer()}", left + w * 0.50f, top + h * 0.88f, u * 1.45f, fg.copy(alpha = 0.9f), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.LCD)
}
