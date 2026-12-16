package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/* =====================================================================================
 *  1) BMW R1300GS / R1300GS ADV / F900GS / F850GS & R1250RT 10.25" SPLIT TFT
 * ===================================================================================== */
internal fun DrawScope.drawBmwPanoramicGsRtTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val isRtTourer = exact.skinId.contains("r1250rt")
    val gsGold = Color(0xFFD4AF37)
    val bmwCyan = Color(0xFF00B8FF)
    val accent = if (isRtTourer) bmwCyan else gsGold
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    if (isRtTourer) {
        // R 1250 RT 10.25" Ultra-Geniş Bölünmüş Touring TFT: Sol Spor Kadran + Sağ Entegre Medya/Nav/TPMS Kartı
        val leftX = ctx.w * 0.03f
        val leftW = ctx.w * 0.52f
        val topY = ctx.h * 0.06f
        val bodyH = ctx.h * 0.80f
        drawBeveledModule(leftX, topY, leftW, bodyH, cornerPx = 12f, accentTop = bmwCyan, border = Color(0xFF283444), fillTop = Color(0xFF0E151F), fillBot = Color(0xFF06090E))

        val cx = leftX + leftW * 0.48f
        val cy = topY + bodyH * 0.49f
        val r = min(leftW * 0.38f, bodyH * 0.37f)
        drawSegmentedArc(cx, cy, r, 145f, 240f, 28, rpmRatio, r * 0.14f, bmwCyan, Color(0xFF1A2330), redRatio, RL_RED)
        drawHollowPerimeterNeedle(cx, cy, r * 0.62f, r * 0.90f, 145f + 240f * rpmRatio, Color.White, 4.5f, bmwCyan)
        drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy - r * 0.02f, r * 0.44f, Color.White, bmwCyan, ctx.type.digits)
        drawGearPod(cx, cy + r * 0.46f, r * 0.25f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
        gText("HEATED GRIP 2 · SEAT 1 · ESA ROAD", leftX + leftW * 0.50f, topY + bodyH * 0.91f, u * 1.15f, bmwCyan, Paint.Align.CENTER, ctx.type.label, true)

        // Sağ Bölünmüş Nav / Radar / TPMS Touring Ekranı
        val rightX = ctx.w * 0.57f
        val rightW = ctx.w * 0.40f
        drawBeveledModule(rightX, topY, rightW, bodyH, cornerPx = 12f, accentTop = Color(0xFF38BDF8), border = Color(0xFF283444), fillTop = Color(0xFF111A26), fillBot = Color(0xFF070C12))
        gText("BMW MOTORRAD · R 1250 RT 10.25\"", rightX + rightW * 0.07f, topY + bodyH * 0.10f, u * 1.25f, bmwCyan, Paint.Align.LEFT, ctx.type.label, true)
        drawRadarHighwayGraphic(rightX + rightW * 0.08f, topY + bodyH * 0.16f, rightW * 0.84f, bodyH * 0.34f, 3, bmwCyan, t.isTcLampFlashing(), false)
        listOf(
            "RDC ÖN / ARKA" to "2.5 / 2.9 BAR",
            "ACC TAKİP" to "ORTA MESAFE",
            "MENZİL / YAKIT" to "${ctx.formatRange()} (${(t.fuelLevelRatio * 100f).roundToInt()}%)",
            "TOPLAM ODO" to ctx.formatOdometer(),
        ).forEachIndexed { idx, (k, v) ->
            val y = topY + bodyH * (0.58f + idx * 0.09f)
            gText(k, rightX + rightW * 0.07f, y, u * 1.15f, Color(0xFF94A3B8), Paint.Align.LEFT, ctx.type.label, true)
            gText(v, rightX + rightW * 0.93f, y, u * 1.28f, Color.White, Paint.Align.RIGHT, ctx.type.digits, true)
        }
    } else {
        // R1300GS / GS Adv / F900GS / F850GS 6.5" Connectivity GS Sport/Enduro TFT
        drawBeveledModule(ctx.w * 0.04f, ctx.h * 0.05f, ctx.w * 0.92f, ctx.h * 0.82f, cornerPx = 12f, accentTop = accent, border = Color(0xFF2E3846), fillTop = Color(0xFF10161E), fillBot = Color(0xFF06090D))
        gText("${exact.brandEmblem} · ${exact.modeTag}", ctx.w * 0.08f, ctx.h * 0.12f, u * 1.45f, accent, Paint.Align.LEFT, ctx.type.label, true)
        gText(clusterClockText(ctx.clock24h), ctx.w * 0.92f, ctx.h * 0.12f, u * 1.35f, Color.White, Paint.Align.RIGHT, ctx.type.digits, true)

        // Sol GS Kavisli Devir Bandı
        val segs = 32
        val bx0 = ctx.w * 0.08f
        val step = (ctx.w * 0.48f) / segs
        for (i in 0 until segs) {
            val f = i.toFloat() / (segs - 1)
            val yArch = ctx.h * (0.31f - 0.12f * kotlin.math.sin(f * kotlin.math.PI * 0.65).toFloat())
            val col = when {
                rpmRatio < f && f >= redRatio -> RL_RED.copy(alpha = 0.22f)
                rpmRatio < f -> Color(0xFF1E2632)
                f >= redRatio -> RL_RED
                else -> Color.White
            }
            drawRect(col, Offset(bx0 + i * step, yArch), Size((step * 0.72f).coerceAtLeast(3f), ctx.h * 0.085f))
        }
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.28f, ctx.h * 0.62f, u * 13.0f, Color.White, accent, ctx.type.digits)
        drawGearPod(ctx.w * 0.51f, ctx.h * 0.56f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)

        // Sağ GS Enduro Pro / Radar / Yatış & DTC Telemetri Kulesi
        val rx = ctx.w * 0.63f
        val rw = ctx.w * 0.29f
        drawBeveledModule(rx, ctx.h * 0.18f, rw, ctx.h * 0.56f, cornerPx = 8f, accentTop = accent, border = Color(0xFF283240), fillTop = Color(0xFF131B24), fillBot = Color(0xFF0A0E14))
        gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}°", rx + rw * 0.10f, ctx.h * 0.26f, u * 1.35f, Color.White, Paint.Align.LEFT, ctx.type.digits, true)
        drawSteppedLevelBars(rx + rw * 0.10f, ctx.h * 0.30f, rw * 0.35f, ctx.h * 0.14f, (abs(t.leanAngleDeg) / 9f).roundToInt().coerceIn(0, 6), 6, accent)
        gText("ESA AUTO · RDC OK", rx + rw * 0.10f, ctx.h * 0.52f, u * 1.15f, bmwCyan, Paint.Align.LEFT, ctx.type.label, true)
        gText("RDC 2.5 / 2.9 BAR", rx + rw * 0.10f, ctx.h * 0.61f, u * 1.2f, Color(0xFFDCE4EE), Paint.Align.LEFT, ctx.type.digits, true)
        gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", rx + rw * 0.10f, ctx.h * 0.70f, u * 1.15f, accent, Paint.Align.LEFT, ctx.type.digits, true)

        drawAutomotiveTelltaleStrip(ctx.w * 0.50f, ctx.h * 0.81f, ctx.w * 0.36f, ctx)
    }
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  2) DUCATI DIAVEL V4 / SCRAMBLER 800 / PANIGALE V2 / MONSTER / SUPERSPORT 950
 * ===================================================================================== */
internal fun DrawScope.drawDucatiCircularRingBespokeTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val ducatiRed = Color(0xFFFF1E27)
    val skin = exact.skinId
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    when {
        skin.contains("scrambler") -> {
            // Scrambler 800 Next-Gen 4.3" Pop TFT: Asimetrik sol sarı-camgöbeği yay + sağ kompakt kart
            val yellow = Color(0xFFFFD000)
            val cyan = Color(0xFF00E5FF)
            drawBeveledModule(ctx.w * 0.06f, ctx.h * 0.07f, ctx.w * 0.88f, ctx.h * 0.78f, cornerPx = 18f, accentTop = yellow, border = Color(0xFF2B3544), fillTop = Color(0xFF10141C), fillBot = Color(0xFF06080C))
            val cx = ctx.w * 0.34f
            val cy = ctx.h * 0.47f
            val r = min(ctx.h * 0.34f, ctx.w * 0.22f)
            drawSegmentedArc(cx, cy, r, 145f, 250f, 28, rpmRatio, r * 0.15f, yellow, Color(0xFF1E2530), redRatio, ducatiRed)
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.05f, r * 0.46f, Color.White, yellow, ctx.type.digits)
            drawGearPod(ctx.w * 0.66f, ctx.h * 0.38f, u * 9.0f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
            gText("SCRAMBLER NEXT-GEN · ROAD", ctx.w * 0.66f, ctx.h * 0.18f, u * 1.3f, cyan, Paint.Align.CENTER, ctx.type.label, true)
            gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.66f, ctx.h * 0.64f, u * 1.3f, Color.White, Paint.Align.CENTER, ctx.type.digits, true)
            gText("ODO ${ctx.formatOdometer()} · ${clusterClockText(ctx.clock24h)}", ctx.w * 0.66f, ctx.h * 0.76f, u * 1.2f, yellow, Paint.Align.CENTER, ctx.type.digits, true)
        }

        skin.contains("diavel") -> {
            // Diavel V4 5" İkiz Kanatlı Power Cruiser TFT + DPL Launch + 2-Silindir Eco Deaktivasyon
            drawBeveledModule(ctx.w * 0.04f, ctx.h * 0.05f, ctx.w * 0.92f, ctx.h * 0.82f, cornerPx = 16f, accentTop = ducatiRed, border = Color(0xFF333B48), fillTop = Color(0xFF11141B), fillBot = Color(0xFF06070B))
            val cx = ctx.w * 0.50f
            val cy = ctx.h * 0.45f
            val r = min(ctx.h * 0.35f, ctx.w * 0.24f)
            drawSegmentedArc(cx, cy, r, 145f, 250f, 34, rpmRatio, r * 0.13f, Color.White, Color(0xFF1F2733), redRatio, ducatiRed)
            drawHollowPerimeterNeedle(cx, cy, r * 0.60f, r * 0.90f, 145f + 250f * rpmRatio, ducatiRed, 5.0f)
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.02f, r * 0.44f, Color.White, ducatiRed, ctx.type.digits, italic = true)
            drawGearPod(cx, cy + r * 0.48f, r * 0.26f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)

            // Sol Kanat: DPL / Rear Cyl Deact
            gText("SPORT V4 · DPL", ctx.w * 0.08f, ctx.h * 0.24f, u * 1.35f, ducatiRed, Paint.Align.LEFT, ctx.type.label, true)
            gText(if (rpmRatio < 0.38f) "2-CYL ECO ON" else "4-CYL FULL POWER", ctx.w * 0.08f, ctx.h * 0.35f, u * 1.2f, if (rpmRatio < 0.38f) RL_GREEN else Color(0xFF38BDF8), Paint.Align.LEFT, ctx.type.label, true)
            gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°", ctx.w * 0.08f, ctx.h * 0.50f, u * 1.45f, Color.White, Paint.Align.LEFT, ctx.type.digits, true)

            // Sağ Kanat: Ducati Elektronik Matrisi
            listOf("DTC 2", "DWC 2", "DQS UP/DN", "CRUISE").forEachIndexed { idx, tag ->
                gText(tag, ctx.w * 0.92f, ctx.h * (0.24f + idx * 0.11f), u * 1.28f, if (idx == 0) ducatiRed else Color(0xFFD6DFEA), Paint.Align.RIGHT, ctx.type.label, true)
            }
            gText("FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · TEMP ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", cx, ctx.h * 0.82f, u * 1.25f, Color(0xFFCBD5E1), Paint.Align.CENTER, ctx.type.digits, true)
        }

        else -> {
            // Panigale V2 / Streetfighter V2 / Monster 937-821-1200 / Supersport 950 — İtalyan Dairesel Halka TFT + İçi Boş İbre
            drawBeveledModule(ctx.w * 0.04f, ctx.h * 0.05f, ctx.w * 0.92f, ctx.h * 0.82f, cornerPx = 14f, accentTop = ducatiRed, border = Color(0xFF2F3744), fillTop = Color(0xFF0F131A), fillBot = Color(0xFF06070B))
            // Sol üst Ducati Tricolore şerit
            drawRect(Color(0xFF009246), Offset(ctx.w * 0.07f, ctx.h * 0.09f), Size(u * 2.2f, u * 0.7f))
            drawRect(Color.White, Offset(ctx.w * 0.07f + u * 2.2f, ctx.h * 0.09f), Size(u * 2.2f, u * 0.7f))
            drawRect(ducatiRed, Offset(ctx.w * 0.07f + u * 4.4f, ctx.h * 0.09f), Size(u * 2.2f, u * 0.7f))
            gText("${exact.brandEmblem} · ${exact.modeTag}", ctx.w * 0.17f, ctx.h * 0.115f, u * 1.25f, Color.White, Paint.Align.LEFT, ctx.type.label, true)

            val cx = ctx.w * 0.36f
            val cy = ctx.h * 0.49f
            val r = min(ctx.h * 0.35f, ctx.w * 0.24f)
            drawSegmentedArc(cx, cy, r, 140f, 255f, 32, rpmRatio, r * 0.13f, Color.White, Color(0xFF1F2733), redRatio, ducatiRed)
            drawHollowPerimeterNeedle(cx, cy, r * 0.60f, r * 0.90f, 140f + 255f * rpmRatio, ducatiRed, 5.2f)
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.06f, r * 0.45f, Color.White, ducatiRed, ctx.type.digits, italic = true)

            // Sağda yamuk Vites + 5 Ducati Elektronik Hapı
            drawGearPod(ctx.w * 0.69f, ctx.h * 0.34f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            listOf("DTC  2", "DWC  2", "EBC  2", "DQS  UP/DN", "ABS  CRN").forEachIndexed { idx, tag ->
                val py = ctx.h * (0.48f + idx * 0.068f)
                drawBeveledModule(ctx.w * 0.63f, py, ctx.w * 0.28f, ctx.h * 0.056f, cornerPx = 4f, accentTop = if (idx == 0) ducatiRed else Color(0xFF475569), border = Color(0xFF283240), fillTop = Color(0xFF141B24), fillBot = Color(0xFF0A0E14))
                gText(tag, ctx.w * 0.77f, py + ctx.h * 0.039f, u * 1.15f, if (idx == 0) ducatiRed else Color(0xFFE2E8F0), Paint.Align.CENTER, ctx.type.label, true)
            }
            gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", ctx.w * 0.36f, ctx.h * 0.82f, u * 1.25f, Color(0xFFCBD5E1), Paint.Align.CENTER, ctx.type.digits, true)
        }
    }
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  3) APRILIA TUAREG 660 — 5" DİKEY A-PRC OFF-ROAD RALLY KULESİ TFT
 * ===================================================================================== */
internal fun DrawScope.drawApriliaTuareg660RallyTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val apriliaRed = Color(0xFFFF1E27)
    val aprYellow = Color(0xFFFFC107)
    val tw = min(ctx.w * 0.56f, ctx.h * 0.78f)
    val th = ctx.h * 0.82f
    val left = ctx.w * 0.50f - tw * 0.5f
    val top = ctx.h * 0.05f

    drawBeveledModule(left, top, tw, th, cornerPx = 14f, accentTop = apriliaRed, border = Color(0xFF2D3746), fillTop = Color(0xFF0E131B), fillBot = Color(0xFF06080C))
    gText("APRILIA TUAREG 660", left + tw * 0.07f, top + th * 0.08f, u * 1.35f, apriliaRed, Paint.Align.LEFT, ctx.type.label, true)
    gText("OFF-ROAD · ${clusterClockText(ctx.clock24h)}", left + tw * 0.93f, top + th * 0.08f, u * 1.25f, aprYellow, Paint.Align.RIGHT, ctx.type.label, true)

    // Yatay basamaklı Tuareg devir barı
    val segs = 28
    val step = (tw * 0.86f) / segs
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)
    for (i in 0 until segs) {
        val f = i.toFloat() / (segs - 1)
        val col = if (ctx.rpmRatio >= f) (if (f >= redRatio) apriliaRed else Color.White) else Color(0xFF1F2733)
        drawRect(col, Offset(left + tw * 0.07f + i * step, top + th * 0.13f), Size((step * 0.72f).coerceAtLeast(3f), th * 0.09f))
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, left + tw * 0.38f, top + th * 0.45f, u * 12.2f, Color.White, apriliaRed, ctx.type.digits)
    drawGearPod(left + tw * 0.76f, top + th * 0.39f, min(tw * 0.22f, u * 8.6f), ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)

    // 4-Kanallı A-PRC Off-Road Matrisi (AEM / AEB / ATC / ABS REAR OFF)
    listOf("AEM 2", "AEB 1", "ATC 2", "ABS R-OFF").forEachIndexed { idx, tag ->
        val colW = tw * 0.20f
        val xBox = left + tw * 0.07f + idx * (tw * 0.22f)
        val yBox = top + th * 0.57f
        drawBeveledModule(xBox, yBox, colW, th * 0.15f, cornerPx = 4f, accentTop = if (idx == 3) apriliaRed else aprYellow, border = Color(0xFF283240), fillTop = Color(0xFF131A24), fillBot = Color(0xFF0A0E14))
        gText(tag, xBox + colW * 0.5f, yBox + th * 0.095f, u * 1.08f, Color.White, Paint.Align.CENTER, ctx.type.label, true)
    }

    gText("TRIP ${ctx.formatTrip()} · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", left + tw * 0.50f, top + th * 0.88f, u * 1.25f, Color(0xFFD6DFEA), Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  4) GLOBAL SPORT / ADV BESPOKE RENDERER — Benelli, QJMotor, Voge, Zontes, Hero Xpulse
 * ===================================================================================== */
internal fun DrawScope.drawGlobalBrandBespokeTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val skin = exact.skinId
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)

    when {
        // VOGE 525DSX — 7" Adventure Radar TFT (BSD + TPMS + Navigasyon Bölümü)
        skin.contains("voge_525dsx") -> {
            val amber = Color(0xFFFFB020)
            val cyan = Color(0xFF38BDF8)
            drawBeveledModule(ctx.w * 0.04f, ctx.h * 0.05f, ctx.w * 0.92f, ctx.h * 0.82f, cornerPx = 12f, accentTop = amber, border = Color(0xFF2B3544), fillTop = Color(0xFF0F151E), fillBot = Color(0xFF06090D))
            gText("VOGE 525DSX · OFFROAD RADAR", ctx.w * 0.08f, ctx.h * 0.12f, u * 1.35f, amber, Paint.Align.LEFT, ctx.type.label, true)
            val segs = 30
            val step = (ctx.w * 0.52f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val col = if (rpmRatio >= f) (if (f >= redRatio) RL_RED else amber) else Color(0xFF1D2532)
                drawRect(col, Offset(ctx.w * 0.08f + i * step, ctx.h * 0.17f), Size((step * 0.72f).coerceAtLeast(3f), ctx.h * 0.08f))
            }
            drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.25f, ctx.h * 0.56f, u * 12.2f, Color.White, amber, ctx.type.digits)
            drawGearPod(ctx.w * 0.48f, ctx.h * 0.51f, u * 8.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            drawRadarHighwayGraphic(ctx.w * 0.62f, ctx.h * 0.18f, ctx.w * 0.30f, ctx.h * 0.36f, 3, cyan, t.isTcLampFlashing(), false)
            gText("TPMS 2.4 / 2.8 BAR · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", ctx.w * 0.77f, ctx.h * 0.66f, u * 1.2f, Color.White, Paint.Align.CENTER, ctx.type.digits, true)
            gText("ODO ${ctx.formatOdometer()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.28f, ctx.h * 0.80f, u * 1.25f, Color(0xFFCBD5E1), Paint.Align.CENTER, ctx.type.digits, true)
        }

        // HERO XPULSE 210 — 4.2" Rally Adventure TFT + Turn Master
        skin.contains("hero_xpulse_210") -> {
            val cyan = Color(0xFF00E5FF)
            val red = Color(0xFFFF2A3C)
            drawBeveledModule(ctx.w * 0.10f, ctx.h * 0.06f, ctx.w * 0.80f, ctx.h * 0.80f, cornerPx = 14f, accentTop = cyan, border = Color(0xFF283444), fillTop = Color(0xFF0D141D), fillBot = Color(0xFF06090D))
            gText("HERO XPULSE 210 · RALLY ABS", ctx.w * 0.15f, ctx.h * 0.13f, u * 1.35f, cyan, Paint.Align.LEFT, ctx.type.label, true)
            val segs = 28
            val step = (ctx.w * 0.70f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val col = if (rpmRatio >= f) (if (f >= redRatio) red else cyan) else Color(0xFF1C2532)
                drawRect(col, Offset(ctx.w * 0.15f + i * step, ctx.h * 0.18f), Size((step * 0.72f).coerceAtLeast(3f), ctx.h * 0.09f))
            }
            drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.38f, ctx.h * 0.56f, u * 12.2f, Color.White, cyan, ctx.type.digits)
            drawGearPod(ctx.w * 0.64f, ctx.h * 0.49f, u * 8.6f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            gText("TRIP ${ctx.formatTrip()} · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", ctx.w * 0.50f, ctx.h * 0.79f, u * 1.3f, Color.White, Paint.Align.CENTER, ctx.type.digits, true)
        }

        // ZONTES 703F / 310R — Altıgen Çerçeveli Simetrik Kıskaç Pincer TFT + TPMS
        skin.contains("zontes") -> {
            val zCyan = Color(0xFF00D4FF)
            val zGold = Color(0xFFF59E0B)
            drawBeveledModule(ctx.w * 0.05f, ctx.h * 0.05f, ctx.w * 0.90f, ctx.h * 0.82f, cornerPx = 10f, accentTop = zCyan, border = zCyan.copy(alpha = 0.5f), fillTop = Color(0xFF0B111A), fillBot = Color(0xFF05070B))
            val cx = ctx.w * 0.50f
            val cy = ctx.h * 0.48f
            val r = min(ctx.h * 0.36f, ctx.w * 0.25f)
            drawSegmentedArc(cx, cy, r, 130f, 110f, 14, rpmRatio, r * 0.13f, zCyan, Color(0xFF1C2532), redRatio, RL_RED)
            // Sağ kıskaç kanadı: alttan (50°) yukarıya (-60°) simetrik yükseliş
            val rSegs = 14
            val rStep = -110f / rSegs
            val rFill = kotlin.math.round(rpmRatio * rSegs).toInt()
            for (i in 0 until rSegs) {
                val frac = (i + 0.5f) / rSegs
                val inRed = frac >= redRatio
                val col = when {
                    i < rFill && inRed -> RL_RED
                    i < rFill -> zGold
                    inRed -> RL_RED.copy(alpha = 0.24f)
                    else -> Color(0xFF1C2532)
                }
                drawArc(
                    color = col,
                    startAngle = 50f + i * rStep,
                    sweepAngle = rStep + 1.3f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = r * 0.13f, cap = androidx.compose.ui.graphics.StrokeCap.Butt),
                )
            }
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy - r * 0.04f, r * 0.44f, Color.White, zCyan, ctx.type.digits)
            drawGearPod(cx, cy + r * 0.46f, r * 0.25f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText("${exact.brandEmblem} · ${exact.modeTag}", ctx.w * 0.09f, ctx.h * 0.14f, u * 1.3f, zCyan, Paint.Align.LEFT, ctx.type.label, true)
            gText("TPMS 2.4 / 2.8 BAR", ctx.w * 0.91f, ctx.h * 0.14f, u * 1.25f, zGold, Paint.Align.RIGHT, ctx.type.digits, true)
            gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}% · ODO ${ctx.formatOdometer()}", cx, ctx.h * 0.82f, u * 1.25f, Color(0xFFD6DFEA), Paint.Align.CENTER, ctx.type.digits, true)
        }

        // QJMOTOR SRK 800 / 400 — İkiz Halka Siber-Sport TFT + TPMS
        skin.contains("qjmotor") -> {
            val qRed = Color(0xFFFF2A3C)
            val qCyan = Color(0xFF38BDF8)
            drawBeveledModule(ctx.w * 0.05f, ctx.h * 0.05f, ctx.w * 0.90f, ctx.h * 0.82f, cornerPx = 14f, accentTop = qRed, border = Color(0xFF2D3746), fillTop = Color(0xFF0E131B), fillBot = Color(0xFF05070B))
            val cx = ctx.w * 0.36f
            val cy = ctx.h * 0.48f
            val r = min(ctx.h * 0.34f, ctx.w * 0.23f)
            drawSegmentedArc(cx, cy, r, 145f, 250f, 30, rpmRatio, r * 0.14f, qCyan, Color(0xFF1D2632), redRatio, qRed)
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.04f, r * 0.44f, Color.White, qCyan, ctx.type.digits)
            drawGearPod(ctx.w * 0.69f, ctx.h * 0.40f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.HEX)
            gText("${exact.brandEmblem} · ${exact.modeTag}", ctx.w * 0.69f, ctx.h * 0.18f, u * 1.35f, qRed, Paint.Align.CENTER, ctx.type.label, true)
            gText("TPMS 2.5 / 2.9 BAR · FUEL ${(t.fuelLevelRatio * 100f).roundToInt()}%", ctx.w * 0.69f, ctx.h * 0.66f, u * 1.2f, Color.White, Paint.Align.CENTER, ctx.type.digits, true)
            gText("ODO ${ctx.formatOdometer()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.69f, ctx.h * 0.77f, u * 1.2f, qCyan, Paint.Align.CENTER, ctx.type.digits, true)
        }

        // BENELLI TNT 600i / 752S / 502C & VOGE RR 525 — İtalyan Tricolore / Pist Yaylı Çift Bölge TFT
        else -> {
            val green = Color(0xFF10B981)
            val red = Color(0xFFFF2A3C)
            drawBeveledModule(ctx.w * 0.05f, ctx.h * 0.05f, ctx.w * 0.90f, ctx.h * 0.82f, cornerPx = 14f, accentTop = if (skin.contains("benelli")) green else red, border = Color(0xFF2D3746), fillTop = Color(0xFF0E131B), fillBot = Color(0xFF05070B))
            if (skin.contains("benelli")) {
                drawRect(Color(0xFF009246), Offset(ctx.w * 0.08f, ctx.h * 0.09f), Size(u * 2.0f, u * 0.65f))
                drawRect(Color.White, Offset(ctx.w * 0.08f + u * 2.0f, ctx.h * 0.09f), Size(u * 2.0f, u * 0.65f))
                drawRect(red, Offset(ctx.w * 0.08f + u * 4.0f, ctx.h * 0.09f), Size(u * 2.0f, u * 0.65f))
            }
            val segs = 32
            val step = (ctx.w * 0.82f) / segs
            for (i in 0 until segs) {
                val f = i.toFloat() / (segs - 1)
                val col = if (rpmRatio >= f) (if (f >= redRatio) red else Color.White) else Color(0xFF1D2532)
                drawRect(col, Offset(ctx.w * 0.09f + i * step, ctx.h * (0.28f - 0.11f * f)), Size((step * 0.72f).coerceAtLeast(3f), ctx.h * 0.11f))
            }
            drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.35f, ctx.h * 0.62f, u * 12.6f, Color.White, if (skin.contains("benelli")) green else red, ctx.type.digits, italic = true)
            drawGearPod(ctx.w * 0.66f, ctx.h * 0.56f, u * 9.5f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.SQUARE)
            gText("${exact.brandEmblem} · ${exact.modeTag}", ctx.w * 0.88f, ctx.h * 0.45f, u * 1.25f, if (skin.contains("benelli")) green else red, Paint.Align.RIGHT, ctx.type.label, true)
            gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}° · ${(t.fuelLevelRatio * 100f).roundToInt()}%", ctx.w * 0.88f, ctx.h * 0.57f, u * 1.25f, Color.White, Paint.Align.RIGHT, ctx.type.digits, true)
            gText("ODO ${ctx.formatOdometer()} · ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.50f, ctx.h * 0.82f, u * 1.25f, Color(0xFFCBD5E1), Paint.Align.CENTER, ctx.type.digits, true)
        }
    }
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  5) BRIXTON CROMWELL 1200 — YUVARLAK RENKLİ FULL-TFT GÖSTERGE
 * ===================================================================================== */
internal fun DrawScope.drawBrixtonCromwellRoundTft(ctx: GaugeContext, exact: OemExactModelSpec) {
    val t = ctx.telemetry
    val u = ctx.u
    val brass = Color(exact.lcdAccentHex)
    val ink = Color(exact.lcdFgHex)
    val bg = Color(exact.lcdBgHex)
    val cx = ctx.w * 0.50f
    val cy = ctx.h * 0.46f
    val r = min(ctx.h * 0.41f, ctx.w * 0.30f)
    val rpmRatio = ctx.rpmRatio.coerceIn(0f, 1f)
    val redRatio = ctx.redlineRatio.coerceIn(0.65f, 0.96f)
    val sportMode = ctx.subMode.contains("sport", true) || ctx.subModeIndex % 2 == 1

    drawExactBezel(cx, cy, r, exact.bezel, brass)
    drawRecessedDialFace(cx, cy, r * 0.92f, bg)
    drawSegmentedArc(cx, cy, r * 0.80f, 140f, 260f, 32, rpmRatio, r * 0.095f, brass, Color(0xFF1A222D), redRatio, RL_RED, ctx.peakRatio, Color.White, 0.95f)
    drawTickRing(cx, cy, r * 0.72f, 140f, 260f, exact.tachMaxK.coerceIn(6, 12), 2, ink.copy(alpha = 0.78f), redRatio, u * 0.75f, true, ctx.type.digits, r * 0.088f)

    gText(exact.brandEmblem, cx, cy - r * 0.34f, r * 0.095f, brass, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.12f)
    val modeLabel = if (sportMode) "SPORT" else "ECO"
    val modeCol = if (sportMode) Color(0xFFFF6B35) else Color(0xFF16E07B)
    drawRoundRect(modeCol.copy(alpha = 0.18f), Offset(cx - r * 0.22f, cy - r * 0.25f), Size(r * 0.44f, r * 0.14f), CornerRadius(6f, 6f))
    drawRoundRect(modeCol.copy(alpha = 0.75f), Offset(cx - r * 0.22f, cy - r * 0.25f), Size(r * 0.44f, r * 0.14f), CornerRadius(6f, 6f), style = Stroke(1.4f))
    gText(modeLabel, cx, cy - r * 0.145f, r * 0.095f, modeCol, Paint.Align.CENTER, ctx.type.label, true)

    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + r * 0.16f, r * 0.40f, ink, brass, ctx.type.digits)
    drawGearPod(cx - r * 0.24f, cy + r * 0.44f, r * 0.22f, ctx.palette, t, ctx.isNeutral, u, ctx.type.label, GearPodShape.ROUND)
    drawLinearBar(cx - r * 0.04f, cy + r * 0.39f, r * 0.44f, r * 0.06f, t.fuelLevelRatio, brass, Color(0xFF1E2632), redlineRatio = 1.1f)
    gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)} · ${clusterClockText(ctx.clock24h)}", cx + r * 0.18f, cy + r * 0.56f, r * 0.085f, ink.copy(alpha = 0.85f), Paint.Align.CENTER, ctx.type.digits, true)
    gText("ODO ${ctx.formatOdometer()}", cx, cy + r * 0.73f, r * 0.088f, brass, Paint.Align.CENTER, ctx.type.digits, true)
    drawStatusRail(ctx, RailStyle.TFT)
}
