package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomCurvePreset
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomLayerBlueprintId
import com.oemcluster.pro.catalog.CustomLayerNeedleStyle
import com.oemcluster.pro.catalog.CustomLayerPresets
import com.oemcluster.pro.catalog.CustomLayerType
import com.oemcluster.pro.catalog.CustomPathPoint
import com.oemcluster.pro.catalog.CustomRuleAction
import com.oemcluster.pro.catalog.CustomRuleOperator
import com.oemcluster.pro.catalog.CustomTelemetryBinding
import com.oemcluster.pro.catalog.CustomVisualRule
import com.oemcluster.pro.catalog.evaluateVisualRules
import com.oemcluster.pro.cockpit.LayerUndoHistory
import com.oemcluster.pro.cockpit.deserializeMcGauge
import com.oemcluster.pro.cockpit.serializeMcGauge
import com.oemcluster.pro.domain.UnifiedTelemetryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomLayerStudioTest {

    @Test
    fun `all 19 layer types, pro fields and 22 bindings round-trip through mcgauge json`() {
        assertEquals(19, CustomLayerType.entries.size)
        val allLayers = CustomLayerType.entries.mapIndexed { idx, type ->
            val binding = CustomTelemetryBinding.entries[idx % CustomTelemetryBinding.entries.size]
            CustomCanvasLayer(
                id = "l_$idx",
                name = type.label,
                type = type,
                binding = binding,
                xPct = (8 + idx * 4.5f).coerceAtMost(92f),
                yPct = 50f,
                widthPct = 24f,
                heightPct = 20f,
                pathPreset = CustomCurvePreset.BMW_K67_RAMP,
                pathPoints = listOf(CustomPathPoint(0.1f, 0.9f), CustomPathPoint(0.9f, 0.2f)),
                strokeThicknessDp = 16f,
                gradientEndColorHex = 0xFF00D4FFL,
                needleStyle = CustomLayerNeedleStyle.HOLLOW_PERIMETER,
                ghostLcdMatrix = idx % 2 == 0,
                imageUriString = if (type == CustomLayerType.IMAGE_LOGO) "content://mock/logo.png" else "",
            )
        }
        val extraBindingsLayers = CustomTelemetryBinding.entries.drop(CustomLayerType.entries.size).mapIndexed { i, b ->
            CustomCanvasLayer(id = "lb_$i", name = b.label, type = CustomLayerType.DIGITAL_READOUT, binding = b)
        }
        val rules = listOf(
            CustomVisualRule(
                id = "r1",
                targetLayerId = "l_0",
                source = CustomTelemetryBinding.RPM,
                operator = CustomRuleOperator.GT,
                threshold = 9500f,
                action = CustomRuleAction.CHANGE_COLOR,
                actionColorHex = 0xFFFF1E27L,
            ),
        )
        val cfg = CustomGaugeConfig(
            id = "pro_test_1",
            name = "PRO ALL LAYERS",
            layerModeEnabled = true,
            customLayers = allLayers + extraBindingsLayers,
            canvasRules = rules,
            referencePhotoUri = "content://mock/ref_dash.jpg",
            referencePhotoOpacity = 0.42f,
        )
        val encoded = serializeMcGauge(cfg)
        val decoded = deserializeMcGauge(encoded)
        assertNotNull(decoded)
        assertTrue(decoded!!.layerModeEnabled)
        assertEquals(cfg.customLayers.size, decoded.customLayers.size)
        assertEquals(CustomLayerType.entries.toSet(), decoded.customLayers.map { it.type }.toSet())
        assertEquals(CustomTelemetryBinding.entries.toSet(), decoded.customLayers.map { it.binding }.toSet())
        assertEquals(1, decoded.canvasRules.size)
        assertEquals("content://mock/ref_dash.jpg", decoded.referencePhotoUri)
        assertEquals(0.42f, decoded.referencePhotoOpacity, 0.001f)
        val first = decoded.customLayers.first()
        assertEquals(CustomCurvePreset.BMW_K67_RAMP, first.pathPreset)
        assertEquals(2, first.pathPoints.size)
        assertEquals(0xFF00D4FFL, first.gradientEndColorHex)
        assertEquals(CustomLayerNeedleStyle.HOLLOW_PERIMETER, first.needleStyle)
        assertTrue(first.ghostLcdMatrix)
    }

    @Test
    fun `legacy v1 mcgauge json without pro fields decodes safely`() {
        val legacyJson = """
            {
              "id": "legacy_1",
              "name": "ESKİ KADRAN",
              "layerModeEnabled": true,
              "customLayers": [
                {
                  "id": "old_rpm",
                  "name": "Devir",
                  "type": "BAR_GAUGE",
                  "binding": "RPM"
                }
              ],
              "canvasRules": []
            }
        """.trimIndent()
        val decoded = deserializeMcGauge(legacyJson)
        assertNotNull(decoded)
        assertEquals("ESKİ KADRAN", decoded!!.name)
        assertEquals(1, decoded.customLayers.size)
        assertEquals("", decoded.referencePhotoUri)
        assertEquals(CustomLayerNeedleStyle.TAPERED, decoded.customLayers.first().needleStyle)
        assertEquals(0L, decoded.customLayers.first().gradientEndColorHex)
    }

    @Test
    fun `evaluateVisualRules handles change color flash show and hide`() {
        val baseLayer = CustomCanvasLayer(
            id = "target",
            name = "Test",
            type = CustomLayerType.GEAR_POD,
            visible = true,
            primaryColorHex = 0xFFFFFFFFL,
            accentColorHex = 0xFF00D4FFL,
        )
        val rules = listOf(
            CustomVisualRule("r_col", "target", CustomTelemetryBinding.RPM, CustomRuleOperator.GT, 9500f, CustomRuleAction.CHANGE_COLOR, 0xFFFF1E27L),
            CustomVisualRule("r_flash", "target", CustomTelemetryBinding.SPEED, CustomRuleOperator.GT, 200f, CustomRuleAction.FLASH, 0xFFFFB020L),
            CustomVisualRule("r_hide", "target", CustomTelemetryBinding.FUEL_LEVEL, CustomRuleOperator.LT, 10f, CustomRuleAction.HIDE),
        )
        val hotTelemetry = UnifiedTelemetryState(actualEngineRpm = 11000.0, displayedSpeedKmh = 210.0, fuelLevelRatio = 0.50f)
        val flashOnRes = evaluateVisualRules(baseLayer, rules, hotTelemetry, flashOn = true)
        assertTrue(flashOnRes.visible)
        assertEquals(0xFFFF1E27L, flashOnRes.primaryColorHex)
        assertEquals(0xFFFFB020L, flashOnRes.accentColorHex)

        val flashOffRes = evaluateVisualRules(baseLayer, rules, hotTelemetry, flashOn = false)
        assertFalse(flashOffRes.visible)

        val lowFuelHide = evaluateVisualRules(baseLayer, rules, UnifiedTelemetryState(fuelLevelRatio = 0.05f), flashOn = true)
        assertFalse(lowFuelHide.visible)

        val showRule = listOf(CustomVisualRule("r_show", "target", CustomTelemetryBinding.RPM, CustomRuleOperator.GT, 5000f, CustomRuleAction.SHOW))
        val hiddenStart = baseLayer.copy(visible = false)
        assertTrue(evaluateVisualRules(hiddenStart, showRule, UnifiedTelemetryState(actualEngineRpm = 6000.0), flashOn = true).visible)
    }

    @Test
    fun `all 6 studio blueprints and undo redo stack work cleanly`() {
        CustomLayerBlueprintId.entries.forEach { bp ->
            val (layers, _) = CustomLayerPresets.layersFor(bp)
            assertTrue("Blueprint $bp should have layers", layers.isNotEmpty())
            layers.forEach { assertEquals(it.sanitized(), it) }
        }

        val (initL, initR) = CustomLayerPresets.layersFor(CustomLayerBlueprintId.BLANK_CANVAS)
        val history = LayerUndoHistory(initL, initR)
        assertFalse(history.canUndo)

        val step1 = initL + CustomCanvasLayer(id = "extra", name = "Extra", type = CustomLayerType.TEXT_LABEL)
        history.push(step1, initR)
        assertTrue(history.canUndo)
        assertFalse(history.canRedo)

        val undone = history.undo()
        assertEquals(initL.size, undone.first.size)
        assertTrue(history.canRedo)

        val redone = history.redo()
        assertEquals(step1.size, redone.first.size)
    }
}
