package com.oemcluster.pro.ignition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.cockpit.CockpitTokens
import com.oemcluster.pro.cockpit.TftColorScheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Dokunma ve çizim aynı geometriyi paylaşır. Yalnızca [size] ile hesaplanır. */
@Immutable
class IgnitionLayout(val size: Size) {
    private val h = size.height
    private val w = size.width
    val margin = h * 0.032f
    val stripRect = Rect(w * 0.032f, h * 0.044f, w * 0.968f, h * 0.092f)
    val lampTop = h * 0.145f
    val lampH = h * 0.072f
    val yokeRect = Rect(w * 0.032f, h * 0.255f, w * 0.968f, h * 0.955f)
    val keyCenter = Offset(w * 0.40f, h * 0.635f)
    val keyRadius = h * 0.188f
    val startCenter = Offset(w * 0.79f, h * 0.635f)
    val startRadius = h * 0.114f

    /** Anahtar halkası konumları için görsel açı (yay 1.35× açılır). */
    fun visualAngle(deg: Float) = deg * 1.35f

    fun startHit(p: Offset) = (p - startCenter).getDistance() <= startRadius * 1.18f
    fun keyHit(p: Offset) = (p - keyCenter).getDistance() <= keyRadius * 1.35f

    /** Dokunma noktasından en yakın anahtar konumu (START hariç). */
    fun nearestPos(p: Offset): KeyPos {
        val v = p - keyCenter
        val deg = Math.toDegrees(atan2(v.x.toDouble(), -v.y.toDouble())).toFloat() / 1.35f
        return listOf(KeyPos.LOCK, KeyPos.OFF, KeyPos.IGN).minBy { abs(it.angle - deg) }
    }
}

private val lamps = listOf("ABS", "TC", "OIL", "TEMP", "FI", "SHIFT")
private val rpmTicks = listOf("0", "2", "4", "6", "8", "10", "12")

private fun lampColor(name: String, s: TftColorScheme) = when (name) {
    "OIL", "TEMP" -> s.red
    "SHIFT" -> s.green
    else -> s.amber
}

private fun phaseLabel(p: IgnitionPhase): String = when (p) {
    IgnitionPhase.KEY -> "KONTAK AÇILIYOR"
    IgnitionPhase.SELF_TEST -> "SİSTEM KONTROLÜ"
    IgnitionPhase.PRIME -> "YAKIT POMPASI"
    IgnitionPhase.CRANK -> "MARŞ"
    IgnitionPhase.FIRE, IgnitionPhase.DONE -> "MOTOR HAZIR"
}

/**
 * Amiral gemisi minimalist CNC kontak sahnesi. Canlı durum yalnızca çizim
 * aşamasında [frame] lambda'sıyla okunur; 120 Hz sıfır recomposition.
 */
@Composable
fun IgnitionScene(
    frame: () -> IgnitionFrame,
    startPressed: () -> Boolean,
    scheme: TftColorScheme,
    profileName: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = CockpitTokens.railLabel
    val monoStyle = CockpitTokens.monoMicro
    val phaseStyle = CockpitTokens.phaseStatus
    Canvas(modifier = modifier.fillMaxSize()) {
        val layout = IgnitionLayout(size)
        val f = frame()
        drawBackdrop(scheme)
        drawRpmStrip(layout, f.rpmNorm, scheme, measurer, monoStyle)
        drawLamps(layout, f.lampsLit, scheme, measurer, labelStyle)
        drawProfileBadge(layout, profileName, scheme, measurer, labelStyle)
        drawYokePlate(layout, f.phase, scheme, measurer, phaseStyle)
        drawKeyCylinder(layout, f, scheme, measurer, labelStyle)
        drawStartButton(layout, startPressed(), f.startEnabled, scheme, measurer, labelStyle)
        drawHudFooter(layout, f, scheme, measurer, monoStyle)
    }
}

private fun DrawScope.drawBackdrop(s: TftColorScheme) {
    drawRect(Brush.verticalGradient(listOf(s.bg, lerp(s.bg, s.panel, 0.45f), s.bg)))
    // İnce teknik kılavuz çizgileri
    val step = 12.dp.toPx()
    val gridColor = s.ink.copy(alpha = if (s.isDark) 0.03f else 0.045f)
    var y = step
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.drawRpmStrip(
    l: IgnitionLayout, rpm: Float, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val r = l.stripRect
    val n = 44
    val gap = r.width * 0.0045f
    val w = (r.width - gap * (n - 1)) / n
    for (i in 0 until n) {
        val k = i / (n - 1f)
        val on = k <= rpm
        val col = when {
            k > 0.84f -> s.red
            k > 0.64f -> s.amber
            else -> s.green
        }
        val left = r.left + i * (w + gap)
        if (on) {
            drawRect(col.copy(alpha = 0.22f), Offset(left - 1f, r.top - 2f), Size(w + 2f, r.height + 4f))
        }
        drawRect(if (on) col else s.line.copy(alpha = 0.55f), Offset(left, r.top), Size(w, r.height))
    }
    drawLine(s.line, Offset(r.left, r.bottom + 4f), Offset(r.right, r.bottom + 4f), 1.dp.toPx())
    val tickStyle = st.copy(fontSize = (l.size.height * 0.022f).toSp())
    rpmTicks.forEachIndexed { idx, txt ->
        val x = r.left + (r.width - 14f) * (idx / (rpmTicks.size - 1f))
        val t = m.measure(txt, tickStyle)
        drawText(t, s.dimInk, Offset(x, r.bottom + 6f))
    }
}

private fun DrawScope.drawLamps(
    l: IgnitionLayout, lit: Boolean, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val tileW = l.size.width * 0.078f
    val gap = tileW * 0.14f
    val style = st.copy(fontSize = (l.lampH * 0.38f).toSp())
    val c = l.lampH * 0.22f
    lamps.forEachIndexed { i, name ->
        val x = l.stripRect.left + i * (tileW + gap)
        val col = lampColor(name, s)
        val rect = Rect(x, l.lampTop, x + tileW, l.lampTop + l.lampH)
        val p = chamferPath(rect, c)
        if (lit) {
            drawCircle(
                Brush.radialGradient(listOf(col.copy(alpha = 0.30f), Color.Transparent), rect.center, tileW * 0.65f),
                tileW * 0.65f, rect.center,
            )
        }
        drawPath(p, if (lit) col.copy(alpha = 0.18f) else s.panel)
        drawPath(p, if (lit) col else s.line, style = Stroke(if (lit) 2.dp.toPx() else 1.dp.toPx()))
        val t = m.measure(name, style)
        drawText(t, if (lit) col else s.dimInk, Offset(rect.center.x - t.size.width / 2f, rect.center.y - t.size.height / 2f))
    }
}

private fun DrawScope.drawProfileBadge(
    l: IgnitionLayout, name: String, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val style = st.copy(fontSize = (l.lampH * 0.40f).toSp())
    val t = m.measure(name, style)
    val pad = l.lampH * 0.42f
    val right = l.stripRect.right
    val rect = Rect(right - t.size.width - pad * 2f, l.lampTop, right, l.lampTop + l.lampH)
    drawRect(s.panelRaised, rect.topLeft, rect.size)
    drawRect(s.line, rect.topLeft, rect.size, style = Stroke(1.dp.toPx()))
    drawRect(s.accent, rect.topLeft, Size(3.dp.toPx(), rect.height))
    drawText(t, s.ink, Offset(rect.left + pad, rect.center.y - t.size.height / 2f))
}

private fun DrawScope.drawYokePlate(
    l: IgnitionLayout, phase: IgnitionPhase, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val r = l.yokeRect
    val ch = l.margin * 0.85f
    val path = chamferPath(r, ch)
    drawPath(path, Brush.verticalGradient(listOf(s.panelRaised, s.panel), r.top, r.bottom))
    drawPath(path, s.line, style = Stroke(1.dp.toPx()))
    // CNC çatal sıkma cıvataları (üst iki köşe)
    val boltR = ch * 0.42f
    listOf(r.left + ch * 1.9f, r.right - ch * 1.9f).forEach { bx ->
        val b = Offset(bx, r.top + ch * 1.25f)
        drawCircle(s.bg, boltR * 1.15f, b)
        drawCircle(Brush.radialGradient(listOf(s.panelRaised, s.line), b, boltR), boltR, b)
        drawCircle(s.dimInk.copy(alpha = 0.6f), boltR * 0.45f, b, style = Stroke(1.5f))
    }
    // Üst ortada sekans faz göstergesi
    val status = phaseLabel(phase)
    val statusStyle = st.copy(fontSize = (l.size.height * 0.025f).toSp())
    val measured = m.measure(status, statusStyle)
    val col = if (phase == IgnitionPhase.CRANK) s.red else s.accent
    drawText(measured, col, Offset(r.center.x - measured.size.width / 2f, r.top + ch * 0.72f))
}

private fun DrawScope.drawKeyCylinder(
    l: IgnitionLayout, f: IgnitionFrame, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val c = l.keyCenter
    val r = l.keyRadius
    // Dış oluk & fırçalanmış CNC bilezik
    drawCircle(s.bg, r * 1.24f, c)
    val metal = Brush.sweepGradient(
        listOf(s.panelRaised, s.dimInk.copy(alpha = 0.45f), s.panel, s.dimInk.copy(alpha = 0.55f), s.panelRaised), c,
    )
    drawCircle(metal, r * 1.16f, c)
    drawCircle(s.line, r * 1.16f, c, style = Stroke(1.dp.toPx()))
    drawCircle(Brush.radialGradient(listOf(s.panelRaised, s.bg), c, r), r * 0.98f, c)
    drawCircle(s.line, r * 0.98f, c, style = Stroke(1.5f))

    // Aktif yay izi (LOCK -> aktif konum)
    val activeDeg = l.visualAngle(f.keyAngle) - 90f
    val lockDeg = l.visualAngle(KeyPos.LOCK.angle) - 90f
    drawArc(
        s.accent.copy(alpha = 0.75f),
        startAngle = lockDeg,
        sweepAngle = (activeDeg - lockDeg).coerceAtLeast(2f),
        useCenter = false,
        topLeft = c - Offset(r * 1.07f, r * 1.07f),
        size = Size(r * 2.14f, r * 2.14f),
        style = Stroke(3.dp.toPx(), cap = StrokeCap.Butt),
    )

    // Konum çentikleri ve etiketler
    val labelStyle = st.copy(fontSize = (r * 0.21f).toSp())
    KeyPos.entries.forEach { pos ->
        val a = (l.visualAngle(pos.angle) - 90f) * PI.toFloat() / 180f
        val active = pos == f.keyPos
        val from = c + Offset(cos(a), sin(a)) * (r * 1.22f)
        val to = c + Offset(cos(a), sin(a)) * (r * 1.36f)
        val col = if (active) (if (pos == KeyPos.START) s.red else s.accent) else s.dimInk
        drawLine(col, from, to, strokeWidth = if (active) 3.dp.toPx() else 1.5.dp.toPx())
        val t = m.measure(pos.label, labelStyle)
        val lp = c + Offset(cos(a), sin(a)) * (r * 1.56f)
        drawText(t, col, Offset(lp.x - t.size.width / 2f, lp.y - t.size.height / 2f))
    }

    // Modern lazer kesim anahtar başı (ince pahlı gövde + metalik sırt)
    drawRoundRect(s.bg, c - Offset(r * 0.055f, r * 0.34f), Size(r * 0.11f, r * 0.68f), CornerRadius(r * 0.025f))
    rotate(l.visualAngle(f.keyAngle), c) {
        val bw = r * 0.34f
        val topY = c.y - r * 0.82f
        val botY = c.y + r * 0.16f
        val ch = bw * 0.32f
        val bow = Path().apply {
            moveTo(c.x - bw * 0.4f + ch * 0.5f, topY)
            lineTo(c.x + bw * 0.4f - ch * 0.5f, topY)
            lineTo(c.x + bw * 0.52f, topY + ch)
            lineTo(c.x + bw * 0.44f, botY - ch)
            lineTo(c.x + bw * 0.25f, botY)
            lineTo(c.x - bw * 0.25f, botY)
            lineTo(c.x - bw * 0.44f, botY - ch)
            lineTo(c.x - bw * 0.52f, topY + ch)
            close()
        }
        drawPath(
            bow,
            Brush.horizontalGradient(
                listOf(s.panel, lerp(s.panelRaised, s.ink, 0.28f), s.panel),
                c.x - bw * 0.52f, c.x + bw * 0.52f,
            ),
        )
        drawPath(bow, s.ink.copy(alpha = 0.45f), style = Stroke(1.2.dp.toPx()))
        drawLine(s.accent.copy(alpha = 0.85f), Offset(c.x, topY + ch * 0.8f), Offset(c.x, c.y - r * 0.16f), 2.dp.toPx())
        drawCircle(s.bg, r * 0.05f, Offset(c.x, topY + ch * 0.45f))
        drawCircle(s.panelRaised, r * 0.12f, c)
        drawCircle(s.line, r * 0.12f, c, style = Stroke(1.5.dp.toPx()))
    }
}

private fun DrawScope.drawStartButton(
    l: IgnitionLayout, pressed: Boolean, enabled: Boolean, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val c = l.startCenter
    val r = l.startRadius
    val edge = Rect(c.x - r * 1.28f, c.y - r * 1.28f, c.x + r * 1.28f, c.y + r * 1.28f)
    val housing = chamferPath(edge, r * 0.42f)
    drawPath(housing, s.panelRaised)
    drawPath(housing, if (enabled || pressed) s.red.copy(alpha = 0.7f) else s.line, style = Stroke(1.5.dp.toPx()))

    val active = enabled || pressed
    val idleCrimson = if (s.isDark) Color(0xFF7A1620) else Color(0xFF9E1F2C)
    val base = if (active) s.red else idleCrimson
    val face = if (pressed) lerp(base, Color.Black, 0.22f) else base
    if (active) {
        drawCircle(s.red.copy(alpha = 0.26f), r * 1.08f, c, style = Stroke(2.5.dp.toPx()))
    }
    drawCircle(
        Brush.radialGradient(listOf(lerp(face, Color.White, 0.14f), face), c - Offset(r * 0.22f, r * 0.25f), r * 1.3f),
        r * 0.94f, c,
    )
    drawCircle(Color.Black.copy(alpha = 0.45f), r * 0.94f, c, style = Stroke(2.dp.toPx()))

    // İnce marş/güç halkası + START metni
    val iconC = Offset(c.x, c.y - r * 0.24f)
    val iconR = r * 0.20f
    drawArc(
        Color.White.copy(alpha = if (active) 0.95f else 0.72f),
        startAngle = -55f, sweepAngle = 290f, useCenter = false,
        topLeft = iconC - Offset(iconR, iconR), size = Size(iconR * 2f, iconR * 2f),
        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
    )
    drawLine(
        Color.White.copy(alpha = if (active) 0.95f else 0.72f),
        Offset(iconC.x, iconC.y - iconR * 1.25f), Offset(iconC.x, iconC.y - iconR * 0.1f),
        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
    )
    val t = m.measure("START", st.copy(fontSize = (r * 0.30f).toSp()))
    drawText(
        t,
        Color.White.copy(alpha = if (active) 1f else 0.85f),
        Offset(c.x - t.size.width / 2f, c.y + r * 0.12f),
    )
}

private fun DrawScope.drawHudFooter(
    l: IgnitionLayout, f: IgnitionFrame, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val left = l.yokeRect.left + l.margin * 0.9f
    val barY = l.yokeRect.bottom - l.margin * 0.65f
    val barW = l.size.width * 0.60f
    val style = st.copy(fontSize = (l.size.height * 0.022f).toSp())
    val info = m.measure("ECU OK  ·  12.6 V  ·  %100 OFFLINE", style)
    drawText(info, s.dimInk, Offset(left, barY - info.size.height - 6.dp.toPx()))
    drawRect(s.line, Offset(left, barY), Size(barW, 3.dp.toPx()))
    val fillW = barW * f.progress.coerceIn(0f, 1f)
    if (fillW > 0f) {
        drawRect(s.accent, Offset(left, barY), Size(fillW, 3.dp.toPx()))
    }
}

private fun chamferPath(r: Rect, c: Float): Path = Path().apply {
    moveTo(r.left + c, r.top)
    lineTo(r.right - c, r.top)
    lineTo(r.right, r.top + c)
    lineTo(r.right, r.bottom - c)
    lineTo(r.right - c, r.bottom)
    lineTo(r.left + c, r.bottom)
    lineTo(r.left, r.bottom - c)
    lineTo(r.left, r.top + c)
    close()
}
