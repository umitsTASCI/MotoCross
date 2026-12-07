package com.oemcluster.pro.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp

/**
 * Tasarım sisteminin paylaşılan yüzeyleri. Yeni ekranlar (onboarding, NAV,
 * STUDIO) buradan beslenir; böylece "kart" kavramı tek yerde tanımlıdır.
 */

/** Eldivenle kullanım: en az [min] dp dokunma alanı. */
fun Modifier.mcMinTouch(min: Dp = McTheme.Dim.touch): Modifier =
    sizeIn(minWidth = min, minHeight = min)

/** Panel yüzeyi: katmanlı zemin, hairline kenar, üstte aksan çizgisi. */
@Composable
fun McPanel(
    modifier: Modifier = Modifier,
    accent: Color = McTheme.Colors.accent,
    showTopEdge: Boolean = true,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        color = McTheme.Colors.panel,
        shape = RoundedCornerShape(McTheme.Radius.xxl),
        border = BorderStroke(McTheme.Dim.stroke, McTheme.Colors.border)
    ) {
        Column {
            if (showTopEdge) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(McTheme.Dim.strokeThick)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    accent.copy(alpha = 0.9f),
                                    accent.copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            content()
        }
    }
}

/** Bölüm başlığı: indeks · başlık · ince çizgi · detay. */
@Composable
fun McSectionHeader(
    index: String,
    title: String,
    detail: String? = null,
    accent: Color = McTheme.Colors.accent
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = McTheme.Space.base,
                bottom = McTheme.Space.xxs,
                start = McTheme.Space.xxs,
                end = McTheme.Space.xxs
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = index,
            color = accent,
            fontSize = McTheme.Type.label,
            fontWeight = McTheme.Type.labelWeight,
            fontFamily = McTheme.Type.Mono
        )
        Spacer(Modifier.width(McTheme.Space.n9))
        Text(
            text = title,
            color = McTheme.Colors.text,
            fontSize = McTheme.Type.caption,
            fontWeight = McTheme.Type.titleWeight,
            letterSpacing = McTheme.Tracking.wide,
            maxLines = 1
        )
        Spacer(Modifier.width(McTheme.Space.lg))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(McTheme.Dim.hair)
                .background(McTheme.Colors.border)
        )
        if (detail != null) {
            Spacer(Modifier.width(McTheme.Space.lg))
            Text(
                text = detail,
                color = McTheme.Colors.dim,
                fontSize = McTheme.Type.tiny,
                letterSpacing = McTheme.Tracking.snug,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Durum çipi: seçili/aktif olduğunda aksan kenarı ve yumuşak zemin. */
@Composable
fun McChip(
    text: String,
    selected: Boolean = false,
    accent: Color = McTheme.Colors.accent,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.14f) else McTheme.Colors.panel2,
        shape = RoundedCornerShape(McTheme.Radius.ml),
        border = BorderStroke(
            McTheme.Dim.stroke,
            if (selected) accent.copy(alpha = 0.55f) else McTheme.Colors.border
        ),
        modifier = Modifier
            .mcMinTouch(McTheme.Dim.touchCompact)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = McTheme.Space.lg,
                vertical = McTheme.Space.base
            ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (selected) accent else McTheme.Colors.muted,
                fontSize = McTheme.Type.body,
                fontWeight = if (selected) McTheme.Type.labelWeight else McTheme.Type.bodyWeight,
                letterSpacing = McTheme.Tracking.snug,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Tek okuma kutusu: etiket üstte, değer + birim altta. */
@Composable
fun McStat(
    label: String,
    value: String,
    unit: String = "",
    tone: Color = McTheme.Colors.text,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(McTheme.Radius.ml))
            .background(McTheme.Colors.panel2)
            .border(
                McTheme.Dim.stroke,
                McTheme.Colors.border,
                RoundedCornerShape(McTheme.Radius.ml)
            )
            .padding(horizontal = McTheme.Space.md, vertical = McTheme.Space.base)
    ) {
        Text(
            text = label,
            color = McTheme.Colors.dim,
            fontSize = McTheme.Type.micro,
            fontFamily = McTheme.Type.Mono,
            letterSpacing = McTheme.Tracking.normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(McTheme.Space.s))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(McTheme.Space.s)) {
            Text(
                text = value,
                color = tone,
                fontSize = McTheme.Type.subtitle,
                fontWeight = McTheme.Type.titleWeight,
                fontFamily = McTheme.Type.Mono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    color = McTheme.Colors.muted,
                    fontSize = McTheme.Type.tiny,
                    fontFamily = McTheme.Type.Mono,
                    maxLines = 1
                )
            }
        }
    }
}

/** Küçük aksiyon düğmesi; 56 dp hedef, ince çerçeve. */
@Composable
fun McAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = McTheme.Colors.accent,
    enabled: Boolean = true
) {
    Surface(
        color = if (enabled) accent.copy(alpha = 0.12f) else McTheme.Colors.panel2,
        shape = RoundedCornerShape(McTheme.Radius.ml),
        border = BorderStroke(
            McTheme.Dim.stroke,
            if (enabled) accent.copy(alpha = 0.5f) else McTheme.Colors.border
        ),
        modifier = modifier
            .mcMinTouch()
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = McTheme.Space.lg,
                vertical = McTheme.Space.base
            ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (enabled) accent else McTheme.Colors.dim,
                fontSize = McTheme.Type.bodyLg,
                fontWeight = McTheme.Type.labelWeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
