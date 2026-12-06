package com.oemcluster.pro

import com.oemcluster.pro.domain.ClusterTelemetryState
import com.oemcluster.pro.domain.ClusterTelemetryState.TempZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 32 slotlu cluster paketinin tip sözleşmesi (docs/SHADOW_MODE.md §2.3).
 *
 * Bu testin kilitlediği hata: `tempZone` slotu (3) için `1 -> NORMAL` eşlemesi
 * eksikti ve geçersiz/NaN bir kod sessizce NORMAL'a düşüyordu. Artık tam eşleme
 * var ve aralık dışı kod paketin tamamını geçersiz sayar.
 */
class ClusterTelemetryStateTest {

    private fun packetWithZone(zone: Double): DoubleArray {
        val packet = DoubleArray(ClusterTelemetryState.SLOT_COUNT)
        packet[0] = ClusterTelemetryState.SCHEMA_VERSION
        packet[3] = zone
        return packet
    }

    @Test
    fun everyValidTempZoneCodeMapsToItsOwnZone() {
        val expected = mapOf(
            0.0 to TempZone.COLD,
            1.0 to TempZone.NORMAL,
            2.0 to TempZone.WARM,
            3.0 to TempZone.HOT
        )
        for ((code, zone) in expected) {
            val state = ClusterTelemetryState.fromPacket(packetWithZone(code))
            assertNotNull("kod $code reddedilmemeli", state)
            assertEquals("kod $code", zone, state!!.tempZone)
        }
    }

    @Test
    fun oneIsNormalNotAnUnknownFallback() {
        val state = ClusterTelemetryState.fromPacket(packetWithZone(1.0))
        assertEquals(TempZone.NORMAL, state?.tempZone)
    }

    @Test
    fun nanTempZoneRejectsTheWholePacket() {
        assertNull(ClusterTelemetryState.fromPacket(packetWithZone(Double.NaN)))
    }

    @Test
    fun outOfRangeTempZoneRejectsTheWholePacket() {
        assertNull(ClusterTelemetryState.fromPacket(packetWithZone(4.0)))
        assertNull(ClusterTelemetryState.fromPacket(packetWithZone(-1.0)))
        assertNull(ClusterTelemetryState.fromPacket(packetWithZone(0.5)))
        assertNull(ClusterTelemetryState.fromPacket(packetWithZone(Double.POSITIVE_INFINITY)))
    }

    @Test
    fun foreignSchemaVersionStillRejectsThePacket() {
        val packet = packetWithZone(1.0)
        packet[0] = ClusterTelemetryState.SCHEMA_VERSION + 1.0
        assertNull(ClusterTelemetryState.fromPacket(packet))
    }

    @Test
    fun shortPacketStillRejectsThePacket() {
        assertNull(ClusterTelemetryState.fromPacket(DoubleArray(ClusterTelemetryState.SLOT_COUNT - 1)))
    }
}
