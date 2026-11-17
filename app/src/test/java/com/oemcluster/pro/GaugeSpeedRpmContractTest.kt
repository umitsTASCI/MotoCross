package com.oemcluster.pro

import com.oemcluster.pro.catalog.GaugeGeometryType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Her tarzda hız ve RPM göstergesi" sözünün denetimi.
 *
 * 12 OEM geometrisi, kendi çizim gövdesinden bir çağrı grafiğiyle taranır; her
 * birinin **hız** (`speedValue`) ve **devir** (`rpmRatio` veya `mappedRpm`)
 * okumasına ulaşması gerekir. Tek seferlik bir göz taraması değil, yeni bir geometri
 * hız ya da devir çizmeden eklenirse derlemeyi durduran bir kapı.
 *
 * Neden kaynak metni: ölçümler `private` uzantı fonksiyonlarının içinde yapılıyor;
 * yansımayla görünmezler. Kaynak, sözleşmenin gerçekten uygulandığı yerdir.
 */
class GaugeSpeedRpmContractTest {

    /** `OemClusterCanvasRenderer` dağıtımındaki 12 giriş noktası. */
    private val entries = listOf(
        "drawBoomerangTft",
        "drawCurvedSweepTft",
        "drawCircularRingTft",
        "drawSharpHorizontalEvo",
        "drawSymmetricPincer",
        "drawCentralAnalogHybrid",
        "drawHayabusaFiveDial",
        "drawDualClassicAnalog",
        "drawSinglePuck",
        "drawF1DigitalArc",
        "drawRallyTower",
        "drawPanoramicSplit"
    )

    /** Analog ibre de `speedValue` okur; dijital çizici de. */
    private val speedToken = Regex("""\bspeedValue\b""")

    /** Devir ya ibre/yay konumu (`rpmRatio`) ya da rakam (`mappedRpm`) olarak çizilir. */
    private val rpmToken = Regex("""\b(?:rpmRatio|mappedRpm)\b""")

    private data class Unit(val name: String, val body: String)

    @Test
    fun rendererSourcesAreReachable() {
        assertNotNull("renderer klasörü bulunamadı", rendererFiles())
        assertTrue("renderer dosyası yok", rendererFiles()!!.isNotEmpty())
    }

    @Test
    fun dispatchCoversEveryCatalogGeometry() {
        val dispatch = rendererFiles()!!
            .first { it.name == "OemClusterCanvasRenderer.kt" }
            .readText()
        for (geometry in GaugeGeometryType.entries) {
            assertTrue(
                "${geometry.name} dağıtımda yok",
                dispatch.contains("GaugeGeometryType.${geometry.name}")
            )
        }
        assertEquals(
            "Katalogda 12 geometri, denetimde başka sayı",
            GaugeGeometryType.entries.size,
            entries.size
        )
    }

    @Test
    fun everyGeometryReachesSpeedAndRpm() {
        val units = rendererFiles()!!
            .flatMap { parseUnits(it.readText()) }
        assertTrue("renderer ayrıştırılamadı", units.size > 100)

        val names = units.map { it.name }.toSet()
        val bodies = units.groupBy { it.name }
            .mapValues { (_, list) -> list.joinToString("\n") { it.body } }
        val calls = units.groupBy { it.name }.mapValues { (name, list) ->
            val found = mutableSetOf<String>()
            for (unit in list) {
                Regex("""\b(\w+)\s*\(""").findAll(unit.body).forEach {
                    val callee = it.groupValues[1]
                    if (callee in names && callee != name) found += callee
                }
            }
            found
        }

        fun reachable(root: String): Set<String> {
            val seen = mutableSetOf<String>()
            val stack = ArrayDeque(listOf(root))
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                if (!seen.add(current)) continue
                stack.addAll(calls[current].orEmpty())
            }
            return seen
        }

        val failures = mutableListOf<String>()
        for (entry in entries) {
            if (entry !in names) {
                failures += "$entry: renderer'da yok — yeniden adlandırıldı mı?"
                continue
            }
            val reach = reachable(entry)
            if (reach.none { speedToken.containsMatchIn(bodies.getValue(it)) }) {
                failures += "$entry: hız okuması yok"
            }
            if (reach.none { rpmToken.containsMatchIn(bodies.getValue(it)) }) {
                failures += "$entry: devir okuması yok"
            }
        }

        assertEquals(
            "Her geometri hız ve devir çizmeli:\n" + failures.joinToString("\n"),
            emptyList<String>(),
            failures
        )
    }

    // --- kaynak çözümleme -----------------------------------------------------

    private fun rendererFiles(): List<File>? {
        val relative = "src/main/java/com/oemcluster/pro/renderer"
        val candidates = listOf(
            relative,
            "app/$relative",
            "../app/$relative",
            System.getProperty("user.dir")?.let { "$it/$relative" },
            System.getProperty("user.dir")?.let { "$it/app/$relative" }
        )
        return candidates.filterNotNull()
            .map { File(it) }
            .firstOrNull { it.isDirectory }
            ?.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".kt") }
            ?.sortedBy { it.name }
    }

    private fun parseUnits(source: String): List<Unit> {
        val lines = source.replace("\r", "").split("\n")
        val head = Regex(
            """^\s*(?:private |internal |public )?""" +
                """(?:fun (?:([\w.]+)\.)?(\w+)\()"""
        )
        val starts = mutableListOf<Pair<Int, String>>()
        for ((index, line) in lines.withIndex()) {
            val match = head.find(line) ?: continue
            if (!line.substring(0, match.range.first).isBlank()) continue
            val name = match.groupValues[2]
            if (name.isNotEmpty()) starts += index to name
        }
        return starts.mapIndexed { i, (start, name) ->
            val end = if (i + 1 < starts.size) starts[i + 1].first else lines.size
            Unit(name, lines.subList(start, end).joinToString("\n"))
        }
    }
}
