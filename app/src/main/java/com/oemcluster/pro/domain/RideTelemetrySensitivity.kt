package com.oemcluster.pro.domain

import kotlinx.serialization.Serializable

/**
 * Eğimölçer (lean) ve teker (wheelie) analizörünün hassasiyeti.
 *
 * Eşikler tek bir yerde tanımlıdır: kadran kapısı ([withRideTelemetrySettings]),
 * seans rekorları ([com.oemcluster.pro.runtime.RideSessionState]) ve C++ teker
 * durum makinesi aynı sayıları kullanır, böylece "hassasiyet" ayarı ile ekranda
 * görünen davranış birbirinden ayrışmaz.
 *
 * Enum adı metin olarak saklanır ([com.oemcluster.pro.data.ClusterPreferences]);
 * enum sırası değişse bile kayıtlı ayar bozulmaz.
 */
@Serializable
enum class RideTelemetrySensitivity {
    LOW,
    NORMAL,
    HIGH;

    /**
     * Bu seviyenin altındaki yatış açısı sensör gürültüsü sayılır ve 0° yayınlanır.
     * Yüksek hassasiyet hiç ölü bant uygulamaz; düşük hassasiyet yalnızca gerçek
     * virajları gösterir.
     */
    val leanDeadbandDeg: Double
        get() = when (this) {
            LOW -> 4.0
            NORMAL -> 1.5
            HIGH -> 0.0
        }

    /** Net teker açısı bu değeri geçtiğinde teker "başladı" sayılır. */
    val wheelieEnterDeg: Double
        get() = when (this) {
            LOW -> 8.0
            NORMAL -> 5.0
            HIGH -> 3.0
        }

    /** Teker bu değerin altına indiğinde biter (giriş eşiğinin altında histerezis). */
    val wheelieExitDeg: Double
        get() = when (this) {
            LOW -> 6.5
            NORMAL -> 3.8
            HIGH -> 2.2
        }

    val label: String
        get() = when (this) {
            LOW -> "Düşük"
            NORMAL -> "Normal"
            HIGH -> "Yüksek"
        }

    /** Ayar ekranında seçeneğin altında gösterilen kısa eşik özeti. */
    val detail: String
        get() = when (this) {
            LOW -> "Yatış ±${leanDeadbandDeg.roundLabel()}° · teker ${wheelieEnterDeg.roundLabel()}°"
            NORMAL -> "Yatış ±${leanDeadbandDeg.roundLabel()}° · teker ${wheelieEnterDeg.roundLabel()}°"
            HIGH -> "Ölü bant yok · teker ${wheelieEnterDeg.roundLabel()}°"
        }

    private fun Double.roundLabel(): String =
        if (this % 1.0 == 0.0) toInt().toString() else String.format(java.util.Locale.US, "%.1f", this)

    companion object {
        /** Kayıtlı metni güvenle çözer; tanınmayan değer varsayılana döner. */
        fun fromName(raw: String?): RideTelemetrySensitivity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NORMAL
    }
}
