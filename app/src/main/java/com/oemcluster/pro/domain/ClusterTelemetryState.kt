package com.oemcluster.pro.domain

/**
 * Rust cluster köprüsünün 32 slotluk paketi — `docs/SHADOW_MODE.md` §2.3.
 *
 * Paket **append-only**: slot sırası donmuştur (`MC_CLUSTER_SLOT_*`,
 * `rust/motocross-ffi/include/motocross.h`). Yeni alan yalnız kuyruk slotuna
 * (29–31) girer veya sürüm artışıyla 31'in ötesine uzar; mevcut hiçbir indeks
 * kaymaz.
 *
 * Bu sınıf Android'sizdir: yalnız [fromPacket] ile doldurulur, hiçbir yere
 * yazılmaz ve renderer'ın C++ sonucunu görmesini etkilemez (shadow flag
 * kapalıyken paket hiç okunmaz).
 */
data class ClusterTelemetryState(
    val schemaVersion: Double,
    val coolantC: Double,
    val coolantFraction: Double,
    val tempZone: TempZone,
    val fanOn: Boolean,
    val coldStartRpmOffset: Double,
    val fuelPercent: Double,
    val fuelDisplayedPercent: Double,
    val fuelLitres: Double,
    val fuelReserve: Boolean,
    val fuelEmpty: Boolean,
    val fuelSloshPercent: Double,
    val odometerTotalKm: Double,
    val tripAKm: Double,
    val tripBKm: Double,
    val wheelPositions: List<Double>,
    val odometerTotalRolledOver: Boolean,
    val telltaleMask: Int,
    val telltaleProveOutActive: Boolean,
    val backlightNightFactor: Double,
    val backlightBrightness: Double,
    val backlightLux: Double,
    val backlightIsNight: Boolean
) {
    /** Slot 3: `0 cold, 1 normal, 2 warm, 3 hot`. */
    enum class TempZone { COLD, NORMAL, WARM, HOT }

    companion object {
        /** `MC_CLUSTER_SLOTS` — paket her zaman 32 double. */
        const val SLOT_COUNT = 32

        /** Slot 0: paket sürümü (`MC_CLUSTER_API_VERSION`). */
        const val SCHEMA_VERSION = 1.0

        // Tell-tale bitleri, LSB önce (header'daki MC_TT_* sırası).
        const val TT_OIL_PRESSURE = 1 shl 0
        const val TT_BATTERY = 1 shl 1
        const val TT_COOLANT_HOT = 1 shl 2
        const val TT_FUEL_RESERVE = 1 shl 3
        const val TT_ABS_FAULT = 1 shl 4
        const val TT_TC_ACTIVE = 1 shl 5
        const val TT_NEUTRAL = 1 shl 6
        const val TT_HIGH_BEAM = 1 shl 7
        const val TT_LOW_BEAM = 1 shl 8
        const val TT_TURN_LEFT = 1 shl 9
        const val TT_TURN_RIGHT = 1 shl 10
        const val TT_CHECK_ENGINE = 1 shl 11
        const val TT_MASTER_WARNING = 1 shl 12

        /**
         * 32 double'lık paketi tipli duruma çevirir.
         *
         * Kısa paket veya yabancı sürüm (`packet[0] != 1.0`) `null` döner:
         * çağıran taraf eski/yeni sürümü karıştırmaz.
         */
        fun fromPacket(packet: DoubleArray): ClusterTelemetryState? {
            if (packet.size < SLOT_COUNT) return null
            if (packet[0] != SCHEMA_VERSION) return null
            // Slot 3 bir enum'dur: NaN veya aralık dışı kod sessizce NORMAL'a
            // düşmez, paketin tamamı geçersiz sayılır (çağıran `null` görür ve
            // renderer C++ değerlerini göstermeye devam eder).
            val tempZone = tempZoneFromCode(packet[3]) ?: return null
            return ClusterTelemetryState(
                schemaVersion = packet[0],
                coolantC = packet[1],
                coolantFraction = packet[2],
                tempZone = tempZone,
                fanOn = packet[4] > 0.5,
                coldStartRpmOffset = packet[5],
                fuelPercent = packet[6],
                fuelDisplayedPercent = packet[7],
                fuelLitres = packet[8],
                fuelReserve = packet[9] > 0.5,
                fuelEmpty = packet[10] > 0.5,
                fuelSloshPercent = packet[11],
                odometerTotalKm = packet[12],
                tripAKm = packet[13],
                tripBKm = packet[14],
                wheelPositions = List(7) { index -> packet[15 + index] },
                odometerTotalRolledOver = packet[22] > 0.5,
                telltaleMask = packet[23].toInt(),
                telltaleProveOutActive = packet[24] > 0.5,
                backlightNightFactor = packet[25],
                backlightBrightness = packet[26],
                backlightLux = packet[27],
                backlightIsNight = packet[28] > 0.5
            )
        }

        /**
         * Slot 3: `0 cold, 1 normal, 2 warm, 3 hot`.
         *
         * Tam eşleme: eksik `1 -> NORMAL` burada kapatıldı. NaN ve aralık dışı
         * kod `null` döner; hiçbir değer sessizce NORMAL'a düşmez.
         */
        private fun tempZoneFromCode(code: Double): TempZone? = when (code) {
            0.0 -> TempZone.COLD
            1.0 -> TempZone.NORMAL
            2.0 -> TempZone.WARM
            3.0 -> TempZone.HOT
            else -> null
        }
    }
}
