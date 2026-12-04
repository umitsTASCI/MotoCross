package com.oemcluster.pro

import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.i18n.LocalizationManager
import com.oemcluster.pro.i18n.StringKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Çeviri kataloğunun kalite kapısı.
 *
 * [BikeAndGaugeAuditTest.localizationCompletenessAcrossAllLanguages] yalnızca "anahtar var mı"
 * sorusunu sorar; burada üç sessiz hata daha yakalanır:
 *
 * 1. Bir dil, Türkçe metni olduğu gibi taşıyorsa (kopyala-yapıştır çeviri) test kırılır.
 * 2. Türkçeye özgü harfler (ı, ğ, ş, İ) başka bir dilde görünüyorsa test kırılır.
 * 3. Atölye gezinmesinin 32 bölümü / 6 grubu eksikse test kırılır; yeni bir bölüm eklendiğinde
 *    başlığını kataloğa yazmayı unutmak derlemede değil, burada yakalanır.
 */
class LocalizationQualityTest {

    /**
     * Diller arasında bilinçli olarak aynı kalan terimler: kısaltma, birim ve ürün adları.
     * Yeni bir ortak terim eklenirse buraya yazılmalı; aksi hâlde test "çevrilmemiş" sayar.
     */
    private val sharedTerms = setOf(
        "N",
        "TC",
        "LAUNCH",
        "SHIFT LED",
        "Modern TFT",
        "Core Screen 3 (Lap Timer)",
        // Uluslararası kısaltmalar ve sayısal etiketler: Türkçe metin değil.
        "TRIP A",
        "TRIP B",
        "0-100"
    )

    private val turkishOnlyLetters = Regex("[ığşİĞŞ]")

    @Test
    fun everyLanguageCarriesEveryKey() {
        for (language in AppLanguage.entries) {
            val missing = LocalizationManager.missingKeysFor(language)
            assertTrue(
                "${language.code}: ${missing.size} anahtar eksik -> $missing",
                missing.isEmpty()
            )
            for (key in StringKey.entries) {
                val value = LocalizationManager.getString(key, language)
                assertTrue("${language.code}.${key.name} boş", value.isNotBlank())
            }
        }
        assertEquals(
            "keyCount anahtar listesiyle uyuşmuyor",
            StringKey.entries.size,
            LocalizationManager.keyCount()
        )
    }

    /**
     * Sayı veya ad taşıyan her cümle bir yer tutucu içerir (`%d`, `%s`). Çeviri yer
     * tutucuyu düşürürse cümle sessizce eksik kalır: "kombinasyon" sayısız, "KAPALI:"
     * listesiz görünür. Bu kapı her dilin Türkçeyle aynı yer tutucu kümesini taşımasını
     * ister; biçimlendirilmiş yeni bir metin kendiliğinden kapsanır.
     */
    @Test
    fun everyPlaceholderSurvivesTranslation() {
        val placeholder = Regex("%[ds]")
        val problems = mutableListOf<String>()
        for (key in StringKey.entries) {
            val turkish = placeholder
                .findAll(LocalizationManager.getString(key, AppLanguage.TR))
                .map { it.value }
                .toSet()
            if (turkish.isEmpty()) continue
            for (language in AppLanguage.entries) {
                if (language == AppLanguage.TR) continue
                val translated = placeholder
                    .findAll(LocalizationManager.getString(key, language))
                    .map { it.value }
                    .toSet()
                if (translated != turkish) {
                    problems += "${language.code}.${key.name}: $turkish -> $translated"
                }
            }
        }
        assertTrue(
            "Yer tutucusu değişen ${problems.size} kayıt:\n" + problems.joinToString("\n"),
            problems.isEmpty()
        )
    }

    @Test
    fun noLanguageSilentlyFallsBackToTurkish() {
        val problems = mutableListOf<String>()
        for (language in AppLanguage.entries) {
            if (language == AppLanguage.TR) continue
            for (key in StringKey.entries) {
                val turkish = LocalizationManager.getString(key, AppLanguage.TR)
                val translated = LocalizationManager.getString(key, language)
                if (translated == turkish && turkish !in sharedTerms) {
                    problems += "${language.code}.${key.name} = Türkçe metin: '$turkish'"
                }
            }
        }
        assertTrue(
            "Çevrilmemiş ${problems.size} kayıt:\n" + problems.joinToString("\n"),
            problems.isEmpty()
        )
    }

    @Test
    fun noTurkishLettersLeakIntoOtherLanguages() {
        val problems = mutableListOf<String>()
        for (language in AppLanguage.entries) {
            if (language == AppLanguage.TR) continue
            for (key in StringKey.entries) {
                val value = LocalizationManager.getString(key, language)
                if (turkishOnlyLetters.containsMatchIn(value)) {
                    problems += "${language.code}.${key.name} = '$value'"
                }
            }
        }
        assertTrue(
            "Türkçe harf içeren ${problems.size} kayıt:\n" + problems.joinToString("\n"),
            problems.isEmpty()
        )
    }

    @Test
    fun studioNavigationIsFullyCatalogued() {
        val sections = StringKey.entries.filter { it.name.startsWith("BUILDER_SECTION_") }
        assertEquals("Atölye 32 bölüm başlığı bekleniyor", 32, sections.size)

        val expected = StringKey.entries.filter {
            it.name.startsWith("BUILDER_GROUP_") ||
                it.name.startsWith("BUILDER_MODE_") ||
                it.name.startsWith("BUILDER_UNIT_") ||
                it.name.startsWith("BUILDER_HEADER_") ||
                it == StringKey.BUILDER_CLOSE
        }
        assertEquals(
            "Atölye gezinme anahtarları eksik: 12 grup, 5 mod çubuğu, 9 birim, 3 başlık/kapat",
            29,
            expected.size
        )

        for (language in AppLanguage.entries) {
            for (key in sections + expected) {
                assertTrue(
                    "${language.code}.${key.name} boş",
                    LocalizationManager.getString(key, language).isNotBlank()
                )
            }
        }
    }
}
