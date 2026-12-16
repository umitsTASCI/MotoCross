package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Endüstriyel lüks motosiklet TFT arayüz bileşen kiti (Karanlık & Gündüz TFT uyumlu).
 * Tüm paneller keskin pahlı (`CutCornerShape`), üst speküler çizgili ve minimum 56dp dokunmatik hedeflidir.
 */
@Composable
fun TftSurfaceCard(
    scheme: TftColorScheme,
    modifier: Modifier = Modifier,
    accentBar: Color? = null,
    cornerCut: Dp = 6.dp,
    padding: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = CutCornerShape(cornerCut)
    val grad = Brush.verticalGradient(listOf(scheme.panelRaised, scheme.panel))
    Box(
        modifier = modifier
            .clip(shape)
            .background(grad, shape)
            .border(1.dp, scheme.line, shape),
    ) {
        // Üst ince speküler cam yansıması
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = if (scheme.isDark) 0.12f else 0.45f)),
        )
        if (accentBar != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Brush.horizontalGradient(listOf(accentBar, accentBar.copy(alpha = 0.2f)))),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            content = content,
        )
    }
}

@Composable
fun <T> TftSubTabBar(
    items: List<T>,
    selectedItem: T,
    labelOf: (T) -> String,
    scheme: TftColorScheme,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(scheme.panelRaised, scheme.panel))),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { tab ->
                val sel = tab == selectedItem
                val shape = CutCornerShape(4.dp)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 6.dp)
                        .background(
                            brush = if (sel) {
                                Brush.verticalGradient(listOf(scheme.accent.copy(alpha = 0.24f), scheme.accent.copy(alpha = 0.08f)))
                            } else {
                                Brush.verticalGradient(listOf(scheme.bg.copy(alpha = 0.7f), scheme.bg))
                            },
                            shape = shape,
                        )
                        .border(1.dp, if (sel) scheme.accent else scheme.line, shape)
                        .clickable(role = Role.Tab) { onSelect(tab) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = labelOf(tab),
                            style = CockpitTokens.stripLabel.copy(
                                fontSize = 15.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (sel) scheme.accent else scheme.dimInk,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                        )
                        if (sel) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .width(28.dp)
                                    .height(2.dp)
                                    .background(scheme.accent),
                            )
                        }
                    }
                }
            }
            if (trailing != null) trailing()
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(scheme.line))
    }
}

@Composable
fun TftActionButton(
    label: String,
    scheme: TftColorScheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    tint: Color = scheme.accent,
) {
    val shape = CutCornerShape(5.dp)
    val bgBrush = if (primary) {
        Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.82f)))
    } else {
        Brush.verticalGradient(listOf(scheme.panelRaised, scheme.panel))
    }
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(bgBrush, shape)
            .border(1.dp, if (primary) tint else scheme.line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = CockpitTokens.railLabel.copy(fontWeight = FontWeight.Bold),
            color = if (primary) scheme.bg else scheme.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
fun TftMetricTile(
    label: String,
    value: String,
    scheme: TftColorScheme,
    modifier: Modifier = Modifier,
    valueColor: Color = scheme.ink,
    accentColor: Color = scheme.cyan,
) {
    val shape = CutCornerShape(4.dp)
    Column(
        modifier = modifier
            .width(IntrinsicSize.Max)
            .background(Brush.verticalGradient(listOf(scheme.panelRaised, scheme.bg)), shape)
            .border(1.dp, scheme.line, shape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accentColor.copy(alpha = 0.7f)),
        )
        Column(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
            Text(label, style = CockpitTokens.monoMicro.copy(fontSize = 10.sp), color = scheme.dimInk, maxLines = 1, softWrap = false)
            Text(value, style = CockpitTokens.sideValue.live().copy(fontSize = 15.sp), color = valueColor, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun TftNavGlyph(
    mode: CockpitMode,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        when (mode) {
            CockpitMode.RIDE -> {
                drawArc(tint, 145f, 250f, false, Offset(w * 0.1f, h * 0.1f), Size(w * 0.8f, h * 0.8f), style = Stroke(stroke, cap = StrokeCap.Round))
                drawLine(tint, Offset(w * 0.5f, h * 0.55f), Offset(w * 0.78f, h * 0.25f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            CockpitMode.GARAGE -> {
                val p = Path().apply {
                    moveTo(w * 0.1f, h * 0.45f)
                    lineTo(w * 0.5f, h * 0.12f)
                    lineTo(w * 0.9f, h * 0.45f)
                    lineTo(w * 0.9f, h * 0.88f)
                    lineTo(w * 0.1f, h * 0.88f)
                    close()
                }
                drawPath(p, tint, style = Stroke(stroke))
                drawLine(tint, Offset(w * 0.34f, h * 0.65f), Offset(w * 0.66f, h * 0.65f), strokeWidth = stroke)
            }
            CockpitMode.ENGINE -> {
                drawRect(tint, Offset(w * 0.15f, h * 0.3f), Size(w * 0.7f, h * 0.5f), style = Stroke(stroke))
                drawLine(tint, Offset(w * 0.3f, h * 0.16f), Offset(w * 0.7f, h * 0.16f), strokeWidth = stroke)
                drawCircle(tint, w * 0.11f, Offset(w * 0.5f, h * 0.55f))
            }
            CockpitMode.STUDIO -> {
                drawRect(tint, Offset(w * 0.12f, h * 0.16f), Size(w * 0.76f, h * 0.68f), style = Stroke(stroke))
                drawLine(tint, Offset(w * 0.26f, h * 0.42f), Offset(w * 0.74f, h * 0.42f), strokeWidth = stroke)
                drawCircle(tint, w * 0.10f, Offset(w * 0.38f, h * 0.62f))
            }
            CockpitMode.SYSTEM -> {
                drawCircle(tint, w * 0.20f, Offset(w * 0.5f, h * 0.5f), style = Stroke(stroke))
                for (i in 0 until 6) {
                    val ang = i * (PI / 3.0)
                    val p1 = Offset(w * 0.5f + (w * 0.26f * cos(ang)).toFloat(), h * 0.5f + (h * 0.26f * sin(ang)).toFloat())
                    val p2 = Offset(w * 0.5f + (w * 0.42f * cos(ang)).toFloat(), h * 0.5f + (h * 0.42f * sin(ang)).toFloat())
                    drawLine(tint, p1, p2, strokeWidth = stroke, cap = StrokeCap.Round)
                }
            }
        }
    }
}
