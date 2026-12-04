package com.oemcluster.pro.domain

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max

/**
 * Aracın **zaman içinde değişen** mekanik ve elektrik durumu.
 *
 * Gösterge bugüne kadar üç şeyi sabit kabul ediyordu: soğutma suyu 88 °C,
 * depo seviyesi ayarlardaki sürgü ve hız iğnesi girdiyle birebir aynı. Gerçek
 * bir motosiklette bu üçü de birer durum makinesidir:
 *
 * * motor ısınır, termostat açar, fan devreye girer, durunca ısı yükselir;
 * * depo sürüşle azalır, doldurunca sıçrar;
 * * hız iğnesinin kütlesi vardır, hedefe yay-damper gibi oturur;
 * * akü voltajı ve yağ basıncı devirle birlikte değişir.
 *
 * Bu sınıf saf Kotlin'dir: Android, Compose veya sensör bağımlılığı yoktur,
 * bu yüzden JVM testlerinde saniyeler içinde yıllarca sürüş simüle edilebilir.
 * [update] her karede bir kez çağrılır; iç durum yalnızca bu çağrıyla değişir.
 */
class VehicleSystemsModel(
    ambientCelsius: Double = 20.0
) {
    /**
     * Dış ortam sıcaklığı. NaN/sonsuz bir sensör okuması tüm termal denklemi
     * NaN'a çevirip göstergeye taşırdı; bu yüzden tek noktada sınırlanır.
     */
    private val ambientCelsius: Double =
        if (ambientCelsius.isFinite()) ambientCelsius.coerceIn(-30.0, 55.0) else 20.0

    companion object {
        /** Uygulamanın tek paylaşılan modeli; JNI köprüsü ve simülatör aynı tankı kullanır. */
        val shared: VehicleSystemsModel by lazy { VehicleSystemsModel() }

        // --- Ortak uyarı eşikleri -------------------------------------------
        // Gösterge katmanı (GaugeRenderKit, OemClusterCanvasRenderer) bu
        // sabitleri okur. Eşiği iki yerde ayrı yazmak "model 106 °C, lamba
        // 105 °C" gibi sessiz bir tutarsızlık üretiyordu.

        /** Hararet lambası ve ambiyans uyarısı eşiği [°C]. */
        const val OVERHEAT_CELSIUS = 105.0

        /** Soğuk motor bilgisi eşiği [°C]. */
        const val COLD_ENGINE_CELSIUS = 65.0

        /** Yağ basıncı uyarısı eşiği [bar]. */
        const val LOW_OIL_PRESSURE_BAR = 0.85

        /** Şarj/akü uyarısı eşiği [V]. */
        const val LOW_CHARGE_VOLTAGE = 12.4

        /**
         * Şarj uyarısı: motor dönüyor ama voltaj eşiğin altında.
         *
         * Gösterge katmanı bu saf fonksiyonu çağırır; `UnifiedTelemetryState`
         * JVM birim testinde Android sınıflarını yüklediği için eşik mantığı
         * orada test edilemiyordu.
         */
        fun isLowCharge(rpm: Double, volts: Double): Boolean =
            rpm > 600.0 && volts.isFinite() && volts in 0.1..LOW_CHARGE_VOLTAGE

        /** Yağ uyarısı: motor dönüyor ama basınç eşiğin altında (0.0 dahil). */
        fun isLowOilPressure(rpm: Double, bar: Double): Boolean =
            rpm > 450.0 && bar.isFinite() && bar < LOW_OIL_PRESSURE_BAR

        /** Motor + soğutma suyu eşdeğer ısı kapasitesi [J/K]. */
        private const val THERMAL_MASS_J_PER_K = 22_000.0

        /** Rölantide motorun çevreye verdiği ısı [W]. */
        private const val IDLE_HEAT_W = 1_600.0

        /** Tam yükte mekanik gücün soğutma suyuna dönüşen payı [W/kW]. */
        private const val HEAT_PER_CRANK_KW = 350.0

        /** Hız iğnesi yayı: doğal frekans [rad/s] ve sönüm oranı. */
        private const val SPEED_OMEGA = 8.0
        private const val SPEED_ZETA = 0.92

        /** Depo göstergesinin sallantı sönümü [s]. */
        private const val FUEL_DISPLAY_TAU_SEC = 2.0

        /** Sıcaklık göstergesinin termal gecikmesi [s]. */
        private const val TEMP_DISPLAY_TAU_SEC = 1.2

        /** Sürücü depo ayarını bu orandan fazla değiştirirse depo yeniden dolar. */
        private const val FUEL_RESET_DELTA = 1.0e-4

        /** Çalışmayan motorun blok ısısını suya bırakma süresi [s]. */
        private const val HEAT_SOAK_TAU_SEC = 90.0
    }

    private var initialized = false

    private var tankLiters = 0.0
    private var tankCapacityLiters = 0.0
    private var lastFuelSetting = Double.NaN
    private var fuelDisplayRatio = 0.0

    private var coolantCelsius = ambientCelsius
    private var tempDisplayCelsius = ambientCelsius
    private var engineOffSeconds = 0.0

    /** Fan histerezisi: 103 °C'de açılır, 96 °C'de kapanır; tek eşik iğneyi titretirdi. */
    private var fanLatched = false

    private var displayedSpeedKmh = 0.0
    private var speedVelocity = 0.0
    private var speedInitialized = false

    /** Son adımda hesaplanan anlık tüketim [L/h]; teşhis ve test için okunur. */
    var fuelFlowLitersPerHour: Double = 0.0
        private set

    /**
     * Bir kareyi ilerletir ve göstergeye yazılacak değerleri döndürür.
     *
     * [dtSec] gerçek kare aralığıdır (ölçeklenmez): termal model ve yakıt
     * tüketimi duvar saatine bağlıdır, çizim FPS'ine değil. Değerler
     * `0.001..0.25` aralığına çekilir; uygulama arka plana düşüp geri
     * döndüğünde depo bir anda boşalmaz.
     */
    fun update(
        dtSec: Double,
        rpm: Double,
        redlineRpm: Double,
        speedKmh: Double,
        fuelTankRatio: Float,
        ignitionOn: Boolean,
        fuelCapacityLiters: Double = 15.0,
        idleRpm: Double = 1_400.0,
        horsepower: Double = 0.0,
        /**
         * Telemetri alanının adı (`estimatedWheelHorsepower`) ile aynı; JNI
         * köprüsü ve testler bu adı kullanır. İki ad da aynı değeri besler,
         * [wheelHorsepower] verilmişse o kazanır.
         */
        wheelHorsepower: Double = Double.NaN,
        /**
         * `true` ise [fuelTankRatio] bir **ölçümdür** (ECU'nun b[57] değeri) ve
         * depo bu modelde yanmaz; `false` ise sürücü komutudur (simülatör
         * sürgüsü) ve depo bu modelin sahipliğindedir.
         */
        fuelExternallyOwned: Boolean = false
    ): VehicleSystemsSample {
        val dt = dtSec.takeIf { it.isFinite() }?.coerceIn(0.001, 0.25) ?: (1.0 / 120.0)
        val speed = finite(speedKmh, 0.0).coerceIn(0.0, 400.0)
        val engineRpm = finite(rpm, 0.0).coerceIn(0.0, 25_000.0)
        val capacity = finite(fuelCapacityLiters, 15.0).coerceIn(3.0, 45.0)
        val setting = finite(fuelTankRatio.toDouble(), 0.78).coerceIn(0.0, 1.0)
        val idle = finite(idleRpm, 1_400.0).coerceIn(400.0, 3_500.0)
        val redline = finite(redlineRpm, 10_000.0).coerceIn(idle + 1_000.0, 22_000.0)
        val effectiveHorsepower = if (wheelHorsepower.isFinite()) wheelHorsepower else horsepower
        val engineRunning = ignitionOn && engineRpm >= 250.0

        if (!initialized) {
            initialized = true
            tankCapacityLiters = capacity
            tankLiters = setting * capacity
            lastFuelSetting = setting
            fuelDisplayRatio = setting
            coolantCelsius = ambientCelsius
            tempDisplayCelsius = ambientCelsius
        }

        // Depo kapasitesi motor değişince yeniden ölçeklenir; seviye oranı korunur.
        if (abs(capacity - tankCapacityLiters) > 0.01) {
            val ratio = if (tankCapacityLiters > 0.0) tankLiters / tankCapacityLiters else setting
            tankCapacityLiters = capacity
            tankLiters = ratio.coerceIn(0.0, 1.0) * capacity
        }

        // Yakıtın tek sahibi olmalı. Simülatörde depo bu modelindir ve sürgü
        // bir komuttur; gerçek sürüşte depo ECU'nundur ve b[57] bir ölçümdür.
        // Ölçümü "sürücü doldurdu" sanıp her karede tankı ona eşitlemek,
        // ECU'nun yaktığı yakıtı ikinci kez yakmak ve 2 s'lik gösterge
        // sönümünü baypas etmek olurdu.
        if (fuelExternallyOwned) {
            tankLiters = setting * capacity
            lastFuelSetting = setting
        } else if (lastFuelSetting.isNaN() || abs(setting - lastFuelSetting) > FUEL_RESET_DELTA) {
            tankLiters = setting * capacity
            fuelDisplayRatio = setting
            lastFuelSetting = setting
        }

        val rpmRatio = ((engineRpm - idle) / (redline - idle)).coerceIn(0.0, 1.2)
        val crankKw = if (engineRunning) {
            max(0.0, finite(effectiveHorsepower, 0.0)) / 0.93 * 0.7457
        } else {
            0.0
        }

        // --- Yakıt -----------------------------------------------------------------
        fuelFlowLitersPerHour = if (engineRunning) {
            (0.45 + crankKw * 0.45).coerceIn(0.1, 40.0)
        } else {
            0.0
        }
        if (!fuelExternallyOwned) {
            tankLiters = (tankLiters - fuelFlowLitersPerHour * dt / 3600.0).coerceIn(0.0, capacity)
        }
        val rawFuelRatio = if (capacity > 0.0) tankLiters / capacity else 0.0
        val fuelAlpha = 1.0 - exp(-dt / FUEL_DISPLAY_TAU_SEC)
        fuelDisplayRatio += (rawFuelRatio - fuelDisplayRatio) * fuelAlpha

        // --- Soğutma ---------------------------------------------------------------
        val warmFactor = smoothstep(50.0, 82.0, coolantCelsius)
        val heatW = if (engineRunning) {
            (IDLE_HEAT_W + HEAT_PER_CRANK_KW * crankKw) * (1.0 + 1.4 * (1.0 - warmFactor))
        } else {
            engineOffSeconds += dt
            260.0 * exp(-engineOffSeconds / HEAT_SOAK_TAU_SEC)
        }
        if (engineRunning) engineOffSeconds = 0.0

        // Termostat 78 °C'de açılmaya başlar, 86 °C'de tam açılır. Altında soğutma
        // neredeyse yoktur; bu yüzden motor kışın da makul sürede ısınır.
        val thermostat = smoothstep(78.0, 86.0, coolantCelsius)
        // Histerezis olmadan fan 100 °C çevresinde her karede açılıp kapanır
        // ve sıcaklık iğnesi titrer. Gerçek fan rölesi de böyle çalışır.
        if (coolantCelsius >= 103.0) fanLatched = true
        else if (coolantCelsius <= 96.0) fanLatched = false
        val fanActive = fanLatched
        // Radyatör ısı iletkenliği: dururken doğal konveksiyon ~25 W/K,
        // fan ~+100 W/K, ram havası ~8 W/K per m/s. Eski 8 + 2.4*m/s değeri
        // 20 hp'lik yükte bile motoru 135 °C tavanına yapıştırıyordu.
        val speedMs = speed / 3.6
        val fan = if (fanActive) 100.0 else 0.0
        val conductanceWPerK = (25.0 + 8.0 * speedMs + fan) * thermostat
        val coolingW = conductanceWPerK * (coolantCelsius - ambientCelsius)
        coolantCelsius = (coolantCelsius + (heatW - coolingW) / THERMAL_MASS_J_PER_K * dt)
            .coerceIn(ambientCelsius - 5.0, 135.0)
        val tempAlpha = 1.0 - exp(-dt / TEMP_DISPLAY_TAU_SEC)
        tempDisplayCelsius += (coolantCelsius - tempDisplayCelsius) * tempAlpha

        // --- Hız iğnesi ------------------------------------------------------------
        if (!speedInitialized) {
            displayedSpeedKmh = speed
            speedVelocity = 0.0
            speedInitialized = true
        }
        val substeps = max(1, ceil(dt / 0.002).toInt())
        val h = dt / substeps
        repeat(substeps) {
            val error = speed - displayedSpeedKmh
            val acceleration = SPEED_OMEGA * SPEED_OMEGA * error -
                2.0 * SPEED_ZETA * SPEED_OMEGA * speedVelocity
            speedVelocity += acceleration * h
            displayedSpeedKmh += speedVelocity * h
        }
        if (speed < 0.2 && abs(displayedSpeedKmh) < 0.5) {
            displayedSpeedKmh = 0.0
            speedVelocity = 0.0
        }
        displayedSpeedKmh = displayedSpeedKmh.coerceIn(0.0, 420.0)

        // --- Elektrik --------------------------------------------------------------
        // Motosiklette stator krankla birlikte döner: motor çalıştığı sürece
        // şarj vardır. Eski model 1200 rpm'in altında 12.0-12.5 V gösterip
        // her rölantide şarj arızası lambasını yakıyordu; sağlıklı bir motorda
        // bu yanlıştır. Düşük voltaj yardımcısı gerçek telemetri için bir
        // koruma olarak kalır, simülasyon arıza uydurmaz.
        val charging = engineRunning
        val batteryVoltage = when {
            !engineRunning -> 12.6
            engineRpm < 1_200.0 -> 13.6 + (engineRpm / 1_200.0) * 0.4
            else -> 14.15 - 0.25 * rpmRatio.coerceIn(0.0, 1.0)
        }
        // Sıcak rölantide yağ incelir; basınç düşer ama uyarı eşiğinin
        // (0.85 bar) altına ancak aşırı ısınmada iner.
        val hotSag = ((tempDisplayCelsius - 100.0) / 25.0).coerceIn(0.0, 1.0)
        val oilPressureBar = if (engineRunning) {
            (0.95 + rpmRatio.coerceIn(0.0, 1.0) * 3.5 - 0.15 * hotSag).coerceIn(0.0, 5.0)
        } else {
            0.0
        }

        return VehicleSystemsSample(
            displayedSpeedKmh = displayedSpeedKmh,
            displayedFuelRatio = fuelDisplayRatio.coerceIn(0.0, 1.0).toFloat(),
            coolantCelsius = tempDisplayCelsius.coerceIn(-10.0, 130.0),
            batteryVoltage = batteryVoltage,
            oilPressureBar = oilPressureBar,
            radiatorFanActive = fanActive,
            chargingSystemActive = charging,
            fuelFlowLitersPerHour = fuelFlowLitersPerHour,
            isCold = tempDisplayCelsius < COLD_ENGINE_CELSIUS,
            isOverheating = tempDisplayCelsius >= OVERHEAT_CELSIUS
        )
    }

    /** Motor değişimi / garaj sıfırlaması: tank ve sıcaklık yeniden başlar. */
    fun reset() {
        initialized = false
        tankLiters = 0.0
        tankCapacityLiters = 0.0
        lastFuelSetting = Double.NaN
        fuelDisplayRatio = 0.0
        coolantCelsius = ambientCelsius
        tempDisplayCelsius = ambientCelsius
        engineOffSeconds = 0.0
        fanLatched = false
        // Hız iğnesi sıfırlanmaz. Motor değişimi sürüş ortasında olursa
        // iğne 0'a düşüp yeni hedefe zıplamak yerine bulunduğu yerden
        // sürmeli; ilk açılışta model zaten 0'da ve `speedInitialized`
        // false olduğu için ilk kare hedefi doğrudan alır.
        fuelFlowLitersPerHour = 0.0
    }

    private fun smoothstep(edge0: Double, edge1: Double, value: Double): Double {
        if (edge1 <= edge0) return if (value < edge0) 0.0 else 1.0
        val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    private fun finite(value: Double, fallback: Double): Double =
        if (value.isFinite()) value else fallback
}

/** [VehicleSystemsModel.update] çıktısı; tüm alanlar tek bir kareye aittir. */
data class VehicleSystemsSample(
    val displayedSpeedKmh: Double,
    val displayedFuelRatio: Float,
    val coolantCelsius: Double,
    val batteryVoltage: Double,
    val oilPressureBar: Double,
    val radiatorFanActive: Boolean,
    val chargingSystemActive: Boolean,
    val fuelFlowLitersPerHour: Double,
    val isCold: Boolean,
    val isOverheating: Boolean
) {
    /** Depo azaldıkça menzil uyarısı; yüzde 15 rezerv, yüzde 8 kritik. */
    val fuelReserveState: FuelReserveState
        get() = when {
            displayedFuelRatio <= 0.08f -> FuelReserveState.CRITICAL
            displayedFuelRatio <= 0.15f -> FuelReserveState.RESERVE
            else -> FuelReserveState.NORMAL
        }
}

enum class FuelReserveState { NORMAL, RESERVE, CRITICAL }
