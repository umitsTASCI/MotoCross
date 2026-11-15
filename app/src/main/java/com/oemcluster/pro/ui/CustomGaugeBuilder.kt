package com.oemcluster.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oemcluster.pro.catalog.CustomGaugeBackdrop
import com.oemcluster.pro.catalog.CustomGaugeBezel
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeDialDirection
import com.oemcluster.pro.catalog.CustomGaugeDockDivider
import com.oemcluster.pro.catalog.CustomGaugeDockStyle
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeGearPod
import com.oemcluster.pro.catalog.CustomGaugeNeedleCap
import com.oemcluster.pro.catalog.CustomGaugeNeedleStyle
import com.oemcluster.pro.catalog.CustomGaugeNumberStyle
import com.oemcluster.pro.catalog.CustomGaugePanelEdge
import com.oemcluster.pro.catalog.CustomGaugeRedlineStyle
import com.oemcluster.pro.catalog.CustomGaugeShiftLedShape
import com.oemcluster.pro.catalog.CustomGaugeTickStyle
import com.oemcluster.pro.catalog.CustomGaugeTrackStyle
import com.oemcluster.pro.catalog.CustomGaugeTypography
import com.oemcluster.pro.catalog.CustomGaugeUnitStyle
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.DEFAULT_CUSTOM_WIDGETS
import com.oemcluster.pro.catalog.label
import com.oemcluster.pro.catalog.shortLabel
import com.oemcluster.pro.catalog.toDeclarativeSpec
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * "KENDİ GÖSTERGENİ TASARLA" atölyesi.
 *
 * Solda/üstte canlı önizleme; altında yapı, tipografi, palet, devir ölçeği ve bileşen
 * seçimleri. Kaydedilen tanım yalnızca kullanıcı listesine girer; hazır gelen 8 CUSTOM
 * örnek ve 307 OEM kadran bu ekrandan hiçbir şekilde değiştirilemez veya silinemez.
 */
@Composable
internal fun CustomGaugeBuilderDialog(
    initial: CustomGaugeConfig?,
    onDismiss: () -> Unit,
    onSave: (CustomGaugeConfig) -> Unit
) {
    val presets = CustomGaugeCatalog.palettePresets
    val defaultPreset = presets.first()
    val initialPreset = remember(initial) {
        presets.firstOrNull {
            it.accentColorHex == initial?.accentColorHex &&
                it.dayBgColorHex == initial?.dayBgColorHex
        }
    }
    val sessionId = remember(initial) {
        initial?.id ?: "user_${System.currentTimeMillis()}"
    }

    var name by remember(initial) {
        mutableStateOf(initial?.name ?: "YENİ GÖSTERGE")
    }
    var form by remember(initial) {
        mutableStateOf(initial?.form ?: CustomGaugeForm.ARC_RIGHT)
    }
    var typography by remember(initial) {
        mutableStateOf(initial?.typography ?: CustomGaugeTypography.TECH)
    }
    var paletteName by remember(initial) {
        mutableStateOf(initialPreset?.name)
    }
    var dayBg by remember(initial) {
        mutableStateOf(initial?.dayBgColorHex ?: defaultPreset.dayBgColorHex)
    }
    var dayFg by remember(initial) {
        mutableStateOf(initial?.dayPrimaryColorHex ?: defaultPreset.dayPrimaryColorHex)
    }
    var nightBg by remember(initial) {
        mutableStateOf(initial?.nightBgColorHex ?: defaultPreset.nightBgColorHex)
    }
    var nightFg by remember(initial) {
        mutableStateOf(initial?.nightPrimaryColorHex ?: defaultPreset.nightPrimaryColorHex)
    }
    var accent by remember(initial) {
        mutableStateOf(initial?.accentColorHex ?: defaultPreset.accentColorHex)
    }
    var secondary by remember(initial) {
        mutableStateOf(initial?.secondaryColorHex ?: defaultPreset.secondaryColorHex)
    }
    var tertiary by remember(initial) {
        mutableStateOf(initial?.tertiaryColorHex ?: defaultPreset.tertiaryColorHex)
    }
    var maxRpm by remember(initial) {
        mutableStateOf(initial?.gaugeMaxRpm ?: 13000.0)
    }
    var redlineRpm by remember(initial) {
        mutableStateOf(initial?.gaugeRedlineRpm ?: 11000.0)
    }
    var widgets by remember(initial) {
        mutableStateOf((initial?.widgets ?: DEFAULT_CUSTOM_WIDGETS).toSet())
    }
    var backdrop by remember(initial) {
        mutableStateOf(initial?.backdrop ?: CustomGaugeBackdrop.SOLID)
    }
    var bezel by remember(initial) {
        mutableStateOf(initial?.bezel ?: CustomGaugeBezel.NONE)
    }
    var tickStyle by remember(initial) {
        mutableStateOf(initial?.tickStyle ?: CustomGaugeTickStyle.MINIMAL)
    }
    var trackStyle by remember(initial) {
        mutableStateOf(initial?.trackStyle ?: CustomGaugeTrackStyle.SEGMENTED)
    }
    var needleStyle by remember(initial) {
        mutableStateOf(initial?.needleStyle ?: CustomGaugeNeedleStyle.NONE)
    }
    var redlineStyle by remember(initial) {
        mutableStateOf(initial?.redlineStyle ?: CustomGaugeRedlineStyle.SOLID)
    }
    var numberStyle by remember(initial) {
        mutableStateOf(initial?.numberStyle ?: CustomGaugeNumberStyle.SOLID)
    }
    var shiftLedShape by remember(initial) {
        mutableStateOf(initial?.shiftLedShape ?: CustomGaugeShiftLedShape.BAR)
    }
    var shiftLedCount by remember(initial) {
        mutableStateOf(initial?.shiftLedCount ?: 13)
    }
    var shiftLedStart by remember(initial) {
        mutableStateOf(initial?.shiftLedStartPercent ?: 60)
    }
    var gearPod by remember(initial) {
        mutableStateOf(initial?.gearPod ?: CustomGaugeGearPod.NONE)
    }
    var dockStyle by remember(initial) {
        mutableStateOf(initial?.dockStyle ?: CustomGaugeDockStyle.FLAT)
    }
    var dockColumns by remember(initial) {
        mutableStateOf(initial?.dockColumns ?: 0)
    }
    var glowPercent by remember(initial) {
        mutableStateOf(initial?.glowPercent ?: 40)
    }
    var fontScalePercent by remember(initial) {
        mutableStateOf(initial?.fontScalePercent ?: 100)
    }
    var showEmblem by remember(initial) {
        mutableStateOf(initial?.showEmblem ?: true)
    }
    var showClock by remember(initial) {
        mutableStateOf(initial?.showClock ?: true)
    }
    var showHeaderMeta by remember(initial) {
        mutableStateOf(initial?.showHeaderMeta ?: true)
    }
    var showSpeedUnit by remember(initial) {
        mutableStateOf(initial?.showSpeedUnit ?: true)
    }
    var showScaleNumbers by remember(initial) {
        mutableStateOf(initial?.showScaleNumbers ?: true)
    }
    var showPeakMarker by remember(initial) {
        mutableStateOf(initial?.showPeakMarker ?: true)
    }
    var dialSweepDeg by remember(initial) {
        mutableStateOf(initial?.dialSweepDeg ?: 0)
    }
    var dialRotationDeg by remember(initial) {
        mutableStateOf(initial?.dialRotationDeg ?: 0)
    }
    var dialDirection by remember(initial) {
        mutableStateOf(initial?.dialDirection ?: CustomGaugeDialDirection.CLOCKWISE)
    }
    var tickLabelStepRpm by remember(initial) {
        mutableStateOf(initial?.tickLabelStepRpm ?: 0)
    }
    var needleCap by remember(initial) {
        mutableStateOf(initial?.needleCap ?: CustomGaugeNeedleCap.NONE)
    }
    var needleWidthPercent by remember(initial) {
        mutableStateOf(initial?.needleWidthPercent ?: 100)
    }
    var trackThicknessPercent by remember(initial) {
        mutableStateOf(initial?.trackThicknessPercent ?: 100)
    }
    var accentTickEvery by remember(initial) {
        mutableStateOf(initial?.accentTickEvery ?: 0)
    }
    var backdropOpacityPercent by remember(initial) {
        mutableStateOf(initial?.backdropOpacityPercent ?: 100)
    }
    var edgeGlowPercent by remember(initial) {
        mutableStateOf(initial?.edgeGlowPercent ?: 0)
    }
    var panelEdge by remember(initial) {
        mutableStateOf(initial?.panelEdge ?: CustomGaugePanelEdge.NONE)
    }
    var unitStyle by remember(initial) {
        mutableStateOf(initial?.unitStyle ?: CustomGaugeUnitStyle.LETTERS)
    }
    var ledBrightnessPercent by remember(initial) {
        mutableStateOf(initial?.ledBrightnessPercent ?: 100)
    }
    var ledSpacingPercent by remember(initial) {
        mutableStateOf(initial?.shiftLedSpacingPercent ?: 100)
    }
    var dockDivider by remember(initial) {
        mutableStateOf(initial?.dockDivider ?: CustomGaugeDockDivider.NONE)
    }
    var dockCornerPercent by remember(initial) {
        mutableStateOf(initial?.dockCornerPercent ?: 100)
    }

    val draft = CustomGaugeConfig(
        id = sessionId,
        name = name,
        form = form,
        typography = typography,
        dayBgColorHex = dayBg,
        dayPrimaryColorHex = dayFg,
        nightBgColorHex = nightBg,
        nightPrimaryColorHex = nightFg,
        accentColorHex = accent,
        secondaryColorHex = secondary,
        tertiaryColorHex = tertiary,
        gaugeMaxRpm = maxRpm,
        gaugeRedlineRpm = redlineRpm,
        widgets = CustomGaugeWidget.entries.filter { it in widgets },
        backdrop = backdrop,
        bezel = bezel,
        tickStyle = tickStyle,
        trackStyle = trackStyle,
        needleStyle = needleStyle,
        redlineStyle = redlineStyle,
        numberStyle = numberStyle,
        shiftLedShape = shiftLedShape,
        shiftLedCount = shiftLedCount,
        shiftLedStartPercent = shiftLedStart,
        gearPod = gearPod,
        dockStyle = dockStyle,
        dockColumns = dockColumns,
        glowPercent = glowPercent,
        fontScalePercent = fontScalePercent,
        showEmblem = showEmblem,
        showClock = showClock,
        showHeaderMeta = showHeaderMeta,
        showSpeedUnit = showSpeedUnit,
        showScaleNumbers = showScaleNumbers,
        showPeakMarker = showPeakMarker,
        dialSweepDeg = dialSweepDeg,
        dialRotationDeg = dialRotationDeg,
        dialDirection = dialDirection,
        tickLabelStepRpm = tickLabelStepRpm,
        needleCap = needleCap,
        needleWidthPercent = needleWidthPercent,
        trackThicknessPercent = trackThicknessPercent,
        accentTickEvery = accentTickEvery,
        backdropOpacityPercent = backdropOpacityPercent,
        edgeGlowPercent = edgeGlowPercent,
        panelEdge = panelEdge,
        unitStyle = unitStyle,
        ledBrightnessPercent = ledBrightnessPercent,
        shiftLedSpacingPercent = ledSpacingPercent,
        dockDivider = dockDivider,
        dockCornerPercent = dockCornerPercent,
        isBuiltIn = false
    )

    /**
     * Rastgele bir tasarım üretir: tüm eksenlerden bağımsız seçim yapar, renk paletini
     * ve ölçeği de değiştirir. Amaç, kullanıcıya sıfırdan başlamadan keşfedebileceği
     * uç bir kombinasyon göstermek; hiçbir alan "varsayılan"a geri dönmez.
     */
    fun applyRandomDesign() {
        form = CustomGaugeForm.entries.random()
        typography = CustomGaugeTypography.entries.random()
        backdrop = CustomGaugeBackdrop.entries.random()
        bezel = CustomGaugeBezel.entries.random()
        tickStyle = CustomGaugeTickStyle.entries.random()
        trackStyle = CustomGaugeTrackStyle.entries.random()
        needleStyle = CustomGaugeNeedleStyle.entries.random()
        redlineStyle = CustomGaugeRedlineStyle.entries.random()
        numberStyle = CustomGaugeNumberStyle.entries.random()
        shiftLedShape = CustomGaugeShiftLedShape.entries.random()
        shiftLedCount = Random.nextInt(5, 22)
        shiftLedStart = Random.nextInt(40, 86)
        gearPod = CustomGaugeGearPod.entries.random()
        dockStyle = CustomGaugeDockStyle.entries.random()
        dockColumns = listOf(0, 2, 3, 4, 5, 6).random()
        glowPercent = Random.nextInt(0, 101)
        fontScalePercent = Random.nextInt(12, 31) * 5
        dialSweepDeg = listOf(0, 90, 120, 140, 160, 180, 200, 220, 240, 260, 280, 300, 330).random()
        dialRotationDeg = Random.nextInt(-10, 11) * 6
        dialDirection = CustomGaugeDialDirection.entries.random()
        tickLabelStepRpm = listOf(0, 500, 1000, 1500, 2000, 2500, 3000, 4000).random()
        needleCap = CustomGaugeNeedleCap.entries.random()
        needleWidthPercent = Random.nextInt(10, 51) * 5
        trackThicknessPercent = Random.nextInt(10, 45) * 5
        accentTickEvery = Random.nextInt(0, 9)
        backdropOpacityPercent = Random.nextInt(0, 11) * 10
        edgeGlowPercent = Random.nextInt(0, 11) * 10
        panelEdge = CustomGaugePanelEdge.entries.random()
        unitStyle = CustomGaugeUnitStyle.entries.random()
        ledBrightnessPercent = Random.nextInt(10, 31) * 5
        ledSpacingPercent = Random.nextInt(10, 31) * 5
        dockDivider = CustomGaugeDockDivider.entries.random()
        dockCornerPercent = Random.nextInt(0, 21) * 10

        val preset = presets.random()
        paletteName = preset.name
        dayBg = preset.dayBgColorHex
        dayFg = preset.dayPrimaryColorHex
        nightBg = preset.nightBgColorHex
        nightFg = preset.nightPrimaryColorHex
        accent = preset.accentColorHex
        secondary = preset.secondaryColorHex
        tertiary = preset.tertiaryColorHex

        val scale = listOf(
            9000.0 to 7500.0,
            11000.0 to 9500.0,
            13000.0 to 11000.0,
            14500.0 to 12500.0,
            16000.0 to 13500.0
        ).random()
        maxRpm = scale.first
        redlineRpm = scale.second

        widgets = ((CustomGaugeConfig.CORE_WIDGETS + CustomGaugeConfig.DATA_WIDGETS)
            .filter { Random.nextBoolean() } + CustomGaugeWidget.SPEED)
            .toSet()
    }

    val previewSpec = remember(draft) { draft.copy(id = "preview").toDeclarativeSpec(9_999) }
    val previewTelemetry = remember(previewSpec) {
        demoTelemetryFor(previewSpec).copy(
            fuelLevelRatio = 0.66f,
            coolantTempCelsius = 88.0,
            currentGear = 4,
            leanAngleDeg = 21.0,
            peakHoldRpm = previewSpec.gaugeRedlineRpm * 0.90,
            estimatedWheelHorsepower = 43.0,
            estimatedWheelTorqueNm = 37.0,
            longitudinalG = 0.42,
            gpsSatelliteCount = 11,
            gpsHorizontalAccuracyM = 3.5
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF080C12),
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, CcColors.border),
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initial == null) "KENDİ GÖSTERGENİ TASARLA" else "GÖSTERGEYİ DÜZENLE",
                            color = CcColors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "${CustomGaugeForm.entries.size} YAPI · ${presets.size} PALET · " +
                                "${CustomGaugeConfig.CORE_WIDGETS.size + CustomGaugeConfig.DATA_WIDGETS.size} BİLEŞEN · 28 EFEKT EKSENİ",
                            color = CcColors.green.copy(alpha = 0.85f),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("KAPAT", color = CcColors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Yatay ekranda (uygulamanın tek yönü) seçenekler solda, canlı önizleme
                // sağda durur. Tek sütunlu düzende 196dp önizleme, seçenek listesine
                // yalnızca ~30dp kaydırma alanı bırakıyordu; bu iki sütun bunu çözer.
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                Column(
                    modifier = Modifier
                        .weight(1.06f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BuilderSection("01", "GÖSTERGE ADI") {
                        CcTextField(
                            value = name,
                            onValueChange = { name = it.take(28) },
                            placeholder = "Örn: NEBULA 9000",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    BuilderSection("02", "YAPI · FORMAN") {
                        // Dörtlü sıralar iki sütunlu düzende tam sığar; altılı sıralarda
                        // son chip sütun kenarında kırpılıyordu.
                        ChipRows(
                            items = CustomGaugeForm.entries.map { it to it.shortLabel },
                            isSelected = { it == form },
                            onSelect = { form = it },
                            accent = CcColors.green,
                            perRow = 4
                        )
                    }

                    BuilderSection("03", "TİPOGRAFİ") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomGaugeTypography.entries.forEach { t ->
                                CcChip(
                                    text = t.shortLabel,
                                    selected = typography == t,
                                    onClick = { typography = t },
                                    accent = CcColors.cyan
                                )
                            }
                        }
                    }

                    BuilderSection("04", "PALET") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { preset ->
                                val selected = paletteName == preset.name
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            paletteName = preset.name
                                            dayBg = preset.dayBgColorHex
                                            dayFg = preset.dayPrimaryColorHex
                                            nightBg = preset.nightBgColorHex
                                            nightFg = preset.nightPrimaryColorHex
                                            accent = preset.accentColorHex
                                            secondary = preset.secondaryColorHex
                                            tertiary = preset.tertiaryColorHex
                                        }
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.dayBgColorHex))
                                            .border(
                                                if (selected) 3.dp else 1.dp,
                                                if (selected) Color(preset.accentColorHex) else CcColors.border,
                                                CircleShape
                                            )
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(preset.accentColorHex))
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = preset.name,
                                        color = if (selected) CcColors.text else CcColors.muted,
                                        fontSize = 8.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    BuilderSection("05", "DEVİR ÖLÇEĞİ") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                9000.0 to 7500.0,
                                11000.0 to 9500.0,
                                13000.0 to 11000.0,
                                14500.0 to 12500.0,
                                16000.0 to 13500.0
                            ).forEach { (max, red) ->
                                val selected = maxRpm == max && redlineRpm == red
                                CcChip(
                                    text = "${(max / 1000).toInt()}K / ${(red / 1000).toInt()}K",
                                    selected = selected,
                                    onClick = { maxRpm = max; redlineRpm = red },
                                    accent = CcColors.orange
                                )
                            }
                        }
                    }

                    BuilderSection("06", "ÇEKİRDEK BİLEŞENLER") {
                        ChipRows(
                            items = CustomGaugeConfig.CORE_WIDGETS.map { it to it.label },
                            isSelected = { it in widgets },
                            onSelect = { widget -> widgets = widgets.toggle(widget) },
                            accent = CcColors.cyan,
                            perRow = 4
                        )
                    }

                    BuilderSection("07", "VERİ BİLEŞENLERİ") {
                        ChipRows(
                            items = CustomGaugeConfig.DATA_WIDGETS.map { it to it.label },
                            isSelected = { it in widgets },
                            onSelect = { widget -> widgets = widgets.toggle(widget) },
                            accent = CcColors.gold,
                            perRow = 6
                        )
                    }

                    BuilderSection("08", "STİL PAKETİ · SÜRPRİZ") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            builderStylePackages.forEach { pkg ->
                                val selected = backdrop == pkg.backdrop &&
                                    bezel == pkg.bezel &&
                                    tickStyle == pkg.tickStyle &&
                                    trackStyle == pkg.trackStyle &&
                                    needleStyle == pkg.needleStyle &&
                                    redlineStyle == pkg.redlineStyle &&
                                    numberStyle == pkg.numberStyle &&
                                    gearPod == pkg.gearPod &&
                                    dockStyle == pkg.dockStyle
                                CcChip(
                                    text = pkg.name,
                                    selected = selected,
                                    onClick = {
                                        backdrop = pkg.backdrop
                                        bezel = pkg.bezel
                                        tickStyle = pkg.tickStyle
                                        trackStyle = pkg.trackStyle
                                        needleStyle = pkg.needleStyle
                                        redlineStyle = pkg.redlineStyle
                                        numberStyle = pkg.numberStyle
                                        shiftLedShape = pkg.shiftLedShape
                                        shiftLedCount = pkg.shiftLedCount
                                        shiftLedStart = pkg.shiftLedStart
                                        gearPod = pkg.gearPod
                                        dockStyle = pkg.dockStyle
                                        dockColumns = pkg.dockColumns
                                        glowPercent = pkg.glowPercent
                                        fontScalePercent = pkg.fontScalePercent
                                    },
                                    accent = CcColors.gold
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { applyRandomDesign() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CcColors.cyan,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("SÜRPRİZ TASARLA", fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "≈ ${CustomGaugeCatalog.variationSpaceLabel()} kombinasyon",
                                color = CcColors.muted,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    BuilderSection("09", "DOKU · ÇERÇEVE") {
                        BuilderChoiceGroup(
                            title = "ARKA PLAN DOKUSU",
                            items = CustomGaugeBackdrop.entries.map { it to it.shortLabel },
                            isSelected = { it == backdrop },
                            onSelect = { backdrop = it },
                            accent = CcColors.cyan,
                            perRow = 5
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "PANEL ÇERÇEVESİ",
                            items = CustomGaugeBezel.entries.map { it to it.shortLabel },
                            isSelected = { it == bezel },
                            onSelect = { bezel = it },
                            accent = CcColors.cyan,
                            perRow = 4
                        )
                    }

                    BuilderSection("10", "ÖLÇEK · BAND · İBRE") {
                        BuilderChoiceGroup(
                            title = "ÇENTİK STİLİ",
                            items = CustomGaugeTickStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == tickStyle },
                            onSelect = { tickStyle = it },
                            accent = CcColors.orange,
                            perRow = 6
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "DEVİR BANDI",
                            items = CustomGaugeTrackStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == trackStyle },
                            onSelect = { trackStyle = it },
                            accent = CcColors.orange,
                            perRow = 5
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "İBRE / UÇ",
                            items = CustomGaugeNeedleStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == needleStyle },
                            onSelect = { needleStyle = it },
                            accent = CcColors.orange,
                            perRow = 5
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "KIRMIZI BÖLGE",
                            items = CustomGaugeRedlineStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == redlineStyle },
                            onSelect = { redlineStyle = it },
                            accent = CcColors.red,
                            perRow = 4
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "RAKAM STİLİ",
                            items = CustomGaugeNumberStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == numberStyle },
                            onSelect = { numberStyle = it },
                            accent = CcColors.red,
                            perRow = 4
                        )
                    }

                    BuilderSection("11", "TİPOGRAFİ ÖLÇEĞİ · PARLAKLIK") {
                        CcSliderRow(
                            title = "YAZI ÖLÇEĞİ",
                            valueLabel = "${fontScalePercent}%",
                            value = fontScalePercent.toFloat(),
                            range = 60f..150f,
                            onChange = { fontScalePercent = it.roundToInt() }
                        )
                        Spacer(Modifier.height(6.dp))
                        CcSliderRow(
                            title = "PARLAKLIK / GLOW",
                            valueLabel = "${glowPercent}%",
                            value = glowPercent.toFloat(),
                            range = 0f..100f,
                            onChange = { glowPercent = it.roundToInt() }
                        )
                    }

                    BuilderSection("12", "SHIFT LED") {
                        BuilderChoiceGroup(
                            title = "LED GEOMETRİSİ",
                            items = CustomGaugeShiftLedShape.entries.map { it to it.shortLabel },
                            isSelected = { it == shiftLedShape },
                            onSelect = { shiftLedShape = it },
                            accent = CcColors.green,
                            perRow = 5
                        )
                        Spacer(Modifier.height(8.dp))
                        CcSliderRow(
                            title = "LED SAYISI",
                            valueLabel = "$shiftLedCount",
                            value = shiftLedCount.toFloat(),
                            range = 5f..21f,
                            onChange = { shiftLedCount = it.roundToInt().coerceIn(5, 21) }
                        )
                        Spacer(Modifier.height(6.dp))
                        CcSliderRow(
                            title = "İLK LED EŞİĞİ",
                            valueLabel = "${shiftLedStart}%",
                            value = shiftLedStart.toFloat(),
                            range = 40f..85f,
                            onChange = { shiftLedStart = it.roundToInt().coerceIn(40, 85) }
                        )
                    }

                    BuilderSection("13", "VİTES PODU · ALT PANEL") {
                        BuilderChoiceGroup(
                            title = "VİTES ROZETİ",
                            items = CustomGaugeGearPod.entries.map { it to it.shortLabel },
                            isSelected = { it == gearPod },
                            onSelect = { gearPod = it },
                            accent = CcColors.cyan,
                            perRow = 5
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "VERİ KARTI STİLİ",
                            items = CustomGaugeDockStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == dockStyle },
                            onSelect = { dockStyle = it },
                            accent = CcColors.cyan,
                            perRow = 5
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderChoiceGroup(
                            title = "KART KOLONU",
                            items = listOf(0, 2, 3, 4, 5, 6).map {
                                it to if (it == 0) "OTO" else it.toString()
                            },
                            isSelected = { it == dockColumns },
                            onSelect = { dockColumns = it },
                            accent = CcColors.cyan,
                            perRow = 6
                        )
                    }

                    BuilderSection("14", "GÖRÜNÜM ANAHTARLARI") {
                        val viewLabels = listOf(
                            "AMBLEM",
                            "SAAT",
                            "BAŞLIK METNİ",
                            "HIZ BİRİMİ",
                            "ÖLÇEK RAKAMLARI",
                            "PEAK İŞARETİ"
                        )
                        ChipRows(
                            items = viewLabels.mapIndexed { index, labelText -> index to labelText },
                            isSelected = { index ->
                                when (index) {
                                    0 -> showEmblem
                                    1 -> showClock
                                    2 -> showHeaderMeta
                                    3 -> showSpeedUnit
                                    4 -> showScaleNumbers
                                    else -> showPeakMarker
                                }
                            },
                            onSelect = { index ->
                                when (index) {
                                    0 -> showEmblem = !showEmblem
                                    1 -> showClock = !showClock
                                    2 -> showHeaderMeta = !showHeaderMeta
                                    3 -> showSpeedUnit = !showSpeedUnit
                                    4 -> showScaleNumbers = !showScaleNumbers
                                    else -> showPeakMarker = !showPeakMarker
                                }
                            },
                            accent = CcColors.gold,
                            perRow = 3
                        )
                    }

                    BuilderSection("15", "RENK LABORATUVARI") {
                        Text(
                            text = "Her paletin 3 aksan rengi vardır. Kanalları ayrı ayrı karıştır veya hex kodu doğrudan yaz.",
                            color = CcColors.muted.copy(alpha = 0.8f),
                            fontSize = 9.sp,
                            lineHeight = 13.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        BuilderColorRow(
                            label = "AKSAN",
                            value = accent,
                            swatches = presets.map { it.accentColorHex },
                            onChange = { accent = it }
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderColorRow(
                            label = "İKİNCİL",
                            value = secondary,
                            swatches = presets.map { it.secondaryColorHex },
                            onChange = { secondary = it }
                        )
                        Spacer(Modifier.height(8.dp))
                        BuilderColorRow(
                            label = "ÜÇÜNCÜ",
                            value = tertiary,
                            swatches = presets.map { it.tertiaryColorHex },
                            onChange = { tertiary = it }
                        )
                    }

                    BuilderSection("16", "ÖLÇEK GEOMETRİSİ · YÖN") {
                        BuilderChoiceGroup(
                            title = "YAY GENİŞLİĞİ",
                            items = listOf(0, 90, 130, 170, 200, 236, 270, 300, 330).map {
                                it to if (it == 0) "OTO" else "$it°"
                            },
                            isSelected = { it == dialSweepDeg },
                            onSelect = { dialSweepDeg = it },
                            accent = CcColors.orange,
                            perRow = 5
                        )
                        Spacer(Modifier.height(6.dp))
                        CcSliderRow(
                            title = "ÖLÇEK DÖNÜŞÜ",
                            valueLabel = if (dialRotationDeg == 0) "0°" else "${dialRotationDeg}°",
                            value = dialRotationDeg.toFloat(),
                            range = -60f..60f,
                            onChange = { dialRotationDeg = it.roundToInt() }
                        )
                        Spacer(Modifier.height(6.dp))
                        BuilderChoiceGroup(
                            title = "DÖNÜŞ YÖNÜ",
                            items = CustomGaugeDialDirection.entries.map { it to it.shortLabel },
                            isSelected = { it == dialDirection },
                            onSelect = { dialDirection = it },
                            accent = CcColors.orange,
                            perRow = 2
                        )
                        Spacer(Modifier.height(6.dp))
                        BuilderChoiceGroup(
                            title = "RAKAM ETİKET ADIMI",
                            items = listOf(0, 500, 1000, 1500, 2000, 2500, 3000, 4000).map {
                                it to when {
                                    it == 0 -> "OTO"
                                    it >= 1000 -> "${it / 1000}K"
                                    else -> "$it"
                                }
                            },
                            isSelected = { it == tickLabelStepRpm },
                            onSelect = { tickLabelStepRpm = it },
                            accent = CcColors.orange,
                            perRow = 4
                        )
                    }

                    BuilderSection("17", "İBRE FİZİĞİ · KÖK SÜSÜ") {
                        BuilderChoiceGroup(
                            title = "İBRE KÖKÜ",
                            items = CustomGaugeNeedleCap.entries.map { it to it.shortLabel },
                            isSelected = { it == needleCap },
                            onSelect = { needleCap = it },
                            accent = CcColors.red,
                            perRow = 5
                        )
                        Spacer(Modifier.height(6.dp))
                        CcSliderRow(
                            title = "İBRE KALINLIĞI",
                            valueLabel = "${needleWidthPercent}%",
                            value = needleWidthPercent.toFloat(),
                            range = 50f..250f,
                            onChange = { needleWidthPercent = (it / 5f).roundToInt() * 5 }
                        )
                    }

                    BuilderSection("18", "BAND KALINLIĞI · ÇENTİK VURGUSU") {
                        CcSliderRow(
                            title = "DEVİR BANDI KALINLIĞI",
                            valueLabel = "${trackThicknessPercent}%",
                            value = trackThicknessPercent.toFloat(),
                            range = 50f..220f,
                            onChange = { trackThicknessPercent = (it / 5f).roundToInt() * 5 }
                        )
                        Spacer(Modifier.height(6.dp))
                        BuilderChoiceGroup(
                            title = "VURGULU ÇENTİK",
                            items = listOf(0, 2, 3, 4, 5, 6, 8, 12).map {
                                it to if (it == 0) "KAPALI" else "1/$it"
                            },
                            isSelected = { it == accentTickEvery },
                            onSelect = { accentTickEvery = it },
                            accent = CcColors.orange,
                            perRow = 4
                        )
                    }

                    BuilderSection("19", "DERİNLİK · KENAR IŞIĞI") {
                        CcSliderRow(
                            title = "DOKU OPAKLIK",
                            valueLabel = "${backdropOpacityPercent}%",
                            value = backdropOpacityPercent.toFloat(),
                            range = 0f..100f,
                            onChange = { backdropOpacityPercent = it.roundToInt() }
                        )
                        Spacer(Modifier.height(6.dp))
                        CcSliderRow(
                            title = "KENAR IŞIĞI",
                            valueLabel = "${edgeGlowPercent}%",
                            value = edgeGlowPercent.toFloat(),
                            range = 0f..100f,
                            onChange = { edgeGlowPercent = it.roundToInt() }
                        )
                        Spacer(Modifier.height(6.dp))
                        BuilderChoiceGroup(
                            title = "PANEL KENAR ÇİZGİSİ",
                            items = CustomGaugePanelEdge.entries.map { it to it.shortLabel },
                            isSelected = { it == panelEdge },
                            onSelect = { panelEdge = it },
                            accent = CcColors.cyan,
                            perRow = 4
                        )
                    }

                    BuilderSection("20", "HIZ BİRİMİ TİPOGRAFİSİ") {
                        BuilderChoiceGroup(
                            title = "BİRİM YAZIMI",
                            items = CustomGaugeUnitStyle.entries.map { it to it.shortLabel },
                            isSelected = { it == unitStyle },
                            onSelect = { unitStyle = it },
                            accent = CcColors.gold,
                            perRow = 5
                        )
                    }

                    BuilderSection("21", "SHIFT LED PARLAKLIĞI · ARALIĞI") {
                        CcSliderRow(
                            title = "LED PARLAKLIĞI",
                            valueLabel = "${ledBrightnessPercent}%",
                            value = ledBrightnessPercent.toFloat(),
                            range = 50f..150f,
                            onChange = { ledBrightnessPercent = (it / 5f).roundToInt() * 5 }
                        )
                        Spacer(Modifier.height(6.dp))
                        CcSliderRow(
                            title = "LED ARALIĞI",
                            valueLabel = "${ledSpacingPercent}%",
                            value = ledSpacingPercent.toFloat(),
                            range = 50f..150f,
                            onChange = { ledSpacingPercent = (it / 5f).roundToInt() * 5 }
                        )
                    }

                    BuilderSection("22", "VERİ KARTI KÖŞESİ · AYIRICI") {
                        CcSliderRow(
                            title = "KART KÖŞE YARIÇAPI",
                            valueLabel = "${dockCornerPercent}%",
                            value = dockCornerPercent.toFloat(),
                            range = 0f..200f,
                            onChange = { dockCornerPercent = (it / 10f).roundToInt() * 10 }
                        )
                        Spacer(Modifier.height(6.dp))
                        BuilderChoiceGroup(
                            title = "KART AYIRICI",
                            items = CustomGaugeDockDivider.entries.map { it to it.shortLabel },
                            isSelected = { it == dockDivider },
                            onSelect = { dockDivider = it },
                            accent = CcColors.cyan,
                            perRow = 4
                        )
                    }

                    Text(
                        text = "Hazır gelen 8 CUSTOM örnek ve 307 OEM kadran silinemez. Yalnızca kendi kaydettiğin tasarımlar galeriden silinebilir.",
                        color = CcColors.muted.copy(alpha = 0.75f),
                        fontSize = 9.sp,
                        lineHeight = 13.sp
                    )
                }

                    Column(
                        modifier = Modifier
                            .weight(0.94f)
                            .fillMaxHeight()
                            .padding(top = 2.dp, end = 16.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2.15f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black)
                                .border(1.dp, CcColors.border, RoundedCornerShape(14.dp))
                        ) {
                            OemClusterCanvasRenderer(
                                spec = previewSpec,
                                subModeIndex = 0,
                                telemetry = previewTelemetry,
                                rpmScalingMode = com.oemcluster.pro.domain.RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE,
                                wheelieDisplayMode = com.oemcluster.pro.domain.WheelieGaugeDisplayMode.HIDDEN_OEM_PURE,
                                useMph = false,
                                useFahrenheit = false,
                                clock24h = true,
                                fuelUnitCode = "l100km",
                                chromaKeyGreenScreen = false,
                                oledPixelShiftOffset = Offset.Zero,
                                language = AppLanguage.TR,
                                tripKm = 148.4,
                                odometerKm = 12_480.0,
                                sessionKm = 63.2,
                                tripBKm = 402.7,
                                showStatusRail = true,
                                activeBike = null,
                                best0to60Sec = 2.71,
                                best0to100Sec = 4.42,
                                peakSpeedKmh = 214.0,
                                peakLeanLeftDeg = 41.0,
                                peakLeanRightDeg = 46.0,
                                avgSpeedKmh = 71.0,
                                rideTimeSeconds = 3_320.0,
                                gpsHudEnabled = true,
                                gpsState = com.oemcluster.pro.domain.GpsSpeedUiState(
                                    hasFix = true,
                                    bearingDeg = 42.0,
                                    satelliteCount = 11,
                                    horizontalAccuracyM = 3.5
                                ),
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = "CANLI ÖNİZLEME",
                            color = CcColors.green.copy(alpha = 0.9f),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = "${form.shortLabel}  ·  ${typography.shortLabel}  ·  ${backdrop.shortLabel}  ·  ${bezel.shortLabel}",
                            color = CcColors.text,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${(maxRpm / 1000).toInt()}K / ${(redlineRpm / 1000).toInt()}K  ·  ${widgets.size} bileşen seçili",
                            color = CcColors.muted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Yerleşim, gerçek kadranla aynı oranda (2.15:1) çizilir.",
                            color = CcColors.muted.copy(alpha = 0.7f),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${widgets.size} BİLEŞEN SEÇİLİ",
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text("VAZGEÇ", color = CcColors.muted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { onSave(draft) },
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CcColors.green,
                            contentColor = Color.Black,
                            disabledContainerColor = CcColors.panel2,
                            disabledContentColor = CcColors.muted
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (initial == null) "KAYDET VE SEÇ" else "GÜNCELLE",
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BuilderSection(
    index: String,
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = index,
                color = CcColors.green,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = CcColors.text,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(CcColors.border)
            )
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

/**
 * Seçenekleri satırlara böler; her satır yatay kaydırılabilir, böylece dar telefonda
 * bile tüm bileşenler tek elle erişilebilir kalır.
 */
@Composable
private fun <T> ChipRows(
    items: List<Pair<T, String>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    accent: Color,
    perRow: Int = 6
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(perRow).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { (value, label) ->
                    CcChip(
                        text = label,
                        selected = isSelected(value),
                        onClick = { onSelect(value) },
                        accent = accent
                    )
                }
            }
        }
    }
}

private fun Set<CustomGaugeWidget>.toggle(widget: CustomGaugeWidget): Set<CustomGaugeWidget> =
    if (contains(widget)) this - widget else this + widget

/**
 * Başlıklı seçenek grubu: küçük etiket + kaydırılabilir chip satırları.
 * Atölyedeki tüm çoklu seçim eksenleri bu tek bileşeni kullanır.
 */
@Composable
private fun <T> BuilderChoiceGroup(
    title: String,
    items: List<Pair<T, String>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    accent: Color,
    perRow: Int = 5
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = CcColors.muted.copy(alpha = 0.9f),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp
        )
        ChipRows(
            items = items,
            isSelected = isSelected,
            onSelect = onSelect,
            accent = accent,
            perRow = perRow
        )
    }
}

/**
 * Tek bir renk kanalı: mevcut renk önizlemesi, 16 paletin aynı kanalından gelen
 * hazır renkler ve serbest hex girişi. Palet değişse bile kanal bağımsız kalır.
 */
@Composable
private fun BuilderColorRow(
    label: String,
    value: Long,
    swatches: List<Long>,
    onChange: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(value))
                    .border(1.dp, CcColors.border, CircleShape)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                color = CcColors.muted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            swatches.distinct().forEach { hex ->
                val selected = hex == value
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) Color.White else CcColors.border,
                            shape = CircleShape
                        )
                        .clickable { onChange(hex) }
                )
            }
        }
        HexColorField(value = value, onChange = onChange)
    }
}

/** Serbest renk girişi: "#RRGGBB" veya "#AARRGGBB" kabul eder, geçersizde beklemede kalır. */
@Composable
private fun HexColorField(
    value: Long,
    onChange: (Long) -> Unit
) {
    var text by remember(value) { mutableStateOf(formatArgbHex(value)) }
    CcTextField(
        value = text,
        onValueChange = { input ->
            val cleaned = input.uppercase().filter { it.isDigit() || it in 'A'..'F' || it == '#' }.take(9)
            text = cleaned
            parseArgbHex(cleaned)?.let(onChange)
        },
        placeholder = "#AARRGGBB",
        modifier = Modifier.fillMaxWidth()
    )
}

private fun formatArgbHex(value: Long): String = "#" + value.toUInt().toString(16).uppercase().padStart(8, '0')

private fun parseArgbHex(input: String): Long? {
    val raw = input.removePrefix("#")
    if (raw.length != 6 && raw.length != 8) return null
    val parsed = raw.toLongOrNull(16) ?: return null
    return if (raw.length == 6) 0xFF000000L or parsed else parsed
}

/** Atölyenin tek dokunuşla uyguladığı hazır efekt kombinasyonu. */
private data class BuilderStylePackage(
    val name: String,
    val backdrop: CustomGaugeBackdrop,
    val bezel: CustomGaugeBezel,
    val tickStyle: CustomGaugeTickStyle,
    val trackStyle: CustomGaugeTrackStyle,
    val needleStyle: CustomGaugeNeedleStyle,
    val redlineStyle: CustomGaugeRedlineStyle,
    val numberStyle: CustomGaugeNumberStyle,
    val shiftLedShape: CustomGaugeShiftLedShape,
    val shiftLedCount: Int,
    val shiftLedStart: Int,
    val gearPod: CustomGaugeGearPod,
    val dockStyle: CustomGaugeDockStyle,
    val dockColumns: Int,
    val glowPercent: Int,
    val fontScalePercent: Int
)

/**
 * Stil paketleri; her biri farklı bir kadran ailesini temsil eder. Form, tipografi ve
 * renk bilinçli olarak dışarıda bırakılmıştır: kullanıcı paketi yapısını bozmadan uygular.
 */
private val builderStylePackages: List<BuilderStylePackage> = listOf(
    BuilderStylePackage(
        "TFT RACE", CustomGaugeBackdrop.VIGNETTE, CustomGaugeBezel.CORNER_BRACKETS,
        CustomGaugeTickStyle.MAJOR_MINOR, CustomGaugeTrackStyle.SEGMENTED,
        CustomGaugeNeedleStyle.GLOW_DOT, CustomGaugeRedlineStyle.GLOW,
        CustomGaugeNumberStyle.SOLID, CustomGaugeShiftLedShape.DIAMOND,
        15, 58, CustomGaugeGearPod.HEX, CustomGaugeDockStyle.FLAT, 4, 75, 104
    ),
    BuilderStylePackage(
        "ANALOG KLASİK", CustomGaugeBackdrop.SOLID, CustomGaugeBezel.DOUBLE_LINE,
        CustomGaugeTickStyle.DOTTED, CustomGaugeTrackStyle.SOLID,
        CustomGaugeNeedleStyle.TAPERED, CustomGaugeRedlineStyle.SOLID,
        CustomGaugeNumberStyle.DUAL_SHADOW, CustomGaugeShiftLedShape.ROUND,
        9, 70, CustomGaugeGearPod.NONE, CustomGaugeDockStyle.UNDERLINE, 0, 30, 110
    ),
    BuilderStylePackage(
        "RALLY", CustomGaugeBackdrop.HEX_MESH, CustomGaugeBezel.TICK_RING,
        CustomGaugeTickStyle.CHEVRON, CustomGaugeTrackStyle.BLOCK,
        CustomGaugeNeedleStyle.THIN, CustomGaugeRedlineStyle.DASHED,
        CustomGaugeNumberStyle.SOLID, CustomGaugeShiftLedShape.SQUARE,
        11, 55, CustomGaugeGearPod.ROUND, CustomGaugeDockStyle.CHAMFER, 4, 50, 100
    ),
    BuilderStylePackage(
        "LCD MATRIX", CustomGaugeBackdrop.SCANLINES, CustomGaugeBezel.PIXEL_BORDER,
        CustomGaugeTickStyle.PIXEL, CustomGaugeTrackStyle.HATCHED,
        CustomGaugeNeedleStyle.NONE, CustomGaugeRedlineStyle.GLOW,
        CustomGaugeNumberStyle.GLOW, CustomGaugeShiftLedShape.BAR,
        19, 60, CustomGaugeGearPod.HEX, CustomGaugeDockStyle.GHOST, 6, 85, 100
    ),
    BuilderStylePackage(
        "NEON STREET", CustomGaugeBackdrop.GRADIENT, CustomGaugeBezel.THIN_LINE,
        CustomGaugeTickStyle.DOTTED, CustomGaugeTrackStyle.SEGMENTED,
        CustomGaugeNeedleStyle.WEDGE, CustomGaugeRedlineStyle.ZEBRA,
        CustomGaugeNumberStyle.GLOW, CustomGaugeShiftLedShape.CHEVRON,
        13, 62, CustomGaugeGearPod.SQUARE, CustomGaugeDockStyle.PILL, 3, 90, 98
    ),
    BuilderStylePackage(
        "STEALTH", CustomGaugeBackdrop.BRUSHED_METAL, CustomGaugeBezel.THIN_LINE,
        CustomGaugeTickStyle.MINIMAL, CustomGaugeTrackStyle.SOLID,
        CustomGaugeNeedleStyle.TAPERED, CustomGaugeRedlineStyle.SOLID,
        CustomGaugeNumberStyle.OUTLINE, CustomGaugeShiftLedShape.ROUND,
        7, 65, CustomGaugeGearPod.NONE, CustomGaugeDockStyle.FLAT, 5, 15, 95
    )
)
