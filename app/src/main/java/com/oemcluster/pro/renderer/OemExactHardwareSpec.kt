package com.oemcluster.pro.renderer

import androidx.compose.runtime.Immutable

/**
 * Tüm 307 saf motosiklet modelinin gerçek donanım gösterge arketipleri.
 * Hiçbir model rastgele layoutVariant/skinJitter fallback'ine düşmez.
 */
enum class OemClusterArchetype {
    // Mevcut amiral gemisi & 2. dalga özel TFT render'ları (birebir korunur)
    BMW_K67_M_TFT,
    BMW_65_CONNECTIVITY_TFT,
    BMW_M_TRACK_RIBBON,
    BMW_PANORAMIC_GS_TFT,
    DUCATI_V4_TRACK_EVO,
    DUCATI_MULTISTRADA_ARAS,
    DUCATI_CIRCULAR_RING_TFT,
    DUCATI_SUPERQUADRO_1199,
    YAMAHA_R1_YRC_TFT,
    YAMAHA_MT09_GEN4_TFT,
    YAMAHA_TRACER_TWIN_TFT,
    YAMAHA_TENERE_RAID_TFT,
    HONDA_FIREBLADE_SP_TFT,
    HONDA_ROADSYNC_CIRCLE_TFT,
    HONDA_AFRICA_TWIN_DUAL_TFT,
    HONDA_GOLDWING_PANORAMIC,
    KAWASAKI_H2_CHRONO_BOOST,
    KAWASAKI_RIDEOLOGY_TRACK_TFT,
    KAWASAKI_RIDEOLOGY_STREET_TFT,
    SUZUKI_HAYABUSA_GEN3_TFT,
    SUZUKI_GSX_5_TFT,
    APRILIA_APRC_MIA_TFT,
    APRILIA_TUAREG_RALLY_TFT,
    TRIUMPH_MYTRIUMPH_PINCER_TFT,
    TRIUMPH_ROCKET3_TWIN_POD,
    KTM_SNIPER_GEN3_TFT,
    KTM_ADVENTURE_7_TFT,
    HUSQVARNA_NORDEN_TFT,
    HUSQVARNA_BAUHAUS_ROUND_TFT,
    MV_AGUSTA_55_TFT,
    MOTO_GUZZI_EAGLE_TFT,
    HARLEY_SKYLINE_123_TFT,
    HARLEY_SPORTSTER_4_ROUND,
    INDIAN_CHALLENGER_TWIN,
    INDIAN_FTR_ROUND_TFT,
    ROYAL_ENFIELD_TRIPPER_DASH,
    CFMOTO_8_MMI_TFT,
    CFMOTO_450MT_RALLY_TFT,
    CFMOTO_CURVED_5_TFT,
    TVS_RR310_VERTICAL_TFT,
    TVS_RTR310_DYNAMIC_TFT,
    KOVE_DAKAR_TOWER_TFT,
    GLOBAL_SPORT_TFT,

    // 307 modelin tamamını 1:1 donanıma bağlayan yeni hassas OEM arketipleri
    HAYABUSA_GEN1_GEN2_QUAD_ANALOG,
    TWIN_ANALOG_CENTER_SCREEN,
    TWIN_BULLET_RETRO_ANALOG,
    SINGLE_CHROME_DIAL_LOWER_LCD,
    COWL_TACH_TANK_CONSOLE,
    RACE_ANALOG_RIGHT_LCD_POD,
    BAJAJ_PULSAR_TRIPLE_POD,
    TRIUMPH_TRIDENT_HALFMOON_TFT,
    YAMAHA_M1_NEGATIVE_LCD,
    HONDA_INVERTED_SPORT_LCD,
    KAWASAKI_EXACT_LCD,
    SUZUKI_EXACT_LCD,
    EURO_EXACT_LCD,
    SINGLE_ROUND_NEGATIVE_LCD,
    COMPACT_SPORT_LCD,
    ENDURO_COMP_MINIMAL_LCD,
    NORTON_V4SV_CARBON_TFT,
    HARLEY_PAN_AMERICA_68_TFT,
    HARLEY_RISER_PILL_LCD,
    DUCATI_DESERTX_RALLY_TFT,
    VOGE_300_RALLY_VERTICAL_LCD,
    BRIXTON_ROUND_TFT,
}

enum class OemBezelMaterial {
    CHROME_RING,
    BRUSHED_ALUMINUM,
    CARBON_MATTE,
    BLACK_ANODIZED,
    SATIN_TITANIUM,
    FLUSH_TFT_BONDED,
}

enum class OemLcdPolarity {
    NEGATIVE_BLACK,
    NEGATIVE_BLUE,
    POSITIVE_AMBER,
    POSITIVE_SILVER,
    POSITIVE_GREEN,
    COLOR_TFT,
}

enum class OemAnalogSideLayout {
    LEFT_DIAL_RIGHT_LCD,
    CENTER_DIAL_FLANK_WINGS,
    RIGHT_DIAL_LEFT_LCD,
    TWIN_SIDE_BY_SIDE,
    CENTER_SINGLE_POD,
    COWL_TOP_TANK_BOTTOM,
    QUAD_INSTRUMENT_BRIDGE,
}

enum class OemShiftHardware {
    NONE,
    SINGLE_AMBER_RED_LAMP,
    HEX_LENS_RED_LAMP,
    CONVERGING_5_LEDS,
    SEQUENTIAL_6_WHITE_LEDS,
    TRIUMPH_7_BLUE_LEDS,
    KAWASAKI_LED_ARCH,
    DUAL_SIDE_LIGHTNING,
    MULTI_BAR_SHIFT_FLASH,
}

@Immutable
data class OemExactModelSpec(
    val skinId: String,
    val displacementCc: Int,
    val archetype: OemClusterArchetype,
    val analogLayout: OemAnalogSideLayout = OemAnalogSideLayout.LEFT_DIAL_RIGHT_LCD,
    val bezel: OemBezelMaterial = OemBezelMaterial.FLUSH_TFT_BONDED,
    val lcdPolarity: OemLcdPolarity = OemLcdPolarity.COLOR_TFT,
    val shiftHardware: OemShiftHardware = OemShiftHardware.NONE,
    val dialFaceHex: Long = 0xFF0E1319L,
    val needleHex: Long = 0xFFFF2A3CL,
    val lcdBgHex: Long = 0xFF070C12L,
    val lcdFgHex: Long = 0xFFF2F6FAL,
    val lcdAccentHex: Long = 0xFF00D4FFL,
    val tachMaxK: Int = 12,
    val speedMaxKmh: Int = 240,
    val brandEmblem: String,
    val modeTag: String,
    val leftPodTags: List<String> = listOf("ODO", "TRIP A", "FUEL"),
    val rightPodTags: List<String> = listOf("GEAR", "COOLANT", "CLOCK"),
    val hasTripperPod: Boolean = false,
    val hasDualTankLcd: Boolean = false,
    val isRoundLcd: Boolean = false,
    val notes: String = "",
)
