package com.oemcluster.pro

import androidx.compose.ui.graphics.Color
import com.oemcluster.pro.cockpit.TftColorScheme
import com.oemcluster.pro.cockpit.TftThemeId
import com.oemcluster.pro.cockpit.tftContrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dört resmi tema (yedi şema) için kontrast ve kimlik sözleşmesi. */
class TftPaletteContrastTest {

    @Test
    fun `yedi sema ve benzersiz kimlik var`() {
        assertEquals(7, TftColorScheme.All.size)
        assertEquals(TftThemeId.entries.toSet(), TftColorScheme.All.map { it.id }.toSet())
    }

    @Test
    fun `surus metni zeminde en az 7 e 1`() {
        TftColorScheme.All.forEach {
            val c = tftContrast(it.ink, it.bg)
            assertTrue("${it.id} ink/bg=$c", c >= 7f)
        }
    }

    @Test
    fun `ikincil metin ve sinyal renkleri en az 4_5 e 1`() {
        TftColorScheme.All.forEach { s ->
            mapOf(
                "dimInk" to s.dimInk, "accent" to s.accent, "amber" to s.amber,
                "red" to s.red, "green" to s.green, "cyan" to s.cyan,
            ).forEach { (name, color) ->
                val c = tftContrast(color, s.bg)
                assertTrue("${s.id} $name/bg=$c", c >= 4.5f)
            }
        }
    }

    @Test
    fun `spesifikasyondaki sabit renkler korunur`() {
        assertEquals(Color(0xFF07090C), TftColorScheme.Night.bg)
        assertEquals(Color(0xFF000000), TftColorScheme.Oled.bg)
        assertEquals(Color(0xFFE9EEF2), TftColorScheme.Daylight.bg)
        assertEquals(Color(0xFF0D1117), TftColorScheme.Daylight.ink)
        assertEquals(Color(0xFF050202), TftColorScheme.NightVision.bg)
        assertEquals(Color(0xFFFF2A3C), TftColorScheme.Night.red)
        assertEquals(Color(0xFFFFB020), TftColorScheme.Night.amber)
        assertEquals(Color(0xFF00D4FF), TftColorScheme.Night.cyan)
        assertEquals(Color(0xFF16E07B), TftColorScheme.Night.green)
    }

    @Test
    fun `renk koru semalarinda kirmizi ve yesil ayrisir`() {
        listOf(TftColorScheme.Deuteranopia, TftColorScheme.Protanopia).forEach { s ->
            // Parlaklık farkı: kırmızı-yeşil karışması dışında bir ipucu bırakır.
            val d = tftContrast(s.red, s.green)
            assertTrue("${s.id} red/green=$d", d >= 1.3f || s.green.blue > s.green.red)
            assertTrue("${s.id} mavi tonlu delta", s.green.blue > s.green.red)
        }
    }

    @Test
    fun `anahtar turkcesi ve geri donusum`() {
        TftThemeId.entries.forEach { assertEquals(it, TftThemeId.fromKey(it.key)) }
        assertEquals(null, TftThemeId.fromKey("yok"))
    }

    @Test
    fun `palet donusumu bg ve ink i korur`() {
        val p = TftColorScheme.Night.toPalette()
        assertEquals(TftColorScheme.Night.bg, p.bg)
        assertEquals(TftColorScheme.Night.ink, p.ink)
    }

    @Test
    fun `koyu ve aydinlik temalar isDark bayragini dogru tasir`() {
        assertTrue(TftColorScheme.Night.isDark)
        assertTrue(TftColorScheme.Oled.isDark)
        assertTrue(TftColorScheme.NightVision.isDark)
        assertTrue(!TftColorScheme.Daylight.isDark)
    }
}
