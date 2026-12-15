package com.oemcluster.pro.ignition

import androidx.compose.runtime.Immutable
import com.oemcluster.pro.bridge.AudioCue
import com.oemcluster.pro.platform.HapticEvent

/** Kontak anahtarı konumları (halka sırası: LOCK → OFF → IGN → START). */
enum class KeyPos(val label: String, val angle: Float) {
    LOCK("LOCK", -40f), OFF("OFF", 0f), IGN("IGN", 40f), START("START", 80f);
}

enum class IgnitionMode { AUTO, MANUAL }

enum class IgnitionPhase { KEY, SELF_TEST, PRIME, CRANK, FIRE, DONE }

/** Sekansın dış dünyaya bir kez bildirdiği yan etkiler. */
sealed interface IgnitionEffect {
    data class Haptic(val event: HapticEvent) : IgnitionEffect
    data object HapticStop : IgnitionEffect
    data class Audio(val cue: AudioCue) : IgnitionEffect
    data class AudioStop(val cue: AudioCue) : IgnitionEffect
    /** Rust devir şeridi/kadran süpürmesi. */
    data object Sweep : IgnitionEffect
    data object Finished : IgnitionEffect
}

/** Çizim için değişmez anlık görüntü. */
@Immutable
data class IgnitionFrame(
    val phase: IgnitionPhase,
    val keyPos: KeyPos,
    val keyAngle: Float,
    val lampsLit: Boolean,
    /** 0..1 devir şeridi (süpürme + ateşleme sıçraması + rölanti). */
    val rpmNorm: Float,
    val engineRunning: Boolean,
    val startEnabled: Boolean,
    val progress: Float,
) {
    val done: Boolean get() = phase == IgnitionPhase.DONE
}

internal object IgnitionTiming {
    const val KEY_MS = 250L
    const val SELF_TEST_MS = 500L
    const val PRIME_MS = 600L
    const val CRANK_MS = 600L
    const val SETTLE_MS = 550L
    const val IDLE_NORM = 0.10f
    const val BARK_NORM = 0.38f

    // Otomatik zaman çizelgesi (toplam 2.0 sn)
    const val AUTO_PRIME_AT = KEY_MS
    const val AUTO_CRANK_AT = KEY_MS + PRIME_MS + 0L        // 850
    const val AUTO_FIRE_AT = AUTO_CRANK_AT + CRANK_MS       // 1450
    const val AUTO_TOTAL = AUTO_FIRE_AT + SETTLE_MS         // 2000
}

/**
 * Saf zaman-tabanlı kontak durum makinesi. Android'e bağımlı değildir.
 * Çağıran, monoton bir `nowMs` verir; etkiler her biri yalnızca bir kez döner.
 */
class IgnitionSequencer(val mode: IgnitionMode, private val reduceMotion: Boolean) {
    private var t0 = -1L
    private var autoNext = 0
    private var finished = false

    // Manuel mod durumu
    private var manualPos = KeyPos.OFF
    private var igStart = -1L
    private var crankStart = -1L
    private var fireAt = -1L

    private val autoCues: List<Pair<Long, IgnitionEffect>> = listOf(
        0L to IgnitionEffect.Haptic(HapticEvent.KEY_CLICK),
        0L to IgnitionEffect.Audio(AudioCue.KEY_CLICK),
        IgnitionTiming.KEY_MS to IgnitionEffect.Haptic(HapticEvent.KEY_CLICK),
        IgnitionTiming.KEY_MS to IgnitionEffect.Audio(AudioCue.KEY_CLICK),
        IgnitionTiming.KEY_MS to IgnitionEffect.Audio(AudioCue.FUEL_PUMP),
        IgnitionTiming.KEY_MS to IgnitionEffect.Sweep,
        IgnitionTiming.AUTO_CRANK_AT to IgnitionEffect.Haptic(HapticEvent.STARTER_PULSE),
        IgnitionTiming.AUTO_CRANK_AT to IgnitionEffect.Audio(AudioCue.STARTER_CRANK),
        IgnitionTiming.AUTO_FIRE_AT to IgnitionEffect.HapticStop,
        IgnitionTiming.AUTO_FIRE_AT to IgnitionEffect.AudioStop(AudioCue.STARTER_CRANK),
        IgnitionTiming.AUTO_FIRE_AT to IgnitionEffect.Haptic(HapticEvent.GEAR_SHIFT),
        IgnitionTiming.AUTO_FIRE_AT to IgnitionEffect.Audio(AudioCue.ENGINE_FIRE),
        IgnitionTiming.AUTO_FIRE_AT to IgnitionEffect.Audio(AudioCue.IDLE_LOOP),
    ).filterNot { reduceMotion && it.second == IgnitionEffect.Sweep }

    // ---- Zaman ilerletme ------------------------------------------------

    fun advance(nowMs: Long): List<IgnitionEffect> {
        if (finished) return emptyList()
        if (t0 < 0) t0 = nowMs
        val out = ArrayList<IgnitionEffect>(4)
        if (mode == IgnitionMode.AUTO) {
            val e = nowMs - t0
            while (autoNext < autoCues.size && autoCues[autoNext].first <= e) out += autoCues[autoNext++].second
            if (e >= IgnitionTiming.AUTO_TOTAL) finish(out)
        } else if (crankStart >= 0 && fireAt < 0 && nowMs - crankStart >= IgnitionTiming.CRANK_MS) {
            fireAt = nowMs
            crankStart = -1L
            out += IgnitionEffect.HapticStop
            out += IgnitionEffect.AudioStop(AudioCue.STARTER_CRANK)
            out += IgnitionEffect.Haptic(HapticEvent.GEAR_SHIFT)
            out += IgnitionEffect.Audio(AudioCue.ENGINE_FIRE)
            out += IgnitionEffect.Audio(AudioCue.IDLE_LOOP)
        } else if (fireAt >= 0 && nowMs - fireAt >= IgnitionTiming.SETTLE_MS) {
            finish(out)
        }
        return out
    }

    /** "GEÇ": her şeyi keser ve canlı ekrana atlar. */
    fun skip(): List<IgnitionEffect> {
        if (finished) return emptyList()
        val out = ArrayList<IgnitionEffect>(4)
        out += IgnitionEffect.HapticStop
        AudioCue.entries.forEach { out += IgnitionEffect.AudioStop(it) }
        finish(out, silentStop = false)
        return out
    }

    private fun finish(out: MutableList<IgnitionEffect>, silentStop: Boolean = true) {
        finished = true
        if (silentStop) out += IgnitionEffect.AudioStop(AudioCue.IDLE_LOOP)
        out += IgnitionEffect.Finished
    }

    // ---- Manuel etkileşim -----------------------------------------------

    /** Anahtar bir konuma bırakıldı (START yaylı, doğrudan seçilmez). */
    fun setKeyPos(pos: KeyPos, nowMs: Long): List<IgnitionEffect> {
        if (mode != IgnitionMode.MANUAL || finished || fireAt >= 0 || pos == KeyPos.START) return emptyList()
        if (pos == manualPos) return emptyList()
        val out = ArrayList<IgnitionEffect>(4)
        out += IgnitionEffect.Haptic(HapticEvent.KEY_CLICK)
        out += IgnitionEffect.Audio(AudioCue.KEY_CLICK)
        if (pos == KeyPos.IGN) {
            igStart = nowMs
            out += IgnitionEffect.Audio(AudioCue.FUEL_PUMP)
            if (!reduceMotion) out += IgnitionEffect.Sweep
        } else {
            igStart = -1L
            crankStart = -1L
            out += IgnitionEffect.HapticStop
            out += IgnitionEffect.AudioStop(AudioCue.STARTER_CRANK)
        }
        manualPos = pos
        return out
    }

    /** START düğmesi basılı/bırakıldı. Yalnızca IGN + hazırken marş döner. */
    fun setStartHeld(held: Boolean, nowMs: Long): List<IgnitionEffect> {
        if (mode != IgnitionMode.MANUAL || finished || fireAt >= 0) return emptyList()
        if (held && crankStart < 0 && manualPos == KeyPos.IGN && startEnabled(nowMs)) {
            crankStart = nowMs
            return listOf(
                IgnitionEffect.Haptic(HapticEvent.STARTER_PULSE),
                IgnitionEffect.Audio(AudioCue.STARTER_CRANK),
            )
        }
        if (!held && crankStart >= 0) {
            crankStart = -1L
            return listOf(IgnitionEffect.HapticStop, IgnitionEffect.AudioStop(AudioCue.STARTER_CRANK))
        }
        return emptyList()
    }

    private fun startEnabled(nowMs: Long) =
        igStart >= 0 && nowMs - igStart >= IgnitionTiming.PRIME_MS

    // ---- Kare üretimi ----------------------------------------------------

    fun frame(nowMs: Long): IgnitionFrame =
        if (mode == IgnitionMode.AUTO) autoFrame(nowMs) else manualFrame(nowMs)

    private fun sweepNorm(into: Long): Float {
        if (reduceMotion || into < 0 || into > IgnitionTiming.SELF_TEST_MS) return 0f
        val x = into / IgnitionTiming.SELF_TEST_MS.toFloat()
        return 1f - kotlin.math.abs(2f * x - 1f) // üçgen: 0→1→0
    }

    private fun postFire(sinceFire: Long): Float {
        if (reduceMotion) return IgnitionTiming.IDLE_NORM
        val k = (sinceFire / IgnitionTiming.SETTLE_MS.toFloat()).coerceIn(0f, 1f)
        return IgnitionTiming.IDLE_NORM + (IgnitionTiming.BARK_NORM - IgnitionTiming.IDLE_NORM) * (1f - k) * (1f - k)
    }

    private fun autoFrame(nowMs: Long): IgnitionFrame {
        val e = if (t0 < 0) 0L else (nowMs - t0).coerceAtLeast(0L)
        val keyK = (e / IgnitionTiming.KEY_MS.toFloat()).coerceIn(0f, 1f)
        val angle = if (reduceMotion) (if (e >= IgnitionTiming.KEY_MS) KeyPos.IGN.angle else KeyPos.LOCK.angle)
        else KeyPos.LOCK.angle + (KeyPos.IGN.angle - KeyPos.LOCK.angle) * keyK
        val inCrank = e >= IgnitionTiming.AUTO_CRANK_AT && e < IgnitionTiming.AUTO_FIRE_AT
        val fired = e >= IgnitionTiming.AUTO_FIRE_AT
        val phase = when {
            finished || e >= IgnitionTiming.AUTO_TOTAL -> IgnitionPhase.DONE
            fired -> IgnitionPhase.FIRE
            inCrank -> IgnitionPhase.CRANK
            e >= IgnitionTiming.KEY_MS + IgnitionTiming.SELF_TEST_MS -> IgnitionPhase.PRIME
            e >= IgnitionTiming.KEY_MS -> IgnitionPhase.SELF_TEST
            else -> IgnitionPhase.KEY
        }
        val pos = when {
            inCrank -> KeyPos.START
            e >= IgnitionTiming.KEY_MS -> KeyPos.IGN
            else -> KeyPos.OFF
        }
        val rpm = if (fired) postFire(e - IgnitionTiming.AUTO_FIRE_AT) else sweepNorm(e - IgnitionTiming.KEY_MS)
        return IgnitionFrame(
            phase = phase,
            keyPos = pos,
            keyAngle = if (inCrank) KeyPos.START.angle else angle,
            lampsLit = e >= IgnitionTiming.KEY_MS && e < IgnitionTiming.KEY_MS + IgnitionTiming.SELF_TEST_MS,
            rpmNorm = rpm,
            engineRunning = fired,
            startEnabled = false,
            progress = (e / IgnitionTiming.AUTO_TOTAL.toFloat()).coerceIn(0f, 1f),
        )
    }

    private fun manualFrame(nowMs: Long): IgnitionFrame {
        val ig = if (igStart >= 0) nowMs - igStart else -1L
        val cranking = crankStart >= 0
        val fired = fireAt >= 0
        val pos = if (cranking) KeyPos.START else manualPos
        val phase = when {
            finished -> IgnitionPhase.DONE
            fired -> IgnitionPhase.FIRE
            cranking -> IgnitionPhase.CRANK
            ig >= IgnitionTiming.SELF_TEST_MS -> IgnitionPhase.PRIME
            ig >= 0 -> IgnitionPhase.SELF_TEST
            else -> IgnitionPhase.KEY
        }
        val rpm = if (fired) postFire(nowMs - fireAt) else sweepNorm(ig)
        val progress = when {
            finished -> 1f
            fired -> 0.8f + 0.2f * ((nowMs - fireAt) / IgnitionTiming.SETTLE_MS.toFloat()).coerceIn(0f, 1f)
            cranking -> 0.5f + 0.3f * ((nowMs - crankStart) / IgnitionTiming.CRANK_MS.toFloat()).coerceIn(0f, 1f)
            ig >= 0 -> 0.2f + 0.3f * (ig / IgnitionTiming.PRIME_MS.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
        return IgnitionFrame(
            phase = phase,
            keyPos = pos,
            keyAngle = pos.angle,
            lampsLit = ig in 0 until IgnitionTiming.SELF_TEST_MS && !fired,
            rpmNorm = rpm,
            engineRunning = fired,
            startEnabled = !fired && manualPos == KeyPos.IGN && startEnabled(nowMs),
            progress = progress,
        )
    }
}
