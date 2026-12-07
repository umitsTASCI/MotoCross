package com.oemcluster.pro

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C++ kapısının kaynak sözleşmesi (docs/SHADOW_MODE.md §1.4, §2.4, §4/A1, A7).
 *
 * **Neden kaynak taraması?** JVM'de `mc_*` sayaçları okunamaz ve bu depoda
 * instrumented (cihaz) test yok. Bu test, review'ın bulduğu üç sözleşme
 * ihlalini kaynak düzeyinde kilitler:
 *
 * 1. `shadow_mc_calls_total` yalnız `shadowMcCall` içinde artar; kapı kapalıyken
 *    hiçbir yol sayacı artıramaz.
 * 2. `nativeEnsureClusterEngine` **hiç** `mc_*` çağırmaz: açılışta tohum yalnız
 *    dondurulur, handle flag açılırken yaratılır (A1).
 * 3. Altı ayar itme yolu (bike, kalibrasyon/shift light, drive mode, wheelie,
 *    ignition sweep, ambient light) yalnız `shadowSessionOpenLocked()` açıkken
 *    `mc_*` çağırır; destroy üç kapatma noktasına da bağlıdır.
 *
 * Cihazdaki `mc_calls_total == 0` sürüş kanıtı yine A1 sürüşüyle alınır; bu test
 * onun yerine geçmez, kodun o kanıtı üretecek şekilde kaldığını garanti eder.
 */
class ShadowCallGateContractTest {

    private val source: String by lazy {
        val relative = "src/main/cpp/jni/TelemetryJniBridge.cpp"
        val candidates = listOfNotNull(
            System.getProperty("user.dir")?.let { "$it/$relative" },
            System.getProperty("user.dir")?.let { "$it/app/$relative" }
        )
        val file = candidates.map(::File).firstOrNull { it.isFile }
            ?: error("TelemetryJniBridge.cpp bulunamadı: $candidates")
        // Windows checkout (core.autocrlf=true) CRLF üretir; sözleşme metni
        // satır sonuna bağlı değildir. Normalize et, aksi hâlde `\n}\n`
        // gövde sonu aranmaz.
        file.readText().replace("\r\n", "\n")
    }

    /** Yorumları atar: sözleşme metni değil, gerçek kod aranır. */
    private fun code(text: String): String = text
        .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
        .replace(Regex("//[^\n]*"), "")

    private fun body(functionName: String): String {
        val start = source.indexOf(functionName)
        assertTrue("$functionName kaynakta yok", start >= 0)
        val end = source.indexOf("\n}\n", start)
        assertTrue("$functionName gövdesi kapalı değil", end > start)
        return code(source.substring(start, end))
    }

    @Test
    fun theCounterIncrementsOnlyInsideTheSingleWrapper() {
        val stripped = code(source)
        assertEquals(
            "mcCallsTotal alan, ++ ve stats[17] dışında geçmemeli",
            3,
            Regex("mcCallsTotal").findAll(stripped).count()
        )
        assertEquals(
            "Tek artırma noktası shadowMcCall olmalı",
            1,
            Regex("\\+\\+g_engine\\.mcCallsTotal;").findAll(stripped).count()
        )
        assertTrue(
            "18. slot sayacı yayınlamalı",
            stripped.contains("values[17] = static_cast<double>(g_engine.mcCallsTotal);")
        )
    }

    @Test
    fun startupWithTheFlagOffFreezesTheSeedOnly() {
        val ensure = body("Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeEnsureClusterEngine(")
        assertFalse("ensure hiçbir mc_* çağırmamalı (handle flag açılırken yaratılır)", ensure.contains("mc_"))
        assertTrue("tohum donmalı", ensure.contains("g_engine.hasSeed = true;"))
    }

    @Test
    fun everyConfigPushSitsBehindTheSessionGate() {
        val pushes = listOf(
            "Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureBikeProfile(",
            "Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureCalibrationAndShiftLight(",
            "Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureDriveMode(",
            "Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeConfigureRideAnalyzers(",
            "Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeTriggerIgnitionSweep(",
            "Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeUpdateAmbientLight("
        )
        for (name in pushes) {
            val stripped = body(name)
            assertTrue("$name kapıyı kontrol etmeli", stripped.contains("shadowSessionOpenLocked()"))
            assertTrue("$name mc_* çağrısını sarmalayıcıdan geçirmeli", stripped.contains("shadowMcCall("))
        }
    }

    @Test
    fun flagTurnOnCreatesTheHandleAndMirrorsTheConfiguration() {
        val enable = body("Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeSetShadowEnabled(")
        assertTrue("handle toggle-on'da yaratılmalı", enable.contains("createShadowEngineLocked()"))
        assertTrue("ayarlar ilk step'ten önce aynalanmalı", enable.contains("mirrorConfigurationLocked()"))
        assertTrue("kapatma aynı yolu kullanmalı", enable.contains("destroyShadowSessionLocked()"))
    }

    @Test
    fun destroyIsWiredToEveryClosePath() {
        assertTrue(
            "Activity sonu handle'ı bırakmalı",
            body("Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_nativeDestroyClusterEngine(")
                .contains("destroyShadowSessionLocked()")
        )
        assertTrue(
            "watchdog kapatması handle'ı bırakmalı",
            body("void disableShadowLocked(").contains("destroyShadowSessionLocked()")
        )
    }

    @Test
    fun shadowFrameIsGatedBeforeAnyNativeCallAndUsesTheSameFrameOutput() {
        val frame = body("void runShadowFrame(")
        val gate = frame.indexOf("if (!shadowSessionOpenLocked()) return;")
        val firstNativeCall = frame.indexOf("mc_engine_")
        assertTrue("kare kapıyla başlamalı", gate >= 0)
        assertTrue("kapı ilk mc_* çağrısından önce olmalı", firstNativeCall > gate)
        // runShadowFrame calls stepClusterLocked with cppPack; stepClusterLocked reads cppPack[25] (lights_on) and cppPack[26] (ignition_on)
        assertTrue("runShadowFrame stepClusterLocked'a cppPack ile çağrılmalı", frame.contains("stepClusterLocked(plan, cppPack)"))
        val cluster = body("void stepClusterLocked(")
        assertTrue("far aynı karenin ECU çıktısından gelmeli (slot 25)", cluster.contains("referencePack[25] > 0.5"))
        assertTrue("kontak aynı karenin ECU çıktısından gelmeli (slot 26)", cluster.contains("referencePack[26] > 0.5"))
    }

    @Test
    fun theWrapperNeedsNoLockBecauseEveryCallerHoldsIt() {
        val wrapper = body("auto shadowMcCall(Call&& call)")
        assertFalse("sarmalayıcı kilit almamalı (yeniden giriş)", wrapper.contains("scoped_lock"))
        assertTrue(wrapper.contains("++g_engine.mcCallsTotal;"))
    }
}
