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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.ignition.IgnitionSettings
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge

/**
 * MOD 5 (`SİSTEM`): 3 alt bölümlü kokpit yönetim merkezi.
 * - 5A `SÜRÜCÜ AYARLARI`: 7 tema paleti, kontak/haptic, birimler, gidon tuşları, ICE kart
 * - 5B `MÜHENDİS`: kilitli EKF/IMU/FFT/Termal/OLED ayarları
 * - 5C `TEŞHİS & VERİ`: canlı sağlık kartları, izin matrisi ve SAF `.mcbackup`
 */
@Composable
fun SystemScreen(
    activeTheme: TftThemeId,
    ignitionSettings: IgnitionSettings,
    systemStore: SystemPreferencesStore,
    haptics: TftHaptics?,
    onSelectTheme: (TftThemeId) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
) {
    val scheme = CockpitTokens.scheme()
    val prefs by AppPreferencesRepository.state.collectAsState()
    val activeBike by BikeDatabaseRepository.activeBikeProfile.collectAsState()
    val telemetry by NativeTelemetryEngineBridge.telemetryState.collectAsState()
    val language by LocalizationManager.currentLanguage.collectAsState()

    var activeTab by remember { mutableStateOf(SystemSubTab.RIDER) }
    var engineerUnlocked by remember { mutableStateOf(false) }

    BackHandler(enabled = activeTab != SystemSubTab.RIDER) {
        activeTab = SystemSubTab.RIDER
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
            SystemSubTab.entries.forEach { tab ->
                val selected = activeTab == tab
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
                        color = if (selected) scheme.accent else scheme.dimInk,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = activeTheme.label,
                    style = CockpitTokens.monoMicro,
                    color = scheme.accent,
                    maxLines = 1,
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                SystemSubTab.RIDER -> SystemRiderSettingsTab(
                    activeTheme = activeTheme,
                    prefs = prefs,
                    language = language,
                    ignitionSettings = ignitionSettings,
                    systemStore = systemStore,
                    haptics = haptics,
                    onSelectTheme = onSelectTheme,
                    onKeepScreenOnChanged = onKeepScreenOnChanged,
                )

                SystemSubTab.ENGINEER -> SystemEngineerTab(
                    systemStore = systemStore,
                    haptics = haptics,
                    unlocked = engineerUnlocked,
                    onToggleUnlocked = { engineerUnlocked = it },
                )

                SystemSubTab.DIAGNOSTICS -> SystemDiagnosticsTab(
                    activeTheme = activeTheme,
                    activeBike = activeBike,
                    prefs = prefs,
                    telemetry = telemetry,
                    systemStore = systemStore,
                    haptics = haptics,
                    onSelectTheme = onSelectTheme,
                )
            }
        }
    }
}
