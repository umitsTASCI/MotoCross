package com.oemcluster.pro

import com.oemcluster.pro.cockpit.appendFuelFill
import com.oemcluster.pro.cockpit.defaultMaintenanceTasks
import com.oemcluster.pro.cockpit.defaultSampleTrips
import com.oemcluster.pro.cockpit.estimateDteKm
import com.oemcluster.pro.cockpit.exportTripAsCsv
import com.oemcluster.pro.cockpit.exportTripAsGpx
import com.oemcluster.pro.cockpit.exportTripAsJson
import com.oemcluster.pro.cockpit.markMaintenanceDone
import com.oemcluster.pro.domain.MaintenanceCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GarageStateTest {

    @Test
    fun `markMaintenanceDone resets remaining distance to full interval`() {
        val initial = defaultMaintenanceTasks()
        val updated = markMaintenanceDone(initial, "oil", 12_400.0)
        val oil = updated.first { it.id == "oil" }
        val status = MaintenanceCalculator.status(
            odometerKm = 12_400.0,
            lastServiceOdometerKm = oil.lastDoneOdoKm,
            intervalKm = oil.intervalKm,
        )
        assertTrue(status.hasRecord)
        assertEquals(5_000.0, status.remainingKm, 0.01)
        assertEquals(0f, status.progress, 0.001f)
    }

    @Test
    fun `appendFuelFill calculates realistic consumption from odometer delta`() {
        val first = appendFuelFill(emptyList(), 12.0, 10_000.0, "2026-12-10", 5.2)
        val second = appendFuelFill(first, 11.0, 10_200.0, "2026-12-15", 5.2)
        assertEquals(2, second.size)
        assertEquals(5.5, second.first().computedLPer100, 0.01)
    }

    @Test
    fun `estimateDteKm respects fuel ratio tank capacity and average consumption`() {
        assertEquals(200, estimateDteKm(0.5f, 20.0, 5.0))
        assertEquals(0, estimateDteKm(0f, 17.0, 5.0))
    }

    @Test
    fun `trip exporters emit valid GPX CSV and JSON outputs`() {
        val trip = defaultSampleTrips().first()
        val gpx = exportTripAsGpx(trip)
        val csv = exportTripAsCsv(trip)
        val json = exportTripAsJson(trip)
        assertTrue(gpx.contains("<gpx") && gpx.contains("<trkpt"))
        assertTrue(csv.contains("distance_km") && csv.contains(trip.id))
        assertTrue(json.contains(trip.title) && json.contains("peakLeanDeg"))
    }

    @Test
    fun `default maintenance checklist includes all 8 oem service intervals`() {
        val tasks = defaultMaintenanceTasks()
        assertEquals(8, tasks.size)
        assertTrue(tasks.any { it.id == "brake_fluid" } && tasks.any { it.id == "plugs_air" })
    }
}
