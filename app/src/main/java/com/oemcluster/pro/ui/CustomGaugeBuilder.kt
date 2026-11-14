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
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeTypography
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.DEFAULT_CUSTOM_WIDGETS
import com.oemcluster.pro.catalog.label
import com.oemcluster.pro.catalog.shortLabel
import com.oemcluster.pro.catalog.toDeclarativeSpec
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer

/**
 * "KENDİ GÖSTERGENİ TASARLA" atölyesi.
 *
 * Solda/üstte canlı önizleme; altında yapı, tipografi, palet, devir ölçeği ve bileşen
 * seçimleri. Kaydedilen tanım yalnızca kullanıcı listesine girer; hazır gelen 5 CUSTOM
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
    var maxRpm by remember(initial) {
        mutableStateOf(initial?.gaugeMaxRpm ?: 13000.0)
    }
    var redlineRpm by remember(initial) {
        mutableStateOf(initial?.gaugeRedlineRpm ?: 11000.0)
    }
    var widgets by remember(initial) {
        mutableStateOf((initial?.widgets ?: DEFAULT_CUSTOM_WIDGETS).toSet())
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
        gaugeMaxRpm = maxRpm,
        gaugeRedlineRpm = redlineRpm,
        widgets = CustomGaugeWidget.entries.filter { it in widgets },
        isBuiltIn = false
    )

    val previewSpec = remember(draft) { draft.copy(id = "preview").toDeclarativeSpec(9_999) }
    val previewTelemetry = remember(previewSpec) {
        demoTelemetryFor(previewSpec).copy(
            fuelLevelRatio = 0.66f,
            coolantTempCelsius = 88.0,
            currentGear = 4,
            leanAngleDeg = 21.0,
            peakHoldRpm = previewSpec.gaugeRedlineRpm * 0.90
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
                            text = "12 YAPI · 8 PALET · 16 BİLEŞEN · CANLI ÖNİZLEME",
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

                    Text(
                        text = "Hazır gelen 5 CUSTOM örnek ve 307 OEM kadran silinemez. Yalnızca kendi kaydettiğin tasarımlar galeriden silinebilir.",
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
                            text = "${form.shortLabel}  ·  ${typography.shortLabel}  ·  ${(maxRpm / 1000).toInt()}K / ${(redlineRpm / 1000).toInt()}K",
                            color = CcColors.text,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${widgets.size} bileşen seçili",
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
