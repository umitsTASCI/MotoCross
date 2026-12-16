package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import kotlin.math.roundToInt

private data class TirePresetOption(val label: String, val widthMm: Double, val aspect: Double, val rimInch: Double)

private val REAR_TIRE_PRESETS = listOf(
    TirePresetOption("150/60 R17", 150.0, 60.0, 17.0),
    TirePresetOption("160/60 R17", 160.0, 60.0, 17.0),
    TirePresetOption("180/55 R17", 180.0, 55.0, 17.0),
    TirePresetOption("190/55 R17", 190.0, 55.0, 17.0),
    TirePresetOption("200/55 R17", 200.0, 55.0, 17.0),
)

/**
 * MOTOR -> 2B AKTARMA & WHAT-IF alt sekmesi.
 * Tüm aktarma/vites/lastik matematiği Rust [EngineCalc.compute] (native_what_if) üzerinden çalışır.
 */
@Composable
fun MotorGearingTab(
    activeBike: BikeMechanicalProfile,
    haptics: TftHaptics?,
    modifier: Modifier = Modifier,
) {
    val scheme = CockpitTokens.scheme()
    var frontTeeth by remember(activeBike.profileId) { mutableIntStateOf(activeBike.frontSprocketTeeth) }
    var rearTeeth by remember(activeBike.profileId) { mutableIntStateOf(activeBike.rearSprocketTeeth) }
    var tireWidth by remember(activeBike.profileId) { mutableDoubleStateOf(activeBike.rearTire.widthMm) }
    var tireAspect by remember(activeBike.profileId) { mutableDoubleStateOf(activeBike.rearTire.aspectRatioPercent) }
    var rimInch by remember(activeBike.profileId) { mutableDoubleStateOf(activeBike.rearTire.rimDiameterInch) }
    var tireWearPct by remember(activeBike.profileId) { mutableFloatStateOf(0f) }
    var savedBanner by remember(activeBike.profileId) { mutableStateOf(false) }

    LaunchedEffect(savedBanner) {
        if (savedBanner) {
            kotlinx.coroutines.delay(2200L)
            savedBanner = false
        }
    }

    val effectiveSquish = (activeBike.rearTire.staticSquishFactor * (1.0 - (tireWearPct / 100.0) * 0.015))
        .coerceIn(0.90, 1.0)

    val result = remember(
        activeBike.profileId,
        frontTeeth,
        rearTeeth,
        tireWidth,
        tireAspect,
        rimInch,
        tireWearPct,
    ) {
        EngineCalc.compute(
            front = frontTeeth,
            rear = rearTeeth,
            primary = activeBike.primaryReductionRatio,
            redline = activeBike.redlineRpm,
            gearRatios = activeBike.gearRatios,
            tireWidthMm = tireWidth,
            tireAspect = tireAspect,
            rimInch = rimInch,
            squish = effectiveSquish,
            stockFront = activeBike.frontSprocketTeeth,
            stockRear = activeBike.rearSprocketTeeth,
        )
    }

    val stockResult = remember(activeBike.profileId) {
        EngineCalc.compute(
            front = activeBike.frontSprocketTeeth,
            rear = activeBike.rearSprocketTeeth,
            primary = activeBike.primaryReductionRatio,
            redline = activeBike.redlineRpm,
            gearRatios = activeBike.gearRatios,
            tireWidthMm = activeBike.rearTire.widthMm,
            tireAspect = activeBike.rearTire.aspectRatioPercent,
            rimInch = activeBike.rearTire.rimDiameterInch,
            squish = activeBike.rearTire.staticSquishFactor,
            stockFront = activeBike.frontSprocketTeeth,
            stockRear = activeBike.rearSprocketTeeth,
        )
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "DİŞLİ & LASTİK KURULUMU · ${activeBike.brand} ${activeBike.modelName}",
                style = CockpitTokens.sideLabel,
                color = scheme.dimInk,
            )

            GearingStepperRow(
                label = "ÖN DİŞLİ (PİNYON)",
                valueText = "${frontTeeth}T",
                subText = "Stok ${activeBike.frontSprocketTeeth}T",
                scheme = scheme,
                onMinus = {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    frontTeeth = (frontTeeth - 1).coerceIn(11, 22)
                },
                onPlus = {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    frontTeeth = (frontTeeth + 1).coerceIn(11, 22)
                },
            )

            GearingStepperRow(
                label = "ARKA DİŞLİ",
                valueText = "${rearTeeth}T",
                subText = "Stok ${activeBike.rearSprocketTeeth}T · Oran ${"%.2f".format(rearTeeth.toDouble() / frontTeeth)}",
                scheme = scheme,
                onMinus = {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    rearTeeth = (rearTeeth - 1).coerceIn(30, 62)
                },
                onPlus = {
                    haptics?.play(HapticEvent.DETENT_STEP)
                    rearTeeth = (rearTeeth + 1).coerceIn(30, 62)
                },
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ARKA LASTİK EBADI", style = CockpitTokens.sideLabel, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    REAR_TIRE_PRESETS.take(3).forEach { preset ->
                        TireChip(
                            label = preset.label,
                            selected = preset.widthMm.toInt() == tireWidth.toInt() && preset.aspect.toInt() == tireAspect.toInt(),
                            scheme = scheme,
                            modifier = Modifier.weight(1f),
                        ) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            tireWidth = preset.widthMm
                            tireAspect = preset.aspect
                            rimInch = preset.rimInch
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    REAR_TIRE_PRESETS.drop(3).forEach { preset ->
                        TireChip(
                            label = preset.label,
                            selected = preset.widthMm.toInt() == tireWidth.toInt() && preset.aspect.toInt() == tireAspect.toInt(),
                            scheme = scheme,
                            modifier = Modifier.weight(1f),
                        ) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            tireWidth = preset.widthMm
                            tireAspect = preset.aspect
                            rimInch = preset.rimInch
                        }
                    }
                    Box(modifier = Modifier.weight(1f))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("LASTİK AŞINMA PAYI", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                    Text("%${tireWearPct.roundToInt()}", style = CockpitTokens.monoMicro, color = scheme.amber)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .background(scheme.bg, RoundedCornerShape(2.dp))
                        .border(1.dp, scheme.line, RoundedCornerShape(2.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                tireWearPct = ((offset.x / size.width.coerceAtLeast(1)) * 100f).coerceIn(0f, 100f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                tireWearPct = ((change.position.x / size.width.coerceAtLeast(1)) * 100f).coerceIn(0f, 100f)
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((tireWearPct / 100f).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(scheme.amber.copy(alpha = 0.65f)),
                    )
                }
            }

            Text(
                text = "PRİMER: ${"%.3f".format(activeBike.primaryReductionRatio)}  ·  REDLINE: ${activeBike.redlineRpm.roundToInt()} RPM",
                style = CockpitTokens.monoMicro,
                color = scheme.dimInk,
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .background(scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            frontTeeth = activeBike.frontSprocketTeeth
                            rearTeeth = activeBike.rearSprocketTeeth
                            tireWidth = activeBike.rearTire.widthMm
                            tireAspect = activeBike.rearTire.aspectRatioPercent
                            rimInch = activeBike.rearTire.rimDiameterInch
                            tireWearPct = 0f
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("STOK", style = CockpitTokens.stripLabel, color = scheme.ink)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .background(if (savedBanner) scheme.green else scheme.accent, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            val updated = activeBike.copy(
                                frontSprocketTeeth = frontTeeth,
                                rearSprocketTeeth = rearTeeth,
                                rearTire = activeBike.rearTire.copy(
                                    widthMm = tireWidth,
                                    aspectRatioPercent = tireAspect,
                                    rimDiameterInch = rimInch,
                                    crownRadiusMm = tireWidth * 0.52,
                                    staticSquishFactor = effectiveSquish,
                                ),
                            )
                            BikeDatabaseRepository.upsertBikeProfile(updated, setAsActive = true)
                            NativeTelemetryEngineBridge.applyActiveBikeProfileToNative(updated)
                            savedBanner = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (savedBanner) "KAYDEDİLDİ ✓" else "AKTİF MOTORA KAYDET",
                        style = CockpitTokens.stripLabel.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF0A0D10),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1.05f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (result == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .border(1.dp, scheme.red, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .padding(16.dp),
                ) {
                    Text("Rust What-If çekirdeği hesaplayamadı.", style = CockpitTokens.body, color = scheme.red)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("TAHMİNİ SON HIZ", style = CockpitTokens.sideLabel, color = scheme.dimInk)
                        Text(
                            text = "${result.topSpeedKmh.roundToInt()} KM/H",
                            style = CockpitTokens.speedHero.copy(fontSize = 42.sp).live(),
                            color = scheme.ink,
                        )
                    }
                    val deltaColor = if (result.topSpeedDeltaPct >= 0.0) scheme.cyan else scheme.amber
                    Text(
                        text = "%+.1f%%".format(result.topSpeedDeltaPct),
                        style = CockpitTokens.navDistance.live(),
                        color = deltaColor,
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WhatIfKpiBox("TEKER TORKU", "%+.1f%%".format(result.torqueDeltaPct), if (result.torqueDeltaPct >= 0.0) scheme.green else scheme.amber, scheme, Modifier.weight(1f))
                    WhatIfKpiBox("100 / 120 RPM", "${result.cruise100Rpm} / ${result.cruise120Rpm}", scheme.ink, scheme, Modifier.weight(1.2f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WhatIfKpiBox("ZİNCİR BAKLA", "%+.1f bakla".format(result.chainLinksDelta), scheme.cyan, scheme, Modifier.weight(1f))
                    WhatIfKpiBox("KADRAN SAPMASI", "%+.1f%%".format(-result.topSpeedDeltaPct), scheme.amber, scheme, Modifier.weight(1.2f))
                }

                // 1–6 Vites Testere Dişi Grafiği (Speed vs RPM · Stok Kesikli vs Yeni Dolu)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("1–6 VİTES TESTERE DİŞİ (HIZ × DEVİR)", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                        Text("STOK KESİKLİ · YENİ CAMGÖBEĞİ", style = CockpitTokens.monoMicro, color = scheme.cyan)
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .background(scheme.bg, RoundedCornerShape(2.dp))
                            .border(1.dp, scheme.line, RoundedCornerShape(2.dp))
                            .padding(8.dp),
                    ) {
                        val maxSpd = kotlin.math.max(result.topSpeedKmh, stockResult?.topSpeedKmh ?: result.topSpeedKmh)
                            .toFloat().coerceAtLeast(140f) * 1.06f
                        for (g in 1..3) {
                            val y = size.height * (g / 4f)
                            drawLine(scheme.line.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 1f)
                        }
                        fun drawSawtooth(speeds: List<Double>, col: Color, dashed: Boolean) {
                            val nG = result.gearCount.coerceIn(1, speeds.size)
                            val path = Path()
                            var prevTop = 0f
                            for (i in 0 until nG) {
                                val topSpd = speeds[i].toFloat().coerceAtLeast(10f)
                                val shiftDrop = if (i == 0) 0.12f else (prevTop / topSpd).coerceIn(0.45f, 0.88f)
                                val xStart = (i.toFloat() / nG) * size.width
                                val xEnd = ((i + 1).toFloat() / nG) * size.width
                                val yStart = size.height * (1f - (topSpd * shiftDrop) / maxSpd)
                                val yEnd = size.height * (1f - topSpd / maxSpd)
                                if (i == 0) path.moveTo(xStart, yStart) else path.lineTo(xStart, yStart)
                                path.lineTo(xEnd, yEnd)
                                prevTop = topSpd
                            }
                            drawPath(
                                path = path,
                                color = col,
                                style = Stroke(
                                    width = if (dashed) 1.6.dp.toPx() else 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null,
                                ),
                            )
                        }
                        stockResult?.speedsKmh?.let { drawSawtooth(it, scheme.amber.copy(alpha = 0.72f), dashed = true) }
                        drawSawtooth(result.speedsKmh, scheme.cyan, dashed = false)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("VİTES SON HIZ TABLOSU", style = CockpitTokens.sideLabel, color = scheme.dimInk)
                        Text("STOK → YENİ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                    }
                    for (g in 0 until result.gearCount) {
                        val stockKmh = stockResult?.speedsKmh?.getOrNull(g) ?: result.speedsKmh[g]
                        val newKmh = result.speedsKmh[g]
                        val diff = newKmh - stockKmh
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(scheme.bg, RoundedCornerShape(2.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${g + 1}. VİTES", style = CockpitTokens.monoMicro, color = scheme.ink)
                            Text(
                                text = "${stockKmh.roundToInt()} → ${newKmh.roundToInt()} km/h",
                                style = CockpitTokens.sideLabel.live(),
                                color = scheme.ink,
                            )
                            Text(
                                text = "%+.0f".format(diff),
                                style = CockpitTokens.monoMicro.live(),
                                color = if (diff >= 0.5) scheme.cyan else if (diff <= -0.5) scheme.amber else scheme.dimInk,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GearingStepperRow(
    label: String,
    valueText: String,
    subText: String,
    scheme: TftColorScheme,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val shape = RoundedCornerShape(CockpitTokens.sharpCorner)
    Column(
        modifier = Modifier.fillMaxWidth().background(scheme.bg, shape).border(1.dp, scheme.line, shape).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = CockpitTokens.sideLabel, color = scheme.dimInk)
            Text(subText, style = CockpitTokens.monoMicro, color = scheme.dimInk)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.widthIn(min = 64.dp).height(56.dp).border(1.dp, scheme.line, shape).clickable(onClick = onMinus), contentAlignment = Alignment.Center) {
                Text("−", style = CockpitTokens.navDistance, color = scheme.ink)
            }
            Text(valueText, style = CockpitTokens.sideValue.live(), color = scheme.ink)
            Box(Modifier.widthIn(min = 64.dp).height(56.dp).border(1.dp, scheme.line, shape).clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
                Text("+", style = CockpitTokens.navDistance, color = scheme.ink)
            }
        }
    }
}

@Composable
private fun TireChip(label: String, selected: Boolean, scheme: TftColorScheme, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(CockpitTokens.sharpCorner)
    Box(
        modifier = modifier.heightIn(min = 56.dp)
            .background(if (selected) scheme.accent.copy(alpha = 0.2f) else scheme.bg, shape)
            .border(1.dp, if (selected) scheme.accent else scheme.line, shape)
            .clickable(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = CockpitTokens.monoMicro, color = if (selected) scheme.accent else scheme.ink, maxLines = 1) }
}

@Composable
private fun WhatIfKpiBox(label: String, value: String, valueColor: Color, scheme: TftColorScheme, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(CockpitTokens.sharpCorner)
    Column(modifier = modifier.background(scheme.panel, shape).border(1.dp, scheme.line, shape).padding(10.dp)) {
        Text(label, style = CockpitTokens.monoMicro, color = scheme.dimInk)
        Spacer(Modifier.height(4.dp))
        Text(value, style = CockpitTokens.sideValue.live(), color = valueColor, maxLines = 1)
    }
}
