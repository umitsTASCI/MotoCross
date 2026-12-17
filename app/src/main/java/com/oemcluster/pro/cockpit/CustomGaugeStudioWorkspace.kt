package com.oemcluster.pro.cockpit

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomLayerBlueprintId
import com.oemcluster.pro.catalog.CustomLayerPresets
import com.oemcluster.pro.catalog.CustomLayerType
import com.oemcluster.pro.catalog.CustomTelemetryBinding
import com.oemcluster.pro.catalog.CustomVisualRule
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.toDeclarativeSpec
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
import com.oemcluster.pro.platform.takePersistableReadPermission
import com.oemcluster.pro.platform.writeTextToUri
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import com.oemcluster.pro.renderer.StudioBitmapCache
import com.oemcluster.pro.renderer.decomposeOemToCustomLayers
import com.oemcluster.pro.renderer.drawCustomLayerEditorOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** 200 adımlı geri al / yinele anlık görüntü yığını (birim testleriyle doğrulanır). */
class LayerUndoHistory(
    initialLayers: List<CustomCanvasLayer>,
    initialRules: List<CustomVisualRule>,
    private val maxSteps: Int = 200,
) {
    private val undoStack = ArrayDeque<Pair<List<CustomCanvasLayer>, List<CustomVisualRule>>>()
    private val redoStack = ArrayDeque<Pair<List<CustomCanvasLayer>, List<CustomVisualRule>>>()
    var current: Pair<List<CustomCanvasLayer>, List<CustomVisualRule>> = initialLayers to initialRules
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(layers: List<CustomCanvasLayer>, rules: List<CustomVisualRule>) {
        undoStack.addLast(current)
        if (undoStack.size > maxSteps) undoStack.removeFirst()
        redoStack.clear()
        current = layers to rules
    }

    fun undo(): Pair<List<CustomCanvasLayer>, List<CustomVisualRule>> {
        if (undoStack.isEmpty()) return current
        redoStack.addLast(current)
        current = undoStack.removeLast()
        return current
    }

    fun redo(): Pair<List<CustomCanvasLayer>, List<CustomVisualRule>> {
        if (redoStack.isEmpty()) return current
        undoStack.addLast(current)
        current = redoStack.removeLast()
        return current
    }
}

internal fun oemSpecToStarterLayers(spec: DeclarativeGaugeSpec): Pair<List<CustomCanvasLayer>, List<CustomVisualRule>> {
    return decomposeOemToCustomLayers(spec)
}

private fun defaultLayerForType(type: CustomLayerType): CustomCanvasLayer {
    val uid = "layer_${System.currentTimeMillis()}_${(10..99).random()}"
    val binding = when (type) {
        CustomLayerType.ARC_GAUGE, CustomLayerType.BAR_GAUGE, CustomLayerType.CURVE_RPM_BAR, CustomLayerType.ANALOG_DIAL, CustomLayerType.SHIFT_LED_BAR -> CustomTelemetryBinding.RPM
        CustomLayerType.DIGITAL_READOUT -> CustomTelemetryBinding.SPEED
        CustomLayerType.GEAR_POD -> CustomTelemetryBinding.GEAR
        CustomLayerType.LEAN_SILHOUETTE -> CustomTelemetryBinding.LEAN_ANGLE
        CustomLayerType.G_FORCE_METER -> CustomTelemetryBinding.G_LATERAL
        CustomLayerType.RADAR_PANEL, CustomLayerType.TURN_BY_TURN_CARD -> CustomTelemetryBinding.GPS_SATS
        CustomLayerType.FUEL_TEMP_LADDER -> CustomTelemetryBinding.FUEL_LEVEL
        CustomLayerType.CUSTOM_BOOST_DIAL -> CustomTelemetryBinding.BOOST_BAR
        CustomLayerType.STATUS_BADGE_PILL -> CustomTelemetryBinding.HORSEPOWER
        else -> CustomTelemetryBinding.STATIC_TEXT
    }
    val (w, h) = when (type) {
        CustomLayerType.BAR_GAUGE -> 70f to 14f
        CustomLayerType.CURVE_RPM_BAR -> 84f to 30f
        CustomLayerType.SHIFT_LED_BAR -> 40f to 7f
        CustomLayerType.TRICOLORE_STRIPE, CustomLayerType.DIVIDER_LINE -> 32f to 4f
        CustomLayerType.ANALOG_DIAL, CustomLayerType.CUSTOM_BOOST_DIAL, CustomLayerType.ARC_GAUGE -> 36f to 62f
        CustomLayerType.GEAR_POD -> 15f to 28f
        CustomLayerType.TURN_BY_TURN_CARD -> 30f to 26f
        CustomLayerType.IMAGE_LOGO -> 20f to 20f
        else -> 24f to 18f
    }
    return CustomCanvasLayer(
        id = uid,
        name = type.label,
        type = type,
        binding = binding,
        xPct = 50f,
        yPct = 50f,
        widthPct = w,
        heightPct = h,
        staticText = if (type == CustomLayerType.TEXT_LABEL) "MOTOCROSS" else type.label.take(6).uppercase(),
        unitText = binding.defaultUnit,
    )
}

private fun hitTestLayer(layers: List<CustomCanvasLayer>, xPct: Float, yPct: Float): CustomCanvasLayer? {
    return layers.asReversed().firstOrNull { l ->
        if (!l.visible) return@firstOrNull false
        val hw = (l.widthPct * 0.5f).coerceAtLeast(5f)
        val hh = (l.heightPct * 0.5f).coerceAtLeast(5f)
        abs(xPct - l.xPct) <= hw && abs(yPct - l.yPct) <= hh
    }
}

@Composable
fun CustomGaugeStudioWorkspace(
    initial: CustomGaugeConfig?,
    activeSpec: DeclarativeGaugeSpec,
    activeBike: BikeMechanicalProfile,
    language: AppLanguage,
    haptics: TftHaptics?,
    onDismiss: () -> Unit,
    onSave: (CustomGaugeConfig) -> Unit,
    onSwitchClassicBuilder: (CustomGaugeConfig) -> Unit,
) {
    val scheme = CockpitTokens.scheme()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialLayersAndRules = remember(initial) {
        if (initial != null && initial.layerModeEnabled && initial.customLayers.isNotEmpty()) {
            initial.customLayers to initial.canvasRules
        } else {
            decomposeOemToCustomLayers(activeSpec)
        }
    }

    var gaugeName by remember(initial) { mutableStateOf(initial?.name ?: "PRO ÖZEL KADRAN") }
    val history = remember(initial) { LayerUndoHistory(initialLayersAndRules.first, initialLayersAndRules.second) }
    var layers by remember(initial) { mutableStateOf(initialLayersAndRules.first) }
    var rules by remember(initial) { mutableStateOf(initialLayersAndRules.second) }
    var selectedLayerId by remember(initial) { mutableStateOf(layers.firstOrNull()?.id) }
    var leftTab by remember { mutableIntStateOf(0) } // 0=+ELEMAN, 1=ŞABLON
    var gridOn by remember { mutableStateOf(true) }
    var previewDay by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }
    var panMode by remember { mutableStateOf(false) }
    var refPhotoUri by remember(initial) { mutableStateOf(initial?.referencePhotoUri ?: "") }
    var refPhotoOpacity by remember(initial) { mutableFloatStateOf(initial?.referencePhotoOpacity ?: 0.35f) }
    var bitmapTick by remember { mutableIntStateOf(0) }
    var activeVerticalGuides by remember { mutableStateOf<List<Float>>(emptyList()) }
    var activeHorizontalGuides by remember { mutableStateOf<List<Float>>(emptyList()) }
    var testRpmPct by remember { mutableFloatStateOf(0.62f) }
    var testSpeedKmh by remember { mutableFloatStateOf(128f) }
    var testGear by remember { mutableIntStateOf(3) }
    var testLeanDeg by remember { mutableFloatStateOf(32f) }

    fun commitLayers(nextLayers: List<CustomCanvasLayer>, nextRules: List<CustomVisualRule> = rules) {
        history.push(nextLayers, nextRules)
        layers = nextLayers
        rules = nextRules
    }

    fun buildConfig(): CustomGaugeConfig {
        val base = initial ?: CustomGaugeConfig(
            id = "user_${System.currentTimeMillis()}",
            name = gaugeName,
            gaugeMaxRpm = activeSpec.gaugeMaxRpm,
            gaugeRedlineRpm = activeSpec.gaugeRedlineRpm,
        )
        return base.copy(
            name = gaugeName.ifBlank { "ÖZEL KADRAN" },
            layerModeEnabled = true,
            customLayers = layers,
            canvasRules = rules,
            gaugeMaxRpm = base.gaugeMaxRpm.takeIf { it > 1000.0 } ?: activeSpec.gaugeMaxRpm,
            gaugeRedlineRpm = base.gaugeRedlineRpm.takeIf { it > 1000.0 } ?: activeSpec.gaugeRedlineRpm,
            referencePhotoUri = refPhotoUri,
            referencePhotoOpacity = refPhotoOpacity.coerceIn(0.05f, 0.90f),
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) writeTextToUri(context, uri, serializeMcGauge(buildConfig()))
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val raw = readTextFromUri(context, uri).getOrNull() ?: return@rememberLauncherForActivityResult
            val imported = deserializeMcGauge(raw) ?: return@rememberLauncherForActivityResult
            gaugeName = imported.name
            val nextL = if (imported.customLayers.isNotEmpty()) imported.customLayers else layers
            commitLayers(nextL, imported.canvasRules)
            selectedLayerId = nextL.firstOrNull()?.id
            if (imported.referencePhotoUri.isNotBlank()) {
                refPhotoUri = imported.referencePhotoUri
                refPhotoOpacity = imported.referencePhotoOpacity
            }
            haptics?.play(HapticEvent.GEAR_SHIFT)
        }
    }
    val refPhotoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            takePersistableReadPermission(context, uri)
            val u = uri.toString()
            refPhotoUri = u
            scope.launch {
                withContext(Dispatchers.IO) { StudioBitmapCache.loadFromUri(context, u) }
                bitmapTick++
            }
            haptics?.play(HapticEvent.KEY_CLICK)
        }
    }
    LaunchedEffect(refPhotoUri) {
        if (refPhotoUri.isNotBlank() && StudioBitmapCache.getCached(refPhotoUri) == null) {
            StudioBitmapCache.preloadUris(context, listOf(refPhotoUri))
            bitmapTick++
        }
    }

    val previewSpec = remember(gaugeName, layers, rules) { buildConfig().copy(id = "preview").toDeclarativeSpec(9_999) }
    val previewTelemetry = remember(testRpmPct, testSpeedKmh, testGear, testLeanDeg, previewDay) {
        val rpm = (testRpmPct * 14500.0).coerceAtLeast(1200.0)
        UnifiedTelemetryState(
            displayedSpeedKmh = testSpeedKmh.toDouble(),
            trueSpeedKmh = testSpeedKmh.toDouble(),
            actualEngineRpm = rpm,
            normalizedRpmRatio = (rpm / 12500.0).coerceIn(0.0, 1.05),
            peakHoldRpm = rpm * 1.03,
            currentGear = testGear,
            isNeutral = testGear == 0,
            transmissionState = if (testGear == 0) TransmissionEngagementState.NEUTRAL else TransmissionEngagementState.ENGAGED_IN_GEAR,
            leanAngleDeg = testLeanDeg.toDouble(),
            shiftLightState = if (rpm >= 12200.0) ShiftLightState.STAGE_2_SHIFT_NOW else ShiftLightState.NORMAL,
            nightModeTransitionFactor = if (previewDay) 0f else 1f,
            fuelLevelRatio = 0.72f,
            coolantTempCelsius = 88.0,
            estimatedWheelHorsepower = (testRpmPct * 195.0),
            gpsSatelliteCount = 12,
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(scheme.bg)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ÜST ARAÇ ÇUBUĞU
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, scheme.line, CutCornerShape(6.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(150.dp)
                        .height(44.dp)
                        .background(scheme.bg, CutCornerShape(3.dp))
                        .border(1.dp, scheme.line, CutCornerShape(3.dp))
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = gaugeName,
                        onValueChange = { gaugeName = it.take(26) },
                        singleLine = true,
                        textStyle = CockpitTokens.monoMicro.copy(color = scheme.ink),
                        cursorBrush = SolidColor(scheme.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                MiniActionChip("GERİ AL", history.canUndo, scheme) {
                    val prev = history.undo(); layers = prev.first; rules = prev.second
                    haptics?.play(HapticEvent.KEY_CLICK)
                }
                MiniActionChip("YİNELE", history.canRedo, scheme) {
                    val nxt = history.redo(); layers = nxt.first; rules = nxt.second
                    haptics?.play(HapticEvent.KEY_CLICK)
                }
                MiniActionChip(if (gridOn) "IZGARA: AÇIK" else "IZGARA: KAPALI", gridOn, scheme) { gridOn = !gridOn }
                MiniActionChip(if (previewDay) "GÜNDÜZ" else "GECE", previewDay, scheme) { previewDay = !previewDay }
                MiniActionChip("${(zoomScale * 100).roundToInt()}%", zoomScale > 1.05f, scheme) {
                    zoomScale = when {
                        zoomScale < 1.2f -> 1.5f
                        zoomScale < 1.7f -> 2.0f
                        zoomScale < 3.0f -> 4.0f
                        zoomScale < 6.0f -> 8.0f
                        else -> 1.0f
                    }
                    if (zoomScale <= 1.01f) { panOffsetX = 0f; panOffsetY = 0f; panMode = false }
                }
                if (zoomScale > 1.05f) {
                    MiniActionChip(if (panMode) "KAYDIR" else "SEÇ", panMode, scheme, scheme.cyan) { panMode = !panMode }
                }
                MiniActionChip("REF FOTO", refPhotoUri.isNotBlank(), scheme) {
                    refPhotoLauncher.launch(arrayOf("image/*"))
                }
                MiniActionChip("31-BÖLÜM", false, scheme) { onSwitchClassicBuilder(buildConfig()) }
                MiniActionChip("İÇE AKTAR", false, scheme) { importLauncher.launch(arrayOf("application/json", "*/*")) }
                MiniActionChip(".MCGAUGE", false, scheme) { exportLauncher.launch("${buildConfig().id}.mcgauge") }
                Spacer(Modifier.width(12.dp))
                MiniActionChip("İPTAL", false, scheme, scheme.red) { onDismiss() }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(scheme.accent, CutCornerShape(4.dp))
                        .clickable(role = Role.Button) {
                            haptics?.play(HapticEvent.GEAR_SHIFT)
                            onSave(buildConfig())
                        }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("KAYDET & KULLAN", style = CockpitTokens.monoMicro, color = scheme.bg, maxLines = 1, softWrap = false)
                }
            }

            // ORTA 3-PANEL ÇALIŞMA ALANI
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // SOL PALET PANELİ (ELEMANLAR & ŞABLONLAR)
                Column(
                    modifier = Modifier
                        .width(196.dp)
                        .fillMaxHeight()
                        .background(scheme.panel, CutCornerShape(6.dp))
                        .border(1.dp, scheme.line, CutCornerShape(6.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("+ ELEMAN", "ŞABLON").forEachIndexed { idx, lbl ->
                            val isSel = leftTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .background(if (isSel) scheme.accent.copy(alpha = 0.2f) else scheme.panelRaised, CutCornerShape(4.dp))
                                    .border(1.dp, if (isSel) scheme.accent else scheme.line, CutCornerShape(4.dp))
                                    .clickable { leftTab = idx; haptics?.play(HapticEvent.KEY_CLICK) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(lbl, style = CockpitTokens.monoMicro, color = if (isSel) scheme.accent else scheme.dimInk, maxLines = 1)
                            }
                        }
                    }

                    if (leftTab == 0) {
                        val grouped = remember { CustomLayerType.entries.groupBy { it.group } }
                        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            grouped.forEach { (grp, types) ->
                                item { Text(grp.uppercase(), style = CockpitTokens.monoMicro, color = scheme.cyan) }
                                items(types) { t ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .background(scheme.panelRaised, CutCornerShape(4.dp))
                                            .border(1.dp, scheme.line, CutCornerShape(4.dp))
                                            .clickable {
                                                val created = defaultLayerForType(t)
                                                commitLayers(layers + created)
                                                selectedLayerId = created.id
                                                haptics?.play(HapticEvent.GEAR_SHIFT)
                                            }
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(t.label, style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
                                        Text("+", style = CockpitTokens.monoMicro, color = scheme.accent)
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(scheme.cyan.copy(alpha = 0.14f), CutCornerShape(4.dp))
                                        .border(1.dp, scheme.cyan, CutCornerShape(4.dp))
                                        .clickable {
                                            val (l, r) = oemSpecToStarterLayers(activeSpec)
                                            commitLayers(l, r)
                                            selectedLayerId = l.firstOrNull()?.id
                                            haptics?.play(HapticEvent.GEAR_SHIFT)
                                        }
                                        .padding(8.dp),
                                ) {
                                    Text("MEVCUT OEM'İ YÜKLE (${activeSpec.brand.uppercase()})", style = CockpitTokens.monoMicro, color = scheme.cyan)
                                }
                            }
                            items(CustomLayerBlueprintId.entries) { bp ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(scheme.panelRaised, CutCornerShape(4.dp))
                                        .border(1.dp, scheme.line, CutCornerShape(4.dp))
                                        .clickable {
                                            val (l, r) = CustomLayerPresets.layersFor(bp)
                                            commitLayers(l, r)
                                            selectedLayerId = l.firstOrNull()?.id
                                            haptics?.play(HapticEvent.GEAR_SHIFT)
                                        }
                                        .padding(8.dp),
                                ) {
                                    Text(bp.title, style = CockpitTokens.monoMicro, color = scheme.ink)
                                    Text(bp.subtitle, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 2)
                                }
                            }
                        }
                    }
                }

                // MERKEZ İNTERAKTİF TUVAL + CANLI TEST ÇUBUĞU
                val currentLayersState by rememberUpdatedState(layers)
                val currentSelectedIdState by rememberUpdatedState(selectedLayerId)
                val gridSnapState by rememberUpdatedState(gridOn)
                val zoomState by rememberUpdatedState(zoomScale)
                val panXState by rememberUpdatedState(panOffsetX)
                val panYState by rememberUpdatedState(panOffsetY)
                val panModeState by rememberUpdatedState(panMode)

                Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (refPhotoUri.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .background(scheme.panel, CutCornerShape(4.dp))
                                .border(1.dp, scheme.cyan.copy(alpha = 0.5f), CutCornerShape(4.dp))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("REF ŞEFFAF %${(refPhotoOpacity * 100).roundToInt()}", style = CockpitTokens.monoMicro, color = scheme.cyan)
                            Slider(value = refPhotoOpacity, onValueChange = { refPhotoOpacity = it }, valueRange = 0.05f..0.90f, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = scheme.cyan, activeTrackColor = scheme.cyan))
                            MiniActionChip("KALDIR", false, scheme, scheme.red) { refPhotoUri = "" }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(scheme.bg, CutCornerShape(6.dp))
                            .border(1.dp, scheme.line, CutCornerShape(6.dp))
                            .clipToBounds()
                            .pointerInput(Unit) {
                                detectTapGestures { pos ->
                                    val (xPct, yPct) = unprojectCanvasTouch(pos.x, pos.y, size.width.toFloat(), size.height.toFloat(), zoomState, panXState, panYState)
                                    val hit = hitTestLayer(currentLayersState, xPct, yPct)
                                    if (hit != null) {
                                        selectedLayerId = hit.id
                                        haptics?.play(HapticEvent.DETENT_STEP)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                var activeDrag: CustomCanvasLayer? = null
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        if (panModeState) return@detectDragGestures
                                        val (xPct, yPct) = unprojectCanvasTouch(pos.x, pos.y, size.width.toFloat(), size.height.toFloat(), zoomState, panXState, panYState)
                                        val hit = hitTestLayer(currentLayersState, xPct, yPct)
                                        if (hit != null && !hit.locked) {
                                            selectedLayerId = hit.id
                                            activeDrag = hit
                                            haptics?.play(HapticEvent.KEY_CLICK)
                                        } else {
                                            activeDrag = currentLayersState.firstOrNull { it.id == currentSelectedIdState && !it.locked }
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (panModeState) {
                                            val maxPanX = size.width * (zoomState - 1f) * 0.5f
                                            val maxPanY = size.height * (zoomState - 1f) * 0.5f
                                            panOffsetX = (panOffsetX + dragAmount.x).coerceIn(-maxPanX, maxPanX)
                                            panOffsetY = (panOffsetY + dragAmount.y).coerceIn(-maxPanY, maxPanY)
                                            return@detectDragGestures
                                        }
                                        val drag = activeDrag ?: return@detectDragGestures
                                        val dx = (dragAmount.x / size.width.coerceAtLeast(1)) * 100f / zoomState
                                        val dy = (dragAmount.y / size.height.coerceAtLeast(1)) * 100f / zoomState
                                        val snap = computeSmartSnap(
                                            dragged = drag,
                                            targetXPct = (drag.xPct + dx).coerceIn(0f, 100f),
                                            targetYPct = (drag.yPct + dy).coerceIn(0f, 100f),
                                            allLayers = currentLayersState,
                                            snapToGrid = gridSnapState,
                                        )
                                        activeVerticalGuides = snap.verticalGuides
                                        activeHorizontalGuides = snap.horizontalGuides
                                        val updated = drag.copy(xPct = snap.xPct, yPct = snap.yPct).sanitized()
                                        activeDrag = updated
                                        layers = currentLayersState.map { if (it.id == updated.id) updated else it }
                                    },
                                    onDragEnd = {
                                        activeVerticalGuides = emptyList()
                                        activeHorizontalGuides = emptyList()
                                        if (!panModeState && activeDrag != null) commitLayers(layers)
                                        activeDrag = null
                                    },
                                    onDragCancel = {
                                        activeVerticalGuides = emptyList()
                                        activeHorizontalGuides = emptyList()
                                        activeDrag = null
                                    },
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = zoomScale,
                                    scaleY = zoomScale,
                                    translationX = panOffsetX,
                                    translationY = panOffsetY,
                                ),
                        ) {
                            OemClusterCanvasRenderer(
                                spec = previewSpec,
                                subModeIndex = 0,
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
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val _bitmapInvalidate = bitmapTick
                                val refBmp = if (_bitmapInvalidate >= 0 && refPhotoUri.isNotBlank()) StudioBitmapCache.getCached(refPhotoUri) else null
                                if (refBmp != null && refBmp.width > 0 && refBmp.height > 0) {
                                    val sc = min(size.width / refBmp.width.toFloat(), size.height / refBmp.height.toFloat())
                                    val dw = (refBmp.width * sc).roundToInt().coerceAtLeast(1)
                                    val dh = (refBmp.height * sc).roundToInt().coerceAtLeast(1)
                                    val dx = ((size.width - dw) * 0.5f).roundToInt()
                                    val dy = ((size.height - dh) * 0.5f).roundToInt()
                                    drawImage(refBmp, dstOffset = IntOffset(dx, dy), dstSize = IntSize(dw, dh), alpha = refPhotoOpacity.coerceIn(0.05f, 0.90f))
                                }
                                drawCustomLayerEditorOverlay(layers, selectedLayerId, gridOn, activeVerticalGuides, activeHorizontalGuides)
                            }
                        }
                    }

                    // ALT CANLI SİMÜLASYON TEST ÇUBUĞU
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .background(scheme.panel, CutCornerShape(6.dp))
                            .border(1.dp, scheme.line, CutCornerShape(6.dp))
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("TEST DEVİR ${(testRpmPct * 14500f).roundToInt()}", style = CockpitTokens.monoMicro, color = scheme.cyan)
                        Slider(value = testRpmPct, onValueChange = { testRpmPct = it }, modifier = Modifier.weight(1f), colors = SliderDefaults.colors(thumbColor = scheme.cyan, activeTrackColor = scheme.cyan))
                        Text("HIZ ${testSpeedKmh.roundToInt()}", style = CockpitTokens.monoMicro, color = scheme.ink)
                        Slider(value = testSpeedKmh, onValueChange = { testSpeedKmh = it }, valueRange = 0f..299f, modifier = Modifier.weight(0.9f), colors = SliderDefaults.colors(thumbColor = scheme.accent, activeTrackColor = scheme.accent))
                        MiniActionChip("V$testGear", false, scheme) { testGear = (testGear + 1) % 7 }
                        MiniActionChip("${testLeanDeg.roundToInt()}°", false, scheme) {
                            testLeanDeg = if (testLeanDeg > 35f) -40f else testLeanDeg + 15f
                        }
                    }
                }

                // SAĞ DENETÇİ PANELİ
                CustomGaugeLayerInspector(
                    layers = layers,
                    rules = rules,
                    selectedLayerId = selectedLayerId,
                    scheme = scheme,
                    haptics = haptics,
                    onSelectLayer = { selectedLayerId = it },
                    onUpdateLayer = { upd -> commitLayers(layers.map { if (it.id == upd.id) upd else it }) },
                    onMoveLayerZ = { id, dir ->
                        val idx = layers.indexOfFirst { it.id == id }
                        val target = (idx + dir).coerceIn(0, layers.lastIndex)
                        if (idx >= 0 && target != idx) {
                            val mut = layers.toMutableList()
                            val item = mut.removeAt(idx)
                            mut.add(target, item)
                            commitLayers(mut)
                        }
                    },
                    onDuplicateLayer = { id ->
                        val src = layers.firstOrNull { it.id == id } ?: return@CustomGaugeLayerInspector
                        val clone = src.copy(
                            id = "layer_${System.currentTimeMillis()}_${(10..99).random()}",
                            name = "${src.name} Kpy",
                            xPct = (src.xPct + 4f).coerceAtMost(95f),
                            yPct = (src.yPct + 4f).coerceAtMost(95f),
                        )
                        commitLayers(layers + clone)
                        selectedLayerId = clone.id
                    },
                    onDeleteLayer = { id ->
                        val nextL = layers.filterNot { it.id == id }
                        val nextR = rules.filterNot { it.targetLayerId == id }
                        commitLayers(nextL, nextR)
                        if (selectedLayerId == id) selectedLayerId = nextL.lastOrNull()?.id
                    },
                    onAddRule = { r -> commitLayers(layers, rules + r) },
                    onDeleteRule = { rid -> commitLayers(layers, rules.filterNot { it.id == rid }) },
                    modifier = Modifier.width(265.dp),
                )
            }
        }
    }
}
