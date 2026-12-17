package com.oemcluster.pro.platform

import android.app.Activity
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.runtime.Immutable
import kotlin.math.min

@Immutable
data class ThermalSnapshot(
    val statusCode: Int,
    val label: String,
    val recommendedFps: Int,
)

/**
 * Termal seviye düştükçe OLED ve işlemciyi korumak için hedef FPS basamağı seçer.
 * API 29+ `PowerManager.THERMAL_STATUS_*` kodlarıyla uyumludur:
 * 0=NONE, 1=LIGHT -> maxCapFps; 2=MODERATE -> min(90, maxCapFps); 3+=SEVERE -> 60.
 */
fun recommendedFpsForThermal(statusCode: Int, maxCapFps: Int = 120): Int {
    val cap = maxCapFps.coerceIn(60, 120)
    return when {
        statusCode >= 3 -> 60
        statusCode == 2 -> min(90, cap)
        else -> cap
    }
}

/** OLED yanık koruması için deterministik ±3 dp piksel kaydırma yörüngesi üretir. */
fun oledPixelShiftOffset(tickIndex: Int, enabled: Boolean): Pair<Float, Float> {
    if (!enabled) return 0f to 0f
    return when (Math.floorMod(tickIndex, 8)) {
        0 -> 0f to 0f
        1 -> 2.5f to 0f
        2 -> 2.0f to 2.0f
        3 -> 0f to 2.5f
        4 -> -2.0f to 2.0f
        5 -> -2.5f to 0f
        6 -> -2.0f to -2.0f
        else -> 2.0f to -2.0f
    }
}

fun readThermalStatus(context: Context, maxCapFps: Int = 120): ThermalSnapshot {
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.currentThermalStatus ?: 0
        }.getOrDefault(0)
    } else {
        0
    }
    val label = when {
        code >= 4 -> "KRİTİK"
        code == 3 -> "YÜKSEK"
        code == 2 -> "ILIK"
        code == 1 -> "NORMAL+"
        else -> "SOĞUK"
    }
    return ThermalSnapshot(
        statusCode = code,
        label = label,
        recommendedFps = recommendedFpsForThermal(code, maxCapFps),
    )
}

fun applyKeepScreenOn(activity: Activity?, enabled: Boolean) {
    val window = activity?.window ?: return
    runCatching {
        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
