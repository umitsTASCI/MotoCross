package com.oemcluster.pro.cockpit

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomCurvePreset
import com.oemcluster.pro.catalog.CustomLayerNeedleStyle
import com.oemcluster.pro.catalog.CustomLayerType
import com.oemcluster.pro.catalog.CustomPathPoint
import com.oemcluster.pro.catalog.argbHexToHsv
import com.oemcluster.pro.catalog.hsvToArgbHex
import com.oemcluster.pro.catalog.parseHexColorOrNull
import com.oemcluster.pro.catalog.presetCurvePoints
import com.oemcluster.pro.catalog.resolveEffectiveCurvePoints
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.platform.takePersistableReadPermission
import com.oemcluster.pro.renderer.StudioBitmapCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal val StudioProSwatches: List<Long> = listOf(
    0xFFF4F7FAL, 0xFFFF1E27L, 0xFFFFB020L, 0xFF00D4FFL,
    0xFF16E07BL, 0xFF76FF03L, 0xFFFF2D78L, 0xFF7A5CFFL,
    0xFFFF6600L, 0xFF009246L, 0xFFE9EEF2L, 0xFF94A3B8L,
    0xFF283446L, 0xFF101620L, 0xFF07090CL, 0xFF000000L,
)

@Composable
internal fun PreciseNumericControl(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    coarseStep: Float = 1f,
    fineStep: Float = 0.1f,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onChange: (Float) -> Unit,
) {
    var fineMode by remember { mutableStateOf(false) }
    val activeStep = if (fineMode) fineStep else coarseStep
    val formatted = String.format(Locale.US, "%.1f", value.coerceIn(range.start, range.endInclusive))
    var rawText by remember(value) { mutableStateOf(formatted) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniActionChip(if (fineMode) "0.1" else "1.0", fineMode, scheme) { fineMode = !fineMode }
                MiniActionChip("−", false, scheme) {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    onChange((value - activeStep).coerceIn(range.start, range.endInclusive))
                }
                Box(
                    modifier = Modifier
                        .width(62.dp)
                        .height(44.dp)
                        .background(scheme.bg, CutCornerShape(3.dp))
                        .border(1.dp, scheme.line, CutCornerShape(3.dp))
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicTextField(
                        value = rawText,
                        onValueChange = { txt ->
                            val filtered = txt.take(8)
                            rawText = filtered
                            filtered.replace(',', '.').toFloatOrNull()?.let { parsed ->
                                onChange(parsed.coerceIn(range.start, range.endInclusive))
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = CockpitTokens.monoMicro.copy(color = scheme.ink),
                        cursorBrush = SolidColor(scheme.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                MiniActionChip("+", false, scheme) {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    onChange((value + activeStep).coerceIn(range.start, range.endInclusive))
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
internal fun ProColorAndGradientEditor(
    selected: CustomCanvasLayer,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
) {
    var channel by remember { mutableIntStateOf(0) } // 0=ANA, 1=AKSAN, 2=ZEMİN, 3=ÇERÇEVE, 4=DEGRADE
    val activeHex = when (channel) {
        0 -> selected.primaryColorHex
        1 -> selected.accentColorHex
        2 -> selected.bgColorHex
        3 -> selected.borderColorHex
        else -> if (selected.gradientEndColorHex != 0L) selected.gradientEndColorHex else selected.accentColorHex
    }
    val hexLabel = String.format(Locale.US, "#%06X", activeHex and 0xFFFFFFL)
    var hexInput by remember(selected.id, channel, activeHex) { mutableStateOf(hexLabel) }
    val (h, s, v) = remember(activeHex) { argbHexToHsv(activeHex) }

    fun applyHex(nextHex: Long) {
        val updated = when (channel) {
            0 -> selected.copy(primaryColorHex = nextHex)
            1 -> selected.copy(accentColorHex = nextHex)
            2 -> selected.copy(bgColorHex = nextHex)
            3 -> selected.copy(borderColorHex = nextHex)
            else -> selected.copy(gradientEndColorHex = nextHex)
        }
        onUpdateLayer(updated)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("RENK & DEGRADE EDİTÖRÜ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf("ANA", "AKSAN", "ZEMİN", "ÇERÇ", "DEGR").forEachIndexed { idx, lbl ->
                MiniActionChip(lbl, channel == idx, scheme) { channel = idx }
            }
        }
        if (channel == 4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val enabled = selected.gradientEndColorHex != 0L
                Text(if (enabled) "2-DURAKLI DEGRADE AÇIK" else "DEGRADE KAPALI", style = CockpitTokens.monoMicro, color = if (enabled) scheme.cyan else scheme.dimInk)
                MiniActionChip(if (enabled) "KAPAT" else "AÇ", enabled, scheme) {
                    val next = if (enabled) 0L else selected.accentColorHex
                    onUpdateLayer(selected.copy(gradientEndColorHex = next))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val endPreview = if (selected.gradientEndColorHex != 0L) Color(selected.gradientEndColorHex) else Color(activeHex)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color(selected.primaryColorHex), endPreview)),
                        CutCornerShape(3.dp),
                    )
                    .border(1.dp, scheme.line, CutCornerShape(3.dp)),
            )
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(44.dp)
                    .background(scheme.bg, CutCornerShape(3.dp))
                    .border(1.dp, scheme.line, CutCornerShape(3.dp))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = hexInput,
                    onValueChange = { txt ->
                        hexInput = txt.take(9)
                        parseHexColorOrNull(hexInput)?.let { parsed -> applyHex(parsed) }
                    },
                    singleLine = true,
                    textStyle = CockpitTokens.monoMicro.copy(color = scheme.ink),
                    cursorBrush = SolidColor(scheme.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        PreciseNumericControl("H (TON °)", h, 0f..360f, 5f, 1f, scheme, haptics) {
            applyHex(hsvToArgbHex(it, s, v))
        }
        PreciseNumericControl("S (DOYGUN %)", s * 100f, 0f..100f, 5f, 1f, scheme, haptics) {
            applyHex(hsvToArgbHex(h, it / 100f, v))
        }
        PreciseNumericControl("V (PARLAK %)", v * 100f, 0f..100f, 5f, 1f, scheme, haptics) {
            applyHex(hsvToArgbHex(h, s, it / 100f))
        }
        StudioProSwatches.chunked(8).forEach { rowHexes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowHexes.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .background(Color(hex), CutCornerShape(3.dp))
                            .border(1.dp, scheme.line, CutCornerShape(2.dp))
                            .clickable {
                                applyHex(hex)
                                haptics?.play(HapticEvent.DETENT_STEP)
                            },
                    )
                }
            }
        }
    }
}

@Composable
internal fun CurvePathNodeEditor(
    selected: CustomCanvasLayer,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
) {
    if (selected.type != CustomLayerType.CURVE_RPM_BAR) return
    val pts = resolveEffectiveCurvePoints(selected)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.panelRaised, CutCornerShape(4.dp))
            .border(1.dp, scheme.line, CutCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("EĞRİ PROFİLİ & DÜĞÜMLER", style = CockpitTokens.monoMicro, color = scheme.cyan)
        CustomCurvePreset.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                pair.forEach { preset ->
                    Box(Modifier.weight(1f)) {
                        MiniActionChip(preset.label.take(13), selected.pathPreset == preset, scheme) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            onUpdateLayer(selected.copy(pathPreset = preset, pathPoints = presetCurvePoints(preset)).sanitized())
                        }
                    }
                }
            }
        }
        PreciseNumericControl("ÇİZGİ KALINLIĞI (dp)", selected.strokeThicknessDp, 4f..36f, 1f, 0.5f, scheme, haptics) {
            onUpdateLayer(selected.copy(strokeThicknessDp = it).sanitized())
        }
        pts.forEachIndexed { idx, pt ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("N$idx", style = CockpitTokens.monoMicro, color = scheme.accent, modifier = Modifier.width(24.dp))
                MiniActionChip("X-", false, scheme) {
                    val next = pts.toMutableList(); next[idx] = pt.copy(x = (pt.x - 0.05f).coerceIn(0f, 1f))
                    onUpdateLayer(selected.copy(pathPreset = CustomCurvePreset.CUSTOM_NODES, pathPoints = next).sanitized())
                }
                MiniActionChip("X+", false, scheme) {
                    val next = pts.toMutableList(); next[idx] = pt.copy(x = (pt.x + 0.05f).coerceIn(0f, 1f))
                    onUpdateLayer(selected.copy(pathPreset = CustomCurvePreset.CUSTOM_NODES, pathPoints = next).sanitized())
                }
                MiniActionChip("Y-", false, scheme) {
                    val next = pts.toMutableList(); next[idx] = pt.copy(y = (pt.y - 0.05f).coerceIn(0f, 1f))
                    onUpdateLayer(selected.copy(pathPreset = CustomCurvePreset.CUSTOM_NODES, pathPoints = next).sanitized())
                }
                MiniActionChip("Y+", false, scheme) {
                    val next = pts.toMutableList(); next[idx] = pt.copy(y = (pt.y + 0.05f).coerceIn(0f, 1f))
                    onUpdateLayer(selected.copy(pathPreset = CustomCurvePreset.CUSTOM_NODES, pathPoints = next).sanitized())
                }
                Spacer(Modifier.weight(1f))
                if (pts.size > 2) {
                    MiniActionChip("×", false, scheme, scheme.red) {
                        val next = pts.toMutableList().apply { removeAt(idx) }
                        onUpdateLayer(selected.copy(pathPreset = CustomCurvePreset.CUSTOM_NODES, pathPoints = next).sanitized())
                    }
                }
            }
        }
        if (pts.size < 10) {
            MiniActionChip("+ DÜĞÜM EKLE (${pts.size}/10)", false, scheme, scheme.cyan) {
                val last = pts.last()
                val nextPt = CustomPathPoint((last.x + 0.08f).coerceAtMost(0.98f), (last.y - 0.05f).coerceAtLeast(0.04f))
                onUpdateLayer(selected.copy(pathPreset = CustomCurvePreset.CUSTOM_NODES, pathPoints = pts + nextPt).sanitized())
            }
        }
    }
}

@Composable
internal fun NeedleLcdImageSection(
    selected: CustomCanvasLayer,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onUpdateLayer: (CustomCanvasLayer) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            takePersistableReadPermission(context, uri)
            val uriStr = uri.toString()
            scope.launch {
                withContext(Dispatchers.IO) { StudioBitmapCache.loadFromUri(context, uriStr) }
                onUpdateLayer(selected.copy(imageUriString = uriStr))
            }
        }
    }
    LaunchedEffect(selected.imageUriString) {
        if (selected.imageUriString.isNotBlank() && StudioBitmapCache.getCached(selected.imageUriString) == null) {
            StudioBitmapCache.preloadUris(context, listOf(selected.imageUriString))
        }
    }

    if (selected.type == CustomLayerType.ANALOG_DIAL || selected.type == CustomLayerType.CUSTOM_BOOST_DIAL) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("İBRE TİPİ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
            CustomLayerNeedleStyle.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pair.forEach { ns ->
                        Box(Modifier.weight(1f)) {
                            MiniActionChip(ns.label, selected.needleStyle == ns, scheme) {
                                haptics?.play(HapticEvent.DETENT_STEP)
                                onUpdateLayer(selected.copy(needleStyle = ns))
                            }
                        }
                    }
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MiniActionChip("LCD HAYALET", selected.ghostLcdMatrix, scheme) {
            haptics?.play(HapticEvent.KEY_CLICK)
            onUpdateLayer(selected.copy(ghostLcdMatrix = !selected.ghostLcdMatrix))
        }
        if (selected.type == CustomLayerType.IMAGE_LOGO) {
            MiniActionChip("GÖRSEL SEÇ", selected.imageUriString.isNotBlank(), scheme, scheme.cyan) {
                imagePicker.launch(arrayOf("image/*"))
            }
            if (selected.imageUriString.isNotBlank()) {
                MiniActionChip("TEMİZLE", false, scheme, scheme.red) {
                    onUpdateLayer(selected.copy(imageUriString = ""))
                }
            }
        }
    }
}
