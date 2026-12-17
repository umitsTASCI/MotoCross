package com.oemcluster.pro.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.content.ContextCompat

/** Haptic sözlüğü: her olayın tek bir anlamı ve deseni vardır. */
enum class HapticEvent { KEY_CLICK, STARTER_PULSE, GEAR_SHIFT, DETENT_STEP, SHIFT_WARNING }

/**
 * Saf veri deseni (cihazsız test edilebilir). [repeat] = -1 tek seferlik,
 * 0 = baştan sonsuz tekrar (marş için; [TftHaptics.stop] ile kesilir).
 */
class HapticPattern(val timings: LongArray, val amplitudes: IntArray, val repeat: Int) {
    init {
        require(timings.size == amplitudes.size) { "timings/amplitudes boyu eşit olmalı" }
    }

    val periodMs: Long get() = timings.sum()
}

object HapticPatterns {
    private const val STARTER_HZ = 5

    fun of(event: HapticEvent): HapticPattern = when (event) {
        // Mekanik klik: çok kısa, keskin.
        HapticEvent.KEY_CLICK -> HapticPattern(longArrayOf(0, 12), intArrayOf(0, 200), -1)
        // 5 Hz: 200 ms periyot = 80 ms darbe + 120 ms boşluk. Sonsuz tekrar.
        HapticEvent.STARTER_PULSE -> {
            val period = 1000L / STARTER_HZ
            HapticPattern(longArrayOf(80, period - 80), intArrayOf(180, 0), 0)
        }
        // Tok vites vuruşu: uzun ve güçlü tek darbe + kısa art-sarsıntı.
        HapticEvent.GEAR_SHIFT -> HapticPattern(longArrayOf(0, 38, 30, 14), intArrayOf(0, 255, 0, 120), -1)
        // Çentik: hafif ve çok kısa.
        HapticEvent.DETENT_STEP -> HapticPattern(longArrayOf(0, 7), intArrayOf(0, 110), -1)
        // Çift kırmızı uyarı.
        HapticEvent.SHIFT_WARNING -> HapticPattern(
            longArrayOf(0, 60, 70, 60), intArrayOf(0, 255, 0, 255), -1,
        )
    }
}

/**
 * Titreşim motoru sarmalayıcı. Cihaz titreşimsizse, ayar kapalıysa ya da
 * sistem hata verirse sessizce hiçbir şey yapar; asla fırlatmaz.
 */
class TftHaptics(context: Context, private val enabled: () -> Boolean = { true }) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (error: Throwable) {
        Log.w(TAG, "Vibrator alınamadı", error)
        null
    }

    private fun hasVibratePermission(): Boolean = try {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.VIBRATE) == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
        false
    }

    fun play(event: HapticEvent) {
        if (!enabled() || !hasVibratePermission()) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val p = HapticPatterns.of(event)
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(p.timings, p.amplitudes, p.repeat)
            } else {
                VibrationEffect.createWaveform(p.timings, p.repeat)
            }
            v.cancel()
            v.vibrate(effect)
        } catch (error: Throwable) {
            Log.w(TAG, "haptic $event atlandı", error)
        }
    }

    /** Sonsuz tekrarlı desenleri (marş) keser. */
    fun stop() {
        if (!hasVibratePermission()) return
        try {
            vibrator?.cancel()
        } catch (error: Throwable) {
            Log.w(TAG, "haptic stop atlandı", error)
        }
    }

    private companion object {
        const val TAG = "TftHaptics"
    }
}
