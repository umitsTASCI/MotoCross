package com.oemcluster.pro

import android.view.KeyEvent
import com.oemcluster.pro.platform.HandlebarAction
import com.oemcluster.pro.platform.HandlebarKeyBus
import com.oemcluster.pro.platform.HardwareKeyMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HardwareKeyControllerTest {

    @Test
    fun `ses ve medya tuslari dogru gidon eylemlerine eslenir`() {
        assertEquals(HandlebarAction.NEXT_GAUGE, HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_VOLUME_UP, true, 0, true))
        assertEquals(HandlebarAction.PREV_GAUGE, HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_VOLUME_DOWN, true, 0, true))
        assertEquals(HandlebarAction.CYCLE_SUBMODE, HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_MEDIA_NEXT, true, 0, true))
        assertEquals(HandlebarAction.TOGGLE_ZEN, HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_MEDIA_PREVIOUS, true, 0, true))
        assertEquals(HandlebarAction.CYCLE_SUBMODE, HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_HEADSETHOOK, true, 0, true))
    }

    @Test
    fun `tus birakma tekrar ve kapali durum elenir`() {
        assertNull(HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_VOLUME_UP, isDown = false, repeatCount = 0, enabled = true))
        assertNull(HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_VOLUME_UP, isDown = true, repeatCount = 1, enabled = true))
        assertNull(HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_VOLUME_UP, isDown = true, repeatCount = 0, enabled = false))
        assertNull(HardwareKeyMapper.mapKeyCode(KeyEvent.KEYCODE_BACK, isDown = true, repeatCount = 0, enabled = true))
    }

    @Test
    fun `bus tasma olmadan olay kabul eder`() {
        val bus = HandlebarKeyBus()
        bus.emit(HandlebarAction.NEXT_GAUGE)
        bus.emit(HandlebarAction.TOGGLE_ZEN)
    }
}
