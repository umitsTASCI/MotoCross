package com.oemcluster.pro.cockpit

import androidx.compose.runtime.Immutable
import com.oemcluster.pro.domain.ShiftLightState

/**
 * Üst vites uyarı şeridi ve soğuk motor sanal redline durumu.
 *
 * Motor ısısı < 65 °C iken sanal redline geçici olarak aşağı çekilir
 * (`0.62f` @ <= 20 °C → `realRedlineNorm` @ >= 65 °C) ve ısı yükseldikçe
 * gerçek redline'a doğru kayar.
 */
@Immutable
data class ShiftLightBarState(
    val rpmNorm: Float,
    val coldRedlineNorm: Float,
    val realRedlineNorm: Float,
    val isColdEngine: Boolean,
    val stage: ShiftLightState,
    val flashOn: Boolean,
)

fun computeShiftLightBar(
    rpmNorm: Float,
    coolantTempC: Double,
    realRedlineNorm: Float,
    shiftState: ShiftLightState,
    flashPhaseOn: Boolean,
    reduceMotion: Boolean,
): ShiftLightBarState {
    val safeReal = realRedlineNorm.coerceIn(0.65f, 0.96f)
    val isCold = coolantTempC < 65.0
    val coldMin = 0.62f.coerceAtMost(safeReal)
    val coldRedline = if (isCold) {
        val warmFrac = ((coolantTempC - 20.0) / 45.0).toFloat().coerceIn(0f, 1f)
        coldMin + (safeReal - coldMin) * warmFrac
    } else {
        safeReal
    }
    val flash = !reduceMotion && flashPhaseOn &&
        (shiftState == ShiftLightState.STAGE_2_SHIFT_NOW || shiftState == ShiftLightState.OVER_REV_LIMITER)
    return ShiftLightBarState(
        rpmNorm = rpmNorm.coerceIn(0f, 1f),
        coldRedlineNorm = coldRedline,
        realRedlineNorm = safeReal,
        isColdEngine = isCold,
        stage = shiftState,
        flashOn = flash,
    )
}

enum class TurnDirection {
    RIGHT, LEFT, STRAIGHT, SHARP_RIGHT, SHARP_LEFT, ROUNDABOUT, UTURN, ARRIVED
}

@Immutable
data class GpxCornerAlert(
    val direction: TurnDirection,
    val distanceM: Int,
    val recommendedSpeedKmh: Int,
    val isBlindCorner: Boolean,
)

@Immutable
data class BannerDisplay(
    val direction: TurnDirection,
    val primaryText: String,
    val secondaryText: String,
    val isAlert: Boolean,
)

@Immutable
data class TurnByTurnState(
    val hasRoute: Boolean,
    val direction: TurnDirection = TurnDirection.RIGHT,
    val distanceM: Int = 950,
    val maneuverText: String = "SAĞA DÖN",
    val cornerAlert: GpxCornerAlert? = null,
    val avgSpeedKmh: Int = 0,
    val elapsedSec: Int = 0,
    val peakLeanDeg: Int = 0,
    val reserveWarning: Boolean = false,
) {
    /** Kör viraj radarı mesafe <= 300 m iken normal rota/özet bilgisinin önüne geçer. */
    fun activeBanner(): BannerDisplay {
        val alert = cornerAlert
        if (alert != null && alert.isBlindCorner && alert.distanceM <= 300) {
            val side = if (alert.direction == TurnDirection.SHARP_LEFT || alert.direction == TurnDirection.LEFT) "SOL" else "SAĞ"
            return BannerDisplay(
                direction = alert.direction,
                primaryText = "SERT $side VİRAJ · ${alert.distanceM} m",
                secondaryText = "ÖNERİLEN ${alert.recommendedSpeedKmh} km/h",
                isAlert = true,
            )
        }
        if (hasRoute) {
            return BannerDisplay(
                direction = direction,
                primaryText = "$distanceM m · $maneuverText",
                secondaryText = "ORT $avgSpeedKmh km/h · PİK ${peakLeanDeg}°",
                isAlert = distanceM < 200,
            )
        }
        val min = elapsedSec / 60
        val sec = elapsedSec % 60
        val timeStr = "%02d:%02d".format(min, sec)
        val warn = if (reserveWarning) " · YAKIT REZERV" else ""
        return BannerDisplay(
            direction = TurnDirection.STRAIGHT,
            primaryText = "ORT $avgSpeedKmh km/h · $timeStr",
            secondaryText = "PİK YATIŞ ${peakLeanDeg}°$warn",
            isAlert = reserveWarning,
        )
    }
}

@Immutable
data class ReplayBarState(
    val active: Boolean = false,
    val playing: Boolean = false,
    val progress: Float = 0f,
    val speedMultiplier: Float = 1f,
    val elapsedText: String = "00:00",
    val totalText: String = "00:00",
)

@Immutable
data class IceCardData(
    val riderName: String = "SÜRÜCÜ",
    val bloodType: String = "A Rh+",
    val allergies: String = "BİLİNEN ALERJİ YOK",
    val medications: String = "YOK",
    val emergencyPhone1: String = "112 ACİL",
    val emergencyPhone2: String = "",
    val organDonor: Boolean = false,
    val lastGpsCoords: String = "GPS BEKLENİYOR",
)

sealed interface CrashCountdownState {
    data object Idle : CrashCountdownState
    data class CountingDown(val secondsLeft: Int, val totalSeconds: Int) : CrashCountdownState
    data object IceActive : CrashCountdownState
}

/** Saf kaza geri sayımı ve Acil Durum (ICE) kartı durum makinesi. */
class CrashCountdownController(private val countdownSeconds: Int = 15) {
    var state: CrashCountdownState = CrashCountdownState.Idle
        private set

    fun trigger() {
        if (state == CrashCountdownState.Idle) {
            state = CrashCountdownState.CountingDown(countdownSeconds.coerceAtLeast(1), countdownSeconds.coerceAtLeast(1))
        }
    }

    fun tickSecond() {
        val cur = state as? CrashCountdownState.CountingDown ?: return
        state = if (cur.secondsLeft <= 1) {
            CrashCountdownState.IceActive
        } else {
            cur.copy(secondsLeft = cur.secondsLeft - 1)
        }
    }

    fun cancel() {
        state = CrashCountdownState.Idle
    }

    fun dismissIce() {
        state = CrashCountdownState.Idle
    }
}
