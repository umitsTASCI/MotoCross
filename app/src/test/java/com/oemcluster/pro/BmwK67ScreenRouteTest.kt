package com.oemcluster.pro

import com.oemcluster.pro.catalog.GaugeGeometryType
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.renderer.BmwK67Screen
import com.oemcluster.pro.renderer.bmwClusterScreen
import com.oemcluster.pro.renderer.bmwK67Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** BMW K67 4 ekran rotası ve diğer BMW modellerinin izole korunması testi. */
class BmwK67ScreenRouteTest {

    private fun spec(number: Int) = OemGaugeCatalog.allModels.first { it.modelNumber == number }

    @Test
    fun k67OffersFourCoreSubModesInOrder() {
        val k67 = spec(46)
        assertEquals("bmw_s1000rr_k67", k67.skinId)
        assertEquals(
            listOf("Core 1", "Core 2 Analog", "Core 3 Lap", "Pure Ride"),
            k67.availableSubModes
        )
    }

    @Test
    fun fourCoreSubModesResolveToFourDistinctScreens() {
        val screens = (0..3).map { bmwK67Screen(it) }
        assertEquals(4, screens.toSet().size)
        assertEquals(BmwK67Screen.RACE_BAR, bmwK67Screen(0))
        assertEquals(BmwK67Screen.RACE_PRO_ANALOG, bmwK67Screen(1))
        assertEquals(BmwK67Screen.RACE_LAP, bmwK67Screen(2))
        assertEquals(BmwK67Screen.PURE_RIDE, bmwK67Screen(3))
    }

    @Test
    fun outOfRangeSubModeClampsInsteadOfCrashing() {
        assertEquals(BmwK67Screen.RACE_BAR, bmwK67Screen(-3))
        assertEquals(BmwK67Screen.PURE_RIDE, bmwK67Screen(99))
    }

    @Test
    fun onlySpec46TakesTheK67Route() {
        assertEquals(BmwK67Screen.RACE_BAR, bmwClusterScreen(spec(46), 0))
        assertEquals(BmwK67Screen.RACE_PRO_ANALOG, bmwClusterScreen(spec(46), 1))

        val otherBmw = OemGaugeCatalog.allModels.filter { it.brand == "BMW Motorrad" && it.modelNumber != 46 }
        assertTrue(otherBmw.size >= 3)
        for (other in otherBmw) {
            for (mode in 0..3) {
                assertNull("${other.skinId} eski rendererda kalmalı", bmwClusterScreen(other, mode))
            }
        }
        assertEquals(GaugeGeometryType.BOOMERANG_BAR_TFT, spec(48).geometryType)
    }
}
