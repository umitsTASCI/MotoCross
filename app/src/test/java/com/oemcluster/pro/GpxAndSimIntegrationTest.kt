package com.oemcluster.pro

import com.oemcluster.pro.bridge.SimMacroKind
import com.oemcluster.pro.cockpit.TurnDirection
import com.oemcluster.pro.platform.evaluateRouteTurnByTurn
import com.oemcluster.pro.platform.parseGpxDocument
import com.oemcluster.pro.runtime.SimulationController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxAndSimIntegrationTest {

    @Test
    fun `parseGpxDocument parses trkpt route with gentle and blind corners`() {
        val gpx = """
            <gpx version="1.1">
              <trk>
                <name>ULUDAG VIRAJ</name>
                <trkseg>
                  <trkpt lat="40.1000" lon="29.1000"/>
                  <trkpt lat="40.1040" lon="29.1000"/>
                  <trkpt lat="40.1068" lon="29.1028"/>
                  <trkpt lat="40.1068" lon="29.0970"/>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()
        val route = parseGpxDocument(gpx)
        assertNotNull(route)
        assertEquals("ULUDAG VIRAJ", route!!.name)
        assertEquals(4, route.points.size)
        assertTrue(route.totalDistanceM > 800.0)
        assertTrue(route.turns.size >= 2)
        assertEquals(TurnDirection.RIGHT, route.turns[0].direction)
        assertFalse(route.turns[0].isBlindCorner)
        assertTrue(route.turns[1].isBlindCorner)
    }

    @Test
    fun `parseGpxDocument handles rtept with reversed attrs and rejects invalid or single point`() {
        val rte = """
            <gpx version="1.1">
              <rte>
                <name>BOZUYUK</name>
                <rtept lon='29.2000' lat='40.2000'/>
                <rtept lon='29.2050' lat='40.2000'/>
              </rte>
            </gpx>
        """.trimIndent()
        val route = parseGpxDocument(rte)
        assertNotNull(route)
        assertEquals("BOZUYUK", route!!.name)
        assertEquals(2, route.points.size)

        assertNull(parseGpxDocument(""))
        assertNull(parseGpxDocument("<gpx><trkpt lat=\"40.0\" lon=\"29.0\"/></gpx>"))
    }

    @Test
    fun `evaluateRouteTurnByTurn switches between normal, blind corner radar and arrival`() {
        val gpx = """
            <gpx version="1.1">
              <trk><name>PIST</name><trkseg>
                <trkpt lat="40.0000" lon="29.0000"/>
                <trkpt lat="40.0050" lon="29.0000"/>
                <trkpt lat="40.0050" lon="29.0050"/>
              </trkseg></trk>
            </gpx>
        """.trimIndent()
        val route = parseGpxDocument(gpx)!!
        val cornerDist = route.turns.first().distanceFromStartM

        val far = evaluateRouteTurnByTurn(route, progressDistanceM = 10.0, avgSpeedKmh = 90, elapsedSec = 20, peakLeanDeg = 18, reserveWarning = false)
        assertTrue(far.hasRoute)
        assertFalse(far.activeBanner().isAlert)

        val near = evaluateRouteTurnByTurn(route, progressDistanceM = cornerDist - 140.0, avgSpeedKmh = 85, elapsedSec = 45, peakLeanDeg = 32, reserveWarning = false)
        val banner = near.activeBanner()
        assertTrue(banner.isAlert)
        assertTrue(banner.primaryText.contains("SERT"))
        assertTrue(banner.secondaryText.contains("ÖNERİLEN"))

        val arrived = evaluateRouteTurnByTurn(route, progressDistanceM = route.totalDistanceM - 10.0, avgSpeedKmh = 0, elapsedSec = 90, peakLeanDeg = 32, reserveWarning = false)
        assertEquals(TurnDirection.ARRIVED, arrived.direction)
    }

    @Test
    fun `SimulationController dual path fails cleanly to Kotlin fallback without JNI`() {
        val sim = SimulationController()
        assertFalse(sim.usingRustSim)
        sim.start()
        assertTrue(sim.active)
        assertFalse(sim.usingRustSim)
        assertFalse(sim.applyThrottleBrakeLean(0.8f, 0.0f, 0.35f, gearUp = true))
        assertFalse(sim.runScenarioMacro(SimMacroKind.MOUNTAIN_TWISTIES))
        assertNull(sim.advanceRustStep(0.016))
        assertNull(sim.syncRustReplayState(playing = true, speedMultiplier = 2f, seekRatio = 0.5))
        sim.setSpeed(112f)
        assertEquals(112f, sim.speedKmh, 0.01f)
        sim.stop()
        assertFalse(sim.active)
    }
}
