package com.oemcluster.pro.domain

/**
 * Kilometre bazlı servis/bakım aralığı hesabı.
 *
 * Motosiklette yağ/filtre servisi genellikle 5.000-10.000 km'de bir yapılır.
 * Uygulama servis geçmişini bilmediği için [lastServiceOdometerKm] = 0
 * "kayıt yok" anlamına gelir; kullanıcı "Servis yapıldı" dediğinde sayaç
 * başlar. Böylece yeni kurulumda veya ikinci el motosiklette yanlış
 * "gecikti" uyarısı üretilmez.
 *
 * Tüm değerler km cinsindendir; negatif, NaN ve sonsuz girdiler aralığa
 * çekilir, böylece bozuk bir ayar arayüzde anlamsız bir yüzde üretmez.
 */
object MaintenanceCalculator {

    const val DEFAULT_INTERVAL_KM: Double = 5_000.0
    const val MIN_INTERVAL_KM: Double = 1_000.0
    const val MAX_INTERVAL_KM: Double = 30_000.0

    /** Aralığın son %15'i "yaklaştı" uyarısıdır. */
    const val DUE_SOON_FRACTION: Double = 0.15

    data class Status(
        val odometerKm: Double,
        val lastServiceKm: Double,
        val intervalKm: Double,
        val sinceServiceKm: Double,
        val remainingKm: Double,
        /** 0.0-1.0 arası; aralık dolduğunda 1.0'da kilitlenir. */
        val progress: Float,
        val hasRecord: Boolean,
        val isOverdue: Boolean,
        val isDueSoon: Boolean
    )

    fun status(
        odometerKm: Double,
        lastServiceOdometerKm: Double,
        intervalKm: Double = DEFAULT_INTERVAL_KM
    ): Status {
        val odo = sanitizeKm(odometerKm)
        val interval = if (intervalKm.isFinite()) {
            intervalKm.coerceIn(MIN_INTERVAL_KM, MAX_INTERVAL_KM)
        } else {
            DEFAULT_INTERVAL_KM
        }
        val rawLast = sanitizeKm(lastServiceOdometerKm)
        val hasRecord = rawLast > 0.0
        // Odometre sıfırlandıysa veya profil değiştiyse son servis kaydı
        // bugünün ilerisinde kalabilir; geçmişi yok sayıp sayaç 0'dan başlar.
        val last = if (hasRecord) rawLast.coerceAtMost(odo) else 0.0
        val since = if (hasRecord) (odo - last).coerceAtLeast(0.0) else 0.0
        val remaining = interval - since
        val progress = (since / interval).coerceIn(0.0, 1.0).toFloat()

        return Status(
            odometerKm = odo,
            lastServiceKm = last,
            intervalKm = interval,
            sinceServiceKm = since,
            remainingKm = remaining,
            progress = progress,
            hasRecord = hasRecord,
            isOverdue = hasRecord && remaining < 0.0,
            isDueSoon = hasRecord && remaining >= 0.0 &&
                remaining <= interval * DUE_SOON_FRACTION
        )
    }

    private fun sanitizeKm(value: Double): Double =
        if (value.isFinite()) value.coerceIn(0.0, 999_999.9) else 0.0
}
