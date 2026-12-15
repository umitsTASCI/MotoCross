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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.cockpit.CockpitTokens
import com.oemcluster.pro.cockpit.TftColorScheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Dokunma ve çizim aynı geometriyi paylaşır. Yalnızca [size] ile hesaplanır. */
@Immutable
class IgnitionLayout(val size: Size) {
    private val h = size.height
    val margin = h * 0.04f
    val keyCenter = Offset(size.width * 0.42f, h * 0.60f)
    val keyRadius = h * 0.25f
    val startCenter = Offset(size.width * 0.81f, h * 0.60f)
    val startRadius = h * 0.125f
    val stripRect = Rect(margin * 1.6f, margin * 1.6f, size.width - margin * 1.6f, margin * 1.6f + h * 0.065f)
    val lampTop = stripRect.bottom + h * 0.025f
    val lampH = h * 0.085f

    /** Anahtar halkası konumları için görsel açı (yay 1.4× açılır). */
    fun visualAngle(deg: Float) = deg * 1.4f

    fun startHit(p: Offset) = (p - startCenter).getDistance() <= startRadius * 1.15f
    fun keyHit(p: Offset) = (p - keyCenter).getDistance() <= keyRadius * 1.3f

    /** Dokunma noktasından en yakın anahtar konumu (START hariç). */
    fun nearestPos(p: Offset): KeyPos {
        val v = p - keyCenter
        val deg = Math.toDegrees(kotlin.math.atan2(v.x.toDouble(), -v.y.toDouble())).toFloat() / 1.4f
        return listOf(KeyPos.LOCK, KeyPos.OFF, KeyPos.IGN).minBy { kotlin.math.abs(it.angle - deg) }
    }
}

private val lamps = listOf("ABS", "TC", "OIL", "TEMP", "FI", "SHIFT")

private fun lampColor(name: String, s: TftColorScheme) = when (name) {
    "OIL", "TEMP" -> s.red
    "SHIFT" -> s.green
    else -> s.amber
}

/**
 * Kontak sahnesi. Canlı durum yalnızca çizim aşamasında [frame] lambda'sıyla
 * okunur; recomposition tetiklemez.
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
    val label = CockpitTokens.railLabel
    Canvas(modifier = modifier.fillMaxSize()) {
        val layout = IgnitionLayout(size)
        val f = frame()
        drawBrushed(scheme)
        drawClampPlate(layout, scheme)
        drawRpmStrip(layout, f.rpmNorm, scheme)
        drawLamps(layout, f.lampsLit, scheme, measurer, label)
        drawProfileBadge(layout, profileName, scheme, measurer, label)
        drawKeyCylinder(layout, f, scheme, measurer, label)
        drawStartButton(layout, startPressed(), f.startEnabled, scheme, measurer, label)
        drawChamferFrame(layout, scheme)
    }
}

private fun DrawScope.drawBrushed(s: TftColorScheme) {
    val top = lerp(s.panel, s.panelRaised, 0.7f)
    drawRect(Brush.verticalGradient(listOf(top, s.bg, s.panel)))
    // Fırçalanmış alüminyum: 1 px yatay tel çizgileri, deterministik.
    var y = 0f
    var i = 0
    while (y < size.height) {
        val a = 0.025f + ((i * 37) % 11) / 11f * 0.035f
        drawLine(
            (if (i % 2 == 0) s.ink else s.line).copy(alpha = a),
            Offset(0f, y), Offset(size.width, y), strokeWidth = 1f,
        )
        y += 3f; i++
    }
}

private fun DrawScope.drawClampPlate(l: IgnitionLayout, s: TftColorScheme) {
    val c = l.margin * 1.2f
    val r = Rect(l.margin * 0.5f, l.size.height * 0.30f, l.size.width - l.margin * 0.5f, l.size.height * 0.96f)
    val p = Path().apply {
        moveTo(r.left + c, r.top); lineTo(r.right - c, r.top); lineTo(r.right, r.top + c)
        lineTo(r.right, r.bottom); lineTo(r.left, r.bottom); lineTo(r.left, r.top + c); close()
    }
    drawPath(p, Brush.verticalGradient(listOf(s.panelRaised, s.panel), r.top, r.bottom))
    drawPath(p, s.line, style = Stroke(1.5f))
    listOf(r.left + c * 1.6f, r.right - c * 1.6f).forEach { bx ->
        val b = Offset(bx, r.top + c * 1.3f)
        drawCircle(Brush.radialGradient(listOf(s.ink.copy(alpha = 0.45f), s.line), b, c * 0.5f), c * 0.5f, b)
        drawLine(s.bg, b - Offset(c * 0.3f, 0f), b + Offset(c * 0.3f, 0f), 2f)
    }
}

private fun DrawScope.drawRpmStrip(l: IgnitionLayout, rpm: Float, s: TftColorScheme) {
    val r = l.stripRect
    val n = 40
    val gap = r.width * 0.004f
    val w = (r.width - gap * (n - 1)) / n
    for (i in 0 until n) {
        val k = i / (n - 1f)
        val on = k <= rpm
        val col = when { k > 0.85f -> s.red; k > 0.65f -> s.amber; else -> s.green }
        drawRect(
            if (on) col else s.line.copy(alpha = 0.35f),
            Offset(r.left + i * (w + gap), r.top), Size(w, r.height),
        )
    }
    // 1 dp hairline ölçek
    drawLine(s.dimInk.copy(alpha = 0.6f), Offset(r.left, r.bottom + 3f), Offset(r.right, r.bottom + 3f), 1f)
}

private fun DrawScope.drawLamps(l: IgnitionLayout, lit: Boolean, s: TftColorScheme, m: TextMeasurer, st: TextStyle) {
    val tileW = l.size.width * 0.085f
    val gap = tileW * 0.12f
    val style = st.copy(fontSize = (l.lampH * 0.42f).toSp())
    lamps.forEachIndexed { i, name ->
        val x = l.stripRect.left + i * (tileW + gap)
        val col = lampColor(name, s)
        val rect = Rect(x, l.lampTop, x + tileW, l.lampTop + l.lampH)
        val c = l.lampH * 0.25f
        val p = Path().apply {
            moveTo(rect.left + c, rect.top); lineTo(rect.right, rect.top); lineTo(rect.right, rect.bottom - c)
            lineTo(rect.right - c, rect.bottom); lineTo(rect.left, rect.bottom); lineTo(rect.left, rect.top + c); close()
        }
        drawPath(p, if (lit) col.copy(alpha = 0.22f) else s.panel)
        drawPath(p, if (lit) col else s.line, style = Stroke(if (lit) 2f else 1f))
        val t = m.measure(name, style)
        drawText(t, if (lit) col else s.dimInk, Offset(rect.center.x - t.size.width / 2f, rect.center.y - t.size.height / 2f))
    }
}

private fun DrawScope.drawProfileBadge(l: IgnitionLayout, name: String, s: TftColorScheme, m: TextMeasurer, st: TextStyle) {
    val style = st.copy(fontSize = (l.lampH * 0.42f).toSp())
    val t = m.measure(name, style)
    val pad = l.lampH * 0.4f
    val right = l.stripRect.right
    val rect = Rect(right - t.size.width - pad * 2f, l.lampTop, right, l.lampTop + l.lampH)
    drawRect(s.panelRaised, rect.topLeft, rect.size)
    drawRect(s.accent, rect.topLeft, Size(l.lampH * 0.08f, rect.height))
    drawText(t, s.ink, Offset(rect.left + pad, rect.center.y - t.size.height / 2f))
}

private fun DrawScope.drawKeyCylinder(l: IgnitionLayout, f: IgnitionFrame, s: TftColorScheme, m: TextMeasurer, st: TextStyle) {
    val c = l.keyCenter
    val r = l.keyRadius
    // Dış pah: sweep gradyanlı parlak metal halka
    val metal = Brush.sweepGradient(
        listOf(s.ink.copy(alpha = 0.85f), s.line, s.ink.copy(alpha = 0.55f), s.line, s.ink.copy(alpha = 0.85f)), c,
    )
    drawCircle(metal, r * 1.16f, c)
    drawCircle(Brush.radialGradient(listOf(s.panelRaised, s.bg), c, r), r, c)
    drawCircle(s.line, r, c, style = Stroke(2f))
    // Yansıma bandı
    drawArc(
        s.ink.copy(alpha = 0.16f), startAngle = 200f, sweepAngle = 70f, useCenter = false,
        topLeft = c - Offset(r * 1.08f, r * 1.08f), size = Size(r * 2.16f, r * 2.16f), style = Stroke(r * 0.1f),
    )
    // Konum çentikleri ve etiketler
    val style = st.copy(fontSize = (r * 0.2f).toSp())
    KeyPos.entries.forEach { pos ->
        val a = (l.visualAngle(pos.angle) - 90f) * PI.toFloat() / 180f
        val active = pos == f.keyPos
        val from = c + Offset(cos(a), sin(a)) * (r * 1.2f)
        val to = c + Offset(cos(a), sin(a)) * (r * 1.34f)
        val col = if (active) s.accent else s.dimInk
        drawLine(col, from, to, if (active) 5f else 2f)
        val t = m.measure(pos.label, style)
        val lp = c + Offset(cos(a), sin(a)) * (r * 1.52f)
        drawText(t, col, Offset(lp.x - t.size.width / 2f, lp.y - t.size.height / 2f))
    }
    // Anahtar yuvası + anahtar başı
    drawRoundRect(s.bg, c - Offset(r * 0.07f, r * 0.34f), Size(r * 0.14f, r * 0.68f), CornerRadius(r * 0.03f))
    rotate(l.visualAngle(f.keyAngle), c) {
        val bow = Path().apply {
            val w = r * 0.62f; val hh = r * 0.46f; val ch = hh * 0.35f
            moveTo(c.x - w / 2 + ch, c.y - hh * 1.5f); lineTo(c.x + w / 2 - ch, c.y - hh * 1.5f)
            lineTo(c.x + w / 2, c.y - hh * 1.5f + ch); lineTo(c.x + w / 2, c.y + hh * 0.1f)
            lineTo(c.x - w / 2, c.y + hh * 0.1f); lineTo(c.x - w / 2, c.y - hh * 1.5f + ch); close()
        }
        drawPath(bow, Brush.horizontalGradient(listOf(s.ink.copy(alpha = 0.55f), s.ink, s.ink.copy(alpha = 0.5f)), c.x - r * 0.3f, c.x + r * 0.3f))
        drawPath(bow, s.line, style = Stroke(1.5f))
        drawCircle(s.bg, r * 0.07f, Offset(c.x, c.y - r * 0.55f))
        drawCircle(s.panelRaised, r * 0.16f, c)
        drawCircle(s.line, r * 0.16f, c, style = Stroke(2f))
    }
}

private fun DrawScope.drawStartButton(
    l: IgnitionLayout, pressed: Boolean, enabled: Boolean, s: TftColorScheme, m: TextMeasurer, st: TextStyle,
) {
    val c = l.startCenter
    val r = l.startRadius
    val edge = Rect(c.x - r * 1.25f, c.y - r * 1.25f, c.x + r * 1.25f, c.y + r * 1.25f)
    val ch = r * 0.45f
    val p = Path().apply {
        moveTo(edge.left + ch, edge.top); lineTo(edge.right - ch, edge.top); lineTo(edge.right, edge.top + ch)
        lineTo(edge.right, edge.bottom - ch); lineTo(edge.right - ch, edge.bottom); lineTo(edge.left + ch, edge.bottom)
        lineTo(edge.left, edge.bottom - ch); lineTo(edge.left, edge.top + ch); close()
    }
    drawPath(p, s.panelRaised); drawPath(p, s.line, style = Stroke(2f))
    val base = if (enabled || pressed) s.red else lerp(s.red, s.bg, 0.65f)
    val face = if (pressed) lerp(base, s.bg, 0.25f) else base
    drawCircle(Brush.radialGradient(listOf(lerp(face, s.ink, 0.25f), face), c - Offset(r * 0.25f, r * 0.3f), r * 1.4f), r * 0.95f, c)
    drawCircle(s.bg.copy(alpha = 0.6f), r * 0.95f, c, style = Stroke(3f))
    val t = m.measure("START", st.copy(fontSize = (r * 0.36f).toSp()))
    drawText(t, if (enabled || pressed) s.ink else s.dimInk, Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
}

private fun DrawScope.drawChamferFrame(l: IgnitionLayout, s: TftColorScheme) {
    val c = l.margin * 1.1f
    val r = Rect(l.margin * 0.4f, l.margin * 0.4f, size.width - l.margin * 0.4f, size.height - l.margin * 0.4f)
    val p = Path().apply {
        moveTo(r.left + c, r.top); lineTo(r.right - c, r.top); lineTo(r.right, r.top + c)
        lineTo(r.right, r.bottom - c); lineTo(r.right - c, r.bottom); lineTo(r.left + c, r.bottom)
        lineTo(r.left, r.bottom - c); lineTo(r.left, r.top + c); close()
    }
    drawPath(p, s.accent.copy(alpha = 0.8f), style = Stroke(2f))
}
