package com.oemcluster.pro.domain

/**
 * Konum tabanlı hızın gerçek kaynağı.
 *
 * GNSS alıcısı donanım Doppler hızı veriyorsa [DOPPLER] birincildir;
 * yoksa, sıfırda donmuşsa veya konumla çelişiyorsa son saniyelerin konum
 * penceresinden Haversine yer değiştirmesiyle hız üretilir ([POSITION]).
 */
enum class GpsSpeedSource {
    NONE,
    DOPPLER,
    POSITION
}

/**
 * GNSS paneli ve kadran üstü GPS HUD'ının tek veri kaynağı.
 *
 * [speedKmh] işlemcinin yumuşatılmış gösterge hızıdır; [targetSpeedMs]
 * son kabul edilen fix'in ham hedefidir. [lastFixNanos] `elapsedRealtimeNanos`
 * tabanındadır; panel fix yaşını bu değerden canlı hesaplar.
 */
data class GpsSpeedUiState(
    val hasFix: Boolean = false,
    val speedKmh: Double = 0.0,
    val targetSpeedMs: Double = 0.0,
    val accuracyMs: Double = 0.0,
    val horizontalAccuracyM: Double = 99.0,
    val lastFixNanos: Long = 0L,
    val satelliteCount: Int = 0,
    val source: GpsSpeedSource = GpsSpeedSource.NONE,
    val positionSpeedKmh: Double = 0.0,
    val positionWindowSec: Double = 0.0,
    val bearingDeg: Double = 0.0,
    val hasAltitude: Boolean = false,
    val altitudeM: Double = 0.0,
    val acceptedFixCount: Long = 0L
) {
    /** Şu anki fix yaşı (sn); hiç fix yoksa sonsuz. */
    fun fixAgeSec(nowElapsedNanos: Long): Double {
        if (!hasFix || lastFixNanos <= 0L || nowElapsedNanos <= lastFixNanos) return 0.0
        return (nowElapsedNanos - lastFixNanos) / 1e9
    }

    val sourceLabel: String
        get() = when (source) {
            GpsSpeedSource.DOPPLER -> "DOPPLER"
            GpsSpeedSource.POSITION -> "KONUM FARKI"
            GpsSpeedSource.NONE -> "BEKLİYOR"
        }
}
