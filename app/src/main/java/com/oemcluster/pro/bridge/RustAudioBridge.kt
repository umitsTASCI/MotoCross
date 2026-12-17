package com.oemcluster.pro.bridge

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.EngineFiringConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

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
        fun fromEngineConfig(config: EngineFiringConfig): RustAudioLayout = when (config) {
            EngineFiringConfig.SINGLE_1_CYL -> SINGLE
            EngineFiringConfig.PARALLEL_TWIN_180,
            EngineFiringConfig.BOXER_TWIN -> TWIN_180
            EngineFiringConfig.PARALLEL_TWIN_270 -> TWIN_270
            EngineFiringConfig.PARALLEL_TWIN_360 -> TWIN_360
            EngineFiringConfig.V_TWIN_90_75,
            EngineFiringConfig.V_TWIN_45_60 -> V_TWIN
            EngineFiringConfig.INLINE_TRIPLE_120 -> INLINE_3
            EngineFiringConfig.INLINE_FOUR_SCREAMER,
            EngineFiringConfig.INLINE_FOUR_CROSSPLANE,
            EngineFiringConfig.FLAT_SIX -> INLINE_4
            EngineFiringConfig.V4_90_TWIN_PULSE,
            EngineFiringConfig.V4_65_RSV4 -> V4
        }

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
 *
 * `handle != 0L` ve [context] verildiğinde düşük gecikmeli 48 kHz MONO FLOAT
 * [AudioTrack] pull thread'i açar; JNI sembolleri APK'da henüz açılmamışsa ya da
 * ses cihazı yoksa sessizce [fallback] ([PreviewAudioAdapter] / [SilentAudioBridge])
 * üzerinden çalışır.
 */
class RustAudioBridge(
    private val fallback: MotoAudioBridge,
    initialLayout: RustAudioLayout = RustAudioLayout.INLINE_4,
    private val context: Context? = null,
) : MotoAudioBridge {

    private var handle: Long = tryCreateHandle(initialLayout.code)
    private val pumpRunning = AtomicBoolean(false)
    private var pumpThread: Thread? = null
    private var audioTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null
    private val audioManager: AudioManager? = runCatching {
        context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()

    val usingNativeRust: Boolean
        get() = handle != 0L

    override fun play(cue: AudioCue) {
        val h = handle
        if (h == 0L) {
            fallback.play(cue)
            return
        }
        startAudioPumpIfNeeded()
        val rc = callSafe {
            nativeAudioSetMuted(h, 0)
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
        stopAudioPump()
        fallback.stopAll()
    }

    override fun release() {
        stopAudioPump()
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

    fun syncBikeProfile(profile: BikeMechanicalProfile): Boolean =
        setLayout(RustAudioLayout.fromEngineConfig(profile.engineConfig))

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
        if (h == 0L) return false
        startAudioPumpIfNeeded()
        return callSafe { nativeAudioSetLiveEngineParams(h, rpm, throttle, load, revLimitRpm) } == 0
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

    @Synchronized
    private fun startAudioPumpIfNeeded() {
        if (handle == 0L || context == null || pumpRunning.get()) return
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            requestAudioFocus(attrs)
            val minBytes = AudioTrack.getMinBufferSize(
                MC_AUDIO_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_FLOAT,
            ).coerceAtLeast(FRAME_SAMPLES * 4)
            val bufBytes = max(minBytes, FRAME_SAMPLES * 4 * 2)
            val format = AudioFormat.Builder()
                .setSampleRate(MC_AUDIO_SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .build()
            val builder = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            val track = builder.build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track.release() }
                return
            }
            track.play()
            audioTrack = track
            pumpRunning.set(true)
            pumpThread = Thread({
                val pcm = FloatArray(FRAME_SAMPLES)
                while (pumpRunning.get() && handle != 0L) {
                    if (!processBlock(pcm)) break
                    val written = runCatching {
                        track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                    }.getOrDefault(-1)
                    if (written < 0) break
                }
            }, "MotoCross-RustAudio").apply {
                isDaemon = true
                start()
            }
        }.onFailure {
            stopAudioPump()
        }
    }

    @Synchronized
    private fun stopAudioPump() {
        pumpRunning.set(false)
        pumpThread?.let { t ->
            runCatching { t.interrupt() }
            runCatching { t.join(120L) }
        }
        pumpThread = null
        audioTrack?.let { tr ->
            runCatching { tr.stop() }
            runCatching { tr.release() }
        }
        audioTrack = null
        val am = audioManager
        val req = focusRequest
        if (am != null && req != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun requestAudioFocus(attrs: AudioAttributes) {
        val am = audioManager ?: return
        if (focusRequest != null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) stopAll()
                }
                .build()
            if (am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focusRequest = req
            }
        }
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
        const val MC_AUDIO_SAMPLE_RATE = 48_000
        private const val FRAME_SAMPLES = 256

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
