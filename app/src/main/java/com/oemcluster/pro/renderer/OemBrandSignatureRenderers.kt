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
import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.GaugeGeometryType
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 32 Marka / 307 Model Tam Ekran (Çerçevesiz / Edge-to-Edge) OEM Kokpit Dağıtıcısı.
 * Hiçbir modelde ekstra dış çerçeve veya köşe kesigi çizilmez; yalnızca telefonun çerçevesi sınırdır.
 */
internal fun DrawScope.drawBrandSignatureCluster(ctx: GaugeContext): Boolean {
    val spec = ctx.spec
    val skin = spec.skinId
    val isTft = spec.displayCategory == GaugeDisplayCategory.MODERN_TFT
    val isLcd = spec.displayCategory == GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD

    val handled = when {
        // 1. AVRUPA MARKALARI
        spec.brand == "BMW Motorrad" && isTft -> {
            val k67 = bmwClusterScreen(spec, ctx.subModeIndex)
            val mTrack = ctx.subMode.contains("Track", true) || ctx.subMode.contains("Race", true) ||
                ctx.subMode.contains("Pro", true) ||
                skin.contains("m1000") || skin.contains("s1000rr") || skin.contains("hp4")
            when {
                k67 != null -> {
                    drawBmwK67Cluster(ctx, k67)
                    true
                }
                // G310RR kendi dikey rally yerleşimini kullanır (6.5" TFT değil).
                skin.contains("g310rr") -> false
                mTrack -> {
                    drawBmwMTrackRibbonTft(ctx)
                    true
                }
                // GS / RT ailesi panaromik split ekran kullanır; roadster ve XR
                // modelleri 6.5" boomerang TFT'tedir.
                spec.geometryType == GaugeGeometryType.PANORAMIC_SPLIT_TFT -> {
                    drawPanoramicSplit(ctx)
                    true
                }
                else -> {
                    drawBmwMotorrad65Tft(ctx)
                    true
                }
            }
        }
        spec.brand == "Ducati" && isTft -> {
            when {
                skin.contains("multistrada") || skin.contains("desertx") -> drawDucatiMultistradaTouringTft(ctx)
                // Monster / Diavel / Supersport / Panigale V2 gerçekte dairesel devir
                // halkası kullanır; track-evo barı yalnızca V4 ailesine aittir.
                spec.geometryType == GaugeGeometryType.CIRCULAR_RING_TFT -> drawCircularRingTft(ctx)
                else -> drawDucatiCorseTrackEvoTft(ctx)
            }
            true
        }
        spec.brand == "KTM" && isTft -> {
            if (skin.contains("adventure") || skin.contains("smt")) {
                drawKtmAdventureSplitTft(ctx)
            } else {
                drawKtmSniperGen3Tft(ctx)
            }
            true
        }
        spec.brand == "KTM" && isLcd -> {
            drawKtm250Duke2024Lcd(ctx)
            true
        }
        spec.brand in setOf("Husqvarna", "GasGas") && isTft -> {
            if (skin.contains("svartpilen") || skin.contains("vitpilen")) {
                drawHusqvarnaRoundPuckTft(ctx)
            } else {
                drawHusqvarnaNordenAdventureTft(ctx)
            }
            true
        }
        spec.brand == "Aprilia" && isTft -> {
            when (spec.geometryType) {
                // Tuareg kendi dikey rally kulesini, Dorsoduro yatay Evo şeridini kullanır.
                GaugeGeometryType.RALLY_TOWER_VERTICAL_TFT -> drawRallyTower(ctx)
                GaugeGeometryType.SHARP_HORIZONTAL_EVO_TFT -> drawSharpHorizontalEvo(ctx)
                GaugeGeometryType.CIRCULAR_RING_TFT -> drawCircularRingTft(ctx)
                else -> drawApriliaMiaWingTft(ctx)
            }
            true
        }
        spec.brand == "MV Agusta" && isTft -> {
            drawMvAgustaTurismoRingTft(ctx)
            true
        }
        spec.brand == "Triumph" && isTft -> {
            if (skin.contains("rocket")) {
                drawTriumphRocket3TwinPodTft(ctx)
            } else {
                drawTriumphMyTriumphPincerTft(ctx)
            }
            true
        }

        // 2. JAPON MARKALARI
        spec.brand == "Yamaha" && isTft -> {
            when {
                skin.contains("tenere") -> drawYamahaTenereRaidTft(ctx)
                skin.contains("tracer") || skin.contains("niken") -> drawYamahaTracerTwinTft(ctx)
                skin.contains("mt09") || skin.contains("mt10") || skin.contains("xsr900") -> drawYamahaMt09Gen4MultiThemeTftReal(ctx)
                else -> drawYamahaYrcCurvedTft(ctx)
            }
            true
        }
        spec.brand == "Yamaha" && isLcd -> {
            drawYamahaR7NegativeLcd(ctx)
            true
        }
        spec.brand == "Honda" && isTft -> {
            when {
                skin.contains("africa_twin") || skin.contains("crf1100") || skin.contains("transalp") || skin.contains("nt1100") -> drawHondaAfricaTwinDualTft(ctx)
                skin.contains("gold_wing") || skin.contains("gl1800") -> drawHondaGoldWingCockpit(ctx)
                skin.contains("cbr1000") || skin.contains("fireblade") || skin.contains("rc213") -> drawHondaRoadSync5Tft(ctx)
                else -> drawHonda2024CircleBarSimpleTft(ctx)
            }
            true
        }
        spec.brand == "Kawasaki" -> {
            when {
                skin.contains("h2") -> {
                    drawKawasakiH2ChronographBoostReal(ctx)
                    true
                }
                isLcd && skin.contains("z900") -> {
                    drawKawasakiZ900CRingLcdReal(ctx)
                    true
                }
                isLcd -> {
                    drawKawasakiZx10rLedArchLcd(ctx)
                    true
                }
                isTft -> {
                    val trackMode = ctx.subMode.contains("Track", true) || ctx.subMode.contains("Race", true) ||
                        skin.contains("zx10") || skin.contains("zx6") || skin.contains("zx4")
                    if (trackMode) drawKawasakiRideologyTrackTft(ctx) else drawKawasakiStreetType1TftReal(ctx)
                    true
                }
                else -> false
            }
        }
        spec.brand == "Suzuki" -> {
            when {
                skin.contains("hayabusa") -> {
                    drawSuzukiHayabusaGen3Real(ctx)
                    true
                }
                isTft -> {
                    drawSuzukiGsx8sGtTft(ctx)
                    true
                }
                isLcd -> {
                    drawSuzukiSv650NegativeLcd(ctx)
                    true
                }
                else -> false
            }
        }

        // 3. CRUISER, HİNT & GLOBAL MARKALAR
        spec.brand == "Harley-Davidson" -> {
            when {
                skin.contains("street_glide") || skin.contains("road_glide") || skin.contains("cvo") || skin.contains("pan_america") -> drawHarleySkyline123Tft(ctx)
                isTft -> drawHarleySportsterS4Tft(ctx)
                else -> drawHarleyIron883AnalogLcd(ctx)
            }
            true
        }
        spec.brand == "Indian Motorcycle" -> {
            when {
                skin.contains("challenger") || skin.contains("pursuit") || skin.contains("chieftain") || skin.contains("roadmaster") -> {
                    drawIndianChallengerSplitTft(ctx)
                    true
                }
                skin.contains("ftr") -> {
                    drawIndianFtrRoundTft(ctx)
                    true
                }
                // Scout / Scout Bobber gerçekte küçük analog hız puk'u kullanır:
                // jenerik SINGLE_PUCK yerleşimine bırakılır.
                else -> false
            }
        }
        spec.brand == "Royal Enfield" -> {
            if (isTft || skin.contains("himalayan_450") || skin.contains("guerrilla_450") || skin.contains("bear_650")) {
                drawRoyalEnfieldHimalayan450TripperDash(ctx)
            } else {
                drawRoyalEnfieldTripperSatelliteAndAnalog(ctx)
            }
            true
        }
        spec.brand == "CFMoto" && isTft -> {
            when {
                skin.contains("800nk") || skin.contains("800mt") || skin.contains("1250tr") -> drawCfmoto800NkVertical8Tft(ctx)
                skin.contains("450mt") -> drawCfmoto450MtRallyTft(ctx)
                else -> drawCfmoto450SrCurvedTft(ctx)
            }
            true
        }
        spec.brand == "TVS" && isTft -> {
            drawTvsApacheRr310VerticalTft(ctx)
            true
        }
        spec.brand == "Bajaj" && isLcd -> {
            drawBajajPulsarNsDotMatrixLcd(ctx)
            true
        }
        spec.brand == "Hero" -> {
            drawHeroInvertedSportLcd(ctx)
            true
        }
        spec.brand == "Moto Guzzi" && isTft -> {
            drawMotoGuzziEagleTft(ctx)
            true
        }
        spec.brand == "Kove" -> {
            drawKoveRallyTowerTft(ctx)
            true
        }
        spec.brand in setOf("Benelli", "QJMotor", "Voge", "Zontes") && isTft -> {
            drawGlobalSportTft(ctx)
            true
        }
        spec.brand in setOf("Norton", "Bimota", "Jawa", "Brixton") -> {
            drawHeritageBritishItalianDial(ctx)
            true
        }
        spec.brand in setOf("Porsche", "Ferrari", "Lamborghini", "McLaren", "Bugatti") -> {
            drawSupercarsCarbonTelemetryCockpit(ctx)
            true
        }
        else -> false
    }

    if (handled) {
        drawOemShiftReactionOverlay(ctx)
    }
    return handled
}

/**
 * Gerçek OEM Vites Değişim / Kesici (Shift Light Stage 1 -> Stage 2 -> Over-Rev) Refleksi (ÇERÇEVESİZ):
 * Hiçbir dış çerçeve çizilmez; yalnızca üst ışık huzmesi ve vites değişim rozeti yanıp söner.
 */
internal fun DrawScope.drawOemShiftReactionOverlay(ctx: GaugeContext) {
    val t = ctx.telemetry
    val p = ctx.palette
    val u = ctx.u
    val state = t.shiftLightState
    if (state == ShiftLightState.NORMAL) return

    val col = when (state) {
        ShiftLightState.STAGE_1_APPROACHING -> p.stage1
        ShiftLightState.STAGE_2_SHIFT_NOW -> if (t.shiftFlashPhaseOn) p.shiftNow else p.stage1.copy(alpha = 0.40f)
        ShiftLightState.OVER_REV_LIMITER -> if (t.shiftFlashPhaseOn) RL_RED else Color.White
        else -> p.accent
    }

    if (state == ShiftLightState.STAGE_2_SHIFT_NOW || state == ShiftLightState.OVER_REV_LIMITER) {
        if (t.shiftFlashPhaseOn) {
            // Çerçevesiz üst ışık huzmesi
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(col.copy(alpha = 0.30f), Color.Transparent),
                    startY = 0f,
                    endY = ctx.h * 0.24f
                ),
                topLeft = Offset.Zero,
                size = Size(ctx.w, ctx.h * 0.24f)
            )
        }
        val bannerW = ctx.u * 26f
        val bannerH = ctx.u * 4.0f
        val bx = ctx.w * 0.5f - bannerW * 0.5f
        val by = ctx.u * 0.9f
        drawRoundRect(
            color = col.copy(alpha = if (t.shiftFlashPhaseOn) 0.94f else 0.30f),
            topLeft = Offset(bx, by),
            size = Size(bannerW, bannerH),
            cornerRadius = CornerRadius(u * 0.9f, u * 0.9f)
        )
        gTextCenter(
            text = if (state == ShiftLightState.OVER_REV_LIMITER) "REV LIMITER!" else "SHIFT UP ▲",
            x = ctx.w * 0.5f,
            y = by + bannerH * 0.5f,
            size = u * 2.1f,
            color = if (t.shiftFlashPhaseOn) Color.Black else col,
            family = ctx.type.label,
            bold = true
        )
    }
}

// =========================================================================
// 1. BMW MOTORRAD — 6.5" Connectivity TFT
// =========================================================================
internal fun DrawScope.drawBmwMotorrad65Tft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val mBlue = Color(0xFF0066B1)
    val mCyan = Color(0xFF00A0E1)
    val mRed = Color(0xFFE4002B)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    val stripeW = ctx.w * 0.16f
    val stripeX = ctx.w * 0.025f
    val stripeY = ctx.h * 0.045f
    val stripeH = u * 0.9f
    drawRect(mCyan, Offset(stripeX, stripeY), Size(stripeW * 0.33f, stripeH))
    drawRect(mBlue, Offset(stripeX + stripeW * 0.33f, stripeY), Size(stripeW * 0.33f, stripeH))
    drawRect(mRed, Offset(stripeX + stripeW * 0.66f, stripeY), Size(stripeW * 0.34f, stripeH))

    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.095f, u * 4.4f, u, mCyan)
    gText(
        text = "${ctx.spec.modelName.uppercase()}  •  CONNECTIVITY",
        x = ctx.w * 0.095f,
        y = ctx.h * 0.102f,
        size = u * 1.75f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.08f
    )
    gText(
        text = clusterClockText(ctx.clock24h),
        x = ctx.w * 0.965f,
        y = ctx.h * 0.102f,
        size = u * 2.2f,
        color = p.fg,
        align = Paint.Align.RIGHT,
        family = ctx.type.digits,
        bold = true
    )

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, ctx.h * 0.065f, ctx.w * 0.28f, u)

    val curvePts = rememberBoomerangCurve(
        Offset(ctx.w * 0.045f, ctx.h * 0.68f),
        Offset(ctx.w * 0.125f, ctx.h * 0.185f),
        Offset(ctx.w * 0.955f, ctx.h * 0.185f)
    )
    val barCol = when (t.shiftLightState) {
        ShiftLightState.NORMAL -> mCyan
        ShiftLightState.STAGE_1_APPROACHING -> p.stage1
        else -> if (t.shiftFlashPhaseOn) mRed else p.stage1
    }
    drawPolylineBar(
        points = curvePts,
        segments = 52,
        filled = ctx.rpmRatio,
        width = u * 4.5f,
        color = barCol,
        track = p.track,
        redlineRatio = ctx.redlineRatio,
        peakRatio = ctx.peakRatio,
        u = u
    )

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(6, 16)
    val stepK = if (maxK > 11) 2 else 1
    var k = 0
    while (k <= maxK) {
        val frac = (k * 1000.0 / ctx.maxRpm).toFloat().coerceIn(0f, 1f)
        val (pt, nrm) = pointAndNormalAt(curvePts, frac)
        val lx = pt.x - nrm.x * u * 4.4f
        val ly = pt.y - nrm.y * u * 4.4f + u * 0.8f
        gText(
            text = k.toString(),
            x = lx,
            y = ly,
            size = u * 2.15f,
            color = if (frac >= ctx.redlineRatio) mRed else p.fg.copy(alpha = 0.85f),
            align = Paint.Align.CENTER,
            family = ctx.type.digits,
            bold = true
        )
        k += stepK
    }

    if (ctx.wide) {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.37f, ctx.h * 0.56f, u * 21.5f, p.fg, p.muted, ctx.type.digits)
        drawGearBadge(ctx, ctx.w * 0.63f, ctx.h * 0.49f, u * 15.5f, mCyan, p.fg, ctx.type.digits)

        val leanCx = ctx.w * 0.835f
        val leanCy = ctx.h * 0.48f
        val leanR = u * 10.5f
        drawPanel(ctx.w * 0.72f, ctx.h * 0.30f, ctx.w * 0.24f, ctx.h * 0.48f, p, accentEdge = true)
        gText("DYNAMIC LEAN", leanCx, ctx.h * 0.35f, u * 1.45f, mCyan, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.12f)
        drawLeanArc(leanCx, leanCy, leanR, t.leanAngleDeg, mCyan, p.track, u)
        gText("${abs(t.leanAngleDeg).roundToInt()}°", leanCx, leanCy + u * 2.5f, u * 4.5f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)
        gText("L ${ctx.peakLeanLeftDeg.roundToInt()}°  /  R ${ctx.peakLeanRightDeg.roundToInt()}°", leanCx, ctx.h * 0.63f, u * 1.55f, p.muted, Paint.Align.CENTER, ctx.type.digits, true)
        gText("DTC ${if (t.isTcLampFlashing()) "ACT" else "ON"}  •  ABS PRO", leanCx, ctx.h * 0.72f, u * 1.45f, if (t.isTcLampFlashing()) RL_AMBER else RL_GREEN, Paint.Align.CENTER, ctx.type.label, true)

        gText("RANGE  ${ctx.formatRange()}   •   CONS  ${ctx.formatInstantFuel()}   •   BAT  ${ctx.formatBattery()}", ctx.w * 0.14f, ctx.h * 0.76f, u * 1.75f, p.fg.copy(alpha = 0.88f), Paint.Align.LEFT, ctx.type.label, true)
    } else {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.50f, ctx.h * 0.49f, u * 20.0f, p.fg, p.muted, ctx.type.digits)
        drawGearBadge(ctx, ctx.w * 0.50f, ctx.h * 0.66f, u * 13.5f, mCyan, p.fg, ctx.type.digits)
        gText("LEAN ${abs(t.leanAngleDeg).roundToInt()}°  •  RANGE ${ctx.formatRange()}  •  ${ctx.formatInstantFuel()}", ctx.w * 0.50f, ctx.h * 0.79f, u * 1.8f, p.fg, Paint.Align.CENTER, ctx.type.label, true)
    }

    drawSubModeChip(ctx, ctx.w * 0.14f, ctx.h - railH - u * 3.2f)
    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 2. YAMAHA — YRC Curved Sweep Bar & Green/Blue/White R1M / MT-09 TFT
// =========================================================================
internal fun DrawScope.drawYamahaYrcCurvedTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val yamBlue = Color(0xFF0066CC)
    val yamCyan = Color(0xFF00E5FF)
    val yamGreen = Color(0xFF00E676)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.34f, u, count = 9)
    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.075f, u * 4.2f, u, yamCyan)
    gText("YAMAHA YRC // ${ctx.subMode.uppercase()}", ctx.w * 0.115f, ctx.h * 0.082f, u * 1.75f, yamCyan, Paint.Align.LEFT, ctx.type.label, true, spacing = 0.10f)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.96f, ctx.h * 0.082f, u * 2.1f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    val sweepPts = List(32) { i ->
        val f = i / 31f
        val x = ctx.w * (0.04f + f * 0.92f)
        val arch = sin(f * PI * 0.65).toFloat()
        val y = ctx.h * (0.31f - arch * 0.14f)
        Offset(x, y)
    }
    val barCol = when {
        ctx.rpmRatio >= ctx.redlineRatio -> RL_RED
        ctx.rpmRatio >= 0.65f -> yamGreen
        else -> yamCyan
    }
    drawPolylineBar(
        points = sweepPts,
        segments = 48,
        filled = ctx.rpmRatio,
        width = u * 4.4f,
        color = barCol,
        track = p.track,
        redlineRatio = ctx.redlineRatio,
        peakRatio = ctx.peakRatio,
        u = u
    )

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(6, 16)
    var k = 0
    while (k <= maxK) {
        val f = (k * 1000.0 / ctx.maxRpm).toFloat().coerceIn(0f, 1f)
        val pt = pointAt(sweepPts, f)
        gText(k.toString(), pt.x, pt.y + u * 4.6f, u * 1.95f, if (f >= ctx.redlineRatio) RL_RED else p.muted, Paint.Align.CENTER, ctx.type.digits, true)
        k += 2
    }

    if (ctx.wide) {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.42f, ctx.h * 0.57f, u * 21.0f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.66f, ctx.h * 0.49f, u * 13.0f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.SQUARE)
        gText("GEAR", ctx.w * 0.66f, ctx.h * 0.61f, u * 1.5f, p.muted, Paint.Align.CENTER, ctx.type.label, true)

        val rx = ctx.w * 0.77f
        val rw = ctx.w * 0.20f
        drawPanel(rx, ctx.h * 0.32f, rw, ctx.h * 0.46f, p, accentEdge = true)
        gText("YRC ELECTRONICS", rx + u * 1.6f, ctx.h * 0.37f, u * 1.35f, yamCyan, Paint.Align.LEFT, ctx.type.label, true)
        val yrcRows = listOf(
            "PWR" to "1",
            "TCS" to if (t.isTcLampFlashing()) "ACT" else "2",
            "SCS" to "1",
            "LIF" to if (t.wheelieAngleDeg > 6.0) "ACT" else "1",
            "QS" to if (t.isQuickshifterActive()) "SHIFT" else "ON"
        )
        yrcRows.forEachIndexed { idx, (kName, vVal) ->
            val ry = ctx.h * (0.43f + idx * 0.065f)
            gText(kName, rx + u * 1.8f, ry, u * 1.65f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
            gText(vVal, rx + rw - u * 1.8f, ry, u * 1.75f, if (vVal == "ACT" || vVal == "SHIFT") RL_AMBER else yamGreen, Paint.Align.RIGHT, ctx.type.digits, true)
        }

        drawPanel(ctx.w * 0.03f, ctx.h * 0.40f, ctx.w * 0.20f, ctx.h * 0.36f, p)
        gText("FUEL AVG", ctx.w * 0.048f, ctx.h * 0.455f, u * 1.35f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
        gText(ctx.formatAvgFuel(), ctx.w * 0.048f, ctx.h * 0.515f, u * 2.3f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("RANGE  ${ctx.formatRange()}", ctx.w * 0.048f, ctx.h * 0.585f, u * 1.75f, yamCyan, Paint.Align.LEFT, ctx.type.label, true)
        gText("0-100  ${ctx.formatBest0to100()}", ctx.w * 0.048f, ctx.h * 0.655f, u * 1.75f, yamGreen, Paint.Align.LEFT, ctx.type.digits, true)
        gText("PEAK   ${ctx.formatPeakSpeed()}", ctx.w * 0.048f, ctx.h * 0.720f, u * 1.65f, p.muted, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.50f, ctx.h * 0.50f, u * 20.0f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.50f, ctx.h * 0.66f, u * 11.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.SQUARE)
        gText("TCS • SCS • LIF  |  RANGE ${ctx.formatRange()}", ctx.w * 0.50f, ctx.h * 0.79f, u * 1.75f, yamCyan, Paint.Align.CENTER, ctx.type.label, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 3. HONDA — RoadSync 5" / Fireblade SP Circular Ring & HRC Telemetry
// =========================================================================
internal fun DrawScope.drawHondaRoadSync5Tft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val hrcRed = Color(0xFFE60012)
    val hrcBlue = Color(0xFF005BAC)
    val gold = Color(0xFFFFB300)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.30f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.075f, u * 4.4f, u, hrcRed)
    gText("HONDA ROADSYNC // ${ctx.subMode.uppercase()}", ctx.w * 0.115f, ctx.h * 0.082f, u * 1.7f, hrcRed, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.96f, ctx.h * 0.082f, u * 2.1f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    val cx = if (ctx.wide) ctx.w * 0.45f else ctx.w * 0.50f
    val cy = if (ctx.wide) ctx.h * 0.49f else ctx.h * 0.43f
    val r = if (ctx.wide) min(ctx.w * 0.29f, ctx.h * 0.38f) else min(ctx.w * 0.41f, ctx.h * 0.29f)

    drawSegmentedArc(cx, cy, r, 135f, 270f, 54, ctx.rpmRatio, u * 3.8f, gold, p.track, ctx.redlineRatio, hrcRed, ctx.peakRatio, Color.White, 0.9f)
    drawArcTrack(cx, cy, r - u * 3.6f, 135f, 270f, u * 0.6f, hrcBlue.copy(alpha = 0.65f))

    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(6, 16)
    val stepK = if (maxK > 11) 2 else 1
    var k = 0
    while (k <= maxK) {
        val f = (k * 1000.0 / ctx.maxRpm).toFloat().coerceIn(0f, 1f)
        val pt = polar(cx, cy, r - u * 7.8f, 135f + 270f * f)
        gTextCenter(k.toString(), pt.x, pt.y, u * 1.95f, if (f >= ctx.redlineRatio) hrcRed else p.fg, ctx.type.digits, true)
        k += stepK
    }

    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + u * 2.5f, u * 16.5f, p.fg, p.muted, ctx.type.digits)
    drawGearBadge(ctx, cx, cy + r * 0.58f, u * 11.5f, gold, p.fg, ctx.type.digits)

    if (ctx.wide) {
        val lx = ctx.w * 0.025f
        val lw = ctx.w * 0.17f
        drawPanel(lx, ctx.h * 0.22f, lw, ctx.h * 0.54f, p, accentEdge = true)
        gText("HRC SELECT", lx + u * 1.6f, ctx.h * 0.27f, u * 1.35f, hrcRed, Paint.Align.LEFT, ctx.type.label, true)
        val params = listOf(
            "P (POWER)" to "1/5",
            "EB (BRAKE)" to "2/3",
            "T (HSTC)" to if (t.isTcLampFlashing()) "ACT" else "3/9",
            "W (WHEELIE)" to "1/3"
        )
        params.forEachIndexed { i, (lbl, v) ->
            val py = ctx.h * (0.35f + i * 0.095f)
            gText(lbl, lx + u * 1.6f, py, u * 1.35f, p.muted, Paint.Align.LEFT, ctx.type.label, true)
            gText(v, lx + lw - u * 1.6f, py, u * 1.65f, if (v == "ACT") RL_AMBER else gold, Paint.Align.RIGHT, ctx.type.digits, true)
        }

        val rx = ctx.w * 0.77f
        val rw = ctx.w * 0.205f
        drawPanel(rx, ctx.h * 0.22f, rw, ctx.h * 0.54f, p)
        gText("TRIP COMPUTER", rx + u * 1.6f, ctx.h * 0.27f, u * 1.35f, hrcBlue, Paint.Align.LEFT, ctx.type.label, true)
        gText("RANGE  ${ctx.formatRange()}", rx + u * 1.6f, ctx.h * 0.35f, u * 1.85f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("INST   ${ctx.formatInstantFuel()}", rx + u * 1.6f, ctx.h * 0.43f, u * 1.65f, gold, Paint.Align.LEFT, ctx.type.digits, true)
        gText("AVG    ${ctx.formatAvgFuel()}", rx + u * 1.6f, ctx.h * 0.50f, u * 1.65f, p.muted, Paint.Align.LEFT, ctx.type.digits, true)
        gText("0-100  ${ctx.formatBest0to100()}", rx + u * 1.6f, ctx.h * 0.59f, u * 1.75f, RL_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
        gText("BAT    ${ctx.formatBattery()}", rx + u * 1.6f, ctx.h * 0.67f, u * 1.65f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
    } else {
        drawTemperatureAndFuel(ctx, ctx.w * 0.08f, ctx.h * 0.76f, ctx.w * 0.84f, compact = true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 4. KAWASAKI — Rideology Track & KRT Lime Green Bar + Lean G-Meter
// =========================================================================
internal fun DrawScope.drawKawasakiRideologyTrackTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val krtGreen = Color(0xFF64DD17)

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.32f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.05f, ctx.h * 0.075f, u * 4.2f, u, krtGreen)
    gText("KAWASAKI RIDEOLOGY // ${ctx.subMode.uppercase()}", ctx.w * 0.11f, ctx.h * 0.082f, u * 1.75f, krtGreen, Paint.Align.LEFT, ctx.type.label, true)
    gText(clusterClockText(ctx.clock24h), ctx.w * 0.96f, ctx.h * 0.082f, u * 2.1f, p.fg, Paint.Align.RIGHT, ctx.type.digits, true)

    val barLeft = ctx.w * 0.04f
    val barW = ctx.w * 0.92f
    val barTop = ctx.h * 0.145f
    val barH = u * 6.0f
    val segs = 44
    val segW = barW / segs
    val filled = (ctx.rpmRatio * segs).roundToInt()
    val redSeg = (ctx.redlineRatio * segs).roundToInt()

    for (i in 0 until segs) {
        val x0 = barLeft + i * segW
        val slant = u * 1.2f
        val path = Path().apply {
            moveTo(x0 + slant, barTop)
            lineTo(x0 + segW * 0.82f + slant, barTop)
            lineTo(x0 + segW * 0.82f, barTop + barH)
            lineTo(x0, barTop + barH)
            close()
        }
        val col = when {
            i < filled && i >= redSeg -> RL_RED
            i < filled && i >= (segs * 0.72f).roundToInt() -> RL_AMBER
            i < filled -> krtGreen
            i >= redSeg -> RL_RED.copy(alpha = 0.22f)
            else -> p.track
        }
        drawPath(path, col)
    }

    if (ctx.wide) {
        drawGearPod(ctx.w * 0.50f, ctx.h * 0.48f, u * 15.0f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.24f, ctx.h * 0.58f, u * 19.5f, p.fg, p.muted, ctx.type.digits)

        val lCx = ctx.w * 0.80f
        val lCy = ctx.h * 0.50f
        drawLeanArc(lCx, lCy, u * 11.0f, t.leanAngleDeg, krtGreen, p.track, u)
        gText("${abs(t.leanAngleDeg).roundToInt()}°", lCx, lCy + u * 2.5f, u * 4.4f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)
        gText("KTRC ${if (t.isTcLampFlashing()) "ACT" else "MODE 1"}  •  KQS ON", lCx, ctx.h * 0.68f, u * 1.55f, if (t.isTcLampFlashing()) RL_AMBER else krtGreen, Paint.Align.CENTER, ctx.type.label, true)
        gText("0-100 ${ctx.formatBest0to100()}   •   RANGE ${ctx.formatRange()}   •   ${ctx.formatInstantFuel()}", ctx.w * 0.50f, ctx.h * 0.80f, u * 1.75f, p.fg, Paint.Align.CENTER, ctx.type.digits, true)
    } else {
        drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.50f, ctx.h * 0.46f, u * 20.5f, p.fg, p.muted, ctx.type.digits)
        drawGearPod(ctx.w * 0.50f, ctx.h * 0.64f, u * 12.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)
        gText("KTRC • KQS • LEAN ${abs(t.leanAngleDeg).roundToInt()}° • RANGE ${ctx.formatRange()}", ctx.w * 0.50f, ctx.h * 0.79f, u * 1.75f, krtGreen, Paint.Align.CENTER, ctx.type.label, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 5. DUCATI — Corse Track Evo TFT
// =========================================================================
internal fun DrawScope.drawDucatiCorseTrackEvoTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val ducRed = Color(0xFFFF1E27)
    val itaGreen = Color(0xFF009246)

    val tw = ctx.w * 0.18f
    val tx = ctx.w * 0.5f - tw * 0.5f
    drawRect(itaGreen, Offset(tx, u * 0.8f), Size(tw * 0.33f, u * 0.7f))
    drawRect(Color.White, Offset(tx + tw * 0.33f, u * 0.8f), Size(tw * 0.34f, u * 0.7f))
    drawRect(ducRed, Offset(tx + tw * 0.67f, u * 0.8f), Size(tw * 0.33f, u * 0.7f))

    drawSharpHorizontalEvo(ctx)

    if (ctx.wide) {
        val bx = ctx.w * 0.47f
        val by = ctx.h * 0.815f
        val pills = listOf(
            "DTC" to (if (t.isTcLampFlashing()) "ACT" else "2"),
            "DWC" to (if (t.wheelieAngleDeg > 5.0) "ACT" else "2"),
            "DSC" to "1",
            "EBC" to "2",
            "DQS" to (if (t.isQuickshifterActive()) "SHIFT" else "U/D")
        )
        val totalW = ctx.w * 0.48f
        val step = totalW / pills.size
        val x0 = bx - totalW * 0.5f
        pills.forEachIndexed { idx, (kName, vVal) ->
            val px = x0 + idx * step
            val active = vVal == "ACT" || vVal == "SHIFT"
            drawRoundRect(
                color = if (active) RL_AMBER.copy(alpha = 0.25f) else p.panel,
                topLeft = Offset(px, by),
                size = Size(step * 0.88f, u * 4.0f),
                cornerRadius = CornerRadius(u * 0.7f, u * 0.7f)
            )
            gTextCenter("$kName $vVal", px + step * 0.44f, by + u * 2.0f, u * 1.45f, if (active) RL_AMBER else p.fg, ctx.type.label, true)
        }
    }
    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 6. TRIUMPH — MyTriumph Symmetric Pincer Wing TFT
// =========================================================================
internal fun DrawScope.drawTriumphMyTriumphPincerTft(ctx: GaugeContext) {
    drawSymmetricPincer(ctx)
}

// =========================================================================
// 7. TVS APACHE RR 310 — Tam Ekran Dikey Yarış Bilgisayarı (ÇERÇEVESİZ)
// =========================================================================
internal fun DrawScope.drawTvsApacheRr310VerticalTft(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val tvsRed = Color(0xFFFF1744)
    val tvsCyan = Color(0xFF00E5FF)
    val railH = if (ctx.showStatusRail) ctx.h * 0.082f else 0f

    // Tam ekran dikey yarış düzeni (dış çerçeve yok)
    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.36f, u)
    gText("TVS RACING // RT-Fi ${ctx.subMode.uppercase()}", ctx.w * 0.5f, ctx.h * 0.085f, u * 1.75f, tvsRed, Paint.Align.CENTER, ctx.type.label, true, spacing = 0.12f)

    val barH = (ctx.h - railH) * 0.56f
    val barTop = ctx.h * 0.13f
    val barW = u * 3.4f
    drawLinearBar(ctx.w * 0.05f, barTop, barW, barH, ctx.rpmRatio, tvsCyan, p.track, ctx.redlineRatio, tvsRed, barW * 0.4f, vertical = true)
    drawLinearBar(ctx.w * 0.95f - barW, barTop, barW, barH, ctx.rpmRatio, tvsCyan, p.track, ctx.redlineRatio, tvsRed, barW * 0.4f, vertical = true)

    drawSpeed(ctx.speedValue, ctx.speedUnit, ctx.w * 0.5f, ctx.h * 0.38f, u * 21.0f, p.fg, p.muted, ctx.type.digits)
    drawGearPod(ctx.w * 0.5f, ctx.h * 0.54f, u * 11.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)

    gText("0-60  ${ctx.formatBest0to60()}   •   0-100  ${ctx.formatBest0to100()}", ctx.w * 0.5f, ctx.h * 0.69f, u * 1.85f, RL_GREEN, Paint.Align.CENTER, ctx.type.digits, true)
    gText("TOP  ${ctx.formatPeakSpeed()}   •   RANGE  ${ctx.formatRange()}", ctx.w * 0.5f, ctx.h * 0.76f, u * 1.75f, tvsCyan, Paint.Align.CENTER, ctx.type.digits, true)
    gText("LEAN  ${abs(t.leanAngleDeg).roundToInt()}°   •   ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}", ctx.w * 0.5f, ctx.h * 0.83f, u * 1.65f, p.muted, Paint.Align.CENTER, ctx.type.label, true)

    drawStatusRail(ctx, RailStyle.TFT)
}

// =========================================================================
// 8. BAJAJ PULSAR NS/RS — Infinity Dot-Matrix & Perimeter Tachometer LCD
// =========================================================================
internal fun DrawScope.drawBajajPulsarNsDotMatrixLcd(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val bajajBlue = Color(0xFF00B0FF)

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.28f, u)
    drawBrandMark(ctx.spec, p, ctx.w * 0.06f, ctx.h * 0.08f, u * 4.2f, u, bajajBlue)
    gText("PULSAR // PERIMETER LCD", ctx.w * 0.12f, ctx.h * 0.088f, u * 1.7f, bajajBlue, Paint.Align.LEFT, "monospace", true)

    drawF1DigitalArc(ctx)
}

// =========================================================================
// 9. SUPERCARS / HYPERBIKE CARBON TELEMETRY COCKPIT
// =========================================================================
internal fun DrawScope.drawSupercarsCarbonTelemetryCockpit(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u

    drawShiftLeds(ctx.spec, t, p, ctx.w * 0.5f, u * 3.8f, ctx.w * 0.36f, u, count = 9)
    val cx = ctx.w * 0.50f
    val cy = ctx.h * 0.48f
    val r = min(ctx.w * 0.31f, ctx.h * 0.38f)

    drawDialFace(cx, cy, r, p, chrome = true, cream = false, u = u)
    drawSegmentedArc(cx, cy, r - u * 1.8f, 135f, 270f, 54, ctx.rpmRatio, u * 3.8f, p.accent, p.track, ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 0.9f)
    val maxK = (ctx.maxRpm / 1000.0).roundToInt().coerceIn(6, 16)
    drawTickRing(cx, cy, r - u * 4.5f, 135f, 270f, maxK, 2, p.fg, ctx.redlineRatio, u, labels = true, labelFamily = ctx.type.digits, labelSize = u * 2.1f)
    drawNeedle(cx, cy, 135f + 270f * ctx.rpmRatio, r - u * 3.0f, u, p.accent)

    drawGearPod(cx, cy + r * 0.36f, u * 9.5f, p, t, ctx.isNeutral, u, ctx.type.digits, GearPodShape.HEX)
    drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy - r * 0.22f, u * 11.5f, p.fg, p.muted, ctx.type.digits)

    if (ctx.wide) {
        drawPanel(ctx.w * 0.025f, ctx.h * 0.22f, ctx.w * 0.18f, ctx.h * 0.54f, p, accentEdge = true)
        gText("CHRONO", ctx.w * 0.042f, ctx.h * 0.28f, u * 1.45f, p.accent, Paint.Align.LEFT, ctx.type.label, true)
        gText("0-60   ${ctx.formatBest0to60()}", ctx.w * 0.042f, ctx.h * 0.37f, u * 1.85f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("0-100  ${ctx.formatBest0to100()}", ctx.w * 0.042f, ctx.h * 0.45f, u * 1.85f, RL_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
        gText("PEAK   ${ctx.formatPeakSpeed()}", ctx.w * 0.042f, ctx.h * 0.53f, u * 1.75f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("POWER  ${t.estimatedWheelHorsepower.roundToInt()} HP", ctx.w * 0.042f, ctx.h * 0.62f, u * 1.75f, p.accent, Paint.Align.LEFT, ctx.type.digits, true)

        drawPanel(ctx.w * 0.795f, ctx.h * 0.22f, ctx.w * 0.18f, ctx.h * 0.54f, p, accentEdge = true)
        gText("TELEMETRY", ctx.w * 0.812f, ctx.h * 0.28f, u * 1.45f, p.accent, Paint.Align.LEFT, ctx.type.label, true)
        gText("RANGE  ${ctx.formatRange()}", ctx.w * 0.812f, ctx.h * 0.37f, u * 1.85f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("CONS   ${ctx.formatInstantFuel()}", ctx.w * 0.812f, ctx.h * 0.45f, u * 1.65f, p.muted, Paint.Align.LEFT, ctx.type.digits, true)
        gText("LEAN   ${abs(t.leanAngleDeg).roundToInt()}°", ctx.w * 0.812f, ctx.h * 0.53f, u * 1.85f, p.fg, Paint.Align.LEFT, ctx.type.digits, true)
        gText("BAT    ${ctx.formatBattery()}", ctx.w * 0.812f, ctx.h * 0.62f, u * 1.75f, RL_GREEN, Paint.Align.LEFT, ctx.type.digits, true)
    }

    drawStatusRail(ctx, RailStyle.TFT)
}
