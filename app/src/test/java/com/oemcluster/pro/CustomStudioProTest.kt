package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomCurvePreset
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomLayerType
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.catalog.argbHexToHsv
import com.oemcluster.pro.catalog.evaluateCatmullRomCurve
import com.oemcluster.pro.catalog.hsvToArgbHex
import com.oemcluster.pro.catalog.lerpArgbColor
import com.oemcluster.pro.catalog.parseHexColorOrNull
import com.oemcluster.pro.catalog.presetCurvePoints
import com.oemcluster.pro.catalog.sampleCurveUniformly
import com.oemcluster.pro.cockpit.LayerUndoHistory
import com.oemcluster.pro.cockpit.computeSmartSnap
import com.oemcluster.pro.cockpit.deserializeMcGauge
import com.oemcluster.pro.cockpit.serializeMcGauge
import com.oemcluster.pro.cockpit.unprojectCanvasTouch
import com.oemcluster.pro.renderer.OemModelExactRegistry
import com.oemcluster.pro.renderer.decomposeOemToCustomLayers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class CustomStudioProTest {

    @Test
    fun `all 6 curve presets evaluate cleanly with unit tangents and monotonic fractions`() {
        CustomCurvePreset.entries.forEach { preset ->
            val ctrl = presetCurvePoints(preset)
            assertTrue("Preset $preset should have >= 4 control points", ctrl.size >= 4)
            val smooth = evaluateCatmullRomCurve(ctrl, subdivisionsPerSegment = 10)
            assertTrue(smooth.size >= 15)
            smooth.forEach { p ->
                assertTrue("x out of bounds for $preset: ${p.x}", p.x in 0f..1f)
                assertTrue("y out of bounds for $preset: ${p.y}", p.y in 0f..1f)
            }
            val samples = sampleCurveUniformly(smooth, 40)
            assertEquals(40, samples.size)
            var prevFrac = -1f
            samples.forEach { s ->
                assertTrue(s.fraction > prevFrac)
                prevFrac = s.fraction
                val mag = hypot(s.tangentX, s.tangentY)
                assertEquals(1f, mag, 0.02f)
            }
            assertEquals(0f, samples.first().fraction, 0.001f)
            assertEquals(1f, samples.last().fraction, 0.001f)
        }
    }

    @Test
    fun `hsv roundtrip, hex parser and argb lerp work accurately`() {
        val samples = listOf(0xFFFF1E27L, 0xFF00D4FFL, 0xFFFFB020L, 0xFF16E07BL, 0xFFFFFFFFL, 0xFF000000L)
        samples.forEach { hex ->
            val (h, s, v) = argbHexToHsv(hex)
            val back = hsvToArgbHex(h, s, v)
            val dr = abs(((hex ushr 16) and 0xFFL) - ((back ushr 16) and 0xFFL))
            val dg = abs(((hex ushr 8) and 0xFFL) - ((back ushr 8) and 0xFFL))
            val db = abs((hex and 0xFFL) - (back and 0xFFL))
            assertTrue("HSV roundtrip drift too high for $hex", dr <= 2L && dg <= 2L && db <= 2L)
        }
        assertEquals(0xFFFF1E27L, parseHexColorOrNull("#FF1E27"))
        assertEquals(0x8000D4FFL, parseHexColorOrNull("8000D4FF"))
        assertNull(parseHexColorOrNull("NOT_HEX"))
        assertNull(parseHexColorOrNull("#12"))

        assertEquals(0xFF000000L, lerpArgbColor(0xFF000000L, 0xFFFFFFFFL, 0f))
        assertEquals(0xFFFFFFFFL, lerpArgbColor(0xFF000000L, 0xFFFFFFFFL, 1f))
        val mid = lerpArgbColor(0xFF000000L, 0xFFFFFFFFL, 0.5f)
        val rMid = (mid ushr 16) and 0xFFL
        assertTrue(rMid in 127L..128L)
    }

    @Test
    fun `smart snap aligns to canvas center, sibling edges and grid, and touch unprojects across 800 pct zoom`() {
        val neighbor = CustomCanvasLayer(
            id = "sib", name = "Neighbor", type = CustomLayerType.SHAPE_PANEL,
            xPct = 30f, yPct = 40f, widthPct = 20f, heightPct = 20f,
        )
        val dragged = CustomCanvasLayer(
            id = "drag", name = "Dragged", type = CustomLayerType.GEAR_POD,
            xPct = 10f, yPct = 10f, widthPct = 10f, heightPct = 10f,
        )

        val centerSnap = computeSmartSnap(dragged, 49.4f, 50.6f, listOf(neighbor, dragged), snapToGrid = true)
        assertEquals(50f, centerSnap.xPct, 0.001f)
        assertEquals(50f, centerSnap.yPct, 0.001f)
        assertTrue(50f in centerSnap.verticalGuides)
        assertTrue(50f in centerSnap.horizontalGuides)

        val edgeSnap = computeSmartSnap(dragged, 29.7f, 15.2f, listOf(neighbor, dragged), snapToGrid = true)
        assertEquals(30f, edgeSnap.xPct, 0.001f)
        assertEquals(15f, edgeSnap.yPct, 0.001f)

        val (cx, cy) = unprojectCanvasTouch(500f, 300f, 1000f, 600f, zoomScale = 8f, panOffsetX = 0f, panOffsetY = 0f)
        assertEquals(50f, cx, 0.001f)
        assertEquals(50f, cy, 0.001f)

        val (px, py) = unprojectCanvasTouch(700f, 300f, 1000f, 600f, zoomScale = 2f, panOffsetX = 200f, panOffsetY = 0f)
        assertEquals(50f, px, 0.001f)
        assertEquals(50f, py, 0.001f)

        val (qx, qy) = unprojectCanvasTouch(900f, 300f, 1000f, 600f, zoomScale = 8f, panOffsetX = 0f, panOffsetY = 0f)
        assertEquals(55f, qx, 0.001f)
        assertEquals(50f, qy, 0.001f)
    }

    @Test
    fun `layer undo history supports 200 steps capacity`() {
        val base = listOf(CustomCanvasLayer(id = "l0", name = "L0", type = CustomLayerType.TEXT_LABEL))
        val history = LayerUndoHistory(base, emptyList())
        for (i in 1..210) {
            history.push(listOf(CustomCanvasLayer(id = "l$i", name = "L$i", type = CustomLayerType.TEXT_LABEL)), emptyList())
        }
        var undoCount = 0
        while (history.canUndo) {
            history.undo()
            undoCount++
        }
        assertEquals(200, undoCount)
        assertEquals("l10", history.current.first.first().id)
    }

    @Test
    fun `all 307 OEM models decompose into valid layers, rules and survive mcgauge json roundtrip`() {
        val catalog = OemGaugeCatalog.allModels
        assertEquals(307, catalog.size)
        assertEquals(307, OemModelExactRegistry.allOrderedByDisplacementDesc.size)

        catalog.forEach { spec ->
            val (layers, rules) = decomposeOemToCustomLayers(spec)
            assertTrue("${spec.skinId} should decompose to >= 4 layers", layers.size >= 4)
            assertTrue("${spec.skinId} should include >= 1 rule", rules.isNotEmpty())
            layers.forEach { l ->
                assertEquals("${spec.skinId} layer ${l.id} not sanitized", l.sanitized(), l)
            }
            val cfg = CustomGaugeConfig(
                id = "decomposed_${spec.skinId}",
                name = "${spec.brand} ${spec.modelName}",
                layerModeEnabled = true,
                customLayers = layers,
                canvasRules = rules,
                gaugeMaxRpm = spec.gaugeMaxRpm,
                gaugeRedlineRpm = spec.gaugeRedlineRpm,
            )
            val roundTrip = deserializeMcGauge(serializeMcGauge(cfg))
            assertNotNull("JSON round-trip failed for ${spec.skinId}", roundTrip)
            assertEquals(layers.size, roundTrip!!.customLayers.size)
            assertEquals(rules.size, roundTrip.canvasRules.size)
        }
    }
}
