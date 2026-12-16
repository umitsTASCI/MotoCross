package com.oemcluster.pro.renderer

/**
 * 307 saf motosiklet modelinin tamamı için 1:1 donanım kayıt defteri (2458cc → 125cc).
 */
object OemModelExactRegistry {

    private val combined: List<OemExactModelSpec> =
        OemSpecTier1Heavy.entries +
            OemSpecTier2Liter.entries +
            OemSpecTier3Middle.entries +
            OemSpecTier4Compact.entries +
            OemSpecTier5Small.entries

    val allOrderedByDisplacementDesc: List<OemExactModelSpec> =
        combined.sortedWith(compareByDescending<OemExactModelSpec> { it.displacementCc }.thenBy { it.skinId })

    val allBySkinId: Map<String, OemExactModelSpec> =
        combined.associateBy { it.skinId }

    fun exactSpecFor(skinId: String): OemExactModelSpec? = allBySkinId[skinId]
}
