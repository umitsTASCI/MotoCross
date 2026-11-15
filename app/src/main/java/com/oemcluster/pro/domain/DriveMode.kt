package com.oemcluster.pro.domain

/**
 * Otomatik vites (Sanal ECU) sürüş modları.
 *
 * Her mod, motorun rölanti–redline aralığında nerede vites büyüteceğini ve
 * nerede küçülteceğini belirleyen bir [DriveShiftWindow] taşır. Pencere,
 * C++ `VirtualEcuPhysicsEngine` içindeki vites durum makinesine aynen geçer;
 * böylece shift-light ile gerçek vites kararı aynı hedefi kullanır.
 *
 * - [ECO]   : Motoru boğmadan en verimli (tork tepesi çevresi) bantta tutar.
 * - [URBAN] : Fabrika tork eğrisinin mekanik optimum vites noktasını kullanır.
 * - [SPORT] : Devri sürekli güç bandında tutar; geç büyütür, erken küçültür.
 * - [CUSTOM]: Kullanıcının dört slaytla tanımladığı pencere.
 */
enum class DriveMode(
    val nativeCode: Int,
    val title: String,
    val summary: String,
    val detail: String,
    private val preset: DriveShiftWindow?
) {
    ECO(
        0,
        "ECO",
        "Yakıt verimliliği",
        "Vitesi tork tepesinin hemen çevresinde büyütür, motoru boğacak kadar " +
            "düşürmez ve erken küçültür. Tam gazda bile devri verimli bantta " +
            "sınırlar; hızlanma URBAN'a göre daha yumuşaktır.",
        DriveShiftWindow(
            upshiftLightFraction = 0.32f,
            upshiftFullFraction = 0.60f,
            downshiftFraction = 0.22f,
            aggression = 0.35f,
            ceiling = ShiftCeiling.ECONOMY
        )
    ),
    URBAN(
        1,
        "URBAN",
        "Dengeli · fabrika optimumu",
        "Tork eğrisi ile bir üst vitesin teker torku kesişimini (mekanik optimum " +
            "vites noktası) tavan olarak kullanır. Gaz açıldıkça büyütme devri " +
            "yükselir; gaz kapanınca vites zamanında küçülür. Şehir içi için " +
            "varsayılan moddur.",
        DriveShiftWindow(
            upshiftLightFraction = 0.45f,
            upshiftFullFraction = 0.90f,
            downshiftFraction = 0.30f,
            aggression = 0.60f,
            ceiling = ShiftCeiling.MECHANICAL_OPTIMAL
        )
    ),
    SPORT(
        2,
        "SPORT",
        "Güç · yüksek devir",
        "Motoru sürekli en güçlü olduğu devir bandında tutar: geç büyütür, " +
            "erken küçültür. Devir yüksek kaldığı için motoru zorlayabilir; " +
            "yakıt tüketimi, gürültü ve aşınma artar.",
        DriveShiftWindow(
            upshiftLightFraction = 0.62f,
            upshiftFullFraction = 0.97f,
            downshiftFraction = 0.44f,
            aggression = 0.85f,
            ceiling = ShiftCeiling.REDLINE
        )
    ),
    CUSTOM(
        3,
        "CUSTOM",
        "Kullanıcı ayarı",
        "Büyütme/küçültme devirlerini ve gaz tepkisini kendiniz belirlersiniz. " +
            "Değerler, rölanti ile redline arasındaki kullanılabilir devir " +
            "aralığının yüzdesidir ve güvenli sınırlara kırpılır.",
        null
    );

    /** Bu modun kullanacağı pencere: hazır modlarda sabit, CUSTOM'da [custom]. */
    fun resolve(custom: DriveShiftWindow): DriveShiftWindow =
        (preset ?: custom).sanitized()

    companion object {
        /** Kayıtlı metin bozuksa veya bilinmiyorsa güvenli varsayılan: URBAN. */
        fun fromName(value: String): DriveMode {
            val clean = value.trim()
            return entries.firstOrNull { it.name.equals(clean, ignoreCase = true) } ?: URBAN
        }

        fun fromNativeCode(code: Int): DriveMode =
            entries.firstOrNull { it.nativeCode == code } ?: URBAN
    }
}

/**
 * [DriveShiftWindow.ceiling] bir üst sınır kuralıdır: vites büyütme devri
 * tam gazda nereye kadar tırmanabilir?
 */
enum class ShiftCeiling(val nativeCode: Int) {
    /** Tork tepesi çevresi: en verimli bant (ECO). */
    ECONOMY(0),

    /** Tork eğrisinin mekanik optimum kesişimi (URBAN / fabrika davranışı). */
    MECHANICAL_OPTIMAL(1),

    /** Redline / kesici koruması (SPORT). */
    REDLINE(2),

    /** Kullanıcının tam gaz üst sınırı (CUSTOM). */
    USER(3)
}

/**
 * Otomatik vites penceresi. Tüm oranlar `idleRpm..redlineRpm` aralığına göredir.
 *
 * @param upshiftLightFraction Kapalı/hafif gazda vites büyütme noktası.
 * @param upshiftFullFraction  Tam gazda izin verilen en yüksek büyütme noktası.
 * @param downshiftFraction    Gaz kapalıyken vites küçültme eşiği.
 * @param aggression           Gazın büyütme noktasını üst sınıra taşıma hızı (0..1).
 * @param ceiling              Tam gaz üst sınır kuralı.
 */
data class DriveShiftWindow(
    val upshiftLightFraction: Float,
    val upshiftFullFraction: Float,
    val downshiftFraction: Float,
    val aggression: Float,
    val ceiling: ShiftCeiling
) {
    /**
     * Fiziksel ve mantıksal sınırlara kırpar.
     *
     * Küçültme eşiği, büyütme noktasının en az 0.06 altında kalır; aksi hâlde
     * bir üst vitese geçer geçmez devir küçültme eşiğinin altına düşer ve
     * şanzıman iki vites arasında avlanır (shift hunting).
     */
    fun sanitized(): DriveShiftWindow {
        if (!upshiftLightFraction.isFinite() || !upshiftFullFraction.isFinite() ||
            !downshiftFraction.isFinite() || !aggression.isFinite()
        ) {
            return CUSTOM_DEFAULT.sanitized()
        }
        val light = upshiftLightFraction.coerceIn(MIN_LIGHT_FRACTION, MAX_LIGHT_FRACTION)
        val full = upshiftFullFraction.coerceIn(light + MIN_FULL_GAP, 1.0f)
        val maxDown = (light - MIN_DOWN_GAP).coerceIn(MIN_DOWN_FRACTION, MAX_DOWN_FRACTION)
        val down = downshiftFraction.coerceIn(MIN_DOWN_FRACTION, maxDown)
        return copy(
            upshiftLightFraction = light,
            upshiftFullFraction = full,
            downshiftFraction = down,
            aggression = aggression.coerceIn(0.0f, 1.0f)
        )
    }

    companion object {
        const val MIN_LIGHT_FRACTION = 0.14f
        const val MAX_LIGHT_FRACTION = 0.90f
        const val MIN_FULL_GAP = 0.05f
        const val MIN_DOWN_FRACTION = 0.08f
        const val MAX_DOWN_FRACTION = 0.70f
        const val MIN_DOWN_GAP = 0.06f

        val CUSTOM_DEFAULT = DriveShiftWindow(
            upshiftLightFraction = 0.45f,
            upshiftFullFraction = 0.90f,
            downshiftFraction = 0.30f,
            aggression = 0.60f,
            ceiling = ShiftCeiling.USER
        )
    }
}
