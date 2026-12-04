package com.oemcluster.pro.renderer

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.oemcluster.pro.catalog.CustomGaugeBackdrop
import com.oemcluster.pro.catalog.CustomGaugeBezel
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeDetail
import com.oemcluster.pro.catalog.CustomGaugeDockStyle
import com.oemcluster.pro.catalog.CustomGaugeDockDivider
import com.oemcluster.pro.catalog.CustomGaugeDialDirection
import com.oemcluster.pro.catalog.CustomGaugeFontFamily
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeLedOrder
import com.oemcluster.pro.catalog.CustomGaugeGearPod
import com.oemcluster.pro.catalog.CustomGaugeNeedleCap
import com.oemcluster.pro.catalog.CustomGaugeNeedleStyle
import com.oemcluster.pro.catalog.CustomGaugeNumberStyle
import com.oemcluster.pro.catalog.CustomGaugePanelEdge
import com.oemcluster.pro.catalog.CustomGaugeRedlineStyle
import com.oemcluster.pro.catalog.CustomGaugeShiftLedShape
import com.oemcluster.pro.catalog.CustomGaugeTickStyle
import com.oemcluster.pro.catalog.CustomGaugeTrackStyle
import com.oemcluster.pro.catalog.CustomGaugeTypography
import com.oemcluster.pro.catalog.CustomGaugeUnitStyle
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.label
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * CUSTOM kategorisinin bağımsız kompozisyon motoru.
 *
 * OEM dağıtıcısından tamamen ayrıdır: 307 OEM kadranın piksel yerleşimi bu dosyadaki
 * hiçbir değişiklikten etkilenmez. Kullanıcı formu (12 yapı), tipografiyi, paleti,
 * doku/çerçeve/çentik/dolgu/ibre/redline efektlerini, LED geometrisini, vites podunu,
 * alt panel stilini ve 22 bileşenin açık/kapalı hâllerini seçer; bu motor yalnızca
 * seçilenleri çizer.
 *
 * Yerleşim iskelesi (tüm formlar bunu paylaşır, hiçbir öğe üst üste binmez):
 *   0.112h başlık çizgisi · 0.148h shift şeridi · 0.192h..0.700h kadran gövdesi
 *   0.728h.. veri iskelesi · en altta durum şeridi.
 */
internal fun DrawScope.drawCustomGauge(ctxIn: GaugeContext) {
    val cfg = ctxIn.spec.customConfig ?: return
    val detail = cfg.detail
    // Kanal mürekkebi: parlak rakamlar `p.fg`, soluk etiketler `p.muted` üzerinden
    // çizildiği için iki rol tek noktada ezilir. Kopya yalnızca bu renkleri taşır;
    // aşağıdaki gövde kodu hiç değişmeden aynı `ctx` ile çalışır.
    val ctx = ctxIn.copy(
        palette = ctxIn.palette.copy(
            fg = detail.ink(detail.valueColorHex, ctxIn.palette.fg),
            muted = detail.ink(detail.labelColorHex, ctxIn.palette.muted)
        )
    )
    val h = ctx.h
    val w = ctx.w
    // Renk motoru yalnızca üç aksan rengine uygulanır; kimlik ayarında renk aynen döner.
    val accent = detail.engine(Color(cfg.accentColorHex))
    val secondary = detail.engine(Color(cfg.secondaryColorHex))
    val tertiary = detail.engine(Color(cfg.tertiaryColorHex))
    val digits = detail.valueFont.resolve(cfg.typography.digitFamily())
    val labels = detail.labelFont.resolve(cfg.typography.labelFamily())
    val italic = cfg.typography == CustomGaugeTypography.RACING

    val railH = if (ctx.showStatusRail) h * 0.082f else 0f
    val mainTop = h * 0.192f
    val mainBottom = h * 0.700f
    // Alt panel yüksekliği: taban 0.728h bandı ölçeklenir, üst kenar gövdenin altına
    // (mainBottom) kadar büyüyebilir. 100% çarpanı bugünkü çizgiyi birebir verir.
    val dockBottom = h - railH - ctx.u * 2.0f
    val dockBaseHeight = dockBottom - h * 0.728f
    val dockTop = (h * 0.728f - dockBaseHeight * (detail.dockHeightFactor - 1f))
        .coerceAtLeast(mainBottom)

    // Elle geometri: tüm gövdeyi (çentik, ibre, bant, rakamlar) birlikte kaydırır.
    // Böylece kullanıcı yayı sağa/sola veya yukarı/aşağı taşıyabilir; serbest
    // yerleşimdeki widget'lar bu kaydırmadan bağımsız kalır.
    val bodyShiftX = w * cfg.dialCenterXPercent.coerceIn(-30, 30) / 100f
    val bodyShiftY = (mainBottom - mainTop) * cfg.dialCenterYPercent.coerceIn(-30, 30) / 100f

    // Katman sırası: doku → çerçeve → başlık → shift → gövde → veri iskelesi → rail.
    // Doku, ışıma ve amblem kendi renk kanallarını aksandan çözer (null = aksan).
    drawCustomBackdrop(ctx, cfg, detail.ink(detail.backdropTintColorHex, accent), secondary, tertiary)
    drawCustomBezel(ctx, cfg, accent, secondary, tertiary)
    drawCustomEdgeGlow(ctx, cfg, detail.ink(detail.glowColorHex, accent))
    drawCustomHeader(ctx, cfg, accent, secondary)

    if (cfg.showGaugeBody) {
        if (!cfg.freeformLayout) {
            drawCustomShiftBar(ctx, cfg, accent, secondary)
        }
        withTransform({ translate(bodyShiftX, bodyShiftY) }) {
            when (cfg.form) {
                CustomGaugeForm.ARC_LEFT, CustomGaugeForm.ARC_RIGHT ->
                    drawCustomArc(ctx, cfg, accent, secondary, digits, labels, italic, mainTop, mainBottom)

                CustomGaugeForm.BAR_TOP, CustomGaugeForm.BAR_BOTTOM ->
                    drawCustomBar(ctx, cfg, accent, secondary, digits, labels, italic, mainTop, mainBottom)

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
        }
    }

    if (cfg.freeformLayout) {
        drawCustomFreeformWidgets(ctx, cfg, accent, secondary, digits, labels, italic)
    } else {
        // Gövde kapalıyken hız/vites/devir kaybolmaz: çekirdek rakamlar formun
        // varsayılan yerlerinde çizilir, veri kartları alt iskelede kalır. Aksi
        // hâlde "gövdeyi çiz" anahtarı, dock modunda kadranın en önemli üç
        // rakamını sessizce siliyordu.
        if (!cfg.showGaugeBody) {
            // Veri kartı varsa alt panel çizilir; çekirdek rakamlar onun üst
            // kenarını aşmamalı. Panel yoksa varsayılan yerler korunur.
            val dockDrawn = cfg.widgets.any { it in CustomGaugeConfig.DATA_WIDGETS }
            drawCustomCoreReadouts(
                ctx,
                cfg,
                accent,
                secondary,
                digits,
                labels,
                italic,
                dockTopPercent = if (dockDrawn) dockTop / h * 100f else 100f
            )
        }
        drawCustomDock(ctx, cfg, accent, digits, labels, dockTop, dockBottom)
    }
    drawCustomAtmosphere(ctx, detail)
    drawStatusRail(ctx, RailStyle.TFT)
}

/* =====================================================================================
 *  ARKA PLAN DOKUSU VE ÇERÇEVE (BEZEL)
 * ===================================================================================== */

/**
 * Panelin içini boyayan ikinci katman. Tüm desenler `palette.fg`/aksan türevlidir;
 * böylece açık (Ivory) ve koyu paletlerde de okunabilir kalır. Yoğunluk `glowPercent`
 * ile ölçeklenir, ama üst sınırı düşüktür: metinler her zaman desenin önünde okunur.
 */
private fun DrawScope.drawCustomBackdrop(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color,
    tertiary: Color
) {
    if (cfg.backdrop == CustomGaugeBackdrop.SOLID) return
    val opacity = cfg.backdropAlphaFraction
    if (opacity <= 0.01f) return
    val p = ctx.palette
    val w = ctx.w
    val h = ctx.h
    val u = ctx.u
    val boost = (0.45f + cfg.glowFraction * 0.85f) * opacity
    val line = p.fg.copy(alpha = 0.055f * boost)
    val lineAlt = accent.copy(alpha = 0.06f * boost)
    val third = tertiary.copy(alpha = 0.05f * boost)

    when (cfg.backdrop) {
        CustomGaugeBackdrop.SOLID -> Unit

        CustomGaugeBackdrop.CARBON_WEAVE -> {
            val step = u * 3.1f
            var x = -h
            while (x < w + h) {
                drawLine(line, Offset(x, 0f), Offset(x + h, h), strokeWidth = u * 0.45f)
                drawLine(line.copy(alpha = line.alpha * 0.7f), Offset(x + h, 0f), Offset(x, h), strokeWidth = u * 0.45f)
                x += step
            }
        }

        CustomGaugeBackdrop.BRUSHED_METAL -> {
            val step = u * 0.85f
            var y = 0f
            var i = 0
            while (y < h) {
                val a = (0.030f + 0.030f * ((i * 29) % 13) / 13f) * boost
                drawLine(
                    p.fg.copy(alpha = a),
                    Offset(0f, y),
                    Offset(w, y),
                    strokeWidth = max(1f, u * 0.12f)
                )
                y += step
                i++
            }
        }

        CustomGaugeBackdrop.GRID_MESH -> {
            val step = u * 4.0f
            var x = 0f
            while (x < w) {
                drawLine(line, Offset(x, 0f), Offset(x, h), strokeWidth = max(1f, u * 0.10f))
                x += step
            }
            var y = 0f
            while (y < h) {
                drawLine(line, Offset(0f, y), Offset(w, y), strokeWidth = max(1f, u * 0.10f))
                y += step
            }
        }

        CustomGaugeBackdrop.DOT_GRID -> {
            val step = u * 5.4f
            var y = step * 0.5f
            while (y < h) {
                var x = step * 0.5f
                while (x < w) {
                    drawCircle(line, u * 0.32f, Offset(x, y))
                    x += step
                }
                y += step
            }
        }

        CustomGaugeBackdrop.HEX_MESH -> {
            val step = u * 9.0f
            val rowStep = step * 0.86f
            var y = u * 2f
            var row = 0
            while (y < h) {
                var x = if (row % 2 == 0) step * 0.5f else step
                while (x < w) {
                    val r = step * 0.46f
                    val path = Path()
                    for (k in 0 until 6) {
                        val a = Math.toRadians((60.0 * k - 30.0))
                        val px = x + (r * kotlin.math.cos(a)).toFloat()
                        val py = y + (r * kotlin.math.sin(a)).toFloat()
                        if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    drawPath(path, line.copy(alpha = line.alpha * 0.85f), style = Stroke(max(1f, u * 0.10f)))
                    x += step
                }
                y += rowStep
                row++
            }
        }

        CustomGaugeBackdrop.SCANLINES -> {
            val step = u * 0.75f
            var y = 0f
            var i = 0
            while (y < h) {
                drawLine(
                    p.fg.copy(alpha = if (i % 2 == 0) 0.045f * boost else 0.018f * boost),
                    Offset(0f, y),
                    Offset(w, y),
                    strokeWidth = max(1f, u * 0.14f)
                )
                y += step
                i++
            }
        }

        CustomGaugeBackdrop.VIGNETTE -> {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f * boost)),
                    center = Offset(w * 0.5f, h * 0.44f),
                    radius = max(w, h) * 0.78f
                ),
                topLeft = Offset.Zero,
                size = Size(w, h)
            )
        }

        CustomGaugeBackdrop.GRADIENT -> {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.11f * boost),
                        Color.Transparent,
                        tertiary.copy(alpha = 0.10f * boost)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                topLeft = Offset.Zero,
                size = Size(w, h)
            )
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, secondary.copy(alpha = 0.05f * boost)),
                    start = Offset(w, 0f),
                    end = Offset(0f, h)
                ),
                topLeft = Offset.Zero,
                size = Size(w, h)
            )
        }

        CustomGaugeBackdrop.DIAGONAL_STRIPES -> {
            val step = u * 3.6f
            var x = -h
            while (x < w) {
                drawLine(third, Offset(x, h), Offset(x + h, 0f), strokeWidth = max(1f, u * 0.55f))
                x += step
            }
        }
    }
}

/**
 * Bezel, tüm panelin çevresine çizilir. `PIXEL` ve `TICK_RING` gibi desenler
 * `u` birimine ölçeklendiği için 21:9 tablet kadranında da 16:9 telefonda da aynı
 * görünür.
 */
private fun DrawScope.drawCustomBezel(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accentIn: Color,
    secondary: Color,
    tertiary: Color
) {
    if (cfg.bezel == CustomGaugeBezel.NONE) return
    val detail = cfg.detail
    // Çerçeve mürekkebi aksandan türetilir (null = aksan); çizgi kalınlığı yüzdeyle ölçeklenir.
    val accent = detail.ink(detail.bezelColorHex, accentIn)
    val lineScale = detail.bezelWidthFactor
    val w = ctx.w
    val h = ctx.h
    val u = ctx.u
    val railH = if (ctx.showStatusRail) h * 0.082f else 0f
    val left = w * 0.014f
    val top = h * 0.010f
    val right = w * 0.986f
    val bottom = h - railH - h * 0.010f
    val stroke = max(1.2f, u * 0.22f) * lineScale
    val corner = u * 1.2f

    when (cfg.bezel) {
        CustomGaugeBezel.NONE -> Unit

        CustomGaugeBezel.THIN_LINE -> drawRoundRect(
            color = accent.copy(alpha = 0.52f),
            topLeft = Offset(left, top),
            size = Size(right - left, bottom - top),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(stroke)
        )

        CustomGaugeBezel.DOUBLE_LINE -> {
            drawRoundRect(
                color = accent.copy(alpha = 0.58f),
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(stroke)
            )
            val inset = u * 1.05f
            drawRoundRect(
                color = secondary.copy(alpha = 0.40f),
                topLeft = Offset(left + inset, top + inset),
                size = Size(right - left - inset * 2f, bottom - top - inset * 2f),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(max(1f, stroke * 0.7f))
            )
        }

        CustomGaugeBezel.TICK_RING -> {
            drawRoundRect(
                color = accent.copy(alpha = 0.40f),
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(max(1f, stroke * 0.8f))
            )
            val step = u * 2.6f
            val tick = u * 1.0f
            var x = left + step
            while (x < right - step * 0.5f) {
                drawLine(accent.copy(alpha = 0.45f), Offset(x, top), Offset(x, top + tick), strokeWidth = max(1f, u * 0.14f * lineScale))
                drawLine(accent.copy(alpha = 0.45f), Offset(x, bottom), Offset(x, bottom - tick), strokeWidth = max(1f, u * 0.14f * lineScale))
                x += step
            }
            var y = top + step
            while (y < bottom - step * 0.5f) {
                drawLine(accent.copy(alpha = 0.45f), Offset(left, y), Offset(left + tick, y), strokeWidth = max(1f, u * 0.14f * lineScale))
                drawLine(accent.copy(alpha = 0.45f), Offset(right, y), Offset(right - tick, y), strokeWidth = max(1f, u * 0.14f * lineScale))
                y += step
            }
        }

        CustomGaugeBezel.CORNER_BRACKETS -> {
            val len = min(w, h) * 0.075f
            val st = max(1.6f, u * 0.30f) * lineScale
            fun bracket(x: Float, y: Float, dx: Float, dy: Float) {
                drawLine(accent, Offset(x, y), Offset(x + dx * len, y), strokeWidth = st)
                drawLine(accent, Offset(x, y), Offset(x, y + dy * len), strokeWidth = st)
            }
            bracket(left, top, 1f, 1f)
            bracket(right, top, -1f, 1f)
            bracket(left, bottom, 1f, -1f)
            bracket(right, bottom, -1f, -1f)
            drawCircle(secondary, u * 0.55f, Offset(left + len * 1.25f, top + u * 0.9f))
            drawCircle(tertiary, u * 0.55f, Offset(right - len * 1.25f, bottom - u * 0.9f))
        }

        CustomGaugeBezel.HEX_FRAME -> {
            val cut = min(w, h) * 0.09f
            val path = Path().apply {
                moveTo(left + cut, top)
                lineTo(right - cut, top)
                lineTo(right, top + cut)
                lineTo(right, bottom - cut)
                lineTo(right - cut, bottom)
                lineTo(left + cut, bottom)
                lineTo(left, bottom - cut)
                lineTo(left, top + cut)
                close()
            }
            drawPath(path, accent.copy(alpha = 0.06f))
            drawPath(path, accent.copy(alpha = 0.62f), style = Stroke(stroke))
        }

        CustomGaugeBezel.CHROME -> {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFE9EEF5),
                        Color(0xFF6A7484),
                        Color(0xFFF7FAFF),
                        Color(0xFF3F4753),
                        Color(0xFFDCE2EC)
                    ),
                    start = Offset(left, top),
                    end = Offset(right, bottom)
                ),
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(max(1.6f, u * 0.42f) * lineScale)
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.35f),
                topLeft = Offset(left - u * 0.55f, top - u * 0.55f),
                size = Size(right - left + u * 1.1f, bottom - top + u * 1.1f),
                cornerRadius = CornerRadius(corner * 1.2f, corner * 1.2f),
                style = Stroke(max(1f, u * 0.16f))
            )
        }

        CustomGaugeBezel.PIXEL_BORDER -> {
            val block = u * 1.7f
            val gap = u * 0.7f
            val segW = max(1.2f, u * 0.16f) * lineScale
            var x = left
            var i = 0
            while (x < right) {
                val col = if (i % 2 == 0) accent.copy(alpha = 0.55f) else tertiary.copy(alpha = 0.35f)
                drawRect(col, Offset(x, top), Size(min(block, right - x), segW))
                drawRect(col, Offset(x, bottom - segW), Size(min(block, right - x), segW))
                x += block + gap
                i++
            }
            var y = top
            var j = 0
            while (y < bottom) {
                val col = if (j % 2 == 0) accent.copy(alpha = 0.45f) else secondary.copy(alpha = 0.30f)
                drawRect(col, Offset(left, y), Size(segW, min(block, bottom - y)))
                drawRect(col, Offset(right - segW, y), Size(segW, min(block, bottom - y)))
                y += block + gap
                j++
            }
        }
    }
}

/* =====================================================================================
 *  BAŞLIK, AMBLEM VE SHIFT ŞERİDİ
 * ===================================================================================== */

/**
 * Panel kenarı aksanı. `edgeGlowPercent` içeri doğru yumuşak bir ışık halkası
 * çizer; `panelEdge` seçilen kenarlara aksan çizgisi ekler. İkisi de kapalıyken
 * hiçbir şey çizilmez; eski tasarımlar birebir aynı kalır.
 */
private fun DrawScope.drawCustomEdgeGlow(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color
) {
    val w = ctx.w
    val h = ctx.h
    val u = ctx.u
    val glow = cfg.edgeGlowFraction
    if (glow > 0.01f) {
        for (i in 0 until 4) {
            val inset = u * (0.7f + i * 1.25f)
            val alpha = 0.17f * glow * (1f - i / 4.6f)
            drawRoundRect(
                color = accent.copy(alpha = alpha),
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2f, h - inset * 2f),
                cornerRadius = CornerRadius(u * (5f + i * 1.5f)),
                style = Stroke(width = max(1f, u * (1.7f - i * 0.32f)))
            )
        }
    }

    val edge = cfg.panelEdge
    if (edge == CustomGaugePanelEdge.NONE) return
    val stroke = max(1.4f, u * 0.52f)
    val inset = u * 1.5f
    val col = accent.copy(alpha = 0.85f)
    when (edge) {
        CustomGaugePanelEdge.NONE -> Unit
        CustomGaugePanelEdge.TOP ->
            drawLine(col, Offset(inset, inset), Offset(w - inset, inset), stroke)
        CustomGaugePanelEdge.BOTTOM ->
            drawLine(col, Offset(inset, h - inset), Offset(w - inset, h - inset), stroke)
        CustomGaugePanelEdge.LEFT ->
            drawLine(col, Offset(inset, inset), Offset(inset, h - inset), stroke)
        CustomGaugePanelEdge.RIGHT ->
            drawLine(col, Offset(w - inset, inset), Offset(w - inset, h - inset), stroke)
        CustomGaugePanelEdge.ALL -> drawRoundRect(
            color = col,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            cornerRadius = CornerRadius(u * 4.5f),
            style = Stroke(stroke)
        )
        CustomGaugePanelEdge.CORNERS -> {
            val len = w * 0.085f
            val corners = listOf(
                Offset(inset, inset) to Offset(1f, 1f),
                Offset(w - inset, inset) to Offset(-1f, 1f),
                Offset(inset, h - inset) to Offset(1f, -1f),
                Offset(w - inset, h - inset) to Offset(-1f, -1f)
            )
            corners.forEach { (origin, dir) ->
                drawLine(col, origin, Offset(origin.x + len * dir.x, origin.y), stroke)
                drawLine(col, origin, Offset(origin.x, origin.y + len * dir.y), stroke)
            }
        }
    }
}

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
    val detail = cfg.detail
    // Başlık bloğu ölçeği (70..140): ad, meta, saat ve redline satırı birlikte büyür.
    val hs = detail.headerScaleFactor
    val labels = detail.labelFont.resolve(cfg.typography.labelFamily())
    val digits = detail.valueFont.resolve(cfg.typography.digitFamily())

    if (cfg.showEmblem) {
        drawCustomEmblem(
            cx = w * 0.058f,
            cy = h * 0.058f,
            radius = u * 3.8f * hs,
            accent = detail.ink(detail.emblemColorHex, accent),
            secondary = secondary,
            name = cfg.name,
            // Amblem baş harfleri bugüne dek "sans-serif-condensed" kullanıyordu; AUTO bunu korur.
            family = detail.labelFont.resolve("sans-serif-condensed")
        )
    }

    val nameX = if (cfg.showEmblem) w * 0.108f else w * 0.046f
    gText(
        text = cfg.name.uppercase(Locale.US).take(28),
        x = nameX,
        y = h * 0.052f,
        size = u * 1.90f * hs,
        color = p.fg,
        align = Paint.Align.LEFT,
        family = labels,
        bold = true,
        spacing = 0.10f
    )

    var metaY = h * 0.080f
    if (cfg.showHeaderMeta) {
        gText(
            text = if (cfg.isBuiltIn) "MOTOCROSS  //  HAZIR TASARIM" else "MOTOCROSS  //  KENDI TASARIM",
            x = nameX,
            y = metaY,
            size = u * 1.10f * hs,
            color = accent.copy(alpha = 0.92f),
            align = Paint.Align.LEFT,
            family = labels,
            bold = true,
            spacing = 0.16f
        )
        gText(
            text = "${cfg.typography.shortTag()}  ·  ${cfg.form.shortCode()}  ·  ${cfg.backdrop.shortTag()}",
            x = nameX,
            y = h * 0.100f,
            size = u * 0.95f * hs,
            color = p.muted,
            align = Paint.Align.LEFT,
            family = labels,
            bold = true,
            spacing = 0.16f
        )
        metaY = h * 0.080f
    }

    var rightY = h * 0.052f
    if (cfg.showClock) {
        gText(
            text = clusterClockText(ctx.clock24h),
            x = w * 0.960f,
            y = rightY,
            size = u * 2.05f * hs,
            color = p.fg,
            align = Paint.Align.RIGHT,
            family = digits,
            bold = true
        )
        rightY = h * 0.080f
    }
    gText(
        text = "REDLINE ${ctx.redlineRpm.roundToInt()}  ·  MAX ${ctx.maxRpm.roundToInt()}",
        x = w * 0.960f,
        y = rightY,
        size = u * 1.05f * hs,
        color = p.muted,
        align = Paint.Align.RIGHT,
        family = digits,
        bold = true,
        spacing = 0.08f
    )
    if (!cfg.showHeaderMeta) {
        gText(
            text = "${cfg.typography.shortTag()}  ·  ${cfg.form.shortCode()}",
            x = w * 0.960f,
            y = metaY + h * 0.020f,
            size = u * 0.92f * hs,
            color = p.muted.copy(alpha = 0.8f),
            align = Paint.Align.RIGHT,
            family = labels,
            bold = true,
            spacing = 0.14f
        )
    }

    // Başlık altı aksan çizgisi: `headerGlowPercent` açıksa çizginin arkasına
    // yumuşak bir hale serilir. 0 varsayılanında tek piksel bile eklenmez.
    val headerGlow = cfg.detail.headerGlowPercent / 100f
    if (headerGlow > 0.001f) {
        val glowY = h * 0.112f
        for (i in 1..5) {
            val spread = u * 0.42f * i
            val alpha = 0.14f * headerGlow * (1f - i / 6f)
            drawLine(
                color = accent.copy(alpha = alpha),
                start = Offset(w * 0.045f, glowY - spread),
                end = Offset(w * 0.955f, glowY - spread),
                strokeWidth = u * 0.18f
            )
            drawLine(
                color = accent.copy(alpha = alpha),
                start = Offset(w * 0.045f, glowY + spread),
                end = Offset(w * 0.955f, glowY + spread),
                strokeWidth = u * 0.18f
            )
        }
    }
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
    name: String,
    family: String = "sans-serif-condensed"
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
    gTextCenter(initials, cx, cy, radius * 0.78f, accent, family = family, bold = true)
    drawCircle(secondary, radius * 0.13f, Offset(cx + radius * 0.92f, cy - radius * 0.78f))
}

private fun DrawScope.drawCustomShiftBar(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color,
    centerX: Float = ctx.w * 0.5f,
    centerY: Float = ctx.h * 0.148f,
    span: Float = ctx.w * 0.64f
) {
    if (!cfg.shows(CustomGaugeWidget.SHIFT_LEDS)) return
    val u = ctx.u
    val detail = cfg.detail
    val count = cfg.shiftLedCount.coerceIn(5, 21)
    val start = cfg.shiftLedStartPercent.coerceIn(40, 85) / 100f
    val y = centerY
    val step = span / (count - 1).coerceAtLeast(1)
    val x0 = centerX - span * 0.5f
    val brightness = cfg.ledBrightnessFraction
    val ledW = min(step * 0.62f * cfg.ledSpacingFraction, u * 4.6f * cfg.ledSpacingFraction)
    // LED yüksekliği (50..200) ve sönük opaklık (5..60) kanalları.
    val ledH = u * 1.50f * (0.90f + 0.10f * brightness) * detail.ledHeightFactor
    val unlitAlpha = if (detail.ledUnlitOpacityPercent == 15) {
        // Varsayılan 15: bugüne kadarki parlaklığa bağlı sönük opaklık formülü aynen korunur.
        0.10f + 0.05f * brightness
    } else {
        detail.ledUnlitOpacityPercent.coerceIn(5, 60) / 100f
    }
    val ratio = ctx.rpmRatio
    val flashing = ctx.telemetry.fullColorInversionActive && ctx.telemetry.shiftFlashPhaseOn
    // Kırmızı bölgede tüm şerit yanıp söner: faz açıkken hepsi yanar, kapalıyken hepsi söner.
    val limitBlink = detail.ledBlinkAtLimit && ratio >= ctx.redlineRatio
    val glow = cfg.glowFraction * brightness
    // Fiziksel LED sırası → dolum sırası (LEFT_TO_RIGHT bugünkü sırayı birebir verir).
    val ranks = detail.ledRanks(count)

    for (i in 0 until count) {
        val frac = ranks[i] / (count - 1f)
        val threshold = start + frac * (1f - start)
        val lit = ratio >= threshold
        // Bant rengi dolum sırasına göre seçilir: alt/orta/kırmızı LED kanalları ezilebilir.
        val base = when {
            frac >= 0.82f -> detail.ink(detail.ledHighColorHex, RL_RED)
            frac >= 0.55f -> detail.ink(detail.ledMidColorHex, secondary)
            else -> detail.ink(detail.ledLowColorHex, accent)
        }
        // Sönük LED kendi kanalını kullanır (null = bulunduğu bandın rengi).
        val idleInk = detail.ink(detail.ledIdleColorHex, base)
        val col = when {
            limitBlink && ctx.telemetry.shiftFlashPhaseOn -> Color.White
            limitBlink -> idleInk.copy(alpha = unlitAlpha)
            flashing && lit -> Color.White
            lit -> base.copy(alpha = brightness.coerceIn(0.5f, 1f))
            else -> idleInk.copy(alpha = unlitAlpha)
        }
        val cx = x0 + i * step
        if (lit && glow > 0.01f) {
            // Bloom çarpanı 1.0'da bugünkü ışımayı birebir korur.
            val bloomAlpha = (0.30f * glow * detail.ledBloomFactor).coerceIn(0f, 1f)
            drawShiftLedGlow(cfg.shiftLedShape, cx, y, ledW, ledH, base.copy(alpha = bloomAlpha), u)
        }
        drawShiftLedShape(cfg.shiftLedShape, cx, y, ledW, ledH, col, u)
    }
}

/** LED geometrisi: bar / yuvarlak / kare / şev / elmas. */
private fun DrawScope.drawShiftLedShape(
    shape: CustomGaugeShiftLedShape,
    cx: Float,
    cy: Float,
    width: Float,
    height: Float,
    color: Color,
    u: Float
) {
    when (shape) {
        CustomGaugeShiftLedShape.BAR -> drawRoundRect(
            color = color,
            topLeft = Offset(cx - width * 0.5f, cy - height * 0.5f),
            size = Size(width, height),
            cornerRadius = CornerRadius(height * 0.5f, height * 0.5f)
        )

        CustomGaugeShiftLedShape.ROUND -> drawCircle(color, min(width, height) * 0.5f, Offset(cx, cy))

        CustomGaugeShiftLedShape.SQUARE -> drawRoundRect(
            color = color,
            topLeft = Offset(cx - width * 0.5f, cy - height * 0.5f),
            size = Size(width, height),
            cornerRadius = CornerRadius(u * 0.18f, u * 0.18f)
        )

        CustomGaugeShiftLedShape.CHEVRON -> {
            val halfW = width * 0.5f
            val halfH = height * 0.62f
            val path = Path().apply {
                moveTo(cx, cy - halfH)
                lineTo(cx + halfW, cy + halfH)
                lineTo(cx, cy + halfH * 0.42f)
                lineTo(cx - halfW, cy + halfH)
                close()
            }
            drawPath(path, color)
        }

        CustomGaugeShiftLedShape.DIAMOND -> {
            val halfW = min(width, height) * 0.62f
            val halfH = height * 0.62f
            val path = Path().apply {
                moveTo(cx, cy - halfH)
                lineTo(cx + halfW, cy)
                lineTo(cx, cy + halfH)
                lineTo(cx - halfW, cy)
                close()
            }
            drawPath(path, color)
        }
    }
}

private fun DrawScope.drawShiftLedGlow(
    shape: CustomGaugeShiftLedShape,
    cx: Float,
    cy: Float,
    width: Float,
    height: Float,
    color: Color,
    u: Float
) {
    when (shape) {
        CustomGaugeShiftLedShape.ROUND, CustomGaugeShiftLedShape.DIAMOND ->
            drawCircle(color, min(width, height) * 0.78f + u * 0.6f, Offset(cx, cy))

        else -> drawRoundRect(
            color = color,
            topLeft = Offset(cx - width * 0.62f, cy - height * 0.78f),
            size = Size(width * 1.24f, height * 1.56f),
            cornerRadius = CornerRadius(height, height)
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
    val arcW = w * 0.88f
    val sag = h * 0.135f
    // Yay, hesaplanan kiriş genişliğinden taşmayacak şekilde türetilir: yayın ekran
    // kenarlarından kırpılması bu formda yapısal olarak imkânsızdır.
    val autoRadius = (arcW * arcW / 4f + sag * sag) / (2f * sag)
    val autoSweep = (2f * asin(((arcW / 2f) / autoRadius).coerceIn(0f, 1f)) * 180f / PI.toFloat())
        .coerceIn(18f, 170f)
    // Yay genişliği ve dönüş kullanıcı eksenleridir. Geniş yay seçildiğinde
    // merkez gövdenin ortasına taşınır; aksi hâlde yay veri iskelesine taşardı.
    val customSweep = cfg.dialSweepDeg in 90..330
    val bodyHeight = (mainBottom - mainTop).coerceAtLeast(u * 8f)
    val radius = (if (customSweep) min(arcW * 0.5f, bodyHeight * 0.5f) * 0.86f else autoRadius) *
        (cfg.dialRadiusPercent.coerceIn(50, 150) / 100f)
    val sweep = if (customSweep) cfg.dialSweepDeg.toFloat() else autoSweep
    val cxArc = w * 0.5f
    val cyArc = if (customSweep) mainTop + bodyHeight * 0.52f else mainTop + u * 1.2f + radius
    val rotation = cfg.dialRotationDeg.coerceIn(-60, 60)
    val ccw = cfg.dialDirection == CustomGaugeDialDirection.COUNTER_CLOCKWISE
    val sweepSigned = if (ccw) -sweep else sweep
    // -1 = otomatik; 0..359 arası elle başlangıç açısı. Dönüş trim olarak eklenir.
    val autoStart = if (ccw) 270f + sweep * 0.5f else 270f - sweep * 0.5f
    val startAngle = (if (cfg.dialStartAngleDeg in 0..359) {
        cfg.dialStartAngleDeg.toFloat()
    } else {
        autoStart
    }) + rotation

    drawCustomArcBand(
        ctx, cfg, cxArc, cyArc, radius, startAngle, sweepSigned,
        u * 4.0f * cfg.trackThicknessFraction, accent
    )
    drawCustomArcTicks(ctx, cfg, cxArc, cyArc, radius, startAngle, sweepSigned, u, accent, labels)

    if (cfg.showScaleNumbers) {
        // Ölçek rakamlarının merkezden uzaklığı (70..130) yüzdeyle ölçeklenir.
        val labelRadius = (radius - u * (if (cfg.tickStyle.usesTicks()) 6.6f else 4.8f)) *
            cfg.detail.scaleRadiusFactor
        val labelStep = cfg.scaleLabelStep
        val redInk = cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED)
        var rpm = 0
        while (rpm <= ctx.maxRpm.roundToInt()) {
            val frac = rpm / ctx.maxRpm.toFloat()
            val pt = polar(cxArc, cyArc, labelRadius, startAngle + sweepSigned * frac)
            gTextCenter(
                (rpm / 1000).toString(), pt.x, pt.y, cfg.scaled(u * 1.55f),
                if (frac >= ctx.redlineRatio) redInk else p.muted, labels
            )
            rpm += labelStep
        }
    }

    drawCustomArcPointer(
        ctx, cfg, cxArc, cyArc, radius,
        startAngle + sweepSigned * ctx.rpmRatio.coerceIn(0f, 1f),
        u, accent, secondary
    )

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
    val barBottom = cfg.form == CustomGaugeForm.BAR_BOTTOM
    val left = w * 0.05f
    val right = w * 0.95f
    val barH = u * 4.0f * cfg.trackThicknessFraction
    val barY = if (barBottom) mainBottom - barH - u * 1.2f else mainTop
    // Ölçek rakamlarının banttan uzaklığı (70..130) yüzdeyle ölçeklenir.
    val labelGap = cfg.detail.scaleRadiusFactor
    val labelsY = if (barBottom) barY - u * 2.4f * labelGap else barY + barH + u * 3.2f * labelGap

    drawCustomLinearBand(ctx, cfg, left, barY, right - left, barH, vertical = false, accent = accent)

    val tickY = if (barBottom) barY - u * 1.0f else barY + barH + u * 1.0f
    drawCustomLinearTicks(ctx, cfg, left, right, tickY, u, accent, labels)

    if (cfg.showScaleNumbers) {
        val redInk = cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED)
        var rpm = 0
        while (rpm <= ctx.maxRpm.roundToInt()) {
            val frac = rpm / ctx.maxRpm.toFloat()
            gText(
                (rpm / 1000).toString(),
                left + (right - left) * frac,
                labelsY,
                cfg.scaled(u * 1.60f),
                if (frac >= ctx.redlineRatio) redInk else p.muted,
                Paint.Align.CENTER,
                labels,
                true
            )
            rpm += cfg.scaleLabelStep
        }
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
    val barW = u * 3.2f * cfg.trackThicknessFraction
    val barX = if (rightSide) w * 0.900f else w * 0.062f
    val barTop = mainTop + u * 1.0f
    val barH = mainBottom - barTop - u * 3.0f

    drawCustomLinearBand(ctx, cfg, barX, barTop, barW, barH, vertical = true, accent = accent)

    // Kırmızı çizgi işareti: dolu bölge kırmızıya dönmeden önce eşiği gösterir.
    val redInk = cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED)
    val redY = barTop + barH * (1f - ctx.redlineRatio)
    drawLine(
        redInk.copy(alpha = 0.9f),
        Offset(barX - u * 0.5f, redY),
        Offset(barX + barW + u * 0.5f, redY),
        strokeWidth = u * 0.30f
    )

    // Ölçek çentikleri barın dış kenarında; rakamlar iç kenarda kalır.
    val sideAccentEvery = cfg.accentTickEvery.coerceIn(0, 12)
    // Çentik mürekkebi: `tickColorHex` verilmişse aksan yerine o kullanılır.
    val tickInk = cfg.detail.ink(cfg.detail.tickColorHex, accent)
    val tickScale = cfg.detail.tickScaleFactor
    for (i in 0..10) {
        val frac = i / 10f
        val ty = barTop + barH * (1f - frac)
        val tx = if (rightSide) barX + barW + u * 0.4f else barX - u * 0.4f
        val dir = if (rightSide) 1f else -1f
        val major = i % 2 == 0
        val emphasized = major && sideAccentEvery > 0 && (i / 2) % sideAccentEvery == 0
        drawCustomSideTick(cfg.tickStyle, tx, ty, dir, u, tickInk, major, emphasized, tickScale)
    }

    if (cfg.showScaleNumbers) {
        // Rakamların bardan uzaklığı (70..130) yüzdeyle ölçeklenir.
        val gap = cfg.detail.scaleRadiusFactor
        val labelX = if (rightSide) barX - u * 2.2f * gap else barX + barW + u * 2.2f * gap
        val labelAlign = if (rightSide) Paint.Align.RIGHT else Paint.Align.LEFT
        for (i in 0..4) {
            val frac = i / 4f
            gText(
                ((ctx.maxRpm * (1f - frac)) / 1000.0).roundToInt().toString(),
                labelX,
                barTop + barH * frac + u * 0.6f,
                cfg.scaled(u * 1.40f),
                p.muted,
                labelAlign,
                labels,
                true
            )
        }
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
        gText(value, x, y + u * 6.4f, cfg.scaled(u * 3.60f), tone, align, digits, true)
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
    val barW = u * 3.0f * cfg.trackThicknessFraction

    drawCustomLinearBand(ctx, cfg, w * 0.090f, barTop, barW, barH, vertical = true, accent = accent)
    val dualRedY = barTop + barH * (1f - ctx.redlineRatio)
    drawLine(
        cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED).copy(alpha = 0.9f),
        Offset(w * 0.090f - u * 0.5f, dualRedY),
        Offset(w * 0.090f + barW + u * 0.5f, dualRedY),
        strokeWidth = u * 0.30f
    )

    val fuelColor = if (t.isLowFuelReserve()) RL_AMBER else accent
    drawCustomLinearBand(
        ctx, cfg, w * 0.880f, barTop, barW, barH,
        vertical = true, accent = fuelColor,
        ratioOverride = t.fuelLevelRatio, redlineOverride = 0.90f
    )

    if (cfg.showScaleNumbers) {
        val gap = cfg.detail.scaleRadiusFactor
        for (i in 0..4) {
            val frac = i / 4f
            gText(
                ((ctx.maxRpm * (1f - frac)) / 1000.0).roundToInt().toString(),
                w * 0.090f - u * 1.8f * gap,
                barTop + barH * frac + u * 0.6f,
                cfg.scaled(u * 1.35f),
                p.muted,
                Paint.Align.RIGHT,
                labels,
                true
            )
        }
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
    customGearBelow(ctx, cfg, w * 0.5f, speedY, u * 21.0f, u * 13.0f, accent, digits, mainBottom)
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
    val r = min((mainBottom - mainTop) * 0.46f, w * 0.215f) *
        (cfg.dialRadiusPercent.coerceIn(50, 150) / 100f)
    val sweep = if (cfg.dialSweepDeg in 90..330) cfg.dialSweepDeg.toFloat() else 270f
    val ccw = cfg.dialDirection == CustomGaugeDialDirection.COUNTER_CLOCKWISE
    val sweepSigned = if (ccw) -sweep else sweep
    val autoStart = if (ccw) 270f + sweep * 0.5f else 270f - sweep * 0.5f
    val start = (if (cfg.dialStartAngleDeg in 0..359) {
        cfg.dialStartAngleDeg.toFloat()
    } else {
        autoStart
    }) + cfg.dialRotationDeg.coerceIn(-60, 60)

    drawCustomArcBand(ctx, cfg, cx, cy, r, start, sweepSigned, u * 3.8f * cfg.trackThicknessFraction, accent)
    drawCustomArcTicks(ctx, cfg, cx, cy, r, start, sweepSigned, u, accent, labels)
    drawCircle(p.bg.copy(alpha = 0.84f), r - u * 3.9f, Offset(cx, cy))

    if (cfg.showScaleNumbers) {
        val labelRadius = (r - u * (if (cfg.tickStyle.usesTicks()) 6.4f else 5.6f)) *
            cfg.detail.scaleRadiusFactor
        val redInk = cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED)
        var rpm = 0
        while (rpm <= ctx.maxRpm.roundToInt()) {
            val frac = rpm / ctx.maxRpm.toFloat()
            val pt = polar(cx, cy, labelRadius, start + sweepSigned * frac)
            gTextCenter((rpm / 1000).toString(), pt.x, pt.y, cfg.scaled(u * 1.55f), if (frac >= ctx.redlineRatio) redInk else p.muted, labels)
            rpm += cfg.scaleLabelStep
        }
    }

    drawCustomRingNeedle(
        cfg, cx, cy, r - u * 4.2f,
        start + sweepSigned * ctx.rpmRatio.coerceIn(0f, 1f),
        u, accent, p.bg, digits
    )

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
    val glow = cfg.glowFraction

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
    // Basamak formu da aynı bant kanallarını kullanır: boş iz ve dolan kısım rengi.
    val trackInk = cfg.detail.ink(cfg.detail.trackEmptyColorHex, p.track)
    val fill = cfg.detail.ink(cfg.detail.trackColorHex, accent)
    for (i in 0 until segments) {
        val inRed = i.toFloat() / segments >= ctx.redlineRatio
        val hh = u * 1.4f + maxH * i / (segments - 1f)
        val col = when {
            i < filled && inRed -> cfg.redFillColor(i)
            i < filled -> fill
            inRed -> cfg.redZoneIdleColor(i)
            else -> trackInk
        }
        if (col.alpha <= 0f) continue
        val x = left + i * segW
        if (i < filled && glow > 0.01f) {
            drawRoundRect(
                fill.copy(alpha = 0.16f * glow),
                Offset(x - u * 0.25f, baseline - hh - u * 0.25f),
                Size(segW * 0.68f + u * 0.5f, hh + u * 0.5f),
                CornerRadius(u * 0.3f, u * 0.3f)
            )
        }
        drawRoundRect(
            col,
            Offset(x, baseline - hh),
            Size(segW * 0.68f, hh),
            CornerRadius(u * 0.2f, u * 0.2f)
        )
    }
    if (cfg.showScaleNumbers) {
        gText("0", left, baseline + u * 2.7f, cfg.scaled(u * 1.45f), p.muted, Paint.Align.LEFT, labels, true)
        gText((ctx.maxRpm / 1000).roundToInt().toString(), right, baseline + u * 2.7f, cfg.scaled(u * 1.45f), cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED), Paint.Align.RIGHT, labels, true)
        gText("x1000 r/min", w * 0.5f, baseline + u * 2.7f, u * 1.15f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.07f)
    }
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
    drawCustomLinearBand(ctx, cfg, w * 0.055f, colTop, u * 2.7f * cfg.trackThicknessFraction, colBottom - colTop, vertical = true, accent = accent)
    val splitRedY = colTop + (colBottom - colTop) * (1f - ctx.redlineRatio)
    drawLine(
        cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED).copy(alpha = 0.9f),
        Offset(w * 0.055f - u * 0.5f, splitRedY),
        Offset(w * 0.055f + u * 3.2f, splitRedY),
        strokeWidth = u * 0.30f
    )
    gText("RPM", w * 0.055f + u * 1.35f, colTop - u * 1.6f, u * 1.05f, p.muted, Paint.Align.CENTER, labels, true, spacing = 0.10f)

    customRpmText(ctx, cfg, w * 0.115f, colTop + u * 8.0f, u * 4.4f, accent, digits, Paint.Align.LEFT)

    gText("REDLINE", w * 0.945f, colTop + u * 2.2f, u * 1.10f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.10f)
    gText("${ctx.redlineRpm.roundToInt()}", w * 0.945f, colTop + u * 5.6f, cfg.scaled(u * 2.30f), secondary, Paint.Align.RIGHT, digits, true)
    gText("MAX", w * 0.945f, colTop + u * 9.4f, u * 1.10f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.10f)
    gText("${ctx.maxRpm.roundToInt()}", w * 0.945f, colTop + u * 12.8f, cfg.scaled(u * 2.30f), p.fg, Paint.Align.RIGHT, digits, true)
    gText("PEAK", w * 0.945f, colTop + u * 16.6f, u * 1.10f, p.muted, Paint.Align.RIGHT, labels, true, spacing = 0.10f)
    gText(
        "${(ctx.peakRatio.coerceIn(0f, 1f) * ctx.maxRpm).roundToInt()}",
        w * 0.945f,
        colTop + u * 20.0f,
        cfg.scaled(u * 2.30f),
        accent,
        Paint.Align.RIGHT,
        digits,
        true
    )

    val speedY = h * 0.500f
    customSpeed(ctx, cfg, w * 0.500f, speedY, u * 22.0f, digits, italic)
    customGearBelow(ctx, cfg, w * 0.500f, speedY, u * 22.0f, u * 14.0f, accent, digits, mainBottom)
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
    val glow = cfg.glowFraction
    val blockW = w * 0.56f
    val blockTop = mainTop + u * 2.6f
    val blockH = u * 5.4f
    val left = w * 0.5f - blockW * 0.5f
    val cols = 36
    val rows = 3
    val stepX = blockW / cols
    val stepY = blockH / rows
    val lit = (ctx.rpmRatio * cols).roundToInt()
    // Nokta matrisi de aynı bant kanallarını kullanır: boş iz ve dolan kısım rengi.
    val trackInk = cfg.detail.ink(cfg.detail.trackEmptyColorHex, p.track)
    val fill = cfg.detail.ink(cfg.detail.trackColorHex, accent)

    for (c in 0 until cols) {
        val inRed = c.toFloat() / cols >= ctx.redlineRatio
        for (row in 0 until rows) {
            val on = c < lit
            val col = when {
                on && inRed -> cfg.redFillColor(c)
                on -> fill
                inRed -> cfg.redZoneIdleColor(c)
                else -> trackInk
            }
            if (col.alpha <= 0f) continue
            val cx = left + stepX * (c + 0.5f)
            val cy = blockTop + stepY * (row + 0.5f)
            val dotR = min(stepX, stepY) * 0.38f
            if (on && glow > 0.01f) {
                drawCircle(fill.copy(alpha = 0.22f * glow), dotR * 1.9f, Offset(cx, cy))
            }
            drawCircle(col, dotR, Offset(cx, cy))
        }
    }

    if (cfg.needleStyle != CustomGaugeNeedleStyle.NONE) {
        drawCustomBarPointer(
            cfg,
            left + blockW * ctx.rpmRatio.coerceIn(0f, 1f),
            blockTop - u * 1.2f,
            u,
            accent
        )
    }

    val scaleY = blockTop + blockH + u * 2.9f * cfg.detail.scaleRadiusFactor
    drawCustomLinearTicks(ctx, cfg, left, left + blockW, scaleY - u * 1.0f, u, accent, labels)
    if (cfg.showScaleNumbers) {
        val ticks = 4
        val redInk = cfg.detail.ink(cfg.detail.redlineColorHex, RL_RED)
        for (i in 0..ticks) {
            val frac = i / ticks.toFloat()
            gText(
                ((ctx.maxRpm * frac) / 1000.0).roundToInt().toString(),
                left + blockW * frac,
                scaleY,
                cfg.scaled(u * 1.30f),
                if (frac >= ctx.redlineRatio) redInk else p.muted,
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
    }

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
    if (items.isEmpty() || cfg.freeformLayout) return
    val p = ctx.palette
    val u = ctx.u
    val w = ctx.w
    val height = dockBottom - dockTop
    if (height <= u * 3f) return

    val autoColumns = when {
        items.size <= 3 -> items.size
        items.size == 4 -> 4
        items.size <= 6 -> 3
        items.size <= 8 -> 4
        items.size <= 12 -> 4
        else -> 6
    }
    val requestedColumns = cfg.dockColumns.takeIf { it in 2..6 } ?: autoColumns
    // Kart arası boşluk (0..250%) ölçeklenir; 100% bugünkü 1.1u boşluğu birebir verir.
    val gap = u * 1.1f * cfg.detail.dockGapFactor
    // Kart zemini kendi renk kanalını kullanır (null = paletin panel rengi).
    val panelInk = cfg.detail.ink(cfg.detail.panelColorHex, p.panel)
    // Kart yüksekliği okunabilirliğin altına düşmesin diye kolon sayısı yukarı
    // yuvarlanır: 2 kolon + 13 bileşen gibi seçimlerde satırlar ezilip yazı taşmaz.
    val minTileH = u * 3.4f
    val maxRows = max(1, ((height + gap) / (minTileH + gap)).toInt())
    val columns = max(requestedColumns, (items.size + maxRows - 1) / maxRows)
        .coerceAtMost(items.size)
        .coerceAtLeast(1)
    val rows = (items.size + columns - 1) / columns
    val tileW = (w * 0.90f - gap * (columns - 1)) / columns
    val tileH = min((height - gap * (rows - 1)) / rows, u * 10.0f)

    items.forEachIndexed { index, widget ->
        val row = index / columns
        val col = index % columns
        val x = w * 0.05f + col * (tileW + gap)
        val y = dockTop + row * (tileH + gap)
        val readout = customWidgetReadout(ctx, widget, accent)
        drawCustomTile(x, y, tileW, tileH, readout, cfg, panelInk, p.muted, accent, digits, labels)
    }

    if (cfg.dockDivider != CustomGaugeDockDivider.NONE && columns > 1) {
        for (row in 0 until rows) {
            val top = dockTop + row * (tileH + gap) + tileH * 0.18f
            val bottom = top + tileH * 0.64f
            for (col in 1 until columns) {
                val x = w * 0.05f + col * (tileW + gap) - gap * 0.5f
                when (cfg.dockDivider) {
                    CustomGaugeDockDivider.NONE -> Unit
                    CustomGaugeDockDivider.LINE -> drawLine(
                        accent.copy(alpha = 0.30f), Offset(x, top), Offset(x, bottom),
                        strokeWidth = max(1f, u * 0.16f)
                    )
                    CustomGaugeDockDivider.DOT -> {
                        val dotR = max(0.8f, u * 0.22f)
                        for (i in 0 until 3) {
                            val cy = top + (bottom - top) * (0.2f + i * 0.3f)
                            drawCircle(accent.copy(alpha = 0.45f), dotR, Offset(x, cy))
                        }
                    }
                    CustomGaugeDockDivider.GRADIENT -> {
                        val segments = 6
                        for (i in 0 until segments) {
                            val y0 = top + (bottom - top) * i / segments
                            val y1 = top + (bottom - top) * (i + 1) / segments
                            val a = 0.06f + 0.34f * (1f - abs(i / (segments - 1f) - 0.5f) * 2f)
                            drawLine(
                                accent.copy(alpha = a), Offset(x, y0), Offset(x, y1),
                                strokeWidth = max(1f, u * 0.20f)
                            )
                        }
                    }
                }
            }
        }
    }
}

/* =====================================================================================
 *  ATMOSFER / CAM KATMANI
 * ===================================================================================== */

/**
 * Cam yansıması, vinyet, tarama çizgileri ve film greni.
 *
 * Katman en son çizilir; böylece rakamların, iğnenin ve kartların **üzerinde**
 * durur ve gerçek bir cam panelin altındaymış hissi verir. Her eksen 0
 * varsayılanında hiçbir şey çizmez: [CustomGaugeDetail.atmosphereIdle] true
 * olduğunda fonksiyon tek bir çizim çağrısı bile yapmadan döner. Opaklıklar
 * bilinçli olarak düşüktür; %100'de bile metin okunabilir kalır.
 */
private fun DrawScope.drawCustomAtmosphere(
    ctx: GaugeContext,
    detail: CustomGaugeDetail
) {
    val glass = detail.glassSheenPercent / 100f
    val vignette = detail.vignettePercent / 100f
    val scan = detail.scanlinePercent / 100f
    val grain = detail.grainPercent / 100f
    if (glass <= 0.001f && vignette <= 0.001f && scan <= 0.001f && grain <= 0.001f) return

    val w = ctx.w
    val h = ctx.h
    val bottom = h - if (ctx.showStatusRail) h * 0.082f else 0f
    if (bottom <= 0f) return

    if (glass > 0.001f) {
        // Sol üstten sağ alta inen yansıma şeridi; kenarları saydam gradyanla yumuşar.
        val bandLeft = w * 0.06f
        val bandRight = w * 0.42f
        val sheen = Path().apply {
            moveTo(bandLeft, 0f)
            lineTo(bandRight, 0f)
            lineTo(bandLeft + w * 0.26f, bottom)
            lineTo(bandLeft - w * 0.10f, bottom)
            close()
        }
        drawPath(
            path = sheen,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.10f * glass),
                    Color.White.copy(alpha = 0.04f * glass),
                    Color.Transparent
                ),
                start = Offset(bandLeft, 0f),
                end = Offset(bandRight, bottom)
            )
        )
    }

    if (vignette > 0.001f) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f * vignette)),
                center = Offset(w * 0.5f, bottom * 0.48f),
                radius = max(w, bottom) * 0.62f
            ),
            topLeft = Offset(0f, 0f),
            size = Size(w, bottom)
        )
    }

    if (scan > 0.001f) {
        val step = max(2f, ctx.u * 0.85f)
        val stroke = max(0.6f, ctx.u * 0.05f)
        var y = 0f
        while (y < bottom) {
            drawLine(
                color = Color.Black.copy(alpha = 0.18f * scan),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = stroke
            )
            y += step
        }
    }

    if (grain > 0.001f) {
        // Deterministik sözde-rastgele dağılım: desen her karede aynıdır, titremez.
        var seed = 0x2F6E2B1
        val dots = (90 * grain).roundToInt().coerceIn(0, 90)
        repeat(dots) {
            seed = seed * 1103515245 + 12345
            val gx = ((seed ushr 8) and 0xFFFF) / 65535f * w
            seed = seed * 1103515245 + 12345
            val gy = ((seed ushr 8) and 0xFFFF) / 65535f * bottom
            drawCircle(
                color = Color.White.copy(alpha = 0.05f * grain),
                radius = max(0.4f, ctx.u * 0.045f),
                center = Offset(gx, gy)
            )
        }
    }
}

/* =====================================================================================
 *  SERBEST YERLEŞİM (freeform)
 * ===================================================================================== */

/**
 * Kullanıcı bileşenleri kendi koordinatlarına taşıdığında çizilen katman.
 *
 * Her bileşen kendi merkezine taşınır, döndürülür, yatay eğilir, ölçeklenir ve
 * opaklığı uygulanır; ardından mevcut çizim yardımcıları yerel merkezde çağrılır.
 * Böylece formun hazır iskelesiyle aynı görsel dil korunur, ama konum tamamen
 * kullanıcıya aittir. Eksik yerleşim [CustomGaugeConfig.defaultWidgetLayouts]
 * ızgarasına düşer; eski kayıtlar serbest yerleşimi açtığında boş kalmaz.
 */
private fun DrawScope.drawCustomFreeformWidgets(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color,
    digits: String,
    labels: String,
    italic: Boolean
) {
    val w = ctx.w
    val h = ctx.h
    val defaults = CustomGaugeConfig
        .defaultWidgetLayouts(cfg.form, cfg.widgets)
        .associateBy { it.widget }

    // Katman sırası: LED şeridi en arkada, veri kartları ortada, büyük rakamlar önde.
    val ordered = cfg.widgets.sortedBy { widget ->
        when (widget) {
            CustomGaugeWidget.SHIFT_LEDS -> 0
            in CustomGaugeConfig.DATA_WIDGETS -> 1
            else -> 2
        }
    }

    ordered.forEach { widget ->
        val layout = (cfg.layoutFor(widget) ?: defaults[widget])?.sanitized() ?: return@forEach
        val cx = w * layout.xPercent / 100f
        val cy = h * layout.yPercent / 100f
        val scale = layout.scalePercent / 100f
        val alpha = layout.opacityPercent / 100f
        val native = drawContext.canvas.nativeCanvas

        native.save()
        native.translate(cx, cy)
        native.rotate(layout.rotationDeg.toFloat())
        val skew = tan(layout.skewDeg * PI / 180.0).toFloat()
        if (abs(skew) > 0.001f) native.skew(skew, 0f)
        native.scale(scale, scale)
        native.translate(-cx, -cy)
        if (alpha < 0.999f) native.saveLayerAlpha(null, (alpha * 255f).roundToInt())

        drawCustomWidget(ctx, cfg, widget, cx, cy, accent, secondary, digits, labels, italic)

        if (alpha < 0.999f) native.restore()
        native.restore()
    }
}

/**
 * Tek bir bileşeni verilen merkezde çizer.
 *
 * Serbest yerleşim katmanı, gövde kapalıyken çizilen çekirdek katman ve gelecekteki
 * her yerleşim aynı yardımcıyı kullanır; böylece "hız bileşeni" iki yerde farklı
 * görünemez.
 */
private fun DrawScope.drawCustomWidget(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    widget: CustomGaugeWidget,
    cx: Float,
    cy: Float,
    accent: Color,
    secondary: Color,
    digits: String,
    labels: String,
    italic: Boolean
) {
    val w = ctx.w
    val u = ctx.u
    when (widget) {
        CustomGaugeWidget.SHIFT_LEDS ->
            drawCustomShiftBar(ctx, cfg, accent, secondary, cx, cy, w * 0.64f)

        CustomGaugeWidget.SPEED ->
            customSpeed(ctx, cfg, cx, cy, u * 22.0f, digits, italic, force = true)

        CustomGaugeWidget.GEAR ->
            customGear(ctx, cfg, cx, cy, u * 13.5f, accent, digits, force = true)

        CustomGaugeWidget.RPM_DIGITAL ->
            customRpmText(
                ctx, cfg, cx, cy, u * 2.30f, accent, digits,
                Paint.Align.CENTER, force = true
            )

        else -> {
            val tileW = w * 0.18f
            val tileH = u * 9.0f
            drawCustomTile(
                cx - tileW * 0.5f,
                cy - tileH * 0.5f,
                tileW,
                tileH,
                customWidgetReadout(ctx, widget, accent),
                cfg,
                cfg.detail.ink(cfg.detail.panelColorHex, ctx.palette.panel),
                ctx.palette.muted,
                accent,
                digits,
                labels
            )
        }
    }
}

/**
 * Gövde kapalıyken çekirdek rakamlar (hız, vites, devir, LED şeridi).
 *
 * Dock modunda form gövdesi çizilmediğinde `customSpeed`/`customGear`/`customRpmText`
 * hiç çağrılmıyordu; kullanıcı "gövdeyi çiz" anahtarını kapattığında kadranda hız
 * kalmıyordu. Bu katman çekirdek bileşenleri [CustomGaugeConfig.defaultWidgetLayouts]
 * ızgarasına yerleştirir — kullanıcı bir bileşeni listeden çıkardıysa yine çizilmez.
 */
private fun DrawScope.drawCustomCoreReadouts(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    accent: Color,
    secondary: Color,
    digits: String,
    labels: String,
    italic: Boolean,
    dockTopPercent: Float
) {
    val layouts = CustomGaugeConfig
        .coreReadoutLayouts(cfg.form, cfg.widgets, dockTopPercent)
        .associateBy { it.widget }
    CustomGaugeConfig.CORE_WIDGETS.forEach { widget ->
        if (!cfg.shows(widget)) return@forEach
        val layout = layouts[widget]?.sanitized() ?: return@forEach
        drawCustomWidget(
            ctx,
            cfg,
            widget,
            ctx.w * layout.xPercent / 100f,
            ctx.h * layout.yPercent / 100f,
            accent,
            secondary,
            digits,
            labels,
            italic
        )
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
                abs(t.leanAngleDeg) >= 42.0 -> RL_RED
                abs(t.leanAngleDeg) >= 26.0 -> RL_AMBER
                else -> accent
            }
        }
        CustomGaugeWidget.VOLTAGE -> {
            value = ctx.formatBattery()
            tone = when {
                t.isLowBatteryVoltage() -> RL_RED
                t.actualEngineRpm > 600.0 && !t.chargingSystemActive -> RL_AMBER
                else -> p.fg
            }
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
        CustomGaugeWidget.INSTANT_FUEL -> {
            value = ctx.formatInstantFuel()
            tone = p.fg
        }
        CustomGaugeWidget.AVG_FUEL -> {
            value = ctx.formatAvgFuel()
            tone = p.fg
        }
        CustomGaugeWidget.TRIP_B -> {
            value = ctx.formatTripB()
            tone = p.fg
        }
        CustomGaugeWidget.SESSION -> {
            value = ctx.formatSession()
            tone = p.fg
        }
        CustomGaugeWidget.PEAK_SPEED -> {
            value = ctx.formatPeakSpeed()
            tone = accent
        }
        CustomGaugeWidget.PEAK_LEAN -> {
            val peak = max(abs(ctx.peakLeanLeftDeg), abs(ctx.peakLeanRightDeg))
            value = String.format(Locale.US, "%.0f°", peak)
            tone = when {
                peak >= 42.0 -> RL_RED
                peak >= 26.0 -> RL_AMBER
                else -> accent
            }
        }
        CustomGaugeWidget.POWER_HP -> {
            value = "${t.estimatedWheelHorsepower.roundToInt()} HP"
            tone = accent
        }
        CustomGaugeWidget.TORQUE_NM -> {
            value = String.format(Locale.US, "%.0f Nm", t.estimatedWheelTorqueNm)
            tone = accent
        }
        CustomGaugeWidget.ACCEL_G -> {
            value = String.format(Locale.US, "%+.2f G", t.longitudinalG)
            tone = when {
                abs(t.longitudinalG) >= 0.7 -> RL_RED
                abs(t.longitudinalG) >= 0.4 -> RL_AMBER
                else -> p.fg
            }
        }
        CustomGaugeWidget.SHIFT_HINT -> {
            val rpm = t.actualEngineRpm
            val stage2 = t.stage2ShiftRpm.coerceAtLeast(1.0)
            val stage1 = t.stage1ShiftRpm.coerceAtLeast(1.0)
            when {
                rpm >= stage2 -> {
                    value = "ŞİMDİ"
                    tone = RL_RED
                }
                rpm >= stage1 -> {
                    value = "HAZIR"
                    tone = RL_AMBER
                }
                else -> {
                    value = "${(stage1 - rpm).roundToInt()}"
                    tone = p.fg
                }
            }
        }
        CustomGaugeWidget.WHEELIE_TIME -> {
            value = String.format(Locale.US, "%.1fs", t.currentWheelieDurationSec)
            tone = if (t.isWheelieActive) RL_AMBER else p.fg
        }
        CustomGaugeWidget.WHEELIE_MAX -> {
            val peak = max(t.maxWheelieAngleDeg, t.wheelieAngleDeg)
            value = String.format(Locale.US, "%.0f°", peak)
            tone = if (peak >= 30.0) RL_AMBER else accent
        }
        CustomGaugeWidget.FUEL_BAR -> {
            val filled = (t.fuelLevelRatio.coerceIn(0f, 1f) * 5f).roundToInt()
            value = "#".repeat(filled) + "-".repeat(5 - filled)
            tone = when {
                filled <= 1 -> RL_RED
                filled <= 2 -> RL_AMBER
                else -> p.fg
            }
        }
        CustomGaugeWidget.GPS_ACCURACY -> {
            if (!ctx.gpsState.hasFix) {
                value = "--"
                tone = p.muted
            } else {
                value = "${t.gpsHorizontalAccuracyM.roundToInt()}m"
                tone = when {
                    t.gpsHorizontalAccuracyM <= 6.0 -> p.fg
                    t.gpsHorizontalAccuracyM <= 20.0 -> RL_AMBER
                    else -> RL_RED
                }
            }
        }
        CustomGaugeWidget.SATELLITES -> {
            value = "${t.gpsSatelliteCount}"
            tone = when {
                t.gpsSatelliteCount >= 8 -> p.fg
                t.gpsSatelliteCount >= 4 -> RL_AMBER
                else -> RL_RED
            }
        }
        CustomGaugeWidget.HEADING -> {
            if (!ctx.gpsState.hasFix) {
                value = "--"
                tone = p.muted
            } else {
                val heading = ((ctx.gpsState.bearingDeg % 360.0) + 360.0) % 360.0
                val cardinal = when (heading.toInt()) {
                    in 23..67 -> "KD"
                    in 68..112 -> "D"
                    in 113..157 -> "GD"
                    in 158..202 -> "G"
                    in 203..247 -> "GB"
                    in 248..292 -> "B"
                    in 293..337 -> "KB"
                    else -> "K"
                }
                value = "$cardinal ${heading.roundToInt()}°"
                tone = p.fg
            }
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
    cfg: CustomGaugeConfig,
    panelColor: Color,
    mutedColor: Color,
    accent: Color,
    digits: String,
    labels: String
) {
    val u = ctxUnit(tileH)
    val border = max(0.9f, tileH * 0.018f)
    // `dockCornerPercent` köşe yarıçapını 0..2× arasında ölçekler; PILL daima tam yuvarlaktır.
    // `panelCornerPercent` bunun üzerine bağımsız bir yuvarlaklık ekler (0 = eski köşe).
    val baseCorner = u * 1.4f * cfg.dockCornerFraction
    val detailCorner = tileH * 0.5f * cfg.detail.panelCornerFraction
    val corner = if (cfg.dockStyle == CustomGaugeDockStyle.PILL) {
        tileH * 0.5f
    } else {
        max(baseCorner, detailCorner).coerceIn(0f, tileH * 0.5f)
    }
    val shadow = cfg.detail.panelShadowFraction
    if (shadow > 0.001f) {
        // Kartın altına düşen yumuşak gölge: iki katman, dıştaki daha geniş.
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.20f * shadow),
            topLeft = Offset(x, y + u * 1.1f * shadow),
            size = Size(tileW, tileH),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.18f * shadow),
            topLeft = Offset(x, y + u * 0.45f * shadow),
            size = Size(tileW, tileH),
            cornerRadius = CornerRadius(corner, corner)
        )
    }

    when (cfg.dockStyle) {
        CustomGaugeDockStyle.CHAMFER -> {
            val cut = min(tileH * 0.34f, tileW * 0.16f)
            val path = Path().apply {
                moveTo(x + cut, y)
                lineTo(x + tileW, y)
                lineTo(x + tileW, y + tileH - cut)
                lineTo(x + tileW - cut, y + tileH)
                lineTo(x, y + tileH)
                lineTo(x, y + cut)
                close()
            }
            drawPath(path, panelColor)
            drawPath(path, accent.copy(alpha = 0.35f), style = Stroke(border))
        }

        CustomGaugeDockStyle.UNDERLINE -> {
            drawRoundRect(panelColor, Offset(x, y), Size(tileW, tileH), CornerRadius(corner, corner))
            drawLine(
                accent.copy(alpha = 0.80f),
                Offset(x + tileW * 0.06f, y + border * 0.6f),
                Offset(x + tileW * 0.94f, y + border * 0.6f),
                strokeWidth = max(1.2f, tileH * 0.030f)
            )
        }

        CustomGaugeDockStyle.GHOST -> {
            drawRoundRect(
                accent.copy(alpha = 0.05f),
                Offset(x, y),
                Size(tileW, tileH),
                CornerRadius(corner, corner)
            )
            drawDashedRect(x, y, tileW, tileH, accent.copy(alpha = 0.35f), u * 1.3f, u * 0.9f, border)
        }

        CustomGaugeDockStyle.PILL, CustomGaugeDockStyle.FLAT -> {
            drawRoundRect(panelColor, Offset(x, y), Size(tileW, tileH), CornerRadius(corner, corner))
            drawRoundRect(
                accent.copy(alpha = 0.22f),
                Offset(x, y),
                Size(tileW, tileH),
                CornerRadius(corner, corner),
                style = Stroke(border)
            )
        }
    }

    if (cfg.dockStyle != CustomGaugeDockStyle.GHOST &&
        cfg.dockStyle != CustomGaugeDockStyle.UNDERLINE
    ) {
        drawRoundRect(
            accent.copy(alpha = 0.85f),
            Offset(x, y + tileH * 0.12f),
            Size(max(1f, tileW * 0.012f), tileH * 0.76f),
            CornerRadius(u * 0.4f, u * 0.4f)
        )
    }

    val labelSize = min(max(5.5f, tileH * 0.16f), tileH * 0.30f)
    val valueSize = min(max(7f, tileH * 0.30f) * cfg.fontFactor, tileH * 0.42f)
    // Metin aksan çubuğunun sağından başlar: dar kartlarda rakam çubuğa değmez.
    val textX = x + when (cfg.dockStyle) {
        CustomGaugeDockStyle.GHOST, CustomGaugeDockStyle.UNDERLINE -> tileH * 0.16f
        else -> max(1f, tileW * 0.012f) + tileH * 0.14f
    }
    gText(
        readout.label,
        textX,
        y + tileH * 0.33f,
        labelSize,
        mutedColor,
        Paint.Align.LEFT,
        labels,
        true,
        spacing = 0.10f
    )
    gText(
        readout.value,
        textX,
        y + tileH * 0.78f,
        valueSize,
        readout.tone,
        Paint.Align.LEFT,
        digits,
        true
    )
}

/** Kart yüksekliğinden bağımsız iç boşluk birimi. */
private fun ctxUnit(tileH: Float): Float = tileH * 0.13f

/** Kesikli çerçeve: GHOST kart stilinde dolgu yerine yalnızca çizgi bırakır. */
private fun DrawScope.drawDashedRect(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    color: Color,
    dash: Float,
    gap: Float,
    stroke: Float
) {
    var dx = x
    while (dx < x + w) {
        val end = min(dx + dash, x + w)
        drawLine(color, Offset(dx, y), Offset(end, y), strokeWidth = stroke)
        drawLine(color, Offset(dx, y + h), Offset(end, y + h), strokeWidth = stroke)
        dx += dash + gap
    }
    var dy = y
    while (dy < y + h) {
        val end = min(dy + dash, y + h)
        drawLine(color, Offset(x, dy), Offset(x, end), strokeWidth = stroke)
        drawLine(color, Offset(x + w, dy), Offset(x + w, end), strokeWidth = stroke)
        dy += dash + gap
    }
}

/* =====================================================================================
 *  DEVİR BANDI, ÇENTİK, İBRE VE RAKAM STİLİ ÇEKİRDEĞİ
 * ===================================================================================== */

/**
 * Yay biçimli devir bandı. `trackStyle` dolgu geometrisini, `redlineStyle` kırmızı
 * bölgenin dokusunu, `showPeakMarker` ise tepe devir işaretini denetler. Formlar
 * (ARC / RING) bu tek çekirdeği paylaşır.
 */
private fun DrawScope.drawCustomArcBand(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    width: Float,
    accent: Color
) {
    val detail = cfg.detail
    // Bant kanalları: boş iz, dolan kısım, kırmızı bölge ve tepe işareti ayrı ayrı ezilebilir.
    val track = detail.ink(detail.trackEmptyColorHex, ctx.palette.track)
    val fill = detail.ink(detail.trackColorHex, accent)
    val redInk = detail.ink(detail.redlineColorHex, RL_RED)
    val peakInk = detail.ink(detail.peakMarkerColorHex, accent)
    val u = ctx.u
    val ratio = ctx.rpmRatio.coerceIn(0f, 1f)
    val red = ctx.redlineRatio.coerceIn(0f, 1f)
    val glow = cfg.glowFraction
    val topLeft = Offset(cx - radius, cy - radius)
    val arcSize = Size(radius * 2f, radius * 2f)

    fun band(color: Color, start: Float, sweep: Float, strokeWidth: Float, cap: StrokeCap = StrokeCap.Butt) {
        if (sweep <= 0.05f || color.alpha <= 0.001f) return
        drawArc(
            color = color,
            startAngle = start,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = cap)
        )
    }

    fun redZone(start: Float, sweep: Float) {
        if (sweep <= 0.05f) return
        when (cfg.redlineStyle) {
            CustomGaugeRedlineStyle.DASHED -> {
                var a = start
                while (a < start + sweep) {
                    band(redInk.copy(alpha = 0.26f), a, min(2.0f, start + sweep - a), width)
                    a += 3.6f
                }
            }
            CustomGaugeRedlineStyle.ZEBRA -> {
                val chunks = 16
                val chunk = sweep / chunks
                for (i in 0 until chunks) {
                    val alpha = if (i % 2 == 0) 0.34f else 0.10f
                    band(redInk.copy(alpha = alpha), start + i * chunk, chunk * 0.94f, width)
                }
            }
            CustomGaugeRedlineStyle.GLOW -> {
                band(redInk.copy(alpha = 0.10f * (0.4f + glow)), start, sweep, width * 2.1f)
                band(redInk.copy(alpha = 0.30f), start, sweep, width)
            }
            CustomGaugeRedlineStyle.SOLID -> band(redInk.copy(alpha = 0.22f), start, sweep, width)
        }
    }

    when (cfg.trackStyle) {
        CustomGaugeTrackStyle.SOLID, CustomGaugeTrackStyle.HATCHED -> {
            band(track, startAngle, sweepAngle, width)
            if (red < 1f) redZone(startAngle + sweepAngle * red, sweepAngle * (1f - red))

            val accentSweep = sweepAngle * min(ratio, red)
            if (accentSweep > 0f) {
                if (glow > 0.01f) band(fill.copy(alpha = 0.10f * glow), startAngle, accentSweep, width * 1.8f)
                band(fill, startAngle, accentSweep, width, StrokeCap.Round)
            }
            if (ratio > red) {
                band(redInk, startAngle + sweepAngle * red, sweepAngle * (ratio - red), width, StrokeCap.Round)
            }
            if (cfg.trackStyle == CustomGaugeTrackStyle.HATCHED && ratio > 0f) {
                var a = startAngle
                val end = startAngle + sweepAngle * ratio
                while (a < end) {
                    val inner = polar(cx, cy, radius - width * 0.42f, a)
                    val outer = polar(cx, cy, radius + width * 0.42f, a)
                    drawLine(
                        ctx.palette.bg.copy(alpha = 0.45f),
                        inner,
                        outer,
                        strokeWidth = max(1f, u * 0.28f),
                        cap = StrokeCap.Round
                    )
                    a += 1.6f
                }
            }
        }

        CustomGaugeTrackStyle.DOTTED -> {
            band(track, startAngle, sweepAngle, width * 0.45f)
            val dots = 72
            for (i in 0 until dots) {
                val frac = i / (dots - 1f)
                val inRed = frac >= red
                val lit = frac <= ratio
                val col = when {
                    lit && inRed -> cfg.redFillColor(i)
                    lit -> fill
                    inRed -> cfg.redZoneIdleColor(i)
                    else -> track
                }
                if (col.alpha <= 0f) continue
                val pt = polar(cx, cy, radius, startAngle + sweepAngle * frac)
                if (lit && glow > 0.01f) drawCircle(fill.copy(alpha = 0.18f * glow), width * 0.48f, pt)
                drawCircle(col, width * 0.26f, pt)
            }
        }

        CustomGaugeTrackStyle.SEGMENTED, CustomGaugeTrackStyle.BLOCK -> {
            val segmented = cfg.trackStyle == CustomGaugeTrackStyle.SEGMENTED
            val segments = if (segmented) 36 else 13
            val gap = if (segmented) 1.3f else 2.2f
            val step = sweepAngle / segments
            val segSweep = (step - gap).coerceAtLeast(0.4f)
            val filledCount = (ratio * segments).roundToInt()

            for (i in 0 until segments) {
                val frac = (i + 0.5f) / segments
                val inRed = frac >= red
                val filled = i < filledCount
                val col = when {
                    filled && inRed -> cfg.redFillColor(i)
                    filled -> fill
                    inRed -> cfg.redZoneIdleColor(i)
                    else -> track
                }
                if (col.alpha <= 0.001f) continue
                val a0 = startAngle + i * step
                if (filled && glow > 0.01f) {
                    band(fill.copy(alpha = 0.13f * glow), a0, segSweep, width * 1.9f)
                }
                band(col, a0, segSweep, width)
            }
        }
    }

    if (cfg.showPeakMarker && ctx.peakRatio > ratio + 0.004f && ctx.peakRatio <= 1f) {
        val pt = polar(cx, cy, radius, startAngle + sweepAngle * ctx.peakRatio)
        drawCircle(peakInk.copy(alpha = 0.35f), width * 0.62f, pt)
        drawCircle(Color.White.copy(alpha = 0.90f), width * 0.26f, pt)
    }
}

/**
 * Düz (yatay/dikey) devir bandı. `ratioOverride` yakıt gibi ikinci bir ölçümün
 * aynı çekirdekle çizilmesini sağlar.
 */
private fun DrawScope.drawCustomLinearBand(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    vertical: Boolean,
    accent: Color,
    ratioOverride: Float? = null,
    redlineOverride: Float? = null
) {
    val p = ctx.palette
    val detail = cfg.detail
    // Düz bantta da aynı kanallar: boş iz, dolan kısım, kırmızı bölge.
    val track = detail.ink(detail.trackEmptyColorHex, p.track)
    val fill = detail.ink(detail.trackColorHex, accent)
    val redInk = detail.ink(detail.redlineColorHex, RL_RED)
    val u = ctx.u
    val ratio = (ratioOverride ?: ctx.rpmRatio).coerceIn(0f, 1f)
    val red = (redlineOverride ?: ctx.redlineRatio).coerceIn(0f, 1f)
    val glow = cfg.glowFraction
    val corner = (if (vertical) w else h) * 0.5f

    fun cellColor(frac: Float, filled: Boolean, index: Int): Color = when {
        filled && frac >= red -> cfg.redFillColor(index)
        filled -> fill
        frac >= red -> cfg.redZoneIdleColor(index)
        else -> track
    }

    when (cfg.trackStyle) {
        CustomGaugeTrackStyle.SOLID, CustomGaugeTrackStyle.HATCHED -> {
            drawRoundRect(track, Offset(x, y), Size(w, h), CornerRadius(corner, corner))
            if (red < 1f) {
                if (vertical) {
                    drawRoundRect(
                        redInk.copy(alpha = 0.22f),
                        Offset(x, y),
                        Size(w, h * (1f - red)),
                        CornerRadius(corner, corner)
                    )
                } else {
                    drawRoundRect(
                        redInk.copy(alpha = 0.22f),
                        Offset(x + w * red, y),
                        Size(w * (1f - red), h),
                        CornerRadius(corner, corner)
                    )
                }
            }

            val accentPart = min(ratio, red)
            if (vertical) {
                if (accentPart > 0f) {
                    val fh = h * accentPart
                    if (glow > 0.01f) {
                        drawRoundRect(
                            fill.copy(alpha = 0.14f * glow),
                            Offset(x - u * 0.4f, y + h - fh - u * 0.4f),
                            Size(w + u * 0.8f, fh + u * 0.8f),
                            CornerRadius(corner + u * 0.4f, corner + u * 0.4f)
                        )
                    }
                    drawRoundRect(fill, Offset(x, y + h - fh), Size(w, fh), CornerRadius(corner, corner))
                }
                if (ratio > red) {
                    drawRoundRect(
                        redInk,
                        Offset(x, y + h - h * ratio),
                        Size(w, h * (ratio - red)),
                        CornerRadius(corner, corner)
                    )
                }
            } else {
                if (accentPart > 0f) {
                    val fw = w * accentPart
                    if (glow > 0.01f) {
                        drawRoundRect(
                            fill.copy(alpha = 0.14f * glow),
                            Offset(x - u * 0.4f, y - u * 0.4f),
                            Size(fw + u * 0.8f, h + u * 0.8f),
                            CornerRadius(corner + u * 0.4f, corner + u * 0.4f)
                        )
                    }
                    drawRoundRect(fill, Offset(x, y), Size(fw, h), CornerRadius(corner, corner))
                }
                if (ratio > red) {
                    drawRoundRect(
                        redInk,
                        Offset(x + w * red, y),
                        Size(w * (ratio - red), h),
                        CornerRadius(corner, corner)
                    )
                }
            }

            if (cfg.trackStyle == CustomGaugeTrackStyle.HATCHED && ratio > 0f) {
                val hatchColor = p.bg.copy(alpha = 0.45f)
                val stroke = max(1f, u * 0.26f)
                if (vertical) {
                    clipRect(x, y + h - h * ratio, x + w, y + h) {
                        var xx = x - h
                        while (xx < x + w) {
                            drawLine(hatchColor, Offset(xx, y + h), Offset(xx + h, y + h - h), strokeWidth = stroke)
                            xx += u * 1.2f
                        }
                    }
                } else {
                    clipRect(x, y, x + w * ratio, y + h) {
                        var xx = x - h
                        while (xx < x + w * ratio) {
                            drawLine(hatchColor, Offset(xx, y + h), Offset(xx + h, y), strokeWidth = stroke)
                            xx += u * 1.2f
                        }
                    }
                }
            }
        }

        CustomGaugeTrackStyle.SEGMENTED, CustomGaugeTrackStyle.BLOCK -> {
            val segmented = cfg.trackStyle == CustomGaugeTrackStyle.SEGMENTED
            val segments = if (segmented) (if (vertical) 28 else 40) else 14
            val step = (if (vertical) h else w) / segments
            val filledCount = (ratio * segments).roundToInt()
            for (i in 0 until segments) {
                val frac = (i + 0.5f) / segments
                val filled = i < filledCount
                val col = cellColor(frac, filled, i)
                if (col.alpha <= 0.001f) continue
                if (vertical) {
                    val top = y + h - (i + 1) * step
                    if (filled && glow > 0.01f) {
                        drawRoundRect(
                            fill.copy(alpha = 0.13f * glow),
                            Offset(x - u * 0.3f, top + step * 0.05f - u * 0.3f),
                            Size(w + u * 0.6f, step * 0.80f + u * 0.6f),
                            CornerRadius(u * 0.3f, u * 0.3f)
                        )
                    }
                    drawRoundRect(
                        col,
                        Offset(x + w * 0.13f, top + step * 0.10f),
                        Size(w * 0.74f, step * 0.80f),
                        CornerRadius(u * 0.2f, u * 0.2f)
                    )
                } else {
                    val left = x + i * step
                    drawRoundRect(
                        col,
                        Offset(left + step * 0.13f, y),
                        Size(step * 0.74f, h),
                        CornerRadius(u * 0.2f, u * 0.2f)
                    )
                }
            }
        }

        CustomGaugeTrackStyle.DOTTED -> {
            drawRoundRect(track, Offset(x, y), Size(w, h), CornerRadius(corner, corner))
            val dots = if (vertical) 32 else 52
            for (i in 0..dots) {
                val frac = i / dots.toFloat()
                val inRed = frac >= red
                val lit = frac <= ratio
                val col = when {
                    lit && inRed -> cfg.redFillColor(i)
                    lit -> fill
                    inRed -> cfg.redZoneIdleColor(i)
                    else -> track
                }
                if (col.alpha <= 0.001f) continue
                val pt = if (vertical) {
                    Offset(x + w * 0.5f, y + h * (1f - frac))
                } else {
                    Offset(x + w * frac, y + h * 0.5f)
                }
                drawCircle(col, min(w, h) * 0.34f, pt)
            }
        }
    }

    if (ratioOverride == null &&
        cfg.showPeakMarker &&
        ctx.peakRatio > ratio + 0.004f &&
        ctx.peakRatio <= 1f
    ) {
        // Tepe işareti: kanal verilmişse o renk, yoksa bugünkü beyaz çizgi.
        val col = cfg.detail.ink(cfg.detail.peakMarkerColorHex, Color.White).copy(alpha = 0.85f)
        val stroke = max(1f, u * 0.20f)
        if (vertical) {
            val py = y + h * (1f - ctx.peakRatio)
            drawLine(col, Offset(x - u * 0.3f, py), Offset(x + w + u * 0.3f, py), strokeWidth = stroke)
        } else {
            val px = x + w * ctx.peakRatio
            drawLine(col, Offset(px, y - u * 0.2f), Offset(px, y + h + u * 0.2f), strokeWidth = stroke)
        }
    }
}

private fun DrawScope.drawCustomArcTicks(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    u: Float,
    accent: Color,
    labels: String
) {
    val style = cfg.tickStyle
    if (!style.usesTicks()) return
    val detail = cfg.detail
    // Çentik mürekkebi (null = aksan), büyük çentik aralığı ve uzunluk/kalınlık ölçeği.
    val tickInk = detail.ink(detail.tickColorHex, accent)
    val redInk = detail.ink(detail.redlineColorHex, RL_RED)
    val majorStep = detail.majorTickStep
    val tickScale = detail.tickScaleFactor
    val tickRadius = radius - u * 2.2f
    val stepRpm = when (style) {
        CustomGaugeTickStyle.DOTTED, CustomGaugeTickStyle.PIXEL -> 500
        CustomGaugeTickStyle.CHEVRON -> 1000
        else -> 1000
    }
    val accentEvery = cfg.accentTickEvery.coerceIn(0, 12)
    val accentStep = cfg.tickLabelStep
    var rpm = 0
    val maxRpmInt = ctx.maxRpm.roundToInt()
    while (rpm <= maxRpmInt) {
        val frac = rpm / ctx.maxRpm.toFloat()
        val major = rpm % majorStep == 0
        // Vurgulu çentik: her N. rakam etiketinin altı çizilir (0 = kapalı).
        val emphasized = accentEvery > 0 && rpm % accentStep == 0 &&
            (rpm / accentStep) % accentEvery == 0
        val boost = if (emphasized) 1.85f else 1f
        val angle = startAngle + sweepAngle * frac
        val col = if (frac >= ctx.redlineRatio) redInk else tickInk
        when (style) {
            CustomGaugeTickStyle.MAJOR_MINOR -> {
                val len = (if (major) u * 1.7f else u * 0.9f) * boost * tickScale
                val outer = polar(cx, cy, tickRadius, angle)
                val inner = polar(cx, cy, tickRadius - len, angle)
                drawLine(
                    col.copy(alpha = if (emphasized) 1f else if (major) 0.75f else 0.38f),
                    outer,
                    inner,
                    strokeWidth = max(1f, u * (if (major) 0.22f else 0.14f) * (if (emphasized) 1.6f else 1f) * tickScale),
                    cap = StrokeCap.Round
                )
            }
            CustomGaugeTickStyle.DOTTED -> if (major) {
                drawCircle(
                    col.copy(alpha = if (emphasized) 0.95f else 0.60f),
                    u * 0.34f * boost * tickScale,
                    polar(cx, cy, tickRadius, angle)
                )
            }
            CustomGaugeTickStyle.CHEVRON -> if (major) {
                val tip = polar(cx, cy, tickRadius - u * 0.3f * tickScale, angle)
                val left = polar(cx, cy, tickRadius - u * 1.8f * boost * tickScale, angle - 1.5f)
                val right = polar(cx, cy, tickRadius - u * 1.8f * boost * tickScale, angle + 1.5f)
                val chevCol = col.copy(alpha = if (emphasized) 0.95f else 0.70f)
                val chevW = max(1f, u * 0.22f * (if (emphasized) 1.5f else 1f) * tickScale)
                drawLine(chevCol, tip, left, strokeWidth = chevW, cap = StrokeCap.Round)
                drawLine(chevCol, tip, right, strokeWidth = chevW, cap = StrokeCap.Round)
            }
            CustomGaugeTickStyle.PIXEL -> {
                val pt = polar(cx, cy, tickRadius, angle)
                val side = u * 0.64f * boost * tickScale
                drawRect(
                    col.copy(alpha = if (emphasized) 1f else if (major) 0.75f else 0.40f),
                    Offset(pt.x - side * 0.5f, pt.y - side * 0.5f),
                    Size(side, side)
                )
            }
            CustomGaugeTickStyle.NONE, CustomGaugeTickStyle.MINIMAL -> Unit
        }
        rpm += stepRpm
    }
}

private fun DrawScope.drawCustomLinearTicks(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    left: Float,
    right: Float,
    y: Float,
    u: Float,
    accent: Color,
    labels: String
) {
    val style = cfg.tickStyle
    if (!style.usesTicks()) return
    val detail = cfg.detail
    // Yatay çentiklerde de aynı üç kanal: mürekkep, büyük aralık, uzunluk/kalınlık ölçeği.
    val tickInk = detail.ink(detail.tickColorHex, accent)
    val redInk = detail.ink(detail.redlineColorHex, RL_RED)
    val majorStep = detail.majorTickStep
    val tickScale = detail.tickScaleFactor
    val stepRpm = when (style) {
        CustomGaugeTickStyle.DOTTED, CustomGaugeTickStyle.PIXEL -> 500
        CustomGaugeTickStyle.CHEVRON -> 1000
        else -> 1000
    }
    val accentEvery = cfg.accentTickEvery.coerceIn(0, 12)
    val accentStep = cfg.tickLabelStep
    var rpm = 0
    val maxRpmInt = ctx.maxRpm.roundToInt()
    while (rpm <= maxRpmInt) {
        val frac = rpm / ctx.maxRpm.toFloat()
        val major = rpm % majorStep == 0
        val emphasized = accentEvery > 0 && rpm % accentStep == 0 &&
            (rpm / accentStep) % accentEvery == 0
        val boost = if (emphasized) 1.8f else 1f
        val x = left + (right - left) * frac
        val col = if (frac >= ctx.redlineRatio) redInk else tickInk
        when (style) {
            CustomGaugeTickStyle.MAJOR_MINOR -> drawLine(
                col.copy(alpha = if (emphasized) 1f else if (major) 0.70f else 0.35f),
                Offset(x, y),
                Offset(x, y - u * (if (major) 1.6f else 0.9f) * boost * tickScale),
                strokeWidth = max(1f, u * (if (major) 0.22f else 0.14f) * (if (emphasized) 1.6f else 1f) * tickScale)
            )
            CustomGaugeTickStyle.DOTTED -> if (major) {
                drawCircle(
                    col.copy(alpha = if (emphasized) 0.95f else 0.60f),
                    u * 0.32f * boost * tickScale,
                    Offset(x, y)
                )
            }
            CustomGaugeTickStyle.CHEVRON -> if (major) {
                val chevCol = col.copy(alpha = if (emphasized) 0.95f else 0.70f)
                val chevW = max(1f, u * 0.22f * (if (emphasized) 1.5f else 1f) * tickScale)
                drawLine(chevCol, Offset(x, y), Offset(x - u * 0.7f * boost * tickScale, y - u * 1.2f * boost * tickScale), strokeWidth = chevW)
                drawLine(chevCol, Offset(x, y), Offset(x + u * 0.7f * boost * tickScale, y - u * 1.2f * boost * tickScale), strokeWidth = chevW)
            }
            CustomGaugeTickStyle.PIXEL -> {
                drawRect(
                    col.copy(alpha = if (emphasized) 1f else if (major) 0.75f else 0.40f),
                    Offset(x - u * 0.30f * boost * tickScale, y - (if (major) u * 1.4f else u * 0.8f) * boost * tickScale),
                    Size(u * 0.60f * boost * tickScale, (if (major) u * 1.4f else u * 0.8f) * boost * tickScale)
                )
            }
            CustomGaugeTickStyle.NONE, CustomGaugeTickStyle.MINIMAL -> Unit
        }
        rpm += stepRpm
    }
}

private fun DrawScope.drawCustomSideTick(
    style: CustomGaugeTickStyle,
    x: Float,
    y: Float,
    dir: Float,
    u: Float,
    accent: Color,
    major: Boolean,
    emphasized: Boolean = false,
    scale: Float = 1f
) {
    val boost = if (emphasized) 1.8f else 1f
    // Uzunluk/kalınlık ölçeği yalnızca çentiğin kendi geometrisine uygulanır.
    val su = u * scale
    when (style) {
        CustomGaugeTickStyle.NONE, CustomGaugeTickStyle.MINIMAL -> if (major) {
            drawLine(accent.copy(alpha = if (emphasized) 0.95f else 0.40f), Offset(x, y), Offset(x + dir * su * 1.1f * boost, y), strokeWidth = max(1f, su * 0.18f * boost))
        }
        CustomGaugeTickStyle.MAJOR_MINOR -> drawLine(
            accent.copy(alpha = if (emphasized) 1f else if (major) 0.55f else 0.26f),
            Offset(x, y),
            Offset(x + dir * su * (if (major) 1.4f else 0.75f) * boost, y),
            strokeWidth = max(1f, su * (if (major) 0.22f else 0.14f) * boost)
        )
        CustomGaugeTickStyle.DOTTED -> if (major) drawCircle(
            accent.copy(alpha = if (emphasized) 0.95f else 0.55f),
            su * 0.30f * boost,
            Offset(x + dir * su * 0.4f, y)
        )
        CustomGaugeTickStyle.CHEVRON -> if (major) {
            val chevCol = accent.copy(alpha = if (emphasized) 0.95f else 0.65f)
            val chevW = max(1f, su * 0.20f * boost)
            drawLine(chevCol, Offset(x, y), Offset(x + dir * su * 1.3f * boost, y - su * 0.65f * boost), strokeWidth = chevW)
            drawLine(chevCol, Offset(x, y), Offset(x + dir * su * 1.3f * boost, y + su * 0.65f * boost), strokeWidth = chevW)
        }
        CustomGaugeTickStyle.PIXEL -> {
            val side = su * 0.60f * boost
            drawRect(
                accent.copy(alpha = if (emphasized) 1f else if (major) 0.70f else 0.35f),
                Offset(if (dir > 0f) x else x - side, y - side * 0.5f),
                Size(side, side)
            )
        }
    }
}

/** Yay formlarında devir ucunu işaretleyen ibre/pointer. */
private fun DrawScope.drawCustomArcPointer(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    cx: Float,
    cy: Float,
    radius: Float,
    angle: Float,
    u: Float,
    accentIn: Color,
    secondary: Color
) {
    val detail = cfg.detail
    // İbre mürekkebi (null = aksan); uzunluk yüzdesi iğneyi göbekten ölçekler.
    val accent = detail.ink(detail.needleColorHex, accentIn)
    val lenScale = detail.needleLengthFactor
    val glow = cfg.glowFraction
    val nw = cfg.needleWidthFraction
    val rad = Math.toRadians(angle.toDouble())
    val cosA = kotlin.math.cos(rad).toFloat()
    val sinA = kotlin.math.sin(rad).toFloat()
    val dir = Offset(cosA, sinA)
    val perp = Offset(-sinA, cosA)
    val tipDist = (radius + u * 2.4f) * lenScale
    val baseDist = (radius - u * 5.0f) * lenScale
    val tip = Offset(cx + tipDist * cosA, cy + tipDist * sinA)
    val baseCenter = Offset(cx + baseDist * cosA, cy + baseDist * sinA)

    when (cfg.needleStyle) {
        CustomGaugeNeedleStyle.NONE -> Unit

        CustomGaugeNeedleStyle.THIN -> {
            drawLine(accent, baseCenter, tip, strokeWidth = max(1.4f, u * 0.55f * nw), cap = StrokeCap.Round)
            drawCircle(secondary, u * 0.55f * (0.7f + 0.3f * nw), tip)
        }

        CustomGaugeNeedleStyle.TAPERED -> {
            val half = u * 1.35f * nw
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(baseCenter.x + perp.x * half, baseCenter.y + perp.y * half)
                lineTo(baseCenter.x - perp.x * half, baseCenter.y - perp.y * half)
                close()
            }
            drawPath(path, accent)
        }

        CustomGaugeNeedleStyle.GLOW_DOT -> {
            val pt = polar(cx, cy, radius * lenScale, angle)
            val dotR = u * 1.35f * (0.75f + 0.25f * nw)
            if (glow > 0.01f) drawCircle(accent.copy(alpha = 0.30f * glow), dotR * 2.7f, pt)
            drawCircle(accent, dotR, pt)
            drawCircle(ctx.palette.bg.copy(alpha = 0.7f), dotR * 0.41f, pt)
        }

        CustomGaugeNeedleStyle.WEDGE -> {
            val half = u * 1.9f * nw
            val wedgeBaseDist = (radius - u * 5.5f) * lenScale
            val base = Offset(cx + wedgeBaseDist * cosA, cy + wedgeBaseDist * sinA)
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(base.x + perp.x * half, base.y + perp.y * half)
                lineTo(base.x - perp.x * half, base.y - perp.y * half)
                close()
            }
            drawPath(path, accent.copy(alpha = 0.92f))
            drawLine(secondary.copy(alpha = 0.8f), base, tip, strokeWidth = max(1f, u * 0.18f * nw), cap = StrokeCap.Round)
            drawCircle(secondary, u * 0.75f, tip)
        }
    }
    if (cfg.needleStyle != CustomGaugeNeedleStyle.NONE) {
        drawCustomNeedleCap(cfg.needleCap, baseCenter.x, baseCenter.y, u, accent, ctx.palette.bg, detail.capSizeFactor)
    }
}

/** İbre kökü süsü: nokta, halka, artı veya altıgen. */
private fun DrawScope.drawCustomNeedleCap(
    style: CustomGaugeNeedleCap,
    x: Float,
    y: Float,
    u: Float,
    accent: Color,
    bg: Color,
    scale: Float = 1f
) {
    // Başlık boyutu yüzdesi (50..250) yalnızca kök süsünü ölçekler.
    val su = u * scale
    when (style) {
        CustomGaugeNeedleCap.NONE -> Unit
        CustomGaugeNeedleCap.DOT -> {
            drawCircle(accent, su * 1.25f, Offset(x, y))
            drawCircle(bg.copy(alpha = 0.55f), su * 0.45f, Offset(x, y))
        }
        CustomGaugeNeedleCap.RING -> drawCircle(
            accent,
            su * 1.35f,
            Offset(x, y),
            style = Stroke(width = max(1.2f, su * 0.42f))
        )
        CustomGaugeNeedleCap.CROSS -> {
            val r = su * 1.5f
            val w = max(1.2f, su * 0.36f)
            drawLine(accent, Offset(x - r, y), Offset(x + r, y), w, StrokeCap.Round)
            drawLine(accent, Offset(x, y - r), Offset(x, y + r), w, StrokeCap.Round)
        }
        CustomGaugeNeedleCap.HEX -> {
            val r = su * 1.5f
            val path = Path().apply {
                for (i in 0 until 6) {
                    val a = Math.toRadians(60.0 * i - 30.0)
                    val px = x + r * kotlin.math.cos(a).toFloat()
                    val py = y + r * kotlin.math.sin(a).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(path, accent)
            drawCircle(bg.copy(alpha = 0.55f), su * 0.42f, Offset(x, y))
        }
    }
}

/** Halka formunda merkezden dönen gerçek ibre. */
private fun DrawScope.drawCustomRingNeedle(
    cfg: CustomGaugeConfig,
    cx: Float,
    cy: Float,
    length: Float,
    angle: Float,
    u: Float,
    accentIn: Color,
    bg: Color,
    digits: String
) {
    if (cfg.needleStyle == CustomGaugeNeedleStyle.NONE) return
    val detail = cfg.detail
    // İbre mürekkebi (null = aksan); uzunluk yüzdesi ibreyi göbekten ölçekler.
    val accent = detail.ink(detail.needleColorHex, accentIn)
    val len = length * detail.needleLengthFactor
    val capScale = detail.capSizeFactor
    val nw = cfg.needleWidthFraction
    when (cfg.needleStyle) {
        CustomGaugeNeedleStyle.NONE -> Unit
        CustomGaugeNeedleStyle.TAPERED -> drawNeedle(cx, cy, angle, len, u, accent, bg, nw)
        CustomGaugeNeedleStyle.THIN -> {
            val rad = Math.toRadians(angle.toDouble())
            val tip = Offset(cx + len * kotlin.math.cos(rad).toFloat(), cy + len * kotlin.math.sin(rad).toFloat())
            drawLine(accent, Offset(cx, cy), tip, strokeWidth = max(1.2f, u * 0.5f * nw), cap = StrokeCap.Round)
        }
        CustomGaugeNeedleStyle.GLOW_DOT -> {
            val glow = cfg.glowFraction
            val rad = Math.toRadians(angle.toDouble())
            val tip = Offset(cx + len * kotlin.math.cos(rad).toFloat(), cy + len * kotlin.math.sin(rad).toFloat())
            drawLine(accent.copy(alpha = 0.7f), Offset(cx, cy), tip, strokeWidth = max(1f, u * 0.25f * nw))
            if (glow > 0.01f) drawCircle(accent.copy(alpha = 0.30f * glow), u * 3.2f, tip)
            drawCircle(accent, u * 1.2f * (0.75f + 0.25f * nw), tip)
        }
        CustomGaugeNeedleStyle.WEDGE -> {
            val rad = Math.toRadians(angle.toDouble())
            val cosA = kotlin.math.cos(rad).toFloat()
            val sinA = kotlin.math.sin(rad).toFloat()
            val perp = Offset(-sinA, cosA)
            val tip = Offset(cx + len * cosA, cy + len * sinA)
            val half = u * 1.6f * nw
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(cx + perp.x * half, cy + perp.y * half)
                lineTo(cx - perp.x * half, cy - perp.y * half)
                close()
            }
            drawPath(path, accent)
            drawCircle(bg, u * 1.5f, Offset(cx, cy))
        }
    }
    if (cfg.needleStyle != CustomGaugeNeedleStyle.GLOW_DOT) {
        drawCustomNeedleCap(cfg.needleCap, cx, cy, u, accent, bg, capScale)
    }
}

/** Dot-matrix formunda sütun ucunu gösteren küçük pointer. */
private fun DrawScope.drawCustomBarPointer(
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    u: Float,
    accentIn: Color
) {
    val detail = cfg.detail
    // İbre mürekkebi (null = aksan); uzunluk yüzdesi pointer'ı kendi göbeğinden ölçekler.
    val accent = detail.ink(detail.needleColorHex, accentIn)
    val s = detail.needleLengthFactor
    when (cfg.needleStyle) {
        CustomGaugeNeedleStyle.NONE -> Unit
        CustomGaugeNeedleStyle.THIN -> drawLine(
            accent,
            Offset(x, y - u * 1.2f * s),
            Offset(x, y + u * 1.2f * s),
            strokeWidth = max(1.2f, u * 0.45f),
            cap = StrokeCap.Round
        )
        CustomGaugeNeedleStyle.TAPERED -> {
            val path = Path().apply {
                moveTo(x, y + u * 1.8f * s)
                lineTo(x - u * 1.2f * s, y - u * 1.0f * s)
                lineTo(x + u * 1.2f * s, y - u * 1.0f * s)
                close()
            }
            drawPath(path, accent)
        }
        CustomGaugeNeedleStyle.GLOW_DOT -> {
            if (cfg.glowFraction > 0.01f) drawCircle(accent.copy(alpha = 0.30f * cfg.glowFraction), u * 3.0f * s, Offset(x, y))
            drawCircle(accent, u * 1.2f * s, Offset(x, y))
        }
        CustomGaugeNeedleStyle.WEDGE -> {
            val path = Path().apply {
                moveTo(x, y + u * 2.2f * s)
                lineTo(x - u * 1.8f * s, y - u * 1.4f * s)
                lineTo(x + u * 1.8f * s, y - u * 1.4f * s)
                close()
            }
            drawPath(path, accent.copy(alpha = 0.92f))
        }
    }
}

/* =====================================================================================
 *  BÜYÜK RAKAMLAR: HIZ, VİTES VE DİJİTAL DEVİR
 * ===================================================================================== */

/**
 * Hız göstergesi. Rakam stili ([CustomGaugeNumberStyle]) ve yazı ölçeği
 * ([CustomGaugeConfig.fontScalePercent]) buradan uygulanır; birim anahtar kapalıysa
 * hiç çizilmez. Hizalama rakamın kendisine uygulanır; birim her durumda rakamın
 * yanında kalır: CENTER/LEFT'ta sağında, RIGHT'ta solunda. Böylece birim hiçbir
 * formda vites podunun veya ölçeğin altına kaymaz.
 */
private fun DrawScope.customSpeed(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    size: Float,
    digits: String,
    italic: Boolean,
    align: Paint.Align = Paint.Align.CENTER,
    force: Boolean = false
) {
    if (!cfg.shows(CustomGaugeWidget.SPEED)) return
    if (cfg.freeformLayout && !force) return
    val p = ctx.palette
    val u = ctx.u
    val scaled = size * cfg.fontFactor
    val text = ctx.speedValue.toString()
    val rawUnit = if (cfg.showSpeedUnit) ctx.speedUnit.uppercase(Locale.US) else ""
    val unit = when (cfg.unitStyle) {
        CustomGaugeUnitStyle.HIDDEN -> ""
        CustomGaugeUnitStyle.SLASH -> "/$rawUnit"
        CustomGaugeUnitStyle.PAREN -> "($rawUnit)"
        else -> rawUnit
    }
    val unitSize = (scaled * 0.20f).coerceAtLeast(u * 0.95f)

    drawStyledNumber(ctx, cfg, text, x, y, scaled, p.fg, align, digits, true, italic)

    if (unit.isEmpty()) return
    val gap = scaled * 0.08f
    val textWidth = gTextWidth(text, scaled, digits, true, italic)
    if (cfg.unitStyle == CustomGaugeUnitStyle.VERTICAL) {
        // Dikey birim: her harf hız rakamının yanında alt alta yığılır.
        val stepY = unitSize * 0.96f
        val startY = y - scaled * 0.04f - (unit.length - 1) * stepY * 0.5f
        val baseX = when (align) {
            Paint.Align.LEFT -> x + textWidth + gap
            Paint.Align.RIGHT -> x - textWidth - gap
            else -> x + textWidth * 0.5f + gap
        }
        unit.forEachIndexed { index, ch ->
            gTextCenter(ch.toString(), baseX, startY + index * stepY, unitSize, p.muted, digits)
        }
        return
    }
    when (align) {
        Paint.Align.LEFT -> gText(
            unit,
            x + textWidth + gap,
            y - scaled * 0.04f,
            unitSize,
            p.muted,
            Paint.Align.LEFT,
            digits,
            true,
            spacing = 0.08f
        )
        Paint.Align.RIGHT -> gText(
            unit,
            x - textWidth - gap,
            y - scaled * 0.04f,
            unitSize,
            p.muted,
            Paint.Align.RIGHT,
            digits,
            true,
            spacing = 0.08f
        )
        else -> {
            val halfW = textWidth * 0.5f
            gText(
                unit,
                x + halfW + gap,
                y - scaled * 0.04f,
                unitSize,
                p.muted,
                Paint.Align.LEFT,
                digits,
                true,
                spacing = 0.08f
            )
        }
    }
}

/**
 * Vites rozeti. `gearPod = NONE` eski 3D rozeti korur; diğer seçenekler aynı
 * konumu paylaşan farklı geometrilerdir (HEX/ROUND/SQUARE [drawGearPod], SHIELD).
 */
private fun DrawScope.customGear(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    size: Float,
    accent: Color,
    digits: String,
    force: Boolean = false
) {
    if (!cfg.shows(CustomGaugeWidget.GEAR)) return
    if (cfg.freeformLayout && !force) return
    val p = ctx.palette
    val u = ctx.u
    val detail = cfg.detail
    // Vites kanalları: gövde dolgusu, kenar çizgisi ve rakam rengi (null = bugünkü renk).
    val podInk = detail.ink(detail.gearPodColorHex, accent)
    val podPalette = p.withInk(
        fg = detail.color(detail.gearTextColorHex),
        panel = detail.color(detail.gearPodColorHex),
        accent = detail.color(detail.gearPodColorHex)
    )
    // Rozet, altındaki/yanındaki hız rakamıyla çakışmaması için yazı ölçeğinin
    // yalnızca %35'ini alır: 60% → 0.86×, 150% → 1.18×.
    val scaled = size * (1f + (cfg.fontFactor - 1f) * 0.35f)
    when (cfg.gearPod) {
        CustomGaugeGearPod.NONE ->
            drawGearBadge(ctx.gearText, ctx.isNeutral, x, y, scaled, podInk, detail.ink(detail.gearTextColorHex, p.fg), digits)

        CustomGaugeGearPod.HEX ->
            drawGearPod(x, y, scaled * 1.50f, podPalette, ctx.telemetry, ctx.isNeutral, u, digits, GearPodShape.HEX)

        CustomGaugeGearPod.ROUND ->
            drawGearPod(x, y, scaled * 1.50f, podPalette, ctx.telemetry, ctx.isNeutral, u, digits, GearPodShape.ROUND)

        CustomGaugeGearPod.SQUARE ->
            drawGearPod(x, y, scaled * 1.56f, podPalette, ctx.telemetry, ctx.isNeutral, u, digits, GearPodShape.SQUARE)

        CustomGaugeGearPod.SHIELD ->
            drawCustomGearShield(
                ctx, x, y, scaled, podInk, digits,
                podFill = detail.color(detail.gearPodColorHex) ?: p.panel,
                textInk = detail.ink(detail.gearTextColorHex, if (ctx.isNeutral) RL_GREEN else accent)
            )
    }
}

/**
 * Hız rakamının hemen altına yığılan formlar (DUAL_VERTICAL, SPLIT_COLUMNS) için
 * güvenli pod yerleşimi. Pod üst kenarı rakamın alt boşluğunun altında kalır; kalan
 * yükseklik yetmiyorsa pod merkezi korunarak küçültülür. Böylece 60%..150% yazı
 * ölçeğinde hiçbir ayarda rakam-pod çakışması oluşmaz.
 *
 * `gearPod = NONE` eski 3D rozetin sabit ofsetini birebir korur (geriye uyumluluk).
 */
private fun DrawScope.customGearBelow(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    baselineY: Float,
    speedSize: Float,
    podSize: Float,
    accent: Color,
    digits: String,
    bandBottom: Float
) {
    if (!cfg.shows(CustomGaugeWidget.GEAR)) return
    if (cfg.gearPod == CustomGaugeGearPod.NONE) {
        customGear(ctx, cfg, x, baselineY + podSize * 0.74f, podSize, accent, digits)
        return
    }
    val gap = speedSize * cfg.fontFactor * 0.10f
    val available = (bandBottom - (baselineY + gap)).coerceAtLeast(0f)
    var size = podSize
    var half = gearPodHalf(cfg, size)
    if (half * 2f > available && available > 0f) {
        size *= (available / (half * 2f)).coerceIn(0.4f, 1f)
        half = gearPodHalf(cfg, size)
    }
    customGear(ctx, cfg, x, baselineY + gap + half, size, accent, digits)
}

/** [customGear]'in çizdiği podun yarım yüksekliği; yığılan yerleşimler için. */
private fun gearPodHalf(cfg: CustomGaugeConfig, size: Float): Float {
    val scaled = size * (1f + (cfg.fontFactor - 1f) * 0.35f)
    return when (cfg.gearPod) {
        CustomGaugeGearPod.NONE -> scaled * 0.52f
        CustomGaugeGearPod.HEX, CustomGaugeGearPod.ROUND -> scaled * 0.75f
        CustomGaugeGearPod.SQUARE -> scaled * 0.78f
        CustomGaugeGearPod.SHIELD -> scaled * 0.95f
    }
}

/** Kalkan biçimli vites rozeti — alt ucu sivri, üst köşeleri yuvarlatılmış kalkan. */
private fun DrawScope.drawCustomGearShield(
    ctx: GaugeContext,
    x: Float,
    y: Float,
    size: Float,
    accent: Color,
    digits: String,
    podFill: Color = ctx.palette.panel,
    textInk: Color? = null
) {
    val p = ctx.palette
    val u = ctx.u
    val halfW = size * 0.78f
    val top = y - size * 0.95f
    val bottom = y + size * 0.95f
    val shoulder = top + (bottom - top) * 0.30f
    val path = Path().apply {
        moveTo(x, top)
        lineTo(x + halfW, shoulder)
        lineTo(x + halfW, top + (bottom - top) * 0.64f)
        cubicTo(
            x + halfW, top + (bottom - top) * 0.84f,
            x + halfW * 0.34f, top + (bottom - top) * 0.94f,
            x, bottom
        )
        cubicTo(
            x - halfW * 0.34f, top + (bottom - top) * 0.94f,
            x - halfW, top + (bottom - top) * 0.84f,
            x - halfW, top + (bottom - top) * 0.64f
        )
        lineTo(x - halfW, shoulder)
        close()
    }
    drawPath(path, podFill)
    drawPath(path, accent.copy(alpha = 0.92f), style = Stroke(width = u * 0.48f))
    val textColor = textInk ?: if (ctx.isNeutral) RL_GREEN else accent
    gTextCenter(ctx.gearText, x, y - size * 0.06f, size * 0.74f, textColor, digits)
    gText(
        "GEAR",
        x,
        y + size * 0.42f,
        (size * 0.15f).coerceAtLeast(u * 0.80f),
        p.fg.copy(alpha = 0.58f),
        Paint.Align.CENTER,
        digits,
        true,
        spacing = 0.18f
    )
}

/** Dijital devir: büyük rakam + altında "r/min" etiketi. */
private fun DrawScope.customRpmText(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    x: Float,
    y: Float,
    size: Float,
    accent: Color,
    digits: String,
    align: Paint.Align,
    force: Boolean = false
) {
    if (!cfg.shows(CustomGaugeWidget.RPM_DIGITAL)) return
    if (cfg.freeformLayout && !force) return
    val scaled = size * cfg.fontFactor
    drawStyledNumber(
        ctx, cfg,
        ctx.mappedRpm.roundToInt().toString(),
        x, y, scaled, accent, align, digits, true
    )
    gText(
        "r/min",
        x,
        y + scaled * 0.62f,
        (scaled * 0.34f).coerceAtLeast(ctx.u * 0.95f),
        ctx.palette.muted,
        align,
        digits,
        true,
        spacing = 0.10f
    )
}

/* =====================================================================================
 *  RAKAM STİLİ (numberStyle) VE ÖLÇEK YARDIMCILARI
 * ===================================================================================== */

/**
 * `numberStyle` seçimini tek yerde uygular; tüm büyük rakamlar (hız, dijital devir,
 * vites rozeti) aynı görsel dili paylaşır.
 */
private fun DrawScope.drawStyledNumber(
    ctx: GaugeContext,
    cfg: CustomGaugeConfig,
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    align: Paint.Align,
    family: String,
    bold: Boolean = true,
    italic: Boolean = false,
    spacing: Float = 0f
) {
    if (text.isEmpty() || size <= 0.5f) return
    when (cfg.numberStyle) {
        CustomGaugeNumberStyle.SOLID -> {
            gText(
                text, x + size * 0.025f, y + size * 0.032f, size,
                Color.Black.copy(alpha = 0.35f), align, family, bold, italic, spacing
            )
            gText(text, x, y, size, color, align, family, bold, italic, spacing)
        }

        CustomGaugeNumberStyle.OUTLINE -> gTextStroke(
            text, x, y, size, color, align, family, bold, italic,
            strokeWidth = max(1.0f, size * 0.035f), spacing = spacing
        )

        CustomGaugeNumberStyle.GLOW -> {
            val glow = cfg.glowFraction
            if (glow > 0.01f) {
                val halo = color.copy(alpha = 0.08f + 0.28f * glow)
                val r = size * 0.035f
                val offsets = listOf(
                    -r to 0f, r to 0f, 0f to -r, 0f to r,
                    -r * 0.7f to -r * 0.7f, r * 0.7f to r * 0.7f
                )
                offsets.forEach { (dx, dy) ->
                    gText(text, x + dx, y + dy, size, halo, align, family, bold, italic, spacing)
                }
            }
            gText(text, x, y, size, color, align, family, bold, italic, spacing)
        }

        CustomGaugeNumberStyle.DUAL_SHADOW -> {
            gText(
                text, x + size * 0.06f, y + size * 0.07f, size,
                color.copy(alpha = 0.18f), align, family, bold, italic, spacing
            )
            gText(
                text, x + size * 0.03f, y + size * 0.035f, size,
                color.copy(alpha = 0.35f), align, family, bold, italic, spacing
            )
            gText(text, x, y, size, color, align, family, bold, italic, spacing)
        }
    }
}

/** `fontScalePercent` (60..150) → çarpan. Bozuk/eski JSON değerleri güvenle kırpılır. */
private val CustomGaugeConfig.fontFactor: Float
    get() = fontScalePercent.coerceIn(60, 150) / 100f

/** `glowPercent` (0..100) → 0..1 parlaklık oranı. */
private val CustomGaugeConfig.glowFraction: Float
    get() = glowPercent.coerceIn(0, 100) / 100f

/** `needleWidthPercent` (50..250) → çarpan. */
private val CustomGaugeConfig.needleWidthFraction: Float
    get() = needleWidthPercent.coerceIn(50, 250) / 100f

/** `trackThicknessPercent` (50..220) → çarpan. */
private val CustomGaugeConfig.trackThicknessFraction: Float
    get() = trackThicknessPercent.coerceIn(50, 220) / 100f

/** `backdropOpacityPercent` (0..100) → 0..1. */
private val CustomGaugeConfig.backdropAlphaFraction: Float
    get() = backdropOpacityPercent.coerceIn(0, 100) / 100f

/** `edgeGlowPercent` (0..100) → 0..1. */
private val CustomGaugeConfig.edgeGlowFraction: Float
    get() = edgeGlowPercent.coerceIn(0, 100) / 100f

/** `ledBrightnessPercent` (50..150) → 0.5..1.5. */
private val CustomGaugeConfig.ledBrightnessFraction: Float
    get() = ledBrightnessPercent.coerceIn(50, 150) / 100f

/** `shiftLedSpacingPercent` (50..150) → 0.5..1.5 LED genişlik çarpanı. */
private val CustomGaugeConfig.ledSpacingFraction: Float
    get() = shiftLedSpacingPercent.coerceIn(50, 150) / 100f

/** `dockCornerPercent` (0..200) → köşe yarıçapı çarpanı. */
private val CustomGaugeConfig.dockCornerFraction: Float
    get() = dockCornerPercent.coerceIn(0, 200) / 100f

/** Rakam etiketi adımı; 0 veya geçersizse 2000 RPM. */
private val CustomGaugeConfig.tickLabelStep: Int
    get() = tickLabelStepRpm.takeIf { it in 500..4000 } ?: 2000

/** Tipografi ölçeğini verilen taban boyuta uygular. */
private fun CustomGaugeConfig.scaled(base: Float): Float = base * fontFactor

/* =====================================================================================
 *  İNCE AYAR KATMANI ([CustomGaugeDetail]) YARDIMCILARI
 * ===================================================================================== */

/** Renk kanalı: 32 bit ARGB'ye maskelenir (bozuk JSON alfayı kaybetmez), null = yok. */
private fun CustomGaugeDetail.color(hex: Long?): Color? = hex?.and(0xFFFFFFFFL)?.let { Color(it) }

/** Kanal mürekkebi: null ise bugünkü renk korunur. */
private fun CustomGaugeDetail.ink(hex: Long?, fallback: Color): Color = color(hex) ?: fallback

/** Paletin yalnızca verilen rollerini değiştiren kopya; null rol bugünkü rengi korur. */
private fun GaugePalette.withInk(
    fg: Color? = null,
    muted: Color? = null,
    panel: Color? = null,
    accent: Color? = null
): GaugePalette = copy(
    fg = fg ?: this.fg,
    muted = muted ?: this.muted,
    panel = panel ?: this.panel,
    accent = accent ?: this.accent
)

/**
 * Renk motoru: ton kaydırması + doygunluk/parlaklık yüzdesi.
 *
 * Yalnızca aksan üçlüsüne uygulanır ve alfa korunur; kimlik ayarında ([colorEngineIdle])
 * renk hiç dönüştürülmeden döner, böylece varsayılan kadran piksel piksel aynı kalır.
 */
private fun CustomGaugeDetail.engine(base: Color): Color {
    if (colorEngineIdle) return base
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base.toArgb(), hsv)
    hsv[0] = (((hsv[0] + hueShiftDeg.coerceIn(-180, 180)) % 360f) + 360f) % 360f
    hsv[1] = (hsv[1] * (saturationPercent.coerceIn(40, 200) / 100f)).coerceIn(0f, 1f)
    hsv[2] = (hsv[2] * (brightnessPercent.coerceIn(50, 180) / 100f)).coerceIn(0f, 1f)
    val alpha = (base.alpha * 255f).roundToInt().coerceIn(0, 255)
    return Color(android.graphics.Color.HSVToColor(alpha, hsv))
}

/** Büyük çentik aralığı; 0 = bugünkü 2000 RPM. */
private val CustomGaugeDetail.majorTickStep: Int
    get() = majorTickEveryRpm.takeIf { it > 0 }?.coerceIn(250, 4000) ?: 2000

/** Çentik uzunluk/kalınlık çarpanı (50..200). */
private val CustomGaugeDetail.tickScaleFactor: Float
    get() = tickScalePercent.coerceIn(50, 200) / 100f

/** Ölçek rakamı yarıçap çarpanı (70..130). */
private val CustomGaugeDetail.scaleRadiusFactor: Float
    get() = scaleNumberRadiusPercent.coerceIn(70, 130) / 100f

/** İbre uzunluk çarpanı (50..120). */
private val CustomGaugeDetail.needleLengthFactor: Float
    get() = needleLengthPercent.coerceIn(50, 120) / 100f

/** İbre kökü başlık çarpanı (50..250). */
private val CustomGaugeDetail.capSizeFactor: Float
    get() = capSizePercent.coerceIn(50, 250) / 100f

/** Çerçeve çizgi kalınlığı çarpanı (40..260). */
private val CustomGaugeDetail.bezelWidthFactor: Float
    get() = bezelWidthPercent.coerceIn(40, 260) / 100f

/** Başlık bloğu çarpanı (70..140). */
private val CustomGaugeDetail.headerScaleFactor: Float
    get() = headerScalePercent.coerceIn(70, 140) / 100f

/** Alt panel yükseklik çarpanı (60..150). */
private val CustomGaugeDetail.dockHeightFactor: Float
    get() = dockHeightPercent.coerceIn(60, 150) / 100f

/** Alt panel kart boşluğu çarpanı (0..250). */
private val CustomGaugeDetail.dockGapFactor: Float
    get() = dockGapPercent.coerceIn(0, 250) / 100f

/** Shift LED yükseklik çarpanı (50..200). */
private val CustomGaugeDetail.ledHeightFactor: Float
    get() = ledHeightPercent.coerceIn(50, 200) / 100f

/** Ölçek rakamı adımı: `majorTickEveryRpm` 0 ise bugünkü `tickLabelStep`. */
private val CustomGaugeConfig.scaleLabelStep: Int
    get() = detail.majorTickEveryRpm.takeIf { it > 0 }?.coerceIn(250, 4000) ?: tickLabelStep

/**
 * LED dolum sırası: her fiziksel LED'in "kaçıncı sırada yandığını" veren rank dizisi.
 *
 * LEFT_TO_RIGHT bugünkü soldan sağa dolumu birebir üretir; diğer seçenekler aynı
 * eşik/renk mantığını yalnızca sıra değiştirerek kullanır.
 */
private fun CustomGaugeDetail.ledRanks(count: Int): IntArray {
    if (ledOrder == CustomGaugeLedOrder.LEFT_TO_RIGHT) return IntArray(count) { it }
    val centre = (count - 1) / 2f
    val order = when (ledOrder) {
        CustomGaugeLedOrder.LEFT_TO_RIGHT -> (0 until count).toList()
        CustomGaugeLedOrder.RIGHT_TO_LEFT -> (0 until count).reversed().toList()
        CustomGaugeLedOrder.CENTER_OUT -> (0 until count).sortedBy { abs(it - centre) }
        CustomGaugeLedOrder.EDGES_IN -> (0 until count).sortedByDescending { abs(it - centre) }
    }
    val ranks = IntArray(count)
    order.forEachIndexed { rank, index -> ranks[index] = rank }
    return ranks
}

/** Yazı tipi ailesi eşlemesi; AUTO bugünkü aileyi (`auto`) korur. */
private fun CustomGaugeFontFamily.resolve(auto: String): String = when (this) {
    CustomGaugeFontFamily.AUTO -> auto
    CustomGaugeFontFamily.SANS -> "sans-serif"
    CustomGaugeFontFamily.SANS_LIGHT -> "sans-serif-light"
    CustomGaugeFontFamily.SANS_MEDIUM -> "sans-serif-medium"
    CustomGaugeFontFamily.SANS_BLACK -> "sans-serif-black"
    CustomGaugeFontFamily.CONDENSED -> "sans-serif-condensed"
    CustomGaugeFontFamily.CONDENSED_LIGHT -> "sans-serif-condensed-light"
    CustomGaugeFontFamily.SERIF -> "serif"
    // Android'de ayrı "serif-light" ailesi yok; ince serif isteği serif'e düşer.
    CustomGaugeFontFamily.SERIF_LIGHT -> "serif"
    CustomGaugeFontFamily.MONO, CustomGaugeFontFamily.MONO_BOLD -> "monospace"
    CustomGaugeFontFamily.CASUAL -> "casual"
    CustomGaugeFontFamily.CURSIVE -> "cursive"
}

/** Ölçek çentikleri kapalıysa rakamlar banda daha yakın yerleşir. */
private fun CustomGaugeTickStyle.usesTicks(): Boolean = this != CustomGaugeTickStyle.NONE

/** Redline bölgesinin boş (dolmamış) dilim rengi — doku stiline göre değişir. */
private fun CustomGaugeConfig.redZoneIdleColor(index: Int): Color {
    // Kırmızı bölge kanalı (redlineColorHex) verilmişse tüm redline stilleri o rengi kullanır.
    val red = detail.ink(detail.redlineColorHex, RL_RED)
    return when (redlineStyle) {
        CustomGaugeRedlineStyle.SOLID -> red.copy(alpha = 0.22f)
        CustomGaugeRedlineStyle.ZEBRA -> red.copy(alpha = if (index % 2 == 0) 0.30f else 0.10f)
        CustomGaugeRedlineStyle.GLOW -> red.copy(alpha = 0.26f)
        CustomGaugeRedlineStyle.DASHED -> red.copy(alpha = if (index % 3 == 0) 0.32f else 0.12f)
    }
}

/** Redline bölgesinde dolmuş dilimin rengi. */
private fun CustomGaugeConfig.redFillColor(index: Int): Color {
    val red = detail.ink(detail.redlineColorHex, RL_RED)
    return when (redlineStyle) {
        CustomGaugeRedlineStyle.SOLID -> red
        CustomGaugeRedlineStyle.ZEBRA -> red.copy(alpha = if (index % 2 == 0) 1f else 0.55f)
        CustomGaugeRedlineStyle.GLOW -> red
        CustomGaugeRedlineStyle.DASHED -> red.copy(alpha = if (index % 3 == 0) 1f else 0.60f)
    }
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

private fun CustomGaugeBackdrop.shortTag(): String = when (this) {
    CustomGaugeBackdrop.SOLID -> "DÜZ PANEL"
    CustomGaugeBackdrop.CARBON_WEAVE -> "KARBON"
    CustomGaugeBackdrop.BRUSHED_METAL -> "FIRÇALI METAL"
    CustomGaugeBackdrop.GRID_MESH -> "IZGARA"
    CustomGaugeBackdrop.DOT_GRID -> "NOKTA IZGARA"
    CustomGaugeBackdrop.HEX_MESH -> "PETEK"
    CustomGaugeBackdrop.SCANLINES -> "TARAMA"
    CustomGaugeBackdrop.VIGNETTE -> "VİNYET"
    CustomGaugeBackdrop.GRADIENT -> "GRADYAN"
    CustomGaugeBackdrop.DIAGONAL_STRIPES -> "ÇAPRAZ"
}
