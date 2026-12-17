package com.oemcluster.pro.cockpit

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.platform.writeTextToUri
import com.oemcluster.pro.renderer.OemModelExactRegistry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class GarageSubTab(val label: String) {
    BIKES("MOTORLAR"),
    MAINTENANCE("BAKIM"),
    FUEL("YAKIT & DTE"),
    TRIPS("YOLCULUKLAR"),
}

private val GarageBrandFilters = listOf(
    "TÜMÜ", "BMW", "DUCATI", "YAMAHA", "HONDA", "KAWASAKI", "SUZUKI", "KTM", "APRILIA", "TRIUMPH", "HUSQVARNA"
)

/**
 * MOD 3 (`GARAJ`): Tam tema uyumlu Çoklu Motor, Bakım, Yakıt/DTE ve Yolculuk Arşivi.
 */
@Composable
fun GarageScreen(
    garageStore: GaragePreferencesStore,
    haptics: TftHaptics?,
    onStartReplay: (TripArchiveEntry) -> Unit,
    onOpenInRide: () -> Unit,
) {
    val scheme = CockpitTokens.scheme()
    val context = LocalContext.current
    val prefs by AppPreferencesRepository.state.collectAsState()
    val activeBike by BikeDatabaseRepository.activeBikeProfile.collectAsState()
    val allBikes by BikeDatabaseRepository.userGarageProfiles.collectAsState()
    val garageState by garageStore.snapshot.collectAsState()
    val catalog = remember(prefs.customGauges) { OemGaugeCatalog.fullCatalog(prefs.customGauges) }

    var activeTab by remember { mutableStateOf(GarageSubTab.BIKES) }
    var pendingExportText by remember { mutableStateOf<String?>(null) }
    var exportMessage by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val text = pendingExportText
        pendingExportText = null
        if (uri != null && text != null) {
            val res = writeTextToUri(context, uri, text)
            exportMessage = if (res.isSuccess) "DIŞA AKTARIM TAMAMLANDI" else "HATA: ${res.exceptionOrNull()?.message}"
        }
    }

    BackHandler(enabled = activeTab != GarageSubTab.BIKES) {
        activeTab = GarageSubTab.BIKES
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg),
    ) {
        TftSubTabBar(
            items = GarageSubTab.entries,
            selectedItem = activeTab,
            labelOf = { it.label },
            scheme = scheme,
            onSelect = { tab ->
                haptics?.play(HapticEvent.KEY_CLICK)
                activeTab = tab
            },
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when (activeTab) {
                GarageSubTab.BIKES -> BikesTabContent(
                    activeBike = activeBike,
                    allBikes = allBikes,
                    odometerKm = prefs.odometerKm,
                    scheme = scheme,
                    haptics = haptics,
                    onActivateBike = { bike ->
                        BikeDatabaseRepository.selectActiveBikeProfile(bike.profileId)
                        matchBestGaugeSkinForBike(bike, catalog)?.let { idx ->
                            val spec = catalog[idx]
                            AppPreferencesRepository.update {
                                it.copy(selectedGaugeIndex = idx, selectedGaugeSkinId = spec.skinId, selectedSubModeIndex = 0)
                            }
                        }
                        onOpenInRide()
                    },
                )
                GarageSubTab.MAINTENANCE -> GarageMaintenanceTab(
                    tasks = garageState.tasks,
                    odometerKm = prefs.odometerKm,
                    scheme = scheme,
                    haptics = haptics,
                    onMarkDone = { taskId -> garageStore.markTaskDone(taskId, prefs.odometerKm) },
                )
                GarageSubTab.FUEL -> GarageFuelDteTab(
                    activeBike = activeBike,
                    fuelRatio = prefs.fuelLevelRatio,
                    fuelLogs = garageState.fuelLogs,
                    odometerKm = prefs.odometerKm,
                    scheme = scheme,
                    haptics = haptics,
                    onAddFill = { liters ->
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        garageStore.addFuelFill(liters, prefs.odometerKm, date, activeBike.avgFuelConsumptionLPer100Km)
                        AppPreferencesRepository.update { it.copy(fuelLevelRatio = 1f) }
                    },
                )
                GarageSubTab.TRIPS -> TripsArchiveTab(
                    trips = garageState.trips,
                    statusMessage = exportMessage,
                    scheme = scheme,
                    haptics = haptics,
                    onReplay = onStartReplay,
                    onExport = { fileName, payload ->
                        pendingExportText = payload
                        exportLauncher.launch(fileName)
                    },
                )
            }
        }
    }
}

@Composable
private fun BikesTabContent(
    activeBike: BikeMechanicalProfile,
    allBikes: List<BikeMechanicalProfile>,
    odometerKm: Double,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onActivateBike: (BikeMechanicalProfile) -> Unit,
) {
    var brandFilter by remember { mutableStateOf("TÜMÜ") }
    val filtered = remember(allBikes, brandFilter) {
        if (brandFilter == "TÜMÜ") allBikes
        else allBikes.filter { it.brand.contains(brandFilter, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            TftSurfaceCard(scheme = scheme, accentBar = scheme.accent) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AKTİF MOTOSİKLET PROFİLİ", style = CockpitTokens.monoMicro, color = scheme.accent, maxLines = 1)
                        Text("${activeBike.brand.uppercase()} ${activeBike.modelName.uppercase()} (${activeBike.modelYear})", style = CockpitTokens.stripLabel, color = scheme.ink, maxLines = 1)
                        Text(
                            "${activeBike.engineConfig.displayName}  ·  ${activeBike.displacementCc} cc  ·  ${activeBike.maxPowerHp.roundToInt()} HP  ·  REDLINE ${activeBike.redlineRpm.roundToInt()} RPM",
                            style = CockpitTokens.monoMicro,
                            color = scheme.dimInk,
                            maxLines = 1,
                        )
                    }
                    TftMetricTile("KİLOMETRE (ODO)", "${odometerKm.roundToInt()} km", scheme, valueColor = scheme.cyan, accentColor = scheme.cyan)
                }
                val previewCurve = remember(activeBike.profileId) { buildPreviewDynoCurve(activeBike) }
                val matchedExact = remember(activeBike.profileId) {
                    val cat = OemGaugeCatalog.allModels
                    matchBestGaugeSkinForBike(activeBike, cat)?.let { idx ->
                        OemModelExactRegistry.exactSpecFor(cat[idx].skinId)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(scheme.bg, CutCornerShape(4.dp))
                            .border(1.dp, scheme.line, CutCornerShape(4.dp))
                            .padding(4.dp),
                    ) {
                        val pts = previewCurve.points
                        if (pts.size >= 2) {
                            val maxV = kotlin.math.max(previewCurve.peakHp, previewCurve.peakTorqueNm).coerceAtLeast(10f)
                            val hpP = Path()
                            val tqP = Path()
                            pts.forEachIndexed { idx, p ->
                                val x = (idx / (pts.size - 1f)) * size.width
                                val yHp = size.height * (1f - (p.horsePower / maxV).coerceIn(0f, 1f))
                                val yTq = size.height * (1f - (p.torqueNm / maxV).coerceIn(0f, 1f))
                                if (idx == 0) {
                                    hpP.moveTo(x, yHp); tqP.moveTo(x, yTq)
                                } else {
                                    hpP.lineTo(x, yHp); tqP.lineTo(x, yTq)
                                }
                            }
                            drawPath(tqP, scheme.amber, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(hpP, scheme.cyan, style = Stroke(2.0.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "${activeBike.frontSprocketTeeth}/${activeBike.rearSprocketTeeth}T · ${activeBike.gearRatios.size} VİTES · ${"%.0f".format(previewCurve.peakTorqueNm)} Nm",
                            style = CockpitTokens.monoMicro,
                            color = scheme.amber,
                            maxLines = 1,
                        )
                        Text(
                            "OEM: ${matchedExact?.archetype?.name ?: "GENEL"}",
                            style = CockpitTokens.monoMicro,
                            color = scheme.dimInk,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(GarageBrandFilters) { brand ->
                    val sel = brand == brandFilter
                    Box(
                        modifier = Modifier
                            .height(56.dp)
                            .background(if (sel) scheme.accent else scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, if (sel) scheme.accent else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Tab) {
                                haptics?.play(HapticEvent.DETENT_STEP)
                                brandFilter = brand
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(brand, style = CockpitTokens.railLabel, color = if (sel) scheme.bg else scheme.ink, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        items(filtered, key = { it.profileId }) { bike ->
            val isActive = bike.profileId == activeBike.profileId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, if (isActive) scheme.green else scheme.line, CutCornerShape(6.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("${bike.brand} ${bike.modelName} (${bike.modelYear})", style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1)
                    Text(
                        "${bike.displacementCc} cc · ${bike.maxPowerHp.roundToInt()} HP · ${bike.frontSprocketTeeth}/${bike.rearSprocketTeeth}T · ${bike.gearRatios.size} VİTES",
                        style = CockpitTokens.monoMicro,
                        color = scheme.dimInk,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(if (isActive) scheme.green.copy(alpha = 0.16f) else scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, if (isActive) scheme.green else scheme.accent, CutCornerShape(4.dp))
                        .clickable(role = Role.Button) {
                            haptics?.play(HapticEvent.GEAR_SHIFT)
                            onActivateBike(bike)
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (isActive) "AKTİF" else "AKTİF ET", style = CockpitTokens.railLabel, color = if (isActive) scheme.green else scheme.ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun TripsArchiveTab(
    trips: List<TripArchiveEntry>,
    statusMessage: String,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onReplay: (TripArchiveEntry) -> Unit,
    onExport: (fileName: String, payload: String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (statusMessage.isNotBlank()) {
            item {
                Text(statusMessage, style = CockpitTokens.monoMicro, color = scheme.green, maxLines = 1)
            }
        }
        items(trips, key = { it.id }) { trip ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, scheme.line, CutCornerShape(6.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${trip.title.uppercase()}  ·  ${trip.dateLabel}", style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1)
                    Text(
                        String.format(
                            Locale.US,
                            "%.1f km · %d dk · ORT %d km/h · PİK %d km/h · YATIŞ %d°",
                            trip.distanceKm,
                            trip.durationSec / 60,
                            trip.avgSpeedKmh,
                            trip.peakSpeedKmh,
                            trip.peakLeanDeg,
                        ),
                        style = CockpitTokens.monoMicro,
                        color = scheme.cyan,
                        maxLines = 1,
                    )
                }
                TripActionBtn("REPLAY", scheme.accent, scheme) {
                    haptics?.play(HapticEvent.GEAR_SHIFT)
                    onReplay(trip)
                }
                TripActionBtn("GPX", scheme.line, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    onExport("${trip.id}.gpx", exportTripAsGpx(trip))
                }
                TripActionBtn("CSV", scheme.line, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    onExport("${trip.id}.csv", exportTripAsCsv(trip))
                }
                TripActionBtn("JSON", scheme.line, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    onExport("${trip.id}.json", exportTripAsJson(trip))
                }
            }
        }
    }
}

@Composable
private fun TripActionBtn(label: String, borderCol: androidx.compose.ui.graphics.Color, scheme: TftColorScheme, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(56.dp)
            .background(scheme.panelRaised, CutCornerShape(4.dp))
            .border(1.dp, borderCol, CutCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1, softWrap = false)
    }
}
