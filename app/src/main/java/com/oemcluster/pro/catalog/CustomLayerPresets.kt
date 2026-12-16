package com.oemcluster.pro.catalog

enum class CustomLayerBlueprintId(val title: String, val subtitle: String) {
    BLANK_CANVAS("Boş Tuval · Sıfırdan", "Temiz tuval: istediğin her elemanı kendin ekle"),
    SUPERBIKE_TRACK("Superbike Pist · MotoGP Eğrisi", "Shift LED, eğimli devir yayı, yamuk vites & yatış"),
    DUAL_ANALOG_CLASSIC("Çift 3B Metalik Analog", "İki fırçalanmış krom saat, ortada vites & dijital"),
    CYBER_TELEMETRY("Cyberpunk HUD · G-Force & Yatış", "Neon spektrum bar, G-G tutunma & yatış silüeti"),
    MINIMALIST_PURE("Minimalist Saf Dijital", "Dev hız, temiz vites ve saf keskin telemetri"),
    ADVENTURE_RADAR("Tur & Macera · Radar & Yakıt", "3B analog saat, ACC radar, yakıt ve sıcaklık barları"),
}

object CustomLayerPresets {

    fun layersFor(id: CustomLayerBlueprintId): Pair<List<CustomCanvasLayer>, List<CustomVisualRule>> = when (id) {
        CustomLayerBlueprintId.BLANK_CANVAS -> listOf(
            CustomCanvasLayer(
                id = "l_speed",
                name = "Hız Göstergesi",
                type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED,
                xPct = 50f, yPct = 48f, widthPct = 36f, heightPct = 28f,
                italicText = true, unitText = "KM/H",
            ),
            CustomCanvasLayer(
                id = "l_gear",
                name = "Vites",
                type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR,
                xPct = 50f, yPct = 78f, widthPct = 14f, heightPct = 22f,
                accentColorHex = 0xFFFFB020L,
            ),
        ) to emptyList()

        CustomLayerBlueprintId.SUPERBIKE_TRACK -> {
            val rules = listOf(
                CustomVisualRule(
                    id = "r_shift_flash",
                    targetLayerId = "sb_gear",
                    source = CustomTelemetryBinding.RPM,
                    operator = CustomRuleOperator.GT,
                    threshold = 11500f,
                    action = CustomRuleAction.CHANGE_COLOR,
                    actionColorHex = 0xFFFF1E27L,
                ),
            )
            listOf(
                CustomCanvasLayer(
                    id = "sb_tri", name = "Tricolore Şerit", type = CustomLayerType.TRICOLORE_STRIPE,
                    binding = CustomTelemetryBinding.STATIC_TEXT, xPct = 11f, yPct = 4f, widthPct = 14f, heightPct = 2.5f,
                    primaryColorHex = 0xFF009246L, accentColorHex = 0xFFFF1E27L,
                ),
                CustomCanvasLayer(
                    id = "sb_leds", name = "Shift LED'ler", type = CustomLayerType.SHIFT_LED_BAR,
                    binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 5f, widthPct = 36f, heightPct = 6f,
                    segmentCount = 6, accentColorHex = 0xFFFF1E27L, maxValue = 14500f,
                ),
                CustomCanvasLayer(
                    id = "sb_rpm", name = "MotoGP Devir Barı", type = CustomLayerType.BAR_GAUGE,
                    binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 20f, widthPct = 90f, heightPct = 14f,
                    skewDeg = 12f, segmentCount = 44, maxValue = 14500f, redlineRatio = 0.84f,
                    accentColorHex = 0xFFFF1E27L, primaryColorHex = 0xFFF4F7FAL,
                ),
                CustomCanvasLayer(
                    id = "sb_lean", name = "Yatış Silüeti", type = CustomLayerType.LEAN_SILHOUETTE,
                    binding = CustomTelemetryBinding.LEAN_ANGLE, xPct = 17f, yPct = 58f, widthPct = 22f, heightPct = 36f,
                    accentColorHex = 0xFFFF1E27L,
                ),
                CustomCanvasLayer(
                    id = "sb_speed", name = "Dijital Hız", type = CustomLayerType.DIGITAL_READOUT,
                    binding = CustomTelemetryBinding.SPEED, xPct = 42f, yPct = 54f, widthPct = 26f, heightPct = 30f,
                    italicText = true, unitText = "KM/H",
                ),
                CustomCanvasLayer(
                    id = "sb_gear", name = "Yamuk Vites", type = CustomLayerType.GEAR_POD,
                    binding = CustomTelemetryBinding.GEAR, xPct = 66f, yPct = 55f, widthPct = 15f, heightPct = 30f,
                    skewDeg = 10f, accentColorHex = 0xFFFF1E27L,
                ),
                CustomCanvasLayer(
                    id = "sb_hp", name = "Güç (HP)", type = CustomLayerType.STATUS_BADGE_PILL,
                    binding = CustomTelemetryBinding.HORSEPOWER, xPct = 86f, yPct = 45f, widthPct = 18f, heightPct = 12f,
                    accentColorHex = 0xFF00D4FFL, staticText = "GÜÇ", unitText = "HP",
                ),
                CustomCanvasLayer(
                    id = "sb_temp", name = "Hararet", type = CustomLayerType.STATUS_BADGE_PILL,
                    binding = CustomTelemetryBinding.COOLANT_TEMP, xPct = 86f, yPct = 62f, widthPct = 18f, heightPct = 12f,
                    accentColorHex = 0xFFFFB020L, staticText = "ISI", unitText = "°C",
                ),
                CustomCanvasLayer(
                    id = "sb_lap", name = "Tur Süresi", type = CustomLayerType.DIGITAL_READOUT,
                    binding = CustomTelemetryBinding.CLOCK, xPct = 86f, yPct = 79f, widthPct = 18f, heightPct = 11f,
                    accentColorHex = 0xFF16E07BL, staticText = "SAAT",
                ),
            ) to rules
        }

        CustomLayerBlueprintId.DUAL_ANALOG_CLASSIC -> listOf(
            CustomCanvasLayer(
                id = "da_tach", name = "Analog Devir", type = CustomLayerType.ANALOG_DIAL,
                binding = CustomTelemetryBinding.RPM, xPct = 24f, yPct = 50f, widthPct = 38f, heightPct = 66f,
                maxValue = 14000f, accentColorHex = 0xFFFF3B28L, metallicBezel = true,
            ),
            CustomCanvasLayer(
                id = "da_speed", name = "Analog Hız", type = CustomLayerType.ANALOG_DIAL,
                binding = CustomTelemetryBinding.SPEED, xPct = 76f, yPct = 50f, widthPct = 38f, heightPct = 66f,
                maxValue = 300f, accentColorHex = 0xFF00D4FFL, metallicBezel = true, redlineRatio = 0.95f,
            ),
            CustomCanvasLayer(
                id = "da_gear", name = "Orta Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 50f, yPct = 36f, widthPct = 14f, heightPct = 26f,
                accentColorHex = 0xFFFFB020L,
            ),
            CustomCanvasLayer(
                id = "da_fuel", name = "Yakıt & Isı", type = CustomLayerType.FUEL_TEMP_LADDER,
                binding = CustomTelemetryBinding.FUEL_LEVEL, xPct = 50f, yPct = 72f, widthPct = 18f, heightPct = 32f,
                accentColorHex = 0xFF16E07BL,
            ),
        ) to emptyList()

        CustomLayerBlueprintId.CYBER_TELEMETRY -> listOf(
            CustomCanvasLayer(
                id = "cy_panel", name = "HUD Çerçeve", type = CustomLayerType.SHAPE_PANEL,
                binding = CustomTelemetryBinding.STATIC_TEXT, xPct = 50f, yPct = 52f, widthPct = 94f, heightPct = 86f,
                borderColorHex = 0xFF00E5FFL, bgColorHex = 0xFF070D17L, cornerCutDp = 12f,
            ),
            CustomCanvasLayer(
                id = "cy_rpm", name = "Neon Devir Barı", type = CustomLayerType.BAR_GAUGE,
                binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 18f, widthPct = 86f, heightPct = 11f,
                accentColorHex = 0xFF00E5FFL, primaryColorHex = 0xFFFF2D78L, segmentCount = 48,
            ),
            CustomCanvasLayer(
                id = "cy_gg", name = "G-G Tutunma", type = CustomLayerType.G_FORCE_METER,
                binding = CustomTelemetryBinding.G_LATERAL, xPct = 18f, yPct = 56f, widthPct = 20f, heightPct = 34f,
                accentColorHex = 0xFF00E5FFL,
            ),
            CustomCanvasLayer(
                id = "cy_speed", name = "Dijital Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = 48f, yPct = 48f, widthPct = 30f, heightPct = 30f,
                primaryColorHex = 0xFF00E5FFL, unitText = "KM/H", italicText = true,
            ),
            CustomCanvasLayer(
                id = "cy_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 48f, yPct = 77f, widthPct = 14f, heightPct = 20f,
                accentColorHex = 0xFFFF2D78L,
            ),
            CustomCanvasLayer(
                id = "cy_lean", name = "Yatış Açısı", type = CustomLayerType.LEAN_SILHOUETTE,
                binding = CustomTelemetryBinding.LEAN_ANGLE, xPct = 80f, yPct = 56f, widthPct = 22f, heightPct = 36f,
                accentColorHex = 0xFFFF2D78L,
            ),
        ) to emptyList()

        CustomLayerBlueprintId.MINIMALIST_PURE -> listOf(
            CustomCanvasLayer(
                id = "mn_arc", name = "İnce Yay Devir", type = CustomLayerType.ARC_GAUGE,
                binding = CustomTelemetryBinding.RPM, xPct = 50f, yPct = 50f, widthPct = 44f, heightPct = 76f,
                startAngleDeg = 140f, sweepAngleDeg = 260f, accentColorHex = 0xFF16E07BL, segmentCount = 32,
            ),
            CustomCanvasLayer(
                id = "mn_speed", name = "Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = 50f, yPct = 44f, widthPct = 28f, heightPct = 26f,
                unitText = "KM/H",
            ),
            CustomCanvasLayer(
                id = "mn_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 50f, yPct = 72f, widthPct = 12f, heightPct = 18f,
                accentColorHex = 0xFFF4F7FAL,
            ),
        ) to emptyList()

        CustomLayerBlueprintId.ADVENTURE_RADAR -> listOf(
            CustomCanvasLayer(
                id = "ad_dial", name = "Devir Saati", type = CustomLayerType.ANALOG_DIAL,
                binding = CustomTelemetryBinding.RPM, xPct = 25f, yPct = 52f, widthPct = 38f, heightPct = 66f,
                maxValue = 11000f, accentColorHex = 0xFFFF6600L, metallicBezel = true,
            ),
            CustomCanvasLayer(
                id = "ad_speed", name = "Hız", type = CustomLayerType.DIGITAL_READOUT,
                binding = CustomTelemetryBinding.SPEED, xPct = 25f, yPct = 50f, widthPct = 20f, heightPct = 20f,
                unitText = "KM/H",
            ),
            CustomCanvasLayer(
                id = "ad_gear", name = "Vites", type = CustomLayerType.GEAR_POD,
                binding = CustomTelemetryBinding.GEAR, xPct = 51f, yPct = 34f, widthPct = 12f, heightPct = 22f,
                accentColorHex = 0xFFFF6600L,
            ),
            CustomCanvasLayer(
                id = "ad_fuel", name = "Yakıt/Isı", type = CustomLayerType.FUEL_TEMP_LADDER,
                binding = CustomTelemetryBinding.FUEL_LEVEL, xPct = 51f, yPct = 68f, widthPct = 14f, heightPct = 32f,
                accentColorHex = 0xFFFFB020L,
            ),
            CustomCanvasLayer(
                id = "ad_radar", name = "ACC Radar", type = CustomLayerType.RADAR_PANEL,
                binding = CustomTelemetryBinding.GPS_SATS, xPct = 79f, yPct = 52f, widthPct = 34f, heightPct = 64f,
                accentColorHex = 0xFF38BDF8L,
            ),
        ) to emptyList()
    }
}
