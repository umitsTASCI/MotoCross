package com.oemcluster.pro.cockpit

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.oemcluster.pro.bridge.GaugeSurfaceView
import com.oemcluster.pro.bridge.RustBridge
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.withRideTelemetrySettings
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.platform.GpxRoute
import com.oemcluster.pro.platform.HandlebarAction
import com.oemcluster.pro.platform.HandlebarKeyBus
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.platform.evaluateRouteTurnByTurn
import com.oemcluster.pro.platform.parseGpxDocument
import com.oemcluster.pro.platform.readTextFromUri
import com.oemcluster.pro.platform.snapGpsToRouteProgressM
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import com.oemcluster.pro.sensors.GpsSpeedMonitor
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

internal fun shouldUseWgpuSurface(
    rustAvailable: Boolean,
    dynamicReady: Boolean,
    userToggle: Boolean,
    skinId: String,
): Boolean = rustAvailable && (dynamicReady || (userToggle && skinId.contains("s1000rr")))

/**
 * Minimalist tam ekran OEM `SÜRÜŞ` kokpiti.
 *
 * - Orta alan 307+ modelin birebir orijinal OEM kadranını ([OemClusterCanvasRenderer])
 *   veya BMW S1000RR için isteğe bağlı Rust `wgpu` yüzeyini tam ekran sunar.
 * - Çift dokunuş: %100 saf OEM Zen modu (üst şerit + alt bar gizlenir).
 * - Yatay kaydırma: OEM alt modları (`Street / Track / Race`) arasında geçiş.
 */
@Composable
fun RideScreen(
    haptics: TftHaptics? = null,
    handlebarBus: HandlebarKeyBus? = null,
    reduceMotion: Boolean = false,
    replayState: ReplayBarState = ReplayBarState(),
    onReplayToggle: () -> Unit = {},
    onReplaySeek: (Float) -> Unit = {},
    onReplaySpeed: () -> Unit = {},
    onReplayStop: () -> Unit = {},
    crashState: CrashCountdownState = CrashCountdownState.Idle,
    iceCard: IceCardData = IceCardData(),
    activeScenario: SimulationScenario? = null,
    coldRedlineEnabled: Boolean = true,
    oledPixelShiftOffset: Offset = Offset.Zero,
    onCancelCrash: () -> Unit = {},
    onDismissIce: () -> Unit = {},
) {
    val scheme = CockpitTokens.scheme()
    val prefs by AppPreferencesRepository.state.collectAsState()
    val activeBike by BikeDatabaseRepository.activeBikeProfile.collectAsState()
    val rawTelemetry by NativeTelemetryEngineBridge.telemetryState.collectAsState()
    val language by LocalizationManager.currentLanguage.collectAsState()

    val catalog = remember(prefs.customGauges) { OemGaugeCatalog.fullCatalog(prefs.customGauges) }
    val selectedIndex = remember(catalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex) {
        OemGaugeCatalog.resolveSelectedIndex(catalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex)
    }
    val spec = catalog[selectedIndex]
    val subModeIndex = prefs.selectedSubModeIndex.coerceIn(0, max(0, spec.availableSubModes.lastIndex))
    val subModeLabel = spec.availableSubModes.getOrElse(subModeIndex) { "Road" }.uppercase()

    var zenMode by rememberSaveable { mutableStateOf(false) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var telemetryOverlayOpen by rememberSaveable { mutableStateOf(false) }
    var useWgpuSurface by rememberSaveable { mutableStateOf(false) }
    val wgpuDynamicReady = remember(RustBridge.available) { RustBridge.isWgpuDynamicReady() }
    val renderWithWgpu = shouldUseWgpuSurface(RustBridge.available, wgpuDynamicReady, useWgpuSurface, spec.skinId)
    val context = LocalContext.current
    var activeGpxRoute by remember { mutableStateOf<GpxRoute?>(null) }
    var routeProgressM by remember { mutableDoubleStateOf(0.0) }
    val gpxPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val raw = readTextFromUri(context, uri).getOrNull() ?: return@rememberLauncherForActivityResult
            parseGpxDocument(raw)?.let { route ->
                activeGpxRoute = route
                routeProgressM = 0.0
                haptics?.play(HapticEvent.GEAR_SHIFT)
            }
        }
    }

    fun selectIndex(index: Int) {
        if (catalog.isEmpty()) return
        val next = ((index % catalog.size) + catalog.size) % catalog.size
        val nextSpec = catalog[next]
        AppPreferencesRepository.update {
            it.copy(selectedGaugeIndex = next, selectedGaugeSkinId = nextSpec.skinId, selectedSubModeIndex = 0)
        }
        haptics?.play(HapticEvent.DETENT_STEP)
    }

    fun cycleSubMode() {
        val modes = spec.availableSubModes
        if (modes.size <= 1) return
        val next = (subModeIndex + 1) % modes.size
        AppPreferencesRepository.update { it.copy(selectedSubModeIndex = next) }
        haptics?.play(HapticEvent.KEY_CLICK)
    }

    LaunchedEffect(handlebarBus, catalog.size, selectedIndex, subModeIndex) {
        handlebarBus?.actions?.collect { action ->
            when (action) {
                HandlebarAction.NEXT_GAUGE -> selectIndex(selectedIndex + 1)
                HandlebarAction.PREV_GAUGE -> selectIndex(selectedIndex - 1)
                HandlebarAction.CYCLE_SUBMODE -> cycleSubMode()
                HandlebarAction.TOGGLE_ZEN -> zenMode = !zenMode
                HandlebarAction.RESET_TRIP -> {
                    AppPreferencesRepository.update { it.copy(tripAKm = 0.0) }
                    haptics?.play(HapticEvent.KEY_CLICK)
                }
            }
        }
    }

    val telemetry = remember(rawTelemetry, prefs, scheme.isDark) {
        rawTelemetry
            .copy(
                fuelLevelRatio = prefs.fuelLevelRatio,
                nightModeTransitionFactor = if (scheme.isDark) 1f else 0f,
            )
            .withRideTelemetrySettings(
                leanPodEnabled = prefs.leanPodEnabled,
                leanSensitivity = prefs.leanSensitivity,
                wheeliePodEnabled = prefs.wheeliePodEnabled,
            )
    }

    val shiftState = computeShiftLightBar(
        rpmNorm = telemetry.normalizedRpmRatio.toFloat(),
        coolantTempC = if (coldRedlineEnabled) telemetry.coolantTempCelsius else 80.0,
        realRedlineNorm = if (telemetry.bikeRedlineRpm > 0.0) {
            (telemetry.bikeRedlineRpm / telemetry.bikeRevLimiterRpm.coerceAtLeast(telemetry.bikeRedlineRpm)).toFloat()
        } else 0.88f,
        shiftState = telemetry.shiftLightState,
        flashPhaseOn = telemetry.shiftFlashPhaseOn,
        reduceMotion = reduceMotion,
    )

    val currentSpeedMsState = androidx.compose.runtime.rememberUpdatedState(
        (telemetry.displayedSpeedKmh / 3.6).coerceAtLeast(0.0),
    )
    val liveGpsCoords by GpsSpeedMonitor.lastCoordinates.collectAsState()
    LaunchedEffect(activeGpxRoute, liveGpsCoords) {
        val route = activeGpxRoute ?: return@LaunchedEffect
        val coords = liveGpsCoords ?: return@LaunchedEffect
        snapGpsToRouteProgressM(route, coords.first, coords.second)?.let { snappedM ->
            routeProgressM = snappedM
        }
    }
    LaunchedEffect(activeGpxRoute) {
        val route = activeGpxRoute ?: return@LaunchedEffect
        while (activeGpxRoute != null) {
            delay(250L)
            if (liveGpsCoords == null) {
                val spdMs = currentSpeedMsState.value
                if (spdMs > 0.5) {
                    routeProgressM = (routeProgressM + spdMs * 0.25).coerceAtMost(route.totalDistanceM)
                }
            }
        }
    }

    val turnBanner = remember(telemetry, prefs, activeScenario, activeGpxRoute, routeProgressM) {
        val gpx = activeGpxRoute
        if (gpx != null) {
            evaluateRouteTurnByTurn(
                route = gpx,
                progressDistanceM = routeProgressM,
                avgSpeedKmh = telemetry.displayedSpeedKmh.roundToInt(),
                elapsedSec = prefs.rideTimeSeconds.roundToInt(),
                peakLeanDeg = max(abs(prefs.peakLeanLeftDeg), abs(prefs.peakLeanRightDeg)).roundToInt(),
                reserveWarning = prefs.fuelLevelRatio <= 0.15f,
            ).activeBanner()
        } else when (activeScenario) {
            SimulationScenario.CITY_TURN_BY_TURN -> TurnByTurnState(
                hasRoute = true,
                direction = TurnDirection.RIGHT,
                distanceM = 180,
                maneuverText = "SAĞA DÖN",
            )
            SimulationScenario.CANYON_TWISTY -> TurnByTurnState(
                hasRoute = false,
                cornerAlert = GpxCornerAlert(
                    direction = TurnDirection.SHARP_LEFT,
                    distanceM = 140,
                    recommendedSpeedKmh = 55,
                    isBlindCorner = true,
                ),
            )
            else -> TurnByTurnState(
                hasRoute = false,
                avgSpeedKmh = telemetry.displayedSpeedKmh.roundToInt(),
                elapsedSec = prefs.rideTimeSeconds.roundToInt(),
                peakLeanDeg = max(abs(prefs.peakLeanLeftDeg), abs(prefs.peakLeanRightDeg)).roundToInt(),
                reserveWarning = prefs.fuelLevelRatio <= 0.15f || activeScenario == SimulationScenario.FAULT_MATRIX,
            )
        }.activeBanner()
    }

    Box(modifier = Modifier.fillMaxSize().background(scheme.bg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!zenMode) {
                ShiftColdRedlineStrip(state = { shiftState }, scheme = scheme)
            }

            var dragTotal by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            zenMode = !zenMode
                            haptics?.play(HapticEvent.KEY_CLICK)
                        })
                    }
                    .pointerInput(spec.skinId, subModeIndex) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragTotal = 0f },
                            onHorizontalDrag = { _, drag -> dragTotal += drag },
                            onDragEnd = {
                                if (abs(dragTotal) > 90f) cycleSubMode()
                                dragTotal = 0f
                            },
                        )
                    }
            ) {
                if (renderWithWgpu) {
                    if (wgpuDynamicReady) {
                        LaunchedEffect(spec.skinId, subModeIndex) {
                            RustBridge.trySetGaugeSkin(spec.skinId, subModeIndex)
                        }
                        LaunchedEffect(telemetry) {
                            RustBridge.tryPushTelemetry(
                                speedKmh = telemetry.displayedSpeedKmh.toFloat(),
                                rpm = telemetry.actualEngineRpm.toFloat(),
                                gear = if (telemetry.isNeutral) 0 else telemetry.currentGear,
                                leanDeg = telemetry.leanAngleDeg.toFloat(),
                                coolantC = telemetry.coolantTempCelsius.toFloat(),
                                fuelRatio = telemetry.fuelLevelRatio,
                            )
                        }
                    }
                    AndroidView(factory = { ctx -> GaugeSurfaceView(ctx) }, modifier = Modifier.fillMaxSize())
                } else {
                    OemClusterCanvasRenderer(
                        spec = spec,
                        subModeIndex = subModeIndex,
                        telemetry = telemetry,
                        rpmScalingMode = prefs.rpmScalingMode,
                        wheelieDisplayMode = prefs.wheelieDisplayMode,
                        useMph = prefs.useMph,
                        useFahrenheit = prefs.useFahrenheit,
                        clock24h = prefs.clock24h,
                        fuelUnitCode = prefs.fuelUnitCode,
                        chromaKeyGreenScreen = prefs.chromaKeyGreen,
                        oledPixelShiftOffset = oledPixelShiftOffset,
                        language = language,
                        tripKm = prefs.tripAKm,
                        odometerKm = prefs.odometerKm,
                        tripBKm = prefs.tripBKm,
                        showStatusRail = false,
                        activeBike = activeBike,
                        best0to60Sec = prefs.best0to60Sec,
                        best0to100Sec = prefs.best0to100Sec,
                        peakSpeedKmh = prefs.peakSpeedKmh,
                        peakLeanLeftDeg = prefs.peakLeanLeftDeg,
                        peakLeanRightDeg = prefs.peakLeanRightDeg,
                        rideTimeSeconds = prefs.rideTimeSeconds,
                        gpsHudEnabled = false,
                    )
                }
            }

            if (!zenMode) {
                if (replayState.active) {
                    ReplayScrubBar(
                        state = replayState,
                        onTogglePlay = onReplayToggle,
                        onSeek = onReplaySeek,
                        onCycleSpeed = onReplaySpeed,
                        onStop = onReplayStop,
                        scheme = scheme,
                    )
                } else {
                    val shortTitle = "${spec.brand.substringBefore(" ").uppercase()} ${spec.modelName.substringBefore(" (").uppercase()}"
                    if (telemetryOverlayOpen) {
                        RideTelemetryOverlay(
                            telemetry = telemetry,
                            scaleMaxSpeedKmh = if ((activeBike?.displacementCc ?: 600) >= 900) 299f else 220f,
                            scheme = scheme,
                            haptics = haptics,
                            onClose = { telemetryOverlayOpen = false },
                        )
                    }
                    MinimalRideDock(
                        banner = turnBanner,
                        leanDeg = { telemetry.leanAngleDeg.toFloat() },
                        latG = { telemetry.lateralG.toFloat() },
                        lonG = { telemetry.longitudinalG.toFloat() },
                        gaugeTitle = shortTitle,
                        subModeLabel = subModeLabel,
                        onPrevGauge = { selectIndex(selectedIndex - 1) },
                        onNextGauge = { selectIndex(selectedIndex + 1) },
                        onOpenPicker = { pickerOpen = true },
                        telemetryOpen = telemetryOverlayOpen,
                        onToggleTelemetry = {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            telemetryOverlayOpen = !telemetryOverlayOpen
                        },
                        hasGpxRoute = activeGpxRoute != null,
                        onGpxAction = {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            if (activeGpxRoute != null) {
                                activeGpxRoute = null
                                routeProgressM = 0.0
                            } else {
                                gpxPicker.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*"))
                            }
                        },
                        scheme = scheme,
                    )
                }
            }
        }

        if (pickerOpen) {
            OemGaugeQuickPicker(
                catalog = catalog,
                selectedIndex = selectedIndex,
                scheme = scheme,
                onSelect = { idx ->
                    selectIndex(idx)
                    pickerOpen = false
                },
                onDismiss = { pickerOpen = false },
            )
        }

        CrashIceOverlay(
            state = crashState,
            ice = iceCard,
            onCancel = onCancelCrash,
            onDismissIce = onDismissIce,
        )
    }
}
