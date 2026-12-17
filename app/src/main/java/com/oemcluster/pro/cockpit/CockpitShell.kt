package com.oemcluster.pro.cockpit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.oemcluster.pro.ignition.IgnitionSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.platform.HandlebarKeyBus
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.runtime.SimulationController
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Five-mode cockpit shell (M3). Replaces the v6 control-center tab bar. */
enum class CockpitMode(val label: String) {
    RIDE("SÜRÜŞ"),
    GARAGE("GARAJ"),
    ENGINE("MOTOR"),
    STUDIO("STÜDYO"),
    SYSTEM("SİSTEM"),
}

/**
 * Cockpit shell: minimalist left rail + mode content.
 *
 * In RIDE mode the rail auto-collapses to a thin grab handle so the
 * gauge surface owns the screen; tapping the handle re-expands it.
 * All 5 modes (`SÜRÜŞ`, `GARAJ`, `MOTOR`, `STÜDYO`, `SİSTEM`) run native v7 UI.
 */
@Composable
fun CockpitShell(
    activeTheme: TftThemeId = TftThemeId.NIGHT,
    onToggleTheme: () -> Unit = {},
    onSelectTheme: (TftThemeId) -> Unit = {},
    haptics: TftHaptics? = null,
    handlebarBus: HandlebarKeyBus? = null,
    reduceMotion: Boolean = false,
    simulationActive: Boolean = false,
    onStopSimulation: () -> Unit = {},
    liveSpeedKmh: Double = 0.0,
    onRideModeChanged: (Boolean) -> Unit = {},
    simulation: SimulationController = remember { SimulationController() },
    activeScenario: SimulationScenario? = null,
    audioBridge: MotoAudioBridge? = null,
    crashState: CrashCountdownState = CrashCountdownState.Idle,
    micEnabled: Boolean = false,
    ignitionSettings: IgnitionSettings = LocalContext.current.let { ctx -> remember(ctx) { IgnitionSettings(ctx) } },
    systemStore: SystemPreferencesStore = LocalContext.current.let { ctx -> remember(ctx) { SystemPreferencesStore(ctx) } },
    garageStore: GaragePreferencesStore = LocalContext.current.let { ctx -> remember(ctx) { GaragePreferencesStore(ctx) } },
    focusLockSpeedKmh: Int = 30,
    coldRedlineEnabled: Boolean = true,
    oledPixelShiftOffset: Offset = Offset.Zero,
    iceCard: IceCardData = IceCardData(),
    onSelectScenario: (SimulationScenario) -> Unit = {},
    onCancelCrash: () -> Unit = {},
    onDismissIce: () -> Unit = {},
    onToggleAcousticMic: (Boolean) -> Unit = {},
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    onExitApp: () -> Unit = {},
    garageContent: (@Composable () -> Unit)? = null,
) {
    val scheme = CockpitTokens.scheme()
    val config = LocalConfiguration.current
    val isPortrait = config.screenHeightDp > config.screenWidthDp
    var mode by remember { mutableStateOf(CockpitMode.RIDE) }
    var railExpanded by remember { mutableStateOf(false) }
    var exitConfirmOpen by remember { mutableStateOf(false) }
    var focusLockOverride by remember { mutableStateOf(false) }
    var activeReplayTrip by remember { mutableStateOf<TripArchiveEntry?>(null) }
    var replayPlaying by remember { mutableStateOf(false) }
    var replayProgress by remember { mutableStateOf(0f) }
    var replaySpeedMul by remember { mutableStateOf(1f) }

    LaunchedEffect(activeReplayTrip, replayPlaying, replaySpeedMul) {
        val trip = activeReplayTrip ?: return@LaunchedEffect
        val durationSec = trip.durationSec.coerceAtLeast(30)
        while (activeReplayTrip != null) {
            val rustReplay = simulation.syncRustReplayState(replayPlaying, replaySpeedMul)
            val rustFrame = if (rustReplay != null && replayPlaying) {
                simulation.advanceRustStep(0.05)
            } else null
            if (rustReplay != null && rustFrame != null) {
                replayProgress = rustReplay.progress.toFloat().coerceIn(0f, 1f)
            } else {
                val phase = replayProgress.toDouble() * 2.0 * PI * 3.0
                val speed = (trip.avgSpeedKmh + (trip.peakSpeedKmh - trip.avgSpeedKmh) * 0.65 * sin(phase)).coerceIn(20.0, trip.peakSpeedKmh.toDouble())
                val lean = (trip.peakLeanDeg * 0.85 * sin(phase * 1.3)).toFloat()
                val gear = (1 + (speed / 40.0).roundToInt()).coerceIn(1, 6)
                simulation.selectGear(gear)
                simulation.setSpeed(speed.toFloat())
                simulation.setLean(lean)
            }
            if (!replayPlaying) {
                delay(120L)
                continue
            }
            delay(50L)
            if (rustReplay == null) {
                val step = (0.05f * replaySpeedMul) / (durationSec.coerceAtLeast(20).toFloat() / 6f)
                replayProgress = (replayProgress + step).let { if (it >= 1f) 0f else it }
            }
        }
    }

    LaunchedEffect(mode) {
        railExpanded = mode != CockpitMode.RIDE
        onRideModeChanged(mode == CockpitMode.RIDE)
    }
    LaunchedEffect(liveSpeedKmh) {
        if (liveSpeedKmh < 5.0) focusLockOverride = false
    }

    BackHandler(enabled = mode != CockpitMode.RIDE) {
        mode = CockpitMode.RIDE
    }
    BackHandler(enabled = mode == CockpitMode.RIDE) {
        exitConfirmOpen = !exitConfirmOpen
    }

    val focusLocked = !simulationActive && focusLockSpeedKmh > 0 && liveSpeedKmh >= focusLockSpeedKmh && !focusLockOverride && mode != CockpitMode.RIDE

    val railWidth by animateDpAsState(
        targetValue = if (railExpanded) CockpitTokens.railExpandedWidth else CockpitTokens.railCollapsedWidth,
        label = "railWidth"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg),
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        if (simulationActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .background(Brush.verticalGradient(listOf(scheme.panelRaised, scheme.bg)))
                    .border(1.dp, scheme.amber.copy(alpha = 0.45f))
                    .clickable(role = Role.Button, onClick = onStopSimulation)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(8.dp)
                        .background(scheme.amber, CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "SİMÜLASYON AKTİF · DURDUR",
                    style = CockpitTokens.monoMicro,
                    color = scheme.amber,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
        // Anodize lüks sol ray (yatay modda görünür; dikey modda alt çubuk devreye girer).
        if (!isPortrait) {
        Row(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(Brush.verticalGradient(listOf(scheme.panelRaised, scheme.panel)))
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                if (railExpanded) {
                    CockpitMode.entries.forEach { item ->
                        val selected = item == mode
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .background(
                                    if (selected) {
                                        Brush.horizontalGradient(listOf(scheme.accent.copy(alpha = 0.20f), scheme.panelRaised))
                                    } else {
                                        Brush.horizontalGradient(listOf(scheme.panel, scheme.panel))
                                    },
                                )
                                .clickable(role = Role.Tab) { mode = item },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .background(scheme.accent)
                                )
                            }
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TftNavGlyph(mode = item, tint = if (selected) scheme.accent else scheme.dimInk)
                                Text(
                                    text = item.label,
                                    style = CockpitTokens.railLabel,
                                    color = if (selected) scheme.accent else scheme.dimInk,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    val nextLabel = if (activeTheme == TftThemeId.DAYLIGHT) "GECE" else "GÜNDÜZ"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .height(CockpitTokens.minTouchTarget)
                            .background(
                                Brush.verticalGradient(listOf(scheme.panelRaised, scheme.bg)),
                                CutCornerShape(CockpitTokens.sharpCorner),
                            )
                            .border(1.dp, scheme.line, CutCornerShape(CockpitTokens.sharpCorner))
                            .clickable(role = Role.Button, onClick = onToggleTheme),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = nextLabel,
                            style = CockpitTokens.monoMicro,
                            color = scheme.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(CockpitTokens.minTouchTarget)
                            .clickable(role = Role.Button) { railExpanded = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("‹", style = CockpitTokens.railLabel, color = scheme.dimInk, maxLines = 1)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(role = Role.Button) { railExpanded = true },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            text = "›",
                            style = CockpitTokens.railLabel,
                            color = scheme.dimInk,
                            modifier = Modifier.padding(top = 14.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(scheme.line)
            )
        }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Crossfade(
                targetState = mode,
                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 160),
                label = "cockpitMode",
            ) { currentMode ->
                val activeTrip = activeReplayTrip
                val replayState = if (activeTrip != null) {
                    val curSec = (activeTrip.durationSec * replayProgress).roundToInt()
                    val totSec = activeTrip.durationSec
                    ReplayBarState(
                        active = true,
                        playing = replayPlaying,
                        progress = replayProgress,
                        speedMultiplier = replaySpeedMul,
                        elapsedText = String.format(Locale.US, "%02d:%02d", curSec / 60, curSec % 60),
                        totalText = String.format(Locale.US, "%02d:%02d", totSec / 60, totSec % 60),
                    )
                } else {
                    ReplayBarState()
                }
                when (currentMode) {
                    CockpitMode.RIDE -> RideScreen(
                        haptics = haptics,
                        handlebarBus = handlebarBus,
                        reduceMotion = reduceMotion,
                        replayState = replayState,
                        onReplayToggle = { replayPlaying = !replayPlaying },
                        onReplaySeek = { frac ->
                            val clamped = frac.coerceIn(0f, 1f)
                            replayProgress = clamped
                            simulation.syncRustReplayState(replayPlaying, replaySpeedMul, seekRatio = clamped.toDouble())
                        },
                        onReplaySpeed = {
                            replaySpeedMul = when (replaySpeedMul) {
                                1f -> 2f
                                2f -> 4f
                                else -> 1f
                            }
                        },
                        onReplayStop = {
                            activeReplayTrip = null
                            replayPlaying = false
                            replayProgress = 0f
                            simulation.stop()
                        },
                        crashState = crashState,
                        iceCard = iceCard,
                        activeScenario = activeScenario,
                        coldRedlineEnabled = coldRedlineEnabled,
                        oledPixelShiftOffset = oledPixelShiftOffset,
                        forceWgpuPreview = systemStore.state.forceWgpuPreview,
                        onCancelCrash = onCancelCrash,
                        onDismissIce = onDismissIce,
                    )
                    CockpitMode.GARAGE -> if (garageContent != null) {
                        garageContent()
                    } else {
                        GarageScreen(
                            garageStore = garageStore,
                            haptics = haptics,
                            onStartReplay = { trip ->
                                activeReplayTrip = trip
                                replayProgress = 0f
                                replayPlaying = true
                                val (frames, count) = buildReplayBufferForTrip(trip)
                                simulation.startRustReplayForTrip(frames, count)
                                mode = CockpitMode.RIDE
                            },
                            onOpenInRide = { mode = CockpitMode.RIDE },
                        )
                    }
                    CockpitMode.ENGINE -> EngineScreen(
                        simulation = simulation,
                        activeScenario = activeScenario,
                        audioBridge = audioBridge,
                        haptics = haptics,
                        reduceMotion = reduceMotion,
                        micEnabled = micEnabled,
                        onSelectScenario = { scenario ->
                            onSelectScenario(scenario)
                            if (scenario.triggersCrashPreview) mode = CockpitMode.RIDE
                        },
                        onToggleAcousticMic = onToggleAcousticMic,
                        onOpenInRide = { mode = CockpitMode.RIDE },
                    )
                    CockpitMode.STUDIO -> StudioScreen(
                        haptics = haptics,
                        onOpenInRide = { mode = CockpitMode.RIDE },
                    )
                    CockpitMode.SYSTEM -> SystemScreen(
                        activeTheme = activeTheme,
                        ignitionSettings = ignitionSettings,
                        systemStore = systemStore,
                        haptics = haptics,
                        onSelectTheme = onSelectTheme,
                        onKeepScreenOnChanged = onKeepScreenOnChanged,
                    )
                }
            }

            if (focusLocked) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scheme.bg.copy(alpha = 0.94f))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "SÜRÜŞ ODAK KİLİDİ · ${liveSpeedKmh.roundToInt()} km/h",
                        style = CockpitTokens.stripLabel,
                        color = scheme.amber,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .height(64.dp)
                            .background(scheme.panelRaised, CutCornerShape(6.dp))
                            .border(1.5.dp, scheme.amber, CutCornerShape(6.dp))
                            .clickable(role = Role.Button) { focusLockOverride = true }
                            .padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "DURDUM / KİLİDİ AÇ",
                            style = CockpitTokens.railLabel,
                            color = scheme.ink,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        }
        if (isPortrait) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Brush.verticalGradient(listOf(scheme.panelRaised, scheme.panel)))
                    .border(1.dp, scheme.line)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                CockpitMode.entries.forEach { item ->
                    val selected = item == mode
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .background(
                                if (selected) scheme.accent.copy(alpha = 0.18f) else scheme.panel,
                                CutCornerShape(4.dp),
                            )
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) scheme.accent else scheme.panel,
                                shape = CutCornerShape(4.dp),
                            )
                            .clickable(role = Role.Tab) { mode = item },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        TftNavGlyph(mode = item, tint = if (selected) scheme.accent else scheme.dimInk)
                        Text(
                            text = item.label,
                            style = CockpitTokens.monoMicro,
                            color = if (selected) scheme.accent else scheme.dimInk,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
    if (exitConfirmOpen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.bg.copy(alpha = 0.88f))
                .clickable(enabled = false) { },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .width(360.dp)
                    .background(scheme.panel, CutCornerShape(8.dp))
                    .border(1.5.dp, scheme.amber, CutCornerShape(8.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("KOKPİTTEN ÇIKILSIN MI?", style = CockpitTokens.stripLabel, color = scheme.ink, maxLines = 1)
                Text("Canlı sürüş ve telemetri oturumu sonlandırılacak.", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .background(scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Button) { exitConfirmOpen = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("VAZGEÇ", style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1, softWrap = false)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .background(scheme.red.copy(alpha = 0.22f), CutCornerShape(4.dp))
                            .border(1.5.dp, scheme.red, CutCornerShape(4.dp))
                            .clickable(role = Role.Button) {
                                exitConfirmOpen = false
                                onExitApp()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("ÇIKIŞ YAP", style = CockpitTokens.railLabel, color = scheme.red, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
    }
}
