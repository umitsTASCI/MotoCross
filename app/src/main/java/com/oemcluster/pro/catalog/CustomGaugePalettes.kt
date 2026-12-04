package com.oemcluster.pro.catalog

/**
 * CUSTOM atölyesinin hazır renk paletleri.
 *
 * Paletler [CustomGaugeCatalog] içinden ayrıldı çünkü iki yer aynı tabloyu okuyor:
 * atölyedeki renk seçici ve [CustomGaugeDesignLibrary] içindeki hazır tasarımlar.
 * Ayrı bir nesne, iki tüketicinin birbirinin başlatma sırasına bağlanmasını önler;
 * `CustomGaugeCatalog.palettePresets` bu listenin herkese açık adıdır.
 *
 * Palet adları İngilizce kalır: bunlar ürün adıdır ve galeride tek bir dilde
 * görünür (mevcut NEBULA 9000 / CARBON RONIN adları gibi).
 */
object CustomGaugePalettes {

    val all: List<CustomGaugePalette> = listOf(
        CustomGaugePalette(
            "Neon Cyan", 0xFF070B12, 0xFFE8F6FF, 0xFF03050A, 0xFFBFE9FF, 0xFF00E5FF, 0xFFFF2D78, 0xFF7C4DFF
        ),
        CustomGaugePalette(
            "Sakura", 0xFF120711, 0xFFFFF3F8, 0xFF0A0308, 0xFFFFE4EF, 0xFFFF4D8D, 0xFFFFD166, 0xFFB388FF
        ),
        CustomGaugePalette(
            "Carbon Amber", 0xFF0B0B0C, 0xFFF2EDE4, 0xFF050506, 0xFFE8E1D4, 0xFFFFB000, 0xFFFF5A1F, 0xFF8D6E63
        ),
        CustomGaugePalette(
            "Acid Rally", 0xFF0A1008, 0xFFF1FFE6, 0xFF050803, 0xFFDFFFCC, 0xFF9BFF3D, 0xFFFFD000, 0xFF00BFA5
        ),
        CustomGaugePalette(
            "Violet Volt", 0xFF060714, 0xFFE8E9FF, 0xFF02030A, 0xFFD6D8FF, 0xFF7C4DFF, 0xFF18FFFF, 0xFFFF4081
        ),
        CustomGaugePalette(
            "Crimson Race", 0xFF120606, 0xFFFFF1F0, 0xFF090202, 0xFFFFE0DD, 0xFFFF3B30, 0xFFFFD700, 0xFFFF6E40
        ),
        CustomGaugePalette(
            "Ice Blue", 0xFF071018, 0xFFEAF8FF, 0xFF03080D, 0xFFD2EFFF, 0xFF4FC3F7, 0xFFB2EBF2, 0xFF536DFE
        ),
        CustomGaugePalette(
            "Ivory Classic", 0xFFEFE9DE, 0xFF1A1A1A, 0xFFD9D2C4, 0xFF101010, 0xFFB8860B, 0xFF8B0000, 0xFF5D4037
        ),
        CustomGaugePalette(
            "Midnight Gold", 0xFF0A0A08, 0xFFF6F0DC, 0xFF040403, 0xFFEDE4C8, 0xFFE0B84C, 0xFF8C6A1F, 0xFFFFF3C4
        ),
        CustomGaugePalette(
            "Ocean Depth", 0xFF04121A, 0xFFE3F7FF, 0xFF020A0F, 0xFFC9EDFF, 0xFF00C2FF, 0xFF00E676, 0xFF2979FF
        ),
        CustomGaugePalette(
            "Copper Rust", 0xFF140B07, 0xFFFFF0E6, 0xFF0A0503, 0xFFFFE2CC, 0xFFD96B2B, 0xFF8D3B12, 0xFFFFAB40
        ),
        CustomGaugePalette(
            "Matrix Green", 0xFF030D06, 0xFFE6FFE9, 0xFF010603, 0xFFCBFFD4, 0xFF00FF66, 0xFFB6FF00, 0xFF00E5FF
        ),
        CustomGaugePalette(
            "Miami Vice", 0xFF0A0616, 0xFFFFF0FF, 0xFF05030B, 0xFFFFD9FF, 0xFFFF2D95, 0xFF00E5FF, 0xFFFFD740
        ),
        CustomGaugePalette(
            "Monochrome", 0xFF0D0D0F, 0xFFF5F5F7, 0xFF050506, 0xFFE0E0E4, 0xFFFFFFFF, 0xFF9E9E9E, 0xFF616161
        ),
        CustomGaugePalette(
            "Blood Moon", 0xFF160607, 0xFFFFEDEA, 0xFF0B0203, 0xFFFFDAD4, 0xFFFF3D2E, 0xFFB71C1C, 0xFFFF9800
        ),
        CustomGaugePalette(
            "Arctic Pearl", 0xFF0B1418, 0xFFF0FBFF, 0xFF040A0D, 0xFFDDF4FF, 0xFFE0F7FA, 0xFF4DD0E1, 0xFFB0BEC5
        ),
        CustomGaugePalette(
            "Solar Flare", 0xFF120A03, 0xFFFFF4E3, 0xFF090501, 0xFFFFE7C7, 0xFFFF8A00, 0xFFFFD54F, 0xFFFF3D00
        ),
        CustomGaugePalette(
            "Cyber Lime", 0xFF050E06, 0xFFE9FFE7, 0xFF020703, 0xFFD2FFCE, 0xFFB2FF59, 0xFF00E5FF, 0xFF00FF87
        ),
        CustomGaugePalette(
            "Royal Indigo", 0xFF0A0820, 0xFFEDEAFF, 0xFF040312, 0xFFDCD6FF, 0xFFFFC857, 0xFFFF4FA3, 0xFF6C63FF
        ),
        CustomGaugePalette(
            "Desert Sand", 0xFFF1E4CF, 0xFF241B10, 0xFFDDCDB2, 0xFF150F08, 0xFFC2703B, 0xFF7A4A22, 0xFF3E6B5A
        ),
        CustomGaugePalette(
            "Toxic Purple", 0xFF10041A, 0xFFF7E9FF, 0xFF080110, 0xFFEBD4FF, 0xFFC64BFF, 0xFF9BFF3D, 0xFF00E5FF
        ),
        CustomGaugePalette(
            "Glacier Mint", 0xFF04140F, 0xFFE5FFF7, 0xFF020A08, 0xFFCDFFEE, 0xFF3DFFB8, 0xFF7FE7FF, 0xFFB9F6CA
        ),
        CustomGaugePalette(
            "Steel Graphite", 0xFF14171A, 0xFFF2F5F8, 0xFF090B0D, 0xFFE1E7EC, 0xFFB0BEC5, 0xFFFF6E40, 0xFF64B5F6
        )
    )

    /** Adla palet; tasarım kütüphanesi yalnızca buradaki adları kullanır. */
    fun byName(name: String): CustomGaugePalette =
        all.firstOrNull { it.name == name }
            ?: error("Bilinmeyen palet: $name")
}
