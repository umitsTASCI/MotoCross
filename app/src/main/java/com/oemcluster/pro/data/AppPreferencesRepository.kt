package com.oemcluster.pro.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.domain.DriveShiftWindow
import com.oemcluster.pro.domain.RideTelemetrySensitivity
import com.oemcluster.pro.domain.RpmScalingMode
import com.oemcluster.pro.domain.ShiftCeiling
import com.oemcluster.pro.domain.WheelieGaugeDisplayMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Ayar/garaj belgesinin şema sürümü.
 *
 * Yeni bir kalıcı alan eklendiğinde artırılır. Eski belgeler açılışta önce
 * yedeklenir, sonra eksik alanlar varsayılanla tamamlanarak bu sürüme
 * yükseltilir; böylece güncelleme sonrası kullanıcı verisi kaybolmaz.
 *
 * v5: `CustomGaugeConfig.detail` (19 kanal rengi, yazı tipi aileleri, çentik/ibre
 * geometrisi, LED davranışı, renk motoru). `ignoreUnknownKeys = true` olduğu için
 * bu alanı bilmeyen bir v5.7 APK belgeyi okur ama `detail`'i sessizce düşürürdü;
 * sürüm artırılınca o APK güncelleme ekranında durur ve ince ayarlar korunur.
 */
const val PREFERENCES_SCHEMA_VERSION = 5

/**
 * Uygulamanın kalıcı ayar ve seans kaydı.
 *
 * Gösterge seçimi, tüm ekran/telemetri ayarları, dil, yol bilgisayarı ve rekorlar
 * tek bir JSON belgesi olarak SharedPreferences'ta saklanır. Böylece uygulama
 * kapansa da garaj, gösterge ve sürüş verileri aynen geri yüklenir.
 */
@Serializable
data class ClusterPreferences(
    val schemaVersion: Int = PREFERENCES_SCHEMA_VERSION,

    // Gösterge seçimi
    val selectedGaugeIndex: Int = 0,
    /** Kayıtlı seçimin kalıcı kimliği: custom silinince indeks kayması seçimi bozmaz. */
    val selectedGaugeSkinId: String = "",
    val selectedSubModeIndex: Int = 0,
    /** Yalnızca kullanıcının oluşturduğu CUSTOM kadranlar; hazır gelenler koda gömülüdür. */
    val customGauges: List<CustomGaugeConfig> = emptyList(),
    val favoriteSkinIds: List<String> = listOf(
        "ktm_390_duke_gen2",
        "bmw_s1000rr_k67",
        "yamaha_yzf_r1",
        "ducati_panigale_v4_evo",
        "suzuki_hayabusa_gen3",
        "honda_cbr1000rrr_sp",
        "kawasaki_zx10r_2021"
    ),

    // Ekran ve gösterim
    val useMph: Boolean = false,
    val useOemSpeedBias: Boolean = false,
    val oemBiasRatio: Float = 0.05f,
    val japan299Lock: Boolean = false,
    val rpmScalingMode: RpmScalingMode = RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE,
    val wheelieDisplayMode: WheelieGaugeDisplayMode = WheelieGaugeDisplayMode.SMART_AUTO_POPUP,

    // Eğim (lean) ve teker (wheelie) analizörü: aç/kapa + hassasiyet.
    // Kapalıyken ilgili ölçüm kadrana yayınlanmaz ve rekor işlenmez; kullanıcı
    // verisi (eski rekorlar) silinmez.
    val leanPodEnabled: Boolean = true,
    val leanSensitivity: RideTelemetrySensitivity = RideTelemetrySensitivity.NORMAL,
    val wheeliePodEnabled: Boolean = true,
    val wheelieSensitivity: RideTelemetrySensitivity = RideTelemetrySensitivity.NORMAL,
    val themeOverrideMode: Int = 2,
    val chromaKeyGreen: Boolean = false,
    val oledPixelShiftEnabled: Boolean = true,

    // Birimler
    val useFahrenheit: Boolean = false,
    val clock24h: Boolean = true,
    val fuelUnitCode: String = "l100km",

    // Ekran davranışı ve sesli vites uyarısı
    val keepScreenOn: Boolean = true,          // Motosiklet sürüşünde ekran asla kapanmaz
    val forceMaxBrightness: Boolean = false,   // Güneş altında tam parlaklık
    val ignitionSweepEnabled: Boolean = true,  // Kontak açılış taraması (0→redline→0)
    val shiftBeepEnabled: Boolean = false,     // Shift Stage 2'de kask interkom bip'i

    // Shift-light / ECU
    val autoOptimalShift: Boolean = true,
    val manualStage1Rpm: Float = 8800f,
    val manualStage2Rpm: Float = 9800f,
    val reactionTimeMs: Float = 180f,
    val acousticMicEnabled: Boolean = false,

    // Otomatik vites sürüş modu (ECO / URBAN / SPORT / CUSTOM).
    // Enum adı metin olarak saklanır: enum sırası değişse bile kayıt bozulmaz.
    val driveMode: String = "URBAN",
    /** Yasal uyarı bir kez okunduysa CUSTOM/ECO/SPORT seçimi tekrar sorulmaz. */
    val driveModeLegalAccepted: Boolean = false,
    val driveCustomUpshiftLightFraction: Float = 0.45f,
    val driveCustomUpshiftFullFraction: Float = 0.90f,
    val driveCustomDownshiftFraction: Float = 0.30f,
    val driveCustomAggression: Float = 0.60f,

    // Dil
    val languageCode: String = "tr",

    // USTlabs açılış sekansı
    val launchAnimationEnabled: Boolean = true,

    // Yol bilgisayarı ve rekorlar
    val tripAKm: Double = 0.0,
    val tripBKm: Double = 0.0,
    val odometerKm: Double = 0.0,
    val fuelLevelRatio: Float = 0.78f,

    // Servis / bakım hatırlatıcısı (0 = henüz servis kaydı yok)
    val serviceIntervalKm: Double = 5000.0,
    val lastServiceOdometerKm: Double = 0.0,
    val peakSpeedKmh: Double = 0.0,
    val peakRpm: Double = 0.0,
    val peakLeanLeftDeg: Double = 0.0,
    val peakLeanRightDeg: Double = 0.0,
    val peakWheelieDeg: Double = 0.0,
    val longestWheelieSec: Double = 0.0,
    val longestWheelieMeters: Double = 0.0,
    val rideTimeSeconds: Double = 0.0,

    // Drag / hızlanma ölçümleri (en iyi dereceler)
    val best0to60Sec: Double = 0.0,
    val best0to100Sec: Double = 0.0,
    val best0to200Sec: Double = 0.0,
    val bestQuarterMileSec: Double = 0.0,

    // Gelişmiş GPS hız filtresi, ses ve kadran görünüm ayarları
    val stationaryDeadbandKmh: Float = 1.6f,
    val maxAllowedGpsErrorMeters: Float = 35.0f,
    val shiftBeepVolume: Int = 80,
    val showStatusRail: Boolean = true,
    /** Kadran sol üstünde konum tabanlı GPS HUD'ı (hız, pusula, irtifa, uydu). */
    val gpsHudEnabled: Boolean = true,
    // 0: Otomatik (sensör), 1: Sabit yatay (varsayılan — motosiklet kadranı), 2: Sabit dikey
    val screenOrientationMode: Int = 1,

    // İlk açılış ipucu
    val onboardingSeen: Boolean = false
)

/**
 * CUSTOM sürüş modunun kayıtlı slayt değerlerini güvenli bir pencereye çevirir.
 * Hazır modlar kendi sabit pencerelerini kullanır; bu yalnızca CUSTOM içindir.
 */
val ClusterPreferences.driveShiftWindow: DriveShiftWindow
    get() = DriveShiftWindow(
        upshiftLightFraction = driveCustomUpshiftLightFraction,
        upshiftFullFraction = driveCustomUpshiftFullFraction,
        downshiftFraction = driveCustomDownshiftFraction,
        aggression = driveCustomAggression,
        ceiling = ShiftCeiling.USER
    ).sanitized()

/**
 * SharedPreferences + kotlinx.serialization tabanlı kalıcı depo.
 * [init] uygulama açılışında bir kez çağrılır; sonrasında tüm ekranlar
 * [state] akışını dinler.
 */
object AppPreferencesRepository {

    private const val PREFS_NAME = "motocross_cluster_prefs_v2"
    private const val KEY_DOCUMENT = "cluster_document"
    private const val KEY_BACKUP_PREFIX = "cluster_document_backup_v"
    private const val KEY_UNREADABLE_BACKUP = "cluster_document_unreadable"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private lateinit var prefs: SharedPreferences

    private val _state = MutableStateFlow(ClusterPreferences())
    val state: StateFlow<ClusterPreferences> = _state.asStateFlow()

    private val _loadStatus = MutableStateFlow<PreferencesLoadStatus>(PreferencesLoadStatus.Fresh)

    /** Açılışta belgenin nasıl okunduğu (taze / güncel / taşındı / engellendi). */
    val loadStatus: StateFlow<PreferencesLoadStatus> = _loadStatus.asStateFlow()

    /**
     * Açılışı engelleyen durum: cihazdaki belge bu APK'den daha yeni bir
     * sürümle yazılmış. Dolu ise normal ekran açılmaz, güncelleme ekranı çıkar.
     */
    val blockingIssue: PreferencesLoadStatus.BlockedNewerSchema?
        get() = _loadStatus.value as? PreferencesLoadStatus.BlockedNewerSchema

    @Volatile
    private var initialized = false

    /**
     * Engellenen belge üzerine yazma kapalıdır. Böylece bir hata veya arka plan
     * yazımı, yeni sürümün verisini varsayılanlarla ezemez.
     */
    @Volatile
    private var writable = true

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            // Sayaç çapası ayrı, yedeklenmeyen dosyada. Belge okunmadan önce
            // hazır olmalı: geri yüklenen eski bir belge sayacı geriye saramaz.
            OdometerAnchor.init(context)
            val raw = prefs.getString(KEY_DOCUMENT, null)
            if (raw.isNullOrBlank()) {
                adoptDocument(ClusterPreferences())
                _loadStatus.value = PreferencesLoadStatus.Fresh
                initialized = true
                return
            }

            // Önce yalnızca şema alanı okunur: daha yeni bir belgenin bilinmeyen
            // enum değerlerini çözmeye çalışmak, kararı vermeden çökmek demektir.
            val storedSchema = PreferencesDocumentMigrator.readSchemaVersion(raw) ?: 0
            if (storedSchema > PREFERENCES_SCHEMA_VERSION) {
                writable = false
                adoptDocument(ClusterPreferences())
                _loadStatus.value = PreferencesLoadStatus.BlockedNewerSchema(
                    storedSchema = storedSchema,
                    supportedSchema = PREFERENCES_SCHEMA_VERSION
                )
                initialized = true
                return
            }

            val decoded = PreferencesDocumentMigrator.decode(raw)
            if (decoded == null) {
                // Bozuk belge: ham içerik yedeğe alınır, uygulama varsayılanlarla açılır.
                val backupKey = backupRaw(KEY_UNREADABLE_BACKUP, raw)
                adoptDocument(ClusterPreferences())
                _loadStatus.value = PreferencesLoadStatus.Unreadable(backupKey)
            } else if (storedSchema < PREFERENCES_SCHEMA_VERSION) {
                // Yükseltme sırası önemli: yedek önce alınır, yeni belge sonra yazılır.
                backupRaw(KEY_BACKUP_PREFIX + storedSchema, raw)
                val migrated = decoded.copy(schemaVersion = PREFERENCES_SCHEMA_VERSION)
                adoptDocument(migrated)
                _loadStatus.value = PreferencesLoadStatus.Migrated(storedSchema)
                initialized = true
                write(_state.value)
                return
            } else {
                adoptDocument(decoded)
                _loadStatus.value = PreferencesLoadStatus.Current
            }
            initialized = true
        }
    }

    /** Ham belgeyi ilk hâliyle saklar; dolu anahtarın üzerine yazmaz. */
    private fun backupRaw(key: String, raw: String): String {
        if (!prefs.contains(key)) {
            prefs.edit { putString(key, raw) }
        }
        return key
    }

    /** Ayar değişikliklerinde anında kaydeder (küçük ve seyrek güncellemeler). */
    fun update(transform: (ClusterPreferences) -> ClusterPreferences) {
        val next = anchor(transform(_state.value))
        if (next == _state.value) return
        _state.value = next
        write(next)
    }

    /**
     * Yol bilgisayarı gibi saniyede birbirçok kez değişen değerler için:
     * durumu günceller, diske yazmayı çağıran tarafın seyreltmesine bırakır.
     */
    fun updateInMemory(transform: (ClusterPreferences) -> ClusterPreferences) {
        val next = anchor(transform(_state.value))
        if (next == _state.value) return
        _state.value = next
    }

    /** Anlık belgeyi diske yazar (periyodik seans kaydı / onPause). */
    fun flush() {
        if (!initialized) return
        write(_state.value)
    }

    private fun write(value: ClusterPreferences) {
        if (!initialized || !writable) return
        runCatching {
            prefs.edit {
                putString(KEY_DOCUMENT, json.encodeToString(ClusterPreferences.serializer(), value))
            }
        }
    }

    /**
     * Belgeyi sayaç çapasından geçirir: geri yüklenen eski bir yedek veya
     * kurcalanmış bir JSON, kalıcı kilometreyi asla düşüremez. Kullanıcının
     * bilinçli "ODO yaz / sıfırla" kararı [OdometerAnchor.resetTo] ile çapayı
     * önce indirir, bu yüzden o yol engellenmez.
     */
    private fun anchor(value: ClusterPreferences): ClusterPreferences {
        val anchored = OdometerAnchor.observe(value.odometerKm)
        return if (anchored != value.odometerKm) value.copy(odometerKm = anchored) else value
    }

    /** Belgeyi duruma alırken çapayı uygular. */
    private fun adoptDocument(value: ClusterPreferences) {
        _state.value = anchor(value)
    }

    /**
     * Teşhis panelinin okuduğu depo görünümü: ham belgenin boyutu, yazılı
     * şema ve yedek anahtarları. Engellenen (daha yeni şema) belgede bile
     * yalnızca okuma yapılır; hiçbir şey yazılmaz.
     */
    fun diagnostics(): PreferencesDiagnostics {
        if (!initialized) return PreferencesDiagnostics()
        val raw = prefs.getString(KEY_DOCUMENT, null)
        val backups = prefs.all.keys
            .filter { it.startsWith(KEY_BACKUP_PREFIX) || it == KEY_UNREADABLE_BACKUP }
            .sorted()
        return PreferencesDiagnostics(
            documentBytes = raw?.toByteArray(Charsets.UTF_8)?.size ?: 0,
            documentChars = raw?.length ?: 0,
            schemaVersion = _state.value.schemaVersion,
            backupKeys = backups
        )
    }

    /** Kullanıcıya kopyalatmak/dışa aktarmak için ham JSON; yoksa null. */
    fun rawDocument(): String? =
        if (initialized) prefs.getString(KEY_DOCUMENT, null) else null
}

/** [AppPreferencesRepository.diagnostics] çıktısı — yalnızca okunur özet. */
data class PreferencesDiagnostics(
    val documentBytes: Int = 0,
    val documentChars: Int = 0,
    val schemaVersion: Int = PREFERENCES_SCHEMA_VERSION,
    val backupKeys: List<String> = emptyList()
)
