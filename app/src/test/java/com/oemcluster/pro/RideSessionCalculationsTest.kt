package com.oemcluster.pro

import com.oemcluster.pro.data.BikePresetCatalog
import com.oemcluster.pro.domain.PerformanceCalculator
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.runtime.RideSessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Sürüş sayacı ve performans matematiğinin regresyon testleri.
 *
 * Buradaki eşikler "gerçek motosiklet ölçümü" değil, sayısal yöntemin kendi
 * analitik çözümüne ne kadar yaklaştığını doğrular: yamuk kuralı, kalkış
 * telafisi ve şanzıman aritmetiğinin sessizce bozulmasını engeller.
 */
class RideSessionCalculationsTest {

    private fun frame(
        speedKmh: Double,
        accelMs2: Double = 0.0,
        timestampNanos: Long = 0L
    ) = UnifiedTelemetryState(
        timestampNanos = timestampNanos,
        trueSpeedMs = speedKmh / 3.6,
        trueSpeedKmh = speedKmh,
        displayedSpeedKmh = speedKmh,
        longitudinalAccelMs2 = accelMs2
    )

    @Test
    fun tripDistanceIntegratesTrapezoidWithinHalfPercent() {
        val session = RideSessionState()
        val dt = 1.0 / 120.0

        // 1 sn'de 0 -> 100 km/h, sonra 10 sn sabit 100 km/h.
        var elapsed = 0.0
        var tNs = 0L
        while (elapsed < 1.0) {
            val v = 100.0 * elapsed
            tNs += 8_333_333L
            session.update(dt, frame(v, timestampNanos = tNs))
            elapsed += dt
        }
        val rampDistanceM = 0.5 * (100.0 / 3.6) * 1.0
        repeat((10.0 / dt).toInt()) {
            tNs += 8_333_333L
            session.update(dt, frame(100.0, timestampNanos = tNs))
        }

        val expectedM = rampDistanceM + (100.0 / 3.6) * 10.0
        val actualM = session.odometerKm * 1000.0
        val errorPct = abs(actualM - expectedM) / expectedM * 100.0
        assertTrue(
            "Mesafe hatası çok yüksek: beklenen=${expectedM}m, ölçülen=${actualM}m (%${"%.2f".format(errorPct)})",
            errorPct < 0.5
        )
        assertEquals(session.odometerKm, session.tripAKm, 1e-9)
        assertEquals(session.odometerKm, session.sessionKm, 1e-9)
    }

    @Test
    fun standingStartCompensatesLaunchAndMatchesAnalyticTime() {
        val session = RideSessionState()
        val accelMs2 = 4.0
        val analyticSec = (100.0 / 3.6) / accelMs2 // 6.944 s

        val dt = 1.0 / 120.0
        var elapsed = 0.0
        var tNs = 0L
        while (elapsed < analyticSec + 1.0) {
            val vMs = accelMs2 * elapsed
            tNs += 8_333_333L
            session.update(
                dt,
                frame(vMs * 3.6, accelMs2 = accelMs2, timestampNanos = tNs)
            )
            elapsed += dt
        }

        assertTrue("0-100 kaydı oluşmadı", session.last0to100Sec > 0.0)
        val error = abs(session.last0to100Sec - analyticSec)
        assertTrue(
            "0-100 sapması fazla: analitik=${"%.3f".format(analyticSec)}s, ölçülen=${"%.3f".format(session.last0to100Sec)}s",
            error < 0.15
        )
        assertTrue(
            "0-60, 0-100'den geç olmamalı (${session.last0to60Sec} / ${session.last0to100Sec})",
            session.last0to60Sec in 0.0..session.last0to100Sec
        )
    }

    @Test
    fun quarterMileTimeMatchesConstantAccelerationDistance() {
        val session = RideSessionState()
        val accelMs2 = 6.0
        // s = a*t²/2 -> t = sqrt(2s/a); 402.336 m
        val analyticSec = sqrt(2.0 * 402.336 / accelMs2)

        val dt = 1.0 / 120.0
        var elapsed = 0.0
        var tNs = 0L
        while (elapsed < analyticSec + 1.0) {
            val vMs = accelMs2 * elapsed
            tNs += 8_333_333L
            session.update(
                dt,
                frame(vMs * 3.6, accelMs2 = accelMs2, timestampNanos = tNs)
            )
            elapsed += dt
        }

        assertTrue("Çeyrek mil kaydı oluşmadı", session.lastQuarterMileSec > 0.0)
        val error = abs(session.lastQuarterMileSec - analyticSec)
        assertTrue(
            "Çeyrek mil sapması fazla: analitik=${"%.3f".format(analyticSec)}s, ölçülen=${"%.3f".format(session.lastQuarterMileSec)}s",
            error < 0.20
        )
    }

    @Test
    fun performanceSnapshotIsConsistentWithMechanicalProfile() {
        var checked = 0
        BikePresetCatalog.all.forEach { bike ->
            val perf = PerformanceCalculator.snapshot(bike)
            assertEquals(bike.profileId, bike.effectiveGearCount, perf.gearCount)

            // Vites büyüdükçe teorik hız artmalı; oranlar küçüldüğü için.
            perf.gears.zipWithNext().forEach { (lower, higher) ->
                assertTrue(
                    "${bike.profileId}: ${higher.gear}. vites hızı ${higher.topSpeedKmh} <= ${lower.gear}. vites ${lower.topSpeedKmh}",
                    higher.topSpeedKmh > lower.topSpeedKmh
                )
            }

            // En yüksek tekerlek torku daima 1. vitestedir.
            assertEquals(bike.profileId, 1, perf.peakWheelTorqueGear)
            assertTrue("${bike.profileId}: teker torku <= 0", perf.peakWheelTorqueNm > 0.0)

            // Optimum devirler fiziksel aralıkta olmalı.
            perf.gears.dropLast(1).forEach { gear ->
                assertTrue(
                    "${bike.profileId}: ${gear.gear}. vites optimum devri ${gear.optimalShiftRpm} rölanti/redline dışında",
                    gear.optimalShiftRpm >= bike.idleRpm && gear.optimalShiftRpm <= bike.redlineRpm
                )
            }

            assertTrue("${bike.profileId}: güç/ağırlık <= 0", perf.powerToWeightHpPerTon > 0.0)
            assertTrue(
                "${bike.profileId}: piston hızı mantıksız (${perf.meanPistonSpeedAtRedlineMs} m/s)",
                perf.meanPistonSpeedAtRedlineMs in 3.0..40.0
            )
            checked++
        }
        assertTrue("Hiç motor profili doğrulanmadı", checked > 250)
    }

    @Test
    fun optimalShiftRpmIsAlwaysPhysical() {
        val bike = BikePresetCatalog.all.first { it.effectiveGearCount >= 6 }
        val shifts = bike.computeAllOptimalShiftRpms()
        assertEquals(bike.effectiveGearCount, shifts.size)

        shifts.forEachIndexed { index, shiftRpm ->
            assertTrue(
                "${bike.profileId}: ${index + 1}. vites optimum devri $shiftRpm rölantinin altında",
                shiftRpm >= bike.idleRpm
            )
            assertTrue(
                "${bike.profileId}: ${index + 1}. vites optimum devri $shiftRpm redline'ın üstünde",
                shiftRpm <= bike.redlineRpm
            )
        }
        // Son vitesin "optimum" noktası yoktur; redline döner.
        assertEquals(bike.redlineRpm, shifts.last(), 1e-9)
    }

    @Test
    fun fuelModelScalesWithLoadAndStopsWhenEngineOff() {
        val bike = BikePresetCatalog.all.first { it.displacementCc in 350..450 }
        val dt = 1.0 / 120.0

        fun run(seconds: Double, wheelHp: Double, rpm: Double): RideSessionState {
            val session = RideSessionState()
            var tNs = 0L
            repeat((seconds / dt).toInt()) {
                tNs += 8_333_333L
                session.update(
                    dt,
                    frame(90.0, timestampNanos = tNs).copy(
                        actualEngineRpm = rpm,
                        estimatedWheelHorsepower = wheelHp
                    ),
                    bike
                )
            }
            return session
        }

        // 90 km/h sabit hız, 10 tekerlek beygiri: tipik 400 cc tüketimi.
        val cruise = run(60.0, wheelHp = 10.0, rpm = 5_000.0)
        val l100 = cruise.sessionFuelConsumptionLPer100Km
        assertTrue("Mesafe birikmedi: ${cruise.sessionKm} km", cruise.sessionKm > 1.4)
        assertTrue("90 km/h tüketimi gerçekçi değil: $l100 L/100km", l100 in 2.0..7.0)
        assertTrue(
            "Anlık tüketim seans ortalamasından kopuk: ${cruise.instantFuelConsumptionLPer100Km}",
            cruise.instantFuelConsumptionLPer100Km in 1.5..8.0
        )

        // Aynı hızda daha fazla güç daha fazla yakıt yakmalı.
        val hard = run(60.0, wheelHp = 30.0, rpm = 9_000.0)
        assertTrue(
            "Yük tüketimi artırmadı: ${hard.sessionFuelConsumptionLPer100Km} <= $l100",
            hard.sessionFuelConsumptionLPer100Km > l100
        )

        // Motor dönmüyorsa yakıt tüketilmez.
        val off = run(30.0, wheelHp = 0.0, rpm = 0.0)
        assertEquals(0.0, off.fuelUsedLiters, 1e-12)
        assertEquals(0.0, off.fuelFlowLPerHour, 1e-12)

        // Park hâlinde rölanti devri görünse bile seans hareketle başlamadığı
        // için yakıt sayılmaz; uygulamanın açık kalması tüketim üretmemeli.
        val parked = RideSessionState()
        repeat(240) {
            parked.update(dt, frame(0.0).copy(actualEngineRpm = 1_450.0), bike)
        }
        assertEquals(0.0, parked.fuelUsedLiters, 1e-12)
        assertEquals(0.0, parked.fuelFlowLPerHour, 1e-12)

        // Trip A sıfırlaması seans yakıtını da temizler.
        cruise.resetTripA()
        assertEquals(0.0, cruise.fuelUsedLiters, 1e-12)
    }

    @Test
    fun simulatedRideNeverPollutesOdometerOrTripCounters() {
        val session = RideSessionState()
        val bike = BikePresetCatalog.all.first { it.displacementCc in 350..450 }
        val dt = 1.0 / 120.0
        var tNs = 0L

        // 8 saniye boyunca simülatör 160 km/h gösteriyor (gerçek GPS/IMU
        // sensörleri devre dışı). Odo/trip/ortalama/yakıt/rekorlar kirlenmemeli.
        repeat((8.0 / dt).toInt()) {
            tNs += 8_333_333L
            session.update(
                dt,
                frame(160.0, timestampNanos = tNs).copy(
                    actualEngineRpm = 9_000.0,
                    estimatedWheelHorsepower = 45.0
                ),
                bike,
                simulated = true
            )
        }

        assertEquals("Simülasyon odo'yu artırmamalı", 0.0, session.odometerKm, 1e-12)
        assertEquals("Simülasyon trip A'yı artırmamalı", 0.0, session.tripAKm, 1e-12)
        assertEquals("Simülasyon trip B'yi artırmamalı", 0.0, session.tripBKm, 1e-12)
        assertEquals("Simülasyon seans mesafesini artırmamalı", 0.0, session.sessionKm, 1e-12)
        assertEquals("Simülasyon ortalama hızı bozmamalı", 0.0, session.avgSpeedKmh, 1e-12)
        assertEquals("Simülasyon sürüş süresini artırmamalı", 0.0, session.rideTimeSeconds, 1e-12)
        assertEquals("Simülasyon yakıt yakmamalı", 0.0, session.fuelUsedLiters, 1e-12)
        assertEquals("Simülasyon zirve hız rekorunu bozmamalı", 0.0, session.peakSpeedKmh, 1e-12)

        // Drag ölçümü çalışmaya devam eder: kullanıcının bilerek başlattığı test.
        assertTrue("Simülasyonda drag hızı izlenmeli", session.dragSpeedKmh > 100.0)
    }
}
