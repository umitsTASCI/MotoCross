package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeDetail
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.DEFAULT_CUSTOM_WIDGETS
import com.oemcluster.pro.catalog.GaugeAdvisorSeverity
import com.oemcluster.pro.catalog.GaugeDesignAdvisor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tasarım danışmanı sözleşmesi: her kural gerçek bir gösterge hatasını yakalar,
 * sağlıklı varsayılan tasarımda hiçbir not üretmez.
 */
class GaugeDesignAdvisorTest {

    private fun cfg(
        maxRpm: Double = 13_000.0,
        redlineRpm: Double = 11_000.0,
        showBody: Boolean = true,
        widgets: List<CustomGaugeWidget> = DEFAULT_CUSTOM_WIDGETS,
        detail: CustomGaugeDetail = CustomGaugeDetail(),
        dayBg: Long = 0xFF070B12,
        dayFg: Long = 0xFFE8F6FF
    ) = CustomGaugeConfig(
        id = "advisor",
        name = "ADVISOR",
        gaugeMaxRpm = maxRpm,
        gaugeRedlineRpm = redlineRpm,
        showGaugeBody = showBody,
        widgets = widgets,
        detail = detail,
        dayBgColorHex = dayBg,
        dayPrimaryColorHex = dayFg
    )

    @Test
    fun `default design has no findings`() {
        assertTrue(GaugeDesignAdvisor.analyze(cfg()).isEmpty())
    }

    @Test
    fun `redline at or above maximum is critical`() {
        val notes = GaugeDesignAdvisor.analyze(cfg(maxRpm = 10_000.0, redlineRpm = 10_000.0))
        assertTrue(notes.any { it.severity == GaugeAdvisorSeverity.CRITICAL })
    }

    @Test
    fun `body off without data cards is critical`() {
        val notes = GaugeDesignAdvisor.analyze(
            cfg(showBody = false, widgets = listOf(CustomGaugeWidget.SPEED))
        )
        assertTrue(notes.any { it.severity == GaugeAdvisorSeverity.CRITICAL })
    }

    @Test
    fun `low contrast palette is flagged`() {
        val notes = GaugeDesignAdvisor.analyze(
            cfg(dayBg = 0xFF101010, dayFg = 0xFF202020)
        )
        assertTrue(notes.any { it.severity == GaugeAdvisorSeverity.WARNING })
    }

    @Test
    fun `low contrast night palette is flagged too`() {
        val notes = GaugeDesignAdvisor.analyze(
            cfg(dayBg = 0xFF070B12, dayFg = 0xFFE8F6FF).copy(
                nightBgColorHex = 0xFF101010,
                nightPrimaryColorHex = 0xFF202020
            )
        )
        assertTrue(notes.any { it.messageEn.contains("Night palette") })
    }

    @Test
    fun `same needle and track colour is flagged`() {
        val notes = GaugeDesignAdvisor.analyze(
            cfg(detail = CustomGaugeDetail(needleColorHex = 0xFF00E5FF, trackColorHex = 0xFF00E5FF))
        )
        assertTrue(notes.any { it.messageEn.contains("needle") })
    }

    @Test
    fun `heavy atmosphere is flagged`() {
        val notes = GaugeDesignAdvisor.analyze(
            cfg(
                detail = CustomGaugeDetail(
                    glassSheenPercent = 100,
                    vignettePercent = 100,
                    scanlinePercent = 100,
                    grainPercent = 100
                )
            )
        )
        assertTrue(notes.any { it.messageEn.contains("atmosphere") })
    }

    @Test
    fun `contrast ratio matches the WCAG extremes`() {
        assertEquals(21.0, GaugeDesignAdvisor.contrastRatio(0xFFFFFFFF, 0xFF000000), 0.1)
        assertEquals(1.0, GaugeDesignAdvisor.contrastRatio(0xFF777777, 0xFF777777), 0.001)
    }
}
