package com.oemcluster.pro

import com.oemcluster.pro.bridge.AudioCue
import com.oemcluster.pro.bridge.MC_DIAG_SLOTS
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.bridge.RustAudioBridge
import com.oemcluster.pro.bridge.RustAudioLayout
import com.oemcluster.pro.bridge.RustBridge
import com.oemcluster.pro.bridge.RustDiagnosticsBridge
import com.oemcluster.pro.bridge.RustMotoCrossBridge
import com.oemcluster.pro.bridge.RustSimBridge
import com.oemcluster.pro.bridge.SIM_FRAME_SLOTS
import com.oemcluster.pro.bridge.SIM_MACRO_FRAME_SLOTS
import com.oemcluster.pro.bridge.SIM_REPLAY_STATE_SLOTS
import com.oemcluster.pro.bridge.SimMacroKind
import com.oemcluster.pro.bridge.SimReplaySpeed
import com.oemcluster.pro.bridge.SimSurface
import com.oemcluster.pro.bridge.decodeDiagnosticsSnapshot
import com.oemcluster.pro.bridge.decodeSimFrame
import com.oemcluster.pro.bridge.decodeSimMacroFrame
import com.oemcluster.pro.bridge.decodeSimReplayState
import com.oemcluster.pro.cockpit.shouldUseWgpuSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class RecordingAudioBridge : MotoAudioBridge {
    val played = mutableListOf<AudioCue>()
    val stopped = mutableListOf<AudioCue>()
    var stopAllCount = 0
    var releaseCount = 0

    override fun play(cue: AudioCue) { played.add(cue) }
    override fun stop(cue: AudioCue) { stopped.add(cue) }
    override fun stopAll() { stopAllCount++ }
    override fun release() { releaseCount++ }
}

class RustBridgeContractTest {

    @Test
    fun `safe RustBridge dynamic wgpu and sweep wrappers return false cleanly without native lib`() {
        assertFalse(RustBridge.tryWarmUp())
        assertFalse(RustBridge.isWgpuDynamicReady())
        assertFalse(RustBridge.trySetGaugeSkin("ducati_panigale_v4", 1))
        assertFalse(RustBridge.tryPushTelemetry(120f, 8400f, 3, 22f, 88f, 0.7f))
        assertFalse(RustBridge.tryTriggerIgnitionSweep())
        RustMotoCrossBridge // sınıf erişilebilir olmalı
    }

    @Test
    fun `RustAudioBridge routes cleanly to fallback when JNI absent and maps layouts 0 to 7`() {
        val fake = RecordingAudioBridge()
        val bridge = RustAudioBridge(fallback = fake, initialLayout = RustAudioLayout.V4)
        assertFalse(bridge.usingNativeRust)

        AudioCue.entries.forEach { bridge.play(it) }
        bridge.stop(AudioCue.STARTER_CRANK)
        bridge.stopAll()
        assertFalse(bridge.onQuickShiftCut())
        assertFalse(bridge.setMuted(true))
        assertFalse(bridge.setVolume(0.8f))
        assertFalse(bridge.setLiveEngineParams(6500.0, 0.4, 0.5, 13000.0))
        assertFalse(bridge.setLayout(RustAudioLayout.INLINE_3))
        assertFalse(bridge.processBlock(FloatArray(256)))
        bridge.release()

        assertEquals(AudioCue.entries.size, fake.played.size)
        assertEquals(listOf(AudioCue.STARTER_CRANK), fake.stopped)
        assertEquals(1, fake.stopAllCount)
        assertEquals(1, fake.releaseCount)

        assertEquals((0..7).toList(), RustAudioLayout.entries.map { it.code })
        assertEquals(RustAudioLayout.SINGLE, RustAudioLayout.fromCylinderCount(1))
        assertEquals(RustAudioLayout.V_TWIN, RustAudioLayout.fromCylinderCount(2, "Ducati V-Twin"))
        assertEquals(RustAudioLayout.TWIN_270, RustAudioLayout.fromCylinderCount(2, "Yamaha Tenere 700 270"))
        assertEquals(RustAudioLayout.INLINE_3, RustAudioLayout.fromCylinderCount(3))
        assertEquals(RustAudioLayout.V4, RustAudioLayout.fromCylinderCount(4, "Aprilia RSV4"))
        assertEquals(RustAudioLayout.INLINE_4, RustAudioLayout.fromCylinderCount(4, "BMW S1000RR"))
    }

    @Test
    fun `RustSimBridge methods fail gracefully without JNI and decoders match C-ABI v5 slots`() {
        val sim = RustSimBridge()
        assertFalse(sim.isActive)
        assertFalse(sim.create())
        assertFalse(sim.createWithBike(ByteArray(536)))
        assertFalse(sim.setEnabled(true))
        assertFalse(sim.setControls(0.5, 0.0, 0.25, gearUp = true, gearDown = false))
        assertFalse(sim.setSurface(SimSurface.ICE))
        assertFalse(sim.runMacro(SimMacroKind.WOT_ZERO_TO_HUNDRED))
        assertFalse(sim.startReplay(DoubleArray(30), 2))
        assertFalse(sim.setReplayState(true, SimReplaySpeed.DOUBLE, 0.25))
        assertFalse(sim.step())
        assertFalse(sim.advance(0.016))
        assertNull(sim.getFrame())
        assertNull(sim.getMacroFrame())
        assertNull(sim.getReplayState())
        sim.destroy()

        assertNull(decodeSimFrame(DoubleArray(SIM_FRAME_SLOTS - 1)))
        val frame = decodeSimFrame(
            doubleArrayOf(1.5, 28.0, 9200.0, 4.0, 0.35, 0.08, 1.1, 10.0, 20.0, 420.0, 4.5, 312.0, 1.0, 0.0, 0.0),
        )
        assertNotNull(frame)
        assertEquals(28.0, frame!!.speedMs, 1e-6)
        assertEquals(4, frame.gear)
        assertTrue(frame.wheelie)
        assertFalse(frame.crashed)

        assertNull(decodeSimMacroFrame(DoubleArray(SIM_MACRO_FRAME_SLOTS - 1)))
        val macro = decodeSimMacroFrame(
            doubleArrayOf(2.0, 5.0, 32.0, 0.25, 0.0, 22.0, 7400.0, 3.0, -0.42, 48.0, 1.0, 0.72, 8500.0, 32.0, 2.0, 140.0, 1.0, 12.0),
        )
        assertNotNull(macro)
        assertEquals(2, macro!!.kindCode)
        assertTrue(macro.isColdEngine)
        assertEquals(12, macro.countdownSecLeft)

        assertNull(decodeSimReplayState(DoubleArray(SIM_REPLAY_STATE_SLOTS - 1)))
        val replay = decodeSimReplayState(doubleArrayOf(1.0, 2.0, 0.5, 10.0, 20.0, 8000.0))
        assertNotNull(replay)
        assertTrue(replay!!.playing)
        assertEquals(2, replay.speedCode)
        assertEquals(8000, replay.frameCount)
    }

    @Test
    fun `RustDiagnosticsBridge decodes 16 slots and RideScreen wgpu gate switches safely`() {
        assertNull(RustDiagnosticsBridge.readSnapshot())
        assertNull(decodeDiagnosticsSnapshot(DoubleArray(MC_DIAG_SLOTS - 1)))

        val diag = decodeDiagnosticsSnapshot(
            doubleArrayOf(1.0, 480.0, 3.0, 0.98, 0.75, 142.0, 88.0, 12.0, 1.8, 34.0, 3.0, 1.0, 0.0, 0.0, 0.0, 1.0),
        )
        assertNotNull(diag)
        assertEquals(1, diag!!.version)
        assertEquals(480L, diag.stepCount)
        assertEquals(3, diag.currentGear)
        assertEquals(142.0, diag.estimatedWheelHp, 1e-6)

        assertFalse(shouldUseWgpuSurface(rustAvailable = false, dynamicReady = true, userToggle = true, skinId = "bmw_s1000rr"))
        assertTrue(shouldUseWgpuSurface(rustAvailable = true, dynamicReady = true, userToggle = false, skinId = "ducati_panigale_v4"))
        assertFalse(shouldUseWgpuSurface(rustAvailable = true, dynamicReady = false, userToggle = false, skinId = "bmw_s1000rr"))
        assertTrue(shouldUseWgpuSurface(rustAvailable = true, dynamicReady = false, userToggle = true, skinId = "bmw_s1000rr_k67"))
        assertFalse(shouldUseWgpuSurface(rustAvailable = true, dynamicReady = false, userToggle = true, skinId = "ducati_panigale_v4"))
    }
}
