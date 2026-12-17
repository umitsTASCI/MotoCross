package com.oemcluster.pro.bridge

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Saf Kotlin PCM üreticileri (22.05 kHz, 16 bit mono). Android'e bağımlı
 * değildir; birim testlerde doğrulanır. Döngü seslerinin uzunluğu periyodun
 * tam katıdır, bu yüzden dikişsiz döner.
 */
object PreviewTones {
    const val SAMPLE_RATE = 22_050

    private class Noise(seed: Int) {
        private var s = seed
        fun next(): Float {
            s = s * 1664525 + 1013904223
            return ((s ushr 8) and 0xFFFF) / 32768f - 1f
        }
    }

    private fun pcm(seconds: Float, gain: Float, f: (t: Float, i: Int) -> Float): ShortArray {
        val n = (SAMPLE_RATE * seconds).toInt()
        return ShortArray(n) { i ->
            val v = (f(i / SAMPLE_RATE.toFloat(), i) * gain).coerceIn(-1f, 1f)
            (v * 32767f).toInt().toShort()
        }
    }

    private fun tau(x: Float) = (2.0 * PI * x).toFloat()

    fun of(cue: AudioCue): ShortArray = when (cue) {
        AudioCue.KEY_CLICK -> keyClick()
        AudioCue.FUEL_PUMP -> fuelPump()
        AudioCue.STARTER_CRANK -> starterCrank()
        AudioCue.ENGINE_FIRE -> engineFire()
        AudioCue.IDLE_LOOP -> idleLoop()
    }

    private fun keyClick(): ShortArray {
        val noise = Noise(7)
        return pcm(0.03f, 0.7f) { t, _ ->
            val env = exp(-t * 180f)
            (sin(tau(1800f * t)) * 0.6f + noise.next() * 0.4f) * env
        }
    }

    private fun fuelPump(): ShortArray = pcm(0.6f, 0.35f) { t, _ ->
        val fade = minOf(t / 0.05f, 1f) * minOf((0.6f - t) / 0.08f, 1f)
        val buzz = sin(tau(118f * t)) + 0.4f * sin(tau(236f * t))
        buzz * (0.6f + 0.4f * sin(tau(30f * t))) * fade
    }

    /** 0.8 s = 4 darbe @ 5 Hz; 5 Hz haptic ile eşzamanlı. */
    private fun starterCrank(): ShortArray {
        val noise = Noise(21)
        return pcm(0.8f, 0.5f) { t, _ ->
            val phase = (t * 5f) % 1f
            val pulse = exp(-phase * 6f)
            val grind = sin(tau(72f * t)) + 0.5f * sin(tau(144f * t)) + 0.2f * noise.next()
            grind * pulse
        }
    }

    private fun engineFire(): ShortArray {
        val noise = Noise(33)
        return pcm(0.45f, 0.8f) { t, _ ->
            val env = exp(-t * 7f)
            val f = 130f - 80f * minOf(t / 0.3f, 1f)
            (sin(tau(f * t)) * 0.7f + sin(tau(2f * f * t)) * 0.3f + noise.next() * 0.25f * exp(-t * 20f)) * env
        }
    }

    /** 1.0 s, tam sayı Hz harmonikleri: 20 Hz ateşleme tabanı. */
    private fun idleLoop(): ShortArray = pcm(1.0f, 0.4f) { t, _ ->
        val amp = 0.75f + 0.25f * sin(tau(1f * t))
        (sin(tau(20f * t)) * 0.6f + sin(tau(40f * t)) * 0.3f + sin(tau(60f * t)) * 0.15f) * amp
    }
}
