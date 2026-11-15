package com.oemcluster.pro

import com.oemcluster.pro.runtime.GearSequenceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sıralı vites değişimi regresyon testi.
 *
 * Kullanıcı bildirimi: gösterge 1. vitesten 3. vitese atlıyordu. Hem C++ Sanal
 * ECU motoru hem de Kotlin gösterge filtresi bu testteki kuralları korumak
 * zorundadır: N -> 1, sonra yalnızca ±1 kademe.
 */
class GearSequenceGuardTest {

    private val frameNanos = 1_000_000_000L / 120L // 120 Hz kare süresi

    @Test
    fun `kalisten gelen vites sıçraması tek kademeye indirilir`() {
        val guard = GearSequenceGuard(minHoldNanos = 0L)
        var now = 0L

        // Motor aniden 4. vites bildiriyor: gösterge 1 -> 2 -> 3 -> 4 yürümeli.
        val seen = mutableListOf<Int>()
        repeat(6) {
            seen += guard.filter(rawGear = 4, gearCount = 6, timestampNanos = now)
            now += frameNanos
        }
        assertEquals(listOf(1, 2, 3, 4, 4, 4), seen)
    }

    @Test
    fun `N durumundan yalnızca birinci vitese geçilir`() {
        val guard = GearSequenceGuard(minHoldNanos = 0L)
        assertEquals(0, guard.displayedGear)
        assertEquals(1, guard.filter(rawGear = 5, gearCount = 6, timestampNanos = 0L))
        assertEquals(1, guard.displayedGear)
    }

    @Test
    fun `her vites en az bir kare görünür`() {
        val guard = GearSequenceGuard()
        var now = 0L
        // 1. vitesten 6. vitese kadar tek karede hedef değişse bile sıçrama yok.
        val seen = mutableListOf<Int>()
        repeat(80) {
            seen += guard.filter(rawGear = 6, gearCount = 6, timestampNanos = now)
            now += frameNanos
        }
        assertEquals(1, seen.first())
        assertEquals(6, seen.last())
        for (i in 1 until seen.size) {
            assertTrue("Vites sıçraması: ${seen[i - 1]} -> ${seen[i]}", seen[i] - seen[i - 1] in 0..1)
        }
        // Hedef 6'ya ulaşmak 5 kademe * 90 ms ~ 450 ms sürer, tek karede olmaz.
        val reachedIndex = seen.indexOf(6)
        assertTrue("Altıya çok erken ulaşıldı: index=$reachedIndex", reachedIndex >= 5)
    }

    @Test
    fun `vites küçültme de sıralıdır`() {
        val guard = GearSequenceGuard(minHoldNanos = 0L)
        var now = 0L
        repeat(6) {
            guard.filter(rawGear = 6, gearCount = 6, timestampNanos = now)
            now += frameNanos
        }
        assertEquals(6, guard.displayedGear)

        val down = mutableListOf<Int>()
        repeat(6) {
            down += guard.filter(rawGear = 0, gearCount = 6, timestampNanos = now)
            now += frameNanos
        }
        assertEquals(listOf(5, 4, 3, 2, 1, 0), down)
    }

    @Test
    fun `profil vites sayisi kuculunce gosterge kirpilir`() {
        val guard = GearSequenceGuard(minHoldNanos = 0L)
        var now = 0L
        repeat(8) {
            guard.filter(rawGear = 6, gearCount = 6, timestampNanos = now)
            now += frameNanos
        }
        assertEquals(6, guard.displayedGear)
        assertEquals(5, guard.filter(rawGear = 6, gearCount = 5, timestampNanos = now))
    }

    @Test
    fun `reset gostergeyi N'e dondurur`() {
        val guard = GearSequenceGuard(minHoldNanos = 0L)
        var now = 0L
        repeat(8) {
            guard.filter(rawGear = 5, gearCount = 6, timestampNanos = now)
            now += frameNanos
        }
        assertEquals(5, guard.displayedGear)

        // Profil değişimi: eski vites rakamı taşınmaz, yeni motor N'den başlar.
        guard.reset()
        assertEquals(0, guard.displayedGear)
        assertEquals(1, guard.filter(rawGear = 5, gearCount = 6, timestampNanos = now))
    }
}
