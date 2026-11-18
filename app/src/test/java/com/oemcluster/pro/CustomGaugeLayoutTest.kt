package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.CustomGaugeWidget
import com.oemcluster.pro.catalog.CustomWidgetLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Serbest yerleşimin iki sözü: her bileşenin bir yeri var ve parmak hangi
 * bileşene değerse o taşınır.
 *
 * Bu testler [CustomGaugeConfig.nearestFreeformWidget] ile
 * [CustomGaugeConfig.defaultWidgetLayouts] arasındaki sözleşmeyi kilitler.
 * İkisi ayrı düşerse atölyede sürükleme yanlış bileşeni oynatır — kullanıcının
 * "her bileşen her yere taşınabilmeli" şikâyetinin tam olarak düştüğü yer.
 */
class CustomGaugeLayoutTest {

    private val aspect = 2.15f

    private fun config(
        widgets: List<CustomGaugeWidget> = listOf(
            CustomGaugeWidget.SPEED,
            CustomGaugeWidget.GEAR,
            CustomGaugeWidget.RPM_DIGITAL,
            CustomGaugeWidget.FUEL
        ),
        form: CustomGaugeForm = CustomGaugeForm.ARC_RIGHT,
        layouts: List<CustomWidgetLayout> = emptyList(),
        fontScalePercent: Int = 100
    ) = CustomGaugeConfig(
        id = "layout-test",
        name = "Layout test",
        form = form,
        widgets = widgets,
        widgetLayouts = layouts,
        fontScalePercent = fontScalePercent
    )

    @Test
    fun touchOnTheSpeedDigitsGrabsSpeed() {
        assertEquals(
            CustomGaugeWidget.SPEED,
            config().nearestFreeformWidget(50f, 50f, aspect)
        )
    }

    @Test
    fun emptyAreaGrabsNothing() {
        // Sol alt köşe: çekirdek rakamlar ortada, veri kartı %82'de. 16% yarıçapın
        // dışında kalan bir dokunuş hiçbir bileşeni seçmemeli; aksi hâlde boş alana
        // sürüklemek önceden seçili bileşeni yerinden oynatırdı.
        assertNull(config().nearestFreeformWidget(1f, 99f, aspect))
    }

    @Test
    fun closestWidgetWins() {
        val cfg = config(
            layouts = listOf(
                CustomWidgetLayout(CustomGaugeWidget.SPEED, xPercent = 50, yPercent = 50),
                CustomWidgetLayout(CustomGaugeWidget.GEAR, xPercent = 56, yPercent = 50)
            )
        )
        assertEquals(CustomGaugeWidget.GEAR, cfg.nearestFreeformWidget(55f, 50f, aspect))
        assertEquals(CustomGaugeWidget.SPEED, cfg.nearestFreeformWidget(51f, 50f, aspect))
    }

    @Test
    fun savedLayoutOverridesTheDefaultGrid() {
        val cfg = config(
            layouts = listOf(
                CustomWidgetLayout(CustomGaugeWidget.SPEED, xPercent = 20, yPercent = 20)
            )
        )
        assertEquals(CustomGaugeWidget.SPEED, cfg.nearestFreeformWidget(20f, 20f, aspect))
        // Eski varsayılan nokta artık boş: hız oraya taşındı.
        assertNull(cfg.nearestFreeformWidget(50f, 50f, aspect))
    }

    @Test
    fun deselectedWidgetCannotBeGrabbed() {
        // Yakıt kartının kayıtlı yeri var ama bileşen listeden çıkarıldı: dokunuş
        // onu değil, gerçekten çizilen en yakın bileşeni seçmeli.
        val cfg = config(
            widgets = listOf(CustomGaugeWidget.SPEED),
            layouts = listOf(
                CustomWidgetLayout(CustomGaugeWidget.SPEED, xPercent = 80, yPercent = 50),
                CustomWidgetLayout(CustomGaugeWidget.FUEL, xPercent = 20, yPercent = 50)
            )
        )
        assertNull(cfg.nearestFreeformWidget(20f, 50f, aspect))
        assertEquals(CustomGaugeWidget.SPEED, cfg.nearestFreeformWidget(80f, 50f, aspect))
    }

    @Test
    fun defaultGridPlacesEverySelectedWidget() {
        val all = CustomGaugeConfig.CORE_WIDGETS + CustomGaugeConfig.DATA_WIDGETS
        for (form in CustomGaugeForm.entries) {
            val layouts = CustomGaugeConfig.defaultWidgetLayouts(form, all)
            assertEquals("${form.name}: her bileşen bir kez yerleşmeli", all.size, layouts.size)
            assertEquals(
                "${form.name}: yinelenen bileşen",
                all.toSet(),
                layouts.map { it.widget }.toSet()
            )
            for (layout in layouts) {
                assertTrue("${form.name}/${layout.widget}: X taştı", layout.xPercent in 0..100)
                assertTrue("${form.name}/${layout.widget}: Y taştı", layout.yPercent in 0..100)
            }
            // Veri kartları alt iskelede kalır; çekirdek rakamlar gövdenin içinde.
            layouts.filter { it.widget in CustomGaugeConfig.DATA_WIDGETS }.forEach {
                assertTrue("${form.name}/${it.widget}: veri kartı gövdeye girdi", it.yPercent >= 64)
            }
        }
    }

    @Test
    fun denseDefaultGridShrinksCardsInsteadOfOverlappingThem() {
        val all = CustomGaugeConfig.CORE_WIDGETS + CustomGaugeConfig.DATA_WIDGETS
        for (form in CustomGaugeForm.entries) {
            val data = CustomGaugeConfig.defaultWidgetLayouts(form, all)
                .filter { it.widget in CustomGaugeConfig.DATA_WIDGETS }
                .map { it.sanitized() }
            // Kart çizimi: genişlik %18 (kadran genişliği), yükseklik 9u (kadran
            // yüksekliğinin %9'u). İki kartın kutuları kesişirse varsayılan ızgara
            // okunamaz; 28 bileşende eski ızgara tam olarak bunu yapıyordu.
            for (i in data.indices) {
                for (j in i + 1 until data.size) {
                    val a = data[i]
                    val b = data[j]
                    val dx = abs(a.xPercent - b.xPercent) / 100f * aspect
                    val dy = abs(a.yPercent - b.yPercent) / 100f
                    val widthA = 18f * a.scalePercent / 100f / 100f * aspect
                    val widthB = 18f * b.scalePercent / 100f / 100f * aspect
                    val heightA = 9f * a.scalePercent / 100f / 100f
                    val heightB = 9f * b.scalePercent / 100f / 100f
                    val overlaps = dx < (widthA + widthB) / 2f &&
                        dy < (heightA + heightB) / 2f
                    assertFalse(
                        "${form.name}: ${a.widget} ile ${b.widget} üst üste biniyor " +
                            "(dx=$dx, dy=$dy, kutu=${widthA}x$heightA / ${widthB}x$heightB)",
                        overlaps
                    )
                }
            }
        }
    }

    @Test
    fun wideLedBarIsGrabbableFromItsEnd() {
        val cfg = config(
            widgets = listOf(CustomGaugeWidget.SHIFT_LEDS),
            layouts = emptyList()
        )
        // Varsayılan LED şeridi x=%50, y=%15 ve kadranın %64'ünü kaplar. Eski
        // merkez-mesafesi testi %80'deki parmağı boş sayıyordu.
        assertEquals(
            CustomGaugeWidget.SHIFT_LEDS,
            cfg.nearestFreeformWidget(80f, 15f, aspect)
        )
    }

    @Test
    fun everyWidgetHasAPositiveHitBox() {
        for (widget in CustomGaugeWidget.entries) {
            val (halfWidth, halfHeight) = CustomGaugeConfig.freeformHalfExtent(widget)
            assertTrue("$widget: genişlik kutusu yok", halfWidth > 0f)
            assertTrue("$widget: yükseklik kutusu yok", halfHeight > 0f)
        }
    }

    @Test
    fun digitHitBoxesFollowTheFontScale() {
        // Hız ve dijital devir rakamları `fontScalePercent` ile tam büyür, vites
        // rozeti %35'i kadar. İsabet kutusu çizilen boyutu izlemezse 150% yazı
        // ölçeğinde rakamın görünen kenarına dokunmak bileşeni tutmazdı.
        val cases = listOf(
            CustomGaugeWidget.SPEED to 1.20f,
            CustomGaugeWidget.RPM_DIGITAL to 1.20f,
            CustomGaugeWidget.GEAR to 1.10f
        )
        for ((widget, factor) in cases) {
            val (halfWidth, _) = CustomGaugeConfig.freeformHalfExtent(widget)
            val cfg = config(
                widgets = listOf(widget),
                layouts = listOf(CustomWidgetLayout(widget, xPercent = 50, yPercent = 50))
            )
            // Kutunun `factor` katı uzaklık: %100'de dışarıda, %150'de içeride.
            val touchX = 50f + halfWidth * factor * cfg.widgetLayouts.first().scalePercent / 100f
            assertNull(
                "$widget: %100 ölçekte kutu dışına dokunuş bileşeni tutmamalı",
                cfg.nearestFreeformWidget(touchX, 50f, aspect)
            )
            assertEquals(
                "$widget: %150 ölçekte kutu büyümeli",
                widget,
                cfg.copy(fontScalePercent = 150).nearestFreeformWidget(touchX, 50f, aspect)
            )
        }
        // Rakam olmayan bileşenler yazı ölçeğinden etkilenmez.
        val (fuelWidth, _) = CustomGaugeConfig.freeformHalfExtent(CustomGaugeWidget.FUEL)
        val fuel = config(
            widgets = listOf(CustomGaugeWidget.FUEL),
            layouts = listOf(CustomWidgetLayout(CustomGaugeWidget.FUEL, xPercent = 50, yPercent = 50))
        )
        val fuelTouch = 50f + fuelWidth * 1.2f
        assertNull(fuel.copy(fontScalePercent = 150).nearestFreeformWidget(fuelTouch, 50f, aspect))
    }

    @Test
    fun hiddenCoreReadoutsFollowTheSelectedWidgets() {
        // `config()` varsayılanı hız, vites, devir ve yakıt seçer; LED şeridi yoktur.
        val all = config()
        assertEquals(listOf(CustomGaugeWidget.SHIFT_LEDS), all.hiddenCoreReadouts)

        val withoutGear = config(
            widgets = listOf(
                CustomGaugeWidget.SPEED,
                CustomGaugeWidget.RPM_DIGITAL,
                CustomGaugeWidget.SHIFT_LEDS,
                CustomGaugeWidget.FUEL
            )
        )
        assertEquals(listOf(CustomGaugeWidget.GEAR), withoutGear.hiddenCoreReadouts)

        val empty = config(widgets = emptyList())
        assertEquals(CustomGaugeConfig.CORE_WIDGETS, empty.hiddenCoreReadouts)
    }

    @Test
    fun defaultGridOnlyPlacesSelectedWidgets() {
        val layouts = CustomGaugeConfig.defaultWidgetLayouts(
            CustomGaugeForm.ARC_RIGHT,
            listOf(CustomGaugeWidget.SPEED, CustomGaugeWidget.GEAR)
        )
        assertNotNull(layouts.firstOrNull { it.widget == CustomGaugeWidget.SPEED })
        assertNotNull(layouts.firstOrNull { it.widget == CustomGaugeWidget.GEAR })
        // Seçili olmayan çekirdek bileşen ızgaraya eklenmez.
        assertNull(layouts.firstOrNull { it.widget == CustomGaugeWidget.RPM_DIGITAL })
    }

    @Test
    fun bodyOffCoreReadoutsClearTheDock() {
        // Dock üst kenarı gövde açıkken %70..%72,8 aralığında kalır; gövde
        // kapalıyken çekirdek rakamlar bu bandın üstünde bitmeli. BAR
        // formlarında vites varsayılanı y=%64 + yükseklik %10 = %74, yani
        // panelin altında kalıyordu.
        val core = CustomGaugeConfig.CORE_WIDGETS
        for (form in CustomGaugeForm.entries) {
            for (dockTop in listOf(70f, 72.8f)) {
                val layouts = CustomGaugeConfig
                    .coreReadoutLayouts(form, core, dockTopPercent = dockTop)
                    .associateBy { it.widget }
                for (widget in core) {
                    val layout = layouts.getValue(widget)
                    val (_, halfHeight) = CustomGaugeConfig.freeformHalfExtent(widget)
                    val bottom = layout.yPercent + halfHeight * layout.scalePercent / 100f
                    assertTrue(
                        "${form.name}/$widget: taban $bottom, dock $dockTop",
                        bottom <= dockTop
                    )
                    assertTrue("${form.name}/$widget: Y taştı", layout.yPercent in 0..100)
                }
            }
        }
    }

    @Test
    fun coreReadoutsKeepTheirDefaultPlaceWithoutADock() {
        val form = CustomGaugeForm.BAR_BOTTOM
        val core = CustomGaugeConfig.CORE_WIDGETS
        assertEquals(
            CustomGaugeConfig.defaultWidgetLayouts(form, core),
            CustomGaugeConfig.coreReadoutLayouts(form, core, dockTopPercent = 100f)
        )
    }

    @Test
    fun slowDragsStillProduceWholePercentSteps() {
        // 0,25%'lik sekiz olay toplam 2% etmeli: eski `roundToInt()` her olayı
        // sıfıra yuvarlıyor, parmak kayarken bileşen hiç kımıldamıyordu.
        var remainder = 0f
        var total = 0
        repeat(8) {
            val step = CustomGaugeConfig.freeformDragStep(0.25f, remainder)
            remainder = step.remainder
            total += step.wholePercent
        }
        assertEquals(2, total)

        remainder = 0f
        total = 0
        repeat(8) {
            val step = CustomGaugeConfig.freeformDragStep(-0.25f, remainder)
            remainder = step.remainder
            total += step.wholePercent
        }
        assertEquals(-2, total)
    }

    @Test
    fun fastDragKeepsTheNearestWholeStep() {
        // Hızlı sürüklemede eski yuvarlama hissi korunur; artık negatif olarak
        // taşınır, böylece toplam hareket yine tam 7,6 olur.
        val step = CustomGaugeConfig.freeformDragStep(7.6f, 0f)
        assertEquals(8, step.wholePercent)
        assertEquals(7.6f, step.wholePercent + step.remainder, 0.0001f)
        // Art arda gelen artıklar toplamı da bozmaz.
        val next = CustomGaugeConfig.freeformDragStep(0f, step.remainder)
        assertEquals(0, next.wholePercent)
        assertEquals(7.6f, step.wholePercent + next.wholePercent + next.remainder, 0.0001f)
    }
}
