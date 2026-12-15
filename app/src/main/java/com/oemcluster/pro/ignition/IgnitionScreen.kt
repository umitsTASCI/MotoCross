package com.oemcluster.pro.ignition

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.oemcluster.pro.bridge.MotoAudioBridge
import com.oemcluster.pro.bridge.MotoCrossBridge
import com.oemcluster.pro.cockpit.CockpitTokens
import com.oemcluster.pro.platform.HapticEvent
import com.oemcluster.pro.platform.TftHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.offset

/**
 * Kontak & marş açılışı. [content] (canlı kokpit) altta zaten oluşturulur;
 * böylece `wgpu` yüzeyi sekans oynarken ısınır ve sekans bitince siyah kare
 * olmaz. Sahne opak bir Compose katmanıdır.
 */
@Composable
fun IgnitionScreen(
    settings: IgnitionSettings,
    profileName: String,
    audio: MotoAudioBridge,
    haptics: TftHaptics,
    bridge: MotoCrossBridge,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(!settings.skipIgnition) }
    Box(Modifier.fillMaxSize()) {
        content()
        if (visible) {
            IgnitionOverlay(settings, profileName, audio, haptics, bridge) { visible = false }
        }
    }
}

@Composable
private fun IgnitionOverlay(
    settings: IgnitionSettings,
    profileName: String,
    audio: MotoAudioBridge,
    haptics: TftHaptics,
    bridge: MotoCrossBridge,
    onFinished: () -> Unit,
) {
    val scheme = CockpitTokens.scheme()
    val reduce = remember { settings.reduceMotion() }
    val seq = remember { IgnitionSequencer(settings.mode, reduce) }
    val manual = seq.mode == IgnitionMode.MANUAL
    val finishedCb by rememberUpdatedState(onFinished)
    var nowMs by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var startHeld by remember { mutableStateOf(false) }
    fun dispatch(effects: List<IgnitionEffect>) {
        for (e in effects) when (e) {
            is IgnitionEffect.Haptic -> haptics.play(e.event)
            IgnitionEffect.HapticStop -> haptics.stop()
            is IgnitionEffect.Audio -> audio.play(e.cue)
            is IgnitionEffect.AudioStop -> audio.stop(e.cue)
            IgnitionEffect.Sweep -> bridge.triggerIgnitionSweep()
            IgnitionEffect.Finished -> finishedCb()
        }
    }

    // Native kütüphaneyi ana thread dışında yükle (zero-wait ön ısıtma).
    LaunchedEffect(Unit) { launch(kotlinx.coroutines.Dispatchers.Default) { bridge.rustAvailable } }

    LaunchedEffect(seq) {
        while (true) {
            withFrameNanos { }
            val t = SystemClock.uptimeMillis()
            nowMs = t
            dispatch(seq.advance(t))
        }
    }
    DisposableEffect(Unit) { onDispose { haptics.stop(); audio.stopAll() } }
    BackHandler { dispatch(seq.skip()) }

    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.bg)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Kontak ve marş sekansı. GEÇ düğmesiyle atlanabilir."
            }
            .pointerInput(manual) {
                if (!manual) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val l = IgnitionLayout(size.toSize())
                    if (l.startHit(down.position)) {
                        startHeld = true
                        dispatch(seq.setStartHeld(true, SystemClock.uptimeMillis()))
                        do {
                            val ev = awaitPointerEvent()
                            val held = ev.changes.any { it.pressed }
                        } while (held)
                        startHeld = false
                        dispatch(seq.setStartHeld(false, SystemClock.uptimeMillis()))
                    } else if (l.keyHit(down.position)) {
                        var dragged = false
                        do {
                            val ev = awaitPointerEvent()
                            val p = ev.changes.firstOrNull()?.position ?: down.position
                            if ((p - down.position).getDistance() > 24f) {
                                dragged = true
                                dispatch(seq.setKeyPos(l.nearestPos(p), SystemClock.uptimeMillis()))
                            }
                            val pressed = ev.changes.any { it.pressed }
                        } while (pressed)
                        if (!dragged) dispatch(seq.setKeyPos(nextPos(seq, SystemClock.uptimeMillis()), SystemClock.uptimeMillis()))
                    }
                }
            }
    ) {
        IgnitionScene(
            frame = { seq.frame(nowMs) },
            startPressed = { startHeld || seq.frame(nowMs).keyPos == KeyPos.START },
            scheme = scheme,
            profileName = profileName,
        )
        if (manual) BoxWithConstraints(Modifier.fillMaxSize()) {
            val layout = IgnitionLayout(with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) })
            AccessibleControls(seq, layout, density) { dispatch(it) }
        }
        SkipButton(Modifier.align(Alignment.BottomEnd)) {
            haptics.play(HapticEvent.KEY_CLICK)
            dispatch(seq.skip())
        }
    }
    // Güvenlik ağı (yalnızca otomatik mod): sekans bitmezse 15 sn sonra kapanır.
    LaunchedEffect(seq) { if (!manual) { delay(15_000); dispatch(seq.skip()) } }
}

private fun nextPos(seq: IgnitionSequencer, now: Long): KeyPos =
    when (seq.frame(now).keyPos) {
        KeyPos.LOCK -> KeyPos.OFF
        KeyPos.OFF -> KeyPos.IGN
        else -> KeyPos.OFF
    }

/** Gesture'a bağlı kontrollerin TalkBack karşılığı: anahtar ve START (basılı tutma simülasyonu). */
@Composable
private fun AccessibleControls(
    seq: IgnitionSequencer,
    layout: IgnitionLayout,
    density: androidx.compose.ui.unit.Density,
    dispatch: (List<IgnitionEffect>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    fun spot(c: Offset, r: Float) = Modifier
        .offset { IntOffset((c.x - r).toInt(), (c.y - r).toInt()) }
        .size(with(density) { (2f * r).toDp() })
    Box(
        spot(layout.keyCenter, layout.keyRadius).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = "Kontak anahtarı. Çift dokunarak konumu değiştir."
            onClick {
                dispatch(seq.setKeyPos(nextPos(seq, SystemClock.uptimeMillis()), SystemClock.uptimeMillis()))
                true
            }
        }
    )
    Box(
        spot(layout.startCenter, layout.startRadius).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = "Marş düğmesi START. Çift dokunarak motoru çalıştır."
            onClick {
                scope.launch {
                    dispatch(seq.setStartHeld(true, SystemClock.uptimeMillis()))
                    delay(IgnitionTiming.CRANK_MS + 80)
                    dispatch(seq.setStartHeld(false, SystemClock.uptimeMillis()))
                }
                true
            }
        }
    )
}
@Composable
private fun SkipButton(modifier: Modifier, onSkip: () -> Unit) {
    val scheme = CockpitTokens.scheme()
    val shape = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp)
    Box(
        modifier = modifier
            .padding(end = 24.dp, bottom = 24.dp)
            .size(width = 112.dp, height = 56.dp)
            .background(scheme.panelRaised, shape)
            .border(1.5.dp, scheme.accent, shape)
            .clickable(onClickLabel = "Kontak sekansını geç", role = Role.Button, onClick = onSkip),
        contentAlignment = Alignment.Center,
    ) {
        Text("GEÇ ›", style = CockpitTokens.stripLabel, color = scheme.ink, maxLines = 1, softWrap = false)
    }
}
