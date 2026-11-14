package com.oemcluster.pro.catalog

import kotlinx.serialization.Serializable

/**
 * Kullanıcının kendi göstergesini birleştirdiği yapısal formlar.
 *
 * Her form, devir göstergesinin biçimini ve hız/vites yerleşimini kökten değiştirir;
 * böylece aynı bileşen setiyle bile birbirinden tamamen farklı kadranlar üretilebilir.
 */
@Serializable
enum class CustomGaugeForm {
    ARC_LEFT,
    ARC_RIGHT,
    BAR_TOP,
    BAR_BOTTOM,
    VERTICAL_LEFT,
    VERTICAL_RIGHT,
    DUAL_VERTICAL,
    RING_LEFT,
    RING_RIGHT,
    STAIRCASE,
    SPLIT_COLUMNS,
    DOT_MATRIX
}

/** Gösterge üzerine yerleştirilebilen tüm bağımsız bileşenler. */
@Serializable
enum class CustomGaugeWidget {
    SPEED,
    GEAR,
    RPM_DIGITAL,
    SHIFT_LEDS,
    FUEL,
    TEMP,
    RANGE,
    ODO,
    TRIP,
    CLOCK,
    LEAN,
    VOLTAGE,
    RIDE_TIME,
    BEST_0_100,
    AVG_SPEED,
    PEAK_RPM
}

/** Rakam ve etiket tipografisi. */
@Serializable
enum class CustomGaugeTypography {
    TECH,
    RACING,
    CLASSIC,
    LCD
}

/** Hazır renk paleti — kullanıcı isterse tek dokunuşla tamamını değiştirir. */
@Serializable
data class CustomGaugePalette(
    val name: String,
    val dayBgColorHex: Long,
    val dayPrimaryColorHex: Long,
    val nightBgColorHex: Long,
    val nightPrimaryColorHex: Long,
    val accentColorHex: Long,
    val secondaryColorHex: Long
)

/**
 * Kullanıcının (veya hazır gelen örneğin) tüm gösterge tanımı.
 *
 * `isBuiltIn = true` olan kayıtlar uygulamayla birlikte gelir ve asla silinemez;
 * yalnızca `AppPreferencesRepository` içindeki kullanıcı listesinde duran kayıtlar
 * (isBuiltIn = false) silinebilir.
 */
@Serializable
data class CustomGaugeConfig(
    val id: String,
    val name: String,
    val form: CustomGaugeForm = CustomGaugeForm.ARC_RIGHT,
    val typography: CustomGaugeTypography = CustomGaugeTypography.TECH,
    val dayBgColorHex: Long = 0xFF070B12,
    val dayPrimaryColorHex: Long = 0xFFE8F6FF,
    val nightBgColorHex: Long = 0xFF03050A,
    val nightPrimaryColorHex: Long = 0xFFBFE9FF,
    val accentColorHex: Long = 0xFF00E5FF,
    val secondaryColorHex: Long = 0xFFFF2D78,
    val gaugeMaxRpm: Double = 13000.0,
    val gaugeRedlineRpm: Double = 11000.0,
    val widgets: List<CustomGaugeWidget> = DEFAULT_CUSTOM_WIDGETS,
    val isBuiltIn: Boolean = false
) {
    fun shows(widget: CustomGaugeWidget): Boolean = widget in widgets

    /** Seri hale getirmede sıra korunur; arayüzde de aynı sıra kullanılır. */
    companion object {
        val CORE_WIDGETS: List<CustomGaugeWidget> = listOf(
            CustomGaugeWidget.SPEED,
            CustomGaugeWidget.GEAR,
            CustomGaugeWidget.RPM_DIGITAL,
            CustomGaugeWidget.SHIFT_LEDS
        )

        val DATA_WIDGETS: List<CustomGaugeWidget> = listOf(
            CustomGaugeWidget.FUEL,
            CustomGaugeWidget.TEMP,
            CustomGaugeWidget.RANGE,
            CustomGaugeWidget.ODO,
            CustomGaugeWidget.TRIP,
            CustomGaugeWidget.CLOCK,
            CustomGaugeWidget.LEAN,
            CustomGaugeWidget.VOLTAGE,
            CustomGaugeWidget.RIDE_TIME,
            CustomGaugeWidget.BEST_0_100,
            CustomGaugeWidget.AVG_SPEED,
            CustomGaugeWidget.PEAK_RPM
        )
    }
}

val DEFAULT_CUSTOM_WIDGETS: List<CustomGaugeWidget> = listOf(
    CustomGaugeWidget.SPEED,
    CustomGaugeWidget.GEAR,
    CustomGaugeWidget.RPM_DIGITAL,
    CustomGaugeWidget.SHIFT_LEDS,
    CustomGaugeWidget.FUEL,
    CustomGaugeWidget.TEMP,
    CustomGaugeWidget.RANGE,
    CustomGaugeWidget.ODO,
    CustomGaugeWidget.TRIP,
    CustomGaugeWidget.CLOCK
)

/**
 * CUSTOM kategorisinin hazır gelen 5 örneği.
 *
 * Bu kayıtlar `isBuiltIn = true` olduğundan galeride silme düğmesi hiç çizilmez ve
 * tercih listesinde yer almadıkları için silinemezler.
 */
object CustomGaugeCatalog {

    val palettePresets: List<CustomGaugePalette> = listOf(
        CustomGaugePalette(
            "Neon Cyan", 0xFF070B12, 0xFFE8F6FF, 0xFF03050A, 0xFFBFE9FF, 0xFF00E5FF, 0xFFFF2D78
        ),
        CustomGaugePalette(
            "Sakura", 0xFF120711, 0xFFFFF3F8, 0xFF0A0308, 0xFFFFE4EF, 0xFFFF4D8D, 0xFFFFD166
        ),
        CustomGaugePalette(
            "Carbon Amber", 0xFF0B0B0C, 0xFFF2EDE4, 0xFF050506, 0xFFE8E1D4, 0xFFFFB000, 0xFFFF5A1F
        ),
        CustomGaugePalette(
            "Acid Rally", 0xFF0A1008, 0xFFF1FFE6, 0xFF050803, 0xFFDFFFCC, 0xFF9BFF3D, 0xFFFFD000
        ),
        CustomGaugePalette(
            "Violet Volt", 0xFF060714, 0xFFE8E9FF, 0xFF02030A, 0xFFD6D8FF, 0xFF7C4DFF, 0xFF18FFFF
        ),
        CustomGaugePalette(
            "Crimson Race", 0xFF120606, 0xFFFFF1F0, 0xFF090202, 0xFFFFE0DD, 0xFFFF3B30, 0xFFFFD700
        ),
        CustomGaugePalette(
            "Ice Blue", 0xFF071018, 0xFFEAF8FF, 0xFF03080D, 0xFFD2EFFF, 0xFF4FC3F7, 0xFFB2EBF2
        ),
        CustomGaugePalette(
            "Ivory Classic", 0xFFEFE9DE, 0xFF1A1A1A, 0xFFD9D2C4, 0xFF101010, 0xFFB8860B, 0xFF8B0000
        )
    )

    val builtInGauges: List<CustomGaugeConfig> = listOf(
        CustomGaugeConfig(
            id = "builtin_nebula_9000",
            name = "NEBULA 9000",
            form = CustomGaugeForm.ARC_RIGHT,
            typography = CustomGaugeTypography.TECH,
            dayBgColorHex = 0xFF05040E,
            dayPrimaryColorHex = 0xFFEAF6FF,
            nightBgColorHex = 0xFF020106,
            nightPrimaryColorHex = 0xFFC9ECFF,
            accentColorHex = 0xFF00E5FF,
            secondaryColorHex = 0xFFFF2D95,
            gaugeMaxRpm = 14000.0,
            gaugeRedlineRpm = 12000.0,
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
                CustomGaugeWidget.LEAN,
                CustomGaugeWidget.PEAK_RPM
            ),
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_sakura_sprint",
            name = "SAKURA SPRINT",
            form = CustomGaugeForm.RING_LEFT,
            typography = CustomGaugeTypography.RACING,
            dayBgColorHex = 0xFF120711,
            dayPrimaryColorHex = 0xFFFFF3F8,
            nightBgColorHex = 0xFF0A0308,
            nightPrimaryColorHex = 0xFFFFE4EF,
            accentColorHex = 0xFFFF4D8D,
            secondaryColorHex = 0xFFFFD166,
            gaugeMaxRpm = 13000.0,
            gaugeRedlineRpm = 11000.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.RANGE,
                CustomGaugeWidget.TRIP,
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.VOLTAGE
            ),
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_carbon_ronin",
            name = "CARBON RONIN",
            form = CustomGaugeForm.BAR_BOTTOM,
            typography = CustomGaugeTypography.TECH,
            dayBgColorHex = 0xFF0B0B0C,
            dayPrimaryColorHex = 0xFFF2EDE4,
            nightBgColorHex = 0xFF050506,
            nightPrimaryColorHex = 0xFFE8E1D4,
            accentColorHex = 0xFFFFB000,
            secondaryColorHex = 0xFFFF5A1F,
            gaugeMaxRpm = 12000.0,
            gaugeRedlineRpm = 10000.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.ODO,
                CustomGaugeWidget.RIDE_TIME,
                CustomGaugeWidget.BEST_0_100,
                CustomGaugeWidget.AVG_SPEED
            ),
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_titan_rally",
            name = "TITAN RALLY",
            form = CustomGaugeForm.VERTICAL_RIGHT,
            typography = CustomGaugeTypography.TECH,
            dayBgColorHex = 0xFF0A1008,
            dayPrimaryColorHex = 0xFFF1FFE6,
            nightBgColorHex = 0xFF050803,
            nightPrimaryColorHex = 0xFFDFFFCC,
            accentColorHex = 0xFF9BFF3D,
            secondaryColorHex = 0xFFFFD000,
            gaugeMaxRpm = 11000.0,
            gaugeRedlineRpm = 9500.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.RANGE,
                CustomGaugeWidget.ODO,
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.LEAN,
                CustomGaugeWidget.VOLTAGE
            ),
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_midnight_volt",
            name = "MIDNIGHT VOLT",
            form = CustomGaugeForm.DOT_MATRIX,
            typography = CustomGaugeTypography.LCD,
            dayBgColorHex = 0xFF060714,
            dayPrimaryColorHex = 0xFFE8E9FF,
            nightBgColorHex = 0xFF02030A,
            nightPrimaryColorHex = 0xFFD6D8FF,
            accentColorHex = 0xFF7C4DFF,
            secondaryColorHex = 0xFF18FFFF,
            gaugeMaxRpm = 16000.0,
            gaugeRedlineRpm = 13500.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.RANGE,
                CustomGaugeWidget.ODO,
                CustomGaugeWidget.PEAK_RPM,
                CustomGaugeWidget.CLOCK
            ),
            isBuiltIn = true
        )
    )

    /** CUSTOM kategorisinin katalog kimliği; OEM 307 modelle çakışmaz (308..312). */
    const val BUILT_IN_MODEL_NUMBER_BASE: Int = 308

    val builtInSpecs: List<DeclarativeGaugeSpec> = builtInGauges.mapIndexed { index, config ->
        config.toDeclarativeSpec(BUILT_IN_MODEL_NUMBER_BASE + index)
    }
}

/**
 * Kullanıcı tanımını OEM dağıtıcısının anladığı [DeclarativeGaugeSpec] biçimine çevirir.
 *
 * `customConfig` dolu olduğu sürece renderer OEM marka dağıtıcısını atlar ve
 * [com.oemcluster.pro.renderer.drawCustomGauge] kompozisyonunu kullanır.
 */
fun CustomGaugeConfig.toDeclarativeSpec(modelNumber: Int): DeclarativeGaugeSpec {
    val safeName = name.trim().ifBlank { "CUSTOM GAUGE" }
    return DeclarativeGaugeSpec(
        modelNumber = modelNumber,
        skinId = "custom_$id",
        brand = "CUSTOM",
        modelName = safeName,
        generationYears = if (isBuiltIn) "HAZIR CUSTOM" else "KENDİ TASARIMIM",
        displayCategory = GaugeDisplayCategory.CUSTOM,
        geometryType = GaugeGeometryType.F1_DIGITAL_ARC_BAR,
        shiftLedPattern = ShiftLedPattern.SINGLE_UPPER_LED,
        gaugeRedlineRpm = gaugeRedlineRpm,
        gaugeMaxRpm = gaugeMaxRpm,
        hasPeakHoldTrail = true,
        supportsLeanAndWheeliePod = true,
        bootSplashLogoText = "MOTOCROSS CUSTOM",
        availableSubModes = listOf("CUSTOM"),
        dayBgColorHex = dayBgColorHex,
        dayPrimaryColorHex = dayPrimaryColorHex,
        nightBgColorHex = nightBgColorHex,
        nightPrimaryColorHex = nightPrimaryColorHex,
        accentBrandColorHex = accentColorHex,
        stage1ShiftColorHex = secondaryColorHex,
        stage2InvertBgColorHex = accentColorHex,
        stage2InvertFgColorHex = dayBgColorHex,
        customConfig = this
    )
}

/** Kullanıcı tanımı için kısa tipografi etiketi (galeri ve oluşturucu ekranı). */
val CustomGaugeTypography.shortLabel: String
    get() = when (this) {
        CustomGaugeTypography.TECH -> "TEKNİK"
        CustomGaugeTypography.RACING -> "YARIŞ"
        CustomGaugeTypography.CLASSIC -> "KLASİK"
        CustomGaugeTypography.LCD -> "LCD"
    }

/** Formun galeride görünen adı. */
val CustomGaugeForm.shortLabel: String
    get() = when (this) {
        CustomGaugeForm.ARC_LEFT -> "SOL YAY"
        CustomGaugeForm.ARC_RIGHT -> "SAĞ YAY"
        CustomGaugeForm.BAR_TOP -> "ÜST BAR"
        CustomGaugeForm.BAR_BOTTOM -> "ALT BAR"
        CustomGaugeForm.VERTICAL_LEFT -> "SOL DİKEY"
        CustomGaugeForm.VERTICAL_RIGHT -> "SAĞ DİKEY"
        CustomGaugeForm.DUAL_VERTICAL -> "ÇİFT DİKEY"
        CustomGaugeForm.RING_LEFT -> "SOL HALKA"
        CustomGaugeForm.RING_RIGHT -> "SAĞ HALKA"
        CustomGaugeForm.STAIRCASE -> "MERDİVEN"
        CustomGaugeForm.SPLIT_COLUMNS -> "SÜTUNLU"
        CustomGaugeForm.DOT_MATRIX -> "NOKTA MATRİS"
    }

/** Bileşenin galeride görünen adı. */
val CustomGaugeWidget.label: String
    get() = when (this) {
        CustomGaugeWidget.SPEED -> "HIZ"
        CustomGaugeWidget.GEAR -> "VİTES"
        CustomGaugeWidget.RPM_DIGITAL -> "DİJİTAL DEVİR"
        CustomGaugeWidget.SHIFT_LEDS -> "SHIFT LED"
        CustomGaugeWidget.FUEL -> "YAKIT"
        CustomGaugeWidget.TEMP -> "HARARET"
        CustomGaugeWidget.RANGE -> "MENZİL"
        CustomGaugeWidget.ODO -> "ODOMETRE"
        CustomGaugeWidget.TRIP -> "TRIP A"
        CustomGaugeWidget.CLOCK -> "SAAT"
        CustomGaugeWidget.LEAN -> "YATIŞ"
        CustomGaugeWidget.VOLTAGE -> "AKÜ"
        CustomGaugeWidget.RIDE_TIME -> "SÜRÜŞ SÜRESİ"
        CustomGaugeWidget.BEST_0_100 -> "0-100"
        CustomGaugeWidget.AVG_SPEED -> "ORT. HIZ"
        CustomGaugeWidget.PEAK_RPM -> "PEAK DEVİR"
    }
