package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeTypography
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.label
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * CUSTOM kategorisinin bağımsız kompozisyon motoru.
 *
 * OEM dağıtıcısından tamamen ayrıdır: 307 OEM kadranın piksel yerleşimi bu dosyadaki
 * hiçbir değişiklikten etkilenmez. Kullanıcı formu (12 yapı), tipografiyi, paleti ve
 * bileşen setini seçer; bu motor yalnızca seçilenleri çizer.
 *
 * Yerleşim iskelesi (tüm formlar bunu paylaşır, hiçbir öğe üst üste binmez):
 *   0.112h başlık çizgisi · 0.148h shift şeridi · 0.192h..0.700h kadran gövdesi
 *   0.728h.. veri iskelesi · en altta durum şeridi.
 */
internal fun DrawScope.drawCustomGauge(ctx: GaugeContext) {
    val cfg = ctx.spec.customConfig ?: return
    val p = ctx.palette
    val u = ctx.u
    val h = ctx.h
    val accent = Color(cfg.accentColorHex)
    val secondary = Color(cfg.secondaryColorHex)
    val digits = cfg.typography.digitFamily()
    val labels = cfg.typography.labelFamily()
    val italic = cfg.typography == CustomGaugeTypography.RACING

    val railH = if (ctx.showStatusRail) h * 0.082f else 0f
    val mainTop = h * 0.192f
    val mainBottom = h * 0.700f
    val dockTop = h * 0.728f
    val dockBottom = h - railH - u * 2.0f

    drawCustomHeader(ctx, cfg, accent, secondary)
    drawCustomShiftBar(ctx, cfg, accent, secondary)

    when (cfg.form) {
        CustomGaugeForm.ARC_LEFT, CustomGaugeForm.ARC_RIGHT ->
            drawCustomArc(ctx, cfg, accent, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.BAR_TOP, CustomGaugeForm.BAR_BOTTOM ->
            drawCustomBar(ctx, cfg, accent, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.VERTICAL_LEFT, CustomGaugeForm.VERTICAL_RIGHT ->
            drawCustomVertical(ctx, cfg, accent, secondary, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.DUAL_VERTICAL ->
            drawCustomDualVertical(ctx, cfg, accent, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.RING_LEFT, CustomGaugeForm.RING_RIGHT ->
            drawCustomRing(ctx, cfg, accent, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.STAIRCASE ->
            drawCustomStaircase(ctx, cfg, accent, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.SPLIT_COLUMNS ->
            drawCustomSplitColumns(ctx, cfg, accent, secondary, digits, labels, italic, mainTop, mainBottom)

        CustomGaugeForm.DOT_MATRIX ->
            drawCustomDotMatrix(ctx, cfg, accent, digits, labels, italic, mainTop, mainBottom)
    }

    drawCustomDock(ctx, cfg, accent, digits, labels, dockTop, dockBottom)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  BAŞLIK, AMBLEM VE SHIFT ŞERİDİ
 * ===================================================================================== */

private fun DrawScope.drawCustomHeader(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val labels = cfg.typography.labelFamily()
    val digits = cfg.typography.digitFamily()

    drawCustomEmblem(
        cx = w * 0.058f,
        cy = h * 0.058f,
        radius = u * 3.8f,
        accent = accent,
        secondary = secondary,
        name = cfg.name
    )

    gText(
        text = cfg.name.uppercase(Locale.US).take(28),
        x = w * 0.108f,
        y = h * 0.052f,
        size = u * 1.90f,
        color = p.fg,
        align = Paint.Align.LEFT,
        family = labels,
        bold = true,
        spacing = 0.10f
    )
    gText(
        text = if (cfg.isBuiltIn) "MOTOCROSS  //  HAZIR TASARIM" else "MOTOCROSS  //  KENDI TASARIM",
        x = w * 0.108f,
        y = h * 0.080f,
        size = u * 1.10f,
        color = accent.copy(alpha = 0.92f),
        align = Paint.Align.LEFT,
        family = labels,
        bold = true,
        spacing = 0.16f
    )
    gText(
        text = "${cfg.typography.shortTag()}  ·  ${cfg.form.shortCode()}",
        x = w * 0.108f,
        y = h * 0.100f,
        size = u * 0.95f,
        color = p.muted,
        align = Paint.Align.LEFT,
        family = labels,
        bold = true,
        spacing = 0.18f
    )
    gText(
        text = clusterClockText(ctx.clock24h),
        x = w * 0.960f,
        y = h * 0.052f,
        size = u * 2.05f,
        color = p.fg,
        align = Paint.Align.RIGHT,
        family = digits,
        bold = true
    )
    gText(
        text = "REDLINE ${ctx.redlineRpm.roundToInt()}  ·  MAX ${ctx.maxRpm.roundToInt()}",
        x = w * 0.960f,
        y = h * 0.080f,
        size = u * 1.05f,
        color = p.muted,
        align = Paint.Align.RIGHT,
        family = digits,
        bold = true,
        spacing = 0.08f
    )

    drawLine(
        color = accent.copy(alpha = 0.32f),
        start = Offset(w * 0.045f, h * 0.112f),
        end = Offset(w * 0.955f, h * 0.112f),
        strokeWidth = u * 0.18f
    )
    drawLine(
        color = secondary.copy(alpha = 0.55f),
        start = Offset(w * 0.045f, h * 0.112f),
        end = Offset(w * 0.180f, h * 0.112f),
        strokeWidth = u * 0.42f
    )
}

private fun DrawScope.drawCustomEmblem(
    cx: Float,
    cy: Float,
    radius: Float,
    accent: Color,
    secondary: Color,
    name: String
) {
    val points = 6
    val path = Path()
    for (i in 0 until points) {
        val pt = polar(cx, cy, radius, -90f + i * (360f / points))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    path.close()
    drawPath(path, accent.copy(alpha = 0.16f))
    drawPath(path, accent, style = Stroke(width = radius * 0.10f))

    val initials = name.trim()
        .split(" ", "_", "-")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.take(1).uppercase(Locale.US) }
        .ifBlank { "MX" }
    gTextCenter(initials, cx, cy, radius * 0.78f, accent, family = "sans-serif-condensed", bold = true)
    drawCircle(secondary, radius * 0.13f, Offset(cx + radius * 0.92f, cy - radius * 0.78f))
}

private fun DrawScope.drawCustomShiftBar(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color
) {
    if (!cfg.shows(CustomGaugeWidget.SHIFT_LEDS)) return
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val count = 13
    val span = w * 0.64f
    val y = h * 0.148f
    val step = span / (count - 1).coerceAtLeast(1)
    val x0 = w * 0.5f - span * 0.5f
    val ledW = min(step * 0.62f, u * 4.6f)
    val ledH = u * 1.50f
    val ratio = ctx.rpmRatio
    val flashing = ctx.telemetry.fullColorInversionActive && ctx.telemetry.shiftFlashPhaseOn

    for (i in 0 until count) {
        val frac = i / (count - 1f)
        val lit = ratio >= 0.60f + frac * 0.36f
        val base = when {
            frac >= 0.82f -> RL_RED
            frac >= 0.55f -> secondary
            else -> accent
        }
        val col = when {
            flashing && lit -> Color.White
            lit -> base
            else -> base.copy(alpha = 0.15f)
        }
        val lx = x0 + i * step - ledW * 0.5f
        if (lit) {
            drawRoundRect(
                color = base.copy(alpha = 0.28f),
                topLeft = Offset(lx - u * 0.35f, y - ledH * 0.5f - u * 0.35f),
                size = Size(ledW + u * 0.7f, ledH + u * 0.7f),
                cornerRadius = CornerRadius(ledH, ledH)
            )
        }
        drawRoundRect(
            color = col,
            topLeft = Offset(lx, y - ledH * 0.5f),
            size = Size(ledW, ledH),
            cornerRadius = CornerRadius(ledH * 0.5f, ledH * 0.5f)
        )
    }
}

/* =====================================================================================
 *  12 YAPISAL FORM
 * ===================================================================================== */

private fun DrawScope.drawCustomArc(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val arcW = w * 0.88f
    val sag = h * 0.135f
    // Yay, hesaplanan kiriş genişliğinden taşmayacak şekilde türetilir: yayın ekran
    // kenarlarından kırpılması bu formda yapısal olarak imkânsızdır.
    val radius = (arcW * arcW / 4f + sag * sag) / (2f * sag)
    val sweep = (2f * asin(((arcW / 2f) / radius).coerceIn(0f, 1f)) * 180f / PI.toFloat())
        .coerceIn(18f, 170f)
    val cxArc = w * 0.5f
    val cyArc = mainTop + u * 1.2f + radius
    val startAngle = 270f - sweep * 0.5f

    drawSegmentedArc(
        cxArc, cyArc, radius,
        startAngle, sweep, 36,
        ctx.rpmRatio, u * 4.0f, accent, p.track,
        ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 0.45f
    )

    var rpm = 0
    while (rpm <= ctx.maxRpm.roundToInt()) {
        val frac = rpm / ctx.maxRpm.toFloat()
        val pt = polar(cxArc, cyArc, radius - u * 4.8f, startAngle + sweep * frac)
        gTextCenter(
            (rpm / 1000).toString(), pt.x, pt.y, u * 1.55f,
            if (frac >= ctx.redlineRatio) RL_RED else p.muted, labels
        )
        rpm += 2000
    }

    val mirrored = cfg.form == CustomGaugeForm.ARC_RIGHT
    val speedX = w * (if (mirrored) 0.60f else 0.40f)
    val speedY = h * 0.545f
    customSpeed(ctx, cfg, speedX, speedY, u * 20.0f, digits, italic)
    customGear(ctx, cfg, w * (if (mirrored) 0.25f else 0.75f), speedY - u * 0.6f, u * 13.0f, accent, digits)
    customRpmText(ctx, cfg, speedX, speedY + u * 5.8f, u * 1.95f, accent, digits, Paint.Align.CENTER)
}

private fun DrawScope.drawCustomBar(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val barBottom = cfg.form == CustomGaugeForm.BAR_BOTTOM
    val left = w * 0.05f
    val right = w * 0.95f
    val barH = u * 4.0f
    val barY = if (barBottom) mainBottom - barH - u * 1.2f else mainTop
    val labelsY = if (barBottom) barY - u * 2.4f else barY + barH + u * 3.2f
    val segments = 48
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
        drawRoundRect(
            col,
            Offset(left + i * segW, barY),
            Size(segW * 0.74f, barH),
            CornerRadius(u * 0.22f, u * 0.22f)
        )
    }
    var rpm = 0
    while (rpm <= ctx.maxRpm.roundToInt()) {
        val frac = rpm / ctx.maxRpm.toFloat()
        gText(
            (rpm / 1000).toString(),
            left + (right - left) * frac,
            labelsY,
            u * 1.60f,
            if (frac >= ctx.redlineRatio) RL_RED else p.muted,
            Paint.Align.CENTER,
            labels,
            true
        )
        rpm += 2000
    }
    gText(
        "x1000 r/min",
        left,
        if (barBottom) labelsY - u * 2.6f else labelsY + u * 2.6f,
        u * 1.10f,
        p.muted.copy(alpha = 0.8f),
        Paint.Align.LEFT,
        labels,
        true,
        spacing = 0.05f
    )

    // Hız bloğu çubuğun hemen altında/üstünde değil, gövdenin boş kalan yarısında
    // dikey olarak ortalanır; böylece ne çubuk etiketleriyle ne de dock ile çakışır.
    val speedY = if (barBottom) h * 0.455f else h * 0.520f
    customSpeed(ctx, cfg, w * 0.42f, speedY, u * 20.0f, digits, italic)
    customGear(ctx, cfg, w * 0.78f, speedY, u * 13.0f, accent, digits)
    // Dijital devir, vites rozetinin ALTINA değil hızın altına yazılır: "GEAR"
    // etiketiyle üst üste binmesi bu yerleşimde yapısal olarak imkânsızdır.
    customRpmText(ctx, cfg, w * 0.42f, speedY + u * 6.4f, u * 1.85f, accent, digits, Paint.Align.CENTER)
}

private fun DrawScope.drawCustomVertical(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val rightSide = cfg.form == CustomGaugeForm.VERTICAL_RIGHT
    val barW = u * 3.2f
    val barX = if (rightSide) w * 0.900f else w * 0.062f
    val barTop = mainTop + u * 1.0f
    val barH = mainBottom - barTop - u * 3.0f

    drawLinearBar(
        barX, barTop, barW, barH,
        ctx.rpmRatio, accent, p.track,
        ctx.redlineRatio, RL_RED, barW * 0.5f, vertical = true
    )
    // Kırmızı çizgi işareti: dolu bölge kırmızıya dönmeden önce eşiği gösterir.
    val redY = barTop + barH * (1f - ctx.redlineRatio)
    drawLine(
        RL_RED.copy(alpha = 0.9f),
        Offset(barX - u * 0.5f, redY),
        Offset(barX + barW + u * 0.5f, redY),
        strokeWidth = u * 0.30f
    )

    // Ölçek çentikleri barın dış kenarında; rakamlar iç kenarda kalır.
    for (i in 0..10) {
        val frac = i / 10f
        val ty = barTop + barH * (1f - frac)
        val tx = if (rightSide) barX + barW + u * 0.4f else barX - u * 0.4f
        val dir = if (rightSide) 1f else -1f
        drawLine(
            accent.copy(alpha = if (i % 2 == 0) 0.55f else 0.28f),
            Offset(tx, ty),
            Offset(tx + dir * u * 1.4f, ty),
            strokeWidth = u * 0.22f
        )
    }

    val labelX = if (rightSide) barX - u * 2.2f else barX + barW + u * 2.2f
    val labelAlign = if (rightSide) Paint.Align.RIGHT else Paint.Align.LEFT
    for (i in 0..4) {
        val frac = i / 4f
        gText(
            ((ctx.maxRpm * (1f - frac)) / 1000.0).roundToInt().toString(),
            labelX,
            barTop + barH * frac + u * 0.6f,
            u * 1.40f,
            p.muted,
            labelAlign,
            labels,
            true
        )
    }
    gText(
        "RPM",
        barX + barW * 0.5f,
        barTop - u * 1.9f,
        u * 1.20f,
        p.muted,
        Paint.Align.CENTER,
        labels,
        true,
        spacing = 0.10f
    )

    val speedX = if (rightSide) w * 0.475f else w * 0.525f
    val speedY = h * 0.500f
    customRpmText(ctx, cfg, speedX, speedY - u * 19.5f, u * 2.10f, accent, digits, Paint.Align.CENTER)
    customSpeed(ctx, cfg, speedX, speedY, u * 21.0f, digits, italic)
    customGear(ctx, cfg, speedX, speedY + u * 10.4f, u * 13.0f, accent, digits)

    // Barın karşısındaki boş alan üç kısa ölçümle doldurulur; hiçbiri diğerine değmez.
    val infoX = if (rightSide) w * 0.092f else w * 0.908f
    val infoAlign = if (rightSide) Paint.Align.LEFT else Paint.Align.RIGHT
    verticalInfoColumn(
        ctx, cfg, infoX, infoAlign, accent, secondary, digits, labels,
        listOf(
            Triple("REDLINE", ctx.redlineRpm.roundToInt().toString(), secondary),
            Triple("MAX", ctx.maxRpm.roundToInt().toString(), p.fg),
            Triple("PEAK", ((ctx.peakRatio.coerceIn(0f, 1f)) * ctx.maxRpm).roundToInt().toString(), accent)
        )
    )
}

private fun DrawScope.verticalInfoColumn(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    align: Paint.Align,
    accent: Color,
    secondary: Color,
    digits: String,
    labels: String,
    entries: List<Triple<String, String, Color>>
) {
    val p = ctx.palette
    val u = ctx.u
    val h = ctx.h
    val w = ctx.w
    val top = h * 0.248f
    val step = h * 0.115f
    entries.forEachIndexed { index, (caption, value, tone) ->
        val y = top + step * index
        gText(
            caption,
            x,
            y,
            u * 1.25f,
            p.muted,
            align,
            labels,
            true,
            spacing = 0.18f
        )
        gText(value, x, y + u * 6.4f, u * 3.60f, tone, align, digits, true)
        drawLine(
            accent.copy(alpha = 0.20f),
            Offset(
                if (align == Paint.Align.RIGHT) x - w * 0.10f else x,
                y + u * 8.2f
            ),
            Offset(
                if (align == Paint.Align.RIGHT) x else x + w * 0.10f,
                y + u * 8.2f
            ),
            strokeWidth = u * 0.14f
        )
    }
}

private fun DrawScope.drawCustomDualVertical(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val h = ctx.h
    val w = ctx.w
    val barTop = mainTop
    val barH = mainBottom - barTop - u * 5.0f
    val barW = u * 3.0f

    drawLinearBar(w * 0.090f, barTop, barW, barH, ctx.rpmRatio, accent, p.track, ctx.redlineRatio, RL_RED, barW * 0.5f, true)
    val dualRedY = barTop + barH * (1f - ctx.redlineRatio)
    drawLine(
        RL_RED.copy(alpha = 0.9f),
        Offset(w * 0.090f - u * 0.5f, dualRedY),
        Offset(w * 0.090f + barW + u * 0.5f, dualRedY),
        strokeWidth = u * 0.30f
    )
    val fuelColor = if (t.isLowFuelReserve()) RL_AMBER else accent
    drawLinearBar(w * 0.880f, barTop, barW, barH, t.fuelLevelRatio, fuelColor, p.track, 0.90f, RL_RED, barW * 0.5f, true)

    for (i in 0..4) {
        val frac = i / 4f
        gText(
            ((ctx.maxRpm * (1f - frac)) / 1000.0).roundToInt().toString(),
            w * 0.090f - u * 1.8f,
            barTop + barH * frac + u * 0.6f,
            u * 1.35f,
            p.muted,
            Paint.Align.RIGHT,
            labels,
            true
        )
    }
    gText("RPM", w * 0.090f + barW * 0.5f, barTop - u * 1.9f, u * 1.20f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.10f)
    gText("F", w * 0.880f + barW * 0.5f, barTop - u * 1.7f, u * 1.30f, p.muted, Paint.Align.CENTER, labels, true)
    gText("E", w * 0.880f + barW * 0.5f, barTop + barH + u * 2.8f, u * 1.30f, if (t.isLowFuelReserve()) RL_RED else p.muted, Paint.Align.CENTER, labels, true)
    gText(
        formatTemp(t.coolantTempCelsius, ctx.useFahrenheit),
        w * 0.880f + barW * 0.5f,
        barTop + barH + u * 5.6f,
        u * 1.30f,
        if (t.isOverheating()) RL_RED else p.muted,
        Paint.Align.CENTER,
        labels,
        true
    )

    val speedY = h * 0.500f
    customRpmText(ctx, cfg, w * 0.5f, speedY - u * 19.5f, u * 2.10f, accent, digits, Paint.Align.CENTER)
    customSpeed(ctx, cfg, w * 0.5f, speedY, u * 21.0f, digits, italic)
    customGear(ctx, cfg, w * 0.5f, speedY + u * 10.2f, u * 13.0f, accent, digits)
}

private fun DrawScope.drawCustomRing(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val rightSide = cfg.form == CustomGaugeForm.RING_RIGHT
    val cx = w * (if (rightSide) 0.715f else 0.285f)
    val cy = (mainTop + mainBottom) * 0.5f
    val r = min((mainBottom - mainTop) * 0.46f, w * 0.215f)

    drawSegmentedArc(cx, cy, r, 135f, 270f, 40, ctx.rpmRatio, u * 3.8f, accent, p.track, ctx.redlineRatio, RL_RED, ctx.peakRatio, Color.White, 0.9f)
    drawCircle(p.bg.copy(alpha = 0.84f), r - u * 3.9f, Offset(cx, cy))
    var rpm = 0
    while (rpm <= ctx.maxRpm.roundToInt()) {
        val frac = rpm / ctx.maxRpm.toFloat()
        val pt = polar(cx, cy, r - u * 5.6f, 135f + 270f * frac)
        gTextCenter((rpm / 1000).toString(), pt.x, pt.y, u * 1.55f, if (frac >= ctx.redlineRatio) RL_RED else p.muted, labels)
        rpm += 2000
    }
    customRpmText(ctx, cfg, cx, cy + u * 1.2f, u * 5.4f, accent, digits, Paint.Align.CENTER)

    val sideX = if (rightSide) w * 0.060f else w * 0.940f
    val sideAlign = if (rightSide) Paint.Align.LEFT else Paint.Align.RIGHT
    customSpeed(ctx, cfg, sideX, cy - u * 6.2f, u * 21.0f, digits, italic, sideAlign)
    customGear(
        ctx, cfg,
        sideX + (if (rightSide) u * 6.4f else -u * 6.4f),
        cy + u * 5.4f,
        u * 14.0f,
        accent,
        digits
    )
}

private fun DrawScope.drawCustomStaircase(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h

    val speedY = h * 0.420f
    customSpeed(ctx, cfg, w * 0.42f, speedY, u * 21.0f, digits, italic)
    customGear(ctx, cfg, w * 0.80f, speedY - u * 0.4f, u * 13.5f, accent, digits)
    customRpmText(ctx, cfg, w * 0.42f, speedY + u * 7.6f, u * 1.90f, accent, digits, Paint.Align.CENTER)

    val left = w * 0.055f
    val right = w * 0.945f
    val baseline = mainBottom - u * 4.6f
    val segments = 34
    val segW = (right - left) / segments
    val filled = (ctx.rpmRatio * segments).roundToInt()
    val maxH = h * 0.085f
    for (i in 0 until segments) {
        val inRed = i.toFloat() / segments >= ctx.redlineRatio
        val hh = u * 1.4f + maxH * i / (segments - 1f)
        val col = when {
            i < filled && inRed -> RL_RED
            i < filled -> accent
            inRed -> RL_RED.copy(alpha = 0.22f)
            else -> p.track
        }
        drawRoundRect(
            col,
            Offset(left + i * segW, baseline - hh),
            Size(segW * 0.68f, hh),
            CornerRadius(u * 0.2f, u * 0.2f)
        )
    }
    gText("0", left, baseline + u * 2.7f, u * 1.45f, p.muted, Paint.Align.LEFT, labels, true)
    gText((ctx.maxRpm / 1000).roundToInt().toString(), right, baseline + u * 2.7f, u * 1.45f, RL_RED, Paint.Align.RIGHT, labels, true)
    gText("x1000 r/min", w * 0.5f, baseline + u * 2.7f, u * 1.15f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.07f)
}

private fun DrawScope.drawCustomSplitColumns(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h

    val colTop = mainTop
    val colBottom = mainBottom - u * 3.0f
    drawLinearBar(w * 0.055f, colTop, u * 2.7f, colBottom - colTop, ctx.rpmRatio, accent, p.track, ctx.redlineRatio, RL_RED, u * 1.1f, true)
    val splitRedY = colTop + (colBottom - colTop) * (1f - ctx.redlineRatio)
    drawLine(
        RL_RED.copy(alpha = 0.9f),
        Offset(w * 0.055f - u * 0.5f, splitRedY),
        Offset(w * 0.055f + u * 3.2f, splitRedY),
        strokeWidth = u * 0.30f
    )
    gText("RPM", w * 0.055f + u * 1.35f, colTop - u * 1.6f, u * 1.05f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.10f)

    customRpmText(ctx, cfg, w * 0.115f, colTop + u * 8.0f, u * 4.4f, accent, digits, Paint.Align.LEFT)

    gText("REDLINE", w * 0.945f, colTop + u * 2.2f, u * 1.10f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.10f)
    gText("${ctx.redlineRpm.roundToInt()}", w * 0.945f, colTop + u * 5.6f, u * 2.30f, secondary, Paint.Align.RIGHT, digits, true)
    gText("MAX", w * 0.945f, colTop + u * 9.4f, u * 1.10f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.10f)
    gText("${ctx.maxRpm.roundToInt()}", w * 0.945f, colTop + u * 12.8f, u * 2.30f, p.fg, Paint.Align.RIGHT, digits, true)
    gText("PEAK", w * 0.945f, colTop + u * 16.6f, u * 1.10f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.10f)
    gText(
        "${(ctx.peakRatio.coerceIn(0f, 1f) * ctx.maxRpm).roundToInt()}",
        w * 0.945f,
        colTop + u * 20.0f,
        u * 2.30f,
        accent,
        Paint.Align.RIGHT,
        digits,
        true
    )

    val speedY = h * 0.500f
    customSpeed(ctx, cfg, w * 0.500f, speedY, u * 22.0f, digits, italic)
    customGear(ctx, cfg, w * 0.500f, speedY + u * 10.0f, u * 14.0f, accent, digits)
}

private fun DrawScope.drawCustomDotMatrix(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    mainTop: Float,
    mainBottom: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val h = ctx.h
    val blockW = w * 0.56f
    val blockTop = mainTop + u * 2.6f
    val blockH = u * 5.4f
    val left = w * 0.5f - blockW * 0.5f
    val cols = 36
    val rows = 3
    val stepX = blockW / cols
    val stepY = blockH / rows
    val lit = (ctx.rpmRatio * cols).roundToInt()

    for (c in 0 until cols) {
        val inRed = c.toFloat() / cols >= ctx.redlineRatio
        for (row in 0 until rows) {
            val on = c < lit
            val col = when {
                on && inRed -> RL_RED
                on -> accent
                inRed -> RL_RED.copy(alpha = 0.18f)
                else -> p.track
            }
            drawCircle(
                col,
                min(stepX, stepY) * 0.38f,
                Offset(left + stepX * (c + 0.5f), blockTop + stepY * (row + 0.5f))
            )
        }
    }

    val scaleY = blockTop + blockH + u * 2.9f
    val ticks = 4
    for (i in 0..ticks) {
        val frac = i / ticks.toFloat()
        gText(
            ((ctx.maxRpm * frac) / 1000.0).roundToInt().toString(),
            left + blockW * frac,
            scaleY,
            u * 1.30f,
            if (frac >= ctx.redlineRatio) RL_RED else p.muted,
            Paint.Align.CENTER,
            labels,
            true
        )
    }
    gText(
        "x1000 r/min",
        left + blockW,
        scaleY + u * 2.5f,
        u * 1.05f,
        p.muted.copy(alpha = 0.85f),
        Paint.Align.RIGHT,
        labels,
        true,
        spacing = 0.05f
    )

    val speedY = h * 0.520f
    customSpeed(ctx, cfg, w * 0.500f, speedY, u * 22.0f, digits, italic)
    customGear(ctx, cfg, w * 0.185f, speedY - u * 0.2f, u * 13.5f, accent, digits)
    customRpmText(ctx, cfg, w * 0.820f, speedY - u * 2.4f, u * 2.30f, accent, digits, Paint.Align.CENTER)
}

/* =====================================================================================
 *  VERİ İSKELESİ (alt bileşen kartları)
 * ===================================================================================== */

private fun DrawScope.drawCustomDock(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    digits: String,
    labels: String,
    dockTop: Float,
    dockBottom: Float
) {
    val items = cfg.widgets.filter { it in CustomGaugeConfig.DATA_WIDGETS }
    if (items.isEmpty()) return
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val height = dockBottom - dockTop
    if (height <= u * 3f) return

    val columns = when {
        items.size <= 3 -> items.size
        items.size == 4 -> 4
        items.size <= 6 -> 3
        else -> 4
    }
    val rows = (items.size + columns - 1) / columns
    val gap = u * 1.1f
    val tileW = (w * 0.90f - gap * (columns - 1)) / columns
    val tileH = min((height - gap * (rows - 1)) / rows, u * 10.0f)

    items.forEachIndexed { index, widget ->
        val row = index / columns
        val col = index % columns
        val x = w * 0.05f + col * (tileW + gap)
        val y = dockTop + row * (tileH + gap)
        val readout = customWidgetReadout(ctx, widget, accent)
        drawCustomTile(x, y, tileW, tileH, readout, p.panel, p.muted, accent, digits, labels)
    }
}

private data class CustomWidgetReadout(
    val label: String,
    val value: String,
    val tone: Color
)

private fun DrawScope.customWidgetReadout(
    ctx: GaugeContext,
    widget: CustomGaugeWidget,
    accent: Color
): CustomWidgetReadout {
    val t = ctx.telemetry
    val p = ctx.palette
    val value: String
    val tone: Color
    when (widget) {
        CustomGaugeWidget.FUEL -> {
            value = "${(t.fuelLevelRatio * 100).roundToInt()}%"
            tone = when {
                t.fuelLevelRatio <= 0.08f -> RL_RED
                t.isLowFuelReserve() -> RL_AMBER
                else -> p.fg
            }
        }
        CustomGaugeWidget.TEMP -> {
            value = formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)
            tone = when {
                t.isOverheating() -> RL_RED
                t.coolantTempCelsius < 65.0 -> Color(0xFF64B5F6)
                else -> p.fg
            }
        }
        CustomGaugeWidget.RANGE -> {
            value = ctx.formatRange()
            tone = if (t.isLowFuelReserve()) RL_AMBER else p.fg
        }
        CustomGaugeWidget.ODO -> {
            value = ctx.formatOdometer()
            tone = p.fg
        }
        CustomGaugeWidget.TRIP -> {
            value = ctx.formatTrip()
            tone = p.fg
        }
        CustomGaugeWidget.CLOCK -> {
            value = clusterClockText(ctx.clock24h)
            tone = p.fg
        }
        CustomGaugeWidget.LEAN -> {
            value = String.format(Locale.US, "%+.0f°", t.leanAngleDeg)
            tone = when {
                kotlin.math.abs(t.leanAngleDeg) >= 42.0 -> RL_RED
                kotlin.math.abs(t.leanAngleDeg) >= 26.0 -> RL_AMBER
                else -> accent
            }
        }
        CustomGaugeWidget.VOLTAGE -> {
            value = ctx.formatBattery()
            tone = p.fg
        }
        CustomGaugeWidget.RIDE_TIME -> {
            value = ctx.formatRideTime()
            tone = p.fg
        }
        CustomGaugeWidget.BEST_0_100 -> {
            value = ctx.formatBest0to100()
            tone = accent
        }
        CustomGaugeWidget.AVG_SPEED -> {
            value = ctx.formatAvgSpeed()
            tone = p.fg
        }
        CustomGaugeWidget.PEAK_RPM -> {
            val limiter = t.bikeRevLimiterRpm.coerceAtLeast(1000.0)
            val scaled = (t.peakHoldRpm / limiter) * ctx.maxRpm
            value = scaled.roundToInt().toString()
            tone = accent
        }
        else -> {
            value = ""
            tone = p.fg
        }
    }
    return CustomWidgetReadout(widget.label, value, tone)
}

private fun DrawScope.drawCustomTile(
    x: Float,
    y: Float,
    tileW: Float,
    tileH: Float,
    readout: CustomWidgetReadout,
    panelColor: Color,
    mutedColor: Color,
    accent: Color,
    digits: String,
    labels: String
) {
    val u = ctxUnit(tileH)
    drawRoundRect(panelColor, Offset(x, y), Size(tileW, tileH), CornerRadius(u * 1.4f, u * 1.4f))
    drawRoundRect(
        accent.copy(alpha = 0.22f),
        Offset(x, y),
        Size(tileW, tileH),
        CornerRadius(u * 1.4f, u * 1.4f),
        style = Stroke(width = (tileH * 0.018f).coerceAtLeast(0.8f))
    )
    drawRoundRect(
        accent.copy(alpha = 0.85f),
        Offset(x, y + tileH * 0.12f),
        Size((tileW * 0.012f).coerceAtLeast(1f), tileH * 0.76f),
        CornerRadius(u * 0.4f, u * 0.4f)
    )
    gText(
        readout.label,
        x + tileH * 0.16f,
        y + tileH * 0.33f,
        (tileH * 0.16f).coerceAtLeast(6f),
        mutedColor,
        Paint.Align.LEFT,
        labels,
        true,
        spacing = 0.10f
    )
    gText(
        readout.value,
        x + tileH * 0.16f,
        y + tileH * 0.78f,
        (tileH * 0.30f).coerceAtLeast(8f),
        readout.tone,
        Paint.Align.LEFT,
        digits,
        true
    )
}

/** Kart yüksekliğinden bağımsız iç boşluk birimi. */
private fun ctxUnit(tileH: Float): Float = tileH * 0.13f

/* =====================================================================================
 *  ORTAK KÜÇÜK PARÇALAR
 * ===================================================================================== */

private fun DrawScope.customSpeed(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    size: Float,
    digits: String,
    italic: Boolean,
    align: Paint.Align = Paint.Align.CENTER
) {
    if (!cfg.shows(CustomGaugeWidget.SPEED)) return
    drawSpeed(ctx.speedValue, ctx.speedUnit, x, y, size, ctx.palette.fg, ctx.palette.muted, digits, align, italic)
}

private fun DrawScope.customGear(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    size: Float,
    accent: Color,
    digits: String
) {
    if (!cfg.shows(CustomGaugeWidget.GEAR)) return
    drawGearBadge(ctx.gearText, ctx.isNeutral, x, y, size, accent, ctx.palette.fg, digits)
}

private fun DrawScope.customRpmText(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    size: Float,
    accent: Color,
    digits: String,
    align: Paint.Align
) {
    if (!cfg.shows(CustomGaugeWidget.RPM_DIGITAL)) return
    gText("${ctx.mappedRpm.roundToInt()}", x, y, size, accent, align, digits, true)
    gText(
        "r/min",
        x,
        y + size * 0.62f,
        (size * 0.34f).coerceAtLeast(ctx.u * 0.95f),
        ctx.palette.muted,
        align,
        digits,
        true,
        spacing = 0.10f
    )
}

/* =====================================================================================
 *  TİPOGRAFİ / ETİKET YARDIMCILARI
 * ===================================================================================== */

private fun CustomGaugeTypography.digitFamily(): String = when (this) {
    CustomGaugeTypography.TECH -> "sans-serif-condensed"
    CustomGaugeTypography.RACING -> "sans-serif-condensed"
    CustomGaugeTypography.CLASSIC -> "serif"
    CustomGaugeTypography.LCD -> "monospace"
}

private fun CustomGaugeTypography.labelFamily(): String = when (this) {
    CustomGaugeTypography.TECH -> "sans-serif"
    CustomGaugeTypography.RACING -> "sans-serif-condensed"
    CustomGaugeTypography.CLASSIC -> "serif"
    CustomGaugeTypography.LCD -> "monospace"
}

private fun CustomGaugeTypography.shortTag(): String = when (this) {
    CustomGaugeTypography.TECH -> "TECH  /  TFT"
    CustomGaugeTypography.RACING -> "RACING  /  TRACK"
    CustomGaugeTypography.CLASSIC -> "CLASSIC  /  ANALOG"
    CustomGaugeTypography.LCD -> "LCD  /  SEGMENT"
}

private fun CustomGaugeForm.shortCode(): String = when (this) {
    CustomGaugeForm.ARC_LEFT -> "ARC L"
    CustomGaugeForm.ARC_RIGHT -> "ARC R"
    CustomGaugeForm.BAR_TOP -> "BAR T"
    CustomGaugeForm.BAR_BOTTOM -> "BAR B"
    CustomGaugeForm.VERTICAL_LEFT -> "VERT L"
    CustomGaugeForm.VERTICAL_RIGHT -> "VERT R"
    CustomGaugeForm.DUAL_VERTICAL -> "DUAL V"
    CustomGaugeForm.RING_LEFT -> "RING L"
    CustomGaugeForm.RING_RIGHT -> "RING R"
    CustomGaugeForm.STAIRCASE -> "STAIR"
    CustomGaugeForm.SPLIT_COLUMNS -> "SPLIT"
    CustomGaugeForm.DOT_MATRIX -> "DOT MX"
}
