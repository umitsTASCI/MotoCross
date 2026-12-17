package com.oemcluster.pro.catalog

import com.oemcluster.pro.domain.UnifiedTelemetryState
import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class CustomLayerType(val label: String, val group: String) {
    ARC_GAUGE("Yaylı Devir", "Kadranlar"),
    BAR_GAUGE("Çubuk Bar", "Kadranlar"),
    ANALOG_DIAL("3B Analog Saat", "Kadranlar"),
    DIGITAL_READOUT("Dijital Değer", "Telemetri"),
    GEAR_POD("Vites Kapsülü", "Telemetri"),
    SHIFT_LED_BAR("Shift LED Şeridi", "Telemetri"),
    LEAN_SILHOUETTE("Yatış Silüeti", "Telemetri"),
    G_FORCE_METER("G-G Tutunma", "Telemetri"),
    RADAR_PANEL("ACC Radar", "Telemetri"),
    FUEL_TEMP_LADDER("Yakıt/Isı Barı", "Telemetri"),
    STATUS_BADGE_PILL("Durum Rozeti", "Şekil & Aksesuar"),
    TEXT_LABEL("Sabit Etiket", "Şekil & Aksesuar"),
    SHAPE_PANEL("Pahlı Panel", "Şekil & Aksesuar"),
    DIVIDER_LINE("Ayırıcı Çizgi", "Şekil & Aksesuar"),
    TRICOLORE_STRIPE("Yarış Şeridi", "Şekil & Aksesuar"),
    CUSTOM_BOOST_DIAL("Turbo/Boost", "Kadranlar"),
    CURVE_RPM_BAR("Eğri / Kırık Devir", "Kadranlar"),
    TURN_BY_TURN_CARD("Navigasyon Kartı", "Telemetri"),
    IMAGE_LOGO("Özel Görsel / Logo", "Şekil & Aksesuar"),
}

@Serializable
enum class CustomCurvePreset(val label: String) {
    HOCKEY_STICK("Ducati Hokey"),
    KAWASAKI_SWORD("Kawasaki Kılıç"),
    BMW_K67_RAMP("BMW K67 Rampa"),
    YAMAHA_L_BEND("Yamaha L-Eğri"),
    APRILIA_BOOMERANG("Aprilia Bumerang"),
    CUSTOM_NODES("Serbest Düğüm"),
}

@Serializable
data class CustomPathPoint(
    val x: Float,
    val y: Float,
)

@Serializable
enum class CustomLayerNeedleStyle(val label: String) {
    TAPERED("Klasik İbre"),
    HOLLOW_PERIMETER("Çevresel Ok"),
    DUAL_CONCENTRIC("Çift İbre"),
    FLOATING_TIP("Yüzen Uç"),
}

@Serializable
enum class CustomTelemetryBinding(val label: String, val defaultUnit: String) {
    RPM("Motor Devri (RPM)", "RPM"),
    SPEED("Hız", "KM/H"),
    GEAR("Vites", "GEAR"),
    THROTTLE("Gaz Kelebeği", "%"),
    BRAKE("Fren Basıncı", "%"),
    LEAN_ANGLE("Yatış Açısı", "°"),
    COOLANT_TEMP("Motor Sıcaklığı", "°C"),
    FUEL_LEVEL("Yakıt Seviyesi", "%"),
    BATTERY_V("Akü Voltajı", "V"),
    BOOST_BAR("Boost Basıncı", "BAR"),
    HORSEPOWER("Güç (HP)", "HP"),
    TORQUE_NM("Tork (Nm)", "Nm"),
    G_LATERAL("Yanal G", "G"),
    G_LONGITUDINAL("İvme / Fren G", "G"),
    TRIP_A("Trip A", "km"),
    ODOMETER("Kilometre (ODO)", "km"),
    RANGE_KM("Menzil (DTE)", "km"),
    CLOCK("Saat", ""),
    LAP_TIME("Tur Süresi", ""),
    GPS_SATS("GPS Uydu", "SAT"),
    AVG_SPEED("Ortalama Hız", "km/h"),
    STATIC_TEXT("Sabit Metin", ""),
}

@Serializable
enum class CustomRuleOperator(val symbol: String) {
    GT(">"),
    LT("<"),
    EQ("="),
}

@Serializable
enum class CustomRuleAction(val label: String) {
    CHANGE_COLOR("Renk Değiştir"),
    FLASH("Yanıp Sön"),
    SHOW("Göster"),
    HIDE("Gizle"),
}

@Serializable
data class CustomVisualRule(
    val id: String,
    val targetLayerId: String,
    val source: CustomTelemetryBinding = CustomTelemetryBinding.RPM,
    val operator: CustomRuleOperator = CustomRuleOperator.GT,
    val threshold: Float = 9500f,
    val action: CustomRuleAction = CustomRuleAction.CHANGE_COLOR,
    val actionColorHex: Long = 0xFFFF1E27L,
)

@Serializable
data class CustomCanvasLayer(
    val id: String,
    val name: String,
    val type: CustomLayerType,
    val binding: CustomTelemetryBinding = CustomTelemetryBinding.RPM,
    val xPct: Float = 50f,
    val yPct: Float = 50f,
    val widthPct: Float = 28f,
    val heightPct: Float = 22f,
    val rotationDeg: Float = 0f,
    val skewDeg: Float = 0f,
    val opacity: Float = 1f,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val primaryColorHex: Long = 0xFFF4F7FAL,
    val accentColorHex: Long = 0xFFFFB020L,
    val bgColorHex: Long = 0xFF101620L,
    val borderColorHex: Long = 0xFF283446L,
    val cornerCutDp: Float = 6f,
    val borderWidthDp: Float = 1.5f,
    val glowIntensity: Float = 0.35f,
    val startAngleDeg: Float = 135f,
    val sweepAngleDeg: Float = 270f,
    val segmentCount: Int = 36,
    val segmented: Boolean = true,
    val showTicks: Boolean = true,
    val showNeedle: Boolean = true,
    val metallicBezel: Boolean = true,
    val italicText: Boolean = false,
    val fontFamily: CustomGaugeFontFamily = CustomGaugeFontFamily.CONDENSED,
    val staticText: String = "",
    val unitText: String = "",
    val minValue: Float = 0f,
    val maxValue: Float = 14000f,
    val redlineRatio: Float = 0.85f,
    val pathPreset: CustomCurvePreset = CustomCurvePreset.HOCKEY_STICK,
    val pathPoints: List<CustomPathPoint> = emptyList(),
    val strokeThicknessDp: Float = 14f,
    val gradientEndColorHex: Long = 0L,
    val needleStyle: CustomLayerNeedleStyle = CustomLayerNeedleStyle.TAPERED,
    val ghostLcdMatrix: Boolean = false,
    val imageUriString: String = "",
) {
    fun sanitized(): CustomCanvasLayer = copy(
        xPct = xPct.coerceIn(0f, 100f),
        yPct = yPct.coerceIn(0f, 100f),
        widthPct = widthPct.coerceIn(2f, 100f),
        heightPct = heightPct.coerceIn(2f, 100f),
        rotationDeg = rotationDeg.coerceIn(-180f, 180f),
        skewDeg = skewDeg.coerceIn(-45f, 45f),
        opacity = opacity.coerceIn(0.05f, 1f),
        cornerCutDp = cornerCutDp.coerceIn(0f, 32f),
        borderWidthDp = borderWidthDp.coerceIn(0f, 8f),
        glowIntensity = glowIntensity.coerceIn(0f, 1f),
        startAngleDeg = startAngleDeg.coerceIn(0f, 360f),
        sweepAngleDeg = sweepAngleDeg.coerceIn(30f, 360f),
        segmentCount = segmentCount.coerceIn(4, 72),
        redlineRatio = redlineRatio.coerceIn(0.3f, 0.98f),
        maxValue = if (maxValue <= minValue) minValue + 1f else maxValue,
        strokeThicknessDp = strokeThicknessDp.coerceIn(2f, 40f),
        pathPoints = pathPoints.map { CustomPathPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) },
    )
}

data class ResolvedLayerVisual(
    val visible: Boolean,
    val primaryColorHex: Long,
    val accentColorHex: Long,
    val flashingHidden: Boolean = false,
)

fun resolveBindingNumericValue(
    binding: CustomTelemetryBinding,
    t: UnifiedTelemetryState,
    tripKm: Double = 0.0,
    odometerKm: Double = 0.0,
    rangeKm: Double = 220.0,
    avgSpeedKmh: Double = 64.0,
): Float = when (binding) {
    CustomTelemetryBinding.RPM -> t.actualEngineRpm.toFloat()
    CustomTelemetryBinding.SPEED -> t.displayedSpeedKmh.toFloat()
    CustomTelemetryBinding.GEAR -> if (t.isNeutral) 0f else t.currentGear.toFloat()
    CustomTelemetryBinding.THROTTLE -> (t.normalizedRpmRatio * 100.0).toFloat().coerceIn(0f, 100f)
    CustomTelemetryBinding.BRAKE -> ((-t.longitudinalG).coerceAtLeast(0.0) / 1.2 * 100.0).toFloat().coerceIn(0f, 100f)
    CustomTelemetryBinding.LEAN_ANGLE -> abs(t.leanAngleDeg).toFloat()
    CustomTelemetryBinding.COOLANT_TEMP -> t.coolantTempCelsius.toFloat()
    CustomTelemetryBinding.FUEL_LEVEL -> (t.fuelLevelRatio * 100f).coerceIn(0f, 100f)
    CustomTelemetryBinding.BATTERY_V -> 14.1f
    CustomTelemetryBinding.BOOST_BAR -> ((t.normalizedRpmRatio * 1.1).toFloat() * 1.15f).coerceIn(0f, 1.5f)
    CustomTelemetryBinding.HORSEPOWER -> t.estimatedWheelHorsepower.toFloat()
    CustomTelemetryBinding.TORQUE_NM -> t.estimatedWheelTorqueNm.toFloat()
    CustomTelemetryBinding.G_LATERAL -> t.lateralG.toFloat()
    CustomTelemetryBinding.G_LONGITUDINAL -> t.longitudinalG.toFloat()
    CustomTelemetryBinding.TRIP_A -> tripKm.toFloat()
    CustomTelemetryBinding.ODOMETER -> odometerKm.toFloat()
    CustomTelemetryBinding.RANGE_KM -> rangeKm.toFloat()
    CustomTelemetryBinding.CLOCK -> 0f
    CustomTelemetryBinding.LAP_TIME -> 0f
    CustomTelemetryBinding.GPS_SATS -> t.gpsSatelliteCount.toFloat()
    CustomTelemetryBinding.AVG_SPEED -> avgSpeedKmh.toFloat()
    CustomTelemetryBinding.STATIC_TEXT -> 0f
}

fun evaluateVisualRules(
    layer: CustomCanvasLayer,
    rules: List<CustomVisualRule>,
    telemetry: UnifiedTelemetryState,
    flashOn: Boolean,
    tripKm: Double = 0.0,
    odometerKm: Double = 0.0,
    rangeKm: Double = 220.0,
    avgSpeedKmh: Double = 64.0,
): ResolvedLayerVisual {
    var vis = layer.visible
    var primary = layer.primaryColorHex
    var accent = layer.accentColorHex
    var flashHidden = false

    for (rule in rules) {
        if (rule.targetLayerId != layer.id) continue
        val current = resolveBindingNumericValue(rule.source, telemetry, tripKm, odometerKm, rangeKm, avgSpeedKmh)
        val matched = when (rule.operator) {
            CustomRuleOperator.GT -> current > rule.threshold
            CustomRuleOperator.LT -> current < rule.threshold
            CustomRuleOperator.EQ -> abs(current - rule.threshold) <= 0.5f
        }
        if (!matched) continue
        when (rule.action) {
            CustomRuleAction.CHANGE_COLOR -> {
                primary = rule.actionColorHex
                accent = rule.actionColorHex
            }
            CustomRuleAction.FLASH -> {
                accent = rule.actionColorHex
                if (!flashOn) flashHidden = true
            }
            CustomRuleAction.SHOW -> vis = true
            CustomRuleAction.HIDE -> vis = false
        }
    }

    return ResolvedLayerVisual(
        visible = vis && !flashHidden,
        primaryColorHex = primary,
        accentColorHex = accent,
        flashingHidden = flashHidden,
    )
}
