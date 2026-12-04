//! The telemetry frame and the real JNI slot contract.
//!
//! Field names and defaults mirror `VirtualEcuTelemetryOutput` in
//! `VirtualEcuPhysicsEngine.hpp`. The packed layout mirrors
//! `TelemetryJniBridge.cpp` **exactly**, including the EKF/GNSS slots the Rust
//! core does not own yet: the FFI layer fills those from the P1 EKF and calls
//! [`TelemetryFrame::write_jni`], so the Kotlin reader never notices the switch.
//!
//! The array is 46 doubles, not 39: the README and the old pack comment were
//! stale, and the C++ bridge is the source of truth (`TELEMETRY_PACK_SIZE`).

use crate::bike::MAX_GEARS;

/// Number of doubles in the zero-GC JNI buffer (`TELEMETRY_PACK_SIZE` in
/// `TelemetryJniBridge.cpp`).
pub const TELEMETRY_SLOTS: usize = 46;

/// The slots the ECU does not produce: speed fusion, attitude, jerk and GNSS
/// quality. In the C++ app these come from `StrapdownINS15StateEKF`; in the
/// migration they arrive from the P1 Rust EKF or from the existing C++ EKF
/// during shadow mode.
#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct JniInputs {
    /// Slot 0.
    pub true_speed_ms: f64,
    /// Slot 1.
    pub true_speed_kmh: f64,
    /// Slot 2, unless the ignition sweep is in phase 2 (then the bridge forces
    /// 299.0, exactly like the C++ code).
    pub displayed_speed_kmh: f64,
    /// Slot 3.
    pub is_299_locked: bool,
    /// Slot 18.
    pub lean_angle_deg: f64,
    /// Slot 19.
    pub pitch_angle_deg: f64,
    /// Slot 20.
    pub longitudinal_accel_ms2: f64,
    /// Slot 21, already divided by g.
    pub lateral_accel_g: f64,
    /// Slot 22.
    pub longitudinal_jerk_ms3: f64,
    /// Slot 40.
    pub gnss_age_sec: f64,
    /// Slot 41.
    pub gnss_speed_accuracy_ms: f64,
    /// Slot 42.
    pub is_stationary: bool,
    /// Slot 43.
    pub speed_source_blend: f64,
    /// Slot 44.
    pub gnss_satellites: i32,
    /// Slot 45.
    pub gnss_horizontal_accuracy_m: f64,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct TelemetryFrame {
    pub effective_tire_radius_mm: f64,
    pub slip_ratio_lambda: f64,
    /// Diagnostic only: not part of the JNI pack (the Kotlin side recomputes
    /// nothing; the C++ bridge never exported this ladder either).
    pub kinematic_rpm_per_gear: [f64; MAX_GEARS],

    pub current_gear: u8,
    pub is_neutral: bool,
    pub is_clutch_pulled: bool,
    /// 0 Neutral, 1 Engaged, 2 Upshift, 3 Downshift, 4 ClutchIn.
    pub transmission_state_code: i32,

    pub actual_engine_rpm: f64,
    pub normalized_rpm_ratio: f64,
    pub peak_hold_rpm: f64,
    pub rpm_derivative_per_sec: f64,

    pub stage1_shift_rpm: f64,
    pub stage2_shift_rpm: f64,
    /// 0 Normal, 1 Stage1, 2 Stage2 (8 Hz), 3 OverRev (12 Hz).
    pub shift_light_state_code: i32,
    pub shift_flash_phase_on: bool,
    pub full_color_inversion_active: bool,

    pub gear_shift_anim_progress: f32,
    /// 1 Logo, 2 SweepUp, 3 SweepDown, 4 Live.
    pub ignition_boot_phase_code: i32,
    pub ignition_sweep_progress: f32,
    pub night_mode_factor: f32,

    pub estimated_wheel_hp: f64,
    pub estimated_wheel_torque_nm: f64,
    pub traction_control_active: bool,
    pub gear_confidence: f64,

    pub is_wheelie_active: bool,
    pub is_wheelie_summary_visible: bool,
    pub wheelie_angle_deg: f64,
    pub current_wheelie_duration_sec: f64,
    pub current_wheelie_distance_meters: f64,
    pub max_wheelie_angle_deg: f64,
    pub longest_wheelie_duration_sec: f64,
    pub longest_wheelie_distance_meters: f64,
}

impl Default for TelemetryFrame {
    fn default() -> Self {
        Self {
            effective_tire_radius_mm: 306.9,
            slip_ratio_lambda: 0.0,
            kinematic_rpm_per_gear: [0.0; MAX_GEARS],
            current_gear: 0,
            is_neutral: true,
            is_clutch_pulled: false,
            transmission_state_code: 0,
            actual_engine_rpm: 1450.0,
            normalized_rpm_ratio: 0.145,
            peak_hold_rpm: 1450.0,
            rpm_derivative_per_sec: 0.0,
            stage1_shift_rpm: 8800.0,
            stage2_shift_rpm: 9800.0,
            shift_light_state_code: 0,
            shift_flash_phase_on: false,
            full_color_inversion_active: false,
            gear_shift_anim_progress: 1.0,
            ignition_boot_phase_code: 4,
            ignition_sweep_progress: 1.0,
            night_mode_factor: 1.0,
            estimated_wheel_hp: 0.0,
            estimated_wheel_torque_nm: 0.0,
            traction_control_active: false,
            gear_confidence: 0.65,
            is_wheelie_active: false,
            is_wheelie_summary_visible: false,
            wheelie_angle_deg: 0.0,
            current_wheelie_duration_sec: 0.0,
            current_wheelie_distance_meters: 0.0,
            max_wheelie_angle_deg: 0.0,
            longest_wheelie_duration_sec: 0.0,
            longest_wheelie_distance_meters: 0.0,
        }
    }
}

impl TelemetryFrame {
    /// Writes the 46-slot JNI pack into `out` without allocating. Returns
    /// `false` (and writes nothing) if the buffer is too short.
    ///
    /// Slot order is a contract: `NativeTelemetryEngineBridge.kt` reads by
    /// index. Append new slots at the end and bump `TELEMETRY_SLOTS` in the
    /// same commit.
    pub fn write_jni(&self, input: &JniInputs, out: &mut [f64]) -> bool {
        if out.len() < TELEMETRY_SLOTS {
            return false;
        }
        out[0] = input.true_speed_ms;
        out[1] = input.true_speed_kmh;
        out[2] = if self.ignition_boot_phase_code == 2 {
            299.0
        } else {
            input.displayed_speed_kmh
        };
        out[3] = bool_f64(input.is_299_locked);
        out[4] = self.actual_engine_rpm;
        out[5] = self.normalized_rpm_ratio;
        out[6] = self.peak_hold_rpm;
        out[7] = self.rpm_derivative_per_sec;
        out[8] = self.stage1_shift_rpm;
        out[9] = self.stage2_shift_rpm;
        out[10] = self.shift_light_state_code as f64;
        out[11] = bool_f64(self.shift_flash_phase_on);
        out[12] = bool_f64(self.full_color_inversion_active);
        out[13] = self.current_gear as f64;
        out[14] = bool_f64(self.is_neutral);
        out[15] = bool_f64(self.is_clutch_pulled);
        out[16] = self.transmission_state_code as f64;
        out[17] = self.gear_shift_anim_progress as f64;
        out[18] = input.lean_angle_deg;
        out[19] = input.pitch_angle_deg;
        out[20] = input.longitudinal_accel_ms2;
        out[21] = input.lateral_accel_g;
        out[22] = input.longitudinal_jerk_ms3;
        out[23] = self.effective_tire_radius_mm;
        out[24] = self.slip_ratio_lambda;
        out[25] = self.night_mode_factor as f64;
        out[26] = self.ignition_boot_phase_code as f64;
        out[27] = self.ignition_sweep_progress as f64;
        out[28] = self.estimated_wheel_hp;
        out[29] = self.estimated_wheel_torque_nm;
        out[30] = bool_f64(self.traction_control_active);
        out[31] = bool_f64(self.is_wheelie_active);
        out[32] = bool_f64(self.is_wheelie_summary_visible);
        out[33] = self.wheelie_angle_deg;
        out[34] = self.current_wheelie_duration_sec;
        out[35] = self.current_wheelie_distance_meters;
        out[36] = self.max_wheelie_angle_deg;
        out[37] = self.longest_wheelie_duration_sec;
        out[38] = self.longest_wheelie_distance_meters;
        out[39] = self.gear_confidence;
        out[40] = input.gnss_age_sec;
        out[41] = input.gnss_speed_accuracy_ms;
        out[42] = bool_f64(input.is_stationary);
        out[43] = input.speed_source_blend;
        out[44] = input.gnss_satellites.max(0) as f64;
        out[45] = input.gnss_horizontal_accuracy_m;
        true
    }

    /// Convenience for tests and desktop tools. The FFI path uses `write_jni`
    /// so it never builds an array on the stack in the hot loop.
    pub fn pack_jni(&self, input: &JniInputs) -> [f64; TELEMETRY_SLOTS] {
        let mut out = [0.0f64; TELEMETRY_SLOTS];
        let wrote = self.write_jni(input, &mut out);
        debug_assert!(wrote);
        out
    }
}

fn bool_f64(value: bool) -> f64 {
    if value {
        1.0
    } else {
        0.0
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_default_is_finite() {
        let packed = TelemetryFrame::default().pack_jni(&JniInputs::default());
        assert!(packed.iter().all(|v| v.is_finite()));
    }

    #[test]
    fn the_pack_covers_every_slot_in_the_cpp_order() {
        let frame = TelemetryFrame {
            current_gear: 4,
            actual_engine_rpm: 7300.0,
            stage2_shift_rpm: 9600.0,
            night_mode_factor: 0.25,
            estimated_wheel_hp: 41.5,
            gear_confidence: 0.92,
            ..Default::default()
        };
        let input = JniInputs {
            true_speed_ms: 22.5,
            displayed_speed_kmh: 81.0,
            lean_angle_deg: 31.0,
            gnss_satellites: 12,
            gnss_horizontal_accuracy_m: 1.8,
            ..Default::default()
        };
        let packed = frame.pack_jni(&input);
        assert_eq!(packed.len(), TELEMETRY_SLOTS);
        assert_eq!(packed[0], 22.5);
        assert_eq!(packed[2], 81.0);
        assert_eq!(packed[4], 7300.0);
        assert_eq!(packed[9], 9600.0);
        assert_eq!(packed[13], 4.0);
        assert_eq!(packed[18], 31.0);
        assert_eq!(packed[25], 0.25);
        assert_eq!(packed[28], 41.5);
        assert_eq!(packed[38], frame.longest_wheelie_distance_meters);
        assert_eq!(packed[39], 0.92);
        assert_eq!(packed[44], 12.0);
        assert_eq!(packed[45], 1.8);
    }

    #[test]
    fn the_ignition_sweep_forces_299_into_the_displayed_speed_slot() {
        let frame = TelemetryFrame {
            ignition_boot_phase_code: 2,
            ..Default::default()
        };
        let packed = frame.pack_jni(&JniInputs {
            displayed_speed_kmh: 87.0,
            ..Default::default()
        });
        assert_eq!(packed[2], 299.0);

        let live = TelemetryFrame {
            ignition_boot_phase_code: 4,
            ..Default::default()
        };
        let packed = live.pack_jni(&JniInputs {
            displayed_speed_kmh: 87.0,
            ..Default::default()
        });
        assert_eq!(packed[2], 87.0);
    }

    #[test]
    fn a_short_buffer_is_rejected_without_writing() {
        let frame = TelemetryFrame::default();
        let mut out = [7.0f64; TELEMETRY_SLOTS - 1];
        assert!(!frame.write_jni(&JniInputs::default(), &mut out));
        assert!(out.iter().all(|v| (*v - 7.0).abs() < f64::EPSILON));
    }

    #[test]
    fn negative_satellite_counts_are_not_exported() {
        let packed = TelemetryFrame::default().pack_jni(&JniInputs {
            gnss_satellites: -5,
            ..Default::default()
        });
        assert_eq!(packed[44], 0.0);
    }
}
