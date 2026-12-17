package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.GaugeGeometryType
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.GpsSpeedSource
import com.oemcluster.pro.domain.GpsSpeedUiState
import com.oemcluster.pro.domain.IgnitionBootPhase
import com.oemcluster.pro.domain.RpmScalingMode
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.WheelieGaugeDisplayMode
import com.oemcluster.pro.i18n.AppLanguage
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * OEM Cluster Pro — Tam Ekran (Çerçevesiz / Edge-to-Edge) 3D Kokpit ve Gerçek Zamanlı Refleks Motoru.
 *
 * - Ekranın etrafında hiçbir ekstra dış çerçeve (housing/bezel/border) çizilmez;
 *   çerçeve yalnızca telefonun kendi fiziksel çerçevesidir.
 * - Gerçek motosiklet gösterge refleksleri:
 *   1. Kontak & Self-Check (NEEDLE_SWEEP_UP / NEEDLE_SWEEP_RETURN)
 *   2. Düşük Yağ Basıncı (OIL < 450 RPM stop halinde KIRMIZI, motor çalışınca söner)
 *   3. ABS Self-Check (< 5 km/h kalkışa kadar KEHRİBAR, >= 5 km/h söner, müdahalede hızlı flaş)
 *   4. Çekiş Kontrolü (TC / MTC / DTC / KTRC / HSTC müdahalede 8-10 Hz KEHRİBAR flaş)
 *   5. Soğuk Motor Dinamik Redline (< 65°C iken erken uyarı eşiği düşer + COLD mavi uyarı)
 *   6. Hararet Alarmı (>= 105°C iken KIRMIZI flaş + HIGH TEMP uyarısı)
 *   7. Düşük Yakıt Rezerv Uyarısı (<= %15 kehribar, <= %8 kırmızı flaş)
 *   8. 3 Kademeli Vites Değişim Işığı (Stage 1 -> Stage 2 8Hz -> Limiter 12Hz + Tam Ekran Renk Tersleme)
 *   9. 1.8s Peak Hold Devir İzi + Quickshifter (QS) Vites Geçiş Pop Animasyonu
 *   10. 500ms Yumuşak Gündüz/Gece Geçişi
 */
@Composable
fun OemClusterCanvasRenderer(
    spec: DeclarativeGaugeSpec,
    subModeIndex: Int,
    telemetry: UnifiedTelemetryState,
    rpmScalingMode: RpmScalingMode,
    wheelieDisplayMode: WheelieGaugeDisplayMode,
    useMph: Boolean,
    useFahrenheit: Boolean = false,
    clock24h: Boolean = true,
    fuelUnitCode: String = "l100km",
    chromaKeyGreenScreen: Boolean,
    oledPixelShiftOffset: Offset,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    tripKm: Double = 0.0,
    odometerKm: Double = 0.0,
    sessionKm: Double = 0.0,
    tripBKm: Double = 0.0,
    showStatusRail: Boolean = true,
    activeBike: BikeMechanicalProfile? = null,
    best0to60Sec: Double = 0.0,
    best0to100Sec: Double = 0.0,
    peakSpeedKmh: Double = 0.0,
    peakLeanLeftDeg: Double = 0.0,
    peakLeanRightDeg: Double = 0.0,
    avgSpeedKmh: Double = 0.0,
    rideTimeSeconds: Double = 0.0,
    gpsHudEnabled: Boolean = false,
    gpsState: GpsSpeedUiState = GpsSpeedUiState()
) {
    val palette = rememberPalette(spec, telemetry)
    val subMode = if (spec.availableSubModes.isNotEmpty()) {
        spec.availableSubModes[subModeIndex.coerceIn(0, spec.availableSubModes.lastIndex)]
    } else "Road"

    val rawSpeed = telemetry.displayedSpeedKmh
    val speedValue = (if (useMph) rawSpeed * 0.621371 else rawSpeed).roundToInt()
    val speedUnit = if (useMph) "mph" else "km/h"
    val speedScaleMax = computeSpeedScaleMax(spec, activeBike, useMph)

    val (mappedRpm, maxRpm, redlineRpm) = computeRpmMapping(spec, telemetry, rpmScalingMode)
    val rpmRatio = (mappedRpm / maxRpm).toFloat().coerceIn(0f, 1f)
    val rawRedlineRatio = (redlineRpm / maxRpm).toFloat().coerceIn(0.55f, 0.96f)

    // Soğuk Motor Dinamik Redline Refleksi (< 65°C iken erken uyarı bölgesi aşağı çekilir)
    val coldEngineFactor = if (telemetry.coolantTempCelsius < 65.0) {
        ((65.0 - telemetry.coolantTempCelsius) / 45.0).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val effectiveRedlineRatio = (rawRedlineRatio - coldEngineFactor * 0.14f).coerceIn(0.48f, rawRedlineRatio)

    val peakRpm = if (rpmScalingMode == RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE && telemetry.bikeRevLimiterRpm > 0) {
        (telemetry.peakHoldRpm / telemetry.bikeRevLimiterRpm) * spec.gaugeMaxRpm
    } else telemetry.peakHoldRpm
    val peakRatio = if (spec.hasPeakHoldTrail) (peakRpm / maxRpm).toFloat().coerceIn(0f, 1f) else -1f

    val instantFuelL100Km = computeInstantFuelConsumptionL100Km(telemetry, activeBike)
    val avgFuelL100Km = activeBike?.avgFuelConsumptionLPer100Km ?: 5.2
    val tankLiters = activeBike?.fuelTankCapacityLiters ?: 16.0
    val blendedL100 = (avgFuelL100Km * 0.7 + instantFuelL100Km * 0.3).coerceIn(1.8, 16.0)
    val computedRangeKm = ((tankLiters * telemetry.fuelLevelRatio.coerceIn(0f, 1f)) / blendedL100 * 100.0).coerceIn(0.0, 999.0)

    val type = rememberTypeStyle(spec)
    var imagePreloadTick by remember { mutableIntStateOf(0) }
    val imageUris = spec.customConfig?.customLayers
        ?.mapNotNull { it.imageUriString.takeIf(String::isNotBlank) }
        .orEmpty()
    if (imageUris.isNotEmpty()) {
        val context = LocalContext.current
        LaunchedEffect(imageUris) {
            StudioBitmapCache.preloadUris(context, imageUris)
            imagePreloadTick++
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (imagePreloadTick < 0) return@Canvas
        if (chromaKeyGreenScreen) {
            drawRect(Color(0xFF00FF00))
        }

        withTransform({
            translate(oledPixelShiftOffset.x, oledPixelShiftOffset.y)
        }) {
            val w = size.width
            val h = size.height
            val wide = w >= h * 1.05f
            val u = min(w, h) / 100f

            val ctx = GaugeContext(
                spec = spec,
                telemetry = telemetry,
                palette = palette,
                type = type,
                subMode = subMode,
                subModeIndex = subModeIndex,
                w = w,
                h = h,
                wide = wide,
                u = u,
                speedValue = speedValue,
                speedUnit = speedUnit,
                speedScaleMax = speedScaleMax,
                mappedRpm = mappedRpm,
                maxRpm = maxRpm,
                redlineRpm = redlineRpm,
                rpmRatio = rpmRatio,
                redlineRatio = effectiveRedlineRatio,
                peakRatio = peakRatio,
                isNeutral = telemetry.isNeutral || telemetry.currentGear == 0,
                isClutchPulled = telemetry.isClutchPulled,
                language = language,
                wheelieMode = wheelieDisplayMode,
                chromaKey = chromaKeyGreenScreen,
                tripKm = tripKm,
                odometerKm = odometerKm,
                sessionKm = sessionKm,
                tripBKm = tripBKm,
                showStatusRail = showStatusRail,
                useMph = useMph,
                useFahrenheit = useFahrenheit,
                clock24h = clock24h,
                fuelUnitCode = fuelUnitCode,
                activeBike = activeBike,
                best0to60Sec = best0to60Sec,
                best0to100Sec = best0to100Sec,
                peakSpeedKmh = peakSpeedKmh,
                peakLeanLeftDeg = peakLeanLeftDeg,
                peakLeanRightDeg = peakLeanRightDeg,
                avgSpeedKmh = avgSpeedKmh,
                rideTimeSeconds = rideTimeSeconds,
                instantFuelL100Km = instantFuelL100Km,
                avgFuelL100Km = avgFuelL100Km,
                computedRangeKm = computedRangeKm,
                gpsHudEnabled = gpsHudEnabled,
                gpsState = gpsState
            )

            if (!chromaKeyGreenScreen) {
                drawBackdrop(ctx)
            }

            if (telemetry.ignitionBootPhase == IgnitionBootPhase.OEM_SPLASH_LOGO) {
                drawBootScreen(ctx)
                return@withTransform
            }

            // CUSTOM kategorisi: kullanıcı/hazır kompozisyon motoru OEM dağıtıcısından önce gelir.
            if (spec.customConfig != null) {
                drawCustomGauge(ctx)
            } else if (!drawBrandSignatureCluster(ctx)) {
                when (spec.geometryType) {
                    GaugeGeometryType.BOOMERANG_BAR_TFT -> drawBoomerangTft(ctx)
                    GaugeGeometryType.CURVED_SWEEP_BAR_TFT -> drawCurvedSweepTft(ctx)
                    GaugeGeometryType.CIRCULAR_RING_TFT -> drawCircularRingTft(ctx)
                    GaugeGeometryType.SHARP_HORIZONTAL_EVO_TFT -> drawSharpHorizontalEvo(ctx)
                    GaugeGeometryType.SYMMETRIC_PINCER_BAR_TFT -> drawSymmetricPincer(ctx)
                    GaugeGeometryType.CENTRAL_ANALOG_HYBRID_LCD -> drawCentralAnalogHybrid(ctx)
                    GaugeGeometryType.FIVE_DIAL_HAYABUSA_HYBRID -> drawHayabusaFiveDial(ctx)
                    GaugeGeometryType.DUAL_CLASSIC_ANALOG -> drawDualClassicAnalog(ctx)
                    GaugeGeometryType.SINGLE_PUCK_ROUND_TFT_LCD -> drawSinglePuck(ctx)
                    GaugeGeometryType.F1_DIGITAL_ARC_BAR -> drawF1DigitalArc(ctx)
                    GaugeGeometryType.RALLY_TOWER_VERTICAL_TFT -> drawRallyTower(ctx)
                    GaugeGeometryType.PANORAMIC_SPLIT_TFT -> drawPanoramicSplit(ctx)
                }
            }

            if (wheelieDisplayMode != WheelieGaugeDisplayMode.HIDDEN_OEM_PURE) {
                drawWheelieOverlay(ctx)
            }

            if (gpsHudEnabled) {
                drawGpsHud(ctx)
            }
        }
    }
}

private fun computeInstantFuelConsumptionL100Km(
    t: UnifiedTelemetryState,
    bike: BikeMechanicalProfile?
): Double {
    val baseAvg = bike?.avgFuelConsumptionLPer100Km ?: 5.2
    val rpmNorm = t.normalizedRpmRatio.coerceIn(0.05, 1.15)
    val loadFactor = 0.55 + rpmNorm * 0.85 + (if (t.rpmRateOfChangePerSec > 400.0) 0.28 else 0.0)
    return (baseAvg * loadFactor).coerceIn(1.2, 24.0)
}

internal data class GaugePalette(
    val bg: Color,
    val fg: Color,
    val accent: Color,
    val stage1: Color,
    val shiftNow: Color,
    val muted: Color,
    val panel: Color,
    val track: Color,
    val isLightBg: Boolean
)

internal data class GaugeTypeStyle(
    val digits: String,
    val label: String,
    val condensed: Boolean,
    val serif: Boolean
)

internal data class GaugeContext(
    val spec: DeclarativeGaugeSpec,
    val telemetry: UnifiedTelemetryState,
    val palette: GaugePalette,
    val type: GaugeTypeStyle,
    val subMode: String,
    val subModeIndex: Int,
    val w: Float,
    val h: Float,
    val wide: Boolean,
    val u: Float,
    val speedValue: Int,
    val speedUnit: String,
    val speedScaleMax: Int,
    val mappedRpm: Double,
    val maxRpm: Double,
    val redlineRpm: Double,
    val rpmRatio: Float,
    val redlineRatio: Float,
    val peakRatio: Float,
    val isNeutral: Boolean,
    val isClutchPulled: Boolean = false,
    val language: AppLanguage,
    val wheelieMode: WheelieGaugeDisplayMode,
    val chromaKey: Boolean,
    val tripKm: Double = 0.0,
    val odometerKm: Double = 0.0,
    val sessionKm: Double = 0.0,
    val tripBKm: Double = 0.0,
    val showStatusRail: Boolean = true,
    val useMph: Boolean = false,
    val useFahrenheit: Boolean = false,
    val clock24h: Boolean = true,
    val fuelUnitCode: String = "l100km",
    val activeBike: BikeMechanicalProfile? = null,
    val best0to60Sec: Double = 0.0,
    val best0to100Sec: Double = 0.0,
    val peakSpeedKmh: Double = 0.0,
    val peakLeanLeftDeg: Double = 0.0,
    val peakLeanRightDeg: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val rideTimeSeconds: Double = 0.0,
    val instantFuelL100Km: Double = 5.0,
    val avgFuelL100Km: Double = 5.0,
    val computedRangeKm: Double = 220.0,
    val gpsHudEnabled: Boolean = false,
    val gpsState: GpsSpeedUiState = GpsSpeedUiState()
)

private fun rememberPalette(spec: DeclarativeGaugeSpec, t: UnifiedTelemetryState): GaugePalette {
    val dayBg = Color(spec.dayBgColorHex)
    val nightBg = Color(spec.nightBgColorHex)
    val dayFg = Color(spec.dayPrimaryColorHex)
    val nightFg = Color(spec.nightPrimaryColorHex)
    val accent = Color(spec.accentBrandColorHex)
    val stage1 = Color(spec.stage1ShiftColorHex)
    val shiftNow = Color(spec.stage2InvertBgColorHex)

    val k = t.nightModeTransitionFactor.coerceIn(0f, 1f)
    var bg = lerp(dayBg, nightBg, k)
    var fg = lerp(dayFg, nightFg, k)

    if (t.fullColorInversionActive && t.shiftFlashPhaseOn) {
        bg = Color(spec.stage2InvertBgColorHex)
        fg = Color(spec.stage2InvertFgColorHex)
    }

    val lum = 0.299f * bg.red + 0.587f * bg.green + 0.114f * bg.blue
    val isLight = lum > 0.55f
    val muted = fg.copy(alpha = if (isLight) 0.58f else 0.52f)
    val panel = if (isLight) {
        lerp(bg, Color.Black, 0.07f)
    } else {
        lerp(bg, Color.White, 0.055f)
    }
    val track = fg.copy(alpha = if (isLight) 0.14f else 0.12f)

    return GaugePalette(
        bg = bg,
        fg = fg,
        accent = accent,
        stage1 = stage1,
        shiftNow = shiftNow,
        muted = muted,
        panel = panel,
        track = track,
        isLightBg = isLight
    )
}

private fun rememberTypeStyle(spec: DeclarativeGaugeSpec): GaugeTypeStyle {
    return when {
        spec.displayCategory == GaugeDisplayCategory.RETRO_CLASSIC ->
            GaugeTypeStyle("serif", "sans-serif", condensed = false, serif = true)
        spec.displayCategory == GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD ->
            GaugeTypeStyle("monospace", "sans-serif-condensed", condensed = true, serif = false)
        spec.brand in setOf("Ducati", "Aprilia", "MV Agusta", "Ferrari", "Lamborghini", "Bimota") ->
            GaugeTypeStyle("sans-serif-condensed", "sans-serif-condensed", condensed = true, serif = false)
        spec.brand in setOf("Harley-Davidson", "Indian", "Royal Enfield", "Triumph", "Moto Guzzi", "Norton") ->
            GaugeTypeStyle("sans-serif", "sans-serif", condensed = false, serif = false)
        else ->
            GaugeTypeStyle("sans-serif-condensed", "sans-serif", condensed = true, serif = false)
    }
}

private fun computeRpmMapping(
    spec: DeclarativeGaugeSpec,
    t: UnifiedTelemetryState,
    mode: RpmScalingMode
): Triple<Double, Double, Double> {
    return when (mode) {
        RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE -> {
            val lim = t.bikeRevLimiterRpm.coerceAtLeast(1000.0)
            val mapped = (t.actualEngineRpm / lim) * spec.gaugeMaxRpm
            Triple(mapped, spec.gaugeMaxRpm, spec.gaugeRedlineRpm)
        }
        RpmScalingMode.MODE_B_NATIVE_1_TO_1 -> {
            val scaleMax = max(spec.gaugeMaxRpm, t.bikeRevLimiterRpm + 500.0)
            val redline = if (t.bikeRedlineRpm > 0.0) t.bikeRedlineRpm else spec.gaugeRedlineRpm
            Triple(t.actualEngineRpm, scaleMax, redline)
        }
    }
}

private fun computeSpeedScaleMax(
    spec: DeclarativeGaugeSpec,
    activeBike: BikeMechanicalProfile?,
    useMph: Boolean
): Int {
    val skin = spec.skinId
    val rawKmh = when {
        skin.contains("340") || skin.contains("hayabusa_gen1") -> 340
        skin.contains("h2") || skin.contains("hayabusa") || skin.contains("zx14") || skin.contains("zzr1400") -> 320
        activeBike != null -> {
            val topGear = activeBike.effectiveGearCount
            val topKmh = activeBike.theoreticalSpeedKmh(topGear, activeBike.revLimiterRpm)
            val step = 20
            (((topKmh * 1.08) / step).roundToInt() * step).coerceIn(140, 340)
        }
        spec.gaugeMaxRpm >= 13500.0 -> 300
        spec.gaugeMaxRpm >= 11000.0 -> 260
        spec.displayCategory == GaugeDisplayCategory.RETRO_CLASSIC -> 200
        else -> 220
    }
    return if (useMph) {
        (((rawKmh * 0.621371) / 20.0).roundToInt() * 20).coerceIn(100, 220)
    } else {
        rawKmh
    }
}

/**
 * Tam Ekran (Çerçevesiz) Arka Plan:
 * Hiçbir dış çerçeve/kutu çizilmez; yalnızca telefonun kendi çerçevesi sınır oluşturur.
 */
private fun DrawScope.drawBackdrop(ctx: GaugeContext) {
    val p = ctx.palette
    drawRect(p.bg)

    // 3D Derinlikli Radyal OEM Ambiyans Aydınlatması
    val center = Offset(ctx.w * 0.5f, ctx.h * 0.42f)
    val radius = max(ctx.w, ctx.h) * 0.78f
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                p.accent.copy(alpha = if (p.isLightBg) 0.06f else 0.14f),
                Color.Transparent
            ),
            center = center,
            radius = radius
        )
    )

    // Hararet (>= 105°C) Ambiyans Uyarısı (çerçevesiz)
    if (ctx.telemetry.coolantTempCelsius >= 105.0 && ctx.telemetry.shiftFlashPhaseOn) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    RL_RED.copy(alpha = 0.22f),
                    Color.Transparent,
                    RL_RED.copy(alpha = 0.16f)
                )
            )
        )
    }
}

private fun DrawScope.drawBootScreen(ctx: GaugeContext) {
    val p = ctx.palette
    val cx = ctx.w * 0.5f
    val cy = ctx.h * 0.46f

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(p.accent.copy(alpha = 0.25f), Color.Transparent),
            center = Offset(cx, cy),
            radius = ctx.u * 34f
        ),
        radius = ctx.u * 34f,
        center = Offset(cx, cy)
    )

    drawCircle(
        color = p.accent,
        radius = ctx.u * 14f,
        center = Offset(cx, cy - ctx.u * 6f),
        style = Stroke(width = ctx.u * 0.85f)
    )
    drawBrandMark(ctx.spec, p, cx, cy - ctx.u * 6f, ctx.u * 9f, ctx.u)

    gText(
        text = ctx.spec.brand.uppercase(),
        x = cx,
        y = cy + ctx.u * 13f,
        size = ctx.u * 5.8f,
        color = p.fg,
        align = Paint.Align.CENTER,
        family = ctx.type.label,
        bold = true,
        spacing = 0.18f
    )
    gText(
        text = ctx.spec.modelName.uppercase(),
        x = cx,
        y = cy + ctx.u * 18.5f,
        size = ctx.u * 2.5f,
        color = p.accent,
        align = Paint.Align.CENTER,
        family = ctx.type.label,
        bold = false,
        spacing = 0.10f
    )

    val barW = ctx.w * 0.36f
    val barH = ctx.u * 0.9f
    val bx = cx - barW * 0.5f
    val by = cy + ctx.u * 23f
    drawRoundRect(
        color = p.track,
        topLeft = Offset(bx, by),
        size = Size(barW, barH),
        cornerRadius = CornerRadius(barH, barH)
    )
    drawRoundRect(
        color = p.accent,
        topLeft = Offset(bx, by),
        size = Size(barW * 0.72f, barH),
        cornerRadius = CornerRadius(barH, barH)
    )
    gText(
        text = "ECU SELF-CHECK  •  OIL ON  •  ABS CHECK",
        x = cx,
        y = by + ctx.u * 3.8f,
        size = ctx.u * 1.65f,
        color = p.muted,
        align = Paint.Align.CENTER,
        family = ctx.type.label,
        bold = true,
        spacing = 0.14f
    )
}

private fun DrawScope.drawWheelieOverlay(ctx: GaugeContext) {
    val p = ctx.palette
    val t = ctx.telemetry
    val angle = t.wheelieAngleDeg.coerceIn(0.0, 65.0)
    val ratio = (angle / 50.0).toFloat().coerceIn(0f, 1f)
    val active = t.isWheelieActive
    val color = when {
        angle >= 42.0 -> Color(0xFFFF1744)
        angle >= 26.0 -> Color(0xFFFFAB00)
        else -> Color(0xFF00E676)
    }

    val shouldShow = when (ctx.wheelieMode) {
        WheelieGaugeDisplayMode.HIDDEN_OEM_PURE -> false
        WheelieGaugeDisplayMode.SMART_AUTO_POPUP -> angle >= 4.0 || t.isWheelieSummaryVisible
        WheelieGaugeDisplayMode.ALWAYS_VISIBLE -> true
    }
    if (!shouldShow) return

    val w = ctx.u * 31f
    val h = ctx.u * 15.5f
    val x = ctx.w - w - ctx.u * 2.5f
    val y = ctx.u * 2.5f
    drawRoundRect(
        color = p.bg.copy(alpha = 0.90f),
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(ctx.u * 1.5f, ctx.u * 1.5f)
    )
    drawRoundRect(
        color = color.copy(alpha = if (active) 0.85f else 0.35f),
        topLeft = Offset(x, y),
        size = Size(ctx.u * 0.55f, h),
        cornerRadius = CornerRadius(ctx.u * 0.3f, ctx.u * 0.3f)
    )
    gText(
        text = "PITCH / WHEELIE",
        x = x + ctx.u * 1.8f,
        y = y + ctx.u * 2.7f,
        size = ctx.u * 1.35f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.08f
    )
    if (!active && t.isWheelieSummaryVisible) {
        gText(
            text = "SON",
            x = x + w - ctx.u * 1.6f,
            y = y + ctx.u * 2.7f,
            size = ctx.u * 1.35f,
            color = p.accent,
            align = Paint.Align.RIGHT,
            family = ctx.type.label,
            bold = true,
            spacing = 0.10f
        )
    }
    gText(
        text = "+${angle.roundToInt()}°",
        x = x + ctx.u * 1.8f,
        y = y + ctx.u * 7.4f,
        size = ctx.u * 4.5f,
        color = color,
        align = Paint.Align.LEFT,
        family = ctx.type.digits,
        bold = true
    )
    val runSec = t.currentWheelieDurationSec.coerceAtLeast(0.0)
    val runM = t.currentWheelieDistanceMeters.coerceAtLeast(0.0)
    gText(
        text = "%.1f s   ·   %.0f m".format(runSec, runM),
        x = x + ctx.u * 1.8f,
        y = y + ctx.u * 10.4f,
        size = ctx.u * 1.8f,
        color = p.fg.copy(alpha = 0.86f),
        align = Paint.Align.LEFT,
        family = ctx.type.digits,
        bold = true
    )
    gText(
        text = "REKOR %.0f°  ·  %.1f s  ·  %.0f m".format(
            t.maxWheelieAngleDeg,
            t.longestWheelieDurationSec,
            t.longestWheelieDistanceMeters
        ),
        x = x + ctx.u * 1.8f,
        y = y + ctx.u * 13.2f,
        size = ctx.u * 1.35f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.04f
    )
    val arcCenter = Offset(x + w - ctx.u * 4.4f, y + h * 0.46f)
    val arcR = ctx.u * 3.1f
    drawArc(
        color = p.track,
        startAngle = 180f,
        sweepAngle = 140f,
        useCenter = false,
        topLeft = Offset(arcCenter.x - arcR, arcCenter.y - arcR),
        size = Size(arcR * 2, arcR * 2),
        style = Stroke(width = ctx.u * 0.9f, cap = StrokeCap.Round)
    )
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 140f * ratio,
        useCenter = false,
        topLeft = Offset(arcCenter.x - arcR, arcCenter.y - arcR),
        size = Size(arcR * 2, arcR * 2),
        style = Stroke(width = ctx.u * 0.9f, cap = StrokeCap.Round)
    )
}

/**
 * GPS HUD — SpeedView / X-TRACK tarzı konum paneli.
 *
 * Sol üstte hız, kaynak (DOPPLER / KONUM FARKI), pusula gülü, uydu sayısı,
 * yatay doğruluk ve irtifa. Uydu sayısı 0 olsa da geçerli konum fix'i varsa
 * hız gösterilir; yalnızca gerçekten fix yokken "aranıyor" moduna düşer.
 */
private fun DrawScope.drawGpsHud(ctx: GaugeContext) {
    val p = ctx.palette
    val g = ctx.gpsState
    val u = ctx.u
    val w = u * 37f
    val h = u * 15.5f
    val x = u * 2.5f
    val y = u * 2.5f

    drawRoundRect(
        color = p.bg.copy(alpha = 0.90f),
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(u * 1.5f, u * 1.5f)
    )
    val sourceColor = when (g.source) {
        GpsSpeedSource.DOPPLER -> RL_GREEN
        GpsSpeedSource.POSITION -> RL_CYAN
        GpsSpeedSource.NONE -> RL_AMBER
    }
    drawRoundRect(
        color = if (g.hasFix) sourceColor.copy(alpha = 0.85f) else p.muted.copy(alpha = 0.5f),
        topLeft = Offset(x, y),
        size = Size(u * 0.55f, h),
        cornerRadius = CornerRadius(u * 0.3f, u * 0.3f)
    )

    gText(
        text = "GPS HIZ",
        x = x + u * 1.8f,
        y = y + u * 2.7f,
        size = u * 1.35f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.10f
    )
    gText(
        text = if (g.hasFix) g.sourceLabel else "FIX YOK",
        x = x + w - u * 1.6f,
        y = y + u * 2.7f,
        size = u * 1.30f,
        color = if (g.hasFix) sourceColor else p.muted,
        align = Paint.Align.RIGHT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.08f
    )

    if (!g.hasFix) {
        gText(
            text = "KONUM BEKLENİYOR",
            x = x + u * 1.8f,
            y = y + u * 7.6f,
            size = u * 2.5f,
            color = p.fg.copy(alpha = 0.70f),
            align = Paint.Align.LEFT,
            family = ctx.type.digits,
            bold = true,
            spacing = 0.04f
        )
        gText(
            text = "Konum izni + açık gökyüzü gerekir",
            x = x + u * 1.8f,
            y = y + u * 10.7f,
            size = u * 1.35f,
            color = p.muted,
            align = Paint.Align.LEFT,
            family = ctx.type.label,
            bold = true
        )
        return
    }

    val shownSpeed = if (ctx.useMph) g.speedKmh * 0.621371 else g.speedKmh
    gText(
        text = "%.1f".format(shownSpeed.coerceAtLeast(0.0)),
        x = x + u * 1.8f,
        y = y + u * 8.4f,
        size = u * 5.0f,
        color = sourceColor,
        align = Paint.Align.LEFT,
        family = ctx.type.digits,
        bold = true
    )
    gText(
        text = if (ctx.useMph) "mph" else "km/h",
        x = x + u * 1.8f,
        y = y + u * 10.9f,
        size = u * 1.5f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.06f
    )

    // Pusula gülü: ekran yukarısı = aracın burnu; iğne manyetik yönü gösterir.
    val ccx = x + w - u * 5.2f
    val ccy = y + u * 6.6f
    val cr = u * 3.1f
    drawCircle(color = p.track, radius = cr, center = Offset(ccx, ccy), style = Stroke(u * 0.45f))
    listOf(0.0, 90.0, 180.0, 270.0).forEachIndexed { idx, deg ->
        val rad = Math.toRadians(deg)
        val inner = if (idx == 0) cr * 0.62f else cr * 0.80f
        drawLine(
            color = if (idx == 0) p.accent else p.muted.copy(alpha = 0.75f),
            start = Offset(ccx + sin(rad).toFloat() * inner, ccy - cos(rad).toFloat() * inner),
            end = Offset(ccx + sin(rad).toFloat() * cr, ccy - cos(rad).toFloat() * cr),
            strokeWidth = u * 0.38f,
            cap = StrokeCap.Round
        )
    }
    val headRad = Math.toRadians(g.bearingDeg)
    val headDx = sin(headRad).toFloat()
    val headDy = -cos(headRad).toFloat()
    drawLine(
        color = sourceColor,
        start = Offset(ccx, ccy),
        end = Offset(ccx + headDx * cr * 0.78f, ccy + headDy * cr * 0.78f),
        strokeWidth = u * 0.75f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = p.fg.copy(alpha = 0.55f),
        start = Offset(ccx, ccy),
        end = Offset(ccx - headDx * cr * 0.55f, ccy - headDy * cr * 0.55f),
        strokeWidth = u * 0.55f,
        cap = StrokeCap.Round
    )
    drawCircle(color = sourceColor, radius = u * 0.55f, center = Offset(ccx, ccy))

    val heading = ((g.bearingDeg % 360.0) + 360.0) % 360.0
    val cardinal = when (heading.toInt()) {
        in 315..359, in 0..44 -> "N"
        in 45..134 -> "E"
        in 135..224 -> "S"
        else -> "W"
    }
    gTextCenter(
        text = "$cardinal ${heading.roundToInt()}°",
        x = ccx,
        y = ccy + cr + u * 1.6f,
        size = u * 1.5f,
        color = p.fg.copy(alpha = 0.88f),
        family = ctx.type.digits
    )

    val sats = if (g.satelliteCount > 0) "${g.satelliteCount}" else "—"
    val altText = if (g.hasAltitude) "  ·  %.0f m".format(g.altitudeM) else ""
    gText(
        text = "SAT $sats · ±%.1f m · hız ±%.2f m/s%s".format(
            g.horizontalAccuracyM,
            g.accuracyMs,
            altText
        ),
        x = x + u * 1.8f,
        y = y + u * 13.6f,
        size = u * 1.35f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.digits,
        bold = true
    )
}
