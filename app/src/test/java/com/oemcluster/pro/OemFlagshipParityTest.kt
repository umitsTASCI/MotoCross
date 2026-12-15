package com.oemcluster.pro

import com.oemcluster.pro.renderer.DucatiV4Mode
import com.oemcluster.pro.renderer.YamahaR1Mode
import com.oemcluster.pro.renderer.ducatiV4ModeFor
import com.oemcluster.pro.renderer.yamahaR1ModeFor
import org.junit.Assert.assertEquals
import org.junit.Test

class OemFlagshipParityTest {

    @Test
    fun `ducati v4 mode routes track and race submodes to Track Evo and road to Road dial`() {
        assertEquals(DucatiV4Mode.TRACK_EVO, ducatiV4ModeFor("Track Evo", 0))
        assertEquals(DucatiV4Mode.TRACK_EVO, ducatiV4ModeFor("Race A", 1))
        assertEquals(DucatiV4Mode.ROAD, ducatiV4ModeFor("Road", 1))
        assertEquals(DucatiV4Mode.ROAD, ducatiV4ModeFor("Street", 0))
    }

    @Test
    fun `yamaha r1 mode routes track and street submodes cleanly`() {
        assertEquals(YamahaR1Mode.TRACK, yamahaR1ModeFor("Track Mode", 0))
        assertEquals(YamahaR1Mode.STREET, yamahaR1ModeFor("Street", 1))
        assertEquals(YamahaR1Mode.TRACK, yamahaR1ModeFor("Race", 1))
    }
}
