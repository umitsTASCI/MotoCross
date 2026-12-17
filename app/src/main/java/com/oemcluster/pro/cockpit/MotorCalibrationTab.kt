package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * MOTOR -> 2D KALİBRASYON alt sekmesi.
 * 3 rehberli sihirbaz: (1) 3 sn montaj su terazisi, (2) 32-bant akustik FFT, (3) GPS vites Auto-Learn.
 */
@Composable
fun MotorCalibrationTab(
    activeBike: BikeMechanicalProfile,
    telemetry: UnifiedTelemetryState,
    micEnabled: Boolean,
    haptics: TftHaptics?,
    onToggleAcousticMic: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CockpitTokens.scheme()

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MountLevelWizardCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            scheme = scheme,
            telemetry = telemetry,
            haptics = haptics,
        )
        AcousticFftWizardCard(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight(),
            scheme = scheme,
            telemetry = telemetry,
            micEnabled = micEnabled,
            haptics = haptics,
            onToggleAcousticMic = onToggleAcousticMic,
        )
        GearAutoLearnWizardCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            scheme = scheme,
            activeBike = activeBike,
            telemetry = telemetry,
            haptics = haptics,
        )
    }
}

@Composable
private fun MountLevelWizardCard(
    modifier: Modifier,
    scheme: TftColorScheme,
    telemetry: UnifiedTelemetryState,
    haptics: TftHaptics?,
) {
    var phase by remember { mutableStateOf(MountCalibPhase.READY) }
    var countdown by remember { mutableIntStateOf(3) }

    LaunchedEffect(phase) {
        if (phase == MountCalibPhase.SAMPLING) {
            for (sec in 3 downTo 1) {
                countdown = sec
                delay(1000L)
            }
            NativeTelemetryEngineBridge.triggerZeroLeanCalibrationNow()
            haptics?.play(HapticEvent.KEY_CLICK)
            phase = MountCalibPhase.LOCKED
        }
    }

    Column(
        modifier = modifier
            .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("1 · 3 SN MONTAJ SIFIRLAMA", style = CockpitTokens.sideLabel, color = scheme.ink, fontWeight = FontWeight.Bold)
        Text("Motosikleti dik tutarak telefon eksenini sıfırla.", style = CockpitTokens.monoMicro, color = scheme.dimInk)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner)),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = minOf(size.width, size.height) * 0.38f
                drawCircle(scheme.line, radius = r, center = Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
                drawCircle(scheme.green.copy(alpha = 0.55f), radius = r * 0.25f, center = Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
                drawLine(scheme.line, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 1.dp.toPx())
                drawLine(scheme.line, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 1.dp.toPx())

                val bx = cx + ((telemetry.leanAngleDeg.toFloat() / 30f).coerceIn(-1f, 1f) * r * 0.85f)
                val by = cy - ((telemetry.wheelieAngleDeg.toFloat() / 30f).coerceIn(-1f, 1f) * r * 0.85f)
                val levelOk = kotlin.math.abs(telemetry.leanAngleDeg) < 2.5 && kotlin.math.abs(telemetry.wheelieAngleDeg) < 2.5
                drawCircle(
                    color = if (levelOk) scheme.green else scheme.amber,
                    radius = 10.dp.toPx(),
                    center = Offset(bx, by),
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("YATIŞ: ${telemetry.leanAngleDeg.roundToInt()}°", style = CockpitTokens.monoMicro.live(), color = scheme.ink)
            Text("PİTCH: ${telemetry.wheelieAngleDeg.roundToInt()}°", style = CockpitTokens.monoMicro.live(), color = scheme.ink)
        }

        val btnBg = when (phase) {
            MountCalibPhase.READY -> scheme.accent
            MountCalibPhase.SAMPLING -> scheme.amber
            MountCalibPhase.LOCKED -> scheme.green
        }
        val btnText = when (phase) {
            MountCalibPhase.READY -> "3 SN KALİBRE ET"
            MountCalibPhase.SAMPLING -> "SABİT TUTUN · $countdown SN"
            MountCalibPhase.LOCKED -> "MONTAJ SIFIRLANDI ✓"
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(btnBg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .clickable(enabled = phase != MountCalibPhase.SAMPLING) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    phase = MountCalibPhase.SAMPLING
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(btnText, style = CockpitTokens.stripLabel.copy(fontWeight = FontWeight.Bold), color = Color(0xFF0A0D10))
        }
    }
}

@Composable
private fun AcousticFftWizardCard(
    modifier: Modifier,
    scheme: TftColorScheme,
    telemetry: UnifiedTelemetryState,
    micEnabled: Boolean,
    haptics: TftHaptics?,
    onToggleAcousticMic: (Boolean) -> Unit,
) {
    val signalActive = micEnabled || telemetry.actualEngineRpm > 600.0
    val bands = buildPreviewFftBands(telemetry.normalizedRpmRatio.toFloat(), signalActive, 32)

    Column(
        modifier = modifier
            .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("2 · AKUSTİK RPM (32-BANT FFT)", style = CockpitTokens.sideLabel, color = scheme.ink, fontWeight = FontWeight.Bold)
        Text("48 kHz HPS harmonik çarpım spektrumu", style = CockpitTokens.monoMicro, color = scheme.dimInk)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .padding(8.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = bands.size.coerceAtLeast(1)
                val stepW = size.width / count
                val barW = (stepW * 0.72f).coerceAtLeast(2f)
                bands.forEachIndexed { idx, amp ->
                    val barH = size.height * amp.coerceIn(0.03f, 1f)
                    val color = when {
                        amp > 0.78f -> scheme.red
                        amp > 0.52f -> scheme.amber
                        else -> scheme.cyan
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(idx * stepW, size.height - barH),
                        size = Size(barW, barH),
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("DEVİR: ${telemetry.actualEngineRpm.roundToInt()} RPM", style = CockpitTokens.monoMicro.live(), color = scheme.ink, maxLines = 1)
            Text(if (micEnabled) "MİK. AÇIK" else "MİK. PASİF", style = CockpitTokens.monoMicro, color = if (micEnabled) scheme.green else scheme.dimInk, maxLines = 1)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(if (micEnabled) scheme.cyan else scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, if (micEnabled) scheme.cyan else scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .clickable {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    onToggleAcousticMic(!micEnabled)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (micEnabled) "MİKROFONU DURDUR" else "48 KHZ MİKROFONU BAŞLAT",
                style = CockpitTokens.stripLabel.copy(fontWeight = FontWeight.Bold),
                color = if (micEnabled) Color(0xFF0A0D10) else scheme.ink,
            )
        }
    }
}

@Composable
private fun GearAutoLearnWizardCard(
    modifier: Modifier,
    scheme: TftColorScheme,
    activeBike: BikeMechanicalProfile,
    telemetry: UnifiedTelemetryState,
    haptics: TftHaptics?,
) {
    val baseSlots = remember(activeBike.profileId) { buildInitialGearSlots(activeBike) }

    Column(
        modifier = modifier
            .background(scheme.panel, RoundedCornerShape(CockpitTokens.sharpCorner))
            .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("3 · GPS VİTES AUTO-LEARN", style = CockpitTokens.sideLabel, color = scheme.ink, fontWeight = FontWeight.Bold)
        Text("Her viteste 2 sn sabit sürüş ile oran doğrula.", style = CockpitTokens.monoMicro, color = scheme.dimInk)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            baseSlots.forEach { slot ->
                val isCurrent = !telemetry.isNeutral && telemetry.currentGear == slot.gear
                val state = if (isCurrent) GearLearnState.LEARNING else slot.state
                val badgeColor = when (state) {
                    GearLearnState.LEARNED -> scheme.green
                    GearLearnState.LEARNING -> scheme.amber
                    GearLearnState.WAITING -> scheme.dimInk
                }
                val stateLabel = when (state) {
                    GearLearnState.LEARNED -> "ÖĞRENİLDİ %${slot.confidencePct}"
                    GearLearnState.LEARNING -> "ÖLÇÜLÜYOR"
                    GearLearnState.WAITING -> "BEKLİYOR"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.bg, RoundedCornerShape(2.dp))
                        .border(1.dp, if (isCurrent) scheme.amber else scheme.line, RoundedCornerShape(2.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${slot.gear}. VİTES", style = CockpitTokens.sideLabel.copy(fontWeight = FontWeight.Bold), color = scheme.ink)
                    Text(slot.ratioDisplay, style = CockpitTokens.monoMicro.live(), color = scheme.dimInk)
                    Text(stateLabel, style = CockpitTokens.monoMicro, color = badgeColor)
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(scheme.bg, RoundedCornerShape(CockpitTokens.sharpCorner))
                .border(1.dp, scheme.line, RoundedCornerShape(CockpitTokens.sharpCorner))
                .clickable {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    NativeTelemetryEngineBridge.resetGearSequence()
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("ÖĞRENMEYİ SIFIRLA", style = CockpitTokens.stripLabel, color = scheme.ink)
        }
    }
}
