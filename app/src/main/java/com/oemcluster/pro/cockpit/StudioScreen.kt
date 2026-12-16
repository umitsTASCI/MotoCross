package com.oemcluster.pro.cockpit

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.GaugeGeometryType
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.ui.CustomGaugeBuilderDialog
import kotlin.math.roundToInt

enum class StudioSubTab(val label: String) {
    CATALOG("KATALOG"),
    INSPECTOR("A/B INSPECTOR"),
    DESIGNER("TASARIMCI"),
}

private val StudioBrandChips = listOf(
    "TÜMÜ", "BMW", "DUCATI", "YAMAHA", "HONDA", "KAWASAKI", "SUZUKI",
    "KTM", "APRILIA", "TRIUMPH", "HUSQVARNA", "MV AGUSTA", "CFMOTO", "ROYAL ENFIELD",
)

private fun cloneSpecAsCustomConfig(spec: DeclarativeGaugeSpec): CustomGaugeConfig {
    val mappedForm = when (spec.geometryType) {
        GaugeGeometryType.CIRCULAR_RING_TFT, GaugeGeometryType.SINGLE_PUCK_ROUND_TFT_LCD -> CustomGaugeForm.RING_LEFT
        GaugeGeometryType.SHARP_HORIZONTAL_EVO_TFT -> CustomGaugeForm.STAIRCASE
        GaugeGeometryType.CURVED_SWEEP_BAR_TFT -> CustomGaugeForm.BAR_TOP
        else -> CustomGaugeForm.ARC_RIGHT
    }
    return CustomGaugeConfig(
        id = "user_${System.currentTimeMillis()}",
        name = "${spec.brand} ${spec.modelName.substringBefore(" (")} ÖZEL",
        form = mappedForm,
        dayBgColorHex = spec.dayBgColorHex,
        dayPrimaryColorHex = spec.dayPrimaryColorHex,
        nightBgColorHex = spec.nightBgColorHex,
        nightPrimaryColorHex = spec.nightPrimaryColorHex,
        accentColorHex = spec.accentBrandColorHex,
        gaugeMaxRpm = spec.gaugeMaxRpm,
        gaugeRedlineRpm = spec.gaugeRedlineRpm,
    )
}

/**
 * MOD 4 (`STÜDYO`): 315+ Katalog + A/B Sadakat Denetçisi + 31 Bölümlü Per-Pixel Tasarımcı.
 */
@Composable
fun StudioScreen(
    haptics: TftHaptics?,
    onOpenInRide: () -> Unit,
) {
    val scheme = CockpitTokens.scheme()
    val prefs by AppPreferencesRepository.state.collectAsState()
    val activeBike by BikeDatabaseRepository.activeBikeProfile.collectAsState()
    val language by LocalizationManager.currentLanguage.collectAsState()

    val catalog = remember(prefs.customGauges) { OemGaugeCatalog.fullCatalog(prefs.customGauges) }
    val selectedIndex = remember(catalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex) {
        OemGaugeCatalog.resolveSelectedIndex(catalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex)
    }
    val activeSpec = catalog[selectedIndex]

    var activeTab by remember { mutableStateOf(StudioSubTab.CATALOG) }
    var builderOpen by remember { mutableStateOf(false) }
    var useClassicBuilder by remember { mutableStateOf(false) }
    var builderInitial by remember { mutableStateOf<CustomGaugeConfig?>(null) }

    BackHandler(enabled = activeTab != StudioSubTab.CATALOG) {
        activeTab = StudioSubTab.CATALOG
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .background(scheme.panel)
                .border(1.dp, scheme.line)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StudioSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 6.dp)
                        .background(
                            if (selected) scheme.accent.copy(alpha = 0.16f) else scheme.bg,
                            RoundedCornerShape(CockpitTokens.sharpCorner),
                        )
                        .border(
                            1.dp,
                            if (selected) scheme.accent else scheme.line,
                            RoundedCornerShape(CockpitTokens.sharpCorner),
                        )
                        .clickable(role = Role.Tab) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            activeTab = tab
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tab.label, style = CockpitTokens.railLabel, color = if (selected) scheme.accent else scheme.dimInk, maxLines = 1, softWrap = false)
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when (activeTab) {
                StudioSubTab.CATALOG -> StudioCatalogTab(
                    catalog = catalog,
                    selectedIndex = selectedIndex,
                    scheme = scheme,
                    haptics = haptics,
                    onUseGauge = { idx ->
                        val spec = catalog[idx]
                        AppPreferencesRepository.update {
                            it.copy(selectedGaugeIndex = idx, selectedGaugeSkinId = spec.skinId, selectedSubModeIndex = 0)
                        }
                        onOpenInRide()
                    },
                    onCloneAndEdit = { spec ->
                        val (seedLayers, seedRules) = oemSpecToStarterLayers(spec)
                        builderInitial = cloneSpecAsCustomConfig(spec).copy(
                            layerModeEnabled = true,
                            customLayers = seedLayers,
                            canvasRules = seedRules,
                        )
                        useClassicBuilder = false
                        builderOpen = true
                    },
                )
                StudioSubTab.INSPECTOR -> StudioAbInspectorTab(
                    spec = activeSpec,
                    subModeIndex = prefs.selectedSubModeIndex,
                    activeBike = activeBike,
                    language = language,
                    scheme = scheme,
                    haptics = haptics,
                )
                StudioSubTab.DESIGNER -> StudioDesignerTab(
                    prefs = prefs,
                    scheme = scheme,
                    haptics = haptics,
                    onApplyCustomIndex = { idx ->
                        val spec = catalog.getOrNull(idx) ?: return@StudioDesignerTab
                        AppPreferencesRepository.update {
                            it.copy(selectedGaugeIndex = idx, selectedGaugeSkinId = spec.skinId, selectedSubModeIndex = 0)
                        }
                        onOpenInRide()
                    },
                    onOpenBuilder = { initial ->
                        builderInitial = initial
                        useClassicBuilder = initial != null && !initial.layerModeEnabled
                        builderOpen = true
                    },
                    onImportCustom = { imported ->
                        AppPreferencesRepository.update { cur ->
                            cur.copy(customGauges = cur.customGauges + imported)
                        }
                    },
                    onDeleteCustom = { target ->
                        AppPreferencesRepository.update { cur ->
                            val remaining = cur.customGauges.filterNot { it.id == target.id }
                            cur.copy(customGauges = remaining)
                        }
                    },
                )
            }
        }
    }

    if (builderOpen) {
        val userBaseIndex = OemGaugeCatalog.allModels.size + CustomGaugeCatalog.builtInSpecs.size
        fun persistAndOpen(saved: CustomGaugeConfig) {
            val curCustoms = prefs.customGauges
            val existing = curCustoms.indexOfFirst { it.id == saved.id }
            val next = curCustoms.toMutableList()
            if (existing >= 0) next[existing] = saved else next.add(saved)
            val targetIndex = userBaseIndex + (if (existing >= 0) existing else next.lastIndex)
            AppPreferencesRepository.update {
                it.copy(customGauges = next, selectedGaugeIndex = targetIndex, selectedGaugeSkinId = saved.id, selectedSubModeIndex = 0)
            }
            builderOpen = false
            onOpenInRide()
        }
        if (useClassicBuilder) {
            CustomGaugeBuilderDialog(
                initial = builderInitial,
                onDismiss = { builderOpen = false },
                language = language,
                onSave = { saved -> persistAndOpen(saved) },
            )
        } else {
            CustomGaugeStudioWorkspace(
                initial = builderInitial,
                activeSpec = activeSpec,
                activeBike = activeBike,
                language = language,
                haptics = haptics,
                onDismiss = { builderOpen = false },
                onSave = { saved -> persistAndOpen(saved) },
                onSwitchClassicBuilder = { cur ->
                    builderInitial = cur.copy(layerModeEnabled = false)
                    useClassicBuilder = true
                },
            )
        }
    }
}

@Composable
private fun StudioCatalogTab(
    catalog: List<DeclarativeGaugeSpec>,
    selectedIndex: Int,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onUseGauge: (Int) -> Unit,
    onCloneAndEdit: (DeclarativeGaugeSpec) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var brandFilter by remember { mutableStateOf("TÜMÜ") }
    var gradeFilter by remember { mutableStateOf<StudioFidelityGrade?>(null) }

    val filtered = remember(catalog, query, brandFilter, gradeFilter) {
        val q = query.trim().lowercase()
        catalog.mapIndexed { idx, spec -> idx to spec }.filter { (_, spec) ->
            val brandOk = brandFilter == "TÜMÜ" || spec.brand.contains(brandFilter, ignoreCase = true)
            val gradeOk = gradeFilter == null || classifyFidelityGrade(spec) == gradeFilter
            val queryOk = q.isEmpty() ||
                spec.brand.lowercase().contains(q) ||
                spec.modelName.lowercase().contains(q) ||
                spec.skinId.lowercase().contains(q)
            brandOk && gradeOk && queryOk
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, scheme.line, CutCornerShape(6.dp))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .background(scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, scheme.line, CutCornerShape(4.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text("Marka veya model ara (${filtered.size} / ${catalog.size})", style = CockpitTokens.body, color = scheme.dimInk, maxLines = 1)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = CockpitTokens.body.copy(color = scheme.ink),
                        cursorBrush = SolidColor(scheme.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val gAll = gradeFilter == null
                FilterChip("TÜMÜ", gAll, scheme) { gradeFilter = null; haptics?.play(HapticEvent.DETENT_STEP) }
                FilterChip("DOĞRULANDI A", gradeFilter == StudioFidelityGrade.GRADE_A, scheme) { gradeFilter = StudioFidelityGrade.GRADE_A; haptics?.play(HapticEvent.DETENT_STEP) }
                FilterChip("v6 PARİTE B", gradeFilter == StudioFidelityGrade.GRADE_B, scheme) { gradeFilter = StudioFidelityGrade.GRADE_B; haptics?.play(HapticEvent.DETENT_STEP) }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(StudioBrandChips) { brand ->
                    FilterChip(brand, brand == brandFilter, scheme) {
                        brandFilter = brand
                        haptics?.play(HapticEvent.DETENT_STEP)
                    }
                }
            }
        }
        items(filtered, key = { (idx, _) -> idx }) { (idx, spec) ->
            val selected = idx == selectedIndex
            val grade = classifyFidelityGrade(spec)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (selected) scheme.panelRaised else scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, if (selected) scheme.accent else scheme.line, CutCornerShape(6.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("#%03d".format(spec.modelNumber), style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("${spec.brand} ${spec.modelName}", style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1)
                    Text(
                        "${grade.label} · ${spec.generationYears} · REDLINE ${spec.gaugeRedlineRpm.roundToInt()} RPM",
                        style = CockpitTokens.monoMicro,
                        color = if (grade == StudioFidelityGrade.GRADE_A) scheme.green else scheme.amber,
                        maxLines = 1,
                    )
                }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, scheme.line, CutCornerShape(4.dp))
                        .clickable(role = Role.Button) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            onCloneAndEdit(spec)
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("KOPYALA & DÜZENLE", style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1, softWrap = false)
                }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(scheme.accent, CutCornerShape(4.dp))
                        .clickable(role = Role.Button) {
                            haptics?.play(HapticEvent.GEAR_SHIFT)
                            onUseGauge(idx)
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("KULLAN", style = CockpitTokens.railLabel, color = scheme.bg, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, scheme: TftColorScheme, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(56.dp)
            .background(if (selected) scheme.accent else scheme.panelRaised, CutCornerShape(4.dp))
            .border(1.dp, if (selected) scheme.accent else scheme.line, CutCornerShape(4.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CockpitTokens.railLabel, color = if (selected) scheme.bg else scheme.ink, maxLines = 1, softWrap = false)
    }
}
