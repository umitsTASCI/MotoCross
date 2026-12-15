package com.oemcluster.pro

import com.oemcluster.pro.renderer.DucatiV4Mode
import com.oemcluster.pro.renderer.HondaFirebladeMode
import com.oemcluster.pro.renderer.YamahaR1Mode
import com.oemcluster.pro.renderer.ducatiV4ModeFor
import com.oemcluster.pro.renderer.hondaModeFor
import com.oemcluster.pro.renderer.isKawasakiSuperchargedSpec
import com.oemcluster.pro.renderer.yamahaR1ModeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `honda fireblade and kawasaki h2 routing helpers distinguish circuit vs street and supercharged specs`() {
        assertEquals(HondaFirebladeMode.CIRCUIT, hondaModeFor("Circuit", 0))
        assertEquals(HondaFirebladeMode.STREET, hondaModeFor("Street", 1))
        assertTrue(isKawasakiSuperchargedSpec("kawa_zh2", "Kawasaki Z H2"))
        assertTrue(isKawasakiSuperchargedSpec("kawa_ninja_h2", "Ninja H2R"))
        assertFalse(isKawasakiSuperchargedSpec("kawa_zx10r", "Ninja ZX-10R KRT"))
    }
}
