package com.oemcluster.pro.catalog

/**
 * CUSTOM galerisinin hazır tasarım kütüphanesi.
 *
 * Atölye 31 bölüm ve 32 bileşenle sınırsız bir uzay açıyor; boş bir tuvalden
 * başlamak ise çoğu kullanıcı için ilk engel. Burada her form için üç ayrı
 * karakter (pist, tur, retrospektif) ve dört amiral gemisi tasarım var:
 * 8 eski örnek + 40 yeni tasarım = 48 hazır CUSTOM kadran (6×).
 *
 * Tasarımlar yalnızca veridir: renderer'a yeni bir dal eklemez, mevcut 12 formu
 * ve 32 bileşeni kullanır. Böylece galeri büyürken çizim sözleşmesi değişmez.
 *
 * Paletler [CustomGaugePalettes] içinden adla çözülür. Renk tablosunun tek
 * kaynağı orasıdır; bu dosya hex taşımaz, böylece palet düzeltmesi bütün hazır
 * tasarımlara aynı anda yansır.
 *
 * Hazır tasarımlar yerinde düzenlenmez: galeride "KOPYALA" ile
 * [forkForEditing] üzerinden kullanıcı kaydına çoğaltılır. Bu, `isBuiltIn`
 * kayıtlarının silinemez/immutable sözleşmesini korur.
 */
object CustomGaugeDesignLibrary {

    /**
     * Tasarımın karakteri. Her ruh hâli tipografi, doku, LED ve geometri
     * eksenlerinin tutarlı bir başlangıç setini taşır; tek tek tasarımlar
     * yalnızca farklılaşması gereken eksenleri ezer.
     */
    private enum class Mood { TRACK, TOURING, RETRO }

    private data class MoodStyle(
        val typography: CustomGaugeTypography,
        val widgets: List<CustomGaugeWidget>,
        val backdrop: CustomGaugeBackdrop,
        val bezel: CustomGaugeBezel,
        val tickStyle: CustomGaugeTickStyle,
        val trackStyle: CustomGaugeTrackStyle,
        val needleStyle: CustomGaugeNeedleStyle,
        val redlineStyle: CustomGaugeRedlineStyle,
        val numberStyle: CustomGaugeNumberStyle,
        val ledShape: CustomGaugeShiftLedShape,
        val ledCount: Int,
        val ledStart: Int,
        val gearPod: CustomGaugeGearPod,
        val dockStyle: CustomGaugeDockStyle,
        val dockColumns: Int,
        val glow: Int,
        val fontScale: Int,
        val detail: CustomGaugeDetail,
        val sweep: Int,
        val rotation: Int,
        val tickStep: Int,
        val needleCap: CustomGaugeNeedleCap,
        val needleWidth: Int,
        val trackThickness: Int,
        val accentTickEvery: Int,
        val backdropOpacity: Int,
        val edgeGlow: Int,
        val panelEdge: CustomGaugePanelEdge,
        val unitStyle: CustomGaugeUnitStyle,
        val ledBrightness: Int,
        val ledSpacing: Int,
        val dockDivider: CustomGaugeDockDivider,
        val dockCorner: Int,
        val showEmblem: Boolean,
        val showClock: Boolean,
        val showHeaderMeta: Boolean,
        val showSpeedUnit: Boolean,
        val showScaleNumbers: Boolean,
        val showPeakMarker: Boolean
    )

    private val TRACK_WIDGETS: List<CustomGaugeWidget> = listOf(
        CustomGaugeWidget.SPEED,
        CustomGaugeWidget.GEAR,
        CustomGaugeWidget.RPM_DIGITAL,
        CustomGaugeWidget.SHIFT_LEDS,
        CustomGaugeWidget.PEAK_RPM,
        CustomGaugeWidget.PEAK_SPEED,
        CustomGaugeWidget.POWER_HP,
        CustomGaugeWidget.TORQUE_NM,
        CustomGaugeWidget.ACCEL_G,
        CustomGaugeWidget.SHIFT_HINT,
        CustomGaugeWidget.BEST_0_100,
        CustomGaugeWidget.AVG_SPEED
    )

    private val TOURING_WIDGETS: List<CustomGaugeWidget> = listOf(
        CustomGaugeWidget.SPEED,
        CustomGaugeWidget.GEAR,
        CustomGaugeWidget.RPM_DIGITAL,
        CustomGaugeWidget.SHIFT_LEDS,
        CustomGaugeWidget.FUEL,
        CustomGaugeWidget.TEMP,
        CustomGaugeWidget.RANGE,
        CustomGaugeWidget.ODO,
        CustomGaugeWidget.TRIP,
        CustomGaugeWidget.CLOCK,
        CustomGaugeWidget.VOLTAGE,
        CustomGaugeWidget.GPS_ACCURACY,
        CustomGaugeWidget.SATELLITES,
        CustomGaugeWidget.HEADING
    )

    private val RETRO_WIDGETS: List<CustomGaugeWidget> = listOf(
        CustomGaugeWidget.SPEED,
        CustomGaugeWidget.GEAR,
        CustomGaugeWidget.RPM_DIGITAL,
        CustomGaugeWidget.SHIFT_LEDS,
        CustomGaugeWidget.FUEL,
        CustomGaugeWidget.TEMP,
        CustomGaugeWidget.ODO,
        CustomGaugeWidget.CLOCK,
        CustomGaugeWidget.VOLTAGE,
        CustomGaugeWidget.RIDE_TIME
    )

    private val TRACK_DETAIL = CustomGaugeDetail(
        valueFont = CustomGaugeFontFamily.CONDENSED,
        labelFont = CustomGaugeFontFamily.CONDENSED_LIGHT,
        majorTickEveryRpm = 1000,
        tickScalePercent = 115,
        scaleNumberRadiusPercent = 104,
        needleLengthPercent = 96,
        capSizePercent = 90,
        bezelWidthPercent = 110,
        headerScalePercent = 96,
        dockHeightPercent = 92,
        dockGapPercent = 90,
        ledHeightPercent = 105,
        ledUnlitOpacityPercent = 12,
        ledOrder = CustomGaugeLedOrder.CENTER_OUT,
        ledBlinkAtLimit = true,
        saturationPercent = 112,
        brightnessPercent = 104
    )

    private val TOURING_DETAIL = CustomGaugeDetail(
        valueFont = CustomGaugeFontFamily.SANS_MEDIUM,
        labelFont = CustomGaugeFontFamily.SANS_LIGHT,
        tickScalePercent = 100,
        scaleNumberRadiusPercent = 100,
        needleLengthPercent = 100,
        capSizePercent = 110,
        bezelWidthPercent = 100,
        headerScalePercent = 104,
        dockHeightPercent = 108,
        dockGapPercent = 120,
        ledHeightPercent = 100,
        ledUnlitOpacityPercent = 18,
        ledOrder = CustomGaugeLedOrder.LEFT_TO_RIGHT,
        ledBlinkAtLimit = false,
        saturationPercent = 100,
        brightnessPercent = 100
    )

    private val RETRO_DETAIL = CustomGaugeDetail(
        valueFont = CustomGaugeFontFamily.SERIF,
        labelFont = CustomGaugeFontFamily.SERIF_LIGHT,
        tickScalePercent = 90,
        scaleNumberRadiusPercent = 96,
        needleLengthPercent = 106,
        capSizePercent = 140,
        bezelWidthPercent = 120,
        headerScalePercent = 110,
        dockHeightPercent = 96,
        dockGapPercent = 140,
        ledHeightPercent = 90,
        ledUnlitOpacityPercent = 22,
        ledOrder = CustomGaugeLedOrder.EDGES_IN,
        ledBlinkAtLimit = false,
        saturationPercent = 96,
        brightnessPercent = 98
    )

    private fun styleFor(mood: Mood): MoodStyle = when (mood) {
        Mood.TRACK -> MoodStyle(
            typography = CustomGaugeTypography.RACING,
            widgets = TRACK_WIDGETS,
            backdrop = CustomGaugeBackdrop.GRID_MESH,
            bezel = CustomGaugeBezel.CORNER_BRACKETS,
            tickStyle = CustomGaugeTickStyle.CHEVRON,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            redlineStyle = CustomGaugeRedlineStyle.GLOW,
            numberStyle = CustomGaugeNumberStyle.GLOW,
            ledShape = CustomGaugeShiftLedShape.CHEVRON,
            ledCount = 15,
            ledStart = 62,
            gearPod = CustomGaugeGearPod.HEX,
            dockStyle = CustomGaugeDockStyle.FLAT,
            dockColumns = 0,
            glow = 72,
            fontScale = 104,
            detail = TRACK_DETAIL,
            sweep = 0,
            rotation = 0,
            tickStep = 1000,
            needleCap = CustomGaugeNeedleCap.DOT,
            needleWidth = 90,
            trackThickness = 120,
            accentTickEvery = 2,
            backdropOpacity = 100,
            edgeGlow = 30,
            panelEdge = CustomGaugePanelEdge.CORNERS,
            unitStyle = CustomGaugeUnitStyle.SLASH,
            ledBrightness = 115,
            ledSpacing = 80,
            dockDivider = CustomGaugeDockDivider.GRADIENT,
            dockCorner = 40,
            showEmblem = false,
            showClock = true,
            showHeaderMeta = false,
            showSpeedUnit = true,
            showScaleNumbers = true,
            showPeakMarker = true
        )

        Mood.TOURING -> MoodStyle(
            typography = CustomGaugeTypography.TECH,
            widgets = TOURING_WIDGETS,
            backdrop = CustomGaugeBackdrop.BRUSHED_METAL,
            bezel = CustomGaugeBezel.THIN_LINE,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.SOLID,
            numberStyle = CustomGaugeNumberStyle.SOLID,
            ledShape = CustomGaugeShiftLedShape.ROUND,
            ledCount = 11,
            ledStart = 66,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.PILL,
            dockColumns = 0,
            glow = 40,
            fontScale = 100,
            detail = TOURING_DETAIL,
            sweep = 0,
            rotation = 0,
            tickStep = 0,
            needleCap = CustomGaugeNeedleCap.RING,
            needleWidth = 110,
            trackThickness = 100,
            accentTickEvery = 0,
            backdropOpacity = 90,
            edgeGlow = 0,
            panelEdge = CustomGaugePanelEdge.TOP,
            unitStyle = CustomGaugeUnitStyle.LETTERS,
            ledBrightness = 100,
            ledSpacing = 100,
            dockDivider = CustomGaugeDockDivider.LINE,
            dockCorner = 110,
            showEmblem = true,
            showClock = true,
            showHeaderMeta = true,
            showSpeedUnit = true,
            showScaleNumbers = true,
            showPeakMarker = true
        )

        Mood.RETRO -> MoodStyle(
            typography = CustomGaugeTypography.CLASSIC,
            widgets = RETRO_WIDGETS,
            backdrop = CustomGaugeBackdrop.VIGNETTE,
            bezel = CustomGaugeBezel.DOUBLE_LINE,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            trackStyle = CustomGaugeTrackStyle.DOTTED,
            needleStyle = CustomGaugeNeedleStyle.WEDGE,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            numberStyle = CustomGaugeNumberStyle.OUTLINE,
            ledShape = CustomGaugeShiftLedShape.ROUND,
            ledCount = 9,
            ledStart = 70,
            gearPod = CustomGaugeGearPod.SHIELD,
            dockStyle = CustomGaugeDockStyle.UNDERLINE,
            dockColumns = 0,
            glow = 30,
            fontScale = 96,
            detail = RETRO_DETAIL,
            sweep = 240,
            rotation = 0,
            tickStep = 0,
            needleCap = CustomGaugeNeedleCap.HEX,
            needleWidth = 120,
            trackThickness = 90,
            accentTickEvery = 0,
            backdropOpacity = 100,
            edgeGlow = 0,
            panelEdge = CustomGaugePanelEdge.NONE,
            unitStyle = CustomGaugeUnitStyle.PAREN,
            ledBrightness = 90,
            ledSpacing = 120,
            dockDivider = CustomGaugeDockDivider.DOT,
            dockCorner = 160,
            showEmblem = true,
            showClock = true,
            showHeaderMeta = true,
            showSpeedUnit = true,
            showScaleNumbers = true,
            showPeakMarker = false
        )
    }

    /**
     * Tek bir hazır tasarım üretir. Ruh hâli varsayılanları [styleFor]'dan gelir;
     * çağıran yalnızca o tasarımı farklılaştıran eksenleri adlandırır.
     */
    private fun design(
        id: String,
        name: String,
        form: CustomGaugeForm,
        paletteName: String,
        mood: Mood,
        maxRpm: Double,
        redlineRpm: Double,
        style: MoodStyle = styleFor(mood),
        typography: CustomGaugeTypography = style.typography,
        widgets: List<CustomGaugeWidget> = style.widgets,
        backdrop: CustomGaugeBackdrop = style.backdrop,
        bezel: CustomGaugeBezel = style.bezel,
        tickStyle: CustomGaugeTickStyle = style.tickStyle,
        trackStyle: CustomGaugeTrackStyle = style.trackStyle,
        needleStyle: CustomGaugeNeedleStyle = style.needleStyle,
        redlineStyle: CustomGaugeRedlineStyle = style.redlineStyle,
        numberStyle: CustomGaugeNumberStyle = style.numberStyle,
        ledShape: CustomGaugeShiftLedShape = style.ledShape,
        ledCount: Int = style.ledCount,
        ledStart: Int = style.ledStart,
        gearPod: CustomGaugeGearPod = style.gearPod,
        dockStyle: CustomGaugeDockStyle = style.dockStyle,
        dockColumns: Int = style.dockColumns,
        glow: Int = style.glow,
        fontScale: Int = style.fontScale,
        detail: CustomGaugeDetail = style.detail,
        sweep: Int = style.sweep,
        rotation: Int = style.rotation,
        tickStep: Int = style.tickStep,
        needleCap: CustomGaugeNeedleCap = style.needleCap,
        needleWidth: Int = style.needleWidth,
        trackThickness: Int = style.trackThickness,
        accentTickEvery: Int = style.accentTickEvery,
        backdropOpacity: Int = style.backdropOpacity,
        edgeGlow: Int = style.edgeGlow,
        panelEdge: CustomGaugePanelEdge = style.panelEdge,
        unitStyle: CustomGaugeUnitStyle = style.unitStyle,
        ledBrightness: Int = style.ledBrightness,
        ledSpacing: Int = style.ledSpacing,
        dockDivider: CustomGaugeDockDivider = style.dockDivider,
        dockCorner: Int = style.dockCorner,
        showEmblem: Boolean = style.showEmblem,
        showClock: Boolean = style.showClock,
        showHeaderMeta: Boolean = style.showHeaderMeta,
        showSpeedUnit: Boolean = style.showSpeedUnit,
        showScaleNumbers: Boolean = style.showScaleNumbers,
        showPeakMarker: Boolean = style.showPeakMarker
    ): CustomGaugeConfig {
        val palette = CustomGaugePalettes.byName(paletteName)
        return CustomGaugeConfig(
            id = id,
            name = name,
            form = form,
            typography = typography,
            dayBgColorHex = palette.dayBgColorHex,
            dayPrimaryColorHex = palette.dayPrimaryColorHex,
            nightBgColorHex = palette.nightBgColorHex,
            nightPrimaryColorHex = palette.nightPrimaryColorHex,
            accentColorHex = palette.accentColorHex,
            secondaryColorHex = palette.secondaryColorHex,
            tertiaryColorHex = palette.tertiaryColorHex,
            gaugeMaxRpm = maxRpm,
            gaugeRedlineRpm = redlineRpm,
            widgets = widgets,
            backdrop = backdrop,
            bezel = bezel,
            tickStyle = tickStyle,
            trackStyle = trackStyle,
            needleStyle = needleStyle,
            redlineStyle = redlineStyle,
            numberStyle = numberStyle,
            shiftLedShape = ledShape,
            shiftLedCount = ledCount,
            shiftLedStartPercent = ledStart,
            gearPod = gearPod,
            dockStyle = dockStyle,
            dockColumns = dockColumns,
            glowPercent = glow,
            fontScalePercent = fontScale,
            dialSweepDeg = sweep,
            dialRotationDeg = rotation,
            tickLabelStepRpm = tickStep,
            needleCap = needleCap,
            needleWidthPercent = needleWidth,
            trackThicknessPercent = trackThickness,
            accentTickEvery = accentTickEvery,
            backdropOpacityPercent = backdropOpacity,
            edgeGlowPercent = edgeGlow,
            panelEdge = panelEdge,
            unitStyle = unitStyle,
            ledBrightnessPercent = ledBrightness,
            shiftLedSpacingPercent = ledSpacing,
            dockDivider = dockDivider,
            dockCornerPercent = dockCorner,
            showEmblem = showEmblem,
            showClock = showClock,
            showHeaderMeta = showHeaderMeta,
            showSpeedUnit = showSpeedUnit,
            showScaleNumbers = showScaleNumbers,
            showPeakMarker = showPeakMarker,
            detail = detail,
            isBuiltIn = true
        )
    }

    /**
     * 12 formun her biri için üç karakter + dört amiral gemisi.
     *
     * Sıra sabittir ve yalnızca sona eklenir: `builtInSpecs` model numaraları bu
     * sıradan türetilir, kayıtlı seçim ise `skinId` ile çözülür.
     */
    val designs: List<CustomGaugeConfig> = listOf(
        // --- ARC_LEFT ---------------------------------------------------------
        design(
            "builtin_lib_vesper_arc", "VESPER ARC", CustomGaugeForm.ARC_LEFT, "Violet Volt",
            Mood.TRACK, 14000.0, 12200.0,
            backdrop = CustomGaugeBackdrop.HEX_MESH,
            bezel = CustomGaugeBezel.TICK_RING,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            ledShape = CustomGaugeShiftLedShape.DIAMOND,
            ledCount = 13,
            ledStart = 64,
            dockStyle = CustomGaugeDockStyle.CHAMFER,
            sweep = 280,
            rotation = -4,
            detail = TRACK_DETAIL.copy(hueShiftDeg = -12, saturationPercent = 120),
            widgets = TRACK_WIDGETS + listOf(CustomGaugeWidget.LEAN, CustomGaugeWidget.PEAK_LEAN)
        ),
        design(
            "builtin_lib_dune_runner", "DUNE RUNNER", CustomGaugeForm.ARC_LEFT, "Desert Sand",
            Mood.TOURING, 11500.0, 9800.0,
            backdrop = CustomGaugeBackdrop.DOT_GRID,
            bezel = CustomGaugeBezel.CHROME,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            numberStyle = CustomGaugeNumberStyle.OUTLINE,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledStart = 68,
            gearPod = CustomGaugeGearPod.SHIELD,
            dockStyle = CustomGaugeDockStyle.UNDERLINE
        ),
        design(
            "builtin_lib_copperhead", "COPPERHEAD", CustomGaugeForm.ARC_LEFT, "Copper Rust",
            Mood.RETRO, 11000.0, 9200.0,
            backdrop = CustomGaugeBackdrop.DIAGONAL_STRIPES,
            bezel = CustomGaugeBezel.CHROME,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            ledCount = 9,
            ledStart = 72,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.UNDERLINE,
            detail = RETRO_DETAIL.copy(brightnessPercent = 104)
        ),

        // --- ARC_RIGHT --------------------------------------------------------
        design(
            "builtin_lib_ion_storm", "ION STORM", CustomGaugeForm.ARC_RIGHT, "Ice Blue",
            Mood.TRACK, 15000.0, 13000.0,
            backdrop = CustomGaugeBackdrop.SCANLINES,
            bezel = CustomGaugeBezel.THIN_LINE,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            ledShape = CustomGaugeShiftLedShape.BAR,
            ledCount = 19,
            ledStart = 58,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.GHOST,
            sweep = 300,
            rotation = 6,
            detail = TRACK_DETAIL.copy(saturationPercent = 118)
        ),
        design(
            "builtin_lib_gran_turismo", "GRAN TURISMO", CustomGaugeForm.ARC_RIGHT, "Steel Graphite",
            Mood.TOURING, 12500.0, 10500.0,
            bezel = CustomGaugeBezel.DOUBLE_LINE,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            detail = TOURING_DETAIL.copy(headerScalePercent = 110)
        ),
        design(
            "builtin_lib_ivory_crono", "IVORY CRONO", CustomGaugeForm.ARC_RIGHT, "Ivory Classic",
            Mood.RETRO, 10000.0, 8400.0,
            backdrop = CustomGaugeBackdrop.SOLID,
            bezel = CustomGaugeBezel.THIN_LINE,
            tickStyle = CustomGaugeTickStyle.MINIMAL,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledCount = 7,
            ledStart = 74,
            gearPod = CustomGaugeGearPod.NONE,
            dockStyle = CustomGaugeDockStyle.FLAT,
            detail = RETRO_DETAIL.copy(dockGapPercent = 160)
        ),

        // --- BAR_TOP ----------------------------------------------------------
        design(
            "builtin_lib_apex_ladder", "APEX LADDER", CustomGaugeForm.BAR_TOP, "Crimson Race",
            Mood.TRACK, 14500.0, 12600.0,
            trackStyle = CustomGaugeTrackStyle.BLOCK,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            ledShape = CustomGaugeShiftLedShape.CHEVRON,
            ledCount = 17,
            ledStart = 60
        ),
        design(
            "builtin_lib_north_cape", "NORTH CAPE", CustomGaugeForm.BAR_TOP, "Arctic Pearl",
            Mood.TOURING, 12000.0, 10200.0,
            backdrop = CustomGaugeBackdrop.DOT_GRID,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledStart = 70,
            dockStyle = CustomGaugeDockStyle.CHAMFER
        ),
        design(
            "builtin_lib_brass_strip", "BRASS STRIP", CustomGaugeForm.BAR_TOP, "Midnight Gold",
            Mood.RETRO, 10500.0, 8800.0,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.BLOCK,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledStart = 72,
            detail = RETRO_DETAIL.copy(bezelWidthPercent = 130)
        ),

        // --- BAR_BOTTOM -------------------------------------------------------
        design(
            "builtin_lib_neon_trench", "NEON TRENCH", CustomGaugeForm.BAR_BOTTOM, "Cyber Lime",
            Mood.TRACK, 15500.0, 13400.0,
            backdrop = CustomGaugeBackdrop.SCANLINES,
            bezel = CustomGaugeBezel.PIXEL_BORDER,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.BAR,
            ledCount = 19,
            ledStart = 56,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.GHOST,
            detail = TRACK_DETAIL.copy(hueShiftDeg = 8)
        ),
        design(
            "builtin_lib_harbor_line", "HARBOR LINE", CustomGaugeForm.BAR_BOTTOM, "Ocean Depth",
            Mood.TOURING, 12000.0, 10000.0,
            backdrop = CustomGaugeBackdrop.GRID_MESH,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledCount = 13,
            ledStart = 64,
            widgets = TOURING_WIDGETS + CustomGaugeWidget.FUEL_BAR
        ),
        design(
            "builtin_lib_sandstone", "SANDSTONE", CustomGaugeForm.BAR_BOTTOM, "Desert Sand",
            Mood.RETRO, 10000.0, 8500.0,
            backdrop = CustomGaugeBackdrop.DOT_GRID,
            bezel = CustomGaugeBezel.TICK_RING,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledStart = 70,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.FLAT,
            detail = RETRO_DETAIL.copy(ledHeightPercent = 100)
        ),

        // --- VERTICAL_LEFT ----------------------------------------------------
        design(
            "builtin_lib_tach_tower", "TACH TOWER", CustomGaugeForm.VERTICAL_LEFT, "Solar Flare",
            Mood.TRACK, 14000.0, 12100.0,
            backdrop = CustomGaugeBackdrop.DIAGONAL_STRIPES,
            bezel = CustomGaugeBezel.HEX_FRAME,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            ledStart = 60,
            dockStyle = CustomGaugeDockStyle.CHAMFER,
            trackThickness = 130
        ),
        design(
            "builtin_lib_cargo_left", "CARGO LEFT", CustomGaugeForm.VERTICAL_LEFT, "Steel Graphite",
            Mood.TOURING, 11500.0, 9800.0,
            bezel = CustomGaugeBezel.DOUBLE_LINE,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.UNDERLINE,
            widgets = TOURING_WIDGETS + CustomGaugeWidget.TRIP_B
        ),
        design(
            "builtin_lib_clockwork", "CLOCKWORK", CustomGaugeForm.VERTICAL_LEFT, "Copper Rust",
            Mood.RETRO, 10000.0, 8500.0,
            bezel = CustomGaugeBezel.CHROME,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            ledCount = 7,
            ledStart = 72,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.PILL,
            detail = RETRO_DETAIL.copy(capSizePercent = 170)
        ),

        // --- VERTICAL_RIGHT ---------------------------------------------------
        design(
            "builtin_lib_vertigo", "VERTIGO", CustomGaugeForm.VERTICAL_RIGHT, "Toxic Purple",
            Mood.TRACK, 15000.0, 13000.0,
            backdrop = CustomGaugeBackdrop.HEX_MESH,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            ledShape = CustomGaugeShiftLedShape.DIAMOND,
            ledCount = 13,
            ledStart = 58,
            dockStyle = CustomGaugeDockStyle.GHOST,
            detail = TRACK_DETAIL.copy(hueShiftDeg = 14, saturationPercent = 124)
        ),
        design(
            "builtin_lib_waypoint", "WAYPOINT", CustomGaugeForm.VERTICAL_RIGHT, "Glacier Mint",
            Mood.TOURING, 12000.0, 10200.0,
            backdrop = CustomGaugeBackdrop.DOT_GRID,
            bezel = CustomGaugeBezel.TICK_RING,
            trackStyle = CustomGaugeTrackStyle.DOTTED,
            ledStart = 68,
            gearPod = CustomGaugeGearPod.SHIELD,
            dockStyle = CustomGaugeDockStyle.CHAMFER
        ),
        design(
            "builtin_lib_oak_brass", "OAK & BRASS", CustomGaugeForm.VERTICAL_RIGHT, "Ivory Classic",
            Mood.RETRO, 10500.0, 8800.0,
            backdrop = CustomGaugeBackdrop.SOLID,
            tickStyle = CustomGaugeTickStyle.MINIMAL,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledCount = 9,
            ledStart = 74,
            gearPod = CustomGaugeGearPod.NONE,
            detail = RETRO_DETAIL.copy(valueFont = CustomGaugeFontFamily.SERIF_LIGHT)
        ),

        // --- DUAL_VERTICAL ----------------------------------------------------
        design(
            "builtin_lib_twin_peaks", "TWIN PEAKS", CustomGaugeForm.DUAL_VERTICAL, "Crimson Race",
            Mood.TRACK, 14500.0, 12500.0,
            bezel = CustomGaugeBezel.HEX_FRAME,
            trackStyle = CustomGaugeTrackStyle.BLOCK,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            ledCount = 17,
            ledStart = 60,
            accentTickEvery = 3
        ),
        design(
            "builtin_lib_balance", "BALANCE", CustomGaugeForm.DUAL_VERTICAL, "Monochrome",
            Mood.TOURING, 12000.0, 10000.0,
            numberStyle = CustomGaugeNumberStyle.OUTLINE,
            detail = TOURING_DETAIL.copy(brightnessPercent = 102)
        ),
        design(
            "builtin_lib_dual_tone", "DUAL TONE", CustomGaugeForm.DUAL_VERTICAL, "Copper Rust",
            Mood.RETRO, 10000.0, 8500.0,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            ledStart = 70,
            detail = RETRO_DETAIL.copy(hueShiftDeg = -8)
        ),

        // --- RING_LEFT --------------------------------------------------------
        design(
            "builtin_lib_halo_left", "HALO LEFT", CustomGaugeForm.RING_LEFT, "Neon Cyan",
            Mood.TRACK, 15000.0, 13000.0,
            backdrop = CustomGaugeBackdrop.SCANLINES,
            bezel = CustomGaugeBezel.TICK_RING,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            ledShape = CustomGaugeShiftLedShape.DIAMOND,
            ledStart = 58,
            dockStyle = CustomGaugeDockStyle.GHOST,
            sweep = 300,
            rotation = -6,
            detail = TRACK_DETAIL.copy(ledOrder = CustomGaugeLedOrder.EDGES_IN)
        ),
        design(
            "builtin_lib_orbit_left", "ORBIT LEFT", CustomGaugeForm.RING_LEFT, "Ocean Depth",
            Mood.TOURING, 12500.0, 10500.0,
            backdrop = CustomGaugeBackdrop.GRADIENT,
            ledStart = 68,
            sweep = 280
        ),
        design(
            "builtin_lib_vinyl_left", "VINYL LEFT", CustomGaugeForm.RING_LEFT, "Ivory Classic",
            Mood.RETRO, 10500.0, 8800.0,
            backdrop = CustomGaugeBackdrop.SOLID,
            bezel = CustomGaugeBezel.CHROME,
            tickStyle = CustomGaugeTickStyle.MINIMAL,
            trackStyle = CustomGaugeTrackStyle.DOTTED,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledStart = 72,
            gearPod = CustomGaugeGearPod.NONE,
            dockStyle = CustomGaugeDockStyle.FLAT,
            sweep = 260,
            detail = RETRO_DETAIL.copy(tickScalePercent = 80)
        ),

        // --- RING_RIGHT -------------------------------------------------------
        design(
            "builtin_lib_halo_right", "HALO RIGHT", CustomGaugeForm.RING_RIGHT, "Miami Vice",
            Mood.TRACK, 15500.0, 13400.0,
            bezel = CustomGaugeBezel.PIXEL_BORDER,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            ledShape = CustomGaugeShiftLedShape.BAR,
            ledCount = 19,
            ledStart = 56,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.GHOST,
            sweep = 300,
            rotation = 6,
            detail = TRACK_DETAIL.copy(hueShiftDeg = 10, saturationPercent = 126)
        ),
        design(
            "builtin_lib_orbit_right", "ORBIT RIGHT", CustomGaugeForm.RING_RIGHT, "Arctic Pearl",
            Mood.TOURING, 12000.0, 10000.0,
            backdrop = CustomGaugeBackdrop.DOT_GRID,
            bezel = CustomGaugeBezel.DOUBLE_LINE,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            ledStart = 66,
            dockStyle = CustomGaugeDockStyle.CHAMFER,
            sweep = 280
        ),
        design(
            "builtin_lib_vinyl_right", "VINYL RIGHT", CustomGaugeForm.RING_RIGHT, "Midnight Gold",
            Mood.RETRO, 10000.0, 8400.0,
            bezel = CustomGaugeBezel.CHROME,
            tickStyle = CustomGaugeTickStyle.MINIMAL,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledCount = 7,
            ledStart = 74,
            gearPod = CustomGaugeGearPod.NONE,
            sweep = 260,
            detail = RETRO_DETAIL.copy(capSizePercent = 180)
        ),

        // --- STAIRCASE --------------------------------------------------------
        design(
            "builtin_lib_step_runner", "STEP RUNNER", CustomGaugeForm.STAIRCASE, "Acid Rally",
            Mood.TRACK, 13000.0, 11200.0,
            backdrop = CustomGaugeBackdrop.DIAGONAL_STRIPES,
            trackStyle = CustomGaugeTrackStyle.BLOCK,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.CHEVRON,
            ledCount = 13,
            ledStart = 60,
            accentTickEvery = 1
        ),
        design(
            "builtin_lib_landing", "LANDING", CustomGaugeForm.STAIRCASE, "Steel Graphite",
            Mood.TOURING, 11500.0, 9800.0,
            backdrop = CustomGaugeBackdrop.GRID_MESH,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledStart = 68,
            widgets = TOURING_WIDGETS + CustomGaugeWidget.RIDE_TIME
        ),
        design(
            "builtin_lib_grand_steps", "GRAND STEPS", CustomGaugeForm.STAIRCASE, "Royal Indigo",
            Mood.RETRO, 10500.0, 8800.0,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledStart = 72,
            detail = RETRO_DETAIL.copy(headerScalePercent = 118)
        ),

        // --- SPLIT_COLUMNS ----------------------------------------------------
        design(
            "builtin_lib_split_flare", "SPLIT FLARE", CustomGaugeForm.SPLIT_COLUMNS, "Solar Flare",
            Mood.TRACK, 14500.0, 12600.0,
            backdrop = CustomGaugeBackdrop.SCANLINES,
            bezel = CustomGaugeBezel.HEX_FRAME,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            ledShape = CustomGaugeShiftLedShape.DIAMOND,
            ledStart = 58,
            dockStyle = CustomGaugeDockStyle.CHAMFER,
            detail = TRACK_DETAIL.copy(hueShiftDeg = -6)
        ),
        design(
            "builtin_lib_twin_column", "TWIN COLUMN", CustomGaugeForm.SPLIT_COLUMNS, "Ice Blue",
            Mood.TOURING, 12000.0, 10200.0,
            bezel = CustomGaugeBezel.TICK_RING,
            gearPod = CustomGaugeGearPod.SQUARE,
            widgets = TOURING_WIDGETS + CustomGaugeWidget.AVG_SPEED
        ),
        design(
            "builtin_lib_ledger", "LEDGER", CustomGaugeForm.SPLIT_COLUMNS, "Desert Sand",
            Mood.RETRO, 10000.0, 8500.0,
            backdrop = CustomGaugeBackdrop.DOT_GRID,
            bezel = CustomGaugeBezel.THIN_LINE,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledStart = 72,
            gearPod = CustomGaugeGearPod.ROUND,
            detail = RETRO_DETAIL.copy(dockHeightPercent = 104)
        ),

        // --- DOT_MATRIX -------------------------------------------------------
        design(
            "builtin_lib_pixel_rain", "PIXEL RAIN", CustomGaugeForm.DOT_MATRIX, "Acid Rally",
            Mood.TRACK, 15000.0, 13000.0,
            bezel = CustomGaugeBezel.PIXEL_BORDER,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.BAR,
            ledCount = 19,
            ledStart = 56,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.GHOST,
            detail = TRACK_DETAIL.copy(
                valueFont = CustomGaugeFontFamily.MONO_BOLD,
                labelFont = CustomGaugeFontFamily.MONO
            )
        ),
        design(
            "builtin_lib_terminal", "TERMINAL", CustomGaugeForm.DOT_MATRIX, "Monochrome",
            Mood.TOURING, 12500.0, 10500.0,
            backdrop = CustomGaugeBackdrop.SCANLINES,
            bezel = CustomGaugeBezel.PIXEL_BORDER,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.BAR,
            ledCount = 15,
            ledStart = 62,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.GHOST,
            detail = TOURING_DETAIL.copy(
                valueFont = CustomGaugeFontFamily.MONO,
                labelFont = CustomGaugeFontFamily.MONO
            )
        ),
        design(
            "builtin_lib_retro_dot", "RETRO DOT", CustomGaugeForm.DOT_MATRIX, "Carbon Amber",
            Mood.RETRO, 11000.0, 9200.0,
            bezel = CustomGaugeBezel.TICK_RING,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            ledStart = 70,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.FLAT,
            detail = RETRO_DETAIL.copy(
                valueFont = CustomGaugeFontFamily.MONO,
                labelFont = CustomGaugeFontFamily.SERIF_LIGHT
            )
        ),

        // --- Amiral gemileri ---------------------------------------------------
        design(
            "builtin_lib_aurora_dash", "AURORA DASH", CustomGaugeForm.DUAL_VERTICAL, "Glacier Mint",
            Mood.TRACK, 14000.0, 12000.0,
            backdrop = CustomGaugeBackdrop.GRADIENT,
            bezel = CustomGaugeBezel.CHROME,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            ledShape = CustomGaugeShiftLedShape.DIAMOND,
            ledStart = 60,
            dockStyle = CustomGaugeDockStyle.PILL,
            dockColumns = 6,
            glow = 88,
            fontScale = 108,
            sweep = 300,
            detail = TRACK_DETAIL.copy(hueShiftDeg = -20, saturationPercent = 116),
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.RANGE,
                CustomGaugeWidget.ODO,
                CustomGaugeWidget.TRIP,
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.VOLTAGE,
                CustomGaugeWidget.LEAN,
                CustomGaugeWidget.GPS_ACCURACY,
                CustomGaugeWidget.SATELLITES,
                CustomGaugeWidget.HEADING,
                CustomGaugeWidget.PEAK_RPM,
                CustomGaugeWidget.PEAK_SPEED,
                CustomGaugeWidget.POWER_HP
            )
        ),
        design(
            "builtin_lib_night_shift", "NIGHT SHIFT", CustomGaugeForm.DUAL_VERTICAL, "Midnight Gold",
            Mood.TOURING, 12000.0, 10000.0,
            backdrop = CustomGaugeBackdrop.SCANLINES,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            numberStyle = CustomGaugeNumberStyle.OUTLINE,
            ledCount = 9,
            ledStart = 70,
            dockStyle = CustomGaugeDockStyle.GHOST,
            glow = 18,
            fontScale = 96,
            detail = TOURING_DETAIL.copy(ledUnlitOpacityPercent = 8, brightnessPercent = 92),
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.VOLTAGE
            )
        ),
        design(
            "builtin_lib_mono_minimal", "MONO MINIMAL", CustomGaugeForm.RING_RIGHT, "Monochrome",
            Mood.TOURING, 12000.0, 10000.0,
            backdrop = CustomGaugeBackdrop.SOLID,
            tickStyle = CustomGaugeTickStyle.MINIMAL,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.DASHED,
            numberStyle = CustomGaugeNumberStyle.OUTLINE,
            ledShape = CustomGaugeShiftLedShape.BAR,
            ledCount = 7,
            ledStart = 74,
            gearPod = CustomGaugeGearPod.NONE,
            dockStyle = CustomGaugeDockStyle.GHOST,
            glow = 0,
            fontScale = 92,
            detail = TOURING_DETAIL.copy(dockHeightPercent = 90, dockGapPercent = 100),
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.CLOCK
            )
        ),
        design(
            "builtin_lib_circuit_board", "CIRCUIT BOARD", CustomGaugeForm.DOT_MATRIX, "Matrix Green",
            Mood.TRACK, 15500.0, 13400.0,
            bezel = CustomGaugeBezel.PIXEL_BORDER,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            ledShape = CustomGaugeShiftLedShape.SQUARE,
            ledCount = 19,
            ledStart = 56,
            gearPod = CustomGaugeGearPod.HEX,
            dockStyle = CustomGaugeDockStyle.GHOST,
            glow = 80,
            fontScale = 100,
            detail = TRACK_DETAIL.copy(
                valueFont = CustomGaugeFontFamily.MONO_BOLD,
                labelFont = CustomGaugeFontFamily.MONO,
                saturationPercent = 120,
                brightnessPercent = 110
            ),
            widgets = TRACK_WIDGETS + listOf(
                CustomGaugeWidget.FUEL_BAR,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.VOLTAGE,
                CustomGaugeWidget.GPS_ACCURACY,
                CustomGaugeWidget.SATELLITES
            )
        )
    )
}

/**
 * Hazır bir CUSTOM tasarımını düzenlemeye açar.
 *
 * Atölye `initial` olarak verilen kimliği koruyarak kaydeder; hazır tasarımın
 * kimliği doğrudan kullanılırsa `skinId` katalogdaki hazır kayıtla çakışır ve
 * galeri anahtarları benzersizliğini kaybeder. Bu yüzden kopya yeni bir kimlik,
 * açık bir "KOPYA" adı ve `isBuiltIn = false` ile döner. Kullanıcı kaydı zaten
 * düzenlenebilir olduğundan dokunulmadan geri verilir.
 */
fun CustomGaugeConfig.forkForEditing(newId: String): CustomGaugeConfig =
    if (!isBuiltIn) {
        this
    } else {
        copy(id = newId, name = "$name KOPYA", isBuiltIn = false)
    }

/**
 * Kopyaya çakışmayan bir kimlik üretir.
 *
 * Atölye kaydı `initial.id` üzerinden gider; iki kopya aynı milisaniyede
 * açılırsa ikincisi birincinin üzerine yazardı. `user_<millis>` taban, doluysa
 * `_2`, `_3` … soneki kullanılır. Saf fonksiyon: `existingIds` yalnızca
 * kullanıcı kayıtlarını taşır, hazır tasarımlar kopya kimliği tüketmez.
 */
fun newCustomForkId(existingIds: Collection<String>, nowMillis: Long): String {
    val base = "user_$nowMillis"
    if (base !in existingIds) return base
    var suffix = 2
    while ("${base}_$suffix" in existingIds) suffix++
    return "${base}_$suffix"
}
