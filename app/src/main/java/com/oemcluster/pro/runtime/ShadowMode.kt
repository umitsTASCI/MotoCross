package com.oemcluster.pro.runtime

import android.content.Context
import com.oemcluster.pro.domain.ClusterTelemetryState
import com.oemcluster.pro.sensors.NativeTelemetryEngineBridge
import java.util.Locale

/**
 * 120 Hz yayın çerçevesi başına cluster paketini okuyan kapı.
 *
 * Kapı bilinçli olarak yalnız üç karar verir: flag açık mı, Rust köprüsü var mı,
 * okuma başarılı mı. Karşılaştırma, sayaç ve halka C++ tarafındadır; burada
 * ikinci bir doğruluk kaynağı yoktur.
 *
 * Native çağrı yapmaz: [readCluster] enjekte edilir, bu yüzden JVM testlerinde
 * Android ve JNI olmadan aynen çalışır (`ShadowGateTest`).
 */
class ShadowFrameGate(
    val clusterBuffer: DoubleArray = DoubleArray(ClusterTelemetryState.SLOT_COUNT),
    private val isEnabled: () -> Boolean,
    private val rustAvailable: () -> Boolean,
    private val readCluster: (DoubleArray) -> Boolean
) {
    fun onPublishedFrame(): Boolean {
        if (!isEnabled() || !rustAvailable()) return false
        return readCluster(clusterBuffer)
    }
}

/**
 * Shadow mode yöneticisi — gizli teşhis flag'i, oturum yaşam döngüsü ve kanıt okuma.
 *
 * **Neden ayrı dosya?** Flag `motocross_admin_v1` içinde yaşar: `cluster_document`
 * şemasına girmez, `PREFERENCES_SCHEMA_VERSION` artmaz, yedeklemeye ve cihaz
 * aktarımına katılmaz (iki kural dosyası da bu dosyayı dışlar).
 *
 * **Neden varsayılan kapalı?** Kullanıcıya görünür tek bir davranış değişikliği
 * yoktur: flag kapalıyken Rust handle'ı hiç yaratılmaz, native tarafta tek bir
 * `mc_*` çağrısı yapılmaz ve renderer her zaman C++ sonucunu görür. Açmak,
 * kontrol merkezindeki gizli yönetici oturumunda (Admin → SHADOW) bilinçli bir
 * QA hareketidir.
 *
 * **Yaşam döngüsü (docs/SHADOW_MODE.md §1.4).** Handle yalnız flag açılırken
 * yaratılır ([Seed] ile tohumlanır, o ana kadarki ayarlar native tarafta zaten
 * saklanmıştır) ve flag kapanınca **veya** process/Activity sonlanırken
 * `mc_engine_destroy` ile bırakılır.
 */
object ShadowMode {

    /** Yönetici kilidiyle aynı dosya; ikisi de yedek kurallarından muaftır. */
    const val PREFS_FILE = "motocross_admin_v1"

    /** Depolanan flag anahtarı (bool). */
    const val KEY_ENABLED = "shadow_mode_enabled"

    private const val RING_WIDTH = 16

    /**
     * Oturum tohumu (§2.4): kalıcı sayaçlardan açılışta bir kez dondurulur.
     * Toggle-on anında aynı tohum kullanılır; yarım kalan bir sürüş iki ayrı
     * odometre kaynağı görmez.
     */
    data class Seed(
        val totalKm: Double,
        val tankL: Double,
        val ambientC: Double
    )

    /** Kalıcı flag deposu; Android dışı (JVM testi) sahte uygulamayla değiştirilir. */
    internal interface FlagStore {
        fun read(): Boolean
        fun write(enabled: Boolean)
    }

    /** Shadow oturumunun native karşılığı; JVM testinde sayaç tutan sahte uygulama. */
    internal interface Engine {
        fun ensure(seed: Seed): Boolean
        fun enable(enabled: Boolean): Boolean
        fun destroy()
    }

    @Volatile
    var isEnabled = false
        private set

    private var seed: Seed? = null

    private class AndroidFlagStore(context: Context) : FlagStore {
        private val preferences = context.applicationContext
            .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

        override fun read(): Boolean = preferences.getBoolean(KEY_ENABLED, false)

        override fun write(enabled: Boolean) {
            preferences.edit().putBoolean(KEY_ENABLED, enabled).apply()
        }
    }

    private val nativeEngine = object : Engine {
        override fun ensure(seed: Seed): Boolean = NativeTelemetryEngineBridge.ensureClusterEngine(
            totalKm = seed.totalKm,
            tankL = seed.tankL,
            ambientC = seed.ambientC
        )

        override fun enable(enabled: Boolean): Boolean =
            NativeTelemetryEngineBridge.setShadowEnabled(enabled)

        override fun destroy() = NativeTelemetryEngineBridge.destroyClusterEngine()
    }

    /** Testlerin sahte köprü enjekte ettiği tek nokta; üretimde daima native köprü. */
    internal var engine: Engine = nativeEngine

    /**
     * Açılışta bir kez çağrılır (§1.4).
     *
     * Depoda `true` yazılıysa oturum **burada** açılır: önce tohum dondurulur,
     * sonra flag uygulanır; handle'ı flag açan native çağrı yaratır. `false` ise
     * hiçbir `ensure`/`enable` çağrısı yapılmaz — açılış flag kapalıyken tek bir
     * `mc_*` üretmez (A1).
     */
    fun init(context: Context, seed: Seed) = init(AndroidFlagStore(context), seed)

    internal fun init(store: FlagStore, seed: Seed) {
        this.seed = seed
        if (!store.read()) {
            isEnabled = false
            return
        }
        isEnabled = enableSession(store, seed)
    }

    /**
     * Admin toggle'ı. Kapalıya çekerken flag düşer ve handle bırakılır; açarken
     * önce tohum dondurulur, sonra flag açılır ve handle'ı native taraf yaratır.
     * Rust yoksa `false` döner ve hiçbir şey yazılmaz.
     */
    fun setEnabled(context: Context, enabled: Boolean): Boolean =
        setEnabled(AndroidFlagStore(context), enabled)

    internal fun setEnabled(store: FlagStore, enabled: Boolean): Boolean {
        if (!enabled) {
            engine.enable(false)
            engine.destroy()
            isEnabled = false
            store.write(false)
            return true
        }
        val frozenSeed = seed ?: return false
        if (!enableSession(store, frozenSeed)) return false
        return true
    }

    private fun enableSession(store: FlagStore, seed: Seed): Boolean {
        // Sıra önemli: önce tohum dondurulur, sonra flag açılır. Handle'ı flag
        // açan native çağrı yaratır; böylece handle hiçbir zaman flag kapalıyken
        // var olmaz (§1.4).
        if (!engine.ensure(seed)) {
            isEnabled = false
            store.write(false)
            return false
        }
        if (!engine.enable(true)) {
            isEnabled = false
            store.write(false)
            return false
        }
        isEnabled = true
        store.write(true)
        return true
    }

    /** 18 double: frames..mc_calls_total (docs/SHADOW_MODE.md §3.3, §4 A1). */
    fun stats(): DoubleArray? = NativeTelemetryEngineBridge.readShadowStats()

    /** 92 double: 46 sayaç + 46 `max_ratio`. */
    fun histogram(): DoubleArray? = NativeTelemetryEngineBridge.readShadowHistogram()

    /** 16 double'lık satırlar, eskiden yeniye; yalnız CSV kopyalanırken okunur. */
    fun ringRows(): DoubleArray? = NativeTelemetryEngineBridge.readShadowRing()

    /** Sayaçlar, halka, watchdog penceresi ve warm-up; flag ve handle korunur. */
    fun reset() {
        NativeTelemetryEngineBridge.resetShadowStats()
    }

    /**
     * Panoya kopyalanan CSV. Tek `StringBuilder`, `Locale.US`: ondalık ayırıcı
     * cihaz diline göre değişmez, tablo her yerde aynı ayrıştırılır.
     */
    fun buildCsv(
        stats: DoubleArray,
        histogram: DoubleArray,
        ring: DoubleArray,
        rowCount: Int
    ): String {
        val builder = StringBuilder(16 * 1024)
        builder.append("# MotoCross shadow mode export (docs/SHADOW_MODE.md)\n")
        builder.append(
            "stats,frames,compared,warmup_skipped,skipped,mismatch_frames," +
                "transport_mismatch_frames,ring_rows,ring_overruns,last_step_us,max_step_us," +
                "session_disabled,disabled_reason,rust_available,cluster_valid,api_version," +
                "cluster_api_version,shadow_enabled,mc_calls_total\n"
        )
        builder.append("values")
        for (value in stats) {
            builder.append(',')
            builder.append(format("%.6f", value))
        }
        builder.append('\n')

        builder.append(
            "t_ms,frame,dt_ms,speed_ms,rpm_cpp,rpm_rust,rpm_delta,gear_cpp,gear_rust," +
                "shift_cpp,shift_rust,lambda_delta,flags_cpp,flags_rust,mismatch_mask,worst_ratio\n"
        )
        val rows = minOf(rowCount, ring.size / RING_WIDTH)
        for (row in 0 until rows) {
            val base = row * RING_WIDTH
            for (column in 0 until RING_WIDTH) {
                if (column > 0) builder.append(',')
                builder.append(format("%.6f", ring[base + column]))
            }
            builder.append('\n')
        }

        builder.append("slot,count,max_ratio\n")
        val slots = minOf(ClusterTelemetryState.SLOT_COUNT, histogram.size / 2)
        for (slot in 0 until slots) {
            builder.append(slot)
            builder.append(',')
            builder.append(histogram[slot].toLong())
            builder.append(',')
            builder.append(format("%.6f", histogram[ClusterTelemetryState.SLOT_COUNT + slot]))
            builder.append('\n')
        }
        return builder.toString()
    }

    private fun format(pattern: String, value: Double): String =
        String.format(Locale.US, pattern, value)
}
