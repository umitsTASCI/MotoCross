package com.oemcluster.pro.cockpit

import com.oemcluster.pro.data.BikeDatabaseRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotorWorkbenchStateTest {

    @Test
    fun `motor subtabs cover all four workbench sections in spec order`() {
        val codes = MotorSubTab.entries.map { it.shortCode to it.title }
        assertEquals(
            listOf(
                "2A" to "SİMÜLASYON",
                "2B" to "AKTARMA & WHAT-IF",
                "2C" to "DYNO & PERFORMANS",
                "2D" to "KALİBRASYON",
            ),
            codes,
        )
    }

    @Test
    fun `simulation scenario macros provide six distinct cases including crash preview`() {
        val scenarios = SimulationScenario.entries
        assertEquals(6, scenarios.size)
        assertEquals(1, scenarios.count { it.triggersCrashPreview })
        assertEquals(1, scenarios.count { it.faultAlert })
        assertTrue(scenarios.any { it == SimulationScenario.ZERO_TO_100 && it.targetSpeedKmh >= 100.0 })
    }

    @Test
    fun `preview dyno curve preserves bike redline and produces monotonic rpm points`() {
        val bike = BikeDatabaseRepository.activeBikeProfile.value
        val curve = buildPreviewDynoCurve(bike)
        assertTrue(curve.points.size >= 15)
        assertTrue(curve.peakHp > 0f)
        assertTrue(curve.peakTorqueNm > 0f)
        assertEquals(bike.redlineRpm.toInt(), curve.redlineRpm)
        assertTrue(curve.points.zipWithNext().all { (a, b) -> b.rpm >= a.rpm })
    }

    @Test
    fun `fft preview bands scale up when active and stay bounded 0 to 1`() {
        val idleBands = buildPreviewFftBands(rpmRatio = 0.15f, active = false)
        val highRpmBands = buildPreviewFftBands(rpmRatio = 0.85f, active = true)
        assertEquals(32, idleBands.size)
        assertEquals(32, highRpmBands.size)
        assertTrue(highRpmBands.all { it in 0f..1f })
        assertTrue(highRpmBands.max() > idleBands.max())
    }

    @Test
    fun `initial gear learn slots match active bike effective gear count`() {
        val bike = BikeDatabaseRepository.activeBikeProfile.value
        val slots = buildInitialGearSlots(bike)
        assertEquals(bike.effectiveGearCount, slots.size)
        assertEquals((1..bike.effectiveGearCount).toList(), slots.map { it.gear })
    }
}
