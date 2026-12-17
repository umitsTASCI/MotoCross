package com.oemcluster.pro

import com.oemcluster.pro.bridge.AudioCue
import com.oemcluster.pro.ignition.IgnitionEffect
import com.oemcluster.pro.ignition.IgnitionMode
import com.oemcluster.pro.ignition.IgnitionPhase
import com.oemcluster.pro.ignition.IgnitionSequencer
import com.oemcluster.pro.ignition.KeyPos
import com.oemcluster.pro.platform.HapticEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IgnitionSequencerTest {

    private fun runAuto(seq: IgnitionSequencer, until: Long): List<IgnitionEffect> {
        val all = ArrayList<IgnitionEffect>()
        var t = 0L
        while (t <= until) { all += seq.advance(t); t += 16 }
        return all
    }

    @Test
    fun `otomatik mod 2 saniyede biter ve bir kez Finished verir`() {
        val seq = IgnitionSequencer(IgnitionMode.AUTO, reduceMotion = false)
        val fx = runAuto(seq, 2200)
        assertEquals(1, fx.count { it == IgnitionEffect.Finished })
        assertEquals(1, fx.count { it == IgnitionEffect.Sweep })
        assertTrue(seq.frame(2100).done)
    }

    @Test
    fun `otomatik modda sira klik pompa mars ateslemeyi izler`() {
        val seq = IgnitionSequencer(IgnitionMode.AUTO, reduceMotion = false)
        val fx = runAuto(seq, 2200)
        val order = listOf<IgnitionEffect>(
            IgnitionEffect.Audio(AudioCue.KEY_CLICK),
            IgnitionEffect.Audio(AudioCue.FUEL_PUMP),
            IgnitionEffect.Audio(AudioCue.STARTER_CRANK),
            IgnitionEffect.Audio(AudioCue.ENGINE_FIRE),
        ).map { fx.indexOf(it) }
        assertTrue(order.all { it >= 0 })
        assertEquals(order.sorted(), order)
        assertTrue(fx.contains(IgnitionEffect.Haptic(HapticEvent.STARTER_PULSE)))
        // Marş haptic ve sesi eşzamanlı aynı anda başlar.
        assertEquals(
            fx.indexOf(IgnitionEffect.Haptic(HapticEvent.STARTER_PULSE)) + 1,
            fx.indexOf(IgnitionEffect.Audio(AudioCue.STARTER_CRANK)),
        )
    }

    @Test
    fun `self test lambalari yarim saniye yanar`() {
        val seq = IgnitionSequencer(IgnitionMode.AUTO, false)
        seq.advance(0)
        assertFalse(seq.frame(100).lampsLit)
        assertTrue(seq.frame(300).lampsLit)
        assertTrue(seq.frame(740).lampsLit)
        assertFalse(seq.frame(760).lampsLit)
    }

    @Test
    fun `hareketi azalt surmeyi ve anahtar animasyonunu kapatir`() {
        val seq = IgnitionSequencer(IgnitionMode.AUTO, reduceMotion = true)
        val fx = runAuto(seq, 2200)
        assertFalse(fx.contains(IgnitionEffect.Sweep))
        assertEquals(0f, seq.frame(500).rpmNorm, 0f)
        assertEquals(KeyPos.LOCK.angle, seq.frame(100).keyAngle, 0f)
        assertEquals(KeyPos.IGN.angle, seq.frame(300).keyAngle, 0f)
    }

    @Test
    fun `gec her sesi keser ve hemen biter`() {
        val seq = IgnitionSequencer(IgnitionMode.AUTO, false)
        seq.advance(0); seq.advance(700)
        val fx = seq.skip()
        assertTrue(fx.contains(IgnitionEffect.HapticStop))
        assertTrue(fx.contains(IgnitionEffect.AudioStop(AudioCue.STARTER_CRANK)))
        assertTrue(fx.contains(IgnitionEffect.Finished))
        assertTrue(seq.skip().isEmpty())
        assertTrue(seq.advance(900).isEmpty())
    }

    @Test
    fun `manuel mod marsi yalnizca IGN ve hazirken dondurur`() {
        val seq = IgnitionSequencer(IgnitionMode.MANUAL, false)
        assertTrue(seq.setStartHeld(true, 0).isEmpty())
        seq.setKeyPos(KeyPos.IGN, 100)
        assertTrue("hazir degil", seq.setStartHeld(true, 200).isEmpty())
        assertFalse(seq.frame(200).startEnabled)
        assertTrue(seq.frame(800).startEnabled)
        val crank = seq.setStartHeld(true, 800)
        assertTrue(crank.contains(IgnitionEffect.Haptic(HapticEvent.STARTER_PULSE)))
        assertEquals(KeyPos.START, seq.frame(900).keyPos)
    }

    @Test
    fun `manuel mod birakinca mars durur ve motor atesemez`() {
        val seq = IgnitionSequencer(IgnitionMode.MANUAL, false)
        seq.setKeyPos(KeyPos.IGN, 0)
        seq.setStartHeld(true, 700)
        val stop = seq.setStartHeld(false, 1000)
        assertTrue(stop.contains(IgnitionEffect.HapticStop))
        assertFalse(seq.frame(1100).engineRunning)
        assertEquals(KeyPos.IGN, seq.frame(1100).keyPos)
    }

    @Test
    fun `manuel mod basili tutunca atesler ve biter`() {
        val seq = IgnitionSequencer(IgnitionMode.MANUAL, false)
        seq.setKeyPos(KeyPos.IGN, 0)
        seq.setStartHeld(true, 700)
        val fire = seq.advance(1300)
        assertTrue(fire.contains(IgnitionEffect.Audio(AudioCue.ENGINE_FIRE)))
        assertTrue(seq.frame(1300).engineRunning)
        val end = seq.advance(1300 + 560)
        assertTrue(end.contains(IgnitionEffect.Finished))
        assertEquals(IgnitionPhase.DONE, seq.frame(2000).phase)
    }

    @Test
    fun `anahtar OFFa donunce self test sifirlanir`() {
        val seq = IgnitionSequencer(IgnitionMode.MANUAL, false)
        seq.setKeyPos(KeyPos.IGN, 0)
        assertTrue(seq.frame(100).lampsLit)
        seq.setKeyPos(KeyPos.OFF, 200)
        assertFalse(seq.frame(300).lampsLit)
        assertFalse(seq.frame(900).startEnabled)
    }
}
