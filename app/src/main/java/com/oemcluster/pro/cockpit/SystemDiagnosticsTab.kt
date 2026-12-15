package com.oemcluster.pro.cockpit

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.bridge.RustBridge
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.MotoCrossBackupPayload
import com.oemcluster.pro.platform.TftHaptics
import com.oemcluster.pro.platform.applyKeepScreenOn
import com.oemcluster.pro.platform.decodeBackupJson
import com.oemcluster.pro.platform.encodeBackupJson
import com.oemcluster.pro.platform.inspectPermissions
import com.oemcluster.pro.platform.readTextFromUri
import com.oemcluster.pro.platform.readThermalStatus
import com.oemcluster.pro.platform.writeTextToUri

/**
 * SİSTEM -> 5C TEŞHİS & VERİ alt sekmesi.
 * // TODO(rust-ffi): diagnostics_snapshot (IMU/wgpu p50-p99 çerçeve gecikmeleri)
 */
@Composable
fun SystemDiagnosticsTab(
    activeTheme: TftThemeId,
    activeBike: BikeMechanicalProfile,
    prefs: ClusterPreferences,
    telemetry: UnifiedTelemetryState,
    systemStore: SystemPreferencesStore,
    haptics: TftHaptics?,
    onSelectTheme: (TftThemeId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = CockpitTokens.scheme()
    val context = LocalContext.current
    val diag = remember(prefs) { AppPreferencesRepository.diagnostics() }
    val perm = remember { inspectPermissions(context) }
    val sysPrefs = systemStore.state
    val thermal = remember(sysPrefs.engineer.thermalMaxFps) {
        readThermalStatus(context, sysPrefs.engineer.thermalMaxFps)
    }
    val runtime = Runtime.getRuntime()
    val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).coerceAtLeast(1)
    val maxMb = (runtime.maxMemory() / (1024 * 1024)).coerceAtLeast(1)
    var backupStatus by remember { mutableStateOf("SAF .mcbackup hazır · v${diag.schemaVersion} geçiş doğrulandı") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val payload = MotoCrossBackupPayload(
            themeKey = activeTheme.key,
            activeBikeId = activeBike.profileId,
            iceName = sysPrefs.iceCard.riderName,
            iceBloodType = sysPrefs.iceCard.bloodType,
            iceAllergies = sysPrefs.iceCard.allergies,
            icePhone = sysPrefs.iceCard.emergencyPhone1,
            useMph = prefs.useMph,
            useFahrenheit = prefs.useFahrenheit,
            clock24h = prefs.clock24h,
            keepScreenOn = prefs.keepScreenOn,
            focusLockSpeedKmh = sysPrefs.focusLockSpeedKmh,
        )
        val res = writeTextToUri(context, uri, encodeBackupJson(payload))
        backupStatus = if (res.isSuccess) "Yedek .mcbackup olarak dışa aktarıldı ✓" else "Dışa aktarma hatası"
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val textRes = readTextFromUri(context, uri)
        val parsed = textRes.mapCatching { decodeBackupJson(it).getOrThrow() }
        parsed.onSuccess { p ->
            TftThemeId.fromKey(p.themeKey)?.let(onSelectTheme)
            AppPreferencesRepository.update { cur ->
                cur.copy(
                    useMph = p.useMph,
                    useFahrenheit = p.useFahrenheit,
                    clock24h = p.clock24h,
                    keepScreenOn = p.keepScreenOn,
                )
            }
            applyKeepScreenOn(context as? Activity, p.keepScreenOn)
            systemStore.update { cur ->
                cur.copy(
                    focusLockSpeedKmh = p.focusLockSpeedKmh,
                    iceCard = cur.iceCard.copy(
                        riderName = p.iceName,
                        bloodType = p.iceBloodType,
                        allergies = p.iceAllergies,
                        emergencyPhone1 = p.icePhone,
                    ),
                )
            }
            backupStatus = "Yedek başarıyla geri yüklendi ✓"
        }.onFailure { err ->
            backupStatus = "Geçersiz dosya: ${err.message ?: "Hata"}"
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.green.copy(alpha = 0.14f), CutCornerShape(6.dp))
                    .border(1.dp, scheme.green, CutCornerShape(6.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("INTERNET İZNİ: YOK · %100 OFFLINE", style = CockpitTokens.sideLabel.copy(fontWeight = FontWeight.Bold), color = scheme.green)
                    Text("com.oemcluster.pro · v7.0.0 (70000) · Şema v${diag.schemaVersion}", style = CockpitTokens.monoMicro, color = scheme.ink)
                }
                Text("${diag.documentBytes} B", style = CockpitTokens.monoMicro.live(), color = scheme.green)
            }

            SectionFrame(title = "CANLI DONANIM & TELEMETRİ SAĞLIĞI", scheme = scheme) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiagTile("GPS UYDU / HDOP", "${telemetry.gpsSatelliteCount} sat · ${"%.1f".format(telemetry.gpsHorizontalAccuracyM)} m", scheme.cyan, scheme, Modifier.weight(1f))
                    DiagTile("HIZ KAYNAĞI", if (telemetry.gpsSpeedSourceBlend > 0.5) "GNSS DOPPLER" else "EKF 400 Hz", scheme.ink, scheme, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiagTile("TERMAL & FPS", "${thermal.label} · ${thermal.recommendedFps} Hz", scheme.amber, scheme, Modifier.weight(1f))
                    DiagTile("JVM BELLEK", "$usedMb / $maxMb MB", scheme.ink, scheme, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DiagTile("RUST ÇEKİRDEK", if (RustBridge.available) "JNI AKTİF" else "FALLBACK", if (RustBridge.available) scheme.green else scheme.amber, scheme, Modifier.weight(1f))
                    DiagTile("v6→v7 YEDEK", "${diag.backupKeys.size} kayıt · ${diag.documentChars} kr", scheme.dimInk, scheme, Modifier.weight(1f))
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionFrame(title = "ANDROID İZİN MATRİSİ (CRASH-SAFE)", scheme = scheme) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PermissionBadge("GPS", perm.fineLocation, scheme, Modifier.weight(1f))
                    PermissionBadge("MİK 48k", perm.recordAudio, scheme, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PermissionBadge("HAPTİK", perm.vibrate, scheme, Modifier.weight(1f))
                    PermissionBadge("IMU 400Hz", perm.highRateSensors, scheme, Modifier.weight(1f))
                }
            }

            SectionFrame(title = "SAF .MCBACKUP YEDEK & GERİ YÜKLEME", scheme = scheme) {
                Text(backupStatus, style = CockpitTokens.monoMicro, color = scheme.cyan)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(scheme.accent, RoundedCornerShape(4.dp))
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            exportLauncher.launch("motocross-v7.mcbackup")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = ".mcbackup DIŞA AKTAR (SAF)",
                        style = CockpitTokens.stripLabel.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF0A0D10),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(scheme.bg, RoundedCornerShape(4.dp))
                        .border(1.dp, scheme.line, RoundedCornerShape(4.dp))
                        .clickable {
                            haptics?.play(HapticEvent.KEY_CLICK)
                            importLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(".mcbackup GERİ YÜKLE (SAF)", style = CockpitTokens.stripLabel, color = scheme.ink)
                }
            }
        }
    }
}

@Composable
private fun DiagTile(label: String, value: String, color: Color, scheme: TftColorScheme, modifier: Modifier) {
    Column(
        modifier = modifier
            .background(scheme.bg, RoundedCornerShape(4.dp))
            .border(1.dp, scheme.line, RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(label, style = CockpitTokens.monoMicro.copy(fontSize = 9.sp), color = scheme.dimInk)
        Text(value, style = CockpitTokens.sideLabel.live().copy(fontWeight = FontWeight.Bold), color = color, maxLines = 1)
    }
}

@Composable
private fun PermissionBadge(name: String, granted: Boolean, scheme: TftColorScheme, modifier: Modifier) {
    val badgeColor = if (granted) scheme.green else scheme.amber
    Row(
        modifier = modifier
            .height(52.dp)
            .background(scheme.bg, RoundedCornerShape(4.dp))
            .border(1.dp, badgeColor.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(name, style = CockpitTokens.monoMicro, color = scheme.ink)
        Text(if (granted) "İZİNLİ" else "KAPALI", style = CockpitTokens.monoMicro.copy(fontWeight = FontWeight.Bold), color = badgeColor)
    }
}
