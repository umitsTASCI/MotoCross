package com.oemcluster.pro.catalog

/**
 * Detay katmanının, seçili forma göre çizilmeyen eksenleri.
 *
 * Neden gerekli: `CustomGaugeDetail` otuz yedi eksen taşıyor ve atölye hepsini her formda
 * gösteriyor. Oysa bazı eksenler yalnızca belirli gövde ailelerinde karşılık buluyor —
 * örneğin `needleLengthPercent` bir yayda iğnenin uzunluğunu değiştirir, bir merdiven
 * gövdede çizilecek iğne yoktur; `dialSweepDeg` ise radyal geometrinin kendisidir ve bir
 * çubukta yay yoktur. Kullanıcı o ayarı çevirdiğinde hiçbir şeyin değişmemesi "ayar
 * bozuk" hissi veriyordu; bu tablo o sessizliği görünür kılar.
 *
 * Tablo **kaynaktan türetilmiştir**, elle yazılmış bir varsayım değil: `GaugeCapabilityMatrixTest`
 * `CustomGaugeRenderer.kt` içindeki çağrı grafiğini çıkarıp her eksenin her formdan
 * erişilebilir olup olmadığını hesaplar ve bu tabloyla karşılaştırır. Renderer'a yeni bir
 * bağlantı eklendiğinde test, tabloyu güncellemeyi zorunlu kılar.
 *
 * Tabloda olmayan otuz eksen her formda geçerlidir: renkler ortak `ink()`/`color()` hattından,
 * tipografi ortak metin çizicisinden, shift LED'i ve başlık/alt panel dekoru form seçiminden
 * önce çizilen iskeletten gelir.
 */
enum class GaugeAxis {
    /** `tickColorHex` — çentik mürekkebi. */
    TICK_COLOR,

    /** `needleColorHex` — iğne gövdesi. */
    NEEDLE_COLOR,

    /** `peakMarkerColorHex` — tepe işareti. */
    PEAK_MARKER_COLOR,

    /** `tickScalePercent` — çentik boyu/kalınlığı. */
    TICK_SCALE,

    /** `scaleNumberRadiusPercent` — ölçek rakamlarının yarıçapı. */
    SCALE_RADIUS,

    /** `needleLengthPercent` — iğne uzunluğu. */
    NEEDLE_LENGTH,

    /** `capSizePercent` — iğne kökü başlığı. */
    CAP_SIZE,

    // --- Yay ailesine özgü eksenler -------------------------------------------
    // Aşağıdaki altı ayar yalnızca `drawCustomArc` ve `drawCustomRing` içinde okunur:
    // yayın genişliği, dönüşü, yönü, yarıçapı ve başlangıç açısı radyal geometrinin
    // kavramlarıdır; bir çubukta veya merdivende karşılıkları yoktur. İğne kökü de
    // yalnızca radyal iğne çizicilerinde (`drawCustomArcPointer`, `drawCustomRingNeedle`)
    // kullanılır.

    /** `dialSweepDeg` — yayın toplam açısı. */
    DIAL_SWEEP,

    /** `dialRotationDeg` — ölçeğin dönüşü. */
    DIAL_ROTATION,

    /** `dialDirection` — saat yönü / tersi. */
    DIAL_DIRECTION,

    /** `dialRadiusPercent` — yayın yarıçapı. */
    DIAL_RADIUS,

    /** `dialStartAngleDeg` — yayın başlangıç açısı. */
    DIAL_START_ANGLE,

    /** `needleCap` — iğne kökü başlığının biçimi. */
    NEEDLE_CAP
}

/** Renderer'ın `when (cfg.form)` dallarında gerçekten ayırdığı sekiz gövde ailesi. */
enum class GaugeFormFamily {
    ARC,
    BAR,
    VERTICAL,
    DUAL_VERTICAL,
    RING,
    STAIRCASE,
    SPLIT_COLUMNS,
    DOT_MATRIX
}

/**
 * On iki form değerinin sekiz çizim ailesine eşlenmesi.
 *
 * Sol/sağ ve üst/alt varyantları aynı çizim fonksiyonunu paylaşır; aile ayrımı bu yüzden
 * `drawCustom*` fonksiyonlarıyla birebir örtüşür.
 */
val CustomGaugeForm.renderFamily: GaugeFormFamily
    get() = when (this) {
        CustomGaugeForm.ARC_LEFT, CustomGaugeForm.ARC_RIGHT -> GaugeFormFamily.ARC
        CustomGaugeForm.BAR_TOP, CustomGaugeForm.BAR_BOTTOM -> GaugeFormFamily.BAR
        CustomGaugeForm.VERTICAL_LEFT, CustomGaugeForm.VERTICAL_RIGHT -> GaugeFormFamily.VERTICAL
        CustomGaugeForm.DUAL_VERTICAL -> GaugeFormFamily.DUAL_VERTICAL
        CustomGaugeForm.RING_LEFT, CustomGaugeForm.RING_RIGHT -> GaugeFormFamily.RING
        CustomGaugeForm.STAIRCASE -> GaugeFormFamily.STAIRCASE
        CustomGaugeForm.SPLIT_COLUMNS -> GaugeFormFamily.SPLIT_COLUMNS
        CustomGaugeForm.DOT_MATRIX -> GaugeFormFamily.DOT_MATRIX
    }

object GaugeCapabilities {

    /** Yay/halka dışındaki altı aile: radyal geometri ayarlarının hiçbiri çizilmez. */
    private val RADIAL_BLIND: Set<GaugeFormFamily> = setOf(
        GaugeFormFamily.BAR,
        GaugeFormFamily.VERTICAL,
        GaugeFormFamily.DUAL_VERTICAL,
        GaugeFormFamily.STAIRCASE,
        GaugeFormFamily.SPLIT_COLUMNS,
        GaugeFormFamily.DOT_MATRIX
    )

    /**
     * Eksen → o ekseni çizmeyen aileler.
     *
     * Kaynak: `CustomGaugeRenderer.kt` çağrı grafiği (v5.9.3). Her satır
     * `GaugeCapabilityMatrixTest` tarafından renderer metnine karşı doğrulanır.
     */
    private val blindFamilies: Map<GaugeAxis, Set<GaugeFormFamily>> = mapOf(
        GaugeAxis.TICK_COLOR to setOf(
            GaugeFormFamily.DUAL_VERTICAL,
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS
        ),
        GaugeAxis.NEEDLE_COLOR to setOf(
            GaugeFormFamily.BAR,
            GaugeFormFamily.VERTICAL,
            GaugeFormFamily.DUAL_VERTICAL,
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS
        ),
        GaugeAxis.PEAK_MARKER_COLOR to setOf(
            GaugeFormFamily.BAR,
            GaugeFormFamily.VERTICAL,
            GaugeFormFamily.DUAL_VERTICAL,
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS,
            GaugeFormFamily.DOT_MATRIX
        ),
        GaugeAxis.TICK_SCALE to setOf(
            GaugeFormFamily.DUAL_VERTICAL,
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS
        ),
        GaugeAxis.SCALE_RADIUS to setOf(
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS
        ),
        GaugeAxis.NEEDLE_LENGTH to setOf(
            GaugeFormFamily.BAR,
            GaugeFormFamily.VERTICAL,
            GaugeFormFamily.DUAL_VERTICAL,
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS
        ),
        GaugeAxis.CAP_SIZE to setOf(
            GaugeFormFamily.BAR,
            GaugeFormFamily.VERTICAL,
            GaugeFormFamily.DUAL_VERTICAL,
            GaugeFormFamily.STAIRCASE,
            GaugeFormFamily.SPLIT_COLUMNS,
            GaugeFormFamily.DOT_MATRIX
        ),

        // Radyal geometri: yalnızca yay ve halka çizer.
        GaugeAxis.DIAL_SWEEP to RADIAL_BLIND,
        GaugeAxis.DIAL_ROTATION to RADIAL_BLIND,
        GaugeAxis.DIAL_DIRECTION to RADIAL_BLIND,
        GaugeAxis.DIAL_RADIUS to RADIAL_BLIND,
        GaugeAxis.DIAL_START_ANGLE to RADIAL_BLIND,
        GaugeAxis.NEEDLE_CAP to RADIAL_BLIND
    )

    /** [axis] seçili formda çizilir mi? */
    fun applies(form: CustomGaugeForm, axis: GaugeAxis): Boolean =
        form.renderFamily !in blindFor(axis)

    /** [axis] hangi ailelerde çizilmez? Testin ve panelin tek okuma noktası. */
    fun blindFor(axis: GaugeAxis): Set<GaugeFormFamily> =
        blindFamilies[axis] ?: emptySet()

    /** Seçili formda karşılığı olmayan eksenler; atölye rozetleri buradan beslenir. */
    fun blindAxes(form: CustomGaugeForm): List<GaugeAxis> =
        GaugeAxis.entries.filter { !applies(form, it) }

    /** Testin tabloyu eksiksiz dolaşabilmesi için. */
    val declaredAxes: List<GaugeAxis> get() = GaugeAxis.entries
}
