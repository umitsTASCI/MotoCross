//! The telemetry frame handed to the renderer.
//!
//! Field names and defaults mirror `VirtualEcuTelemetryOutput` in
//! `VirtualEcuPhysicsEngine.hpp` so the Kotlin bridge can be switched over one
//! field at a time during the migration.

use crate::bike::MAX_GEARS;

/// Number of doubles in the zero-GC JNI ring buffer ("39-Double Zero-GC JNI
/// Buffer" in the README). `TelemetryFrame::pack` writes exactly this many.
pub const TELEMETRY_SLOTS: usize = 39;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct TelemetryFrame {
    pub effective_tire_radius_mm: f64,
    pub slip_ratio_lambda: f64,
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
    /// Pack into the JNI ring-buffer layout, in order. The order is a contract:
    /// `NativeTelemetryEngineBridge.kt` reads by index, so append new slots at
    /// the end and bump `TELEMETRY_SLOTS` in the same commit.
    pub fn pack(&self) -> [f64; TELEMETRY_SLOTS] {
        let mut out = [0.0f64; TELEMETRY_SLOTS];
        out[0] = self.effective_tire_radius_mm;
        out[1] = self.slip_ratio_lambda;
        out[2..2 + MAX_GEARS].copy_from_slice(&self.kinematic_rpm_per_gear);
        out[10] = self.current_gear as f64;
        out[11] = bool_f64(self.is_neutral);
        out[12] = bool_f64(self.is_clutch_pulled);
        out[13] = self.transmission_state_code as f64;
        out[14] = self.actual_engine_rpm;
        out[15] = self.normalized_rpm_ratio;
        out[16] = self.peak_hold_rpm;
        out[17] = self.rpm_derivative_per_sec;
        out[18] = self.stage1_shift_rpm;
        out[19] = self.stage2_shift_rpm;
        out[20] = self.shift_light_state_code as f64;
        out[21] = bool_f64(self.shift_flash_phase_on);
        out[22] = bool_f64(self.full_color_inversion_active);
        out[23] = self.gear_shift_anim_progress as f64;
        out[24] = self.ignition_boot_phase_code as f64;
        out[25] = self.ignition_sweep_progress as f64;
        out[26] = self.night_mode_factor as f64;
        out[27] = self.estimated_wheel_hp;
        out[28] = self.estimated_wheel_torque_nm;
        out[29] = bool_f64(self.traction_control_active);
        out[30] = self.gear_confidence;
        out[31] = bool_f64(self.is_wheelie_active);
        out[32] = bool_f64(self.is_wheelie_summary_visible);
        out[33] = self.wheelie_angle_deg;
        out[34] = self.current_wheelie_duration_sec;
        out[35] = self.current_wheelie_distance_meters;
        out[36] = self.max_wheelie_angle_deg;
        out[37] = self.longest_wheelie_duration_sec;
        out[38] = self.longest_wheelie_distance_meters;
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
        let packed = TelemetryFrame::default().pack();
        assert!(packed.iter().all(|v| v.is_finite()));
    }

    #[test]
    fn the_pack_covers_every_slot() {
        let frame = TelemetryFrame {
            current_gear: 4,
            actual_engine_rpm: 7300.0,
            ..Default::default()
        };
        let packed = frame.pack();
        assert_eq!(packed.len(), TELEMETRY_SLOTS);
        assert_eq!(packed[10], 4.0);
        assert_eq!(packed[14], 7300.0);
        assert_eq!(packed[38], frame.longest_wheelie_distance_meters);
    }
}
