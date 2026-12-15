package com.oemcluster.pro

import com.oemcluster.pro.renderer.ApriliaMode
import com.oemcluster.pro.renderer.HayabusaCenterMode
import com.oemcluster.pro.renderer.SuzukiTftTheme
import com.oemcluster.pro.renderer.TriumphTheme
import com.oemcluster.pro.renderer.apriliaModeFor
import com.oemcluster.pro.renderer.hayabusaCenterModeFor
import com.oemcluster.pro.renderer.suzukiTftThemeFor
import com.oemcluster.pro.renderer.triumphThemeFor
import org.junit.Assert.assertEquals
import org.junit.Test

class OemWave2ParityTest {

    @Test
    fun `suzuki hayabusa switches center tft between sdms-alpha and active data`() {
        assertEquals(HayabusaCenterMode.SDMS_ALPHA, hayabusaCenterModeFor("SDMS-alpha Active Data", 0))
        assertEquals(HayabusaCenterMode.ACTIVE_DATA, hayabusaCenterModeFor("Active Data Lean", 1))
        assertEquals(HayabusaCenterMode.ACTIVE_DATA, hayabusaCenterModeFor("Mode B", 1))
    }

    @Test
    fun `suzuki gsx tft switches cleanly between night and day themes`() {
        assertEquals(SuzukiTftTheme.NIGHT, suzukiTftThemeFor("Night Mode", 0))
        assertEquals(SuzukiTftTheme.DAY, suzukiTftThemeFor("Day Mode", 1))
        assertEquals(SuzukiTftTheme.DAY, suzukiTftThemeFor("White Street", 0))
    }

    @Test
    fun `triumph and aprilia modes route cobalt vs furnace and track vs road cleanly`() {
        assertEquals(TriumphTheme.COBALT, triumphThemeFor("Road", 0))
        assertEquals(TriumphTheme.FURNACE, triumphThemeFor("Track", 1))
        assertEquals(ApriliaMode.TRACK, apriliaModeFor("Track", 0))
        assertEquals(ApriliaMode.ROAD, apriliaModeFor("Commute", 1))
    }
}
