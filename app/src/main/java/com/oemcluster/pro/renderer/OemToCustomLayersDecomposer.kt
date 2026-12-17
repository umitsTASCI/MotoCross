package com.oemcluster.pro.renderer

import com.oemcluster.pro.catalog.CustomCanvasLayer
import com.oemcluster.pro.catalog.CustomCurvePreset
import com.oemcluster.pro.catalog.CustomGaugeFontFamily
import com.oemcluster.pro.catalog.CustomLayerNeedleStyle
import com.oemcluster.pro.catalog.CustomLayerType
import com.oemcluster.pro.catalog.CustomRuleAction
import com.oemcluster.pro.catalog.CustomRuleOperator
import com.oemcluster.pro.catalog.CustomTelemetryBinding
import com.oemcluster.pro.catalog.CustomVisualRule
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.presetCurvePoints
import kotlin.math.roundToInt

private fun shiftLedCountFor(hw: OemShiftHardware): Int = when (hw) {
    OemShiftHardware.NONE -> 0
    OemShiftHardware.SINGLE_AMBER_RED_LAMP -> 2
    OemShiftHardware.HEX_LENS_RED_LAMP -> 3
    OemShiftHardware.CONVERGING_5_LEDS -> 5
    OemShiftHardware.SEQUENTIAL_6_WHITE_LEDS -> 6
    OemShiftHardware.TRIUMPH_7_BLUE_LEDS -> 7
    OemShiftHardware.KAWASAKI_LED_ARCH -> 6
    OemShiftHardware.DUAL_SIDE_LIGHTNING -> 8
    OemShiftHardware.MULTI_BAR_SHIFT_FLASH -> 10
}

private fun buildSpecFromDeclarative(spec: DeclarativeGaugeSpec): OemExactModelSpec = OemExactModelSpec(
    skinId = spec.skinId,
    displacementCc = 1000,
    archetype = OemClusterArchetype.GLOBAL_SPORT_TFT,
    bezel = OemBezelMaterial.FLUSH_TFT_BONDED,
    lcdPolarity = OemLcdPolarity.COLOR_TFT,
    shiftHardware = OemShiftHardware.SEQUENTIAL_6_WHITE_LEDS,
    dialFaceHex = spec.nightBgColorHex,
    needleHex = spec.accentBrandColorHex,
    lcdBgHex = spec.nightBgColorHex,
    lcdFgHex = spec.nightPrimaryColorHex,
    lcdAccentHex = spec.accentBrandColorHex,
    tachMaxK = ((spec.gaugeMaxRpm / 1000.0).roundToInt()).coerceIn(6, 20),
    speedMaxKmh = 299,
    brandEmblem = spec.brand.uppercase().take(12),
    modeTag = spec.availableSubModes.firstOrNull()?.uppercase() ?: "SPORT",
)

fun decomposeOemToCustomLayers(spec: DeclarativeGaugeSpec): Pair<List<CustomCanvasLayer>, List<CustomVisualRule>> {
    val exact = OemModelExactRegistry.exactSpecFor(spec.skinId) ?: buildSpecFromDeclarative(spec)
    val maxRpm = (exact.tachMaxK.coerceAtLeast(6) * 1000f)
    val redlineRatio = (spec.gaugeRedlineRpm.toFloat() / maxRpm).coerceIn(0.65f, 0.96f)
    val metallic = exact.bezel != OemBezelMaterial.FLUSH_TFT_BONDED
    val ghostLcd = exact.lcdPolarity != OemLcdPolarity.COLOR_TFT
    val primary = if (ghostLcd) exact.lcdFgHex else exact.lcdFgHex
    val accent = exact.lcdAccentHex
    val bg = if (ghostLcd) exact.lcdBgHex else exact.dialFaceHex
    val border = exact.needleHex
    val speedMax = exact.speedMaxKmh.toFloat().coerceAtLeast(120f)
    val tag = spec.skinId.take(8)
    val layers = ArrayList<CustomCanvasLayer>(10)

    fun badge(idSuffix: String, x: Float, y: Float, w: Float, h: Float, title: String, b: CustomTelemetryBinding, unit: String = b.defaultUnit) {
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_$idSuffix",
                name = title,
                type = CustomLayerType.STATUS_BADGE_PILL,
                binding = b,
                xPct = x, yPct = y, widthPct = w, heightPct = h,
                primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
                staticText = title, unitText = unit, ghostLcdMatrix = ghostLcd,
            ),
        )
    }

    fun headerBrand(yPct: Float = 8f) {
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_brand",
                name = exact.brandEmblem,
                type = CustomLayerType.TEXT_LABEL,
                binding = CustomTelemetryBinding.STATIC_TEXT,
                xPct = 18f, yPct = yPct, widthPct = 26f, heightPct = 7f,
                primaryColorHex = primary, accentColorHex = accent,
                staticText = "${exact.brandEmblem} · ${exact.modeTag}".take(22),
            ),
        )
        val leds = shiftLedCountFor(exact.shiftHardware)
        if (leds > 0) {
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_leds",
                    name = "Shift LED",
                    type = CustomLayerType.SHIFT_LED_BAR,
                    binding = CustomTelemetryBinding.RPM,
                    xPct = 52f, yPct = yPct, widthPct = 34f, heightPct = 6f,
                    segmentCount = leds.coerceAtLeast(4),
                    primaryColorHex = primary, accentColorHex = accent,
                    maxValue = maxRpm, redlineRatio = redlineRatio,
                ),
            )
        }
    }

    fun curveSuperbike(preset: CustomCurvePreset, tricolore: Boolean = false, showLean: Boolean = true, boostDial: Boolean = false) {
        if (tricolore) {
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_tri", name = "Yarış Şeridi", type = CustomLayerType.TRICOLORE_STRIPE,
                    binding = CustomTelemetryBinding.STATIC_TEXT, xPct = 11f, yPct = 7f, widthPct = 12f, heightPct = 2.5f,
                    primaryColorHex = 0xFF009246L, accentColorHex = 0xFFFF1E27L,
                ),
            )
        }
        headerBrand(8f)
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_rpm", name = "${exact.brandEmblem} Devir", type = CustomLayerType.CURVE_RPM_BAR,
                binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 29f, widthPct = 88f, heightPct = 30f,
                segmentCount = 46, strokeThicknessDp = 15f,
                pathPreset = preset, pathPoints = presetCurvePoints(preset),
                primaryColorHex = primary, gradientEndColorHex = accent, accentColorHex = exact.needleHex,
                bgColorHex = bg, borderColorHex = border, maxValue = maxRpm, redlineRatio = redlineRatio,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_spd", name = "Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = 42f, yPct = 57f, widthPct = 28f, heightPct = 30f,
                primaryColorHex = primary, accentColorHex = accent, italicText = true, unitText = "KM/H", maxValue = speedMax,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 66f, yPct = 57f, widthPct = 15f, heightPct = 30f,
                skewDeg = 8f, primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
            ),
        )
        if (boostDial) {
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_boost", name = "Supercharger Boost", type = CustomLayerType.CUSTOM_BOOST_DIAL,
                    binding = CustomTelemetryBinding.BOOST_BAR, xPct = 17f, yPct = 60f, widthPct = 22f, heightPct = 36f,
                    metallicBezel = metallic, primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg,
                ),
            )
        } else if (showLean) {
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_lean", name = "Yatış Açısı", type = CustomLayerType.LEAN_SILHOUETTE,
                    binding = CustomTelemetryBinding.LEAN_ANGLE, xPct = 17f, yPct = 60f, widthPct = 22f, heightPct = 36f,
                    primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
                ),
            )
        }
        badge("r0", 85f, 46f, 18f, 13f, exact.rightPodTags.getOrElse(0) { "HP" }, CustomTelemetryBinding.HORSEPOWER, "HP")
        badge("r1", 85f, 62f, 18f, 13f, exact.rightPodTags.getOrElse(1) { "ISI" }, CustomTelemetryBinding.COOLANT_TEMP, "°C")
        badge("r2", 85f, 78f, 18f, 13f, "YKT", CustomTelemetryBinding.FUEL_LEVEL, "%")
    }

    fun adventureTouring(hasRadar: Boolean, roundDial: Boolean = false) {
        headerBrand(7f)
        if (roundDial) {
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_rpm", name = "Devir Saati", type = CustomLayerType.ANALOG_DIAL,
                    binding = CustomTelemetryBinding.RPM, xPct = 25f, yPct = 52f, widthPct = 38f, heightPct = 66f,
                    needleStyle = CustomLayerNeedleStyle.HOLLOW_PERIMETER, metallicBezel = metallic,
                    primaryColorHex = primary, accentColorHex = exact.needleHex, bgColorHex = bg,
                    maxValue = maxRpm, redlineRatio = redlineRatio,
                ),
            )
        } else {
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_rpm", name = "Devir Barı", type = CustomLayerType.BAR_GAUGE,
                    binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 19f, widthPct = 88f, heightPct = 12f,
                    segmentCount = 40, primaryColorHex = primary, gradientEndColorHex = accent,
                    accentColorHex = exact.needleHex, borderColorHex = border, maxValue = maxRpm, redlineRatio = redlineRatio,
                ),
            )
        }
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_spd", name = "Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = if (roundDial) 25f else 26f, yPct = 52f, widthPct = 24f, heightPct = 26f,
                primaryColorHex = primary, accentColorHex = accent, unitText = "KM/H", maxValue = speedMax,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 51f, yPct = 39f, widthPct = 13f, heightPct = 24f,
                primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_fuel", name = "Yakıt/Isı", type = CustomLayerType.FUEL_TEMP_LADDER,
                binding = CustomTelemetryBinding.FUEL_LEVEL, xPct = 51f, yPct = 71f, widthPct = 16f, heightPct = 30f,
                primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_side",
                name = if (hasRadar) "ACC Radar" else "Turn-by-Turn",
                type = if (hasRadar) CustomLayerType.RADAR_PANEL else CustomLayerType.TURN_BY_TURN_CARD,
                binding = CustomTelemetryBinding.GPS_SATS, xPct = 79f, yPct = 55f, widthPct = 34f, heightPct = 56f,
                primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
                unitText = if (hasRadar) "ACC" else "SAĞA DÖN",
            ),
        )
    }

    fun roundPuckTft(hollowNeedle: Boolean) {
        headerBrand(8f)
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_ring", name = "Yuvarlak Halka", type = CustomLayerType.ANALOG_DIAL,
                binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 52f, widthPct = 46f, heightPct = 78f,
                startAngleDeg = 135f, sweepAngleDeg = 270f,
                needleStyle = if (hollowNeedle) CustomLayerNeedleStyle.HOLLOW_PERIMETER else CustomLayerNeedleStyle.FLOATING_TIP,
                metallicBezel = metallic, primaryColorHex = primary, accentColorHex = exact.needleHex,
                bgColorHex = bg, maxValue = maxRpm, redlineRatio = redlineRatio,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_spd", name = "Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = 50f, yPct = 46f, widthPct = 24f, heightPct = 24f,
                primaryColorHex = primary, accentColorHex = accent, unitText = "KM/H", maxValue = speedMax,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 50f, yPct = 73f, widthPct = 13f, heightPct = 20f,
                primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
            ),
        )
        badge("l0", 14f, 44f, 18f, 14f, exact.leftPodTags.getOrElse(0) { "ODO" }, CustomTelemetryBinding.ODOMETER, "km")
        badge("r0", 86f, 44f, 18f, 14f, exact.rightPodTags.getOrElse(0) { "YKT" }, CustomTelemetryBinding.FUEL_LEVEL, "%")
    }

    fun analogCluster() {
        headerBrand(7f)
        when (exact.analogLayout) {
            OemAnalogSideLayout.TWIN_SIDE_BY_SIDE, OemAnalogSideLayout.QUAD_INSTRUMENT_BRIDGE -> {
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_tach", name = "Analog Devir", type = CustomLayerType.ANALOG_DIAL,
                        binding = CustomTelemetryBinding.RPM, xPct = 24f, yPct = 52f, widthPct = 36f, heightPct = 66f,
                        metallicBezel = metallic, primaryColorHex = primary, accentColorHex = exact.needleHex, bgColorHex = bg,
                        maxValue = maxRpm, redlineRatio = redlineRatio,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_spd_dial", name = "Analog Hız", type = CustomLayerType.ANALOG_DIAL,
                        binding = CustomTelemetryBinding.SPEED, xPct = 76f, yPct = 52f, widthPct = 36f, heightPct = 66f,
                        metallicBezel = metallic, primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg,
                        maxValue = speedMax, redlineRatio = 0.94f,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                        binding = CustomTelemetryBinding.GEAR, xPct = 50f, yPct = 38f, widthPct = 13f, heightPct = 24f,
                        primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border, ghostLcdMatrix = ghostLcd,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_fuel", name = "Yakıt/Isı", type = CustomLayerType.FUEL_TEMP_LADDER,
                        binding = CustomTelemetryBinding.FUEL_LEVEL, xPct = 50f, yPct = 72f, widthPct = 16f, heightPct = 30f,
                        primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
                    ),
                )
            }
            OemAnalogSideLayout.RIGHT_DIAL_LEFT_LCD -> {
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_tach", name = "Sağ Analog Saat", type = CustomLayerType.ANALOG_DIAL,
                        binding = CustomTelemetryBinding.RPM, xPct = 72f, yPct = 52f, widthPct = 42f, heightPct = 70f,
                        metallicBezel = metallic, primaryColorHex = primary, accentColorHex = exact.needleHex, bgColorHex = bg,
                        maxValue = maxRpm, redlineRatio = redlineRatio,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_spd", name = "LCD Hız", type = CustomLayerType.DIGITAL_READOUT,
                        binding = CustomTelemetryBinding.SPEED, xPct = 28f, yPct = 44f, widthPct = 30f, heightPct = 28f,
                        primaryColorHex = primary, accentColorHex = accent, ghostLcdMatrix = true, unitText = "KM/H", maxValue = speedMax,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                        binding = CustomTelemetryBinding.GEAR, xPct = 20f, yPct = 76f, widthPct = 14f, heightPct = 22f,
                        primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border, ghostLcdMatrix = true,
                    ),
                )
                badge("l1", 39f, 76f, 18f, 16f, "YKT", CustomTelemetryBinding.FUEL_LEVEL, "%")
            }
            else -> {
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_tach", name = "Analog Devir", type = CustomLayerType.ANALOG_DIAL,
                        binding = CustomTelemetryBinding.RPM, xPct = 28f, yPct = 52f, widthPct = 42f, heightPct = 70f,
                        metallicBezel = metallic, primaryColorHex = primary, accentColorHex = exact.needleHex, bgColorHex = bg,
                        maxValue = maxRpm, redlineRatio = redlineRatio,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_spd", name = "LCD Hız", type = CustomLayerType.DIGITAL_READOUT,
                        binding = CustomTelemetryBinding.SPEED, xPct = 72f, yPct = 44f, widthPct = 30f, heightPct = 28f,
                        primaryColorHex = primary, accentColorHex = accent, ghostLcdMatrix = true, unitText = "KM/H", maxValue = speedMax,
                    ),
                )
                layers.add(
                    CustomCanvasLayer(
                        id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                        binding = CustomTelemetryBinding.GEAR, xPct = 64f, yPct = 76f, widthPct = 14f, heightPct = 22f,
                        primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border, ghostLcdMatrix = true,
                    ),
                )
                badge("r1", 82f, 76f, 18f, 16f, "YKT", CustomTelemetryBinding.FUEL_LEVEL, "%")
            }
        }
    }

    fun matrixLcdCluster(verticalBar: Boolean = false) {
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_bezel", name = "LCD Çerçeve", type = CustomLayerType.SHAPE_PANEL,
                binding = CustomTelemetryBinding.STATIC_TEXT, xPct = 50f, yPct = 52f, widthPct = 94f, heightPct = 86f,
                bgColorHex = exact.lcdBgHex, borderColorHex = accent, cornerCutDp = 8f,
            ),
        )
        headerBrand(11f)
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_rpm", name = "LCD Devir Barı", type = CustomLayerType.BAR_GAUGE,
                binding = CustomTelemetryBinding.RPM, xPct = if (verticalBar) 18f else 50f,
                yPct = if (verticalBar) 54f else 24f,
                widthPct = if (verticalBar) 52f else 84f,
                heightPct = if (verticalBar) 14f else 12f,
                rotationDeg = if (verticalBar) -90f else 0f,
                segmentCount = 32, ghostLcdMatrix = true,
                primaryColorHex = exact.lcdFgHex, accentColorHex = exact.lcdAccentHex, bgColorHex = exact.lcdBgHex, borderColorHex = exact.lcdFgHex,
                maxValue = maxRpm, redlineRatio = redlineRatio,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_spd", name = "LCD Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = 46f, yPct = 56f, widthPct = 32f, heightPct = 30f,
                fontFamily = CustomGaugeFontFamily.MONO_BOLD, ghostLcdMatrix = true,
                primaryColorHex = exact.lcdFgHex, accentColorHex = exact.lcdAccentHex, unitText = "KM/H", maxValue = speedMax,
            ),
        )
        layers.add(
            CustomCanvasLayer(
                id = "${tag}_gear", name = "LCD Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 76f, yPct = 54f, widthPct = 15f, heightPct = 28f,
                ghostLcdMatrix = true, primaryColorHex = exact.lcdFgHex, accentColorHex = exact.lcdAccentHex, bgColorHex = exact.lcdBgHex, borderColorHex = exact.lcdFgHex,
            ),
        )
        badge("fuel", 22f, 80f, 22f, 14f, "YKT", CustomTelemetryBinding.FUEL_LEVEL, "%")
        badge("odo", 74f, 80f, 26f, 14f, "ODO", CustomTelemetryBinding.ODOMETER, "km")
    }

    when (exact.archetype) {
        OemClusterArchetype.DUCATI_V4_TRACK_EVO,
        OemClusterArchetype.DUCATI_SUPERQUADRO_1199 -> curveSuperbike(CustomCurvePreset.HOCKEY_STICK, tricolore = true)

        OemClusterArchetype.BMW_K67_M_TFT,
        OemClusterArchetype.BMW_M_TRACK_RIBBON,
        OemClusterArchetype.BMW_65_CONNECTIVITY_TFT -> curveSuperbike(CustomCurvePreset.BMW_K67_RAMP, showLean = true)

        OemClusterArchetype.KAWASAKI_H2_CHRONO_BOOST -> curveSuperbike(CustomCurvePreset.KAWASAKI_SWORD, boostDial = true)

        OemClusterArchetype.KAWASAKI_RIDEOLOGY_TRACK_TFT,
        OemClusterArchetype.KAWASAKI_RIDEOLOGY_STREET_TFT -> curveSuperbike(CustomCurvePreset.KAWASAKI_SWORD, showLean = true)

        OemClusterArchetype.YAMAHA_R1_YRC_TFT,
        OemClusterArchetype.YAMAHA_MT09_GEN4_TFT -> curveSuperbike(CustomCurvePreset.YAMAHA_L_BEND, showLean = true)

        OemClusterArchetype.APRILIA_APRC_MIA_TFT -> curveSuperbike(CustomCurvePreset.APRILIA_BOOMERANG, tricolore = true)

        OemClusterArchetype.HONDA_FIREBLADE_SP_TFT,
        OemClusterArchetype.SUZUKI_GSX_5_TFT,
        OemClusterArchetype.TVS_RR310_VERTICAL_TFT,
        OemClusterArchetype.TVS_RTR310_DYNAMIC_TFT,
        OemClusterArchetype.CFMOTO_CURVED_5_TFT,
        OemClusterArchetype.NORTON_V4SV_CARBON_TFT,
        OemClusterArchetype.GLOBAL_SPORT_TFT -> curveSuperbike(CustomCurvePreset.APRILIA_BOOMERANG, showLean = true)

        OemClusterArchetype.TRIUMPH_MYTRIUMPH_PINCER_TFT,
        OemClusterArchetype.TRIUMPH_TRIDENT_HALFMOON_TFT,
        OemClusterArchetype.KTM_SNIPER_GEN3_TFT -> {
            headerBrand(8f)
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_arc", name = "Kıskaç Yay", type = CustomLayerType.ARC_GAUGE,
                    binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 48f, widthPct = 54f, heightPct = 76f,
                    startAngleDeg = 145f, sweepAngleDeg = 250f, segmentCount = 40,
                    primaryColorHex = primary, gradientEndColorHex = accent, accentColorHex = exact.needleHex,
                    maxValue = maxRpm, redlineRatio = redlineRatio,
                ),
            )
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_spd", name = "Hız", type = CustomLayerType.DIGITAL_READOUT,
                    binding = CustomTelemetryBinding.SPEED, xPct = 50f, yPct = 44f, widthPct = 26f, heightPct = 26f,
                    primaryColorHex = primary, accentColorHex = accent, unitText = "KM/H", maxValue = speedMax,
                ),
            )
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                    binding = CustomTelemetryBinding.GEAR, xPct = 50f, yPct = 72f, widthPct = 13f, heightPct = 22f,
                    primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
                ),
            )
            layers.add(
                CustomCanvasLayer(
                    id = "${tag}_tbt", name = "Navigasyon", type = CustomLayerType.TURN_BY_TURN_CARD,
                    binding = CustomTelemetryBinding.GPS_SATS, xPct = 82f, yPct = 52f, widthPct = 28f, heightPct = 30f,
                    primaryColorHex = primary, accentColorHex = accent, bgColorHex = bg, borderColorHex = border,
                ),
            )
        }

        OemClusterArchetype.DUCATI_MULTISTRADA_ARAS,
        OemClusterArchetype.BMW_PANORAMIC_GS_TFT,
        OemClusterArchetype.HONDA_GOLDWING_PANORAMIC,
        OemClusterArchetype.HARLEY_SKYLINE_123_TFT,
        OemClusterArchetype.INDIAN_CHALLENGER_TWIN -> adventureTouring(hasRadar = true, roundDial = false)

        OemClusterArchetype.KTM_ADVENTURE_7_TFT,
        OemClusterArchetype.YAMAHA_TRACER_TWIN_TFT,
        OemClusterArchetype.YAMAHA_TENERE_RAID_TFT,
        OemClusterArchetype.HONDA_AFRICA_TWIN_DUAL_TFT,
        OemClusterArchetype.APRILIA_TUAREG_RALLY_TFT,
        OemClusterArchetype.HUSQVARNA_NORDEN_TFT,
        OemClusterArchetype.CFMOTO_8_MMI_TFT,
        OemClusterArchetype.CFMOTO_450MT_RALLY_TFT,
        OemClusterArchetype.KOVE_DAKAR_TOWER_TFT,
        OemClusterArchetype.HARLEY_PAN_AMERICA_68_TFT,
        OemClusterArchetype.DUCATI_DESERTX_RALLY_TFT -> adventureTouring(hasRadar = false, roundDial = false)

        OemClusterArchetype.DUCATI_CIRCULAR_RING_TFT,
        OemClusterArchetype.HONDA_ROADSYNC_CIRCLE_TFT,
        OemClusterArchetype.HUSQVARNA_BAUHAUS_ROUND_TFT,
        OemClusterArchetype.HARLEY_SPORTSTER_4_ROUND,
        OemClusterArchetype.INDIAN_FTR_ROUND_TFT,
        OemClusterArchetype.BRIXTON_ROUND_TFT -> roundPuckTft(hollowNeedle = true)

        OemClusterArchetype.MV_AGUSTA_55_TFT,
        OemClusterArchetype.MOTO_GUZZI_EAGLE_TFT,
        OemClusterArchetype.ROYAL_ENFIELD_TRIPPER_DASH -> roundPuckTft(hollowNeedle = false)

        OemClusterArchetype.TRIUMPH_ROCKET3_TWIN_POD,
        OemClusterArchetype.SUZUKI_HAYABUSA_GEN3_TFT,
        OemClusterArchetype.HAYABUSA_GEN1_GEN2_QUAD_ANALOG,
        OemClusterArchetype.TWIN_ANALOG_CENTER_SCREEN,
        OemClusterArchetype.TWIN_BULLET_RETRO_ANALOG,
        OemClusterArchetype.SINGLE_CHROME_DIAL_LOWER_LCD,
        OemClusterArchetype.COWL_TACH_TANK_CONSOLE,
        OemClusterArchetype.RACE_ANALOG_RIGHT_LCD_POD,
        OemClusterArchetype.BAJAJ_PULSAR_TRIPLE_POD -> analogCluster()

        OemClusterArchetype.VOGE_300_RALLY_VERTICAL_LCD -> matrixLcdCluster(verticalBar = true)

        OemClusterArchetype.YAMAHA_M1_NEGATIVE_LCD,
        OemClusterArchetype.HONDA_INVERTED_SPORT_LCD,
        OemClusterArchetype.KAWASAKI_EXACT_LCD,
        OemClusterArchetype.SUZUKI_EXACT_LCD,
        OemClusterArchetype.EURO_EXACT_LCD,
        OemClusterArchetype.SINGLE_ROUND_NEGATIVE_LCD,
        OemClusterArchetype.COMPACT_SPORT_LCD,
        OemClusterArchetype.ENDURO_COMP_MINIMAL_LCD,
        OemClusterArchetype.HARLEY_RISER_PILL_LCD -> matrixLcdCluster(verticalBar = false)
    }

    val gearTarget = layers.firstOrNull { it.type == CustomLayerType.GEAR_POD } ?: layers.first()
    val rules = listOf(
        CustomVisualRule(
            id = "${tag}_redline_rule",
            targetLayerId = gearTarget.id,
            source = CustomTelemetryBinding.RPM,
            operator = CustomRuleOperator.GT,
            threshold = (spec.gaugeRedlineRpm * 0.94).toFloat(),
            action = CustomRuleAction.CHANGE_COLOR,
            actionColorHex = exact.needleHex,
        ),
    )

    return layers.map { it.sanitized() } to rules
}
