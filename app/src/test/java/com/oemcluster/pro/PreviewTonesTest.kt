package com.oemcluster.pro

import com.oemcluster.pro.bridge.AudioCue
import com.oemcluster.pro.bridge.PreviewMotoCrossBridge
import com.oemcluster.pro.bridge.PreviewTones
import com.oemcluster.pro.bridge.SilentAudioBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PreviewTonesTest {

    @Test
    fun `her ses bos degil ve tepe degeri sinir icinde`() {
        AudioCue.entries.forEach {
            val d = PreviewTones.of(it)
            assertTrue("$it bos", d.isNotEmpty())
            assertTrue("$it sessiz", d.any { s -> abs(s.toInt()) > 500 })
        }
    }

    @Test
    fun `dongu sesleri tam periyot uzunlugunda ve dikissiz`() {
        val idle = PreviewTones.of(AudioCue.IDLE_LOOP)
        assertEquals(PreviewTones.SAMPLE_RATE, idle.size)
        assertTrue(abs(idle.first() - idle.last()) < 6000)
        val crank = PreviewTones.of(AudioCue.STARTER_CRANK)
        assertEquals(PreviewTones.SAMPLE_RATE * 8 / 10, crank.size)
    }

    @Test
    fun `tek seferlik sesler kisa`() {
        assertTrue(PreviewTones.of(AudioCue.KEY_CLICK).size < PreviewTones.SAMPLE_RATE / 10)
        assertTrue(PreviewTones.of(AudioCue.ENGINE_FIRE).size < PreviewTones.SAMPLE_RATE)
    }

    @Test
    fun `sessiz kopru ve onizleme koprusu cokmez`() {
        AudioCue.entries.forEach { SilentAudioBridge.play(it); SilentAudioBridge.stop(it) }
        SilentAudioBridge.stopAll(); SilentAudioBridge.release()
        val b = PreviewMotoCrossBridge()
        b.triggerIgnitionSweep()
        assertEquals(1, b.sweeps)
    }
}
