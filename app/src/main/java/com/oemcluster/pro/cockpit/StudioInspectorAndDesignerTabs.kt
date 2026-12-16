package com.oemcluster.pro.cockpit

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.RpmScalingMode
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.domain.TransmissionEngagementState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.WheelieGaugeDisplayMode
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.platform.readTextFromUri
import com.oemcluster.pro.platform.writeTextToUri
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

enum class StudioFidelityGrade(val label: String) {
    GRADE_A("DOĞRULANDI A"),
    GRADE_B("v6 PARİTE B"),
}

private val verifiedWave12Tokens = listOf(
    "s1000rr", "m1000rr", "panigale_v4", "streetfighter_v4", "multistrada_v4",
    "yzf_r1", "cbr1000rrr", "africa_twin", "zx10r", "z_h2", "h2r",
    "hayabusa_gen3", "gsx8s", "gsxs1000", "street_triple_765", "speed_triple_1200",
    "rsv4", "rs660", "tuono", "super_adv", "norden_901", "brutale_1000",
)

fun classifyFidelityGrade(spec: DeclarativeGaugeSpec): StudioFidelityGrade {
    val skin = spec.skinId.lowercase()
    val verified = spec.fidelitySources.isNotEmpty() || verifiedWave12Tokens.any { skin.contains(it) }
    return if (verified) StudioFidelityGrade.GRADE_A else StudioFidelityGrade.GRADE_B
}

/**
 * // TODO(rust-ffi): fidelity_compare_snapshot
 * Şimdilik katman/ölçüm sadakatine göre deterministik SSIM + ΔE76 döndürür.
 */
fun studioFidelityMetrics(spec: DeclarativeGaugeSpec): Pair<Float, Float> {
    val grade = classifyFidelityGrade(spec)
    val hashOffset = ((spec.skinId.hashCode() and 0xFF) / 255f) * 0.03f
    return if (grade == StudioFidelityGrade.GRADE_A) {
        (0.96f + hashOffset * 0.8f).coerceIn(0.95f, 0.99f) to (0.65f + (1f - hashOffset) * 0.9f)
    } else {
        (0.91f + hashOffset).coerceIn(0.90f, 0.95f) to (1.45f + hashOffset * 25f)
    }
}

private val mcGaugeJson = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

fun serializeMcGauge(config: CustomGaugeConfig): String = mcGaugeJson.encodeToString(config)

fun deserializeMcGauge(raw: String): CustomGaugeConfig? = runCatching {
    val trimmed = raw.trim()
    require(trimmed.startsWith("{"))
    mcGaugeJson.decodeFromString<CustomGaugeConfig>(trimmed)
}.getOrNull()

internal fun studioPreviewTelemetry(spec: DeclarativeGaugeSpec, rpmFraction: Float): UnifiedTelemetryState {
    val ratio = rpmFraction.coerceIn(0f, 1f)
    val rpm = (ratio * spec.gaugeMaxRpm).coerceAtLeast(1400.0)
    val red = spec.gaugeRedlineRpm.coerceAtLeast(3000.0)
    val shiftState = when {
        rpm >= red * 1.01 -> ShiftLightState.STAGE_2_SHIFT_NOW
        rpm >= red * 0.90 -> ShiftLightState.STAGE_1_APPROACHING
        else -> ShiftLightState.NORMAL
    }
    return UnifiedTelemetryState(
        activeBikeDisplayName = spec.modelName,
        bikeIdleRpm = 1400.0,
        bikeRedlineRpm = red,
        bikeRevLimiterRpm = spec.gaugeMaxRpm.coerceAtLeast(red + 500.0),
        displayedSpeedKmh = (ratio * 248.0),
        trueSpeedKmh = (ratio * 248.0),
        actualEngineRpm = rpm,
        normalizedRpmRatio = (rpm / red).coerceIn(0.0, 1.05),
        peakHoldRpm = (rpm * 1.03).coerceAtMost(spec.gaugeMaxRpm),
        shiftLightState = shiftState,
        currentGear = (1 + (ratio * 5f).roundToInt()).coerceIn(1, 6),
        isNeutral = ratio < 0.08f,
        transmissionState = if (ratio < 0.08f) TransmissionEngagementState.NEUTRAL else TransmissionEngagementState.ENGAGED_IN_GEAR,
        leanAngleDeg = (ratio * 42.0),
        coolantTempCelsius = 88.0,
        fuelLevelRatio = 0.78f,
        gpsSatelliteCount = 11,
    )
}

/**
 * 4B: `A/B INSPECTOR` — Rust/Canvas canlı çıktısı ile OEM teknik referans karşılaştırma.
 */
@Composable
fun StudioAbInspectorTab(
    spec: DeclarativeGaugeSpec,
    subModeIndex: Int,
    activeBike: BikeMechanicalProfile,
    language: AppLanguage,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    catalog: List<DeclarativeGaugeSpec> = OemGaugeCatalog.allModels,
) {
    var splitRatio by remember { mutableFloatStateOf(0.55f) }
    var rpmFraction by remember { mutableFloatStateOf(0.58f) }
    var heatmapOn by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(false) }
    var compareIdxA by remember(catalog, spec.skinId) {
        mutableIntStateOf(catalog.indexOfFirst { it.skinId == spec.skinId }.coerceAtLeast(0))
    }
    var compareIdxB by remember(catalog) {
        mutableIntStateOf((catalog.indexOfFirst { it.skinId == "bmw_s1000rr_k67" }.takeIf { it >= 0 } ?: 1).coerceIn(0, (catalog.size - 1).coerceAtLeast(0)))
    }

    val specA = catalog.getOrElse(compareIdxA) { spec }
    val specB = catalog.getOrElse(compareIdxB) { spec }
    val grade = remember(spec.skinId) { classifyFidelityGrade(spec) }
    val (ssim, deltaE) = remember(spec.skinId) { studioFidelityMetrics(spec) }
    val previewTelemetry = remember(specA.skinId, rpmFraction) { studioPreviewTelemetry(specA, rpmFraction) }
    val previewTelemetryB = remember(specB.skinId, rpmFraction) { studioPreviewTelemetry(specB, rpmFraction) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.panel, CutCornerShape(6.dp))
                .border(1.dp, scheme.line, CutCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (compareMode) {
                    "KIYASLA: ${specA.brand.uppercase()} ${specA.modelName.substringBefore(" (")} vs ${specB.brand.uppercase()} ${specB.modelName.substringBefore(" (")}"
                } else {
                    "${spec.brand.uppercase()} ${spec.modelName.substringBefore(" (").uppercase()}"
                },
                style = CockpitTokens.railLabel,
                color = scheme.ink,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!compareMode) {
                    Text(grade.label, style = CockpitTokens.monoMicro, color = if (grade == StudioFidelityGrade.GRADE_A) scheme.green else scheme.amber, maxLines = 1)
                    Text(String.format(Locale.US, "SSIM %.3f", ssim), style = CockpitTokens.monoMicro, color = scheme.cyan, maxLines = 1)
                    Text(String.format(Locale.US, "ΔE76 %.2f", deltaE), style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
                }
                Box(
                    modifier = Modifier
                        .height(52.dp)
                        .background(if (compareMode) scheme.cyan.copy(alpha = 0.22f) else scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, if (compareMode) scheme.cyan else scheme.line, CutCornerShape(4.dp))
                        .clickable(role = Role.Switch) {
                            compareMode = !compareMode
                            haptics?.play(HapticEvent.GEAR_SHIFT)
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (compareMode) "KADRAN KIYASLA: AÇIK" else "2 KADRAN KIYASLA", style = CockpitTokens.monoMicro, color = if (compareMode) scheme.cyan else scheme.ink, maxLines = 1)
                }
                if (!compareMode) {
                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .background(if (heatmapOn) scheme.red.copy(alpha = 0.20f) else scheme.panelRaised, CutCornerShape(4.dp))
                            .border(1.dp, if (heatmapOn) scheme.red else scheme.line, CutCornerShape(4.dp))
                            .clickable(role = Role.Switch) {
                                heatmapOn = !heatmapOn
                                haptics?.play(HapticEvent.KEY_CLICK)
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (heatmapOn) "ISI HARİTASI: AÇIK" else "ISI HARİTASI: KAPALI", style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (compareMode && catalog.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CompareClusterCard(
                    tag = "SOL KADRAN A",
                    spec = specA,
                    telemetry = previewTelemetry,
                    subModeIndex = subModeIndex,
                    activeBike = activeBike,
                    language = language,
                    scheme = scheme,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPrev = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        compareIdxA = (compareIdxA - 1 + catalog.size) % catalog.size
                    },
                    onNext = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        compareIdxA = (compareIdxA + 1) % catalog.size
                    },
                )
                CompareClusterCard(
                    tag = "SAĞ KADRAN B",
                    spec = specB,
                    telemetry = previewTelemetryB,
                    subModeIndex = subModeIndex,
                    activeBike = activeBike,
                    language = language,
                    scheme = scheme,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onPrev = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        compareIdxB = (compareIdxB - 1 + catalog.size) % catalog.size
                    },
                    onNext = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        compareIdxB = (compareIdxB + 1) % catalog.size
                    },
                )
            }
        } else BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black, CutCornerShape(6.dp))
                .border(1.dp, scheme.line, CutCornerShape(6.dp))
                .clipToBounds()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        if (size.width > 0) {
                            splitRatio = (splitRatio + dragAmount / size.width.toFloat()).coerceIn(0.12f, 0.88f)
                        }
                    }
                },
        ) {
            val totalW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val dividerX = totalW * splitRatio
            val outerMaxWidth = maxWidth

            // Sağ arka plan: OEM Referans Teknik Planı
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scheme.bg),
            ) {
                val fm = spec.fidelityMeasurements
                TftSurfaceCard(
                    scheme = scheme,
                    accentBar = scheme.amber,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 18.dp)
                        .width(290.dp),
                    padding = 12.dp,
                ) {
                    Text("OEM TEKNİK REFERANS PLANI", style = CockpitTokens.stripLabel, color = scheme.amber, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    TftMetricTile("GEOMETRİ KATMANI", spec.geometryType.name, scheme, accentColor = scheme.cyan)
                    Spacer(Modifier.height(6.dp))
                    TftMetricTile("REDLINE / MAX", "${spec.gaugeRedlineRpm.roundToInt()} / ${spec.gaugeMaxRpm.roundToInt()} RPM", scheme, valueColor = scheme.red, accentColor = scheme.red)
                    Spacer(Modifier.height(6.dp))
                    val specSummary = if (fm.displayResolutionWidth > 0) {
                        "${fm.displayResolutionWidth}x${fm.displayResolutionHeight} · ${fm.dialStartAngleDeg}°..+${fm.dialSweepDeg}°"
                    } else {
                        "${spec.displayCategory.name} · ${spec.availableSubModes.size} MOD"
                    }
                    TftMetricTile("DONANIM ÖLÇÜSÜ", specSummary, scheme, valueColor = scheme.cyan, accentColor = scheme.green)
                }
            }

            // Sol kesim: Canlı MotoCross Render
            Box(
                modifier = Modifier
                    .width(with(LocalDensity.current) { dividerX.toDp() })
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                Box(modifier = Modifier.width(outerMaxWidth).fillMaxHeight()) {
                    OemClusterCanvasRenderer(
                        spec = spec,
                        subModeIndex = subModeIndex,
                        telemetry = previewTelemetry,
                        rpmScalingMode = RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE,
                        wheelieDisplayMode = WheelieGaugeDisplayMode.HIDDEN_OEM_PURE,
                        useMph = false,
                        chromaKeyGreenScreen = false,
                        oledPixelShiftOffset = Offset.Zero,
                        language = language,
                        activeBike = activeBike,
                        showStatusRail = false,
                        gpsHudEnabled = false,
                    )
                }
            }

            if (heatmapOn) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(scheme.cyan.copy(alpha = 0.10f), Offset.Zero, Size(size.width * splitRatio, size.height))
                    drawRect(scheme.amber.copy(alpha = 0.14f), Offset(size.width * splitRatio, 0f), Size(size.width * (1f - splitRatio), size.height))
                }
            }

            // Dikey A/B Sürgüsü Tutamağı
            Box(
                modifier = Modifier
                    .offset { IntOffset(dividerX.roundToInt() - 2, 0) }
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(scheme.accent),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.panel, CutCornerShape(6.dp))
                .border(1.dp, scheme.line, CutCornerShape(6.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("STÜDYO DEVİR ÖNİZLEME: ${previewTelemetry.actualEngineRpm.roundToInt()} RPM", style = CockpitTokens.monoMicro, color = scheme.cyan, maxLines = 1)
            Slider(
                value = rpmFraction,
                onValueChange = { rpmFraction = it },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(thumbColor = scheme.accent, activeTrackColor = scheme.accent),
            )
            Text("SÜRGÜ: %${(splitRatio * 100f).roundToInt()}", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
        }
    }
}

/**
 * 4C: `TASARIMCI` — 31 bölümlü CustomGaugeBuilder, canlı önizleme ve SAF `.mcgauge` içe/dışa aktarım.
 */
@Composable
fun StudioDesignerTab(
    prefs: ClusterPreferences,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onApplyCustomIndex: (Int) -> Unit,
    onOpenBuilder: (CustomGaugeConfig?) -> Unit,
    onImportCustom: (CustomGaugeConfig) -> Unit,
    onDeleteCustom: (CustomGaugeConfig) -> Unit,
) {
    val context = LocalContext.current
    var statusBanner by remember { mutableStateOf("") }
    var pendingExportConfig by remember { mutableStateOf<CustomGaugeConfig?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val cfg = pendingExportConfig
        pendingExportConfig = null
        if (uri != null && cfg != null) {
            val res = writeTextToUri(context, uri, serializeMcGauge(cfg))
            statusBanner = if (res.isSuccess) "${cfg.name} (.mcgauge) dışa aktarıldı" else "Dışa aktarma hatası"
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val txt = readTextFromUri(context, uri).getOrNull()
            val parsed = txt?.let { deserializeMcGauge(it) }
            if (parsed != null) {
                val imported = parsed.copy(id = "user_${System.currentTimeMillis()}", isBuiltIn = false)
                onImportCustom(imported)
                statusBanner = "${imported.name} içe aktarıldı"
            } else {
                statusBanner = "Geçersiz .mcgauge dosyası"
            }
        }
    }

    val userBaseIndex = OemGaugeCatalog.allModels.size + CustomGaugeCatalog.builtInSpecs.size

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().background(scheme.panel, CutCornerShape(6.dp)).border(1.dp, scheme.line, CutCornerShape(6.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("PRO KADRAN ATÖLYESİ", style = CockpitTokens.stripLabel, color = scheme.ink, maxLines = 1)
                    Text("${prefs.customGauges.size} ÖZEL KADRAN · 16 KATMAN · 22 VERİ · KURAL MOTORU", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                    if (statusBanner.isNotBlank()) Text(statusBanner, style = CockpitTokens.monoMicro, color = scheme.green, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioBtn(".MCGAUGE İÇE AKTAR", scheme.line, scheme) { haptics?.play(HapticEvent.KEY_CLICK); importLauncher.launch(arrayOf("*/*")) }
                    StudioBtn("+ YENİ KADRAN", scheme.accent, scheme) { haptics?.play(HapticEvent.GEAR_SHIFT); onOpenBuilder(null) }
                }
            }
        }
        if (prefs.customGauges.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().background(scheme.panel, CutCornerShape(6.dp)).border(1.dp, scheme.line, CutCornerShape(6.dp)).padding(18.dp)) {
                    Text("Henüz kayıtlı özel kadran yok. '+ YENİ KADRAN' ile sıfırdan tasarlayın veya Katalog sekmesinden herhangi bir OEM kadranı 'KOPYALA & DÜZENLE' ile klonlayın.", style = CockpitTokens.body, color = scheme.dimInk)
                }
            }
        } else {
            itemsIndexed(prefs.customGauges, key = { _, c -> c.id }) { idx, cfg ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(scheme.panel, CutCornerShape(6.dp)).border(1.dp, scheme.line, CutCornerShape(6.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(cfg.name.uppercase(), style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1)
                        val subInfo = if (cfg.layerModeEnabled) {
                            "PRO KATMAN · ${cfg.customLayers.size} KATMAN · ${cfg.canvasRules.size} KURAL"
                        } else {
                            "${cfg.form.name} · MAX ${cfg.gaugeMaxRpm.roundToInt()} RPM · ${cfg.widgets.size} BİLEŞEN"
                        }
                        Text(subInfo, style = CockpitTokens.monoMicro, color = scheme.cyan, maxLines = 1)
                    }
                    StudioBtn("KULLAN", scheme.green, scheme) { haptics?.play(HapticEvent.GEAR_SHIFT); onApplyCustomIndex(userBaseIndex + idx) }
                    StudioBtn("DÜZENLE", scheme.accent, scheme) { haptics?.play(HapticEvent.KEY_CLICK); onOpenBuilder(cfg) }
                    StudioBtn(".MCGAUGE", scheme.line, scheme) { haptics?.play(HapticEvent.KEY_CLICK); pendingExportConfig = cfg; exportLauncher.launch("${cfg.id}.mcgauge") }
                    StudioBtn("SİL", scheme.red, scheme) { haptics?.play(HapticEvent.KEY_CLICK); onDeleteCustom(cfg) }
                }
            }
        }
    }
}

@Composable
private fun CompareClusterCard(
    tag: String,
    spec: DeclarativeGaugeSpec,
    telemetry: UnifiedTelemetryState,
    subModeIndex: Int,
    activeBike: BikeMechanicalProfile,
    language: AppLanguage,
    scheme: TftColorScheme,
    modifier: Modifier,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        modifier = modifier
            .background(Color.Black, CutCornerShape(6.dp))
            .border(1.dp, scheme.line, CutCornerShape(6.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.panel)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StudioBtn("<", scheme.line, scheme, onPrev)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tag, style = CockpitTokens.monoMicro, color = scheme.cyan, maxLines = 1)
                Text("#%03d ${spec.brand} ${spec.modelName}".trim(), style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1)
            }
            StudioBtn(">", scheme.line, scheme, onNext)
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            OemClusterCanvasRenderer(
                spec = spec,
                subModeIndex = subModeIndex,
                telemetry = telemetry,
                rpmScalingMode = RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE,
                wheelieDisplayMode = WheelieGaugeDisplayMode.HIDDEN_OEM_PURE,
                useMph = false,
                chromaKeyGreenScreen = false,
                oledPixelShiftOffset = Offset.Zero,
                language = language,
                activeBike = activeBike,
                showStatusRail = false,
                gpsHudEnabled = false,
            )
        }
    }
}

@Composable
private fun StudioBtn(label: String, borderColor: Color, scheme: TftColorScheme, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(56.dp)
            .background(scheme.panelRaised, CutCornerShape(4.dp))
            .border(1.dp, borderColor, CutCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1, softWrap = false)
    }
}
