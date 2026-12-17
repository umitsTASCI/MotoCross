package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.MaintenanceCalculator
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import java.util.Locale
import kotlin.math.roundToInt

/**
 * MOD 3 (`GARAJ` -> `BAKIM`): Yağ, filtre, zincir, lastik, balata ve supap
 * aralığı kartları ([MaintenanceCalculator] tek gerçek kaynak).
 */
@Composable
fun GarageMaintenanceTab(
    tasks: List<MaintenanceTaskItem>,
    odometerKm: Double,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onMarkDone: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, scheme.line, CutCornerShape(6.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("AKILLI BAKIM PANOSU", style = CockpitTokens.stripLabel, color = scheme.ink, maxLines = 1)
                Text("ODO ${odometerKm.roundToInt()} km", style = CockpitTokens.phaseStatus, color = scheme.cyan, maxLines = 1)
            }
        }
        items(tasks, key = { it.id }) { task ->
            val st = MaintenanceCalculator.status(odometerKm, task.lastDoneOdoKm, task.intervalKm)
            val statusColor = when {
                st.isOverdue -> scheme.red
                st.isDueSoon -> scheme.amber
                else -> scheme.green
            }
            val remainText = when {
                !st.hasRecord -> "KAYIT YOK · ARALIK ${task.intervalKm.roundToInt()} km"
                st.isOverdue -> "${(-st.remainingKm).roundToInt()} km GECİKTİ"
                else -> "KALAN ${st.remainingKm.roundToInt()} km / ${task.intervalKm.roundToInt()} km"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, if (st.isOverdue) scheme.red else scheme.line, CutCornerShape(6.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(task.title.uppercase(), style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1)
                        Text(remainText, style = CockpitTokens.monoMicro, color = statusColor, maxLines = 1)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .background(scheme.panelRaised, RoundedCornerShape(2.dp))
                            .border(1.dp, scheme.line, RoundedCornerShape(2.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (st.hasRecord) st.progress.coerceIn(0.03f, 1f) else 0.03f)
                                .fillMaxHeight()
                                .background(statusColor),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(scheme.panelRaised, CutCornerShape(4.dp))
                        .border(1.dp, statusColor, CutCornerShape(4.dp))
                        .clickable(role = Role.Button) {
                            haptics?.play(HapticEvent.GEAR_SHIFT)
                            onMarkDone(task.id)
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("YAPILDI", style = CockpitTokens.railLabel, color = scheme.ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * MOD 3 (`GARAJ` -> `YAKIT & DTE`): Tahmini menzil, depo durumu ve dolum günlüğü.
 */
@Composable
fun GarageFuelDteTab(
    activeBike: BikeMechanicalProfile,
    fuelRatio: Float,
    fuelLogs: List<FuelFillEntry>,
    odometerKm: Double,
    scheme: TftColorScheme,
    haptics: TftHaptics?,
    onAddFill: (liters: Double) -> Unit,
) {
    val avgL100 = fuelLogs.firstOrNull()?.computedLPer100 ?: activeBike.avgFuelConsumptionLPer100Km
    val dteKm = estimateDteKm(fuelRatio, activeBike.fuelTankCapacityLiters, avgL100)
    var fillLiters by remember { mutableDoubleStateOf(10.0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.panel, CutCornerShape(6.dp))
                    .border(1.dp, scheme.line, CutCornerShape(6.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("TAHMİNİ MENZİL (DTE)", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                    Text("$dteKm km", style = CockpitTokens.navDistance, color = if (dteKm < 45) scheme.red else scheme.green, maxLines = 1)
                    Text(
                        String.format(
                            Locale.US,
                            "DEPO %.1f L  ·  DOLU %%%d  ·  ORT %.1f L/100",
                            activeBike.fuelTankCapacityLiters,
                            (fuelRatio * 100f).roundToInt(),
                            avgL100,
                        ),
                        style = CockpitTokens.monoMicro,
                        color = scheme.ink,
                        maxLines = 1,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StepperBtn("-0.5", scheme) {
                        fillLiters = (fillLiters - 0.5).coerceAtLeast(1.0)
                        haptics?.play(HapticEvent.DETENT_STEP)
                    }
                    Text(
                        String.format(Locale.US, "%.1f L", fillLiters),
                        style = CockpitTokens.phaseStatus,
                        color = scheme.amber,
                        maxLines = 1,
                    )
                    StepperBtn("+0.5", scheme) {
                        fillLiters = (fillLiters + 0.5).coerceAtMost(activeBike.fuelTankCapacityLiters + 4.0)
                        haptics?.play(HapticEvent.DETENT_STEP)
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .height(56.dp)
                            .background(scheme.accent, CutCornerShape(4.dp))
                            .clickable(role = Role.Button) {
                                haptics?.play(HapticEvent.GEAR_SHIFT)
                                onAddFill(fillLiters)
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+ YAKIT DOLUMU EKLE", style = CockpitTokens.railLabel, color = scheme.bg, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
        if (fuelLogs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, CutCornerShape(6.dp))
                        .border(1.dp, scheme.line, CutCornerShape(6.dp))
                        .padding(16.dp),
                ) {
                    Text(
                        "Henüz yakıt dolumu kaydı yok. ODO ${odometerKm.roundToInt()} km ile ilk dolumu ekleyebilirsiniz.",
                        style = CockpitTokens.body,
                        color = scheme.dimInk,
                    )
                }
            }
        } else {
            item {
                val chron = fuelLogs.reversed()
                val bestL = chron.minOf { it.computedLPer100 }
                val worstL = chron.maxOf { it.computedLPer100 }
                val avgHistL = chron.map { it.computedLPer100 }.average()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, CutCornerShape(6.dp))
                        .border(1.dp, scheme.line, CutCornerShape(6.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TÜKETİM TRENDİ (L/100km)", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                        Text(
                            String.format(Locale.US, "ORT %.1f · EN İYİ %.1f · PİK %.1f", avgHistL, bestL, worstL),
                            style = CockpitTokens.monoMicro.live(),
                            color = scheme.cyan,
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxWidth().height(54.dp).background(scheme.bg, CutCornerShape(4.dp)).border(1.dp, scheme.line, CutCornerShape(4.dp)).padding(8.dp)) {
                        if (chron.size == 1) {
                            drawCircle(scheme.cyan, 4.dp.toPx(), Offset(size.width * 0.5f, size.height * 0.5f))
                        } else {
                            val span = (worstL - bestL).coerceAtLeast(0.8)
                            val p = Path()
                            chron.forEachIndexed { i, e ->
                                val x = (i / (chron.size - 1f)) * size.width
                                val y = size.height * (1f - ((e.computedLPer100 - bestL) / span).toFloat().coerceIn(0.08f, 0.92f))
                                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                                drawCircle(scheme.amber, 3.dp.toPx(), Offset(x, y))
                            }
                            drawPath(p, scheme.cyan, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }
                }
            }
            items(fuelLogs, key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.panel, CutCornerShape(4.dp))
                        .border(1.dp, scheme.line, CutCornerShape(4.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${entry.dateLabel}  ·  ODO ${entry.odometerKm.roundToInt()} km", style = CockpitTokens.monoMicro, color = scheme.dimInk, maxLines = 1)
                    Text(
                        String.format(Locale.US, "%.1f L  ·  %.1f L/100km", entry.liters, entry.computedLPer100),
                        style = CockpitTokens.phaseStatus,
                        color = scheme.cyan,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperBtn(label: String, scheme: TftColorScheme, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(56.dp)
            .width(56.dp)
            .background(scheme.panelRaised, CutCornerShape(4.dp))
            .border(1.dp, scheme.line, CutCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CockpitTokens.monoMicro, color = scheme.ink, maxLines = 1)
    }
}
