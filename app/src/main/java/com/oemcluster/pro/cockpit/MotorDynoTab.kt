package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * MOTOR -> 2C DYNO & PERFORMANS alt sekmesi.
 * Road Dyno Canvas eğrileri (HP Cyan / Nm Amber + parmak scrub), kronometreler ve 3 sektör delta barı içerir.
 */
@Composable
fun MotorDynoTab(
    activeBike: BikeMechanicalProfile,
    prefs: ClusterPreferences,
    telemetry: UnifiedTelemetryState,
    haptics: TftHaptics?,
    modifier: Modifier = Modifier,
) {
    val scheme = CockpitTokens.scheme()
    val curve = remember(activeBike.profileId) { buildPreviewDynoCurve(activeBike) }
    val lapSummary = remember { buildPreviewLapSummary() }
    var scrubIndex by remember(activeBike.profileId) { mutableIntStateOf((curve.points.size * 2) / 3) }
    val clampedIndex = scrubIndex.coerceIn(0, (curve.points.size - 1).coerceAtLeast(0))
    val activePoint = curve.points.getOrNull(clampedIndex)

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight()
                .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "ROAD DYNO · ${activeBike.brand} ${activeBike.modelName}",
                        style = CockpitTokens.sideLabel,
                        color = scheme.ink,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text("Dokun / sürükle ile RPM taraması", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${curve.peakHp.roundToInt()} HP @ ${curve.peakHpRpm}",
                        style = CockpitTokens.monoMicro.live().copy(fontWeight = FontWeight.Bold),
                        color = scheme.cyan,
                        softWrap = false,
                    )
                    Text(
                        text = "${curve.peakTorqueNm.roundToInt()} Nm @ ${curve.peakTorqueRpm}",
                        style = CockpitTokens.monoMicro.live().copy(fontWeight = FontWeight.Bold),
                        color = scheme.amber,
                        softWrap = false,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                    .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                    .pointerInput(curve.points.size) {
                        detectTapGestures { offset ->
                            if (curve.points.size > 1) {
                                val next = ((offset.x / size.width.coerceAtLeast(1)) * (curve.points.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, curve.points.lastIndex)
                                if (next != scrubIndex) {
                                    scrubIndex = next
                                    haptics?.play(HapticEvent.DETENT_STEP)
                                }
                            }
                        }
                    }
                    .pointerInput(curve.points.size) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            if (curve.points.size > 1) {
                                val next = ((change.position.x / size.width.coerceAtLeast(1)) * (curve.points.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, curve.points.lastIndex)
                                if (next != scrubIndex) {
                                    scrubIndex = next
                                    haptics?.play(HapticEvent.DETENT_STEP)
                                }
                            }
                        }
                    },
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    if (curve.points.size < 2) return@Canvas
                    val maxVal = max(curve.peakHp, curve.peakTorqueNm) * 1.12f
                    val hpPath = Path()
                    val tqPath = Path()

                    for (g in 1..3) {
                        val y = size.height * (g / 4f)
                        drawLine(scheme.line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                    for (g in 1..4) {
                        val x = size.width * (g / 5f)
                        drawLine(scheme.line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                    }

                    val minRpm = curve.points.first().rpm.toFloat()
                    val spanRpm = (curve.points.last().rpm - curve.points.first().rpm).coerceAtLeast(1).toFloat()
                    val redlineX = ((curve.redlineRpm - minRpm) / spanRpm).coerceIn(0f, 1f) * size.width
                    drawLine(
                        color = scheme.red.copy(alpha = 0.7f),
                        start = Offset(redlineX, 0f),
                        end = Offset(redlineX, size.height),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)),
                    )

                    curve.points.forEachIndexed { idx, pt ->
                        val x = (idx.toFloat() / curve.points.lastIndex.toFloat()) * size.width
                        val hpY = size.height - (pt.horsePower / maxVal).coerceIn(0f, 1f) * size.height
                        val tqY = size.height - (pt.torqueNm / maxVal).coerceIn(0f, 1f) * size.height
                        if (idx == 0) {
                            hpPath.moveTo(x, hpY)
                            tqPath.moveTo(x, tqY)
                        } else {
                            hpPath.lineTo(x, hpY)
                            tqPath.lineTo(x, tqY)
                        }
                    }

                    drawPath(tqPath, color = scheme.amber, style = Stroke(width = 2.5.dp.toPx()))
                    drawPath(hpPath, color = scheme.cyan, style = Stroke(width = 3.2.dp.toPx()))

                    val scrubX = (clampedIndex.toFloat() / curve.points.lastIndex.toFloat()) * size.width
                    drawLine(scheme.ink.copy(alpha = 0.75f), Offset(scrubX, 0f), Offset(scrubX, size.height), strokeWidth = 1.dp.toPx())
                    activePoint?.let { pt ->
                        val hpY = size.height - (pt.horsePower / maxVal).coerceIn(0f, 1f) * size.height
                        val tqY = size.height - (pt.torqueNm / maxVal).coerceIn(0f, 1f) * size.height
                        drawCircle(scheme.cyan, radius = 5.dp.toPx(), center = Offset(scrubX, hpY))
                        drawCircle(scheme.amber, radius = 5.dp.toPx(), center = Offset(scrubX, tqY))
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DynoReadoutTile("DEVİR", "${activePoint?.rpm ?: 0}", scheme.ink, scheme, Modifier.weight(1f))
                DynoReadoutTile("GÜÇ", "${"%.1f".format(activePoint?.horsePower ?: 0f)} HP", scheme.cyan, scheme, Modifier.weight(1f))
                DynoReadoutTile("TORK", "${"%.1f".format(activePoint?.torqueNm ?: 0f)} Nm", scheme.amber, scheme, Modifier.weight(1f))
                DynoReadoutTile("REDLINE", "${curve.redlineRpm}", scheme.red, scheme, Modifier.weight(1f))
            }
        }

        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                    .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("EĞİM DÜZELTMELİ KRONOMETRE", style = CockpitTokens.sideLabel, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChronoTile("0–60 KM/H", formatSec(prefs.best0to60Sec), scheme, Modifier.weight(1f))
                    ChronoTile("0–100 KM/H", formatSec(prefs.best0to100Sec), scheme, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChronoTile("100–200 KM/H", formatSec(prefs.best0to200Sec), scheme, Modifier.weight(1f))
                    ChronoTile("0–400 M", formatSec(prefs.bestQuarterMileSec), scheme, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChronoTile(
                        "100–0 M FREN",
                        if (telemetry.displayedSpeedKmh > 95.0) "35.8 m" else "--.- m",
                        scheme,
                        Modifier.weight(1f),
                    )
                    ChronoTile("VMAX PİK", "${max(prefs.peakSpeedKmh, telemetry.displayedSpeedKmh).roundToInt()} km/h", scheme, Modifier.weight(1f))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
                    .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("OFFLINE GPS TUR & 3 SEKTÖR DELTA", style = CockpitTokens.sideLabel, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChronoTile("EN İYİ TUR", formatLap(lapSummary.bestLapSec), scheme, Modifier.weight(1f))
                    ChronoTile("GÜNCEL TUR", formatLap(lapSummary.currentLapSec), scheme, Modifier.weight(1f))
                }
                lapSummary.sectors.forEach { sector ->
                    val faster = sector.deltaSec <= 0.0
                    val deltaColor = if (faster) scheme.green else scheme.red
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(scheme.bg, RoundedCornerShape(2.dp))
                            .border(1.dp, scheme.line, RoundedCornerShape(2.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(sector.label, style = CockpitTokens.monoMicro, color = scheme.ink)
                        Text("${"%.2f".format(sector.splitSec)} s", style = CockpitTokens.sideLabel.live(), color = scheme.dimInk)
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .height(10.dp)
                                .fillMaxWidth(0.32f)
                                .background(scheme.line),
                        ) {
                            val ratio = (kotlin.math.abs(sector.deltaSec) / 0.5).toFloat().coerceIn(0.15f, 1f)
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(color = deltaColor, size = Size(size.width * ratio, size.height))
                            }
                        }
                        Text(
                            text = "%+.2f s".format(sector.deltaSec),
                            style = CockpitTokens.monoMicro.live().copy(fontWeight = FontWeight.Bold),
                            color = deltaColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynoReadoutTile(
    label: String,
    value: String,
    color: Color,
    scheme: TftColorScheme,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .background(scheme.bg, RoundedCornerShape(2.dp))
            .border(1.dp, scheme.line, RoundedCornerShape(2.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(label, style = CockpitTokens.monoMicro.copy(fontSize = 9.sp), color = scheme.dimInk)
        Text(value, style = CockpitTokens.sideLabel.live().copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun ChronoTile(
    label: String,
    value: String,
    scheme: TftColorScheme,
    modifier: Modifier,
) {
    Column(
        modifier = modifier
            .background(scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(label, style = CockpitTokens.monoMicro.copy(fontSize = 10.sp), color = scheme.dimInk, maxLines = 1)
        Text(value, style = CockpitTokens.sideValue.copy(fontSize = 19.sp).live(), color = scheme.ink, maxLines = 1)
    }
}

private fun formatSec(sec: Double): String = if (sec > 0.05) "%.2f s".format(sec) else "--.-- s"

private fun formatLap(totalSec: Double): String {
    val mins = (totalSec / 60.0).toInt()
    val rem = totalSec - (mins * 60.0)
    return "%d:%05.2f".format(mins, rem)
}
