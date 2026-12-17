package com.oemcluster.pro.runtime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oemcluster.pro.bridge.RustSimBridge
import com.oemcluster.pro.bridge.SimFrameSnapshot
import com.oemcluster.pro.bridge.SimMacroKind
import com.oemcluster.pro.bridge.SimReplaySpeed
import com.oemcluster.pro.bridge.SimReplayStateSnapshot
import kotlin.math.roundToInt

/**
 * Masaüstü/emülatör test sürüşü. Aynı telemetri hattını besler; yani
 * gösterge, shift-light, vites ve teker analizcisi gerçek motosikletten
 * geliyormuş gibi davranır.
 */
class SimulationController {

    var active by mutableStateOf(false)
    var speedKmh by mutableFloatStateOf(0f)
    var gear by mutableIntStateOf(1)
    var clutchIn by mutableStateOf(false)
    var leanDeg by mutableFloatStateOf(0f)
    var wheelieDeg by mutableFloatStateOf(0f)

    // Teker süresi/mesafesi ve simülasyon devir izi (frame döngüsü tarafından güncellenir)
    var currentWheelieSec by mutableFloatStateOf(0f)
    var currentWheelieMeters by mutableFloatStateOf(0f)
    var wheelieHoldSec by mutableFloatStateOf(0f)
    var maxWheelieDeg: Double = 0.0
    var longestWheelieSec: Double = 0.0
    var longestWheelieMeters: Double = 0.0
    var lastRpm: Double = 0.0
    var filteredRpmRatePerSec: Double = 0.0
    var displayedRpm: Double = 0.0
    var rpmVelocity: Double = 0.0
    var peakHoldRpm: Double = 0.0
    var peakHoldTimerSec: Double = 0.0

    val rustSim: RustSimBridge = RustSimBridge()
    val usingRustSim: Boolean get() = rustSim.isActive

    fun start() {
        active = true
        if (!rustSim.isActive && rustSim.create()) {
            rustSim.setEnabled(true)
        }
    }

    fun applyThrottleBrakeLean(
        throttle: Float,
        brake: Float,
        leanNorm: Float,
        gearUp: Boolean = false,
        gearDown: Boolean = false,
    ): Boolean {
        if (!rustSim.isActive) return false
        return rustSim.setControls(
            throttle = throttle.toDouble().coerceIn(0.0, 1.0),
            brake = brake.toDouble().coerceIn(0.0, 1.0),
            lean = leanNorm.toDouble().coerceIn(-1.0, 1.0),
            gearUp = gearUp,
            gearDown = gearDown,
        )
    }

    fun runScenarioMacro(macro: SimMacroKind): Boolean {
        if (!rustSim.isActive && !rustSim.create()) return false
        rustSim.setEnabled(true)
        return rustSim.runMacro(macro)
    }

    fun advanceRustStep(dtSec: Double): SimFrameSnapshot? {
        if (!rustSim.isActive) return null
        if (!rustSim.advance(dtSec)) return null
        val snap = rustSim.getFrame() ?: return null
        speedKmh = (snap.speedMs * 3.6).toFloat().coerceIn(0f, 340f)
        gear = snap.gear.coerceIn(0, 8)
        leanDeg = (snap.leanRad * 180.0 / Math.PI).toFloat().coerceIn(-58f, 58f)
        wheelieDeg = if (snap.wheelie) (snap.pitchRad * 180.0 / Math.PI).toFloat().coerceIn(0f, 62f) else 0f
        return snap
    }

    fun syncRustReplayState(
        playing: Boolean,
        speedMultiplier: Float,
        seekRatio: Double = -1.0,
    ): SimReplayStateSnapshot? {
        if (!rustSim.isActive) return null
        val spd = when {
            speedMultiplier <= 0.6f -> SimReplaySpeed.HALF
            speedMultiplier >= 3.0f -> SimReplaySpeed.QUADRUPLE
            speedMultiplier >= 1.5f -> SimReplaySpeed.DOUBLE
            else -> SimReplaySpeed.NORMAL
        }
        rustSim.setReplayState(playing, spd, seekRatio)
        return rustSim.getReplayState()
    }

    fun startRustReplayForTrip(recordedFrames: DoubleArray, frameCount: Int): Boolean {
        start()
        if (!rustSim.isActive || frameCount <= 0 || recordedFrames.size < frameCount * 15) return false
        return rustSim.startReplay(recordedFrames, frameCount)
    }

    fun stop() {
        rustSim.destroy()
        active = false
        speedKmh = 0f
        gear = 1
        clutchIn = false
        leanDeg = 0f
        wheelieDeg = 0f
        currentWheelieSec = 0f
        currentWheelieMeters = 0f
        wheelieHoldSec = 0f
        maxWheelieDeg = 0.0
        longestWheelieSec = 0.0
        longestWheelieMeters = 0.0
        lastRpm = 0.0
        filteredRpmRatePerSec = 0.0
        displayedRpm = 0.0
        rpmVelocity = 0.0
        peakHoldRpm = 0.0
        peakHoldTimerSec = 0.0
        gearSequenceGuard.reset(0)
    }

    fun setSpeed(value: Float) {
        active = true
        speedKmh = value.coerceIn(0f, 340f)
        if (value < 1f) gear = if (clutchIn) gear else 0
    }

    fun selectGear(value: Int) {
        active = true
        gear = value.coerceIn(0, 8)
        if (gear > 0) clutchIn = false
        if (gear == 0) clutchIn = true
        if (speedKmh < 8f && gear > 0) speedKmh = 18f + gear * 8f
    }

    /** Sıralı vites büyütme (rocker düğmesi). */
    fun shiftUp() {
        active = true
        selectGear((gear + 1).coerceAtMost(8))
    }

    /** Sıralı vites küçültme (rocker düğmesi). */
    fun shiftDown() {
        active = true
        selectGear((gear - 1).coerceAtLeast(0))
    }

    // Simülatörde de sıralı gösterge: hedef vites uzak olsa bile panel
    // 1 -> 2 -> 3 ... şeklinde yürür, asla 1 -> 3 atlamaz.
    private val gearSequenceGuard = GearSequenceGuard()

    /** Gösterge paneline giden sıralı vites (her karede en fazla ±1 kademe). */
    fun sequentialGear(timestampNanos: Long, gearCount: Int): Int =
        gearSequenceGuard.filter(gear, gearCount, timestampNanos)

    fun setLean(value: Float) {
        active = true
        leanDeg = value.coerceIn(-58f, 58f)
        if (speedKmh < 30f && value != 0f) speedKmh = 62f
    }

    fun setWheelie(value: Float) {
        active = true
        wheelieDeg = value.coerceIn(0f, 62f)
        if (speedKmh < 35f && value > 0f) speedKmh = 68f
    }

    fun launchScenario() {
        active = true
        speedKmh = 0f
        gear = 1
        clutchIn = false
        leanDeg = 0f
        wheelieDeg = 0f
    }

    fun canyonScenario() {
        active = true
        speedKmh = 84f
        gear = 3
        clutchIn = false
        leanDeg = 42f
        wheelieDeg = 0f
    }

    fun wheelieScenario() {
        active = true
        speedKmh = 96f
        gear = 2
        clutchIn = false
        leanDeg = 0f
        wheelieDeg = 34f
    }

    fun highSpeedScenario() {
        active = true
        speedKmh = 292f
        gear = 6
        clutchIn = false
        leanDeg = 0f
        wheelieDeg = 0f
    }
}
