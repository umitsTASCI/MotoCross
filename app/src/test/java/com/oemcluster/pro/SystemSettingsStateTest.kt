package com.oemcluster.pro

import com.oemcluster.pro.cockpit.EngineerTuningConfig
import com.oemcluster.pro.cockpit.IceCardData
import com.oemcluster.pro.cockpit.SystemSubTab
import com.oemcluster.pro.cockpit.SystemUiPreferences
import com.oemcluster.pro.platform.MotoCrossBackupPayload
import com.oemcluster.pro.platform.decodeBackupJson
import com.oemcluster.pro.platform.encodeBackupJson
import com.oemcluster.pro.platform.oledPixelShiftOffset
import com.oemcluster.pro.platform.recommendedFpsForThermal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemSettingsStateTest {

    @Test
    fun `system subtabs match 5A 5B 5C order`() {
        assertEquals(
            listOf(
                "5A" to "SÜRÜCÜ AYARLARI",
                "5B" to "MÜHENDİS",
                "5C" to "TEŞHİS & VERİ",
            ),
            SystemSubTab.entries.map { it.shortCode to it.title },
        )
    }

    @Test
    fun `thermal fps ladder steps down smoothly from 120 to 90 to 60`() {
        assertEquals(120, recommendedFpsForThermal(statusCode = 0, maxCapFps = 120))
        assertEquals(120, recommendedFpsForThermal(statusCode = 1, maxCapFps = 120))
        assertEquals(90, recommendedFpsForThermal(statusCode = 2, maxCapFps = 120))
        assertEquals(60, recommendedFpsForThermal(statusCode = 3, maxCapFps = 120))
        assertEquals(60, recommendedFpsForThermal(statusCode = 5, maxCapFps = 90))
    }

    @Test
    fun `oled pixel shift returns zero when disabled and deterministic non-zero orbit when enabled`() {
        assertEquals(0f to 0f, oledPixelShiftOffset(tickIndex = 3, enabled = false))
        assertNotEquals(0f to 0f, oledPixelShiftOffset(tickIndex = 3, enabled = true))
        assertEquals(
            oledPixelShiftOffset(tickIndex = 1, enabled = true),
            oledPixelShiftOffset(tickIndex = 9, enabled = true),
        )
    }

    @Test
    fun `saf backup payload encodes and decodes losslessly and rejects invalid json`() {
        val original = MotoCrossBackupPayload(
            themeKey = "daylight",
            activeBikeId = "bmw_s1000rr_k67",
            iceName = "Ahmet Yilmaz",
            iceBloodType = "0 Rh+",
            icePhone = "+905551112233",
            useMph = true,
            focusLockSpeedKmh = 50,
        )
        val encoded = encodeBackupJson(original)
        val decoded = decodeBackupJson(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals(original, decoded.getOrThrow())
        assertTrue(decodeBackupJson("not-json").isFailure)
    }

    @Test
    fun `expanded system settings keep safe automotive defaults`() {
        val sys = SystemUiPreferences()
        val eng = EngineerTuningConfig()
        val ice = IceCardData()
        assertEquals(90, sys.shiftThresholdPct)
        assertEquals(8, sys.shiftFlashHz)
        assertEquals(65, sys.coldRedlineTempC)
        assertEquals("V4", sys.exhaustToneProfile)
        assertEquals(30, sys.crashCountdownSec)
        assertEquals(25, eng.blackboxRateHz)
        assertEquals(4, eng.fftHarmonicsCount)
        assertEquals("YOK", ice.medications)
    }
}
