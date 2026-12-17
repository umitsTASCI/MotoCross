package com.oemcluster.pro.cockpit

import androidx.compose.runtime.Immutable
import com.oemcluster.pro.domain.BikeMechanicalProfile
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** MOTOR modunun 4 mühendislik alt sekmesi (Şartname §4.3). */
enum class MotorSubTab(val title: String, val shortCode: String) {
    SIMULATION("SİMÜLASYON", "2A"),
    GEARING("AKTARMA & WHAT-IF", "2B"),
    DYNO("DYNO & PERFORMANS", "2C"),
    CALIBRATION("KALİBRASYON", "2D"),
}

/** 2A Simülasyon test tezgahındaki 6 hazır senaryo makrosu. */
enum class SimulationScenario(
    val title: String,
    val detail: String,
    val targetSpeedKmh: Double,
    val targetGear: Int,
    val targetLeanDeg: Float,
    val targetWheelieDeg: Float,
    val brakePct: Float,
    val faultAlert: Boolean = false,
    val triggersCrashPreview: Boolean = false,
) {
    IDLE_WARMUP(
        title = "Rölanti & Isınma",
        detail = "1350 RPM · 64→88°C",
        targetSpeedKmh = 0.0,
        targetGear = 0,
        targetLeanDeg = 0f,
        targetWheelieDeg = 0f,
        brakePct = 0f,
    ),
    ZERO_TO_100(
        title = "0–100 Tam Gaz",
        detail = "1→2 Quick-Shift · WOT",
        targetSpeedKmh = 112.0,
        targetGear = 2,
        targetLeanDeg = 0f,
        targetWheelieDeg = 6.5f,
        brakePct = 0f,
    ),
    CANYON_TWISTY(
        title = "Virajlı Dağ Yolu",
        detail = "±44° Yatış · 3–4 Vites",
        targetSpeedKmh = 128.0,
        targetGear = 3,
        targetLeanDeg = -44f,
        targetWheelieDeg = 0f,
        brakePct = 0.15f,
    ),
    CITY_TURN_BY_TURN(
        title = "Şehir İçi Turn-by-Turn",
        detail = "52 km/h · Sağ Kavşak",
        targetSpeedKmh = 52.0,
        targetGear = 3,
        targetLeanDeg = 14f,
        targetWheelieDeg = 0f,
        brakePct = 0.1f,
    ),
    FAULT_MATRIX(
        title = "Arıza Matrisi",
        detail = "ABS · TC · Hararet Testi",
        targetSpeedKmh = 68.0,
        targetGear = 3,
        targetLeanDeg = 8f,
        targetWheelieDeg = 0f,
        brakePct = 0.45f,
        faultAlert = true,
    ),
    CRASH_ICE_PREVIEW(
        title = "Kaza & ICE Önizleme",
        detail = "Geri Sayım + Acil Kart",
        targetSpeedKmh = 0.0,
        targetGear = 0,
        targetLeanDeg = 68f,
        targetWheelieDeg = 0f,
        brakePct = 0f,
        triggersCrashPreview = true,
    ),
}

@Immutable
data class DynoPoint(
    val rpm: Int,
    val torqueNm: Float,
    val horsePower: Float,
)

@Immutable
data class DynoCurve(
    val points: List<DynoPoint>,
    val peakHp: Float,
    val peakHpRpm: Int,
    val peakTorqueNm: Float,
    val peakTorqueRpm: Int,
    val redlineRpm: Int,
)

@Immutable
data class SectorDelta(
    val sectorIndex: Int,
    val label: String,
    val splitSec: Double,
    val deltaSec: Double,
)

@Immutable
data class LapTelemetrySummary(
    val bestLapSec: Double,
    val currentLapSec: Double,
    val theoreticalBestSec: Double,
    val sectors: List<SectorDelta>,
)

enum class GearLearnState { WAITING, LEARNING, LEARNED }

@Immutable
data class GearLearnSlot(
    val gear: Int,
    val ratioDisplay: String,
    val confidencePct: Int,
    val state: GearLearnState,
)

enum class MountCalibPhase { READY, SAMPLING, LOCKED }

/**
 * Aktif motor profilinin dyno noktalarından önizleme eğrisi üretir.
 * // TODO(rust-ffi): road_dyno_curve_snapshot
 */
fun buildPreviewDynoCurve(profile: BikeMechanicalProfile): DynoCurve {
    val startRpm = profile.idleRpm.toInt().coerceAtLeast(1500)
    val endRpm = profile.revLimiterRpm.toInt().coerceAtLeast(startRpm + 2000)
    val steps = 20
    val points = ArrayList<DynoPoint>(steps + 1)
    var maxHp = 0f
    var maxHpRpm = profile.maxPowerRpm.toInt()
    var maxTq = 0f
    var maxTqRpm = profile.maxTorqueRpm.toInt()

    for (i in 0..steps) {
        val ratio = i.toFloat() / steps.toFloat()
        val rpm = (startRpm + ((endRpm - startRpm) * ratio)).toInt()
        val tqNm = profile.interpolateEngineTorqueNm(rpm.toDouble()).toFloat().coerceAtLeast(1f)
        val hp = ((tqNm * rpm) / 7127f).coerceAtLeast(0.5f)
        if (hp > maxHp) {
            maxHp = hp
            maxHpRpm = rpm
        }
        if (tqNm > maxTq) {
            maxTq = tqNm
            maxTqRpm = rpm
        }
        points.add(DynoPoint(rpm = rpm, torqueNm = tqNm, horsePower = hp))
    }

    return DynoCurve(
        points = points,
        peakHp = maxHp,
        peakHpRpm = maxHpRpm,
        peakTorqueNm = maxTq,
        peakTorqueRpm = maxTqRpm,
        redlineRpm = profile.redlineRpm.toInt(),
    )
}

/**
 * 32-bantlı akustik FFT önizleme genliği üretir (0..1).
 * // TODO(rust-ffi): audio_fft_spectrum_bands
 */
fun buildPreviewFftBands(
    rpmRatio: Float,
    active: Boolean,
    bandCount: Int = 32,
): List<Float> {
    if (bandCount <= 0) return emptyList()
    val norm = rpmRatio.coerceIn(0.05f, 1.0f)
    val fundamentalBand = (norm * (bandCount * 0.42f)).coerceIn(1f, (bandCount - 4).toFloat())
    val secondHarmonic = (fundamentalBand * 1.9f).coerceAtMost((bandCount - 1).toFloat())
    val baseFloor = if (active) 0.14f else 0.04f

    return List(bandCount) { idx ->
        val d1 = kotlin.math.abs(idx - fundamentalBand)
        val d2 = kotlin.math.abs(idx - secondHarmonic)
        val peak1 = max(0f, 1f - d1 / 2.6f) * (0.55f + norm * 0.45f)
        val peak2 = max(0f, 1f - d2 / 3.2f) * (0.35f + norm * 0.35f)
        val ripple = 0.05f * (1f + sin((idx + norm * 12f) * PI.toFloat() * 0.35f))
        val level = if (active) baseFloor + peak1 + peak2 + ripple else baseFloor + ripple * 0.3f
        level.coerceIn(0.03f, 1.0f)
    }
}

/**
 * GPS vites otomatik öğrenme yuvalarını aktif şanzıman dişlilerinden başlatır.
 * // TODO(rust-ffi): gear_autolearn_status
 */
fun buildInitialGearSlots(profile: BikeMechanicalProfile): List<GearLearnSlot> {
    val count = profile.effectiveGearCount.coerceIn(1, 8)
    return (1..count).map { gear ->
        val ratio = profile.gearRatios.getOrNull(gear - 1) ?: 1.0
        val learned = gear <= 3
        GearLearnSlot(
            gear = gear,
            ratioDisplay = "%.2f:1".format(ratio),
            confidencePct = if (learned) 98 - gear * 2 else 0,
            state = if (learned) GearLearnState.LEARNED else GearLearnState.WAITING,
        )
    }
}

/**
 * Offline 3-sektör tur zamanlayıcı önizlemesi.
 * // TODO(rust-ffi): lap_timer_summary
 */
fun buildPreviewLapSummary(): LapTelemetrySummary = LapTelemetrySummary(
    bestLapSec = 112.48,
    currentLapSec = 112.14,
    theoreticalBestSec = 111.72,
    sectors = listOf(
        SectorDelta(sectorIndex = 1, label = "S1", splitSec = 36.42, deltaSec = -0.18),
        SectorDelta(sectorIndex = 2, label = "S2", splitSec = 41.10, deltaSec = +0.09),
        SectorDelta(sectorIndex = 3, label = "S3", splitSec = 34.62, deltaSec = -0.25),
    ),
)
