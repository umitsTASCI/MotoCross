package com.oemcluster.pro

import com.oemcluster.pro.domain.FuelReserveState
import com.oemcluster.pro.domain.VehicleSystemsModel
import com.oemcluster.pro.domain.VehicleSystemsSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Araç sistemleri modelinin sözleşmesi.
 *
 * Kural: gösterge panelindeki hararet, voltmetre, yağ basıncı, yakıt ve hız
 * iğnesi sabit değerler değil, motorun gerçek davranışını izler.
 */
class VehicleSystemsModelTest {

    private val step = 1.0 / 120.0

    private fun run(
        model: VehicleSystemsModel,
        seconds: Double,
        rpm: Double,
        redlineRpm: Double = 10_000.0,
        speedKmh: Double = 80.0,
        fuel: Float = 0.7f,
        ignitionOn: Boolean = true,
        horsepower: Double = 20.0
    ): VehicleSystemsSample {
        var sample = model.update(step, rpm, redlineRpm, speedKmh, fuel, ignitionOn, horsepower = horsepower)
        repeat((seconds / step).toInt()) {
            sample = model.update(step, rpm, redlineRpm, speedKmh, fuel, ignitionOn, horsepower = horsepower)
        }
        return sample
    }

    @Test
    fun coldEngineWarmsTowardsOperatingTemperature() {
        val model = VehicleSystemsModel(ambientCelsius = 22.0)
        val first = model.update(step, 1_400.0, 10_000.0, 0.0, 0.7f, true)
        assertTrue("ilk karede motor soğuk olmalı: ${first.coolantCelsius}", first.isCold)
        assertEquals(22.0, first.coolantCelsius, 1.0)

        val warm = run(model, 300.0, rpm = 4_000.0, speedKmh = 90.0)
        assertTrue("motor 5 dakikada ısınmalı: ${warm.coolantCelsius}", warm.coolantCelsius > 78.0)
        assertTrue("aşırı ısınmamalı: ${warm.coolantCelsius}", warm.coolantCelsius < 108.0)
        assertFalse(warm.isCold)
    }

    @Test
    fun fanOpensAtFullLoadStandstillAndClosesWhenLoadDrops() {
        val model = VehicleSystemsModel(ambientCelsius = 24.0)
        val hot = run(model, 300.0, rpm = 10_000.0, speedKmh = 0.0, horsepower = 100.0)
        assertTrue("fan 100 °C üstünde açmalı: ${hot.coolantCelsius}", hot.radiatorFanActive)

        val cooled = run(model, 900.0, rpm = 1_500.0, speedKmh = 60.0, horsepower = 0.0)
        assertFalse("fan 100 °C altında kapanmalı: ${cooled.coolantCelsius}", cooled.radiatorFanActive)
        assertTrue(cooled.coolantCelsius < 100.0)
    }

    @Test
    fun batteryIsChargedWheneverTheEngineRuns() {
        val model = VehicleSystemsModel()
        val idle = run(model, 30.0, rpm = 800.0, speedKmh = 0.0, horsepower = 0.0)
        assertTrue("rölantide stator şarj eder", idle.chargingSystemActive)
        assertTrue("rölanti voltajı 13.6-14.1: ${idle.batteryVoltage}",
            idle.batteryVoltage in 13.6..14.1)

        val revved = run(model, 30.0, rpm = 3_500.0, speedKmh = 60.0, horsepower = 15.0)
        assertTrue(revved.chargingSystemActive)
        assertTrue("şarj voltajı 13.8-14.2: ${revved.batteryVoltage}", revved.batteryVoltage in 13.8..14.2)
    }

    @Test
    fun oilPressureTracksRpmAndFallsToZeroWithIgnitionOff() {
        val model = VehicleSystemsModel()
        val high = run(model, 10.0, rpm = 9_000.0, speedKmh = 120.0)
        assertTrue("yüksek devirde yağ basıncı: ${high.oilPressureBar}", high.oilPressureBar in 3.8..4.4)

        val off = run(model, 30.0, rpm = 0.0, speedKmh = 0.0, ignitionOn = false)
        assertTrue("kontak kapalıyken basınç sıfır: ${off.oilPressureBar}", off.oilPressureBar < 0.01)
    }

    @Test
    fun speedNeedleLagsAndThenConverges() {
        val model = VehicleSystemsModel()
        model.update(step, 2_000.0, 10_000.0, 0.0, 0.7f, true)

        val afterQuarterSecond = run(model, 0.25, rpm = 2_000.0, speedKmh = 100.0)
        assertTrue("iğne 250 ms'de 100'e zıplamamalı: ${afterQuarterSecond.displayedSpeedKmh}",
            afterQuarterSecond.displayedSpeedKmh in 30.0..85.0)

        val settled = run(model, 5.0, rpm = 2_000.0, speedKmh = 100.0)
        assertEquals(100.0, settled.displayedSpeedKmh, 1.0)
    }

    @Test
    fun fuelIsConsumedByTheEngineAndShownThroughADampedGauge() {
        val model = VehicleSystemsModel()
        model.update(step, 2_000.0, 10_000.0, 80.0, 0.80f, true)

        val burned = run(model, 120.0, rpm = 6_000.0, speedKmh = 100.0, fuel = 0.80f, horsepower = 45.0)
        assertTrue("depo azalmalı: ${burned.displayedFuelRatio}", burned.displayedFuelRatio < 0.79f)
        assertTrue("iki dakikada boşalmamalı: ${burned.displayedFuelRatio}",
            burned.displayedFuelRatio in 0.74f..0.79f)
        assertTrue("tüketim pozitif: ${burned.fuelFlowLitersPerHour}", burned.fuelFlowLitersPerHour > 0.0)
    }

    @Test
    fun fuelSliderDragRefillsTheTankAtEveryStep() {
        val model = VehicleSystemsModel()
        run(model, 10.0, rpm = 3_000.0, speedKmh = 60.0, fuel = 0.30f)

        // Compose sürgüsü değeri yüzde 1'lik adımlarla gönderir; eski 0.03
        // eşiği bu adımların hepsini yutuyor ve depo hiç dolmuyordu.
        var fuel = 0.30f
        var sample = model.update(step, 3_000.0, 10_000.0, 60.0, fuel, true)
        repeat(50) {
            fuel += 0.01f
            sample = model.update(step, 3_000.0, 10_000.0, 60.0, fuel, true)
        }
        assertEquals(0.80f, sample.displayedFuelRatio, 0.01f)
    }

    @Test
    fun moderateLoadStandstillCyclesTheFanWithoutPeggingTheGauge() {
        val model = VehicleSystemsModel(ambientCelsius = 24.0)
        val hot = run(model, 300.0, rpm = 6_000.0, speedKmh = 0.0, horsepower = 20.0)

        // 20 hp yükte duran bir motor fan açıp kapatarak 96-103 °C bandında
        // kalmalı; eski sabitler her motoru 135 °C tavanına yapıştırıyordu.
        assertTrue("dur-kalkta aşırı ısınmamalı: ${hot.coolantCelsius}",
            hot.coolantCelsius in 90.0..105.0)
    }

    @Test
    fun sustainedHeavyLoadStillReachesTheOverheatWarning() {
        val model = VehicleSystemsModel(ambientCelsius = 30.0)
        val hot = run(model, 300.0, rpm = 9_000.0, speedKmh = 0.0, horsepower = 35.0)

        // Uyarı ulaşılabilir olmalı: fanın kaldıramadığı yük gerçekten
        // 105 °C'yi geçer. Aksi hâlde hararet lambası ölü koddur.
        assertTrue("35 hp dururken hararet uyarısı: ${hot.coolantCelsius}",
            hot.coolantCelsius > VehicleSystemsModel.OVERHEAT_CELSIUS)
        assertTrue("model de aynı eşiği bildirir", hot.isOverheating)
    }

    @Test
    fun lowChargeAndLowOilHelpersGuardRealTelemetry() {
        // Simülasyon arıza uydurmaz; bu yardımcılar gerçek telemetri için
        // koruma. 0.0 bar da uyarıdır: eski `in 0.01..0.85` aralığı onu
        // kaçırıyordu.
        assertTrue(VehicleSystemsModel.isLowCharge(3_000.0, 12.1))
        assertTrue(VehicleSystemsModel.isLowOilPressure(3_000.0, 0.0))

        assertFalse(VehicleSystemsModel.isLowCharge(4_000.0, 14.0))
        assertFalse(VehicleSystemsModel.isLowOilPressure(4_000.0, 3.2))

        // Motor dururken yağ basıncı sıfırdır ama bu bir arıza değil,
        // kontak açık bekleme durumudur; ayrı lamba mantığı kapsar.
        assertFalse(VehicleSystemsModel.isLowOilPressure(0.0, 0.0))

        // Sensör hatası uyarı uydurmamalı.
        assertFalse(VehicleSystemsModel.isLowCharge(3_000.0, Double.NaN))
        assertFalse(VehicleSystemsModel.isLowOilPressure(3_000.0, Double.NaN))
    }

    @Test
    fun driverFuelSliderRefillsTheTankImmediately() {
        val model = VehicleSystemsModel()
        run(model, 30.0, rpm = 3_000.0, speedKmh = 60.0, fuel = 0.30f)
        val filled = model.update(step, 3_000.0, 10_000.0, 60.0, 0.90f, true)
        assertEquals(0.90f, filled.displayedFuelRatio, 0.01f)
    }

    @Test
    fun reserveAndCriticalStatesFollowTheDisplayedLevel() {
        val reserve = sample(0.12f)
        assertEquals(FuelReserveState.RESERVE, reserve.fuelReserveState)
        val critical = sample(0.05f)
        assertEquals(FuelReserveState.CRITICAL, critical.fuelReserveState)
        val normal = sample(0.55f)
        assertEquals(FuelReserveState.NORMAL, normal.fuelReserveState)
    }

    @Test
    fun hostileInputsNeverProduceNaNOrInfinity() {
        val model = VehicleSystemsModel()
        val sample = model.update(
            dtSec = Double.NaN,
            rpm = Double.NaN,
            redlineRpm = Double.NEGATIVE_INFINITY,
            speedKmh = Double.POSITIVE_INFINITY,
            fuelTankRatio = Float.NaN,
            ignitionOn = true,
            fuelCapacityLiters = Double.NaN,
            idleRpm = Double.NaN,
            horsepower = Double.NaN
        )
        assertTrue(sample.coolantCelsius.isFinite())
        assertTrue(sample.batteryVoltage.isFinite())
        assertTrue(sample.oilPressureBar.isFinite())
        assertTrue(sample.displayedSpeedKmh.isFinite())
        assertTrue(sample.fuelFlowLitersPerHour.isFinite())
        assertTrue(sample.displayedFuelRatio in 0f..1f)

        // Dış ortam sıcaklığı da bir sensör girdisidir; NaN tüm termal
        // denklemi NaN'a çevirip göstergeye taşımamalı.
        val nanAmbient = VehicleSystemsModel(Double.NaN)
        val nanSample = nanAmbient.update(step, 2_000.0, 10_000.0, 50.0, 0.5f, true)
        assertTrue(nanSample.coolantCelsius.isFinite())
    }

    @Test
    fun bikeChangeDoesNotSnapTheSpeedNeedleBackToZero() {
        val model = VehicleSystemsModel()
        run(model, 5.0, rpm = 3_000.0, speedKmh = 120.0)

        model.reset()
        val firstFrame = model.update(step, 3_000.0, 10_000.0, 100.0, 0.7f, true)
        assertTrue(
            "sıfırlama iğneyi 0'a düşürmemeli: ${firstFrame.displayedSpeedKmh}",
            firstFrame.displayedSpeedKmh > 60.0
        )
    }

    @Test
    fun ecuOwnedFuelFollowsTheMeasurementWithoutSnapping() {
        val model = VehicleSystemsModel()
        model.update(step, 3_000.0, 10_000.0, 60.0, 0.60f, true, fuelExternallyOwned = true)

        val first = model.update(
            step, 3_000.0, 10_000.0, 60.0, 0.599f, true, fuelExternallyOwned = true
        )
        assertTrue(
            "ECU ölçümü düşünce gösterge zıplamamalı: ${first.displayedFuelRatio}",
            first.displayedFuelRatio > 0.595f
        )

        var fuel = 0.599f
        var sample = first
        repeat(240) {
            fuel -= 0.0002f
            sample = model.update(
                step, 3_000.0, 10_000.0, 60.0, fuel, true, fuelExternallyOwned = true
            )
        }
        assertTrue(
            "gösterge ölçümü sönümle izlemeli: ${sample.displayedFuelRatio}",
            sample.displayedFuelRatio in 0.545f..0.600f
        )
    }

    private fun sample(fuel: Float) = VehicleSystemsSample(
        displayedSpeedKmh = 0.0,
        displayedFuelRatio = fuel,
        coolantCelsius = 90.0,
        batteryVoltage = 14.2,
        oilPressureBar = 3.0,
        radiatorFanActive = false,
        chargingSystemActive = true,
        fuelFlowLitersPerHour = 2.0,
        isCold = false,
        isOverheating = false
    )
}
