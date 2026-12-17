package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.runtime.SimulationController
import kotlin.math.roundToInt

@Composable
internal fun ThrottleBrakePanel(
    palette: TftColorScheme,
    throttlePct: Float,
    brakePct: Float,
    onThrottleDrag: (Float, Boolean) -> Unit,
    onBrakeDrag: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("GAZ & FREN KOLU (SÜRÜKLE)", style = CockpitTokens.sideLabel, color = palette.dimInk)
        InteractiveSpringBar(
            label = "GAZ KELEBEĞİ",
            valuePct = throttlePct,
            fillColor = if (throttlePct > 0.88f) palette.red else palette.green,
            palette = palette,
            onDrag = { pct, holding -> onThrottleDrag(pct, holding) },
        )
        InteractiveSpringBar(
            label = "ÖN / ARKA FREN",
            valuePct = brakePct,
            fillColor = palette.amber,
            palette = palette,
            onDrag = { pct, holding -> onBrakeDrag(if (holding) pct else 0f) },
        )
    }
}

@Composable
private fun InteractiveSpringBar(
    label: String,
    valuePct: Float,
    fillColor: Color,
    palette: TftColorScheme,
    onDrag: (Float, Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = CockpitTokens.monoMicro, color = palette.ink)
            Text("%${(valuePct * 100f).roundToInt()}", style = CockpitTokens.monoMicro, color = fillColor)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(palette.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onDrag(ratio, true)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            onDrag((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f), true)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            onDrag((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f), true)
                        },
                        onDragEnd = { onDrag(0f, false) },
                        onDragCancel = { onDrag(0f, false) },
                    )
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 4.dp)) {
                val segs = 20
                val gap = 3.dp.toPx()
                val segW = ((size.width - gap * (segs - 1)) / segs).coerceAtLeast(2f)
                val litCount = (valuePct.coerceIn(0f, 1f) * segs).roundToInt()
                for (i in 0 until segs) {
                    val frac = (i + 1f) / segs
                    val x = i * (segW + gap)
                    val segColor = when {
                        i >= litCount -> palette.panelRaised
                        fillColor == palette.amber -> if (frac > 0.75f) palette.red else palette.amber
                        frac > 0.85f -> palette.red
                        frac > 0.65f -> palette.amber
                        else -> palette.green
                    }
                    drawRect(color = segColor, topLeft = Offset(x, 0f), size = Size(segW, size.height))
                }
            }
        }
    }
}

@Composable
internal fun QuickShifterPanel(
    palette: TftColorScheme,
    simulation: SimulationController,
    maxGear: Int,
    haptics: TftHaptics?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShifterButton("−", Modifier.weight(1f), palette) {
            haptics?.play(HapticEvent.GEAR_SHIFT)
            simulation.shiftDown()
        }
        ShifterButton(
            text = if (simulation.gear == 0) "N" else "V${simulation.gear} → N",
            modifier = Modifier.weight(1.1f),
            palette = palette,
            highlighted = simulation.gear == 0,
        ) {
            haptics?.play(HapticEvent.GEAR_SHIFT)
            simulation.selectGear(0)
        }
        ShifterButton("+", Modifier.weight(1f), palette) {
            if (simulation.gear < maxGear) {
                haptics?.play(HapticEvent.GEAR_SHIFT)
                simulation.shiftUp()
            }
        }
        ShifterButton(
            text = if (simulation.clutchIn) "DEB. ÇEKİLİ" else "DEBRİYAJ",
            modifier = Modifier.weight(1.2f),
            palette = palette,
            highlighted = simulation.clutchIn,
        ) {
            haptics?.play(HapticEvent.KEY_CLICK)
            simulation.clutchIn = !simulation.clutchIn
            simulation.start()
        }
    }
}

@Composable
private fun ShifterButton(
    text: String,
    modifier: Modifier,
    palette: TftColorScheme,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = CutCornerShape(4.dp)
    Box(
        modifier = modifier
            .height(64.dp)
            .background(
                brush = if (highlighted) {
                    Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.28f), palette.accent.copy(alpha = 0.10f)))
                } else {
                    Brush.verticalGradient(listOf(palette.panelRaised, palette.bg))
                },
                shape = shape,
            )
            .border(
                1.dp,
                if (highlighted) palette.accent else palette.line,
                shape,
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = CockpitTokens.stripLabel,
            color = if (highlighted) palette.accent else palette.ink,
        )
    }
}

@Composable
internal fun DynamicsSliderPanel(
    palette: TftColorScheme,
    simulation: SimulationController,
    stoppieDeg: Float,
    onStoppieChange: (Float) -> Unit,
    haptics: TftHaptics?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("YATIŞ / WHEELIE / STOPPIE", style = CockpitTokens.sideLabel, color = palette.dimInk)
            Box(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .border(1.dp, palette.line, RoundedCornerShape(2.dp))
                    .clickable {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        simulation.setLean(0f)
                        simulation.setWheelie(0f)
                        onStoppieChange(0f)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text("0° SIFIRLA", style = CockpitTokens.monoMicro, color = palette.ink)
            }
        }
        DragAxisTrack(
            label = "YATIŞ (-55°..+55°)",
            valueText = "${simulation.leanDeg.roundToInt()}°",
            normalized = (simulation.leanDeg + 55f) / 110f,
            color = palette.accent,
            palette = palette,
            onRatio = { simulation.setLean((it * 110f) - 55f) },
        )
        DragAxisTrack(
            label = "WHEELIE (0°..45°)",
            valueText = "${simulation.wheelieDeg.roundToInt()}°",
            normalized = simulation.wheelieDeg / 45f,
            color = palette.amber,
            palette = palette,
            onRatio = { simulation.setWheelie(it * 45f) },
        )
        DragAxisTrack(
            label = "STOPPIE (0°..25°)",
            valueText = "${stoppieDeg.roundToInt()}°",
            normalized = stoppieDeg / 25f,
            color = palette.red,
            palette = palette,
            onRatio = { onStoppieChange(it * 25f) },
        )
    }
}

@Composable
private fun DragAxisTrack(
    label: String,
    valueText: String,
    normalized: Float,
    color: Color,
    palette: TftColorScheme,
    onRatio: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = CockpitTokens.monoMicro, color = palette.dimInk)
            Text(valueText, style = CockpitTokens.monoMicro, color = color)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(palette.bg, RoundedCornerShape(2.dp))
                .border(1.dp, palette.line, RoundedCornerShape(2.dp))
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onRatio((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        onRatio((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val clamped = normalized.coerceIn(0f, 1f)
                drawRect(color = color.copy(alpha = 0.72f), size = Size(size.width * clamped, size.height))
            }
        }
    }
}

@Composable
internal fun ScenarioMacroGrid(
    palette: TftColorScheme,
    activeScenario: SimulationScenario?,
    onSelectScenario: (SimulationScenario) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("6 HAZIR SENARYO MAKROSU", style = CockpitTokens.sideLabel, color = palette.dimInk)
        SimulationScenario.entries.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { scenario ->
                    val selected = activeScenario == scenario
                    val accentColor = when {
                        scenario.triggersCrashPreview -> palette.red
                        scenario.faultAlert -> palette.amber
                        else -> palette.accent
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 58.dp)
                            .background(
                                if (selected) accentColor.copy(alpha = 0.18f) else palette.bg,
                                RoundedCornerShape(CockpitTokens.sharpCorner),
                            )
                            .border(
                                1.dp,
                                if (selected) accentColor else palette.line,
                                RoundedCornerShape(CockpitTokens.sharpCorner),
                            )
                            .clickable { onSelectScenario(scenario) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = scenario.title,
                            style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) accentColor else palette.ink,
                        )
                        Text(
                            text = scenario.detail,
                            style = CockpitTokens.monoMicro.copy(fontSize = 10.sp),
                            color = palette.dimInk,
                        )
                    }
                }
            }
        }
    }
}
