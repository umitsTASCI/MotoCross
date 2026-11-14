package com.oemcluster.pro

import com.oemcluster.pro.domain.MaintenanceCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Servis/bakım aralığı hesabının regresyon testleri.
 *
 * Sayacın amacı doğru uyarıyı doğru anda üretmek: kayıt yokken yanlış
 * "gecikti" dememeli, odometre geri alındığında negatif mesafe üretmemeli
 * ve aralık sınırlarının dışına çıkmamalı.
 */
class MaintenanceCalculatorTest {

    @Test
    fun noRecordDoesNotRaiseFalseOverdueWarning() {
        val status = MaintenanceCalculator.status(
            odometerKm = 42_000.0,
            lastServiceOdometerKm = 0.0,
            intervalKm = 5_000.0
        )
        assertFalse("Servis kaydı yokken gecikme uyarısı üretilmemeli", status.hasRecord)
        assertFalse(status.isOverdue)
        assertFalse(status.isDueSoon)
        assertEquals(0.0, status.sinceServiceKm, 1e-9)
        assertEquals(5_000.0, status.remainingKm, 1e-9)
        assertEquals(0f, status.progress, 1e-6f)
    }

    @Test
    fun halfwayThroughIntervalReportsHalfProgress() {
        val status = MaintenanceCalculator.status(
            odometerKm = 12_500.0,
            lastServiceOdometerKm = 10_000.0,
            intervalKm = 5_000.0
        )
        assertTrue(status.hasRecord)
        assertEquals(2_500.0, status.sinceServiceKm, 1e-9)
        assertEquals(2_500.0, status.remainingKm, 1e-9)
        assertEquals(0.5f, status.progress, 1e-6f)
        assertFalse(status.isDueSoon)
        assertFalse(status.isOverdue)
    }

    @Test
    fun fifteenPercentRemainingCountsAsDueSoon() {
        val status = MaintenanceCalculator.status(
            odometerKm = 14_300.0,
            lastServiceOdometerKm = 10_000.0,
            intervalKm = 5_000.0
        )
        assertEquals(700.0, status.remainingKm, 1e-9)
        assertTrue("Aralığın son %15'i 'yaklaştı' olmalı", status.isDueSoon)
        assertFalse(status.isOverdue)
    }

    @Test
    fun passingIntervalReportsOverdueAndClampsProgress() {
        val status = MaintenanceCalculator.status(
            odometerKm = 16_000.0,
            lastServiceOdometerKm = 10_000.0,
            intervalKm = 5_000.0
        )
        assertEquals(-1_000.0, status.remainingKm, 1e-9)
        assertTrue(status.isOverdue)
        assertFalse(status.isDueSoon)
        assertEquals(1f, status.progress, 1e-6f)
    }

    @Test
    fun odometerRollbackDoesNotProduceNegativeDistance() {
        val status = MaintenanceCalculator.status(
            odometerKm = 9_000.0,
            lastServiceOdometerKm = 12_000.0,
            intervalKm = 5_000.0
        )
        assertTrue(status.hasRecord)
        assertEquals(9_000.0, status.lastServiceKm, 1e-9)
        assertEquals(0.0, status.sinceServiceKm, 1e-9)
        assertEquals(5_000.0, status.remainingKm, 1e-9)
        assertFalse(status.isOverdue)
    }

    @Test
    fun invalidInputsAreSanitizedAndIntervalIsClamped() {
        val nanOdo = MaintenanceCalculator.status(
            odometerKm = Double.NaN,
            lastServiceOdometerKm = Double.NaN,
            intervalKm = 5_000.0
        )
        assertEquals(0.0, nanOdo.odometerKm, 1e-9)
        assertFalse(nanOdo.hasRecord)

        val tinyInterval = MaintenanceCalculator.status(1_000.0, 0.0, 10.0)
        assertEquals(MaintenanceCalculator.MIN_INTERVAL_KM, tinyInterval.intervalKm, 1e-9)

        val hugeInterval = MaintenanceCalculator.status(1_000.0, 0.0, 999_999.0)
        assertEquals(MaintenanceCalculator.MAX_INTERVAL_KM, hugeInterval.intervalKm, 1e-9)

        val nanInterval = MaintenanceCalculator.status(1_000.0, 0.0, Double.NaN)
        assertEquals(MaintenanceCalculator.DEFAULT_INTERVAL_KM, nanInterval.intervalKm, 1e-9)

        val negativeOdo = MaintenanceCalculator.status(-500.0, 0.0, 5_000.0)
        assertEquals(0.0, negativeOdo.odometerKm, 1e-9)
    }

    @Test
    fun exactlyAtIntervalIsDueButNotOverdue() {
        val status = MaintenanceCalculator.status(
            odometerKm = 15_000.0,
            lastServiceOdometerKm = 10_000.0,
            intervalKm = 5_000.0
        )
        assertEquals(0.0, status.remainingKm, 1e-9)
        assertTrue(status.isDueSoon)
        assertFalse(status.isOverdue)
    }
}
