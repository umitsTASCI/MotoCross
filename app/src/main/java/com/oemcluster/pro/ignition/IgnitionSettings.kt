package com.oemcluster.pro.ignition

import android.content.Context
import android.provider.Settings

/**
 * Kontak ayarları. Küçük, bağımsız SharedPreferences (v6 tercih belgesine
 * dokunmaz; SİSTEM ekranı FAZ 4'te bu anahtarları gösterecek).
 */
class IgnitionSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("ignition_v7", Context.MODE_PRIVATE)

    var mode: IgnitionMode
        get() = if (prefs.getString(KEY_MODE, "auto") == "manual") IgnitionMode.MANUAL else IgnitionMode.AUTO
        set(v) = prefs.edit().putString(KEY_MODE, if (v == IgnitionMode.MANUAL) "manual" else "auto").apply()

    /** "Sessiz Başlangıç": ses kapalı, haptic açık kalır. */
    var silentStart: Boolean
        get() = prefs.getBoolean(KEY_SILENT, false)
        set(v) = prefs.edit().putBoolean(KEY_SILENT, v).apply()

    /** "Kontağı Atla": sekans hiç gösterilmez. */
    var skipIgnition: Boolean
        get() = prefs.getBoolean(KEY_SKIP, false)
        set(v) = prefs.edit().putBoolean(KEY_SKIP, v).apply()

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC, v).apply()

    /** Uygulama ayarı VEYA sistem animasyon ölçeği 0 ise hareket azaltılır. */
    var reduceMotionOverride: Boolean
        get() = prefs.getBoolean(KEY_REDUCE, false)
        set(v) = prefs.edit().putBoolean(KEY_REDUCE, v).apply()

    fun reduceMotion(): Boolean {
        if (reduceMotionOverride) return true
        return try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (error: Throwable) {
            false
        }
    }

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_SILENT = "silent"
        const val KEY_SKIP = "skip"
        const val KEY_HAPTIC = "haptic"
        const val KEY_REDUCE = "reduce_motion"
    }
}
