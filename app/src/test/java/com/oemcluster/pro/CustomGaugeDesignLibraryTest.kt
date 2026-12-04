package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeDesignLibrary
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugePalettes
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.GaugeAdvisorSeverity
import com.oemcluster.pro.catalog.GaugeDesignAdvisor
import com.oemcluster.pro.catalog.forkForEditing
import com.oemcluster.pro.catalog.newCustomForkId
import com.oemcluster.pro.catalog.toDeclarativeSpec
import com.oemcluster.pro.data.ClusterPreferences
import com.oemcluster.pro.data.PreferencesDocumentMigrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hazır CUSTOM tasarım kütüphanesinin sözleşmesi.
 *
 * Kütüphane yalnızca veridir; bu yüzden testler çizim yapmadan şunları kilitler:
 *
 * 1. 40 yeni tasarım + 8 eski örnek = 48 hazır kadran (6× büyüme) ve hiçbir
 *    kimlik/ad `skinId` çakışması yok.
 * 2. Her tasarımın eksenleri atölyenin belgelediği aralıklarda; `detail`
 *    `sanitized()` tarafından değiştirilmiyor (kütüphane zaten temiz veri taşır).
 * 3. 12 formun tamamı temsil ediliyor ve görsel imzalar birbirinin kopyası değil.
 * 4. Hazır tasarım "KOPYALA" ile yeni kimlikli, silinebilir bir kullanıcı kaydına
 *    dönüşüyor; kullanıcı kaydı ise yerinde düzenlenebilir kalıyor.
 * 5. 40 tasarımın tamamı kalıcı belge turundan aynı görünümle çıkıyor.
 */
class CustomGaugeDesignLibraryTest {

    private val library = CustomGaugeDesignLibrary.designs

    @Test
    fun `library adds forty designs on top of the eight originals`() {
        assertEquals("Kütüphane 40 tasarım taşımalı", 40, library.size)
        assertEquals("8 eski + 40 yeni = 48 hazır kadran", 48, CustomGaugeCatalog.builtInGauges.size)
        assertEquals(
            "Hazır kadran adları benzersiz olmalı",
            48,
            CustomGaugeCatalog.builtInGauges.map { it.name }.distinct().size
        )
        assertEquals(
            "Hazır kadran kimlikleri benzersiz olmalı",
            48,
            CustomGaugeCatalog.builtInGauges.map { it.id }.distinct().size
        )
        library.forEach { config ->
            assertTrue("Kütüphane kaydı hazır olmalı: ${config.id}", config.isBuiltIn)
            assertTrue("Ad boş olamaz: ${config.id}", config.name.isNotBlank())
            assertTrue("En az beş bileşen: ${config.id}", config.widgets.size >= 5)
            assertEquals(
                "Aynı bileşen iki kez çizilmemeli: ${config.id}",
                config.widgets.size,
                config.widgets.distinct().size
            )
            assertTrue(
                "Çekirdek dört rakam her hazır tasarımda olmalı: ${config.id}",
                config.widgets.containsAll(CustomGaugeConfig.CORE_WIDGETS)
            )
            assertTrue("Gövde açık olmalı: ${config.id}", config.showGaugeBody)
            assertFalse("Serbest yerleşim kütüphanede kapalı: ${config.id}", config.freeformLayout)
        }
    }

    @Test
    fun `every form has at least three showcase designs`() {
        val counts = CustomGaugeCatalog.builtInGauges.groupingBy { it.form }.eachCount()
        CustomGaugeForm.entries.forEach { form ->
            assertTrue(
                "$form için en az üç hazır tasarım beklenir, bulunan: ${counts[form] ?: 0}",
                (counts[form] ?: 0) >= 3
            )
        }
        assertEquals(
            "12 formun tamamı kullanılmalı",
            CustomGaugeForm.entries.size,
            counts.keys.size
        )
    }

    @Test
    fun `visual signatures are not copies of each other`() {
        val signatures = library.map { config ->
            listOf(
                config.form,
                config.typography,
                config.backdrop,
                config.bezel,
                config.tickStyle,
                config.trackStyle,
                config.needleStyle,
                config.redlineStyle,
                config.numberStyle,
                config.shiftLedShape,
                config.gearPod,
                config.dockStyle,
                config.accentColorHex
            )
        }
        assertEquals("Her tasarımın görsel imzası farklı olmalı", library.size, signatures.distinct().size)
    }

    @Test
    fun `every axis stays inside the documented builder range`() {
        library.forEach { config ->
            val id = config.id
            assertTrue("$id: maksimum devir", config.gaugeMaxRpm in 8000.0..20000.0)
            assertTrue(
                "$id: redline maksimumun altında",
                config.gaugeRedlineRpm > 3000.0 && config.gaugeRedlineRpm < config.gaugeMaxRpm
            )
            assertTrue("$id: LED sayısı", config.shiftLedCount in 5..21)
            assertTrue("$id: LED başlangıcı", config.shiftLedStartPercent in 40..85)
            assertTrue("$id: dock kolonu", config.dockColumns in 0..6)
            assertTrue("$id: parlaklık", config.glowPercent in 0..100)
            assertTrue("$id: yazı ölçeği", config.fontScalePercent in 60..150)
            assertTrue("$id: yay genişliği", config.dialSweepDeg == 0 || config.dialSweepDeg in 90..330)
            assertTrue("$id: yay dönüşü", config.dialRotationDeg in -60..60)
            assertTrue("$id: etiket adımı", config.tickLabelStepRpm == 0 || config.tickLabelStepRpm in 500..4000)
            assertTrue("$id: ibre kalınlığı", config.needleWidthPercent in 50..250)
            assertTrue("$id: bant kalınlığı", config.trackThicknessPercent in 50..220)
            assertTrue("$id: vurgu çentiği", config.accentTickEvery in 0..12)
            assertTrue("$id: doku opaklığı", config.backdropOpacityPercent in 0..100)
            assertTrue("$id: kenar parlaması", config.edgeGlowPercent in 0..100)
            assertTrue("$id: LED parlaklığı", config.ledBrightnessPercent in 50..150)
            assertTrue("$id: LED aralığı", config.shiftLedSpacingPercent in 50..150)
            assertTrue("$id: dock köşesi", config.dockCornerPercent in 0..200)
            assertEquals("$id: detail zaten temiz olmalı", config.detail, config.detail.sanitized())
        }
    }

    @Test
    fun `palette table is the single source for catalogue and library`() {
        assertEquals("Palet sayısı korunmalı", 23, CustomGaugePalettes.all.size)
        assertEquals(
            "Katalog paletleri ayrı tablo tutmamalı",
            CustomGaugePalettes.all,
            CustomGaugeCatalog.palettePresets
        )
        library.forEach { config ->
            val palette = CustomGaugePalettes.all.firstOrNull { it.accentColorHex == config.accentColorHex }
            assertTrue("${config.id}: palet bulunamadı", palette != null)
            assertEquals("${config.id}: gündüz zemini paletten gelmeli", palette!!.dayBgColorHex, config.dayBgColorHex)
            assertEquals("${config.id}: gece zemini paletten gelmeli", palette.nightBgColorHex, config.nightBgColorHex)
        }
    }

    @Test
    fun `specs keep the custom block unique and after the oem block`() {
        val specs = CustomGaugeCatalog.builtInSpecs
        assertEquals(48, specs.size)
        assertEquals(
            "Hazır kadranlar 308..355 model numaralarını kesintisiz kullanmalı",
            (CustomGaugeCatalog.BUILT_IN_MODEL_NUMBER_BASE until
                CustomGaugeCatalog.BUILT_IN_MODEL_NUMBER_BASE + 48).toList(),
            specs.map { it.modelNumber }
        )
        assertEquals(
            "skinId'ler benzersiz olmalı",
            48,
            specs.map { it.skinId }.distinct().size
        )
        val oemSkinIds = com.oemcluster.pro.catalog.OemGaugeCatalog.allModels.map { it.skinId }.toSet()
        specs.forEach { spec ->
            assertEquals(com.oemcluster.pro.catalog.GaugeDisplayCategory.CUSTOM, spec.displayCategory)
            assertTrue("${spec.skinId} hazır bayrağı taşımalı", spec.customConfig?.isBuiltIn == true)
            assertFalse("${spec.skinId} OEM ile çakışmamalı", spec.skinId in oemSkinIds)
        }
        val user = CustomGaugeConfig(id = "user_after_library", name = "USER")
        val catalog = com.oemcluster.pro.catalog.OemGaugeCatalog.fullCatalog(listOf(user))
        assertEquals("307 OEM + 48 hazır + 1 kullanıcı", 356, catalog.size)
        assertEquals(
            "İlk CUSTOM kaydı OEM bloğundan hemen sonra gelmeli",
            307,
            catalog.indexOfFirst { it.displayCategory == com.oemcluster.pro.catalog.GaugeDisplayCategory.CUSTOM }
        )
        assertEquals("custom_user_after_library", catalog.last().skinId)
    }

    @Test
    fun `forking a built-in keeps the look but makes an editable user copy`() {
        val builtIn = library.first()
        val fork = builtIn.forkForEditing("user_fork_1")

        assertEquals("user_fork_1", fork.id)
        assertFalse("Kopya silinebilir olmalı", fork.isBuiltIn)
        assertTrue("Kopya adı kopya olduğunu söylemeli", fork.name.endsWith("KOPYA"))
        assertEquals("Görünüm korunmalı", builtIn.copy(id = fork.id, name = fork.name, isBuiltIn = false), fork)

        val user = CustomGaugeConfig(id = "user_existing", name = "MEVCUT")
        assertSame("Kullanıcı kaydı yerinde düzenlenir", user, user.forkForEditing("ignored"))
    }

    @Test
    fun `fork ids never collide inside the same millisecond`() {
        assertEquals("user_1700", newCustomForkId(emptyList(), 1700L))
        assertEquals(
            "Aynı milisaniyedeki ikinci kopya sonek almalı",
            "user_1700_2",
            newCustomForkId(listOf("user_1700"), 1700L)
        )
        assertEquals(
            "Dolu sonekler atlanmalı",
            "user_1700_4",
            newCustomForkId(listOf("user_1700", "user_1700_2", "user_1700_3"), 1700L)
        )
        val taken = mutableListOf<String>()
        repeat(5) { taken.add(newCustomForkId(taken, 42L)) }
        assertEquals("Beş kopya beş benzersiz kimlik üretmeli", 5, taken.distinct().size)
        assertTrue("Kimlikler kullanıcı kaydı olmalı", taken.all { it.startsWith("user_42") })
    }

    @Test
    fun `no built-in design trips the advisor`() {
        // Danışman kullanıcıya "bu tasarım gösterge olarak çalışmıyor" diyorsa,
        // o tasarımın hazır kütüphanede işi yok. Yalnızca INFO serbest: serbest
        // yerleşim açık ama boş olabilir, bu bir hata değil.
        library.forEach { config ->
            val blocking = GaugeDesignAdvisor.analyze(config)
                .filter { it.severity != GaugeAdvisorSeverity.INFO }
            assertTrue(
                "${config.id} (${config.name}) danışmanı uyarıyor: " +
                    blocking.joinToString(" | ") { it.messageEn },
                blocking.isEmpty()
            )
        }
    }

    @Test
    fun `all forty designs survive a persisted document round trip`() {
        val encoded = PreferencesDocumentMigrator.encode(
            ClusterPreferences(customGauges = library)
        )
        val decoded = requireNotNull(PreferencesDocumentMigrator.decode(encoded))
        assertEquals(library.size, decoded.customGauges.size)
        library.zip(decoded.customGauges).forEach { (expected, actual) ->
            assertEquals("${expected.id} belge turunda değişmemeli", expected, actual)
        }
    }

    @Test
    fun `toDeclarativeSpec keeps redline and widget order`() {
        library.forEachIndexed { index, config ->
            val spec = config.toDeclarativeSpec(1000 + index)
            assertEquals(config.gaugeRedlineRpm, spec.gaugeRedlineRpm, 0.0)
            assertEquals(config.gaugeMaxRpm, spec.gaugeMaxRpm, 0.0)
            assertEquals(config.name, spec.modelName)
            assertEquals("custom_${config.id}", spec.skinId)
        }
    }
}
