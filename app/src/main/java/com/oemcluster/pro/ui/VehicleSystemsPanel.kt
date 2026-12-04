package com.oemcluster.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oemcluster.pro.domain.EngineOperatingState
import com.oemcluster.pro.domain.UnifiedTelemetryState
import java.util.Locale

/**
 * Control Center → Sürüş ve Performans: Rust ECU v6'nın ürettiği canlı araç
 * sistemleri. Gösterge paneli bu değerleri kadranda çizer; bu kart aynı
 * telemetriyi sayısal olarak okur, böylece sürücü bir arızayı kadrandan
 * okumak zorunda kalmadan teşhis edebilir.
 *
 * Değerlerin hiçbiri burada hesaplanmaz: kart yalnızca
 * [UnifiedTelemetryState] alanlarını biçimlendirir. Eşikler ve uyarılar
 * `VehicleSystemsModel` / `GaugeRenderKit` içinde tek yerde durur.
 */
@Composable
fun VehicleSystemsPanel(telemetry: UnifiedTelemetryState) {
    val engineColor = when (telemetry.engineOperatingState) {
        EngineOperatingState.OVERHEATED -> CcColors.red
        EngineOperatingState.CRANKING -> CcColors.gold
        EngineOperatingState.FAST_IDLE -> CcColors.gold
        EngineOperatingState.OFF -> CcColors.muted
        EngineOperatingState.IDLE -> CcColors.cyan
        EngineOperatingState.RUNNING -> CcColors.green
    }
    CcPanel(
        title = "CANLI ARAÇ SİSTEMLERİ",
        subtitle = "RUST ECU v6 · MOTOR · YAKIT · LASTİK · BAKIM · PERFORMANS"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            // ---- motor ve elektrik -----------------------------------------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "MOTOR DURUMU",
                    engineStateLabel(telemetry.engineOperatingState),
                    "",
                    engineColor,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "SOĞUTMA SUYU",
                    format(telemetry.coolantTempCelsius, 0),
                    "°C",
                    if (telemetry.coolantTemperatureWarning) CcColors.red else CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "YAĞ BASINCI",
                    format(telemetry.oilPressureBar, 1),
                    "bar",
                    if (telemetry.oilPressureWarning) CcColors.red else CcColors.green,
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "AKÜ",
                    format(telemetry.batteryVoltage, 1),
                    "V",
                    if (telemetry.batteryWarning) CcColors.red else CcColors.green,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ŞARJ / SOC",
                    format(telemetry.batteryStateOfChargePercent, 0),
                    "%",
                    if (telemetry.chargingSystemActive) CcColors.green else CcColors.gold,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "RADYATÖR FANI",
                    if (telemetry.radiatorFanActive) "AÇIK" else "KAPALI",
                    "",
                    if (telemetry.radiatorFanActive) CcColors.orange else CcColors.muted,
                    Modifier.weight(1f)
                )
            }
            Text(
                text = "Motor yükü %${format(telemetry.engineLoadPercent, 0)} · gaz %${
                    format(telemetry.throttlePercent, 0)
                } · yağ ${format(telemetry.oilTempCelsius, 0)} °C · emme ${
                    format(telemetry.intakeAirTempCelsius, 0)
                } °C · egzoz ${format(telemetry.exhaustTempCelsius, 0)} °C · şanzıman ${
                    format(telemetry.gearboxTempCelsius, 0)
                } °C · MAP ${format(telemetry.mapKpa, 0)} kPa · lambda ${format(telemetry.lambdaAfr, 2)}",
                color = CcColors.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp
            )

            // ---- yakıt ve menzil -------------------------------------------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "DEPO",
                    format(telemetry.fuelLevelLiters, 1),
                    "L",
                    if (telemetry.lowFuelWarning) CcColors.red else CcColors.gold,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "MENZİL",
                    format(telemetry.fuelRangeKm, 0),
                    "km",
                    if (telemetry.lowFuelWarning) CcColors.red else CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ANLIK",
                    format(telemetry.fuelEconomyLPer100Km, 1),
                    "L/100",
                    CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ORTALAMA",
                    format(telemetry.averageEconomyLPer100Km, 1),
                    "L/100",
                    CcColors.muted,
                    Modifier.weight(1f)
                )
            }
            Text(
                text = "Anlık tüketim ${format(telemetry.fuelConsumptionLph, 2)} L/sa · yakıt basıncı ${
                    format(telemetry.fuelPressureBar, 1)
                } bar · ortam ${format(telemetry.ambientTempCelsius, 0)} °C · rakım ${
                    format(telemetry.altitudeMeters, 0)
                } m · atmosfer ${format(telemetry.ambientPressureKpa, 0)} kPa",
                color = CcColors.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp
            )

            // ---- lastik ve fren --------------------------------------------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "ÖN LASTİK",
                    format(telemetry.tireFrontPressureBar, 2),
                    "bar",
                    if (telemetry.tirePressureWarning) CcColors.red else CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ARKA LASTİK",
                    format(telemetry.tireRearPressureBar, 2),
                    "bar",
                    if (telemetry.tirePressureWarning) CcColors.red else CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ÖN FREN",
                    format(telemetry.brakeFrontTempCelsius, 0),
                    "°C",
                    if (telemetry.brakeTemperatureWarning) CcColors.red else CcColors.green,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ARKA FREN",
                    format(telemetry.brakeRearTempCelsius, 0),
                    "°C",
                    if (telemetry.brakeTemperatureWarning) CcColors.red else CcColors.green,
                    Modifier.weight(1f)
                )
            }
            Text(
                text = "Lastik sıcaklığı ön ${format(telemetry.tireFrontTempCelsius, 0)} °C / arka ${
                    format(telemetry.tireRearTempCelsius, 0)
                } °C · basınçlar 20 °C referansına göre sıcaklıkla yükselir.",
                color = CcColors.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp
            )

            // ---- aşınma ve bakım -------------------------------------------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "DEBRİYAJ",
                    format(telemetry.clutchWearPercent, 1),
                    "%",
                    wearColor(telemetry.clutchWearPercent),
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ZİNCİR",
                    format(telemetry.chainWearPercent, 1),
                    "%",
                    wearColor(telemetry.chainWearPercent),
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "FREN BALATASI",
                    format(telemetry.brakePadWearPercent, 1),
                    "%",
                    wearColor(telemetry.brakePadWearPercent),
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "BAKIM",
                    format(telemetry.serviceRemainingKm, 0),
                    "km",
                    if (telemetry.serviceDueWarning) CcColors.red else CcColors.green,
                    Modifier.weight(1f)
                )
            }
            Text(
                text = "Bakım ilerlemesi %${format(telemetry.serviceProgress * 100.0, 0)} · motor saati ${
                    format(telemetry.engineHours, 1)
                } sa · günlük yol ${format(telemetry.tripDistanceKm, 1)} km · odometre ${
                    format(telemetry.odometerKm, 0)
                } km",
                color = CcColors.muted,
                fontSize = 9.sp,
                lineHeight = 13.sp
            )

            // ---- performans bilgisayarı ------------------------------------
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "TEPE HIZ",
                    format(telemetry.topSpeedKmh, 0),
                    "km/s",
                    CcColors.orange,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "0-100",
                    formatSeconds(telemetry.zeroToHundredSec),
                    "s",
                    CcColors.gold,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "0-60 MPH",
                    formatSeconds(telemetry.zeroToSixtyMphSec),
                    "s",
                    CcColors.gold,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "1/4 MİL",
                    formatSeconds(telemetry.quarterMileSec),
                    "s",
                    CcColors.gold,
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "TÜNEL HIZI",
                    format(telemetry.quarterMileTrapKmh, 0),
                    "km/s",
                    CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "YANAL G",
                    format(telemetry.peakLateralG, 2),
                    "g",
                    CcColors.cyan,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "İVME G",
                    format(telemetry.peakAccelG, 2),
                    "g",
                    CcColors.green,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "FREN G",
                    format(telemetry.peakBrakingG, 2),
                    "g",
                    CcColors.red,
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CcStatTile(
                    "ANLIK GÜÇ",
                    format(telemetry.instantPowerHp, 1),
                    "hp",
                    CcColors.orange,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "ANLIK TORK",
                    format(telemetry.instantTorqueNm, 1),
                    "Nm",
                    CcColors.orange,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "TEKER GÜCÜ",
                    format(telemetry.estimatedWheelHorsepower, 1),
                    "hp",
                    CcColors.muted,
                    Modifier.weight(1f)
                )
                CcStatTile(
                    "TEKER TORKU",
                    format(telemetry.estimatedWheelTorqueNm, 1),
                    "Nm",
                    CcColors.muted,
                    Modifier.weight(1f)
                )
            }

            if (telemetry.warningMask != 0 || telemetry.checkEngineWarning) {
                val active = activeWarnings(telemetry)
                if (active.isNotEmpty()) {
                    Text(
                        text = "AKTİF UYARILAR · ${active.joinToString(" · ")}",
                        color = CcColors.red,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(CcColors.red.copy(alpha = 0.10f))
                            .padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

private fun engineStateLabel(state: EngineOperatingState): String = when (state) {
    EngineOperatingState.OFF -> "KAPALI"
    EngineOperatingState.CRANKING -> "MARŞ"
    EngineOperatingState.FAST_IDLE -> "SOĞUK RÖLANTİ"
    EngineOperatingState.IDLE -> "RÖLANTİ"
    EngineOperatingState.RUNNING -> "ÇALIŞIYOR"
    EngineOperatingState.OVERHEATED -> "AŞIRI ISINDI"
}

private fun wearColor(percent: Double): Color = when {
    percent >= 80.0 -> CcColors.red
    percent >= 55.0 -> CcColors.gold
    else -> CcColors.green
}

private fun activeWarnings(telemetry: UnifiedTelemetryState): List<String> = buildList {
    if (telemetry.lowFuelWarning) add("YAKIT")
    if (telemetry.coolantTemperatureWarning) add("HARARET")
    if (telemetry.oilPressureWarning) add("YAĞ")
    if (telemetry.batteryWarning) add("ŞARJ")
    if (telemetry.tirePressureWarning) add("LASTİK")
    if (telemetry.brakeTemperatureWarning) add("FREN")
    if (telemetry.serviceDueWarning) add("BAKIM")
    if (telemetry.checkEngineWarning) add("MOTOR")
}

/** Sabit ondalık biçim; ölçülemeyen (0 veya NaN) değer "—" olur. */
private fun format(value: Double, decimals: Int): String {
    if (!value.isFinite() || value == 0.0) return "—"
    return String.format(Locale.US, "%.${decimals}f", value)
}

private fun formatSeconds(value: Double): String =
    if (value > 0.0 && value.isFinite()) String.format(Locale.US, "%.2f", value) else "—"
