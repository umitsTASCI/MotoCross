package com.oemcluster.pro.bridge

import androidx.compose.runtime.Immutable

const val SIM_FRAME_SLOTS = 15
const val SIM_MACRO_FRAME_SLOTS = 18
const val SIM_REPLAY_STATE_SLOTS = 6

enum class SimSurface(val code: Int) { ROAD(0), ICE(1) }

enum class SimMacroKind(val code: Int) {
    IDLE_WARMUP(0),
    WOT_ZERO_TO_HUNDRED(1),
    MOUNTAIN_TWISTIES(2),
    CITY_TURN_BY_TURN(3),
    FAULT_MATRIX(4),
    CRASH_AND_ICE_PREVIEW(5),
}

enum class SimReplaySpeed(val code: Int, val multiplier: Double) {
    HALF(0, 0.5),
    NORMAL(1, 1.0),
    DOUBLE(2, 2.0),
    QUADRUPLE(3, 4.0),
}

@Immutable
data class SimFrameSnapshot(
    val timeSec: Double,
    val speedMs: Double,
    val rpm: Double,
    val gear: Int,
    val leanRad: Double,
    val pitchRad: Double,
    val headingRad: Double,
    val xMeters: Double,
    val yMeters: Double,
    val odometerMeters: Double,
    val accelMs2: Double,
    val effectiveRadiusMm: Double,
    val wheelie: Boolean,
    val stoppie: Boolean,
    val crashed: Boolean,
)

@Immutable
data class SimMacroFrameSnapshot(
    val kindCode: Int,
    val timeSec: Double,
    val durationSec: Double,
    val progress: Double,
    val finished: Boolean,
    val speedMs: Double,
    val rpm: Double,
    val gear: Int,
    val leanRad: Double,
    val coolantTempC: Double,
    val isColdEngine: Boolean,
    val virtualRedlineRatio: Double,
    val virtualRedlineRpm: Double,
    val warningBits: Int,
    val maneuverCode: Int,
    val distanceMeters: Double,
    val iceStateCode: Int,
    val countdownSecLeft: Int,
)

@Immutable
data class SimReplayStateSnapshot(
    val playing: Boolean,
    val speedCode: Int,
    val progress: Double,
    val positionSec: Double,
    val durationSec: Double,
    val frameCount: Int,
)

fun decodeSimFrame(slots: DoubleArray): SimFrameSnapshot? {
    if (slots.size < SIM_FRAME_SLOTS) return null
    return SimFrameSnapshot(
        timeSec = slots[0],
        speedMs = slots[1],
        rpm = slots[2],
        gear = slots[3].toInt(),
        leanRad = slots[4],
        pitchRad = slots[5],
        headingRad = slots[6],
        xMeters = slots[7],
        yMeters = slots[8],
        odometerMeters = slots[9],
        accelMs2 = slots[10],
        effectiveRadiusMm = slots[11],
        wheelie = slots[12] >= 0.5,
        stoppie = slots[13] >= 0.5,
        crashed = slots[14] >= 0.5,
    )
}

fun decodeSimMacroFrame(slots: DoubleArray): SimMacroFrameSnapshot? {
    if (slots.size < SIM_MACRO_FRAME_SLOTS) return null
    return SimMacroFrameSnapshot(
        kindCode = slots[0].toInt(),
        timeSec = slots[1],
        durationSec = slots[2],
        progress = slots[3],
        finished = slots[4] >= 0.5,
        speedMs = slots[5],
        rpm = slots[6],
        gear = slots[7].toInt(),
        leanRad = slots[8],
        coolantTempC = slots[9],
        isColdEngine = slots[10] >= 0.5,
        virtualRedlineRatio = slots[11],
        virtualRedlineRpm = slots[12],
        warningBits = slots[13].toInt(),
        maneuverCode = slots[14].toInt(),
        distanceMeters = slots[15],
        iceStateCode = slots[16].toInt(),
        countdownSecLeft = slots[17].toInt(),
    )
}

fun decodeSimReplayState(slots: DoubleArray): SimReplayStateSnapshot? {
    if (slots.size < SIM_REPLAY_STATE_SLOTS) return null
    return SimReplayStateSnapshot(
        playing = slots[0] >= 0.5,
        speedCode = slots[1].toInt(),
        progress = slots[2],
        positionSec = slots[3],
        durationSec = slots[4],
        frameCount = slots[5].toInt(),
    )
}

/**
 * Tip güvenli Rust `motocross-sim` köprüsü (`mc_sim_*`, `MC_API_VERSION = 5`).
 * JNI sembolleri açılana kadar `UnsatisfiedLinkError` yakalayıp güvenli `false`/`null` döner.
 */
class RustSimBridge {
    private var handle: Long = 0L
    private val frameBuf = DoubleArray(SIM_FRAME_SLOTS)
    private val macroBuf = DoubleArray(SIM_MACRO_FRAME_SLOTS)
    private val replayBuf = DoubleArray(SIM_REPLAY_STATE_SLOTS)

    val isActive: Boolean get() = handle != 0L

    fun create(): Boolean {
        destroy()
        handle = callLongSafe { nativeSimCreate() }
        return handle != 0L
    }

    fun createWithBike(bikeConfigBytes: ByteArray): Boolean {
        if (bikeConfigBytes.isEmpty()) return false
        destroy()
        handle = callLongSafe { nativeSimCreateWithBike(bikeConfigBytes) }
        return handle != 0L
    }

    fun destroy() {
        val h = handle
        handle = 0L
        if (h != 0L && RustBridge.available && jniLinked) {
            try { nativeSimDestroy(h) } catch (_: UnsatisfiedLinkError) { jniLinked = false } catch (_: Throwable) {}
        }
    }

    fun setEnabled(enabled: Boolean): Boolean = callIntSafe { nativeSimSetEnabled(it, if (enabled) 1 else 0) }
    fun setControls(throttle: Double, brake: Double, lean: Double, gearUp: Boolean, gearDown: Boolean): Boolean =
        callIntSafe { nativeSimSetControls(it, throttle, brake, lean, if (gearUp) 1 else 0, if (gearDown) 1 else 0) }
    fun setSurface(surface: SimSurface): Boolean = callIntSafe { nativeSimSetSurface(it, surface.code) }
    fun runMacro(macro: SimMacroKind): Boolean = callIntSafe { nativeSimRunMacro(it, macro.code) }
    fun startReplay(recordedFrames: DoubleArray, frameCount: Int): Boolean =
        callIntSafe { nativeSimStartReplay(it, recordedFrames, frameCount) }
    fun setReplayState(playing: Boolean, speed: SimReplaySpeed, seekRatio: Double = -1.0): Boolean =
        callIntSafe { nativeSimSetReplayState(it, if (playing) 1 else 0, speed.code, seekRatio) }
    fun step(): Boolean = callIntSafe { nativeSimStep(it) }
    fun advance(dtSec: Double): Boolean = callIntSafe { nativeSimAdvance(it, dtSec) }

    fun getFrame(): SimFrameSnapshot? = if (callIntSafe { nativeSimGetFrame(it, frameBuf) }) decodeSimFrame(frameBuf) else null
    fun getMacroFrame(): SimMacroFrameSnapshot? = if (callIntSafe { nativeSimGetMacroFrame(it, macroBuf) }) decodeSimMacroFrame(macroBuf) else null
    fun getReplayState(): SimReplayStateSnapshot? = if (callIntSafe { nativeSimGetReplayState(it, replayBuf) }) decodeSimReplayState(replayBuf) else null

    private inline fun callLongSafe(block: () -> Long): Long {
        if (!RustBridge.available || !jniLinked) return 0L
        return try { block() } catch (_: UnsatisfiedLinkError) { jniLinked = false; 0L } catch (_: Throwable) { 0L }
    }

    private inline fun callIntSafe(block: (Long) -> Int): Boolean {
        val h = handle
        if (h == 0L || !RustBridge.available || !jniLinked) return false
        return try { block(h) == 0 } catch (_: UnsatisfiedLinkError) { jniLinked = false; handle = 0L; false } catch (_: Throwable) { false }
    }

    companion object {
        @Volatile
        private var jniLinked: Boolean = true

        @JvmStatic external fun nativeSimCreate(): Long
        @JvmStatic external fun nativeSimCreateWithBike(bikeConfigBytes: ByteArray): Long
        @JvmStatic external fun nativeSimDestroy(handle: Long)
        @JvmStatic external fun nativeSimSetEnabled(handle: Long, enabled: Int): Int
        @JvmStatic external fun nativeSimSetControls(handle: Long, throttle: Double, brake: Double, lean: Double, gearUp: Int, gearDown: Int): Int
        @JvmStatic external fun nativeSimSetSurface(handle: Long, surfaceCode: Int): Int
        @JvmStatic external fun nativeSimRunMacro(handle: Long, macroCode: Int): Int
        @JvmStatic external fun nativeSimStartReplay(handle: Long, recordedFrames: DoubleArray, frameCount: Int): Int
        @JvmStatic external fun nativeSimSetReplayState(handle: Long, playing: Int, speedCode: Int, seekRatio: Double): Int
        @JvmStatic external fun nativeSimStep(handle: Long): Int
        @JvmStatic external fun nativeSimAdvance(handle: Long, dtSec: Double): Int
        @JvmStatic external fun nativeSimGetFrame(handle: Long, out: DoubleArray): Int
        @JvmStatic external fun nativeSimGetMacroFrame(handle: Long, out: DoubleArray): Int
        @JvmStatic external fun nativeSimGetReplayState(handle: Long, out: DoubleArray): Int
    }
}
