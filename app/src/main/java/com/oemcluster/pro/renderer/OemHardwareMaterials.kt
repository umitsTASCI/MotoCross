package com.oemcluster.pro.renderer

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal fun needleTipPoint(cx: Float, cy: Float, r: Float, angleDeg: Float): Offset {
    val rad = angleDeg * PI / 180.0
    return Offset(cx + (r * cos(rad)).toFloat(), cy + (r * sin(rad)).toFloat())
}

/** Yamaha R1 / racing TFT 5-bölge çok renkli devir spektrumu. */
internal fun spectrumRpmColor(norm: Float, redlineRatio: Float): Color {
    val n = norm.coerceIn(0f, 1f)
    return when {
        n >= redlineRatio -> Color(0xFFFF1E2D)
        n >= (redlineRatio - 0.14f) -> Color(0xFFFF7A00)
        n >= 0.62f -> Color(0xFFFFD600)
        n >= 0.40f -> Color(0xFF1DE978)
        else -> Color(0xFF00D4FF)
    }
}

/** Bonded-glass antirefle arka plan, ince dikey derinlik ve üst cam parıltısı. */
internal fun DrawScope.drawTftOpticalBackdrop(
    bgTop: Color,
    bgBottom: Color,
    accentTint: Color,
    w: Float,
    h: Float,
) {
    drawRect(
        brush = Brush.verticalGradient(listOf(bgTop, bgBottom, Color(0xFF030406))),
        topLeft = Offset.Zero,
        size = Size(w, h),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accentTint.copy(alpha = 0.11f), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.34f),
            radius = maxOf(w, h) * 0.58f,
        ),
        radius = maxOf(w, h) * 0.58f,
        center = Offset(w * 0.5f, h * 0.34f),
    )
    // Üst lamine cam parlama yansıması
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.045f), Color.Transparent),
            startY = 0f,
            endY = h * 0.22f,
        ),
        topLeft = Offset.Zero,
        size = Size(w, h * 0.22f),
    )
}

/** 3B fırçalanmış krom / titanyum saat çerçevesi + iç gölge. */
internal fun DrawScope.drawMetallicDialBezel(
    cx: Float,
    cy: Float,
    outerR: Float,
    ringWidth: Float,
    rimTint: Color = Color(0xFFB8C4D4),
) {
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                Color(0xFF28303B),
                rimTint.copy(alpha = 0.92f),
                Color(0xFF3E4856),
                rimTint.copy(alpha = 0.78f),
                Color(0xFF1C222B),
                rimTint.copy(alpha = 0.85f),
                Color(0xFF28303B),
            ),
            center = Offset(cx, cy),
        ),
        radius = outerR - ringWidth * 0.5f,
        center = Offset(cx, cy),
        style = Stroke(width = ringWidth),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.22f),
        radius = outerR - 1f,
        center = Offset(cx, cy),
        style = Stroke(width = 1.5f),
    )
    drawCircle(
        color = Color.Black.copy(alpha = 0.72f),
        radius = (outerR - ringWidth).coerceAtLeast(2f),
        center = Offset(cx, cy),
        style = Stroke(width = 2.5f),
    )
}

/** Radyal karartılmış gömülü analog kadran yüzeyi ve cam yansıması. */
internal fun DrawScope.drawRecessedDialFace(
    cx: Float,
    cy: Float,
    r: Float,
    centerTint: Color = Color(0xFF161C24),
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(centerTint, Color(0xFF0A0D12), Color(0xFF05070A)),
            center = Offset(cx, cy),
            radius = r,
        ),
        radius = r,
        center = Offset(cx, cy),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.05f),
        radius = r * 0.68f,
        center = Offset(cx, cy),
        style = Stroke(width = 1f),
    )
    // Üst cam yay parıltısı
    drawArc(
        color = Color.White.copy(alpha = 0.08f),
        startAngle = 212f,
        sweepAngle = 116f,
        useCenter = false,
        topLeft = Offset(cx - r * 0.86f, cy - r * 0.86f),
        size = Size(r * 1.72f, r * 1.72f),
        style = Stroke(width = r * 0.09f, cap = StrokeCap.Round),
    )
}

/** 3B konik yarış ibresi + arka aydınlatma halosu + fırçalanmış merkez şapka. */
internal fun DrawScope.drawTaperedNeedle(
    cx: Float,
    cy: Float,
    length: Float,
    tailLen: Float,
    baseHalfW: Float,
    angleDeg: Float,
    color: Color,
    glowColor: Color = color,
) {
    val tip = needleTipPoint(cx, cy, length, angleDeg)
    val tail = needleTipPoint(cx, cy, -tailLen, angleDeg)
    val rad = angleDeg * PI / 180.0
    val nx = (-sin(rad)).toFloat()
    val ny = cos(rad).toFloat()

    // Yumuşak neon arka aydınlatma halosu
    drawLine(glowColor.copy(alpha = 0.28f), tail, tip, strokeWidth = baseHalfW * 3.0f, cap = StrokeCap.Round)
    // İbre gölgesi
    drawLine(
        Color.Black.copy(alpha = 0.55f),
        tail + Offset(2.5f, 3f),
        tip + Offset(2.5f, 3f),
        strokeWidth = baseHalfW * 1.4f,
        cap = StrokeCap.Round,
    )

    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(cx + nx * baseHalfW, cy + ny * baseHalfW)
        lineTo(tail.x + nx * baseHalfW * 1.15f, tail.y + ny * baseHalfW * 1.15f)
        lineTo(tail.x - nx * baseHalfW * 1.15f, tail.y - ny * baseHalfW * 1.15f)
        lineTo(cx - nx * baseHalfW, cy - ny * baseHalfW)
        close()
    }
    drawPath(path, color)

    val capR = (baseHalfW * 2.5f).coerceAtLeast(6f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF4A5565), Color(0xFF151A22)),
            center = Offset(cx - capR * 0.25f, cy - capR * 0.25f),
            radius = capR,
        ),
        radius = capR,
        center = Offset(cx, cy),
    )
    drawCircle(Color.White.copy(alpha = 0.28f), capR, Offset(cx, cy), style = Stroke(1.2f))
}

/** Gerçek fiziksel mercekli vites/redline shift-LED kapsülü. */
internal fun DrawScope.drawPhysicalShiftLed(cx: Float, cy: Float, r: Float, lit: Boolean, color: Color) {
    drawCircle(Color(0xFF0A0D12), r * 1.25f, Offset(cx, cy))
    drawCircle(Color(0xFF283242), r * 1.25f, Offset(cx, cy), style = Stroke(1.2f))
    if (lit) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = 0.58f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 2.8f,
            ),
            radius = r * 2.8f,
            center = Offset(cx, cy),
        )
        drawCircle(color, r * 0.92f, Offset(cx, cy))
        drawCircle(Color.White.copy(alpha = 0.72f), r * 0.36f, Offset(cx - r * 0.22f, cy - r * 0.22f))
    } else {
        drawCircle(Color(0xFF171D26), r * 0.90f, Offset(cx, cy))
    }
}

/** Pahlı üstten aydınlatmalı antrasit/karbon TFT modül çerçevesi. */
internal fun DrawScope.drawBeveledModule(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    cornerPx: Float = 8f,
    accentTop: Color? = null,
    border: Color = Color(0xFF283242),
    fillTop: Color = Color(0xFF131922),
    fillBot: Color = Color(0xFF0A0D12),
) {
    val r = CornerRadius(cornerPx, cornerPx)
    drawRoundRect(Brush.verticalGradient(listOf(fillTop, fillBot), y, y + h), Offset(x, y), Size(w, h), r)
    drawRoundRect(border, Offset(x, y), Size(w, h), r, style = Stroke(width = 1.4f))
    if (accentTop != null) {
        drawRect(accentTop, Offset(x + cornerPx * 0.5f, y), Size((w - cornerPx).coerceAtLeast(2f), 2.5f))
    }
}

/** Canlı yatan arka-görünüm spor motosiklet silüeti + yatış yayı. */
internal fun DrawScope.drawMotorcycleLeanSilhouette(
    cx: Float,
    cy: Float,
    size: Float,
    leanDeg: Float,
    accent: Color,
    dim: Color,
) {
    val arcR = size * 0.88f
    drawArc(dim.copy(alpha = 0.35f), 195f, 150f, false, Offset(cx - arcR, cy - arcR), Size(arcR * 2f, arcR * 2f), style = Stroke(3.5f))
    val tilt = leanDeg.toFloat().coerceIn(-55f, 55f)
    val rad = (-90f + tilt) * PI / 180.0
    drawCircle(accent, 4.5f, Offset(cx + (arcR * cos(rad)).toFloat(), cy + (arcR * sin(rad)).toFloat()))

    rotate(degrees = tilt, pivot = Offset(cx, cy + size * 0.25f)) {
        // Arka lastik + kuyruk grenaj + kask silüeti
        drawRoundRect(Color(0xFF1F2734), Offset(cx - size * 0.14f, cy + size * 0.04f), Size(size * 0.28f, size * 0.34f), CornerRadius(6f, 6f))
        drawRoundRect(accent.copy(alpha = 0.85f), Offset(cx - size * 0.22f, cy - size * 0.12f), Size(size * 0.44f, size * 0.18f), CornerRadius(8f, 8f))
        drawLine(dim, Offset(cx - size * 0.36f, cy - size * 0.10f), Offset(cx + size * 0.36f, cy - size * 0.10f), strokeWidth = 3f)
        drawCircle(Color(0xFFCBD5E1), size * 0.13f, Offset(cx, cy - size * 0.28f))
    }
}

/** Merkez rakamı kesmeyen çember-kenar içi boş yarış ibresi (BMW Core2 / Ducati / Honda / Multi V4). */
internal fun DrawScope.drawHollowPerimeterNeedle(
    cx: Float,
    cy: Float,
    innerR: Float,
    outerR: Float,
    angleDeg: Float,
    color: Color,
    strokeW: Float,
    glowColor: Color = color,
    ringAccent: Color = Color(0xFF4E5C6E),
) {
    val startPt = needleTipPoint(cx, cy, innerR, angleDeg)
    val endPt = needleTipPoint(cx, cy, outerR, angleDeg)
    drawCircle(ringAccent.copy(alpha = 0.7f), innerR, Offset(cx, cy), style = Stroke(width = 2.0f))
    drawCircle(Color.White.copy(alpha = 0.14f), innerR * 0.94f, Offset(cx, cy), style = Stroke(width = 1.0f))
    drawLine(glowColor.copy(alpha = 0.30f), startPt, endPt, strokeWidth = strokeW * 2.4f, cap = StrokeCap.Round)
    drawLine(color, startPt, endPt, strokeWidth = strokeW, cap = StrokeCap.Butt)
    drawCircle(color, strokeW * 0.65f, startPt)
}

/** OEM elektronik destek (HSTC/P/W/EB/a-PRC) için yatay veya dikey kademeli çubuk göstergesi. */
internal fun DrawScope.drawSteppedLevelBars(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    level: Int,
    maxLevel: Int,
    activeColor: Color,
    idleColor: Color = Color(0xFF202A36),
) {
    val count = maxLevel.coerceAtLeast(1)
    val gap = (h * 0.12f).coerceAtLeast(1.5f)
    val barH = ((h - gap * (count - 1)) / count).coerceAtLeast(2f)
    for (i in 0 until count) {
        val barIdxFromBottom = count - 1 - i
        val lit = barIdxFromBottom < level
        val frac = (barIdxFromBottom + 1f) / count.toFloat()
        val barW = w * (0.45f + 0.55f * frac)
        drawRect(
            color = if (lit) activeColor else idleColor,
            topLeft = Offset(x, y + i * (barH + gap)),
            size = Size(barW, barH),
        )
    }
}

/** Ducati Multistrada / Touring perspektif şerit & ACC ön radar dalgası grafiği. */
internal fun DrawScope.drawRadarHighwayGraphic(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    gapBars: Int,
    accent: Color,
    bsdLeft: Boolean,
    bsdRight: Boolean,
) {
    val vanishX = x + w * 0.50f
    val vanishY = y + h * 0.12f
    drawLine(Color(0xFF334155), Offset(vanishX - w * 0.06f, vanishY), Offset(x + w * 0.10f, y + h * 0.94f), strokeWidth = 2.2f)
    drawLine(Color(0xFF334155), Offset(vanishX + w * 0.06f, vanishY), Offset(x + w * 0.90f, y + h * 0.94f), strokeWidth = 2.2f)
    for (g in 1..gapBars.coerceIn(1, 4)) {
        val frac = g * 0.16f
        val gy = y + h * (0.28f + frac * 0.65f)
        val gw = w * (0.14f + frac * 0.36f)
        drawLine(accent.copy(alpha = 0.85f), Offset(vanishX - gw * 0.5f, gy), Offset(vanishX + gw * 0.5f, gy), strokeWidth = 3f, cap = StrokeCap.Round)
    }
    if (bsdLeft) drawRect(Color(0xFFFFA800), Offset(x + 4f, y + h * 0.35f), Size(5f, h * 0.30f))
    if (bsdRight) drawRect(Color(0xFFFFA800), Offset(x + w - 9f, y + h * 0.35f), Size(5f, h * 0.30f))
    drawCircle(accent, min(w, h) * 0.075f, Offset(vanishX, y + h * 0.86f))
}

/** Yatış açısına göre mikro kayan safir anti-refle cam ışık süpürmesi (düşük saydamlık). */
internal fun DrawScope.drawAntiReflectiveGlassSweep(
    w: Float,
    h: Float,
    leanDeg: Float,
) {
    val shift = (leanDeg.coerceIn(-55f, 55f) / 55f) * w * 0.14f
    val sheen = Brush.linearGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = 0.042f),
            Color.White.copy(alpha = 0.015f),
            Color.Transparent,
        ),
        start = Offset(w * 0.08f + shift, 0f),
        end = Offset(w * 0.56f + shift, h),
    )
    drawRect(sheen, Offset.Zero, Size(w, h))
}

/** Sönük LCD kristal segment matris dokusu. */
internal fun DrawScope.drawLcdGhostGrid(
    left: Float,
    top: Float,
    w: Float,
    h: Float,
    fg: Color,
) {
    val gridCol = fg.copy(alpha = 0.032f)
    val cols = 12
    val rows = 6
    for (c in 1 until cols) {
        val x = left + w * (c / cols.toFloat())
        drawLine(gridCol, Offset(x, top + 6f), Offset(x, top + h - 6f), 0.75f)
    }
    for (r in 1 until rows) {
        val y = top + h * (r / rows.toFloat())
        drawLine(gridCol, Offset(left + 6f, y), Offset(left + w - 6f, y), 0.75f)
    }
}

/** Otomotiv & Superbike vektörel ikaz lambası şeridi (N, Yağ, ABS, TC, Hararet, Uzun Far). */
internal fun DrawScope.drawAutomotiveTelltaleStrip(
    cx: Float,
    y: Float,
    span: Float,
    ctx: GaugeContext,
) {
    val t = ctx.telemetry
    val slotW = span / 5f
    val x0 = cx - span * 0.5f + slotW * 0.5f
    val fz = (ctx.u * 1.15f).coerceIn(8f, 15f)
    val items = listOf(
        Triple("N", ctx.isNeutral, RL_GREEN),
        Triple("OIL", ctx.mappedRpm < 450.0, RL_RED),
        Triple("ABS", t.displayedSpeedKmh < 5.0 || t.isTcLampFlashing(), RL_AMBER),
        Triple("TC", t.isTcLampFlashing(), Color(0xFF00D4FF)),
        Triple("TEMP", t.coolantTempCelsius >= 104.0, RL_RED),
    )
    items.forEachIndexed { idx, (label, active, col) ->
        val ix = x0 + idx * slotW
        drawCircle(if (active) col.copy(alpha = 0.20f) else Color(0xFF141A22), fz * 0.95f, Offset(ix, y))
        drawCircle(if (active) col else Color(0xFF283240), fz * 0.95f, Offset(ix, y), style = Stroke(1.1f))
        gText(label, ix, y + fz * 0.34f, fz * 0.68f, if (active) col else Color(0xFF475569), android.graphics.Paint.Align.CENTER, ctx.type.label, true)
    }
}
