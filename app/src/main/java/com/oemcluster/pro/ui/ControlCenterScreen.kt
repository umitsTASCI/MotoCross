package com.oemcluster.pro.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.BuildConfig
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeTypography
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.catalog.label
import com.oemcluster.pro.catalog.shortLabel
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.data.BikePresetCatalog
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.data.PREFERENCES_SCHEMA_VERSION
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.AccelerationModel
import com.oemcluster.pro.domain.DriveMode
import com.oemcluster.pro.domain.DriveShiftWindow
import com.oemcluster.pro.domain.EngineFiringConfig
import com.oemcluster.pro.domain.FinalDriveType
import com.oemcluster.pro.domain.GearPerformance
import com.oemcluster.pro.domain.GpsSpeedSource
import com.oemcluster.pro.domain.GpsSpeedUiState
import com.oemcluster.pro.domain.MaintenanceCalculator
import com.oemcluster.pro.domain.PerformanceCalculator
import com.oemcluster.pro.domain.RideTelemetrySensitivity
import com.oemcluster.pro.domain.TransmissionType
import com.oemcluster.pro.domain.RpmScalingMode
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.domain.TireSpecification
import com.oemcluster.pro.domain.TransmissionEngagementState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.WheelieGaugeDisplayMode
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.i18n.StringKey
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import com.oemcluster.pro.runtime.AdminSession
import com.oemcluster.pro.runtime.DeviceStatus
import com.oemcluster.pro.runtime.DistanceFormatter
import com.oemcluster.pro.runtime.AppUpdate
import com.oemcluster.pro.runtime.rememberAdminSession
import com.oemcluster.pro.runtime.rememberAppLock
import com.oemcluster.pro.runtime.RideSessionState
import com.oemcluster.pro.runtime.SimulationController
import com.oemcluster.pro.sensors.GpsSpeedMonitor
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import com.oemcluster.pro.ui.theme.McTheme
import com.oemcluster.pro.ui.theme.McTheme.Colors
import com.oemcluster.pro.ui.theme.McTheme.Dim
import com.oemcluster.pro.ui.theme.McTheme.Radius
import com.oemcluster.pro.ui.theme.McTheme.Space
import com.oemcluster.pro.ui.theme.McTheme.Type
import com.oemcluster.pro.ui.theme.McTheme.Tracking
import com.oemcluster.pro.ui.theme.McTheme.Motion
import com.oemcluster.pro.ui.theme.McEasing
import com.oemcluster.pro.ui.theme.motionDuration
import com.oemcluster.pro.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * MotoCross Kontrol Merkezi — garaj, OEM gösterge galerisi, ayarlar,
 * sürüş verileri ve canlı simülatör tek bir kokpit panelinde.
 */
@Composable
fun ControlCenterScreen(
    prefs: ClusterPreferences,
    onPrefsChange: (transform: (ClusterPreferences) -> ClusterPreferences) -> Unit,
    activeBike: BikeMechanicalProfile,
    garageBikes: List<BikeMechanicalProfile>,
    liveTelemetry: UnifiedTelemetryState,
    language: AppLanguage,
    session: RideSessionState,
    rideRevision: Int,
    simulation: SimulationController,
    initialTab: Int,
    onTabChange: (Int) -> Unit = {},
    onClose: () -> Unit,
    onSelectGauge: (Int) -> Unit,
    onSelectBike: (String) -> Unit,
    onSaveBike: (BikeMechanicalProfile) -> Unit,
    onDeleteBike: (String) -> Unit,
    onRestoreBike: (String) -> Unit,
    onResetGarage: () -> Unit,
    onZeroCalibrateNow: () -> Unit,
    onReplayLaunch: () -> Unit,
    onResetOdometer: () -> Unit
) {
    // Admin kilidi araç belgesinden ayrı dosyada; burada yalnızca okunur.
    val admin = rememberAdminSession()
    // Kilit kapalıyken 5. sekme (ADMIN) restore edilemez.
    var tab by remember {
        mutableIntStateOf(initialTab.coerceIn(0, ControlCenterShell.sections.lastIndex))
    }
    val gaugeCatalog = remember(prefs.customGauges) {
        OemGaugeCatalog.fullCatalog(prefs.customGauges)
    }
    val selectedGaugeIndex = remember(gaugeCatalog, prefs.selectedGaugeIndex, prefs.selectedGaugeSkinId) {
        OemGaugeCatalog.resolveSelectedIndex(gaugeCatalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex)
    }
    val currentSpec = gaugeCatalog[selectedGaugeIndex]

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Colors.bg0, Colors.bg, Colors.bg0)
                )
            )
    ) {
        val wide = maxWidth >= Breakpoint.wide
        val selectTab: (Int) -> Unit = {
            tab = it
            // Sentinel (-1) ADMIN görünümü asla kalıcı olarak kaydedilmez:
            // onTabChange yalnızca 0..6 arası gerçek sekme için çağrılır.
            if (it in 0..ControlCenterShell.sections.lastIndex) onTabChange(it)
        }
        // Kilit kapanırsa admin görünümünden (sentinel) ilk sekmeye geri dön.
        LaunchedEffect(admin.isUnlocked) {
            if (!admin.isUnlocked && tab == ControlCenterShell.ADMIN_SECTION) selectTab(0)
        }
        Column(modifier = Modifier.fillMaxSize()) {
            ControlCenterHeader(
                activeBike = activeBike,
                currentSpec = currentSpec,
                prefs = prefs,
                session = session,
                language = language,
                telemetry = liveTelemetry,
                useMph = prefs.useMph,
                compact = !wide,
                onClose = onClose,
                adminUnlocked = admin.isUnlocked,
                onOpenAdmin = { tab = ControlCenterShell.ADMIN_SECTION }
            )

            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (wide) {
                    ControlCenterNavRail(
                        tab = tab,
                        onTab = selectTab
                    )
                }
                Column(modifier = Modifier.fillMaxSize().weight(1f)) {
                    if (!wide) {
                        ControlCenterTabStrip(
                            tab = tab,
                            onTab = selectTab
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(
                                start = if (wide) 18.dp else 12.dp,
                                end = if (wide) 18.dp else 12.dp,
                                top = 12.dp,
                                bottom = 10.dp
                            )
                    ) {
                        // Sekme geçişleri fade + yatay kayışla animasyonlu;
                        // [Motion.base] (220 ms) süresinde, yönüne göre kayar.
                        val density = LocalDensity.current.density
                        val kaymaPx = (12f * density).roundToInt()
                        AnimatedContent(
                            targetState = tab,
                            label = "cc-section",
                            transitionSpec = {
                                val enter = if (targetState > initialState) {
                                    slideInHorizontally(
                                        tween(durationMillis = McTheme.Motion.base), { kaymaPx }
                                    ) + fadeIn(tween(durationMillis = McTheme.Motion.base))
                                } else {
                                    slideInHorizontally(
                                        tween(durationMillis = McTheme.Motion.base), { -kaymaPx }
                                    ) + fadeIn(tween(durationMillis = McTheme.Motion.base))
                                }
                                val exit = if (targetState > initialState) {
                                    slideOutHorizontally(
                                        tween(durationMillis = McTheme.Motion.base), { -kaymaPx }
                                    ) + fadeOut(tween(durationMillis = McTheme.Motion.base))
                                } else {
                                    slideOutHorizontally(
                                        tween(durationMillis = McTheme.Motion.base), { kaymaPx }
                                    ) + fadeOut(tween(durationMillis = McTheme.Motion.base))
                                }
                                enter togetherWith exit
                            }
                        ) { targetTab ->
                            when (targetTab) {
                                0 -> CcConsoleScaffold {
                                    GarageTab(
                                        activeBike = activeBike,
                                        garageBikes = garageBikes,
                                        onSelectBike = onSelectBike,
                                        onSaveBike = onSaveBike,
                                        onDeleteBike = onDeleteBike,
                                        onRestoreBike = onRestoreBike
                                    )
                                }
                                1 -> GalleryTab(
                                    prefs = prefs,
                                    catalog = gaugeCatalog,
                                    selectedSkinId = currentSpec.skinId,
                                    activeBike = activeBike,
                                    session = session,
                                    language = language,
                                    onSelectGauge = onSelectGauge,
                                    onPrefsChange = onPrefsChange,
                                    onToggleFavorite = { skinId ->
                                        onPrefsChange { p ->
                                            val favs = p.favoriteSkinIds.toMutableList()
                                            if (!favs.remove(skinId)) favs.add(skinId)
                                            p.copy(favoriteSkinIds = favs)
                                        }
                                    }
                                )
                                2 -> CcConsoleScaffold {
                                    SimulatorTab(
                                        simulation = simulation,
                                        activeBike = activeBike,
                                        spec = currentSpec,
                                        prefs = prefs,
                                        session = session,
                                        language = language,
                                        onAdminUnlocked = { tab = ControlCenterShell.ADMIN_SECTION }
                                    )
                                }
                                3 -> CcConsoleScaffold {
                                    SettingsTab(
                                        prefs = prefs,
                                        session = session,
                                        useMph = prefs.useMph,
                                        onPrefsChange = onPrefsChange,
                                        telemetry = liveTelemetry,
                                        language = language,
                                        activeBike = activeBike,
                                        onZeroCalibrateNow = onZeroCalibrateNow,
                                        onResetGarage = onResetGarage,
                                        onReplayLaunch = onReplayLaunch,
                                        onResetOdometer = onResetOdometer
                                    )
                                }
                                4 -> CcConsoleScaffold {
                                    RideDataTab(
                                        session = session,
                                        telemetry = liveTelemetry,
                                        rideRevision = rideRevision,
                                        activeBike = activeBike,
                                        fuelLevelRatio = prefs.fuelLevelRatio,
                                        fuelUnitCode = prefs.fuelUnitCode,
                                        serviceIntervalKm = prefs.serviceIntervalKm,
                                        lastServiceOdometerKm = prefs.lastServiceOdometerKm,
                                        useMph = prefs.useMph,
                                        onResetTripA = session::resetTripA,
                                        onResetTripB = session::resetTripB,
                                        onResetPeaks = session::resetPeaks,
                                        onResetDrag = session::resetDragRecords,
                                        onMarkServiced = {
                                            onPrefsChange { it.copy(lastServiceOdometerKm = session.odometerKm) }
                                        },
                                        onServiceIntervalChange = { km ->
                                            onPrefsChange { it.copy(serviceIntervalKm = km) }
                                        }
                                    )
                                }
                                5 -> NavSection(
                                    telemetry = liveTelemetry,
                                    useMph = prefs.useMph,
                                    language = language
                                )
                                6 -> StudioSection(
                                    prefs = prefs,
                                    activeBike = activeBike,
                                    session = session,
                                    language = language,
                                    onPrefsChange = onPrefsChange,
                                    onSelectGauge = onSelectGauge
                                )
                                ControlCenterShell.ADMIN_SECTION -> AdminTab(
                                    admin = admin,
                                    prefs = prefs,
                                    language = language,
                                    simulation = simulation
                                )
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlCenterHeader(
    activeBike: BikeMechanicalProfile,
    currentSpec: DeclarativeGaugeSpec,
    prefs: ClusterPreferences,
    session: RideSessionState,
    language: AppLanguage,
    telemetry: UnifiedTelemetryState,
    useMph: Boolean,
    compact: Boolean,
    onClose: () -> Unit,
    adminUnlocked: Boolean,
    onOpenAdmin: () -> Unit
) {
    val speedValue = (telemetry.trueSpeedKmh * if (useMph) 0.621371 else 1.0).roundToInt()
    val batteryPercent by DeviceStatus.batteryPercent.collectAsState()
    val charging by DeviceStatus.charging.collectAsState()
    var adminMenuExpanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Colors.panel, lerp(Colors.panel, Colors.bg, 0.55f))
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dim.hair)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Colors.accent.copy(alpha = 0.7f), Color.Transparent)
                    )
                )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dim.header)
                .padding(horizontal = Space.xl),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GaugeThumbnail(
                spec = currentSpec,
                prefs = prefs,
                session = session,
                telemetry = telemetry,
                activeBike = activeBike,
                language = language,
                modifier = Modifier
                    .width(Dim.n72)
                    .height(Dim.n44)
            )
            Spacer(Modifier.width(Space.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MOTOCROSS",
                    color = Colors.text,
                    fontWeight = FontWeight.Black,
                    fontSize = if (compact) Type.titleLg else Type.subtitle,
                    letterSpacing = Tracking.widest,
                    maxLines = 1
                )
                Text(
                    text = if (compact) {
                        "CONTROL CENTER  ·  USTLABS"
                    } else {
                        "CONTROL CENTER  ·  ${OemGaugeCatalog.allModels.size} OEM CLUSTERS  ·  VIRTUAL ECU"
                    },
                    color = Colors.muted,
                    fontSize = Type.tiny,
                    letterSpacing = Tracking.normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!compact) {
                CcHeaderReadout("SPEED", "$speedValue", if (useMph) "MPH" else "KM/H", Colors.text)
                CcHeaderDivider()
                CcHeaderReadout("GEAR", telemetry.gearDisplayString, "", Colors.info)
                CcHeaderDivider()
                CcHeaderReadout(
                    "RPM",
                    "${telemetry.actualEngineRpm.roundToInt()}",
                    "",
                    shiftTone(telemetry.shiftLightState)
                )
                CcHeaderDivider()
                CcHeaderReadout(
                    "SHIFT",
                    telemetry.shiftLightState.shortLabel(),
                    "",
                    shiftTone(telemetry.shiftLightState)
                )
                CcHeaderDivider()
                CcHeaderReadout(
                    "BATTERY",
                    if (batteryPercent < 0) "--" else "$batteryPercent",
                    if (batteryPercent < 0) "" else "%",
                    when {
                        charging -> Colors.ok
                        batteryPercent in 0..14 -> Colors.danger
                        batteryPercent in 15..29 -> Colors.warn
                        else -> Colors.text
                    }
                )
                Spacer(Modifier.width(Space.xl))
            }
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(Radius.ml),
                border = BorderStroke(Dim.stroke, Colors.danger.copy(alpha = 0.45f)),
                modifier = Modifier.clickable { onClose() }
            ) {
                Text(
                    text = "✕  " + LocalizationManager.getString(StringKey.ACTION_RETURN_CLUSTER, language),
                    color = Colors.dangerSoft,
                    fontSize = if (compact) Type.caption else Type.body,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = if (compact) Space.md else Space.xl, vertical = Space.m7)
                )
            }
            Spacer(Modifier.width(Space.md))
            Box(modifier = Modifier.wrapContentSize()) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable {
                        if (ControlCenterShell.adminMenuItem(adminUnlocked) != null) {
                            adminMenuExpanded = true
                        }
                    }
                ) {
                    Text(
                        text = "⋯",
                        color = Colors.text,
                        fontSize = if (compact) Type.caption else Type.body,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = if (compact) Space.md else Space.xl, vertical = Space.m7)
                    )
                }
                DropdownMenu(
                    expanded = adminMenuExpanded,
                    onDismissRequest = { adminMenuExpanded = false }
                ) {
                    ControlCenterShell.adminMenuItem(adminUnlocked)?.let { label ->
                        DropdownMenuItem(
                            onClick = {
                                adminMenuExpanded = false
                                onOpenAdmin()
                            },
                            text = {
                                Text(
                                    text = label,
                                    color = Colors.accent,
                                    fontSize = Type.bodyLg,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        }
        if (compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Space.xl, end = Space.xl, bottom = Space.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActiveBikeBadge(activeBike, language, Modifier.weight(1f, fill = false))
                Spacer(Modifier.weight(1f))
                CcHeaderReadout("SPD", "$speedValue", if (useMph) "MPH" else "KM/H", Colors.text)
                Spacer(Modifier.width(Space.lg))
                CcHeaderReadout("GEAR", telemetry.gearDisplayString, "", Colors.info)
                Spacer(Modifier.width(Space.lg))
                CcHeaderReadout(
                    "RPM",
                    "${telemetry.actualEngineRpm.roundToInt()}",
                    "",
                    shiftTone(telemetry.shiftLightState)
                )
            }
        }
    }
}

/**
 * Başlıktaki canlı kadran küçük görseli: seçili göstergeyi gerçek telemetriyle
 * çizer. 72×44 dp'de okunmaz ama "hangi kadran takılı" sorusunu bir bakışta
 * yanıtlar; tam ekran çizimle aynı renderer'ı kullanır.
 */
@Composable
private fun GaugeThumbnail(
    spec: DeclarativeGaugeSpec,
    prefs: ClusterPreferences,
    session: RideSessionState,
    telemetry: UnifiedTelemetryState,
    activeBike: BikeMechanicalProfile,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.s))
            .background(Colors.bg0)
            .border(Dim.stroke, Colors.border, RoundedCornerShape(Radius.s))
    ) {
        OemClusterCanvasRenderer(
            spec = spec,
            subModeIndex = prefs.selectedSubModeIndex,
            telemetry = telemetry,
            rpmScalingMode = prefs.rpmScalingMode,
            wheelieDisplayMode = prefs.wheelieDisplayMode,
            useMph = prefs.useMph,
            useFahrenheit = prefs.useFahrenheit,
            clock24h = prefs.clock24h,
            fuelUnitCode = prefs.fuelUnitCode,
            chromaKeyGreenScreen = false,
            oledPixelShiftOffset = androidx.compose.ui.geometry.Offset.Zero,
            language = language,
            tripKm = session.tripAKm,
            odometerKm = session.odometerKm,
            sessionKm = session.sessionKm,
            tripBKm = session.tripBKm,
            showStatusRail = prefs.showStatusRail,
            activeBike = activeBike,
            best0to60Sec = session.best0to60Sec,
            best0to100Sec = session.best0to100Sec,
            peakSpeedKmh = session.peakSpeedKmh,
            peakLeanLeftDeg = session.peakLeanLeftDeg,
            peakLeanRightDeg = session.peakLeanRightDeg,
            avgSpeedKmh = session.avgSpeedKmh,
            rideTimeSeconds = session.rideTimeSeconds,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun CcHeaderReadout(
    label: String,
    value: String,
    unit: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = label,
            color = Colors.muted.copy(alpha = 0.8f),
            fontSize = Type.micro,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = Tracking.wide,
            maxLines = 1
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = accent,
                fontSize = Type.subtitle,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                lineHeight = Type.subtitle,
                maxLines = 1
            )
            if (unit.isNotBlank()) {
                Spacer(Modifier.width(Space.xxs))
                Text(
                    text = unit,
                    color = Colors.muted,
                    fontSize = Type.micro,
                    modifier = Modifier.padding(bottom = Space.xxs)
                )
            }
        }
    }
}

@Composable
private fun CcHeaderDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = Space.lg)
            .width(Dim.stroke)
            .height(Dim.n26)
            .background(Colors.border)
    )
}

/**
 * Kabuk sabit bölümleri. Sırası değiştirilmez; [ControlCenterScreen] içindeki
 * `when (tab)` bu sıraya bağlıdır. ADMIN bu listede degildir —
 * [ControlCenterShell.ADMIN_SECTION] (-1) sentineli ile sadece menüden açılır
 * ve ray/şeritte hiçbir zaman seçili gözükmez.
 */
internal enum class ShellSection(val number: String, val label: String, val detail: String) {
    GARAGE("01", "GARAGE", "BIKES"),
    RIDE("02", "RIDE", "DASHBOARDS"),
    ENGINE("03", "ENGINE", "BENCH"),
    SETUP("04", "SETUP", "PREFERENCES"),
    DATA("05", "DATA", "TELEMETRY"),
    NAV("06", "NAV", "U2"),
    STUDIO("07", "STUDIO", "U4")
}

/**
 * Kontrol merkezi kabuk modeli. [sections] dizedeki yedi sabit sekme;
 * [ADMIN_SECTION] (-1) yalnızca kilit açıkken menüden erişilebilir.
 */
internal object ControlCenterShell {
    val sections = ShellSection.entries
    const val ADMIN_LABEL = "ADMIN"
    const val ADMIN_SECTION = -1
    fun adminMenuItem(unlocked: Boolean): String? = if (unlocked) ADMIN_LABEL else null
}

@Composable
private fun ControlCenterNavRail(
    tab: Int,
    onTab: (Int) -> Unit
) {
    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(Dim.n198)
                .fillMaxHeight()
                .background(Colors.bg.copy(alpha = 0.5f))
                // Kısa/yatay ekranlarda (ör. 2400x1080) 5. sekme ("Simülatör")
                // ekranın altında kalıyordu; kaydırma olmadan erişilemiyordu.
                .verticalScroll(rememberScrollState())
                .padding(start = Space.n4, end = Space.n4, top = Space.xl, bottom = Space.xl2)
        ) {
            Text(
                text = "NAVIGATION",
                color = Colors.muted.copy(alpha = 0.55f),
                fontSize = Type.micro,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = Tracking.wider,
                modifier = Modifier.padding(start = Space.xxs, bottom = Space.md)
            )
            ControlCenterShell.sections.forEachIndexed { index, section ->
                val selected = tab == index
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Space.xxs)
                        .clip(RoundedCornerShape(Radius.m))
                        .background(if (selected) Colors.panel2 else Color.Transparent)
                        .clickable { onTab(index) }
                        .padding(vertical = Space.n9),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(Dim.n2)
                            .height(Dim.n22)
                            .background(
                                if (selected) Colors.accent else Color.Transparent,
                                RoundedCornerShape(Radius.xs)
                            )
                    )
                    Spacer(Modifier.width(Space.md))
                    Text(
                        text = section.number,
                        color = if (selected) Colors.accent else Colors.muted.copy(alpha = 0.55f),
                        fontSize = Type.label,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.width(Space.n9))
                    Column {
                        Text(
                            text = section.label,
                            color = if (selected) Colors.text else Colors.muted,
                            fontSize = Type.caption,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = section.detail,
                            color = Colors.muted.copy(alpha = 0.5f),
                            fontSize = Type.micro,
                            letterSpacing = Tracking.snug,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(Dim.stroke)
                .fillMaxHeight()
                .background(Colors.border.copy(alpha = 0.7f))
        )
    }
}

@Composable
private fun ControlCenterTabStrip(
    tab: Int,
    onTab: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Colors.panel.copy(alpha = 0.35f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Space.n4),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlCenterShell.sections.forEachIndexed { index, section ->
            val selected = tab == index
            Column(
                modifier = Modifier
                    .clickable { onTab(index) }
                    .padding(horizontal = Space.n11, vertical = Space.n4),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = section.number,
                        color = if (selected) Colors.accent else Colors.muted.copy(alpha = 0.55f),
                        fontSize = Type.tiny,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.width(Space.n6))
                    Text(
                        text = section.label,
                        color = if (selected) Colors.text else Colors.muted,
                        fontSize = Type.body,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(Space.n6))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dim.n2)
                        .background(
                            if (selected) Colors.accent else Color.Transparent,
                            RoundedCornerShape(Radius.xs)
                        )
                )
            }
        }
    }
}

/**
 * NAV / STUDIO gibi henüz içeriklenmemiş bölümlerin sade boş-durum yüzü.
 * [ShellSection] etiketini büyük, detayını (ör. "U2" / "U4") muted olarak gösterir.
 */
@Composable
private fun CcEmptySection(section: ShellSection) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = section.label,
            color = Colors.muted,
            fontSize = Type.display,
            fontWeight = FontWeight.Black,
            letterSpacing = Tracking.widest,
            maxLines = 1
        )
        Spacer(Modifier.height(Space.m))
        Text(
            text = section.detail,
            color = CcColors.muted.copy(alpha = 0.6f),
            fontSize = McTheme.Type.label,
            fontFamily = FontFamily.Monospace,
            maxLines = 1
        )
    }
}

@Composable
private fun ActiveBikeBadge(
    bike: BikeMechanicalProfile,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.ml))
            .background(
                Brush.horizontalGradient(
                    listOf(Colors.ok.copy(alpha = 0.12f), Colors.panel2)
                )
            )
            .border(Dim.stroke, Colors.ok.copy(alpha = 0.35f), RoundedCornerShape(Radius.ml))
            .padding(horizontal = Space.n11, vertical = Space.m7),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(Space.m7)
                .background(Colors.ok, RoundedCornerShape(Radius.s))
        )
        Spacer(Modifier.width(Space.m7))
        Column {
            Text(
                text = LocalizationManager.getString(StringKey.LABEL_ACTIVE_BIKE, language),
                color = Colors.ok.copy(alpha = 0.85f),
                fontSize = Type.tiny,
                letterSpacing = Tracking.normal,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${bike.brand} ${bike.modelName}",
                color = Colors.text,
                fontSize = Type.caption,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = Dim.n260)
            )
        }
    }
}

// =====================================================================
// GARAJ
// =====================================================================

@Composable
private fun GarageTab(
    activeBike: BikeMechanicalProfile,
    garageBikes: List<BikeMechanicalProfile>,
    onSelectBike: (String) -> Unit,
    onSaveBike: (BikeMechanicalProfile) -> Unit,
    onDeleteBike: (String) -> Unit,
    onRestoreBike: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var editingId by remember(activeBike.profileId) { mutableStateOf(activeBike.profileId) }
    val editing = garageBikes.firstOrNull { it.profileId == editingId } ?: activeBike
    val isFactory = BikeDatabaseRepository.isFactoryPreset(editing.profileId)
    var editSession by remember { mutableIntStateOf(0) }

    var brandText by remember(editing, editSession) { mutableStateOf(editing.brand) }
    var modelText by remember(editing, editSession) { mutableStateOf(editing.modelName) }
    var yearText by remember(editing, editSession) { mutableStateOf(editing.modelYear.toString()) }
    var engineIndex by remember(editing, editSession) {
        mutableIntStateOf(EngineFiringConfig.entries.indexOf(editing.engineConfig).coerceAtLeast(0))
    }
    var idleText by remember(editing, editSession) { mutableStateOf(editing.idleRpm.roundToInt().toString()) }
    var torqueRpmText by remember(editing, editSession) { mutableStateOf(editing.maxTorqueRpm.roundToInt().toString()) }
    var torqueNmText by remember(editing, editSession) { mutableStateOf(editing.maxTorqueNm.roundToInt().toString()) }
    var powerRpmText by remember(editing, editSession) { mutableStateOf(editing.maxPowerRpm.roundToInt().toString()) }
    var powerHpText by remember(editing, editSession) { mutableStateOf(editing.maxPowerHp.roundToInt().toString()) }
    var redlineText by remember(editing, editSession) { mutableStateOf(editing.redlineRpm.roundToInt().toString()) }
    var limiterText by remember(editing, editSession) { mutableStateOf(editing.revLimiterRpm.roundToInt().toString()) }
    var cdaText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.2f", editing.dragCoefficientAreaCdA)) }
    var frontTeethText by remember(editing, editSession) { mutableStateOf(editing.frontSprocketTeeth.toString()) }
    var rearTeethText by remember(editing, editSession) { mutableStateOf(editing.rearSprocketTeeth.toString()) }
    var primaryText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.3f", editing.primaryReductionRatio)) }
    var gearCount by remember(editing, editSession) {
        mutableIntStateOf(editing.transmissionGearCount.coerceIn(4, 8))
    }
    var transmissionTypeIndex by remember(editing, editSession) {
        mutableIntStateOf(TransmissionType.entries.indexOf(editing.transmissionType).coerceAtLeast(0))
    }
    var finalDriveIndex by remember(editing, editSession) {
        mutableIntStateOf(FinalDriveType.entries.indexOf(editing.finalDriveType).coerceAtLeast(0))
    }
    var slipperClutch by remember(editing, editSession) { mutableStateOf(editing.hasSlipperClutch) }
    var displacementText by remember(editing, editSession) { mutableStateOf(editing.displacementCc.toString()) }
    var boreText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.1f", editing.boreMm)) }
    var strokeText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.1f", editing.strokeMm)) }
    var compressionText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.1f", editing.compressionRatio)) }
    var wheelbaseText by remember(editing, editSession) { mutableStateOf(editing.wheelbaseMm.roundToInt().toString()) }
    var seatHeightText by remember(editing, editSession) { mutableStateOf(editing.seatHeightMm.roundToInt().toString()) }
    var fuelTankText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.1f", editing.fuelTankCapacityLiters)) }
    var consumptionText by remember(editing, editSession) { mutableStateOf(String.format(Locale.US, "%.1f", editing.avgFuelConsumptionLPer100Km)) }
    var wetMassText by remember(editing, editSession) { mutableStateOf(editing.bikeWetMassKg.roundToInt().toString()) }
    var riderMassText by remember(editing, editSession) { mutableStateOf(editing.riderAndCargoMassKg.roundToInt().toString()) }
    var gearTexts by remember(editing, editSession) {
        mutableStateOf((0 until 8).map { idx -> String.format(Locale.US, "%.3f", editing.gearRatios.getOrElse(idx) { 1.0 }) })
    }
    var rearTireText by remember(editing, editSession) { mutableStateOf(editing.rearTire.toSpecString()) }
    var frontTireText by remember(editing, editSession) { mutableStateOf(editing.frontTire.toSpecString()) }
    var confirmDelete by remember(editing.profileId) { mutableStateOf(false) }
    var savedFlash by remember { mutableStateOf(false) }

    LaunchedEffect(savedFlash) {
        if (savedFlash) {
            delay(1600)
            savedFlash = false
        }
    }

    fun number(text: String, fallback: Double): Double =
        text.replace(',', '.').trim().toDoubleOrNull() ?: fallback

    fun integer(text: String, fallback: Int): Int =
        text.trim().toIntOrNull() ?: fallback

    fun tire(text: String, fallback: TireSpecification): TireSpecification {
        val looksValid = Regex("""\d{3}\s*/\s*\d{2}\s*[A-Za-z]*\s*\d{2}""").containsMatchIn(text)
        return if (looksValid) {
            TireSpecification.parse(text, fallback.staticSquishFactor)
        } else {
            fallback
        }
    }

    fun buildDraft(): BikeMechanicalProfile {
        val count = gearCount.coerceIn(1, 8)
        val ratios = (0 until count).map { index ->
            number(
                gearTexts.getOrElse(index) { "1.000" },
                editing.gearRatios.getOrElse(index) { 1.0 }
            ).coerceIn(0.30, 4.80)
        }
        val wetMass = number(wetMassText, editing.bikeWetMassKg).coerceIn(65.0, 500.0)
        val riderMass = number(riderMassText, editing.riderAndCargoMassKg).coerceIn(40.0, 220.0)

        val draft = editing.copy(
            brand = brandText.trim().ifEmpty { editing.brand },
            modelName = modelText.trim().ifEmpty { editing.modelName },
            modelYear = integer(yearText, editing.modelYear).coerceIn(1900, 2100),
            engineConfig = EngineFiringConfig.entries[engineIndex.coerceIn(0, EngineFiringConfig.entries.lastIndex)],
            frontSprocketTeeth = integer(frontTeethText, editing.frontSprocketTeeth).coerceIn(8, 80),
            rearSprocketTeeth = integer(rearTeethText, editing.rearSprocketTeeth).coerceIn(8, 90),
            primaryReductionRatio = number(primaryText, editing.primaryReductionRatio).coerceIn(0.8, 3.5),
            gearRatios = ratios,
            transmissionGearCount = count,
            transmissionType = TransmissionType.entries.getOrElse(transmissionTypeIndex) { TransmissionType.MANUAL_SEQUENTIAL },
            finalDriveType = FinalDriveType.entries.getOrElse(finalDriveIndex) { FinalDriveType.CHAIN },
            hasSlipperClutch = slipperClutch,
            displacementCc = integer(displacementText, editing.displacementCc).coerceIn(50, 2500),
            boreMm = number(boreText, editing.boreMm).coerceIn(20.0, 150.0),
            strokeMm = number(strokeText, editing.strokeMm).coerceIn(20.0, 150.0),
            compressionRatio = number(compressionText, editing.compressionRatio).coerceIn(5.0, 25.0),
            wheelbaseMm = number(wheelbaseText, editing.wheelbaseMm).coerceIn(1200.0, 2300.0),
            seatHeightMm = number(seatHeightText, editing.seatHeightMm).coerceIn(600.0, 1050.0),
            fuelTankCapacityLiters = number(fuelTankText, editing.fuelTankCapacityLiters).coerceIn(2.0, 60.0),
            avgFuelConsumptionLPer100Km = number(consumptionText, editing.avgFuelConsumptionLPer100Km).coerceIn(1.0, 30.0),
            bikeWetMassKg = wetMass,
            riderAndCargoMassKg = riderMass,
            totalMassKg = (wetMass + riderMass).coerceIn(80.0, 600.0),
            rearTire = tire(rearTireText, editing.rearTire),
            frontTire = tire(frontTireText, editing.frontTire),
            idleRpm = number(idleText, editing.idleRpm).coerceIn(600.0, 3000.0),
            maxTorqueRpm = number(torqueRpmText, editing.maxTorqueRpm).coerceIn(2000.0, 15000.0),
            maxTorqueNm = number(torqueNmText, editing.maxTorqueNm).coerceIn(10.0, 250.0),
            maxPowerRpm = number(powerRpmText, editing.maxPowerRpm).coerceIn(3000.0, 17000.0),
            maxPowerHp = number(powerHpText, editing.maxPowerHp).coerceIn(5.0, 350.0),
            redlineRpm = number(redlineText, editing.redlineRpm).coerceIn(4000.0, 18000.0),
            revLimiterRpm = number(limiterText, editing.revLimiterRpm).coerceIn(4500.0, 19000.0),
            dragCoefficientAreaCdA = number(cdaText, editing.dragCoefficientAreaCdA).coerceIn(0.20, 0.90)
        )
        return BikePresetCatalog.withRegeneratedTorqueCurve(
            draft.copy(revLimiterRpm = draft.revLimiterRpm.coerceAtLeast(draft.redlineRpm + 150.0))
        )
    }

    val draft = buildDraft()
    val filtered = remember(garageBikes, query) {
        val q = query.trim()
        if (q.isBlank()) garageBikes
        else garageBikes.filter {
            it.brand.contains(q, ignoreCase = true) ||
                it.modelName.contains(q, ignoreCase = true) ||
                it.profileId.contains(q, ignoreCase = true)
        }
    }

    // Kompakt motor seçici: eskiden 230 dp'lik sabit liste sütunu editörü
    // sıkıştırıyordu. Artık arama + tek satır yatay şerit, editöre tam genişlik.
    val bikeSelector: @Composable (Modifier) -> Unit = { selectorModifier ->
        Column(modifier = selectorModifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CcTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Garajda ara: marka, model, profil kimliği",
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                CcSmallButton(
                    text = "+ YENİ PROFİL",
                    onClick = {
                        val newId = "custom_" + System.currentTimeMillis()
                        val fresh = BikePresetCatalog.withRegeneratedTorqueCurve(
                            activeBike.copy(
                                profileId = newId,
                                brand = activeBike.brand,
                                modelName = "Yeni Profil",
                                modelYear = 2026
                            )
                        )
                        onSaveBike(fresh)
                        editingId = newId
                    }
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filtered.size} motor · ${garageBikes.count { !BikeDatabaseRepository.isFactoryPreset(it.profileId) }} özel",
                    color = CcColors.muted,
                    fontSize = 9.sp,
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    lazyItems(filtered, key = { it.profileId }) { bike ->
                        val selectedForEdit = bike.profileId == editing.profileId
                        val isActive = bike.profileId == activeBike.profileId
                        Surface(
                            color = when {
                                selectedForEdit -> Color(0xFF241708)
                                isActive -> Color(0xFF12211A)
                                else -> CcColors.panel2
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                if (selectedForEdit) 1.5.dp else 1.dp,
                                when {
                                    selectedForEdit -> CcColors.orange
                                    isActive -> CcColors.green.copy(alpha = 0.65f)
                                    else -> CcColors.border
                                }
                            ),
                            modifier = Modifier
                                .widthIn(max = 196.dp)
                                .clickable { editingId = bike.profileId }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .background(CcColors.green, RoundedCornerShape(50))
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                Column {
                                    Text(
                                        text = "${bike.brand} ${bike.modelName}",
                                        color = CcColors.text,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${bike.modelYear} · ${bike.frontSprocketTeeth}/${bike.rearSprocketTeeth} · ${bike.gearRatios.size}V",
                                        color = CcColors.muted,
                                        fontSize = 8.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val bikeEditorPane: @Composable (Modifier) -> Unit = { paneModifier ->
        LazyColumn(
            modifier = paneModifier,
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                CcPanel(
                    title = "${editing.brand} ${editing.modelName}",
                    subtitle = if (isFactory) {
                        "Fabrika profili  ·  düzenlemeler bu cihazda saklanır  ·  ${editing.profileId}"
                    } else {
                        "Özel profil  ·  ${editing.profileId}"
                    }
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (editing.profileId != activeBike.profileId) {
                            CcSmallButton(
                                text = "● AKTİF MOTOR YAP",
                                onClick = { onSelectBike(editing.profileId) }
                            )
                        }
                        Button(
                            onClick = {
                                onSaveBike(buildDraft())
                                savedFlash = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (savedFlash) CcColors.green else CcColors.orange
                            ),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (savedFlash) "KAYDEDİLDİ ✓" else "KAYDET VE UYGULA",
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        CcSmallButton(
                            text = "DEĞİŞİKLİKLERİ GERİ AL",
                            onClick = { editSession++ }
                        )
                        if (isFactory) {
                            CcSmallButton(
                                text = "FABRİKA DEĞERLERİNE DÖN",
                                onClick = { onRestoreBike(editing.profileId) }
                            )
                        }
                        CcSmallButton(
                            text = "SİL",
                            onClick = { confirmDelete = true },
                            danger = true
                        )
                    }
                    if (confirmDelete) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF2A0E12))
                                .padding(9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isFactory) {
                                    "Bu fabrika profili garajdan kaldırılacak. Ayarlar menüsünden fabrika garajına dönebilirsiniz."
                                } else {
                                    "Bu özel profil kalıcı olarak silinecek."
                                },
                                color = Color(0xFFFF8A80),
                                fontSize = 10.sp,
                                modifier = Modifier.weight(1f)
                            )
                            CcSmallButton(
                                text = "EMİNİM, SİL",
                                onClick = {
                                    confirmDelete = false
                                    onDeleteBike(editing.profileId)
                                },
                                danger = true
                            )
                            CcSmallButton(text = "VAZGEÇ", onClick = { confirmDelete = false })
                        }
                    }
                }
            }

            item {
                CcPanel(
                    title = "🏷  KİMLİK VE MOTOR MİMARİSİ",
                    subtitle = "Marka, model, yıl ve ateşleme düzeni akustik devir analizini de belirler"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("MARKA", brandText, { brandText = it }, Modifier.weight(0.9f))
                        GarageField("MODEL", modelText, { modelText = it }, Modifier.weight(1.5f))
                        GarageField("YIL", yearText, { yearText = it }, Modifier.weight(0.6f))
                    }
                    Spacer(Modifier.height(9.dp))
                    CcChoiceRow(
                        title = "Motor / ateşleme düzeni",
                        options = EngineFiringConfig.entries.map { it.displayName },
                        selectedIndex = engineIndex,
                        onSelect = { engineIndex = it }
                    )
                }
            }

            item {
                CcPanel(
                    title = "🔥  MOTOR EĞRİSİ VE LİMİTLER",
                    subtitle = "Tork eğrisi bu tepe değerlerinden fiziksel P = T·ω bağıntısıyla yeniden üretilir"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("RÖLANTİ", idleText, { idleText = it }, Modifier.weight(1f))
                        GarageField("MAKS TORK RPM", torqueRpmText, { torqueRpmText = it }, Modifier.weight(1f))
                        GarageField("MAKS TORK Nm", torqueNmText, { torqueNmText = it }, Modifier.weight(1f))
                        GarageField("MAKS GÜÇ RPM", powerRpmText, { powerRpmText = it }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("MAKS GÜÇ HP", powerHpText, { powerHpText = it }, Modifier.weight(1f))
                        GarageField("REDLINE RPM", redlineText, { redlineText = it }, Modifier.weight(1f))
                        GarageField("KESİCİ RPM", limiterText, { limiterText = it }, Modifier.weight(1f))
                        GarageField("CdA m²", cdaText, { cdaText = it }, Modifier.weight(1f))
                    }
                }
            }

            item {
                CcPanel(
                    title = "🔧  MOTOR BLOĞU",
                    subtitle = "Silindir hacmi ve yanma odası — piston hızı ve tepe güç hesabında kullanılır"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("HACİM cc", displacementText, { displacementText = it }, Modifier.weight(1f))
                        GarageField("ÇAP mm", boreText, { boreText = it }, Modifier.weight(1f))
                        GarageField("STROK mm", strokeText, { strokeText = it }, Modifier.weight(1f))
                        GarageField("SKIM. ORAN", compressionText, { compressionText = it }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "Piston hızı (redline): ${String.format(Locale.US, "%.1f", draft.meanPistonSpeedMs(draft.redlineRpm))} m/s  ·  " +
                            "Hacim/bore/strok: ${draft.displacementCc} cc · ${String.format(Locale.US, "%.1f", draft.boreMm)}×${String.format(Locale.US, "%.1f", draft.strokeMm)} mm",
                        color = CcColors.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            item {
                CcPanel(
                    title = "🏁  ŞANZIMAN VE SON AKTARMA",
                    subtitle = "Vites sayısı, geçiş karakteri ve verim — vites ve akustik senkronizasyonu"
                ) {
                    CcChoiceRow(
                        title = "Vites sayısı",
                        options = listOf("4", "5", "6", "7", "8"),
                        selectedIndex = (gearCount - 4).coerceIn(0, 4),
                        onSelect = { idx -> gearCount = idx + 4 }
                    )
                    Spacer(Modifier.height(8.dp))
                    CcChoiceRow(
                        title = "Şanzıman tipi",
                        options = TransmissionType.entries.map { it.displayName },
                        selectedIndex = transmissionTypeIndex.coerceIn(0, TransmissionType.entries.lastIndex),
                        onSelect = { transmissionTypeIndex = it }
                    )
                    Spacer(Modifier.height(8.dp))
                    CcChoiceRow(
                        title = "Son aktarma",
                        options = FinalDriveType.entries.map { it.displayName },
                        selectedIndex = finalDriveIndex.coerceIn(0, FinalDriveType.entries.lastIndex),
                        onSelect = { finalDriveIndex = it }
                    )
                    Spacer(Modifier.height(8.dp))
                    CcSwitchRow(
                        title = "Kaydırmalı debriyaj (Slipper)",
                        description = "Ani vites küçültmede arka teker stabilitesi — tork kesintisi ve rev-match profili",
                        checked = slipperClutch,
                        onChange = { slipperClutch = it }
                    )
                }
            }

            item {
                CcPanel(
                    title = "⛽  YAKIT DEPOSU VE MENZİL",
                    subtitle = "Depo kapasitesi ve ortalama tüketim — tam depo menzili"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("DEPO LİTRE", fuelTankText, { fuelTankText = it }, Modifier.weight(1f))
                        GarageField("TÜKETİM L/100", consumptionText, { consumptionText = it }, Modifier.weight(1f))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("TAM DEPO MENZİL", color = CcColors.muted, fontSize = 8.sp, letterSpacing = 0.5.sp)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${draft.fullTankRangeKm.roundToInt()} km",
                                color = CcColors.orange,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            item {
                CcPanel(
                    title = "🏗  ŞASİ, AĞIRLIK VE KOLTUK",
                    subtitle = "Aks mesafesi, sele yüksekliği ve yük dağılımı — teker ve yatış fiziği"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("AKS MM", wheelbaseText, { wheelbaseText = it }, Modifier.weight(1f))
                        GarageField("SELE MM", seatHeightText, { seatHeightText = it }, Modifier.weight(1f))
                        GarageField("MOTOSİKLET kg", wetMassText, { wetMassText = it }, Modifier.weight(1f))
                        GarageField("SÜRÜCÜ kg", riderMassText, { riderMassText = it }, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "Toplam (motosiklet+sürücü): ${draft.totalMassKg.roundToInt()} kg  ·  " +
                            "Yük dağılımı ≈ ${(draft.riderAndCargoMassKg / draft.totalMassKg * 100).roundToInt()}% sürücü  ·  " +
                            "Güç/ağırlık: ${String.format(Locale.US, "%.2f", draft.maxPowerHp / draft.totalMassKg)} hp/kg",
                        color = CcColors.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            item {
                CcPanel(
                    title = "⚙  AKTARMA, DİŞLİ VE LASTİK",
                    subtitle = "Hız, vites ve devir hesabının tek kaynağı: bu mekanik profil"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarageField("ÖN DİŞLİ Z", frontTeethText, { frontTeethText = it }, Modifier.weight(1f))
                        GarageField("ARKA DİŞLİ Z", rearTeethText, { rearTeethText = it }, Modifier.weight(1f))
                        GarageField("BİRİNCİL ORAN", primaryText, { primaryText = it }, Modifier.weight(1f))
                        GarageField("ARKA LASTİK", rearTireText, { rearTireText = it }, Modifier.weight(1.5f))
                        GarageField("ÖN LASTİK", frontTireText, { frontTireText = it }, Modifier.weight(1.5f))
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = "VİTES ORANLARI (1 → ${gearCount.coerceIn(4, 8)})",
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in 0 until gearCount.coerceIn(4, 8)) {
                            GarageField(
                                "${i + 1}. VİTES",
                                gearTexts.getOrElse(i) { "1.000" },
                                { value ->
                                    gearTexts = gearTexts.toMutableList().also { list ->
                                        while (list.size < 8) list.add("1.000")
                                        list[i] = value
                                    }
                                },
                                Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                CcPanel(
                    title = "📊  CANLI HESAP ÖNİZLEMESİ",
                    subtitle = "Kaydetmeden önce yeni değerlerin redline hızları ve optimum vites devirleri"
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        val speeds = draft.theoreticalSpeedTableKmh()
                        val shifts = draft.computeAllOptimalShiftRpms()
                        for (i in 0 until draft.effectiveGearCount) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CcColors.panel2)
                                    .padding(horizontal = 5.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${i + 1}. VİTES",
                                    color = CcColors.orange,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${(speeds.getOrElse(i) { 0.0 }).roundToInt()}",
                                    color = CcColors.text,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("km/h", color = CcColors.muted, fontSize = 7.sp)
                                Text(
                                    text = "▲ ${(shifts.getOrElse(i) { 0.0 }).roundToInt()}",
                                    color = CcColors.cyan,
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = "Son hız teorik: ${draft.theoreticalSpeedTableKmh().lastOrNull()?.roundToInt() ?: 0} km/h  ·  " +
                            "Ağırlık/güç: ${String.format(Locale.US, "%.2f", draft.totalMassKg / draft.maxPowerHp.coerceAtLeast(1.0))} kg/hp  ·  " +
                            "Son dişli: ${String.format(Locale.US, "%.2f", draft.finalDriveRatio)}:1",
                        color = CcColors.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        bikeSelector(Modifier.fillMaxWidth())
        Spacer(Modifier.height(9.dp))
        bikeEditorPane(Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
private fun GarageField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(label, color = Colors.muted, fontSize = Type.tiny, letterSpacing = Tracking.normal, maxLines = 1)
        Spacer(Modifier.height(Space.xxs))
        CcTextField(
            value = value,
            onValueChange = onChange,
            placeholder = label,
            modifier = Modifier.fillMaxWidth()
        )
    }
}


// =====================================================================
// GÖSTERGE GALERİSİ
// =====================================================================

@Composable
private fun GalleryTab(
    prefs: ClusterPreferences,
    catalog: List<DeclarativeGaugeSpec>,
    selectedSkinId: String,
    activeBike: BikeMechanicalProfile,
    session: RideSessionState,
    language: AppLanguage,
    onSelectGauge: (Int) -> Unit,
    onPrefsChange: (transform: (ClusterPreferences) -> ClusterPreferences) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    var brand by remember { mutableStateOf("ALL") }
    var category by remember { mutableStateOf<GaugeDisplayCategory?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var builderOpen by remember { mutableStateOf(false) }
    var builderInitial by remember { mutableStateOf<CustomGaugeConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<DeclarativeGaugeSpec?>(null) }

    val filtered = remember(catalog, brand, category, favoritesOnly, query, prefs.favoriteSkinIds) {
        catalog.filter { spec ->
            val brandOk = brand == "ALL" || spec.brand.equals(brand, ignoreCase = true)
            val catOk = category == null || spec.displayCategory == category
            val favOk = !favoritesOnly || prefs.favoriteSkinIds.contains(spec.skinId)
            val qOk = query.isBlank() ||
                spec.modelName.contains(query, ignoreCase = true) ||
                spec.brand.contains(query, ignoreCase = true) ||
                spec.modelNumber.toString() == query.trim()
            brandOk && catOk && favOk && qOk
        }
    }
    val customVisible = category == GaugeDisplayCategory.CUSTOM || brand == "CUSTOM"

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CcTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = LocalizationManager.getString(StringKey.SEARCH_MODELS_PLACEHOLDER, language),
                modifier = Modifier.widthIn(min = 180.dp, max = 320.dp).weight(0.35f)
            )
            LazyRow(
                modifier = Modifier.weight(0.65f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    CcChip(
                        text = LocalizationManager.getString(StringKey.GALLERY_ALL_BRANDS, language),
                        selected = brand == "ALL",
                        onClick = { brand = "ALL"; if (category == GaugeDisplayCategory.CUSTOM) category = null }
                    )
                }
                item {
                    CcChip(
                        text = "★ " + LocalizationManager.getString(StringKey.ACTION_FAVORITES_ONLY, language),
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        accent = CcColors.gold
                    )
                }
                item {
                    CcChip(
                        text = "CUSTOM",
                        selected = brand == "CUSTOM",
                        onClick = {
                            brand = "CUSTOM"
                            category = GaugeDisplayCategory.CUSTOM
                        },
                        accent = CcColors.green
                    )
                }
                lazyItems(OemGaugeCatalog.allBrands) { b ->
                    CcChip(
                        text = b,
                        selected = brand == b,
                        onClick = {
                            brand = b
                            if (category == GaugeDisplayCategory.CUSTOM && b != "CUSTOM") {
                                category = null
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    CcChip(
                        text = LocalizationManager.getString(StringKey.LABEL_ALL, language),
                        selected = category == null,
                        onClick = { category = null; if (brand == "CUSTOM") brand = "ALL" }
                    )
                }
                lazyItems(GaugeDisplayCategory.entries) { cat ->
                    CcChip(
                        text = cat.label(),
                        selected = category == cat,
                        onClick = {
                            category = if (category == cat) null else cat
                            if (category == GaugeDisplayCategory.CUSTOM) {
                                brand = "CUSTOM"
                            } else if (brand == "CUSTOM" && category == null) {
                                brand = "ALL"
                            }
                        },
                        accent = if (cat == GaugeDisplayCategory.CUSTOM) CcColors.green else CcColors.cyan
                    )
                }
            }
            Text(
                text = "${filtered.size} / ${catalog.size}",
                color = CcColors.muted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 230.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (customVisible) {
                item(key = "custom_creator") {
                    NewCustomGaugeCard(
                        onClick = {
                            builderInitial = null
                            builderOpen = true
                        }
                    )
                }
            }
            gridItems(filtered, key = { it.skinId }) { spec ->
                val catalogIndex = catalog.indexOfFirst { it.skinId == spec.skinId }
                val favorite = prefs.favoriteSkinIds.contains(spec.skinId)
                val isUserCustom = spec.customConfig?.isBuiltIn == false
                GalleryCard(
                    spec = spec,
                    prefs = prefs,
                    activeBike = activeBike,
                    session = session,
                    language = language,
                    selected = spec.skinId == selectedSkinId,
                    favorite = favorite,
                    onSelect = { if (catalogIndex >= 0) onSelectGauge(catalogIndex) },
                    onToggleFavorite = { onToggleFavorite(spec.skinId) },
                    onEditCustom = if (isUserCustom) {
                        {
                            builderInitial = spec.customConfig
                            builderOpen = true
                        }
                    } else null,
                    onDeleteCustom = if (isUserCustom) {
                        { deleteTarget = spec }
                    } else null
                )
            }
        }
    }

    if (builderOpen) {
        CustomGaugeBuilderDialog(
            initial = builderInitial,
            onDismiss = { builderOpen = false },
            language = language,
            onSave = { saved ->
                val existingIndex = prefs.customGauges.indexOfFirst { it.id == saved.id }
                onPrefsChange { p ->
                    val list = p.customGauges.toMutableList()
                    val at = list.indexOfFirst { it.id == saved.id }
                    if (at >= 0) list[at] = saved else list.add(saved)
                    p.copy(customGauges = list)
                }
                val userIndex = if (existingIndex >= 0) existingIndex else prefs.customGauges.size
                onSelectGauge(OemGaugeCatalog.allModels.size + CustomGaugeCatalog.builtInSpecs.size + userIndex)
                builderOpen = false
            }
        )
    }

    deleteTarget?.let { target ->
        val custom = target.customConfig
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    text = "CUSTOM göstergeyi sil",
                    color = CcColors.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "\"${target.modelName}\" kalıcı olarak silinsin mi? Hazır gelen 8 CUSTOM örnek ve 307 OEM kadran silinemez.",
                    color = CcColors.muted,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (custom != null && !custom.isBuiltIn) {
                            onPrefsChange { p ->
                                p.copy(customGauges = p.customGauges.filterNot { it.id == custom.id })
                            }
                            if (target.skinId == selectedSkinId) onSelectGauge(0)
                        }
                        deleteTarget = null
                    }
                ) {
                    Text("SİL", color = CcColors.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("VAZGEÇ", color = CcColors.muted)
                }
            },
            containerColor = CcColors.panel
        )
    }
}

@Composable
private fun NewCustomGaugeCard(onClick: () -> Unit) {
    Surface(
        color = Color(0xFF0C1710),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CcColors.green.copy(alpha = 0.55f)),
        modifier = Modifier
            .height(232.dp)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "+",
                color = CcColors.green,
                fontSize = 38.sp,
                fontWeight = FontWeight.Black
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "KENDİ GÖSTERGENİ TASARLA",
                color = CcColors.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "12 yapı · 16 palet · 22 bileşen · ${CustomGaugeCatalog.variationSpaceLabel()} kombinasyon",
                color = CcColors.muted,
                fontSize = 9.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun GalleryCard(
    spec: DeclarativeGaugeSpec,
    prefs: ClusterPreferences,
    activeBike: BikeMechanicalProfile,
    session: RideSessionState,
    language: AppLanguage,
    selected: Boolean,
    favorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEditCustom: (() -> Unit)? = null,
    onDeleteCustom: (() -> Unit)? = null
) {
    val demo = remember(spec.skinId, prefs.fuelLevelRatio) {
        demoTelemetryFor(spec).copy(fuelLevelRatio = prefs.fuelLevelRatio)
    }
    Surface(
        color = if (selected) Color(0xFF241708) else CcColors.panel,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) CcColors.orange else CcColors.border
        ),
        shadowElevation = if (selected) 8.dp else 3.dp,
        modifier = Modifier.clickable { onSelect() }
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(topStart = 15.dp, topEnd = 15.dp))
                    .background(Color.Black)
            ) {
                OemClusterCanvasRenderer(
                    spec = spec,
                    subModeIndex = 0,
                    telemetry = demo,
                    rpmScalingMode = prefs.rpmScalingMode,
                    wheelieDisplayMode = prefs.wheelieDisplayMode,
                    useMph = prefs.useMph,
                    useFahrenheit = prefs.useFahrenheit,
                    clock24h = prefs.clock24h,
                    fuelUnitCode = prefs.fuelUnitCode,
                    chromaKeyGreenScreen = false,
                    oledPixelShiftOffset = androidx.compose.ui.geometry.Offset.Zero,
                    language = language,
                    tripKm = session.tripAKm,
                    odometerKm = session.odometerKm,
                    sessionKm = session.sessionKm,
                    tripBKm = session.tripBKm,
                    showStatusRail = prefs.showStatusRail,
                    activeBike = activeBike,
                    best0to60Sec = session.best0to60Sec,
                    best0to100Sec = session.best0to100Sec,
                    peakSpeedKmh = session.peakSpeedKmh,
                    peakLeanLeftDeg = session.peakLeanLeftDeg,
                    peakLeanRightDeg = session.peakLeanRightDeg,
                    avgSpeedKmh = session.avgSpeedKmh,
                    rideTimeSeconds = session.rideTimeSeconds,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = spec.customConfig?.let {
                            if (it.isBuiltIn) "CUSTOM · HAZIR" else "CUSTOM"
                        } ?: "#%03d".format(spec.modelNumber),
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                    // Yıldız gerçek bir dokunma hedefi: kartı seçmeden favoriye ekler.
                    Text(
                        text = if (favorite) "★" else "☆",
                        color = if (favorite) CcColors.gold else Color.White.copy(alpha = 0.60f),
                        fontSize = 19.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { onToggleFavorite() }
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                if (selected) {
                    Text(
                        text = "AKTİF",
                        color = Color.Black,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(CcColors.orange)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "${spec.brand} · ${spec.modelName}",
                    color = CcColors.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = spec.generationYears,
                    color = CcColors.muted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = spec.displayCategory.tone().copy(alpha = 0.14f),
                        shape = RoundedCornerShape(5.dp),
                        border = BorderStroke(1.dp, spec.displayCategory.tone().copy(alpha = 0.40f))
                    ) {
                        Text(
                            text = spec.displayCategory.shortLabel(),
                            color = spec.displayCategory.tone(),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${spec.gaugeRedlineRpm.roundToInt()} RPM",
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                spec.customConfig?.let { custom ->
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${custom.form.shortLabel} · ${custom.typography.shortLabel} · ${custom.backdrop.shortLabel} · ${custom.widgets.size} BİLEŞEN",
                            color = CcColors.green.copy(alpha = 0.88f),
                            fontSize = 7.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        onEditCustom?.let { edit ->
                            Text(
                                text = "DÜZENLE",
                                color = CcColors.cyan,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { edit() }
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                        onDeleteCustom?.let { delete ->
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "SİL",
                                color = CcColors.red,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { delete() }
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================
// AYARLAR
// =====================================================================

@Composable
private fun SettingsTab(
    prefs: ClusterPreferences,
    session: RideSessionState,
    useMph: Boolean,
    onPrefsChange: (transform: (ClusterPreferences) -> ClusterPreferences) -> Unit,
    telemetry: UnifiedTelemetryState,
    language: AppLanguage,
    activeBike: BikeMechanicalProfile,
    onZeroCalibrateNow: () -> Unit,
    onResetGarage: () -> Unit,
    onReplayLaunch: () -> Unit,
    onResetOdometer: () -> Unit
) {
    var confirmGarageReset by remember { mutableStateOf(false) }
    var confirmOdometerReset by remember { mutableStateOf(false) }
    var confirmTripsReset by remember { mutableStateOf(false) }
    var confirmDragPeaksReset by remember { mutableStateOf(false) }
    var pendingDriveMode by remember { mutableStateOf<DriveMode?>(null) }
    // Ayar kilidi durumu kartın dışında tutulur: LazyColumn kartı geri dönüştürdüğünde
    // açık PIN penceresi kapanmasın.
    val appLock = rememberAppLock()
    var pinMode by remember { mutableStateOf<PinSetupMode?>(null) }
    var lockNotice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lockNotice) {
        if (lockNotice != null) {
            delay(4000)
            lockNotice = null
        }
    }
    pinMode?.let { mode ->
        PinSetupDialog(
            language = language,
            lock = appLock,
            mode = mode,
            onDismiss = { pinMode = null },
            onResult = { message -> lockNotice = message }
        )
    }
    var odoInputText by remember(session.odometerKm, useMph) {
        mutableStateOf(DistanceFormatter.numeric(session.odometerKm, useMph, 1))
    }
    var query by remember { mutableStateOf("") }

    // Hazır modlar yasal uyarı bir kez kabul edilene kadar seçilemez;
    // URBAN (varsayılan davranış) uyarısız çalışır.
    val requestDriveMode: (DriveMode) -> Unit = { mode ->
        if (mode == DriveMode.URBAN || prefs.driveModeLegalAccepted) {
            onPrefsChange { it.copy(driveMode = mode.name) }
        } else {
            pendingDriveMode = mode
        }
    }
    val driveMode = DriveMode.fromName(prefs.driveMode)
    // Kaydırıcı etiketleri için motorun gerçek devir aralığı.
    fun rpmAt(fraction: Float): Int =
        (activeBike.idleRpm + (activeBike.redlineRpm - activeBike.idleRpm) * fraction).roundToInt()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(13.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        // --- Özet şeridi: aktif motor, GNSS, shift eşikleri, tema ---
        settingsItem(visible = matchesQuery(query, "canli durum live hiz hiz kilometre devir rpm vites gear gnss uydu telemetry")) {
            SettingsSearchBar(query = query, onQueryChange = { query = it })
        }

        settingsItem(visible = matchesQuery(query, "canli durum live hiz hiz kilometre devir rpm vites gear gnss uydu telemetry hiz hiz km")) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CcColors.panel)
                    .border(1.dp, CcColors.border, RoundedCornerShape(18.dp))
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, CcColors.orange, Color.Transparent)
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(CcColors.green)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                "CANLI DURUM",
                                color = CcColors.muted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.7.sp
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (prefs.useMph) "mph" else "km/h",
                                color = CcColors.muted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%d",
                                    (telemetry.trueSpeedKmh * if (prefs.useMph) 0.621371 else 1.0).roundToInt()
                                ),
                                color = CcColors.text,
                                fontSize = 46.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 46.sp
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "VİTES",
                                    color = CcColors.muted,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.4.sp
                                )
                                Text(
                                    telemetry.gearDisplayString,
                                    color = CcColors.cyan,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 30.sp
                                )
                                Text(
                                    "RPM ${telemetry.actualEngineRpm.roundToInt()}",
                                    color = CcColors.muted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    "GÜVEN %${(telemetry.gearConfidence * 100).roundToInt()}",
                                    color = CcColors.green,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        if (listOf(
            "dil language idioma langue sprache lingua turkce english espanol italiano francais deutsch portugais russo chinese",
            "birim units mph kmh sicaklik temperature fahrenheit celsius saat clock 12 24 yakit fuel mpg l100 l100km kml",
            "ekran display tema theme gunduz gece day night oled rpm yatis teker wheelie parlaklik status rail serit yon portrait landscape orientation"
        ).any { matchesQuery(query, it) }
        ) {
            item { CcSectionLabel("01", "GÖRÜNÜM VE DİL", "THEME · UNITS · LANGUAGE") }
        }

        settingsItem(visible = matchesQuery(query, "dil language idioma langue sprache lingua turkce english espanol italiano francais deutsch portugais russo chinese japones korean korece")) {
            CcPanel(
                title = "🌍  DİL / LANGUAGE",
                subtitle = "Arayüz ve gösterge etiketleri anında değişir"
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lazyItems(AppLanguage.entries) { lang ->
                        CcChip(
                            text = "${lang.flagEmoji} ${lang.nativeName}",
                            selected = lang == language,
                            onClick = {
                                LocalizationManager.setLanguage(lang)
                                onPrefsChange { it.copy(languageCode = lang.code) }
                            }
                        )
                    }
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "birim units mph kmh sicaklik temperature fahrenheit celsius f saat clock 12 24 yakit fuel mpg l100 l100km kml")) {
            CcPanel(
                title = "📐  BİRİMLER",
                subtitle = "Hız ve sıcaklık birimleri; gösterge anında güncellenir"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcSwitchRow(
                        title = "MPH hız birimi",
                        description = "Kadran hızını mil/saat olarak gösterir (0.621371 çarpanı)",
                        checked = prefs.useMph,
                        onChange = { v -> onPrefsChange { it.copy(useMph = v) } }
                    )
                    CcSwitchRow(
                        title = "Sıcaklık °F (Fahrenheit)",
                        description = "Hararet göstergesi ve uyarılar Fahrenheit okunur",
                        checked = prefs.useFahrenheit,
                        onChange = { v -> onPrefsChange { it.copy(useFahrenheit = v) } }
                    )
                    CcSwitchRow(
                        title = "24 saat biçimi",
                        description = "Kapalıyken gösterge saati 12 saat (1:25 PM) biçiminde gösterir",
                        checked = prefs.clock24h,
                        onChange = { v -> onPrefsChange { it.copy(clock24h = v) } }
                    )
                    CcChoiceRow(
                        title = "Yakıt tüketimi birimi",
                        options = listOf("L/100km", "km/L", "MPG"),
                        selectedIndex = when (prefs.fuelUnitCode) {
                            "kml" -> 1
                            "mpg" -> 2
                            else -> 0
                        },
                        onSelect = { idx ->
                            val code = when (idx) {
                                1 -> "kml"
                                2 -> "mpg"
                                else -> "l100km"
                            }
                            onPrefsChange { it.copy(fuelUnitCode = code) }
                        }
                    )
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "ekran display tema theme gunduz gece day night oled rpm yatis teker wheelie parlaklik brightness wakelock keepscreenon kontak ignition sweep tarama pivot")) {
            CcPanel(
                title = "🖥  GÖSTERGE VE EKRAN",
                subtitle = "Tema, birim, RPM ölçeği ve OLED koruması"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcChoiceRow(
                        title = "Tema",
                        options = listOf("Otomatik", "Gündüz", "Gece"),
                        selectedIndex = prefs.themeOverrideMode.coerceIn(0, 2),
                        onSelect = { mode -> onPrefsChange { it.copy(themeOverrideMode = mode) } }
                    )
                    CcSwitchRow(
                        title = "OLED piksel kaydırma",
                        description = "Sabit görüntü yanmasını önlemek için 1–3 px yumuşak gezinme",
                        checked = prefs.oledPixelShiftEnabled,
                        onChange = { v -> onPrefsChange { it.copy(oledPixelShiftEnabled = v) } }
                    )
                    CcSwitchRow(
                        title = "Chroma Key yeşil ekran",
                        description = "GoPro / OBS kompozisyonu için saf yeşil arka plan",
                        checked = prefs.chromaKeyGreen,
                        onChange = { v -> onPrefsChange { it.copy(chromaKeyGreen = v) } }
                    )
                    CcChoiceRow(
                        title = "RPM ölçekleme",
                        options = listOf("Redline'a oranla", "Gerçek 1:1"),
                        selectedIndex = if (prefs.rpmScalingMode == RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE) 0 else 1,
                        onSelect = { idx ->
                            onPrefsChange {
                                it.copy(
                                    rpmScalingMode = if (idx == 0) RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE
                                    else RpmScalingMode.MODE_B_NATIVE_1_TO_1
                                )
                            }
                        }
                    )
                    CcSwitchRow(
                        title = "Ekran her zaman açık (WakeLock)",
                        description = "Sürüş sırasında ekran kapanmaz; yolun ortasında karanlıkta kalınmaz",
                        checked = prefs.keepScreenOn,
                        onChange = { v -> onPrefsChange { it.copy(keepScreenOn = v) } }
                    )
                    CcSwitchRow(
                        title = "Güneş altında maks. parlaklık",
                        description = "Ekran parlaklığını %100'e sabitler; güneş altında kadranı rahat okutur",
                        checked = prefs.forceMaxBrightness,
                        onChange = { v -> onPrefsChange { it.copy(forceMaxBrightness = v) } }
                    )
                    CcSwitchRow(
                        title = "Kontak açılış taraması (0→redline→0)",
                        description = "Her kontak açılışında ibreler tam tarama yapar; kapatılırsa gösterge doğrudan canlı moda geçer",
                        checked = prefs.ignitionSweepEnabled,
                        onChange = { v -> onPrefsChange { it.copy(ignitionSweepEnabled = v) } }
                    )
                    CcSwitchRow(
                        title = "Üst durum şeridi (Status Rail)",
                        description = "GPS, eğim/wheelie ve canlı özet şeridini kadran üstünde gösterir; saf OEM görünüm için kapatın",
                        checked = prefs.showStatusRail,
                        onChange = { v -> onPrefsChange { it.copy(showStatusRail = v) } }
                    )
                    CcSwitchRow(
                        title = "GPS HUD (hız + pusula + irtifa)",
                        description = "Sol üstte konumdan hesaplanan hızı, yönü, uydu sayısını ve irtifayı gösterir; saf OEM görünüm için kapatın",
                        checked = prefs.gpsHudEnabled,
                        onChange = { v -> onPrefsChange { it.copy(gpsHudEnabled = v) } }
                    )
                    CcChoiceRow(
                        title = "Ekran yönü",
                        options = listOf("Otomatik", "Yatay", "Dikey"),
                        selectedIndex = prefs.screenOrientationMode.coerceIn(0, 2),
                        onSelect = { mode -> onPrefsChange { it.copy(screenOrientationMode = mode) } }
                    )
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "egim egimolcer yatis lean imu hassasiyet sensitivity teker wheelie ac kapa pod analizor olcum histerezis")) {
            CcPanel(
                title = "🎯  EĞİM VE TEKER ANALİZÖRÜ",
                subtitle = "Yatış ve teker ölçümünü aç/kapa · hassasiyet eşikleri"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcSwitchRow(
                        title = "Eğimölçer (yatış açısı)",
                        description = if (prefs.leanPodEnabled) {
                            "Açık: viraj yatışı tüm kadranlarda canlı okunur; sol/sağ eğim rekorları işlenir"
                        } else {
                            "Kapalı: yatış ölçülmez, kadranlar 0° kalır; kayıtlı eğim rekorları silinmez"
                        },
                        checked = prefs.leanPodEnabled,
                        onChange = { v -> onPrefsChange { it.copy(leanPodEnabled = v) } }
                    )
                    CcChoiceRow(
                        title = "Yatış hassasiyeti",
                        options = RideTelemetrySensitivity.entries.map { it.label },
                        selectedIndex = prefs.leanSensitivity.ordinal,
                        onSelect = { idx ->
                            onPrefsChange {
                                it.copy(leanSensitivity = RideTelemetrySensitivity.entries[idx])
                            }
                        }
                    )
                    Text(
                        text = "Ölü bant ±${prefs.leanSensitivity.leanDeadbandDeg}° · altındaki sensör " +
                            "salınımı 0° sayılır (kadran titremez)",
                        color = CcColors.muted,
                        fontSize = 9.5.sp
                    )
                    CcSwitchRow(
                        title = "Teker ölçer (wheelie)",
                        description = if (prefs.wheeliePodEnabled) {
                            "Açık: C++ analizör teker açısını, süresini ve mesafesini 120 Hz ölçer"
                        } else {
                            "Kapalı: teker izlenmez ve kadranda çizilmez; rekorlar korunur"
                        },
                        checked = prefs.wheeliePodEnabled,
                        onChange = { v -> onPrefsChange { it.copy(wheeliePodEnabled = v) } }
                    )
                    CcChoiceRow(
                        title = "Teker hassasiyeti",
                        options = RideTelemetrySensitivity.entries.map { it.label },
                        selectedIndex = prefs.wheelieSensitivity.ordinal,
                        onSelect = { idx ->
                            onPrefsChange {
                                it.copy(wheelieSensitivity = RideTelemetrySensitivity.entries[idx])
                            }
                        }
                    )
                    Text(
                        text = "Giriş ${prefs.wheelieSensitivity.wheelieEnterDeg}° · iniş " +
                            "${prefs.wheelieSensitivity.wheelieExitDeg}° (histerezis) · " +
                            "eşikler C++ teker durum makinesinde uygulanır",
                        color = CcColors.muted,
                        fontSize = 9.5.sp
                    )
                    CcChoiceRow(
                        title = "Teker göstergesi (yalnızca görünüm)",
                        options = listOf("Akıllı otomatik", "Her zaman açık", "Gizli / OEM"),
                        selectedIndex = when (prefs.wheelieDisplayMode) {
                            WheelieGaugeDisplayMode.SMART_AUTO_POPUP -> 0
                            WheelieGaugeDisplayMode.ALWAYS_VISIBLE -> 1
                            WheelieGaugeDisplayMode.HIDDEN_OEM_PURE -> 2
                        },
                        onSelect = { idx ->
                            onPrefsChange {
                                it.copy(
                                    wheelieDisplayMode = when (idx) {
                                        0 -> WheelieGaugeDisplayMode.SMART_AUTO_POPUP
                                        1 -> WheelieGaugeDisplayMode.ALWAYS_VISIBLE
                                        else -> WheelieGaugeDisplayMode.HIDDEN_OEM_PURE
                                    }
                                )
                            }
                        }
                    )
                    Text(
                        text = "Teker ölçer kapalıyken gösterim modu ne olursa olsun teker kartı çizilmez.",
                        color = CcColors.muted.copy(alpha = 0.78f),
                        fontSize = 9.sp
                    )
                }
            }
        }

        if (listOf(
            "shift light gear vites stage stage1 stage2 evre optimal ecu beep bip ses kask interkom reaksiyon otomatik manual",
            "surus modu drive mode eco urban sport custom ekonomik tasarruf yakit verimlilik guc tork devir vites otomatik yasal uyari sorumluluk",
            "hiz speed kalibrasyon calibration ece r39 oem 299 japan",
            "yakit fuel tank seviye level menzil range gps gnss deadband durma hata accuracy filter filtre",
            "sifirla zero yatis kalibrasyon calibration imu",
            "gnss uydu satellite sensor imu kalibrasyon sifirla"
        ).any { matchesQuery(query, it) }
        ) {
            item { CcSectionLabel("02", "SÜRÜŞ VE PERFORMANS", "DRIVE MODE · SHIFT · CALIBRATION · SENSORS") }
        }

        settingsItem(
            visible = matchesQuery(
                query,
                "surus modu drive mode eco urban sport custom ekonomik tasarruf yakit verimlilik guc tork devir vites otomatik yasal uyari sorumluluk downshift upshift"
            )
        ) {
            CcPanel(
                title = "🛣  SÜRÜŞ MODLARI (ECO · URBAN · SPORT · CUSTOM)",
                subtitle = "Otomatik vites penceresi · shift-light ile aynı hedef"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val modeAccent = when (driveMode) {
                        DriveMode.ECO -> CcColors.green
                        DriveMode.URBAN -> CcColors.cyan
                        DriveMode.SPORT -> CcColors.red
                        DriveMode.CUSTOM -> CcColors.gold
                    }
                    CcChoiceRow(
                        title = "OTOMATİK VİTES STRATEJİSİ",
                        options = DriveMode.entries.map { it.title },
                        selectedIndex = driveMode.ordinal,
                        onSelect = { index -> requestDriveMode(DriveMode.entries[index]) }
                    )
                    Surface(
                        color = CcColors.panel2,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.40f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = driveMode.title,
                                    color = modeAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = driveMode.summary,
                                    color = CcColors.text,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = driveMode.detail,
                                color = CcColors.muted,
                                fontSize = 9.5.sp,
                                lineHeight = 13.sp
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CcStatTile(
                            "CANLI BÜYÜTME",
                            "${telemetry.stage2ShiftRpm.roundToInt()}",
                            "RPM",
                            modeAccent,
                            Modifier.weight(1f)
                        )
                        CcStatTile(
                            "ÖN UYARI",
                            "${telemetry.stage1ShiftRpm.roundToInt()}",
                            "RPM",
                            CcColors.gold,
                            Modifier.weight(1f)
                        )
                        CcStatTile(
                            "VİTES",
                            telemetry.gearDisplayString,
                            if (telemetry.isClutchPulled) "DEBRİYAJ" else "",
                            CcColors.cyan,
                            Modifier.weight(1f)
                        )
                    }
                    if (driveMode == DriveMode.CUSTOM) {
                        val lightValue = prefs.driveCustomUpshiftLightFraction.coerceIn(
                            DriveShiftWindow.MIN_LIGHT_FRACTION,
                            DriveShiftWindow.MAX_LIGHT_FRACTION
                        )
                        val maxDown = (lightValue - DriveShiftWindow.MIN_DOWN_GAP).coerceIn(
                            DriveShiftWindow.MIN_DOWN_FRACTION,
                            DriveShiftWindow.MAX_DOWN_FRACTION
                        )
                        val fullValue = prefs.driveCustomUpshiftFullFraction.coerceIn(
                            lightValue + DriveShiftWindow.MIN_FULL_GAP,
                            1.0f
                        )
                        val downValue = prefs.driveCustomDownshiftFraction.coerceIn(
                            DriveShiftWindow.MIN_DOWN_FRACTION,
                            maxDown
                        )
                        CcSliderRow(
                            title = "Hafif gazda büyütme",
                            valueLabel = "${rpmAt(lightValue)} RPM",
                            value = lightValue,
                            range = DriveShiftWindow.MIN_LIGHT_FRACTION..DriveShiftWindow.MAX_LIGHT_FRACTION,
                            onChange = { v ->
                                onPrefsChange { p ->
                                    val light = v.coerceIn(
                                        DriveShiftWindow.MIN_LIGHT_FRACTION,
                                        DriveShiftWindow.MAX_LIGHT_FRACTION
                                    )
                                    val downCeiling = (light - DriveShiftWindow.MIN_DOWN_GAP).coerceIn(
                                        DriveShiftWindow.MIN_DOWN_FRACTION,
                                        DriveShiftWindow.MAX_DOWN_FRACTION
                                    )
                                    p.copy(
                                        driveCustomUpshiftLightFraction = light,
                                        driveCustomUpshiftFullFraction = p.driveCustomUpshiftFullFraction
                                            .coerceAtLeast(light + DriveShiftWindow.MIN_FULL_GAP),
                                        driveCustomDownshiftFraction = p.driveCustomDownshiftFraction
                                            .coerceAtMost(downCeiling)
                                    )
                                }
                            },
                            help = "Gaz kapalıyken veya hafif açıkken vites büyütme noktası"
                        )
                        CcSliderRow(
                            title = "Tam gazda üst sınır",
                            valueLabel = "${rpmAt(fullValue)} RPM",
                            value = fullValue,
                            range = (lightValue + DriveShiftWindow.MIN_FULL_GAP)..1.0f,
                            onChange = { v ->
                                onPrefsChange { p ->
                                    p.copy(
                                        driveCustomUpshiftFullFraction = v.coerceIn(
                                            p.driveCustomUpshiftLightFraction + DriveShiftWindow.MIN_FULL_GAP,
                                            1.0f
                                        )
                                    )
                                }
                            },
                            help = "Gaz tam açıldığında izin verilen en yüksek büyütme devri"
                        )
                        CcSliderRow(
                            title = "Vites küçültme eşiği",
                            valueLabel = "${rpmAt(downValue)} RPM",
                            value = downValue,
                            range = DriveShiftWindow.MIN_DOWN_FRACTION..maxDown,
                            onChange = { v ->
                                onPrefsChange { p ->
                                    val light = p.driveCustomUpshiftLightFraction.coerceIn(
                                        DriveShiftWindow.MIN_LIGHT_FRACTION,
                                        DriveShiftWindow.MAX_LIGHT_FRACTION
                                    )
                                    val ceiling = (light - DriveShiftWindow.MIN_DOWN_GAP).coerceIn(
                                        DriveShiftWindow.MIN_DOWN_FRACTION,
                                        DriveShiftWindow.MAX_DOWN_FRACTION
                                    )
                                    p.copy(
                                        driveCustomDownshiftFraction = v.coerceIn(
                                            DriveShiftWindow.MIN_DOWN_FRACTION,
                                            ceiling
                                        )
                                    )
                                }
                            },
                            help = "Devir bu eşiğin altına düşünce bir alt vitese geçilir"
                        )
                        CcSliderRow(
                            title = "Gaz agresifliği",
                            valueLabel = "%${(prefs.driveCustomAggression * 100).roundToInt()}",
                            value = prefs.driveCustomAggression.coerceIn(0.0f, 1.0f),
                            range = 0.0f..1.0f,
                            onChange = { v ->
                                onPrefsChange { it.copy(driveCustomAggression = v.coerceIn(0.0f, 1.0f)) }
                            },
                            help = "Gaz açıldıkça büyütme devrinin üst sınıra ne kadar hızlı tırmanacağı"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CcSmallButton("CUSTOM varsayılanı", onClick = {
                                onPrefsChange {
                                    it.copy(
                                        driveCustomUpshiftLightFraction = DriveShiftWindow.CUSTOM_DEFAULT.upshiftLightFraction,
                                        driveCustomUpshiftFullFraction = DriveShiftWindow.CUSTOM_DEFAULT.upshiftFullFraction,
                                        driveCustomDownshiftFraction = DriveShiftWindow.CUSTOM_DEFAULT.downshiftFraction,
                                        driveCustomAggression = DriveShiftWindow.CUSTOM_DEFAULT.aggression
                                    )
                                }
                            })
                        }
                    }
                    CcLegalNotice()
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "shift light gear vites stage stage1 stage2 evre optimal ecu beep bip ses kask interkom reaksiyon otomatik manual")) {
            CcPanel(
                title = "🚦  SHIFT-LIGHT / SANAL ECU",
                subtitle = "Vites uyarı eşikleri, reaksiyon süresi ve akustik devir"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcSwitchRow(
                        title = "Optimum vites noktası (otomatik)",
                        description = "Tork eğrisi ile bir üst vitesin teker torku kesişiminden hesaplanır",
                        checked = prefs.autoOptimalShift,
                        onChange = { v -> onPrefsChange { it.copy(autoOptimalShift = v) } }
                    )
                    if (!prefs.autoOptimalShift) {
                        CcSliderRow(
                            title = "Evre 1 ön uyarı",
                            valueLabel = "${prefs.manualStage1Rpm.roundToInt()} RPM",
                            value = prefs.manualStage1Rpm,
                            range = 4000f..14000f,
                            onChange = { v -> onPrefsChange { it.copy(manualStage1Rpm = v) } }
                        )
                        CcSliderRow(
                            title = "Evre 2 vites at",
                            valueLabel = "${prefs.manualStage2Rpm.roundToInt()} RPM",
                            value = prefs.manualStage2Rpm,
                            range = 5000f..16000f,
                            onChange = { v -> onPrefsChange { it.copy(manualStage2Rpm = v) } }
                        )
                    }
                    CcSliderRow(
                        title = "İnsan reaksiyon süresi",
                        valueLabel = "${prefs.reactionTimeMs.roundToInt()} ms",
                        value = prefs.reactionTimeMs,
                        range = 80f..350f,
                        onChange = { v -> onPrefsChange { it.copy(reactionTimeMs = v) } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CcStatTile("EVRE 1", "${telemetry.stage1ShiftRpm.roundToInt()}", "RPM", CcColors.orange, Modifier.weight(1f))
                        CcStatTile("EVRE 2", "${telemetry.stage2ShiftRpm.roundToInt()}", "RPM", CcColors.red, Modifier.weight(1f))
                        CcStatTile("VİTES GÜVENİ", "${(telemetry.gearConfidence * 100).roundToInt()}", "%", CcColors.green, Modifier.weight(1f))
                    }
                    CcSwitchRow(
                        title = "Akustik mikrofon ile devir",
                        description = "48 kHz FFT/HPS harmonik eşleme; opsiyonel ikinci devir kaynağı",
                        checked = prefs.acousticMicEnabled,
                        onChange = { v -> onPrefsChange { it.copy(acousticMicEnabled = v) } }
                    )
                    CcSwitchRow(
                        title = "Stage 2 kask bip'i",
                        description = "Shift Stage 2'ye veya kesiciye geçildiğinde kaska bip verir; interkom açıkken duyulur",
                        checked = prefs.shiftBeepEnabled,
                        onChange = { v -> onPrefsChange { it.copy(shiftBeepEnabled = v) } }
                    )
                    CcSliderRow(
                        title = "Shift bip ses seviyesi",
                        valueLabel = "%${prefs.shiftBeepVolume}",
                        value = prefs.shiftBeepVolume.toFloat(),
                        range = 0f..100f,
                        onChange = { v ->
                            val vol = v.roundToInt().coerceIn(0, 100)
                            com.oemcluster.pro.runtime.ShiftBeeper.setVolume(vol)
                            onPrefsChange { it.copy(shiftBeepVolume = vol) }
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CcSmallButton("Bip sesini dene", onClick = {
                            com.oemcluster.pro.runtime.ShiftBeeper.setVolume(prefs.shiftBeepVolume)
                            com.oemcluster.pro.runtime.ShiftBeeper.test()
                        })
                    }
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "hiz speed kalibrasyon calibration ece r39 oem 299 japan jdm doppler gnss kustas true speed saf")) {
            CcPanel(
                title = "🎯  HIZ KALİBRASYONU",
                subtitle = "Saf GNSS Doppler hızı veya OEM ECE-R39 fabrika sapması"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcSwitchRow(
                        title = "OEM ECE-R39 hız sapması",
                        description = "Kadran, gerçek hızın %5–8 üzerini gösterir (fabrika yasası)",
                        checked = prefs.useOemSpeedBias,
                        onChange = { v -> onPrefsChange { it.copy(useOemSpeedBias = v) } }
                    )
                    if (prefs.useOemSpeedBias) {
                        CcSliderRow(
                            title = "Sapma oranı",
                            valueLabel = "+${(prefs.oemBiasRatio * 100).roundToInt()}%  +1.5 km/h",
                            value = prefs.oemBiasRatio,
                            range = 0f..0.10f,
                            onChange = { v -> onPrefsChange { it.copy(oemBiasRatio = v) } }
                        )
                    }
                    CcSwitchRow(
                        title = "Japon 299 km/h kilidi",
                        description = "JDM göstergelerde olduğu gibi 299 üzerini sabitler",
                        checked = prefs.japan299Lock,
                        onChange = { v -> onPrefsChange { it.copy(japan299Lock = v) } }
                    )
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "yakit fuel tank seviye level menzil range gps gnss deadband durma hata accuracy filter filtre")) {
            CcPanel(
                title = "⛽  YAKIT DEPOSU & GNSS HIZ FİLTRESİ",
                subtitle = "Canlı depo seviyesi, menzil hesabı ve GPS durma/hata eşikleri"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcSliderRow(
                        title = "Depo yakıt seviyesi",
                        valueLabel = "%${(prefs.fuelLevelRatio * 100).roundToInt()}",
                        value = prefs.fuelLevelRatio,
                        range = 0.02f..1.0f,
                        onChange = { v -> onPrefsChange { it.copy(fuelLevelRatio = v.coerceIn(0.02f, 1.0f)) } }
                    )
                    CcSliderRow(
                        title = "GNSS durma eşiği (Deadband / ZUPT)",
                        valueLabel = "${String.format(Locale.US, "%.1f", prefs.stationaryDeadbandKmh)} km/h",
                        value = prefs.stationaryDeadbandKmh,
                        range = 0.5f..5.0f,
                        onChange = { v -> onPrefsChange { it.copy(stationaryDeadbandKmh = v.coerceIn(0.5f, 5.0f)) } }
                    )
                    CcSliderRow(
                        title = "Maks. izin verilen GPS yatay hatası",
                        valueLabel = "${prefs.maxAllowedGpsErrorMeters.roundToInt()} m",
                        value = prefs.maxAllowedGpsErrorMeters,
                        range = 10f..80f,
                        onChange = { v -> onPrefsChange { it.copy(maxAllowedGpsErrorMeters = v.coerceIn(10f, 80f)) } }
                    )
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "sifirla zero yatis kalibrasyon calibration imu derece")) {
            CcPanel(
                title = "📐  SIFIR YATIŞ KALİBRASYONU",
                subtitle = "Telefonun montajdaki gerçek sürüş pozisyonunu 0° yatış olarak sıfırlar"
            ) {
                Button(
                    onClick = onZeroCalibrateNow,
                    colors = ButtonDefaults.buttonColors(containerColor = CcColors.cyan),
                    shape = RoundedCornerShape(7.dp)
                ) {
                    Text(
                        "🎯  Yatışı şimdi sıfırla (0°)",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Motosikleti dik ve düz tutarak basın; yatış açısı, eğim ve teker metrikleri buradan sıfırlanır.",
                    color = CcColors.muted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
        }

        settingsItem(visible = matchesQuery(query, "gnss uydu satellite sensor imu kalibrasyon sifirla zero fix constellation")) {
            GnssStatusPanel(telemetry, prefs.maxAllowedGpsErrorMeters, prefs.useMph)
        }

        if (listOf(
            "uygulama app ustlabs ust labs launch acilis acilis animasyon boot oyna replay",
            "garaj garage fabrika factory sifirla reset sil",
            "odometer odo sayac kilometre km sifirla reset kalici total trip drag rekor peak yaz set"
        ).any { matchesQuery(query, it) }
        ) {
            item { CcSectionLabel("03", "UYGULAMA VE BAKIM", "APP · GARAGE · DATA") }
        }

        settingsItem(visible = matchesQuery(query, "uygulama app ustlabs ust labs launch acilis acilis animasyon boot oyna replay surum version guncelleme update apk github kilit lock pin sifre password guvenlik security izin permission")) {
            CcPanel(
                title = "🏷  USTLABS / UYGULAMA",
                subtitle = "Açılış sekansı, geliştirici ve sürüm bilgisi"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CcSwitchRow(
                        title = "USTlabs açılış animasyonu",
                        description = "Kontak selamlaması: iğne süpürme + sistem kontrolleri (3,5 sn · dokununca atlanır)",
                        checked = prefs.launchAnimationEnabled,
                        onChange = { v -> onPrefsChange { it.copy(launchAnimationEnabled = v) } }
                    )
                    // Ayar kilidi: anahtar bir tercih değil, PIN kurulumunun/kaldırmanın
                    // kapısıdır. Kullanıcı pencereyi kapatırsa anahtar eski konumunda kalır,
                    // çünkü durum doğrudan AppLock'tan okunur ve burada yazılmaz.
                    CcSwitchRow(
                        title = LocalizationManager.getString(StringKey.LOCK_ROW_TITLE, language),
                        description = LocalizationManager.getString(StringKey.LOCK_ROW_DESC, language),
                        checked = appLock.enabled,
                        onChange = { enable ->
                            pinMode = if (enable) PinSetupMode.SET else PinSetupMode.REMOVE
                        }
                    )
                    if (appLock.enabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { pinMode = PinSetupMode.CHANGE },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10202A)),
                                border = BorderStroke(1.dp, CcColors.cyan.copy(alpha = 0.55f)),
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text(
                                    LocalizationManager.getString(StringKey.LOCK_CHANGE, language),
                                    color = CcColors.cyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    if (lockNotice != null) {
                        Text(
                            text = lockNotice.orEmpty(),
                            color = CcColors.green,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onReplayLaunch,
                        colors = ButtonDefaults.buttonColors(containerColor = CcColors.orange),
                        shape = RoundedCornerShape(7.dp)
                    ) {
                        Text(
                            "AÇILIŞ ANİMASYONUNU ŞİMDİ OYNAT",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "Geliştirici: USTlabs  ·  MotoCross v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                            "${OemGaugeCatalog.allModels.size} OEM gösterge  ·  ${OemGaugeCatalog.allBrands.size} marka  ·  15 durumlu EKF  ·  C++20 NDK  ·  400 Hz IMU / 120 Hz render",
                        color = CcColors.muted,
                        fontSize = 10.sp,
                        lineHeight = 15.sp
                    )
                    val context = LocalContext.current
                    Button(
                        onClick = { AppUpdate.openLatestRelease(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10202A)),
                        border = BorderStroke(1.dp, CcColors.cyan.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(7.dp)
                    ) {
                        Text(
                            "GÜNCELLEME SAYFASINI AÇ",
                            color = CcColors.cyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "Veri şeması v$PREFERENCES_SCHEMA_VERSION  ·  Güncelleme aynı uygulamanın " +
                            "üzerine kurulur; garaj, sayaçlar, rekorlar ve ayarlar korunur. " +
                            "Uygulama ağa çıkmaz, indirmeyi tarayıcı yapar.",
                        color = CcColors.muted,
                        fontSize = 9.5.sp,
                        lineHeight = 14.sp
                    )
                    // İzin listesi manifestten okunur, elle yazılmaz: kullanıcı ekranda
                    // gördüğü izinlerin gerçekten kurulu APK'ya ait olduğundan emin olsun.
                    val permissionLabels = remember(context) { requestedPermissionLabels(context) }
                    Text(
                        text = "GÜVENLİK  ·  Ağ izni yok, kaynakta ağ API'si yok.\n" +
                            "Manifest izinleri: ${permissionLabels.joinToString(" · ")}\n" +
                            "Teşhis kilidi ve uygulama kilidi hiçbir yedeğe girmez; " +
                            "garaj, sayaçlar ve rekorlar yedeklenir.",
                        color = CcColors.green.copy(alpha = 0.88f),
                        fontSize = 9.5.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }

        settingsItem(visible = matchesQuery(query, "garaj garage fabrika factory sifirla reset sil delete veri bakim bakim odometer sayac kilometre km")) {
            CcPanel(
                title = "🧰  GARAJ VE VERİ BAKIMI",
                subtitle = "Fabrika profilleri, yol bilgisayarı ve rekorlar"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { confirmGarageReset = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A1A10)),
                            border = BorderStroke(1.dp, CcColors.orange.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(7.dp)
                        ) {
                            Text("Garajı fabrika ayarlarına döndür", color = CcColors.orange, fontSize = 11.sp)
                        }
                    }
                    if (confirmGarageReset) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF2A0E12))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Tüm özel motor profilleri ve düzenlemeler silinecek. Emin misiniz?",
                                color = Color(0xFFFF8A80),
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    confirmGarageReset = false
                                    onResetGarage()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.red),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("SİL", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { confirmGarageReset = false },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("VAZGEÇ", color = CcColors.muted, fontSize = 11.sp) }
                        }
                    }
                    Text(
                        text = "USTlabs  ·  MotoCross v${BuildConfig.VERSION_NAME}  ·  ${OemGaugeCatalog.allModels.size} OEM gösterge  ·  15 durumlu EKF  ·  C++20 NDK  ·  400 Hz IMU / 120 Hz render",
                        color = CcColors.muted,
                        fontSize = 10.sp
                    )
                }
            }
        }
        settingsItem(visible = matchesQuery(query, "odometer odo sayac kilometre km sifirla reset kalici total trip drag rekor peak yaz set")) {
            CcPanel(
                title = "🛣️  KALICI SAYAÇ & SÜRÜŞ VERİLERİ",
                subtitle = "Odometreyi manuel ayarlayın veya trip / drag rekorlarını sıfırlayın"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CcTextField(
                            value = odoInputText,
                            onValueChange = { odoInputText = it },
                            placeholder = if (useMph) "Örn: 12500.0 mi" else "Örn: 12500.0 km",
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = odoInputText.trim().replace(',', '.').toDoubleOrNull()
                                if (parsed != null && parsed >= 0.0) {
                                    val kmVal = if (useMph) parsed / 0.621371 else parsed
                                    session.setOdometerKm(kmVal)
                                    session.pushToPrefs()
                                    onPrefsChange { it.copy(odometerKm = kmVal) }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CcColors.cyan),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)
                        ) {
                            Text("ODO YAZ", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    // Servis aralığı: odometreye bağlı, kilometre bazlı bakım hatırlatıcısı.
                    val serviceStatus = MaintenanceCalculator.status(
                        odometerKm = session.odometerKm,
                        lastServiceOdometerKm = prefs.lastServiceOdometerKm,
                        intervalKm = prefs.serviceIntervalKm
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Slider(
                            value = prefs.serviceIntervalKm.toFloat(),
                            onValueChange = { raw ->
                                val snapped = ((raw / 500f).roundToInt() * 500).toDouble()
                                onPrefsChange { it.copy(serviceIntervalKm = snapped.coerceIn(MaintenanceCalculator.MIN_INTERVAL_KM.toDouble(), MaintenanceCalculator.MAX_INTERVAL_KM.toDouble())) }
                            },
                            valueRange = MaintenanceCalculator.MIN_INTERVAL_KM.toFloat()..MaintenanceCalculator.MAX_INTERVAL_KM.toFloat(),
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = CcColors.orange,
                                activeTrackColor = CcColors.orange,
                                inactiveTrackColor = CcColors.panel3
                            )
                        )
                        Text(
                            "${String.format(Locale.US, "%,.0f", prefs.serviceIntervalKm)} km",
                            color = CcColors.muted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CcSmallButton(
                            text = if (serviceStatus.hasRecord) "SERVİS YAPILDI" else "SERVİS TAKİBİNİ BAŞLAT",
                            onClick = { onPrefsChange { it.copy(lastServiceOdometerKm = session.odometerKm) } },
                            danger = serviceStatus.isOverdue
                        )
                        Text(
                            "kalan ${if (serviceStatus.hasRecord) String.format(Locale.US, "%,.0f", kotlin.math.abs(serviceStatus.remainingKm)) else "—"} km ${if (serviceStatus.isOverdue) "GECİKEN" else if (serviceStatus.isDueSoon) "(yaklaşıyor)" else ""}",
                            color = if (serviceStatus.isOverdue) CcColors.red else if (serviceStatus.isDueSoon) CcColors.orange else CcColors.green,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = "Güncel toplam: ${DistanceFormatter.format(session.odometerKm, useMph, 1)}  ·  Trip A: ${DistanceFormatter.format(session.tripAKm, useMph, 1)}  ·  Trip B: ${DistanceFormatter.format(session.tripBKm, useMph, 1)}",
                        color = CcColors.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CcSmallButton(
                            text = "TRIP A/B SIFIRLA",
                            onClick = { confirmTripsReset = true; confirmOdometerReset = false; confirmDragPeaksReset = false }
                        )
                        CcSmallButton(
                            text = "0–60 / 0–100 REKOR SIFIRLA",
                            onClick = { confirmDragPeaksReset = true; confirmOdometerReset = false; confirmTripsReset = false }
                        )
                        CcSmallButton(
                            text = "ODO SIFIRLA",
                            onClick = { confirmOdometerReset = true; confirmTripsReset = false; confirmDragPeaksReset = false },
                            danger = true
                        )
                    }
                    if (confirmOdometerReset) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF2A0E12))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Kalıcı sayaç 0 km'e dönecek. Emin misiniz?",
                                color = Color(0xFFFF8A80),
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    confirmOdometerReset = false
                                    onResetOdometer()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.red),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("SIFIRLA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { confirmOdometerReset = false },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("VAZGEÇ", color = CcColors.muted, fontSize = 11.sp) }
                        }
                    }
                    if (confirmTripsReset) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF1A1E29))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Trip A ve Trip B sayaçları sıfırlansın mı?",
                                color = CcColors.text,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    confirmTripsReset = false
                                    session.resetTripA()
                                    session.resetTripB()
                                    session.pushToPrefs()
                                    onPrefsChange { it.copy(tripAKm = 0.0, tripBKm = 0.0) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.orange),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("SIFIRLA", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { confirmTripsReset = false },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("VAZGEÇ", color = CcColors.muted, fontSize = 11.sp) }
                        }
                    }
                    if (confirmDragPeaksReset) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF2A0E12))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Tüm 0–60, 0–100, 0–200, 1/4 mil ve tepe değer rekorları sıfırlansın mı?",
                                color = Color(0xFFFF8A80),
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    confirmDragPeaksReset = false
                                    session.resetDragRecords()
                                    session.resetPeaks()
                                    session.pushToPrefs()
                                    onPrefsChange { it }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.red),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("SIFIRLA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { confirmDragPeaksReset = false },
                                colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                                shape = RoundedCornerShape(6.dp)
                            ) { Text("VAZGEÇ", color = CcColors.muted, fontSize = 11.sp) }
                        }
                    }
                }
            }
        }

        if (query.isNotBlank() && !settingsSectionVisible(query)) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🔍", fontSize = 30.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "'" + query.trim() + "' için ayar bulunamadı",
                        color = CcColors.muted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }

    // Hazır modlardan biri ilk kez seçilirken tek seferlik yasal onay.
    // URBAN varsayılan davranış olduğu için uyarı istemez.
    pendingDriveMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { pendingDriveMode = null },
            containerColor = CcColors.panel,
            titleContentColor = CcColors.text,
            textContentColor = CcColors.text,
            title = {
                Text(
                    text = "⚠  YASAL UYARI · ${mode.title} MODU",
                    color = CcColors.gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${mode.title} · ${mode.summary}",
                        color = CcColors.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = DRIVE_MODE_LEGAL_HEADLINE,
                        color = CcColors.text,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp
                    )
                    DRIVE_MODE_LEGAL_BULLETS.forEach { bullet ->
                        Text(
                            text = "•  $bullet",
                            color = CcColors.muted,
                            fontSize = 9.5.sp,
                            lineHeight = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPrefsChange {
                            it.copy(driveMode = mode.name, driveModeLegalAccepted = true)
                        }
                        pendingDriveMode = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CcColors.gold),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        "OKUDUM, KABUL EDİYORUM",
                        color = Color(0xFF131313),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                Button(
                    onClick = { pendingDriveMode = null },
                    colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("VAZGEÇ", color = CcColors.muted, fontSize = 10.sp)
                }
            }
        )
    }
}

@Composable
private fun GnssStatusPanel(
    telemetry: UnifiedTelemetryState,
    maxAllowedErrorM: Float,
    useMph: Boolean
) {
    // GNSS paneli uydu sayısına bağlı değildir: geçerli bir konum fix'i hız
    // üretmek için yeterlidir. Emülatörde ve kapalı alanda uydu sayısı 0
    // gelirken hızın "0'a sabit" görünmesinin nedeni buydu.
    val gps by GpsSpeedMonitor.state.collectAsState()
    val ageSec = gps.fixAgeSec(SystemClock.elapsedRealtimeNanos())
    val fixAlive = gps.hasFix && ageSec < 5.0
    val accuracy = gps.horizontalAccuracyM
    val accColor = when {
        !fixAlive -> CcColors.red
        accuracy <= 5.0 -> CcColors.green
        accuracy <= 15.0 -> CcColors.gold
        else -> CcColors.orange
    }
    val sourceColor = when (gps.source) {
        GpsSpeedSource.DOPPLER -> CcColors.green
        GpsSpeedSource.POSITION -> CcColors.cyan
        GpsSpeedSource.NONE -> CcColors.gold
    }
    val shownSpeed = if (useMph) gps.speedKmh * 0.621371 else gps.speedKmh
    val speedUnit = if (useMph) "mph" else "km/h"

    CcPanel(
        title = "🛰  GNSS / KONUM HIZI",
        subtitle = if (fixAlive) {
            "Konumdan hız canlı — kaynak: ${gps.sourceLabel}"
        } else {
            "Fix bekleniyor — uydu sayısı 0 olsa da konum fix'i yeterli"
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(CcColors.panel2)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "KONUM HIZI",
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = String.format(Locale.US, "%d", shownSpeed.roundToInt()),
                            color = if (fixAlive) sourceColor else CcColors.muted,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 40.sp
                        )
                        Text(
                            text = "  $speedUnit",
                            color = CcColors.muted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (fixAlive) gps.sourceLabel else "FIX YOK",
                        color = if (fixAlive) sourceColor else CcColors.red,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.6.sp
                    )
                    Text(
                        text = String.format(Locale.US, "hedef %.1f m/s", gps.targetSpeedMs),
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "UYDU",
                    if (gps.satelliteCount > 0) "${gps.satelliteCount}" else "—",
                    "adet",
                    if (gps.satelliteCount > 0) CcColors.green else CcColors.muted,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "YATAY HATA",
                    if (gps.hasFix) String.format(Locale.US, "%.1f", accuracy) else "—",
                    "m",
                    accColor,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "FIX YAŞI",
                    if (gps.hasFix) String.format(Locale.US, "%.1f", ageSec) else "—",
                    "s",
                    if (fixAlive) CcColors.cyan else CcColors.red,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "HIZ DOĞR.",
                    if (gps.hasFix) String.format(Locale.US, "%.2f", gps.accuracyMs) else "—",
                    "m/s",
                    CcColors.cyan,
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "KONUM FARKI",
                    if (gps.positionWindowSec > 0.0) {
                        String.format(Locale.US, "%.1f", gps.positionSpeedKmh)
                    } else {
                        "—"
                    },
                    speedUnit,
                    CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "PENCERE",
                    if (gps.positionWindowSec > 0.0) {
                        String.format(Locale.US, "%.1f", gps.positionWindowSec)
                    } else {
                        "—"
                    },
                    "s",
                    CcColors.muted,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "İRTİFA",
                    if (gps.hasAltitude) String.format(Locale.US, "%.0f", gps.altitudeM) else "—",
                    "m",
                    CcColors.muted,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "FIX",
                    "${gps.acceptedFixCount}",
                    "adet",
                    CcColors.muted,
                    Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(CcColors.panel2)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        !gps.hasFix -> "● KONUM FIX'İ BEKLENİYOR"
                        gps.speedKmh < 0.5 -> "● DURUŞ: KONUM HIZI 0"
                        else -> "● HAREKET: KONUM TABANLI HIZ"
                    },
                    color = when {
                        !gps.hasFix -> CcColors.gold
                        gps.speedKmh < 0.5 -> CcColors.cyan
                        else -> CcColors.green
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "YÖN ${gps.bearingDeg.roundToInt()}°",
                    color = CcColors.muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = "Doppler yoksa, sıfırda donmuşsa veya konumla çelişiyorsa " +
                    "0.9–3.0 s'lik konum penceresinin Haversine hızı kullanılır. " +
                    "${maxAllowedErrorM.roundToInt()} m üzeri yatay hata reddedilir; " +
                    "2.5 s'den eski fix hızı söndürür. Uydu sayısı hız için şart değildir.",
                color = CcColors.muted,
                fontSize = 10.sp
            )
        }
    }
}

// =====================================================================
// YOL BİLGİSAYARI & DRAG
// =====================================================================

@Composable
private fun RideDataTab(
    session: RideSessionState,
    telemetry: UnifiedTelemetryState,
    rideRevision: Int,
    activeBike: BikeMechanicalProfile,
    fuelLevelRatio: Float,
    fuelUnitCode: String,
    serviceIntervalKm: Double,
    lastServiceOdometerKm: Double,
    useMph: Boolean,
    onResetTripA: () -> Unit,
    onResetTripB: () -> Unit,
    onResetPeaks: () -> Unit,
    onResetDrag: () -> Unit,
    onMarkServiced: () -> Unit,
    onServiceIntervalChange: (Double) -> Unit
) {
    // rideRevision, 2 Hz'lik sayaç yenilemesini bu ekrana bağlar.
    val revision = rideRevision

    val speedFactor = if (useMph) 0.621371 else 1.0
    val speedUnit = if (useMph) "mph" else "km/h"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(13.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item {
            CcPanel(
                title = "📡  CANLI TELEMETRİ",
                subtitle = "${activeBike.brand} ${activeBike.modelName}  ·  ${activeBike.engineConfig.displayName}"
            ) {
                CcStatGrid(
                    items = listOf(
                        CcStatSpec("HIZ", "${(telemetry.displayedSpeedKmh * speedFactor).roundToInt()}", speedUnit, CcColors.orange),
                        CcStatSpec("VİTES", telemetry.gearDisplayString, if (telemetry.isClutchPulled) "DEBRİYAJ" else "", CcColors.cyan),
                        CcStatSpec("DEVİR", "${telemetry.actualEngineRpm.roundToInt()}", "RPM", CcColors.red),
                        CcStatSpec("YATIŞ", "${telemetry.leanAngleDeg.roundToInt()}", "°", CcColors.green),
                        CcStatSpec("BEYGİR", "${telemetry.estimatedWheelHorsepower.roundToInt()}", "whp", CcColors.gold)
                    ),
                    portraitColumns = 3
                )
            }
        }

        item {
            CcPanel(
                title = "🧭  YOL BİLGİSAYARI",
                subtitle = "Seans sayaçları uygulama kapansa da korunur"
            ) {
                CcStatGrid(
                    items = listOf(
                        CcStatSpec("TRIP A", DistanceFormatter.numeric(session.tripAKm, useMph, 2), DistanceFormatter.unit(useMph), CcColors.cyan),
                        CcStatSpec("TRIP B", DistanceFormatter.numeric(session.tripBKm, useMph, 2), DistanceFormatter.unit(useMph), CcColors.cyan),
                        CcStatSpec("SEANS", DistanceFormatter.numeric(session.sessionKm, useMph, 2), DistanceFormatter.unit(useMph), CcColors.orange),
                        CcStatSpec("ODOMETER", DistanceFormatter.numeric(session.odometerKm, useMph, 1), DistanceFormatter.unit(useMph), CcColors.text),
                        CcStatSpec("ORT. HIZ", String.format(Locale.US, "%.1f", session.avgSpeedKmh * speedFactor), speedUnit, CcColors.green),
                        CcStatSpec("SÜRE", formatDuration(session.rideTimeSeconds), "", CcColors.muted)
                    ),
                    portraitColumns = 3
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcSmallButton("TRIP A SIFIRLA", onResetTripA)
                    CcSmallButton("TRIP B SIFIRLA", onResetTripB)
                }
            }
        }

        item {
            // Yakıt: sensör yok; model motor yükünden debi kestirir. Depo
            // seviyesi kullanıcı ayarıdır, seans tüketimi bu seviyeden düşülür.
            val avgL100 = session.sessionFuelConsumptionLPer100Km
            val instantL100 = session.instantFuelConsumptionLPer100Km
            // Tüketim birimi Ayarlar > Birimler'deki fuelUnitCode'u izler; hız
            // biriminden bağımsızdır. Hacim de yakıt birimine uyar (mpg -> gal).
            val fuelUnit = when (fuelUnitCode.lowercase()) {
                "kml" -> "km/L"
                "mpg" -> "mpg"
                else -> "L/100"
            }
            val useGallons = fuelUnitCode.lowercase() == "mpg"
            val volumeFactor = if (useGallons) 0.264172 else 1.0
            val volumeUnit = if (useGallons) "gal" else "L"
            fun consumption(l100: Double): String {
                if (!l100.isFinite() || l100 <= 0.05) return "—"
                val value = when (fuelUnitCode.lowercase()) {
                    "kml" -> 100.0 / l100
                    "mpg" -> 235.214583 / l100
                    else -> l100
                }
                return String.format(Locale.US, "%.1f", value)
            }

            val tankLiters = activeBike.fuelTankCapacityLiters * fuelLevelRatio
            val remainingLiters = (tankLiters - session.fuelUsedLiters).coerceAtLeast(0.0)
            // 1 km'lik seans ortalaması henüz gürültülü; menzilde fabrika
            // tüketimine düşülür, 1 km sonrası ölçülen ortalama kullanılır.
            val rangeL100 = if (session.sessionKm >= 1.0 && avgL100 > 0.1) {
                avgL100
            } else {
                activeBike.avgFuelConsumptionLPer100Km
            }
            val rangeKm = if (rangeL100 > 0.1) remainingLiters / rangeL100 * 100.0 else 0.0

            CcPanel(
                title = "⛽  YAKIT",
                subtitle = "Tahmini tüketim: rölanti debisi + tekerlek gücü · depo seviyesi ayarlardan"
            ) {
                CcStatGrid(
                    items = listOf(
                        CcStatSpec("ORT. TÜKETİM", consumption(avgL100), fuelUnit, CcColors.cyan),
                        CcStatSpec("ANLIK", consumption(instantL100), fuelUnit, CcColors.gold),
                        CcStatSpec("FABRİKA", consumption(activeBike.avgFuelConsumptionLPer100Km), fuelUnit, CcColors.muted),
                        CcStatSpec("DEPO", "${(fuelLevelRatio * 100).roundToInt()}", "%", CcColors.green),
                        CcStatSpec("KALAN YAKIT", String.format(Locale.US, "%.2f", remainingLiters * volumeFactor), volumeUnit, CcColors.orange),
                        CcStatSpec("MENZİL", DistanceFormatter.numeric(rangeKm, useMph, 0), DistanceFormatter.unit(useMph), CcColors.orange)
                    ),
                    portraitColumns = 3
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Bu seans ${String.format(Locale.US, "%.2f", session.fuelUsedLiters * volumeFactor)} $volumeUnit tükendi · depo ${String.format(Locale.US, "%.1f", activeBike.fuelTankCapacityLiters * volumeFactor)} $volumeUnit",
                    color = CcColors.muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        item {
            // Servis aralığı: yağ/filtre bakımı km bazlı izlenir. Kayıt yoksa
            // sayaç başlatılmaz; kullanıcı "SERVİS YAPILDI" ile o anki ODO'yu
            // referans alır. Böylece ikinci el motosiklette yanlış alarm olmaz.
            val service = MaintenanceCalculator.status(
                odometerKm = session.odometerKm,
                lastServiceOdometerKm = lastServiceOdometerKm,
                intervalKm = serviceIntervalKm
            )
            val serviceColor = when {
                service.isOverdue -> CcColors.red
                service.isDueSoon -> CcColors.orange
                else -> CcColors.green
            }
            val remainingValue = if (service.hasRecord) {
                DistanceFormatter.numeric(kotlin.math.abs(service.remainingKm), useMph, 0)
            } else {
                "—"
            }

            CcPanel(
                title = "🔧  SERVİS & BAKIM",
                subtitle = "Kilometre bazlı bakım hatırlatıcısı · yağ/filtre servisi"
            ) {
                CcStatGrid(
                    items = listOf(
                        CcStatSpec(
                            if (service.isOverdue) "GECİKEN" else "KALAN",
                            remainingValue,
                            if (service.hasRecord) DistanceFormatter.unit(useMph) else "",
                            serviceColor
                        ),
                        CcStatSpec(
                            "DURUM",
                            when {
                                !service.hasRecord -> "KAYIT YOK"
                                service.isOverdue -> "GECİKTİ"
                                service.isDueSoon -> "YAKLAŞTI"
                                else -> "NORMAL"
                            },
                            "",
                            serviceColor
                        ),
                        CcStatSpec("ARALIK", String.format(Locale.US, "%,.0f", service.intervalKm), "km", CcColors.text),
                        CcStatSpec(
                            "SON SERVİS",
                            if (service.hasRecord) DistanceFormatter.numeric(service.lastServiceKm, useMph, 0) else "—",
                            if (service.hasRecord) DistanceFormatter.unit(useMph) else "",
                            CcColors.cyan
                        ),
                        CcStatSpec(
                            "SERVİSTEN BERİ",
                            if (service.hasRecord) DistanceFormatter.numeric(service.sinceServiceKm, useMph, 0) else "—",
                            if (service.hasRecord) DistanceFormatter.unit(useMph) else "",
                            CcColors.muted
                        ),
                        CcStatSpec("İLERLEME", "${(service.progress * 100).roundToInt()}", "%", serviceColor)
                    ),
                    portraitColumns = 3
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(CcColors.panel3)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(service.progress)
                            .fillMaxHeight()
                            .background(serviceColor)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "ARALIK  ${String.format(Locale.US, "%,.0f", serviceIntervalKm)} km",
                        color = CcColors.muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Slider(
                        value = serviceIntervalKm.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 500f).roundToInt() * 500).toDouble()
                            onServiceIntervalChange(
                                snapped.coerceIn(
                                    MaintenanceCalculator.MIN_INTERVAL_KM,
                                    MaintenanceCalculator.MAX_INTERVAL_KM
                                )
                            )
                        },
                        valueRange = MaintenanceCalculator.MIN_INTERVAL_KM.toFloat()..
                            MaintenanceCalculator.MAX_INTERVAL_KM.toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = CcColors.orange,
                            activeTrackColor = CcColors.orange,
                            inactiveTrackColor = CcColors.panel3
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))
                CcSmallButton(
                    if (service.hasRecord) "SERVİS YAPILDI" else "SERVİS TAKİBİNİ BAŞLAT",
                    onMarkServiced
                )
                if (service.isOverdue) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Servis aralığı aşıldı; yağ/filtre bakımını yaptırıp sayacı sıfırla.",
                        color = CcColors.red,
                        fontSize = 10.sp
                    )
                }
            }
        }

        item {
            CcPanel(
                title = "🏆  TEPE DEĞERLER",
                subtitle = "Bu motosiklet profiliyle kaydedilen en yüksek değerler"
            ) {
                CcStatGrid(
                    items = listOf(
                        CcStatSpec("MAKS HIZ", "${(session.peakSpeedKmh * speedFactor).roundToInt()}", speedUnit, CcColors.orange),
                        CcStatSpec("MAKS DEVİR", "${session.peakRpm.roundToInt()}", "RPM", CcColors.red),
                        CcStatSpec("SOL YATIŞ", "${session.peakLeanLeftDeg.roundToInt()}", "°", CcColors.cyan),
                        CcStatSpec("SAĞ YATIŞ", "${session.peakLeanRightDeg.roundToInt()}", "°", CcColors.cyan),
                        CcStatSpec("TEKER AÇI", "${session.peakWheelieDeg.roundToInt()}", "°", CcColors.green),
                        CcStatSpec("EN UZUN TEKER", String.format(Locale.US, "%.2f", session.longestWheelieSec), "s", CcColors.green),
                        CcStatSpec("TEKER MESAFESİ", String.format(Locale.US, "%.1f", session.longestWheelieMeters), "m", CcColors.green),
                        CcStatSpec("VİTES GÜVENİ", "${(telemetry.gearConfidence * 100).roundToInt()}", "%", CcColors.gold)
                    ),
                    portraitColumns = 3
                )
                Spacer(Modifier.height(8.dp))
                CcSmallButton("TEPE DEĞERLERİ SIFIRLA", onResetPeaks, danger = true)
            }
        }

        item {
            CcPanel(
                title = "🏁  DRAG BOX",
                subtitle = "Duruştan otomatik ölçüm: 0–60, 0–100, 0–200 ve çeyrek mil"
            ) {
                if (session.dragActive) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF10261A))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("● KALKIŞ ÖLÇÜLÜYOR", color = CcColors.green, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        Text(
                            "t = ${String.format(Locale.US, "%.2f", session.dragElapsedSec)} s   ·   ${session.dragDistanceM.roundToInt()} m   ·   ${session.dragSpeedKmh.roundToInt()} km/h",
                            color = CcColors.text,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcStatTile(
                        "0–60 KM/H",
                        if (session.best0to60Sec > 0) String.format(Locale.US, "%.2f", session.best0to60Sec) else "—",
                        "s",
                        CcColors.gold,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "0–100 KM/H",
                        if (session.best0to100Sec > 0) String.format(Locale.US, "%.2f", session.best0to100Sec) else "—",
                        "s",
                        CcColors.orange,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "0–200 KM/H",
                        if (session.best0to200Sec > 0) String.format(Locale.US, "%.2f", session.best0to200Sec) else "—",
                        "s",
                        CcColors.red,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcStatTile(
                        "1/4 MİL",
                        if (session.bestQuarterMileSec > 0) String.format(Locale.US, "%.2f", session.bestQuarterMileSec) else "—",
                        "s",
                        CcColors.gold,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "SON 0–60",
                        if (session.last0to60Sec > 0) String.format(Locale.US, "%.2f", session.last0to60Sec) else "—",
                        "s",
                        CcColors.cyan,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "SON 0–100",
                        if (session.last0to100Sec > 0) String.format(Locale.US, "%.2f", session.last0to100Sec) else "—",
                        "s",
                        CcColors.cyan,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                CcSmallButton("DRAG REKORLARINI SIFIRLA", onResetDrag, danger = true)
            }
        }

        item {
            val perf = remember(activeBike) { PerformanceCalculator.snapshot(activeBike) }
            val prediction = remember(activeBike) { AccelerationModel.predict(activeBike) }
            val bestMeasured = session.best0to100Sec
            CcPanel(
                title = "DYNO  ·  ŞANZIMAN MATEMATİĞİ",
                subtitle = "${activeBike.brand} ${activeBike.modelName}  ·  ${perf.gearCount} vites  ·  ${activeBike.finalDriveType.displayName}"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcStatTile(
                        "GÜÇ/AĞIRLIK",
                        String.format(Locale.US, "%.0f", perf.powerToWeightHpPerTon),
                        "hp/t",
                        CcColors.orange,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "TEKER TORKU",
                        String.format(Locale.US, "%.0f", perf.peakWheelTorqueNm),
                        "Nm · ${perf.peakWheelTorqueGear}. vites",
                        CcColors.gold,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "PİSTON HIZI",
                        String.format(Locale.US, "%.1f", perf.meanPistonSpeedAtRedlineMs),
                        "m/s",
                        CcColors.cyan,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "MENZİL",
                        String.format(Locale.US, "%.0f", perf.fullTankRangeKm),
                        "km",
                        CcColors.green,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcStatTile(
                        "0-100 TAHMİN",
                        formatSeconds(prediction.zeroTo100Sec),
                        "s",
                        CcColors.orange,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "ÇEYREK MİL",
                        formatSeconds(prediction.quarterMileSec),
                        if (prediction.quarterMileSpeedKmh > 0.0) {
                            "s · ${prediction.quarterMileSpeedKmh.roundToInt()} km/h"
                        } else {
                            "s"
                        },
                        CcColors.cyan,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "SON HIZ TAHMİN",
                        String.format(Locale.US, "%.0f", prediction.topSpeedKmh),
                        if (prediction.dragLimited) "km/h · aero" else "km/h · vites",
                        CcColors.gold,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "ÖLÇÜLEN 0-100",
                        formatSeconds(bestMeasured),
                        if (bestMeasured > 0.0 && prediction.zeroTo100Sec > 0.0) {
                            "s · %+.1f".format(
                                Locale.US,
                                bestMeasured - prediction.zeroTo100Sec
                            )
                        } else {
                            "s · kayıt yok"
                        },
                        CcColors.green,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "VİTES",
                        color = CcColors.muted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.width(26.dp)
                    )
                    Text(
                        "TEORİK HIZ  ·  REDLINE",
                        color = CcColors.muted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (useMph) "MPH" else "KM/H",
                        color = CcColors.muted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(40.dp),
                        textAlign = TextAlign.End
                    )
                    Text(
                        "OPT. RPM",
                        color = CcColors.muted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(56.dp),
                        textAlign = TextAlign.End
                    )
                }
                Spacer(Modifier.height(6.dp))
                perf.gears.forEach { gear ->
                    CcGearBarRow(
                        gear = gear,
                        maxSpeedKmh = perf.topSpeedKmh,
                        useMph = useMph
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Optimum devir, mevcut vitesin tekerlek torkunun üst vitese " +
                        "eşitlendiği noktadır (T·i[n] = T·i[n+1]); shift-light bu devri kullanır. " +
                        "Teorik hız, yüklü lastik yarıçapı ve redline üzerinden hesaplanır.",
                    color = CcColors.muted.copy(alpha = 0.75f),
                    fontSize = 9.sp,
                    lineHeight = 13.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "SON DİŞLİ  ${activeBike.frontSprocketTeeth}/${activeBike.rearSprocketTeeth}",
                        color = CcColors.cyan,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        "BİRİNCİL  ${String.format(Locale.US, "%.3f", perf.primaryReductionRatio)}:1",
                        color = CcColors.cyan,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        "LASTİK  ${activeBike.rearTire.toSpecString()}",
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Son revizyon: $revision  ·  Motor profili: ${activeBike.profileId}",
                    color = CcColors.muted.copy(alpha = 0.65f),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

// =====================================================================
// SİMÜLATÖR
// =====================================================================

@Composable
private fun SimulatorTab(
    simulation: SimulationController,
    activeBike: BikeMechanicalProfile,
    spec: DeclarativeGaugeSpec,
    prefs: ClusterPreferences,
    session: RideSessionState,
    language: AppLanguage,
    onAdminUnlocked: () -> Unit
) {
    // Gizli admin hareketi: "Simülatörü etkinleştir" etiketine 6 saniye içinde
    // 7 dokunuş. Sayaç etikete bağlıdır; anahtara bağlansaydı yedi dokunuş
    // simülasyonu yedi kez açıp kapatırdı.
    val haptics = LocalHapticFeedback.current
    var adminTaps by remember { mutableIntStateOf(0) }
    var lastAdminTapAt by remember { mutableLongStateOf(0L) }
    val registerAdminTap: () -> Unit = {
        val now = SystemClock.elapsedRealtime()
        val next = if (now - lastAdminTapAt > AdminSession.TAP_WINDOW_MS) 1 else adminTaps + 1
        lastAdminTapAt = now
        if (next >= AdminSession.TAP_FEEDBACK_AFTER) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (next >= AdminSession.TAP_TARGET) {
            adminTaps = 0
            onAdminUnlocked()
        } else {
            adminTaps = next
        }
    }
    // Sekme açıkken 10 Hz canlı önizleme; kadranın aynısı, aynı telemetri.
    // İlk değer `remember` içinde okunur: StateFlow.value doğrudan composition
    // gövdesinde çağrılırsa `StateFlowValueCalledInComposition` lint hatası olur.
    val initialPreviewTelemetry = remember {
        NativeTelemetryEngineBridge.telemetryState.value
    }
    val preview by produceState(
        initialValue = initialPreviewTelemetry,
        key1 = simulation.active
    ) {
        while (true) {
            value = NativeTelemetryEngineBridge.telemetryState.value
            delay(100)
        }
    }

    val speedFactor = if (prefs.useMph) 0.621371 else 1.0
    val speedUnit = if (prefs.useMph) "mph" else "km/h"

    val controlsColumn: @Composable (Modifier) -> Unit = { colMod ->
        Column(
            modifier = colMod,
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            CcPanel(
                title = "🎛  CANLI TEST SÜRÜŞÜ",
                subtitle = "Simülatör aynı C++ fizik hattını ve aynı göstergeyi besler"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcSwitchRow(
                        title = "Simülatörü etkinleştir",
                        description = if (simulation.active) "Gerçek sensörler devre dışı; test telemetrisi yayınlanıyor"
                        else "Kapalıyken gerçek GNSS + IMU verisi kullanılır",
                        checked = simulation.active,
                        onChange = { if (it) simulation.start() else simulation.stop() },
                        onTitleClick = registerAdminTap,
                        titleBadge = if (adminTaps >= AdminSession.TAP_FEEDBACK_AFTER) {
                            "ADMIN ${adminTaps}/${AdminSession.TAP_TARGET}"
                        } else {
                            null
                        }
                    )
                    CcSliderRow(
                        title = "Hız",
                        valueLabel = "${(simulation.speedKmh * speedFactor).roundToInt()} $speedUnit",
                        value = simulation.speedKmh,
                        range = 0f..320f,
                        onChange = { simulation.setSpeed(it) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Sıralı vites: tek kademe küçült / büyült. Numaralı
                        // şerit hedef vitesi seçer, gösterge yine sırayla yürür.
                        CcSmallButton(text = "▼", onClick = { simulation.shiftDown() })
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (g in 0..activeBike.effectiveGearCount) {
                                CcGearButton(
                                    label = if (g == 0) "N" else "$g",
                                    selected = simulation.gear == g,
                                    onClick = { simulation.selectGear(g) }
                                )
                            }
                        }
                        CcSmallButton(text = "▲", onClick = { simulation.shiftUp() })
                    }
                    CcSwitchRow(
                        title = "Debriyaj çekili",
                        description = "Motor devrini tekerlekten ayırır; coasting durumu",
                        checked = simulation.clutchIn,
                        onChange = { simulation.clutchIn = it; simulation.start() }
                    )
                    CcSliderRow(
                        title = "Viraj yatış açısı",
                        valueLabel = "${simulation.leanDeg.roundToInt()}°",
                        value = simulation.leanDeg,
                        range = -58f..58f,
                        onChange = { simulation.setLean(it) }
                    )
                    CcSliderRow(
                        title = "Teker (wheelie) açısı",
                        valueLabel = "${simulation.wheelieDeg.roundToInt()}°",
                        value = simulation.wheelieDeg,
                        range = 0f..62f,
                        onChange = { simulation.setWheelie(it) }
                    )
                }
            }

            CcPanel(
                title = "⚡  HAZIR SENARYOLAR",
                subtitle = "Tek dokunuşla gerçekçi test koşulları"
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CcChip("0–100 KALKIŞ", false, simulation::launchScenario)
                    CcChip("KANYON 84", false, simulation::canyonScenario)
                    CcChip("TEKER 34°", false, simulation::wheelieScenario)
                    CcChip("299 KM/H", false, simulation::highSpeedScenario)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Mevcut motor: ${activeBike.brand} ${activeBike.modelName}  ·  ${activeBike.gearRatios.size} vites  ·  " +
                        "redline ${activeBike.redlineRpm.roundToInt()} RPM",
                    color = CcColors.muted,
                    fontSize = 10.sp
                )
            }
        }
    }

    val previewColumn: @Composable (Modifier, Modifier) -> Unit = { colMod, canvasMod ->
        Column(
            modifier = colMod,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CANLI KADRAN ÖNİZLEMESİ  ·  #${spec.modelNumber} ${spec.brand} ${spec.modelName}",
                color = CcColors.muted,
                fontSize = 10.sp,
                letterSpacing = 0.6.sp
            )
            Box(
                modifier = canvasMod
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, CcColors.border, RoundedCornerShape(10.dp))
                    .background(Color.Black)
            ) {
                OemClusterCanvasRenderer(
                    spec = spec,
                    subModeIndex = prefs.selectedSubModeIndex,
                    telemetry = preview.copy(fuelLevelRatio = prefs.fuelLevelRatio),
                    rpmScalingMode = prefs.rpmScalingMode,
                    gpsHudEnabled = prefs.gpsHudEnabled,
                    // Önizleme örnek değerleri: HUD yerleşimini simülasyon
                    // hızıyla gösterir. Canlı kadran gerçek GpsSpeedMonitor akışını kullanır.
                    gpsState = GpsSpeedUiState(
                        hasFix = true,
                        speedKmh = preview.trueSpeedKmh,
                        targetSpeedMs = preview.trueSpeedMs,
                        accuracyMs = 0.3,
                        horizontalAccuracyM = 4.0,
                        satelliteCount = 12,
                        source = GpsSpeedSource.DOPPLER,
                        bearingDeg = 42.0,
                        hasAltitude = true,
                        altitudeM = 128.0,
                        acceptedFixCount = 1
                    ),
                    wheelieDisplayMode = prefs.wheelieDisplayMode,
                    useMph = prefs.useMph,
                    useFahrenheit = prefs.useFahrenheit,
                    clock24h = prefs.clock24h,
                    fuelUnitCode = prefs.fuelUnitCode,
                    chromaKeyGreenScreen = false,
                    oledPixelShiftOffset = androidx.compose.ui.geometry.Offset.Zero,
                    language = language,
                    tripKm = session.tripAKm,
                    odometerKm = session.odometerKm,
                    sessionKm = session.sessionKm,
                    tripBKm = session.tripBKm,
                    showStatusRail = prefs.showStatusRail,
                    activeBike = activeBike,
                    best0to60Sec = session.best0to60Sec,
                    best0to100Sec = session.best0to100Sec,
                    peakSpeedKmh = session.peakSpeedKmh,
                    peakLeanLeftDeg = session.peakLeanLeftDeg,
                    peakLeanRightDeg = session.peakLeanRightDeg,
                    avgSpeedKmh = session.avgSpeedKmh,
                    rideTimeSeconds = session.rideTimeSeconds,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "HIZ",
                    "${(preview.displayedSpeedKmh * speedFactor).roundToInt()}",
                    speedUnit,
                    CcColors.orange,
                    Modifier.weight(1f)
                )
                CcStatTile("VİTES", preview.gearDisplayString, "", CcColors.cyan, Modifier.weight(1f))
                CcStatTile("DEVİR", "${preview.actualEngineRpm.roundToInt()}", "RPM", CcColors.red, Modifier.weight(1f))
                CcStatTile("SHIFT", preview.shiftLightState.shortLabel(), "", CcColors.green, Modifier.weight(1f))
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth < 680.dp) {
            // Tek kaydırma: önizleme ve kontroller aynı akışta. Ağırlıklı iki
            // panel yerine tek blok; kontrol paneli asla ekranın altında kırpılmaz.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                previewColumn(
                    Modifier.fillMaxWidth(),
                    Modifier.fillMaxWidth().height(232.dp)
                )
                controlsColumn(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    controlsColumn(Modifier.fillMaxWidth())
                }
                previewColumn(
                    Modifier.weight(0.95f).fillMaxHeight(),
                    Modifier.fillMaxWidth().weight(1f)
                )
            }
        }
    }
}

private data class CcStatSpec(
    val label: String,
    val value: String,
    val unit: String,
    val color: Color
)

@Composable
private fun CcStatGrid(
    items: List<CcStatSpec>,
    portraitColumns: Int = 3
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = if (maxWidth < 580.dp) portraitColumns else items.size.coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(cols).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { item ->
                        CcStatTile(item.label, item.value, item.unit, item.color, Modifier.weight(1f))
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// =====================================================================
// ORTAK BİLEŞENLER
// =====================================================================

@Composable
private fun CcSectionLabel(index: String, title: String, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = index,
            color = CcColors.orange,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = title,
            color = CcColors.text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.8.sp,
            maxLines = 1
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(CcColors.border)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = detail,
            color = CcColors.muted.copy(alpha = 0.6f),
            fontSize = 8.sp,
            letterSpacing = 1.sp,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------
// KONSOL YÜZEYİ — tek blok ayar ekranı
// ---------------------------------------------------------------------

/**
 * Ayarlar / garaj / telemetri / simülatör sekmelerinde bütün bölümleri tek bir
 * yüzeyde toplar. [LocalCcConsoleMode] true iken [CcPanel] kart, gölge ve kendi
 * başlık şeridini çizmez; satır içi bölüm başlığına dönüşür. Böylece ekran
 * "üstte/ortada/altta duran ayrı bloklar" yerine tek bir konsol olur, başlık
 * şeritleri menüyü sıkıştırmaz.
 */
private val LocalCcConsoleMode = staticCompositionLocalOf { false }

@Composable
private fun CcConsoleScaffold(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = CcColors.panel,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, CcColors.border)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                CcColors.orange.copy(alpha = 0.9f),
                                CcColors.cyan.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
            )
            CompositionLocalProvider(LocalCcConsoleMode provides true) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun CcConsoleSectionHeader(title: String, subtitle: String?) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(CcColors.border.copy(alpha = 0.55f))
        )
        Spacer(Modifier.height(9.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(13.dp)
                    .background(CcColors.orange, RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = CcColors.text,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = CcColors.muted.copy(alpha = 0.85f),
                fontSize = 9.sp,
                lineHeight = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 11.dp)
            )
        }
    }
}

@Composable
fun CcPanel(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    val cleanTitle = title.dropWhile { !it.isLetterOrDigit() }.ifBlank { title }
    if (LocalCcConsoleMode.current) {
        // Tek konsol içinde: kart, gölge ve ayrı başlık şeridi çizilmez.
        Column(modifier = Modifier.fillMaxWidth()) {
            CcConsoleSectionHeader(cleanTitle, subtitle)
            Spacer(Modifier.height(Space.md))
            content()
        }
        return
    }
    Surface(
        color = Colors.panel,
        shape = RoundedCornerShape(Radius.xl),
        border = BorderStroke(Dim.stroke, Colors.border),
        shadowElevation = Dim.n4,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dim.n2)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Colors.accent.copy(alpha = 0.85f),
                                Colors.accent.copy(alpha = 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Space.xl, end = Space.xl, top = Space.lg, bottom = Space.xl)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(Space.s5)
                            .background(Colors.accent, RoundedCornerShape(Radius.xs))
                    )
                    Spacer(Modifier.width(Space.md))
                    Text(
                        text = cleanTitle,
                        color = Colors.text,
                        fontSize = Type.caption,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = Tracking.normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.width(Space.lg))
                        Text(
                            text = subtitle,
                            color = Colors.muted.copy(alpha = 0.75f),
                            fontSize = Type.tiny,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = Dim.n360)
                        )
                    }
                }
                Spacer(Modifier.height(Space.md))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dim.hair)
                        .background(Colors.border.copy(alpha = 0.55f))
                )
                Spacer(Modifier.height(Space.m7))
                content()
            }
        }
    }
}

// =====================================================================
// SÜRÜŞ MODU YASAL UYARISI
// =====================================================================

/**
 * ECO / SPORT / CUSTOM modlarının sorumluluk metni.
 *
 * Tek kaynak: hem ayarlar panelindeki kalıcı not ([CcLegalNotice]) hem de bir
 * mod ilk kez seçilirken açılan onay diyaloğu bu listeyi okur. Metin
 * güncellendiğinde iki yerde tutarsızlık oluşamaz.
 *
 * Not: Uygulama motosikletin gaz/ateşleme/şanzıman kontrolüne müdahale etmez;
 * mod, yalnızca Sanal ECU'nun gösterge üzerindeki vites ve shift-light
 * hesabını değiştirir. Uyarı bu sınırı açıkça söyler.
 */
private const val DRIVE_MODE_LEGAL_HEADLINE =
    "Bu modlar bir sürüş yardımcısı değil, gösterge simülasyonudur."

private val DRIVE_MODE_LEGAL_BULLETS: List<String> = listOf(
    "Uygulama bir ECU değildir: gaz, ateşleme, fren veya şanzımana müdahale etmez. " +
        "Gerçek vitesi her zaman siz atarsınız; mod yalnızca göstergedeki vites ve " +
        "shift-light devrini hesaplar.",
    "ECO, SPORT ve CUSTOM yalnızca kapalı devre / pist kullanımı ve gösterge " +
        "denemesi için öngörülmüştür. Trafikte geçerli trafik kuralları ve üreticinin " +
        "önerdiği devir aralıkları esastır.",
    "SPORT modu motoru sürekli yüksek devir bandında tutar: yakıt tüketimi, gürültü, " +
        "ısı ve mekanik aşınma artar; egzoz/emisyon mevzuatına aykırı kullanım sizi " +
        "bağlar ve garantiyi etkileyebilir.",
    "Devir, hız ve vites seçimi tamamen sürücünün sorumluluğundadır. Bu modların " +
        "kullanımından doğabilecek hasar, ceza veya kaza sonuçlarından geliştirici " +
        "sorumlu tutulamaz.",
    "Motor soğukken, yolcu taşırken, ıslak/engebeli zeminde veya ilk kez " +
        "alışmadığınız bir motosiklette yüksek devir modlarını kullanmayın."
)

/** Ayarlar panelinde sürekli görünen yasal uyarı bloğu. */
@Composable
private fun CcLegalNotice() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.n9))
            .background(Colors.warn.copy(alpha = 0.12f))
            .border(Dim.stroke, Colors.warn.copy(alpha = 0.32f), RoundedCornerShape(Radius.n9))
            .padding(horizontal = Space.n10, vertical = Space.m7),
        verticalArrangement = Arrangement.spacedBy(Space.xxs)
    ) {
        Text(
            text = "⚠  YASAL UYARI",
            color = Colors.warn,
            fontSize = Type.body,
            fontWeight = FontWeight.Black,
            letterSpacing = Tracking.normal
        )
        Text(
            text = DRIVE_MODE_LEGAL_HEADLINE,
            color = Colors.text,
            fontSize = Type.body,
            fontWeight = FontWeight.SemiBold,
            lineHeight = Type.title
        )
        DRIVE_MODE_LEGAL_BULLETS.forEach { bullet ->
            Text(
                text = "•  $bullet",
                color = Colors.muted,
                fontSize = Type.tiny,
                lineHeight = Type.caption
            )
        }
    }
}

@Composable
fun CcSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    /** Etiket/başlık alanına dokunuş — anahtarı çevirmez (gizli hareket sayacı). */
    onTitleClick: (() -> Unit)? = null,
    /** Başlığın yanındaki küçük sayaç/ipucu. */
    titleBadge: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.ml))
            .background(if (checked) Colors.accentSoft else Colors.panel2)
            .border(
                Dim.stroke,
                if (checked) Colors.accent.copy(alpha = 0.35f) else Colors.border,
                RoundedCornerShape(Radius.ml)
            )
            .padding(horizontal = Space.n11, vertical = Space.m7),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick)
                    else Modifier
                )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = Colors.text,
                    fontSize = Type.caption,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (titleBadge != null) {
                    Spacer(Modifier.width(Space.m7))
                    Text(
                        text = titleBadge,
                        color = Colors.accent,
                        fontSize = Type.tiny,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Spacer(Modifier.height(Space.xxs))
            Text(description, color = Colors.muted, fontSize = Type.body, lineHeight = Type.title)
        }
        Spacer(Modifier.width(Space.md))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Colors.onAccent,
                checkedTrackColor = Colors.accent,
                uncheckedThumbColor = Colors.muted,
                uncheckedTrackColor = Colors.panel3,
                uncheckedBorderColor = Colors.border
            )
        )
    }
}

@Composable
fun CcSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    help: String? = null,
    note: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.ml))
            .background(Colors.panel2)
            .border(Dim.stroke, Colors.border, RoundedCornerShape(Radius.ml))
            .padding(horizontal = Space.n11, vertical = Space.m7)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Colors.text, fontSize = Type.body, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(Space.md))
            Surface(
                color = Colors.accentSoft,
                shape = RoundedCornerShape(Radius.s),
                border = BorderStroke(Dim.stroke, Colors.accent.copy(alpha = 0.30f))
            ) {
                Text(
                    text = valueLabel,
                    color = Colors.accent,
                    fontSize = Type.caption,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = Space.m7, vertical = Space.xxs)
                )
            }
        }
        if (help != null) {
            Spacer(Modifier.height(Space.xxs))
            Text(
                text = help,
                color = Colors.muted.copy(alpha = 0.78f),
                fontSize = Type.tiny,
                lineHeight = Type.caption
            )
        }
        if (note != null) {
            Spacer(Modifier.height(Space.xxs))
            Text(
                text = note,
                color = Colors.accent,
                fontSize = Type.tiny,
                lineHeight = Type.caption,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(Space.xxs))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Colors.accent,
                activeTrackColor = Colors.accent,
                inactiveTrackColor = Colors.panel3
            )
        )
    }
}

@Composable
fun CcChoiceRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, color = Colors.muted, fontSize = Type.tiny, letterSpacing = Tracking.normal, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Space.s))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.s)
        ) {
            options.forEachIndexed { index, label ->
                CcChip(text = label, selected = index == selectedIndex, onClick = { onSelect(index) })
            }
        }
    }
}

@Composable
fun CcChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = Colors.accent
) {
    Surface(
        color = if (selected) accent else Colors.panel2,
        shape = RoundedCornerShape(Radius.m),
        border = BorderStroke(Dim.stroke, if (selected) accent else Colors.border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = text,
            color = if (selected) Colors.onAccent else Colors.muted,
            fontSize = Type.body,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = Space.md, vertical = Space.m7)
        )
    }
}

@Composable
fun CcSmallButton(
    text: String,
    onClick: () -> Unit,
    danger: Boolean = false
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) Colors.dangerSoft.copy(alpha = 0.3f) else Colors.panel2
        ),
        border = BorderStroke(Dim.stroke, if (danger) Colors.danger.copy(alpha = 0.6f) else Colors.border),
        shape = RoundedCornerShape(Radius.m),
        contentPadding = PaddingValues(horizontal = Space.n11, vertical = Space.m7)
    ) {
        Text(
            text = text,
            color = if (danger) Colors.dangerSoft else Colors.muted,
            fontSize = Type.body,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun CcStatTile(
    label: String,
    value: String,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.n9))
            .background(
                Brush.verticalGradient(
                    listOf(Colors.panel2, lerp(Colors.panel, Colors.bg0, 0.18f))
                )
            )
            .border(Dim.stroke, color.copy(alpha = 0.22f), RoundedCornerShape(Radius.n9))
            .padding(horizontal = Space.n9, vertical = Space.n4)
    ) {
        Text(label, color = Colors.muted, fontSize = Type.micro, letterSpacing = Tracking.normal, maxLines = 1, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(Space.xxs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = color,
                fontSize = Type.subtitle,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
            if (unit.isNotBlank()) {
                Spacer(Modifier.width(Space.xxs))
                Text(unit, color = Colors.muted, fontSize = Type.tiny, modifier = Modifier.padding(bottom = Space.xxs))
            }
        }
    }
}

/** Saniye değerini tabloda okunur biçimde verir; ölçülemeyen değer "—" olur. */
private fun formatSeconds(value: Double): String =
    if (value > 0.0) String.format(Locale.US, "%.1f", value) else "—"

@Composable
private fun CcGearBarRow(
    gear: GearPerformance,
    maxSpeedKmh: Double,
    useMph: Boolean
) {
    val factor = if (useMph) 0.621371 else 1.0
    val fraction = (gear.topSpeedKmh / maxSpeedKmh.coerceAtLeast(1.0))
        .toFloat()
        .coerceIn(0.02f, 1f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dim.n2_5)
    ) {
        Text(
            text = "${gear.gear}",
            color = Colors.info,
            fontSize = Type.body,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(Dim.n26)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(Dim.n12)
                .clip(RoundedCornerShape(Radius.xs))
                .background(Colors.panel3)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Colors.accent.copy(alpha = 0.85f),
                                Colors.warn.copy(alpha = 0.90f)
                            )
                        )
                    )
            )
        }
        Text(
            text = String.format(Locale.US, "%.0f", gear.topSpeedKmh * factor),
            color = Colors.text,
            fontSize = Type.caption,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.End,
            modifier = Modifier.width(Dim.n40)
        )
        Text(
            text = String.format(Locale.US, "%.0f", gear.optimalShiftRpm),
            color = Colors.muted,
            fontSize = Type.body,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.End,
            modifier = Modifier.width(Dim.n56)
        )
    }
}

@Composable
fun CcTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = Colors.muted, fontSize = Type.body) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = Colors.text,
            fontSize = Type.body,
            fontFamily = FontFamily.Monospace
        ),
        shape = RoundedCornerShape(Radius.s),
        colors = ccTextFieldColors(),
        modifier = modifier.height(Dim.n46)
    )
}

@Composable
fun ccTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Colors.accent,
    unfocusedBorderColor = Colors.border,
    focusedContainerColor = Colors.panel2,
    unfocusedContainerColor = Colors.panel2,
    cursorColor = Colors.accent
)

@Composable
private fun CcGearButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) CcColors.cyan else CcColors.panel2,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (selected) CcColors.cyan else CcColors.border),
        modifier = Modifier.clickable { onClick() }
    ) {
        Text(
            text = label,
            color = if (selected) Color.Black else CcColors.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        )
    }
}

// =====================================================================
// YARDIMCILAR
// =====================================================================

object CcColors {
    val bg = McTheme.Colors.bg
    val panel = McTheme.Colors.panel
    val panel2 = McTheme.Colors.panel2
    val panel3 = McTheme.Colors.panel3
    val border = McTheme.Colors.border
    val borderAccent = McTheme.Colors.borderAccent
    val orange = McTheme.Colors.orange
    val orangeSoft = McTheme.Colors.accentSoft
    val cyan = McTheme.Colors.cyan
    val green = McTheme.Colors.green
    val red = McTheme.Colors.red
    val gold = McTheme.Colors.gold
    val text = McTheme.Colors.text
    val muted = McTheme.Colors.muted
}

private fun GaugeDisplayCategory.label(): String = when (this) {
    GaugeDisplayCategory.MODERN_TFT -> "TFT"
    GaugeDisplayCategory.ANALOG_HYBRID -> "ANALOG + LCD"
    GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD -> "LCD"
    GaugeDisplayCategory.RETRO_CLASSIC -> "RETRO"
    GaugeDisplayCategory.CUSTOM -> "CUSTOM"
}

private fun GaugeDisplayCategory.shortLabel(): String = when (this) {
    GaugeDisplayCategory.MODERN_TFT -> "TFT"
    GaugeDisplayCategory.ANALOG_HYBRID -> "ANALOG"
    GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD -> "LCD"
    GaugeDisplayCategory.RETRO_CLASSIC -> "RETRO"
    GaugeDisplayCategory.CUSTOM -> "CUSTOM"
}

private fun GaugeDisplayCategory.tone(): Color = when (this) {
    GaugeDisplayCategory.MODERN_TFT -> CcColors.cyan
    GaugeDisplayCategory.ANALOG_HYBRID -> CcColors.orange
    GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD -> CcColors.green
    GaugeDisplayCategory.RETRO_CLASSIC -> CcColors.gold
    GaugeDisplayCategory.CUSTOM -> CcColors.green
}

private fun ShiftLightState.shortLabel(): String = when (this) {
    ShiftLightState.NORMAL -> "NORMAL"
    ShiftLightState.STAGE_1_APPROACHING -> "STAGE 1"
    ShiftLightState.STAGE_2_SHIFT_NOW -> "SHIFT"
    ShiftLightState.OVER_REV_LIMITER -> "LIMITER"
}

private fun shiftTone(state: ShiftLightState): Color = when (state) {
    ShiftLightState.NORMAL -> CcColors.green
    ShiftLightState.STAGE_1_APPROACHING -> CcColors.gold
    ShiftLightState.STAGE_2_SHIFT_NOW -> CcColors.orange
    ShiftLightState.OVER_REV_LIMITER -> CcColors.red
}

private fun formatDuration(seconds: Double): String {
    val s = seconds.toLong().coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, sec)
    else "%d:%02d".format(Locale.US, m, sec)
}

/** Galeri kartları için sabit, canlı görünümlü örnek telemetri. */
fun demoTelemetryFor(spec: DeclarativeGaugeSpec): UnifiedTelemetryState {
    val speed = when (spec.displayCategory) {
        GaugeDisplayCategory.MODERN_TFT -> 128.0
        GaugeDisplayCategory.ANALOG_HYBRID -> 112.0
        GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD -> 96.0
        GaugeDisplayCategory.RETRO_CLASSIC -> 84.0
        GaugeDisplayCategory.CUSTOM -> 118.0
    }
    val rpm = spec.gaugeRedlineRpm * 0.82
    return UnifiedTelemetryState(
        timestampNanos = 10_000_000_000L,
        activeBikeProfileId = spec.skinId,
        activeBikeDisplayName = "${spec.brand} ${spec.modelName}",
        bikeIdleRpm = 1250.0,
        bikeRedlineRpm = spec.gaugeRedlineRpm,
        bikeRevLimiterRpm = spec.gaugeMaxRpm,
        trueSpeedMs = speed / 3.6,
        trueSpeedKmh = speed,
        displayedSpeedKmh = speed,
        actualEngineRpm = rpm,
        normalizedRpmRatio = 0.82,
        peakHoldRpm = rpm * 0.94,
        stage1ShiftRpm = spec.gaugeRedlineRpm * 0.92,
        stage2ShiftRpm = spec.gaugeRedlineRpm * 0.98,
        shiftLightState = ShiftLightState.NORMAL,
        shiftFlashPhaseOn = false,
        fullColorInversionActive = false,
        currentGear = 4,
        isNeutral = false,
        isClutchPulled = false,
        transmissionState = TransmissionEngagementState.ENGAGED_IN_GEAR,
        leanAngleDeg = if (spec.supportsLeanAndWheeliePod) 24.0 else 0.0,
        pitchAngleDeg = 0.0,
        effectiveTireRadiusMm = 306.9,
        estimatedWheelHorsepower = 128.0,
        estimatedWheelTorqueNm = 98.0,
        coolantTempCelsius = 86.0,
        fuelLevelRatio = 0.72f,
        ignitionBootPhase = com.oemcluster.pro.domain.IgnitionBootPhase.RUNNING_LIVE,
        ignitionSweepProgress = 1f,
        nightModeTransitionFactor = 1f,
        isWheelieActive = false,
        isWheelieSummaryVisible = false,
        gearConfidence = 1.0,
        gpsSpeedAgeSec = 0.2,
        gpsSpeedAccuracyMs = 0.35,
        isStationary = false,
        gpsSpeedSourceBlend = 1.0,
        gpsSatelliteCount = 14,
        gpsHorizontalAccuracyM = 2.4
    )
}


private fun matchesQuery(query: String, keywords: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase(Locale.ROOT)
    return keywords.lowercase(Locale.ROOT).contains(q)
}

/**
 * Kurulu APK'nın bildirdiği izinlerin kısa adları (`ACCESS_FINE_LOCATION` gibi).
 *
 * Manifest her izni zaten beyan ediyor; burada amaç kullanıcıya "ekranda yazan liste
 * gerçekten bu kurulumun listesi" demek. Okunamazsa boş liste döner ve satır yalnızca
 * "Manifest izinleri:" başlığını gösterir — sahte bir izin uydurulmaz.
 */
@Suppress("DEPRECATION")
private fun requestedPermissionLabels(context: android.content.Context): List<String> =
    runCatching {
        context.packageManager
            .getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.GET_PERMISSIONS
            )
            .requestedPermissions
            ?.map { it.substringAfterLast('.') }
            .orEmpty()
    }.getOrDefault(emptyList())

private fun settingsSectionVisible(query: String): Boolean =
    listOf(
        "canli durum live hiz hiz kilometre devir rpm vites gear gnss uydu telemetry",
        "dil language idioma langue sprache lingua turkce english espanol italiano francais deutsch portugais russo chinese",
        "birim units mph kmh sicaklik temperature fahrenheit celsius saat clock 12 24 yakit fuel mpg l100 l100km kml",
        "ekran display tema theme gunduz gece day night oled rpm yatis teker wheelie parlaklik status rail serit yon portrait landscape orientation",
        "shift light gear vites stage evre optimal ecu beep bip volume ses",
        "hiz speed kalibrasyon calibration ece r39 oem 299 japan",
        "yakit fuel tank seviye level menzil range gps gnss deadband durma hata accuracy filter filtre",
        "sifirla zero yatis kalibrasyon imu",
        "gnss uydu satellite sensor imu",
        "uygulama app ustlabs ust labs launch acilis animasyon",
        "garaj garage fabrika factory sifirla reset",
        "odometer odo sayac kilometre km sifirla reset kalici total trip drag rekor peak yaz set"
    ).any { matchesQuery(query, it) }

private fun LazyListScope.settingsItem(
    visible: Boolean,
    content: @Composable () -> Unit
) {
    if (visible) item { content() }
}

@Composable
private fun SettingsSearchBar(query: String, onQueryChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        placeholder = {
            Text("Ayarlar içinde ara…", color = CcColors.muted, fontSize = 12.sp)
        },
        leadingIcon = { Text("🔍", fontSize = 14.sp) },
        trailingIcon = {
            if (query.isNotBlank()) {
                Text(
                    "×",
                    modifier = Modifier
                        .clickable { onQueryChange("") }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    color = CcColors.muted,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CcColors.orange,
            unfocusedBorderColor = CcColors.border,
            focusedContainerColor = CcColors.panel2,
            unfocusedContainerColor = CcColors.panel2,
            cursorColor = CcColors.orange,
            focusedTextColor = CcColors.text,
            unfocusedTextColor = CcColors.text,
            focusedPlaceholderColor = CcColors.muted,
            unfocusedPlaceholderColor = CcColors.muted
        )
    )
}
