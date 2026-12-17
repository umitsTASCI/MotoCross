package com.oemcluster.pro

import com.oemcluster.pro.renderer.needleTipPoint
import com.oemcluster.pro.renderer.spectrumRpmColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OemHardwareMaterialsTest {

    @Test
    fun `needleTipPoint computes exact cardinal offsets`() {
        val right = needleTipPoint(100f, 100f, 50f, 0f)
        assertEquals(150f, right.x, 0.01f)
        assertEquals(100f, right.y, 0.01f)

        val down = needleTipPoint(100f, 100f, 50f, 90f)
        assertEquals(100f, down.x, 0.01f)
        assertEquals(150f, down.y, 0.01f)

        val up = needleTipPoint(100f, 100f, 50f, 270f)
        assertEquals(100f, up.x, 0.01f)
        assertEquals(50f, up.y, 0.01f)
    }

    @Test
    fun `spectrumRpmColor shifts cleanly across low mid and redline bands`() {
        val low = spectrumRpmColor(0.15f, 0.88f)
        val mid = spectrumRpmColor(0.50f, 0.88f)
        val high = spectrumRpmColor(0.80f, 0.88f)
        val red = spectrumRpmColor(0.92f, 0.88f)
        assertNotEquals(low, mid)
        assertNotEquals(mid, high)
        assertNotEquals(high, red)
    }
}
