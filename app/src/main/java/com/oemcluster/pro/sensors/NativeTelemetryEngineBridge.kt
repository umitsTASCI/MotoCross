package com.oemcluster.pro.sensors

import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.ClusterTelemetryState
import com.oemcluster.pro.domain.DriveShiftWindow
import com.oemcluster.pro.domain.IgnitionBootPhase
import com.oemcluster.pro.domain.RideTelemetrySensitivity
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.domain.TransmissionEngagementState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.runtime.GearSequenceGuard
import com.oemcluster.pro.runtime.NativeCallGuard
import com.oemcluster.pro.runtime.ShadowFrameGate
import com.oemcluster.pro.runtime.ShadowMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * MotoCross — C++20 NDK 400 Hz Sensör Füzyonu (15-Durumlu EKF + PCA Gidon Kalibrasyonu) ve
 * 120 Hz Sanal ECU Fizik & Teker (Wheelie) Motoru JNI Köprüsü.
 *
 * v5.11.0: aynı köprüye Rust `motocross-ffi` cluster motoru bağlanır. Rust kitaplığı
 * `oemcluster_native`'ten **önce** yüklenir (DT_NEEDED sırası); yüklenemezse uygulama
 * C++ yoluyla aynen çalışmaya devam eder — shadow flag zaten varsayılan kapalıdır.
 */
object NativeTelemetryEngineBridge {

    /** C++20 NDK motoru + JNI köprüsü. */
    private var nativeLibraryLoaded = false

    /** Rust `motocross_ffi` C ABI kitaplığı. */
    private var rustLibraryLoaded = false

    /** Teşhis paneli: C++20 NDK kütüphanesi bu cihazda yüklendi mi. */
    val isNativeEngineLoaded: Boolean
        get() = nativeLibraryLoaded

    /** Teşhis paneli: Rust C ABI kütüphanesi bu cihazda yüklendi mi. */
    val isRustLibraryLoaded: Boolean
        get() = rustLibraryLoaded

    init {
        try {
            System.loadLibrary("motocross_ffi")
            rustLibraryLoaded = true
        } catch (_: UnsatisfiedLinkError) {
            rustLibraryLoaded = false
        }
        try {
            System.loadLibrary("oemcluster_native")
            nativeLibraryLoaded = true
        } catch (_: UnsatisfiedLinkError) {
            nativeLibraryLoaded = false
        }
        // JNI sarmalayıcılarının tek kapısı: kütüphane yoksa hiçbir external
        // çağrı yapılmaz (v5.11.0 emülatör düzeltmesi).
        NativeCallGuard.isLibraryLoaded = nativeLibraryLoaded
    }

    /** Rust cluster oturumu açılabildi mi; native cevabı bir kez cache'lenir. */
    @Volatile
    private var rustClusterAvailable = false

    val isRustClusterAvailable: Boolean
        get() = rustClusterAvailable

    /** C++ halkası: 4096 satır × 16 double (yalnız CSV kopyalanırken ayrılır). */
    private const val SHADOW_RING_ROWS = 4096
    private const val SHADOW_RING_WIDTH = 16

    private val _telemetryState = MutableStateFlow(UnifiedTelemetryState())
    val telemetryState: StateFlow<UnifiedTelemetryState> = _telemetryState.asStateFlow()

    /**
     * Rust cluster paketi (32 slot). Yalnız shadow flag açıkken ve oturum
     * watchdog tarafından kapatılmamışken dolar; aksi hâlde `null`'dır ve
     * renderer C++ değerlerini görmeye devam eder.
     */
    private val _clusterTelemetryState = MutableStateFlow<ClusterTelemetryState?>(null)
    val clusterTelemetryState: StateFlow<ClusterTelemetryState?> = _clusterTelemetryState.asStateFlow()

    private val shadowGate = ShadowFrameGate(
        isEnabled = { ShadowMode.isEnabled },
        rustAvailable = { rustClusterAvailable },
        // Cluster okuması da tek giriş noktasından geçer: kütüphane yokken
        // `UnsatisfiedLinkError` uygulamayı çökertmez (B5).
        readCluster = { out -> NativeCallGuard.call(false) { nativeReadClusterState(out) } }
    )

    // Sıfır GC (Zero-Allocation) için önceden ayrılmış 46-elemanlı JNI okuma tamponu.
    // Boyut, C++ tarafındaki TELEMETRY_PACK_SIZE ile aynı olmalı.
    private val nativeReadBuffer = DoubleArray(46)

    // Sıralı vites değişimi değişmezi: 1 -> 3 sıçraması göstergeye asla ulaşmaz.
    private val gearSequenceGuard = GearSequenceGuard()

    // Harici C++ JNI Fonksiyon Bildirimleri
    external fun nativeResetEngine()

    external fun nativeConfigureBikeProfile(
        cylinderCount: Int,
        gearCount: Int,
        transmissionTypeCode: Int,
        drivetrainEfficiency: Double,
        frontSprocketTeeth: Int,
        rearSprocketTeeth: Int,
        primaryReductionRatio: Double,
        gearRatiosArray: DoubleArray,
        rearTireWidthMm: Double,
        rearTireAspectPercent: Double,
        rearTireRimInch: Double,
        rearTireCrownRadiusMm: Double,
        rearTireSquishFactor: Double,
        idleRpm: Double,
        maxTorqueRpm: Double,
        maxTorqueNm: Double,
        maxPowerRpm: Double,
        redlineRpm: Double,
        revLimiterRpm: Double,
        totalMassKg: Double,
        dragCdA: Double,
        torqueRpmPointsArray: DoubleArray,
        torqueNmPointsArray: DoubleArray
    )

    external fun nativeConfigureCalibrationAndShiftLight(
        useOemSpeedBiasMode: Boolean,
        oemSpeedBiasRatio: Double,
        enableJapan299Lock: Boolean,
        autoOptimalShiftMode: Boolean,
        manualStage1Rpm: Double,
        manualStage2Rpm: Double,
        humanReactionTimeSec: Double
    )

    /**
     * Otomatik vites sürüş modu (ECO / URBAN / SPORT / CUSTOM) penceresini
     * C++ Sanal ECU vites durum makinesine yükler. Shift-light ve şanzıman
     * kararı böylece aynı devir hedefini kullanır.
     */
    external fun nativeConfigureDriveMode(
        ceilingMode: Int,
        upshiftLightFraction: Double,
        upshiftFullFraction: Double,
        downshiftFraction: Double,
        aggression: Double
    )

    /**
     * Eğim/teker analizörü: teker ölçümünü açar/kapatır ve hassasiyet
     * eşiklerini C++ durum makinesine yükler. Eğim tarafı Kotlin sunum
     * kapısında ([com.oemcluster.pro.domain.withRideTelemetrySettings])
     * uygulanır; burada yalnızca teker eşikleri vardır.
     */
    external fun nativeConfigureRideAnalyzers(
        wheelieEnabled: Boolean,
        wheelieEnterDeg: Double,
        wheelieExitDeg: Double
    )

    external fun nativeTriggerZeroLeanCalibrationNow()
    external fun nativeTriggerIgnitionSweep(timestampNanos: Long)

    external fun nativeIngestImu400Hz(
        timestampNanos: Long,
        axPhone: Double,
        ayPhone: Double,
        azPhone: Double,
        gxPhone: Double,
        gyPhone: Double,
        gzPhone: Double
    )

    external fun nativeIngestGnssDoppler(
        timestampNanos: Long,
        vNorthMs: Double,
        vEastMs: Double,
        vDownMs: Double,
        speedAccuracyMs: Double,
        gnssLagSec: Double
    )

    external fun nativeIngestMicrophonePcm48kHz(
        pcmBuffer: FloatArray,
        sampleCount: Int
    )

    external fun nativeSetAcousticEnabled(enabled: Boolean)

    external fun nativeUpdateGnssStatus(
        visibleSatellites: Int,
        horizontalAccuracyM: Double
    )

    external fun nativeUpdateAmbientLight(
        ambientLux: Float,
        themeOverrideMode: Int
    )

    external fun nativeStepAndReadTelemetry120Hz(
        timestampNanos: Long,
        outTelemetryBuffer: DoubleArray
    )

    // --- Rust shadow köprüsü (docs/SHADOW_MODE.md §1, §2, §3) --------------

    external fun nativeEnsureClusterEngine(
        totalKm: Double,
        tankL: Double,
        ambientC: Double
    ): Boolean

    external fun nativeActivateRustEngine(
        totalKm: Double,
        tankL: Double,
        ambientC: Double
    ): Boolean

    external fun nativeIsClusterEngineAvailable(): Boolean

    /** Handle'ı `mc_engine_destroy` ile bırakır; idempotenttir (§1.4). */
    external fun nativeDestroyClusterEngine()

    external fun nativeSetShadowEnabled(enabled: Boolean): Boolean

    external fun nativeReadClusterState(out: DoubleArray): Boolean

    external fun nativeReadShadowStats(out: DoubleArray): Int

    external fun nativeReadShadowHistogram(out: DoubleArray): Int

    external fun nativeReadShadowRing(out: DoubleArray): Int

    external fun nativeResetShadowStats()

    // --- Native köprü güvenlik sarmalayıcıları -------------------------------
    // Kütüphane yüklenemediğinde (ör. bozuk `DT_NEEDED`) doğrudan `external fun`
    // çağrısı `UnsatisfiedLinkError` ile uygulamayı çökertir. Tüm giriş noktaları
    // buradan geçer; [NativeCallGuard] kütüphane yokken çağrıyı hiç yapmaz ve
    // uygulama v5.10.0 davranışında kalır. 400 Hz IMU yolunda ek maliyet tek bir
    // volatile okumadır.

    fun applyCalibrationAndShiftLight(
        useOemSpeedBiasMode: Boolean,
        oemSpeedBiasRatio: Double,
        enableJapan299Lock: Boolean,
        autoOptimalShiftMode: Boolean,
        manualStage1Rpm: Double,
        manualStage2Rpm: Double,
        humanReactionTimeSec: Double
    ) = NativeCallGuard.call(Unit) {
        nativeConfigureCalibrationAndShiftLight(
            useOemSpeedBiasMode = useOemSpeedBiasMode,
            oemSpeedBiasRatio = oemSpeedBiasRatio,
            enableJapan299Lock = enableJapan299Lock,
            autoOptimalShiftMode = autoOptimalShiftMode,
            manualStage1Rpm = manualStage1Rpm,
            manualStage2Rpm = manualStage2Rpm,
            humanReactionTimeSec = humanReactionTimeSec
        )
    }

    fun triggerZeroLeanCalibrationNow() = NativeCallGuard.call(Unit) {
        nativeTriggerZeroLeanCalibrationNow()
    }

    fun triggerIgnitionSweep(timestampNanos: Long) = NativeCallGuard.call(Unit) {
        nativeTriggerIgnitionSweep(timestampNanos)
    }

    fun ingestImu400Hz(
        timestampNanos: Long,
        axPhone: Double,
        ayPhone: Double,
        azPhone: Double,
        gxPhone: Double,
        gyPhone: Double,
        gzPhone: Double
    ) = NativeCallGuard.call(Unit) {
        nativeIngestImu400Hz(
            timestampNanos = timestampNanos,
            axPhone = axPhone,
            ayPhone = ayPhone,
            azPhone = azPhone,
            gxPhone = gxPhone,
            gyPhone = gyPhone,
            gzPhone = gzPhone
        )
    }

    fun ingestGnssDoppler(
        timestampNanos: Long,
        vNorthMs: Double,
        vEastMs: Double,
        vDownMs: Double,
        speedAccuracyMs: Double,
        gnssLagSec: Double
    ) = NativeCallGuard.call(Unit) {
        nativeIngestGnssDoppler(
            timestampNanos = timestampNanos,
            vNorthMs = vNorthMs,
            vEastMs = vEastMs,
            vDownMs = vDownMs,
            speedAccuracyMs = speedAccuracyMs,
            gnssLagSec = gnssLagSec
        )
    }

    fun ingestMicrophonePcm48kHz(pcmBuffer: FloatArray, sampleCount: Int) =
        NativeCallGuard.call(Unit) {
            nativeIngestMicrophonePcm48kHz(pcmBuffer, sampleCount)
        }

    fun setAcousticEnabled(enabled: Boolean) = NativeCallGuard.call(Unit) {
        nativeSetAcousticEnabled(enabled)
    }

    fun updateGnssStatus(visibleSatellites: Int, horizontalAccuracyM: Double) =
        NativeCallGuard.call(Unit) {
            nativeUpdateGnssStatus(visibleSatellites, horizontalAccuracyM)
        }

    fun updateAmbientLight(ambientLux: Float, themeOverrideMode: Int) =
        NativeCallGuard.call(Unit) {
            nativeUpdateAmbientLight(ambientLux, themeOverrideMode)
        }

    /**
     * Toggle-on tohumunu dondurur (odometre, tank, ortam sıcaklığı; §2.4).
     * **Handle yaratmaz**: motoru flag açan native çağrı
     * ([nativeSetShadowEnabled]) yaratır, böylece handle hiçbir zaman flag
     * kapalıyken var olmaz (§1.4). Açılışta flag kapalıyken tek bir `mc_*`
     * çağrısı yapılmaz (A1).
     */
    fun ensureClusterEngine(totalKm: Double, tankL: Double, ambientC: Double): Boolean {
        if (!nativeLibraryLoaded) {
            rustClusterAvailable = false
            return false
        }
        val seeded = NativeCallGuard.call(false) {
            nativeEnsureClusterEngine(totalKm, tankL, ambientC)
        }
        // Handle henüz yok: cache yalnız gerçek cevabı yansıtır (B5).
        rustClusterAvailable = seeded && NativeCallGuard.call(false) {
            nativeIsClusterEngineAvailable()
        }
        return seeded
    }

    /**
     * v6.0: Release builds call this at startup to make Rust the primary engine.
     * Creates the Rust handle with the frozen seed and mirrors all configuration.
     * In debug builds this is not called (C++ remains primary).
     */
    fun activateRustEngine(totalKm: Double, tankL: Double, ambientC: Double): Boolean {
        if (!nativeLibraryLoaded) return false
        val activated = NativeCallGuard.call(false) {
            nativeActivateRustEngine(totalKm, tankL, ambientC)
        }
        rustClusterAvailable = activated && NativeCallGuard.call(false) {
            nativeIsClusterEngineAvailable()
        }
        return activated
    }

    /**
     * Oturumu kapatır: `mc_engine_destroy` + `mc_calls` kanıt sayacı. Activity
     * sonunda ([MainActivity.onDestroy]) çağrılır; toggle-off yolu native
     * `nativeSetShadowEnabled(false)` içinde aynı yıkımı yapar.
     */
    fun destroyClusterEngine() {
        if (!nativeLibraryLoaded) {
            rustClusterAvailable = false
            return
        }
        NativeCallGuard.call(Unit) { nativeDestroyClusterEngine() }
        rustClusterAvailable = NativeCallGuard.call(false) {
            nativeIsClusterEngineAvailable()
        }
    }

    /** Admin toggle'ının native karşılığı; rust yoksa hiçbir çağrı yapılmaz. */
    fun setShadowEnabled(enabled: Boolean): Boolean {
        if (!nativeLibraryLoaded) return false
        // Handle'ı (açarken) veya yıkımı (kapatırken) native taraf tek adımda
        // yapar; Kotlin ön koşul koymaz, yoksa ilk açılışta düğme kilitlenir.
        val applied = NativeCallGuard.call(false) { nativeSetShadowEnabled(enabled) }
        rustClusterAvailable = NativeCallGuard.call(false) {
            nativeIsClusterEngineAvailable()
        }
        return applied
    }

    fun readShadowStats(): DoubleArray? = readShadowDoubles(18) { nativeReadShadowStats(it) }

    fun readShadowHistogram(): DoubleArray? = readShadowDoubles(92) { nativeReadShadowHistogram(it) }

    fun readShadowRing(): DoubleArray? {
        if (!nativeLibraryLoaded) return null
        val buffer = DoubleArray(SHADOW_RING_ROWS * SHADOW_RING_WIDTH)
        val rows = try {
            nativeReadShadowRing(buffer)
        } catch (_: UnsatisfiedLinkError) {
            return null
        }
        if (rows <= 0) return null
        return buffer.copyOf(rows * SHADOW_RING_WIDTH)
    }

    fun resetShadowStats() {
        if (!nativeLibraryLoaded) return
        try {
            nativeResetShadowStats()
        } catch (_: UnsatisfiedLinkError) {
            // Kitaplık yoksa sıfırlanacak native sayaç da yok.
        }
    }

    private inline fun readShadowDoubles(size: Int, read: (DoubleArray) -> Int): DoubleArray? {
        if (!nativeLibraryLoaded) return null
        val buffer = DoubleArray(size)
        val written = try {
            read(buffer)
        } catch (_: UnsatisfiedLinkError) {
            return null
        }
        return if (written >= size) buffer else null
    }

    /**
     * Garajım (My Bike Profile) menüsündeki aktif motosiklet profilini
     * C++ NDK Sanal ECU motoruna anında yükler.
     */
    fun applyActiveBikeProfileToNative(profile: BikeMechanicalProfile) =
        NativeCallGuard.call(Unit) {
            val effectiveCount = profile.effectiveGearCount
            val gears = DoubleArray(8) { idx ->
                profile.gearRatios.getOrElse(idx) {
                    profile.gearRatios.lastOrNull() ?: 1.0
                }
            }
            val trqRpms = profile.torqueCurve.map { it.rpm }.toDoubleArray()
            val trqNms = profile.torqueCurve.map { it.torqueNm }.toDoubleArray()
            val totalMass =
                (profile.bikeWetMassKg + profile.riderAndCargoMassKg).coerceAtLeast(110.0)

            nativeConfigureBikeProfile(
                cylinderCount = profile.engineConfig.cylinderCount,
                gearCount = effectiveCount,
                transmissionTypeCode = profile.transmissionType.ordinal,
                drivetrainEfficiency = profile.finalDriveType.mechanicalEfficiency,
                frontSprocketTeeth = profile.frontSprocketTeeth,
                rearSprocketTeeth = profile.rearSprocketTeeth,
                primaryReductionRatio = profile.primaryReductionRatio,
                gearRatiosArray = gears,
                rearTireWidthMm = profile.rearTire.widthMm,
                rearTireAspectPercent = profile.rearTire.aspectRatioPercent,
                rearTireRimInch = profile.rearTire.rimDiameterInch,
                rearTireCrownRadiusMm = profile.rearTire.crownRadiusMm,
                rearTireSquishFactor = profile.rearTire.staticSquishFactor,
                idleRpm = profile.idleRpm,
                maxTorqueRpm = profile.maxTorqueRpm,
                maxTorqueNm = profile.maxTorqueNm,
                maxPowerRpm = profile.maxPowerRpm,
                redlineRpm = profile.redlineRpm,
                revLimiterRpm = profile.revLimiterRpm,
                totalMassKg = totalMass,
                dragCdA = profile.dragCoefficientAreaCdA,
                torqueRpmPointsArray = trqRpms,
                torqueNmPointsArray = trqNms
            )
        }

    /**
     * Profil değişiminde gösterge vites sırasını N'e döndürür. Shift-light gibi
     * ayar değişikliklerinde çağrılmaz; yalnızca motosiklet değişince çalışır.
     */
    fun resetGearSequence() {
        gearSequenceGuard.reset(0)
    }

    /**
     * Sürüş modu penceresini C++ motoruna uygular. Pencere Kotlin tarafında
     * doğrulanır ([DriveShiftWindow.sanitized]); motor tarafı da aynı sınırları
     * ayrıca uygular, böylece bozuk bir ayar şanzımanı avlanmaya sokamaz.
     */
    fun applyDriveMode(window: DriveShiftWindow) = NativeCallGuard.call(Unit) {
        val safe = window.sanitized()
        nativeConfigureDriveMode(
            ceilingMode = safe.ceiling.nativeCode,
            upshiftLightFraction = safe.upshiftLightFraction.toDouble(),
            upshiftFullFraction = safe.upshiftFullFraction.toDouble(),
            downshiftFraction = safe.downshiftFraction.toDouble(),
            aggression = safe.aggression.toDouble()
        )
    }

    /**
     * Teker analizörünün aç/kapa ve hassasiyet ayarını motor tarafına uygular.
     * Kapalıyken analizör hiç çalışmaz; açıldığında eşikler Kotlin'deki
     * [RideTelemetrySensitivity] tanımıyla aynıdır, iki taraf ayrışmaz.
     */
    fun applyRideAnalyzerSettings(
        wheelieEnabled: Boolean,
        sensitivity: RideTelemetrySensitivity
    ) = NativeCallGuard.call(Unit) {
        nativeConfigureRideAnalyzers(
            wheelieEnabled = wheelieEnabled,
            wheelieEnterDeg = sensitivity.wheelieEnterDeg,
            wheelieExitDeg = sensitivity.wheelieExitDeg
        )
    }

    /**
     * 120 FPS Render döngüsünde C++ NDK motorundan son telemetri durumunu çeker ve
     * UnifiedTelemetryState olarak yayınlar.
     */
    fun tick120HzFrame(timestampNanos: Long) {
        val activeBike = BikeDatabaseRepository.activeBikeProfile.value
        if (nativeLibraryLoaded) {
            NativeCallGuard.call(Unit) {
                nativeStepAndReadTelemetry120Hz(timestampNanos, nativeReadBuffer)
            }
            val b = nativeReadBuffer
            // C++ motoru ±1 kademe gönderir; bu filtre göstergede de sırayı garanti eder.
            val displayGear = gearSequenceGuard.filter(
                rawGear = b[13].toInt(),
                gearCount = activeBike.effectiveGearCount,
                timestampNanos = timestampNanos
            )
            _telemetryState.value = UnifiedTelemetryState(
                timestampNanos = timestampNanos,
                activeBikeProfileId = activeBike.profileId,
                activeBikeDisplayName = "${activeBike.brand} ${activeBike.modelName}",
                bikeIdleRpm = activeBike.idleRpm,
                bikeRedlineRpm = activeBike.redlineRpm,
                bikeRevLimiterRpm = activeBike.revLimiterRpm,
                trueSpeedMs = b[0],
                trueSpeedKmh = b[1],
                displayedSpeedKmh = b[2],
                is299LockEngaged = b[3] > 0.5,
                actualEngineRpm = b[4],
                normalizedRpmRatio = b[5],
                peakHoldRpm = b[6],
                rpmRateOfChangePerSec = b[7],
                stage1ShiftRpm = b[8],
                stage2ShiftRpm = b[9],
                shiftLightState = ShiftLightState.fromNativeCode(b[10].toInt()),
                shiftFlashPhaseOn = b[11] > 0.5,
                fullColorInversionActive = b[12] > 0.5,
                currentGear = displayGear,
                isNeutral = displayGear == 0,
                isClutchPulled = b[15] > 0.5,
                transmissionState = TransmissionEngagementState.fromNativeCode(b[16].toInt()),
                gearShiftAnimationProgress = b[17].toFloat(),
                leanAngleDeg = b[18],
                pitchAngleDeg = b[19],
                longitudinalAccelMs2 = b[20],
                longitudinalG = b[20] / 9.80665,
                lateralG = b[21],
                jerkLongitudinalMs3 = b[22],
                effectiveTireRadiusMm = b[23],
                wheelSlipRatioLambda = b[24],
                nightModeTransitionFactor = b[25].toFloat(),
                ignitionBootPhase = IgnitionBootPhase.fromNativeCode(b[26].toInt()),
                ignitionSweepProgress = b[27].toFloat(),
                estimatedWheelHorsepower = b[28],
                estimatedWheelTorqueNm = b[29],
                tractionControlInterventionActive = b[30] > 0.5,
                isWheelieActive = b[31] > 0.5,
                isWheelieSummaryVisible = b[32] > 0.5,
                wheelieAngleDeg = b[33],
                currentWheelieDurationSec = b[34],
                currentWheelieDistanceMeters = b[35],
                maxWheelieAngleDeg = b[36],
                longestWheelieDurationSec = b[37],
                longestWheelieDistanceMeters = b[38],
                gearConfidence = b[39],
                gpsSpeedAgeSec = b[40],
                gpsSpeedAccuracyMs = b[41],
                isStationary = b[42] > 0.5,
                gpsSpeedSourceBlend = b[43],
                gpsSatelliteCount = b[44].toInt(),
                gpsHorizontalAccuracyM = b[45]
            )
        }

        // Shadow cluster paketi C++ sonucundan **sonra** okunur; kapı kapalıysa
        // hiçbir native çağrı yapılmaz ve state null'a döner. 46 slotlu
        // UnifiedTelemetryState alanlarına dokunulmaz: renderer her zaman
        // C++ değerlerini görür.
        if (shadowGate.onPublishedFrame()) {
            ClusterTelemetryState.fromPacket(shadowGate.clusterBuffer)?.let { state ->
                _clusterTelemetryState.value = state
            }
        } else if (_clusterTelemetryState.value != null) {
            _clusterTelemetryState.value = null
        }
    }

    /**
     * Kotlin JVM Simülasyon / Test veya Yedek Çalışma Modu için doğrudan state güncelleyici
     */
    fun publishTelemetryState(state: UnifiedTelemetryState) {
        _telemetryState.value = state
    }
}
