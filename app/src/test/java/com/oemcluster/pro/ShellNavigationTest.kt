package com.oemcluster.pro

import com.oemcluster.pro.ui.ControlCenterShell
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Kontrol merkezi kabuk navigasyon modeli regresyon testi. Yedi sabit sekme;
 * ADMIN bu listedeki bir sekme degildir (sadece kilit acikken menüden).
 */
class ShellNavigationTest {

    @Test
    fun `yedi sabit sekme var`() {
        assertEquals(7, ControlCenterShell.sections.size)
    }

    @Test
    fun `numaralar 01 den 07 ye kadar sirali`() {
        assertEquals(
            listOf("01", "02", "03", "04", "05", "06", "07"),
            ControlCenterShell.sections.map { it.number }
        )
    }

    @Test
    fun `etiketler GARAGE RIDE ENGINE SETUP DATA NAV STUDIO`() {
        assertEquals(
            listOf("GARAGE", "RIDE", "ENGINE", "SETUP", "DATA", "NAV", "STUDIO"),
            ControlCenterShell.sections.map { it.label }
        )
    }

    @Test
    fun `hiçbir sekme ADMIN degil`() {
        assertFalse(ControlCenterShell.sections.any { it.label == "ADMIN" })
        assertFalse(ControlCenterShell.sections.any { it.number == "ADMIN" })
        assertFalse(ControlCenterShell.sections.any { it.detail == "ADMIN" })
    }

    @Test
    fun `adminMenuItem kilit acikken ADMIN dondurur`() {
        assertEquals("ADMIN", ControlCenterShell.adminMenuItem(true))
    }

    @Test
    fun `adminMenuItem kilit kapaliysa null dondurur`() {
        assertNull(ControlCenterShell.adminMenuItem(false))
    }

    @Test
    fun `adminSection sentinel degeri -1 dir`() {
        assertEquals(-1, ControlCenterShell.ADMIN_SECTION)
    }
}
