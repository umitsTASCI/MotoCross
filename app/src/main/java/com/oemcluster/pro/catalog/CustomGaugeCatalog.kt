package com.oemcluster.pro.catalog

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
    PEAK_RPM,
    INSTANT_FUEL,
    AVG_FUEL,
    TRIP_B,
    SESSION,
    PEAK_SPEED,
    PEAK_LEAN,
    POWER_HP,
    TORQUE_NM,
    ACCEL_G,
    SHIFT_HINT,
    WHEELIE_TIME,
    WHEELIE_MAX,
    FUEL_BAR,
    GPS_ACCURACY,
    SATELLITES,
    HEADING
}

/**
 * Serbest yerleşimde tek bir bileşenin konumu ve dönüşü.
 *
 * Tüm değerler yüzde tam sayıdır; böylece JSON küçük kalır ve eski kayıtlar yeni
 * alanlar olmadan da çözülür. [xPercent]/[yPercent] bileşenin **merkezini**
 * gösterir (0 = sol/üst kenar, 100 = sağ/alt kenar). [skewDeg] yatay eğikliktir:
 * negatif değer sola, pozitif değer sağa yatırır.
 */
@Serializable
data class CustomWidgetLayout(
    val widget: CustomGaugeWidget,
    val xPercent: Int = 50,
    val yPercent: Int = 50,
    val scalePercent: Int = 100,
    val rotationDeg: Int = 0,
    val skewDeg: Int = 0,
    val opacityPercent: Int = 100
) {
    fun sanitized(): CustomWidgetLayout = copy(
        xPercent = xPercent.coerceIn(0, 100),
        yPercent = yPercent.coerceIn(0, 100),
        scalePercent = scalePercent.coerceIn(40, 260),
        rotationDeg = rotationDeg.coerceIn(-180, 180),
        skewDeg = skewDeg.coerceIn(-45, 45),
        opacityPercent = opacityPercent.coerceIn(15, 100)
    )
}

/**
 * Tek bir sürükleme olayının tam yüzde adımı ve sonraki olaya taşınan artığı.
 *
 * Yerleşim yüzdeleri tam sayı olduğu için küçük parmak hareketleri her olayda
 * kırpılırsa hiç yer değiştirmez. [remainder] bu kırpmayı biriktirir; böylece
 * yavaş bir sürükleme de eninde sonunda bir tam adım üretir.
 */
data class FreeformDragStep(
    val wholePercent: Int,
    val remainder: Float
)

/** Rakam ve etiket tipografisi. */
@Serializable
enum class CustomGaugeTypography {
    TECH,
    RACING,
    CLASSIC,
    LCD
}

/** Arka plan dokusu — panelin içini boyayan ikinci katman. */
@Serializable
enum class CustomGaugeBackdrop {
    SOLID,
    CARBON_WEAVE,
    BRUSHED_METAL,
    GRID_MESH,
    DOT_GRID,
    HEX_MESH,
    SCANLINES,
    VIGNETTE,
    GRADIENT,
    DIAGONAL_STRIPES
}

/** Panel çerçevesi / bezel. */
@Serializable
enum class CustomGaugeBezel {
    NONE,
    THIN_LINE,
    DOUBLE_LINE,
    TICK_RING,
    CORNER_BRACKETS,
    HEX_FRAME,
    CHROME,
    PIXEL_BORDER
}

/** Ölçek çentikleri. */
@Serializable
enum class CustomGaugeTickStyle {
    NONE,
    MINIMAL,
    MAJOR_MINOR,
    DOTTED,
    CHEVRON,
    PIXEL
}

/** Devir bandının dolgu biçimi. */
@Serializable
enum class CustomGaugeTrackStyle {
    SEGMENTED,
    SOLID,
    DOTTED,
    BLOCK,
    HATCHED
}

/** Devir göstergesinin uç işaretçisi / ibresi. */
@Serializable
enum class CustomGaugeNeedleStyle {
    NONE,
    THIN,
    TAPERED,
    GLOW_DOT,
    WEDGE
}

/** Kırmızı bölge dokusu. */
@Serializable
enum class CustomGaugeRedlineStyle {
    SOLID,
    ZEBRA,
    GLOW,
    DASHED
}

/** Büyük rakamların (hız, devir, vites) çizim stili. */
@Serializable
enum class CustomGaugeNumberStyle {
    SOLID,
    OUTLINE,
    GLOW,
    DUAL_SHADOW
}

/** Shift LED'inin geometrisi. */
@Serializable
enum class CustomGaugeShiftLedShape {
    BAR,
    ROUND,
    SQUARE,
    CHEVRON,
    DIAMOND
}

/** Vites rozetinin geometrisi. */
@Serializable
enum class CustomGaugeGearPod {
    NONE,
    HEX,
    ROUND,
    SQUARE,
    SHIELD
}

/** Alt veri iskelesindeki kart stili. */
@Serializable
enum class CustomGaugeDockStyle {
    FLAT,
    PILL,
    CHAMFER,
    UNDERLINE,
    GHOST
}

/** İbre kökü / döner merkez başlığı. */
@Serializable
enum class CustomGaugeNeedleCap {
    NONE,
    DOT,
    RING,
    CROSS,
    HEX
}

/** Hız biriminin yazım biçimi. */
@Serializable
enum class CustomGaugeUnitStyle {
    LETTERS,
    SLASH,
    PAREN,
    VERTICAL,
    HIDDEN
}

/** Ölçeğin dönüş yönü. */
@Serializable
enum class CustomGaugeDialDirection {
    CLOCKWISE,
    COUNTER_CLOCKWISE
}

/** Panel kenarındaki aksan çizgisi. */
@Serializable
enum class CustomGaugePanelEdge {
    NONE,
    TOP,
    BOTTOM,
    LEFT,
    RIGHT,
    ALL,
    CORNERS
}

/** Veri iskelesi kartları arasındaki ayırıcı. */
@Serializable
enum class CustomGaugeDockDivider {
    NONE,
    LINE,
    DOT,
    GRADIENT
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
    val secondaryColorHex: Long,
    val tertiaryColorHex: Long = 0xFF7A5CFF
)

/**
 * Kullanıcının (veya hazır gelen örneğin) tüm gösterge tanımı.
 *
 * `isBuiltIn = true` olan kayıtlar uygulamayla birlikte gelir ve asla silinemez;
 * yalnızca `AppPreferencesRepository` içindeki kullanıcı listesinde duran kayıtlar
 * (isBuiltIn = false) silinebilir.
 *
 * Tüm efekt alanları varsayılan değer taşır: eski sürümlerde kaydedilmiş JSON
 * belgeleri yeni alanlar olmadan da sorunsuz çözülür.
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
    val tertiaryColorHex: Long = 0xFF7A5CFF,
    val gaugeMaxRpm: Double = 13000.0,
    val gaugeRedlineRpm: Double = 11000.0,
    val widgets: List<CustomGaugeWidget> = DEFAULT_CUSTOM_WIDGETS,

    // --- Görsel efekt katmanları -------------------------------------------------
    val backdrop: CustomGaugeBackdrop = CustomGaugeBackdrop.SOLID,
    val bezel: CustomGaugeBezel = CustomGaugeBezel.NONE,
    val tickStyle: CustomGaugeTickStyle = CustomGaugeTickStyle.MINIMAL,
    val trackStyle: CustomGaugeTrackStyle = CustomGaugeTrackStyle.SEGMENTED,
    val needleStyle: CustomGaugeNeedleStyle = CustomGaugeNeedleStyle.NONE,
    val redlineStyle: CustomGaugeRedlineStyle = CustomGaugeRedlineStyle.SOLID,
    val numberStyle: CustomGaugeNumberStyle = CustomGaugeNumberStyle.SOLID,
    val shiftLedShape: CustomGaugeShiftLedShape = CustomGaugeShiftLedShape.BAR,
    val shiftLedCount: Int = 13,
    val shiftLedStartPercent: Int = 60,
    val gearPod: CustomGaugeGearPod = CustomGaugeGearPod.NONE,
    val dockStyle: CustomGaugeDockStyle = CustomGaugeDockStyle.FLAT,
    /** 0 = otomatik; 2..6 arası sabit kolon sayısı. */
    val dockColumns: Int = 0,
    val glowPercent: Int = 40,
    val fontScalePercent: Int = 100,

    // --- Geometri ve ölçek eksenleri ---------------------------------------------
    /** 0 = forma göre otomatik; 90..330 arası yay genişliği (derece). */
    val dialSweepDeg: Int = 0,
    /** Ölçeğin tamamını döndürür (-60..60 derece). */
    val dialRotationDeg: Int = 0,
    val dialDirection: CustomGaugeDialDirection = CustomGaugeDialDirection.CLOCKWISE,
    /** 0 = otomatik (2000 RPM); 500..4000 arası rakam etiketi adımı. */
    val tickLabelStepRpm: Int = 0,
    val needleCap: CustomGaugeNeedleCap = CustomGaugeNeedleCap.NONE,
    /** İbre/pointer kalınlığı yüzdesi (50..250). */
    val needleWidthPercent: Int = 100,
    /** Devir bandının kalınlığı yüzdesi (50..220). */
    val trackThicknessPercent: Int = 100,
    /** 0 = kapalı; her N. büyük çentik ikincil renkle vurgulanır. */
    val accentTickEvery: Int = 0,
    val backdropOpacityPercent: Int = 100,
    val edgeGlowPercent: Int = 0,
    val panelEdge: CustomGaugePanelEdge = CustomGaugePanelEdge.NONE,
    val unitStyle: CustomGaugeUnitStyle = CustomGaugeUnitStyle.LETTERS,
    val ledBrightnessPercent: Int = 100,
    val shiftLedSpacingPercent: Int = 100,
    val dockDivider: CustomGaugeDockDivider = CustomGaugeDockDivider.NONE,
    val dockCornerPercent: Int = 100,

    // --- Serbest yerleşim ve elle geometri ---------------------------------------
    /** Açıkken formun hazır rakam iskelesi ve alt paneli çizilmez; bileşenler [widgetLayouts] ile yerleşir. */
    val freeformLayout: Boolean = false,
    /** Serbest yerleşimde her bileşenin konumu; eksik bileşen otomatik ızgaraya düşer. */
    val widgetLayouts: List<CustomWidgetLayout> = emptyList(),
    /** Form gövdesi (yay, çentikler, ibre, bant) çizilsin mi; saf widget panosu için kapatılabilir. */
    val showGaugeBody: Boolean = true,
    /** Tüm gövdeyi yatayda kaydırır (-30..30, yüzde). 0 = formun kendi merkezi. */
    val dialCenterXPercent: Int = 0,
    /** Tüm gövdeyi dikeyde kaydırır (-30..30, yüzde). 0 = formun kendi merkezi. */
    val dialCenterYPercent: Int = 0,
    /** Yay/halka yarıçapı (50..150). 100 = formun kendi yarıçapı. */
    val dialRadiusPercent: Int = 100,
    /** Yay/halka başlangıç açısı (0..359). -1 = formun kendi başlangıcı. */
    val dialStartAngleDeg: Int = -1,

    // --- Görünüm anahtarları -----------------------------------------------------
    val showEmblem: Boolean = true,
    val showClock: Boolean = true,
    val showHeaderMeta: Boolean = true,
    val showSpeedUnit: Boolean = true,
    val showScaleNumbers: Boolean = true,
    val showPeakMarker: Boolean = true,

    /**
     * İnce ayar katmanı: kanal renkleri, yazı tipi aileleri, çentik/ibre/panel
     * geometrisi, LED davranışı ve renk motoru. Alan tek bir nesnede tutulduğu
     * için eski kayıtlar `detail` olmadan da çözülür (varsayılanlar kullanılır).
     */
    val detail: CustomGaugeDetail = CustomGaugeDetail(),

    // --- Serbest Çok Katmanlı Pro Stüdyo ---
    val layerModeEnabled: Boolean = false,
    val customLayers: List<CustomCanvasLayer> = emptyList(),
    val canvasRules: List<CustomVisualRule> = emptyList(),
    val referencePhotoUri: String = "",
    val referencePhotoOpacity: Float = 0.35f,

    val isBuiltIn: Boolean = false
) {
    fun shows(widget: CustomGaugeWidget): Boolean = widget in widgets

    /** Kayıtlı serbest yerleşim; yoksa null (çağıran otomatik ızgaraya düşer). */
    fun layoutFor(widget: CustomGaugeWidget): CustomWidgetLayout? =
        widgetLayouts.firstOrNull { it.widget == widget }

    /** Aynı bileşenin eski kaydını değiştirir; diğer bileşenlerin yerleşimini korur. */
    fun withLayout(layout: CustomWidgetLayout): CustomGaugeConfig = copy(
        widgetLayouts = widgetLayouts.filterNot { it.widget == layout.widget } + layout.sanitized()
    )

    /** Bileşeni otomatik ızgaraya döndürür. */
    fun withoutLayout(widget: CustomGaugeWidget): CustomGaugeConfig =
        copy(widgetLayouts = widgetLayouts.filterNot { it.widget == widget })

    /**
     * Gövde kapalıyken kadranda görünmeyecek çekirdek rakamlar.
     *
     * Uyarı metni bu listeden üretilir; böylece "gövdeyi çiz" kapalıyken hangi
     * rakamın kaybolduğu tek bir yerde tanımlıdır ve yeni bir çekirdek bileşen
     * eklendiğinde uyarı kendiliğinden kapsar.
     */
    val hiddenCoreReadouts: List<CustomGaugeWidget>
        get() = CORE_WIDGETS.filterNot { shows(it) }

    /**
     * Serbest yerleşimde parmağın altındaki bileşen.
     *
     * `touchXPercent`/`touchYPercent` önizleme kutusuna göre 0..100'dür; yüzde
     * koordinatları iki ekseni farklı ölçeklediği için mesafe ekran oranına çevrilir:
     * `aspectRatio` = genişlik / yükseklik. Böylece 2.15:1 bir kadranda yatay %5 ile
     * dikey %5 aynı görsel uzaklık sayılmaz.
     *
     * Önce bileşenin **isabet kutusu** denenir: hız rakamı, LED şeridi ve veri
     * kartları farklı boyutlardadır, yalnızca merkez mesafesine bakmak geniş bir
     * şeridin ucuna dokunan parmağı boş sayardı. Kutu bileşenin ölçeğiyle
     * büyür/küçülür. Hiçbir kutu tutmazsa [maxDistance] yarıçapındaki en yakın
     * merkez yedek olarak döner; böylece küçük bir rakama dokunmak da kolay kalır.
     *
     * Boş alana yapılan sürükleme `null` döner ve önceden seçili bileşeni yerinden
     * oynatmaz. Kayıtlı yerleşimi olmayan bileşen otomatik ızgaradaki yerinde aranır.
     */
    fun nearestFreeformWidget(
        touchXPercent: Float,
        touchYPercent: Float,
        aspectRatio: Float,
        maxDistance: Float = 0.16f
    ): CustomGaugeWidget? {
        if (widgets.isEmpty()) return null
        val defaults = defaultWidgetLayouts(form, widgets).associateBy { it.widget }
        val aspect = aspectRatio.coerceAtLeast(0.1f)
        // Hız ve dijital devir rakamları `fontScalePercent` ile tam, vites rozeti
        // %35'i kadar büyür (customSpeed / customRpmText / customGear). İsabet
        // kutusu çizilen boyutu izlemezse 150% yazı ölçeğinde rakamın kenarına
        // dokunmak bileşeni tutmaz; kutu ölçek kadar büyümeli.
        val fontFactor = fontScalePercent.coerceIn(60, 150) / 100f
        val inside = mutableListOf<Pair<CustomGaugeWidget, Float>>()
        val nearby = mutableListOf<Pair<CustomGaugeWidget, Float>>()

        widgets.forEach { widget ->
            val layout = (layoutFor(widget) ?: defaults[widget])?.sanitized()
                ?: return@forEach
            val dx = (layout.xPercent - touchXPercent) / 100f * aspect
            val dy = (layout.yPercent - touchYPercent) / 100f
            val scale = layout.scalePercent / 100f
            val glyph = when (widget) {
                CustomGaugeWidget.SPEED, CustomGaugeWidget.RPM_DIGITAL -> fontFactor
                CustomGaugeWidget.GEAR -> 1f + (fontFactor - 1f) * 0.35f
                else -> 1f
            }
            val (halfWidthPercent, halfHeightPercent) = freeformHalfExtent(widget)
            val halfW = halfWidthPercent / 100f * aspect * scale * glyph
            val halfH = halfHeightPercent / 100f * scale * glyph
            if (halfW > 0f && halfH > 0f && abs(dx) <= halfW && abs(dy) <= halfH) {
                // Kutunun içinde: merkeze göre normalize edilmiş uzaklığı en küçük olan.
                inside += widget to max(abs(dx) / halfW, abs(dy) / halfH)
            } else {
                nearby += widget to sqrt(dx * dx + dy * dy)
            }
        }

        inside.minByOrNull { it.second }?.let { return it.first }
        return nearby.filter { it.second <= maxDistance }.minByOrNull { it.second }?.first
    }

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
            CustomGaugeWidget.PEAK_RPM,
            CustomGaugeWidget.INSTANT_FUEL,
            CustomGaugeWidget.AVG_FUEL,
            CustomGaugeWidget.TRIP_B,
            CustomGaugeWidget.SESSION,
            CustomGaugeWidget.PEAK_SPEED,
            CustomGaugeWidget.PEAK_LEAN,
            CustomGaugeWidget.POWER_HP,
            CustomGaugeWidget.TORQUE_NM,
            CustomGaugeWidget.ACCEL_G,
            CustomGaugeWidget.SHIFT_HINT,
            CustomGaugeWidget.WHEELIE_TIME,
            CustomGaugeWidget.WHEELIE_MAX,
            CustomGaugeWidget.FUEL_BAR,
            CustomGaugeWidget.GPS_ACCURACY,
            CustomGaugeWidget.SATELLITES,
            CustomGaugeWidget.HEADING
        )

        /**
         * Serbest yerleşimde bir bileşenin isabet kutusunun yarı boyutu.
         *
         * Genişlik yüzdesi kadran genişliğine, yükseklik yüzdesi kadran yüksekliğine
         * göredir. Değerler renderer'ın çizdiği yaklaşık alanı izler: hız rakamı
         * 22u yüksekliğinde ve birim yazısıyla birlikte geniştir, LED şeridi
         * kadranın %64'ünü kaplar, veri kartı 18% × 9u'dur. Değişen bir çizim
         * boyutu bu tabloyu da güncellemeli; `CustomGaugeLayoutTest` her bileşenin
         * pozitif bir kutusu olduğunu doğrular.
         */
        fun freeformHalfExtent(widget: CustomGaugeWidget): Pair<Float, Float> = when (widget) {
            CustomGaugeWidget.SPEED -> 14f to 12f
            CustomGaugeWidget.GEAR -> 8f to 10f
            CustomGaugeWidget.RPM_DIGITAL -> 7f to 3f
            CustomGaugeWidget.SHIFT_LEDS -> 33f to 3f
            else -> 9f to 4.5f
        }

        /**
         * Serbest yerleşim için başlangıç ızgarası.
         *
         * Çekirdek bileşenler formun ailesine göre kabaca eski yerlerinde kalır;
         * veri bileşenleri alt bölgede eşit aralıklı bir ızgaraya dağıtılır.
         * Kullanıcı her birini sürükleyerek serbestçe taşıyabilir.
         *
         * Izgara yoğunlaştıkça kart ölçeği küçülür: 28 veri bileşeni seçildiğinde
         * sabit boyutlu kartlar üst üste biniyordu. Ölçek, kartın gerçek çizim
         * boyutundan (18% genişlik, 9u yükseklik) ve sütun/satır aralığından
         * hesaplanır; böylece varsayılan yerleşim her zaman okunabilir kalır ve
         * kullanıcının kendi kayıtlı ölçeğine dokunulmaz.
         */
        fun defaultWidgetLayouts(
            form: CustomGaugeForm,
            widgets: Collection<CustomGaugeWidget>
        ): List<CustomWidgetLayout> {
            val ordered = widgets.distinct()
            val data = ordered.filter { it in DATA_WIDGETS }
            val columns = when {
                data.isEmpty() -> 1
                data.size <= 4 -> data.size
                data.size <= 8 -> 4
                else -> 6
            }
            val rows = if (data.isEmpty()) 1 else (data.size + columns - 1) / columns
            val dataTop = 66f
            val dataBottom = 94f
            val rowPitch = (dataBottom - dataTop) / rows
            val columnPitch = 100f / columns
            // %94 / %86 doluluk: kartlar arasında dokunma ve okunabilirlik payı kalır.
            val fitScale = minOf(
                columnPitch / 18f * 0.94f,
                rowPitch / 9f * 0.86f
            ).coerceIn(0.4f, 1f)
            val dataScale = (fitScale * 100f).roundToInt()
            val dataLayouts = data.mapIndexed { index, widget ->
                val row = index / columns
                val col = index % columns
                val x = ((col + 0.5f) * columnPitch).roundToInt()
                val y = if (rows == 1) {
                    82
                } else {
                    (dataTop + (row + 0.5f) * rowPitch).roundToInt()
                }
                CustomWidgetLayout(
                    widget = widget,
                    xPercent = x,
                    yPercent = y,
                    scalePercent = dataScale
                )
            }

            val speedY = when (form) {
                CustomGaugeForm.BAR_TOP, CustomGaugeForm.BAR_BOTTOM -> 58
                CustomGaugeForm.STAIRCASE -> 44
                CustomGaugeForm.SPLIT_COLUMNS -> 44
                CustomGaugeForm.DUAL_VERTICAL -> 48
                CustomGaugeForm.DOT_MATRIX -> 52
                else -> 50
            }
            val core = buildList {
                if (CustomGaugeWidget.SPEED in ordered) {
                    add(CustomWidgetLayout(CustomGaugeWidget.SPEED, 50, speedY))
                }
                if (CustomGaugeWidget.GEAR in ordered) {
                    val gearY = when (form) {
                        CustomGaugeForm.DUAL_VERTICAL -> speedY + 12
                        CustomGaugeForm.SPLIT_COLUMNS -> speedY + 14
                        CustomGaugeForm.BAR_TOP, CustomGaugeForm.BAR_BOTTOM -> 64
                        CustomGaugeForm.STAIRCASE -> 45
                        else -> 56
                    }
                    add(CustomWidgetLayout(CustomGaugeWidget.GEAR, 16, gearY))
                }
                if (CustomGaugeWidget.RPM_DIGITAL in ordered) {
                    add(CustomWidgetLayout(CustomGaugeWidget.RPM_DIGITAL, 84, speedY))
                }
                if (CustomGaugeWidget.SHIFT_LEDS in ordered) {
                    add(CustomWidgetLayout(CustomGaugeWidget.SHIFT_LEDS, 50, 15))
                }
            }
            return core + dataLayouts
        }

        /**
         * Bir sürükleme olayını tam yüzde adımına çevirir.
         *
         * Önizlemede her `dragAmount` birkaç ondalık yüzde kadardır; doğrudan
         * `roundToInt()` uygulamak 0,5'in altındaki yavaş hareketleri tamamen
         * yutuyordu (parmak kayıyor, bileşen kımıldamıyordu). Burada en yakın
         * tam sayı seçilir, kalan [FreeformDragStep.remainder] sonraki olaya
         * eklenir; böylece kayıp birikmez, hızlı sürüklemede de eski yuvarlama
         * hissi korunur.
         */
        fun freeformDragStep(deltaPercent: Float, remainder: Float): FreeformDragStep {
            val total = deltaPercent + remainder
            val whole = total.roundToInt()
            return FreeformDragStep(whole, total - whole)
        }

        /**
         * Gövde kapalıyken çekirdek rakamların yerleşimi.
         *
         * Varsayılan ızgarada vites rakamı BAR formlarında y=%64'tedir; alt panel
         * (dock) y=%70'ten başlayınca rakam panelin altında kalıyordu. Burada her
         * çekirdek bileşenin **çizim yüksekliği** ([freeformHalfExtent], ölçekle
         * büyür) alt panelin üst kenarını aşmayacak şekilde yukarı çekilir.
         * `dockTopPercent` = 100 ise panel yoktur ve varsayılan yer korunur.
         */
        fun coreReadoutLayouts(
            form: CustomGaugeForm,
            widgets: Collection<CustomGaugeWidget>,
            dockTopPercent: Float = 100f
        ): List<CustomWidgetLayout> {
            val dockTop = dockTopPercent.coerceIn(0f, 100f)
            return defaultWidgetLayouts(form, widgets).map { layout ->
                if (layout.widget !in CORE_WIDGETS) return@map layout.sanitized()
                val (_, halfHeight) = freeformHalfExtent(layout.widget)
                val maxY = dockTop - halfHeight * layout.scalePercent / 100f
                if (layout.yPercent <= maxY) {
                    layout.sanitized()
                } else {
                    // Taban: kutunun altı dock'un üstünü aşmasın; yarım yüzdenin
                    // altına inmemek için aşağı yuvarlanır.
                    layout.copy(yPercent = floor(maxY).toInt()).sanitized()
                }
            }
        }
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
 * CUSTOM kategorisinin hazır gelen 8 örneği.
 *
 * Bu kayıtlar `isBuiltIn = true` olduğundan galeride silme düğmesi hiç çizilmez ve
 * tercih listesinde yer almadıkları için silinemezler.
 */
object CustomGaugeCatalog {

    val palettePresets: List<CustomGaugePalette> = listOf(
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
            tertiaryColorHex = 0xFF7C4DFF,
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
                CustomGaugeWidget.PEAK_RPM,
                CustomGaugeWidget.INSTANT_FUEL,
                CustomGaugeWidget.PEAK_SPEED
            ),
            backdrop = CustomGaugeBackdrop.VIGNETTE,
            bezel = CustomGaugeBezel.CORNER_BRACKETS,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            redlineStyle = CustomGaugeRedlineStyle.GLOW,
            numberStyle = CustomGaugeNumberStyle.SOLID,
            shiftLedShape = CustomGaugeShiftLedShape.DIAMOND,
            shiftLedCount = 15,
            shiftLedStartPercent = 58,
            gearPod = CustomGaugeGearPod.HEX,
            dockStyle = CustomGaugeDockStyle.FLAT,
            glowPercent = 75,
            fontScalePercent = 104,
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
            tertiaryColorHex = 0xFFB388FF,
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
                CustomGaugeWidget.VOLTAGE,
                CustomGaugeWidget.AVG_FUEL,
                CustomGaugeWidget.PEAK_LEAN
            ),
            backdrop = CustomGaugeBackdrop.GRADIENT,
            bezel = CustomGaugeBezel.THIN_LINE,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            trackStyle = CustomGaugeTrackStyle.DOTTED,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            numberStyle = CustomGaugeNumberStyle.GLOW,
            shiftLedShape = CustomGaugeShiftLedShape.ROUND,
            shiftLedCount = 11,
            shiftLedStartPercent = 64,
            gearPod = CustomGaugeGearPod.SHIELD,
            dockStyle = CustomGaugeDockStyle.PILL,
            glowPercent = 65,
            fontScalePercent = 98,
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
            tertiaryColorHex = 0xFF8D6E63,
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
                CustomGaugeWidget.AVG_SPEED,
                CustomGaugeWidget.TRIP_B,
                CustomGaugeWidget.SESSION
            ),
            backdrop = CustomGaugeBackdrop.CARBON_WEAVE,
            bezel = CustomGaugeBezel.CORNER_BRACKETS,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            needleStyle = CustomGaugeNeedleStyle.WEDGE,
            redlineStyle = CustomGaugeRedlineStyle.SOLID,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            shiftLedShape = CustomGaugeShiftLedShape.CHEVRON,
            shiftLedCount = 13,
            shiftLedStartPercent = 62,
            gearPod = CustomGaugeGearPod.SQUARE,
            dockStyle = CustomGaugeDockStyle.UNDERLINE,
            glowPercent = 35,
            fontScalePercent = 102,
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
            tertiaryColorHex = 0xFF00BFA5,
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
                CustomGaugeWidget.VOLTAGE,
                CustomGaugeWidget.TRIP_B
            ),
            backdrop = CustomGaugeBackdrop.HEX_MESH,
            bezel = CustomGaugeBezel.TICK_RING,
            tickStyle = CustomGaugeTickStyle.CHEVRON,
            trackStyle = CustomGaugeTrackStyle.BLOCK,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.DASHED,
            numberStyle = CustomGaugeNumberStyle.SOLID,
            shiftLedShape = CustomGaugeShiftLedShape.SQUARE,
            shiftLedCount = 9,
            shiftLedStartPercent = 55,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.CHAMFER,
            glowPercent = 50,
            fontScalePercent = 100,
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
            tertiaryColorHex = 0xFFFF4081,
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
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.INSTANT_FUEL,
                CustomGaugeWidget.PEAK_SPEED
            ),
            backdrop = CustomGaugeBackdrop.SCANLINES,
            bezel = CustomGaugeBezel.PIXEL_BORDER,
            tickStyle = CustomGaugeTickStyle.PIXEL,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.NONE,
            redlineStyle = CustomGaugeRedlineStyle.GLOW,
            numberStyle = CustomGaugeNumberStyle.GLOW,
            shiftLedShape = CustomGaugeShiftLedShape.BAR,
            shiftLedCount = 19,
            shiftLedStartPercent = 60,
            gearPod = CustomGaugeGearPod.HEX,
            dockStyle = CustomGaugeDockStyle.GHOST,
            glowPercent = 85,
            fontScalePercent = 100,
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_solaris_hud",
            name = "SOLARIS HUD",
            form = CustomGaugeForm.ARC_LEFT,
            typography = CustomGaugeTypography.RACING,
            dayBgColorHex = 0xFF120A03,
            dayPrimaryColorHex = 0xFFFFF4E3,
            nightBgColorHex = 0xFF090501,
            nightPrimaryColorHex = 0xFFFFE7C7,
            accentColorHex = 0xFFFF8A00,
            secondaryColorHex = 0xFFFFD54F,
            tertiaryColorHex = 0xFFFF3D00,
            gaugeMaxRpm = 14500.0,
            gaugeRedlineRpm = 12500.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.POWER_HP,
                CustomGaugeWidget.TORQUE_NM,
                CustomGaugeWidget.ACCEL_G,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.ODO,
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.PEAK_SPEED
            ),
            backdrop = CustomGaugeBackdrop.DIAGONAL_STRIPES,
            bezel = CustomGaugeBezel.CHROME,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.HATCHED,
            needleStyle = CustomGaugeNeedleStyle.TAPERED,
            redlineStyle = CustomGaugeRedlineStyle.ZEBRA,
            numberStyle = CustomGaugeNumberStyle.GLOW,
            shiftLedShape = CustomGaugeShiftLedShape.CHEVRON,
            shiftLedCount = 15,
            shiftLedStartPercent = 58,
            gearPod = CustomGaugeGearPod.SHIELD,
            dockStyle = CustomGaugeDockStyle.PILL,
            glowPercent = 72,
            fontScalePercent = 105,
            dialSweepDeg = 236,
            dialRotationDeg = -8,
            tickLabelStepRpm = 2000,
            needleCap = CustomGaugeNeedleCap.DOT,
            needleWidthPercent = 135,
            trackThicknessPercent = 145,
            accentTickEvery = 2,
            edgeGlowPercent = 45,
            panelEdge = CustomGaugePanelEdge.TOP,
            unitStyle = CustomGaugeUnitStyle.SLASH,
            ledBrightnessPercent = 120,
            dockDivider = CustomGaugeDockDivider.GRADIENT,
            dockCornerPercent = 160,
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_onyx_ring",
            name = "ONYX RING",
            form = CustomGaugeForm.RING_RIGHT,
            typography = CustomGaugeTypography.TECH,
            dayBgColorHex = 0xFF14171A,
            dayPrimaryColorHex = 0xFFF2F5F8,
            nightBgColorHex = 0xFF090B0D,
            nightPrimaryColorHex = 0xFFE1E7EC,
            accentColorHex = 0xFFB0BEC5,
            secondaryColorHex = 0xFFFF6E40,
            tertiaryColorHex = 0xFF64B5F6,
            gaugeMaxRpm = 13000.0,
            gaugeRedlineRpm = 11000.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.SHIFT_HINT,
                CustomGaugeWidget.FUEL,
                CustomGaugeWidget.RANGE,
                CustomGaugeWidget.TEMP,
                CustomGaugeWidget.GPS_ACCURACY,
                CustomGaugeWidget.SATELLITES,
                CustomGaugeWidget.HEADING,
                CustomGaugeWidget.ODO,
                CustomGaugeWidget.RIDE_TIME
            ),
            backdrop = CustomGaugeBackdrop.BRUSHED_METAL,
            bezel = CustomGaugeBezel.DOUBLE_LINE,
            tickStyle = CustomGaugeTickStyle.MAJOR_MINOR,
            trackStyle = CustomGaugeTrackStyle.SOLID,
            needleStyle = CustomGaugeNeedleStyle.THIN,
            redlineStyle = CustomGaugeRedlineStyle.GLOW,
            numberStyle = CustomGaugeNumberStyle.OUTLINE,
            shiftLedShape = CustomGaugeShiftLedShape.DIAMOND,
            shiftLedCount = 11,
            shiftLedStartPercent = 64,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.FLAT,
            glowPercent = 28,
            fontScalePercent = 96,
            dialDirection = CustomGaugeDialDirection.COUNTER_CLOCKWISE,
            tickLabelStepRpm = 1000,
            needleCap = CustomGaugeNeedleCap.RING,
            needleWidthPercent = 80,
            trackThicknessPercent = 85,
            edgeGlowPercent = 22,
            panelEdge = CustomGaugePanelEdge.CORNERS,
            unitStyle = CustomGaugeUnitStyle.PAREN,
            ledBrightnessPercent = 130,
            shiftLedSpacingPercent = 78,
            dockDivider = CustomGaugeDockDivider.LINE,
            isBuiltIn = true
        ),
        CustomGaugeConfig(
            id = "builtin_sakura_petal",
            name = "SAKURA PETAL",
            form = CustomGaugeForm.STAIRCASE,
            typography = CustomGaugeTypography.CLASSIC,
            dayBgColorHex = 0xFF120711,
            dayPrimaryColorHex = 0xFFFFF3F8,
            nightBgColorHex = 0xFF0A0308,
            nightPrimaryColorHex = 0xFFFFE4EF,
            accentColorHex = 0xFFFF4D8D,
            secondaryColorHex = 0xFFFFD166,
            tertiaryColorHex = 0xFFB388FF,
            gaugeMaxRpm = 11000.0,
            gaugeRedlineRpm = 9500.0,
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.GEAR,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL_BAR,
                CustomGaugeWidget.WHEELIE_TIME,
                CustomGaugeWidget.WHEELIE_MAX,
                CustomGaugeWidget.LEAN,
                CustomGaugeWidget.AVG_SPEED,
                CustomGaugeWidget.BEST_0_100,
                CustomGaugeWidget.CLOCK,
                CustomGaugeWidget.TRIP
            ),
            backdrop = CustomGaugeBackdrop.VIGNETTE,
            bezel = CustomGaugeBezel.THIN_LINE,
            tickStyle = CustomGaugeTickStyle.DOTTED,
            trackStyle = CustomGaugeTrackStyle.SEGMENTED,
            needleStyle = CustomGaugeNeedleStyle.GLOW_DOT,
            redlineStyle = CustomGaugeRedlineStyle.DASHED,
            numberStyle = CustomGaugeNumberStyle.DUAL_SHADOW,
            shiftLedShape = CustomGaugeShiftLedShape.ROUND,
            shiftLedCount = 9,
            shiftLedStartPercent = 68,
            gearPod = CustomGaugeGearPod.ROUND,
            dockStyle = CustomGaugeDockStyle.PILL,
            glowPercent = 66,
            fontScalePercent = 98,
            dialSweepDeg = 200,
            dialRotationDeg = 6,
            needleCap = CustomGaugeNeedleCap.HEX,
            needleWidthPercent = 115,
            backdropOpacityPercent = 80,
            edgeGlowPercent = 60,
            panelEdge = CustomGaugePanelEdge.CORNERS,
            unitStyle = CustomGaugeUnitStyle.VERTICAL,
            ledBrightnessPercent = 90,
            shiftLedSpacingPercent = 130,
            dockDivider = CustomGaugeDockDivider.DOT,
            dockCornerPercent = 200,
            isBuiltIn = true
        )
    )

    /** CUSTOM kategorisinin katalog kimliği; OEM 307 modelle çakışmaz (308..312). */
    const val BUILT_IN_MODEL_NUMBER_BASE: Int = 308

    val builtInSpecs: List<DeclarativeGaugeSpec> = builtInGauges.mapIndexed { index, config ->
        config.toDeclarativeSpec(BUILT_IN_MODEL_NUMBER_BASE + index)
    }

    /**
     * Atölyenin açtığı teorik kombinasyon uzayı.
     *
     * Form, tipografi, doku, çerçeve, çentik, dolgu, ibre, redline, rakam stili,
     * LED geometrisi/sayısı/eşiği, vites podu, alt panel stili/kolonu, parlaklık,
     * yazı ölçeği, yay geometrisi, ibre kökü, birim yazımı, ölçek yönü, panel
     * kenarı, iskele ayırıcısı, serbest yerleşim açık/kapalı ve 32 bağımsız
     * bileşenin açık/kapalı hâlleri çarpılır. Serbest yerleşimdeki konum, dönüş,
     * eğiklik, ölçek ve opaklık sürekli değerler olduğu için bu sayıya dahil
     * edilmez; yalnızca açık/kapalı hâli sayılır. Renkler (6 kanal × 23 hazır
     * palet) de bu sayıya dahil değildir.
     */
    val variationSpaceApprox: Double = run {
        var v = CustomGaugeForm.entries.size.toDouble()
        v *= CustomGaugeTypography.entries.size
        v *= CustomGaugeBackdrop.entries.size
        v *= CustomGaugeBezel.entries.size
        v *= CustomGaugeTickStyle.entries.size
        v *= CustomGaugeTrackStyle.entries.size
        v *= CustomGaugeNeedleStyle.entries.size
        v *= CustomGaugeRedlineStyle.entries.size
        v *= CustomGaugeNumberStyle.entries.size
        v *= CustomGaugeShiftLedShape.entries.size
        v *= 17.0   // shiftLedCount 5..21
        v *= 46.0   // shiftLedStartPercent 40..85
        v *= CustomGaugeGearPod.entries.size
        v *= CustomGaugeDockStyle.entries.size
        v *= 7.0    // dockColumns 0..6 (0 = otomatik)
        v *= 19.0   // fontScalePercent 60..150, 5'er adım
        v *= 101.0  // glowPercent 0..100
        v *= CustomGaugeNeedleCap.entries.size
        v *= CustomGaugeUnitStyle.entries.size
        v *= CustomGaugeDialDirection.entries.size
        v *= CustomGaugePanelEdge.entries.size
        v *= CustomGaugeDockDivider.entries.size
        v *= 7.0    // dialSweepDeg: otomatik + 6 yay genişliği
        v *= 13.0   // dialRotationDeg -60..60, 10'ar adım
        v *= 8.0    // tickLabelStepRpm: otomatik + 7 adım
        v *= 21.0   // needleWidthPercent 50..250
        v *= 18.0   // trackThicknessPercent 50..220
        v *= 13.0   // accentTickEvery 0..12
        v *= 11.0   // backdropOpacityPercent 0..100
        v *= 11.0   // edgeGlowPercent 0..100
        v *= 11.0   // ledBrightnessPercent 50..150
        v *= 11.0   // shiftLedSpacingPercent 50..150
        v *= 21.0   // dockCornerPercent 0..200
        v *= 2.0    // serbest yerleşim açık/kapalı (dönüşümler sürekli)
        val widgetCount = CustomGaugeConfig.CORE_WIDGETS.size + CustomGaugeConfig.DATA_WIDGETS.size
        var widgetCombos = 1.0
        repeat(widgetCount) { widgetCombos *= 2.0 }
        v * widgetCombos
    }

    /** "4.1 × 10^22" biçiminde okunur varyasyon etiketi. */
    fun variationSpaceLabel(): String {
        var mantissa = variationSpaceApprox
        var exponent = 0
        while (mantissa >= 10.0) {
            mantissa /= 10.0
            exponent++
        }
        return String.format(Locale.US, "%.1f × 10^%d", mantissa, exponent)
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
        CustomGaugeWidget.INSTANT_FUEL -> "ANLIK TÜKETİM"
        CustomGaugeWidget.AVG_FUEL -> "ORT. TÜKETİM"
        CustomGaugeWidget.TRIP_B -> "TRIP B"
        CustomGaugeWidget.SESSION -> "SEANS KM"
        CustomGaugeWidget.PEAK_SPEED -> "PEAK HIZ"
        CustomGaugeWidget.PEAK_LEAN -> "PEAK YATIŞ"
        CustomGaugeWidget.POWER_HP -> "GÜÇ"
        CustomGaugeWidget.TORQUE_NM -> "TORK"
        CustomGaugeWidget.ACCEL_G -> "İVME"
        CustomGaugeWidget.SHIFT_HINT -> "VİTES DEVRİ"
        CustomGaugeWidget.WHEELIE_TIME -> "TEKER SÜRE"
        CustomGaugeWidget.WHEELIE_MAX -> "TEKER AÇI"
        CustomGaugeWidget.FUEL_BAR -> "YAKIT ÇUBUĞU"
        CustomGaugeWidget.GPS_ACCURACY -> "GPS HATA"
        CustomGaugeWidget.SATELLITES -> "UYDU"
        CustomGaugeWidget.HEADING -> "YÖN"
    }

val CustomGaugeBackdrop.shortLabel: String
    get() = when (this) {
        CustomGaugeBackdrop.SOLID -> "DÜZ"
        CustomGaugeBackdrop.CARBON_WEAVE -> "KARBON"
        CustomGaugeBackdrop.BRUSHED_METAL -> "FIRÇALI"
        CustomGaugeBackdrop.GRID_MESH -> "IZGARA"
        CustomGaugeBackdrop.DOT_GRID -> "NOKTA"
        CustomGaugeBackdrop.HEX_MESH -> "PETEK"
        CustomGaugeBackdrop.SCANLINES -> "TARAMA"
        CustomGaugeBackdrop.VIGNETTE -> "VİNYET"
        CustomGaugeBackdrop.GRADIENT -> "GRADYAN"
        CustomGaugeBackdrop.DIAGONAL_STRIPES -> "ÇAPRAZ"
    }

val CustomGaugeBezel.shortLabel: String
    get() = when (this) {
        CustomGaugeBezel.NONE -> "YOK"
        CustomGaugeBezel.THIN_LINE -> "İNCE"
        CustomGaugeBezel.DOUBLE_LINE -> "ÇİFT"
        CustomGaugeBezel.TICK_RING -> "ÇENTİK"
        CustomGaugeBezel.CORNER_BRACKETS -> "KÖŞE"
        CustomGaugeBezel.HEX_FRAME -> "ALTIGEN"
        CustomGaugeBezel.CHROME -> "KROM"
        CustomGaugeBezel.PIXEL_BORDER -> "PİKSEL"
    }

val CustomGaugeTickStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeTickStyle.NONE -> "YOK"
        CustomGaugeTickStyle.MINIMAL -> "SADE"
        CustomGaugeTickStyle.MAJOR_MINOR -> "ÇİFT"
        CustomGaugeTickStyle.DOTTED -> "NOKTA"
        CustomGaugeTickStyle.CHEVRON -> "OK"
        CustomGaugeTickStyle.PIXEL -> "PİKSEL"
    }

val CustomGaugeTrackStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeTrackStyle.SEGMENTED -> "SEGMENT"
        CustomGaugeTrackStyle.SOLID -> "DOLU"
        CustomGaugeTrackStyle.DOTTED -> "NOKTALI"
        CustomGaugeTrackStyle.BLOCK -> "BLOK"
        CustomGaugeTrackStyle.HATCHED -> "TARALI"
    }

val CustomGaugeNeedleStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeNeedleStyle.NONE -> "YOK"
        CustomGaugeNeedleStyle.THIN -> "İNCE"
        CustomGaugeNeedleStyle.TAPERED -> "KONİK"
        CustomGaugeNeedleStyle.GLOW_DOT -> "PARLAK"
        CustomGaugeNeedleStyle.WEDGE -> "KAMA"
    }

val CustomGaugeRedlineStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeRedlineStyle.SOLID -> "DÜZ"
        CustomGaugeRedlineStyle.ZEBRA -> "ZEBRA"
        CustomGaugeRedlineStyle.GLOW -> "GLOW"
        CustomGaugeRedlineStyle.DASHED -> "KESİK"
    }

val CustomGaugeNumberStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeNumberStyle.SOLID -> "DÜZ"
        CustomGaugeNumberStyle.OUTLINE -> "KONTUR"
        CustomGaugeNumberStyle.GLOW -> "GLOW"
        CustomGaugeNumberStyle.DUAL_SHADOW -> "ÇİFT GÖLGE"
    }

val CustomGaugeShiftLedShape.shortLabel: String
    get() = when (this) {
        CustomGaugeShiftLedShape.BAR -> "BAR"
        CustomGaugeShiftLedShape.ROUND -> "YUVARLAK"
        CustomGaugeShiftLedShape.SQUARE -> "KARE"
        CustomGaugeShiftLedShape.CHEVRON -> "ŞEV"
        CustomGaugeShiftLedShape.DIAMOND -> "ELMAS"
    }

val CustomGaugeGearPod.shortLabel: String
    get() = when (this) {
        CustomGaugeGearPod.NONE -> "YOK"
        CustomGaugeGearPod.HEX -> "ALTIGEN"
        CustomGaugeGearPod.ROUND -> "YUVARLAK"
        CustomGaugeGearPod.SQUARE -> "KARE"
        CustomGaugeGearPod.SHIELD -> "KALKAN"
    }

val CustomGaugeDockStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeDockStyle.FLAT -> "DÜZ"
        CustomGaugeDockStyle.PILL -> "HAP"
        CustomGaugeDockStyle.CHAMFER -> "KIRIK"
        CustomGaugeDockStyle.UNDERLINE -> "ALT ÇİZGİ"
        CustomGaugeDockStyle.GHOST -> "HAYALET"
    }

val CustomGaugeNeedleCap.shortLabel: String
    get() = when (this) {
        CustomGaugeNeedleCap.NONE -> "YOK"
        CustomGaugeNeedleCap.DOT -> "NOKTA"
        CustomGaugeNeedleCap.RING -> "HALKA"
        CustomGaugeNeedleCap.CROSS -> "ARTI"
        CustomGaugeNeedleCap.HEX -> "ALTIGEN"
    }

val CustomGaugeUnitStyle.shortLabel: String
    get() = when (this) {
        CustomGaugeUnitStyle.LETTERS -> "DÜZ"
        CustomGaugeUnitStyle.SLASH -> "BÖLÜ"
        CustomGaugeUnitStyle.PAREN -> "PARANTEZ"
        CustomGaugeUnitStyle.VERTICAL -> "DİKEY"
        CustomGaugeUnitStyle.HIDDEN -> "GİZLİ"
    }

val CustomGaugeDialDirection.shortLabel: String
    get() = when (this) {
        CustomGaugeDialDirection.CLOCKWISE -> "SAAT YÖNÜ"
        CustomGaugeDialDirection.COUNTER_CLOCKWISE -> "TERS"
    }

val CustomGaugePanelEdge.shortLabel: String
    get() = when (this) {
        CustomGaugePanelEdge.NONE -> "YOK"
        CustomGaugePanelEdge.TOP -> "ÜST"
        CustomGaugePanelEdge.BOTTOM -> "ALT"
        CustomGaugePanelEdge.LEFT -> "SOL"
        CustomGaugePanelEdge.RIGHT -> "SAĞ"
        CustomGaugePanelEdge.ALL -> "TAM ÇERÇEVE"
        CustomGaugePanelEdge.CORNERS -> "KÖŞELER"
    }

val CustomGaugeDockDivider.shortLabel: String
    get() = when (this) {
        CustomGaugeDockDivider.NONE -> "YOK"
        CustomGaugeDockDivider.LINE -> "ÇİZGİ"
        CustomGaugeDockDivider.DOT -> "NOKTA"
        CustomGaugeDockDivider.GRADIENT -> "GRADYAN"
    }
