package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 307 modelin aynı şablonu paylaşmasını engelleyen deterministik yerleşim seçici.
 *
 * Aynı renderer ailesine düşen her model, kendi skin kimliğinden türetilen sabit bir
 * varyant indeksi alır. İndeks çalışma zamanında değişmez; aynı model her açılışta
 * aynı yerleşimi çizer, farklı modeller ise aynı ailede farklı kompozisyonlara dağılır.
 *
 * FNV-1a kullanılır: String.hashCode() kadar çakışmaya açık değildir ve JVM sürümüne
 * göre değişmez.
 */
internal fun stableLayoutVariant(key: String, buckets: Int): Int {
    require(buckets > 0) { "buckets must be positive" }
    var hash = -2128831035 // 2166136261 FNV offset basis (signed Int)
    for (ch in key) {
        hash = hash xor ch.code
        hash *= 16777619
    }
    return (hash and 0x7FFF_FFFF) % buckets
}

/** Model kimliği + numarası ile kararlı varyant indeksi. */
internal fun GaugeContext.layoutVariant(buckets: Int): Int =
    stableLayoutVariant("${spec.skinId}#${spec.modelNumber}", buckets)

/**
 * Negatif LCD / TFT ailelerinde kullanılan yapısal kompozisyonlar.
 * Her form, devir elemanının biçimini ve hız/vites yerleşimini kökten değiştirir;
 * böylece aynı donanım ailesindeki modeller birbirinin kopyası olmaz.
 */
internal enum class LcdForm {
    ARC_LEFT,
    ARC_RIGHT,
    BAR_TOP,
    BAR_BOTTOM,
    VERTICAL_LEFT,
    VERTICAL_RIGHT,
    DUAL_VERTICAL,
    RING_LEFT,
    RING_RIGHT,
    STAIRCASE,
    SPLIT_COLUMNS,
    DOT_MATRIX
}

/** Model kimliğine göre kararlı form seçimi (verilen havuz içinden). */
internal fun GaugeContext.formOf(vararg forms: LcdForm): LcdForm =
    forms[layoutVariant(forms.size)]

internal fun DrawScope.drawLcdHeader(ctx: GaugeContext, accent: Color, title: String? = null) {
    val p = ctx.palette
    drawBrandMark(ctx.spec, p, ctx.w * 0.055f, ctx.h * 0.075f, ctx.u * 4.2f, ctx.u, accent)
    gText(
        text = title ?: ctx.spec.modelName.substringBefore(" (").uppercase(),
        x = ctx.w * 0.105f,
        y = ctx.h * 0.082f,
        size = ctx.u * 1.60f,
        color = accent,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.08f
    )
    gText(
        text = clusterClockText(ctx.clock24h),
        x = ctx.w * 0.96f,
        y = ctx.h * 0.082f,
        size = ctx.u * 2.0f,
        color = p.fg,
        align = Paint.Align.RIGHT,
        family = ctx.type.digits,
        bold = true
    )
}

/** Ana kompozisyon: devir elemanı + hız + vites + mod. */
internal fun DrawScope.drawLcdForm(ctx: GaugeContext, form: LcdForm, accent: Color = ctx.palette.accent) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val railH = if (ctx.showStatusRail) h * 0.082f else 0f
    val top = h * 0.16f
    val bottom = h - railH - u * 4.2f
    val digits = ctx.type.digits
    val labels = ctx.type.label

    when (form) {
        LcdForm.ARC_LEFT, LcdForm.ARC_RIGHT -> {
            val mirrored = form == LcdForm.ARC_RIGHT
            val arcW = w * 0.86f
            val cxArc = w * 0.5f
            val sag = h * 0.185f
            val radius = (arcW * arcW / 4f + sag * sag) / (2f * sag)
            val sweep = (2f * asin((arcW / 2f) / radius) * 180f / PI.toFloat())
            val cyArc = top + u * 1.5f + radius
            drawSegmentedArc(
                cxArc, cyArc, radius,
                if (mirrored) 270f - sweep * 0.5f else 270f - sweep * 0.5f,
                sweep, 30,
                ctx.rpmRatio, u * 3.6f, accent, p.track,
                ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 0.45f
            )
            var rpm = 0
            while (rpm <= ctx.maxRpm.roundToInt()) {
                val frac = rpm / ctx.maxRpm.toFloat()
                val pt = polar(cxArc, cyArc, radius - u * 5.6f, 270f - sweep * 0.5f + sweep * frac)
                gTextCenter((rpm / 1000).toString(), pt.x, pt.y, u * 1.85f, if (frac >= ctx.redlineRatio) RL_RED else p.muted, labels)
                rpm += if (ctx.maxRpm <= 11000.0) 2000 else 2000
            }
            drawSpeed(ctx.speedValue, ctx.speedUnit, w * (if (mirrored) 0.60f else 0.40f), h * 0.615f, u * 22.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * (if (mirrored) 0.26f else 0.76f), h * 0.535f, u * 14.5f, accent, p.fg, digits)
            gText(
                text = "RANGE ${ctx.formatRange()}  •  ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}",
                x = w * (if (mirrored) 0.96f else 0.04f),
                y = bottom,
                size = u * 1.65f,
                color = if (t.isLowFuelReserve()) RL_AMBER else p.muted,
                align = if (mirrored) Paint.Align.RIGHT else Paint.Align.LEFT,
                family = labels,
                bold = true
            )
            drawSubModeChip(ctx, w * (if (mirrored) 0.96f else 0.04f), bottom - u * 4.0f, alignRight = mirrored, small = true)
        }

        LcdForm.BAR_TOP, LcdForm.BAR_BOTTOM -> {
            val barBottom = form == LcdForm.BAR_BOTTOM
            val barY = if (barBottom) h * 0.665f else top + u * 1.0f
            val barH = u * 4.6f
            val left = w * 0.045f
            val right = w * 0.955f
            val segments = 42
            val segW = (right - left) / segments
            val filled = (ctx.rpmRatio * segments).roundToInt()
            for (i in 0 until segments) {
                val inRed = i.toFloat() / segments >= ctx.redlineRatio
                val col = when {
                    i < filled && inRed -> RL_RED
                    i < filled -> accent
                    inRed -> RL_RED.copy(alpha = 0.22f)
                    else -> p.track
                }
                drawRoundRect(col, Offset(left + i * segW, barY), Size(segW * 0.76f, barH), CornerRadius(u * 0.22f, u * 0.22f))
            }
            var rpm = 0
            while (rpm <= ctx.maxRpm.roundToInt()) {
                val frac = rpm / ctx.maxRpm.toFloat()
                gText(
                    (rpm / 1000).toString(),
                    left + (right - left) * frac,
                    barY + barH + u * 3.1f,
                    u * 1.75f,
                    if (frac >= ctx.redlineRatio) RL_RED else p.muted,
                    Paint.Align.CENTER,
                    labels,
                    true
                )
                rpm += 2000
            }
            val speedY = if (barBottom) h * 0.395f else h * 0.560f
            drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.42f, speedY, u * 21.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * 0.77f, speedY - u * 2.0f, u * 14.5f, accent, p.fg, digits)
            gText("x1000 r/min", w * 0.955f, barY - u * 1.6f, u * 1.35f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.06f)
            drawSubModeChip(ctx, w * 0.04f, bottom, small = true)
        }

        LcdForm.VERTICAL_LEFT, LcdForm.VERTICAL_RIGHT -> {
            val rightSide = form == LcdForm.VERTICAL_RIGHT
            val barX = if (rightSide) w * 0.905f else w * 0.055f
            val barW = u * 3.4f
            val barTop = top
            val barH = bottom - barTop - u * 1.0f
            drawLinearBar(barX, barTop, barW, barH, ctx.rpmRatio, accent, p.track, ctx.redlineRatio, RL_RED, barW * 0.5f, vertical = true)
            val labelX = if (rightSide) barX - u * 2.2f else barX + barW + u * 2.2f
            val labelAlign = if (rightSide) Paint.Align.RIGHT else Paint.Align.LEFT
            for (i in 0..4) {
                val frac = i / 4f
                gText(
                    ((ctx.maxRpm * (1f - frac)) / 1000.0).roundToInt().toString(),
                    labelX,
                    barTop + barH * frac + u * 0.6f,
                    u * 1.45f,
                    p.muted,
                    labelAlign,
                    labels,
                    true
                )
            }
            gText("RPM", if (rightSide) barX - u * 1.0f else barX + u * 1.0f, barTop - u * 2.2f, u * 1.3f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.10f)
            drawSpeed(ctx.speedValue, ctx.speedUnit, w * (if (rightSide) 0.42f else 0.55f), h * 0.455f, u * 22.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * (if (rightSide) 0.42f else 0.55f), h * 0.650f, u * 14.0f, accent, p.fg, digits)
            gText(
                text = "ODO ${ctx.formatOdometer()}  •  ${ctx.formatTrip()}",
                x = w * (if (rightSide) 0.90f else 0.055f),
                y = bottom,
                size = u * 1.6f,
                color = p.muted,
                align = if (rightSide) Paint.Align.RIGHT else Paint.Align.LEFT,
                family = digits,
                bold = true
            )
            drawSubModeChip(ctx, w * (if (rightSide) 0.90f else 0.055f), bottom - u * 3.9f, alignRight = rightSide, small = true)
        }

        LcdForm.DUAL_VERTICAL -> {
            val barTop = top
            val barH = bottom - barTop - u * 4.0f
            val barW = u * 3.0f
            drawLinearBar(w * 0.085f, barTop, barW, barH, ctx.rpmRatio, accent, p.track, ctx.redlineRatio, RL_RED, barW * 0.5f, vertical = true)
            drawLinearBar(w * 0.885f, barTop, barW, barH, t.fuelLevelRatio, if (t.isLowFuelReserve()) RL_AMBER else accent, p.track, 0.90f, RL_RED, barW * 0.5f, vertical = true)
            for (i in 0..4) {
                val frac = i / 4f
                gText(((ctx.maxRpm * (1f - frac)) / 1000.0).roundToInt().toString(), w * 0.085f - u * 1.8f, barTop + barH * frac + u * 0.6f, u * 1.40f, p.muted, Paint.Align.RIGHT, labels, true)
            }
            gText("RPM", w * 0.085f + barW * 0.5f, barTop - u * 2.2f, u * 1.3f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.10f)
            gText("F", w * 0.885f + barW * 0.5f, barTop - u * 2.0f, u * 1.4f, p.muted, Paint.Align.CENTER, labels, true)
            gText("E", w * 0.885f + barW * 0.5f, barTop + barH + u * 3.4f, u * 1.4f, if (t.isLowFuelReserve()) RL_RED else p.muted, Paint.Align.CENTER, labels, true)
            gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), w * 0.885f + barW * 0.5f, barTop + barH + u * 6.4f, u * 1.35f, if (t.isOverheating()) RL_RED else p.muted, Paint.Align.CENTER, labels, true)
            drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.50f, h * 0.430f, u * 23.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * 0.50f, h * 0.610f, u * 14.0f, accent, p.fg, digits)
            drawSubModeChip(ctx, w * 0.50f, bottom, alignCenter = true, small = true)
        }

        LcdForm.RING_LEFT, LcdForm.RING_RIGHT -> {
            val rightSide = form == LcdForm.RING_RIGHT
            val cx = w * (if (rightSide) 0.715f else 0.285f)
            val cy = (top + bottom) * 0.5f + u * 1.0f
            val r = min((bottom - top) * 0.46f, w * 0.215f)
            drawSegmentedArc(cx, cy, r, 135f, 270f, 40, ctx.rpmRatio, u * 3.8f, accent, p.track, ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 0.9f)
            drawCircle(p.bg.copy(alpha = 0.86f), r - u * 3.8f, Offset(cx, cy))
            var rpm = 0
            while (rpm <= ctx.maxRpm.roundToInt()) {
                val frac = rpm / ctx.maxRpm.toFloat()
                val pt = polar(cx, cy, r - u * 5.4f, 135f + 270f * frac)
                gTextCenter((rpm / 1000).toString(), pt.x, pt.y, u * 1.65f, if (frac >= ctx.redlineRatio) RL_RED else p.muted, labels)
                rpm += 2000
            }
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, cy + u * 2.0f, u * 12.5f, p.fg, p.muted, digits)
            gText("x1000 r/min", cx, cy + r * 0.58f, u * 1.25f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.07f)
            val sideX = if (rightSide) w * 0.06f else w * 0.94f
            val sideAlign = if (rightSide) Paint.Align.LEFT else Paint.Align.RIGHT
            drawGearBadge(ctx.gearText, ctx.isNeutral, sideX + (if (rightSide) u * 5.4f else -u * 5.4f), h * 0.360f, u * 15.0f, accent, p.fg, digits)
            gText("${ctx.mappedRpm.roundToInt()}", sideX, h * 0.505f, u * 6.4f, accent, sideAlign, digits, true)
            gText("r/min", sideX, h * 0.545f, u * 1.35f, p.muted, sideAlign, labels, true)
            gText("RANGE ${ctx.formatRange()}", sideX, h * 0.625f, u * 1.75f, p.fg, sideAlign, digits, true)
            gText("${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}  •  ${ctx.formatAvgFuel()}", sideX, h * 0.675f, u * 1.55f, p.muted, sideAlign, labels, true)
            drawSubModeChip(ctx, sideX, bottom, alignRight = !rightSide, small = true)
        }

        LcdForm.STAIRCASE -> {
            drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.46f, h * 0.375f, u * 23.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * 0.80f, h * 0.335f, u * 14.0f, accent, p.fg, digits)
            val left = w * 0.055f
            val right = w * 0.945f
            val baseline = h * 0.745f
            val segments = 30
            val segW = (right - left) / segments
            val filled = (ctx.rpmRatio * segments).roundToInt()
            val maxH = h * 0.185f
            for (i in 0 until segments) {
                val inRed = i.toFloat() / segments >= ctx.redlineRatio
                val hh = h * 0.040f + maxH * i / (segments - 1f)
                val col = when {
                    i < filled && inRed -> RL_RED
                    i < filled -> accent
                    inRed -> RL_RED.copy(alpha = 0.22f)
                    else -> p.track
                }
                drawRoundRect(col, Offset(left + i * segW, baseline - hh), Size(segW * 0.70f, hh), CornerRadius(u * 0.2f, u * 0.2f))
            }
            gText("0", left, baseline + u * 2.8f, u * 1.55f, p.muted, Paint.Align.LEFT, labels, true)
            gText((ctx.maxRpm / 1000).roundToInt().toString(), right, baseline + u * 2.8f, u * 1.55f, RL_RED, Paint.Align.RIGHT, labels, true)
            gText("x1000 r/min", w * 0.5f, baseline + u * 2.8f, u * 1.30f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.07f)
            drawSubModeChip(ctx, w * 0.045f, bottom, small = true)
        }

        LcdForm.SPLIT_COLUMNS -> {
            val colTop = top
            val colBottom = bottom - u * 2.0f
            val colH = colBottom - colTop
            // Sol sütun: devir
            drawLinearBar(w * 0.055f, colTop, u * 2.8f, colH, ctx.rpmRatio, accent, p.track, ctx.redlineRatio, RL_RED, u * 1.2f, vertical = true)
            gText("${(ctx.mappedRpm / 1000.0).coerceAtLeast(0.0).let { String.format(java.util.Locale.US, "%.1f", it) }}", w * 0.105f, colTop + u * 6.0f, u * 5.2f, accent, Paint.Align.LEFT, digits, true)
            gText("x1000 rpm", w * 0.105f, colTop + u * 9.2f, u * 1.35f, p.muted, Paint.Align.LEFT, labels, true)
            gText("RPM MAX ${(ctx.maxRpm / 1000).roundToInt()}", w * 0.105f, colTop + u * 12.0f, u * 1.3f, p.muted, Paint.Align.LEFT, labels, true)
            // Sağ sütun: yol bilgisayarı
            val rx = w * 0.945f
            gText("RANGE", rx, colTop + u * 2.4f, u * 1.3f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.08f)
            gText(ctx.formatRange(), rx, colTop + u * 5.8f, u * 2.4f, p.fg, Paint.Align.RIGHT, digits, true)
            gText("FUEL", rx, colTop + u * 9.4f, u * 1.3f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.08f)
            gText("${(t.fuelLevelRatio * 100).roundToInt()}%", rx, colTop + u * 12.8f, u * 2.2f, if (t.isLowFuelReserve()) RL_AMBER else p.fg, Paint.Align.RIGHT, digits, true)
            gText(formatTemp(t.coolantTempCelsius, ctx.useFahrenheit), rx, colTop + u * 16.0f, u * 2.0f, if (t.isOverheating()) RL_RED else p.muted, Paint.Align.RIGHT, digits, true)
            // Merkez: hız + vites
            drawSpeed(ctx.speedValue, ctx.speedUnit, w * 0.50f, h * 0.445f, u * 24.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * 0.50f, h * 0.625f, u * 14.5f, accent, p.fg, digits)
            drawSubModeChip(ctx, w * 0.50f, bottom, alignCenter = true, small = true)
        }

        LcdForm.DOT_MATRIX -> {
            val cx = w * 0.50f
            val blockW = w * 0.46f
            val blockH = h * 0.155f
            val blockTop = top + u * 1.0f
            val cols = 24
            val rows = 3
            val stepX = blockW / cols
            val stepY = blockH / rows
            val lit = (ctx.rpmRatio * cols).roundToInt()
            for (c in 0 until cols) {
                val inRed = c.toFloat() / cols >= ctx.redlineRatio
                for (r in 0 until rows) {
                    val on = c < lit
                    val col = when {
                        on && inRed -> RL_RED
                        on -> accent
                        inRed -> RL_RED.copy(alpha = 0.18f)
                        else -> p.track
                    }
                    drawCircle(col, u * 0.62f, Offset(cx - blockW / 2f + stepX * (c + 0.5f), blockTop + stepY * (r + 0.5f)))
                }
            }
            gText("x1000 r/min", cx + blockW / 2f, blockTop - u * 1.6f, u * 1.3f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.06f)
            drawSpeed(ctx.speedValue, ctx.speedUnit, cx, blockTop + blockH + u * 10.0f, u * 22.0f, p.fg, p.muted, digits)
            drawGearBadge(ctx.gearText, ctx.isNeutral, w * 0.185f, blockTop + blockH + u * 6.0f, u * 14.0f, accent, p.fg, digits)
            gText("${ctx.mappedRpm.roundToInt()}", w * 0.815f, blockTop + blockH + u * 5.0f, u * 3.6f, accent, Paint.Align.CENTER, digits, true)
            gText("RPM", w * 0.815f, blockTop + blockH + u * 8.4f, u * 1.25f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.10f)
            drawSubModeChip(ctx, w * 0.04f, bottom, small = true)
            gText("ODO ${ctx.formatOdometer()}", w * 0.96f, bottom, u * 1.6f, p.muted, Paint.Align.RIGHT, digits, true)
        }
    }
}
