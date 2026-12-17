package com.oemcluster.pro

import com.oemcluster.pro.cockpit.CrashCountdownController
import com.oemcluster.pro.cockpit.CrashCountdownState
import com.oemcluster.pro.cockpit.GpxCornerAlert
import com.oemcluster.pro.cockpit.TurnByTurnState
import com.oemcluster.pro.cockpit.TurnDirection
import com.oemcluster.pro.cockpit.computeShiftLightBar
import com.oemcluster.pro.domain.ShiftLightState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RideCockpitStateTest {

    @Test
    fun `soguk motor sanal redline isindikca gercek redline a kayar`() {
        val cold = computeShiftLightBar(0.4f, 20.0, 0.88f, ShiftLightState.NORMAL, false, false)
        val warm = computeShiftLightBar(0.4f, 42.5, 0.88f, ShiftLightState.NORMAL, false, false)
        val hot = computeShiftLightBar(0.4f, 75.0, 0.88f, ShiftLightState.NORMAL, false, false)

        assertTrue(cold.isColdEngine)
        assertEquals(0.62f, cold.coldRedlineNorm, 0.001f)
        assertTrue(warm.isColdEngine)
        assertTrue(warm.coldRedlineNorm > cold.coldRedlineNorm && warm.coldRedlineNorm < hot.realRedlineNorm)
        assertFalse(hot.isColdEngine)
        assertEquals(0.88f, hot.coldRedlineNorm, 0.001f)
    }

    @Test
    fun `hareketi azalt flasi bastirir`() {
        val normal = computeShiftLightBar(0.95f, 80.0, 0.85f, ShiftLightState.OVER_REV_LIMITER, true, false)
        val reduced = computeShiftLightBar(0.95f, 80.0, 0.85f, ShiftLightState.OVER_REV_LIMITER, true, true)
        assertTrue(normal.flashOn)
        assertFalse(reduced.flashOn)
    }

    @Test
    fun `kor viraj radari 300m altinda rota ve ozetin onune gecer`() {
        val state = TurnByTurnState(
            hasRoute = true,
            direction = TurnDirection.LEFT,
            distanceM = 600,
            maneuverText = "SOLA DÖN",
            cornerAlert = GpxCornerAlert(TurnDirection.SHARP_RIGHT, 180, 55, isBlindCorner = true),
            avgSpeedKmh = 72,
        )
        val banner = state.activeBanner()
        assertTrue(banner.isAlert)
        assertEquals(TurnDirection.SHARP_RIGHT, banner.direction)
        assertTrue(banner.primaryText.contains("SERT SAĞ VİRAJ"))
        assertTrue(banner.secondaryText.contains("55 km/h"))
    }

    @Test
    fun `kaza geri sayimi iptal edilirse idle a, sure dolarsa ICE kartina gecer`() {
        val ctrl = CrashCountdownController(countdownSeconds = 3)
        assertEquals(CrashCountdownState.Idle, ctrl.state)
        ctrl.trigger()
        assertEquals(CrashCountdownState.CountingDown(3, 3), ctrl.state)
        ctrl.tickSecond()
        assertEquals(CrashCountdownState.CountingDown(2, 3), ctrl.state)
        ctrl.cancel()
        assertEquals(CrashCountdownState.Idle, ctrl.state)

        ctrl.trigger()
        ctrl.tickSecond()
        ctrl.tickSecond()
        ctrl.tickSecond()
        assertEquals(CrashCountdownState.IceActive, ctrl.state)
        ctrl.dismissIce()
        assertEquals(CrashCountdownState.Idle, ctrl.state)
    }
}
