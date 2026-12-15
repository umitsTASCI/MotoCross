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
import androidx.compose.ui.graphics.drawscope.clipPath
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.runtime.DistanceFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * BMW S1000RR / M1000RR (K67, 6.5" TFT) — 4 OEM Core ekranı (v6-k67-race 8adcd07).
 * Yalnızca `bmw_s1000rr_k67` buraya yönlenir; diğer BMW modelleri M-Track ribbon'da kalır.
 */
internal const val BMW_K67_SKIN = "bmw_s1000rr_k67"

internal enum class BmwK67Screen { RACE_BAR, RACE_PRO_ANALOG, RACE_LAP, PURE_RIDE }

internal fun bmwK67Screen(subModeIndex: Int): BmwK67Screen = when (subModeIndex.coerceIn(0, 3)) {
    0 -> BmwK67Screen.RACE_BAR
    1 -> BmwK67Screen.RACE_PRO_ANALOG
    2 -> BmwK67Screen.RACE_LAP
    else -> BmwK67Screen.PURE_RIDE
}

internal fun bmwClusterScreen(spec: DeclarativeGaugeSpec, subModeIndex: Int): BmwK67Screen? =
    if (spec.skinId == BMW_K67_SKIN) bmwK67Screen(subModeIndex) else null

private val K67_WING = Color(0xFF4E5C61)
private val K67_CHIP_LIGHT = Color(0xFFD1EEF8)
private val K67_CHIP_GRAY = Color(0xFF4F636A)

internal fun DrawScope.drawBmwK67Cluster(ctx: GaugeContext, screen: BmwK67Screen) {
    if (!ctx.chromaKey) {
        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF23262D),
                0.30f to Color(0xFF0A0B0F),
                1f to Color(0xFF0B0C10),
            ),
            size = Size(ctx.w, ctx.h),
        )
    }
    when (screen) {
        BmwK67Screen.RACE_BAR -> drawK67RaceBar(ctx)
        BmwK67Screen.RACE_PRO_ANALOG -> drawK67RoundDial(ctx, lapBox = false)
        BmwK67Screen.RACE_LAP -> drawK67RoundDial(ctx, lapBox = true)
        BmwK67Screen.PURE_RIDE -> drawK67PureRide(ctx)
    }
}

/* =====================================================================================
 *  1) RACE — tapered boomerang bar tach (2236x1170 press render koordinatları)
 * ===================================================================================== */
private fun DrawScope.drawK67RaceBar(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val t = ctx.telemetry
    val digits = ctx.type.digits
    val labels = ctx.type.label

    gTextWide(ctx.speedValue.toString(), w * 0.2111f, h * 0.1667f, h * 0.200f, K67_INK, Paint.Align.LEFT, digits, false, 1.25f)
    gText(ctx.speedUnit.lowercase(), w * 0.3064f, h * 0.1769f, h * 0.0573f, K67_DIM, Paint.Align.LEFT, labels, true)

    gText("TRIP", w * 0.5506f, h * 0.0803f, h * 0.0675f, K67_INK, Paint.Align.LEFT, labels, true, spacing = 0.03f)
    drawK67SuperscriptOne(w * 0.6216f, h * 0.0103f, h * 0.0340f)
    gText(DistanceFormatter.numeric(ctx.tripKm, ctx.useMph, 1), w * 0.8193f, h * 0.0855f, h * 0.0820f, K67_INK, Paint.Align.RIGHT, digits, true)
    gText(DistanceFormatter.unit(ctx.useMph), w * 0.8336f, h * 0.0855f, h * 0.0580f, K67_INK, Paint.Align.LEFT, labels, true)

    drawK67PumpIcon(w * 0.5220f, h * 0.1010f, h * 0.0720f)
    gText("RACE", w * 0.7236f, h * 0.1658f, h * 0.0820f, K67_BLUE, Paint.Align.CENTER, digits, true, spacing = 0.02f)
    drawK67GearBox(ctx, w * 0.9380f, h * 0.0966f, w * 0.0409f, h * 0.0709f)
    drawRect(K67_BLUE_RULE, Offset(0f, h * 0.1979f), Size(w, h * 0.0068f))

    gText("DTC", w * 0.0671f, h * 0.2974f, h * 0.0846f, K67_INK, Paint.Align.LEFT, labels, true, spacing = 0.01f)
    drawK67DtcLadder(ctx)
    for (i in 0..3) {
        gText(((i + 1) * 10).toString(), w * 0.2218f, h * ((328f + i * 57.7f) / 1170f), h * 0.0450f, K67_INK, Paint.Align.LEFT, labels, true)
    }
    gText("%", w * 0.2218f, h * 0.4761f, h * 0.0450f, K67_INK, Paint.Align.LEFT, labels, true)

    drawK67TailWing(w, h)
    val body = Path().apply {
        moveTo(w * 0.2102f, h * 0.6667f); lineTo(w * 0.7111f, h * 0.6667f)
        lineTo(w * 0.7692f, h * 0.4205f); lineTo(w * 0.2728f, h * 0.4205f); close()
    }
    drawPath(body, K67_SLAB)
    val fillX = k67RpmToX(w, ctx.rpmRatio.toDouble() * 16_000.0)
    clipPath(body) {
        drawRect(K67_SLAB_LIT, Offset(w * 0.0335f, h * 0.4205f), Size((fillX - w * 0.0335f).coerceAtLeast(0f), h * 0.2462f))
    }

    val spine = Path().apply {
        moveTo(w * 0.0335f, h * 0.5795f); lineTo(w * 0.2147f, h * 0.5795f)
        cubicTo(w * 0.2504f, h * 0.5795f, w * 0.2728f, h * 0.4786f, w * 0.2728f, h * 0.3868f)
        lineTo(w * 0.7795f, h * 0.3868f)
    }
    drawPath(
        spine, if (t.shiftLightState == ShiftLightState.NORMAL) K67_INK else ctx.palette.stage1,
        style = Stroke(width = h * 0.0128f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    var xi = 0
    while (true) {
        val xPx = 632f + xi * 36f
        if (xPx > 1743f) break
        val major = xi % 5 == 0
        drawRect(K67_INK, Offset(w * (xPx / 2236f), h * 0.4017f), Size(w * ((if (major) 16f else 10f) / 2236f), h * 0.0111f))
        xi++
    }

    val labels8To16 = floatArrayOf(0.2974f, 0.3793f, 0.4593f, 0.5372f, 0.6212f, 0.6995f, 0.7769f, 0.8533f, 0.9307f)
    for (k in 8..16) {
        gTextWide(k.toString(), w * labels8To16[k - 8], h * 0.3667f, h * 0.0710f, if (k >= 14) K67_RED else K67_INK, Paint.Align.CENTER, "sans-serif-black", true, 1.05f)
    }
    gTextWide("0", w * 0.1100f, h * 0.5640f, h * 0.0890f, K67_INK, Paint.Align.CENTER, "sans-serif-black", false, 1.45f)
    gTextWide("4", w * 0.1766f, h * 0.5770f, h * 0.0830f, K67_INK, Paint.Align.CENTER, "sans-serif-black", true, 1.30f)
    for (i in 0..3) {
        drawRect(K67_INK, Offset(w * ((205f + i * 80f) / 2236f), h * 0.5915f), Size(w * (15f / 2236f), h * 0.0137f))
    }

    drawK67RedZone(w, h)
    gText("RPM x 1000", w * 0.0810f, h * 0.7094f, h * 0.0450f, K67_INK, Paint.Align.LEFT, labels, true)
    drawK67LeanPod(ctx, w * 0.8599f, h * 0.6368f, w * 0.0727f, h * 0.1556f)
    drawK67LapChips(ctx)
    drawK67Chevron(w, h)
    gText(clusterClockText(ctx.clock24h), w * 0.9893f, h * 0.9761f, h * 0.0950f, K67_INK, Paint.Align.RIGHT, digits, true)
}

private fun DrawScope.drawK67PumpIcon(x: Float, y: Float, s: Float) {
    val sw = s * 0.10f
    drawRoundRect(K67_INK, Offset(x, y), Size(s * 0.52f, s * 0.86f), CornerRadius(s * 0.08f, s * 0.08f), style = Stroke(width = sw))
    drawLine(K67_INK, Offset(x + s * 0.14f, y + s * 0.30f), Offset(x + s * 0.38f, y + s * 0.30f), strokeWidth = sw)
    drawLine(K67_INK, Offset(x + s * 0.52f, y + s * 0.22f), Offset(x + s * 0.70f, y + s * 0.40f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(K67_INK, Offset(x + s * 0.70f, y + s * 0.40f), Offset(x + s * 0.70f, y + s * 0.84f), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(K67_INK, Offset(x + s * 0.70f, y + s * 0.84f), Offset(x + s * 0.86f, y + s * 0.84f), strokeWidth = sw, cap = StrokeCap.Round)
}

private fun DrawScope.drawK67TailWing(w: Float, h: Float) {
    val p = Path().apply {
        moveTo(w * 0.0917f, h * 0.6180f); lineTo(w * 0.2102f, h * 0.6368f)
        lineTo(w * 0.2102f, h * 0.6667f); lineTo(w * 0.0917f, h * 0.6667f); close()
    }
    drawPath(p, K67_WING)
}

private fun DrawScope.drawK67RedZone(w: Float, h: Float) {
    drawRect(K67_RED, Offset(w * 0.7840f, h * 0.3778f), Size(w * 0.2030f, h * 0.0154f))
    for (xPx in floatArrayOf(1809f, 1884f, 1963f, 2036f)) {
        drawRect(K67_RED, Offset(w * (xPx / 2236f), h * 0.4000f), Size(w * (10f / 2236f), h * 0.0128f))
    }
    drawLine(K67_RED, Offset(w * 0.7424f, h * 0.6496f), Offset(w * 0.7790f, h * 0.4171f), strokeWidth = w * 0.0027f, cap = StrokeCap.Butt)
    val wing = Path().apply {
        moveTo(w * 0.7804f, h * 0.4137f); lineTo(w * 0.9110f, h * 0.4137f)
        lineTo(w * 0.9114f, h * 0.4376f); lineTo(w * 0.8171f, h * 0.4615f)
        lineTo(w * 0.7903f, h * 0.4786f); lineTo(w * 0.7732f, h * 0.4957f)
        lineTo(w * 0.7630f, h * 0.5128f); close()
    }
    drawPath(wing, K67_RED)
}

private fun k67RpmToX(w: Float, rpm: Double): Float {
    val x = when {
        rpm <= 0.0 -> 0.0335
        rpm <= 4000.0 -> 0.0335 + (0.1766 - 0.0335) * (rpm / 4000.0)
        rpm <= 8000.0 -> 0.1766 + (0.2974 - 0.1766) * ((rpm - 4000.0) / 4000.0)
        else -> 0.2974 + (0.9307 - 0.2974) * ((rpm - 8000.0) / 8000.0)
    }
    return w * x.toFloat()
}

private fun DrawScope.drawK67LeanPod(ctx: GaugeContext, cx: Float, cy: Float, rx: Float, ry: Float) {
    drawArc(K67_BODY, 180f, 180f, false, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), style = Stroke(width = ry * 0.225f))
    drawRect(K67_INK, Offset(cx - rx * 0.045f, cy - ry * 0.98f), Size(rx * 0.09f, ry * 0.20f))
    val lean = abs(ctx.telemetry.leanAngleDeg).roundToInt()
    val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg)).roundToInt()
    gText("${lean.toString().padStart(2, '0')}°", cx, ctx.h * 0.6359f, ctx.h * 0.0940f, K67_INK, Paint.Align.CENTER, ctx.type.digits, true)
    gText("${lean.toString().padStart(2, '0')}° MAX ${peak.toString().padStart(2, '0')}°", cx, ctx.h * 0.6840f, ctx.h * 0.0530f, K67_BLUE, Paint.Align.CENTER, ctx.type.digits, true)
}

private fun DrawScope.drawK67LapChips(ctx: GaugeContext) {
    val w = ctx.w
    val h = ctx.h
    val top = h * 0.7359f
    val bottom = h * 0.8162f
    fun quad(tl: Float, tr: Float, br: Float, bl: Float): Path = Path().apply {
        moveTo(w * tl, top); lineTo(w * tr, top); lineTo(w * br, bottom); lineTo(w * bl, bottom); close()
    }
    drawPath(quad(0.1203f, 0.3408f, 0.3269f, 0.0836f), K67_BLUE, style = Stroke(width = h * 0.0035f))
    drawPath(quad(0.3520f, 0.6261f, 0.6091f, 0.3354f), Color(0xFF0E141A))
    drawPath(quad(0.4250f, 0.6261f, 0.6091f, 0.4106f), K67_CHIP_LIGHT)
    drawPath(quad(0.6373f, 0.8886f, 0.8748f, 0.6234f), Color(0xFF0E141A))
    drawPath(quad(0.6710f, 0.8886f, 0.8748f, 0.6590f), K67_CHIP_GRAY)

    val tx = w * 0.1030f
    val ty = h * 0.7700f
    val tri = Path().apply {
        moveTo(tx, ty + h * 0.0260f); lineTo(tx + w * 0.0140f, ty - h * 0.0140f); lineTo(tx + w * 0.0280f, ty + h * 0.0260f); close()
    }
    drawPath(tri, K67_BLUE, style = Stroke(width = h * 0.0032f))
    val px = w * 0.1450f
    val py = h * 0.7700f
    drawLine(K67_INK, Offset(px, py), Offset(px + w * 0.0100f, py), strokeWidth = h * 0.0040f)
    drawLine(K67_INK, Offset(px + w * 0.0050f, py - h * 0.0110f), Offset(px + w * 0.0050f, py + h * 0.0110f), strokeWidth = h * 0.0040f)
    drawLine(K67_INK, Offset(px, py + h * 0.0190f), Offset(px + w * 0.0100f, py + h * 0.0190f), strokeWidth = h * 0.0040f)

    fun dashes(x0: Float, x1: Float, col: Color) {
        var x = w * x0
        val end = w * x1
        var n = 0
        while (x < end) {
            val wide = n % 3 != 1
            drawRect(col, Offset(x, h * 0.7730f), Size(w * (if (wide) 0.0090f else 0.0052f), h * 0.0080f))
            if (!wide) drawRect(col, Offset(x - w * 0.0016f, h * 0.7660f), Size(w * 0.0032f, h * 0.0220f))
            x += w * (if (wide) 0.0130f else 0.0108f)
            n++
        }
    }
    dashes(0.1700f, 0.3200f, K67_BLUE)
    dashes(0.4450f, 0.6050f, Color(0xFF16232B))
    dashes(0.6900f, 0.8650f, K67_INK)

    gText("LAP", w * 0.0810f, h * 0.8590f, h * 0.0450f, K67_INK, Paint.Align.LEFT, ctx.type.label, true)
    gText("LAP", w * 0.3327f, h * 0.8590f, h * 0.0450f, K67_INK, Paint.Align.LEFT, ctx.type.label, true)
    gText("LAP", w * 0.6176f, h * 0.8590f, h * 0.0450f, K67_INK, Paint.Align.LEFT, ctx.type.label, true)
    gText("BEST", w * 0.8551f, h * 0.8590f, h * 0.0450f, K67_INK, Paint.Align.RIGHT, ctx.type.label, true)
}

private fun DrawScope.drawK67Chevron(w: Float, h: Float) {
    val y = h * 0.8957f
    val path = Path().apply {
        moveTo(w * 0.4025f, y); lineTo(w * 0.4520f, y); lineTo(w * 0.4741f, y + h * 0.0376f)
        lineTo(w * 0.4970f, y); lineTo(w * 0.5868f, y)
    }
    drawPath(path, K67_BLUE, style = Stroke(width = h * 0.0035f, join = StrokeJoin.Miter))
}
