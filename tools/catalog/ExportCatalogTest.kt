package com.oemcluster.pro

import com.oemcluster.pro.catalog.CustomGaugeCatalog
import com.oemcluster.pro.catalog.CustomGaugeConfig
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.DisplayType
import com.oemcluster.pro.catalog.FidelityMeasurements
import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.GaugeGeometryType
import com.oemcluster.pro.catalog.OemGaugeCatalog
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T02 — one-shot, build-time catalog export.
 *
 * OEM specs come from the v6.0.1 tag. The 96 studio designs come from
 * `umitsTASCI/v6-studio-expand` (85ebc6f), whose base is the same v6.0.1
 * commit (ed8a3ec). Both refs are recorded in manifest.json; neither side is
 * silently substituted for the other.
 *
 * Run from a detached worktree of `umitsTASCI/v6-studio-expand` after copying
 * the v6.0.1 OemGaugeCatalog.kt into place:
 *
 *   V7_CATALOG_OUT=<v7-checkout>/data/catalog \
 *   ./gradlew :app:testDebugUnitTest --tests com.oemcluster.pro.V7CatalogExportTest
 */
class V7CatalogExportTest {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    @Test
    fun `export 307 oem and 96 custom designs with source manifest`() {
        val oem = OemGaugeCatalog.allModels.sortedBy { it.modelNumber }
        val custom = CustomGaugeCatalog.builtInGauges

        assertEquals("OEM source count", 307, oem.size)
        assertEquals("custom source count", 96, custom.size)
        assertEquals(
            "OEM model numbers must be the stable 1..307 set",
            (1..307).toList(),
            oem.map { it.modelNumber }
        )
        assertEquals("OEM skin IDs must be unique", 307, oem.map { it.skinId }.toSet().size)
        assertEquals("custom IDs must be unique", 96, custom.map { it.id }.toSet().size)

        val entries = buildJsonArray {
            oem.forEach { spec ->
                add(
                    buildJsonObject {
                        put("id", oemId(spec))
                        put("kind", "oem")
                        put("brand", spec.brand)
                        put("model", spec.modelName)
                        put("year", spec.generationYears)
                        put("family", oemFamily(spec))
                        put("geometry", oemGeometry(spec.fidelityMeasurements))
                        put(
                            "spec",
                            json.encodeToJsonElement(
                                DeclarativeGaugeSpec.serializer(),
                                spec
                            )
                        )
                    }
                )
            }
            custom.forEach { config ->
                add(
                    buildJsonObject {
                        put("id", customId(config))
                        put("kind", "custom")
                        put("brand", "CUSTOM")
                        put("model", config.name)
                        put("year", "HAZIR CUSTOM")
                        put("family", "custom")
                        put("geometry", customGeometry(config))
                        put(
                            "spec",
                            json.encodeToJsonElement(CustomGaugeConfig.serializer(), config)
                        )
                    }
                )
            }
        }

        val ids = entries.map {
            (it as JsonObject).getValue("id").toString().trim('"')
        }
        val duplicateIds = ids.groupingBy { it }.eachCount().filter { it.value > 1 }
        assertTrue("duplicate catalog IDs: $duplicateIds", duplicateIds.isEmpty())
        assertEquals("total catalog entries", 403, ids.size)

        entries.forEach { element ->
            val entry = element as JsonObject
            listOf("id", "kind", "brand", "model", "year", "family", "geometry", "spec")
                .forEach { field ->
                    assertTrue("entry missing $field: $entry", entry.containsKey(field))
                    assertTrue("entry has null $field: $entry", entry[field] != JsonNull)
                }
            val family = entry.getValue("family").toString().trim('"')
            assertTrue(
                "unknown family $family in $entry",
                family in setOf(
                    "tft_bar", "tft_ring", "tft_horizontal",
                    "analog", "analog_hybrid", "lcd", "retro", "custom"
                )
            )
        }

        val catalog = buildJsonObject {
            put("schemaVersion", 1)
            put("entries", entries)
        }
        val catalogText = json.encodeToString(JsonObject.serializer(), catalog)

        val repoRoot = repoRoot()
        val oemRef = System.getenv("V7_OEM_REF") ?: "v6.0.1"
        val customRef = System.getenv("V7_CUSTOM_REF") ?: "umitsTASCI/v6-studio-expand"
        val oemFile = sourceFile(repoRoot, oemRef, OEM_FILE)
        val customFiles = buildJsonArray {
            add(sourceFile(repoRoot, customRef, CUSTOM_FILE))
            add(sourceFile(repoRoot, customRef, CUSTOM_DETAIL_FILE))
            add(sourceFile(repoRoot, customRef, CUSTOM_OVERRIDE_FILE))
        }

        val manifest = buildJsonObject {
            put("schemaVersion", 1)
            put("generatedAt", Instant.now().toString())
            put("catalog", "v7-catalog.json")
            put("catalogSha256", sha256(catalogText.toByteArray(Charsets.UTF_8)))
            put("source", buildJsonObject {
                put("oem", buildJsonObject {
                    put("ref", oemRef)
                    put("commit", resolveCommit(repoRoot, oemRef))
                    put("files", buildJsonArray { add(oemFile) })
                })
                put("custom", buildJsonObject {
                    put("ref", customRef)
                    put("commit", resolveCommit(repoRoot, customRef))
                    put("files", customFiles)
                })
            })
            put("counts", buildJsonObject {
                put("oem", 307)
                put("custom", 96)
                put("total", 403)
            })
            put("idRule", buildJsonObject {
                put("oem", "oem.<brand>.<model>.<year>.<variant>")
                put("custom", "custom.<slug>")
            })
            put("idsUnique", true)
        }

        val outDir = File(
            System.getenv("V7_CATALOG_OUT")
                ?: "C:/Users/hp/MotoCross-v7/data/catalog"
        )
        check(outDir.mkdirs() || outDir.isDirectory) { "cannot create $outDir" }
        File(outDir, "v7-catalog.json").writeText(catalogText, Charsets.UTF_8)
        File(outDir, "manifest.json").writeText(
            json.encodeToString(JsonObject.serializer(), manifest),
            Charsets.UTF_8
        )

        println("T02_CATALOG_COUNTS oem=307 custom=96 total=403")
        println("T02_CATALOG_IDS unique=true")
        println("T02_CATALOG_OUT ${outDir.absolutePath}")
        println("T02_SOURCE oem=$oemRef custom=$customRef")
    }

    private fun oemId(spec: DeclarativeGaugeSpec): String =
        listOf(
            "oem",
            slug(spec.brand),
            slug(spec.modelName),
            slug(spec.generationYears),
            slug(spec.skinId)
        ).joinToString(".")

    private fun customId(config: CustomGaugeConfig): String =
        "custom.${slug(config.id)}"

    private fun oemFamily(spec: DeclarativeGaugeSpec): String {
        if (spec.displayCategory == GaugeDisplayCategory.RETRO_CLASSIC) return "retro"
        if (spec.displayCategory == GaugeDisplayCategory.CUSTOM) return "custom"
        return when (spec.geometryType) {
            GaugeGeometryType.BOOMERANG_BAR_TFT,
            GaugeGeometryType.CURVED_SWEEP_BAR_TFT,
            GaugeGeometryType.SYMMETRIC_PINCER_BAR_TFT -> "tft_bar"
            GaugeGeometryType.CIRCULAR_RING_TFT,
            GaugeGeometryType.SINGLE_PUCK_ROUND_TFT_LCD -> "tft_ring"
            GaugeGeometryType.SHARP_HORIZONTAL_EVO_TFT,
            GaugeGeometryType.PANORAMIC_SPLIT_TFT,
            GaugeGeometryType.RALLY_TOWER_VERTICAL_TFT -> "tft_horizontal"
            GaugeGeometryType.CENTRAL_ANALOG_HYBRID_LCD,
            GaugeGeometryType.FIVE_DIAL_HAYABUSA_HYBRID -> "analog_hybrid"
            GaugeGeometryType.DUAL_CLASSIC_ANALOG -> "analog"
            GaugeGeometryType.F1_DIGITAL_ARC_BAR -> "lcd"
        }
    }

    private fun oemGeometry(measurements: FidelityMeasurements): JsonObject {
        val width = measurements.displayResolutionWidth.takeIf { it > 0 }
        val height = measurements.displayResolutionHeight.takeIf { it > 0 }
        val aspectRatio = measurements.canvasAspectRatio.takeIf { it > 0f }
        val form = when (measurements.displayType) {
            DisplayType.TFT, DisplayType.OLED -> "tft"
            DisplayType.NEGATIVE_LCD, DisplayType.POSITIVE_LCD -> "lcd"
            DisplayType.ANALOG -> "dial"
        }
        val source = when {
            width != null && height != null && aspectRatio != null -> "catalog"
            width != null || height != null || aspectRatio != null -> "partial"
            else -> "unmeasured"
        }
        return buildJsonObject {
            put("form", form)
            if (width != null) put("width", width) else put("width", JsonNull)
            if (height != null) put("height", height) else put("height", JsonNull)
            if (aspectRatio != null) put("aspectRatio", aspectRatio) else put("aspectRatio", JsonNull)
            put("source", source)
        }
    }

    private fun customGeometry(config: CustomGaugeConfig): JsonObject =
        buildJsonObject {
            put("form", config.form.name.lowercase(Locale.US))
            put("width", JsonNull)
            put("height", JsonNull)
            put("aspectRatio", JsonNull)
            put("source", "custom-form")
        }

    private fun repoRoot(): File {
        var current: File = File(".").absoluteFile
        while (!File(current, ".git").exists()) {
            current = current.parentFile ?: error("no .git found from ${File(".").absolutePath}")
        }
        return current
    }

    private fun sourceFile(
        repoRoot: File,
        ref: String,
        path: String
    ): JsonObject {
        val bytes = git(repoRoot, "show", "$ref:$path")
        return buildJsonObject {
            put("path", path)
            put("sha256", sha256(bytes))
            put("bytes", bytes.size)
        }
    }

    private fun resolveCommit(repoRoot: File, ref: String): String =
        git(repoRoot, "rev-parse", "$ref^{commit}").toString(Charsets.UTF_8).trim()

    private fun git(repoRoot: File, vararg args: String): ByteArray {
        val process = ProcessBuilder(
            listOf("git", "-C", repoRoot.absolutePath) + args
        ).redirectErrorStream(true).start()
        val output = process.inputStream.readBytes()
        val exit = process.waitFor()
        check(exit == 0) {
            "git ${args.joinToString(" ")} failed ($exit): ${output.toString(Charsets.UTF_8)}"
        }
        return output
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun slug(value: String): String {
        val normalized = value.lowercase(Locale.US)
            .replace('ı', 'i')
            .replace('İ', 'i')
            .replace('ş', 's')
            .replace('Ş', 's')
            .replace('ğ', 'g')
            .replace('Ğ', 'g')
            .replace('ü', 'u')
            .replace('Ü', 'u')
            .replace('ö', 'o')
            .replace('Ö', 'o')
            .replace('ç', 'c')
            .replace('Ç', 'c')
        return normalized
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "x" }
    }

    private companion object {
        const val OEM_FILE =
            "app/src/main/java/com/oemcluster/pro/catalog/OemGaugeCatalog.kt"
        const val CUSTOM_FILE =
            "app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeCatalog.kt"
        const val CUSTOM_DETAIL_FILE =
            "app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeDetail.kt"
        const val CUSTOM_OVERRIDE_FILE =
            "app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeWidgetOverride.kt"
    }
}
