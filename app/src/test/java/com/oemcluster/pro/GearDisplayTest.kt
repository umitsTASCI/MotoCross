package com.oemcluster.pro

import com.oemcluster.pro.renderer.GEAR_CLUTCH_BLANK
import com.oemcluster.pro.renderer.gearDisplayText
import com.oemcluster.pro.renderer.gearShiftPopScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Debriyaj çekiliyken vites rakamının gizlenmesi (G4).
 *
 * Gerçek kümeler kavrama açıkken seçili vitesi iddia etmez: rakam yerine soluk
 * bir çizgi görünür, boşta ise her zaman "N" kalır. Debriyaj çekili değilken
 * gösterim eskisiyle birebir aynıdır.
 */
class GearDisplayTest {

    @Test
    fun `bosta vites N yazar`() {
        assertEquals("N", gearDisplayText(gear = 0, isNeutral = true, isClutchPulled = false))
    }

    @Test
    fun `bosta debriyaj cekiliyken de N kalir`() {
        assertEquals("N", gearDisplayText(gear = 0, isNeutral = true, isClutchPulled = true))
    }

    @Test
    fun `sifir vites debriyaj cekiliyken N kabul edilir`() {
        // Telemetri boşta ama bayrak tutarsız gelse bile vites yok sayılır.
        assertEquals("N", gearDisplayText(gear = 0, isNeutral = false, isClutchPulled = true))
    }

    @Test
    fun `vites takili ve debriyaj cekiliyken rakam gizlenir`() {
        val text = gearDisplayText(gear = 3, isNeutral = false, isClutchPulled = true)
        assertEquals(GEAR_CLUTCH_BLANK, text)
        assertNotEquals("3", text)
    }

    @Test
    fun `vites takili ve debriyaj birakilmisken rakam gorunur`() {
        assertEquals("1", gearDisplayText(gear = 1, isNeutral = false, isClutchPulled = false))
        assertEquals("6", gearDisplayText(gear = 6, isNeutral = false, isClutchPulled = false))
    }

    @Test
    fun `tutarsiz bos bayragi vitesi gizlemez`() {
        // isNeutral true iken eski davranış korunur: her zaman "N".
        assertEquals("N", gearDisplayText(gear = 5, isNeutral = true, isClutchPulled = false))
    }

    @Test
    fun `vites pop olcegi birkac pikseli gecmez`() {
        assertEquals(1f, gearShiftPopScale(1f), 0.0001f)
        assertEquals(1f, gearShiftPopScale(0f), 0.0001f)
        assertEquals(1.06f, gearShiftPopScale(0.5f), 0.0001f)
        // Aralık dışı değerler kırpılır, taşma olmaz.
        assertEquals(1f, gearShiftPopScale(-2f), 0.0001f)
        assertEquals(1f, gearShiftPopScale(4f), 0.0001f)
        var p = 0f
        while (p <= 1f) {
            val scale = gearShiftPopScale(p)
            assertTrue("Ölçek sınırı aştı: $scale", scale in 1f..1.06f)
            p += 0.05f
        }
    }
}
