package com.oemcluster.pro

import com.oemcluster.pro.runtime.ShadowMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Shadow oturumunun Kotlin yaşam döngüsü (docs/SHADOW_MODE.md §1.4, §4, A1/A7).
 *
 * **Neden sahte köprü?** JVM'de native kitaplık yoktur ve `mc_*` sayaçları
 * okunamaz. Bu test, flag kapalıyken Kotlin tarafının hiçbir yaratma/açma
 * çağrısı yapmadığını kanıtlar; C++ tarafındaki `shadow_mc_calls_total == 0`
 * kanıtı cihazda A1 sürüşüyle alınır.
 */
class ShadowModeLifecycleTest {

    private class InMemoryFlagStore(var stored: Boolean) : ShadowMode.FlagStore {
        override fun read(): Boolean = stored
        override fun write(enabled: Boolean) {
            stored = enabled
        }
    }

    private class FakeEngine(
        private val createSucceeds: Boolean = true,
        private val enableSucceeds: Boolean = true
    ) : ShadowMode.Engine {
        val calls = mutableListOf<String>()
        var handleExists = false

        override fun ensure(seed: ShadowMode.Seed): Boolean {
            calls += "ensure"
            // Üretimde ensure yalnız tohumu dondurur; handle'ı enable yaratır.
            return true
        }

        override fun enable(enabled: Boolean): Boolean {
            calls += if (enabled) "enable" else "disable"
            if (!enabled) {
                handleExists = false
                return true
            }
            if (!createSucceeds || !enableSucceeds) return false
            handleExists = true
            return true
        }

        override fun destroy() {
            calls += "destroy"
            handleExists = false
        }
    }

    private val seed = ShadowMode.Seed(totalKm = 1234.5, tankL = 9.5, ambientC = 22.0)

    @Before
    fun resetEngineSeam() {
        ShadowMode.engine = FakeEngine()
    }

    @Test
    fun flagOffAtStartupNeverCreatesOrEnablesTheEngine() {
        val engine = FakeEngine()
        ShadowMode.engine = engine
        val store = InMemoryFlagStore(stored = false)

        ShadowMode.init(store, seed)

        assertTrue("Açılışta hiçbir native oturum çağrısı yok", engine.calls.isEmpty())
        assertFalse(ShadowMode.isEnabled)
        assertFalse(store.stored)
    }

    @Test
    fun storedFlagSeedsThenEnablesAndCreatesTheEngine() {
        val engine = FakeEngine()
        ShadowMode.engine = engine
        val store = InMemoryFlagStore(stored = true)

        ShadowMode.init(store, seed)

        assertEquals(listOf("ensure", "enable"), engine.calls)
        assertTrue(engine.handleExists)
        assertTrue(ShadowMode.isEnabled)
        assertTrue(store.stored)
    }

    @Test
    fun failedEngineCreationLeavesTheFlagOff() {
        val engine = FakeEngine(createSucceeds = false)
        ShadowMode.engine = engine
        val store = InMemoryFlagStore(stored = true)

        ShadowMode.init(store, seed)

        assertEquals(listOf("ensure", "enable"), engine.calls)
        assertFalse(engine.handleExists)
        assertFalse(ShadowMode.isEnabled)
        assertFalse("Yalan bir flag diske yazılmaz", store.stored)
    }

    @Test
    fun toggleOffDisablesThenDestroysTheHandle() {
        val engine = FakeEngine()
        ShadowMode.engine = engine
        val store = InMemoryFlagStore(stored = true)
        ShadowMode.init(store, seed)
        engine.calls.clear()

        assertTrue(ShadowMode.setEnabled(store, false))

        assertEquals(listOf("disable", "destroy"), engine.calls)
        assertFalse(engine.handleExists)
        assertFalse(ShadowMode.isEnabled)
        assertFalse(store.stored)
    }

    @Test
    fun toggleOnSeedsThenCreatesTheEngineAndWritesTheFlag() {
        val engine = FakeEngine()
        ShadowMode.engine = engine
        val store = InMemoryFlagStore(stored = false)
        ShadowMode.init(store, seed)
        engine.calls.clear()

        assertTrue(ShadowMode.setEnabled(store, true))

        assertEquals(listOf("ensure", "enable"), engine.calls)
        assertTrue(engine.handleExists)
        assertTrue(ShadowMode.isEnabled)
        assertTrue(store.stored)
    }
}
