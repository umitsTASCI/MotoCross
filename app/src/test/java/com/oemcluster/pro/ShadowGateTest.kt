package com.oemcluster.pro

import com.oemcluster.pro.domain.ClusterTelemetryState
import com.oemcluster.pro.runtime.ShadowFrameGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Shadow kapısının tek sözleşmesi: flag kapalıyken veya Rust yokken native
 * okuma **hiç** yapılmaz; açıkken yayın çerçevesi başına tam bir okuma yapılır.
 *
 * Android/JNI yoktur: `readCluster` enjekte edilir, bu yüzden `gradle test`
 * içinde cihazsız çalışır.
 */
class ShadowGateTest {

    @Test
    fun disabledFlagNeverReadsTheClusterPacket() {
        var reads = 0
        val gate = ShadowFrameGate(
            isEnabled = { false },
            rustAvailable = { true },
            readCluster = { _ ->
                reads += 1
                true
            }
        )

        assertFalse(gate.onPublishedFrame())
        assertEquals(0, reads)
    }

    @Test
    fun enabledFlagWithoutRustNeverReadsTheClusterPacket() {
        var reads = 0
        val gate = ShadowFrameGate(
            isEnabled = { true },
            rustAvailable = { false },
            readCluster = { _ ->
                reads += 1
                true
            }
        )

        assertFalse(gate.onPublishedFrame())
        assertEquals(0, reads)
    }

    @Test
    fun enabledFlagWithRustReadsExactlyOneThirtyTwoSlotPacket() {
        var reads = 0
        var seenSize = -1
        val gate = ShadowFrameGate(
            isEnabled = { true },
            rustAvailable = { true },
            readCluster = { buffer ->
                reads += 1
                seenSize = buffer.size
                true
            }
        )

        assertTrue(gate.onPublishedFrame())
        assertEquals(1, reads)
        assertEquals(ClusterTelemetryState.SLOT_COUNT, seenSize)
        assertEquals(ClusterTelemetryState.SLOT_COUNT, gate.clusterBuffer.size)
    }

    @Test
    fun failedClusterReadPublishesNothing() {
        val gate = ShadowFrameGate(
            isEnabled = { true },
            rustAvailable = { true },
            readCluster = { _ -> false }
        )

        assertFalse(gate.onPublishedFrame())
    }
}
