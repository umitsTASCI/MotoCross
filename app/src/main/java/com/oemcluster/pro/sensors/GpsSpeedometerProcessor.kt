package com.oemcluster.pro.sensors

import com.oemcluster.pro.domain.GpsSpeedSource
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Konum-tabanlı saf Kotlin hızölçer çekirdeği (IMU ivmeölçer entegrasyonu yok).
 *
 * Gerçek Android navigasyon uygulamalarındaki hız boru hattını modeller:
 * - Donanım GNSS Doppler hızı (`hasSpeed`) güvenilirse birincil kaynaktır.
 * - Doppler yoksa, sıfırda donmuşsa ya da konumla açıkça çelişiyorsa, son
 *   0.9-3.0 saniyelik konum penceresinin Haversine yer değiştirmesi / dt
 *   kullanılır. Böylece hız yalnızca konumdan da bulunur; `hasSpeed=true,
 *   speed=0` gelen sahte fix'lerde hız sıfırda kilitlenmez.
 * - Küçük dt'lerde (ör. 2 m / 0.02 s = 360 km/h) konum gürültüsü hız üretmez;
 *   pencere en az 0.9 s, en çok 3.0 s olur.
 * - Duran araçtaki konum/Doppler gürültüsü, doğruluk yarıçapına göre süzülür.
 *
 * Gösterge hızı render kadansında hedefe yumuşakça yaklaşır ve GNSS akışı
 * 2.5 s'den fazla durursa 0 km/h'ye söner.
 */
data class LocationFixSample(
    val latitudeDeg: Double,
    val longitudeDeg: Double,
    val accuracyM: Double,
    val hasSpeed: Boolean,
    val speedMs: Double,
    val hasSpeedAccuracy: Boolean,
    val speedAccuracyMs: Double,
    val hasBearing: Boolean,
    val bearingDeg: Double,
    val elapsedNanos: Long,
    val provider: String = "gps",
    val hasAltitude: Boolean = false,
    val altitudeM: Double = 0.0,
    val verticalAccuracyM: Double = 0.0,
    val satelliteCount: Int = 0
)

data class GpsSpeedometerSnapshot(
    val accepted: Boolean = false,
    val targetSpeedMs: Double = 0.0,
    val smoothedSpeedMs: Double = 0.0,
    val displayedSpeedKmh: Double = 0.0,
    val speedAccuracyMs: Double = 0.0,
    val horizontalAccuracyM: Double = 99.0,
    val bearingDeg: Double = 0.0,
    val vNorthMs: Double = 0.0,
    val vEastMs: Double = 0.0,
    val gpsAccelMs2: Double = 0.0,
    val fixAgeSec: Double = Double.POSITIVE_INFINITY,
    val hasFix: Boolean = false,
    val isStationary: Boolean = true,
    val gpsSpeedSourceBlend: Double = 0.0,
    /** Hızın geldiği gerçek kaynak: donanım Doppler veya konum farkı. */
    val speedSource: GpsSpeedSource = GpsSpeedSource.NONE,
    /** Konum penceresinden hesaplanan anlık hız (teşhis/HUD için). */
    val positionSpeedMs: Double = 0.0,
    /** Konum penceresinin uzunluğu (sn); 0 ise pencere henüz oluşmadı. */
    val positionWindowSec: Double = 0.0,
    val hasAltitude: Boolean = false,
    val altitudeM: Double = 0.0,
    val satelliteCount: Int = 0,
    val acceptedFixCount: Long = 0
)

class GpsSpeedometerProcessor(
    stationaryDeadbandKmh: Double = 1.6,
    maxAllowedGpsErrorMeters: Float = 35.0f
) {
    companion object {
        const val PROVIDER_GPS = "gps"
        const val PROVIDER_FUSED = "fused"

        const val MAX_FIX_STALENESS_SEC = 3.0
        const val GPS_PRIORITY_WINDOW_SEC = 2.5

        /** Konum penceresi: kısa dt gürültüsünü ve uzun dt belirsizliğini dışlar. */
        const val MIN_POSITION_WINDOW_SEC = 0.9
        const val MAX_POSITION_WINDOW_SEC = 3.0
        private const val MAX_WINDOW_AGE_SEC = 4.0
        private const val MAX_WINDOW_SAMPLES = 64

        const val MAX_PLAUSIBLE_SPEED_MS = 105.0
        const val STALE_HOLD_SEC = 2.5
        const val STALE_DECAY_SPAN_SEC = 2.0
        private const val MIN_FIX_SPACING_SEC = 0.35
        private const val EARTH_RADIUS_M = 6_371_000.0
    }

    @Volatile
    var stationaryDeadbandKmh: Double = stationaryDeadbandKmh.coerceIn(0.5, 8.0)
        private set

    @Volatile
    var maxAllowedGpsErrorMeters: Float = maxAllowedGpsErrorMeters.coerceIn(8.0f, 80.0f)
        private set

    private var lastGpsProviderNanos: Long = 0L
    private var lastProcessedFixNanos: Long = 0L
    private var lastFixArrivalNanos: Long = 0L
    private var lastLocationProvider: String? = null

    /** Son 4 saniyenin fix'leri; konum penceresi ve yön için tek kaynak. */
    private val recentFixes = ArrayDeque<LocationFixSample>()

    private var hasValidFix: Boolean = false
    private var lastAcceptedSpeedMs: Double = -1.0
    private var lastAcceptedFixNanos: Long = 0L
    private var pendingOutlierSpeedMs: Double = -1.0
    private var pendingOutlierNanos: Long = 0L
    private var acceptedFixCount: Long = 0L

    private var targetSpeedMs: Double = 0.0
    private var smoothedSpeedMs: Double = 0.0
    private var lastStepNanos: Long = 0L
    private var currentSpeedAccMs: Double = 0.5
    private var currentHorizontalAccM: Double = 99.0
    private var currentBearingDeg: Double = 0.0
    private var gpsAccelMs2: Double = 0.0

    private var currentSpeedSource: GpsSpeedSource = GpsSpeedSource.NONE
    private var currentPositionSpeedMs: Double = 0.0
    private var currentPositionWindowSec: Double = 0.0
    private var currentHasAltitude: Boolean = false
    private var currentAltitudeM: Double = 0.0
    private var currentSatelliteCount: Int = 0

    @Synchronized
    fun updateConfig(stationaryDeadbandKmh: Double, maxAccuracyMeters: Float) {
        this.stationaryDeadbandKmh = stationaryDeadbandKmh.coerceIn(0.5, 8.0)
        this.maxAllowedGpsErrorMeters = maxAccuracyMeters.coerceIn(8.0f, 80.0f)
    }

    @Synchronized
    fun reset() {
        lastGpsProviderNanos = 0L
        lastProcessedFixNanos = 0L
        lastFixArrivalNanos = 0L
        lastLocationProvider = null
        recentFixes.clear()
        hasValidFix = false
        lastAcceptedSpeedMs = -1.0
        lastAcceptedFixNanos = 0L
        pendingOutlierSpeedMs = -1.0
        pendingOutlierNanos = 0L
        acceptedFixCount = 0L
        targetSpeedMs = 0.0
        smoothedSpeedMs = 0.0
        lastStepNanos = 0L
        currentSpeedAccMs = 0.5
        currentHorizontalAccM = 99.0
        currentBearingDeg = 0.0
        gpsAccelMs2 = 0.0
        currentSpeedSource = GpsSpeedSource.NONE
        currentPositionSpeedMs = 0.0
        currentPositionWindowSec = 0.0
        currentHasAltitude = false
        currentAltitudeM = 0.0
        currentSatelliteCount = 0
    }

    @Synchronized
    fun onLocationFix(
        fix: LocationFixSample,
        nowElapsedNanos: Long = fix.elapsedNanos
    ): GpsSpeedometerSnapshot {
        if (!fix.latitudeDeg.isFinite() || !fix.longitudeDeg.isFinite() || fix.elapsedNanos <= 0L) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }

        // GPS_PROVIDER tazeyken FUSED fix'lerini yok say: aynı hareket iki kez
        // sayılmasın ve iki sağlayıcının farklı hızları birbirini kirletmesin.
        if (fix.provider == PROVIDER_GPS) {
            lastGpsProviderNanos = nowElapsedNanos
        } else if (lastGpsProviderNanos > 0L &&
            (nowElapsedNanos - lastGpsProviderNanos) < (GPS_PRIORITY_WINDOW_SEC * 1e9).toLong()
        ) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }

        val fixAgeSec = ((nowElapsedNanos - fix.elapsedNanos) / 1e9).coerceAtLeast(0.0)
        if (fixAgeSec > MAX_FIX_STALENESS_SEC || fix.elapsedNanos <= lastProcessedFixNanos) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }
        lastProcessedFixNanos = fix.elapsedNanos

        val horizAccM = if (fix.accuracyM.isFinite() && fix.accuracyM > 0.0) fix.accuracyM else 99.0
        currentHorizontalAccM = horizAccM

        val speedAccValid = fix.hasSpeedAccuracy &&
            fix.speedAccuracyMs.isFinite() &&
            fix.speedAccuracyMs > 0.0
        val reliableDopplerDuringWarmup = fix.hasSpeed &&
            fix.speedMs.isFinite() &&
            fix.speedMs >= 0.0 &&
            speedAccValid &&
            fix.speedAccuracyMs <= 1.2
        val effectiveMaxAccM = if (reliableDopplerDuringWarmup) {
            max(maxAllowedGpsErrorMeters.toDouble(), 50.0)
        } else {
            maxAllowedGpsErrorMeters.toDouble()
        }
        if (horizAccM > effectiveMaxAccM) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }

        val providerSwitched = lastLocationProvider != null && lastLocationProvider != fix.provider
        if (providerSwitched) {
            recentFixes.clear()
            currentSpeedSource = GpsSpeedSource.NONE
            currentPositionSpeedMs = 0.0
            currentPositionWindowSec = 0.0
        }
        lastLocationProvider = fix.provider

        // --- Konum penceresi: son 4 saniyenin fix'leri ---
        recentFixes.addLast(fix)
        while (recentFixes.size > MAX_WINDOW_SAMPLES) {
            recentFixes.removeFirst()
        }
        val maxAgeNanos = (MAX_WINDOW_AGE_SEC * 1e9).toLong()
        while (recentFixes.isNotEmpty() &&
            fix.elapsedNanos - recentFixes.first().elapsedNanos > maxAgeNanos
        ) {
            recentFixes.removeFirst()
        }

        val window = positionWindow(fix)
        val windowDtSec = window?.let { (fix.elapsedNanos - it.elapsedNanos) / 1e9 } ?: 0.0
        val windowDistanceM = window?.let {
            haversineMeters(it.latitudeDeg, it.longitudeDeg, fix.latitudeDeg, fix.longitudeDeg)
        } ?: 0.0
        val windowSpeedMs = if (windowDtSec > 0.0) windowDistanceM / windowDtSec else 0.0
        val windowAccuracyM = max(horizAccM, window?.accuracyM ?: horizAccM)
        // Konum gürültüsü doğruluk yarıçapıyla ölçeklenir; 3 s'lik pencerede
        // 1.2 m/s'lik yürüyüş hızı bile 5 m doğrulukla güvenle ayrılır.
        val windowMoveThresholdM = max(2.0, 0.6 * windowAccuracyM)
        val positionSpeedValid = window != null &&
            windowDtSec >= MIN_POSITION_WINDOW_SEC &&
            windowSpeedMs.isFinite() &&
            windowSpeedMs in 0.0..MAX_PLAUSIBLE_SPEED_MS &&
            windowDistanceM >= windowMoveThresholdM

        currentPositionSpeedMs = if (window != null) windowSpeedMs else 0.0
        currentPositionWindowSec = windowDtSec
        if (fix.satelliteCount > 0) currentSatelliteCount = fix.satelliteCount
        if (fix.hasAltitude && fix.altitudeM.isFinite()) {
            currentHasAltitude = true
            currentAltitudeM = fix.altitudeM
        }

        val deadbandMs = stationaryDeadbandKmh / 3.6
        val dopplerPresent = fix.hasSpeed && fix.speedMs.isFinite() && fix.speedMs >= 0.0
        // Hız doğruluğu yoksa (eski API / bazı sağlayıcılar) Doppler yine
        // kullanılır; konum penceresi varsa aşağıda çapraz kontrol edilir.
        val dopplerQualityOk = dopplerPresent &&
            fix.speedMs <= MAX_PLAUSIBLE_SPEED_MS &&
            (!speedAccValid || fix.speedAccuracyMs <= max(1.4, 0.55 * horizAccM))

        var speedAccMs = when {
            speedAccValid -> fix.speedAccuracyMs.coerceIn(0.05, 20.0)
            dopplerPresent -> 0.40
            positionSpeedValid -> max(0.75, 0.5 * windowAccuracyM / windowDtSec).coerceIn(0.75, 20.0)
            else -> 1.0
        }

        var candidateSpeedMs: Double
        var source = GpsSpeedSource.NONE
        if (dopplerQualityOk) {
            candidateSpeedMs = fix.speedMs
            source = GpsSpeedSource.DOPPLER

            if (positionSpeedValid) {
                val pos = windowSpeedMs
                val dopplerFrozenAtZero = candidateSpeedMs < deadbandMs &&
                    pos >= deadbandMs &&
                    windowDistanceM > windowMoveThresholdM * 1.10
                val dopplerClearlyUnderreads = pos > candidateSpeedMs * 1.6 + 2.0 &&
                    pos >= deadbandMs &&
                    windowDistanceM > windowMoveThresholdM * 1.25
                val dopplerSpike = candidateSpeedMs > pos * 2.6 + 7.0 &&
                    pos >= deadbandMs
                if (dopplerFrozenAtZero || dopplerClearlyUnderreads || dopplerSpike) {
                    candidateSpeedMs = pos
                    source = GpsSpeedSource.POSITION
                    speedAccMs = max(0.75, 0.5 * windowAccuracyM / windowDtSec)
                        .coerceIn(0.75, 20.0)
                }
            }
        } else if (positionSpeedValid) {
            candidateSpeedMs = windowSpeedMs
            source = GpsSpeedSource.POSITION
            speedAccMs = max(0.75, 0.5 * windowAccuracyM / windowDtSec)
                .coerceIn(0.75, 20.0)
        } else if (dopplerPresent) {
            // Doğruluğu zayıf Doppler: duruşta gürültüyü süz, hareket varsa kullan.
            candidateSpeedMs = fix.speedMs
            source = GpsSpeedSource.DOPPLER
        } else {
            // Ne Doppler ne güvenilir konum penceresi var (ilk fix, çok kısa dt
            // veya sağlayıcı değişimi). Sağlayıcı değiştiyse konum sıçraması hız
            // sayılmaz; aksi halde dürüst 0 kabul edilir.
            lastFixArrivalNanos = nowElapsedNanos
            if (providerSwitched) {
                return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
            }
            val firstFixEver = !hasValidFix
            hasValidFix = true
            val dtSinceAccepted = if (lastAcceptedFixNanos > 0L) {
                ((fix.elapsedNanos - lastAcceptedFixNanos) / 1e9).coerceAtLeast(0.0)
            } else {
                Double.POSITIVE_INFINITY
            }
            // 0.35 s'den kısa aralıkla gelen konum sıçramaları hız üretmez
            // (2 m / 20 ms = 360 km/h sahte zirvesi). Pencere oluştuysa mesafe
            // zaten gürültü eşiğinin altında kalmıştır: dürüst 0 kabul edilir.
            val acceptAsZero = firstFixEver || window != null || dtSinceAccepted >= MIN_FIX_SPACING_SEC
            if (!acceptAsZero) {
                return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
            }
            targetSpeedMs = 0.0
            currentSpeedSource = GpsSpeedSource.NONE
            lastAcceptedSpeedMs = 0.0
            lastAcceptedFixNanos = fix.elapsedNanos
            acceptedFixCount++
            stepSmoothingTo(nowElapsedNanos)
            return buildSnapshot(accepted = true, nowElapsedNanos = nowElapsedNanos)
        }

        if (source == GpsSpeedSource.DOPPLER) {
            if (candidateSpeedMs < deadbandMs) {
                candidateSpeedMs = 0.0
            } else if (candidateSpeedMs < 1.5 &&
                speedAccValid &&
                fix.speedAccuracyMs >= 0.85 &&
                candidateSpeedMs < fix.speedAccuracyMs * 1.25 &&
                windowDistanceM < max(2.5, horizAccM * 0.45)
            ) {
                // İç mekân Doppler cızırtısı: konum neredeyse hiç değişmemiş.
                candidateSpeedMs = 0.0
            }
        } else if (source == GpsSpeedSource.POSITION && candidateSpeedMs < deadbandMs) {
            candidateSpeedMs = 0.0
        }

        if (!candidateSpeedMs.isFinite() ||
            candidateSpeedMs < 0.0 ||
            candidateSpeedMs > MAX_PLAUSIBLE_SPEED_MS
        ) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }

        // Anti-teleport: fiziksel olarak imkânsız sıçramalar için iki tutarlı
        // fix iste. Konum penceresi zaten 0.9-3 s'lik bir tabana dayandığı için
        // gerçek hızlanmalar bu kapıya takılmaz.
        if (lastAcceptedSpeedMs >= 0.0 && lastAcceptedFixNanos > 0L) {
            val deltaFixSec = ((fix.elapsedNanos - lastAcceptedFixNanos) / 1e9).coerceIn(0.05, 5.0)
            val maxJumpMs = 3.5 + 18.0 * deltaFixSec + min(6.0, 2.5 * speedAccMs)
            if (deltaFixSec < 3.5 && abs(candidateSpeedMs - lastAcceptedSpeedMs) > maxJumpMs) {
                val consistentWithPending = pendingOutlierSpeedMs >= 0.0 &&
                    ((fix.elapsedNanos - pendingOutlierNanos) / 1e9) <= 2.5 &&
                    abs(candidateSpeedMs - pendingOutlierSpeedMs) <=
                    3.5 + 18.0 * ((fix.elapsedNanos - pendingOutlierNanos) / 1e9)
                        .coerceAtLeast(0.05)
                if (!consistentWithPending) {
                    pendingOutlierSpeedMs = candidateSpeedMs
                    pendingOutlierNanos = fix.elapsedNanos
                    return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
                }
            }
        }
        pendingOutlierSpeedMs = -1.0

        // İvme yalnızca ardışık konum hızı örneklerinden türetilir.
        if (lastAcceptedSpeedMs >= 0.0 && lastAcceptedFixNanos > 0L) {
            val dtAcc = (fix.elapsedNanos - lastAcceptedFixNanos) / 1e9
            if (dtAcc in 0.04..2.5) {
                val rawAccel = ((candidateSpeedMs - lastAcceptedSpeedMs) / dtAcc)
                    .coerceIn(-16.0, 14.0)
                val accAlpha = 1.0 - exp(-dtAcc / 0.25)
                gpsAccelMs2 += accAlpha * (rawAccel - gpsAccelMs2)
            } else if (candidateSpeedMs < 0.1) {
                gpsAccelMs2 = 0.0
            }
        }

        if (fix.hasBearing && fix.bearingDeg.isFinite() && candidateSpeedMs > 0.6) {
            currentBearingDeg = normalizeBearing(fix.bearingDeg)
        } else if (window != null && candidateSpeedMs > 0.6) {
            currentBearingDeg = initialBearingDeg(
                window.latitudeDeg,
                window.longitudeDeg,
                fix.latitudeDeg,
                fix.longitudeDeg
            )
        }

        hasValidFix = true
        targetSpeedMs = candidateSpeedMs
        currentSpeedAccMs = speedAccMs
        currentSpeedSource = source
        lastAcceptedSpeedMs = candidateSpeedMs
        lastAcceptedFixNanos = fix.elapsedNanos
        lastFixArrivalNanos = nowElapsedNanos
        acceptedFixCount++

        stepSmoothingTo(nowElapsedNanos)
        return buildSnapshot(accepted = true, nowElapsedNanos = nowElapsedNanos)
    }

    @Synchronized
    fun stepDisplay(nowElapsedNanos: Long): GpsSpeedometerSnapshot {
        stepSmoothingTo(nowElapsedNanos)
        return buildSnapshot(accepted = hasValidFix, nowElapsedNanos = nowElapsedNanos)
    }

    private fun positionWindow(fix: LocationFixSample): LocationFixSample? {
        var anchor: LocationFixSample? = null
        for (sample in recentFixes) {
            val dt = (fix.elapsedNanos - sample.elapsedNanos) / 1e9
            if (dt > MAX_POSITION_WINDOW_SEC) continue
            if (dt < MIN_POSITION_WINDOW_SEC) break
            // Deque yaştan yeniye sıralıdır; son atanan en yeni geçerli penceredir.
            anchor = sample
        }
        return anchor
    }

    private fun stepSmoothingTo(nowElapsedNanos: Long) {
        if (lastStepNanos <= 0L || nowElapsedNanos <= lastStepNanos) {
            lastStepNanos = nowElapsedNanos
            return
        }
        val dtSec = ((nowElapsedNanos - lastStepNanos) / 1e9).coerceIn(0.0, 0.25)
        lastStepNanos = nowElapsedNanos
        if (!hasValidFix || lastFixArrivalNanos <= 0L) {
            targetSpeedMs = 0.0
            smoothedSpeedMs = 0.0
            gpsAccelMs2 = 0.0
            return
        }

        val ageSec = ((nowElapsedNanos - lastFixArrivalNanos) / 1e9).coerceAtLeast(0.0)
        val effectiveTarget = computeEffectiveTargetMs(ageSec)
        if (ageSec > STALE_HOLD_SEC + STALE_DECAY_SPAN_SEC) {
            gpsAccelMs2 = 0.0
        }

        val tau = if (effectiveTarget <= 0.05 || effectiveTarget < smoothedSpeedMs) 0.10 else 0.13
        val alpha = 1.0 - exp(-dtSec / tau)
        smoothedSpeedMs += alpha * (effectiveTarget - smoothedSpeedMs)

        if (effectiveTarget == 0.0 && smoothedSpeedMs < 0.20) {
            smoothedSpeedMs = 0.0
            gpsAccelMs2 = 0.0
            if (ageSec > STALE_HOLD_SEC) {
                targetSpeedMs = 0.0
                lastAcceptedSpeedMs = 0.0
            }
        }
    }

    private fun computeEffectiveTargetMs(ageSec: Double): Double {
        if (!hasValidFix || !ageSec.isFinite()) return 0.0
        if (ageSec <= STALE_HOLD_SEC) return targetSpeedMs
        val fade = (1.0 - (ageSec - STALE_HOLD_SEC) / STALE_DECAY_SPAN_SEC).coerceIn(0.0, 1.0)
        return targetSpeedMs * fade
    }

    private fun buildSnapshot(
        accepted: Boolean,
        nowElapsedNanos: Long
    ): GpsSpeedometerSnapshot {
        val ageSec = if (hasValidFix && lastFixArrivalNanos > 0L) {
            ((nowElapsedNanos - lastFixArrivalNanos) / 1e9).coerceAtLeast(0.0)
        } else {
            Double.POSITIVE_INFINITY
        }
        val effectiveTarget = computeEffectiveTargetMs(ageSec)
        val speedForVector = if (accepted) effectiveTarget else smoothedSpeedMs
        val bearingRad = currentBearingDeg * PI / 180.0
        val vNorth = speedForVector * cos(bearingRad)
        val vEast = speedForVector * sin(bearingRad)
        val stationary = !hasValidFix || (smoothedSpeedMs < 0.22 && effectiveTarget < 0.22)
        val signalStrength = if (!hasValidFix || ageSec >= STALE_HOLD_SEC + STALE_DECAY_SPAN_SEC) {
            0.0
        } else if (ageSec <= STALE_HOLD_SEC) {
            1.0
        } else {
            (1.0 - (ageSec - STALE_HOLD_SEC) / STALE_DECAY_SPAN_SEC).coerceIn(0.0, 1.0)
        }

        return GpsSpeedometerSnapshot(
            accepted = accepted,
            targetSpeedMs = effectiveTarget,
            smoothedSpeedMs = smoothedSpeedMs,
            displayedSpeedKmh = smoothedSpeedMs * 3.6,
            speedAccuracyMs = currentSpeedAccMs,
            horizontalAccuracyM = currentHorizontalAccM,
            bearingDeg = currentBearingDeg,
            vNorthMs = vNorth,
            vEastMs = vEast,
            gpsAccelMs2 = if (stationary) 0.0 else gpsAccelMs2,
            fixAgeSec = ageSec,
            hasFix = hasValidFix,
            isStationary = stationary,
            gpsSpeedSourceBlend = signalStrength,
            speedSource = currentSpeedSource,
            positionSpeedMs = currentPositionSpeedMs,
            positionWindowSec = currentPositionWindowSec,
            hasAltitude = currentHasAltitude,
            altitudeM = currentAltitudeM,
            satelliteCount = currentSatelliteCount,
            acceptedFixCount = acceptedFixCount
        )
    }

    private fun haversineMeters(
        lat1Deg: Double,
        lon1Deg: Double,
        lat2Deg: Double,
        lon2Deg: Double
    ): Double {
        val lat1 = lat1Deg * PI / 180.0
        val lat2 = lat2Deg * PI / 180.0
        val dLat = (lat2Deg - lat1Deg) * PI / 180.0
        val dLon = (lon2Deg - lon1Deg) * PI / 180.0
        val sinLat = sin(dLat * 0.5)
        val sinLon = sin(dLon * 0.5)
        val a = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_M * c
    }

    private fun initialBearingDeg(
        lat1Deg: Double,
        lon1Deg: Double,
        lat2Deg: Double,
        lon2Deg: Double
    ): Double {
        val lat1 = lat1Deg * PI / 180.0
        val lat2 = lat2Deg * PI / 180.0
        val dLon = (lon2Deg - lon1Deg) * PI / 180.0
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeBearing(atan2(y, x) * 180.0 / PI)
    }

    private fun normalizeBearing(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0
}
