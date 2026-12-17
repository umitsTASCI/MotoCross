package com.oemcluster.pro.audit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.oemcluster.pro.catalog.DeclarativeGaugeSpec
import com.oemcluster.pro.catalog.GaugeDisplayCategory
import com.oemcluster.pro.catalog.OemGaugeCatalog
import com.oemcluster.pro.catalog.toDeclarativeSpec
import com.oemcluster.pro.data.BikePresetCatalog
import com.oemcluster.pro.domain.IgnitionBootPhase
import com.oemcluster.pro.domain.RpmScalingMode
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.domain.TransmissionEngagementState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.WheelieGaugeDisplayMode
import com.oemcluster.pro.i18n.AppLanguage
import com.oemcluster.pro.renderer.OemClusterCanvasRenderer
import java.io.File
import java.io.FileOutputStream

/**
 * Yalnızca debug derlemesinde bulunan, cihaz üzerinde her OEM kadranı PNG'ye çizen
 * görsel doğrulama aracı. Üretim APK'sına dahil edilmez.
 *
 * Kullanım (bileşen dışa kapalıdır; `am start` kabuk uid'siyle çalışmaz):
 *   adb shell run-as com.oemcluster.pro am start -n com.oemcluster.pro/com.oemcluster.pro.audit.ClusterAuditActivity
 *   adb shell run-as com.oemcluster.pro am start -n com.oemcluster.pro/com.oemcluster.pro.audit.ClusterAuditActivity --ei index 46
 *
 * `android:exported="false"` bilinçli: bu araç yalnızca debug APK'sında yaşar ve
 * başka bir uygulamanın ona niyet göndermesine gerek yoktur. `run-as` zaten
 * yalnızca debuggable derlemede çalışır.
 */
class ClusterAuditActivity : ComponentActivity() {

    /** Decode failures from the last [studioSpecs] run (entry id + reason). */
    private var studioFailures: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val outDir = File(getExternalFilesDir(null) ?: filesDir, "shots").apply { mkdirs() }
        outDir.listFiles()?.forEach { it.delete() }

        val requestedIndex = intent.getIntExtra("index", -1)
        // Debug doğrulaması: hazır 8 örneğin kullanmadığı 4 yapıyı da geçici kullanıcı
        // tanımları olarak kataloğa ekler; üretim kataloğu bundan etkilenmez.
        // `--ei studio 1`: v7 katalog JSON'undaki 96 stüdyo preset'ini (debug
        // asset) render eder; dosya adları modelNumber 2000+i olur.
        val allSpecs = if (intent.getIntExtra("studio", 0) == 1) {
            studioSpecs().also { specs ->
                // modelNumber -> entry id mapping for offline coverage joins.
                File(outDir, "studio-map.txt").writeText(buildString {
                    specs.forEach { append("${it.modelNumber}\t${it.skinId}\t${it.modelName}\n") }
                    append("--FAILURES--\n")
                    studioFailures.forEach { append(it + "\n") }
                })
            }
        } else {
            OemGaugeCatalog.fullCatalog(auditExtraCustoms())
        }
        val models: List<DeclarativeGaugeSpec> =
            if (requestedIndex in allSpecs.indices) {
                listOf(allSpecs[requestedIndex])
            } else {
                allSpecs
            }

        val bikeById = BikePresetCatalog.all.associateBy { it.profileId }

        var index by mutableIntStateOf(0)
        setContent {
            val spec = models[index]
            val bike = remember(spec.skinId) { bikeById[spec.skinId] }
            val telemetry = remember(spec.skinId) { auditTelemetry(spec, bike) }

            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize().background(Color.Black)
            ) {
                OemClusterCanvasRenderer(
                    spec = spec,
                    subModeIndex = 0,
                    telemetry = telemetry,
                    rpmScalingMode = RpmScalingMode.MODE_A_PROPORTIONAL_REDLINE,
                    wheelieDisplayMode = WheelieGaugeDisplayMode.HIDDEN_OEM_PURE,
                    useMph = false,
                    useFahrenheit = false,
                    clock24h = true,
                    fuelUnitCode = "l100km",
                    chromaKeyGreenScreen = false,
                    oledPixelShiftOffset = androidx.compose.ui.geometry.Offset.Zero,
                    language = AppLanguage.TR,
                    tripKm = 148.4,
                    odometerKm = 12480.0,
                    sessionKm = 63.2,
                    tripBKm = 402.7,
                    showStatusRail = true,
                    activeBike = bike,
                    best0to60Sec = 2.71,
                    best0to100Sec = 4.42,
                    peakSpeedKmh = 214.0,
                    peakLeanLeftDeg = 41.0,
                    peakLeanRightDeg = 46.0,
                    avgSpeedKmh = 71.0,
                    rideTimeSeconds = 3320.0,
                    modifier = Modifier.fillMaxSize()
                )
            }

            LaunchedEffect(index) {
                android.util.Log.i("ClusterAudit", "effect start #$index/${models.lastIndex}")
                // Soğuk açılışta pencere ölçümü gecikebilir; genişlik 0 iken alınan
                // kare boş çıkar ve dosya hiç yazılmaz. Bu yüzden yerleşim tamamlanana
                // kadar beklenir, ardından bir kare daha geçirilip yakalanır.
                val view = window.decorView
                var waited = 0
                while ((view.width <= 0 || view.height <= 0) && waited < 6000) {
                    kotlinx.coroutines.delay(60)
                    waited += 60
                }
                kotlinx.coroutines.delay(140)
                android.util.Log.i("ClusterAudit", "capture #${spec.modelNumber} w=${view.width} h=${view.height}")
                runCatching { capture(view, File(outDir, "${spec.modelNumber}.jpg")) }
                    .onFailure { android.util.Log.e("ClusterAudit", "capture #${spec.modelNumber} failed", it) }
                if (index < models.lastIndex) {
                    index++
                } else {
                    File(outDir, "done.txt").writeText("${models.size} clusters")
                    finish()
                }
            }
        }
    }

    /**
     * v7 katalog JSON'undaki 96 stüdyo preset'ini `CustomGaugeConfig`'e
     * geri çözer (spec alanı export anındaki serializer çıktısıdır).
     * modelNumber çakışmasını önlemek için 2000 tabanı kullanılır.
     */
    private fun studioSpecs(): List<DeclarativeGaugeSpec> {
        val jsonText = assets.open("v7-catalog.json").bufferedReader().use { it.readText() }
        val entries = org.json.JSONObject(jsonText).getJSONArray("entries")
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        // The catalog was exported from the v6-studio-expand branch, whose
        // widget enum knows values this tree lacks (e.g. GPS_SPEED_AGE).
        // Filter widget lists to locally known names before decoding and
        // skip (loudly) any entry that still fails.
        val knownWidgets = com.oemcluster.pro.catalog.CustomGaugeWidget.entries
            .map { it.name }
            .toSet()
        val specs = mutableListOf<DeclarativeGaugeSpec>()
        val failures = mutableListOf<String>()
        var failed = 0
        for (i in 0 until entries.length()) {
            val entry = entries.getJSONObject(i)
            if (entry.optString("kind") != "custom") continue
            val spec = entry.getJSONObject("spec")
            for (key in listOf("widgets", "widgetOrder")) {
                val arr = spec.optJSONArray(key) ?: continue
                val kept = org.json.JSONArray()
                for (j in 0 until arr.length()) {
                    val name = arr.optString(j)
                    if (name in knownWidgets) kept.put(name)
                }
                spec.put(key, kept)
            }
            val config = runCatching {
                json.decodeFromString(
                    com.oemcluster.pro.catalog.CustomGaugeConfig.serializer(),
                    spec.toString()
                )
            }.getOrElse { error ->
                failed++
                failures += "${entry.optString("id")}\t${error.message}"
                android.util.Log.w(
                    "ClusterAudit",
                    "studio decode failed #${specs.size + failed}: ${error.message}"
                )
                null
            } ?: continue
            specs += config.toDeclarativeSpec(2000 + specs.size)
        }
        android.util.Log.i("ClusterAudit", "studio specs: ${specs.size} failed=$failed")
        studioFailures = failures
        return specs
    }

    private fun capture(view: View, target: File) {
        if (view.width <= 0 || view.height <= 0) return
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        FileOutputStream(target).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bitmap.recycle()
    }

    /** Hazır örneklerin kapsamadığı yapı ve efekt kombinasyonlarının görsel denetimi (yalnızca debug). */
    private fun auditExtraCustoms(): List<com.oemcluster.pro.catalog.CustomGaugeConfig> {
        val palette = com.oemcluster.pro.catalog.CustomGaugeCatalog.palettePresets
        val forms = listOf(
            com.oemcluster.pro.catalog.CustomGaugeForm.BAR_TOP,
            com.oemcluster.pro.catalog.CustomGaugeForm.VERTICAL_LEFT,
            com.oemcluster.pro.catalog.CustomGaugeForm.DUAL_VERTICAL,
            com.oemcluster.pro.catalog.CustomGaugeForm.SPLIT_COLUMNS
        )
        return forms.mapIndexed { index, form ->
            val preset = palette[index % palette.size]
            com.oemcluster.pro.catalog.CustomGaugeConfig(
                id = "audit_${form.name.lowercase()}",
                name = "AUDIT ${form.name}",
                form = form,
                typography = com.oemcluster.pro.catalog.CustomGaugeTypography.entries[index % 4],
                dayBgColorHex = preset.dayBgColorHex,
                dayPrimaryColorHex = preset.dayPrimaryColorHex,
                nightBgColorHex = preset.nightBgColorHex,
                nightPrimaryColorHex = preset.nightPrimaryColorHex,
                accentColorHex = preset.accentColorHex,
                secondaryColorHex = preset.secondaryColorHex,
                tertiaryColorHex = preset.tertiaryColorHex,
                gaugeMaxRpm = 14000.0,
                gaugeRedlineRpm = 12000.0,
                widgets = com.oemcluster.pro.catalog.DEFAULT_CUSTOM_WIDGETS + listOf(
                    com.oemcluster.pro.catalog.CustomGaugeWidget.PEAK_SPEED,
                    com.oemcluster.pro.catalog.CustomGaugeWidget.PEAK_LEAN,
                    com.oemcluster.pro.catalog.CustomGaugeWidget.SESSION
                ),
                backdrop = com.oemcluster.pro.catalog.CustomGaugeBackdrop.entries[index % 10],
                bezel = com.oemcluster.pro.catalog.CustomGaugeBezel.entries[index % 8],
                tickStyle = com.oemcluster.pro.catalog.CustomGaugeTickStyle.entries[index % 6],
                trackStyle = com.oemcluster.pro.catalog.CustomGaugeTrackStyle.entries[index % 5],
                needleStyle = com.oemcluster.pro.catalog.CustomGaugeNeedleStyle.entries[index % 5],
                redlineStyle = com.oemcluster.pro.catalog.CustomGaugeRedlineStyle.entries[index % 4],
                numberStyle = com.oemcluster.pro.catalog.CustomGaugeNumberStyle.entries[index % 4],
                shiftLedShape = com.oemcluster.pro.catalog.CustomGaugeShiftLedShape.entries[index % 5],
                shiftLedCount = (5 + index * 2).coerceAtMost(21),
                shiftLedStartPercent = (45 + index * 5).coerceAtMost(85),
                gearPod = com.oemcluster.pro.catalog.CustomGaugeGearPod.entries[index % 5],
                dockStyle = com.oemcluster.pro.catalog.CustomGaugeDockStyle.entries[index % 5],
                dockColumns = listOf(0, 2, 3, 4, 5, 6)[index % 6],
                glowPercent = (index * 14) % 101,
                fontScalePercent = 60 + (index * 15) % 91
            )
        }
    }

    private fun auditTelemetry(spec: DeclarativeGaugeSpec, bike: com.oemcluster.pro.domain.BikeMechanicalProfile?): UnifiedTelemetryState {
        val redline = spec.gaugeRedlineRpm.coerceAtLeast(4000.0)
        val liveRpm = redline * 0.62
        val isRetro = spec.displayCategory == GaugeDisplayCategory.RETRO_CLASSIC
        val isLcd = spec.displayCategory == GaugeDisplayCategory.NEGATIVE_POSITIVE_LCD
        return UnifiedTelemetryState(
            timestampNanos = 1_000_000_000L,
            activeBikeProfileId = bike?.profileId ?: spec.skinId,
            activeBikeDisplayName = bike?.let { "${it.brand} ${it.modelName}" } ?: "${spec.brand} ${spec.modelName}",
            bikeIdleRpm = bike?.idleRpm ?: 1400.0,
            bikeRedlineRpm = redline,
            bikeRevLimiterRpm = spec.gaugeMaxRpm.coerceAtLeast(redline + 500.0),
            trueSpeedMs = 87.0 / 3.6,
            trueSpeedKmh = 87.0,
            displayedSpeedKmh = 87.0,
            actualEngineRpm = liveRpm,
            normalizedRpmRatio = 0.62,
            peakHoldRpm = redline * 0.72,
            rpmRateOfChangePerSec = 0.0,
            stage1ShiftRpm = redline * 0.92,
            stage2ShiftRpm = redline,
            shiftLightState = ShiftLightState.NORMAL,
            shiftFlashPhaseOn = false,
            fullColorInversionActive = false,
            currentGear = 4,
            isNeutral = false,
            isClutchPulled = false,
            transmissionState = TransmissionEngagementState.ENGAGED_IN_GEAR,
            gearShiftAnimationProgress = 1f,
            leanAngleDeg = 18.0,
            pitchAngleDeg = 0.0,
            effectiveTireRadiusMm = bike?.rearTire?.unloadedRadiusMm ?: 306.9,
            estimatedWheelHorsepower = 72.0,
            estimatedWheelTorqueNm = 68.0,
            coolantTempCelsius = if (isRetro) 78.0 else 84.0,
            fuelLevelRatio = 0.62f,
            ignitionBootPhase = IgnitionBootPhase.RUNNING_LIVE,
            ignitionSweepProgress = 1f,
            nightModeTransitionFactor = if (isLcd) 1f else 0f,
            mountCalibrated = true,
            gearConfidence = 0.99,
            gpsSpeedAgeSec = 0.1,
            gpsSpeedAccuracyMs = 0.2,
            isStationary = false,
            gpsSpeedSourceBlend = 1.0,
            gpsSatelliteCount = 12,
            gpsHorizontalAccuracyM = 3.0
        )
    }
}
