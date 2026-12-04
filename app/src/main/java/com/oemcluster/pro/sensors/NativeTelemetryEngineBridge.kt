package com.oemcluster.pro.sensors

import com.oemcluster.pro.data.BikeDatabaseRepository
import com.oemcluster.pro.domain.BikeMechanicalProfile
import com.oemcluster.pro.domain.DriveShiftWindow
import com.oemcluster.pro.domain.EngineOperatingState
import com.oemcluster.pro.domain.IgnitionBootPhase
import com.oemcluster.pro.domain.RideTelemetrySensitivity
import com.oemcluster.pro.domain.ShiftLightState
import com.oemcluster.pro.domain.TransmissionEngagementState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import com.oemcluster.pro.domain.VehicleSystemsModel
import com.oemcluster.pro.domain.VehicleSystemsSample
import com.oemcluster.pro.runtime.GearSequenceGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * MotoCross — Rust çekirdeği (eski C++20 NDK motorunun birebir portu).
 *
 * 400 Hz sensör füzyonu (15 durumlu EKF + PCA gidon kalibrasyonu), 120 Hz sanal
 * ECU fizik motoru, 4096 noktalı akustik RPM sezgisi ve v6 araç sistemleri tek
 * `.so` içinde çalışır. İlk 46 telemetri slotu v5 sözleşmesidir; 46..104 v6
 * genişletmesidir.
 */
object NativeTelemetryEngineBridge {

    /** Rust `motocross_core::telemetry::TELEMETRY_PACK_SIZE` ile aynı olmalı. */
    private const val TELEMETRY_PACK_SIZE = 107

    private var nativeLibraryLoaded = false

    /** Teşhis paneli: C++20 NDK kütüphanesi bu cihazda yüklendi mi. */
    val isNativeEngineLoaded: Boolean
        get() = nativeLibraryLoaded

    init {
        try {
            System.loadLibrary("oemcluster_native")
            nativeLibraryLoaded = true
        } catch (_: UnsatisfiedLinkError) {
            nativeLibraryLoaded = false
        }
    }

    private val _telemetryState = MutableStateFlow(UnifiedTelemetryState())
    val telemetryState: StateFlow<UnifiedTelemetryState> = _telemetryState.asStateFlow()

    // Sıfır GC (Zero-Allocation) için önceden ayrılmış JNI okuma tamponu.
    // İlk 46 slot v5 sözleşmesidir ve asla kaymaz; 46..104 v6 genişletmesidir
    // (hararet, yakıt, lastik, fren, servis, performans). Boyut Rust
    // tarafındaki `TELEMETRY_PACK_SIZE` ile aynı olmalı.
    private val nativeReadBuffer = DoubleArray(TELEMETRY_PACK_SIZE)

    // Sıralı vites değişimi değişmezi: 1 -> 3 sıçraması göstergeye asla ulaşmaz.
    private val gearSequenceGuard = GearSequenceGuard()

    // Araç sistemleri (hararet/voltaj/yağ) son işlenen kare zamanı. Native motor
    // ve simülatör farklı saatler kullanır; sayaçlar ayrı tutulur ki mod
    // değişiminde dt negatife düşüp modeli duraklatmasın.
    private var lastNativeSystemsTickNanos = 0L
    private var lastSimulationSystemsTickNanos = 0L

    /** En son yapılandırılan motosiklet; araç modeli yalnızca gerçek değişimde sıfırlanır. */
    private var lastConfiguredBikeId: String? = null

    /** Motor/garaj değişiminde tank ve sıcaklık yeniden başlar. */
    fun resetVehicleSystems() {
        VehicleSystemsModel.shared.reset()
        lastNativeSystemsTickNanos = 0L
        lastSimulationSystemsTickNanos = 0L
    }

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

    // ---- v6 genişletilmiş kontroller ---------------------------------------
    // Eski APK bu sembolleri hiç çağırmaz; yeni APK eski bir .so ile
    // karşılaşırsa yalnızca bu yardımcılar devre dışı kalır.

    external fun nativeRefuel(liters: Double)
    external fun nativeSetFuelLevel(liters: Double)
    external fun nativeSetOdometer(km: Double)
    external fun nativeResetOdometer()
    external fun nativeResetTrip()
    external fun nativeResetPerformanceRecords()
    external fun nativeResetDragRecords()
    external fun nativeResetPeaks()
    external fun nativeResetWheelieRecords()
    external fun nativeResetService()
    external fun nativeSetEnvironment(
        ambientTempC: Double,
        altitudeM: Double,
        humidityPercent: Double
    )
    external fun nativeSetEngineRunning(running: Boolean)
    external fun nativeForceManualGearOrClutch(
        forcedGear: Int,
        clutchPulled: Boolean,
        throttleOverrideRpm: Double
    )
    external fun nativeTelemetryPackSize(): Int
    external fun nativeCoreVersion(): String

    /** Depoyu doldurur; miktar tank kapasitesine göre Rust tarafında kırpılır. */
    fun refuel(liters: Double) {
        if (nativeLibraryLoaded) nativeRefuel(liters)
    }

    /** Depo seviyesini doğrudan ayarlar (ayar kaydırıcısı, servis doldurması). */
    fun setFuelLevelLiters(liters: Double) {
        if (nativeLibraryLoaded) nativeSetFuelLevel(liters)
    }

    /** Kalıcı kilometre sayacını Rust ECU'da da günceller. */
    fun setOdometerKm(km: Double) {
        if (nativeLibraryLoaded) nativeSetOdometer(km)
    }

    fun resetOdometer() {
        if (nativeLibraryLoaded) nativeResetOdometer()
    }

    /** Yol bilgisayarı sıfırlama: mesafe, yakıt tüketimi ve motor saati. */
    fun resetTripComputer() {
        if (nativeLibraryLoaded) nativeResetTrip()
    }

    /** 0-100, 1/4 mil, tepe hız ve G rekorlarını siler. */
    fun resetPerformanceRecords() {
        if (nativeLibraryLoaded) nativeResetPerformanceRecords()
    }

    /** Drag box rekorları: 0-100, 0-60, 1/4 mil; tepe hız ve G kalır. */
    fun resetDragRecords() {
        if (nativeLibraryLoaded) nativeResetDragRecords()
    }

    /** Tepe hız, G rekorları ve teker rekorları; drag süreleri kalır. */
    fun resetPeaks() {
        if (nativeLibraryLoaded) nativeResetPeaks()
    }

    fun resetWheelieRecords() {
        if (nativeLibraryLoaded) nativeResetWheelieRecords()
    }

    /** Bakım sayacını mevcut kilometreye sıfırlar. */
    fun resetServiceCounter() {
        if (nativeLibraryLoaded) nativeResetService()
    }

    /**
     * Ortam koşulları: yakıt tüketimi, güç düzeltmesi ve atmosfer basıncı
     * bu üç değerden türetilir. Değerler Rust tarafında ayrıca doğrulanır.
     */
    fun setEnvironment(ambientTempC: Double, altitudeM: Double, humidityPercent: Double) {
        if (nativeLibraryLoaded) nativeSetEnvironment(ambientTempC, altitudeM, humidityPercent)
    }

    fun setEngineRunning(running: Boolean) {
        if (nativeLibraryLoaded) nativeSetEngineRunning(running)
    }

    /** Simülatör/teşhis: vitesi veya debriyajı elle sabitler. -1 serbest bırakır. */
    fun forceManualGearOrClutch(
        forcedGear: Int,
        clutchPulled: Boolean,
        throttleOverrideRpm: Double = -1.0
    ) {
        if (nativeLibraryLoaded) {
            nativeForceManualGearOrClutch(forcedGear, clutchPulled, throttleOverrideRpm)
        }
    }

    /** APK'daki .so ile Kotlin sözleşmesinin aynı paket boyutunu kullandığını doğrular. */
    fun nativePackSizeOrNull(): Int? =
        if (nativeLibraryLoaded) nativeTelemetryPackSize() else null

    fun coreVersionOrNull(): String? =
        if (nativeLibraryLoaded) nativeCoreVersion() else null

    /**
     * Garajım (My Bike Profile) menüsündeki aktif motosiklet profilini
     * C++ NDK Sanal ECU motoruna anında yükler.
     */
    fun applyActiveBikeProfileToNative(profile: BikeMechanicalProfile) {
        // Motor değiştiyse tank, soğutma suyu ve hız iğnesi sıfırlanır. Kontrol
        // merkezine girip çıkmak aynı profili yeniden uygular; bu yüzden karar
        // çağrı sayısına değil, profil kimliğine bağlıdır.
        if (lastConfiguredBikeId != profile.profileId) {
            lastConfiguredBikeId = profile.profileId
            resetVehicleSystems()
        }
        if (!nativeLibraryLoaded) return

        val effectiveCount = profile.effectiveGearCount
        val gears = DoubleArray(8) { idx ->
            profile.gearRatios.getOrElse(idx) {
                profile.gearRatios.lastOrNull() ?: 1.0
            }
        }
        val trqRpms = profile.torqueCurve.map { it.rpm }.toDoubleArray()
        val trqNms = profile.torqueCurve.map { it.torqueNm }.toDoubleArray()
        val totalMass = (profile.bikeWetMassKg + profile.riderAndCargoMassKg).coerceAtLeast(110.0)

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
    fun applyDriveMode(window: DriveShiftWindow) {
        if (!nativeLibraryLoaded) return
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
    ) {
        if (!nativeLibraryLoaded) return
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
            nativeStepAndReadTelemetry120Hz(timestampNanos, nativeReadBuffer)
            val b = nativeReadBuffer
            // C++ motoru ±1 kademe gönderir; bu filtre göstergede de sırayı garanti eder.
            val displayGear = gearSequenceGuard.filter(
                rawGear = b[13].toInt(),
                gearCount = activeBike.effectiveGearCount,
                timestampNanos = timestampNanos
            )
            val systemsDt = if (lastNativeSystemsTickNanos == 0L) {
                1.0 / 120.0
            } else {
                ((timestampNanos - lastNativeSystemsTickNanos) * 1e-9).coerceIn(0.0, 0.5)
            }
            lastNativeSystemsTickNanos = timestampNanos
            val systems = VehicleSystemsModel.shared.update(
                dtSec = systemsDt,
                rpm = b[4],
                redlineRpm = activeBike.redlineRpm,
                // b[2] = OEM sapması ve 299 kilidi uygulanmış gösterge hedefi.
                // Gerçek hızı (b[1]) hedeflemek sapmayı ve kilidi iğneden silerdi.
                speedKmh = b[2],
                fuelTankRatio = b[57].toFloat(),
                // b[57] ECU'nun yakıt ölçümüdür; depo Rust çekirdeğinde
                // yanar. Burada komut sayılırsa her karede tank ölçüme
                // eşitlenir ve gösterge sönümü kaybolur.
                fuelExternallyOwned = true,
                ignitionOn = true,
                fuelCapacityLiters = activeBike.fuelTankCapacityLiters,
                idleRpm = activeBike.idleRpm,
                horsepower = b[28]
            )
            _telemetryState.value = buildTelemetryState(timestampNanos, activeBike, b, displayGear, systems)
        }
    }

    /**
     * Kotlin JVM Simülasyon / Test veya Yedek Çalışma Modu için doğrudan state güncelleyici.
     *
     * Simülatör de aynı araç sistemleri modelinden geçer: hız iğnesi yay-damper,
     * depo tüketimi, soğutma suyu ve elektrik. Böylece masaüstü simülasyonu ile
     * gerçek sürüş aynı gösterge davranışını üretir.
     *
     * [targetSpeedKmh] bilinçli olarak ayrı bir parametredir: filtre hedefi
     * `state.displayedSpeedKmh` olsaydı, bu fonksiyona `telemetryState.value`
     * geçen bir çağıran iğneyi kendi çıktısıyla besler ve ikinci bir filtre
     * kurardı. `state` yalnızca ham sensör alanlarını taşır.
     */
    fun publishSimulationFrame(targetSpeedKmh: Double, state: UnifiedTelemetryState) {
        val activeBike = BikeDatabaseRepository.activeBikeProfile.value
        val dt = if (lastSimulationSystemsTickNanos == 0L) {
            1.0 / 120.0
        } else {
            ((state.timestampNanos - lastSimulationSystemsTickNanos) * 1e-9).coerceIn(0.0, 0.5)
        }
        if (state.timestampNanos > 0L) lastSimulationSystemsTickNanos = state.timestampNanos
        val systems = VehicleSystemsModel.shared.update(
            dtSec = dt,
            rpm = state.actualEngineRpm,
            redlineRpm = activeBike.redlineRpm,
            speedKmh = targetSpeedKmh,
            fuelTankRatio = state.fuelLevelRatio,
            ignitionOn = state.ignitionBootPhase != IgnitionBootPhase.OFF,
            fuelCapacityLiters = activeBike.fuelTankCapacityLiters,
            idleRpm = activeBike.idleRpm,
            horsepower = state.estimatedWheelHorsepower
        )
        _telemetryState.value = state.copy(
            displayedSpeedKmh = systems.displayedSpeedKmh,
            coolantTempCelsius = systems.coolantCelsius,
            fuelLevelRatio = systems.displayedFuelRatio,
            batteryVoltage = systems.batteryVoltage,
            oilPressureBar = systems.oilPressureBar,
            radiatorFanActive = systems.radiatorFanActive,
            chargingSystemActive = systems.chargingSystemActive
        )
    }

    /**
     * 120 Hz JNI tamponunu tek bir [UnifiedTelemetryState] nesnesine çevirir.
     *
     * Kurucu 130 parametrelidir ve dex tarafında ~198 register slotu ister.
     * Çağrı, kare döngüsünün içinde değil bu küçük fonksiyonda yapılır:
     * D8 8.9.32 (AGP 8.9.1) release dexer'ı, yüksek register baskısı
     * altındaki bu boyutta bir `invoke-direct/range` çağrısında
     * `NoSuchElementException` ile çöküyor.
     */
    private fun buildTelemetryState(
        timestampNanos: Long,
        activeBike: BikeMechanicalProfile,
        b: DoubleArray,
        displayGear: Int,
        systems: VehicleSystemsSample
    ): UnifiedTelemetryState {
        return UnifiedTelemetryState(
            timestampNanos = timestampNanos,
            activeBikeProfileId = activeBike.profileId,
            activeBikeDisplayName = "${activeBike.brand} ${activeBike.modelName}",
            bikeIdleRpm = activeBike.idleRpm,
            bikeRedlineRpm = activeBike.redlineRpm,
            bikeRevLimiterRpm = activeBike.revLimiterRpm,
            trueSpeedMs = b[0],
            trueSpeedKmh = b[1],
            displayedSpeedKmh = systems.displayedSpeedKmh,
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
            coolantTempCelsius = b[46],
            fuelLevelRatio = b[57].toFloat(),
            batteryVoltage = b[62],
            oilPressureBar = b[51],
            radiatorFanActive = b[105] > 0.5,
            chargingSystemActive = b[106] > 0.5,
            engineOperatingState = EngineOperatingState.fromNativeCode(b[89].toInt()),
            engineLoadPercent = b[55],
            throttlePercent = b[56],
            oilTempCelsius = b[47],
            intakeAirTempCelsius = b[48],
            exhaustTempCelsius = b[49],
            gearboxTempCelsius = b[50],
            fuelPressureBar = b[52],
            mapKpa = b[53],
            lambdaAfr = b[54],
            fuelLevelLiters = b[58],
            fuelRangeKm = b[59],
            fuelEconomyLPer100Km = b[60],
            averageEconomyLPer100Km = b[61],
            batteryStateOfChargePercent = b[63],
            tireFrontPressureBar = b[64],
            tireRearPressureBar = b[65],
            tireFrontTempCelsius = b[66],
            tireRearTempCelsius = b[67],
            brakeFrontTempCelsius = b[68],
            brakeRearTempCelsius = b[69],
            clutchWearPercent = b[70],
            chainWearPercent = b[71],
            brakePadWearPercent = b[72],
            serviceRemainingKm = b[73],
            serviceProgress = b[74],
            tripDistanceKm = b[75],
            odometerKm = b[76],
            engineHours = b[77],
            topSpeedKmh = b[78],
            zeroToHundredSec = b[79],
            zeroToSixtyMphSec = b[80],
            quarterMileSec = b[81],
            quarterMileTrapKmh = b[82],
            peakLateralG = b[83],
            peakAccelG = b[84],
            peakBrakingG = b[85],
            instantPowerHp = b[86],
            instantTorqueNm = b[87],
            warningMask = b[88].toInt(),
            lowFuelWarning = b[90] > 0.5,
            coolantTemperatureWarning = b[91] > 0.5,
            oilPressureWarning = b[92] > 0.5,
            batteryWarning = b[93] > 0.5,
            tirePressureWarning = b[94] > 0.5,
            brakeTemperatureWarning = b[95] > 0.5,
            serviceDueWarning = b[96] > 0.5,
            checkEngineWarning = b[97] > 0.5,
            absInterventionActive = b[98] > 0.5,
            quickshifterReady = b[99] > 0.5,
            launchControlActive = b[100] > 0.5,
            ambientTempCelsius = b[101],
            ambientPressureKpa = b[102],
            altitudeMeters = b[103],
            fuelConsumptionLph = b[104],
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
}