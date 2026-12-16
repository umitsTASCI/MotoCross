package com.oemcluster.pro

import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.renderer.OemClusterArchetype
import com.oemcluster.pro.renderer.OemModelExactRegistry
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
    fun all59ArchetypesEnumIsNonEmptyAndCovered() {
        assertTrue(OemClusterArchetype.entries.size >= 59)
    }
}
