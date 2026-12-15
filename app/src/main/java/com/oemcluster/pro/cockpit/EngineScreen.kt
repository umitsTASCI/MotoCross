package com.oemcluster.pro.cockpit

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.runtime.SimulationController
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge

/**
 * MOD 2 (`MOTOR`): 4 mühendislik alt sekmeli kokpit tezgahı.
 * - 2A `SİMÜLASYON`: Canlı OEM kadran + yaylı gaz/fren + quick-shifter + 6 senaryo
 * - 2B `AKTARMA & WHAT-IF`: Dişli/lastik oranları (Rust EngineCalc FFI)
 * - 2C `DYNO & PERFORMANS`: Road Dyno Canvas + Drag/Fren kronometreleri + 3 sektör
 * - 2D `KALİBRASYON`: 3 sn su terazisi + 32-bant akustik FFT + GPS vites auto-learn
 */
@Composable
fun EngineScreen(
    simulation: SimulationController = remember { SimulationController() },
    activeScenario: SimulationScenario? = null,
    audioBridge: MotoAudioBridge? = null,
    haptics: TftHaptics? = null,
    reduceMotion: Boolean = false,
    micEnabled: Boolean = false,
    onSelectScenario: (SimulationScenario) -> Unit = { scenario ->
        simulation.start()
        simulation.selectGear(scenario.targetGear)
        simulation.setSpeed(scenario.targetSpeedKmh.toFloat())
        simulation.setLean(scenario.targetLeanDeg)
        simulation.setWheelie(scenario.targetWheelieDeg)
    },
    onToggleAcousticMic: (Boolean) -> Unit = {},
    onOpenInRide: () -> Unit = {},
) {
    val scheme = CockpitTokens.scheme()
    val prefs by AppPreferencesRepository.state.collectAsState()
    val activeBike by BikeDatabaseRepository.activeBikeProfile.collectAsState()
    val telemetry by NativeTelemetryEngineBridge.telemetryState.collectAsState()
    val catalog = remember(prefs.customGauges) { OemGaugeCatalog.fullCatalog(prefs.customGauges) }
    val selectedIndex = remember(catalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex) {
        OemGaugeCatalog.resolveSelectedIndex(catalog, prefs.selectedGaugeSkinId, prefs.selectedGaugeIndex)
    }
    val spec = catalog[selectedIndex]

    var activeTab by remember { mutableStateOf(MotorSubTab.SIMULATION) }
    var audioEnabled by remember { mutableStateOf(false) }

    BackHandler(enabled = activeTab != MotorSubTab.SIMULATION) {
        activeTab = MotorSubTab.SIMULATION
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(scheme.panel)
                .border(1.dp, scheme.line)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MotorSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
                val tabColor = if (selected) scheme.accent else scheme.dimInk
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 6.dp)
                        .background(
                            if (selected) scheme.accent.copy(alpha = 0.16f) else scheme.bg,
                            RoundedCornerShape(CockpitTokens.sharpCorner),
                        )
                        .border(
                            1.dp,
                            if (selected) scheme.accent else scheme.line,
                            RoundedCornerShape(CockpitTokens.sharpCorner),
                        )
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            activeTab = tab
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${tab.shortCode} · ${tab.title}",
                        style = CockpitTokens.stripLabel.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = tabColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = "${activeBike.brand} ${activeBike.modelName} · ${activeBike.displacementCc}cc",
                    style = CockpitTokens.monoMicro,
                    color = scheme.dimInk,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                MotorSubTab.SIMULATION -> MotorSimulationTab(
                    simulation = simulation,
                    activeBike = activeBike,
                    spec = spec,
                    prefs = prefs,
                    telemetry = telemetry,
                    activeScenario = activeScenario,
                    audioEnabled = audioEnabled,
                    audioBridge = audioBridge,
                    haptics = haptics,
                    reduceMotion = reduceMotion,
                    onToggleAudio = { audioEnabled = !audioEnabled },
                    onSelectScenario = onSelectScenario,
                    onOpenInRide = onOpenInRide,
                )

                MotorSubTab.GEARING -> MotorGearingTab(
                    activeBike = activeBike,
                    haptics = haptics,
                )

                MotorSubTab.DYNO -> MotorDynoTab(
                    activeBike = activeBike,
                    prefs = prefs,
                    telemetry = telemetry,
                    haptics = haptics,
                )

                MotorSubTab.CALIBRATION -> MotorCalibrationTab(
                    activeBike = activeBike,
                    telemetry = telemetry,
                    micEnabled = micEnabled,
                    haptics = haptics,
                    onToggleAcousticMic = onToggleAcousticMic,
                )
            }
        }
    }
}
