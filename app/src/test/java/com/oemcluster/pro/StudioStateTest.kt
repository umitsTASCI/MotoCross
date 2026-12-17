package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.cockpit.StudioFidelityGrade
import com.oemcluster.pro.cockpit.classifyFidelityGrade
import com.oemcluster.pro.cockpit.deserializeMcGauge
import com.oemcluster.pro.cockpit.serializeMcGauge
import com.oemcluster.pro.cockpit.studioFidelityMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioStateTest {

    @Test
    fun `flagship wave1 and wave2 clusters classify as verified grade A with bounded ssim`() {
        val hayabusa = OemGaugeCatalog.allModels.first { it.skinId == "suzuki_hayabusa_gen3" }
        assertEquals(StudioFidelityGrade.GRADE_A, classifyFidelityGrade(hayabusa))
        val (ssim, deltaE) = studioFidelityMetrics(hayabusa)
        assertTrue(ssim in 0.94f..1.0f)
        assertTrue(deltaE in 0.0f..2.5f)
    }

    @Test
    fun `mcgauge export and import round-trip preserves form and limits`() {
        val cfg = CustomGaugeConfig(
            id = "custom_test_1",
            name = "Pist M Race",
            form = CustomGaugeForm.RING_LEFT,
            gaugeMaxRpm = 14500.0,
            gaugeRedlineRpm = 13200.0,
        )
        val raw = serializeMcGauge(cfg)
        val decoded = deserializeMcGauge(raw)
        assertNotNull(decoded)
        assertEquals("Pist M Race", decoded?.name)
        assertEquals(CustomGaugeForm.RING_LEFT, decoded?.form)
        assertEquals(13200.0, decoded?.gaugeRedlineRpm ?: 0.0, 0.01)
        assertNull(deserializeMcGauge("invalid_payload"))
    }
}
