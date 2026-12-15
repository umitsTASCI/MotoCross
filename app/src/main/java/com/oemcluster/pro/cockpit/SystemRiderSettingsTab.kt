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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.ignition.IgnitionMode
import com.oemcluster.pro.ignition.IgnitionSettings
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics

private val BLOOD_TYPES = listOf("A Rh+", "A Rh-", "B Rh+", "0 Rh+", "0 Rh-", "AB Rh+")
private val FOCUS_SPEED_OPTIONS = listOf(20, 30, 50, 0)
private val UI_LANGUAGES = listOf(AppLanguage.TR, AppLanguage.EN, AppLanguage.DE, AppLanguage.IT)

/**
 * SİSTEM -> 5A SÜRÜCÜ AYARLARI alt sekmesi.
 * 7 tema paleti, kontak/haptic/wake-lock, birimler, gidon tuşu eşleme ve ICE acil kart düzenleyici sunar.
 */
@Composable
fun SystemRiderSettingsTab(
    activeTheme: TftThemeId,
    prefs: ClusterPreferences,
    language: AppLanguage,
    ignitionSettings: IgnitionSettings,
    systemStore: SystemPreferencesStore,
    haptics: TftHaptics?,
    onSelectTheme: (TftThemeId) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CockpitTokens.scheme()
    val sysPrefs = systemStore.state
    var igMode by remember { mutableStateOf(ignitionSettings.mode) }
    var igSkip by remember { mutableStateOf(ignitionSettings.skipIgnition) }
    var igSilent by remember { mutableStateOf(ignitionSettings.silentStart) }
    var igHaptic by remember { mutableStateOf(ignitionSettings.hapticEnabled) }
    var igReduce by remember { mutableStateOf(ignitionSettings.reduceMotionOverride) }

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
            SectionFrame(title = "7 RESMİ TFT TEMA PALETİ", scheme = scheme) {
                TftColorScheme.All.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { pal ->
                            val selected = pal.id == activeTheme
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .background(
                                        if (selected) scheme.panelRaised else scheme.bg,
                                        CutCornerShape(4.dp),
                                    )
                                    .border(1.dp, if (selected) scheme.accent else scheme.line, CutCornerShape(4.dp))
                                    .clickable {
                                        haptics?.play(HapticEvent.KEY_CLICK)
                                        onSelectTheme(pal.id)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    SwatchDot(pal.bg, scheme.line)
                                    SwatchDot(pal.accent, scheme.line)
                                    SwatchDot(pal.cyan, scheme.line)
                                }
                                Text(
                                    text = compactThemeLabel(pal.id),
                                    style = CockpitTokens.monoMicro.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                    color = if (selected) scheme.accent else scheme.ink,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (pair.size == 1) Box(modifier = Modifier.weight(1f))
                    }
                }
            }

            SectionFrame(title = "KONTAK, HAPTİK & EKRAN", scheme = scheme) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeChoiceChip("OTOMATİK KONTAK", igMode == IgnitionMode.AUTO, scheme, Modifier.weight(1f)) {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        igMode = IgnitionMode.AUTO
                        ignitionSettings.mode = IgnitionMode.AUTO
                    }
                    ModeChoiceChip("İNTERAKTİF ANAHTAR", igMode == IgnitionMode.MANUAL, scheme, Modifier.weight(1f)) {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        igMode = IgnitionMode.MANUAL
                        ignitionSettings.mode = IgnitionMode.MANUAL
                    }
                }
                SettingToggleRow("Kontağı Atla", "Uygulama doğrudan SÜRÜŞ ile açılır", igSkip, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    igSkip = it
                    ignitionSettings.skipIgnition = it
                }
                SettingToggleRow("Sessiz Başlangıç", "Yakıt pompası/marş sesini kapat", igSilent, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    igSilent = it
                    ignitionSettings.silentStart = it
                }
                SettingToggleRow("TFT Haptic Titreşim", "Vites/detent/marş dokunsal geri bildirimi", igHaptic, scheme) {
                    igHaptic = it
                    ignitionSettings.hapticEnabled = it
                    if (it) haptics?.play(HapticEvent.KEY_CLICK)
                }
                SettingToggleRow("Hareketi Azalt", "Sweep ve vites flaş animasyonlarını kapat", igReduce, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    igReduce = it
                    ignitionSettings.reduceMotionOverride = it
                }
                SettingToggleRow("Ekranı Açık Tut (Wake Lock)", "Sürüş sırasında ekran kapanmasın", prefs.keepScreenOn, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    AppPreferencesRepository.update { p -> p.copy(keepScreenOn = it) }
                    onKeepScreenOnChanged(it)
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
            SectionFrame(title = "BİRİMLER, ODAK KİLİDİ & DİL", scheme = scheme) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeChoiceChip(if (prefs.useMph) "MPH" else "KM/H", prefs.useMph, scheme, Modifier.weight(1f)) {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        AppPreferencesRepository.update { it.copy(useMph = !it.useMph) }
                    }
                    ModeChoiceChip(if (prefs.useFahrenheit) "°F" else "°C", prefs.useFahrenheit, scheme, Modifier.weight(1f)) {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        AppPreferencesRepository.update { it.copy(useFahrenheit = !it.useFahrenheit) }
                    }
                    ModeChoiceChip(if (prefs.clock24h) "24 SAAT" else "12 SAAT", !prefs.clock24h, scheme, Modifier.weight(1f)) {
                        haptics?.play(HapticEvent.KEY_CLICK)
                        AppPreferencesRepository.update { it.copy(clock24h = !it.clock24h) }
                    }
                }
                SettingToggleRow("Soğuk Motor Sanal Redline", "65°C altında koruma limiti göster", sysPrefs.coldRedlineEnabled, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    systemStore.update { s -> s.copy(coldRedlineEnabled = it) }
                }
                SettingToggleRow("OEM Hız Sapması (ECE-R39)", "Gerçek GPS hızı yerine fabrika sapması", prefs.useOemSpeedBias, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    AppPreferencesRepository.update { p -> p.copy(useOemSpeedBias = it) }
                }

                Text("YÜKSEK HIZ ODAK KİLİDİ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FOCUS_SPEED_OPTIONS.forEach { kmh ->
                        val label = if (kmh == 0) "KAPALI" else "$kmh km/h"
                        ModeChoiceChip(label, sysPrefs.focusLockSpeedKmh == kmh, scheme, Modifier.weight(1f)) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            systemStore.update { s -> s.copy(focusLockSpeedKmh = kmh) }
                        }
                    }
                }

                Text("UYGULAMA DİLİ", style = CockpitTokens.monoMicro, color = scheme.dimInk)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UI_LANGUAGES.forEach { lang ->
                        ModeChoiceChip(lang.code.uppercase(), language == lang, scheme, Modifier.weight(1f)) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            LocalizationManager.setLanguage(lang)
                            AppPreferencesRepository.update { p -> p.copy(languageCode = lang.code) }
                        }
                    }
                }
            }

            SectionFrame(title = "FİZİKSEL SES / BT GİDON TUŞLARI", scheme = scheme) {
                HandlebarActionCycleRow("Ses + / Gidon Yukarı", sysPrefs.volUpAction, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    val entries = HandlebarKeyAction.entries
                    val next = entries[(sysPrefs.volUpAction.ordinal + 1) % entries.size]
                    systemStore.update { s -> s.copy(volUpAction = next) }
                }
                HandlebarActionCycleRow("Ses − / Gidon Aşağı", sysPrefs.volDownAction, scheme) {
                    haptics?.play(HapticEvent.KEY_CLICK)
                    val entries = HandlebarKeyAction.entries
                    val next = entries[(sysPrefs.volDownAction.ordinal + 1) % entries.size]
                    systemStore.update { s -> s.copy(volDownAction = next) }
                }
            }

            SectionFrame(title = "ACİL DURUM (ICE) KARTI DÜZENLEYİCİ", scheme = scheme) {
                val ice = sysPrefs.iceCard
                IceField("SÜRÜCÜ AD SOYAD", ice.riderName, scheme) { txt ->
                    systemStore.update { s -> s.copy(iceCard = s.iceCard.copy(riderName = txt)) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BLOOD_TYPES.forEach { blood ->
                        ModeChoiceChip(blood, ice.bloodType == blood, scheme, Modifier.weight(1f)) {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            systemStore.update { s -> s.copy(iceCard = s.iceCard.copy(bloodType = blood)) }
                        }
                    }
                }
                IceField("ALERJİ / TIBBİ NOT", ice.allergies, scheme) { txt ->
                    systemStore.update { s -> s.copy(iceCard = s.iceCard.copy(allergies = txt)) }
                }
                IceField("ACİL DURUM TELEFONU", ice.emergencyPhone1, scheme) { txt ->
                    systemStore.update { s -> s.copy(iceCard = s.iceCard.copy(emergencyPhone1 = txt)) }
                }
            }
        }
    }
}

@Composable
internal fun SectionFrame(
    title: String,
    scheme: TftColorScheme,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(scheme.panel, CutCornerShape(6.dp))
            .border(1.dp, scheme.line, CutCornerShape(6.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = CockpitTokens.sideLabel.copy(fontWeight = FontWeight.Bold), color = scheme.dimInk)
        content()
    }
}

private fun compactThemeLabel(id: TftThemeId): String = when (id) {
    TftThemeId.DEUTERANOPIA -> "RK · DEUTERAN"
    TftThemeId.PROTANOPIA -> "RK · PROTAN"
    TftThemeId.TRITANOPIA -> "RK · TRİTAN"
    else -> id.label
}

@Composable
private fun SwatchDot(color: Color, border: Color) {
    Box(
        modifier = Modifier
            .size(11.dp)
            .background(color, RoundedCornerShape(2.dp))
            .border(1.dp, border, RoundedCornerShape(2.dp)),
    )
}

@Composable
private fun ModeChoiceChip(
    label: String,
    selected: Boolean,
    scheme: TftColorScheme,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .background(if (selected) scheme.accent.copy(alpha = 0.2f) else scheme.bg, RoundedCornerShape(4.dp))
            .border(1.dp, if (selected) scheme.accent else scheme.line, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = CockpitTokens.monoMicro.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) scheme.accent else scheme.ink,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    scheme: TftColorScheme,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(if (checked) scheme.panelRaised else scheme.bg, RoundedCornerShape(4.dp))
            .border(1.dp, if (checked) scheme.accent else scheme.line, RoundedCornerShape(4.dp))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (checked) {
            Box(Modifier.width(3.dp).height(34.dp).background(scheme.accent))
            Spacer(Modifier.width(8.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = CockpitTokens.sideLabel.copy(fontWeight = FontWeight.SemiBold), color = scheme.ink)
            Text(subtitle, style = CockpitTokens.monoMicro.copy(fontSize = 10.sp), color = scheme.dimInk)
        }
        Box(
            modifier = Modifier
                .background(if (checked) scheme.accent else scheme.panel, RoundedCornerShape(2.dp))
                .border(1.dp, if (checked) scheme.accent else scheme.line, RoundedCornerShape(2.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = if (checked) "AÇIK" else "KAPALI",
                style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.Bold),
                color = if (checked) Color(0xFF0A0D10) else scheme.dimInk,
            )
        }
    }
}

@Composable
private fun HandlebarActionCycleRow(
    title: String,
    action: HandlebarKeyAction,
    scheme: TftColorScheme,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(scheme.bg, RoundedCornerShape(4.dp))
            .border(1.dp, scheme.line, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = CockpitTokens.sideLabel, color = scheme.ink)
        Text(action.label, style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.Bold), color = scheme.cyan)
    }
}

@Composable
private fun IceField(
    label: String,
    value: String,
    scheme: TftColorScheme,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = CockpitTokens.monoMicro) },
        singleLine = true,
        textStyle = CockpitTokens.sideLabel.copy(color = scheme.ink),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = scheme.accent,
            unfocusedBorderColor = scheme.line,
            focusedLabelColor = scheme.accent,
            unfocusedLabelColor = scheme.dimInk,
            cursorColor = scheme.accent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
