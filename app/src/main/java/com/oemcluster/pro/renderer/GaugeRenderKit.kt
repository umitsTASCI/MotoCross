package com.oemcluster.pro.renderer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.ShiftLedPattern
import com.oemcluster.pro.domain.IgnitionBootPhase
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.domain.TransmissionEngagementState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.VehicleSystemsModel
import com.oemcluster.pro.runtime.DistanceFormatter
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal val RL_RED = Color(0xFFFF1744)
internal val RL_AMBER = Color(0xFFFFAB00)
internal val RL_GREEN = Color(0xFF00E676)
internal val RL_BLUE = Color(0xFF00B0FF)
internal val RL_CYAN = Color(0xFF00E5FF)

/* =====================================================================================
 *  GERÇEK HAYAT GÖSTERGE REFLEKS HESAPLAYICILARI (OEM ECU MANTIĞI)
 * ===================================================================================== */

/**
 * Kontak Self-Check (İbre Selamlama) aşamasında mı?
 */
internal fun UnifiedTelemetryState.isInSelfCheckSweep(): Boolean =
    ignitionBootPhase == IgnitionBootPhase.NEEDLE_SWEEP_UP ||
        ignitionBootPhase == IgnitionBootPhase.NEEDLE_SWEEP_RETURN

/**
 * Gerçek Yağ Basıncı (OIL) Lambası Refleksi:
 * Kontak açık ve motor duruyorken (< 450 RPM) veya self-check sırasında KIRMIZI yanar.
 * Motor marş alıp çalışmaya başladığı an (>= 450 RPM) yağ basıncı oluştuğu için SÖNER.
 */
internal fun UnifiedTelemetryState.isOilPressureWarningActive(): Boolean =
    isInSelfCheckSweep() || actualEngineRpm < 450.0 || isLowOilPressure()

/**
 * Gerçek ABS Lambası Refleksi:
 * Tekerlek hız sensörleri 5 km/h hıza ulaşana kadar self-check nedeniyle KEHRİBAR yanık kalır;
 * 5 km/h üstünde söner. ABS müdahalesi sırasında ise hızlı flaş yapar.
 */
internal fun UnifiedTelemetryState.isAbsLampOn(): Boolean = when {
    isInSelfCheckSweep() -> true
    absInterventionActive -> shiftFlashPhaseOn || ((timestampNanos / 60_000_000L) % 2L == 0L)
    trueSpeedKmh < 5.0 -> true
    else -> false
}

/**
 * Gerçek Çekiş Kontrolü (TC / MTC / DTC / KTRC / HSTC) Lambası Refleksi:
 * Arka tekerlek patinajda, yüksek yatışta veya tek tekerde müdahale ederken 8-10 Hz KEHRİBAR flaş yapar.
 */
internal fun UnifiedTelemetryState.isTcLampFlashing(): Boolean {
    if (isInSelfCheckSweep()) return true
    if (!tractionControlInterventionActive) return false
    return shiftFlashPhaseOn || ((timestampNanos / 55_000_000L) % 2L == 0L)
}

/**
 * Quickshifter (QS) Vites Geçiş Refleksi:
 * Yukarı veya aşağı vites geçiş anında (55-80ms ateşleme kesmesi sırasında) aktif olur.
 */
internal fun UnifiedTelemetryState.isQuickshifterActive(): Boolean =
    transmissionState == TransmissionEngagementState.UPSHIFT_IN_PROGRESS ||
        transmissionState == TransmissionEngagementState.DOWNSHIFT_IN_PROGRESS

/**
 * Hararet (>= 105°C) veya Soğuk Motor (< 65°C) Durumu
 */
internal fun UnifiedTelemetryState.isOverheating(): Boolean =
    coolantTempCelsius >= VehicleSystemsModel.OVERHEAT_CELSIUS
internal fun UnifiedTelemetryState.isColdEngine(): Boolean =
    coolantTempCelsius < VehicleSystemsModel.COLD_ENGINE_CELSIUS
internal fun UnifiedTelemetryState.isLowFuelReserve(): Boolean = fuelLevelRatio <= 0.15f
internal fun UnifiedTelemetryState.isCriticalFuel(): Boolean = fuelLevelRatio <= 0.08f

/* =====================================================================================
 *  METİN ÇİZİM YARDIMCILARI
 * ===================================================================================== */
private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    isSubpixelText = true
}

private val typefaceCache = HashMap<String, Typeface>()

private fun resolveTypeface(family: String, bold: Boolean, italic: Boolean = false): Typeface {
    val style = when {
        bold && italic -> Typeface.BOLD_ITALIC
        bold -> Typeface.BOLD
        italic -> Typeface.ITALIC
        else -> Typeface.NORMAL
    }
    val key = "$family|$style"
    return typefaceCache.getOrPut(key) {
        Typeface.create(family, style)
    }
}

internal fun DrawScope.gText(
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    align: Paint.Align = Paint.Align.LEFT,
    family: String = "sans-serif",
    bold: Boolean = true,
    italic: Boolean = false,
    spacing: Float = 0f
) {
    if (text.isEmpty() || size <= 0.5f) return
    val p = textPaint
    p.color = color.toArgb()
    p.textSize = size
    p.textAlign = align
    p.typeface = resolveTypeface(family, bold, italic)
    p.letterSpacing = spacing
    drawContext.canvas.nativeCanvas.drawText(text, x, y, p)
}

internal fun DrawScope.gTextCenter(
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    family: String = "sans-serif",
    bold: Boolean = true
) {
    val p = textPaint
    p.color = color.toArgb()
    p.textSize = size
    p.textAlign = Paint.Align.CENTER
    p.typeface = resolveTypeface(family, bold)
    p.letterSpacing = 0f
    val fm = p.fontMetrics
    val baseline = y - (fm.ascent + fm.descent) * 0.5f
    drawContext.canvas.nativeCanvas.drawText(text, x, baseline, p)
}

/** [gText] ile aynı tipografiyle metnin piksel genişliğini verir. */
internal fun DrawScope.gTextWidth(
    text: String,
    size: Float,
    family: String = "sans-serif",
    bold: Boolean = true,
    italic: Boolean = false
): Float {
    if (text.isEmpty() || size <= 0.5f) return 0f
    val p = textPaint
    p.textSize = size
    p.textAlign = Paint.Align.LEFT
    p.typeface = resolveTypeface(family, bold, italic)
    p.letterSpacing = 0f
    return p.measureText(text)
}

/**
 * Kontur (outline) metin — kullanıcı CUSTOM rakam stillerinde dolgu yerine
 * yalnızca dış çizgi çizer. Çizim sonunda Paint FILL'e geri alınır; aksi hâlde
 * aynı paylaşılan Paint ile çizilen tüm sonraki metinler kontur kalırdı.
 */
internal fun DrawScope.gTextStroke(
    text: String,
    x: Float,
    y: Float,
    size: Float,
    color: Color,
    align: Paint.Align = Paint.Align.LEFT,
    family: String = "sans-serif",
    bold: Boolean = true,
    italic: Boolean = false,
    strokeWidth: Float = 1.5f,
    spacing: Float = 0f
) {
    if (text.isEmpty() || size <= 0.5f) return
    val p = textPaint
    p.color = color.toArgb()
    p.textSize = size
    p.textAlign = align
    p.typeface = resolveTypeface(family, bold, italic)
    p.letterSpacing = spacing
    p.style = Paint.Style.STROKE
    p.strokeWidth = strokeWidth
    p.strokeJoin = Paint.Join.ROUND
    drawContext.canvas.nativeCanvas.drawText(text, x, y, p)
    p.style = Paint.Style.FILL
}

/* =====================================================================================
 *  PANEL, KADRAN YÜZEYİ VE 3D İBRE PRİMİTİFLERİ
 * ===================================================================================== */
internal fun DrawScope.drawPanel(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    palette: GaugePalette,
    corner: Float = min(w, h) * 0.14f,
    accentEdge: Boolean = false
) {
    drawRoundRect(
        color = palette.panel,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner)
    )
    drawRoundRect(
        color = if (accentEdge) palette.accent.copy(alpha = 0.52f) else palette.fg.copy(alpha = 0.12f),
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = max(1f, min(w, h) * 0.015f))
    )
}

internal fun DrawScope.drawPanel(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    fillColor: Color,
    borderColor: Color,
    corner: Float = min(w, h) * 0.14f
) {
    drawRoundRect(
        color = fillColor,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner)
    )
    drawRoundRect(
        color = borderColor,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(width = max(1.2f, min(w, h) * 0.016f))
    )
}

internal fun DrawScope.drawDialFace(
    cx: Float,
    cy: Float,
    radius: Float,
    palette: GaugePalette,
    chrome: Boolean = false,
    cream: Boolean = false,
    u: Float
) {
    val center = Offset(cx, cy)
    if (chrome) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFFDCE2EC),
                    Color(0xFF565E6B),
                    Color(0xFFF3F6FA),
                    Color(0xFF3E4552),
                    Color(0xFFDCE2EC)
                ),
                center = center
            ),
            radius = radius + u * 1.6f,
            center = center
        )
        drawCircle(
            color = Color(0xFF141820),
            radius = radius + u * 0.35f,
            center = center
        )
    } else {
        drawCircle(
            color = palette.fg.copy(alpha = 0.20f),
            radius = radius + u * 0.9f,
            center = center,
            style = Stroke(width = u * 0.55f)
        )
    }

    val faceTop = if (cream) Color(0xFFF6EFE0) else lerp(palette.bg, Color.White, if (palette.isLightBg) 0f else 0.05f)
    val faceBottom = if (cream) Color(0xFFE3D8C2) else lerp(palette.bg, Color.Black, 0.38f)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(faceTop, faceBottom),
            center = Offset(cx - radius * 0.16f, cy - radius * 0.18f),
            radius = radius * 1.18f
        ),
        radius = radius,
        center = center
    )

    // 3D Bombeli Safir Cam Yansıması
    drawArc(
        brush = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
            startY = cy - radius,
            endY = cy
        ),
        startAngle = 195f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(cx - radius * 0.92f, cy - radius * 0.92f),
        size = Size(radius * 1.84f, radius * 1.84f),
        style = Stroke(width = radius * 0.08f, cap = StrokeCap.Round)
    )

    drawCircle(
        color = if (cream) Color(0xFF7D6B52) else palette.fg.copy(alpha = 0.22f),
        radius = radius - u * 0.7f,
        center = center,
        style = Stroke(width = u * 0.32f)
    )
}

internal fun DrawScope.drawTickRing(
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    majorCount: Int,
    minorPerMajor: Int,
    fg: Color,
    redlineRatio: Float,
    u: Float,
    labels: Boolean = true,
    labelFamily: String = "sans-serif-condensed",
    labelSize: Float = u * 2.5f,
    labelFormatter: (Int) -> String = { it.toString() }
) {
    val totalMinor = majorCount * minorPerMajor
    for (i in 0..totalMinor) {
        val frac = i.toFloat() / totalMinor.toFloat()
        val angle = startAngle + sweepAngle * frac
        val rad = Math.toRadians(angle.toDouble())
        val isMajor = i % minorPerMajor == 0
        val inRed = frac >= redlineRatio - 0.001f
        val len = if (isMajor) u * 2.9f else u * 1.5f
        val stroke = if (isMajor) u * 0.50f else u * 0.24f
        val col = when {
            inRed && isMajor -> RL_RED
            inRed -> RL_RED.copy(alpha = 0.78f)
            isMajor -> fg
            else -> fg.copy(alpha = 0.52f)
        }
        val rOuter = radius - u * 0.7f
        val rInner = rOuter - len
        val p1 = Offset(cx + (rOuter * cos(rad)).toFloat(), cy + (rOuter * sin(rad)).toFloat())
        val p2 = Offset(cx + (rInner * cos(rad)).toFloat(), cy + (rInner * sin(rad)).toFloat())
        drawLine(col, p1, p2, strokeWidth = stroke, cap = StrokeCap.Round)

        if (labels && isMajor) {
            val idx = i / minorPerMajor
            val rText = radius - u * 5.6f
            val tx = cx + (rText * cos(rad)).toFloat()
            val ty = cy + (rText * sin(rad)).toFloat()
            gTextCenter(
                text = labelFormatter(idx),
                x = tx,
                y = ty,
                size = labelSize,
                color = if (inRed) RL_RED else fg,
                family = labelFamily,
                bold = true
            )
        }
    }
}

/**
 * 7f5f1215-e067-40e1-90fe-f07dce52c43e Tarzı Çok Katmanlı 3D Konik İbre + Metalik Göbek Kapağı
 */
internal fun DrawScope.drawNeedle(
    cx: Float,
    cy: Float,
    angleDeg: Float,
    length: Float,
    u: Float,
    color: Color = RL_RED,
    hubColor: Color = Color(0xFF1E232B),
    widthScale: Float = 1f
) {
    val rad = Math.toRadians(angleDeg.toDouble())
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val perpX = -sinA
    val perpY = cosA

    val tip = Offset(cx + length * cosA, cy + length * sinA)
    val tail = Offset(cx - length * 0.20f * cosA, cy - length * 0.20f * sinA)
    val baseHalfW = u * 0.92f * widthScale
    val tipHalfW = u * 0.22f * widthScale

    // 1. 3D Gölge Katmanı
    val shadowOff = Offset(u * 0.55f, u * 0.85f)
    val shadowPath = Path().apply {
        moveTo(tail.x + perpX * baseHalfW + shadowOff.x, tail.y + perpY * baseHalfW + shadowOff.y)
        lineTo(tip.x + perpX * tipHalfW + shadowOff.x, tip.y + perpY * tipHalfW + shadowOff.y)
        lineTo(tip.x - perpX * tipHalfW + shadowOff.x, tip.y - perpY * tipHalfW + shadowOff.y)
        lineTo(tail.x - perpX * baseHalfW + shadowOff.x, tail.y - perpY * baseHalfW + shadowOff.y)
        close()
    }
    drawPath(shadowPath, Color.Black.copy(alpha = 0.45f))

    // 2. İbre Glow / Halo Katmanı
    drawLine(
        color = color.copy(alpha = 0.24f),
        start = tail,
        end = tip,
        strokeWidth = u * 2.2f * widthScale,
        cap = StrokeCap.Round
    )

    // 3. Ana Konik 3D İbre Gövdesi
    val bladePath = Path().apply {
        moveTo(tail.x + perpX * baseHalfW, tail.y + perpY * baseHalfW)
        lineTo(tip.x + perpX * tipHalfW, tip.y + perpY * tipHalfW)
        lineTo(tip.x - perpX * tipHalfW, tip.y - perpY * tipHalfW)
        lineTo(tail.x - perpX * baseHalfW, tail.y - perpY * baseHalfW)
        close()
    }
    drawPath(bladePath, color)

    // 4. İbre Sırtı Fosforlu Parlama Çizgisi
    drawLine(
        color = Color.White.copy(alpha = 0.72f),
        start = Offset(cx - length * 0.06f * cosA, cy - length * 0.06f * sinA),
        end = Offset(cx + length * 0.90f * cosA, cy + length * 0.90f * sinA),
        strokeWidth = u * 0.28f * widthScale.coerceAtMost(1.6f),
        cap = StrokeCap.Round
    )

    // 5. 3D Metalik Merkez Göbek Kapağı
    val center = Offset(cx, cy)
    drawCircle(Color.Black.copy(alpha = 0.50f), u * 3.1f, center + Offset(u * 0.25f, u * 0.4f))
    drawCircle(Color(0xFF454E5E), u * 2.9f, center)
    drawCircle(hubColor, u * 2.3f, center)
    drawCircle(color, u * 0.95f, center)
    drawCircle(Color.White.copy(alpha = 0.45f), u * 0.35f, center - Offset(u * 0.3f, u * 0.3f))
}

internal fun DrawScope.drawNeedleDial(
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    ratio: Float,
    palette: GaugePalette,
    u: Float,
    needleColor: Color = RL_RED,
    redlineRatio: Float = 0.85f,
    majorCount: Int = 10,
    minorPerMajor: Int = 2,
    labels: Boolean = true,
    cream: Boolean = false,
    chrome: Boolean = false,
    labelFamily: String = "sans-serif-condensed",
    labelFormatter: (Int) -> String = { it.toString() }
) {
    drawDialFace(cx, cy, radius, palette, chrome = chrome, cream = cream, u = u)
    val redStart = startAngle + sweepAngle * redlineRatio
    val redSweep = sweepAngle * (1f - redlineRatio)
    val arcR = radius - u * 1.9f
    drawArc(
        color = RL_RED.copy(alpha = 0.36f),
        startAngle = redStart,
        sweepAngle = redSweep,
        useCenter = false,
        topLeft = Offset(cx - arcR, cy - arcR),
        size = Size(arcR * 2, arcR * 2),
        style = Stroke(width = u * 1.35f, cap = StrokeCap.Butt)
    )
    val fg = if (cream) Color(0xFF1B1916) else palette.fg
    drawTickRing(
        cx, cy, radius, startAngle, sweepAngle,
        majorCount, minorPerMajor, fg, redlineRatio, u,
        labels = labels, labelFamily = labelFamily,
        labelSize = max(u * 2.0f, radius * 0.11f),
        labelFormatter = labelFormatter
    )
    val angle = startAngle + sweepAngle * ratio.coerceIn(0f, 1f)
    drawNeedle(cx, cy, angle, radius - u * 2.4f, u, needleColor)
}

/* =====================================================================================
 *  DİJİTAL BARI, SEGMENT YAYI VE HIZ / VİTES PRİMİTİFLERİ
 * ===================================================================================== */
internal fun DrawScope.drawArcTrack(
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    width: Float,
    color: Color,
    cap: StrokeCap = StrokeCap.Butt
) {
    drawArc(
        color = color,
        startAngle = startAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = Offset(cx - radius, cy - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(width = width, cap = cap)
    )
}

internal fun DrawScope.drawArcSegment(
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    width: Float,
    color: Color,
    cap: StrokeCap = StrokeCap.Butt
) {
    if (abs(sweepAngle) < 0.3f) return
    drawArc(
        color = color,
        startAngle = startAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = Offset(cx - radius, cy - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(width = width, cap = cap)
    )
}

internal fun DrawScope.drawSegmentedArc(
    cx: Float,
    cy: Float,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    segments: Int,
    filledRatio: Float,
    width: Float,
    activeColor: Color,
    trackColor: Color,
    redlineRatio: Float = 0.85f,
    redColor: Color = RL_RED,
    peakRatio: Float = -1f,
    peakColor: Color = Color.White,
    gapDeg: Float = 1.3f,
    cap: StrokeCap = StrokeCap.Butt
) {
    val step = sweepAngle / segments
    val segSweep = (step - gapDeg).coerceAtLeast(0.5f)
    val filledCount = (filledRatio.coerceIn(0f, 1f) * segments).roundToInt()
    val peakIdx = if (peakRatio >= 0f) (peakRatio.coerceIn(0f, 1f) * (segments - 1)).roundToInt() else -1

    for (i in 0 until segments) {
        val frac = (i + 0.5f) / segments
        val a0 = startAngle + i * step
        val inRed = frac >= redlineRatio
        val col = when {
            i < filledCount && inRed -> redColor
            i < filledCount -> activeColor
            i == peakIdx && peakRatio > filledRatio -> peakColor
            inRed -> redColor.copy(alpha = 0.24f)
            else -> trackColor
        }
        drawArc(
            color = col,
            startAngle = a0,
            sweepAngle = segSweep,
            useCenter = false,
            topLeft = Offset(cx - radius, cy - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = width, cap = cap)
        )
    }
}

internal fun DrawScope.drawLinearBar(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    ratio: Float,
    activeColor: Color,
    trackColor: Color,
    redlineRatio: Float = 0.85f,
    redColor: Color = RL_RED,
    corner: Float = h * 0.25f,
    vertical: Boolean = false
) {
    drawRoundRect(
        color = trackColor,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(corner, corner)
    )
    val clamped = ratio.coerceIn(0f, 1f)
    val col = if (clamped >= redlineRatio) redColor else activeColor
    if (vertical) {
        val fh = h * clamped
        drawRoundRect(
            color = col,
            topLeft = Offset(x, y + (h - fh)),
            size = Size(w, fh),
            cornerRadius = CornerRadius(corner, corner)
        )
    } else {
        val fw = w * clamped
        drawRoundRect(
            color = col,
            topLeft = Offset(x, y),
            size = Size(fw, h),
            cornerRadius = CornerRadius(corner, corner)
        )
    }
}

internal enum class GearPodShape { ROUND, HEX, SQUARE, NONE }

/**
 * 3D Vites Podu — Quickshifter (QS) Vites Geçiş Pop + Shift Flaş Refleksi Dahil
 */
internal fun DrawScope.drawGearPod(
    cx: Float,
    cy: Float,
    size: Float,
    palette: GaugePalette,
    telemetry: UnifiedTelemetryState,
    isNeutral: Boolean,
    u: Float,
    family: String = "sans-serif-condensed",
    shape: GearPodShape = GearPodShape.HEX
) {
    val gearText = if (isNeutral) "N" else telemetry.gearDisplayString
    val shiftHot = telemetry.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW ||
        telemetry.shiftLightState == ShiftLightState.OVER_REV_LIMITER
    val qsActive = telemetry.isQuickshifterActive()
    val popScale = if (qsActive) 1.14f else 1.0f
    val r = (size * 0.5f) * popScale

    val borderCol = when {
        qsActive -> RL_CYAN
        isNeutral -> RL_GREEN
        shiftHot && telemetry.shiftFlashPhaseOn -> RL_RED
        else -> palette.accent
    }
    val textCol = when {
        qsActive -> RL_CYAN
        isNeutral -> RL_GREEN
        shiftHot && telemetry.shiftFlashPhaseOn -> RL_RED
        else -> palette.fg
    }
    val fillCol = when {
        qsActive -> RL_CYAN.copy(alpha = 0.22f)
        isNeutral -> RL_GREEN.copy(alpha = 0.16f)
        shiftHot && telemetry.shiftFlashPhaseOn -> RL_RED.copy(alpha = 0.24f)
        else -> palette.panel
    }

    when (shape) {
        GearPodShape.NONE -> Unit
        GearPodShape.ROUND -> {
            drawCircle(fillCol, r, Offset(cx, cy))
            drawCircle(borderCol, r, Offset(cx, cy), style = Stroke(width = u * 0.52f))
        }
        GearPodShape.SQUARE -> {
            drawRoundRect(
                fillCol,
                Offset(cx - r, cy - r),
                Size(r * 2, r * 2),
                CornerRadius(r * 0.26f, r * 0.26f)
            )
            drawRoundRect(
                borderCol,
                Offset(cx - r, cy - r),
                Size(r * 2, r * 2),
                CornerRadius(r * 0.26f, r * 0.26f),
                style = Stroke(width = u * 0.52f)
            )
        }
        GearPodShape.HEX -> {
            val path = Path()
            for (k in 0 until 6) {
                val a = Math.toRadians((60 * k - 30).toDouble())
                val px = cx + (r * cos(a)).toFloat()
                val py = cy + (r * sin(a)).toFloat()
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, fillCol)
            drawPath(path, borderCol, style = Stroke(width = u * 0.52f))
        }
    }

    gTextCenter(
        text = gearText,
        x = cx,
        y = cy,
        size = size * 0.74f * popScale,
        color = textCol,
        family = family,
        bold = true
    )

    if (qsActive) {
        val qsTag = if (telemetry.transmissionState == TransmissionEngagementState.UPSHIFT_IN_PROGRESS) "QS ▲" else "QS ▼"
        gText(
            text = qsTag,
            x = cx,
            y = cy - r - u * 0.9f,
            size = u * 1.45f,
            color = RL_CYAN,
            align = Paint.Align.CENTER,
            family = family,
            bold = true
        )
    }
}

/**
 * 7f5f1215-e067-40e1-90fe-f07dce52c43e Tarzı 3D Derinlikli & LCD Hayalet (888) Segmentli Hız Göstergesi
 */
internal fun DrawScope.drawSpeed(
    speedValue: Int,
    unit: String,
    x: Float,
    y: Float,
    digitSize: Float,
    fg: Color,
    muted: Color,
    family: String,
    align: Paint.Align = Paint.Align.CENTER,
    italic: Boolean = false
) {
    val text = speedValue.toString()

    // TFT ve LCD kadranlarda ince 3D derinlik gölgesi (hayalet "888" izi yoktur)
    gText(
        text = text,
        x = x + digitSize * 0.025f,
        y = y + digitSize * 0.032f,
        size = digitSize,
        color = Color.Black.copy(alpha = 0.35f),
        align = align,
        family = family,
        bold = true,
        italic = italic
    )

    gText(
        text = text,
        x = x,
        y = y,
        size = digitSize,
        color = fg,
        align = align,
        family = family,
        bold = true,
        italic = italic
    )

    val unitSize = (digitSize * 0.20f).coerceAtLeast(10f)
    when (align) {
        Paint.Align.CENTER -> {
            val p = textPaint
            p.textSize = digitSize
            p.typeface = resolveTypeface(family, true, italic)
            p.letterSpacing = 0f
            val halfW = p.measureText(text) * 0.5f
            val gap = digitSize * 0.08f
            gText(
                text = unit.uppercase(),
                x = x + halfW + gap,
                y = y - digitSize * 0.04f,
                size = unitSize,
                color = muted,
                align = Paint.Align.LEFT,
                family = family,
                bold = true,
                spacing = 0.08f
            )
        }
        Paint.Align.RIGHT -> gText(
            text = unit.uppercase(),
            x = x,
            y = y + unitSize * 1.18f,
            size = unitSize,
            color = muted,
            align = Paint.Align.RIGHT,
            family = family,
            bold = true,
            spacing = 0.10f
        )
        Paint.Align.LEFT -> {
            val p = textPaint
            p.textSize = digitSize
            p.typeface = resolveTypeface(family, true, italic)
            p.letterSpacing = 0f
            val fullW = p.measureText(text)
            gText(
                text = unit.uppercase(),
                x = x + fullW + digitSize * 0.08f,
                y = y - digitSize * 0.04f,
                size = unitSize,
                color = muted,
                align = Paint.Align.LEFT,
                family = family,
                bold = true,
                spacing = 0.08f
            )
        }
    }
}

/* =====================================================================================
 *  3 KADEMELİ SHIFT LED DİZİSİ (STAGE 1 -> STAGE 2 8Hz -> LIMITER 12Hz)
 * ===================================================================================== */
internal fun DrawScope.drawShiftLeds(
    spec: DeclarativeGaugeSpec,
    t: UnifiedTelemetryState,
    p: GaugePalette,
    cx: Float,
    y: Float,
    spanWidth: Float,
    u: Float,
    count: Int = 7
) {
    if (spec.shiftLedPattern == ShiftLedPattern.NONE_INTERNAL_ONLY) return
    val ratio = t.normalizedRpmRatio.toFloat().coerceIn(0f, 1.1f)
    val startRatio = 0.62f
    val activeFrac = ((ratio - startRatio) / (1f - startRatio)).coerceIn(0f, 1f)
    val step = spanWidth / (count - 1).coerceAtLeast(1)
    val x0 = cx - spanWidth * 0.5f
    val ledW = min(step * 0.68f, u * 3.8f)
    val ledH = u * 1.35f

    for (i in 0 until count) {
        val symFrac = if (spec.shiftLedPattern == ShiftLedPattern.CONVERGING_5_LEDS) {
            val distFromEdge = min(i, count - 1 - i).toFloat() / ((count - 1) / 2f).coerceAtLeast(1f)
            distFromEdge
        } else {
            i.toFloat() / (count - 1).coerceAtLeast(1)
        }
        val lit = activeFrac > symFrac && ratio > startRatio
        val flashOff = (t.shiftLightState == ShiftLightState.STAGE_2_SHIFT_NOW ||
            t.shiftLightState == ShiftLightState.OVER_REV_LIMITER) && !t.shiftFlashPhaseOn
        val col = when {
            !lit || flashOff -> p.track
            t.shiftLightState == ShiftLightState.OVER_REV_LIMITER -> RL_RED
            symFrac > 0.78f -> RL_RED
            symFrac > 0.45f -> p.stage1
            else -> RL_GREEN
        }
        val lx = x0 + i * step - ledW * 0.5f
        if (lit && !flashOff) {
            drawRoundRect(
                color = col.copy(alpha = 0.32f),
                topLeft = Offset(lx - u * 0.4f, y - ledH * 0.5f - u * 0.4f),
                size = Size(ledW + u * 0.8f, ledH + u * 0.8f),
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
 *  ALT TELEMETRİ & İKAZ LAMBALARI ŞERİDİ (GERÇEK REFLEKSLİ)
 * ===================================================================================== */
internal enum class RailStyle { TFT, LCD, CLASSIC }

internal fun DrawScope.drawStatusRail(
    ctx: GaugeContext,
    style: RailStyle = RailStyle.TFT
) {
    if (!ctx.showStatusRail) return
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val h = ctx.h
    val w = ctx.w
    val railH = when (style) {
        RailStyle.TFT -> h * 0.082f
        RailStyle.LCD -> h * 0.072f
        RailStyle.CLASSIC -> h * 0.088f
    }
    val top = h - railH

    when (style) {
        RailStyle.TFT -> {
            drawRect(
                color = lerp(p.bg, Color.Black, if (p.isLightBg) 0.10f else 0.42f),
                topLeft = Offset(0f, top),
                size = Size(w, railH)
            )
            drawLine(
                color = p.accent.copy(alpha = 0.45f),
                start = Offset(0f, top),
                end = Offset(w, top),
                strokeWidth = u * 0.25f
            )
        }
        RailStyle.LCD -> {
            drawLine(
                color = p.fg.copy(alpha = 0.25f),
                start = Offset(w * 0.03f, top),
                end = Offset(w * 0.97f, top),
                strokeWidth = u * 0.22f
            )
        }
        RailStyle.CLASSIC -> {
            drawRect(
                color = Color(0xFF0A0C10).copy(alpha = 0.88f),
                topLeft = Offset(0f, top),
                size = Size(w, railH)
            )
        }
    }

    val cy = top + railH * 0.52f

    // 1. Sol İkaz Lambaları: N, OIL (<450 RPM gerçek refleks), ABS (<5 km/h self-check + müdahale flaşı), TC (müdahale flaşı), QS
    val oilOn = t.isOilPressureWarningActive()
    val absOn = t.isAbsLampOn()
    val tcOn = t.isTcLampFlashing()
    val qsOn = t.isQuickshifterActive()

    val pills = listOf(
        Triple("N", ctx.isNeutral, RL_GREEN),
        Triple("OIL", oilOn, RL_RED),
        Triple("ABS", absOn, if (t.absInterventionActive) RL_RED else RL_AMBER),
        Triple("TC", tcOn, RL_AMBER),
        Triple("QS", qsOn, RL_CYAN)
    )
    var px = w * 0.025f
    val pillH = railH * 0.58f
    val pillW = u * 5.6f
    for ((label, active, activeCol) in pills) {
        val bgCol = if (active) activeCol.copy(alpha = 0.24f) else p.fg.copy(alpha = 0.05f)
        val borderCol = if (active) activeCol else p.fg.copy(alpha = 0.16f)
        val txtCol = if (active) activeCol else p.fg.copy(alpha = 0.30f)
        drawRoundRect(
            color = bgCol,
            topLeft = Offset(px, cy - pillH * 0.5f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(u * 0.8f, u * 0.8f)
        )
        drawRoundRect(
            color = borderCol,
            topLeft = Offset(px, cy - pillH * 0.5f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(u * 0.8f, u * 0.8f),
            style = Stroke(width = u * 0.24f)
        )
        gTextCenter(
            text = label,
            x = px + pillW * 0.5f,
            y = cy,
            size = pillH * 0.50f,
            color = txtCol,
            family = "sans-serif-condensed",
            bold = true
        )
        px += pillW + u * 0.9f
    }

    // 2. Orta: ODO / TRIP A / SEANS
    val odoStr = DistanceFormatter.numeric(ctx.odometerKm, ctx.useMph, 0)
    val tripStr = DistanceFormatter.numeric(ctx.tripKm, ctx.useMph, 1)
    val sesStr = DistanceFormatter.numeric(ctx.sessionKm, ctx.useMph, 1)
    val distUnit = DistanceFormatter.unit(ctx.useMph).uppercase()
    val midX = w * 0.52f
    val midText = if (ctx.wide) {
        "ODO $odoStr $distUnit   •   TRIP $tripStr   •   SES $sesStr"
    } else {
        "ODO $odoStr   •   T1 $tripStr"
    }
    gTextCenter(
        text = midText,
        x = midX,
        y = cy,
        size = railH * 0.35f,
        color = if (style == RailStyle.CLASSIC) Color(0xFFD6DCE5) else p.fg.copy(alpha = 0.88f),
        family = ctx.type.digits,
        bold = true
    )

    // 3. Sağ: Hararet (<65°C COLD mavi / >=105°C KIRMIZI flaş) + Yakıt Rezerv (<=15% kehribar / <=8% kırmızı flaş) + Saat
    val tempStr = formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)
    val fuelPct = (t.fuelLevelRatio * 100f).roundToInt()
    val clock = clusterClockText(ctx.clock24h)

    val tempCol = when {
        t.isOverheating() -> if (t.shiftFlashPhaseOn) RL_RED else Color.White
        t.isColdEngine() -> RL_CYAN
        style == RailStyle.CLASSIC -> Color(0xFFD6DCE5)
        else -> p.fg
    }
    val fuelCol = when {
        t.isCriticalFuel() -> if (t.shiftFlashPhaseOn) RL_RED else RL_AMBER
        t.isLowFuelReserve() -> RL_AMBER
        else -> p.accent
    }

    val tempLabel = when {
        t.isOverheating() -> "HIGH $tempStr"
        t.isColdEngine() -> "COLD $tempStr"
        else -> tempStr
    }

    gText(
        text = "$tempLabel   •   FUEL $fuelPct%   •   $clock",
        x = w * 0.975f,
        y = cy + railH * 0.13f,
        size = railH * 0.33f,
        color = if (t.isOverheating()) tempCol else if (t.isLowFuelReserve()) fuelCol else tempCol,
        align = Paint.Align.RIGHT,
        family = ctx.type.label,
        bold = true
    )
}

internal fun DrawScope.drawSubModeChip(
    ctx: GaugeContext,
    x: Float,
    y: Float,
    alignRight: Boolean = false,
    alignCenter: Boolean = false,
    small: Boolean = false
) {
    val p = ctx.palette
    val u = ctx.u
    val h = if (small) u * 3.8f else u * 4.8f
    val text = ctx.subMode.uppercase()
    val padX = u * 2.0f
    val w = max(u * 13f, text.length * h * 0.44f + padX * 2)
    val left = when {
        alignCenter -> x - w * 0.5f
        alignRight -> x - w
        else -> x
    }
    drawRoundRect(
        color = p.accent.copy(alpha = 0.16f),
        topLeft = Offset(left, y - h * 0.5f),
        size = Size(w, h),
        cornerRadius = CornerRadius(h * 0.3f, h * 0.3f)
    )
    drawRoundRect(
        color = p.accent,
        topLeft = Offset(left, y - h * 0.5f),
        size = Size(w, h),
        cornerRadius = CornerRadius(h * 0.3f, h * 0.3f),
        style = Stroke(width = u * 0.32f)
    )
    gTextCenter(
        text = text,
        x = left + w * 0.5f,
        y = y,
        size = h * 0.52f,
        color = p.fg,
        family = ctx.type.label,
        bold = true
    )
}

/* =====================================================================================
 *  MARKA AMBLEMİ VE VEKTÖR İKONLAR
 * ===================================================================================== */
internal fun DrawScope.drawBrandMark(
    spec: DeclarativeGaugeSpec,
    p: GaugePalette,
    cx: Float,
    cy: Float,
    size: Float,
    u: Float,
    tint: Color = p.accent
) {
    val r = size * 0.5f
    val c = Offset(cx, cy)
    when (spec.brand) {
        "BMW" -> {
            drawCircle(Color(0xFF1A1E24), r, c)
            drawArc(Color(0xFF0066B1), 0f, 90f, true, Offset(cx - r * 0.8f, cy - r * 0.8f), Size(r * 1.6f, r * 1.6f))
            drawArc(Color.White, 90f, 90f, true, Offset(cx - r * 0.8f, cy - r * 0.8f), Size(r * 1.6f, r * 1.6f))
            drawArc(Color(0xFF0066B1), 180f, 90f, true, Offset(cx - r * 0.8f, cy - r * 0.8f), Size(r * 1.6f, r * 1.6f))
            drawArc(Color.White, 270f, 90f, true, Offset(cx - r * 0.8f, cy - r * 0.8f), Size(r * 1.6f, r * 1.6f))
            drawCircle(p.fg, r, c, style = Stroke(width = u * 0.3f))
        }
        "Ducati", "Ferrari", "Lamborghini", "Bimota" -> {
            val shield = Path().apply {
                moveTo(cx - r * 0.85f, cy - r * 0.85f)
                lineTo(cx + r * 0.85f, cy - r * 0.85f)
                lineTo(cx + r * 0.65f, cy + r * 0.25f)
                lineTo(cx, cy + r * 0.95f)
                lineTo(cx - r * 0.65f, cy + r * 0.25f)
                close()
            }
            drawPath(shield, tint.copy(alpha = 0.25f))
            drawPath(shield, tint, style = Stroke(width = u * 0.4f))
            drawLine(Color.White.copy(alpha = 0.7f), Offset(cx - r * 0.5f, cy - r * 0.3f), Offset(cx + r * 0.5f, cy + r * 0.4f), u * 0.35f)
        }
        "Yamaha" -> {
            drawCircle(tint, r, c, style = Stroke(width = u * 0.38f))
            for (k in 0 until 3) {
                val a = Math.toRadians((120 * k - 90).toDouble())
                drawLine(
                    tint,
                    Offset(cx - (r * 0.75f * cos(a)).toFloat(), cy - (r * 0.75f * sin(a)).toFloat()),
                    Offset(cx + (r * 0.85f * cos(a)).toFloat(), cy + (r * 0.85f * sin(a)).toFloat()),
                    strokeWidth = u * 0.32f
                )
            }
        }
        "Honda" -> {
            val wing = Path().apply {
                moveTo(cx - r * 0.9f, cy + r * 0.5f)
                lineTo(cx - r * 0.2f, cy + r * 0.5f)
                lineTo(cx + r * 0.9f, cy - r * 0.6f)
                lineTo(cx + r * 0.1f, cy - r * 0.3f)
                lineTo(cx + r * 0.7f, cy - r * 0.1f)
                lineTo(cx - r * 0.1f, cy + r * 0.1f)
                close()
            }
            drawPath(wing, tint)
        }
        "Kawasaki" -> {
            val mark = Path().apply {
                moveTo(cx - r * 0.8f, cy - r * 0.8f)
                lineTo(cx - r * 0.25f, cy - r * 0.8f)
                lineTo(cx - r * 0.25f, cy + r * 0.8f)
                lineTo(cx - r * 0.8f, cy + r * 0.8f)
                close()
                moveTo(cx + r * 0.8f, cy - r * 0.8f)
                lineTo(cx - r * 0.15f, cy)
                lineTo(cx + r * 0.8f, cy + r * 0.8f)
            }
            drawPath(mark, tint, style = Stroke(width = u * 0.45f))
        }
        "KTM", "Husqvarna", "GasGas" -> {
            val slash = Path().apply {
                moveTo(cx - r * 0.9f, cy + r * 0.6f)
                lineTo(cx - r * 0.2f, cy - r * 0.6f)
                lineTo(cx + r * 0.9f, cy - r * 0.6f)
                lineTo(cx + r * 0.2f, cy + r * 0.6f)
                close()
            }
            drawPath(slash, tint.copy(alpha = 0.24f))
            drawPath(slash, tint, style = Stroke(width = u * 0.4f))
        }
        "Suzuki" -> {
            val s = Path().apply {
                moveTo(cx + r * 0.7f, cy - r * 0.75f)
                lineTo(cx - r * 0.7f, cy - r * 0.15f)
                lineTo(cx + r * 0.7f, cy + r * 0.15f)
                lineTo(cx - r * 0.7f, cy + r * 0.75f)
            }
            drawPath(s, tint, style = Stroke(width = u * 0.55f, cap = StrokeCap.Square))
        }
        "Harley-Davidson" -> {
            val bar = r * 1.15f
            val shield = Path().apply {
                moveTo(cx - r * 0.75f, cy - r * 0.75f)
                lineTo(cx + r * 0.75f, cy - r * 0.75f)
                lineTo(cx + r * 0.75f, cy + r * 0.25f)
                lineTo(cx, cy + r * 0.85f)
                lineTo(cx - r * 0.75f, cy + r * 0.25f)
                close()
            }
            drawPath(shield, tint, style = Stroke(width = u * 0.42f))
            drawRect(tint, Offset(cx - bar, cy - r * 0.22f), Size(bar * 2, r * 0.44f))
        }
        else -> {
            drawCircle(tint.copy(alpha = 0.2f), r, c)
            drawCircle(tint, r, c, style = Stroke(width = u * 0.38f))
            gTextCenter(
                text = spec.brand.take(2).uppercase(),
                x = cx,
                y = cy,
                size = r * 0.95f,
                color = tint,
                family = "sans-serif-condensed",
                bold = true
            )
        }
    }
}

/* =====================================================================================
 *  YARDIMCI BİLEŞENLER: EĞİM YAYI, PUSULA, YAKIT/HARARET VE FORMATLAYICILAR
 * ===================================================================================== */
internal fun DrawScope.drawLeanArc(
    cx: Float,
    cy: Float,
    radius: Float,
    leanDeg: Double,
    accent: Color,
    track: Color,
    u: Float
) {
    drawArc(
        color = track,
        startAngle = 210f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(cx - radius, cy - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(width = u * 1.2f, cap = StrokeCap.Round)
    )
    val clamped = leanDeg.coerceIn(-60.0, 60.0).toFloat()
    drawArc(
        color = accent,
        startAngle = 270f,
        sweepAngle = clamped,
        useCenter = false,
        topLeft = Offset(cx - radius, cy - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(width = u * 1.4f, cap = StrokeCap.Round)
    )
    val rad = Math.toRadians((270.0 + clamped))
    val dot = Offset(cx + (radius * cos(rad)).toFloat(), cy + (radius * sin(rad)).toFloat())
    drawCircle(Color.White, u * 1.1f, dot)
}

internal fun DrawScope.drawTemperatureAndFuel(
    ctx: GaugeContext,
    x: Float,
    y: Float,
    width: Float,
    compact: Boolean = false
) {
    val p = ctx.palette
    val t = ctx.telemetry
    val u = ctx.u
    val barH = if (compact) u * 1.2f else u * 1.6f
    val labelSize = if (compact) u * 1.55f else u * 1.85f

    val fuelColor = when {
        t.isCriticalFuel() -> if (t.shiftFlashPhaseOn) RL_RED else RL_AMBER
        t.isLowFuelReserve() -> RL_AMBER
        else -> p.accent
    }
    val fuelLabel = if (t.isLowFuelReserve()) {
        "LOW FUEL  ${(t.fuelLevelRatio * 100).roundToInt()}%"
    } else {
        "FUEL  ${(t.fuelLevelRatio * 100).roundToInt()}%"
    }

    gText(
        text = fuelLabel,
        x = x,
        y = y,
        size = labelSize,
        color = if (t.isLowFuelReserve()) fuelColor else p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.08f
    )
    drawLinearBar(
        x = x,
        y = y + u * 0.9f,
        w = width,
        h = barH,
        ratio = t.fuelLevelRatio,
        activeColor = fuelColor,
        trackColor = p.track,
        redlineRatio = 1.05f,
        redColor = RL_RED
    )

    val tempY = y + (if (compact) u * 4.4f else u * 5.6f)
    val tempNorm = ((t.coolantTempCelsius - 40.0) / 80.0).toFloat().coerceIn(0f, 1f)
    val tempCol = when {
        t.isOverheating() -> if (t.shiftFlashPhaseOn) RL_RED else Color.White
        t.isColdEngine() -> RL_CYAN
        else -> p.accent
    }
    val tempPrefix = when {
        t.isOverheating() -> "HIGH TEMP"
        t.isColdEngine() -> "COLD"
        else -> "TEMP"
    }
    gText(
        text = "$tempPrefix  ${formatTemp(t.coolantTempCelsius, ctx.useFahrenheit)}",
        x = x,
        y = tempY,
        size = labelSize,
        color = if (t.isOverheating() || t.isColdEngine()) tempCol else p.muted,
        align = Paint.Align.LEFT,
        family = ctx.type.label,
        bold = true,
        spacing = 0.08f
    )
    drawLinearBar(
        x = x,
        y = tempY + u * 0.9f,
        w = width,
        h = barH,
        ratio = tempNorm,
        activeColor = tempCol,
        trackColor = p.track,
        redlineRatio = 0.82f,
        redColor = RL_RED
    )
}

internal fun DrawScope.drawCompassStrip(
    ctx: GaugeContext,
    y: Float,
    height: Float
) {
    val p = ctx.palette
    val u = ctx.u
    val cx = ctx.w * 0.5f
    val w = ctx.w * 0.64f
    val left = cx - w * 0.5f
    drawRoundRect(
        color = p.panel,
        topLeft = Offset(left, y),
        size = Size(w, height),
        cornerRadius = CornerRadius(u * 0.9f, u * 0.9f)
    )
    val marks = listOf("W", "300", "330", "N", "030", "060", "E")
    val step = w / (marks.size + 1)
    marks.forEachIndexed { idx, m ->
        val mx = left + (idx + 1) * step
        val isCard = m.length == 1
        gTextCenter(
            text = m,
            x = mx,
            y = y + height * 0.5f,
            size = if (isCard) height * 0.52f else height * 0.36f,
            color = if (m == "N") p.accent else if (isCard) p.fg else p.muted,
            family = ctx.type.label,
            bold = true
        )
    }
    val tri = Path().apply {
        moveTo(cx, y + u * 0.9f)
        lineTo(cx - u * 0.8f, y)
        lineTo(cx + u * 0.8f, y)
        close()
    }
    drawPath(tri, p.accent)
}

internal fun skinVariant(skinId: String, modulo: Int): Int =
    (abs(skinId.hashCode()) % modulo.coerceAtLeast(1))

internal fun skinJitter(skinId: String, salt: Int): Float {
    val h = abs((skinId.hashCode() * 31) xor (salt * 1103515245))
    return ((h % 1000) / 1000f) - 0.5f
}

internal fun polar(cx: Float, cy: Float, r: Float, angleDeg: Float): Offset {
    val rad = Math.toRadians(angleDeg.toDouble())
    return Offset(cx + (r * cos(rad)).toFloat(), cy + (r * sin(rad)).toFloat())
}

internal fun formatTemp(tempC: Double, useFahrenheit: Boolean): String {
    return if (useFahrenheit) {
        "${(tempC * 9.0 / 5.0 + 32.0).roundToInt()}°F"
    } else {
        "${tempC.roundToInt()}°C"
    }
}

internal fun clusterClockText(clock24h: Boolean): String {
    val cal = Calendar.getInstance()
    val minute = cal.get(Calendar.MINUTE)
    return if (clock24h) {
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        String.format(Locale.US, "%02d:%02d", hour, minute)
    } else {
        val hour12 = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val amPm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }
}

internal fun GaugeContext.formatOdometer(): String =
    DistanceFormatter.format(odometerKm, useMph, decimals = 0)

internal fun GaugeContext.formatTrip(): String =
    DistanceFormatter.format(tripKm, useMph, decimals = 1)

internal fun GaugeContext.formatTripB(): String =
    DistanceFormatter.format(tripBKm, useMph, decimals = 1)

internal fun GaugeContext.formatSession(): String =
    DistanceFormatter.format(sessionKm, useMph, decimals = 1)

internal fun GaugeContext.formatRange(): String =
    DistanceFormatter.format(computedRangeKm, useMph, decimals = 0)

internal fun GaugeContext.formatAvgSpeed(): String {
    val v = if (useMph) avgSpeedKmh * 0.621371 else avgSpeedKmh
    return "${v.roundToInt()} $speedUnit"
}

internal fun GaugeContext.formatPeakSpeed(): String {
    val v = if (useMph) peakSpeedKmh * 0.621371 else peakSpeedKmh
    return "${v.roundToInt()} $speedUnit"
}

internal fun GaugeContext.formatInstantFuel(): String =
    formatFuelConsumptionValue(instantFuelL100Km, fuelUnitCode)

internal fun GaugeContext.formatAvgFuel(): String =
    formatFuelConsumptionValue(avgFuelL100Km, fuelUnitCode)

internal fun GaugeContext.formatBest0to60(): String =
    if (best0to60Sec > 0.01) String.format(Locale.US, "%.2fs", best0to60Sec) else "--.--s"

internal fun GaugeContext.formatBest0to100(): String =
    if (best0to100Sec > 0.01) String.format(Locale.US, "%.2fs", best0to100Sec) else "--.--s"

internal fun GaugeContext.formatRideTime(): String {
    val totalSec = rideTimeSeconds.roundToInt().coerceAtLeast(0)
    val hrs = totalSec / 3600
    val mins = (totalSec % 3600) / 60
    val secs = totalSec % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

internal fun GaugeContext.formatBattery(): String {
    // VehicleSystemsModel voltajı besler; eski kayıtlar/önizlemeler için
    // alan 0 ise devir tabanlı güvenli varsayılana düşeriz.
    val measured = telemetry.batteryVoltage
    val v = if (measured.isFinite() && measured > 1.0) {
        measured
    } else if (telemetry.actualEngineRpm > 1800.0) {
        14.2
    } else {
        12.6
    }
    return String.format(Locale.US, "%.1fV", v)
}

/** Motor çalışırken 12.4 V altı: alternatör devreye girmemiş veya şarj arızalı. */
internal fun UnifiedTelemetryState.isLowBatteryVoltage(): Boolean =
    VehicleSystemsModel.isLowCharge(actualEngineRpm, batteryVoltage)

/** Rölantide 0.85 bar altı: yağ basıncı uyarısı. Sıfır bar da uyarıdır. */
internal fun UnifiedTelemetryState.isLowOilPressure(): Boolean =
    VehicleSystemsModel.isLowOilPressure(actualEngineRpm, oilPressureBar)

internal val GaugeContext.gearText: String
    get() = if (isNeutral) "N" else telemetry.gearDisplayString

internal fun DrawScope.drawGearBadge(
    gear: String,
    isNeutral: Boolean,
    x: Float,
    y: Float,
    size: Float,
    accent: Color,
    fg: Color,
    family: String = "sans-serif-condensed"
) {
    val col = if (isNeutral) RL_GREEN else accent
    // 3D derinlik gölgesi
    gTextCenter(gear, x + size * 0.03f, y + size * 0.035f, size, Color.Black.copy(alpha = 0.38f), family = family, bold = true)
    gTextCenter(gear, x, y, size, col, family = family, bold = true)
    gText(
        "GEAR",
        x,
        y + size * 0.56f,
        size * 0.16f,
        fg.copy(alpha = 0.58f),
        Paint.Align.CENTER,
        family,
        true,
        spacing = 0.16f
    )
}

internal fun formatFuelConsumptionValue(lPer100Km: Double, unitCode: String): String {
    val safeL = lPer100Km.coerceIn(0.8, 35.0)
    return when (unitCode.lowercase(Locale.US)) {
        "kml" -> String.format(Locale.US, "%.1f km/L", 100.0 / safeL)
        "mpg_us" -> String.format(Locale.US, "%.1f MPG", 235.215 / safeL)
        "mpg_uk" -> String.format(Locale.US, "%.1f MPG", 282.481 / safeL)
        else -> String.format(Locale.US, "%.1f L/100", safeL)
    }
}
