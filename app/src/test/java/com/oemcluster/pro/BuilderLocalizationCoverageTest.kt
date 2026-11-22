package com.oemcluster.pro

import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.i18n.StringKey
import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Atölye kataloğunun görünür yüzeyle bağını kilitler.
 *
 * Üç sessiz hata burada yakalanır:
 *
 * 1. `layoutHelp` ile okunan bir anahtarın İngilizce kopyası unutulursa, çevrilmiş
 *    etiketin altında yardım satırı sessizce kaybolur.
 * 2. Türkçe yardım metni `builderHelp` haritasında yoksa, `TR` ekranı v5.9.12'den
 *    beri gösterdiği paragrafı kaybeder.
 * 3. Kataloğa eklenen ama atölyede hiç okunmayan bir `BUILDER_LAYOUT_*` /
 *    `BUILDER_BODY_*` / `BUILDER_SCALE_*` / `BUILDER_BAND_*` anahtarı ölü çeviri
 *    olarak kalır.
 *
 * Kaynak metni okunur çünkü yardım haritaları `private` ve `@Composable` gövdenin
 * içinde; çalışma zamanında yansımayla görünmezler.
 */
class BuilderLocalizationCoverageTest {

    private val builderSource: String? = source("ui/CustomGaugeBuilder.kt")

    @Test
    fun builderSourceIsReachable() {
        assertNotNull("CustomGaugeBuilder kaynağı bulunamadı", builderSource)
    }

    @Test
    fun everyLayoutHelpCallHasEnglishCopy() {
        val source = builderSource ?: return
        val english = section(source, "private val layoutHelpEn")
        val keys = layoutHelpKeys(source)
        assertTrue("hiç layoutHelp çağrısı bulunamadı", keys.isNotEmpty())
        for (key in keys) {
            assertTrue(
                "$key için layoutHelpEn girdisi yok",
                english.contains("StringKey.$key to")
            )
        }
    }

    @Test
    fun everyLayoutHelpCallHasTurkishCopy() {
        val source = builderSource ?: return
        for (key in layoutHelpKeys(source)) {
            val turkish = LocalizationManager.getString(StringKey.valueOf(key), AppLanguage.TR)
            // builderHelp Türkçe görünen etiketle anahtarlanır; TR değeri değişirse
            // yardım satırı TR ekranında sessizce düşerdi.
            assertTrue(
                "$key Türkçe yardım anahtarı '$turkish' builderHelp içinde yok",
                source.contains("\"$turkish\" to \"")
            )
        }
    }

    @Test
    fun everyCataloguedBuilderLabelIsUsed() {
        val source = builderSource ?: return
        val labels = StringKey.entries.filter {
            it.name.startsWith("BUILDER_LAYOUT_") ||
                it.name.startsWith("BUILDER_BODY_") ||
                it.name.startsWith("BUILDER_SCALE_") ||
                it.name.startsWith("BUILDER_BAND_") ||
                it.name.startsWith("BUILDER_NOTE_") ||
                it.name.startsWith("BUILDER_ACTION_") ||
                it.name.startsWith("BUILDER_PREVIEW_") ||
                it.name.startsWith("BUILDER_WIDGET_") ||
                it.name.startsWith("BUILDER_DRAG_") ||
                it.name.startsWith("BUILDER_LED_") ||
                it.name.startsWith("BUILDER_COUNT_") ||
                it.name.startsWith("BUILDER_HIDDEN_") ||
                it.name.startsWith("BUILDER_CHANNEL_")
        }
        assertTrue("atölye etiketleri bulunamadı", labels.isNotEmpty())
        for (key in labels) {
            assertTrue(
                "${key.name} katalogda var ama CustomGaugeBuilder onu okumuyor",
                source.contains("StringKey.${key.name}")
            )
        }
    }

    // --- kaynak çözümleme -----------------------------------------------------

    private fun layoutHelpKeys(source: String): Set<String> =
        Regex("""layoutHelp\(StringKey\.(\w+), language\)""")
            .findAll(source)
            .map { it.groupValues[1] }
            .toSet()

    private fun section(source: String, start: String): String {
        val from = source.indexOf(start)
        if (from < 0) return ""
        val end = source.indexOf("\n)", from)
        return if (end < 0) source.substring(from) else source.substring(from, end)
    }

    private fun source(relativePath: String): String? {
        val relative = "src/main/java/com/oemcluster/pro/$relativePath"
        val candidates = listOf(
            relative,
            "app/$relative",
            "../app/$relative",
            System.getProperty("user.dir")?.let { "$it/$relative" },
            System.getProperty("user.dir")?.let { "$it/app/$relative" }
        )
        return candidates.filterNotNull()
            .map { File(it) }
            .firstOrNull { it.isFile }
            ?.readText()
    }
}
