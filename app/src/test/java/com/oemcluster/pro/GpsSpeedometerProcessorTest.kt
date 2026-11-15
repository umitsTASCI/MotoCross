package com.oemcluster.pro

import com.oemcluster.pro.domain.GpsSpeedSource
import com.oemcluster.pro.sensors.GpsSpeedometerProcessor
import com.oemcluster.pro.sensors.LocationFixSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class GpsSpeedometerProcessorTest {

    private val baseLat = 41.0082
    private val baseLon = 28.9784

    private fun latAfterNorthMeters(meters: Double): Double {
        return baseLat + (meters / 6_371_000.0) * (180.0 / PI)
    }

    private fun fix(
        timeSec: Double,
        northMeters: Double = 0.0,
        accuracyM: Double = 6.0,
        hasSpeed: Boolean = true,
        speedMs: Double = 0.0,
        hasSpeedAccuracy: Boolean = true,
        speedAccuracyMs: Double = 0.3,
        hasBearing: Boolean = true,
        bearingDeg: Double = 0.0,
        provider: String = GpsSpeedometerProcessor.PROVIDER_GPS,
        altitudeM: Double = 0.0,
        hasAltitude: Boolean = false,
        satelliteCount: Int = 0
    ) = LocationFixSample(
        latitudeDeg = latAfterNorthMeters(northMeters),
        longitudeDeg = baseLon,
        accuracyM = accuracyM,
        hasSpeed = hasSpeed,
        speedMs = speedMs,
        hasSpeedAccuracy = hasSpeedAccuracy,
        speedAccuracyMs = speedAccuracyMs,
        hasBearing = hasBearing,
        bearingDeg = bearingDeg,
        elapsedNanos = (timeSec * 1_000_000_000.0).toLong(),
        provider = provider,
        hasAltitude = hasAltitude,
        altitudeM = altitudeM,
        satelliteCount = satelliteCount
    )

    @Test
    fun withoutAnyFixSpeedRemainsStrictlyZeroOverTime() {
        val processor = GpsSpeedometerProcessor()
        var tNs = 1_000_000_000L
        repeat(600) {
            tNs += 8_333_333L
            val snap = processor.stepDisplay(tNs)
            assertEquals(0.0, snap.displayedSpeedKmh, 1e-9)
            assertEquals(0.0, snap.targetSpeedMs, 1e-9)
            assertTrue(snap.isStationary)
            assertFalse(snap.hasFix)
        }
    }

    @Test
    fun stationaryIndoorDopplerJitterAndLowAccuracyStaysZero() {
        val processor = GpsSpeedometerProcessor(stationaryDeadbandKmh = 1.6, maxAllowedGpsErrorMeters = 35f)
        // High speedAccuracyMs jitter indoors while GPS position stays within 1 m.
        val snap1 = processor.onLocationFix(
            fix(timeSec = 10.0, northMeters = 0.0, accuracyM = 20.0, speedMs = 0.35, speedAccuracyMs = 0.9)
        )
        assertEquals(0.0, snap1.targetSpeedMs, 1e-9)
        assertTrue(snap1.isStationary)

        // Indoor spike: Doppler claims 1.1 m/s (~4 km/h) but speedAccuracyMs=1.4 m/s and displacement < 1 m.
        val snap2 = processor.onLocationFix(
            fix(timeSec = 11.0, northMeters = 0.6, accuracyM = 20.0, speedMs = 1.1, speedAccuracyMs = 1.4)
        )
        assertEquals(0.0, snap2.targetSpeedMs, 1e-9)
        assertEquals(0.0, snap2.displayedSpeedKmh, 1e-9)
        assertTrue(snap2.isStationary)
    }

    @Test
    fun stationaryPositionOnlyJitterInsideErrorCircleStaysZero() {
        val processor = GpsSpeedometerProcessor()
        // Position-only fixes jumping 3 m inside 18 m error circle.
        processor.onLocationFix(fix(timeSec = 10.0, northMeters = 0.0, accuracyM = 18.0, hasSpeed = false))
        val snap = processor.onLocationFix(
            fix(timeSec = 11.0, northMeters = 3.0, accuracyM = 18.0, hasSpeed = false)
        )
        assertTrue(snap.accepted)
        assertEquals(0.0, snap.targetSpeedMs, 1e-9)
        assertEquals(0.0, snap.displayedSpeedKmh, 1e-9)
    }

    @Test
    fun tinyDtPositionOnlyBurstDoesNotSpikeTo360Kmh() {
        val processor = GpsSpeedometerProcessor()
        processor.onLocationFix(fix(timeSec = 10.00, northMeters = 0.0, accuracyM = 8.0, hasSpeed = false))
        // 2.0 m jitter only 20 ms later -> naive distance/dt would equal 100 m/s = 360 km/h!
        val burstSnap = processor.onLocationFix(
            fix(timeSec = 10.02, northMeters = 2.0, accuracyM = 8.0, hasSpeed = false)
        )
        assertFalse(burstSnap.accepted)
        assertEquals(0.0, burstSnap.targetSpeedMs, 1e-9)
        assertEquals(0.0, burstSnap.displayedSpeedKmh, 1e-9)
    }

    @Test
    fun slowWalkingSpeedTracksCleanlyAfterStandstillWithoutLockup() {
        val processor = GpsSpeedometerProcessor()
        // Wait stationary for 3 seconds (would trigger old 0.7s ZUPT lockup at <= 1.60 m/s!).
        for (sec in 1..4) {
            processor.onLocationFix(
                fix(timeSec = sec.toDouble(), northMeters = 0.0, accuracyM = 15.0, speedMs = 0.0, speedAccuracyMs = 0.25)
            )
        }
        // Start rolling/walking at 4.5 km/h (1.25 m/s) with realistic 15 m accuracy.
        var totalN = 0.0
        for (step in 5..8) {
            totalN += 1.25
            val snap = processor.onLocationFix(
                fix(
                    timeSec = step.toDouble(),
                    northMeters = totalN,
                    accuracyM = 15.0,
                    speedMs = 1.25,
                    speedAccuracyMs = 0.30
                )
            )
            assertTrue("Expected low speed fix at t=$step to be accepted", snap.accepted)
            assertEquals(1.25, snap.targetSpeedMs, 1e-6)
        }
        // Step 120 Hz frames for 1 second after last fix.
        var finalSnap = processor.stepDisplay(8_000_000_000L)
        repeat(120) { i ->
            finalSnap = processor.stepDisplay(8_000_000_000L + (i + 1) * 8_333_333L)
        }
        assertEquals(4.5, finalSnap.displayedSpeedKmh, 0.2)
        assertFalse(finalSnap.isStationary)
    }

    @Test
    fun dopplerCruisingWorksFromFirstFixAndSmoothlyTracks120KmH() {
        val processor = GpsSpeedometerProcessor()
        val targetMs = 120.0 / 3.6 // 33.333 m/s
        val snap1 = processor.onLocationFix(
            fix(timeSec = 1.0, northMeters = 0.0, accuracyM = 5.0, speedMs = targetMs, speedAccuracyMs = 0.2)
        )
        assertTrue(snap1.accepted)
        assertEquals(targetMs, snap1.targetSpeedMs, 1e-6)

        var snap = snap1
        var tNs = 1_000_000_000L
        repeat(120) {
            tNs += 8_333_333L
            snap = processor.stepDisplay(tNs)
        }
        assertEquals(120.0, snap.displayedSpeedKmh, 0.5)
        assertFalse(snap.isStationary)
    }

    @Test
    fun providerSwitchResetsAnchorWithoutBogusHaversineJump() {
        val processor = GpsSpeedometerProcessor()
        processor.onLocationFix(
            fix(
                timeSec = 10.0,
                northMeters = 0.0,
                accuracyM = 10.0,
                hasSpeed = true,
                speedMs = 10.0,
                provider = GpsSpeedometerProcessor.PROVIDER_GPS
            )
        )
        // > 2.5 s later, GPS goes silent and FUSED_PROVIDER delivers a position 400 m shifted without speed.
        val fusedSnap = processor.onLocationFix(
            fix(
                timeSec = 14.0,
                northMeters = 400.0,
                accuracyM = 12.0,
                hasSpeed = false,
                provider = GpsSpeedometerProcessor.PROVIDER_FUSED
            )
        )
        assertFalse(fusedSnap.accepted)
        // Still holds previous 10 m/s target rather than jumping to 100 m/s (400 m / 4 s = 360 km/h)!
        assertEquals(10.0, fusedSnap.targetSpeedMs, 1e-6)
    }

    @Test
    fun staleSignalDecaysSpeedSmoothlyBackToZero() {
        val processor = GpsSpeedometerProcessor()
        processor.onLocationFix(
            fix(timeSec = 10.0, northMeters = 0.0, accuracyM = 5.0, speedMs = 20.0, speedAccuracyMs = 0.2)
        )
        var tNs = 10_000_000_000L
        // 1 s of frames keeps 72 km/h alive during brief updates.
        repeat(120) {
            tNs += 8_333_333L
            processor.stepDisplay(tNs)
        }
        val aliveSnap = processor.stepDisplay(tNs)
        assertEquals(72.0, aliveSnap.displayedSpeedKmh, 0.5)

        // Advance 5.5 more seconds with zero fixes -> speed decays completely to 0 km/h.
        repeat(660) {
            tNs += 8_333_333L
            processor.stepDisplay(tNs)
        }
        val staleSnap = processor.stepDisplay(tNs)
        assertEquals(0.0, staleSnap.displayedSpeedKmh, 1e-6)
        assertTrue(staleSnap.isStationary)
    }

    @Test
    fun singleTeleportSpikeIsRejectedAndConsistentSpeedResumes() {
        val processor = GpsSpeedometerProcessor()
        processor.onLocationFix(fix(timeSec = 10.0, speedMs = 0.0))
        // Impossible 100 m/s (360 km/h) single-fix glitch right after 0.
        val spikeSnap = processor.onLocationFix(fix(timeSec = 10.5, speedMs = 100.0, speedAccuracyMs = 0.5))
        assertFalse(spikeSnap.accepted)
        assertEquals(0.0, spikeSnap.targetSpeedMs, 1e-9)

        // Real gentle acceleration resumes at 5 m/s -> accepted cleanly.
        val realSnap = processor.onLocationFix(fix(timeSec = 11.0, speedMs = 5.0, speedAccuracyMs = 0.3))
        assertTrue(realSnap.accepted)
        assertEquals(5.0, realSnap.targetSpeedMs, 1e-9)
    }

    @Test
    fun positionOnlyMotionProducesSpeedFromHaversineWindow() {
        val processor = GpsSpeedometerProcessor()
        // 1 Hz, motorlu araç hızı (10 m/s = 36 km/h), sağlayıcı hız vermiyor.
        processor.onLocationFix(fix(timeSec = 10.0, northMeters = 0.0, accuracyM = 5.0, hasSpeed = false))
        var snap = processor.onLocationFix(
            fix(timeSec = 11.0, northMeters = 10.0, accuracyM = 5.0, hasSpeed = false)
        )
        assertTrue("Konum penceresi hızı kabul edilmeliydi", snap.accepted)
        assertEquals(GpsSpeedSource.POSITION, snap.speedSource)
        assertEquals(10.0, snap.targetSpeedMs, 1e-3)
        assertEquals(1.0, snap.positionWindowSec, 1e-6)

        // Sonraki fix'lerde de pencere güncel kalır (kayan pencere).
        snap = processor.onLocationFix(
            fix(timeSec = 12.0, northMeters = 20.0, accuracyM = 5.0, hasSpeed = false)
        )
        assertEquals(GpsSpeedSource.POSITION, snap.speedSource)
        assertEquals(10.0, snap.targetSpeedMs, 1e-3)

        // 120 Hz gösterge adımları hedefe yaklaşır: 10 m/s = 36 km/h.
        var tNs = 12_000_000_000L
        repeat(120) {
            tNs += 8_333_333L
            snap = processor.stepDisplay(tNs)
        }
        assertEquals(36.0, snap.displayedSpeedKmh, 0.6)
        assertFalse(snap.isStationary)
    }

    @Test
    fun frozenDopplerAtZeroFallsBackToPositionWindow() {
        val processor = GpsSpeedometerProcessor()
        // Araç 8 m/s (28.8 km/h) gidiyor ama alıcı hasSpeed=true & speed=0
        // gönderiyor: üst üste iki fix aynı sahte sıfırı verir.
        processor.onLocationFix(
            fix(timeSec = 10.0, northMeters = 0.0, accuracyM = 5.0, speedMs = 0.0, speedAccuracyMs = 0.2)
        )
        val snap = processor.onLocationFix(
            fix(timeSec = 11.0, northMeters = 8.0, accuracyM = 5.0, speedMs = 0.0, speedAccuracyMs = 0.2)
        )
        assertTrue(snap.accepted)
        assertEquals(
            "Donmuş Doppler yerine konum penceresi kullanılmalı",
            GpsSpeedSource.POSITION,
            snap.speedSource
        )
        assertEquals(8.0, snap.targetSpeedMs, 1e-3)
    }

    @Test
    fun altitudeAndSatelliteCountReachSnapshot() {
        val processor = GpsSpeedometerProcessor()
        val snap = processor.onLocationFix(
            fix(
                timeSec = 10.0,
                northMeters = 0.0,
                accuracyM = 4.0,
                speedMs = 12.0,
                speedAccuracyMs = 0.2,
                altitudeM = 128.5,
                hasAltitude = true,
                satelliteCount = 9
            )
        )
        assertTrue(snap.accepted)
        assertTrue("İrtifa snapshot'a taşınmadı", snap.hasAltitude)
        assertEquals(128.5, snap.altitudeM, 1e-9)
        assertEquals(9, snap.satelliteCount)
    }
}
