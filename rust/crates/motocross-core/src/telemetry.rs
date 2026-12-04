//! One telemetry frame and the exact JNI pack layout.
//!
//! The first 46 slots are the v5 contract and must never move: the Kotlin
//! bridge reads them by index. Everything after slot 45 is the v6 extension,
//! so an old APK keeps working against a new library and a new APK degrades
//! gracefully if it ever meets an old `.so`.

use crate::config::EngineState;
use crate::ecu::{EcuOutput, WarningLamps};

pub const LEGACY_PACK_SIZE: usize = 46;
pub const TELEMETRY_PACK_SIZE: usize = 107;

#[derive(Clone, Debug, Default)]
pub struct TelemetryFrame {
    pub true_speed_ms: f64,
    pub true_speed_kmh: f64,
    pub displayed_speed_kmh: f64,
    pub is_299_locked: bool,
    pub ecu: EcuOutput,
    pub lean_angle_deg: f64,
    pub pitch_angle_deg: f64,
    pub longitudinal_accel_ms2: f64,
    pub lateral_g: f64,
    pub jerk_ms3: f64,
    pub gnss_age_sec: f64,
    pub gnss_speed_accuracy_ms: f64,
    pub is_stationary: bool,
    pub speed_source_blend: f64,
    pub gnss_satellites: i32,
    pub gnss_horizontal_accuracy_m: f64,
    pub ambient_temp_c: f64,
    pub ambient_pressure_kpa: f64,
    pub altitude_m: f64,
    pub fuel_consumption_lph: f64,
    pub warnings: WarningLamps,
    pub warning_mask: u32,
    pub engine_state: EngineState,
}

impl TelemetryFrame {
    /// Writes the frame into a pre-allocated double buffer. Zero allocation.
    pub fn write_to(&self, out: &mut [f64]) {
        if out.len() < TELEMETRY_PACK_SIZE {
            return;
        }
        let e = &self.ecu;
        let pack = [
            self.true_speed_ms,
            self.true_speed_kmh,
            self.displayed_speed_kmh,
            if self.is_299_locked { 1.0 } else { 0.0 },
            e.actual_engine_rpm,
            e.normalized_rpm_ratio,
            e.peak_hold_rpm,
            e.rpm_derivative_per_sec,
            e.stage1_shift_rpm,
            e.stage2_shift_rpm,
            e.shift_light_state_code as f64,
            if e.shift_flash_phase_on { 1.0 } else { 0.0 },
            if e.full_color_inversion_active {
                1.0
            } else {
                0.0
            },
            e.current_gear as f64,
            if e.is_neutral { 1.0 } else { 0.0 },
            if e.is_clutch_pulled { 1.0 } else { 0.0 },
            e.transmission_state_code as f64,
            e.gear_shift_anim_progress as f64,
            self.lean_angle_deg,
            self.pitch_angle_deg,
            self.longitudinal_accel_ms2,
            self.lateral_g,
            self.jerk_ms3,
            e.effective_tire_radius_mm,
            e.slip_ratio_lambda,
            e.night_mode_factor as f64,
            e.ignition_boot_phase_code as f64,
            e.ignition_sweep_progress as f64,
            e.estimated_wheel_hp,
            e.estimated_wheel_torque_nm,
            if e.traction_control_active { 1.0 } else { 0.0 },
            if e.is_wheelie_active { 1.0 } else { 0.0 },
            if e.is_wheelie_summary_visible {
                1.0
            } else {
                0.0
            },
            e.wheelie_angle_deg,
            e.current_wheelie_duration_sec,
            e.current_wheelie_distance_meters,
            e.max_wheelie_angle_deg,
            e.longest_wheelie_duration_sec,
            e.longest_wheelie_distance_meters,
            e.gear_confidence,
            self.gnss_age_sec,
            self.gnss_speed_accuracy_ms,
            if self.is_stationary { 1.0 } else { 0.0 },
            self.speed_source_blend,
            self.gnss_satellites as f64,
            self.gnss_horizontal_accuracy_m,
            // ---- v6 extension --------------------------------------------
            e.coolant_temp_c,
            e.oil_temp_c,
            e.intake_air_temp_c,
            e.exhaust_temp_c,
            e.gearbox_temp_c,
            e.oil_pressure_bar,
            e.fuel_pressure_bar,
            e.map_kpa,
            e.lambda_afr,
            e.engine_load_percent,
            e.throttle_percent,
            e.fuel_level_ratio,
            e.fuel_level_liters,
            e.fuel_range_km,
            e.fuel_economy_l_per_100km,
            e.average_economy_l_per_100km,
            e.battery_voltage,
            e.battery_soc_percent,
            e.tire_front_pressure_bar,
            e.tire_rear_pressure_bar,
            e.tire_front_temp_c,
            e.tire_rear_temp_c,
            e.brake_front_temp_c,
            e.brake_rear_temp_c,
            e.clutch_wear_percent,
            e.chain_wear_percent,
            e.brake_pad_wear_percent,
            e.service_remaining_km,
            e.service_progress,
            e.trip_distance_km,
            e.odometer_km,
            e.engine_hours,
            e.top_speed_kmh,
            e.zero_to_hundred_sec,
            e.zero_to_sixty_mph_sec,
            e.quarter_mile_sec,
            e.quarter_mile_trap_kmh,
            e.peak_lateral_g,
            e.peak_accel_g,
            e.peak_braking_g,
            e.instant_power_hp,
            e.instant_torque_nm,
            self.warning_mask as f64,
            self.engine_state.code() as f64,
            bool_num(self.warnings.low_fuel),
            bool_num(self.warnings.coolant_hot),
            bool_num(self.warnings.oil_pressure_low),
            bool_num(self.warnings.battery_low),
            bool_num(self.warnings.tire_pressure),
            bool_num(self.warnings.brake_hot),
            bool_num(self.warnings.service_due),
            bool_num(self.warnings.check_engine),
            bool_num(self.warnings.abs_active),
            bool_num(self.warnings.quickshifter_ready),
            bool_num(self.warnings.launch_control),
            self.ambient_temp_c,
            self.ambient_pressure_kpa,
            self.altitude_m,
            self.fuel_consumption_lph,
            bool_num(e.radiator_fan_active),
            bool_num(e.charging_system_active),
        ];
        out[..TELEMETRY_PACK_SIZE].copy_from_slice(&pack);
    }
}

fn bool_num(value: bool) -> f64 {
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
    fn legacy_slots_never_move() {
        let mut frame = TelemetryFrame {
            true_speed_ms: 10.0,
            lean_angle_deg: 22.0,
            ..TelemetryFrame::default()
        };
        frame.ecu.current_gear = 3;
        frame.ecu.coolant_temp_c = 88.0;
        let mut pack = [0.0; TELEMETRY_PACK_SIZE];
        frame.write_to(&mut pack);
        assert_eq!(pack[0], 10.0);
        assert_eq!(pack[13], 3.0);
        assert_eq!(pack[18], 22.0);
        assert_eq!(pack[46], 88.0);
    }

    #[test]
    fn short_buffer_is_ignored() {
        let frame = TelemetryFrame::default();
        let mut pack = [7.0; 10];
        frame.write_to(&mut pack);
        assert!(pack.iter().all(|v| *v == 7.0));
    }
}
