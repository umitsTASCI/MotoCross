package com.oemcluster.pro.bridge

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.util.Log

/**
 * %100 offline sunum sesi. `USAGE_ASSISTANCE_SONIFICATION` kullanır; sistem
 * sessiz/titreşim modunda ya da [enabled] kapalıyken hiçbir şey çalmaz.
 * Her çağrı try/catch içindedir: ses cihazı yoksa (emülatör, test) düşer.
 */
class PreviewAudioAdapter(
    context: Context,
    private val enabled: () -> Boolean = { true },
) : MotoAudioBridge {

    private val audioManager: AudioManager? = try {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    } catch (error: Throwable) {
        null
    }
    private val tracks = HashMap<AudioCue, AudioTrack>()
    private var focus: AudioFocusRequest? = null

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun audible(): Boolean =
        enabled() && (audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) == AudioManager.RINGER_MODE_NORMAL

    private fun requestFocus() {
        val am = audioManager ?: return
        if (focus != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        try {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) stopAll()
                }
                .build()
            if (am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = request
        } catch (error: Throwable) {
            Log.w(TAG, "AudioFocus alınamadı", error)
        }
    }

    @Synchronized
    override fun play(cue: AudioCue) {
        if (!audible()) return
        try {
            requestFocus()
            val track = tracks.getOrPut(cue) { build(cue) }
            track.stop()
            track.reloadStaticData()
            track.play()
        } catch (error: Throwable) {
            Log.w(TAG, "ses $cue atlandı", error)
            tracks.remove(cue)?.let { runCatching { it.release() } }
        }
    }

    @Synchronized
    override fun stop(cue: AudioCue) {
        try {
            tracks[cue]?.let { it.stop() }
        } catch (error: Throwable) {
            Log.w(TAG, "ses stop $cue atlandı", error)
        }
    }

    @Synchronized
    override fun stopAll() {
        AudioCue.entries.forEach { stop(it) }
    }

    @Synchronized
    override fun release() {
        tracks.values.forEach { runCatching { it.release() } }
        tracks.clear()
        val am = audioManager
        val f = focus
        if (am != null && f != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { am.abandonAudioFocusRequest(f) }
        }
        focus = null
    }

    private fun build(cue: AudioCue): AudioTrack {
        val data = PreviewTones.of(cue)
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(PreviewTones.SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(data.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(data, 0, data.size)
        if (cue.loops) track.setLoopPoints(0, data.size, -1)
        return track
    }

    private companion object {
        const val TAG = "PreviewAudio"
    }
}
