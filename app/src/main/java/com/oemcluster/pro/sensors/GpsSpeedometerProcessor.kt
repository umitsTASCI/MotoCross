package com.oemcluster.pro.sensors

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin location-only speedometer processor (no IMU accelerometer integration).
 *
 * Models real Android GPS speedometer apps:
 * - Uses hardware GNSS Doppler speed (`hasSpeed`) as primary velocity measurement.
 * - Falls back to Haversine displacement / dt only within the same provider when dt >= 0.35 s,
 *   preventing tiny-dt jitter spikes (e.g. 2 m / 0.02 s = 360 km/h).
 * - Filters stationary indoor/parked noise without locking out legitimate slow speeds (~4-6 km/h).
 * - Smoothly interpolates display speed toward live GPS speed at render cadence and decays toward
 *   0 km/h when GNSS updates go stale (> 2.5 s), starting strictly at 0 km/h with no fix.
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
    val provider: String = "gps"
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
    val gpsSpeedSourceBlend: Double = 0.0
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
        const val MIN_HAVERSINE_DT_SEC = 0.35
        const val ANCHOR_ROTATE_WITH_SPEED_DT_SEC = 0.50
        const val MAX_HAVERSINE_DT_SEC = 5.0
        const val MAX_PLAUSIBLE_SPEED_MS = 105.0
        const val STALE_HOLD_SEC = 2.5
        const val STALE_DECAY_SPAN_SEC = 2.0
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
    private var anchorFix: LocationFixSample? = null

    private var hasValidFix: Boolean = false
    private var lastAcceptedSpeedMs: Double = -1.0
    private var lastAcceptedFixNanos: Long = 0L
    private var pendingOutlierSpeedMs: Double = -1.0
    private var pendingOutlierNanos: Long = 0L

    private var targetSpeedMs: Double = 0.0
    private var smoothedSpeedMs: Double = 0.0
    private var lastStepNanos: Long = 0L
    private var currentSpeedAccMs: Double = 0.5
    private var currentHorizontalAccM: Double = 99.0
    private var currentBearingDeg: Double = 0.0
    private var gpsAccelMs2: Double = 0.0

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
        anchorFix = null
        hasValidFix = false
        lastAcceptedSpeedMs = -1.0
        lastAcceptedFixNanos = 0L
        pendingOutlierSpeedMs = -1.0
        pendingOutlierNanos = 0L
        targetSpeedMs = 0.0
        smoothedSpeedMs = 0.0
        lastStepNanos = 0L
        currentSpeedAccMs = 0.5
        currentHorizontalAccM = 99.0
        currentBearingDeg = 0.0
        gpsAccelMs2 = 0.0
    }

    @Synchronized
    fun onLocationFix(
        fix: LocationFixSample,
        nowElapsedNanos: Long = fix.elapsedNanos
    ): GpsSpeedometerSnapshot {
        if (!fix.latitudeDeg.isFinite() || !fix.longitudeDeg.isFinite() || fix.elapsedNanos <= 0L) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }

        // Priority to hardware GPS_PROVIDER; ignore FUSED fixes while GPS is fresh.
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
            anchorFix = null
        }
        lastLocationProvider = fix.provider

        val prevAnchor = anchorFix
        val anchorDtSec = if (prevAnchor != null) {
            (fix.elapsedNanos - prevAnchor.elapsedNanos) / 1e9
        } else {
            0.0
        }
        val canComputeHaversine = prevAnchor != null &&
            anchorDtSec >= MIN_HAVERSINE_DT_SEC &&
            anchorDtSec <= MAX_HAVERSINE_DT_SEC
        val distanceM = if (prevAnchor != null) {
            haversineMeters(
                prevAnchor.latitudeDeg,
                prevAnchor.longitudeDeg,
                fix.latitudeDeg,
                fix.longitudeDeg
            )
        } else {
            0.0
        }
        val haversineSpeedMs = if (canComputeHaversine) distanceM / anchorDtSec else 0.0

        val deadbandMs = stationaryDeadbandKmh / 3.6
        val useDoppler = fix.hasSpeed && fix.speedMs.isFinite() && fix.speedMs >= 0.0

        var speedAccMs = when {
            speedAccValid -> fix.speedAccuracyMs.coerceIn(0.05, 20.0)
            useDoppler -> 0.40
            canComputeHaversine -> max(0.75, 0.5 * horizAccM / anchorDtSec).coerceIn(0.75, 20.0)
            else -> 1.0
        }

        var candidateSpeedMs: Double
        var nextAnchor: LocationFixSample? = null
        if (useDoppler) {
            candidateSpeedMs = fix.speedMs

            // Fallback to Haversine only if Doppler is frozen at 0 while the device clearly moved
            // well outside both fixes' error circles.
            if (candidateSpeedMs < deadbandMs &&
                canComputeHaversine &&
                anchorDtSec >= 0.8 &&
                haversineSpeedMs >= deadbandMs &&
                distanceM > max(6.0, 1.3 * max(horizAccM, prevAnchor!!.accuracyM))
            ) {
                candidateSpeedMs = haversineSpeedMs
                speedAccMs = max(0.75, 0.5 * horizAccM / anchorDtSec).coerceIn(0.75, 20.0)
            } else {
                // Suppress noisy indoor Doppler jitter without starving valid low-speed motion.
                if (candidateSpeedMs < deadbandMs) {
                    candidateSpeedMs = 0.0
                } else if (candidateSpeedMs < 1.5 &&
                    speedAccValid &&
                    speedAccMs >= 0.85 &&
                    candidateSpeedMs < speedAccMs * 1.25 &&
                    prevAnchor != null &&
                    anchorDtSec >= 0.8 &&
                    distanceM < max(2.5, horizAccM * 0.45)
                ) {
                    candidateSpeedMs = 0.0
                }
            }

            if (prevAnchor == null || anchorDtSec >= ANCHOR_ROTATE_WITH_SPEED_DT_SEC || anchorDtSec > MAX_HAVERSINE_DT_SEC) {
                nextAnchor = fix
            }
        } else {
            // Position-only fix (`!hasSpeed`): anchor first, never divide by tiny dt < 0.35 s.
            lastFixArrivalNanos = nowElapsedNanos
            if (prevAnchor == null || anchorDtSec > MAX_HAVERSINE_DT_SEC) {
                anchorFix = fix
                if (!hasValidFix) {
                    hasValidFix = true
                    targetSpeedMs = 0.0
                    lastAcceptedSpeedMs = 0.0
                    lastAcceptedFixNanos = fix.elapsedNanos
                }
                return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
            }
            if (anchorDtSec < MIN_HAVERSINE_DT_SEC) {
                return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
            }

            nextAnchor = fix
            val minPositionMoveM = max(2.5, 0.55 * max(horizAccM, prevAnchor.accuracyM))
            candidateSpeedMs = if (distanceM < minPositionMoveM || haversineSpeedMs < deadbandMs) {
                0.0
            } else {
                haversineSpeedMs
            }
        }

        if (!candidateSpeedMs.isFinite() || candidateSpeedMs < 0.0 || candidateSpeedMs > MAX_PLAUSIBLE_SPEED_MS) {
            return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
        }

        // Anti-teleport gate: require 2 mutually consistent fixes for physically improbable jumps.
        if (lastAcceptedSpeedMs >= 0.0 && lastAcceptedFixNanos > 0L) {
            val deltaFixSec = ((fix.elapsedNanos - lastAcceptedFixNanos) / 1e9).coerceIn(0.05, 5.0)
            val maxJumpMs = 3.5 + 18.0 * deltaFixSec + min(6.0, 2.5 * speedAccMs)
            if (deltaFixSec < 3.5 && abs(candidateSpeedMs - lastAcceptedSpeedMs) > maxJumpMs) {
                val consistentWithPending = pendingOutlierSpeedMs >= 0.0 &&
                    ((fix.elapsedNanos - pendingOutlierNanos) / 1e9) <= 2.5 &&
                    abs(candidateSpeedMs - pendingOutlierSpeedMs) <=
                    3.5 + 18.0 * ((fix.elapsedNanos - pendingOutlierNanos) / 1e9).coerceAtLeast(0.05)
                if (!consistentWithPending) {
                    pendingOutlierSpeedMs = candidateSpeedMs
                    pendingOutlierNanos = fix.elapsedNanos
                    return buildSnapshot(accepted = false, nowElapsedNanos = nowElapsedNanos)
                }
            }
        }
        pendingOutlierSpeedMs = -1.0
        if (nextAnchor != null) {
            anchorFix = nextAnchor
        }

        // Estimate longitudinal acceleration solely from consecutive location speed samples.
        if (lastAcceptedSpeedMs >= 0.0 && lastAcceptedFixNanos > 0L) {
            val dtAcc = (fix.elapsedNanos - lastAcceptedFixNanos) / 1e9
            if (dtAcc in 0.04..2.5) {
                val rawAccel = ((candidateSpeedMs - lastAcceptedSpeedMs) / dtAcc).coerceIn(-16.0, 14.0)
                val accAlpha = 1.0 - exp(-dtAcc / 0.25)
                gpsAccelMs2 += accAlpha * (rawAccel - gpsAccelMs2)
            } else if (candidateSpeedMs < 0.1) {
                gpsAccelMs2 = 0.0
            }
        }

        if (fix.hasBearing && fix.bearingDeg.isFinite() && candidateSpeedMs > 0.6) {
            currentBearingDeg = ((fix.bearingDeg % 360.0) + 360.0) % 360.0
        } else if (!fix.hasBearing && canComputeHaversine && candidateSpeedMs > 0.6) {
            prevAnchor?.let { anchor ->
                currentBearingDeg = initialBearingDeg(
                    anchor.latitudeDeg,
                    anchor.longitudeDeg,
                    fix.latitudeDeg,
                    fix.longitudeDeg
                )
            }
        }

        hasValidFix = true
        targetSpeedMs = candidateSpeedMs
        currentSpeedAccMs = speedAccMs
        lastAcceptedSpeedMs = candidateSpeedMs
        lastAcceptedFixNanos = fix.elapsedNanos
        lastFixArrivalNanos = nowElapsedNanos

        stepSmoothingTo(nowElapsedNanos)
        return buildSnapshot(accepted = true, nowElapsedNanos = nowElapsedNanos)
    }

    @Synchronized
    fun stepDisplay(nowElapsedNanos: Long): GpsSpeedometerSnapshot {
        stepSmoothingTo(nowElapsedNanos)
        return buildSnapshot(accepted = hasValidFix, nowElapsedNanos = nowElapsedNanos)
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

    private fun buildSnapshot(accepted: Boolean, nowElapsedNanos: Long): GpsSpeedometerSnapshot {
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
            gpsSpeedSourceBlend = signalStrength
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
        val rawDeg = atan2(y, x) * 180.0 / PI
        return ((rawDeg % 360.0) + 360.0) % 360.0
    }
}
