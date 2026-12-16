package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.oemcluster.pro.runtime.DistanceFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------
// BMW K67 OEM renkleri ve paylaşılan parçalar (v6-k67-race 8adcd07 paritesi)
// ---------------------------------------------------------------------------
internal val K67_INK = Color(0xFFF0F4F7)
internal val K67_DIM = Color(0xFFB9C2CB)
internal val K67_BLUE = Color(0xFF59ACE8)
internal val K67_BLUE_RULE = Color(0xFF5AA3CC)
internal val K67_GREEN = Color(0xFF79E04F)
internal val K67_GREEN_DEEP = Color(0xFF17300F)
internal val K67_RED = Color(0xFFE23C2E)
internal val K67_SLAB = Color(0xFF445154)
internal val K67_SLAB_LIT = Color(0xFF4C595D)
internal val K67_BODY = Color(0xFF2F3940)
internal val K67_PANEL = Color(0xFF10161C)
internal val K67_SLOT = Color(0xFF2C363A)
private const val K67_RED_ZONE_RPM = 14_000.0

internal fun DrawScope.drawK67GearBox(
    ctx: GaugeContext,
    cx: Float,
    cy: Float,
    halfW: Float,
    halfH: Float,
) {
    val topLeft = Offset(cx - halfW, cy - halfH)
    val size = Size(halfW * 2, halfH * 2)
    val corner = CornerRadius(halfH * 0.16f, halfH * 0.16f)
    drawRoundRect(K67_GREEN_DEEP, topLeft, size, corner)
    drawRoundRect(K67_GREEN, topLeft, size, corner, style = Stroke(width = halfH * 0.07f))
    val gear = if (ctx.isNeutral) "N" else ctx.telemetry.currentGear.toString()
    gText(gear, cx, cy + halfH * 0.52f, halfH * 1.80f, K67_GREEN, Paint.Align.CENTER, ctx.type.digits, true)
}

internal fun DrawScope.drawK67SuperscriptOne(x: Float, y: Float, s: Float) {
    drawRoundRect(K67_INK, Offset(x, y), Size(s, s), CornerRadius(s * 0.18f, s * 0.18f))
    gText("1", x + s * 0.5f, y + s * 0.78f, s * 0.74f, Color(0xFF0A0C12), Paint.Align.CENTER, "sans-serif", true)
}

internal fun DrawScope.drawK67DtcLadder(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val active = ctx.telemetry.isTcLampFlashing()
    for (i in 0..9) {
        val top = h * ((289f + i * 27.67f) / 1170f)
        val left = w * ((380f - i * 12.3f) / 2236f)
        val right = w * (444f / 2236f)
        val col = if (active) RL_AMBER.copy(alpha = 0.40f + i * 0.055f) else K67_SLOT
        drawRect(col, Offset(left, top), Size(right - left, h * (21f / 1170f)))
        drawRect(col, Offset(w * (450f / 2236f), top), Size(w * (14f / 2236f), h * (21f / 1170f)))
        drawRect(col, Offset(w * (470f / 2236f), top), Size(w * (8f / 2236f), h * (21f / 1170f)))
    }
}

internal fun DrawScope.gTextWide(
    text: String,
    x: Float,
    baselineY: Float,
    size: Float,
    color: Color,
    align: Paint.Align,
    family: String,
    italic: Boolean,
    scaleX: Float,
    spacing: Float = 0f,
) {
    if (scaleX <= 1.001f) {
        gText(text, x, baselineY, size, color, align, family, true, italic, spacing)
        return
    }
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(x, baselineY)
    canvas.scale(scaleX, 1f)
    canvas.translate(-x, -baselineY)
    gText(text, x, baselineY, size, color, align, family, true, italic, spacing)
    canvas.restore()
}

/* =====================================================================================
 *  2) RACE PRO 1 / RACE PRO 2 — yuvarlak analog devir saati (K67 Core 2 & Core 3)
 * ===================================================================================== */
internal fun DrawScope.drawK67RoundDial(ctx: GaugeContext, lapBox: Boolean) {
    val w = ctx.w
    val h = ctx.h
    val digits = ctx.type.digits
    val labels = ctx.type.label

    // Sol üst BMW M-Motorsport 3 renkli şerit
    val stripeX = w * 0.030f
    val stripeY = h * 0.145f
    val stripeW = w * 0.095f
    val stripeH = h * 0.014f
    drawRect(Color(0xFF00A0E1), Offset(stripeX, stripeY), Size(stripeW * 0.34f, stripeH))
    drawRect(Color(0xFF0066B1), Offset(stripeX + stripeW * 0.34f, stripeY), Size(stripeW * 0.33f, stripeH))
    drawRect(Color(0xFFE4002B), Offset(stripeX + stripeW * 0.67f, stripeY), Size(stripeW * 0.33f, stripeH))

    gText(ctx.speedValue.toString(), w * 0.0450f, h * 0.4550f, h * 0.1650f, K67_INK, Paint.Align.LEFT, digits, true)
    gText(ctx.speedUnit.lowercase(), w * 0.1850f, h * 0.4500f, h * 0.0420f, K67_DIM, Paint.Align.LEFT, labels, true)
    drawRect(K67_BLUE_RULE, Offset(w * 0.0300f, h * 0.2980f), Size(w * 0.3600f, h * 0.0028f))

    drawK67Chip(w * 0.3520f, h * 0.2420f, w * 0.0520f, h * 0.0420f, "DTC", "-2", outlined = true)

    // Tek yatay hizalı TRIP1 + mesafe satırı
    gText("TRIP", w * 0.4220f, h * 0.1750f, h * 0.0300f, K67_INK, Paint.Align.LEFT, labels, true)
    drawK67SuperscriptOne(w * 0.4860f, h * 0.1480f, h * 0.0220f)
    gText(
        "${DistanceFormatter.numeric(ctx.tripKm, ctx.useMph, 1)} ${DistanceFormatter.unit(ctx.useMph)}",
        w * 0.5200f, h * 0.1750f, h * 0.0360f, K67_INK, Paint.Align.LEFT, digits, true,
    )
    gText("RACE PRO 1", w * 0.4550f, h * 0.2700f, h * 0.0400f, K67_BLUE, Paint.Align.LEFT, digits, true, spacing = 0.01f)

    drawK67GearBox(ctx, w * 0.8150f, h * 0.1360f, w * 0.0320f, h * 0.0520f)
    drawK67Chip(
        w * 0.8480f, h * 0.2800f, w * 0.0740f, h * 0.0300f, null,
        if (lapBox) "LAP  --:--" else "BRAKE", outlined = true,
    )

    // Sağ Fren (BRAKE) merdiven çerçevesi ve canlı doluluk
    drawRoundRect(K67_PANEL.copy(alpha = 0.85f), Offset(w * 0.848f, h * 0.326f), Size(w * 0.094f, h * 0.205f), CornerRadius(6f, 6f))
    drawRoundRect(K67_BLUE.copy(alpha = 0.35f), Offset(w * 0.848f, h * 0.326f), Size(w * 0.094f, h * 0.205f), CornerRadius(6f, 6f), style = Stroke(1.2f))
    val decelLit = (abs(ctx.telemetry.longitudinalG.toFloat()).coerceIn(0f, 1.2f) / 1.2f * 10f).roundToInt()
    for (i in 0..9) {
        val barIdx = 9 - i
        val lit = barIdx < decelLit
        drawRect(
            if (lit) K67_BLUE else K67_SLOT,
            Offset(w * 0.8580f, h * (0.3420f + i * 0.0155f)),
            Size(w * (0.0540f - i * 0.0046f), h * 0.0095f),
        )
    }
    gText("12", w * 0.9350f, h * 0.3720f, h * 0.0200f, K67_DIM, Paint.Align.RIGHT, labels, true)
    gText("8", w * 0.9350f, h * 0.4180f, h * 0.0200f, K67_DIM, Paint.Align.RIGHT, labels, true)
    gText("4", w * 0.9350f, h * 0.4640f, h * 0.0200f, K67_DIM, Paint.Align.RIGHT, labels, true)
    gText("m/s²", w * 0.9350f, h * 0.5020f, h * 0.0160f, K67_DIM, Paint.Align.RIGHT, labels, true)

    val cx = w * 0.5550f
    val cy = h * 0.6150f
    val r = h * 0.3350f
    val start = 135f
    val sweep = 270f
    val redStart = start + sweep * (K67_RED_ZONE_RPM / 16_000.0).toFloat()

    val bandStart = start + sweep * 0.594f
    drawArc(
        K67_RED.copy(alpha = 0.55f), bandStart, (start + sweep) - bandStart, useCenter = false,
        topLeft = Offset(cx - r * 0.995f, cy - r * 0.995f), size = Size(r * 1.99f, r * 1.99f),
        style = Stroke(width = r * 0.130f),
    )
    drawArc(
        K67_RED, redStart, (start + sweep) - redStart, useCenter = false,
        topLeft = Offset(cx - r * 0.995f, cy - r * 0.995f), size = Size(r * 1.99f, r * 1.99f),
        style = Stroke(width = r * 0.130f),
    )

    var step = 0.0
    while (step <= 16.0) {
        val major = abs(step - step.roundToInt()) < 0.001f
        val angle = start + sweep * (step / 16.0).toFloat()
        val col = if (step >= K67_RED_ZONE_RPM / 1000.0) K67_RED else K67_INK
        drawLine(
            col,
            k67Polar(cx, cy, if (major) r * 0.820f else r * 0.880f, angle),
            k67Polar(cx, cy, r * 0.930f, angle),
            strokeWidth = if (major) r * 0.020f else r * 0.007f, cap = StrokeCap.Butt,
        )
        step += 0.25
    }
    for (k in 0..16) {
        if (k < 8 && k != 0 && k != 4) continue
        val labelAngle = when (k) {
            0 -> start + 4f
            16 -> start + sweep - 5f
            else -> start + sweep * (k / 16f)
        }
        val col = if (k >= 14) K67_RED else K67_INK
        val labelRadius = if (k == 0 || k == 16) r * 0.725f else r * 0.695f
        val p = k67Polar(cx, cy, labelRadius, labelAngle)
        gText(k.toString(), p.x, p.y + r * 0.046f, r * 0.128f, col, Paint.Align.CENTER, digits, true)
    }

    // İçi boş çember-kenar yarış ibresi: orta yatış açısı & MAX çizgisini ASLA kesmez!
    val needleAngle = start + sweep * ctx.rpmRatio
    val leanR = h * 0.1200f
    val leanCy = cy + h * 0.0050f
    drawHollowPerimeterNeedle(
        cx = cx,
        cy = cy,
        innerR = r * 0.56f,
        outerR = r * 0.91f,
        angleDeg = needleAngle,
        color = K67_INK,
        strokeW = r * 0.024f,
        glowColor = if (ctx.rpmRatio >= 0.875f) K67_RED else K67_BLUE,
        ringAccent = K67_BLUE_RULE,
    )

    drawArc(
        K67_BODY, 180f, 180f, false, Offset(cx - leanR, leanCy - leanR), Size(leanR * 2, leanR * 2),
        style = Stroke(width = leanR * 0.085f),
    )
    drawRect(K67_INK, Offset(cx - leanR * 0.030f, leanCy - leanR * 1.020f), Size(leanR * 0.060f, leanR * 0.240f))
    val lean = abs(ctx.telemetry.leanAngleDeg).roundToInt()
    val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
    gText("${lean.toString().padStart(2, '0')}°", cx, leanCy + h * 0.0420f, h * 0.0720f, K67_INK, Paint.Align.CENTER, digits, true)
    gText("${lean.toString().padStart(2, '0')}° MAX ${peak.toString().padStart(2, '0')}°", cx, leanCy + h * 0.1220f, h * 0.0360f, K67_BLUE, Paint.Align.CENTER, digits, true)
    drawRect(K67_BLUE, Offset(cx - w * 0.0560f, leanCy + h * 0.1360f), Size(w * 0.1120f, h * 0.0028f))
    gText("RPM x 1000", cx, leanCy + h * 0.1800f, h * 0.0270f, K67_DIM, Paint.Align.CENTER, labels, true)

    // Sol DTC merdiven çerçevesi ve canlı doluluk
    drawRoundRect(K67_PANEL.copy(alpha = 0.85f), Offset(w * 0.045f, h * 0.580f), Size(w * 0.175f, h * 0.340f), CornerRadius(6f, 6f))
    drawRoundRect(K67_BLUE.copy(alpha = 0.35f), Offset(w * 0.045f, h * 0.580f), Size(w * 0.175f, h * 0.340f), CornerRadius(6f, 6f), style = Stroke(1.2f))
    drawK67Chip(w * 0.1350f, h * 0.5450f, w * 0.0550f, h * 0.0300f, null, "DTC", outlined = true)
    val dtcActive = ctx.telemetry.isTcLampFlashing()
    for (i in 0..9) {
        val barCol = if (dtcActive && i < 6) RL_AMBER else K67_SLOT
        drawRect(barCol, Offset(w * 0.1080f, h * (0.6000f + i * 0.0270f)), Size(w * (0.0200f + i * 0.0058f), h * 0.0180f))
    }
    for (i in 0..3) {
        gText(((i + 1) * 10).toString(), w * 0.1010f, h * (0.6150f + i * 0.0660f), h * 0.0210f, K67_INK, Paint.Align.RIGHT, labels, true)
    }
    gText("%", w * 0.1010f, h * 0.8880f, h * 0.0210f, K67_INK, Paint.Align.RIGHT, labels, true)
    gText(clusterClockText(ctx.clock24h), w * 0.9850f, h * 0.6350f, h * 0.0560f, K67_INK, Paint.Align.RIGHT, digits, true)
}

private fun DrawScope.drawK67Chip(
    cx: Float, cy: Float, halfW: Float, halfH: Float, caption: String?, value: String, outlined: Boolean,
) {
    val topLeft = Offset(cx - halfW, cy - halfH)
    val size = Size(halfW * 2, halfH * 2)
    val corner = CornerRadius(halfH * 0.26f, halfH * 0.26f)
    drawRoundRect(K67_PANEL, topLeft, size, corner)
    if (outlined) drawRoundRect(K67_BLUE, topLeft, size, corner, style = Stroke(width = halfH * 0.07f))
    if (caption != null) {
        gText(caption, cx, cy - halfH * 0.18f, halfH * 0.60f, K67_INK, Paint.Align.CENTER, "sans-serif", true, spacing = 0.03f)
        gText(value, cx, cy + halfH * 0.78f, halfH * 1.10f, K67_INK, Paint.Align.CENTER, "sans-serif", true)
    } else {
        gText(value, cx, cy + halfH * 0.44f, halfH * 1.05f, K67_INK, Paint.Align.CENTER, "sans-serif", true, spacing = 0.02f)
    }
}

private fun k67Polar(cx: Float, cy: Float, r: Float, angleDeg: Float): Offset {
    val rad = angleDeg * PI / 180.0
    return Offset(cx + (r * cos(rad)).toFloat(), cy + (r * sin(rad)).toFloat())
}

/* =====================================================================================
 *  3) PURE RIDE — sadeleştirilmiş cadde ekranı (K67 Core 4)
 * ===================================================================================== */
internal fun DrawScope.drawK67PureRide(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val digits = ctx.type.digits
    val labels = ctx.type.label

    gText("PURE RIDE", w * 0.0550f, h * 0.1050f, h * 0.0420f, K67_BLUE, Paint.Align.LEFT, labels, true, spacing = 0.08f)
    gText(clusterClockText(ctx.clock24h), w * 0.9600f, h * 0.1050f, h * 0.0480f, K67_INK, Paint.Align.RIGHT, digits, true)

    val barTop = h * 0.1650f
    val barH = h * 0.0300f
    drawRect(K67_SLAB, Offset(w * 0.0550f, barTop), Size(w * 0.8900f, barH))
    drawRect(K67_SLAB_LIT, Offset(w * 0.0550f, barTop), Size(w * 0.8900f * ctx.rpmRatio, barH))
    drawRect(K67_RED, Offset(w * (0.0550f + 0.8900f * 0.875f), barTop), Size(w * 0.8900f * 0.125f, barH * 0.35f))

    gText(ctx.speedValue.toString(), w * 0.0750f, h * 0.6100f, h * 0.3000f, K67_INK, Paint.Align.LEFT, digits, true)
    gText(ctx.speedUnit.lowercase(), w * 0.3500f, h * 0.6100f, h * 0.0700f, K67_DIM, Paint.Align.LEFT, labels, true)
    drawK67GearBox(ctx, w * 0.7900f, h * 0.4800f, w * 0.0750f, h * 0.1200f)
    gText("TRIP  ${ctx.formatTrip()}", w * 0.0750f, h * 0.7600f, h * 0.0400f, K67_INK, Paint.Align.LEFT, digits, true)
    gText("ODO   ${ctx.formatOdometer()}", w * 0.0750f, h * 0.8300f, h * 0.0360f, K67_DIM, Paint.Align.LEFT, digits, true)
    gText("RANGE ${ctx.formatRange()}", w * 0.0750f, h * 0.8950f, h * 0.0320f, K67_DIM, Paint.Align.LEFT, labels, true)

    drawK67DtcLadder(ctx)
    gText("DTC", w * 0.0671f, h * 0.2974f, h * 0.0846f, K67_INK, Paint.Align.LEFT, labels, true, spacing = 0.01f)
}
