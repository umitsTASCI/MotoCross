package com.oemcluster.pro.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Kalıcı kilometre sayacının **yedeğe girmeyen** çapası.
 *
 * `cluster_document` bilinçli olarak yedeklenir; ama yedeği geri yüklemek
 * sayacı geriye sarar ve JSON belgesini düzenleyebilen biri kilometresini
 * düşürebilir. Sayaç bir aracın en yanıltıcı sayısı olduğu için ayrı bir
 * dosyada (`motocross_odo_v1`) yalnızca "en yüksek görülen değer" tutulur:
 *
 * - dosya `backup_rules.xml` ve `data_extraction_rules.xml` içinde dışlanır;
 * - açılışta belge değeri ile çapa karşılaştırılır, **büyüğü** kullanılır;
 * - çapa 0,1 km'ye yuvarlanarak yazılır, böylece her saniye disk yazılmaz;
 * - kullanıcı bilinçli olarak "ODO yaz" veya "ODO sıfırla" dediğinde
 *   [resetTo] çapayı da indirir — kullanıcı kararı çapadan üstündür.
 *
 * Android'e bağlı olmayan karar kısmı [OdometerAnchorPolicy] içindedir ve JVM
 * testinde doğrulanır; bu nesne yalnızca dosya G/Ç'sini yapar.
 */
object OdometerAnchor {

    /** Araç belgesinden ayrı dosya; iki yedek kuralında da dışlanır. */
    const val PREFS_FILE = "motocross_odo_v1"

    private const val KEY_ANCHOR_KM = "anchor_km"

    /** [ClusterPreferences.odometerKm] üst sınırıyla aynı. */
    const val MAX_KM = 999_999.9

    @Volatile
    private var prefs: SharedPreferences? = null

    /** Uygulama açılışında bir kez; [AppPreferencesRepository.init] çağırır. */
    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs == null) {
                prefs = context.applicationContext
                    .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            }
        }
    }

    /** Diskteki çapa; dosya yoksa 0.0. */
    fun anchoredKm(): Double {
        val stored = prefs ?: return 0.0
        return stored.getString(KEY_ANCHOR_KM, null)?.toDoubleOrNull()
            ?.takeIf { it.isFinite() }
            ?.coerceIn(0.0, MAX_KM)
            ?: 0.0
    }

    /**
     * Belge değerini çapayla birleştirir ve gerekirse çapayı yükseltir.
     *
     * Dönen değer her zaman `max(çapa, belge)`; böylece geri yüklenen eski bir
     * yedek sayacı geriye saramaz. [prefs] yoksa (JVM testi / init öncesi)
     * belge değeri aynen döner.
     */
    fun observe(odometerKm: Double): Double {
        val stored = prefs
            ?: return if (odometerKm.isFinite()) odometerKm.coerceIn(0.0, MAX_KM) else 0.0

        val current = anchoredKm()
        val best = OdometerAnchorPolicy.anchored(current, odometerKm)
        val nextAnchor = OdometerAnchorPolicy.quantizedAnchor(best)
        if (nextAnchor > current) {
            stored.edit { putString(KEY_ANCHOR_KM, nextAnchor.toString()) }
        }
        return best
    }

    /**
     * Kullanıcının bilinçli kararı: "ODO yaz" veya "ODO sıfırla". Çapa da iner,
     * aksi hâlde bir sonraki [observe] değeri eski çapaya geri çekerdi.
     */
    fun resetTo(odometerKm: Double) {
        val stored = prefs ?: return
        val safe = if (odometerKm.isFinite()) odometerKm.coerceIn(0.0, MAX_KM) else 0.0
        stored.edit { putString(KEY_ANCHOR_KM, safe.toString()) }
    }
}

/**
 * [OdometerAnchor] kararlarının saf hâli: JVM testinde Android olmadan çalışır.
 */
internal object OdometerAnchorPolicy {

    /** Çapa ile belge değerinin büyüğü; geçersiz belge değeri çapayı korur. */
    fun anchored(anchorKm: Double, documentKm: Double): Double {
        val safeAnchor = if (anchorKm.isFinite()) anchorKm.coerceIn(0.0, OdometerAnchor.MAX_KM) else 0.0
        val safeDocument = if (documentKm.isFinite()) {
            documentKm.coerceIn(0.0, OdometerAnchor.MAX_KM)
        } else {
            0.0
        }
        return maxOf(safeAnchor, safeDocument)
    }

    /** Diske yazılan çapa 0,1 km adımlarına iner; gerçek değer bellekte kalır. */
    fun quantizedAnchor(km: Double): Double =
        if (km.isFinite()) kotlin.math.floor(km.coerceIn(0.0, OdometerAnchor.MAX_KM) * 10.0) / 10.0 else 0.0
}
