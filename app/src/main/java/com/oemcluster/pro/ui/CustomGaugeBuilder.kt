package com.oemcluster.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oemcluster.pro.catalog.CustomGaugeBackdrop
import com.oemcluster.pro.catalog.CustomGaugeBezel
import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeDialDirection
import com.oemcluster.pro.catalog.CustomGaugeDockDivider
import com.oemcluster.pro.catalog.CustomGaugeDockStyle
import com.oemcluster.pro.catalog.CustomGaugeDetail
import com.oemcluster.pro.catalog.CustomGaugeFontFamily
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeGearPod
import com.oemcluster.pro.catalog.CustomGaugeLedOrder
import com.oemcluster.pro.catalog.CustomGaugeNeedleCap
import com.oemcluster.pro.catalog.CustomGaugeNeedleStyle
import com.oemcluster.pro.catalog.CustomGaugeNumberStyle
import com.oemcluster.pro.catalog.CustomGaugePanelEdge
import com.oemcluster.pro.catalog.CustomGaugeRedlineStyle
import com.oemcluster.pro.catalog.CustomGaugeShiftLedShape
import com.oemcluster.pro.catalog.CustomGaugeStyleKit
import com.oemcluster.pro.catalog.CustomGaugeTickStyle
import com.oemcluster.pro.catalog.CustomGaugeTrackStyle
import com.oemcluster.pro.catalog.CustomGaugeTypography
import com.oemcluster.pro.catalog.CustomGaugeUnitStyle
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.GaugeAdvisorSeverity
import com.oemcluster.pro.catalog.GaugeDesignAdvisor
import com.oemcluster.pro.catalog.CustomWidgetLayout
import com.oemcluster.pro.catalog.DEFAULT_CUSTOM_WIDGETS
import com.oemcluster.pro.catalog.GaugeAxis
import com.oemcluster.pro.catalog.GaugeCapabilities
import com.oemcluster.pro.catalog.label
import com.oemcluster.pro.catalog.shortLabel
import com.oemcluster.pro.catalog.toDeclarativeSpec
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.i18n.StringKey
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * "KENDİ GÖSTERGENİ TASARLA" atölyesi.
 *
 * Solda/üstte canlı önizleme; altında yapı, tipografi, palet, devir ölçeği ve bileşen
 * seçimleri. Kaydedilen tanım yalnızca kullanıcı listesine girer; hazır gelen 8 CUSTOM
 * örnek ve 307 OEM kadran bu ekrandan hiçbir şekilde değiştirilemez veya silinemez.
 */
@Composable
internal fun CustomGaugeBuilderDialog(
    initial: CustomGaugeConfig?,
    onDismiss: () -> Unit,
    onSave: (CustomGaugeConfig) -> Unit,
    language: AppLanguage = AppLanguage.TR
) {
    val presets = CustomGaugeCatalog.palettePresets
    val defaultPreset = presets.first()
    val initialPreset = remember(initial) {
        presets.firstOrNull {
            it.accentColorHex == initial?.accentColorHex &&
                it.dayBgColorHex == initial?.dayBgColorHex
        }
    }
    val sessionId = remember(initial) {
        initial?.id ?: "user_${System.currentTimeMillis()}"
    }

    var name by remember(initial) {
        mutableStateOf(initial?.name ?: "YENİ GÖSTERGE")
    }
    var form by remember(initial) {
        mutableStateOf(initial?.form ?: CustomGaugeForm.ARC_RIGHT)
    }
    var typography by remember(initial) {
        mutableStateOf(initial?.typography ?: CustomGaugeTypography.TECH)
    }
    var paletteName by remember(initial) {
        mutableStateOf(initialPreset?.name)
    }
    var dayBg by remember(initial) {
        mutableLongStateOf(initial?.dayBgColorHex ?: defaultPreset.dayBgColorHex)
    }
    var dayFg by remember(initial) {
        mutableLongStateOf(initial?.dayPrimaryColorHex ?: defaultPreset.dayPrimaryColorHex)
    }
    var nightBg by remember(initial) {
        mutableLongStateOf(initial?.nightBgColorHex ?: defaultPreset.nightBgColorHex)
    }
    var nightFg by remember(initial) {
        mutableLongStateOf(initial?.nightPrimaryColorHex ?: defaultPreset.nightPrimaryColorHex)
    }
    var accent by remember(initial) {
        mutableLongStateOf(initial?.accentColorHex ?: defaultPreset.accentColorHex)
    }
    var secondary by remember(initial) {
        mutableLongStateOf(initial?.secondaryColorHex ?: defaultPreset.secondaryColorHex)
    }
    var tertiary by remember(initial) {
        mutableLongStateOf(initial?.tertiaryColorHex ?: defaultPreset.tertiaryColorHex)
    }
    var maxRpm by remember(initial) {
        mutableDoubleStateOf(initial?.gaugeMaxRpm ?: 13000.0)
    }
    var redlineRpm by remember(initial) {
        mutableDoubleStateOf(initial?.gaugeRedlineRpm ?: 11000.0)
    }
    var widgets by remember(initial) {
        mutableStateOf((initial?.widgets ?: DEFAULT_CUSTOM_WIDGETS).toSet())
    }
    var backdrop by remember(initial) {
        mutableStateOf(initial?.backdrop ?: CustomGaugeBackdrop.SOLID)
    }
    var bezel by remember(initial) {
        mutableStateOf(initial?.bezel ?: CustomGaugeBezel.NONE)
    }
    var tickStyle by remember(initial) {
        mutableStateOf(initial?.tickStyle ?: CustomGaugeTickStyle.MINIMAL)
    }
    var trackStyle by remember(initial) {
        mutableStateOf(initial?.trackStyle ?: CustomGaugeTrackStyle.SEGMENTED)
    }
    var needleStyle by remember(initial) {
        mutableStateOf(initial?.needleStyle ?: CustomGaugeNeedleStyle.NONE)
    }
    var redlineStyle by remember(initial) {
        mutableStateOf(initial?.redlineStyle ?: CustomGaugeRedlineStyle.SOLID)
    }
    var numberStyle by remember(initial) {
        mutableStateOf(initial?.numberStyle ?: CustomGaugeNumberStyle.SOLID)
    }
    var shiftLedShape by remember(initial) {
        mutableStateOf(initial?.shiftLedShape ?: CustomGaugeShiftLedShape.BAR)
    }
    var shiftLedCount by remember(initial) {
        mutableIntStateOf(initial?.shiftLedCount ?: 13)
    }
    var shiftLedStart by remember(initial) {
        mutableIntStateOf(initial?.shiftLedStartPercent ?: 60)
    }
    var gearPod by remember(initial) {
        mutableStateOf(initial?.gearPod ?: CustomGaugeGearPod.NONE)
    }
    var dockStyle by remember(initial) {
        mutableStateOf(initial?.dockStyle ?: CustomGaugeDockStyle.FLAT)
    }
    var dockColumns by remember(initial) {
        mutableIntStateOf(initial?.dockColumns ?: 0)
    }
    var glowPercent by remember(initial) {
        mutableIntStateOf(initial?.glowPercent ?: 40)
    }
    var fontScalePercent by remember(initial) {
        mutableIntStateOf(initial?.fontScalePercent ?: 100)
    }
    var showEmblem by remember(initial) {
        mutableStateOf(initial?.showEmblem ?: true)
    }
    var showClock by remember(initial) {
        mutableStateOf(initial?.showClock ?: true)
    }
    var showHeaderMeta by remember(initial) {
        mutableStateOf(initial?.showHeaderMeta ?: true)
    }
    var showSpeedUnit by remember(initial) {
        mutableStateOf(initial?.showSpeedUnit ?: true)
    }
    var showScaleNumbers by remember(initial) {
        mutableStateOf(initial?.showScaleNumbers ?: true)
    }
    var showPeakMarker by remember(initial) {
        mutableStateOf(initial?.showPeakMarker ?: true)
    }
    var dialSweepDeg by remember(initial) {
        mutableIntStateOf(initial?.dialSweepDeg ?: 0)
    }
    var dialRotationDeg by remember(initial) {
        mutableIntStateOf(initial?.dialRotationDeg ?: 0)
    }
    var dialDirection by remember(initial) {
        mutableStateOf(initial?.dialDirection ?: CustomGaugeDialDirection.CLOCKWISE)
    }
    var tickLabelStepRpm by remember(initial) {
        mutableIntStateOf(initial?.tickLabelStepRpm ?: 0)
    }
    var needleCap by remember(initial) {
        mutableStateOf(initial?.needleCap ?: CustomGaugeNeedleCap.NONE)
    }
    var needleWidthPercent by remember(initial) {
        mutableIntStateOf(initial?.needleWidthPercent ?: 100)
    }
    var trackThicknessPercent by remember(initial) {
        mutableIntStateOf(initial?.trackThicknessPercent ?: 100)
    }
    var accentTickEvery by remember(initial) {
        mutableIntStateOf(initial?.accentTickEvery ?: 0)
    }
    var backdropOpacityPercent by remember(initial) {
        mutableIntStateOf(initial?.backdropOpacityPercent ?: 100)
    }
    var edgeGlowPercent by remember(initial) {
        mutableIntStateOf(initial?.edgeGlowPercent ?: 0)
    }
    var panelEdge by remember(initial) {
        mutableStateOf(initial?.panelEdge ?: CustomGaugePanelEdge.NONE)
    }
    var unitStyle by remember(initial) {
        mutableStateOf(initial?.unitStyle ?: CustomGaugeUnitStyle.LETTERS)
    }
    var ledBrightnessPercent by remember(initial) {
        mutableIntStateOf(initial?.ledBrightnessPercent ?: 100)
    }
    var ledSpacingPercent by remember(initial) {
        mutableIntStateOf(initial?.shiftLedSpacingPercent ?: 100)
    }
    var dockDivider by remember(initial) {
        mutableStateOf(initial?.dockDivider ?: CustomGaugeDockDivider.NONE)
    }
    var dockCornerPercent by remember(initial) {
        mutableIntStateOf(initial?.dockCornerPercent ?: 100)
    }
    // İnce ayar katmanı tek bir nesne olarak tutulur: 40+ yeni eksen ayrı ayrı
    // `var` olsaydı hem durum listesi hem kaydetme bloğu okunamaz hâle gelirdi.
    var detail by remember(initial) {
        mutableStateOf(initial?.detail ?: CustomGaugeDetail())
    }
    var freeformLayout by remember(initial) {
        mutableStateOf(initial?.freeformLayout ?: false)
    }
    var widgetLayouts by remember(initial) {
        mutableStateOf(initial?.widgetLayouts ?: emptyList())
    }
    var selectedLayoutWidget by remember(initial) {
        mutableStateOf(initial?.widgets?.firstOrNull() ?: CustomGaugeWidget.SPEED)
    }
    var showGaugeBody by remember(initial) {
        mutableStateOf(initial?.showGaugeBody ?: true)
    }
    var dialCenterXPercent by remember(initial) {
        mutableIntStateOf(initial?.dialCenterXPercent ?: 0)
    }
    var dialCenterYPercent by remember(initial) {
        mutableIntStateOf(initial?.dialCenterYPercent ?: 0)
    }
    var dialRadiusPercent by remember(initial) {
        mutableIntStateOf(initial?.dialRadiusPercent ?: 100)
    }
    var dialStartAngleDeg by remember(initial) {
        mutableIntStateOf(initial?.dialStartAngleDeg ?: -1)
    }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }

    // Atölye gezinmesi: 32 bölüm altı grupta, varsayılan olarak ilk iki grup
    // açık. Basit moda geçince bütün gruplar açılır; yoksa 11 kontrolden
    // bazıları kapalı gruplarda görünmez olurdu.
    var simpleBuilder by remember { mutableStateOf(false) }
    var expandedBuilderGroups by remember { mutableStateOf(setOf("kimlik", "govde")) }
    LaunchedEffect(simpleBuilder) {
        if (simpleBuilder) expandedBuilderGroups = BUILDER_GROUPS.map { it.id }.toSet()
    }

    // Bileşen seçimi değişince düzenlenen öğe seçili kümede kalmalı; aksi hâlde
    // görünmeyen bir bileşenin kaydırıcıları düzenlenirdi.
    LaunchedEffect(widgets) {
        if (selectedLayoutWidget !in widgets) {
            selectedLayoutWidget = widgets.firstOrNull() ?: CustomGaugeWidget.SPEED
        }
    }

    val draft = CustomGaugeConfig(
        id = sessionId,
        name = name,
        form = form,
        typography = typography,
        dayBgColorHex = dayBg,
        dayPrimaryColorHex = dayFg,
        nightBgColorHex = nightBg,
        nightPrimaryColorHex = nightFg,
        accentColorHex = accent,
        secondaryColorHex = secondary,
        tertiaryColorHex = tertiary,
        gaugeMaxRpm = maxRpm,
        gaugeRedlineRpm = redlineRpm,
        widgets = CustomGaugeWidget.entries.filter { it in widgets },
        backdrop = backdrop,
        bezel = bezel,
        tickStyle = tickStyle,
        trackStyle = trackStyle,
        needleStyle = needleStyle,
        redlineStyle = redlineStyle,
        numberStyle = numberStyle,
        shiftLedShape = shiftLedShape,
        shiftLedCount = shiftLedCount,
        shiftLedStartPercent = shiftLedStart,
        gearPod = gearPod,
        dockStyle = dockStyle,
        dockColumns = dockColumns,
        glowPercent = glowPercent,
        fontScalePercent = fontScalePercent,
        showEmblem = showEmblem,
        showClock = showClock,
        showHeaderMeta = showHeaderMeta,
        showSpeedUnit = showSpeedUnit,
        showScaleNumbers = showScaleNumbers,
        showPeakMarker = showPeakMarker,
        dialSweepDeg = dialSweepDeg,
        dialRotationDeg = dialRotationDeg,
        dialDirection = dialDirection,
        tickLabelStepRpm = tickLabelStepRpm,
        needleCap = needleCap,
        needleWidthPercent = needleWidthPercent,
        trackThicknessPercent = trackThicknessPercent,
        accentTickEvery = accentTickEvery,
        backdropOpacityPercent = backdropOpacityPercent,
        edgeGlowPercent = edgeGlowPercent,
        panelEdge = panelEdge,
        unitStyle = unitStyle,
        ledBrightnessPercent = ledBrightnessPercent,
        shiftLedSpacingPercent = ledSpacingPercent,
        dockDivider = dockDivider,
        dockCornerPercent = dockCornerPercent,
        freeformLayout = freeformLayout,
        widgetLayouts = widgetLayouts,
        showGaugeBody = showGaugeBody,
        dialCenterXPercent = dialCenterXPercent,
        dialCenterYPercent = dialCenterYPercent,
        dialRadiusPercent = dialRadiusPercent,
        dialStartAngleDeg = dialStartAngleDeg,
        detail = detail,
        isBuiltIn = false
    )

    /** Seçili bileşenin kayıtlı yerleşimi; yoksa formun otomatik ızgarası. */
    fun layoutOrDefault(widget: CustomGaugeWidget): CustomWidgetLayout =
        widgetLayouts.firstOrNull { it.widget == widget }
            ?: CustomGaugeConfig.defaultWidgetLayouts(form, widgets)
                .firstOrNull { it.widget == widget }
            ?: CustomWidgetLayout(widget)

    /** Tek bileşenin yerleşimini günceller; diğer bileşenlere dokunmaz. */
    fun updateLayout(
        widget: CustomGaugeWidget,
        transform: (CustomWidgetLayout) -> CustomWidgetLayout
    ) {
        val next = transform(layoutOrDefault(widget)).sanitized()
        widgetLayouts = widgetLayouts.filterNot { it.widget == widget } + next
    }

    // Önizlemede doğrudan tutma: parmak hangi bileşene değerse o taşınır. Önceden
    // seçili bileşeni taşımak, hız rakamının üstünde sürüklerken yakıt kartını
    // oynatıyordu. `rememberUpdatedState` sayesinde pointerInput bloğu yeniden
    // başlatılmadan güncel bileşen listesi ve yerleşimler okunur.
    var dragWidget by remember { mutableStateOf<CustomGaugeWidget?>(null) }
    // Kavrama geri bildirimi: parmak bir bileşene değdiğinde kısa bir titreşim,
    // boş alana dokunuşun neden hiçbir şeyi taşımadığını da ayırt eder.
    val haptics = LocalHapticFeedback.current
    // Sürükleme artığı: yerleşim yüzdeleri tam sayı olduğu için her olayda
    // kırpılan ondalık kısım burada birikir. Dizi `remember` ile sabit kaldığı
    // için `pointerInput` bloğu yeniden başlatılmadan güncellenir.
    val dragRemainder = remember { FloatArray(2) }
    val grabAt by rememberUpdatedState<(Float, Float) -> CustomGaugeWidget?> { x, y ->
        draft.nearestFreeformWidget(x, y, BUILDER_PREVIEW_ASPECT)
    }
    val onPreviewDrag by rememberUpdatedState<(Float, Float) -> Unit> { dx, dy ->
        val widget = dragWidget
        if (widget != null) {
            val stepX = CustomGaugeConfig.freeformDragStep(dx, dragRemainder[0])
            val stepY = CustomGaugeConfig.freeformDragStep(dy, dragRemainder[1])
            dragRemainder[0] = stepX.remainder
            dragRemainder[1] = stepY.remainder
            if (stepX.wholePercent != 0 || stepY.wholePercent != 0) {
                updateLayout(widget) { layout ->
                    layout.copy(
                        xPercent = layout.xPercent + stepX.wholePercent,
                        yPercent = layout.yPercent + stepY.wholePercent
                    )
                }
            }
        }
    }

    /**
     * Rastgele bir tasarım üretir: tüm eksenlerden bağımsız seçim yapar, renk paletini
     * ve ölçeği de değiştirir. Amaç, kullanıcıya sıfırdan başlamadan keşfedebileceği
     * uç bir kombinasyon göstermek; hiçbir alan "varsayılan"a geri dönmez.
     */
    fun applyRandomDesign() {
        form = CustomGaugeForm.entries.random()
        typography = CustomGaugeTypography.entries.random()
        backdrop = CustomGaugeBackdrop.entries.random()
        bezel = CustomGaugeBezel.entries.random()
        tickStyle = CustomGaugeTickStyle.entries.random()
        trackStyle = CustomGaugeTrackStyle.entries.random()
        needleStyle = CustomGaugeNeedleStyle.entries.random()
        redlineStyle = CustomGaugeRedlineStyle.entries.random()
        numberStyle = CustomGaugeNumberStyle.entries.random()
        shiftLedShape = CustomGaugeShiftLedShape.entries.random()
        shiftLedCount = Random.nextInt(5, 22)
        shiftLedStart = Random.nextInt(40, 86)
        gearPod = CustomGaugeGearPod.entries.random()
        dockStyle = CustomGaugeDockStyle.entries.random()
        dockColumns = listOf(0, 2, 3, 4, 5, 6).random()
        glowPercent = Random.nextInt(0, 101)
        fontScalePercent = Random.nextInt(12, 31) * 5
        dialSweepDeg = listOf(0, 90, 120, 140, 160, 180, 200, 220, 240, 260, 280, 300, 330).random()
        dialRotationDeg = Random.nextInt(-10, 11) * 6
        dialDirection = CustomGaugeDialDirection.entries.random()
        tickLabelStepRpm = listOf(0, 500, 1000, 1500, 2000, 2500, 3000, 4000).random()
        needleCap = CustomGaugeNeedleCap.entries.random()
        needleWidthPercent = Random.nextInt(10, 51) * 5
        trackThicknessPercent = Random.nextInt(10, 45) * 5
        accentTickEvery = Random.nextInt(0, 9)
        backdropOpacityPercent = Random.nextInt(0, 11) * 10
        edgeGlowPercent = Random.nextInt(0, 11) * 10
        panelEdge = CustomGaugePanelEdge.entries.random()
        unitStyle = CustomGaugeUnitStyle.entries.random()
        ledBrightnessPercent = Random.nextInt(10, 31) * 5
        ledSpacingPercent = Random.nextInt(10, 31) * 5
        dockDivider = CustomGaugeDockDivider.entries.random()
        dockCornerPercent = Random.nextInt(0, 21) * 10
        // İnce ayar katmanı da rastgeleleştirilir: kullanıcı "sürpriz" düğmesiyle
        // yalnızca yapıyı değil tipografiyi, çentik/ibre fiziğini ve renk motorunu da keşfeder.
        detail = CustomGaugeDetail(
            valueFont = CustomGaugeFontFamily.entries.random(),
            labelFont = CustomGaugeFontFamily.entries.random(),
            majorTickEveryRpm = listOf(0, 500, 1000, 1500, 2000, 2500, 3000).random(),
            tickScalePercent = Random.nextInt(10, 41) * 5,
            scaleNumberRadiusPercent = Random.nextInt(14, 27) * 5,
            needleLengthPercent = Random.nextInt(10, 25) * 5,
            capSizePercent = Random.nextInt(10, 51) * 5,
            bezelWidthPercent = Random.nextInt(8, 53) * 5,
            headerScalePercent = Random.nextInt(14, 29) * 5,
            dockHeightPercent = Random.nextInt(12, 31) * 5,
            dockGapPercent = Random.nextInt(0, 11) * 25,
            ledHeightPercent = Random.nextInt(10, 41) * 5,
            ledUnlitOpacityPercent = Random.nextInt(1, 12) * 5,
            ledOrder = CustomGaugeLedOrder.entries.random(),
            ledBlinkAtLimit = Random.nextBoolean(),
            hueShiftDeg = Random.nextInt(-36, 37) * 5,
            saturationPercent = Random.nextInt(8, 41) * 5,
            brightnessPercent = Random.nextInt(10, 37) * 5
        )

        val preset = presets.random()
        paletteName = preset.name
        dayBg = preset.dayBgColorHex
        dayFg = preset.dayPrimaryColorHex
        nightBg = preset.nightBgColorHex
        nightFg = preset.nightPrimaryColorHex
        accent = preset.accentColorHex
        secondary = preset.secondaryColorHex
        tertiary = preset.tertiaryColorHex

        val scale = listOf(
            9000.0 to 7500.0,
            11000.0 to 9500.0,
            13000.0 to 11000.0,
            14500.0 to 12500.0,
            16000.0 to 13500.0
        ).random()
        maxRpm = scale.first
        redlineRpm = scale.second

        widgets = ((CustomGaugeConfig.CORE_WIDGETS + CustomGaugeConfig.DATA_WIDGETS)
            .filter { Random.nextBoolean() } + CustomGaugeWidget.SPEED)
            .toSet()
    }

    val previewSpec = remember(draft) { draft.copy(id = "preview").toDeclarativeSpec(9_999) }
    val previewTelemetry = remember(previewSpec) {
        demoTelemetryFor(previewSpec).copy(
            fuelLevelRatio = 0.66f,
            coolantTempCelsius = 88.0,
            currentGear = 4,
            leanAngleDeg = 21.0,
            peakHoldRpm = previewSpec.gaugeRedlineRpm * 0.90,
            estimatedWheelHorsepower = 43.0,
            estimatedWheelTorqueNm = 37.0,
            longitudinalG = 0.42,
            gpsSatelliteCount = 11,
            gpsHorizontalAccuracyM = 3.5
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF080C12),
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, CcColors.border),
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tr(
                                language,
                                if (initial == null) StringKey.BUILDER_HEADER_NEW else StringKey.BUILDER_HEADER_EDIT
                            ),
                            color = CcColors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "${BUILDER_GROUPS.size} ${tr(language, StringKey.BUILDER_UNIT_GROUP)} · " +
                                "${BUILDER_GROUPS.sumOf { it.sections.size }} ${tr(language, StringKey.BUILDER_UNIT_SECTION)} · " +
                                "${CustomGaugeForm.entries.size} ${tr(language, StringKey.BUILDER_UNIT_FORM)} · " +
                                "${presets.size} ${tr(language, StringKey.BUILDER_UNIT_PALETTE)} · " +
                                "${CustomGaugeConfig.CORE_WIDGETS.size + CustomGaugeConfig.DATA_WIDGETS.size} " +
                                "${tr(language, StringKey.BUILDER_UNIT_COMPONENT)} · " +
                                "28 ${tr(language, StringKey.BUILDER_UNIT_EFFECT)} + " +
                                "${CUSTOM_DETAIL_AXIS_COUNT} ${tr(language, StringKey.BUILDER_UNIT_FINE_AXIS)}",
                            color = CcColors.green.copy(alpha = 0.85f),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            tr(language, StringKey.BUILDER_CLOSE),
                            color = CcColors.muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Yatay ekranda (uygulamanın tek yönü) seçenekler solda, canlı önizleme
                // sağda durur. Tek sütunlu düzende 196dp önizleme, seçenek listesine
                // yalnızca ~30dp kaydırma alanı bırakıyordu; bu iki sütun bunu çözer.
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                Column(
                    modifier = Modifier
                        .weight(1.06f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BuilderModeBar(
                        simple = simpleBuilder,
                        language = language,
                        onModeChange = { simpleBuilder = it }
                    )

                    BuilderGroupStrip(
                        groupId = "kimlik",
                        language = language,
                        simple = simpleBuilder,
                        open = "kimlik" in expandedBuilderGroups,
                        onToggle = { expandedBuilderGroups = toggleBuilderGroup(expandedBuilderGroups, "kimlik") }
                    )

                    BuilderSectionGate("kimlik", "name", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("01", "name", StringKey.BUILDER_SECTION_01, language) {
                            CcTextField(
                                value = name,
                                onValueChange = { name = it.take(28) },
                                placeholder = "Örn: NEBULA 9000",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    BuilderSectionGate("kimlik", "typography", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("02", "typography", StringKey.BUILDER_SECTION_02, language) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CustomGaugeTypography.entries.forEach { t ->
                                    CcChip(
                                        text = t.shortLabel,
                                        selected = typography == t,
                                        onClick = { typography = t },
                                        accent = CcColors.cyan
                                    )
                                }
                            }
                        }
                    }

                    BuilderSectionGate("kimlik", "fonts", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("03", "fonts", StringKey.BUILDER_SECTION_03, language) {
                            BuilderChoiceGroup(
                                title = "RAKAM YAZI TİPİ",
                                items = CustomGaugeFontFamily.entries.map { it to it.label },
                                isSelected = { it == detail.valueFont },
                                onSelect = { font -> detail = detail.copy(valueFont = font) },
                                accent = CcColors.green,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "ETİKET YAZI TİPİ",
                                items = CustomGaugeFontFamily.entries.map { it to it.label },
                                isSelected = { it == detail.labelFont },
                                onSelect = { font -> detail = detail.copy(labelFont = font) },
                                accent = CcColors.cyan,
                                perRow = 5
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderHelpLine(
                                "Otomatik seçiliyken yazı tipi TİPOGRAFİ bölümünden gelir. Diğer aileler Android'in gerçek font aileleridir; cihazda yoksa sistem en yakınını kullanır."
                            )
                        }
                    }

                    BuilderSectionGate("kimlik", "typescale", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("04", "typescale", StringKey.BUILDER_SECTION_04, language) {
                            BuilderSliderRow(
                                title = "YAZI ÖLÇEĞİ",
                                valueLabel = "${fontScalePercent}%",
                                value = fontScalePercent.toFloat(),
                                range = 60f..150f,
                                onChange = { fontScalePercent = it.roundToInt() }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "PARLAKLIK / GLOW",
                                valueLabel = "${glowPercent}%",
                                value = glowPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { glowPercent = it.roundToInt() }
                            )
                        }
                    }

                    BuilderSectionGate("kimlik", "view", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("05", "view", StringKey.BUILDER_SECTION_05, language) {
                            val viewLabels = listOf(
                                "AMBLEM",
                                "SAAT",
                                "BAŞLIK METNİ",
                                "HIZ BİRİMİ",
                                "ÖLÇEK RAKAMLARI",
                                "PEAK İŞARETİ"
                            )
                            ChipRows(
                                items = viewLabels.mapIndexed { index, labelText -> index to labelText },
                                isSelected = { index ->
                                    when (index) {
                                        0 -> showEmblem
                                        1 -> showClock
                                        2 -> showHeaderMeta
                                        3 -> showSpeedUnit
                                        4 -> showScaleNumbers
                                        else -> showPeakMarker
                                    }
                                },
                                onSelect = { index ->
                                    when (index) {
                                        0 -> showEmblem = !showEmblem
                                        1 -> showClock = !showClock
                                        2 -> showHeaderMeta = !showHeaderMeta
                                        3 -> showSpeedUnit = !showSpeedUnit
                                        4 -> showScaleNumbers = !showScaleNumbers
                                        else -> showPeakMarker = !showPeakMarker
                                    }
                                },
                                accent = CcColors.gold,
                                perRow = 3
                            )
                        }
                    }

                    BuilderGroupStrip(
                        groupId = "govde",
                        language = language,
                        simple = simpleBuilder,
                        open = "govde" in expandedBuilderGroups,
                        onToggle = { expandedBuilderGroups = toggleBuilderGroup(expandedBuilderGroups, "govde") }
                    )

                    BuilderSectionGate("govde", "form", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("06", "form", StringKey.BUILDER_SECTION_06, language) {
                            // Dörtlü sıralar iki sütunlu düzende tam sığar; altılı sıralarda
                            // son chip sütun kenarında kırpılıyordu.
                            ChipRows(
                                items = CustomGaugeForm.entries.map { it to it.shortLabel },
                                isSelected = { it == form },
                                onSelect = { form = it },
                                accent = CcColors.green,
                                perRow = 4
                            )
                        }
                    }

                    BuilderSectionGate("govde", "style", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("07", "style", StringKey.BUILDER_SECTION_07, language) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                builderStylePackages.forEach { pkg ->
                                    val selected = backdrop == pkg.backdrop &&
                                        bezel == pkg.bezel &&
                                        tickStyle == pkg.tickStyle &&
                                        trackStyle == pkg.trackStyle &&
                                        needleStyle == pkg.needleStyle &&
                                        redlineStyle == pkg.redlineStyle &&
                                        numberStyle == pkg.numberStyle &&
                                        gearPod == pkg.gearPod &&
                                        dockStyle == pkg.dockStyle
                                    CcChip(
                                        text = pkg.name,
                                        selected = selected,
                                        onClick = {
                                            backdrop = pkg.backdrop
                                            bezel = pkg.bezel
                                            tickStyle = pkg.tickStyle
                                            trackStyle = pkg.trackStyle
                                            needleStyle = pkg.needleStyle
                                            redlineStyle = pkg.redlineStyle
                                            numberStyle = pkg.numberStyle
                                            shiftLedShape = pkg.shiftLedShape
                                            shiftLedCount = pkg.shiftLedCount
                                            shiftLedStart = pkg.shiftLedStart
                                            gearPod = pkg.gearPod
                                            dockStyle = pkg.dockStyle
                                            dockColumns = pkg.dockColumns
                                            glowPercent = pkg.glowPercent
                                            fontScalePercent = pkg.fontScalePercent
                                        },
                                        accent = CcColors.gold
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { applyRandomDesign() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CcColors.cyan,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(tr(language, StringKey.BUILDER_ACTION_SURPRISE), fontWeight = FontWeight.Black, fontSize = 10.sp)
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "≈ " + tr(language, StringKey.BUILDER_COUNT_COMBINATIONS)
                                        .replace("%d", CustomGaugeCatalog.variationSpaceLabel()),
                                    color = CcColors.muted,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    BuilderSectionGate("govde", "texture", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("08", "texture", StringKey.BUILDER_SECTION_08, language) {
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_BODY_BACKDROP),
                                items = CustomGaugeBackdrop.entries.map { it to it.shortLabel },
                                isSelected = { it == backdrop },
                                onSelect = { backdrop = it },
                                accent = CcColors.cyan,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_BODY_BEZEL),
                                items = CustomGaugeBezel.entries.map { it to it.shortLabel },
                                isSelected = { it == bezel },
                                onSelect = { bezel = it },
                                accent = CcColors.cyan,
                                perRow = 4
                            )
                        }
                    }

                    BuilderSectionGate("govde", "depth", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("09", "depth", StringKey.BUILDER_SECTION_09, language) {
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BODY_TEXTURE_OPACITY),
                                valueLabel = "${backdropOpacityPercent}%",
                                value = backdropOpacityPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { backdropOpacityPercent = it.roundToInt() }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BODY_EDGE_GLOW),
                                valueLabel = "${edgeGlowPercent}%",
                                value = edgeGlowPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { edgeGlowPercent = it.roundToInt() }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_BODY_PANEL_EDGE),
                                items = CustomGaugePanelEdge.entries.map { it to it.shortLabel },
                                isSelected = { it == panelEdge },
                                onSelect = { panelEdge = it },
                                accent = CcColors.cyan,
                                perRow = 4
                            )
                        }
                    }

                    BuilderSectionGate("govde", "panel", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("10", "panel", StringKey.BUILDER_SECTION_10, language) {
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BODY_FRAME_WIDTH),
                                valueLabel = "${detail.bezelWidthPercent}%",
                                value = detail.bezelWidthPercent.toFloat(),
                                range = 40f..260f,
                                onChange = { detail = detail.copy(bezelWidthPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BODY_HEADER_BLOCK),
                                valueLabel = "${detail.headerScalePercent}%",
                                value = detail.headerScalePercent.toFloat(),
                                range = 70f..140f,
                                onChange = { detail = detail.copy(headerScalePercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BODY_DOCK_HEIGHT),
                                valueLabel = "${detail.dockHeightPercent}%",
                                value = detail.dockHeightPercent.toFloat(),
                                range = 60f..150f,
                                onChange = { detail = detail.copy(dockHeightPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BODY_CARD_GAP),
                                valueLabel = "${detail.dockGapPercent}%",
                                value = detail.dockGapPercent.toFloat(),
                                range = 0f..250f,
                                onChange = { detail = detail.copy(dockGapPercent = it.roundToInt()) }
                            )
                        }
                    }

                    BuilderGroupStrip(
                        groupId = "olcek",
                        language = language,
                        simple = simpleBuilder,
                        open = "olcek" in expandedBuilderGroups,
                        onToggle = { expandedBuilderGroups = toggleBuilderGroup(expandedBuilderGroups, "olcek") }
                    )

                    BuilderSectionGate("olcek", "range", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("11", "range", StringKey.BUILDER_SECTION_11, language) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    9000.0 to 7500.0,
                                    11000.0 to 9500.0,
                                    13000.0 to 11000.0,
                                    14500.0 to 12500.0,
                                    16000.0 to 13500.0
                                ).forEach { (max, red) ->
                                    val selected = maxRpm == max && redlineRpm == red
                                    CcChip(
                                        text = "${(max / 1000).toInt()}K / ${(red / 1000).toInt()}K",
                                        selected = selected,
                                        onClick = { maxRpm = max; redlineRpm = red },
                                        accent = CcColors.orange
                                    )
                                }
                            }
                        }
                    }

                    BuilderSectionGate("olcek", "scalegeo", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("12", "scalegeo", StringKey.BUILDER_SECTION_12, language) {
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_SCALE_SWEEP),
                                items = listOf(0, 90, 130, 170, 200, 236, 270, 300, 330).map {
                                    it to if (it == 0) "OTO" else "$it°"
                                },
                                isSelected = { it == dialSweepDeg },
                                onSelect = { dialSweepDeg = it },
                                accent = CcColors.orange,
                                perRow = 5,
                                note = axisNote(form, GaugeAxis.DIAL_SWEEP, language),
                                help = layoutHelp(StringKey.BUILDER_SCALE_SWEEP, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_SCALE_ROTATION),
                                valueLabel = if (dialRotationDeg == 0) "0°" else "${dialRotationDeg}°",
                                value = dialRotationDeg.toFloat(),
                                range = -60f..60f,
                                onChange = { dialRotationDeg = it.roundToInt() },
                                note = axisNote(form, GaugeAxis.DIAL_ROTATION, language),
                                help = layoutHelp(StringKey.BUILDER_SCALE_ROTATION, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_SCALE_DIRECTION),
                                items = CustomGaugeDialDirection.entries.map { it to it.shortLabel },
                                isSelected = { it == dialDirection },
                                onSelect = { dialDirection = it },
                                accent = CcColors.orange,
                                perRow = 2,
                                note = axisNote(form, GaugeAxis.DIAL_DIRECTION, language),
                                help = layoutHelp(StringKey.BUILDER_SCALE_DIRECTION, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_SCALE_LABEL_STEP),
                                items = listOf(0, 500, 1000, 1500, 2000, 2500, 3000, 4000).map {
                                    it to when {
                                        it == 0 -> "OTO"
                                        it >= 1000 -> "${it / 1000}K"
                                        else -> "$it"
                                    }
                                },
                                isSelected = { it == tickLabelStepRpm },
                                onSelect = { tickLabelStepRpm = it },
                                accent = CcColors.orange,
                                perRow = 4,
                                help = layoutHelp(StringKey.BUILDER_SCALE_LABEL_STEP, language)
                            )
                            val arcOrRing = form == CustomGaugeForm.ARC_LEFT ||
                                form == CustomGaugeForm.ARC_RIGHT ||
                                form == CustomGaugeForm.RING_LEFT ||
                                form == CustomGaugeForm.RING_RIGHT
                            if (!arcOrRing) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Yay genişliği, ölçek dönüşü ve dönüş yönü yalnızca yay/halka formlarında uygulanır; rakam etiket adımı tüm formlarda geçerlidir.",
                                    color = CcColors.muted.copy(alpha = 0.75f),
                                    fontSize = 9.sp,
                                    lineHeight = 13.sp
                                )
                            }
                        }
                    }

                    BuilderSectionGate("olcek", "band", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("13", "band", StringKey.BUILDER_SECTION_13, language) {
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_BAND_THICKNESS),
                                valueLabel = "${trackThicknessPercent}%",
                                value = trackThicknessPercent.toFloat(),
                                range = 50f..220f,
                                onChange = { trackThicknessPercent = (it / 5f).roundToInt() * 5 },
                                help = layoutHelp(StringKey.BUILDER_BAND_THICKNESS, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderChoiceGroup(
                                title = tr(language, StringKey.BUILDER_BAND_ACCENT_TICK),
                                items = listOf(0, 2, 3, 4, 5, 6, 8, 12).map {
                                    it to if (it == 0) "KAPALI" else "1/$it"
                                },
                                isSelected = { it == accentTickEvery },
                                onSelect = { accentTickEvery = it },
                                accent = CcColors.orange,
                                perRow = 4,
                                help = layoutHelp(StringKey.BUILDER_BAND_ACCENT_TICK, language)
                            )
                        }
                    }

                    BuilderSectionGate("olcek", "arc", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("14", "arc", StringKey.BUILDER_SECTION_14, language) {
                            BuilderChoiceGroup(
                                title = "ÇENTİK STİLİ",
                                items = CustomGaugeTickStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == tickStyle },
                                onSelect = { tickStyle = it },
                                accent = CcColors.orange,
                                perRow = 6
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "DEVİR BANDI",
                                items = CustomGaugeTrackStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == trackStyle },
                                onSelect = { trackStyle = it },
                                accent = CcColors.orange,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "İBRE / UÇ",
                                items = CustomGaugeNeedleStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == needleStyle },
                                onSelect = { needleStyle = it },
                                accent = CcColors.orange,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "KIRMIZI BÖLGE",
                                items = CustomGaugeRedlineStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == redlineStyle },
                                onSelect = { redlineStyle = it },
                                accent = CcColors.red,
                                perRow = 4
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "RAKAM STİLİ",
                                items = CustomGaugeNumberStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == numberStyle },
                                onSelect = { numberStyle = it },
                                accent = CcColors.red,
                                perRow = 4
                            )
                        }
                    }

                    BuilderSectionGate("olcek", "needle", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("15", "needle", StringKey.BUILDER_SECTION_15, language) {
                            BuilderChoiceGroup(
                                title = "İBRE KÖKÜ",
                                items = CustomGaugeNeedleCap.entries.map { it to it.shortLabel },
                                isSelected = { it == needleCap },
                                onSelect = { needleCap = it },
                                accent = CcColors.red,
                                perRow = 5,
                                note = axisNote(form, GaugeAxis.NEEDLE_CAP, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "İBRE KALINLIĞI",
                                valueLabel = "${needleWidthPercent}%",
                                value = needleWidthPercent.toFloat(),
                                range = 50f..250f,
                                onChange = { needleWidthPercent = (it / 5f).roundToInt() * 5 }
                            )
                        }
                    }

                    BuilderSectionGate("olcek", "tick", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("16", "tick", StringKey.BUILDER_SECTION_16, language) {
                            BuilderChoiceGroup(
                                title = "BÜYÜK ÇENTİK ARALIĞI",
                                items = listOf(0, 500, 1000, 1500, 2000, 2500, 3000).map {
                                    it to if (it == 0) "OTO" else "$it"
                                },
                                isSelected = { it == detail.majorTickEveryRpm },
                                onSelect = { step -> detail = detail.copy(majorTickEveryRpm = step) },
                                accent = CcColors.orange,
                                perRow = 7
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "ÇENTİK ÖLÇEĞİ",
                                valueLabel = "${detail.tickScalePercent}%",
                                value = detail.tickScalePercent.toFloat(),
                                range = 50f..200f,
                                onChange = { detail = detail.copy(tickScalePercent = it.roundToInt()) },
                                note = axisNote(form, GaugeAxis.TICK_SCALE, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "RAKAM YARIÇAPI",
                                valueLabel = "${detail.scaleNumberRadiusPercent}%",
                                value = detail.scaleNumberRadiusPercent.toFloat(),
                                range = 70f..130f,
                                onChange = { detail = detail.copy(scaleNumberRadiusPercent = it.roundToInt()) },
                                note = axisNote(form, GaugeAxis.SCALE_RADIUS, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "İBRE UZUNLUĞU",
                                valueLabel = "${detail.needleLengthPercent}%",
                                value = detail.needleLengthPercent.toFloat(),
                                range = 50f..120f,
                                onChange = { detail = detail.copy(needleLengthPercent = it.roundToInt()) },
                                note = axisNote(form, GaugeAxis.NEEDLE_LENGTH, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "İBRE KÖKÜ BOYUTU",
                                valueLabel = "${detail.capSizePercent}%",
                                value = detail.capSizePercent.toFloat(),
                                range = 50f..250f,
                                onChange = { detail = detail.copy(capSizePercent = it.roundToInt()) },
                                note = axisNote(form, GaugeAxis.CAP_SIZE, language)
                            )
                        }
                    }

                    BuilderGroupStrip(
                        groupId = "renk",
                        language = language,
                        simple = simpleBuilder,
                        open = "renk" in expandedBuilderGroups,
                        onToggle = { expandedBuilderGroups = toggleBuilderGroup(expandedBuilderGroups, "renk") }
                    )

                    BuilderSectionGate("renk", "palette", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("17", "palette", StringKey.BUILDER_SECTION_17, language) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                presets.forEach { preset ->
                                    val selected = paletteName == preset.name
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                paletteName = preset.name
                                                dayBg = preset.dayBgColorHex
                                                dayFg = preset.dayPrimaryColorHex
                                                nightBg = preset.nightBgColorHex
                                                nightFg = preset.nightPrimaryColorHex
                                                accent = preset.accentColorHex
                                                secondary = preset.secondaryColorHex
                                                tertiary = preset.tertiaryColorHex
                                            }
                                            .padding(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(Color(preset.dayBgColorHex))
                                                .border(
                                                    if (selected) 3.dp else 1.dp,
                                                    if (selected) Color(preset.accentColorHex) else CcColors.border,
                                                    CircleShape
                                                )
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(4.dp)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(preset.accentColorHex))
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = preset.name,
                                            color = if (selected) CcColors.text else CcColors.muted,
                                            fontSize = 8.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BuilderSectionGate("renk", "colorlab", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("18", "colorlab", StringKey.BUILDER_SECTION_18, language) {
                            Text(
                                text = tr(language, StringKey.BUILDER_NOTE_PALETTE),
                                color = CcColors.muted.copy(alpha = 0.8f),
                                fontSize = 9.sp,
                                lineHeight = 13.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderColorRow(
                                label = "AKSAN",
                                value = accent,
                                swatches = presets.map { it.accentColorHex },
                                onChange = { accent = it }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderColorRow(
                                label = "İKİNCİL",
                                value = secondary,
                                swatches = presets.map { it.secondaryColorHex },
                                onChange = { secondary = it }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderColorRow(
                                label = "ÜÇÜNCÜ",
                                value = tertiary,
                                swatches = presets.map { it.tertiaryColorHex },
                                onChange = { tertiary = it }
                            )
                        }
                    }

                    BuilderSectionGate("renk", "chanbody", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("19", "chanbody", StringKey.BUILDER_SECTION_19, language) {
                            Text(
                                text = tr(language, StringKey.BUILDER_NOTE_CHANNELS),
                                color = CcColors.muted.copy(alpha = 0.8f),
                                fontSize = 9.sp,
                                lineHeight = 13.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "BÜYÜK RAKAMLAR",
                                value = detail.valueColorHex,
                                fallback = dayFg,
                                onChange = { hex -> detail = detail.copy(valueColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "ETİKET · BİRİM",
                                value = detail.labelColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(labelColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "ÇENTİKLER",
                                value = detail.tickColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(tickColorHex = hex) },
                                note = axisNote(form, GaugeAxis.TICK_COLOR, language)
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "İBRE",
                                value = detail.needleColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(needleColorHex = hex) },
                                note = axisNote(form, GaugeAxis.NEEDLE_COLOR, language)
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "BANT DOLGUSU",
                                value = detail.trackColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(trackColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "BOŞ BANT",
                                value = detail.trackEmptyColorHex,
                                fallback = tertiary,
                                onChange = { hex -> detail = detail.copy(trackEmptyColorHex = hex) }
                            )
                        }
                    }

                    BuilderSectionGate("renk", "chandetail", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("20", "chandetail", StringKey.BUILDER_SECTION_20, language) {
                            BuilderChannelColorRow(
                                language = language,
                                label = "KIRMIZI BÖLGE RENGİ",
                                value = detail.redlineColorHex,
                                fallback = 0xFFFF3D2E,
                                onChange = { hex -> detail = detail.copy(redlineColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "TEPE İŞARETİ",
                                value = detail.peakMarkerColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(peakMarkerColorHex = hex) },
                                note = axisNote(form, GaugeAxis.PEAK_MARKER_COLOR, language)
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "VİTES PODU",
                                value = detail.gearPodColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(gearPodColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "VİTES RAKAMI",
                                value = detail.gearTextColorHex,
                                fallback = dayFg,
                                onChange = { hex -> detail = detail.copy(gearTextColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "VERİ KARTI ZEMİNİ",
                                value = detail.panelColorHex,
                                fallback = nightBg,
                                onChange = { hex -> detail = detail.copy(panelColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "ÇERÇEVE",
                                value = detail.bezelColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(bezelColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "DOKU TONU",
                                value = detail.backdropTintColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(backdropTintColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "IŞIMA · HALO",
                                value = detail.glowColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(glowColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "AMBLEM",
                                value = detail.emblemColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(emblemColorHex = hex) }
                            )
                        }
                    }

                    BuilderSectionGate("renk", "engine", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("21", "engine", StringKey.BUILDER_SECTION_21, language) {
                            Text(
                                text = tr(language, StringKey.BUILDER_NOTE_HUE_SHIFT),
                                color = CcColors.muted.copy(alpha = 0.8f),
                                fontSize = 9.sp,
                                lineHeight = 13.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "TON KAYDIRMASI",
                                valueLabel = "${detail.hueShiftDeg}°",
                                value = detail.hueShiftDeg.toFloat(),
                                range = -180f..180f,
                                onChange = {
                                    detail = detail.copy(hueShiftDeg = (it / 5f).roundToInt() * 5)
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "DOYGUNLUK",
                                valueLabel = "%${detail.saturationPercent}",
                                value = detail.saturationPercent.toFloat(),
                                range = 40f..200f,
                                onChange = { detail = detail.copy(saturationPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "PARLAKLIK",
                                valueLabel = "%${detail.brightnessPercent}",
                                value = detail.brightnessPercent.toFloat(),
                                range = 50f..180f,
                                onChange = { detail = detail.copy(brightnessPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { detail = CustomGaugeDetail() },
                                    colors = ButtonDefaults.buttonColors(containerColor = CcColors.panel2),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, CcColors.border),
                                    shape = RoundedCornerShape(7.dp)
                                ) {
                                    Text(
                                        tr(language, StringKey.BUILDER_ACTION_RESET_CHANNELS),
                                        color = CcColors.muted,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    BuilderSectionGate("renk", "led", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("22", "led", StringKey.BUILDER_SECTION_22, language) {
                            BuilderChoiceGroup(
                                title = "LED GEOMETRİSİ",
                                items = CustomGaugeShiftLedShape.entries.map { it to it.shortLabel },
                                isSelected = { it == shiftLedShape },
                                onSelect = { shiftLedShape = it },
                                accent = CcColors.green,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderSliderRow(
                                title = "LED SAYISI",
                                valueLabel = "$shiftLedCount",
                                value = shiftLedCount.toFloat(),
                                range = 5f..21f,
                                onChange = { shiftLedCount = it.roundToInt().coerceIn(5, 21) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "İLK LED EŞİĞİ",
                                valueLabel = "${shiftLedStart}%",
                                value = shiftLedStart.toFloat(),
                                range = 40f..85f,
                                onChange = { shiftLedStart = it.roundToInt().coerceIn(40, 85) }
                            )
                        }
                    }

                    BuilderSectionGate("renk", "ledbright", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("23", "ledbright", StringKey.BUILDER_SECTION_23, language) {
                            BuilderSliderRow(
                                title = "LED PARLAKLIĞI",
                                valueLabel = "${ledBrightnessPercent}%",
                                value = ledBrightnessPercent.toFloat(),
                                range = 50f..150f,
                                onChange = { ledBrightnessPercent = (it / 5f).roundToInt() * 5 }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "LED ARALIĞI",
                                valueLabel = "${ledSpacingPercent}%",
                                value = ledSpacingPercent.toFloat(),
                                range = 50f..150f,
                                onChange = { ledSpacingPercent = (it / 5f).roundToInt() * 5 }
                            )
                        }
                    }

                    BuilderSectionGate("renk", "ledpalette", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("24", "ledpalette", StringKey.BUILDER_SECTION_24, language) {
                            BuilderChannelColorRow(
                                language = language,
                                label = "SÖNÜK LED",
                                value = detail.ledIdleColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(ledIdleColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "ALT BANT LED",
                                value = detail.ledLowColorHex,
                                fallback = accent,
                                onChange = { hex -> detail = detail.copy(ledLowColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "ORTA BANT LED",
                                value = detail.ledMidColorHex,
                                fallback = secondary,
                                onChange = { hex -> detail = detail.copy(ledMidColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChannelColorRow(
                                language = language,
                                label = "KIRMIZI BANT LED",
                                value = detail.ledHighColorHex,
                                fallback = 0xFFFF3D2E,
                                onChange = { hex -> detail = detail.copy(ledHighColorHex = hex) }
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "DOLUM YÖNÜ",
                                items = CustomGaugeLedOrder.entries.map { it to it.label },
                                isSelected = { it == detail.ledOrder },
                                onSelect = { order -> detail = detail.copy(ledOrder = order) },
                                accent = CcColors.cyan,
                                perRow = 4
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "LED YÜKSEKLİĞİ",
                                valueLabel = "${detail.ledHeightPercent}%",
                                value = detail.ledHeightPercent.toFloat(),
                                range = 50f..200f,
                                onChange = { detail = detail.copy(ledHeightPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "SÖNÜK LED OPAKLIĞI",
                                valueLabel = "%${detail.ledUnlitOpacityPercent}",
                                value = detail.ledUnlitOpacityPercent.toFloat(),
                                range = 5f..60f,
                                onChange = { detail = detail.copy(ledUnlitOpacityPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CcChip(
                                    text = tr(language, StringKey.BUILDER_LED_BLINK_LIMIT),
                                    selected = detail.ledBlinkAtLimit,
                                    onClick = {
                                        detail = detail.copy(ledBlinkAtLimit = !detail.ledBlinkAtLimit)
                                    },
                                    accent = CcColors.orange
                                )
                            }
                        }
                    }

                    BuilderSectionGate("renk", "atmosfer", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("32", "atmosfer", StringKey.BUILDER_SECTION_32, language) {
                            BuilderChoiceGroup(
                                title = "STİL KİTİ",
                                items = CustomGaugeStyleKit.entries.map { it to it.label },
                                isSelected = { false },
                                onSelect = { kit -> detail = kit.applyTo(detail) },
                                accent = CcColors.cyan,
                                perRow = 3,
                                note = "Kit, aşağıdaki atmosfer değerlerini tek dokunuşla yazar; sonra elle ince ayar yapabilirsin."
                            )
                            val advisorNotes = GaugeDesignAdvisor.analyze(draft)
                            if (advisorNotes.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "TASARIM DANIŞMANI",
                                    color = CcColors.muted.copy(alpha = 0.9f),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                                advisorNotes.forEach { note ->
                                    val tone = when (note.severity) {
                                        GaugeAdvisorSeverity.CRITICAL -> CcColors.red
                                        GaugeAdvisorSeverity.WARNING -> CcColors.orange
                                        GaugeAdvisorSeverity.INFO -> CcColors.cyan
                                    }
                                    Text(
                                        text = "• " + if (language == AppLanguage.TR) {
                                            note.messageTr
                                        } else {
                                            note.messageEn
                                        },
                                        color = tone,
                                        fontSize = 9.sp,
                                        lineHeight = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            BuilderSliderRow(
                                title = "CAM YANSIMASI",
                                valueLabel = "%${detail.glassSheenPercent}",
                                value = detail.glassSheenPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(glassSheenPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "VİNYET",
                                valueLabel = "%${detail.vignettePercent}",
                                value = detail.vignettePercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(vignettePercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "TARAMA ÇİZGİLERİ",
                                valueLabel = "%${detail.scanlinePercent}",
                                value = detail.scanlinePercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(scanlinePercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "FİLM GRENİ",
                                valueLabel = "%${detail.grainPercent}",
                                value = detail.grainPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(grainPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "KART KÖŞESİ",
                                valueLabel = "%${detail.panelCornerPercent}",
                                value = detail.panelCornerPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(panelCornerPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "KART GÖLGESİ",
                                valueLabel = "%${detail.panelShadowPercent}",
                                value = detail.panelShadowPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(panelShadowPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "LED HALESİ",
                                valueLabel = "%${detail.ledBloomPercent}",
                                value = detail.ledBloomPercent.toFloat(),
                                range = 0f..250f,
                                onChange = { detail = detail.copy(ledBloomPercent = it.roundToInt()) }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = "BAŞLIK IŞIMASI",
                                valueLabel = "%${detail.headerGlowPercent}",
                                value = detail.headerGlowPercent.toFloat(),
                                range = 0f..100f,
                                onChange = { detail = detail.copy(headerGlowPercent = it.roundToInt()) }
                            )
                        }
                    }

                    BuilderGroupStrip(
                        groupId = "veri",
                        language = language,
                        simple = simpleBuilder,
                        open = "veri" in expandedBuilderGroups,
                        onToggle = { expandedBuilderGroups = toggleBuilderGroup(expandedBuilderGroups, "veri") }
                    )

                    BuilderSectionGate("veri", "core", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("25", "core", StringKey.BUILDER_SECTION_25, language) {
                            ChipRows(
                                items = CustomGaugeConfig.CORE_WIDGETS.map { it to it.localizedLabel(language) },
                                isSelected = { it in widgets },
                                onSelect = { widget -> widgets = widgets.toggle(widget) },
                                accent = CcColors.cyan,
                                perRow = 4
                            )
                            // Çekirdek bir rakam kapatıldığında kadranda ne kaybolduğunu
                            // söyle: kilit yok, yalnızca bilgi. Kullanıcı bilerek kapattıysa
                            // uyarıyı görüp devam eder; kazara kapattıysa geri açar.
                            // Liste `CustomGaugeConfig.hiddenCoreReadouts` içinde: yeni bir
                            // çekirdek bileşen eklendiğinde uyarı kendiliğinden kapsar.
                            val missingReadouts = draft.hiddenCoreReadouts
                            if (missingReadouts.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = tr(language, StringKey.BUILDER_HIDDEN_READOUTS).replace(
                                        "%s",
                                        missingReadouts.joinToString(" · ") {
                                            it.localizedLabel(language)
                                        }
                                    ),
                                    color = CcColors.orange.copy(alpha = 0.9f),
                                    fontSize = 9.sp,
                                    lineHeight = 13.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    BuilderSectionGate("veri", "data", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("26", "data", StringKey.BUILDER_SECTION_26, language) {
                            ChipRows(
                                items = CustomGaugeConfig.DATA_WIDGETS.map { it to it.localizedLabel(language) },
                                isSelected = { it in widgets },
                                onSelect = { widget -> widgets = widgets.toggle(widget) },
                                accent = CcColors.gold,
                                perRow = 6
                            )
                        }
                    }

                    BuilderSectionGate("veri", "gearpod", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("27", "gearpod", StringKey.BUILDER_SECTION_27, language) {
                            BuilderChoiceGroup(
                                title = "VİTES ROZETİ",
                                items = CustomGaugeGearPod.entries.map { it to it.shortLabel },
                                isSelected = { it == gearPod },
                                onSelect = { gearPod = it },
                                accent = CcColors.cyan,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "VERİ KARTI STİLİ",
                                items = CustomGaugeDockStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == dockStyle },
                                onSelect = { dockStyle = it },
                                accent = CcColors.cyan,
                                perRow = 5
                            )
                            Spacer(Modifier.height(8.dp))
                            BuilderChoiceGroup(
                                title = "KART KOLONU",
                                items = listOf(0, 2, 3, 4, 5, 6).map {
                                    it to if (it == 0) "OTO" else it.toString()
                                },
                                isSelected = { it == dockColumns },
                                onSelect = { dockColumns = it },
                                accent = CcColors.cyan,
                                perRow = 6
                            )
                        }
                    }

                    BuilderSectionGate("veri", "speedtype", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("28", "speedtype", StringKey.BUILDER_SECTION_28, language) {
                            BuilderChoiceGroup(
                                title = "BİRİM YAZIMI",
                                items = CustomGaugeUnitStyle.entries.map { it to it.shortLabel },
                                isSelected = { it == unitStyle },
                                onSelect = { unitStyle = it },
                                accent = CcColors.gold,
                                perRow = 5
                            )
                        }
                    }

                    BuilderSectionGate("veri", "card", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("29", "card", StringKey.BUILDER_SECTION_29, language) {
                            BuilderSliderRow(
                                title = "KART KÖŞE YARIÇAPI",
                                valueLabel = "${dockCornerPercent}%",
                                value = dockCornerPercent.toFloat(),
                                range = 0f..200f,
                                onChange = { dockCornerPercent = (it / 10f).roundToInt() * 10 }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderChoiceGroup(
                                title = "KART AYIRICI",
                                items = CustomGaugeDockDivider.entries.map { it to it.shortLabel },
                                isSelected = { it == dockDivider },
                                onSelect = { dockDivider = it },
                                accent = CcColors.cyan,
                                perRow = 4
                            )
                        }
                    }

                    BuilderGroupStrip(
                        groupId = "yerlesim",
                        language = language,
                        simple = simpleBuilder,
                        open = "yerlesim" in expandedBuilderGroups,
                        onToggle = { expandedBuilderGroups = toggleBuilderGroup(expandedBuilderGroups, "yerlesim") }
                    )

                    BuilderSectionGate("yerlesim", "freeform", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("30", "freeform", StringKey.BUILDER_SECTION_30, language) {
                            CcSwitchRow(
                                title = tr(language, StringKey.BUILDER_LAYOUT_FREEFORM),
                                description = tr(language, StringKey.BUILDER_LAYOUT_FREEFORM_HINT),
                                checked = freeformLayout,
                                onChange = { enabled -> freeformLayout = enabled }
                            )
                            Spacer(Modifier.height(6.dp))
                            CcSwitchRow(
                                title = tr(language, StringKey.BUILDER_LAYOUT_BODY),
                                description = tr(language, StringKey.BUILDER_LAYOUT_BODY_HINT),
                                checked = showGaugeBody,
                                onChange = { showGaugeBody = it }
                            )
                            if (freeformLayout && widgets.isNotEmpty()) {
                                val editing = layoutOrDefault(selectedLayoutWidget)
                                Spacer(Modifier.height(8.dp))
                                BuilderChoiceGroup(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_EDIT_WIDGET),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_EDIT_WIDGET, language),
                                    items = widgets.map { it to it.localizedLabel(language) },
                                    isSelected = { it == selectedLayoutWidget },
                                    onSelect = { selectedLayoutWidget = it },
                                    accent = CcColors.cyan,
                                    perRow = 4
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = tr(language, StringKey.BUILDER_LAYOUT_HINT),
                                    color = CcColors.muted.copy(alpha = 0.8f),
                                    fontSize = 9.sp,
                                    lineHeight = 13.sp
                                )
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_X),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_X, language),
                                    valueLabel = "${editing.xPercent}%",
                                    value = editing.xPercent.toFloat(),
                                    range = 0f..100f,
                                    onChange = { v ->
                                        updateLayout(selectedLayoutWidget) { it.copy(xPercent = v.roundToInt()) }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_Y),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_Y, language),
                                    valueLabel = "${editing.yPercent}%",
                                    value = editing.yPercent.toFloat(),
                                    range = 0f..100f,
                                    onChange = { v ->
                                        updateLayout(selectedLayoutWidget) { it.copy(yPercent = v.roundToInt()) }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_SCALE),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_SCALE, language),
                                    valueLabel = "${editing.scalePercent}%",
                                    value = editing.scalePercent.toFloat(),
                                    range = 40f..260f,
                                    onChange = { v ->
                                        updateLayout(selectedLayoutWidget) {
                                            it.copy(scalePercent = (v / 5f).roundToInt() * 5)
                                        }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_ROTATION),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_ROTATION, language),
                                    valueLabel = "${editing.rotationDeg}°",
                                    value = editing.rotationDeg.toFloat(),
                                    range = -180f..180f,
                                    onChange = { v ->
                                        updateLayout(selectedLayoutWidget) {
                                            it.copy(rotationDeg = (v / 5f).roundToInt() * 5)
                                        }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_SKEW),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_SKEW, language),
                                    valueLabel = "${editing.skewDeg}°",
                                    value = editing.skewDeg.toFloat(),
                                    range = -45f..45f,
                                    onChange = { v ->
                                        updateLayout(selectedLayoutWidget) {
                                            it.copy(skewDeg = v.roundToInt())
                                        }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_OPACITY),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_OPACITY, language),
                                    valueLabel = "${editing.opacityPercent}%",
                                    value = editing.opacityPercent.toFloat(),
                                    range = 15f..100f,
                                    onChange = { v ->
                                        updateLayout(selectedLayoutWidget) {
                                            it.copy(opacityPercent = (v / 5f).roundToInt() * 5)
                                        }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = {
                                            widgetLayouts = widgetLayouts.filterNot {
                                                it.widget == selectedLayoutWidget
                                            }
                                        }
                                    ) {
                                        Text(
                                            tr(language, StringKey.BUILDER_LAYOUT_RESET_WIDGET),
                                            color = CcColors.orange,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            // Tüm kayıtları silmek, bileşenleri formun
                                            // otomatik ızgarasına bırakır; varsayılanlar
                                            // kopyalanmış olsaydı sonraki ızgara
                                            // iyileştirmeleri eski tasarımlara ulaşmazdı.
                                            widgetLayouts = emptyList()
                                        }
                                    ) {
                                        Text(
                                            tr(language, StringKey.BUILDER_LAYOUT_RESET_ALL),
                                            color = CcColors.cyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    BuilderSectionGate("yerlesim", "geometry", expandedBuilderGroups, simpleBuilder) {
                        BuilderSection("31", "geometry", StringKey.BUILDER_SECTION_31, language) {
                            CcSwitchRow(
                                title = tr(language, StringKey.BUILDER_LAYOUT_START_ANGLE_TOGGLE),
                                description = tr(language, StringKey.BUILDER_LAYOUT_START_ANGLE_HINT),
                                checked = dialStartAngleDeg >= 0,
                                onChange = { dialStartAngleDeg = if (it) 135 else -1 }
                            )
                            if (dialStartAngleDeg >= 0) {
                                Spacer(Modifier.height(6.dp))
                                BuilderSliderRow(
                                    title = tr(language, StringKey.BUILDER_LAYOUT_START_ANGLE),
                                    help = layoutHelp(StringKey.BUILDER_LAYOUT_START_ANGLE, language),
                                    valueLabel = "${dialStartAngleDeg}°",
                                    value = dialStartAngleDeg.toFloat(),
                                    range = 0f..359f,
                                    onChange = {
                                        dialStartAngleDeg = (it / 5f).roundToInt() * 5
                                    },
                                    note = axisNote(form, GaugeAxis.DIAL_START_ANGLE, language)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_LAYOUT_RADIUS),
                                help = layoutHelp(StringKey.BUILDER_LAYOUT_RADIUS, language),
                                valueLabel = "${dialRadiusPercent}%",
                                value = dialRadiusPercent.toFloat(),
                                range = 50f..150f,
                                onChange = {
                                    dialRadiusPercent = (it / 5f).roundToInt() * 5
                                },
                                note = axisNote(form, GaugeAxis.DIAL_RADIUS, language)
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_LAYOUT_SHIFT_X),
                                help = layoutHelp(StringKey.BUILDER_LAYOUT_SHIFT_X, language),
                                valueLabel = "${dialCenterXPercent}%",
                                value = dialCenterXPercent.toFloat(),
                                range = -30f..30f,
                                onChange = { dialCenterXPercent = it.roundToInt() }
                            )
                            Spacer(Modifier.height(6.dp))
                            BuilderSliderRow(
                                title = tr(language, StringKey.BUILDER_LAYOUT_SHIFT_Y),
                                help = layoutHelp(StringKey.BUILDER_LAYOUT_SHIFT_Y, language),
                                valueLabel = "${dialCenterYPercent}%",
                                value = dialCenterYPercent.toFloat(),
                                range = -30f..30f,
                                onChange = { dialCenterYPercent = it.roundToInt() }
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = tr(language, StringKey.BUILDER_LAYOUT_GEOMETRY_NOTE),
                                color = CcColors.muted.copy(alpha = 0.75f),
                                fontSize = 9.sp,
                                lineHeight = 13.sp
                            )
                        }
                    }


                    Text(
                        text = tr(language, StringKey.BUILDER_NOTE_GALLERY),
                        color = CcColors.muted.copy(alpha = 0.75f),
                        fontSize = 9.sp,
                        lineHeight = 13.sp
                    )
                }

                    Column(
                        modifier = Modifier
                            .weight(0.94f)
                            .fillMaxHeight()
                            .padding(top = 2.dp, end = 16.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(BUILDER_PREVIEW_ASPECT)
                                .onSizeChanged { previewSize = it }
                                .pointerInput(freeformLayout, previewSize) {
                                    if (!freeformLayout ||
                                        previewSize.width == 0 ||
                                        previewSize.height == 0
                                    ) {
                                        return@pointerInput
                                    }
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            // Artık önceki sürüklemeden taşınmaz:
                                            // yeni dokunuş her zaman sıfırdan sayar.
                                            dragRemainder[0] = 0f
                                            dragRemainder[1] = 0f
                                            val hit = grabAt(
                                                offset.x / previewSize.width * 100f,
                                                offset.y / previewSize.height * 100f
                                            )
                                            dragWidget = hit
                                            // Seçim parmağın altındaki bileşene geçer; kaydırıcılar
                                            // ve alt bilgi satırı aynı bileşeni gösterir.
                                            if (hit != null) {
                                                selectedLayoutWidget = hit
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                        },
                                        onDragEnd = {
                                            dragWidget = null
                                            dragRemainder[0] = 0f
                                            dragRemainder[1] = 0f
                                        },
                                        onDragCancel = {
                                            dragWidget = null
                                            dragRemainder[0] = 0f
                                            dragRemainder[1] = 0f
                                        }
                                    ) { change, dragAmount ->
                                        change.consume()
                                        onPreviewDrag(
                                            dragAmount.x / previewSize.width * 100f,
                                            dragAmount.y / previewSize.height * 100f
                                        )
                                    }
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black)
                                .border(
                                    1.dp,
                                    if (freeformLayout) CcColors.cyan.copy(alpha = 0.65f) else CcColors.border,
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            OemClusterCanvasRenderer(
                                spec = previewSpec,
                                subModeIndex = 0,
                                telemetry = previewTelemetry,
                                rpmScalingMode = com.oemcluster.pro.domain.RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE,
                                wheelieDisplayMode = com.oemcluster.pro.domain.WheelieGaugeDisplayMode.HIDDEN_OEM_PURE,
                                useMph = false,
                                useFahrenheit = false,
                                clock24h = true,
                                fuelUnitCode = "l100km",
                                chromaKeyGreenScreen = false,
                                oledPixelShiftOffset = Offset.Zero,
                                language = AppLanguage.TR,
                                tripKm = 148.4,
                                odometerKm = 12_480.0,
                                sessionKm = 63.2,
                                tripBKm = 402.7,
                                showStatusRail = true,
                                activeBike = null,
                                best0to60Sec = 2.71,
                                best0to100Sec = 4.42,
                                peakSpeedKmh = 214.0,
                                peakLeanLeftDeg = 41.0,
                                peakLeanRightDeg = 46.0,
                                avgSpeedKmh = 71.0,
                                rideTimeSeconds = 3_320.0,
                                gpsHudEnabled = true,
                                gpsState = com.oemcluster.pro.domain.GpsSpeedUiState(
                                    hasFix = true,
                                    bearingDeg = 42.0,
                                    satelliteCount = 11,
                                    horizontalAccuracyM = 3.5
                                ),
                                modifier = Modifier.fillMaxSize()
                            )
                            // Serbest yerleşimde seçili bileşenin merkezini işaretle:
                            // sürükleme artık parmağın altındaki bileşene geçtiği için
                            // kullanıcı hangi bileşeni tuttuğunu önizlemede görmeli.
                            if (freeformLayout) {
                                val marker = layoutOrDefault(selectedLayoutWidget)
                                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                                    val cx = size.width * marker.xPercent / 100f
                                    val cy = size.height * marker.yPercent / 100f
                                    val radius = size.minDimension * 0.035f
                                    val ink = CcColors.cyan.copy(alpha = 0.85f)
                                    drawCircle(
                                        color = ink,
                                        radius = radius,
                                        center = Offset(cx, cy),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                                            width = size.minDimension * 0.006f
                                        )
                                    )
                                    drawLine(
                                        ink,
                                        Offset(cx - radius * 1.8f, cy),
                                        Offset(cx + radius * 1.8f, cy),
                                        strokeWidth = size.minDimension * 0.006f
                                    )
                                    drawLine(
                                        ink,
                                        Offset(cx, cy - radius * 1.8f),
                                        Offset(cx, cy + radius * 1.8f),
                                        strokeWidth = size.minDimension * 0.006f
                                    )
                                }
                            }
                        }
                        Text(
                            text = tr(language, StringKey.BUILDER_PREVIEW_LIVE),
                            color = CcColors.green.copy(alpha = 0.9f),
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        )
                        Text(
                            text = "${form.shortLabel}  ·  ${typography.shortLabel}  ·  ${backdrop.shortLabel}  ·  ${bezel.shortLabel}",
                            color = CcColors.text,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${(maxRpm / 1000).toInt()}K / ${(redlineRpm / 1000).toInt()}K  ·  " +
                                tr(language, StringKey.BUILDER_COUNT_READOUTS)
                                    .replace("%d", widgets.size.toString()),
                            color = CcColors.muted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        if (freeformLayout) {
                            val previewLayout = layoutOrDefault(selectedLayoutWidget)
                            Text(
                                text = "${tr(language, StringKey.BUILDER_DRAG_PREFIX)}: ${selectedLayoutWidget.localizedLabel(language)}  ·  X ${previewLayout.xPercent}%  ·  Y ${previewLayout.yPercent}%  ·  ${previewLayout.rotationDeg}°  ·  ${tr(language, StringKey.BUILDER_DRAG_SKEW)} ${previewLayout.skewDeg}°",
                                color = CcColors.cyan.copy(alpha = 0.9f),
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = tr(language, StringKey.BUILDER_PREVIEW_ASPECT),
                            color = CcColors.muted.copy(alpha = 0.7f),
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr(language, StringKey.BUILDER_COUNT_READOUTS_UPPER)
                            .replace("%d", widgets.size.toString()),
                        color = CcColors.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) {
                        Text(tr(language, StringKey.BUILDER_ACTION_CANCEL), color = CcColors.muted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { onSave(draft) },
                        enabled = name.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CcColors.green,
                            contentColor = Color.Black,
                            disabledContainerColor = CcColors.panel2,
                            disabledContentColor = CcColors.muted
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (initial == null) tr(language, StringKey.BUILDER_ACTION_SAVE_SELECT)
                            else tr(language, StringKey.BUILDER_ACTION_UPDATE),
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bileşen adının ekran dili karşılığı.
 *
 * `CustomGaugeWidget.label` katalogda Türkçe kalır (kayıt değil, yalnızca görünüm);
 * seçim çipleri, eksik bileşen uyarısı ve sürükleme satırı bu yardımcıyı okur, böylece
 * ad ekran diline döner. `BuilderLocalizationCoverageTest` her `BUILDER_WIDGET_*`
 * anahtarının atölyede okunduğunu doğrular.
 */
private fun CustomGaugeWidget.localizedLabel(language: AppLanguage): String =
    tr(
        language,
        when (this) {
            CustomGaugeWidget.SPEED -> StringKey.BUILDER_WIDGET_SPEED
            CustomGaugeWidget.GEAR -> StringKey.BUILDER_WIDGET_GEAR
            CustomGaugeWidget.RPM_DIGITAL -> StringKey.BUILDER_WIDGET_RPM_DIGITAL
            CustomGaugeWidget.SHIFT_LEDS -> StringKey.BUILDER_WIDGET_SHIFT_LEDS
            CustomGaugeWidget.FUEL -> StringKey.BUILDER_WIDGET_FUEL
            CustomGaugeWidget.TEMP -> StringKey.BUILDER_WIDGET_TEMP
            CustomGaugeWidget.RANGE -> StringKey.BUILDER_WIDGET_RANGE
            CustomGaugeWidget.ODO -> StringKey.BUILDER_WIDGET_ODO
            CustomGaugeWidget.TRIP -> StringKey.BUILDER_WIDGET_TRIP
            CustomGaugeWidget.CLOCK -> StringKey.BUILDER_WIDGET_CLOCK
            CustomGaugeWidget.LEAN -> StringKey.BUILDER_WIDGET_LEAN
            CustomGaugeWidget.VOLTAGE -> StringKey.BUILDER_WIDGET_VOLTAGE
            CustomGaugeWidget.RIDE_TIME -> StringKey.BUILDER_WIDGET_RIDE_TIME
            CustomGaugeWidget.BEST_0_100 -> StringKey.BUILDER_WIDGET_BEST_0_100
            CustomGaugeWidget.AVG_SPEED -> StringKey.BUILDER_WIDGET_AVG_SPEED
            CustomGaugeWidget.PEAK_RPM -> StringKey.BUILDER_WIDGET_PEAK_RPM
            CustomGaugeWidget.INSTANT_FUEL -> StringKey.BUILDER_WIDGET_INSTANT_FUEL
            CustomGaugeWidget.AVG_FUEL -> StringKey.BUILDER_WIDGET_AVG_FUEL
            CustomGaugeWidget.TRIP_B -> StringKey.BUILDER_WIDGET_TRIP_B
            CustomGaugeWidget.SESSION -> StringKey.BUILDER_WIDGET_SESSION
            CustomGaugeWidget.PEAK_SPEED -> StringKey.BUILDER_WIDGET_PEAK_SPEED
            CustomGaugeWidget.PEAK_LEAN -> StringKey.BUILDER_WIDGET_PEAK_LEAN
            CustomGaugeWidget.POWER_HP -> StringKey.BUILDER_WIDGET_POWER_HP
            CustomGaugeWidget.TORQUE_NM -> StringKey.BUILDER_WIDGET_TORQUE_NM
            CustomGaugeWidget.ACCEL_G -> StringKey.BUILDER_WIDGET_ACCEL_G
            CustomGaugeWidget.SHIFT_HINT -> StringKey.BUILDER_WIDGET_SHIFT_HINT
            CustomGaugeWidget.WHEELIE_TIME -> StringKey.BUILDER_WIDGET_WHEELIE_TIME
            CustomGaugeWidget.WHEELIE_MAX -> StringKey.BUILDER_WIDGET_WHEELIE_MAX
            CustomGaugeWidget.FUEL_BAR -> StringKey.BUILDER_WIDGET_FUEL_BAR
            CustomGaugeWidget.GPS_ACCURACY -> StringKey.BUILDER_WIDGET_GPS_ACCURACY
            CustomGaugeWidget.SATELLITES -> StringKey.BUILDER_WIDGET_SATELLITES
            CustomGaugeWidget.HEADING -> StringKey.BUILDER_WIDGET_HEADING
        }
    )

/**
 * Atölyedeki her ayarın tek satırlık açıklaması.
 *
 * Anahtar, denetimin görünen başlığıdır: bölüm başlığı, seçenek grubu başlığı,
 * kaydırıcı başlığı veya renk kanalı etiketi. Yeni bir denetim eklendiğinde
 * yalnızca buraya bir satır yazmak yeterlidir; karşılığı olmayan başlık
 * açıklamasız kalır, hata vermez.
 */
private val builderHelp: Map<String, String> = mapOf(
    // 01–08 · temel kimlik
    "GÖSTERGE ADI" to "Kadranın galeride ve üst başlıkta görünen adı. En fazla 28 karakter.",
    "YAPI · FORMAN" to "Devir göstergesinin iskeleti: yay, çubuk, dikey, halka, merdiven, sütun veya nokta matrisi.",
    "TİPOGRAFİ" to "Rakam ve etiketlerin yazı ailesi. RACING ayrıca tüm rakamları eğik çizer.",
    "PALET" to "23 hazır renk paketinden biri. Seçim gündüz/gece zeminini ve üç aksan rengini birlikte kurar.",
    "DEVİR ÖLÇEĞİ" to "Kadranın maksimum devri ve kırmızı bölgenin başladığı devir. Motor profiline göre seç.",
    "ÇEKİRDEK BİLEŞENLER" to "Hız, vites, dijital devir ve shift LED'leri gibi gövdeye bağlı ana bileşenler.",
    "VERİ BİLEŞENLERİ" to "Yakıt, sıcaklık, menzil, tur, saat ve performans kartları. Seçtiklerin alt panelde veya serbest yerleşimde çizilir.",
    "STİL PAKETİ · SÜRPRİZ" to "Doku, çerçeve, ibre ve panel stilini birlikte değiştiren hazır paketler; SÜRPRİZ rastgele bir kombinasyon üretir.",

    // 09–14 · görsel dil
    "DOKU · ÇERÇEVE" to "Arka plan dokusu ve panel çerçevesi; kadranın malzeme hissini belirler.",
    "ARKA PLAN DOKUSU" to "Zeminin deseni: düz, karbon, fırçalı, ızgara, nokta, petek, tarama, vinyet, gradyan veya çapraz.",
    "PANEL ÇERÇEVESİ" to "Kadranı çevreleyen çerçevenin biçimi ve kalınlığı.",
    "ÖLÇEK · BAND · İBRE" to "Çentik, devir bandı, ibre, kırmızı bölge ve rakam stillerinin tamamı.",
    "ÇENTİK STİLİ" to "Ölçek çentiklerinin biçimi: yok, sade, çift, nokta veya ok.",
    "DEVİR BANDI" to "Devir göstergesinin arkasındaki renkli bandın stili: segment, dolu, noktalı, blok veya taralı.",
    "İBRE / UÇ" to "İbre gövdesi ve ucunun biçimi: yok, ince, konik, parlak veya kama.",
    "KIRMIZI BÖLGE" to "Kırmızı bölgenin deseni: düz, zebra, glow veya kesik.",
    "RAKAM STİLİ" to "Büyük rakamların dolgusu: düz, kontur, glow veya çift gölge.",
    "YAZI ÖLÇEĞİ" to "Tüm rakam ve etiketlerin boyutu. %100 formun kendi ölçüsüdür.",
    "PARLAKLIK / GLOW" to "Aksan renklerinin ışıma gücü. Yükseldikçe neon etkisi artar.",
    "SHIFT LED" to "Vites uyarı LED şeridinin geometrisi, sayısı ve yanmaya başladığı devir.",
    "LED GEOMETRİSİ" to "Her LED'in biçimi: bar, yuvarlak, kare, şev veya elmas.",
    "LED SAYISI" to "Şeritteki LED sayısı (5–21). Devir aralığı bu sayıya eşit bölünür.",
    "İLK LED EŞİĞİ" to "İlk LED'in yanmaya başladığı devir oranı. %85 geç, %40 erken uyarı demektir.",
    "VİTES PODU · ALT PANEL" to "Vites rozetinin kabuğu ve alttaki veri kartlarının yerleşimi.",
    "VİTES ROZETİ" to "Vites rakamının kabuğu: sade, altıgen, yuvarlak, kare veya kalkan.",
    "VERİ KARTI STİLİ" to "Alt paneldeki veri kartlarının biçimi: düz, hap, kırık, alt çizgi veya hayalet.",
    "KART KOLONU" to "Veri kartlarının kaç kolonda dizileceği. OTO, kart sayısına göre kendisi seçer.",
    "GÖRÜNÜM ANAHTARLARI" to "Her chip bir öğeyi açar/kapatır: amblem, saat, başlık metni, hız birimi, ölçek rakamları, peak işareti.",

    // 15–22 · ince ayar
    "AKSAN" to "Ana vurgu rengi: ibre, aktif LED'ler ve öne çıkan rakamlar.",
    "İKİNCİL" to "İkincil vurgu: ikinci seri, bazı çentikler ve dengeleyici öğeler.",
    "ÜÇÜNCÜ" to "Üçüncü vurgu: yardımcı çizgiler, rozet kenarları ve doku detayları.",
    "ÖLÇEK GEOMETRİSİ · YÖN" to "Yayın genişliği, dönüşü, yönü ve rakam etiketlerinin sıklığı.",
    "YAY GENİŞLİĞİ" to "Yayın kaç derece açıldığı. OTO, formun kendi genişliğini kullanır.",
    "ÖLÇEK DÖNÜŞÜ" to "Tüm ölçeği saat yönünde/tersine döndürür; başlangıç ve bitiş birlikte kayar.",
    "DÖNÜŞ YÖNÜ" to "İbre ve dolgunun saat yönünde mi, tersine mi ilerleyeceği.",
    "RAKAM ETİKET ADIMI" to "Ölçekte kaç devirde bir rakam yazılacağı. OTO, çentik sıklığından türetir.",
    "İBRE FİZİĞİ · KÖK SÜSÜ" to "İbrenin kök kapağı ve kalınlığı.",
    "İBRE KÖKÜ" to "İbrenin döndüğü merkezdeki kapağın biçimi: yok, nokta, halka, artı veya altıgen.",
    "İBRE KALINLIĞI" to "İbre gövdesinin kalınlığı. %100 formun kendi ölçüsüdür.",
    "BAND KALINLIĞI · ÇENTİK VURGUSU" to "Devir bandının kalınlığı ve vurgulu çentik sıklığı.",
    "DEVİR BANDI KALINLIĞI" to "Devir bandının kalınlığı. Yükseldikçe ibre bandın içinde daha dolgun durur.",
    "VURGULU ÇENTİK" to "Kaç çentikte bir uzun/vurgulu çentik çizileceği; KAPALI hepsini eşit bırakır.",
    "DERİNLİK · KENAR IŞIĞI" to "Doku opaklığı, dış kenar ışıması ve panel kenar çizgisi.",
    "DOKU OPAKLIK" to "Arka plan dokusunun yoğunluğu. %0 dokuyu tamamen gizler.",
    "KENAR IŞIĞI" to "Panelin dış kenarındaki aksan ışımasının gücü.",
    "PANEL KENAR ÇİZGİSİ" to "Vurgu çizgisinin hangi kenarda olacağı: yok, üst, alt, sol veya sağ.",
    "HIZ BİRİMİ TİPOGRAFİSİ" to "Hızın yanındaki birim yazımı: düz, eğik çizgili, parantezli veya gizli.",
    "BİRİM YAZIMI" to "km/h yazımının biçimi: düz, bölü, parantez, dikey veya gizli.",
    "SHIFT LED PARLAKLIĞI · ARALIĞI" to "LED'lerin parlaklığı ve birbirine olan mesafesi.",
    "LED PARLAKLIĞI" to "Yanan LED'lerin ışık gücü. %100 dengeli, üstü daha agresif görünür.",
    "LED ARALIĞI" to "LED genişliği ve aralarındaki boşluk; şeridin toplam uzunluğunu değiştirmez.",
    "VERİ KARTI KÖŞESİ · AYIRICI" to "Veri kartlarının köşe yuvarlaklığı ve kartlar arası ayırıcı.",
    "KART KÖŞE YARIÇAPI" to "Kart köşelerinin yuvarlaklığı. HAP stilinde daima tam yuvarlaktır.",
    "KART AYIRICI" to "Kartlar arasına çizilen ayırıcının biçimi: yok, çizgi, nokta veya gradyan.",

    // 23–24 · serbest yerleşim ve elle geometri
    "DÜZENLENEN BİLEŞEN" to "Aşağıdaki kaydırıcıların hangi bileşene uygulanacağını seçer.",
    "YATAY KONUM" to "Bileşenin merkezinin yatay konumu. %0 sol kenar, %100 sağ kenar.",
    "DİKEY KONUM" to "Bileşenin merkezinin dikey konumu. %0 üst kenar, %100 alt kenar.",
    "ÖLÇEK" to "Bileşenin boyutu. %100 formun kendi ölçüsü, %40–%260 arası serbest.",
    "DÖNÜŞ" to "Bileşeni kendi merkezi etrafında döndürür (-180°…180°).",
    "EĞİKLİK" to "Bileşeni yatayda yatırır. Negatif sola, pozitif sağa; italik rakam etkisi verir.",
    "OPAKLIK" to "Bileşenin saydamlığı. %15'e kadar soluklaştırıp arka plana gömebilirsin.",
    "ELLE GEOMETRİ · AÇI" to "Yay ve halkanın yarıçapı, başlangıç açısı ve gövde merkezi.",
    "BAŞLANGIÇ AÇISI" to "Yayın başladığı açı (0° sağ, 90° aşağı). Kapalıyken formun kendi açısı kullanılır.",
    "YAY / HALKA YARIÇAPI" to "Yay veya halkanın yarıçapı. %100 formun kendi yarıçapıdır.",
    "YATAY MERKEZ KAYMASI" to "Tüm gövdeyi yatayda kaydırır. Serbest yerleşimdeki bileşenler etkilenmez.",
    "DİKEY MERKEZ KAYMASI" to "Tüm gövdeyi dikeyde kaydırır. Serbest yerleşimdeki bileşenler etkilenmez.",

    // 25–31 · kanal renkleri, yazı tipi aileleri, geometri ve renk motoru
    "BÜYÜK RAKAMLAR" to "Hız, devir ve vites rakamlarının rengi. OTO, paletin ön plan rengini kullanır.",
    "ETİKET · BİRİM" to "Küçük etiketlerin, birimlerin ve rakam altı yazıların rengi. OTO, paletin soluk rengini kullanır.",
    "ÇENTİKLER" to "Ölçek çentiklerinin rengi. OTO aksan rengini izler.",
    "İBRE" to "İbre gövdesi ve uç işaretçisinin rengi. OTO aksan rengini izler.",
    "BANT DOLGUSU" to "Devir bandının dolan kısmının rengi. OTO aksan rengini izler.",
    "BOŞ BANT" to "Devrin henüz doldurmadığı bandın rengi. OTO üçüncül rengi izler.",
    "KIRMIZI BÖLGE RENGİ" to "Kırmızı bölge bandının rengi. OTO sistem kırmızısını kullanır; yakıt/sıcaklık alarm kiremitleri bu renkten etkilenmez.",
    "TEPE İŞARETİ" to "Peak-hold işaretçisinin rengi. OTO aksan rengini izler.",
    "VİTES PODU" to "Vites rozetinin gövde rengi. OTO aksan rengini izler.",
    "VİTES RAKAMI" to "Vites rakamının rengi. OTO paletin ön plan rengini kullanır.",
    "VERİ KARTI ZEMİNİ" to "Alt paneldeki veri kartlarının zemin rengi. OTO paletin panel rengini kullanır.",
    "ÇERÇEVE" to "Panel çerçevesinin çizgi rengi. OTO aksan rengini izler.",
    "DOKU TONU" to "Arka plan dokusunun rengi. OTO aksan rengini izler.",
    "IŞIMA · HALO" to "Kenar ışıması ve parlama halesinin rengi. OTO aksan rengini izler.",
    "AMBLEM" to "Üst soldaki amblem halkasının rengi. OTO aksan rengini izler.",
    "SÖNÜK LED" to "Yanmayan LED'lerin rengi; saydamlığı ayrı eksendir. OTO aksan rengini izler.",
    "ALT BANT LED" to "Devrin ilk bandında (%55'e kadar) yanan LED'lerin rengi. OTO aksan rengini izler.",
    "ORTA BANT LED" to "Orta bantta (%55–%82) yanan LED'lerin rengi. OTO ikincil rengi izler.",
    "KIRMIZI BANT LED" to "Kırmızı bölgede (%82+) yanan LED'lerin rengi. OTO sistem kırmızısını kullanır.",
    "DOLUM YÖNÜ" to "LED şeridinin hangi uçtan dolacağı: soldan sağa, sağdan sola, ortadan dışa veya uçlardan ortaya.",
    "LED YÜKSEKLİĞİ" to "LED'lerin yüksekliği. %100 mevcut ölçü; yükseldikçe şerit kalınlaşır.",
    "SÖNÜK LED OPAKLIĞI" to "Yanmayan LED'lerin saydamlığı. Düşük değer şeridi daha boş gösterir.",
    "RAKAM YAZI TİPİ" to "Büyük rakamların gerçek yazı tipi ailesi. OTO, TİPOGRAFİ bölümünün kişiliğini kullanır.",
    "ETİKET YAZI TİPİ" to "Etiket ve birimlerin yazı tipi ailesi. OTO, TİPOGRAFİ bölümünün kişiliğini kullanır.",
    "BÜYÜK ÇENTİK ARALIĞI" to "Uzun çentiklerin kaç devirde bir çizileceği. OTO, formun kendi aralığını kullanır; dikey çift kolon, merdiven, sütun ve nokta matrisi formlarında rakam merdiveni 5 etikete sabittir.",
    "ÇENTİK ÖLÇEĞİ" to "Tüm çentiklerin uzunluk ve kalınlık ölçeği. %100 formun kendi ölçüsüdür.",
    "RAKAM YARIÇAPI" to "Ölçek rakamlarının merkezden uzaklığı. %100 formun kendi yarıçapıdır.",
    "İBRE UZUNLUĞU" to "İbrenin kökten ucuna kadar uzunluğu. %100 formun kendi ölçüsüdür.",
    "İBRE KÖKÜ BOYUTU" to "İbre kökündeki kapağın boyutu. %100 formun kendi ölçüsüdür.",
    "ÇERÇEVE KALINLIĞI" to "Panel çerçevesinin çizgi kalınlığı. Yalnızca çizgi çizen çerçeve stillerinde görünür.",
    "BAŞLIK BLOĞU" to "Ad, meta satırı, saat ve kırmızı çizgi yazısının toplu ölçeği.",
    "ALT PANEL YÜKSEKLİĞİ" to "Alttaki veri kartı bandının yüksekliği. Kartlar bu banda sığdırılır.",
    "KARTLAR ARASI BOŞLUK" to "Veri kartları arasındaki boşluk; %0 kartları bitişik çizer.",
    "TON KAYDIRMASI" to "Aksan üçlüsünün tüm tonlarını birlikte döndürür. Sabitlediğin kanal renkleri etkilenmez.",
    "DOYGUNLUK" to "Aksan üçlüsünün renk doygunluğu. %100 mevcut renk; altı soluk, üstü daha canlı.",
    "PARLAKLIK" to "Aksan üçlüsünün parlaklığı. Yükseldikçe renkler aydınlanır, düştükçe koyulaşır."
)

/**
 * Serbest yerleşim denetimlerinin İngilizce yardım kopyası.
 *
 * [builderHelp] Türkçe görünen etiketle anahtarlanır; etiket çevrilince arama
 * eşleşmez ve yardım satırı kaybolurdu. Bölüm yardımındaki `sectionHelpEn`
 * sözleşmesi burada da geçerli: çeviri gelene kadar İngilizce kopya gösterilir,
 * çevrilmiş başlığın altına Türkçe paragraf konmaz.
 */
private val layoutHelpEn: Map<StringKey, String> = mapOf(
    StringKey.BUILDER_LAYOUT_EDIT_WIDGET to
        "Chooses which component the sliders below apply to.",
    StringKey.BUILDER_LAYOUT_X to
        "Horizontal position of the component centre. 0 % is the left edge, 100 % the right edge.",
    StringKey.BUILDER_LAYOUT_Y to
        "Vertical position of the component centre. 0 % is the top edge, 100 % the bottom edge.",
    StringKey.BUILDER_LAYOUT_SCALE to
        "Size of the component. 100 % is the form's own size; 40–260 % is free.",
    StringKey.BUILDER_LAYOUT_ROTATION to
        "Rotates the component around its own centre (−180°…180°).",
    StringKey.BUILDER_LAYOUT_SKEW to
        "Leans the component horizontally. Negative to the left, positive to the right; gives an italic digit effect.",
    StringKey.BUILDER_LAYOUT_OPACITY to
        "Transparency of the component. Fade it down to 15 % to blend it into the background.",
    StringKey.BUILDER_LAYOUT_START_ANGLE to
        "Angle where the arc starts (0° right, 90° down). When off, the form's own angle is used.",
    StringKey.BUILDER_LAYOUT_RADIUS to
        "Radius of the arc or ring. 100 % is the form's own radius.",
    StringKey.BUILDER_LAYOUT_SHIFT_X to
        "Shifts the whole body horizontally. Free-placed components are not affected.",
    StringKey.BUILDER_LAYOUT_SHIFT_Y to
        "Shifts the whole body vertically. Free-placed components are not affected.",
    StringKey.BUILDER_SCALE_SWEEP to
        "How many degrees the arc opens. AUTO uses the form's own width.",
    StringKey.BUILDER_SCALE_ROTATION to
        "Rotates the whole scale clockwise or counter-clockwise; start and end move together.",
    StringKey.BUILDER_SCALE_DIRECTION to
        "Whether the needle and the fill advance clockwise or counter-clockwise.",
    StringKey.BUILDER_SCALE_LABEL_STEP to
        "Every how many RPM a number is printed on the scale. AUTO derives it from the tick density.",
    StringKey.BUILDER_BAND_THICKNESS to
        "Thickness of the RPM band. As it grows the needle sits fuller inside the band.",
    StringKey.BUILDER_BAND_ACCENT_TICK to
        "Every how many ticks a long, accented tick is drawn; OFF leaves them all equal."
)

/** Türkçe yardımı Türkçe katalogdan, diğer dillerde İngilizce kopyadan okur. */
private fun layoutHelp(key: StringKey, language: AppLanguage): String? =
    if (language == AppLanguage.TR) builderHelp[tr(AppLanguage.TR, key)] else layoutHelpEn[key]

/**
 * Bölüm başlığı açıklamaları — anahtar artık görünen başlık değil, [BuilderSectionGate]
 * kimliğidir; başlık çevrildiğinde açıklama kaybolmaz.
 */
private val sectionHelpTr: Map<String, String> = mapOf(
    "name" to "Kadranın galeride ve üst başlıkta görünen adı. En fazla 28 karakter.",
    "typography" to "Rakam ve etiketlerin yazı ailesi. RACING ayrıca tüm rakamları eğik çizer.",
    "view" to "Her chip bir öğeyi açar/kapatır: amblem, saat, başlık metni, hız birimi, ölçek rakamları, peak işareti.",
    "form" to "Devir göstergesinin iskeleti: yay, çubuk, dikey, halka, merdiven, sütun veya nokta matrisi.",
    "style" to "Doku, çerçeve, ibre ve panel stilini birlikte değiştiren hazır paketler; SÜRPRİZ rastgele bir kombinasyon üretir.",
    "texture" to "Arka plan dokusu ve panel çerçevesi; kadranın malzeme hissini belirler.",
    "depth" to "Doku opaklığı, dış kenar ışıması ve panel kenar çizgisi.",
    "range" to "Kadranın maksimum devri ve kırmızı bölgenin başladığı devir. Motor profiline göre seç.",
    "scalegeo" to "Yayın genişliği, dönüşü, yönü ve rakam etiketlerinin sıklığı.",
    "band" to "Devir bandının kalınlığı ve vurgulu çentik sıklığı.",
    "arc" to "Çentik, devir bandı, ibre, kırmızı bölge ve rakam stillerinin tamamı.",
    "needle" to "İbrenin kök kapağı ve kalınlığı.",
    "palette" to "23 hazır renk paketinden biri. Seçim gündüz/gece zeminini ve üç aksan rengini birlikte kurar.",
    "led" to "Vites uyarı LED şeridinin geometrisi, sayısı ve yanmaya başladığı devir.",
    "ledbright" to "LED'lerin parlaklığı ve birbirine olan mesafesi.",
    "core" to "Hız, vites, dijital devir ve shift LED'leri gibi gövdeye bağlı ana bileşenler.",
    "data" to "Yakıt, sıcaklık, menzil, tur, saat ve performans kartları. Seçtiklerin alt panelde veya serbest yerleşimde çizilir.",
    "gearpod" to "Vites rozetinin kabuğu ve alttaki veri kartlarının yerleşimi.",
    "speedtype" to "Hızın yanındaki birim yazımı: düz, eğik çizgili, parantezli veya gizli.",
    "card" to "Veri kartlarının köşe yuvarlaklığı ve kartlar arası ayırıcı.",
    "freeform" to "Bileşenleri sürükleyerek taşı; ölçek, dönüş, eğiklik ve opaklığı ayrı ayrı ayarla.",
    "geometry" to "Yay ve halkanın yarıçapı, başlangıç açısı ve gövde merkezi."
)

/** Bölüm açıklamalarının İngilizce kopyası; TR dışındaki diller buradan okur. */
private val sectionHelpEn: Map<String, String> = mapOf(
    "name" to "The name the gauge shows in the gallery and the header. 28 characters max.",
    "typography" to "Font family for digits and labels. RACING also draws every digit in italics.",
    "view" to "Each switch toggles one item: emblem, clock, header text, speed unit, scale numbers, peak marker.",
    "form" to "The skeleton of the tachometer: arc, bar, vertical, ring, staircase, column or dot matrix.",
    "style" to "Ready packs that change texture, frame, needle and panel style together; SURPRISE builds a random combination.",
    "texture" to "Background texture and panel frame; they set the material feel of the gauge.",
    "depth" to "Texture opacity, outer edge glow and the panel edge line.",
    "range" to "Maximum RPM of the gauge and where the red zone starts. Pick it from the bike profile.",
    "scalegeo" to "Arc width, rotation, direction and how often number labels appear.",
    "band" to "RPM band thickness and how often a tick is emphasised.",
    "arc" to "Ticks, RPM band, needle, red zone and number styles in one place.",
    "needle" to "The needle hub cap and its thickness.",
    "palette" to "One of 23 ready color packs. A pick sets the day/night background and the three accent colors together.",
    "led" to "Geometry, count and start RPM of the shift warning LED strip.",
    "ledbright" to "LED brightness and the gap between them.",
    "core" to "Core widgets bound to the body: speed, gear, digital RPM and shift LEDs.",
    "data" to "Fuel, temperature, range, trip, clock and performance cards. The ones you pick draw in the bottom panel or in free placement.",
    "gearpod" to "Shell of the gear badge and the layout of the data cards below it.",
    "speedtype" to "How the unit next to the speed reads: plain, slash, brackets or hidden.",
    "card" to "Corner rounding of the data cards and the divider between them.",
    "freeform" to "Drag widgets to move them; set scale, rotation, skew and opacity one by one.",
    "geometry" to "Radius of the arc and ring, the start angle and the body center."
)

/** Katalogdan tek satır çeviri. */
private fun tr(language: AppLanguage, key: StringKey): String =
    LocalizationManager.getString(key, language)

/** Bölüm açıklaması: TR metni Türkçe katalogdan, diğer diller İngilizce kopyadan gelir. */
private fun sectionHelp(sectionId: String, language: AppLanguage): String? =
    if (language == AppLanguage.TR) sectionHelpTr[sectionId] else sectionHelpEn[sectionId]

/** Ayar açıklamasını çizer: soluk, küçük ve en fazla iki satır. */
@Composable
private fun BuilderHelpLine(text: String) {
    Text(
        text = text,
        color = CcColors.muted.copy(alpha = 0.78f),
        fontSize = 8.5.sp,
        lineHeight = 12.sp,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Kaydırıcı + otomatik açıklama. Başlık [builderHelp] haritasında varsa
 * açıklama kendiliğinden çizilir; çağrı yerinde metin tekrarı olmaz.
 */
/**
 * Seçili form [axis] eksenini çizmiyorsa satırın altına düşen uyarı; çiziyorsa `null`.
 *
 * Uyarı kontrolü kilitlemez: değer saklanır ve kullanıcı formu değiştirdiğinde hemen
 * görünür olur. Amaç, çevirdiğinde hiçbir şeyin değişmediği bir ayarı sessiz bırakmamak.
 */
private fun axisNote(form: CustomGaugeForm, axis: GaugeAxis, language: AppLanguage): String? =
    if (GaugeCapabilities.applies(form, axis)) null
    else tr(language, StringKey.BUILDER_AXIS_BLIND)

@Composable
private fun BuilderSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    note: String? = null,
    help: String? = builderHelp[title]
) {
    CcSliderRow(
        title = title,
        valueLabel = valueLabel,
        value = value,
        range = range,
        onChange = onChange,
        help = help,
        note = note
    )
}

@Composable
private fun BuilderSection(
    index: String,
    sectionId: String,
    titleKey: StringKey,
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val title = tr(language, titleKey)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = index,
                color = CcColors.green,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = CcColors.text,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(CcColors.border)
            )
        }
        sectionHelp(sectionId, language)?.let {
            Spacer(Modifier.height(4.dp))
            BuilderHelpLine(it)
        }
        Spacer(Modifier.height(6.dp))
        content()
    }
}

// ---------------------------------------------------------------------------
// ATÖLYE GEZİNMESİ — altı grup, Basit/Uzman anahtarı
// ---------------------------------------------------------------------------

/**
 * Bölümlerin mantıksal grubu. [sections] kimlikleri [BuilderSectionGate]
 * çağrılarındaki kimliklerle birebir eşleşir; grup sırası ekrandaki sıradır.
 */
private data class BuilderGroupSpec(
    val id: String,
    val ordinal: String,
    val titleKey: StringKey,
    val subtitleKey: StringKey,
    val sections: List<String>
)

private val BUILDER_GROUPS: List<BuilderGroupSpec> = listOf(
    BuilderGroupSpec(
        "kimlik", "I", StringKey.BUILDER_GROUP_IDENTITY, StringKey.BUILDER_GROUP_IDENTITY_SUB,
        listOf("name", "typography", "fonts", "typescale", "view")
    ),
    BuilderGroupSpec(
        "govde", "II", StringKey.BUILDER_GROUP_BODY, StringKey.BUILDER_GROUP_BODY_SUB,
        listOf("form", "style", "texture", "depth", "panel")
    ),
    BuilderGroupSpec(
        "olcek", "III", StringKey.BUILDER_GROUP_SCALE, StringKey.BUILDER_GROUP_SCALE_SUB,
        listOf("range", "scalegeo", "band", "arc", "needle", "tick")
    ),
    BuilderGroupSpec(
        "renk", "IV", StringKey.BUILDER_GROUP_COLOR, StringKey.BUILDER_GROUP_COLOR_SUB,
        listOf("palette", "colorlab", "chanbody", "chandetail", "engine", "led", "ledbright", "ledpalette", "atmosfer")
    ),
    BuilderGroupSpec(
        "veri", "V", StringKey.BUILDER_GROUP_DATA, StringKey.BUILDER_GROUP_DATA_SUB,
        listOf("core", "data", "gearpod", "speedtype", "card")
    ),
    BuilderGroupSpec(
        "yerlesim", "VI", StringKey.BUILDER_GROUP_LAYOUT, StringKey.BUILDER_GROUP_LAYOUT_SUB,
        listOf("freeform", "geometry")
    )
)

/**
 * Önizleme kutusunun en-boy oranı. Hem çizim kutusu hem serbest yerleşim isabet
 * testi aynı sayıyı kullanır; ayrı yazılsalardı dokunma noktası bileşenlerden
 * kayardı.
 */
private const val BUILDER_PREVIEW_ASPECT = 2.15f

/** Basit modda görünen bölümler: günlük kullanımın tamamı, ince ayarın hiçbiri. */
private val SIMPLE_BUILDER_SECTIONS: Set<String> = setOf(
    "name", "typography", "view", "form", "style",
    "range", "palette", "led", "core", "data", "freeform"
)

private fun toggleBuilderGroup(current: Set<String>, id: String): Set<String> =
    if (id in current) current - id else current + id

/** Bölüm kapısı: kapalı grup ya da Basit modda gizlenen bölüm hiç çizilmez. */
@Composable
private fun BuilderSectionGate(
    group: String,
    section: String,
    expanded: Set<String>,
    simple: Boolean,
    content: @Composable () -> Unit
) {
    if (group !in expanded) return
    if (simple && section !in SIMPLE_BUILDER_SECTIONS) return
    content()
}

/** Grup şeridi: aç/kapat, bölüm sayısı ve Basit modda görünürlük. */
@Composable
private fun BuilderGroupStrip(
    groupId: String,
    language: AppLanguage,
    simple: Boolean,
    open: Boolean,
    onToggle: () -> Unit
) {
    val group = BUILDER_GROUPS.firstOrNull { it.id == groupId } ?: return
    // Basit modda hiç görünür bölümü olmayan grubun başlığı da çizilmez.
    if (simple && group.sections.none { it in SIMPLE_BUILDER_SECTIONS }) return
    val sectionCount =
        if (simple) group.sections.count { it in SIMPLE_BUILDER_SECTIONS }
        else group.sections.size
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(if (open) CcColors.panel2 else Color.Transparent)
            .clickable { onToggle() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = group.ordinal,
                color = CcColors.orange,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(22.dp)
            )
            Text(
                text = tr(language, group.titleKey),
                color = CcColors.text,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (open) "▲" else "▼",
                color = CcColors.muted.copy(alpha = 0.7f),
                fontSize = 9.sp
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${tr(language, group.subtitleKey)}  ·  $sectionCount ${tr(language, StringKey.BUILDER_UNIT_SECTION_LC)}",
            color = CcColors.muted.copy(alpha = 0.7f),
            fontSize = 8.5.sp
        )
    }
}

/** Basit / Uzman anahtarı: 11 kontrol ile 32 bölüm arasında geçiş. */
@Composable
private fun BuilderModeBar(
    simple: Boolean,
    language: AppLanguage,
    onModeChange: (Boolean) -> Unit
) {
    val total = BUILDER_GROUPS.sumOf { it.sections.size }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CcColors.panel2)
            .padding(10.dp)
    ) {
        Text(
            text = tr(language, StringKey.BUILDER_MODE_TITLE),
            color = CcColors.muted,
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CcChip(
                text = "${tr(language, StringKey.BUILDER_MODE_SIMPLE)} · " +
                    "${SIMPLE_BUILDER_SECTIONS.size} ${tr(language, StringKey.BUILDER_UNIT_CONTROL)}",
                selected = simple,
                onClick = { onModeChange(true) },
                accent = CcColors.green
            )
            CcChip(
                text = "${tr(language, StringKey.BUILDER_MODE_EXPERT)} · " +
                    "$total ${tr(language, StringKey.BUILDER_UNIT_SECTION)}",
                selected = !simple,
                onClick = { onModeChange(false) },
                accent = CcColors.orange
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = tr(
                language,
                if (simple) StringKey.BUILDER_MODE_SIMPLE_HINT else StringKey.BUILDER_MODE_EXPERT_HINT
            ),
            color = CcColors.muted.copy(alpha = 0.75f),
            fontSize = 8.5.sp,
            lineHeight = 11.sp
        )
    }
}

/**
 * Seçenekleri satırlara böler; her satır yatay kaydırılabilir, böylece dar telefonda
 * bile tüm bileşenler tek elle erişilebilir kalır.
 */
@Composable
private fun <T> ChipRows(
    items: List<Pair<T, String>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    accent: Color,
    perRow: Int = 6
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(perRow).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { (value, label) ->
                    CcChip(
                        text = label,
                        selected = isSelected(value),
                        onClick = { onSelect(value) },
                        accent = accent
                    )
                }
            }
        }
    }
}

private fun Set<CustomGaugeWidget>.toggle(widget: CustomGaugeWidget): Set<CustomGaugeWidget> =
    if (contains(widget)) this - widget else this + widget

/**
 * Başlıklı seçenek grubu: küçük etiket + kaydırılabilir chip satırları.
 * Atölyedeki tüm çoklu seçim eksenleri bu tek bileşeni kullanır.
 */
@Composable
private fun <T> BuilderChoiceGroup(
    title: String,
    items: List<Pair<T, String>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    accent: Color,
    perRow: Int = 5,
    note: String? = null,
    help: String? = builderHelp[title]
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = CcColors.muted.copy(alpha = 0.9f),
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp
        )
        help?.let { BuilderHelpLine(it) }
        ChipRows(
            items = items,
            isSelected = isSelected,
            onSelect = onSelect,
            accent = accent,
            perRow = perRow
        )
        if (note != null) {
            Text(
                text = note,
                color = CcColors.orange,
                fontSize = 8.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Tek bir renk kanalı: mevcut renk önizlemesi, 16 paletin aynı kanalından gelen
 * hazır renkler ve serbest hex girişi. Palet değişse bile kanal bağımsız kalır.
 */
@Composable
private fun BuilderColorRow(
    label: String,
    value: Long,
    swatches: List<Long>,
    onChange: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(value))
                    .border(1.dp, CcColors.border, CircleShape)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                color = CcColors.muted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.Bold
            )
        }
        builderHelp[label]?.let { BuilderHelpLine(it) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            swatches.distinct().forEach { hex ->
                val selected = hex == value
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) Color.White else CcColors.border,
                            shape = CircleShape
                        )
                        .clickable { onChange(hex) }
                )
            }
        }
        HexColorField(value = value, onChange = onChange)
    }
}

/** Serbest renk girişi: "#RRGGBB" veya "#AARRGGBB" kabul eder, geçersizde beklemede kalır. */
@Composable
private fun HexColorField(
    value: Long,
    onChange: (Long) -> Unit
) {
    var text by remember(value) { mutableStateOf(formatArgbHex(value)) }
    CcTextField(
        value = text,
        onValueChange = { input ->
            val cleaned = input.uppercase().filter { it.isDigit() || it in 'A'..'F' || it == '#' }.take(9)
            text = cleaned
            parseArgbHex(cleaned)?.let(onChange)
        },
        placeholder = "#AARRGGBB",
        modifier = Modifier.fillMaxWidth()
    )
}

private fun formatArgbHex(value: Long): String = "#" + value.toUInt().toString(16).uppercase().padStart(8, '0')
private fun parseArgbHex(input: String): Long? {
    val raw = input.removePrefix("#")
    if (raw.length != 6 && raw.length != 8) return null
    val parsed = raw.toLongOrNull(16) ?: return null
    return if (raw.length == 6) 0xFF000000L or parsed else parsed
}

/**
 * Atölyenin alt bilgisinde yazan ince ayar ekseni sayısı.
 *
 * 19 kanal rengi + 2 yazı tipi ailesi + 9 geometri + 4 LED davranışı + 3 renk
 * motoru ekseni = 37. Sayı tek yerde durur; yeni eksen eklenince burada güncellenir.
 */
private const val CUSTOM_DETAIL_AXIS_COUNT = 37

/**
 * Kanal renk satırlarının ortak örnek paleti.
 *
 * Tüm hazır paletlerin üç aksanı + nötr uçlar: kullanıcı çoğu durumda başka bir
 * paletin rengini tek dokunuşla kanala taşımak ister, hex yazmak zorunda kalmasın.
 */
private val builderInkSwatches: List<Long> = (
    CustomGaugeCatalog.palettePresets.flatMap {
        listOf(it.accentColorHex, it.secondaryColorHex, it.tertiaryColorHex)
    } + listOf(
        0xFFFFFFFF, 0xFFD5DEEA, 0xFF8A93A5, 0xFF394052, 0xFF000000,
        0xFFFF3D2E, 0xFFFF8A00, 0xFFFFC400, 0xFF00E676, 0xFF00E5FF, 0xFF7C4DFF
    )
).distinct()

/**
 * `null` kabul edebilen kanal renk seçici.
 *
 * OTO seçiliyken ilgili öğe paletin rengini kullanır ve `null` kaydedilir; bu
 * yüzden satırın başında ayrı bir OTO çipi vardır. Diğer tüm davranış (örnekler
 * + serbest hex) [BuilderColorRow] ile aynıdır.
 */
@Composable
private fun BuilderChannelColorRow(
    language: AppLanguage,
    label: String,
    value: Long?,
    fallback: Long,
    onChange: (Long?) -> Unit,
    note: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CcChip(
                text = "OTO",
                selected = value == null,
                onClick = { onChange(null) },
                accent = CcColors.green
            )
            CcChip(
                text = tr(language, StringKey.BUILDER_CHANNEL_PINNED),
                selected = value != null,
                onClick = { onChange(fallback) },
                accent = CcColors.orange
            )
        }
        BuilderColorRow(
            label = label,
            value = value ?: fallback,
            swatches = builderInkSwatches,
            onChange = { onChange(it) }
        )
        if (note != null) {
            Text(
                text = note,
                color = CcColors.orange,
                fontSize = 8.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Atölyenin tek dokunuşla uyguladığı hazır efekt kombinasyonu. */
private data class BuilderStylePackage(
    val name: String,
    val backdrop: CustomGaugeBackdrop,
    val bezel: CustomGaugeBezel,
    val tickStyle: CustomGaugeTickStyle,
    val trackStyle: CustomGaugeTrackStyle,
    val needleStyle: CustomGaugeNeedleStyle,
    val redlineStyle: CustomGaugeRedlineStyle,
    val numberStyle: CustomGaugeNumberStyle,
    val shiftLedShape: CustomGaugeShiftLedShape,
    val shiftLedCount: Int,
    val shiftLedStart: Int,
    val gearPod: CustomGaugeGearPod,
    val dockStyle: CustomGaugeDockStyle,
    val dockColumns: Int,
    val glowPercent: Int,
    val fontScalePercent: Int
)

/**
 * Stil paketleri; her biri farklı bir kadran ailesini temsil eder. Form, tipografi ve
 * renk bilinçli olarak dışarıda bırakılmıştır: kullanıcı paketi yapısını bozmadan uygular.
 */
private val builderStylePackages: List<BuilderStylePackage> = listOf(
    BuilderStylePackage(
        "TFT RACE", CustomGaugeBackdrop.VIGNETTE, CustomGaugeBezel.CORNER_BRACKETS,
        CustomGaugeTickStyle.MAJOR_MINOR, CustomGaugeTrackStyle.SEGMENTED,
        CustomGaugeNeedleStyle.GLOW_DOT, CustomGaugeRedlineStyle.GLOW,
        CustomGaugeNumberStyle.SOLID, CustomGaugeShiftLedShape.DIAMOND,
        15, 58, CustomGaugeGearPod.HEX, CustomGaugeDockStyle.FLAT, 4, 75, 104
    ),
    BuilderStylePackage(
        "ANALOG KLASİK", CustomGaugeBackdrop.SOLID, CustomGaugeBezel.DOUBLE_LINE,
        CustomGaugeTickStyle.DOTTED, CustomGaugeTrackStyle.SOLID,
        CustomGaugeNeedleStyle.TAPERED, CustomGaugeRedlineStyle.SOLID,
        CustomGaugeNumberStyle.DUAL_SHADOW, CustomGaugeShiftLedShape.ROUND,
        9, 70, CustomGaugeGearPod.NONE, CustomGaugeDockStyle.UNDERLINE, 0, 30, 110
    ),
    BuilderStylePackage(
        "RALLY", CustomGaugeBackdrop.HEX_MESH, CustomGaugeBezel.TICK_RING,
        CustomGaugeTickStyle.CHEVRON, CustomGaugeTrackStyle.BLOCK,
        CustomGaugeNeedleStyle.THIN, CustomGaugeRedlineStyle.DASHED,
        CustomGaugeNumberStyle.SOLID, CustomGaugeShiftLedShape.SQUARE,
        11, 55, CustomGaugeGearPod.ROUND, CustomGaugeDockStyle.CHAMFER, 4, 50, 100
    ),
    BuilderStylePackage(
        "LCD MATRIX", CustomGaugeBackdrop.SCANLINES, CustomGaugeBezel.PIXEL_BORDER,
        CustomGaugeTickStyle.PIXEL, CustomGaugeTrackStyle.HATCHED,
        CustomGaugeNeedleStyle.NONE, CustomGaugeRedlineStyle.GLOW,
        CustomGaugeNumberStyle.GLOW, CustomGaugeShiftLedShape.BAR,
        19, 60, CustomGaugeGearPod.HEX, CustomGaugeDockStyle.GHOST, 6, 85, 100
    ),
    BuilderStylePackage(
        "NEON STREET", CustomGaugeBackdrop.GRADIENT, CustomGaugeBezel.THIN_LINE,
        CustomGaugeTickStyle.DOTTED, CustomGaugeTrackStyle.SEGMENTED,
        CustomGaugeNeedleStyle.WEDGE, CustomGaugeRedlineStyle.ZEBRA,
        CustomGaugeNumberStyle.GLOW, CustomGaugeShiftLedShape.CHEVRON,
        13, 62, CustomGaugeGearPod.SQUARE, CustomGaugeDockStyle.PILL, 3, 90, 98
    ),
    BuilderStylePackage(
        "STEALTH", CustomGaugeBackdrop.BRUSHED_METAL, CustomGaugeBezel.THIN_LINE,
        CustomGaugeTickStyle.MINIMAL, CustomGaugeTrackStyle.SOLID,
        CustomGaugeNeedleStyle.TAPERED, CustomGaugeRedlineStyle.SOLID,
        CustomGaugeNumberStyle.OUTLINE, CustomGaugeShiftLedShape.ROUND,
        7, 65, CustomGaugeGearPod.NONE, CustomGaugeDockStyle.FLAT, 5, 15, 95
    )
)
