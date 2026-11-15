package com.oemcluster.pro.domain

import kotlin.math.abs

/**
 * Eğim/teker ayarlarını telemetriye uygulayan sunum kapısı.
 *
 * Kadran çizicilerinin tamamı aynı [UnifiedTelemetryState] alanlarını okuduğu
 * için aç/kapa ve hassasiyet tek bir yerde uygulanır:
 *
 * - Eğimölçer kapalıysa yatış açısı 0° yayınlanır: tüm OEM kadranları dik
 *   durur ve seans eğim rekorları işlemez (eski rekorlar silinmez).
 * - Hassasiyetin ölü bandının altındaki açı sensör gürültüsüdür; 0° sayılır.
 * - Teker ölçer kapalıysa teker alanları sıfırlanır; rekorlar yine korunur.
 *
 * Fonksiyon saftır: ayar zaten uygulanmışsa aynı nesneyi döndürür, böylece
 * 120 Hz çizim döngüsünde gereksiz kopya üretmez.
 */
fun UnifiedTelemetryState.withRideTelemetrySettings(
    leanPodEnabled: Boolean = true,
    leanSensitivity: RideTelemetrySensitivity = RideTelemetrySensitivity.NORMAL,
    wheeliePodEnabled: Boolean = true
): UnifiedTelemetryState {
    val gatedLean = when {
        !leanPodEnabled -> 0.0
        abs(leanAngleDeg) < leanSensitivity.leanDeadbandDeg -> 0.0
        else -> leanAngleDeg
    }

    if (!wheeliePodEnabled) {
        return copy(
            leanAngleDeg = gatedLean,
            isWheelieActive = false,
            isWheelieSummaryVisible = false,
            wheelieAngleDeg = 0.0,
            currentWheelieDurationSec = 0.0,
            currentWheelieDistanceMeters = 0.0,
            // Rekor alanları seans katmanında tutulur; yayınlanan karede
            // sıfırlanır ki kadran "kayıt yok" görsün.
            maxWheelieAngleDeg = 0.0,
            longestWheelieDurationSec = 0.0,
            longestWheelieDistanceMeters = 0.0
        )
    }

    return if (gatedLean != leanAngleDeg) copy(leanAngleDeg = gatedLean) else this
}
