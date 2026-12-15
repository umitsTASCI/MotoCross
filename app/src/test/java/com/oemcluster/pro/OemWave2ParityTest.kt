package com.oemcluster.pro

import com.oemcluster.pro.renderer.AfricaTwinTheme
import com.oemcluster.pro.renderer.ApriliaMode
import com.oemcluster.pro.renderer.HayabusaCenterMode
import com.oemcluster.pro.renderer.KtmAdventureMode
import com.oemcluster.pro.renderer.MultistradaMode
import com.oemcluster.pro.renderer.NordenRideMode
import com.oemcluster.pro.renderer.SuzukiTftTheme
import com.oemcluster.pro.renderer.TriumphTheme
import com.oemcluster.pro.renderer.africaTwinThemeFor
import com.oemcluster.pro.renderer.apriliaModeFor
import com.oemcluster.pro.renderer.hayabusaCenterModeFor
import com.oemcluster.pro.renderer.ktmAdventureModeFor
import com.oemcluster.pro.renderer.multistradaModeFor
import com.oemcluster.pro.renderer.nordenRideModeFor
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

    @Test
    fun `africa twin and ktm husqvarna adventure modes map deterministically`() {
        assertEquals(AfricaTwinTheme.GOLD, africaTwinThemeFor("Touring Gold", 0))
        assertEquals(AfricaTwinTheme.SILVER, africaTwinThemeFor("Urban Silver", 1))
        assertEquals(AfricaTwinTheme.BRONZE, africaTwinThemeFor("Off-Road Gravel", 2))
        assertEquals(KtmAdventureMode.RALLY, ktmAdventureModeFor("Rally", 0))
        assertEquals(KtmAdventureMode.SPORT, ktmAdventureModeFor("Sport", 2))
        assertEquals(NordenRideMode.EXPLORER, nordenRideModeFor("Explorer", 0))
        assertEquals(NordenRideMode.OFFROAD, nordenRideModeFor("Offroad", 2))
        assertEquals(MultistradaMode.TOURING, multistradaModeFor("Touring", 0))
        assertEquals(MultistradaMode.SPORT, multistradaModeFor("Sport", 1))
        assertEquals(MultistradaMode.ENDURO, multistradaModeFor("Enduro", 2))
    }
}
