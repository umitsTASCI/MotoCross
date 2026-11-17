package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeForm
import com.oemcluster.pro.catalog.GaugeAxis
import com.oemcluster.pro.catalog.GaugeCapabilities
import com.oemcluster.pro.catalog.GaugeFormFamily
import com.oemcluster.pro.catalog.renderFamily
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GaugeCapabilities] tablosunun renderer ile uyuştuğunu kanıtlar.
 *
 * Tablo "hangi ayar hangi formda çiziliyor" sorusunun tek cevabı olduğu için, elle
 * yazılmış bir varsayım olarak kalamaz. Test `CustomGaugeRenderer.kt` metnini okur,
 * fonksiyon/özellik gövdelerinden bir çağrı grafiği kurar ve her eksenin her formdan
 * erişilebilir olup olmadığını hesaplar.
 *
 * Neden kaynak metni: eksen okumaları `private` uzantı özelliklerinin (ör. `ink`,
 * `engine`, `tickScaleFactor`) içinde oluyor; çalışma zamanında yansımayla görünmezler.
 * Kaynak, sözleşmenin gerçekten uygulandığı yerdir.
 */
class GaugeCapabilityMatrixTest {

    private val axisTokens = mapOf(
        GaugeAxis.TICK_COLOR to "tickColorHex",
        GaugeAxis.NEEDLE_COLOR to "needleColorHex",
        GaugeAxis.PEAK_MARKER_COLOR to "peakMarkerColorHex",
        GaugeAxis.TICK_SCALE to "tickScalePercent",
        GaugeAxis.SCALE_RADIUS to "scaleNumberRadiusPercent",
        GaugeAxis.NEEDLE_LENGTH to "needleLengthPercent",
        GaugeAxis.CAP_SIZE to "capSizePercent",
        GaugeAxis.DIAL_SWEEP to "dialSweepDeg",
        GaugeAxis.DIAL_ROTATION to "dialRotationDeg",
        GaugeAxis.DIAL_DIRECTION to "dialDirection",
        GaugeAxis.DIAL_RADIUS to "dialRadiusPercent",
        GaugeAxis.DIAL_START_ANGLE to "dialStartAngleDeg",
        GaugeAxis.NEEDLE_CAP to "needleCap"
    )

    /** Aile → renderer'daki gövde fonksiyonu ve temsilci form. */
    private val families = mapOf(
        GaugeFormFamily.ARC to ("drawCustomArc" to CustomGaugeForm.ARC_RIGHT),
        GaugeFormFamily.BAR to ("drawCustomBar" to CustomGaugeForm.BAR_TOP),
        GaugeFormFamily.VERTICAL to ("drawCustomVertical" to CustomGaugeForm.VERTICAL_LEFT),
        GaugeFormFamily.DUAL_VERTICAL to ("drawCustomDualVertical" to CustomGaugeForm.DUAL_VERTICAL),
        GaugeFormFamily.RING to ("drawCustomRing" to CustomGaugeForm.RING_RIGHT),
        GaugeFormFamily.STAIRCASE to ("drawCustomStaircase" to CustomGaugeForm.STAIRCASE),
        GaugeFormFamily.SPLIT_COLUMNS to ("drawCustomSplitColumns" to CustomGaugeForm.SPLIT_COLUMNS),
        GaugeFormFamily.DOT_MATRIX to ("drawCustomDotMatrix" to CustomGaugeForm.DOT_MATRIX)
    )

    private data class Unit(val name: String, val detailReceiver: Boolean, val body: String)

    @Test
    fun rendererSourceIsReachable() {
        assertNotNull("renderer kaynağı bulunamadı", rendererSource())
    }

    @Test
    fun everyFormVariantMapsToItsOwnFamily() {
        val byFamily = CustomGaugeForm.entries.groupBy { it.renderFamily }
        assertEquals(8, byFamily.size)
        assertEquals(
            listOf(2, 2, 2, 1, 2, 1, 1, 1),
            byFamily.toSortedMap(compareBy { it.ordinal }).values.map { it.size }
        )
    }

    @Test
    fun blindTableMatchesTheRendererCallGraph() {
        val units = parseUnits(rendererSource()!!)
        assertTrue("renderer ayrıştırılamadı", units.size > 50)

        val names = units.map { it.name }.toSet()
        val bodies = units.groupBy { it.name }
            .mapValues { (_, list) -> list.joinToString("\n") { it.body } }
        val detailUnits = units.filter { it.detailReceiver }.map { it.name }.toSet()

        val calls = units.groupBy { it.name }.mapValues { (name, list) ->
            val found = mutableSetOf<String>()
            for (u in list) {
                Regex("""\b(\w+)\s*\(""").findAll(u.body).forEach {
                    if (it.groupValues[1] in names && it.groupValues[1] != name) found += it.groupValues[1]
                }
                Regex("""\b(?:detail|cfg\.detail)\.(\w+)\b""").findAll(u.body).forEach {
                    if (it.groupValues[1] in names) found += it.groupValues[1]
                }
            }
            found
        }

        fun reach(root: String): Set<String> {
            val seen = mutableSetOf<String>()
            val stack = ArrayDeque(listOf(root))
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                if (!seen.add(current)) continue
                stack.addAll(calls[current].orEmpty())
            }
            return seen
        }

        val readers = axisTokens.mapValues { (_, token) ->
            units.filter { unit ->
                if (unit.detailReceiver) Regex("""\b$token\b""").containsMatchIn(unit.body)
                else Regex("""\b(?:detail|cfg|config|cfgIn|d|detailIn)\.$token\b""").containsMatchIn(unit.body)
            }.map { it.name }.toSet()
        }

        val formReach = families.mapValues { (_, spec) -> reach(spec.first) }
        for ((family, spec) in families) {
            assertTrue(
                "renderer'da ${spec.first} yok — form yeniden adlandırıldı mı?",
                names.contains(spec.first)
            )
        }
        val unionForms = formReach.values.flatten().toSet()
        val shared = reach("drawCustomGauge") - unionForms

        val mismatches = mutableListOf<String>()
        for (axis in GaugeAxis.entries) {
            val token = axisTokens.getValue(axis)
            val formula = readers.getValue(axis)
            assertTrue("$token hiçbir yerde okunmuyor — eksen tamamen ölü", formula.isNotEmpty())

            for ((family, spec) in families) {
                val drawn = formula.any { it in formReach.getValue(family) || it in shared }
                val declared = GaugeCapabilities.applies(spec.second, axis)
                if (drawn != declared) {
                    mismatches += "$token/${family.name}: renderer=${if (drawn) "çiziyor" else "çizmiyor"}, " +
                        "tablo=${if (declared) "geçerli" else "etkisiz"}"
                }
            }
        }

        assertEquals(
            "GaugeCapabilities tablosu renderer ile uyuşmuyor:\n" + mismatches.joinToString("\n"),
            emptyList<String>(),
            mismatches
        )
    }

    @Test
    fun blindAxesHelperAgreesWithTheTable() {
        for (form in CustomGaugeForm.entries) {
            val blind = GaugeCapabilities.blindAxes(form)
            assertEquals(
                form.name,
                GaugeAxis.entries.filter { !GaugeCapabilities.applies(form, it) },
                blind
            )
        }
        // Referans formlar: yay ve halka, yedi eksenin tamamını çizer.
        assertEquals(emptyList<GaugeAxis>(), GaugeCapabilities.blindAxes(CustomGaugeForm.ARC_RIGHT))
        assertEquals(emptyList<GaugeAxis>(), GaugeCapabilities.blindAxes(CustomGaugeForm.RING_LEFT))
    }

    @Test
    fun everyAxisIsDrawnByAtLeastOneForm() {
        for (axis in GaugeAxis.entries) {
            val blind = GaugeCapabilities.blindFor(axis)
            assertTrue("${axis.name} hiçbir formda çizilmiyor", blind.size < families.size)
        }
    }

    // --- kaynak çözümleme -----------------------------------------------------

    private fun rendererSource(): String? {
        val relative = "src/main/java/com/oemcluster/pro/renderer/CustomGaugeRenderer.kt"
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

    private fun parseUnits(source: String): List<Unit> {
        val lines = source.replace("\r", "").split("\n")
        val head = Regex(
            """^\s*(?:private |internal |public )?""" +
                """(?:fun (?:([\w.]+)\.)?(\w+)\(|val (CustomGaugeDetail)\.(\w+))"""
        )
        val starts = mutableListOf<Triple<Int, String, Boolean>>()
        for ((index, line) in lines.withIndex()) {
            val match = head.find(line) ?: continue
            if (!match.range.first.let { line.substring(0, it).isBlank() }) continue
            val groups = match.groupValues
            if (groups[2].isNotEmpty()) {
                starts += Triple(index, groups[2], groups[1] == "CustomGaugeDetail")
            } else {
                starts += Triple(index, groups[4], groups[3] == "CustomGaugeDetail")
            }
        }
        return starts.mapIndexed { i, (start, name, detailReceiver) ->
            val end = if (i + 1 < starts.size) starts[i + 1].first else lines.size
            Unit(name, detailReceiver, lines.subList(start, end).joinToString("\n"))
        }
    }
}
