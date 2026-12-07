package com.oemcluster.pro.fidelity

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.system.exitProcess

// ============================================================================
// Data Models (matching docs/refs/<model>/manifest.json & measurements.json)
// ============================================================================

@Serializable
data class FidelityManifest(
    val modelId: String,
    val catalogIndex: Int,
    val sources: List<FidelitySource>,
    val measurementsFile: String,
    val verifiedAt: String,
    val verifiedBy: String
)

@Serializable
data class FidelitySource(
    val url: String,
    val type: String,           // OWNER_MANUAL, SERVICE_MANUAL, PRESS_PHOTO, TEARDOWN, OEM_PRESS_KIT
    val publisher: String,
    val dateAccessed: String,   // ISO-8601
    val proves: List<String>,
    val licenseNote: String
)

@Serializable
data class FidelityMeasurements(
    val modelId: String,
    val referenceResolution: List<Int>,
    val canvasAspectRatio: Double,
    val dial: DialMeasurements,
    val ticks: TickMeasurements,
    val needle: NeedleMeasurements,
    val track: TrackMeasurements,
    val shiftLeds: ShiftLedMeasurements,
    val display: DisplayMeasurements,
    val animation: AnimationMeasurements,
    val digitalReadouts: DigitalReadoutMeasurements
)

@Serializable
data class DialMeasurements(
    val startAngleDeg: Int,
    val sweepDeg: Int,
    val rotationDeg: Int,
    val direction: String,
    val radiusPercent: Int,
    val centerXPercent: Int,
    val centerYPercent: Int
)

@Serializable
data class TickMeasurements(
    val majorCount: Int,
    val minorPerMajor: Int,
    val majorLengthRatio: Double,
    val minorLengthRatio: Double,
    val majorWidthDp: Double,
    val minorWidthDp: Double,
    val labelStepRpm: Int,
    val labelRadiusPercent: Int,
    val labelFontFamily: String,
    val labelFontWeight: Int,
    val labelFontSizeSp: Double,
    val labelColorDay: Long,
    val labelColorNight: Long
)

@Serializable
data class NeedleMeasurements(
    val pivotRadiusPercent: Int,
    val lengthPercent: Int,
    val widthBaseDp: Double,
    val widthTipDp: Double,
    val counterweightLengthPercent: Int,
    val counterweightWidthDp: Double,
    val colorDay: Long,
    val colorNight: Long,
    val capType: String,
    val capSizePercent: Int,
    val capColorDay: Long,
    val capColorNight: Long
)

@Serializable
data class TrackMeasurements(
    val innerRadiusPercent: Int,
    val outerRadiusPercent: Int,
    val colorDay: Long,
    val colorNight: Long,
    val emptyColorDay: Long,
    val emptyColorNight: Long,
    val redlineStartPercent: Double,
    val redlineColorDay: Long,
    val redlineColorNight: Long,
    val redlineStyle: String
)

@Serializable
data class ShiftLedMeasurements(
    val count: Int,
    val positions: List<Double>,
    val shape: String,
    val sizeDp: Double,
    val gapDp: Double,
    val colors: List<Long>,
    val animation: String
)

@Serializable
data class DisplayMeasurements(
    val type: String,
    val resolutionWidth: Int,
    val resolutionHeight: Int,
    val bezelType: String,
    val bezelColorDay: Long,
    val bezelColorNight: Long,
    val bezelWidthDp: Double
)

@Serializable
data class AnimationMeasurements(
    val needleSpringHz: Double,
    val needleDampingRatio: Double,
    val needleOvershootPercent: Double,
    val bootSweepDurationMs: Int,
    val peakHoldDurationMs: Int,
    val shiftLightFlashHz: Double
)

@Serializable
data class DigitalReadoutMeasurements(
    val speedFontFamily: String,
    val speedFontSizeSp: Double,
    val speedFontWeight: Int,
    val speedXPercent: Double,
    val speedYPercent: Double,
    val gearFontFamily: String,
    val gearFontSizeSp: Double,
    val gearXPercent: Double,
    val gearYPercent: Double,
    val rpmDigitalFontFamily: String,
    val rpmDigitalFontSizeSp: Double,
    val rpmDigitalXPercent: Double,
    val rpmDigitalYPercent: Double
)

// ============================================================================
// Validation Result
// ============================================================================

data class ValidationResult(
    val modelId: String,
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>,
    val sourceCount: Int,
    val hasMeasurements: Boolean
) {
    fun print() {
        val status = if (isValid) "✅ PASS" else "❌ FAIL"
        println("$status $modelId (sources: $sourceCount, measurements: ${if (hasMeasurements) "yes" else "no"})")
        errors.forEach { println("  ERROR: $it") }
        warnings.forEach { println("  WARN:  $it") }
    }
}

// ============================================================================
// Validator
// ============================================================================

class FidelityValidator {

    private val json = Json {
        ignoreUnknownKeys = true
        allowStructuredMapKeys = true
    }

    fun validateModel(modelDir: File): ValidationResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        // 1. Check manifest.json exists
        val manifestFile = File(modelDir, "manifest.json")
        if (!manifestFile.exists()) {
            return ValidationResult(modelDir.name, false, listOf("manifest.json not found"), emptyList(), 0, false)
        }

        // 2. Parse manifest
        val manifest: FidelityManifest
        try {
            manifest = json.decodeFromString(FidelityManifest.serializer(), manifestFile.readText())
        } catch (e: Exception) {
            return ValidationResult(modelDir.name, false, listOf("Failed to parse manifest.json: ${e.message}"), emptyList(), 0, false)
        }

        // 3. Validate sources
        if (manifest.sources.size < 2) {
            errors.add("Insufficient sources: ${manifest.sources.size} (minimum 2 required for VERIFIED)")
        }
        for ((i, source) in manifest.sources.withIndex()) {
            if (source.url.isBlank()) errors.add("Source $i: missing URL")
            if (source.type.isBlank()) errors.add("Source $i: missing type")
            if (source.publisher.isBlank()) errors.add("Source $i: missing publisher")
            if (source.proves.isEmpty()) warnings.add("Source $i: empty 'proves' list")
            if (source.licenseNote.isBlank()) warnings.add("Source $i: missing license note")
            // Validate date format
            try { LocalDate.parse(source.dateAccessed, DateTimeFormatter.ISO_LOCAL_DATE) }
            catch (_: Exception) { errors.add("Source $i: invalid dateAccessed format (expected ISO-8601)") }
        }

        // 4. Check measurements.json exists
        val measurementsFile = File(modelDir, manifest.measurementsFile)
        var hasMeasurements = false
        if (!measurementsFile.exists()) {
            errors.add("Measurements file not found: ${manifest.measurementsFile}")
        } else {
            hasMeasurements = true
            // 5. Parse and validate measurements
            try {
                val measurements = json.decodeFromString(FidelityMeasurements.serializer(), measurementsFile.readText())
                validateMeasurements(measurements, errors, warnings)
            } catch (e: Exception) {
                errors.add("Failed to parse measurements.json: ${e.message}")
            }
        }

        // 6. Cross-check modelId consistency
        if (manifest.modelId != modelDir.name) {
            warnings.add("modelId in manifest (${manifest.modelId}) differs from directory name (${modelDir.name})")
        }

        return ValidationResult(
            modelId = modelDir.name,
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            sourceCount = manifest.sources.size,
            hasMeasurements = hasMeasurements
        )
    }

    private fun validateMeasurements(m: FidelityMeasurements, errors: MutableList<String>, warnings: MutableList<String>) {
        // Reference resolution
        if (m.referenceResolution.size != 2) errors.add("referenceResolution must have 2 elements")
        else {
            if (m.referenceResolution[0] <= 0) errors.add("referenceResolution width must be > 0")
            if (m.referenceResolution[1] <= 0) errors.add("referenceResolution height must be > 0")
        }

        // Canvas aspect ratio
        if (m.canvasAspectRatio <= 0.0) warnings.add("canvasAspectRatio not set (0 = auto)")

        // Dial measurements
        if (m.dial.sweepDeg < 0 || m.dial.sweepDeg > 360) errors.add("dial.sweepDeg must be 0-360")
        if (m.dial.radiusPercent < 0 || m.dial.radiusPercent > 100) errors.add("dial.radiusPercent must be 0-100")
        if (m.dial.direction !in listOf("CLOCKWISE", "COUNTER_CLOCKWISE")) errors.add("dial.direction must be CLOCKWISE or COUNTER_CLOCKWISE")

        // Ticks
        if (m.ticks.majorCount < 0) errors.add("ticks.majorCount must be >= 0")
        if (m.ticks.minorPerMajor < 0) errors.add("ticks.minorPerMajor must be >= 0")
        if (m.ticks.labelStepRpm < 0) errors.add("ticks.labelStepRpm must be >= 0")

        // Needle
        if (m.needle.lengthPercent < 0 || m.needle.lengthPercent > 150) errors.add("needle.lengthPercent must be 0-150")
        if (m.needle.capType !in listOf("NONE", "DOT", "RING", "CROSS", "HEX")) errors.add("needle.capType invalid")

        // Track
        if (m.track.innerRadiusPercent < 0 || m.track.innerRadiusPercent > 100) errors.add("track.innerRadiusPercent must be 0-100")
        if (m.track.outerRadiusPercent < 0 || m.track.outerRadiusPercent > 100) errors.add("track.outerRadiusPercent must be 0-100")
        if (m.track.redlineStartPercent < 0.0 || m.track.redlineStartPercent > 1.0) errors.add("track.redlineStartPercent must be 0.0-1.0")
        if (m.track.redlineStyle !in listOf("SOLID", "ZEBRA", "GLOW", "DASHED")) errors.add("track.redlineStyle invalid")

        // Shift LEDs
        if (m.shiftLeds.count < 0) errors.add("shiftLeds.count must be >= 0")
        if (m.shiftLeds.count > 0) {
            if (m.shiftLeds.positions.size != m.shiftLeds.count) warnings.add("shiftLeds.positions size (${m.shiftLeds.positions.size}) != count (${m.shiftLeds.count})")
            if (m.shiftLeds.colors.size != m.shiftLeds.count) warnings.add("shiftLeds.colors size (${m.shiftLeds.colors.size}) != count (${m.shiftLeds.count})")
            for (pos in m.shiftLeds.positions) {
                if (pos < 0.0 || pos > 1.0) errors.add("shiftLeds position $pos must be 0.0-1.0")
            }
        }
        if (m.shiftLeds.shape !in listOf("BAR", "ROUND", "SQUARE", "CHEVRON", "DIAMOND")) errors.add("shiftLeds.shape invalid")
        if (m.shiftLeds.animation !in listOf("SEQUENTIAL", "CONVERGING", "FLASH_ALL", "EDGES_IN")) errors.add("shiftLeds.animation invalid")

        // Display
        if (m.display.type !in listOf("TFT", "NEGATIVE_LCD", "POSITIVE_LCD", "ANALOG", "OLED")) errors.add("display.type invalid")
        if (m.display.bezelType !in listOf("NONE", "THIN", "CHROME", "TICK_RING", "CORNER_BRACKETS")) errors.add("display.bezelType invalid")

        // Animation
        if (m.animation.needleSpringHz < 0) errors.add("animation.needleSpringHz must be >= 0")
        if (m.animation.needleDampingRatio < 0) errors.add("animation.needleDampingRatio must be >= 0")
        if (m.animation.bootSweepDurationMs < 0) errors.add("animation.bootSweepDurationMs must be >= 0")
        if (m.animation.peakHoldDurationMs < 0) errors.add("animation.peakHoldDurationMs must be >= 0")

        // Digital readouts
        if (m.digitalReadouts.speedFontSizeSp < 0) errors.add("digitalReadouts.speedFontSizeSp must be >= 0")
        if (m.digitalReadouts.gearFontSizeSp < 0) errors.add("digitalReadouts.gearFontSizeSp must be >= 0")
        if (m.digitalReadouts.rpmDigitalFontSizeSp < 0) errors.add("digitalReadouts.rpmDigitalFontSizeSp must be >= 0")
    }
}

// ============================================================================
// Main Entry Point
// ============================================================================

fun main(args: Array<String>) {
    val refsDir = if (args.isNotEmpty()) File(args[0]) else File("docs/refs")
    val minSources = if (args.size >= 2) args[1].toIntOrNull() ?: 2 else 2

    if (!refsDir.exists() || !refsDir.isDirectory) {
        println("Usage: fidelity-validator <refs-dir> [min-sources=2]")
        println("Error: $refsDir does not exist or is not a directory")
        exitProcess(2)
    }

    val validator = FidelityValidator()
    val modelDirs = refsDir.listFiles { it.isDirectory() }?.sortedBy { it.name } ?: emptyArray()

    if (modelDirs.isEmpty()) {
        println("No model directories found in $refsDir")
        exitProcess(0)
    }

    println("FIDELITY VALIDATOR")
    println("Refs dir: ${refsDir.absolutePath}")
    println("Min sources for VERIFIED: $minSources")
    println("Models found: ${modelDirs.size}")
    println("".padEnd(60, '='))

    val results = modelDirs.map { validator.validateModel(it) }
    results.forEach { it.print() }

    println("".padEnd(60, '='))
    val passed = results.count { it.isValid }
    val failed = results.count { !it.isValid }
    val totalSources = results.sumOf { it.sourceCount }
    val withMeasurements = results.count { it.hasMeasurements }
    val verified = results.count { it.isValid && it.sourceCount >= minSources && it.hasMeasurements }

    println("SUMMARY:")
    println("  Total models:   ${results.size}")
    println("  Valid:          $passed")
    println("  Invalid:        $failed")
    println("  With measurements: $withMeasurements")
    println("  Total sources:  $totalSources")
    println("  VERIFIED (≥$minSources sources + measurements): $verified")

    // Exit code: 0 = all valid, 1 = some invalid, 2 = usage error
    if (failed > 0) exitProcess(1) else exitProcess(0)
}