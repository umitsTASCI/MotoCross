package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeFontFamily
import com.oemcluster.pro.catalog.CustomLayerNeedleStyle
import com.oemcluster.pro.catalog.CustomLayerType
import com.oemcluster.pro.catalog.CustomTelemetryBinding
import com.oemcluster.pro.catalog.evaluateCatmullRomCurve
import com.oemcluster.pro.catalog.evaluateVisualRules
import com.oemcluster.pro.catalog.lerpArgbColor
import com.oemcluster.pro.catalog.resolveBindingNumericValue
import com.oemcluster.pro.catalog.resolveEffectiveCurvePoints
import com.oemcluster.pro.catalog.sampleCurveUniformly
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

private fun CustomGaugeFontFamily.resolveAndroidFamily(fallback: String): String = when (this) {
    CustomGaugeFontFamily.AUTO -> fallback
    CustomGaugeFontFamily.SANS, CustomGaugeFontFamily.SANS_MEDIUM -> "sans-serif"
    CustomGaugeFontFamily.SANS_LIGHT -> "sans-serif-light"
    CustomGaugeFontFamily.SANS_BLACK -> "sans-serif-black"
    CustomGaugeFontFamily.CONDENSED, CustomGaugeFontFamily.CONDENSED_LIGHT -> "sans-serif-condensed"
    CustomGaugeFontFamily.SERIF, CustomGaugeFontFamily.SERIF_LIGHT -> "serif"
    CustomGaugeFontFamily.MONO, CustomGaugeFontFamily.MONO_BOLD -> "monospace"
    CustomGaugeFontFamily.CASUAL -> "casual"
    CustomGaugeFontFamily.CURSIVE -> "cursive"
}

private fun formatBindingText(layer: CustomCanvasLayer, ctx: GaugeContext, numeric: Float): String {
    val t = ctx.telemetry
    return when (layer.binding) {
        CustomTelemetryBinding.RPM -> "${numeric.roundToInt()}"
        CustomTelemetryBinding.SPEED -> "${ctx.speedValue}"
        CustomTelemetryBinding.GEAR -> if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString()
        CustomTelemetryBinding.THROTTLE, CustomTelemetryBinding.BRAKE, CustomTelemetryBinding.FUEL_LEVEL -> "${numeric.roundToInt()}%"
        CustomTelemetryBinding.LEAN_ANGLE -> "${numeric.roundToInt()}°"
        CustomTelemetryBinding.COOLANT_TEMP -> formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)
        CustomTelemetryBinding.BATTERY_V -> "14.1V"
        CustomTelemetryBinding.BOOST_BAR -> String.format(Locale.US, "+%.2f", numeric)
        CustomTelemetryBinding.HORSEPOWER -> "${numeric.roundToInt()}"
        CustomTelemetryBinding.TORQUE_NM -> "${numeric.roundToInt()}"
        CustomTelemetryBinding.G_LATERAL, CustomTelemetryBinding.G_LONGITUDINAL -> String.format(Locale.US, "%.2f", numeric)
        CustomTelemetryBinding.TRIP_A -> ctx.formatTrip()
        CustomTelemetryBinding.ODOMETER -> "${ctx.odometerKm.roundToInt()} km"
        CustomTelemetryBinding.RANGE_KM -> ctx.formatRange()
        CustomTelemetryBinding.CLOCK -> clusterClockText(ctx.clock24h)
        CustomTelemetryBinding.LAP_TIME -> "01'41\"24"
        CustomTelemetryBinding.GPS_SATS -> "${t.gpsSatelliteCount}"
        CustomTelemetryBinding.AVG_SPEED -> "${ctx.avgSpeedKmh.roundToInt()}"
        CustomTelemetryBinding.STATIC_TEXT -> layer.staticText.ifBlank { layer.name }
    }
}

private fun normalizedLayerRatio(layer: CustomCanvasLayer, ctx: GaugeContext, numeric: Float): Float {
    val maxV = when (layer.binding) {
        CustomTelemetryBinding.RPM -> ctx.maxRpm.toFloat().coerceAtLeast(1000f)
        CustomTelemetryBinding.SPEED -> ctx.speedScaleMax.toFloat().coerceAtLeast(60f)
        CustomTelemetryBinding.BOOST_BAR -> 1.5f
        CustomTelemetryBinding.COOLANT_TEMP -> 125f
        CustomTelemetryBinding.FUEL_LEVEL, CustomTelemetryBinding.THROTTLE, CustomTelemetryBinding.BRAKE -> 100f
        else -> layer.maxValue.coerceAtLeast(1f)
    }
    val span = (maxV - layer.minValue).coerceAtLeast(1f)
    return ((numeric - layer.minValue) / span).coerceIn(0f, 1f)
}

internal fun DrawScope.drawCustomLayerCanvas(ctx: GaugeContext, cfg: CustomGaugeConfig) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry

    for (rawLayer in cfg.customLayers) {
        val layer = rawLayer.sanitized()
        val resolved = evaluateVisualRules(
            layer = layer,
            rules = cfg.canvasRules,
            telemetry = t,
            flashOn = t.shiftFlashPhaseOn,
            tripKm = ctx.tripKm,
            odometerKm = ctx.odometerKm,
            rangeKm = ctx.computedRangeKm,
            avgSpeedKmh = ctx.avgSpeedKmh,
        )
        if (!resolved.visible) continue

        val cx = w * (layer.xPct / 100f)
        val cy = h * (layer.yPct / 100f)
        val lw = w * (layer.widthPct / 100f)
        val lh = h * (layer.heightPct / 100f)
        val left = cx - lw * 0.5f
        val top = cy - lh * 0.5f

        val alpha = layer.opacity
        val primary = Color(resolved.primaryColorHex).copy(alpha = alpha)
        val accent = Color(resolved.accentColorHex).copy(alpha = alpha)
        val bgCol = Color(layer.bgColorHex).copy(alpha = alpha * 0.92f)
        val borderCol = Color(layer.borderColorHex).copy(alpha = alpha)
        val family = layer.fontFamily.resolveAndroidFamily(ctx.type.digits)

        val numeric = resolveBindingNumericValue(
            layer.binding, t, ctx.tripKm, ctx.odometerKm, ctx.computedRangeKm, ctx.avgSpeedKmh,
        )
        val ratio = normalizedLayerRatio(layer, ctx, numeric)
        val skewSlope = tan(layer.skewDeg * PI / 180.0).toFloat()

        withTransform({
            rotate(layer.rotationDeg, pivot = Offset(cx, cy))
            if (abs(skewSlope) > 0.005f) {
                translate(cx, cy)
                transform(androidx.compose.ui.graphics.Matrix().apply {
                    this[0, 1] = skewSlope
                })
                translate(-cx, -cy)
            }
        }) {
            when (layer.type) {
                CustomLayerType.SHAPE_PANEL -> {
                    val cr = CornerRadius(layer.cornerCutDp, layer.cornerCutDp)
                    drawRoundRect(bgCol, Offset(left, top), Size(lw, lh), cr)
                    if (layer.borderWidthDp > 0f) {
                        drawRoundRect(borderCol, Offset(left, top), Size(lw, lh), cr, style = Stroke(layer.borderWidthDp.dp.toPx()))
                    }
                    if (layer.glowIntensity > 0.05f) {
                        drawRect(accent.copy(alpha = alpha * layer.glowIntensity), Offset(left + 4f, top), Size((lw - 8f).coerceAtLeast(2f), 2.5f))
                    }
                }

                CustomLayerType.DIVIDER_LINE -> {
                    drawLine(accent, Offset(left, cy), Offset(left + lw, cy), strokeWidth = layer.borderWidthDp.coerceAtLeast(1f).dp.toPx(), cap = StrokeCap.Round)
                }

                CustomLayerType.TRICOLORE_STRIPE -> {
                    drawRect(primary, Offset(left, top), Size(lw * 0.34f, lh))
                    drawRect(Color.White.copy(alpha = alpha), Offset(left + lw * 0.34f, top), Size(lw * 0.32f, lh))
                    drawRect(accent, Offset(left + lw * 0.66f, top), Size(lw * 0.34f, lh))
                }

                CustomLayerType.TEXT_LABEL -> {
                    val txt = layer.staticText.ifBlank { layer.name }
                    gTextCenter(txt, cx, cy, lh * 0.72f, primary, family, true)
                }

                CustomLayerType.DIGITAL_READOUT -> {
                    val valueStr = formatBindingText(layer, ctx, numeric)
                    val unitStr = layer.unitText.ifBlank { layer.binding.defaultUnit }
                    if (layer.ghostLcdMatrix) {
                        val ghost = valueStr.map { if (it.isDigit()) '8' else it }.joinToString("")
                        gText(ghost, cx, cy + lh * 0.16f, lh * 0.70f, borderCol.copy(alpha = alpha * 0.22f), Paint.Align.CENTER, family, true, layer.italicText)
                    }
                    if (layer.glowIntensity > 0.1f) {
                        gText(valueStr, cx, cy + lh * 0.18f, lh * 0.72f, accent.copy(alpha = alpha * 0.25f * layer.glowIntensity), Paint.Align.CENTER, family, true, layer.italicText)
                    }
                    gText(valueStr, cx, cy + lh * 0.16f, lh * 0.70f, primary, Paint.Align.CENTER, family, true, layer.italicText)
                    if (unitStr.isNotBlank()) {
                        gText(unitStr, cx, top + lh * 0.94f, (lh * 0.20f).coerceAtLeast(9f), accent, Paint.Align.CENTER, ctx.type.label, true)
                    }
                }

                CustomLayerType.STATUS_BADGE_PILL -> {
                    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
                    val title = layer.staticText.ifBlank { layer.binding.name }
                    val valTxt = formatBindingText(layer, ctx, numeric)
                    val trimmedUnit = layer.unitText.trim()
                    val unitTxt = if (trimmedUnit.isNotBlank() && !valTxt.endsWith(trimmedUnit, ignoreCase = true)) {
                        if (trimmedUnit.startsWith("°") || trimmedUnit == "%") trimmedUnit else " $trimmedUnit"
                    } else ""
                    gText(title, left + lw * 0.10f, top + lh * 0.36f, min(lh * 0.24f, lw * 0.14f), Color(0xFF94A3B8).copy(alpha = alpha), Paint.Align.LEFT, ctx.type.label, true)
                    gText("$valTxt$unitTxt", left + lw * 0.90f, top + lh * 0.83f, min(lh * 0.40f, lw * 0.19f), accent, Paint.Align.RIGHT, family, true, layer.italicText)
                }

                CustomLayerType.GEAR_POD -> {
                    val border = if (ctx.isNeutral) RL_GREEN else accent
                    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = border, border = border, fillTop = bgCol, fillBot = Color(0xFF070A0E).copy(alpha = alpha))
                    val gearStr = if (ctx.isNeutral) "N" else t.currentGear.coerceIn(1, 8).toString()
                    gText("GEAR", cx, top + lh * 0.17f, lh * 0.14f, Color(0xFF8C97A8).copy(alpha = alpha), Paint.Align.CENTER, ctx.type.label, true)
                    if (layer.ghostLcdMatrix) {
                        gText("8", cx, top + lh * 0.82f, lh * 0.68f, borderCol.copy(alpha = alpha * 0.20f), Paint.Align.CENTER, family, true, layer.italicText)
                    }
                    gText(gearStr, cx, top + lh * 0.82f, lh * 0.68f, if (ctx.isNeutral) RL_GREEN else primary, Paint.Align.CENTER, family, true, layer.italicText)
                }

                CustomLayerType.SHIFT_LED_BAR -> {
                    val count = layer.segmentCount.coerceIn(4, 14)
                    val spacing = lw / count
                    val rad = min(spacing * 0.32f, lh * 0.38f)
                    for (i in 0 until count) {
                        val thr = 0.65f + (i / (count - 1).coerceAtLeast(1).toFloat()) * 0.33f
                        val col = when {
                            i >= (count * 0.72f).roundToInt() -> RL_RED
                            i >= (count * 0.45f).roundToInt() -> RL_AMBER
                            else -> accent
                        }
                        drawPhysicalShiftLed(left + spacing * (i + 0.5f), cy, rad, ratio >= thr, col)
                    }
                }

                CustomLayerType.BAR_GAUGE -> {
                    val count = layer.segmentCount.coerceIn(8, 72)
                    val segW = lw / count
                    val hasGrad = layer.gradientEndColorHex != 0L
                    for (i in 0 until count) {
                        val r = i.toFloat() / (count - 1).coerceAtLeast(1)
                        val lit = ratio >= r
                        val inRed = r >= layer.redlineRatio
                        val activeCol = if (hasGrad) Color(lerpArgbColor(resolved.primaryColorHex, layer.gradientEndColorHex, r)).copy(alpha = alpha) else primary
                        val col = when {
                            !lit && inRed -> accent.copy(alpha = alpha * (if (layer.ghostLcdMatrix) 0.14f else 0.22f))
                            !lit -> borderCol.copy(alpha = alpha * (if (layer.ghostLcdMatrix) 0.22f else 0.55f))
                            inRed -> accent
                            else -> activeCol
                        }
                        val bH = lh * (0.52f + 0.48f * r)
                        val bY = top + lh - bH
                        val x0 = left + i * segW
                        val gap = if (layer.segmented) segW * 0.20f else 0f
                        drawRect(col, Offset(x0, bY), Size((segW - gap).coerceAtLeast(1.5f), bH))
                    }
                }

                CustomLayerType.ARC_GAUGE -> {
                    val r = min(lw, lh) * 0.46f
                    val strokeW = r * 0.16f
                    val hasGrad = layer.gradientEndColorHex != 0L
                    if (layer.segmented) {
                        val segs = layer.segmentCount.coerceIn(8, 48)
                        val step = layer.sweepAngleDeg / segs
                        for (i in 0 until segs) {
                            val segR = i.toFloat() / (segs - 1).coerceAtLeast(1)
                            val ang = layer.startAngleDeg + segR * layer.sweepAngleDeg
                            val lit = ratio >= segR
                            val activeCol = if (hasGrad) Color(lerpArgbColor(resolved.primaryColorHex, layer.gradientEndColorHex, segR)).copy(alpha = alpha) else primary
                            val col = when {
                                !lit && segR >= layer.redlineRatio -> accent.copy(alpha = alpha * 0.24f)
                                !lit -> borderCol.copy(alpha = alpha * (if (layer.ghostLcdMatrix) 0.22f else 0.5f))
                                segR >= layer.redlineRatio -> accent
                                else -> activeCol
                            }
                            drawArc(col, ang, step * 0.72f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(strokeW))
                        }
                    } else {
                        drawArc(borderCol.copy(alpha = alpha * 0.45f), layer.startAngleDeg, layer.sweepAngleDeg, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(strokeW, cap = StrokeCap.Round))
                        val endCol = if (hasGrad) Color(layer.gradientEndColorHex).copy(alpha = alpha) else accent
                        val arcBrush = Brush.sweepGradient(listOf(primary, endCol, accent), center = Offset(cx, cy))
                        drawArc(arcBrush, layer.startAngleDeg, layer.sweepAngleDeg * ratio, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(strokeW, cap = StrokeCap.Round))
                    }
                }

                CustomLayerType.ANALOG_DIAL, CustomLayerType.CUSTOM_BOOST_DIAL -> {
                    val r = min(lw, lh) * 0.47f
                    if (layer.metallicBezel) {
                        drawMetallicDialBezel(cx, cy, r * 1.04f, r * 0.085f, primary)
                    }
                    drawRecessedDialFace(cx, cy, r * 0.96f, bgCol)
                    if (layer.showTicks) {
                        val majorCount = if (layer.type == CustomLayerType.CUSTOM_BOOST_DIAL) 6 else 12
                        drawTickRing(cx, cy, r * 0.86f, layer.startAngleDeg, layer.sweepAngleDeg, majorCount, 2, primary, layer.redlineRatio, ctx.u, true, family, r * 0.11f) {
                            if (layer.type == CustomLayerType.CUSTOM_BOOST_DIAL) {
                                val v = -0.5f + it * 0.33f
                                String.format(Locale.US, "%.1f", v)
                            } else {
                                it.toString()
                            }
                        }
                    }
                    if (layer.showNeedle) {
                        drawLayerNeedleByStyle(layer, cx, cy, r, ratio, ctx, primary, accent)
                    }
                    val caption = if (layer.type == CustomLayerType.CUSTOM_BOOST_DIAL) "BOOST ${formatBindingText(layer, ctx, numeric)}" else layer.staticText.ifBlank { layer.binding.defaultUnit }
                    if (caption.isNotBlank()) {
                        gText(caption, cx, cy + r * 0.56f, r * 0.14f, accent, Paint.Align.CENTER, ctx.type.label, true)
                    }
                }

                CustomLayerType.LEAN_SILHOUETTE -> {
                    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
                    val sz = min(lw, lh) * 0.42f
                    drawMotorcycleLeanSilhouette(cx, cy - lh * 0.06f, sz, t.leanAngleDeg.toFloat(), accent, primary.copy(alpha = 0.65f))
                    gText("${abs(t.leanAngleDeg).roundToInt()}°", cx, top + lh * 0.86f, lh * 0.18f, primary, Paint.Align.CENTER, family, true)
                }

                CustomLayerType.G_FORCE_METER -> {
                    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
                    val gr = min(lw, lh) * 0.36f
                    drawCircle(borderCol, gr, Offset(cx, cy), style = Stroke(1.5f))
                    drawCircle(borderCol.copy(alpha = alpha * 0.5f), gr * 0.5f, Offset(cx, cy), style = Stroke(1f))
                    drawLine(borderCol, Offset(cx - gr, cy), Offset(cx + gr, cy), 1f)
                    drawLine(borderCol, Offset(cx, cy - gr), Offset(cx, cy + gr), 1f)
                    val gx = (t.lateralG.toFloat().coerceIn(-1.2f, 1.2f) / 1.2f) * gr
                    val gy = (-t.longitudinalG.toFloat().coerceIn(-1.2f, 1.2f) / 1.2f) * gr
                    drawCircle(accent.copy(alpha = 0.3f), gr * 0.22f, Offset(cx + gx, cy + gy))
                    drawCircle(accent, gr * 0.12f, Offset(cx + gx, cy + gy))
                }

                CustomLayerType.RADAR_PANEL -> {
                    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
                    gText("ACC RADAR", left + lw * 0.08f, top + lh * 0.14f, lh * 0.09f, accent, Paint.Align.LEFT, ctx.type.label, true)
                    drawRadarHighwayGraphic(left + lw * 0.10f, top + lh * 0.22f, lw * 0.80f, lh * 0.64f, gapBars = 3, accent = accent, bsdLeft = t.isTcLampFlashing(), bsdRight = false)
                }

                CustomLayerType.FUEL_TEMP_LADDER -> {
                    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
                    val fLvl = (t.fuelLevelRatio * 6f).roundToInt().coerceIn(0, 6)
                    val tLvl = (((t.coolantTempCelsius - 45.0) / 75.0).coerceIn(0.0, 1.0) * 6.0).roundToInt()
                    gText("FUEL", left + lw * 0.26f, top + lh * 0.16f, lh * 0.10f, primary, Paint.Align.CENTER, ctx.type.label, true)
                    drawSteppedLevelBars(left + lw * 0.10f, top + lh * 0.24f, lw * 0.34f, lh * 0.66f, fLvl, 6, accent)
                    gText("TEMP", left + lw * 0.74f, top + lh * 0.16f, lh * 0.10f, primary, Paint.Align.CENTER, ctx.type.label, true)
                    drawSteppedLevelBars(left + lw * 0.56f, top + lh * 0.24f, lw * 0.34f, lh * 0.66f, tLvl, 6, RL_AMBER)
                }

                CustomLayerType.CURVE_RPM_BAR -> drawCurveRpmLayer(
                    layer = layer,
                    left = left,
                    top = top,
                    lw = lw,
                    lh = lh,
                    ratio = ratio,
                    alpha = alpha,
                    primary = primary,
                    primaryHex = resolved.primaryColorHex,
                    accent = accent,
                    borderCol = borderCol,
                )

                CustomLayerType.TURN_BY_TURN_CARD -> drawTurnByTurnLayer(
                    layer = layer,
                    left = left,
                    top = top,
                    lw = lw,
                    lh = lh,
                    alpha = alpha,
                    ctx = ctx,
                    primary = primary,
                    accent = accent,
                    bgCol = bgCol,
                    borderCol = borderCol,
                    family = family,
                )

                CustomLayerType.IMAGE_LOGO -> drawImageLogoLayer(
                    layer = layer,
                    left = left,
                    top = top,
                    cx = cx,
                    cy = cy,
                    lw = lw,
                    lh = lh,
                    alpha = alpha,
                    primary = primary,
                    accent = accent,
                    bgCol = bgCol,
                    borderCol = borderCol,
                    family = family,
                )
            }
        }
    }
}

private fun DrawScope.drawLayerNeedleByStyle(
    layer: CustomCanvasLayer,
    cx: Float,
    cy: Float,
    r: Float,
    ratio: Float,
    ctx: GaugeContext,
    primary: Color,
    accent: Color,
) {
    val angle = layer.startAngleDeg + layer.sweepAngleDeg * ratio
    when (layer.needleStyle) {
        CustomLayerNeedleStyle.TAPERED -> {
            drawTaperedNeedle(cx, cy, r * 0.76f, r * 0.17f, r * 0.028f, angle, accent, accent)
        }
        CustomLayerNeedleStyle.HOLLOW_PERIMETER -> {
            val rad = angle * PI / 180.0
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val nx = -sinA
            val ny = cosA
            val outer = r * 0.87f
            val inner = r * 0.65f
            val halfBase = r * 0.075f
            val tip = Offset(cx + cosA * inner, cy + sinA * inner)
            val b1 = Offset(cx + cosA * outer + nx * halfBase, cy + sinA * outer + ny * halfBase)
            val b2 = Offset(cx + cosA * outer - nx * halfBase, cy + sinA * outer - ny * halfBase)
            val ptr = Path().apply {
                moveTo(tip.x, tip.y); lineTo(b1.x, b1.y); lineTo(b2.x, b2.y); close()
            }
            drawPath(ptr, accent.copy(alpha = 0.25f))
            drawPath(ptr, accent, style = Stroke(width = (r * 0.028f).coerceAtLeast(2f), join = StrokeJoin.Round))
        }
        CustomLayerNeedleStyle.DUAL_CONCENTRIC -> {
            val secondaryRatio = if (ctx.peakRatio in 0f..1f) ctx.peakRatio else (ctx.speedValue / ctx.speedScaleMax.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            val secAngle = layer.startAngleDeg + layer.sweepAngleDeg * secondaryRatio
            drawTaperedNeedle(cx, cy, r * 0.54f, r * 0.12f, r * 0.022f, secAngle, primary, primary)
            drawTaperedNeedle(cx, cy, r * 0.78f, r * 0.18f, r * 0.030f, angle, accent, accent)
        }
        CustomLayerNeedleStyle.FLOATING_TIP -> {
            val innerPt = needleTipPoint(cx, cy, r * 0.52f, angle)
            val outerPt = needleTipPoint(cx, cy, r * 0.86f, angle)
            drawLine(accent.copy(alpha = 0.35f), innerPt, outerPt, strokeWidth = (r * 0.085f).coerceAtLeast(4f), cap = StrokeCap.Round)
            drawLine(accent, innerPt, outerPt, strokeWidth = (r * 0.035f).coerceAtLeast(2f), cap = StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawCurveRpmLayer(
    layer: CustomCanvasLayer,
    left: Float,
    top: Float,
    lw: Float,
    lh: Float,
    ratio: Float,
    alpha: Float,
    primary: Color,
    primaryHex: Long,
    accent: Color,
    borderCol: Color,
) {
    val controlPts = resolveEffectiveCurvePoints(layer)
    val smooth = evaluateCatmullRomCurve(controlPts, subdivisionsPerSegment = 10)
    if (smooth.size < 2) return
    val thickPx = layer.strokeThicknessDp.dp.toPx().coerceAtLeast(4f)
    val hasGrad = layer.gradientEndColorHex != 0L

    if (layer.segmented) {
        val count = layer.segmentCount.coerceIn(10, 72)
        val samples = sampleCurveUniformly(smooth, count)
        val segWidthApprox = (lw * 0.75f / count).coerceAtLeast(3f)
        for (sample in samples) {
            val cx = left + sample.point.x * lw
            val cy = top + sample.point.y * lh
            val nx = -sample.tangentY
            val ny = sample.tangentX
            val hw = segWidthApprox * 0.65f
            val hh = thickPx * (0.42f + 0.18f * sample.fraction)
            val lit = ratio >= sample.fraction
            val inRed = sample.fraction >= layer.redlineRatio
            val activeCol = if (hasGrad) Color(lerpArgbColor(primaryHex, layer.gradientEndColorHex, sample.fraction)).copy(alpha = alpha) else primary
            val col = when {
                !lit && inRed -> accent.copy(alpha = alpha * (if (layer.ghostLcdMatrix) 0.15f else 0.24f))
                !lit -> borderCol.copy(alpha = alpha * (if (layer.ghostLcdMatrix) 0.20f else 0.48f))
                inRed -> accent
                else -> activeCol
            }
            val p1 = Offset(cx - sample.tangentX * hw - nx * hh, cy - sample.tangentY * hw - ny * hh)
            val p2 = Offset(cx + sample.tangentX * hw - nx * hh, cy + sample.tangentY * hw - ny * hh)
            val p3 = Offset(cx + sample.tangentX * hw + nx * hh, cy + sample.tangentY * hw + ny * hh)
            val p4 = Offset(cx - sample.tangentX * hw + nx * hh, cy - sample.tangentY * hw + ny * hh)
            val segPath = Path().apply { moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close() }
            drawPath(segPath, col)
        }
    } else {
        val bgPath = Path().apply {
            smooth.forEachIndexed { idx, pt ->
                val x = left + pt.x * lw
                val y = top + pt.y * lh
                if (idx == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(bgPath, borderCol.copy(alpha = alpha * 0.42f), style = Stroke(width = thickPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val activeEndIdx = (smooth.lastIndex * ratio).roundToInt().coerceIn(0, smooth.lastIndex)
        if (activeEndIdx >= 1) {
            val activePath = Path().apply {
                for (i in 0..activeEndIdx) {
                    val x = left + smooth[i].x * lw
                    val y = top + smooth[i].y * lh
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            val endCol = if (hasGrad) Color(layer.gradientEndColorHex).copy(alpha = alpha) else accent
            val brush = Brush.linearGradient(listOf(primary, endCol, accent), start = Offset(left, top + lh), end = Offset(left + lw, top))
            if (layer.glowIntensity > 0.1f) {
                drawPath(activePath, accent.copy(alpha = alpha * 0.28f * layer.glowIntensity), style = Stroke(width = thickPx * 1.45f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawPath(activePath, brush, style = Stroke(width = thickPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.drawTurnByTurnLayer(
    layer: CustomCanvasLayer,
    left: Float,
    top: Float,
    lw: Float,
    lh: Float,
    alpha: Float,
    ctx: GaugeContext,
    primary: Color,
    accent: Color,
    bgCol: Color,
    borderCol: Color,
    family: String,
) {
    drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
    val arrowBox = min(lw * 0.30f, lh * 0.72f)
    val ax = left + lw * 0.16f
    val ay = top + lh * 0.50f
    val arrowPath = Path().apply {
        moveTo(ax - arrowBox * 0.22f, ay + arrowBox * 0.34f)
        lineTo(ax - arrowBox * 0.22f, ay - arrowBox * 0.08f)
        lineTo(ax + arrowBox * 0.22f, ay - arrowBox * 0.08f)
        lineTo(ax + arrowBox * 0.22f, ay - arrowBox * 0.28f)
        lineTo(ax + arrowBox * 0.44f, ay)
        lineTo(ax + arrowBox * 0.22f, ay + arrowBox * 0.28f)
        lineTo(ax + arrowBox * 0.22f, ay + arrowBox * 0.08f)
        lineTo(ax - arrowBox * 0.04f, ay + arrowBox * 0.08f)
        lineTo(ax - arrowBox * 0.04f, ay + arrowBox * 0.34f)
        close()
    }
    drawPath(arrowPath, accent)
    val distStr = layer.staticText.ifBlank { "${(950 - (ctx.speedValue * 3).coerceAtMost(780)).coerceAtLeast(80)} m" }
    val maneuverStr = layer.unitText.ifBlank { "SAĞA DÖN" }
    gText(distStr, left + lw * 0.34f, top + lh * 0.46f, min(lh * 0.38f, lw * 0.18f), primary, Paint.Align.LEFT, family, true, layer.italicText)
    gText(maneuverStr, left + lw * 0.34f, top + lh * 0.78f, min(lh * 0.20f, lw * 0.10f), accent, Paint.Align.LEFT, ctx.type.label, true)
}

private fun DrawScope.drawImageLogoLayer(
    layer: CustomCanvasLayer,
    left: Float,
    top: Float,
    cx: Float,
    cy: Float,
    lw: Float,
    lh: Float,
    alpha: Float,
    primary: Color,
    accent: Color,
    bgCol: Color,
    borderCol: Color,
    family: String,
) {
    val bmp = StudioBitmapCache.getCached(layer.imageUriString)
    if (bmp != null && bmp.width > 0 && bmp.height > 0) {
        val scale = min(lw / bmp.width.toFloat(), lh / bmp.height.toFloat())
        val dw = (bmp.width * scale).roundToInt().coerceAtLeast(1)
        val dh = (bmp.height * scale).roundToInt().coerceAtLeast(1)
        val dx = (cx - dw * 0.5f).roundToInt()
        val dy = (cy - dh * 0.5f).roundToInt()
        drawImage(image = bmp, dstOffset = IntOffset(dx, dy), dstSize = IntSize(dw, dh), alpha = alpha)
    } else {
        drawBeveledModule(left, top, lw, lh, cornerPx = layer.cornerCutDp, accentTop = accent, border = borderCol, fillTop = bgCol, fillBot = bgCol)
        val label = layer.staticText.ifBlank { "LOGO" }
        gTextCenter(label, cx, cy, min(lh * 0.42f, lw * 0.24f), primary, family, true)
    }
}

/** Stüdyo editöründe ızgara, hizalama artısı, akıllı snap çizgileri, eğri düğümleri ve tutamaçlar. */
internal fun DrawScope.drawCustomLayerEditorOverlay(
    layers: List<CustomCanvasLayer>,
    selectedLayerId: String?,
    showGrid: Boolean,
    verticalGuides: List<Float> = emptyList(),
    horizontalGuides: List<Float> = emptyList(),
) {
    val w = size.width
    val h = size.height
    if (showGrid) {
        val gridCol = Color.White.copy(alpha = 0.08f)
        for (i in 1..19) {
            val x = w * (i / 20f)
            val y = h * (i / 20f)
            drawLine(gridCol, Offset(x, 0f), Offset(x, h), strokeWidth = if (i == 10) 1.5f else 0.8f)
            drawLine(gridCol, Offset(0f, y), Offset(w, y), strokeWidth = if (i == 10) 1.5f else 0.8f)
        }
        drawLine(Color(0xFF00D4FF).copy(alpha = 0.22f), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1.4f)
        drawLine(Color(0xFF00D4FF).copy(alpha = 0.22f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.4f)
    }

    verticalGuides.forEach { xPct ->
        val gx = w * (xPct / 100f)
        drawLine(Color(0xFFFF2D78), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1.8f)
    }
    horizontalGuides.forEach { yPct ->
        val gy = h * (yPct / 100f)
        drawLine(Color(0xFFFF2D78), Offset(0f, gy), Offset(w, gy), strokeWidth = 1.8f)
    }

    val sel = layers.firstOrNull { it.id == selectedLayerId }?.sanitized() ?: return
    val cx = w * (sel.xPct / 100f)
    val cy = h * (sel.yPct / 100f)
    val lw = w * (sel.widthPct / 100f)
    val lh = h * (sel.heightPct / 100f)
    val left = cx - lw * 0.5f
    val top = cy - lh * 0.5f

    val selCol = if (sel.locked) Color(0xFFFFB020) else Color(0xFF00E5FF)
    drawRect(selCol, Offset(left, top), Size(lw, lh), style = Stroke(width = 2.0f))
    val hs = 7f
    listOf(
        Offset(left, top),
        Offset(left + lw, top),
        Offset(left, top + lh),
        Offset(left + lw, top + lh),
    ).forEach { corner ->
        drawRect(selCol, Offset(corner.x - hs * 0.5f, corner.y - hs * 0.5f), Size(hs, hs))
    }

    if (sel.type == CustomLayerType.CURVE_RPM_BAR) {
        resolveEffectiveCurvePoints(sel).forEach { pt ->
            val px = left + pt.x * lw
            val py = top + pt.y * lh
            drawCircle(Color(0xFFFFB020), radius = 5f, center = Offset(px, py))
            drawCircle(Color.Black, radius = 5f, center = Offset(px, py), style = Stroke(1.2f))
        }
    }
}
