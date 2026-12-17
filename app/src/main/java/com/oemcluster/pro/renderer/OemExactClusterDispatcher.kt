package com.oemcluster.pro.renderer

import androidx.compose.ui.graphics.drawscope.DrawScope
import com.oemcluster.pro.catalog.GaugeDisplayCategory

/**
 * 307 motosiklet modelinin tamamını (2458cc → 125cc) eksiksiz 65 gerçek donanım
 * arketipine bağlayan Exhaustive Dağıtıcı. `else` kolu YOKTUR: yeni arketip
 * eklenirse derleyici anında yakalar.
 */
internal fun DrawScope.drawExactRegistryCluster(ctx: GaugeContext): Boolean {
    val exact = OemModelExactRegistry.exactSpecFor(ctx.spec.skinId) ?: return false

    when (exact.archetype) {
        // --- 1. Amiral Gemisi & 2. Dalga Doğrulanmış TFT Kümeleri ---
        OemClusterArchetype.BMW_K67_M_TFT -> {
            drawBmwK67Cluster(ctx, bmwK67Screen(ctx.subModeIndex))
        }
        OemClusterArchetype.BMW_65_CONNECTIVITY_TFT -> drawBmwMotorrad65Tft(ctx)
        OemClusterArchetype.BMW_M_TRACK_RIBBON -> drawBmwMTrackRibbonTft(ctx)
        OemClusterArchetype.BMW_PANORAMIC_GS_TFT -> drawBmwPanoramicGsRtTft(ctx, exact)
        OemClusterArchetype.DUCATI_V4_TRACK_EVO -> drawDucatiCorseTrackEvoTft(ctx)
        OemClusterArchetype.DUCATI_MULTISTRADA_ARAS -> drawDucatiMultistradaTouringTft(ctx)
        OemClusterArchetype.DUCATI_CIRCULAR_RING_TFT -> drawDucatiCircularRingBespokeTft(ctx, exact)
        OemClusterArchetype.DUCATI_SUPERQUADRO_1199 -> drawDucatiSuperquadro1199Tft(ctx, exact)
        OemClusterArchetype.YAMAHA_R1_YRC_TFT -> drawYamahaYrcCurvedTft(ctx)
        OemClusterArchetype.YAMAHA_MT09_GEN4_TFT -> drawYamahaMt09Gen4MultiThemeTftReal(ctx)
        OemClusterArchetype.YAMAHA_TRACER_TWIN_TFT -> drawYamahaTracerTwinTft(ctx)
        OemClusterArchetype.YAMAHA_TENERE_RAID_TFT -> drawYamahaTenereRaidTft(ctx)
        OemClusterArchetype.HONDA_FIREBLADE_SP_TFT -> drawHondaRoadSync5Tft(ctx)
        OemClusterArchetype.HONDA_ROADSYNC_CIRCLE_TFT -> drawHonda2024CircleBarSimpleTft(ctx)
        OemClusterArchetype.HONDA_AFRICA_TWIN_DUAL_TFT -> drawHondaAfricaTwinDualTft(ctx)
        OemClusterArchetype.HONDA_GOLDWING_PANORAMIC -> drawHondaGoldWingCockpit(ctx)
        OemClusterArchetype.KAWASAKI_H2_CHRONO_BOOST -> drawKawasakiH2ChronographBoostReal(ctx)
        OemClusterArchetype.KAWASAKI_RIDEOLOGY_TRACK_TFT -> drawKawasakiRideologyTrackTft(ctx)
        OemClusterArchetype.KAWASAKI_RIDEOLOGY_STREET_TFT -> drawKawasakiStreetType1TftReal(ctx)
        OemClusterArchetype.SUZUKI_HAYABUSA_GEN3_TFT -> drawSuzukiHayabusaGen3Real(ctx)
        OemClusterArchetype.SUZUKI_GSX_5_TFT -> drawSuzukiGsx8sGtTft(ctx)
        OemClusterArchetype.APRILIA_APRC_MIA_TFT -> drawApriliaMiaWingTft(ctx)
        OemClusterArchetype.APRILIA_TUAREG_RALLY_TFT -> drawApriliaTuareg660RallyTft(ctx, exact)
        OemClusterArchetype.TRIUMPH_MYTRIUMPH_PINCER_TFT -> drawTriumphMyTriumphPincerTft(ctx)
        OemClusterArchetype.TRIUMPH_ROCKET3_TWIN_POD -> drawTriumphRocket3TwinPodTft(ctx)
        OemClusterArchetype.KTM_SNIPER_GEN3_TFT -> drawKtmSniperGen3Tft(ctx)
        OemClusterArchetype.KTM_ADVENTURE_7_TFT -> drawKtmAdventureSplitTft(ctx)
        OemClusterArchetype.HUSQVARNA_NORDEN_TFT -> drawHusqvarnaNordenAdventureTft(ctx)
        OemClusterArchetype.HUSQVARNA_BAUHAUS_ROUND_TFT -> drawHusqvarnaRoundPuckTft(ctx)
        OemClusterArchetype.MV_AGUSTA_55_TFT -> drawMvAgustaTurismoRingTft(ctx)
        OemClusterArchetype.MOTO_GUZZI_EAGLE_TFT -> drawMotoGuzziEagleTft(ctx)
        OemClusterArchetype.HARLEY_SKYLINE_123_TFT -> drawHarleySkyline123Tft(ctx)
        OemClusterArchetype.HARLEY_SPORTSTER_4_ROUND -> drawHarleySportsterS4Tft(ctx)
        OemClusterArchetype.INDIAN_CHALLENGER_TWIN -> drawIndianChallengerSplitTft(ctx)
        OemClusterArchetype.INDIAN_FTR_ROUND_TFT -> drawIndianFtrRoundTft(ctx)
        OemClusterArchetype.ROYAL_ENFIELD_TRIPPER_DASH -> {
            if (ctx.spec.displayCategory == GaugeDisplayCategory.MODERN_TFT || exact.skinId.contains("450") || exact.skinId.contains("bear_650")) {
                drawRoyalEnfieldHimalayan450TripperDash(ctx)
            } else {
                drawRoyalEnfieldTripperSatelliteAndAnalog(ctx)
            }
        }
        OemClusterArchetype.CFMOTO_8_MMI_TFT -> drawCfmoto800NkVertical8Tft(ctx)
        OemClusterArchetype.CFMOTO_450MT_RALLY_TFT -> drawCfmoto450MtRallyTft(ctx)
        OemClusterArchetype.CFMOTO_CURVED_5_TFT -> drawCfmoto450SrCurvedTft(ctx)
        OemClusterArchetype.TVS_RR310_VERTICAL_TFT -> drawTvsApacheRr310VerticalTft(ctx)
        OemClusterArchetype.TVS_RTR310_DYNAMIC_TFT -> drawTvsRtr310DynamicTft(ctx, exact)
        OemClusterArchetype.KOVE_DAKAR_TOWER_TFT -> drawKoveRallyTowerTft(ctx)
        OemClusterArchetype.GLOBAL_SPORT_TFT -> drawGlobalBrandBespokeTft(ctx, exact)

        // --- 2. 307 Modelin Tamamını Birebir Çizen Hassas Analog & LCD Donanım Arketipleri ---
        OemClusterArchetype.HAYABUSA_GEN1_GEN2_QUAD_ANALOG -> drawHayabusaGen12QuadAnalog(ctx, exact)
        OemClusterArchetype.TWIN_ANALOG_CENTER_SCREEN -> drawTwinAnalogCenterScreen(ctx, exact)
        OemClusterArchetype.TWIN_BULLET_RETRO_ANALOG -> drawTwinBulletRetroAnalog(ctx, exact)
        OemClusterArchetype.SINGLE_CHROME_DIAL_LOWER_LCD -> drawSingleChromeDialLowerLcd(ctx, exact)
        OemClusterArchetype.COWL_TACH_TANK_CONSOLE -> drawCowlTachTankConsole(ctx, exact)
        OemClusterArchetype.RACE_ANALOG_RIGHT_LCD_POD -> drawRaceAnalogRightLcdPod(ctx, exact)
        OemClusterArchetype.BAJAJ_PULSAR_TRIPLE_POD -> drawBajajPulsarTriplePod(ctx, exact)
        OemClusterArchetype.TRIUMPH_TRIDENT_HALFMOON_TFT -> drawTriumphTridentHalfmoonTft(ctx, exact)
        OemClusterArchetype.YAMAHA_M1_NEGATIVE_LCD -> drawYamahaM1NegativeLcd(ctx, exact)
        OemClusterArchetype.HONDA_INVERTED_SPORT_LCD -> drawHondaInvertedSportLcd(ctx, exact)
        OemClusterArchetype.KAWASAKI_EXACT_LCD -> drawKawasakiExactLcd(ctx, exact)
        OemClusterArchetype.SUZUKI_EXACT_LCD -> drawSuzukiExactLcd(ctx, exact)
        OemClusterArchetype.EURO_EXACT_LCD -> drawEuroExactLcd(ctx, exact)
        OemClusterArchetype.SINGLE_ROUND_NEGATIVE_LCD -> drawSingleRoundNegativeLcd(ctx, exact)
        OemClusterArchetype.COMPACT_SPORT_LCD -> drawCompactSportLcd(ctx, exact)
        OemClusterArchetype.ENDURO_COMP_MINIMAL_LCD -> drawEnduroCompMinimalLcd(ctx, exact)
        OemClusterArchetype.NORTON_V4SV_CARBON_TFT -> drawNortonV4SvCarbonTft(ctx, exact)
        OemClusterArchetype.HARLEY_PAN_AMERICA_68_TFT -> drawHarleyPanAmerica68Tft(ctx, exact)
        OemClusterArchetype.HARLEY_RISER_PILL_LCD -> drawHarleyRiserPillLcd(ctx, exact)
        OemClusterArchetype.DUCATI_DESERTX_RALLY_TFT -> drawDucatiDesertXRallyTft(ctx, exact)
        OemClusterArchetype.VOGE_300_RALLY_VERTICAL_LCD -> drawVoge300RallyVerticalLcd(ctx, exact)
        OemClusterArchetype.BRIXTON_ROUND_TFT -> drawBrixtonCromwellRoundTft(ctx, exact)
    }
    return true
}
