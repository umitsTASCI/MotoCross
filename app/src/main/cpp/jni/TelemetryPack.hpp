#pragma once

// The one writer of the 46-double telemetry pack.
//
// v6.0 moves the engine to Rust, but the *wire format* the renderer reads is
// still the contract in `docs/SHADOW_MODE.md` §2.2 and
// `NativeTelemetryEngineBridge.kt`: 46 slots, append-only. The C++ JNI bridge
// and the host parity harness therefore share this function instead of each
// composing the pack by hand. A slot that moves, or a fallback expression that
// drifts from `TelemetryFrame::write_jni` in Rust, changes exactly one file.
//
// Transport slots (0-3, 18-22, 40-45) are owned by the EKF and arrive in
// `TransportFrame`; the ECU slots come from `VirtualEcuTelemetryOutput`.

#include "../physics/VirtualEcuPhysicsEngine.hpp"

namespace oemcluster::jni {

/// EKF-owned values the ECU does not produce. Every field is written by the
/// caller from the *same frame* as `out`, never cached across frames.
struct TransportFrame {
    double true_speed_ms{0.0};
    double displayed_speed_kmh{0.0};
    double is_299_locked{0.0};
    double lean_angle_deg{0.0};
    double pitch_angle_deg{0.0};
    double longitudinal_accel_ms2{0.0};
    double lateral_accel_g{0.0};
    double longitudinal_jerk_ms3{0.0};
    double gnss_age_sec{1.0e9};
    double gnss_speed_accuracy_ms{0.0};
    double is_stationary{1.0};
    double speed_source_blend{0.0};
    double gnss_satellites{0.0};
    double gnss_horizontal_accuracy_m{99.0};
};

/// `pack` must point at `TELEMETRY_PACK_SIZE` (46) doubles.
inline void writeTelemetryPack(
    const oemcluster::physics::VirtualEcuTelemetryOutput& out,
    const TransportFrame& transport,
    double* pack
) {
    // Indices are frozen: `NativeTelemetryEngineBridge.kt` reads them by number.
    pack[0]  = transport.true_speed_ms;
    pack[1]  = transport.true_speed_ms * 3.6;
    // During the ignition self-test the speedometer shows a full-scale 299
    // sweep; the lock flag itself is separate (slot 3).
    pack[2]  = (out.ignitionBootPhaseCode == 2) ? 299.0 : transport.displayed_speed_kmh;
    pack[3]  = transport.is_299_locked;
    pack[4]  = out.actualEngineRpm;
    pack[5]  = out.normalizedRpmRatio;
    pack[6]  = out.peakHoldRpm;
    pack[7]  = out.rpmDerivativePerSec;
    pack[8]  = out.stage1ShiftRpm;
    pack[9]  = out.stage2ShiftRpm;
    pack[10] = static_cast<double>(out.shiftLightStateCode);
    pack[11] = out.shiftFlashPhaseOn ? 1.0 : 0.0;
    pack[12] = out.fullColorInversionActive ? 1.0 : 0.0;
    pack[13] = static_cast<double>(out.currentGear);
    pack[14] = out.isNeutral ? 1.0 : 0.0;
    pack[15] = out.isClutchPulled ? 1.0 : 0.0;
    pack[16] = static_cast<double>(out.transmissionStateCode);
    pack[17] = static_cast<double>(out.gearShiftAnimProgress);
    pack[18] = transport.lean_angle_deg;
    pack[19] = transport.pitch_angle_deg;
    pack[20] = transport.longitudinal_accel_ms2;
    pack[21] = transport.lateral_accel_g;
    pack[22] = transport.longitudinal_jerk_ms3;
    pack[23] = out.effectiveTireRadiusMm;
    pack[24] = out.slipRatioLambda;
    pack[25] = static_cast<double>(out.nightModeFactor);
    pack[26] = static_cast<double>(out.ignitionBootPhaseCode);
    pack[27] = static_cast<double>(out.ignitionSweepProgress);
    pack[28] = out.estimatedWheelHp;
    pack[29] = out.estimatedWheelTorqueNm;
    pack[30] = out.tractionControlActive ? 1.0 : 0.0;
    pack[31] = out.isWheelieActive ? 1.0 : 0.0;
    pack[32] = out.isWheelieSummaryVisible ? 1.0 : 0.0;
    pack[33] = out.wheelieAngleDeg;
    pack[34] = out.currentWheelieDurationSec;
    pack[35] = out.currentWheelieDistanceMeters;
    pack[36] = out.maxWheelieAngleDeg;
    pack[37] = out.longestWheelieDurationSec;
    pack[38] = out.longestWheelieDistanceMeters;
    pack[39] = out.gearConfidence;
    pack[40] = transport.gnss_age_sec;
    pack[41] = transport.gnss_speed_accuracy_ms;
    pack[42] = transport.is_stationary;
    pack[43] = transport.speed_source_blend;
    pack[44] = transport.gnss_satellites;
    pack[45] = transport.gnss_horizontal_accuracy_m;
}

} // namespace oemcluster::jni
