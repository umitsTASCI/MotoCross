package com.oemcluster.pro

import com.oemcluster.pro.bridge.AudioCue
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.bridge.RustAudioBridge
import com.oemcluster.pro.bridge.RustAudioLayout
import com.oemcluster.pro.bridge.SIM_FRAME_SLOTS
import com.oemcluster.pro.cockpit.TftColorScheme
import com.oemcluster.pro.cockpit.TftThemeId
import com.oemcluster.pro.cockpit.TripArchiveEntry
import com.oemcluster.pro.cockpit.buildReplayBufferForTrip
import com.oemcluster.pro.cockpit.shouldUseWgpuSurface
import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.domain.EngineFiringConfig
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.platform.parseGpxDocument
import com.oemcluster.pro.platform.snapGpsToRouteProgressM
import com.oemcluster.pro.runtime.SimulationController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class CountingFallbackAudio : MotoAudioBridge {
    var playCalls = 0
    var releaseCalls = 0
    override fun play(cue: AudioCue) { playCalls++ }
    override fun stop(cue: AudioCue) = Unit
    override fun stopAll() = Unit
    override fun release() { releaseCalls++ }
}

class AuditFixesVerificationTest {

    @Test
    fun `RustAudioLayout maps all 13 EngineFiringConfig variants and syncBikeProfile is safe without JNI`() {
        EngineFiringConfig.entries.forEach { cfg ->
            val mapped = RustAudioLayout.fromEngineConfig(cfg)
            assertTrue("Code out of 0..7 for $cfg", mapped.code in 0..7)
        }
        assertEquals(RustAudioLayout.V4, RustAudioLayout.fromEngineConfig(EngineFiringConfig.V4_90_TWIN_PULSE))
        assertEquals(RustAudioLayout.TWIN_270, RustAudioLayout.fromEngineConfig(EngineFiringConfig.PARALLEL_TWIN_270))

        val fallback = CountingFallbackAudio()
        val bridge = RustAudioBridge(fallback = fallback, context = null)
        bridge.play(AudioCue.KEY_CLICK)
        val profile = BikeDatabaseRepository.activeBikeProfile.value
        assertFalse(bridge.syncBikeProfile(profile))
        bridge.release()
        assertEquals(1, fallback.playCalls)
        assertEquals(1, fallback.releaseCalls)
    }

    @Test
    fun `buildReplayBufferForTrip packs valid 15-slot finite frames and SimulationController accepts replay cleanly`() {
        val trip = TripArchiveEntry("t_audit", "Audit Loop", "2026-12-18", 42.5, 45, 78, 165, 42)
        val (frames, count) = buildReplayBufferForTrip(trip, sampleRateHz = 20)
        assertTrue(count >= 40)
        assertEquals(count * SIM_FRAME_SLOTS, frames.size)
        frames.forEach { v -> assertTrue("Non-finite replay slot $v", v.isFinite()) }

        val sim = SimulationController()
        assertFalse(sim.startRustReplayForTrip(frames, count))
        assertTrue(sim.active)
        sim.stop()
        assertFalse(sim.active)
    }

    @Test
    fun `snapGpsToRouteProgressM maps on-route GPS coordinates and rejects off-route or NaN`() {
        val gpx = """
            <gpx version="1.1">
              <trk><name>TEST</name><trkseg>
                <trkpt lat="40.0000" lon="29.0000"/>
                <trkpt lat="40.0045" lon="29.0000"/>
                <trkpt lat="40.0090" lon="29.0000"/>
              </trkseg></trk>
            </gpx>
        """.trimIndent()
        val route = parseGpxDocument(gpx)!!
        val snapped = snapGpsToRouteProgressM(route, 40.0046, 29.0002)
        assertNotNull(snapped)
        assertEquals(route.points[1].cumulativeDistanceM, snapped!!, 1.0)

        assertNull(snapGpsToRouteProgressM(route, 41.0000, 30.0000))
        assertNull(snapGpsToRouteProgressM(route, Double.NaN, 29.0000))
    }

    @Test
    fun `Arabic RTL, auto day-night theme and forceWgpuPreview gating behave as specified`() {
        assertTrue(AppLanguage.AR.isRtl)
        assertFalse(AppLanguage.TR.isRtl)
        assertEquals(AppLanguage.AR, AppLanguage.fromCode("ar"))

        assertEquals(TftThemeId.NIGHT, TftColorScheme.auto(systemDark = true).id)
        assertEquals(TftThemeId.DAYLIGHT, TftColorScheme.auto(systemDark = false).id)

        assertTrue(shouldUseWgpuSurface(rustAvailable = true, dynamicReady = false, userToggle = true, skinId = "bmw_s1000rr_2025"))
        assertFalse(shouldUseWgpuSurface(rustAvailable = true, dynamicReady = false, userToggle = false, skinId = "bmw_s1000rr_2025"))
    }
}
