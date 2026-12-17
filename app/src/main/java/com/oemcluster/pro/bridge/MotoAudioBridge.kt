package com.oemcluster.pro.bridge

/** Kontak sekansının duyduğu sunum sesleri. Fizik değil, UI sesidir. */
enum class AudioCue(val loops: Boolean) {
    KEY_CLICK(false),
    FUEL_PUMP(false),
    STARTER_CRANK(true),
    ENGINE_FIRE(false),
    IDLE_LOOP(true),
}

/**
 * Motor sesi köprüsü. Gerçek motor sentezleyici Rust tarafında yaşayacak;
 * o gelene kadar [PreviewAudioAdapter] hafif sunum seslerini üretir.
 *
 * Sözleşme: hiçbir çağrı fırlatmaz; ses cihazı yoksa veya sessizdeyse
 * sessizce düşer.
 */
// TODO(rust-ffi): audio_engine_start / audio_engine_set_rpm / audio_engine_set_load /
// audio_engine_stop (bkz. docs/ffi-frontend-requests.md §2)
interface MotoAudioBridge {
    fun play(cue: AudioCue)
    fun stop(cue: AudioCue)
    fun stopAll()
    fun release()
}

/** Ses istenmediğinde / testte kullanılan boş uygulama. */
object SilentAudioBridge : MotoAudioBridge {
    override fun play(cue: AudioCue) = Unit
    override fun stop(cue: AudioCue) = Unit
    override fun stopAll() = Unit
    override fun release() = Unit
}
