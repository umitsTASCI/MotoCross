package com.oemcluster.pro.domain

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * Boylamsal (1-D) hızlanma tahmini.
 *
 * Değerler garaj profilindeki tork eğrisi, vites oranları, son dişli, lastik
 * yarıçapı, ağırlık ve aerodinamik dirençten sayısal integrasyonla üretilir.
 * Katalog iddiası değildir; "bu profil bu şanzımanla ne yapar?" sorusunun
 * tekrarlanabilir cevabıdır. Lastik tutunması, debriyaj kaydırması ve vites
 * geçiş süresi modellenir; sürücü becerisi, yol eğimi ve rüzgâr yoktur.
 */
data class AccelerationPrediction(
    /** 0-60 km/h [s], ulaşılamadıysa -1. */
    val zeroTo60Sec: Double,
    /** 0-100 km/h [s], ulaşılamadıysa -1. */
    val zeroTo100Sec: Double,
    /** 0-200 km/h [s], ulaşılamadıysa -1. */
    val zeroTo200Sec: Double,
    /** 402.336 m (çeyrek mil) [s], ulaşılamadıysa -1. */
    val quarterMileSec: Double,
    val quarterMileSpeedKmh: Double,
    /** Aerodinamik denge + vites sınırı ile ulaşılan en yüksek hız [km/h]. */
    val topSpeedKmh: Double,
    /** Son viteste kesiciye kadar çıkılabilecek hız [km/h]. */
    val gearingLimitedTopSpeedKmh: Double,
    /** Son hız aerodinamik dengeye mi takıldı (yoksa vites mi bitirdi)? */
    val dragLimited: Boolean,
    val shiftCount: Int,
    /** Kalkışta lastik tutunma sınırına takıldı mı? */
    val tractionLimitedLaunch: Boolean
)

object AccelerationModel {

    private const val GRAVITY = 9.80665
    private const val AIR_DENSITY = 1.225
    /** Yuvarlanma direnci katsayısı (spor yol lastiği, kuru asfalt). */
    private const val ROLLING_RESISTANCE = 0.018
    /** Lastik-yol sürtünme katsayısı (cadde lastiği). */
    private const val TIRE_MU = 1.05
    /** Hızlanma sırasında arka tekerdeki statik yük payı. */
    private const val REAR_LOAD_FRACTION = 0.62
    private const val QUARTER_MILE_M = 402.336
    private const val TIME_STEP_SEC = 0.002
    private const val MAX_TIME_SEC = 240.0

    fun predict(bike: BikeMechanicalProfile): AccelerationPrediction {
        val gearCount = bike.effectiveGearCount
        val massKg = bike.totalMassKg.coerceIn(80.0, 700.0)
        val efficiency = bike.finalDriveType.mechanicalEfficiency.coerceIn(0.7, 1.0)
        val radiusM = (bike.rearTire.unloadedRadiusMm * bike.rearTire.staticSquishFactor) / 1000.0
        if (radiusM <= 0.0 || gearCount < 1) return emptyPrediction()

        val primary = bike.primaryReductionRatio.coerceAtLeast(0.01)
        val finalDrive = bike.finalDriveRatio.coerceAtLeast(0.01)
        val overall = (0 until gearCount).map { g ->
            primary * finalDrive * bike.gearRatios.getOrElse(g) { 1.0 }.coerceAtLeast(0.01)
        }
        val shiftRpms = bike.computeAllOptimalShiftRpms()
        val torqueAt = torqueInterpolator(bike)

        val dragArea = bike.dragCoefficientAreaCdA.coerceIn(0.10, 1.20)
        val rollingForce = ROLLING_RESISTANCE * massKg * GRAVITY
        val tractionLimitN = TIRE_MU * REAR_LOAD_FRACTION * massKg * GRAVITY
        val shiftTimeSec = bike.transmissionType.shiftConfirmSec.coerceIn(0.02, 0.35)

        val gearingTopKmh = bike.theoreticalSpeedKmh(gearCount, bike.revLimiterRpm)
            .coerceAtLeast(0.0)

        // Kalkış: debriyaj kaydırması motoru belli bir devirde tutar.
        val launchRpm = min(
            bike.revLimiterRpm,
            max(bike.idleRpm + 2000.0, bike.maxTorqueRpm * 0.55)
        )

        var gearIndex = 0
        var speedMs = 0.0
        var distanceM = 0.0
        var elapsed = 0.0
        var shiftTimer = 0.0
        var shiftCount = 0
        var t60 = -1.0
        var t100 = -1.0
        var t200 = -1.0
        var tQuarter = -1.0
        var vQuarter = 0.0
        var tractionLimitedLaunch = false
        var maxSpeedMs = 0.0

        while (elapsed < MAX_TIME_SEC) {
            val ratio = overall[gearIndex]

            // Motor devri: kaydırma bitince tekerlek hızından, kalkışta sabit.
            val rpmFromWheel = speedMs / radiusM * ratio * 60.0 / (2.0 * PI)
            val clutchLocked = rpmFromWheel >= launchRpm
            val rpm = if (clutchLocked) rpmFromWheel else launchRpm

            var engineForceN = torqueAt(rpm) * ratio * efficiency / radiusM
            if (!clutchLocked) {
                // Debriyaj kaydırırken motor torku tamamen yola gitmez; kaydırma
                // miktarı arttıkça azalan bir aktarım kabul edilir.
                val slipRatio = (rpmFromWheel / launchRpm).coerceIn(0.0, 1.0)
                engineForceN *= 0.65 + 0.35 * slipRatio
            }

            val limitedForceN = min(engineForceN, tractionLimitN)
            if (limitedForceN < engineForceN - 1.0 && elapsed < 1.0) {
                tractionLimitedLaunch = true
            }

            val dragN = 0.5 * AIR_DENSITY * dragArea * speedMs * speedMs
            val netForceN = if (shiftTimer > 0.0) {
                -(dragN + rollingForce)
            } else {
                limitedForceN - dragN - rollingForce
            }

            val accel = netForceN / massKg
            speedMs = max(0.0, speedMs + accel * TIME_STEP_SEC)
            distanceM += speedMs * TIME_STEP_SEC
            elapsed += TIME_STEP_SEC

            if (shiftTimer > 0.0) {
                shiftTimer -= TIME_STEP_SEC
            } else if (gearIndex < gearCount - 1) {
                val shiftRpm = shiftRpms.getOrElse(gearIndex) { bike.redlineRpm }
                if (rpm >= shiftRpm && rpmFromWheel < bike.revLimiterRpm) {
                    gearIndex++
                    shiftCount++
                    shiftTimer = shiftTimeSec
                }
            }

            maxSpeedMs = max(maxSpeedMs, speedMs)
            val kmh = speedMs * 3.6
            if (t60 < 0.0 && kmh >= 60.0) t60 = elapsed
            if (t100 < 0.0 && kmh >= 100.0) t100 = elapsed
            if (t200 < 0.0 && kmh >= 200.0) t200 = elapsed
            if (tQuarter < 0.0 && distanceM >= QUARTER_MILE_M) {
                tQuarter = elapsed
                vQuarter = kmh
            }

            // Son viteste kesiciye dayandıysa hız artmaz; araç yine de yol alır,
            // bu yüzden döngü burada kesilmez. Aksi halde kısa son dişlili
            // makineler çeyrek mili hiç tamamlayamıyordu.
            val atGearLimitMs = gearingTopKmh / 3.6
            val atGearLimit = gearIndex == gearCount - 1 && speedMs >= atGearLimitMs
            if (atGearLimit) speedMs = atGearLimitMs

            // Çeyrek mil tamamlandıktan sonra hız dengesine ulaşıldıysa dur.
            if (tQuarter >= 0.0 && elapsed > 5.0 &&
                (accel < 0.02 || atGearLimit) && speedMs > 20.0
            ) {
                break
            }
        }

        val achievedKmh = maxSpeedMs * 3.6
        return AccelerationPrediction(
            zeroTo60Sec = t60,
            zeroTo100Sec = t100,
            zeroTo200Sec = t200,
            quarterMileSec = tQuarter,
            quarterMileSpeedKmh = vQuarter,
            topSpeedKmh = achievedKmh,
            gearingLimitedTopSpeedKmh = gearingTopKmh,
            dragLimited = achievedKmh < gearingTopKmh - 2.0,
            shiftCount = shiftCount,
            tractionLimitedLaunch = tractionLimitedLaunch
        )
    }

    /**
     * Tork eğrisini bir kez sıralayıp kapalı bir fonksiyon döndürür.
     * [BikeMechanicalProfile.interpolateEngineTorqueNm] her çağrıda listeyi
     * yeniden sıralıyor; 100 binden fazla adımda bu maliyet gereksiz.
     */
    private fun torqueInterpolator(bike: BikeMechanicalProfile): (Double) -> Double {
        val points = bike.torqueCurve.sortedBy { it.rpm }
        if (points.isEmpty()) {
            return { bike.maxTorqueNm * 0.85 }
        }
        val rpms = DoubleArray(points.size) { points[it].rpm }
        val torques = DoubleArray(points.size) { points[it].torqueNm }
        return { rpm ->
            when {
                rpm <= rpms.first() -> torques.first()
                rpm >= rpms.last() -> {
                    // Kesici üzerinde ateşleme kesintisi: tork hızla düşer.
                    max(0.0, torques.last() * (1.0 - (rpm - rpms.last()) / 800.0))
                }
                else -> {
                    var lo = 0
                    var hi = rpms.size - 1
                    while (hi - lo > 1) {
                        val mid = (lo + hi) / 2
                        if (rpms[mid] <= rpm) lo = mid else hi = mid
                    }
                    val span = max(1.0, rpms[hi] - rpms[lo])
                    val t = (rpm - rpms[lo]) / span
                    torques[lo] + t * (torques[hi] - torques[lo])
                }
            }
        }
    }

    private fun emptyPrediction() = AccelerationPrediction(
        zeroTo60Sec = -1.0,
        zeroTo100Sec = -1.0,
        zeroTo200Sec = -1.0,
        quarterMileSec = -1.0,
        quarterMileSpeedKmh = 0.0,
        topSpeedKmh = 0.0,
        gearingLimitedTopSpeedKmh = 0.0,
        dragLimited = false,
        shiftCount = 0,
        tractionLimitedLaunch = false
    )
}
