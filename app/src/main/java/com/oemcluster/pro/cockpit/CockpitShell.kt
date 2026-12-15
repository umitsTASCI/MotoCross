package com.oemcluster.pro.cockpit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.platform.HandlebarKeyBus
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.runtime.SimulationController
import kotlin.math.roundToInt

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
 * GARAJ hosts the existing v6 app content (passed in by MainActivity);
 * the remaining modes are step-1 placeholders until their M3/M4 steps.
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
    focusLockSpeedKmh: Int = 30,
    coldRedlineEnabled: Boolean = true,
    oledPixelShiftOffset: Offset = Offset.Zero,
    iceCard: IceCardData = IceCardData(),
    onSelectScenario: (SimulationScenario) -> Unit = {},
    onCancelCrash: () -> Unit = {},
    onDismissIce: () -> Unit = {},
    onToggleAcousticMic: (Boolean) -> Unit = {},
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    garageContent: @Composable () -> Unit,
) {
    val scheme = CockpitTokens.scheme()
    var mode by remember { mutableStateOf(CockpitMode.RIDE) }
    var railExpanded by remember { mutableStateOf(false) }
    var focusLockOverride by remember { mutableStateOf(false) }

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

    val focusLocked = !simulationActive && focusLockSpeedKmh > 0 && liveSpeedKmh >= focusLockSpeedKmh && !focusLockOverride && mode != CockpitMode.RIDE

    val railWidth by animateDpAsState(
        targetValue = if (railExpanded) CockpitTokens.railExpandedWidth else CockpitTokens.railCollapsedWidth,
        label = "railWidth"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg)
    ) {
        if (simulationActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(scheme.amber)
                    .clickable(role = Role.Button, onClick = onStopSimulation)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "SİMÜLASYON AKTİF · DURDUR",
                    style = CockpitTokens.monoMicro,
                    color = scheme.bg,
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
        // Minimalist left rail.
        Row(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight()
                .background(scheme.panel)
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
                                .background(if (selected) scheme.panelRaised else scheme.panel)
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
                            Text(
                                text = item.label,
                                style = CockpitTokens.railLabel,
                                color = if (selected) scheme.accent else scheme.dimInk,
                                modifier = Modifier.padding(start = 14.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    val nextLabel = if (activeTheme == TftThemeId.DAYLIGHT) "GECE" else "GÜNDÜZ"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .height(CockpitTokens.minTouchTarget)
                            .background(scheme.panelRaised, RoundedCornerShape(CockpitTokens.sharpCorner))
                            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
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
                when (currentMode) {
                    CockpitMode.RIDE -> RideScreen(
                        haptics = haptics,
                        handlebarBus = handlebarBus,
                        reduceMotion = reduceMotion,
                        crashState = crashState,
                        iceCard = iceCard,
                        activeScenario = activeScenario,
                        coldRedlineEnabled = coldRedlineEnabled,
                        oledPixelShiftOffset = oledPixelShiftOffset,
                        onCancelCrash = onCancelCrash,
                        onDismissIce = onDismissIce,
                    )
                    CockpitMode.GARAGE -> garageContent()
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
                    CockpitMode.STUDIO -> ModePlaceholder(
                        title = "STÜDYO",
                        detail = "Per-pixel kadran stüdyosu ve katalog — FAZ 6"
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
    }
}

@Composable
private fun ModePlaceholder(title: String, detail: String) {
    val palette = CockpitTokens.palette()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = CockpitTokens.speedHero,
                color = palette.ink,
                textAlign = TextAlign.Center
            )
            Text(
                text = detail,
                style = CockpitTokens.body,
                color = palette.dimInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
