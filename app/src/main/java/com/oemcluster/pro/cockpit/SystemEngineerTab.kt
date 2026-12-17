package com.oemcluster.pro.cockpit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import kotlin.math.exp

private val FPS_OPTIONS = listOf(120, 90, 60)
private val OLED_SHIFT_OPTIONS = listOf(30, 60, 120, 0)

/**
 * SİSTEM -> 5B MÜHENDİS alt sekmesi (kilitli açılır gelişmiş sensör & termal tuning).
 * // TODO(rust-ffi): ekf_set_tuning / imu_set_filter / audio_set_wind_gate
 */
@Composable
fun SystemEngineerTab(
    systemStore: SystemPreferencesStore,
    haptics: TftHaptics?,
    unlocked: Boolean,
    onToggleUnlocked: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CockpitTokens.scheme()
    val eng = systemStore.state.engineer

    if (!unlocked) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .background(scheme.panel, CutCornerShape(8.dp))
                    .border(1.5.dp, scheme.amber, CutCornerShape(8.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("MÜHENDİS KİLİDİ AKTİF", style = CockpitTokens.navDistance, color = scheme.amber)
                Text(
                    text = "400 Hz EKF katsayıları, IMU Notch/LPF filtreleri, 48 kHz akustik FFT rüzgar kapısı ve OLED yanık koruma zamanlaması burada düzenlenir.",
                    style = CockpitTokens.body,
                    color = scheme.dimInk,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .background(scheme.amber, RoundedCornerShape(4.dp))
                        .clickable {
                            haptics?.play(HapticEvent.GEAR_SHIFT)
                            onToggleUnlocked(true)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "KİLİDİ AÇ — İLERİ AYARLAR",
                        style = CockpitTokens.stripLabel.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF0A0D10),
                    )
                }
            }
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionFrame(title = "EKF & IMU SİNYAL İŞLEME", scheme = scheme) {
                EngineerStepperRow(
                    label = "EKF Proses Gürültüsü (Q_imu)",
                    valueText = "%.2f".format(eng.ekfProcessQ),
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(ekfProcessQ = (s.engineer.ekfProcessQ - 0.01f).coerceIn(0.01f, 0.50f))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(ekfProcessQ = (s.engineer.ekfProcessQ + 0.01f).coerceIn(0.01f, 0.50f))) }
                    },
                )
                EngineerStepperRow(
                    label = "EKF GNSS Ölçüm Ağırlığı (R_gps)",
                    valueText = "%.2f".format(eng.ekfGpsR),
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(ekfGpsR = (s.engineer.ekfGpsR - 0.05f).coerceIn(0.05f, 1.00f))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(ekfGpsR = (s.engineer.ekfGpsR + 0.05f).coerceIn(0.05f, 1.00f))) }
                    },
                )
                EngineerStepperRow(
                    label = "IMU Notch / LPF Kesim Frekansı",
                    valueText = "${eng.imuNotchHz} Hz",
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(imuNotchHz = (s.engineer.imuNotchHz - 2).coerceIn(18, 65))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(imuNotchHz = (s.engineer.imuNotchHz + 2).coerceIn(18, 65))) }
                    },
                )
                EngineerStepperRow(
                    label = "48 kHz Akustik Rüzgar Kapısı",
                    valueText = "${eng.fftWindGateDb} dB",
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(fftWindGateDb = (s.engineer.fftWindGateDb - 2).coerceIn(-60, -20))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(fftWindGateDb = (s.engineer.fftWindGateDb + 2).coerceIn(-60, -20))) }
                    },
                )
                EngineerStepperRow(
                    label = "HPS Akustik Harmonik Sayısı",
                    valueText = "${eng.fftHarmonicsCount} H",
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(fftHarmonicsCount = (s.engineer.fftHarmonicsCount - 1).coerceIn(2, 6))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(fftHarmonicsCount = (s.engineer.fftHarmonicsCount + 1).coerceIn(2, 6))) }
                    },
                )
                Text("CANLI BODE FİLTRE TEPKİSİ & EKF FÜZYON DENGESİ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(scheme.bg, RoundedCornerShape(4.dp))
                        .border(1.dp, scheme.line, RoundedCornerShape(4.dp))
                        .padding(8.dp),
                ) {
                    val notchNorm = ((eng.imuNotchHz - 18f) / (65f - 18f)).coerceIn(0.1f, 0.9f)
                    val lpfPath = Path()
                    val n = 40
                    for (i in 0 until n) {
                        val f = i / (n - 1f)
                        val lowpass = 1f / (1f + f * f * 2.2f)
                        val notchDip = 0.72f * exp(-((f - notchNorm) * 14f) * ((f - notchNorm) * 14f))
                        val mag = (lowpass * (1f - notchDip)).coerceIn(0.05f, 1f)
                        val x = f * size.width
                        val y = size.height * (1f - mag)
                        if (i == 0) lpfPath.moveTo(x, y) else lpfPath.lineTo(x, y)
                    }
                    drawLine(scheme.line.copy(alpha = 0.45f), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 1f)
                    drawPath(lpfPath, scheme.cyan, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                    // EKF Q / R füzyon oranı çizgisi (amber)
                    val ekfTrustImu = (eng.ekfGpsR / (eng.ekfProcessQ + eng.ekfGpsR).coerceAtLeast(0.01f)).coerceIn(0.1f, 0.95f)
                    val cutX = size.width * notchNorm
                    drawLine(scheme.amber, Offset(cutX, 0f), Offset(cutX, size.height), 1.4f)
                    drawRect(scheme.green.copy(alpha = 0.35f), Offset(0f, size.height - 6f), androidx.compose.ui.geometry.Size(size.width * ekfTrustImu, 6f))
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionFrame(title = "GPS HIZ KALİBRASYONU, TERMAL & OLED", scheme = scheme) {
                EngineerStepperRow(
                    label = "GPS Hız Ölçek Düzeltmesi",
                    valueText = "%+.1f%%".format(eng.gpsSpeedCorrectionPct),
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(gpsSpeedCorrectionPct = (s.engineer.gpsSpeedCorrectionPct - 0.5f).coerceIn(-5.0f, 5.0f))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(gpsSpeedCorrectionPct = (s.engineer.gpsSpeedCorrectionPct + 0.5f).coerceIn(-5.0f, 5.0f))) }
                    },
                )
                EngineerStepperRow(
                    label = "Dinamik Lastik Çevre Trim'i",
                    valueText = "%+.1f%%".format(eng.tireTrimPct),
                    scheme = scheme,
                    onMinus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(tireTrimPct = (s.engineer.tireTrimPct - 0.5f).coerceIn(-3.0f, 3.0f))) }
                    },
                    onPlus = {
                        haptics?.play(HapticEvent.DETENT_STEP)
                        systemStore.update { s -> s.copy(engineer = s.engineer.copy(tireTrimPct = (s.engineer.tireTrimPct + 0.5f).coerceIn(-3.0f, 3.0f))) }
                    },
                )

                Text("KARA KUTU KAYIT FREKANSI", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 25, 50).forEach { hz ->
                        EngineerChip("$hz Hz", eng.blackboxRateHz == hz, scheme, Modifier.weight(1f)) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            systemStore.update { s -> s.copy(engineer = s.engineer.copy(blackboxRateHz = hz)) }
                        }
                    }
                }

                Text("TERMAL HEDEF FPS TAVANI", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FPS_OPTIONS.forEach { fps ->
                        EngineerChip("${fps} Hz", eng.thermalMaxFps == fps, scheme, Modifier.weight(1f)) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            systemStore.update { s -> s.copy(engineer = s.engineer.copy(thermalMaxFps = fps)) }
                        }
                    }
                }

                Text("OLED PİKSEL KAYDIRMA ARALIĞI", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OLED_SHIFT_OPTIONS.forEach { sec ->
                        val label = if (sec == 0) "KAPALI" else "${sec} sn"
                        EngineerChip(label, eng.oledShiftIntervalSec == sec, scheme, Modifier.weight(1f)) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            systemStore.update { s -> s.copy(engineer = s.engineer.copy(oledShiftIntervalSec = sec)) }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .background(scheme.bg, RoundedCornerShape(4.dp))
                        .border(1.dp, scheme.line, RoundedCornerShape(4.dp))
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            systemStore.resetEngineerDefaults()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("FABRİKA VARSAYILANI", style = CockpitTokens.stripLabel, color = scheme.ink)
                }
                Box(
                    modifier = Modifier
                        .height(56.dp)
                        .background(scheme.amber.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                        .border(1.dp, scheme.amber, RoundedCornerShape(4.dp))
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            onToggleUnlocked(false)
                        }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("KİLİTLE", style = CockpitTokens.stripLabel, color = scheme.amber)
                }
            }
        }
    }
}

@Composable
private fun EngineerStepperRow(
    label: String,
    valueText: String,
    scheme: TftColorScheme,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .background(scheme.bg, shape)
            .border(1.dp, scheme.line, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = CockpitTokens.monoMicro, color = scheme.ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(56.dp).border(1.dp, scheme.line, shape).clickable(onClick = onMinus), contentAlignment = Alignment.Center) {
            Text("−", style = CockpitTokens.navDistance, color = scheme.ink)
        }
        Text(valueText, style = CockpitTokens.sideLabel.live().copy(fontWeight = FontWeight.Bold), color = scheme.cyan)
        Box(Modifier.size(56.dp).border(1.dp, scheme.line, shape).clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
            Text("+", style = CockpitTokens.navDistance, color = scheme.ink)
        }
    }
}

@Composable
private fun EngineerChip(label: String, selected: Boolean, scheme: TftColorScheme, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .background(if (selected) scheme.accent.copy(alpha = 0.2f) else scheme.bg, shape)
            .border(1.dp, if (selected) scheme.accent else scheme.line, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CockpitTokens.monoMicro.live().copy(fontWeight = FontWeight.Bold), color = if (selected) scheme.accent else scheme.ink)
    }
}
