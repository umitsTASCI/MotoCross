package com.oemcluster.pro.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PersistableBundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.BuildConfig
import com.oemcluster.pro.data.AppPreferencesRepository
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.runtime.AdminSession
import com.oemcluster.pro.runtime.ShadowMode
import com.oemcluster.pro.runtime.SimulationController
import com.oemcluster.pro.sensors.GpsSpeedMonitor
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Admin / teşhis paneli.
 *
 * Yalnızca [AdminSession] kilidi açıkken görünür; açma hareketi Simülatör
 * sekmesindeki satır etiketine altı saniye içinde yedi dokunuştur. Panel
 * **ağa çıkmaz**: bütün değerler cihazdan, Kotlin/JNI durumundan ve yerel
 * prefs dosyasından okunur. Bu yüzden uygulamanın `INTERNET` izni yoktur ve
 * olmayacaktır.
 */
@Composable
fun AdminTab(
    admin: AdminSession,
    prefs: ClusterPreferences,
    language: AppLanguage,
    simulation: SimulationController
) {
    val context = LocalContext.current
    val snapshot by produceState(initialValue = collectAdminSnapshot(context)) {
        while (true) {
            value = collectAdminSnapshot(context)
            delay(2_000)
        }
    }
    val missingKeys = remember(language) { LocalizationManager.missingKeysFor(language) }
    val totalKeys = remember { LocalizationManager.keyCount() }

    var copied by remember { mutableStateOf(false) }
    var copiedDocument by remember { mutableStateOf<String?>(null) }
    var copiedCsv by remember { mutableStateOf(false) }
    var shadowOn by remember { mutableStateOf(ShadowMode.isEnabled) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    LaunchedEffect(copiedCsv) {
        if (copiedCsv) {
            delay(2_000)
            copiedCsv = false
        }
    }
    // Pano kalıcı bir sızıntı yüzeyidir: panoyu okuyan klavye/öneri
    // uygulamaları belgeyi görebilir. Kopyalanan JSON 45 saniye sonra
    // kendiliğinden silinir; hâlâ bizim metnimiz duruyorsa temizlenir.
    LaunchedEffect(copiedDocument) {
        val document = copiedDocument ?: return@LaunchedEffect
        delay(45_000)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val current = clipboard?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.text
        if (current == document) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            }
            copiedDocument = null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(13.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item {
            AdminHeader(snapshot)
        }

        item {
            CcPanel(
                title = "🔓  OTURUM",
                subtitle = "Yalnızca bellekte: süreç kapanınca panel kendiliğinden kilitlenir"
            ) {
                AdminRow("DURUM", if (admin.isUnlocked) "AÇIK" else "KİLİTLİ", CcColors.green)
                AdminRow(
                    "AÇMA HAREKETİ",
                    "Simülatör sekmesinde \"Simülatörü etkinleştir\" etiketine " +
                        "${AdminSession.TAP_TARGET} dokunuş (${AdminSession.TAP_WINDOW_MS / 1000} sn içinde)"
                )
                AdminRow(
                    "SİMÜLASYON",
                    if (simulation.active) "AKTİF · test telemetrisi" else "KAPALI · gerçek sensörler",
                    if (simulation.active) CcColors.orange else CcColors.muted
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcSmallButton("PANELİ KİLİTLE", onClick = admin::lock, danger = true)
                    if (simulation.active) {
                        CcSmallButton("SİMÜLASYONU KAPAT", onClick = simulation::stop)
                    }
                }
            }
        }

        item {
            CcPanel(
                title = "🧱  SÜRÜM & CİHAZ",
                subtitle = "Derleme kimliği ve donanım künyesi"
            ) {
                AdminRow(
                    "SÜRÜM",
                    "${snapshot.versionName}  ·  kod ${snapshot.versionCode}",
                    CcColors.orange
                )
                AdminRow("PAKET", snapshot.packageName)
                AdminRow(
                    "DERLEME",
                    if (snapshot.debugBuild) "DEBUG (imzasız/imza anahtarı farklı)" else "RELEASE",
                    if (snapshot.debugBuild) CcColors.gold else CcColors.green
                )
                AdminRow("ABI", snapshot.abis)
                AdminRow("CİHAZ", snapshot.device)
                AdminRow("ANDROID", "API ${snapshot.sdkInt}  ·  ${Build.VERSION.RELEASE}")
                AdminRow("DİL", language.code.uppercase(Locale.US))
            }
        }

        item {
            CcPanel(
                title = "🔋  GÜÇ & TERMAL",
                subtitle = "Güneş altında şarjda 120 FPS telefonu ısıtır; durum burada görünür"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CcStatTile(
                        "PİL",
                        if (snapshot.batteryPercent >= 0) "${snapshot.batteryPercent}" else "—",
                        "%",
                        if (snapshot.batteryPercent in 0..15) CcColors.red else CcColors.green,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "SICAKLIK",
                        if (snapshot.batteryTempC.isNaN()) "—"
                        else String.format(Locale.US, "%.1f", snapshot.batteryTempC),
                        "°C",
                        if (snapshot.batteryTempC >= 42f) CcColors.red else CcColors.cyan,
                        Modifier.weight(1f)
                    )
                    CcStatTile(
                        "ŞARJ",
                        if (snapshot.charging) "VAR" else "YOK",
                        "",
                        if (snapshot.charging) CcColors.gold else CcColors.muted,
                        Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                AdminRow("TERMAL DURUM", snapshot.thermal, thermalTone(snapshot.thermal))
                AdminRow(
                    "BELLEK",
                    "${snapshot.heapUsedMb} / ${snapshot.heapMaxMb} MB  ·  " +
                        "${(snapshot.heapUsedMb * 100 / snapshot.heapMaxMb.coerceAtLeast(1))}%"
                )
            }
        }

        item {
            CcPanel(
                title = "🛰  SENSÖR HATTI",
                subtitle = "GNSS, C++20 EKF ve mikrofon hattının anlık durumu"
            ) {
                AdminRow(
                    "GNSS FIX",
                    if (snapshot.gpsFix) "VAR · ${String.format(Locale.US, "%.1f", snapshot.gpsAgeSec)} sn" +
                        "  ·  ±${String.format(Locale.US, "%.1f", snapshot.gpsAccuracyM)} m" +
                        "  ·  ${snapshot.satellites} uydu"
                    else "YOK · hız kaynağı beklemede",
                    if (snapshot.gpsFix) CcColors.green else CcColors.gold
                )
                AdminRow("HIZ KAYNAĞI", snapshot.gpsSource)
                AdminRow(
                    "C++ MOTOR",
                    if (snapshot.nativeEngine) "YÜKLENDİ · 400 Hz EKF + Sanal ECU" else "YÜKLENMEDİ · Kotlin yedeği",
                    if (snapshot.nativeEngine) CcColors.green else CcColors.red
                )
                AdminRow(
                    "SİMÜLASYON",
                    if (simulation.active) "AKTİF · GNSS ve IMU devre dışı" else "KAPALI"
                )
            }
        }

        item {
            CcPanel(
                title = "🕶  SHADOW",
                subtitle = "Rust cluster köprüsü — gizli teşhis"
            ) {
                val stats = snapshot.shadowStats
                val sessionDisabled = (stats?.getOrNull(10) ?: 0.0) > 0.5
                val disabledReason = stats?.getOrNull(11)?.toInt() ?: 0
                // `rust_available` (stats[12]) yalnız oturum açıkken true olur:
                // handle flag açılınca tembel yaratılır (docs/SHADOW_MODE.md §1.4).
                // Bu yüzden AÇ düğmesi handle'a değil, yüklenmiş kitaplığa bakar;
                // aksi hâlde ilk kurulumda düğme kapalı kalır ve flag hiç açılamaz.
                val rustReady =
                    (stats?.getOrNull(12) ?: if (snapshot.rustCluster) 1.0 else 0.0) > 0.5
                val rustLoaded = snapshot.nativeEngine && (snapshot.rustLibrary || rustReady)
                AdminRow(
                    "DURUM",
                    if (shadowOn) "AÇIK" else "KAPALI",
                    if (shadowOn) CcColors.green else CcColors.muted
                )
                AdminRow(
                    "RUST",
                    when {
                        !rustLoaded -> "YOK · rust_available=0"
                        rustReady -> "YÜKLENDİ · cluster API v1"
                        else -> "YÜKLENDİ · oturum kapalı"
                    },
                    if (rustLoaded) CcColors.green else CcColors.red
                )
                AdminRow(
                    "OTURUM",
                    when {
                        !sessionDisabled -> "AÇIK · watchdog beklemede"
                        disabledReason == 1 -> "KAPALI · adım bütçesi (>200 µs · %1)"
                        disabledReason == 2 -> "KAPALI · mismatch oranı (>%0.5)"
                        else -> "KAPALI · neden $disabledReason"
                    },
                    if (sessionDisabled) CcColors.red else CcColors.muted
                )
                AdminRow(
                    "KARELER",
                    "${shadowCount(stats, 0)} frames · ${shadowCount(stats, 1)} compared · " +
                        "${shadowCount(stats, 3)} skipped"
                )
                AdminRow(
                    "MISMATCH",
                    "${shadowCount(stats, 4)} parity · ${shadowCount(stats, 5)} transport · " +
                        "${shadowCount(stats, 2)} warmup"
                )
                AdminRow(
                    "ADIM",
                    "son ${shadowMicros(stats, 8)} µs · maks ${shadowMicros(stats, 9)} µs"
                )
                AdminRow(
                    "HALKA",
                    "${shadowCount(stats, 6)} satır · ${shadowCount(stats, 7)} taşma"
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = shadowHistogramText(snapshot.shadowHistogram),
                    color = CcColors.muted,
                    fontSize = 8.sp,
                    lineHeight = 10.5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShadowActionButton(
                        text = if (shadowOn) "KAPAT" else "AÇ",
                        enabled = rustLoaded,
                        danger = shadowOn,
                        onClick = {
                            if (!admin.isUnlocked) return@ShadowActionButton
                            shadowOn = ShadowMode.setEnabled(context, !shadowOn)
                        }
                    )
                    ShadowActionButton(
                        text = if (copiedCsv) "KOPYALANDI" else "CSV KOPYALA",
                        enabled = rustReady,
                        onClick = {
                            if (!admin.isUnlocked) return@ShadowActionButton
                            val liveStats = ShadowMode.stats()
                            val liveHistogram = ShadowMode.histogram()
                            if (liveStats != null && liveHistogram != null) {
                                val ring = ShadowMode.ringRows() ?: DoubleArray(0)
                                val csv = ShadowMode.buildCsv(
                                    liveStats,
                                    liveHistogram,
                                    ring,
                                    ring.size / 16
                                )
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as? ClipboardManager
                                if (clipboard != null) {
                                    val clip = ClipData.newPlainText("MotoCross shadow log", csv)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        clip.description.extras = PersistableBundle().apply {
                                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                        }
                                    }
                                    clipboard.setPrimaryClip(clip)
                                    copiedCsv = true
                                    copiedDocument = csv
                                }
                            }
                        }
                    )
                    ShadowActionButton(
                        text = "SIFIRLA",
                        enabled = rustReady,
                        onClick = {
                            if (!admin.isUnlocked) return@ShadowActionButton
                            ShadowMode.reset()
                        }
                    )
                }
            }
        }

        item {
            CcPanel(
                title = "🗄  DEPOLAMA",
                subtitle = "Tek JSON belgesi + yedekler; sürüş verisi buraya yazılmaz"
            ) {
                AdminRow(
                    "BELGE",
                    "${snapshot.documentBytes} bayt  ·  ${snapshot.documentChars} karakter",
                    CcColors.cyan
                )
                AdminRow(
                    "ŞEMA",
                    "v${snapshot.schemaVersion}  (APK v${prefs.schemaVersion})",
                    if (snapshot.schemaVersion == prefs.schemaVersion) CcColors.green else CcColors.red
                )
                AdminRow(
                    "YEDEKLER",
                    if (snapshot.backups.isEmpty()) "YOK"
                    else snapshot.backups.joinToString("  ·  ")
                )
                AdminRow("ÖZEL KADRAN", "${prefs.customGauges.size}")
                AdminRow("FAVORİ", "${prefs.favoriteSkinIds.size}")
                AdminRow(
                    "YERLEŞİM KAYDI",
                    "${prefs.customGauges.sumOf { gauge -> gauge.widgetLayouts.size }} bileşen konumu"
                )
            }
        }

        item {
            CcPanel(
                title = "🌐  ÇEVİRİ",
                subtitle = "Katalogdaki anahtarlar ve seçili dilde eksik olanlar"
            ) {
                AdminRow("DİL", "${language.nativeName}  ·  ${language.code}")
                AdminRow(
                    "ANAHTAR",
                    "$totalKeys katalog  ·  ${totalKeys - missingKeys.size} çevrildi",
                    if (missingKeys.isEmpty()) CcColors.green else CcColors.gold
                )
                AdminRow(
                    "EKSİK",
                    if (missingKeys.isEmpty()) "YOK"
                    else missingKeys.take(8).joinToString(", ") { it.name } +
                        if (missingKeys.size > 8) "  … +${missingKeys.size - 8}" else "",
                    if (missingKeys.isEmpty()) CcColors.green else CcColors.red
                )
            }
        }

        item {
            CcPanel(
                title = "📋  HAM BELGE",
                subtitle = "cluster_document içeriği; pano üzerinden hata raporuna eklenebilir"
            ) {
                Text(
                    text = "Belge motor profili, sayaçlar ve arayüz tercihlerini taşır. " +
                        "Konum geçmişi içermez; yine de paylaşmadan önce gözden geçir.",
                    color = CcColors.muted.copy(alpha = 0.8f),
                    fontSize = 9.sp,
                    lineHeight = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CcSmallButton(
                        text = if (copied) "KOPYALANDI" else "JSON'U KOPYALA",
                        onClick = {
                            // Panel kilidi kapalıyken (teoride) pano yazımı yok:
                            // belge yalnızca açık bir teşhis oturumunda çıkar.
                            if (!admin.isUnlocked) return@CcSmallButton
                            val raw = AppPreferencesRepository.rawDocument()
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (raw != null && clipboard != null) {
                                val clip = ClipData.newPlainText("MotoCross cluster_document", raw)
                                // Android 13+: pano önizlemesi içeriği göstermesin.
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    clip.description.extras = PersistableBundle().apply {
                                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                    }
                                }
                                clipboard.setPrimaryClip(clip)
                                copied = true
                                copiedDocument = raw
                            }
                        }
                    )
                    CcSmallButton(
                        text = "YENİLE",
                        onClick = { copied = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminHeader(snapshot: AdminSnapshot) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "ADMIN  //  DIAGNOSTICS",
                color = CcColors.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.4.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "MotoCross ${snapshot.versionName}  ·  ${snapshot.device}  ·  " +
                    "ağ yok, telemetri yok, sır yok",
                color = CcColors.muted,
                fontSize = 8.5.sp,
                letterSpacing = 0.8.sp
            )
        }
        Text(
            text = "USTLABS",
            color = CcColors.orange.copy(alpha = 0.8f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun AdminRow(label: String, value: String, tone: Color = CcColors.text) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = CcColors.muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.width(128.dp)
        )
        Text(
            text = value,
            color = tone,
            fontSize = 9.5.sp,
            lineHeight = 13.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun thermalTone(label: String): Color = when (label) {
    "NORMAL" -> CcColors.green
    "HAFİF", "ORTA" -> CcColors.gold
    "CİDDİ", "KRİTİK", "ACİL", "KAPANIŞ" -> CcColors.red
    else -> CcColors.muted
}

private fun shadowCount(stats: DoubleArray?, index: Int): String =
    stats?.getOrNull(index)?.toLong()?.toString() ?: "—"

private fun shadowMicros(stats: DoubleArray?, index: Int): String =
    stats?.getOrNull(index)?.let { String.format(Locale.US, "%.1f", it) } ?: "—"

/** 46 slotun tamamı, sıfırlar dahil: "hangi slot saptı" tek bakışta görünür. */
private fun shadowHistogramText(histogram: DoubleArray?): String {
    if (histogram == null || histogram.size < 46 * 2) {
        return "histogram yok — Rust köprüsü kapalı"
    }
    val builder = StringBuilder(46 * 26)
    builder.append("SLOT  COUNT      MAX RATIO\n")
    for (slot in 0 until 46) {
        builder.append(
            String.format(
                Locale.US,
                "%02d  %7d  %11.6f",
                slot,
                histogram[slot].toLong(),
                histogram[46 + slot]
            )
        )
        if (slot < 45) builder.append('\n')
    }
    return builder.toString()
}

@Composable
private fun ShadowActionButton(
    text: String,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) Color(0xFF2A0E12) else CcColors.panel2,
            disabledContainerColor = CcColors.panel2.copy(alpha = 0.35f)
        ),
        border = BorderStroke(
            1.dp,
            if (danger) CcColors.red.copy(alpha = 0.6f) else CcColors.border
        ),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Text(
            text = text,
            color = when {
                !enabled -> CcColors.muted.copy(alpha = 0.4f)
                danger -> Color(0xFFFF8A80)
                else -> CcColors.muted
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Panelin tek okuma turu: bütün değerler cihazdan, ağ olmadan. */
private fun collectAdminSnapshot(context: Context): AdminSnapshot {
    val runtime = Runtime.getRuntime()
    val heapMax = (runtime.maxMemory() / (1024 * 1024)).toInt()
    val heapUsed = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt()

    val batteryManager = context.getSystemService(BatteryManager::class.java)
    val batteryPercent = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    val charging = batteryManager?.isCharging ?: false
    // Sıcaklık yalnızca sticky broadcast'te var; okunamazsa NaN ile "—" gösterilir.
    val temperatureTenths = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    }.getOrNull()
    val batteryTempC =
        if (temperatureTenths != null && temperatureTenths != Int.MIN_VALUE) {
            temperatureTenths / 10f
        } else {
            Float.NaN
        }

    val gps = GpsSpeedMonitor.state.value
    val gpsAge = if (gps.hasFix) gps.fixAgeSec(SystemClock.elapsedRealtimeNanos()) else 0.0
    val diagnostics = AppPreferencesRepository.diagnostics()

    return AdminSnapshot(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        debugBuild = BuildConfig.DEBUG,
        packageName = context.packageName,
        abis = Build.SUPPORTED_ABIS.joinToString(", "),
        device = "${Build.MANUFACTURER} ${Build.MODEL}  ·  ${Build.DEVICE}",
        sdkInt = Build.VERSION.SDK_INT,
        heapUsedMb = heapUsed,
        heapMaxMb = heapMax,
        batteryPercent = batteryPercent,
        batteryTempC = batteryTempC,
        charging = charging,
        thermal = thermalStatusLabel(context),
        gpsFix = gps.hasFix,
        gpsAgeSec = gpsAge,
        gpsAccuracyM = gps.horizontalAccuracyM,
        satellites = gps.satelliteCount,
        gpsSource = gps.source.name,
        nativeEngine = NativeTelemetryEngineBridge.isNativeEngineLoaded,
        rustLibrary = NativeTelemetryEngineBridge.isRustLibraryLoaded,
        rustCluster = NativeTelemetryEngineBridge.isRustClusterAvailable,
        documentBytes = diagnostics.documentBytes,
        documentChars = diagnostics.documentChars,
        schemaVersion = diagnostics.schemaVersion,
        backups = diagnostics.backupKeys,
        shadowStats = ShadowMode.stats(),
        shadowHistogram = ShadowMode.histogram()
    )
}

private fun thermalStatusLabel(context: Context): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "BİLİNMİYOR (API < 29)"
    val powerManager = context.getSystemService(PowerManager::class.java) ?: return "—"
    return when (powerManager.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "NORMAL"
        PowerManager.THERMAL_STATUS_LIGHT -> "HAFİF"
        PowerManager.THERMAL_STATUS_MODERATE -> "ORTA"
        PowerManager.THERMAL_STATUS_SEVERE -> "CİDDİ"
        PowerManager.THERMAL_STATUS_CRITICAL -> "KRİTİK"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "ACİL"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "KAPANIŞ"
        else -> "—"
    }
}

private data class AdminSnapshot(
    val versionName: String,
    val versionCode: Int,
    val debugBuild: Boolean,
    val packageName: String,
    val abis: String,
    val device: String,
    val sdkInt: Int,
    val heapUsedMb: Int,
    val heapMaxMb: Int,
    val batteryPercent: Int,
    val batteryTempC: Float,
    val charging: Boolean,
    val thermal: String,
    val gpsFix: Boolean,
    val gpsAgeSec: Double,
    val gpsAccuracyM: Double,
    val satellites: Int,
    val gpsSource: String,
    val nativeEngine: Boolean,
    val rustLibrary: Boolean,
    val rustCluster: Boolean,
    val documentBytes: Int,
    val documentChars: Int,
    val schemaVersion: Int,
    val backups: List<String>,
    val shadowStats: DoubleArray?,
    val shadowHistogram: DoubleArray?
)
