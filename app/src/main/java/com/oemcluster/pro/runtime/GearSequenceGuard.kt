package com.oemcluster.pro.runtime

/**
 * Sıralı vites göstergesi değişmezi (display-level invariant).
 *
 * C++ Sanal ECU motoru vitesleri artık ±1 kademe değiştirir; bu sınıf aynı
 * kuralı Kotlin tarafında da garanti eder. Amaç, ham telemetride bir sıçrama
 * olsa bile (profil değişimi, sensör kopması, simülatörde uzak vites seçimi)
 * gösterge panelinin asla `1 -> 3` gibi bir vites atlamamasıdır:
 *
 * - N (0) durumundan yalnızca 1. vitese geçilir.
 * - Her değişim tek kademedir (1 -> 2 -> 3 ... ve 3 -> 2 -> 1 -> N).
 * - Bir vites en az [minHoldNanos] boyunca ekranda kalır; böylece hızlı bir
 *   hedef seçiminde bile rakamlar sırayla "tıklayarak" ilerler.
 *
 * Sınıf saf Kotlin'dir (Android bağımlılığı yok), bu yüzden JVM testinde
 * doğrudan çalıştırılabilir.
 */
class GearSequenceGuard(
    private val minHoldNanos: Long = DEFAULT_MIN_HOLD_NANOS
) {

    var displayedGear: Int = 0
        private set

    private var lastChangeNanos: Long = Long.MIN_VALUE / 4L

    /** Motor sıfırlandığında / profil değiştiğinde çağrılır. */
    fun reset(gear: Int = 0, timestampNanos: Long = 0L) {
        displayedGear = gear.coerceAtLeast(0)
        lastChangeNanos = timestampNanos
    }

    /**
     * Ham vites değerini sıralı bir gösterge değerine indirger.
     *
     * @param rawGear C++ motorundan gelen vites (0 = N).
     * @param gearCount Motosikletin toplam vites sayısı (N hariç).
     * @param timestampNanos Kare zaman damgası (nanosaniye).
     */
    fun filter(rawGear: Int, gearCount: Int, timestampNanos: Long): Int {
        val maxGear = gearCount.coerceIn(1, 8)
        var target = rawGear.coerceIn(0, maxGear)

        // Profil küçüldüyse (örn. 6 -> 5 vitesli motosiklet) hedefi kırp.
        if (displayedGear > maxGear) {
            displayedGear = maxGear
        }

        if (target == displayedGear) return displayedGear

        if (displayedGear <= 0) {
            // N'den yalnızca 1'e: kalkışta asla 2/3/4 ile başlanmaz.
            if (target <= 0) {
                displayedGear = 0
                return 0
            }
            target = 1
            displayedGear = 1
            lastChangeNanos = timestampNanos
            return 1
        }

        val elapsed = timestampNanos - lastChangeNanos
        if (elapsed in 0 until minHoldNanos) {
            // Kare zaman damgası geriye sarmadıysa mevcut vitesi koru.
            return displayedGear
        }

        val next = if (target > displayedGear) displayedGear + 1 else displayedGear - 1
        displayedGear = next.coerceIn(0, maxGear)
        lastChangeNanos = timestampNanos
        return displayedGear
    }

    companion object {
        /** 120 Hz'de ~11 kare: her vites gözle görülür şekilde okunur. */
        const val DEFAULT_MIN_HOLD_NANOS: Long = 90_000_000L
    }
}
