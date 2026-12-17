package com.oemcluster.pro.bridge

enum class RustAudioLayout(val code: Int) {
    SINGLE(0),
    TWIN_180(1),
    TWIN_270(2),
    TWIN_360(3),
    V_TWIN(4),
    INLINE_3(5),
    INLINE_4(6),
    V4(7);

    companion object {
        fun fromCylinderCount(cylinders: Int, hint: String = ""): RustAudioLayout {
            val h = hint.lowercase()
            return when {
                cylinders <= 1 -> SINGLE
                cylinders == 2 && (h.contains("v-twin") || h.contains("v2") || h.contains("l-twin") || h.contains("ducati") || h.contains("harley")) -> V_TWIN
                cylinders == 2 && (h.contains("270") || h.contains("mt-07") || h.contains("tenere") || h.contains("africa")) -> TWIN_270
                cylinders == 2 && (h.contains("360") || h.contains("bonneville")) -> TWIN_360
                cylinders == 2 -> TWIN_180
                cylinders == 3 -> INLINE_3
                cylinders >= 4 && (h.contains("v4") || h.contains("panigale") || h.contains("rsv4") || h.contains("tuono")) -> V4
                else -> INLINE_4
            }
        }
    }
}

/**
 * Tip güvenli Rust `motocross-audio` köprüsü (`mc_audio_*` C-ABI v5).
 * JNI sembolleri APK'da henüz açılmamışsa [UnsatisfiedLinkError] yakalayıp bayrağı
 * kilitler ve çağrıları zarifçe [fallback] ([PreviewAudioAdapter] / [SilentAudioBridge])
 * üzerinden sürdürür.
 */
class RustAudioBridge(
    private val fallback: MotoAudioBridge,
    initialLayout: RustAudioLayout = RustAudioLayout.INLINE_4,
) : MotoAudioBridge {

    private var handle: Long = tryCreateHandle(initialLayout.code)

    val usingNativeRust: Boolean
        get() = handle != 0L

    override fun play(cue: AudioCue) {
        val h = handle
        if (h == 0L) {
            fallback.play(cue)
            return
        }
        val rc = callSafe {
            when (cue) {
                AudioCue.KEY_CLICK -> nativeAudioOnKeyClick(h)
                AudioCue.FUEL_PUMP -> nativeAudioOnFuelPumpPrime(h)
                AudioCue.STARTER_CRANK -> nativeAudioOnStarterCrank(h)
                AudioCue.ENGINE_FIRE -> nativeAudioOnEngineIgnition(h)
                AudioCue.IDLE_LOOP -> nativeAudioSetLiveEngineParams(h, 1300.0, 0.0, 0.08, 12000.0)
            }
        }
        if (rc != 0) fallback.play(cue)
    }

    override fun stop(cue: AudioCue) {
        if (handle == 0L) fallback.stop(cue)
    }

    override fun stopAll() {
        val h = handle
        if (h != 0L) {
            callSafe { nativeAudioSetMuted(h, 1) }
        }
        fallback.stopAll()
    }

    override fun release() {
        val h = handle
        handle = 0L
        if (h != 0L && jniLinked) {
            try {
                nativeAudioDestroy(h)
            } catch (_: UnsatisfiedLinkError) {
                jniLinked = false
            } catch (_: Throwable) {
            }
        }
        fallback.release()
    }

    fun onQuickShiftCut(): Boolean {
        val h = handle
        return h != 0L && callSafe { nativeAudioOnQuickShiftCut(h) } == 0
    }

    fun setMuted(muted: Boolean): Boolean {
        val h = handle
        return h != 0L && callSafe { nativeAudioSetMuted(h, if (muted) 1 else 0) } == 0
    }

    fun setVolume(volume: Float): Boolean {
        val h = handle
        return h != 0L && callSafe { nativeAudioSetVolume(h, volume.coerceIn(0f, 1f)) } == 0
    }

    fun setLiveEngineParams(rpm: Double, throttle: Double, load: Double, revLimitRpm: Double): Boolean {
        val h = handle
        return h != 0L && callSafe { nativeAudioSetLiveEngineParams(h, rpm, throttle, load, revLimitRpm) } == 0
    }

    fun setLayout(layout: RustAudioLayout): Boolean {
        val h = handle
        return h != 0L && callSafe { nativeAudioSetLayout(h, layout.code) } == 0
    }

    fun processBlock(out: FloatArray): Boolean {
        val h = handle
        if (h == 0L || out.isEmpty()) return false
        return callSafe { nativeAudioProcess(h, out, out.size) } == 0
    }

    private inline fun callSafe(block: () -> Int): Int {
        if (!RustBridge.available || !jniLinked) return -1
        return try {
            block()
        } catch (_: UnsatisfiedLinkError) {
            jniLinked = false
            handle = 0L
            -1
        } catch (_: Throwable) {
            -1
        }
    }

    companion object {
        @Volatile
        private var jniLinked: Boolean = true

        private fun tryCreateHandle(layoutCode: Int): Long {
            if (!RustBridge.available || !jniLinked) return 0L
            return try {
                nativeAudioCreate(layoutCode)
            } catch (_: UnsatisfiedLinkError) {
                jniLinked = false
                0L
            } catch (_: Throwable) {
                0L
            }
        }

        @JvmStatic external fun nativeAudioCreate(layoutCode: Int): Long
        @JvmStatic external fun nativeAudioDestroy(handle: Long)
        @JvmStatic external fun nativeAudioProcess(handle: Long, out: FloatArray, len: Int): Int
        @JvmStatic external fun nativeAudioOnKeyClick(handle: Long): Int
        @JvmStatic external fun nativeAudioOnFuelPumpPrime(handle: Long): Int
        @JvmStatic external fun nativeAudioOnStarterCrank(handle: Long): Int
        @JvmStatic external fun nativeAudioOnEngineIgnition(handle: Long): Int
        @JvmStatic external fun nativeAudioOnQuickShiftCut(handle: Long): Int
        @JvmStatic external fun nativeAudioSetMuted(handle: Long, muted: Int): Int
        @JvmStatic external fun nativeAudioSetVolume(handle: Long, volume: Float): Int
        @JvmStatic external fun nativeAudioSetLiveEngineParams(handle: Long, rpm: Double, throttle: Double, load: Double, revLimitRpm: Double): Int
        @JvmStatic external fun nativeAudioSetLayout(handle: Long, layoutCode: Int): Int
    }
}
