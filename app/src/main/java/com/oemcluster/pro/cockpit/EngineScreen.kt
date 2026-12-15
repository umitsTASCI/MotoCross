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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.data.BikePresetCatalog

private data class TirePreset(
    val label: String,
    val widthMm: Double,
    val aspectPercent: Double,
    val rimInch: Double,
)

/**
 * MOTOR ekranı (M3 Step 2): dişli/lastik "what-if" hesaplayıcısı.
 *
 * Tüm matematik Rust `EngineCalc` köprüsünde; bu ekran yalnızca
 * eldiven dostu stepper kontrolleri ve sonuç tablosunu çizer. Stok
 * değerler seçili motor profilinden gelir.
 */
@Composable
fun EngineScreen() {
    val palette = CockpitTokens.palette()
    val profile = remember {
        BikePresetCatalog.all.firstOrNull {
            it.gearRatios.size >= 5 && it.frontSprocketTeeth > 0
        }
    }
    val stockFront = profile?.frontSprocketTeeth ?: 13
    val stockRear = profile?.rearSprocketTeeth ?: 45
    val primary = profile?.primaryReductionRatio ?: 2.0
    val redline = profile?.redlineRpm ?: 11000.0
    val ratios = profile?.gearRatios ?: listOf(2.923, 2.062, 1.545, 1.3, 1.15, 1.045)
    val squish = profile?.rearTire?.staticSquishFactor ?: 0.972
    val stockTire = profile?.rearTire
    val tirePresets = remember(stockTire) {
        val stock = TirePreset(
            label = stockTire?.let { "${it.widthMm.toInt()}/${it.aspectRatioPercent.toInt()}-${it.rimDiameterInch.toInt()} STOK" }
                ?: "150/60-17 STOK",
            widthMm = stockTire?.widthMm ?: 150.0,
            aspectPercent = stockTire?.aspectRatioPercent ?: 60.0,
            rimInch = stockTire?.rimDiameterInch ?: 17.0
        )
        listOf(
            stock,
            TirePreset("140/70-17", 140.0, 70.0, 17.0),
            TirePreset("150/60-17", 150.0, 60.0, 17.0),
            TirePreset("160/60-17", 160.0, 60.0, 17.0),
            TirePreset("180/55-17", 180.0, 55.0, 17.0),
        )
    }

    var front by remember { mutableIntStateOf(stockFront) }
    var rear by remember { mutableIntStateOf(stockRear) }
    var tireIndex by remember { mutableIntStateOf(0) }
    val tire = tirePresets[tireIndex]

    val result = remember(front, rear, tireIndex) {
        EngineCalc.compute(
            front = front,
            rear = rear,
            primary = primary,
            redline = redline,
            gearRatios = ratios,
            tireWidthMm = tire.widthMm,
            tireAspect = tire.aspectPercent,
            rimInch = tire.rimInch,
            squish = squish,
            stockFront = stockFront,
            stockRear = stockRear,
        )
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Controls column.
        Column(
            modifier = Modifier
                .width(330.dp)
                .fillMaxHeight()
                .background(palette.panel)
                .padding(CockpitTokens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("MOTOR", style = CockpitTokens.stripLabel, color = palette.ink)
            Text(
                text = profile?.let { "${it.brand} ${it.modelName}" } ?: "STOK PROFİL",
                style = CockpitTokens.body,
                color = palette.dimInk
            )
            StepperCard(
                label = "ÖN DİŞLİ",
                value = "${front}T",
                onMinus = { if (front > 10) front-- },
                onPlus = { if (front < 20) front++ },
                palette = palette
            )
            StepperCard(
                label = "ARKA DİŞLİ",
                value = "${rear}T",
                onMinus = { if (rear > 30) rear-- },
                onPlus = { if (rear < 60) rear++ },
                palette = palette
            )
            Text("LASTİK (ARKA)", style = CockpitTokens.sideLabel, color = palette.dimInk)
            tirePresets.forEachIndexed { index, preset ->
                val selected = index == tireIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CockpitTokens.minTouchTarget)
                        .background(if (selected) palette.accent.copy(alpha = 0.18f) else palette.bg)
                        .border(
                            1.dp,
                            if (selected) palette.accent else palette.line,
                            RoundedCornerShape(CockpitTokens.sharpCorner)
                        )
                        .clickable { tireIndex = index }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = preset.label,
                        style = CockpitTokens.sideValue,
                        color = if (selected) palette.accent else palette.ink
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Bakla farkı yaklaşık değerdir; merkez mesafesi ayarı gerekir.",
                style = CockpitTokens.body,
                color = palette.dimInk
            )
        }

        // Results column.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(CockpitTokens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (result == null) {
                Text(
                    text = "Hesap köprüsü yüklenemedi",
                    style = CockpitTokens.navDistance,
                    color = palette.red
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "%.1f".format(result.topSpeedKmh),
                        style = CockpitTokens.speedHero,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "km/h son hız",
                        style = CockpitTokens.navManeuver,
                        color = palette.dimInk
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    val delta = result.topSpeedDeltaPct
                    Text(
                        text = (if (delta >= 0) "+" else "") + "%.1f%%".format(delta),
                        style = CockpitTokens.navDistance,
                        color = if (delta >= 0) palette.green else palette.red
                    )
                }
                result.speedsKmh.forEachIndexed { index, kmh ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "V${index + 1}",
                            style = CockpitTokens.sideLabel,
                            color = palette.dimInk
                        )
                        Text(
                            text = "%.1f".format(kmh),
                            style = CockpitTokens.sideValue,
                            color = palette.ink,
                            textAlign = TextAlign.End
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricBox(
                        label = "TEKERLEK TORKU Δ",
                        value = (if (result.torqueDeltaPct >= 0) "+" else "") +
                            "%.1f%%".format(result.torqueDeltaPct),
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        label = "SEYİR 100 km/h",
                        value = "${result.cruise100Rpm} rpm",
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricBox(
                        label = "SEYİR 120 km/h",
                        value = "${result.cruise120Rpm} rpm",
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                    MetricBox(
                        label = "ZİNCİR BAKLA Δ",
                        value = (if (result.chainLinksDelta > 0) "+" else "") +
                            "%.1f".format(result.chainLinksDelta),
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperCard(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    palette: CockpitTokens.Palette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = CockpitTokens.sideLabel, color = palette.dimInk)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StepButton("−", palette, onMinus)
            Text(text = value, style = CockpitTokens.sideValue, color = palette.ink)
            StepButton("+", palette, onPlus)
        }
    }
}

@Composable
private fun StepButton(text: String, palette: CockpitTokens.Palette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size64()
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, style = CockpitTokens.navDistance, color = palette.ink)
    }
}

private fun Modifier.size64(): Modifier = this.then(
    Modifier.fillMaxWidth(0.28f).height(64.dp)
)

@Composable
private fun MetricBox(
    label: String,
    value: String,
    palette: CockpitTokens.Palette,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(palette.panel)
            .border(1.dp, palette.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(14.dp)
    ) {
        Text(label, style = CockpitTokens.sideLabel, color = palette.dimInk)
        Text(
            text = value,
            style = CockpitTokens.sideValue,
            color = palette.ink,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}
