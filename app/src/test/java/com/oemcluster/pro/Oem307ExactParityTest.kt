package com.oemcluster.pro

import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.renderer.OemClusterArchetype
import com.oemcluster.pro.renderer.OemModelExactRegistry
import com.oemcluster.pro.renderer.speedDialGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Oem307ExactParityTest {

    @Test
    fun catalogModelsHave100PercentExactHardwareRegistryCoverage() {
        val pureOemModels = OemGaugeCatalog.allModels.filter { it.displayCategory != GaugeDisplayCategory.CUSTOM }
        assertTrue("Expected >= 307 pure OEM models", pureOemModels.size >= 307)

        val missing = pureOemModels.map { it.skinId }.filter { OemModelExactRegistry.exactSpecFor(it) == null }
        assertEquals("Missing skinIds in OemModelExactRegistry: $missing", emptyList<String>(), missing)
    }

    @Test
    fun registryHasZeroDuplicatesAndValidHardwareSpecsFromLargestToSmallest() {
        val ordered = OemModelExactRegistry.allOrderedByDisplacementDesc
        assertTrue("Expected >= 307 registry entries", ordered.size >= 307)

        val distinctCount = ordered.map { it.skinId }.distinct().size
        assertEquals("Duplicate skinIds found in OemModelExactRegistry", ordered.size, distinctCount)

        assertTrue("Largest displacement should be >= 2400cc (Rocket 3)", ordered.first().displacementCc >= 2400)
        assertTrue("Smallest displacement should be <= 125cc", ordered.last().displacementCc <= 125)

        for (i in 1 until ordered.size) {
            assertTrue(
                "Descending cc order violated at ${ordered[i - 1].skinId} -> ${ordered[i].skinId}",
                ordered[i - 1].displacementCc >= ordered[i].displacementCc,
            )
        }

        ordered.forEach { spec ->
            assertTrue("Invalid cc on ${spec.skinId}: ${spec.displacementCc}", spec.displacementCc in 50..2600)
            assertTrue("Invalid tachMaxK on ${spec.skinId}: ${spec.tachMaxK}", spec.tachMaxK in 4..20)
            assertTrue("Invalid speedMaxKmh on ${spec.skinId}: ${spec.speedMaxKmh}", spec.speedMaxKmh in 100..400)
            assertTrue("Blank brandEmblem on ${spec.skinId}", spec.brandEmblem.isNotBlank())
        }
    }

    @Test
    fun all65ArchetypesEnumIsNonEmptyAndCovered() {
        assertEquals(65, OemClusterArchetype.entries.size)
        val covered = OemModelExactRegistry.allOrderedByDisplacementDesc.map { it.archetype }.toSet()
        assertEquals(OemClusterArchetype.entries.toSet(), covered)
    }

    @Test
    fun all307ModelsHaveAccurateTachAndSpeedDialScales() {
        val pureOemModels = OemGaugeCatalog.allModels.filter { it.displayCategory != GaugeDisplayCategory.CUSTOM }
        pureOemModels.forEach { catSpec ->
            val exact = OemModelExactRegistry.exactSpecFor(catSpec.skinId)!!
            assertTrue(
                "${catSpec.skinId}: tachMaxK (${exact.tachMaxK}k) must exceed redline (${catSpec.gaugeRedlineRpm})",
                exact.tachMaxK * 1000.0 > catSpec.gaugeRedlineRpm,
            )
            assertTrue(
                "${catSpec.skinId}: tachMaxK (${exact.tachMaxK}k) must cover maxRpm (${catSpec.gaugeMaxRpm})",
                exact.tachMaxK * 1000.0 >= catSpec.gaugeMaxRpm,
            )
            val (step, majors) = speedDialGeometry(exact.speedMaxKmh)
            assertTrue(
                "${catSpec.skinId}: speedDialGeometry ($step * $majors) must cover ${exact.speedMaxKmh}",
                step * majors >= exact.speedMaxKmh,
            )
        }
        assertEquals(
            OemClusterArchetype.BRIXTON_ROUND_TFT,
            OemModelExactRegistry.exactSpecFor("brixton_cromwell_1200")?.archetype,
        )
    }

    @Test
    fun flagshipAndSmallDisplacementModelsUseAuthenticRealWorldHardware() {
        fun assertArch(skinId: String, expected: OemClusterArchetype) {
            val actual = OemModelExactRegistry.exactSpecFor(skinId)?.archetype
            assertEquals("Wrong hardware archetype for $skinId", expected, actual)
        }
        assertArch("triumph_rocket_3r", OemClusterArchetype.TRIUMPH_ROCKET3_TWIN_POD)
        assertArch("norton_v4sv", OemClusterArchetype.NORTON_V4SV_CARBON_TFT)
        assertArch("harley_pan_america_1250", OemClusterArchetype.HARLEY_PAN_AMERICA_68_TFT)
        assertArch("harley_softail_street_bob", OemClusterArchetype.HARLEY_RISER_PILL_LCD)
        assertArch("ducati_desertx", OemClusterArchetype.DUCATI_DESERTX_RALLY_TFT)
        assertArch("voge_300_rally", OemClusterArchetype.VOGE_300_RALLY_VERTICAL_LCD)
        assertArch("kawasaki_zx12r", OemClusterArchetype.TWIN_ANALOG_CENTER_SCREEN)
        assertArch("husqvarna_svartpilen_puck_lcd", OemClusterArchetype.SINGLE_ROUND_NEGATIVE_LCD)
        assertArch("ktm_690_smc_r", OemClusterArchetype.ENDURO_COMP_MINIMAL_LCD)
        assertArch("husqvarna_701_enduro", OemClusterArchetype.ENDURO_COMP_MINIMAL_LCD)
        assertArch("husqvarna_701_supermoto", OemClusterArchetype.ENDURO_COMP_MINIMAL_LCD)
        assertArch("gasgas_sm_700", OemClusterArchetype.ENDURO_COMP_MINIMAL_LCD)
        assertArch("honda_cb125r", OemClusterArchetype.HONDA_INVERTED_SPORT_LCD)
        assertEquals(10, OemModelExactRegistry.exactSpecFor("yamaha_xjr1300")?.tachMaxK)
        assertTrue(OemModelExactRegistry.exactSpecFor("bajaj_dominar_400")?.hasDualTankLcd == true)
        assertTrue(OemModelExactRegistry.exactSpecFor("bajaj_dominar_250")?.hasDualTankLcd == true)
        assertArch("bmw_r1250rt", OemClusterArchetype.BMW_PANORAMIC_GS_TFT)
        assertArch("ducati_diavel_v4", OemClusterArchetype.DUCATI_CIRCULAR_RING_TFT)
        assertArch("aprilia_tuareg_660", OemClusterArchetype.APRILIA_TUAREG_RALLY_TFT)
        assertArch("voge_525dsx", OemClusterArchetype.GLOBAL_SPORT_TFT)
    }
}
