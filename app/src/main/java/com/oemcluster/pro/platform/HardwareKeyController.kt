package com.oemcluster.pro.platform

import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Fiziksel ses/Bluetooth gidon tuşlarından gelen sürüş eylemleri. */
enum class HandlebarAction {
    NEXT_GAUGE,
    PREV_GAUGE,
    CYCLE_SUBMODE,
    TOGGLE_ZEN,
    RESET_TRIP,
}

/**
 * Fiziksel tuşları (`dispatchKeyEvent`) saf eylemlere eşler.
 * Tekrar (`repeatCount > 0`), tuş bırakma (`!isDown`) ve devre dışı durumu elenir.
 */
object HardwareKeyMapper {
    fun mapKeyCode(
        keyCode: Int,
        isDown: Boolean,
        repeatCount: Int,
        enabled: Boolean,
    ): HandlebarAction? {
        if (!enabled || !isDown || repeatCount > 0) return null
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> HandlebarAction.NEXT_GAUGE
            KeyEvent.KEYCODE_VOLUME_DOWN -> HandlebarAction.PREV_GAUGE
            KeyEvent.KEYCODE_MEDIA_NEXT -> HandlebarAction.CYCLE_SUBMODE
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> HandlebarAction.TOGGLE_ZEN
            KeyEvent.KEYCODE_HEADSETHOOK -> HandlebarAction.CYCLE_SUBMODE
            else -> null
        }
    }
}

/** Activity ile `SÜRÜŞ` ekranı arasındaki hafif olay hattı. */
class HandlebarKeyBus {
    private val _actions = MutableSharedFlow<HandlebarAction>(extraBufferCapacity = 8)
    val actions: SharedFlow<HandlebarAction> = _actions.asSharedFlow()

    fun emit(action: HandlebarAction) {
        _actions.tryEmit(action)
    }
}
