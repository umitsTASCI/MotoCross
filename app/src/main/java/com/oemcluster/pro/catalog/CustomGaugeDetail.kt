package com.oemcluster.pro.catalog

import kotlinx.serialization.Serializable

/**
 * Rakam/etiket ailesi için ek yazı tipi seçenekleri.
 *
 * [CustomGaugeTypography] dört hazır "kişilik" tanımlar (TECH/RACING/CLASSIC/LCD);
 * bu enum ise Android'in gerçek yazı tipi ailelerini tek tek seçtirir. `AUTO`
 * seçiliyken yazı tipi yine [CustomGaugeConfig.typography]'den gelir, böylece eski
 * kayıtlar birebir aynı görünür.
 */
@Serializable
enum class CustomGaugeFontFamily {
    AUTO,
    SANS,
    SANS_LIGHT,
    SANS_MEDIUM,
    SANS_BLACK,
    CONDENSED,
    CONDENSED_LIGHT,
    SERIF,
    SERIF_LIGHT,
    MONO,
    MONO_BOLD,
    CASUAL,
    CURSIVE;

    val label: String
        get() = when (this) {
            AUTO -> "Otomatik"
            SANS -> "Sans"
            SANS_LIGHT -> "Sans İnce"
            SANS_MEDIUM -> "Sans Orta"
            SANS_BLACK -> "Sans Kalın"
            CONDENSED -> "Dar"
            CONDENSED_LIGHT -> "Dar İnce"
            SERIF -> "Serif"
            SERIF_LIGHT -> "Serif İnce"
            MONO -> "Monospace"
            MONO_BOLD -> "Monospace Kalın"
            CASUAL -> "El Yazısı"
            CURSIVE -> "Kursiv"
        }
}

/**
 * Shift LED'lerinin dolum yönü.
 *
 * Fiziksel kadranlarda LED şeridi ya soldan sağa, ya iki uçtan ortaya ya da
 * ortadan dışa dolar; aynı görünümü tek bir "hangi LED yanar" kuralıyla
 * üretmek mümkün olmadığı için yön ayrı bir eksendir.
 */
@Serializable
enum class CustomGaugeLedOrder {
    LEFT_TO_RIGHT,
    RIGHT_TO_LEFT,
    CENTER_OUT,
    EDGES_IN;

    val label: String
        get() = when (this) {
            LEFT_TO_RIGHT -> "Soldan sağa"
            RIGHT_TO_LEFT -> "Sağdan sola"
            CENTER_OUT -> "Ortadan dışa"
            EDGES_IN -> "Uçlardan ortaya"
        }
}

/**
 * CUSTOM atölyesinin ince ayar katmanı.
 *
 * Neden ayrı bir nesne: [CustomGaugeConfig] zaten 40+ alan taşıyor ve eski
 * kayıtlarla uyumluluk için her alanın varsayılanı olmak zorunda. İnce ayarlar
 * tek bir `detail` alanında toplanınca yeni eksen eklemek eski JSON belgelerini
 * bozmuyor (`detail` yoksa varsayılan nesne kullanılır) ve atölye tarafında tek
 * bir `copy(...)` ile düzenlenebiliyor.
 *
 * Renk alanları **null = otomatik** demektir: ilgili öğe paletin/aksanın rengini
 * kullanır. Böylece kullanıcı yalnızca değiştirmek istediği kanalı sabitler,
 * palet değişince geri kalan her şey uyumlu kalır.
 */
@Serializable
data class CustomGaugeDetail(
    // --- Kanal renkleri -----------------------------------------------------------
    /** Hız/devir/vites gibi büyük rakamların rengi (varsayılan: palet ön planı). */
    val valueColorHex: Long? = null,
    /** Küçük etiket, birim ve rakam altı yazıların rengi (varsayılan: palet soluk ön planı). */
    val labelColorHex: Long? = null,
    /** Ölçek çentiklerinin rengi (varsayılan: aksan). */
    val tickColorHex: Long? = null,
    /** İbre / uç işaretçisinin rengi (varsayılan: aksan). */
    val needleColorHex: Long? = null,
    /** Devir bandının dolan kısmının rengi (varsayılan: aksan). */
    val trackColorHex: Long? = null,
    /** Devir bandının boş kısmının rengi (varsayılan: palet iz rengi). */
    val trackEmptyColorHex: Long? = null,
    /** Kırmızı bölge rengi (varsayılan: sistem kırmızısı). */
    val redlineColorHex: Long? = null,
    /** Tepe (peak hold) işaretçisinin rengi (varsayılan: aksan). */
    val peakMarkerColorHex: Long? = null,
    /** Sönük shift LED rengi. */
    val ledIdleColorHex: Long? = null,
    /** Alt bant shift LED rengi (devrin ilk %55'i). */
    val ledLowColorHex: Long? = null,
    /** Orta bant shift LED rengi (%55-%82). */
    val ledMidColorHex: Long? = null,
    /** Kırmızı bölge shift LED rengi (%82+). */
    val ledHighColorHex: Long? = null,
    /** Vites rozetinin gövde rengi (varsayılan: aksan). */
    val gearPodColorHex: Long? = null,
    /** Vites rakamının rengi (varsayılan: palet ön planı). */
    val gearTextColorHex: Long? = null,
    /** Veri iskelesindeki kart zemin rengi (varsayılan: palet paneli). */
    val panelColorHex: Long? = null,
    /** Çerçeve (bezel) çizgilerinin rengi (varsayılan: aksan). */
    val bezelColorHex: Long? = null,
    /** Arka plan dokusunun rengi (varsayılan: aksan). */
    val backdropTintColorHex: Long? = null,
    /** Kenar ışıması ve parlama halesinin rengi (varsayılan: aksan). */
    val glowColorHex: Long? = null,
    /** Amblem rengi (varsayılan: aksan). */
    val emblemColorHex: Long? = null,

    // --- Tipografi ---------------------------------------------------------------
    /** Büyük rakamların yazı tipi ailesi. */
    val valueFont: CustomGaugeFontFamily = CustomGaugeFontFamily.AUTO,
    /** Etiketlerin/rakam altı yazıların yazı tipi ailesi. */
    val labelFont: CustomGaugeFontFamily = CustomGaugeFontFamily.AUTO,

    // --- Geometri ----------------------------------------------------------------
    /** 0 = otomatik. Büyük çentik aralığı (RPM); 500..4000. */
    val majorTickEveryRpm: Int = 0,
    /** Çentik uzunluk/kalınlık ölçeği yüzdesi (50..200). */
    val tickScalePercent: Int = 100,
    /** Ölçek rakamlarının merkezden uzaklığı (70..130). */
    val scaleNumberRadiusPercent: Int = 100,
    /** İbre/pointer uzunluğu (50..120). */
    val needleLengthPercent: Int = 100,
    /** İbre kökü başlığının boyutu (50..250). */
    val capSizePercent: Int = 100,
    /** Çerçeve çizgi kalınlığı (40..260). */
    val bezelWidthPercent: Int = 100,
    /** Başlık bloğunun (ad, meta, saat) ölçeği (70..140). */
    val headerScalePercent: Int = 100,
    /** Alt panel yüksekliği (60..150). */
    val dockHeightPercent: Int = 100,
    /** Alt panel kartları arası boşluk (0..250). */
    val dockGapPercent: Int = 100,

    // --- Shift LED davranışı ------------------------------------------------------
    /** LED yüksekliği (50..200). */
    val ledHeightPercent: Int = 100,
    /** Sönük LED opaklığı (5..60). */
    val ledUnlitOpacityPercent: Int = 15,
    /** LED dolum yönü. */
    val ledOrder: CustomGaugeLedOrder = CustomGaugeLedOrder.LEFT_TO_RIGHT,
    /** Kırmızı bölgede tüm LED'ler yanıp sönsün mü. */
    val ledBlinkAtLimit: Boolean = false,

    // --- Renk motoru -------------------------------------------------------------
    /** Tüm aksan renklerine uygulanan renk tonu kaydırması (-180..180). */
    val hueShiftDeg: Int = 0,
    /** Doygunluk yüzdesi (40..200; 100 = olduğu gibi). */
    val saturationPercent: Int = 100,
    /** Parlaklık yüzdesi (50..180; 100 = olduğu gibi). */
    val brightnessPercent: Int = 100
) {
    /**
     * Arayüzden gelebilecek aşırı değerleri güvenli aralığa çeker.
     *
     * Renkler 32 bit ARGB'ye maskelenir: `#FFFFFF` gibi 6 haneli bir giriş
     * yanlışlıkla sayı olarak çözülse bile alfa biti kaybolmaz.
     */
    fun sanitized(): CustomGaugeDetail = copy(
        valueColorHex = valueColorHex?.and(0xFFFFFFFFL),
        labelColorHex = labelColorHex?.and(0xFFFFFFFFL),
        tickColorHex = tickColorHex?.and(0xFFFFFFFFL),
        needleColorHex = needleColorHex?.and(0xFFFFFFFFL),
        trackColorHex = trackColorHex?.and(0xFFFFFFFFL),
        trackEmptyColorHex = trackEmptyColorHex?.and(0xFFFFFFFFL),
        redlineColorHex = redlineColorHex?.and(0xFFFFFFFFL),
        peakMarkerColorHex = peakMarkerColorHex?.and(0xFFFFFFFFL),
        ledIdleColorHex = ledIdleColorHex?.and(0xFFFFFFFFL),
        ledLowColorHex = ledLowColorHex?.and(0xFFFFFFFFL),
        ledMidColorHex = ledMidColorHex?.and(0xFFFFFFFFL),
        ledHighColorHex = ledHighColorHex?.and(0xFFFFFFFFL),
        gearPodColorHex = gearPodColorHex?.and(0xFFFFFFFFL),
        gearTextColorHex = gearTextColorHex?.and(0xFFFFFFFFL),
        panelColorHex = panelColorHex?.and(0xFFFFFFFFL),
        bezelColorHex = bezelColorHex?.and(0xFFFFFFFFL),
        backdropTintColorHex = backdropTintColorHex?.and(0xFFFFFFFFL),
        glowColorHex = glowColorHex?.and(0xFFFFFFFFL),
        emblemColorHex = emblemColorHex?.and(0xFFFFFFFFL),
        majorTickEveryRpm = majorTickEveryRpm.takeIf { it > 0 }?.coerceIn(250, 4000) ?: 0,
        tickScalePercent = tickScalePercent.coerceIn(50, 200),
        scaleNumberRadiusPercent = scaleNumberRadiusPercent.coerceIn(70, 130),
        needleLengthPercent = needleLengthPercent.coerceIn(50, 120),
        capSizePercent = capSizePercent.coerceIn(50, 250),
        bezelWidthPercent = bezelWidthPercent.coerceIn(40, 260),
        headerScalePercent = headerScalePercent.coerceIn(70, 140),
        dockHeightPercent = dockHeightPercent.coerceIn(60, 150),
        dockGapPercent = dockGapPercent.coerceIn(0, 250),
        ledHeightPercent = ledHeightPercent.coerceIn(50, 200),
        ledUnlitOpacityPercent = ledUnlitOpacityPercent.coerceIn(5, 60),
        hueShiftDeg = hueShiftDeg.coerceIn(-180, 180),
        saturationPercent = saturationPercent.coerceIn(40, 200),
        brightnessPercent = brightnessPercent.coerceIn(50, 180)
    )

    /** Renk motoru hiçbir şeyi değiştirmiyor mu? (Çizimde hızlı yol.) */
    val colorEngineIdle: Boolean
        get() = hueShiftDeg == 0 && saturationPercent == 100 && brightnessPercent == 100
}
