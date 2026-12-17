package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.bridge.AudioCue
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.bridge.SimMacroKind
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.RpmScalingMode
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.WheelieGaugeDisplayMode
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import com.oemcluster.pro.runtime.SimulationController
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * MOTOR -> 2A SİMÜLASYON alt sekmesi.
 * Sol sütunda canlı OEM kadran önizlemesi ve hızlı aksiyonlar,
 * sağ sütunda yaylı gaz/fren, quick-shifter, yatış/wheelie ve 6 senaryo yer alır.
 */
@Composable
fun MotorSimulationTab(
    simulation: SimulationController,
    activeBike: BikeMechanicalProfile,
    spec: DeclarativeGaugeSpec,
    prefs: ClusterPreferences,
    telemetry: UnifiedTelemetryState,
    activeScenario: SimulationScenario?,
    audioEnabled: Boolean,
    audioBridge: MotoAudioBridge?,
    haptics: TftHaptics?,
    reduceMotion: Boolean,
    onToggleAudio: () -> Unit,
    onSelectScenario: (SimulationScenario) -> Unit,
    onOpenInRide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = CockpitTokens.scheme()
    var throttlePct by remember { mutableFloatStateOf(if (simulation.active) 0.25f else 0f) }
    var brakePct by remember { mutableFloatStateOf(activeScenario?.brakePct ?: 0f) }
    var stoppieDeg by remember { mutableFloatStateOf(0f) }
    var throttleHeld by remember { mutableStateOf(false) }
    var lastRedlineHapticMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(throttleHeld, reduceMotion) {
        if (!throttleHeld && throttlePct > 0.01f) {
            if (reduceMotion) {
                throttlePct = 0f
            } else {
                while (!throttleHeld && throttlePct > 0.01f) {
                    throttlePct = (throttlePct - 0.08f).coerceAtLeast(0f)
                    delay(16L)
                }
            }
        }
    }

    LaunchedEffect(throttlePct, telemetry.normalizedRpmRatio) {
        if (throttlePct > 0.90f && telemetry.normalizedRpmRatio >= 0.92) {
            val now = System.currentTimeMillis()
            if (now - lastRedlineHapticMs > 350L) {
                lastRedlineHapticMs = now
                haptics?.play(HapticEvent.SHIFT_WARNING)
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SimulationPreviewColumn(
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight(),
            palette = palette,
            simulation = simulation,
            activeBike = activeBike,
            spec = spec,
            prefs = prefs,
            telemetry = telemetry,
            audioEnabled = audioEnabled,
            audioBridge = audioBridge,
            haptics = haptics,
            onToggleAudio = onToggleAudio,
            onOpenInRide = onOpenInRide,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThrottleBrakePanel(
                palette = palette,
                throttlePct = throttlePct,
                brakePct = brakePct,
                onThrottleDrag = { ratio, holding ->
                    throttleHeld = holding
                    throttlePct = ratio.coerceIn(0f, 1f)
                    if (holding) {
                        brakePct = 0f
                        stoppieDeg = 0f
                        simulation.start()
                        val targetTop = (simulation.gear.coerceAtLeast(1) * 48f).coerceIn(45f, 299f)
                        simulation.setSpeed((throttlePct * targetTop).coerceIn(0f, 320f))
                    }
                    simulation.applyThrottleBrakeLean(throttlePct, brakePct, simulation.leanDeg / 55f)
                },
                onBrakeDrag = { ratio ->
                    brakePct = ratio.coerceIn(0f, 1f)
                    if (brakePct > 0.05f) {
                        simulation.start()
                        simulation.setSpeed((simulation.speedKmh - brakePct * 18f).coerceAtLeast(0f))
                        stoppieDeg = (brakePct * 22f).coerceIn(0f, 25f)
                    } else {
                        stoppieDeg = 0f
                    }
                    simulation.applyThrottleBrakeLean(throttlePct, brakePct, simulation.leanDeg / 55f)
                },
            )
            QuickShifterPanel(
                palette = palette,
                simulation = simulation,
                maxGear = activeBike.effectiveGearCount,
                haptics = haptics,
            )
            DynamicsSliderPanel(
                palette = palette,
                simulation = simulation,
                stoppieDeg = stoppieDeg,
                onStoppieChange = { stoppieDeg = it.coerceIn(0f, 25f) },
                haptics = haptics,
            )
            ScenarioMacroGrid(
                palette = palette,
                activeScenario = activeScenario,
                onSelectScenario = { scenario ->
                    haptics?.play(HapticEvent.KEY_CLICK)
                    brakePct = scenario.brakePct
                    stoppieDeg = 0f
                    throttlePct = if (scenario == SimulationScenario.ZERO_TO_100) 0.95f else 0.35f
                    SimMacroKind.entries.getOrNull(scenario.ordinal)?.let { simulation.runScenarioMacro(it) }
                    onSelectScenario(scenario)
                },
            )
        }
    }
}

@Composable
private fun SimulationPreviewColumn(
    modifier: Modifier,
    palette: TftColorScheme,
    simulation: SimulationController,
    activeBike: BikeMechanicalProfile,
    spec: DeclarativeGaugeSpec,
    prefs: ClusterPreferences,
    telemetry: UnifiedTelemetryState,
    audioEnabled: Boolean,
    audioBridge: MotoAudioBridge?,
    haptics: TftHaptics?,
    onToggleAudio: () -> Unit,
    onOpenInRide: () -> Unit,
) {
    val speedVal = if (prefs.useMph) telemetry.displayedSpeedKmh * 0.621371 else telemetry.displayedSpeedKmh
    val speedUnit = if (prefs.useMph) "MPH" else "KM/H"
    val gearText = if (telemetry.isNeutral || telemetry.currentGear <= 0) "N" else "${telemetry.currentGear}"

    Column(
        modifier = modifier
            .background(palette.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#${spec.modelNumber} ${spec.brand} ${spec.modelName}",
                    style = CockpitTokens.sideLabel,
                    color = palette.ink,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
                Text(
                    text = "${activeBike.brand} · ${activeBike.effectiveGearCount} VİTES · ${if (simulation.usingRustSim) "RUST SIM 400 Hz" else "ÖNİZLEME SİM"}",
                    style = CockpitTokens.monoMicro,
                    color = if (simulation.usingRustSim) palette.green else palette.dimInk,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .background(
                        if (audioEnabled) palette.accent.copy(alpha = 0.18f) else palette.bg,
                        RoundedCornerShape(CockpitTokens.sharpCorner),
                    )
                    .border(
                        1.dp,
                        if (audioEnabled) palette.accent else palette.line,
                        RoundedCornerShape(CockpitTokens.sharpCorner),
                    )
                    .clickable {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        if (audioEnabled) audioBridge?.stopAll() else audioBridge?.play(AudioCue.IDLE_LOOP)
                        onToggleAudio()
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (audioEnabled) "SES AÇIK" else "SES KAPALI",
                    style = CockpitTokens.stripLabel,
                    color = if (audioEnabled) palette.accent else palette.dimInk,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(CockpitTokens.sharpCorner))
                .background(Color.Black)
                .border(1.dp, if (simulation.active) palette.amber else palette.line, RoundedCornerShape(CockpitTokens.sharpCorner)),
        ) {
            OemClusterCanvasRenderer(
                spec = spec,
                subModeIndex = prefs.selectedSubModeIndex,
                telemetry = telemetry,
                rpmScalingMode = RpmScalingMode.MODE_B_NATIVE_1_TO_1,
                wheelieDisplayMode = WheelieGaugeDisplayMode.HIDDEN_OEM_PURE,
                useMph = prefs.useMph,
                useFahrenheit = prefs.useFahrenheit,
                clock24h = prefs.clock24h,
                fuelUnitCode = prefs.fuelUnitCode,
                chromaKeyGreenScreen = false,
                oledPixelShiftOffset = Offset.Zero,
                language = AppLanguage.TR,
                modifier = Modifier.fillMaxSize(),
                tripKm = prefs.tripAKm,
                odometerKm = prefs.odometerKm,
                tripBKm = prefs.tripBKm,
                showStatusRail = true,
                activeBike = activeBike,
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TftMetricTile("HIZ", "${speedVal.roundToInt()} $speedUnit", palette, Modifier.weight(1f), accentColor = palette.cyan)
            TftMetricTile("DEVİR", "${telemetry.actualEngineRpm.roundToInt()}", palette, Modifier.weight(1f), accentColor = palette.amber)
            TftMetricTile("VİTES", gearText, palette, Modifier.weight(0.75f), accentColor = palette.green)
            TftMetricTile("YATIŞ", "${telemetry.leanAngleDeg.roundToInt()}°", palette, Modifier.weight(0.85f), accentColor = palette.cyan)
            TftMetricTile("GÜÇ", "${telemetry.estimatedWheelHorsepower.roundToInt()} HP", palette, Modifier.weight(0.9f), accentColor = palette.amber)
        }

        // 4-Kanallı Tezgah Osiloskopu (RPM · HIZ · GAZ · YATIŞ)
        val benchBuf = remember { RideTelemetryHistoryBuffer(48) }
        var benchTick by remember { mutableIntStateOf(0) }
        val latestTelemetry by rememberUpdatedState(telemetry)
        val latestBike by rememberUpdatedState(activeBike)
        LaunchedEffect(Unit) {
            while (true) {
                benchBuf.push(latestTelemetry, if (latestBike.displacementCc >= 900) 299f else 220f)
                benchTick++
                delay(120L)
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(palette.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .padding(6.dp),
        ) {
            @Suppress("UNUSED_EXPRESSION")
            benchTick
            val n = benchBuf.count
            drawLine(palette.line.copy(alpha = 0.45f), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 1f)
            if (n >= 2) {
                fun plot(col: Color, fn: (Int) -> Float) {
                    val p = Path()
                    for (i in 0 until n) {
                        val x = (i / (n - 1f)) * size.width
                        val y = size.height * (1f - fn(i).coerceIn(0f, 1f))
                        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                    }
                    drawPath(p, col, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
                }
                plot(palette.red) { benchBuf.rpmAt(it) }
                plot(palette.cyan) { benchBuf.speedAt(it) }
                plot(palette.amber) { benchBuf.leanAt(it) }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TftActionButton(
                label = if (simulation.active) "DURDUR" else "BAŞLAT",
                scheme = palette,
                primary = false,
                tint = if (simulation.active) palette.red else palette.line,
                onClick = {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    if (simulation.active) simulation.stop() else simulation.start()
                },
            )
            TftActionButton(
                label = "SÜRÜŞ EKRANINDA AÇ",
                scheme = palette,
                primary = true,
                tint = palette.amber,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    simulation.start()
                    onOpenInRide()
                },
            )
        }
    }
}
