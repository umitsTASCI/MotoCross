package com.oemcluster.pro.domain

import kotlin.math.max

/**
 * Bir vitesin statik (fizik tabanlı) performans değerleri.
 *
 * Hepsi garaj profilinden türetilir; gösterge görünümünden bağımsızdır.
 */
data class GearPerformance(
    val gear: Int,
    /** Vites kutusu oranı i_gear[n]. */
    val ratio: Double,
    /** Toplam oran: i_primary * (Z_rear / Z_front) * i_gear[n]. */
    val overallRatio: Double,
    /** Redline'da bu viteste ulaşılan teorik tekerlek hızı [km/h]. */
    val topSpeedKmh: Double,
    /** Bu vitesten büyütmek için hesaplanan optimum devir [RPM]. */
    val optimalShiftRpm: Double,
    /** Maksimum tork devrinde bu vitesin tekerlek torku [Nm]. */
    val wheelTorqueNm: Double
)

/**
 * Aktif motosikletin hesaplanabilir performans özeti.
 *
 * Arayüzde "dyno" paneli olarak gösterilir. Değerler iddia değil, garajdaki
 * mekanik profilden yapılan aritmetiktir; gerçek ölçüm (drag box) ile
 * karşılaştırılabilir olsun diye ayrı tutulur.
 */
data class PerformanceSnapshot(
    val gears: List<GearPerformance>,
    /** Tüm vitesler içinde en yüksek teorik hız [km/h]. */
    val topSpeedKmh: Double,
    /** En yüksek tekerlek torku [Nm] ve hangi viteste oluştuğu. */
    val peakWheelTorqueNm: Double,
    val peakWheelTorqueGear: Int,
    /** Motorun katalog gücü [hp]. */
    val maxPowerHp: Double,
    /** Güç/ağırlık oranı [hp/ton]. */
    val powerToWeightHpPerTon: Double,
    /** Redline'da ortalama piston hızı [m/s]. */
    val meanPistonSpeedAtRedlineMs: Double,
    /** Tam depo teorik menzil [km]. */
    val fullTankRangeKm: Double,
    val primaryReductionRatio: Double,
    val finalDriveRatio: Double
) {
    val gearCount: Int get() = gears.size
}

/**
 * Şanzıman ve motor eğrisinden türetilen performans hesabı.
 *
 * Not: [BikeMechanicalProfile.computeOptimalShiftRpmForGear] ile aynı
 * kesişim algoritmasını kullanır (C++ VirtualEcuPhysicsEngine ile de
 * hizalıdır), böylece panelde görünen devir shift-light'ın kullandığı
 * devirle aynıdır.
 */
object PerformanceCalculator {

    fun snapshot(bike: BikeMechanicalProfile): PerformanceSnapshot {
        val gearCount = bike.effectiveGearCount
        val primary = bike.primaryReductionRatio.coerceAtLeast(0.01)
        val finalDrive = bike.finalDriveRatio.coerceAtLeast(0.01)
        val efficiency = bike.finalDriveType.mechanicalEfficiency.coerceIn(0.7, 1.0)
        val shiftRpms = bike.computeAllOptimalShiftRpms()

        // Motor tork eğrisinin tepe noktası: katalogdaki maxTorqueNm yerine
        // eğrinin gerçek maksimumu (kullanıcı eğriyi düzenlemiş olabilir).
        var peakEngineTorqueNm = bike.maxTorqueNm
        var sampleRpm = bike.idleRpm
        while (sampleRpm <= bike.revLimiterRpm) {
            peakEngineTorqueNm = max(peakEngineTorqueNm, bike.interpolateEngineTorqueNm(sampleRpm))
            sampleRpm += 100.0
        }

        val gears = (1..gearCount).map { gear ->
            val ratio = bike.gearRatios.getOrElse(gear - 1) { 1.0 }.coerceAtLeast(0.01)
            val overall = primary * finalDrive * ratio
            GearPerformance(
                gear = gear,
                ratio = ratio,
                overallRatio = overall,
                topSpeedKmh = bike.theoreticalSpeedKmh(gear),
                optimalShiftRpm = shiftRpms.getOrElse(gear - 1) { bike.redlineRpm },
                wheelTorqueNm = peakEngineTorqueNm * overall * efficiency
            )
        }

        val peakWheelTorque = gears.maxByOrNull { it.wheelTorqueNm }
        val topSpeed = gears.maxOfOrNull { it.topSpeedKmh } ?: 0.0
        val massKg = bike.totalMassKg.coerceAtLeast(80.0)

        return PerformanceSnapshot(
            gears = gears,
            topSpeedKmh = topSpeed,
            peakWheelTorqueNm = peakWheelTorque?.wheelTorqueNm ?: 0.0,
            peakWheelTorqueGear = peakWheelTorque?.gear ?: 0,
            maxPowerHp = bike.maxPowerHp,
            powerToWeightHpPerTon = bike.maxPowerHp / (massKg / 1000.0),
            meanPistonSpeedAtRedlineMs = bike.meanPistonSpeedMs(bike.redlineRpm),
            fullTankRangeKm = bike.fullTankRangeKm,
            primaryReductionRatio = primary,
            finalDriveRatio = finalDrive
        )
    }
}
