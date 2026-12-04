package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeDetail
import com.oemcluster.pro.catalog.CustomGaugeFontFamily
import com.oemcluster.pro.catalog.CustomGaugeLedOrder
import com.oemcluster.pro.catalog.CustomGaugeStyleKit
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.data.PreferencesDocumentMigrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CUSTOM atölyesinin ince ayar katmanı.
 *
 * İki söz verilir: (1) `detail` alanı olmayan eski kayıtlar tam olarak bugünkü
 * görünümle açılır, (2) arayüzden gelen aşırı değerler çizime ulaşmadan
 * güvenli aralığa çekilir. Testler bunları saf JVM üzerinde doğrular.
 */
class CustomGaugeDetailTest {

    @Test
    fun `default detail changes nothing`() {
        val detail = CustomGaugeDetail()

        assertTrue("varsayılan katman çizimi değiştirmemeli", detail.colorEngineIdle)
        assertTrue("varsayılan atmosfer katmanı hiçbir şey çizmemeli", detail.atmosphereIdle)
        assertEquals(100, detail.tickScalePercent)
        assertEquals(100, detail.needleLengthPercent)
        assertEquals(100, detail.dockHeightPercent)
        assertEquals(0, detail.majorTickEveryRpm)
        assertEquals(0, detail.glassSheenPercent)
        assertEquals(0, detail.vignettePercent)
        assertEquals(0, detail.scanlinePercent)
        assertEquals(0, detail.grainPercent)
        assertEquals(0, detail.panelCornerPercent)
        assertEquals(0, detail.panelShadowPercent)
        assertEquals(100, detail.ledBloomPercent)
        assertEquals(0, detail.headerGlowPercent)
        assertEquals(1f, detail.ledBloomFactor, 0.0001f)
        assertEquals(0f, detail.panelCornerFraction, 0.0001f)
        assertEquals(0f, detail.panelShadowFraction, 0.0001f)
        assertEquals(CustomGaugeFontFamily.AUTO, detail.valueFont)
        assertEquals(CustomGaugeFontFamily.AUTO, detail.labelFont)
        assertEquals(CustomGaugeLedOrder.LEFT_TO_RIGHT, detail.ledOrder)
        // Renk kanalları OTO: hiçbiri sabitlenmemiş.
        assertNull(detail.valueColorHex)
        assertNull(detail.labelColorHex)
        assertNull(detail.tickColorHex)
        assertNull(detail.needleColorHex)
        assertNull(detail.trackColorHex)
        assertNull(detail.gearPodColorHex)
        assertNull(detail.panelColorHex)
        assertNull(detail.emblemColorHex)
    }

    @Test
    fun `colour engine is idle only when all three axes are neutral`() {
        assertTrue(CustomGaugeDetail(hueShiftDeg = 0, saturationPercent = 100, brightnessPercent = 100).colorEngineIdle)
        assertFalse(CustomGaugeDetail(hueShiftDeg = 15).colorEngineIdle)
        assertFalse(CustomGaugeDetail(saturationPercent = 140).colorEngineIdle)
        assertFalse(CustomGaugeDetail(brightnessPercent = 80).colorEngineIdle)
    }

    @Test
    fun `sanitized clamps every geometry and LED axis into its documented range`() {
        val wild = CustomGaugeDetail(
            majorTickEveryRpm = 99_999,
            tickScalePercent = 900,
            scaleNumberRadiusPercent = 5,
            needleLengthPercent = 1,
            capSizePercent = 9_000,
            bezelWidthPercent = -40,
            headerScalePercent = 500,
            dockHeightPercent = 1,
            dockGapPercent = 9_999,
            ledHeightPercent = 0,
            ledUnlitOpacityPercent = 100,
            hueShiftDeg = 720,
            saturationPercent = 1,
            brightnessPercent = 400
        ).sanitized()

        assertEquals(4000, wild.majorTickEveryRpm)
        assertEquals(200, wild.tickScalePercent)
        assertEquals(70, wild.scaleNumberRadiusPercent)
        assertEquals(50, wild.needleLengthPercent)
        assertEquals(250, wild.capSizePercent)
        assertEquals(40, wild.bezelWidthPercent)
        assertEquals(140, wild.headerScalePercent)
        assertEquals(60, wild.dockHeightPercent)
        assertEquals(250, wild.dockGapPercent)
        assertEquals(50, wild.ledHeightPercent)
        assertEquals(60, wild.ledUnlitOpacityPercent)
        assertEquals(180, wild.hueShiftDeg)
        assertEquals(40, wild.saturationPercent)
        assertEquals(180, wild.brightnessPercent)
    }

    @Test
    fun `atmosphere axes clamp and keep the idle fast path exact`() {
        val wild = CustomGaugeDetail(
            glassSheenPercent = -5,
            vignettePercent = 300,
            scanlinePercent = -1,
            grainPercent = 999,
            panelCornerPercent = -10,
            panelShadowPercent = 500,
            ledBloomPercent = -40,
            headerGlowPercent = 700
        ).sanitized()

        assertEquals(0, wild.glassSheenPercent)
        assertEquals(100, wild.vignettePercent)
        assertEquals(0, wild.scanlinePercent)
        assertEquals(100, wild.grainPercent)
        assertEquals(0, wild.panelCornerPercent)
        assertEquals(100, wild.panelShadowPercent)
        assertEquals(0, wild.ledBloomPercent)
        assertEquals(100, wild.headerGlowPercent)
        assertFalse("tek eksen açıkken katman atlanmamalı", wild.atmosphereIdle)

        val idle = CustomGaugeDetail(ledBloomPercent = 100)
        assertTrue(idle.atmosphereIdle)
        assertEquals(1f, idle.ledBloomFactor, 0.0001f)
    }

    @Test
    fun `style kits never touch identity axes`() {
        val base = CustomGaugeDetail(
            valueColorHex = 0xFF00E5FFL,
            majorTickEveryRpm = 1_000,
            tickScalePercent = 140,
            needleLengthPercent = 80,
            hueShiftDeg = 30
        )
        CustomGaugeStyleKit.entries.forEach { kit ->
            val applied = kit.applyTo(base)
            assertEquals("$kit renk kanalını ezmemeli", base.valueColorHex, applied.valueColorHex)
            assertEquals("$kit çentik aralığını ezmemeli", base.majorTickEveryRpm, applied.majorTickEveryRpm)
            assertEquals("$kit çentik ölçeğini ezmemeli", base.tickScalePercent, applied.tickScalePercent)
            assertEquals("$kit iğne boyunu ezmemeli", base.needleLengthPercent, applied.needleLengthPercent)
            assertEquals("$kit renk motorunu ezmemeli", base.hueShiftDeg, applied.hueShiftDeg)
            assertEquals("$kit temizlenmiş olmalı", applied, applied.sanitized())
        }
        assertEquals(
            "OEM TFT ve MINIMAL atmosferi kapatır",
            setOf(CustomGaugeStyleKit.OEM_TFT, CustomGaugeStyleKit.MINIMAL),
            CustomGaugeStyleKit.entries.filter { it.applyTo(base).atmosphereIdle }.toSet()
        )
    }

    @Test
    fun `negative tick interval falls back to automatic`() {
        assertEquals(0, CustomGaugeDetail(majorTickEveryRpm = -500).sanitized().majorTickEveryRpm)
    }

    @Test
    fun `sanitized masks colour channels to 32 bit`() {
        val masked = CustomGaugeDetail(valueColorHex = 0x1_FFFF_FFFFL).sanitized()
        assertEquals(0xFFFF_FFFFL, masked.valueColorHex)
    }

    @Test
    fun `every font family and LED order has a visible label`() {
        CustomGaugeFontFamily.entries.forEach { assertTrue("$it etiketsiz", it.label.isNotBlank()) }
        CustomGaugeLedOrder.entries.forEach { assertTrue("$it etiketsiz", it.label.isNotBlank()) }
        assertEquals("yeni aile eklenince sayı güncellenmeli", 13, CustomGaugeFontFamily.entries.size)
        assertEquals(4, CustomGaugeLedOrder.entries.size)
    }

    @Test
    fun `document without detail decodes with the default fine-tuning layer`() {
        val legacy = """
            {
              "schemaVersion": 4,
              "customGauges": [
                { "id": "user_legacy", "name": "ESKİ TASARIM", "gaugeMaxRpm": 12000.0 }
              ]
            }
        """.trimIndent()

        val decoded = requireNotNull(PreferencesDocumentMigrator.decode(legacy))
        val gauge = decoded.customGauges.single()
        assertEquals("ESKİ TASARIM", gauge.name)
        assertEquals(CustomGaugeDetail(), gauge.detail)
    }

    @Test
    fun `detail survives a document round trip`() {
        val detail = CustomGaugeDetail(
            valueColorHex = 0xFFFF3D2EL,
            tickColorHex = 0xFF00E5FFL,
            valueFont = CustomGaugeFontFamily.MONO,
            labelFont = CustomGaugeFontFamily.CONDENSED,
            majorTickEveryRpm = 1000,
            tickScalePercent = 140,
            needleLengthPercent = 80,
            dockHeightPercent = 120,
            ledHeightPercent = 150,
            ledOrder = CustomGaugeLedOrder.CENTER_OUT,
            ledBlinkAtLimit = true,
            glassSheenPercent = 45,
            vignettePercent = 30,
            scanlinePercent = 12,
            grainPercent = 8,
            panelCornerPercent = 60,
            panelShadowPercent = 40,
            ledBloomPercent = 180,
            headerGlowPercent = 55,
            hueShiftDeg = -45,
            saturationPercent = 160,
            brightnessPercent = 90
        )
        val gauge = CustomGaugeConfig(id = "user_round_trip", name = "AYARLI", detail = detail)
        val encoded = PreferencesDocumentMigrator.encode(
            ClusterPreferences(customGauges = listOf(gauge))
        )
        val decoded = requireNotNull(PreferencesDocumentMigrator.decode(encoded))

        assertEquals(detail, decoded.customGauges.single().detail)
    }
}
