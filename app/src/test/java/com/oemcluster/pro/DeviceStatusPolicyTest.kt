package com.oemcluster.pro

import com.oemcluster.pro.runtime.DeviceStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Termal koruma politikasının sözleşmesi.
 *
 * Kural: sistem termal durumu pil sıcaklığından önce gelir, eşikler kademelidir ve
 * bilinmeyen sıcaklık (-1 / null) korumayı yanlışlıkla tetiklemez.
 */
class DeviceStatusPolicyTest {

    @Test
    fun coolDeviceKeepsFullFrameRate() {
        assertEquals(120, DeviceStatus.policyFps(0, 31.5f))
        assertEquals(120, DeviceStatus.policyFps(1, 39.9f))
    }

    @Test
    fun warmBatteryHalvesTheFrameRate() {
        assertEquals(60, DeviceStatus.policyFps(0, 40f))
        assertEquals(60, DeviceStatus.policyFps(0, 44.9f))
    }

    @Test
    fun hotBatteryDropsToThirty() {
        assertEquals(30, DeviceStatus.policyFps(0, 45f))
        assertEquals(30, DeviceStatus.policyFps(0, 58f))
    }

    @Test
    fun systemThermalStatusOutranksBatteryTemperature() {
        assertEquals(60, DeviceStatus.policyFps(2, 30f))
        assertEquals(30, DeviceStatus.policyFps(3, 30f))
        assertEquals(30, DeviceStatus.policyFps(6, null))
    }

    @Test
    fun unknownBatteryTemperatureDoesNotThrottle() {
        assertEquals(120, DeviceStatus.policyFps(0, null))
        assertEquals(120, DeviceStatus.policyFps(1, null))
    }
}
