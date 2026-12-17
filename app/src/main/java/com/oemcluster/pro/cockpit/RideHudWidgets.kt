package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.domain.ShiftLightState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val IceBlue = Color(0xFF38BDF8)

/**
 * 120 Hz sıfır recomposition üst shift-light ve soğuk motor sanal redline şeridi.
 * Durum yalnızca `Canvas` içinde [state] lambda'sı ile okunur.
 */
@Composable
fun ShiftColdRedlineStrip(
    state: () -> ShiftLightBarState,
    scheme: TftColorScheme,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .background(scheme.bg)
    ) {
        val s = state()
        val padX = 12.dp.toPx()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val n = 44
        val gap = 2.5.dp.toPx()
        val segW = (usableW - gap * (n - 1)) / n
        val topY = 2.dp.toPx()
        val segH = (size.height - 4.dp.toPx()).coerceAtLeast(2f)

        for (i in 0 until n) {
            val k = i / (n - 1f)
            val left = padX + i * (segW + gap)
            val inColdBand = s.isColdEngine && k >= s.coldRedlineNorm && k < s.realRedlineNorm
            val isLit = k <= s.rpmNorm
            val baseCol = when {
                k >= s.realRedlineNorm -> scheme.red
                inColdBand -> IceBlue
                k >= 0.65f -> scheme.amber
                else -> scheme.dimInk.copy(alpha = 0.45f)
            }
            val color = when {
                isLit -> baseCol
                inColdBand -> IceBlue.copy(alpha = 0.28f)
                k >= s.realRedlineNorm -> scheme.red.copy(alpha = 0.20f)
                else -> scheme.line.copy(alpha = 0.35f)
            }
            drawRect(color, Offset(left, topY), Size(segW, segH))
        }

        if (s.flashOn) {
            val flashCol = if (s.stage == ShiftLightState.OVER_REV_LIMITER) scheme.red else scheme.amber
            drawRect(flashCol, Offset.Zero, Size(size.width, 3.dp.toPx()))
        }
    }
}

/**
 * Kompakt G-G tutunma dairesi + anlık yatış yayı (`L/R°`).
 * Değerler yalnızca çizim sırasında okunur (sıfır recomposition).
 */
@Composable
fun CompactLeanGGWidget(
    leanDeg: () -> Float,
    latG: () -> Float,
    lonG: () -> Float,
    scheme: TftColorScheme,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(width = 88.dp, height = 42.dp)) {
        // Sol: 1.0 G referans dairesi ve canlı nokta
        val r = size.height * 0.40f
        val gc = Offset(r + 4.dp.toPx(), size.height * 0.5f)
        drawCircle(scheme.line, r, gc, style = Stroke(1.dp.toPx()))
        drawLine(scheme.line.copy(alpha = 0.7f), Offset(gc.x - r, gc.y), Offset(gc.x + r, gc.y), 1f)
        drawLine(scheme.line.copy(alpha = 0.7f), Offset(gc.x, gc.y - r), Offset(gc.x, gc.y + r), 1f)
        val gx = (latG().coerceIn(-1.2f, 1.2f) / 1.2f) * r
        val gy = (-lonG().coerceIn(-1.2f, 1.2f) / 1.2f) * r
        drawCircle(scheme.cyan, 3.dp.toPx(), Offset(gc.x + gx, gc.y + gy))

        // Sağ: kompakt yatış yayı (-55..+55°)
        val ac = Offset(size.width - r - 4.dp.toPx(), size.height * 0.78f)
        val ar = r * 1.15f
        drawArc(
            scheme.line, startAngle = 200f, sweepAngle = 140f, useCenter = false,
            topLeft = Offset(ac.x - ar, ac.y - ar), size = Size(ar * 2f, ar * 2f),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
        )
        val lean = leanDeg().coerceIn(-55f, 55f)
        val rad = (-90f + lean) * PI.toFloat() / 180f
        val tip = Offset(ac.x + cos(rad) * ar, ac.y + sin(rad) * ar)
        drawLine(scheme.accent, ac, tip, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(scheme.accent, 2.5.dp.toPx(), tip)
    }
}

@Composable
fun TurnArrowGlyph(direction: TurnDirection, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(26.dp)) {
        val w = size.width
        val h = size.height
        val p = Path()
        when (direction) {
            TurnDirection.LEFT, TurnDirection.SHARP_LEFT -> {
                p.moveTo(w, h * 0.38f); p.lineTo(w * 0.42f, h * 0.38f); p.lineTo(w * 0.42f, h * 0.16f)
                p.lineTo(0f, h * 0.5f); p.lineTo(w * 0.42f, h * 0.84f); p.lineTo(w * 0.42f, h * 0.62f)
                p.lineTo(w, h * 0.62f); p.close()
            }
            TurnDirection.STRAIGHT, TurnDirection.ARRIVED -> {
                p.moveTo(w * 0.38f, h); p.lineTo(w * 0.38f, h * 0.42f); p.lineTo(w * 0.16f, h * 0.42f)
                p.lineTo(w * 0.5f, 0f); p.lineTo(w * 0.84f, h * 0.42f); p.lineTo(w * 0.62f, h * 0.42f)
                p.lineTo(w * 0.62f, h); p.close()
            }
            else -> {
                p.moveTo(0f, h * 0.38f); p.lineTo(w * 0.58f, h * 0.38f); p.lineTo(w * 0.58f, h * 0.16f)
                p.lineTo(w, h * 0.5f); p.lineTo(w * 0.58f, h * 0.84f); p.lineTo(w * 0.58f, h * 0.62f)
                p.lineTo(0f, h * 0.62f); p.close()
            }
        }
        drawPath(p, color)
    }
}

/**
 * Alt minimalist şerit: sol tarafta tek satır Turn-by-Turn / GPX Kör Viraj Radarı,
 * ortada kompakt Yatış + G-G, sağda ise 307+ OEM kadran hızlı seçicisi.
 */
@Composable
fun MinimalRideDock(
    banner: BannerDisplay,
    leanDeg: () -> Float,
    latG: () -> Float,
    lonG: () -> Float,
    gaugeTitle: String,
    subModeLabel: String,
    onPrevGauge: () -> Unit,
    onNextGauge: () -> Unit,
    onOpenPicker: () -> Unit,
    telemetryOpen: Boolean = false,
    onToggleTelemetry: (() -> Unit)? = null,
    hasGpxRoute: Boolean = false,
    onGpxAction: (() -> Unit)? = null,
    scheme: TftColorScheme,
) {
    Column(modifier = Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(scheme.panelRaised, scheme.panel)))) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(scheme.line, scheme.accent.copy(alpha = 0.5f), scheme.line))))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .then(
                        if (onGpxAction != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = if (hasGpxRoute) "GPX rotasını kapat" else "GPX rotası yükle",
                                onClick = onGpxAction,
                            )
                        } else Modifier,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(if (banner.isAlert) scheme.amber.copy(alpha = 0.14f) else scheme.bg, CutCornerShape(4.dp))
                        .border(1.dp, if (banner.isAlert) scheme.amber else scheme.line, CutCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    TurnArrowGlyph(
                        direction = banner.direction,
                        color = if (banner.isAlert) scheme.amber else scheme.ink,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = banner.primaryText,
                        style = CockpitTokens.phaseStatus,
                        color = if (banner.isAlert) scheme.amber else scheme.ink,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = banner.secondaryText,
                        style = CockpitTokens.monoMicro,
                        color = scheme.dimInk,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (onGpxAction != null) {
                    Box(
                        modifier = Modifier
                            .height(26.dp)
                            .background(if (hasGpxRoute) scheme.cyan.copy(alpha = 0.16f) else scheme.bg, CutCornerShape(3.dp))
                            .border(1.dp, if (hasGpxRoute) scheme.cyan else scheme.line, CutCornerShape(3.dp))
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (hasGpxRoute) "GPX ×" else "GPX",
                            style = CockpitTokens.monoMicro,
                            color = if (hasGpxRoute) scheme.cyan else scheme.dimInk,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            CompactLeanGGWidget(leanDeg = leanDeg, latG = latG, lonG = lonG, scheme = scheme)

            if (onToggleTelemetry != null) {
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(if (telemetryOpen) scheme.cyan.copy(alpha = 0.18f) else scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, if (telemetryOpen) scheme.cyan else scheme.line, CutCornerShape(4.dp))
                        .clickable(role = Role.Button, onClickLabel = "Canlı Telemetri HUD", onClick = onToggleTelemetry)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (telemetryOpen) "TELEMETRİ ●" else "TELEMETRİ",
                        style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.Bold),
                        color = if (telemetryOpen) scheme.cyan else scheme.ink,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            val pillShape = CutCornerShape(topStart = 4.dp, bottomEnd = 4.dp)
            Row(
                modifier = Modifier
                    .height(56.dp)
                    .background(scheme.panelRaised, pillShape)
                    .border(1.dp, scheme.line, pillShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 56.dp)
                        .clickable(role = Role.Button, onClickLabel = "Önceki kadran", onClick = onPrevGauge),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("‹", style = CockpitTokens.stripLabel, color = scheme.dimInk, maxLines = 1)
                }
                Box(Modifier.width(1.dp).height(30.dp).background(scheme.line))
                Column(
                    modifier = Modifier
                        .height(56.dp)
                        .clickable(role = Role.Button, onClickLabel = "Kadran seç", onClick = onOpenPicker)
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = gaugeTitle,
                        style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.ink,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = subModeLabel,
                        style = CockpitTokens.monoMicro.copy(fontSize = 10.sp),
                        color = scheme.accent,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Box(Modifier.width(1.dp).height(30.dp).background(scheme.line))
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 56.dp)
                        .clickable(role = Role.Button, onClickLabel = "Sonraki kadran", onClick = onNextGauge),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("›", style = CockpitTokens.stripLabel, color = scheme.dimInk, maxLines = 1)
                }
            }
        }
    }
}

/** Replay aktifken alt çubuk yerine açılan temiz medya scrub barı. */
@Composable
fun ReplayScrubBar(
    state: ReplayBarState,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onStop: () -> Unit,
    scheme: TftColorScheme,
) {
    Column(modifier = Modifier.fillMaxWidth().background(scheme.panel)) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(scheme.accent))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.accent, CutCornerShape(4.dp))
                    .clickable(role = Role.Button, onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (state.playing) "❚❚" else "▶", style = CockpitTokens.railLabel, color = scheme.accent)
            }
            Text(state.elapsedText, style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1, softWrap = false)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { offset -> onSeek((offset.x / size.width).coerceIn(0f, 1f)) }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            onSeek((change.position.x / size.width).coerceIn(0f, 1f))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
                    drawRect(scheme.line, Offset.Zero, size)
                    drawRect(scheme.accent, Offset.Zero, Size(size.width * state.progress.coerceIn(0f, 1f), size.height))
                }
            }
            Text(state.totalText, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1, softWrap = false)
            Box(
                modifier = Modifier
                    .height(56.dp)
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .clickable(role = Role.Button, onClick = onCycleSpeed)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("${state.speedMultiplier.roundToInt()}x", style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
            }
            Box(
                modifier = Modifier
                    .height(56.dp)
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.red, CutCornerShape(4.dp))
                    .clickable(role = Role.Button, onClick = onStop)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("KAPAT", style = CockpitTokens.monoMicro, color = scheme.red, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Tam ekran yüksek kontrastlı kaza geri sayımı ve Acil Durum (ICE) kartı. */
@Composable
fun CrashIceOverlay(
    state: CrashCountdownState,
    ice: IceCardData,
    onCancel: () -> Unit,
    onDismissIce: () -> Unit,
) {
    when (state) {
        CrashCountdownState.Idle -> Unit
        is CrashCountdownState.CountingDown -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1A0407))
                    .padding(24.dp)
                    .semantics { contentDescription = "Kaza algılandı. İyiyim düğmesiyle iptal edin." },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("DEVRİLME / KAZA ALGILANDI", style = CockpitTokens.stripLabel, color = Color(0xFFFFB020), maxLines = 1)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = state.secondsLeft.toString(),
                    style = CockpitTokens.speedHero.copy(fontSize = 96.sp, fontFeatureSettings = "tnum"),
                    color = Color.White,
                    maxLines = 1,
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(84.dp)
                        .background(Color(0xFF16E07B), CutCornerShape(8.dp))
                        .clickable(role = Role.Button, onClick = onCancel),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "İYİYİM — İPTAL ET",
                        style = CockpitTokens.stripLabel.copy(fontSize = 24.sp),
                        color = Color(0xFF07090C),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        CrashCountdownState.IceActive -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF4F7FA))
                    .padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("ACİL DURUM KARTI · ICE", style = CockpitTokens.stripLabel, color = Color(0xFFB3121F), maxLines = 1)
                        Text(ice.riderName, style = CockpitTokens.navDistance, color = Color(0xFF0D1117), maxLines = 1)
                    }
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFB3121F), CutCornerShape(6.dp))
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(ice.bloodType, style = CockpitTokens.navDistance, color = Color.White, maxLines = 1)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ALERJİ / NOT: ${ice.allergies}", style = CockpitTokens.body, color = Color(0xFF0D1117))
                    Text("ACİL İLETİŞİM 1: ${ice.emergencyPhone1}", style = CockpitTokens.phaseStatus, color = Color(0xFF0D1117))
                    if (ice.emergencyPhone2.isNotBlank()) {
                        Text("ACİL İLETİŞİM 2: ${ice.emergencyPhone2}", style = CockpitTokens.phaseStatus, color = Color(0xFF0D1117))
                    }
                    Text("SON GPS: ${ice.lastGpsCoords}", style = CockpitTokens.monoMicro, color = Color(0xFF414C57))
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .height(56.dp)
                        .background(Color(0xFF0D1117), CutCornerShape(4.dp))
                        .clickable(role = Role.Button, onClick = onDismissIce)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("KARTI KAPAT", style = CockpitTokens.stripLabel, color = Color.White, maxLines = 1)
                }
            }
        }
    }
}
