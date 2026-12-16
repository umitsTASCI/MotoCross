package com.oemcluster.pro.cockpit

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomRuleAction
import com.oemcluster.pro.catalog.CustomRuleOperator
import com.oemcluster.pro.catalog.CustomTelemetryBinding
import com.oemcluster.pro.catalog.CustomVisualRule
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import kotlin.math.roundToInt

internal enum class LayerInspectorTab(val label: String) {
    LAYERS("KATMAN"),
    GEOMETRY("BOYUT"),
    STYLE("STİL"),
    RULES("KURAL"),
}

internal val StudioSwatches: List<Long> = listOf(
    0xFFF4F7FAL, 0xFFFF1E27L, 0xFFFFB020L, 0xFF00D4FFL,
    0xFF16E07BL, 0xFF76FF03L, 0xFFFF2D78L, 0xFF7A5CFFL,
    0xFF101620L, 0xFF07090CL, 0xFF283446L, 0xFFE9EEF2L,
)

@Composable
internal fun CustomGaugeLayerInspector(
    layers: List<CustomCanvasLayer>,
    rules: List<CustomVisualRule>,
    selectedLayerId: String?,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onSelectLayer: (String) -> Unit,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
    onMoveLayerZ: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onAddRule: (CustomVisualRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableStateOf(LayerInspectorTab.STYLE) }
    val selected = layers.firstOrNull { it.id == selectedLayerId }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(scheme.panel, CutCornerShape(6.dp))
            .border(1.dp, scheme.line, CutCornerShape(6.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LayerInspectorTab.entries.forEach { tab ->
                val isSel = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .background(if (isSel) scheme.accent.copy(alpha = 0.2f) else scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, if (isSel) scheme.accent else scheme.line, CutCornerShape(4.dp))
                        .clickable(role = Role.Tab) { activeTab = tab; haptics?.play(HapticEvent.KEY_CLICK) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tab.label, style = CockpitTokens.monoMicro, color = if (isSel) scheme.accent else scheme.dimInk, maxLines = 1, softWrap = false)
                }
            }
        }

        when (activeTab) {
            LayerInspectorTab.LAYERS -> InspectorLayersList(layers, selectedLayerId, scheme, haptics, onSelectLayer, onUpdateLayer, onMoveLayerZ, onDuplicateLayer, onDeleteLayer)
            LayerInspectorTab.GEOMETRY -> InspectorGeometry(selected, scheme, haptics, onUpdateLayer)
            LayerInspectorTab.STYLE -> InspectorStyle(selected, scheme, haptics, onUpdateLayer)
            LayerInspectorTab.RULES -> InspectorRules(selected, rules, scheme, haptics, onAddRule, onDeleteRule)
        }
    }
}

@Composable
private fun InspectorLayersList(
    layers: List<CustomCanvasLayer>,
    selectedLayerId: String?,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onSelectLayer: (String) -> Unit,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
    onMoveLayerZ: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(layers.reversed(), key = { it.id }) { layer ->
            val sel = layer.id == selectedLayerId
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (sel) scheme.accent.copy(alpha = 0.14f) else scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, if (sel) scheme.accent else scheme.line, CutCornerShape(4.dp))
                    .clickable { onSelectLayer(layer.id); haptics?.play(HapticEvent.DETENT_STEP) }
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(layer.name.uppercase(), style = CockpitTokens.monoMicro, color = if (sel) scheme.accent else scheme.ink, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(layer.type.label, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MiniActionChip(if (layer.visible) "GÖR" else "GİZLİ", layer.visible, scheme) {
                        onUpdateLayer(layer.copy(visible = !layer.visible))
                    }
                    MiniActionChip(if (layer.locked) "KİLİTLİ" else "AÇIK", layer.locked, scheme) {
                        onUpdateLayer(layer.copy(locked = !layer.locked))
                    }
                    MiniActionChip("↑", false, scheme) { onMoveLayerZ(layer.id, +1) }
                    MiniActionChip("↓", false, scheme) { onMoveLayerZ(layer.id, -1) }
                    MiniActionChip("KPY", false, scheme) { onDuplicateLayer(layer.id) }
                    MiniActionChip("SİL", false, scheme, scheme.red) { onDeleteLayer(layer.id) }
                }
            }
        }
    }
}

@Composable
private fun InspectorGeometry(
    selected: CustomCanvasLayer?,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
) {
    if (selected == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Katman seçin", style = CockpitTokens.monoMicro, color = scheme.dimInk)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            StepSlider("X KONUM (%)", selected.xPct, 0f..100f, 1f, scheme, haptics) {
                onUpdateLayer(selected.copy(xPct = it).sanitized())
            }
        }
        item {
            StepSlider("Y KONUM (%)", selected.yPct, 0f..100f, 1f, scheme, haptics) {
                onUpdateLayer(selected.copy(yPct = it).sanitized())
            }
        }
        item {
            StepSlider("GENİŞLİK (%)", selected.widthPct, 4f..100f, 1f, scheme, haptics) {
                onUpdateLayer(selected.copy(widthPct = it).sanitized())
            }
        }
        item {
            StepSlider("YÜKSEKLİK (%)", selected.heightPct, 2f..100f, 1f, scheme, haptics) {
                onUpdateLayer(selected.copy(heightPct = it).sanitized())
            }
        }
        item {
            StepSlider("DÖNDÜRME (°)", selected.rotationDeg, -180f..180f, 5f, scheme, haptics) {
                onUpdateLayer(selected.copy(rotationDeg = it).sanitized())
            }
        }
        item {
            StepSlider("EĞİKLİK (°)", selected.skewDeg, -35f..35f, 2f, scheme, haptics) {
                onUpdateLayer(selected.copy(skewDeg = it).sanitized())
            }
        }
        item {
            StepSlider("YAY BAŞLANGIÇ (°)", selected.startAngleDeg, 0f..359f, 5f, scheme, haptics) {
                onUpdateLayer(selected.copy(startAngleDeg = it).sanitized())
            }
        }
        item {
            StepSlider("YAY SÜPÜRME (°)", selected.sweepAngleDeg, 45f..360f, 5f, scheme, haptics) {
                onUpdateLayer(selected.copy(sweepAngleDeg = it).sanitized())
            }
        }
        item {
            StepSlider("SEGMENT SAYISI", selected.segmentCount.toFloat(), 4f..68f, 2f, scheme, haptics) {
                onUpdateLayer(selected.copy(segmentCount = it.roundToInt()).sanitized())
            }
        }
    }
}

@Composable
private fun InspectorStyle(
    selected: CustomCanvasLayer?,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
) {
    if (selected == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Katman seçin", style = CockpitTokens.monoMicro, color = scheme.dimInk)
        }
        return
    }
    var colorChannel by remember { mutableIntStateOf(0) } // 0=Primary, 1=Accent, 2=Bg, 3=Border
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("VERİ KAYNAĞI", style = CockpitTokens.monoMicro, color = scheme.dimInk)
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CustomTelemetryBinding.entries.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pair.forEach { b ->
                            val isSel = selected.binding == b
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                                    .background(if (isSel) scheme.cyan.copy(alpha = 0.2f) else scheme.panelRaised, CutCornerShape(3.dp))
                                    .border(1.dp, if (isSel) scheme.cyan else scheme.line, CutCornerShape(3.dp))
                                    .clickable {
                                        onUpdateLayer(selected.copy(binding = b))
                                        haptics?.play(HapticEvent.DETENT_STEP)
                                    }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(b.name, style = CockpitTokens.monoMicro, color = if (isSel) scheme.cyan else scheme.ink, maxLines = 1)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("ETİKET METNİ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(scheme.bg, CutCornerShape(3.dp))
                            .border(1.dp, scheme.line, CutCornerShape(3.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = selected.staticText,
                            onValueChange = { onUpdateLayer(selected.copy(staticText = it.take(24))) },
                            singleLine = true,
                            textStyle = CockpitTokens.monoMicro.copy(color = scheme.ink),
                            cursorBrush = SolidColor(scheme.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Column(Modifier.width(76.dp)) {
                    Text("BİRİM", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(scheme.bg, CutCornerShape(3.dp))
                            .border(1.dp, scheme.line, CutCornerShape(3.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = selected.unitText,
                            onValueChange = { onUpdateLayer(selected.copy(unitText = it.take(8))) },
                            singleLine = true,
                            textStyle = CockpitTokens.monoMicro.copy(color = scheme.accent),
                            cursorBrush = SolidColor(scheme.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        item {
            Text("RENK KANALI SEÇ & PALET", style = CockpitTokens.monoMicro, color = scheme.dimInk)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("ANA", "AKSAN", "ZEMİN", "ÇERÇEVE").forEachIndexed { idx, lbl ->
                    MiniActionChip(lbl, colorChannel == idx, scheme) { colorChannel = idx }
                }
            }
            Spacer(Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StudioSwatches.chunked(6).forEach { rowHexes ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowHexes.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                                    .background(Color(hex), CutCornerShape(3.dp))
                                    .border(1.dp, scheme.line, CutCornerShape(3.dp))
                                    .clickable {
                                        val updated = when (colorChannel) {
                                            0 -> selected.copy(primaryColorHex = hex)
                                            1 -> selected.copy(accentColorHex = hex)
                                            2 -> selected.copy(bgColorHex = hex)
                                            else -> selected.copy(borderColorHex = hex)
                                        }
                                        onUpdateLayer(updated)
                                        haptics?.play(HapticEvent.DETENT_STEP)
                                    },
                            )
                        }
                    }
                }
            }
        }
        item {
            StepSlider("OPASİTE (%)", selected.opacity * 100f, 10f..100f, 5f, scheme, haptics) {
                onUpdateLayer(selected.copy(opacity = it / 100f).sanitized())
            }
            StepSlider("PARLAMA (%)", selected.glowIntensity * 100f, 0f..100f, 10f, scheme, haptics) {
                onUpdateLayer(selected.copy(glowIntensity = it / 100f).sanitized())
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MiniActionChip("3B ÇERÇEVE", selected.metallicBezel, scheme) { onUpdateLayer(selected.copy(metallicBezel = !selected.metallicBezel)) }
                MiniActionChip("SEGMENT", selected.segmented, scheme) { onUpdateLayer(selected.copy(segmented = !selected.segmented)) }
                MiniActionChip("İBRE", selected.showNeedle, scheme) { onUpdateLayer(selected.copy(showNeedle = !selected.showNeedle)) }
                MiniActionChip("İTALİK", selected.italicText, scheme) { onUpdateLayer(selected.copy(italicText = !selected.italicText)) }
            }
        }
    }
}

@Composable
private fun InspectorRules(
    selected: CustomCanvasLayer?,
    rules: List<CustomVisualRule>,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onAddRule: (CustomVisualRule) -> Unit,
    onDeleteRule: (String) -> Unit,
) {
    if (selected == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Kural için katman seçin", style = CockpitTokens.monoMicro, color = scheme.dimInk)
        }
        return
    }
    var newSource by remember { mutableStateOf(CustomTelemetryBinding.RPM) }
    var newOp by remember { mutableStateOf(CustomRuleOperator.GT) }
    var newThresh by remember { mutableIntStateOf(9500) }
    var newAction by remember { mutableStateOf(CustomRuleAction.CHANGE_COLOR) }
    var newColorHex by remember { mutableStateOf(0xFFFF1E27L) }

    val layerRules = rules.filter { it.targetLayerId == selected.id }
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("KOŞULLU KURAL EKLE", style = CockpitTokens.monoMicro, color = scheme.cyan)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        CustomTelemetryBinding.RPM to "RPM",
                        CustomTelemetryBinding.SPEED to "HIZ",
                        CustomTelemetryBinding.COOLANT_TEMP to "ISI",
                        CustomTelemetryBinding.FUEL_LEVEL to "YKT",
                    ).forEach { (b, lbl) ->
                        MiniActionChip(lbl, newSource == b, scheme) {
                            newSource = b
                            newThresh = when (b) {
                                CustomTelemetryBinding.RPM -> 9500
                                CustomTelemetryBinding.SPEED -> 180
                                CustomTelemetryBinding.COOLANT_TEMP -> 100
                                else -> 20
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CustomRuleOperator.entries.forEach { op ->
                        MiniActionChip(op.symbol, newOp == op, scheme) { newOp = op }
                    }
                    MiniActionChip("−", false, scheme) { newThresh = (newThresh - 50).coerceAtLeast(0) }
                    Text("$newThresh", style = CockpitTokens.monoMicro, color = scheme.ink)
                    MiniActionChip("+", false, scheme) { newThresh += 50 }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CustomRuleAction.entries.forEach { act ->
                        MiniActionChip(act.label.take(6).uppercase(), newAction == act, scheme) { newAction = act }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0xFFFF1E27L, 0xFFFFB020L, 0xFF00D4FFL, 0xFF16E07BL).forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(Color(hex), CutCornerShape(3.dp))
                                .border(if (newColorHex == hex) 2.dp else 1.dp, if (newColorHex == hex) Color.White else scheme.line, CutCornerShape(3.dp))
                                .clickable { newColorHex = hex },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .height(30.dp)
                            .background(scheme.accent, CutCornerShape(3.dp))
                            .clickable {
                                haptics?.play(HapticEvent.GEAR_SHIFT)
                                onAddRule(
                                    CustomVisualRule(
                                        id = "rule_${System.currentTimeMillis()}",
                                        targetLayerId = selected.id,
                                        source = newSource,
                                        operator = newOp,
                                        threshold = newThresh.toFloat(),
                                        action = newAction,
                                        actionColorHex = newColorHex,
                                    ),
                                )
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+ EKLE", style = CockpitTokens.monoMicro, color = scheme.bg)
                    }
                }
            }
        }
        items(layerRules, key = { it.id }) { rule ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panelRaised, CutCornerShape(4.dp))
                    .border(1.dp, scheme.line, CutCornerShape(4.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${rule.source.name} ${rule.operator.symbol} ${rule.threshold.roundToInt()} → ${rule.action.label}", style = CockpitTokens.monoMicro, color = scheme.ink, modifier = Modifier.weight(1f))
                MiniActionChip("SİL", false, scheme, scheme.red) { onDeleteRule(rule.id) }
            }
        }
    }
}

@Composable
private fun StepSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniActionChip("−", false, scheme) {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    onChange((value - step).coerceIn(range.start, range.endInclusive))
                }
                Text("${value.roundToInt()}", style = CockpitTokens.monoMicro, color = scheme.ink)
                MiniActionChip("+", false, scheme) {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    onChange((value + step).coerceIn(range.start, range.endInclusive))
                }
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = scheme.accent, activeTrackColor = scheme.accent),
        )
    }
}

@Composable
internal fun MiniActionChip(
    label: String,
    selected: Boolean,
    scheme: TftColorScheme,
    borderTint: Color? = null,
    onClick: () -> Unit,
) {
    val bColor = borderTint ?: if (selected) scheme.accent else scheme.line
    Box(
        modifier = Modifier
            .height(28.dp)
            .background(if (selected) bColor.copy(alpha = 0.22f) else scheme.bg, CutCornerShape(3.dp))
            .border(1.dp, bColor, CutCornerShape(3.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CockpitTokens.monoMicro, color = if (selected) scheme.accent else scheme.ink, maxLines = 1, softWrap = false)
    }
}
