package com.oemcluster.pro

import com.oemcluster.pro.runtime.AppLock
import com.oemcluster.pro.runtime.AppLockPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ayar kilidinin cihazdan bağımsız kuralları.
 *
 * Hash ve SharedPreferences Android'e bağlı olduğu için JVM testinde doğrudan
 * çalıştırılamaz; ama kullanıcıyı gerçekten etkileyen üç kural saftır ve burada
 * kilitlenir: PIN biçimi, bekleme cezasının basamakları ve geri sayımın yazımı.
 * Sayılar [AppLock] tarafından da bu nesneden okunur, böylece test ile uygulama
 * ayrı sayılar kullanamaz.
 */
class AppLockPolicyTest {

    @Test
    fun pinMustBeFourToEightDigits() {
        assertTrue(AppLockPolicy.isValidPin("1234"))
        assertTrue(AppLockPolicy.isValidPin("12345678"))
        assertFalse("3 hane kısa", AppLockPolicy.isValidPin("123"))
        assertFalse("9 hane uzun", AppLockPolicy.isValidPin("123456789"))
        assertFalse("boş", AppLockPolicy.isValidPin(""))
        assertFalse("harf", AppLockPolicy.isValidPin("12ab"))
        assertFalse("boşluk", AppLockPolicy.isValidPin("12 4"))
    }

    @Test
    fun lockoutEscalatesAtFiveTenAndFifteen() {
        for (attempt in 1..4) {
            assertEquals("$attempt. deneme beklemesiz olmalı", 0L, AppLockPolicy.lockoutFor(attempt))
        }
        assertEquals(30_000L, AppLockPolicy.lockoutFor(5))
        assertEquals(30_000L, AppLockPolicy.lockoutFor(9))
        assertEquals(5 * 60_000L, AppLockPolicy.lockoutFor(10))
        assertEquals(5 * 60_000L, AppLockPolicy.lockoutFor(14))
        assertEquals(15 * 60_000L, AppLockPolicy.lockoutFor(15))
        assertEquals("sayaç 15'te durur", 15 * 60_000L, AppLockPolicy.lockoutFor(40))
    }

    @Test
    fun countdownIsLanguageNeutral() {
        assertEquals("00:00", AppLockPolicy.formatLockout(0))
        assertEquals("00:01", AppLockPolicy.formatLockout(999))
        assertEquals("00:30", AppLockPolicy.formatLockout(30_000))
        assertEquals("01:05", AppLockPolicy.formatLockout(65_000))
        assertEquals("15:00", AppLockPolicy.formatLockout(15 * 60_000L))
        assertEquals("negatif süre 00:00'a düşer", "00:00", AppLockPolicy.formatLockout(-500))
    }

    @Test
    fun staleDeadlineAfterRebootIsTreatedAsExpired() {
        // Yeniden başlatma elapsedRealtime'i sıfırlar; eski son tarih saatlerce
        // ileride görünür. Ceza 15 dakikadan uzun olamaz, fazlası bozuk kayıttır.
        assertEquals(5_000L, AppLockPolicy.remainingFrom(5_000L))
        assertEquals(AppLockPolicy.MAX_LOCKOUT_MS, AppLockPolicy.remainingFrom(AppLockPolicy.MAX_LOCKOUT_MS))
        assertEquals(0L, AppLockPolicy.remainingFrom(AppLockPolicy.MAX_LOCKOUT_MS + 1))
        assertEquals(0L, AppLockPolicy.remainingFrom(Long.MAX_VALUE))
        assertEquals(0L, AppLockPolicy.remainingFrom(-1L))
    }

    @Test
    fun lockFileStaysOutsideTheVehicleDocument() {
        // Kilit kendi dosyasında: şema sürümü artmaz ve yedek kuralları bu adı dışlar.
        assertEquals("motocross_lock_v1", AppLock.PREFS_FILE)
        assertEquals(AppLockPolicy.PIN_MIN, AppLock.PIN_MIN)
        assertEquals(AppLockPolicy.PIN_MAX, AppLock.PIN_MAX)
    }

    @Test
    fun iterationCountFromDiskIsBounded() {
        // M-2: kurcalanmış bir dosya hash'i ucuzlatamaz (iterations = 1) ve
        // doğrulamayı kilitleyemez (iterations = milyar). Aralık dışı → null.
        assertEquals(10_000, AppLockPolicy.sanitizeIterations(10_000))
        assertEquals(120_000, AppLockPolicy.sanitizeIterations(120_000))
        assertEquals(1_000_000, AppLockPolicy.sanitizeIterations(1_000_000))
        assertEquals(null, AppLockPolicy.sanitizeIterations(0))
        assertEquals(null, AppLockPolicy.sanitizeIterations(1))
        assertEquals(null, AppLockPolicy.sanitizeIterations(9_999))
        assertEquals(null, AppLockPolicy.sanitizeIterations(1_000_001))
        assertEquals(null, AppLockPolicy.sanitizeIterations(-5))
    }
}
