package com.oemcluster.pro

import androidx.compose.ui.unit.TextUnitType
import com.oemcluster.pro.ui.CcColors
import com.oemcluster.pro.ui.ControlCenterScreen
import com.oemcluster.pro.ui.theme.McTheme
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * McTheme tek tasarım sistemi'nin [ControlCenterScreen.CcColors] ile birebir
 * uyuşmasını ve tür/boşluk/köşe/hareket token'larının varlığını doğrular.
 */
class McThemeTest {

    @Test
    fun `renkler CcColors ile birebir ayni`() {
        assertEquals(McTheme.Colors.bg, CcColors.bg)
        assertEquals(McTheme.Colors.panel, CcColors.panel)
        assertEquals(McTheme.Colors.panel2, CcColors.panel2)
        assertEquals(McTheme.Colors.panel3, CcColors.panel3)
        assertEquals(McTheme.Colors.border, CcColors.border)
        assertEquals(McTheme.Colors.borderAccent, CcColors.borderAccent)
        assertEquals(McTheme.Colors.orange, CcColors.orange)
        assertEquals(McTheme.Colors.accentSoft, CcColors.orangeSoft)
        assertEquals(McTheme.Colors.cyan, CcColors.cyan)
        assertEquals(McTheme.Colors.green, CcColors.green)
        assertEquals(McTheme.Colors.red, CcColors.red)
        assertEquals(McTheme.Colors.gold, CcColors.gold)
        assertEquals(McTheme.Colors.text, CcColors.text)
        assertEquals(McTheme.Colors.muted, CcColors.muted)
    }

    @Test
    fun `type space radius motion tokenleri mevcut ve dogru`() {
        // ControlCenterScreen.kt'te kullanilen yazı boyutları (sp).
        assertEquals(10f, McTheme.Type.caption.value, 0.001f)
        assertEquals(TextUnitType.Sp, McTheme.Type.caption.type)
        assertEquals(28f, McTheme.Type.display.value, 0.001f)
        // Boşluk (dp).
        assertEquals(2f, McTheme.Space.xxs.value, 0.001f)
        assertEquals(18f, McTheme.Space.xxl.value, 0.001f)
        // Köşe yuvarlatma (dp).
        assertEquals(1f, McTheme.Radius.hair.value, 0.001f)
        assertEquals(14f, McTheme.Radius.xl.value, 0.001f)
        // Hareket (ms).
        assertEquals(120, McTheme.Motion.fast)
        assertEquals(220, McTheme.Motion.base)
        assertEquals(320, McTheme.Motion.slow)
    }
}
