package com.oemcluster.pro.bridge

import androidx.compose.runtime.Immutable

const val MC_DIAG_SLOTS = 16
const val MC_DIAG_VERSION = 1

@Immutable
data class RustDiagnosticsSnapshot(
    val version: Int,
    val stepCount: Long,
    val currentGear: Int,
    val gearConfidence: Double,
    val normalizedRpmRatio: Double,
    val estimatedWheelHp: Double,
    val estimatedWheelTorqueNm: Double,
    val maxWheelieAngleDeg: Double,
    val longestWheelieDurationSec: Double,
    val longestWheelieDistanceMeters: Double,
    val ignitionBootPhaseCode: Int,
    val nightModeFactor: Double,
    val tractionControlActive: Boolean,
    val isNeutral: Boolean,
    val isClutchPulled: Boolean,
    val transmissionStateCode: Int,
)

fun decodeDiagnosticsSnapshot(slots: DoubleArray): RustDiagnosticsSnapshot? {
    if (slots.size < MC_DIAG_SLOTS) return null
    return RustDiagnosticsSnapshot(
        version = slots[0].toInt(),
        stepCount = slots[1].toLong(),
        currentGear = slots[2].toInt(),
        gearConfidence = slots[3],
        normalizedRpmRatio = slots[4],
        estimatedWheelHp = slots[5],
        estimatedWheelTorqueNm = slots[6],
        maxWheelieAngleDeg = slots[7],
        longestWheelieDurationSec = slots[8],
        longestWheelieDistanceMeters = slots[9],
        ignitionBootPhaseCode = slots[10].toInt(),
        nightModeFactor = slots[11],
        tractionControlActive = slots[12] >= 0.5,
        isNeutral = slots[13] >= 0.5,
        isClutchPulled = slots[14] >= 0.5,
        transmissionStateCode = slots[15].toInt(),
    )
}

/**
 * Rust `mc_engine_diagnostics_slots` / `mc_engine_get_diagnostics_snapshot` köprüsü.
 */
object RustDiagnosticsBridge {
    @Volatile
    private var jniLinked: Boolean = true
    private val slotBuffer = DoubleArray(MC_DIAG_SLOTS)

    fun readSnapshot(): RustDiagnosticsSnapshot? {
        if (!RustBridge.available || !jniLinked) return null
        return try {
            val slots = nativeDiagnosticsSlots().coerceIn(MC_DIAG_SLOTS, 64)
            val target = if (slots == slotBuffer.size) slotBuffer else DoubleArray(slots)
            val rc = nativeGetDiagnosticsSnapshot(target)
            if (rc == 0) decodeDiagnosticsSnapshot(target) else null
        } catch (_: UnsatisfiedLinkError) {
            jniLinked = false
            null
        } catch (_: Throwable) {
            null
        }
    }

    @JvmStatic external fun nativeDiagnosticsSlots(): Int

    @JvmStatic external fun nativeGetDiagnosticsSnapshot(out: DoubleArray): Int
}
