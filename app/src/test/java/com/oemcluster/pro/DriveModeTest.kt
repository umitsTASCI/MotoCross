package com.oemcluster.pro

import com.oemcluster.pro.domain.DriveMode
import com.oemcluster.pro.domain.DriveShiftWindow
import com.oemcluster.pro.domain.ShiftCeiling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sürüş modu penceresi regresyon testi.
 *
 * Kullanıcı bildirimi: "vites büyütüyor ama küçültmüyor" ve üç yeni mod
 * (ECO / URBAN / SPORT) + CUSTOM isteği. Bu testler, C++ Sanal ECU'ya geçen
 * pencerenin fiziksel olarak tutarlı kaldığını ve mod sıralamasının amacına
 * uyduğunu doğrular; bozuk bir kayıt şanzımanı avlanmaya sokamaz.
 */
class DriveModeTest {

    private val urban = DriveMode.URBAN.resolve(DriveShiftWindow.CUSTOM_DEFAULT)

    @Test
    fun `hazir modlar amacina uygun sirada buyutur`() {
        val eco = DriveMode.ECO.resolve(DriveShiftWindow.CUSTOM_DEFAULT)
        val sport = DriveMode.SPORT.resolve(DriveShiftWindow.CUSTOM_DEFAULT)

        // ECO en erken, SPORT en geç büyütür.
        assertTrue(
            "ECO hafif gaz hedefi URBAN'dan erken olmalı",
            eco.upshiftLightFraction < urban.upshiftLightFraction
        )
        assertTrue(
            "URBAN hafif gaz hedefi SPORT'tan erken olmalı",
            urban.upshiftLightFraction < sport.upshiftLightFraction
        )
        assertTrue(
            "SPORT tam gaz sınırı URBAN'dan yüksek olmalı",
            sport.upshiftFullFraction > urban.upshiftFullFraction
        )
        assertTrue(
            "ECO tam gaz sınırı URBAN'dan düşük olmalı",
            eco.upshiftFullFraction < urban.upshiftFullFraction
        )
    }

    @Test
    fun `sport erken kucultur ve daha agresiftir`() {
        val eco = DriveMode.ECO.resolve(DriveShiftWindow.CUSTOM_DEFAULT)
        val sport = DriveMode.SPORT.resolve(DriveShiftWindow.CUSTOM_DEFAULT)

        // Küçültme eşiği yüksek mod = devir daha yüksekken alt vitese geçer.
        assertTrue(sport.downshiftFraction > urban.downshiftFraction)
        assertTrue(urban.downshiftFraction > eco.downshiftFraction)
        assertTrue(sport.aggression > eco.aggression)
        assertEquals(ShiftCeiling.REDLINE, sport.ceiling)
        assertEquals(ShiftCeiling.ECONOMY, eco.ceiling)
        assertEquals(ShiftCeiling.MECHANICAL_OPTIMAL, urban.ceiling)
    }

    @Test
    fun `hazir modlar custom degerleri yok sayar`() {
        // Bozuk custom kayıt, hazır modun penceresini etkilememeli.
        val brokenCustom = DriveShiftWindow(
            upshiftLightFraction = 0.95f,
            upshiftFullFraction = 0.02f,
            downshiftFraction = 0.95f,
            aggression = 7.5f,
            ceiling = ShiftCeiling.USER
        )

        val expected = DriveMode.SPORT.resolve(DriveShiftWindow.CUSTOM_DEFAULT)
        val actual = DriveMode.SPORT.resolve(brokenCustom)
        assertEquals(expected, actual)
        assertEquals(ShiftCeiling.REDLINE, actual.ceiling)
    }

    @Test
    fun `custom bozuk degerleri guvenli araliga kirpar`() {
        val sanitized = DriveShiftWindow(
            upshiftLightFraction = -3.0f,
            upshiftFullFraction = 0.01f,
            downshiftFraction = 9.0f,
            aggression = -1.0f,
            ceiling = ShiftCeiling.USER
        ).sanitized()

        assertEquals(DriveShiftWindow.MIN_LIGHT_FRACTION, sanitized.upshiftLightFraction)
        assertTrue(sanitized.upshiftFullFraction >= sanitized.upshiftLightFraction + DriveShiftWindow.MIN_FULL_GAP)
        assertTrue(sanitized.upshiftFullFraction <= 1.0f)
        assertTrue(sanitized.downshiftFraction >= DriveShiftWindow.MIN_DOWN_FRACTION)
        assertTrue(
            "Küçültme eşiği büyütme noktasına çok yaklaşmamalı (shift hunting)",
            sanitized.downshiftFraction <= sanitized.upshiftLightFraction - DriveShiftWindow.MIN_DOWN_GAP
        )
        assertEquals(0.0f, sanitized.aggression, 0.0f)
        assertEquals(ShiftCeiling.USER, sanitized.ceiling)
    }

    @Test
    fun `NaN penceresi varsayilana doner`() {
        val sanitized = DriveShiftWindow(
            upshiftLightFraction = Float.NaN,
            upshiftFullFraction = 0.90f,
            downshiftFraction = 0.30f,
            aggression = 0.60f,
            ceiling = ShiftCeiling.USER
        ).sanitized()

        val fallback = DriveShiftWindow.CUSTOM_DEFAULT.sanitized()
        assertEquals(fallback.upshiftLightFraction, sanitized.upshiftLightFraction, 0.0f)
        assertEquals(fallback.downshiftFraction, sanitized.downshiftFraction, 0.0f)
        assertFalse(sanitized.upshiftLightFraction.isNaN())
        assertFalse(sanitized.downshiftFraction.isNaN())
    }

    @Test
    fun `custom modu kayitli pencereyi kullanir`() {
        val custom = DriveShiftWindow(
            upshiftLightFraction = 0.38f,
            upshiftFullFraction = 0.72f,
            downshiftFraction = 0.24f,
            aggression = 0.25f,
            ceiling = ShiftCeiling.USER
        )

        val resolved = DriveMode.CUSTOM.resolve(custom)
        assertEquals(0.38f, resolved.upshiftLightFraction, 1e-4f)
        assertEquals(0.72f, resolved.upshiftFullFraction, 1e-4f)
        assertEquals(0.24f, resolved.downshiftFraction, 1e-4f)
        assertEquals(0.25f, resolved.aggression, 1e-4f)
        assertEquals(ShiftCeiling.USER, resolved.ceiling)
    }

    @Test
    fun `varsayilan pencere sanitize islemi idempotenttir`() {
        val once = DriveShiftWindow.CUSTOM_DEFAULT.sanitized()
        val twice = once.sanitized()
        assertEquals(once, twice)
    }

    @Test
    fun `bilinmeyen kayit URBAN moduna duser`() {
        assertEquals(DriveMode.URBAN, DriveMode.fromName(""))
        assertEquals(DriveMode.URBAN, DriveMode.fromName("TURBO_NITRO"))
        assertEquals(DriveMode.SPORT, DriveMode.fromName("sport"))
        assertEquals(DriveMode.ECO, DriveMode.fromName(" Eco "))
        assertEquals(DriveMode.URBAN, DriveMode.fromNativeCode(99))
        assertEquals(DriveMode.CUSTOM, DriveMode.fromNativeCode(DriveMode.CUSTOM.nativeCode))
    }

    @Test
    fun `native kodlar benzersizdir`() {
        val codes = DriveMode.entries.map { it.nativeCode }
        assertEquals(codes.size, codes.toSet().size)
        assertEquals(listOf(0, 1, 2, 3), codes)
    }
}
