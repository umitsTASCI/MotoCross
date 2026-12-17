package com.oemcluster.pro

import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.HapticPatterns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TftHapticsPatternTest {

    @Test
    fun `her olayin deseni tanimli ve gecerli`() {
        HapticEvent.entries.forEach {
            val p = HapticPatterns.of(it)
            assertEquals(p.timings.size, p.amplitudes.size)
            assertTrue("$it amplitud", p.amplitudes.all { a -> a in 0..255 })
        }
    }

    @Test
    fun `mars darbesi 4 ile 6 Hz araliginda ve sonsuz tekrar`() {
        val p = HapticPatterns.of(HapticEvent.STARTER_PULSE)
        val hz = 1000.0 / p.periodMs
        assertTrue("hz=$hz", hz in 4.0..6.0)
        assertEquals(0, p.repeat)
    }

    @Test
    fun `diger desenler tek seferlik`() {
        HapticEvent.entries.filter { it != HapticEvent.STARTER_PULSE }.forEach {
            assertEquals("$it", -1, HapticPatterns.of(it).repeat)
        }
    }

    @Test
    fun `vites vurusu cenel ve klikten guclu`() {
        val shift = HapticPatterns.of(HapticEvent.GEAR_SHIFT).amplitudes.max()
        val detent = HapticPatterns.of(HapticEvent.DETENT_STEP).amplitudes.max()
        assertTrue(shift > detent)
    }

    @Test
    fun `shift uyarisi cift darbe`() {
        val p = HapticPatterns.of(HapticEvent.SHIFT_WARNING)
        assertEquals(2, p.amplitudes.count { it == 255 })
    }
}
