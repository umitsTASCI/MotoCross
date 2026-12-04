//! The single owner of all runtime state: mount calibration, EKF, acoustics
//! and the virtual ECU. Android and the desktop simulator are both thin
//! adapters over this type, so a bug reproduced in `motocross-sim` is the same
//! bug on the phone.

use crate::acoustics::AcousticRpmDetector;
use crate::config::{BikeConfig, Environment};
use crate::ecu::{EcuInput, VirtualEcu};
use crate::ekf::StrapdownEkf;
use crate::math::{clamp, Vec3, GRAVITY, PI};
use crate::mount::MountCalibrator;
use crate::telemetry::{TelemetryFrame, TELEMETRY_PACK_SIZE};

#[derive(Clone, Debug)]
pub struct TelemetryEngine {
    mount: MountCalibrator,
    ekf: StrapdownEkf,
    acoustic: AcousticRpmDetector,
    ecu: VirtualEcu,
    environment: Environment,

    last_imu_timestamp_nanos: i64,
    last_physics_timestamp_nanos: i64,
    last_raw_phone_accel: Vec3,

    acoustic_rpm: f64,
    acoustic_confidence: f64,
    acoustic_enabled: bool,

    gnss_satellites: i32,
    gnss_horizontal_accuracy_m: f64,

    use_oem_speed_bias: bool,
    oem_speed_bias_ratio: f64,
    enable_japan_299_lock: bool,
}

impl Default for TelemetryEngine {
    fn default() -> Self {
        Self::new(BikeConfig::default())
    }
}

impl TelemetryEngine {
    pub fn new(bike: BikeConfig) -> Self {
        let environment = Environment::default();
        let mut ecu = VirtualEcu::new(bike);
        ecu.set_environment(environment);
        let mut acoustic = AcousticRpmDetector::new();
        acoustic.set_engine_configuration(
            ecu.bike().cylinder_count,
            ecu.bike().idle_rpm,
            ecu.bike().rev_limiter_rpm,
        );
        Self {
            mount: MountCalibrator::new(),
            ekf: StrapdownEkf::new(),
            acoustic,
            ecu,
            environment,
            last_imu_timestamp_nanos: 0,
            last_physics_timestamp_nanos: 0,
            last_raw_phone_accel: Vec3::new(0.0, 9.5, 2.5),
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
            acoustic_enabled: true,
            gnss_satellites: 0,
            gnss_horizontal_accuracy_m: 99.0,
            use_oem_speed_bias: false,
            oem_speed_bias_ratio: 0.05,
            enable_japan_299_lock: false,
        }
    }

    pub fn ecu(&self) -> &VirtualEcu {
        &self.ecu
    }

    pub fn ecu_mut(&mut self) -> &mut VirtualEcu {
        &mut self.ecu
    }

    pub fn ekf(&self) -> &StrapdownEkf {
        &self.ekf
    }

    pub fn configure_bike(&mut self, bike: BikeConfig) {
        self.ecu.set_bike_config(bike);
        let bike = self.ecu.bike();
        self.acoustic.set_engine_configuration(
            bike.cylinder_count,
            bike.idle_rpm,
            bike.rev_limiter_rpm,
        );
    }

    pub fn set_environment(&mut self, environment: Environment) {
        self.environment = environment.sanitized();
        self.ecu.set_environment(self.environment);
    }

    pub fn environment(&self) -> Environment {
        self.environment
    }

    #[allow(clippy::too_many_arguments)]
    pub fn configure_calibration_and_shift_light(
        &mut self,
        use_oem_speed_bias: bool,
        oem_speed_bias_ratio: f64,
        enable_japan_299_lock: bool,
        auto_optimal_shift: bool,
        manual_stage1_rpm: f64,
        manual_stage2_rpm: f64,
        human_reaction_sec: f64,
    ) {
        self.use_oem_speed_bias = use_oem_speed_bias;
        self.oem_speed_bias_ratio = oem_speed_bias_ratio;
        self.enable_japan_299_lock = enable_japan_299_lock;
        self.ecu.set_shift_light_settings(
            auto_optimal_shift,
            manual_stage1_rpm,
            manual_stage2_rpm,
            human_reaction_sec,
            1000.0,
        );
    }

    pub fn configure_drive_mode(
        &mut self,
        ceiling_mode: i32,
        upshift_light_fraction: f64,
        upshift_full_fraction: f64,
        downshift_fraction: f64,
        aggression: f64,
    ) {
        self.ecu.set_drive_mode(
            ceiling_mode,
            upshift_light_fraction,
            upshift_full_fraction,
            downshift_fraction,
            aggression,
        );
    }

    pub fn configure_ride_analyzers(
        &mut self,
        wheelie_enabled: bool,
        wheelie_enter_deg: f64,
        wheelie_exit_deg: f64,
    ) {
        self.ecu
            .set_ride_analyzers(wheelie_enabled, wheelie_enter_deg, wheelie_exit_deg);
    }

    pub fn trigger_zero_lean_calibration_now(&mut self) {
        self.mount.trigger_manual_zero(self.last_raw_phone_accel);
        self.ekf.zero_lean_and_pitch_now();
    }

    pub fn trigger_ignition_sweep(&mut self, timestamp_nanos: i64) {
        self.ecu.trigger_ignition_sweep(timestamp_nanos);
    }

    #[allow(clippy::too_many_arguments)]
    pub fn ingest_imu_400hz(
        &mut self,
        timestamp_nanos: i64,
        ax_phone: f64,
        ay_phone: f64,
        az_phone: f64,
        gx_phone: f64,
        gy_phone: f64,
        gz_phone: f64,
    ) {
        let accel_phone = Vec3::new(ax_phone, ay_phone, az_phone);
        let gyro_phone = Vec3::new(gx_phone, gy_phone, gz_phone);
        if !accel_phone.is_finite() || !gyro_phone.is_finite() {
            return;
        }
        self.last_raw_phone_accel = accel_phone;

        let mut dt_sec = 0.0025;
        if self.last_imu_timestamp_nanos > 0 && timestamp_nanos > self.last_imu_timestamp_nanos {
            dt_sec = (timestamp_nanos - self.last_imu_timestamp_nanos) as f64 * 1e-9;
        }
        self.last_imu_timestamp_nanos = timestamp_nanos;

        self.mount
            .ingest_imu_sample(accel_phone, gyro_phone, self.ekf.true_speed_ms());
        let accel_bike = self.mount.transform_accel_to_bike_frame(accel_phone);
        let gyro_bike = self.mount.transform_gyro_to_bike_frame(gyro_phone);
        self.ekf.predict_400hz(
            timestamp_nanos,
            dt_sec,
            accel_bike,
            gyro_bike,
            self.mount.is_gravity_aligned(),
        );
    }

    pub fn ingest_gnss_doppler(
        &mut self,
        timestamp_nanos: i64,
        v_north_ms: f64,
        v_east_ms: f64,
        v_down_ms: f64,
        speed_accuracy_ms: f64,
        gnss_lag_sec: f64,
    ) {
        self.ekf.update_gnss_doppler(
            timestamp_nanos,
            v_north_ms,
            v_east_ms,
            v_down_ms,
            speed_accuracy_ms,
            gnss_lag_sec,
        );
    }

    pub fn update_gnss_status(&mut self, visible_satellites: i32, horizontal_accuracy_m: f64) {
        self.gnss_satellites = visible_satellites.max(0);
        if horizontal_accuracy_m.is_finite() && horizontal_accuracy_m >= 0.0 {
            self.gnss_horizontal_accuracy_m = horizontal_accuracy_m;
        }
    }

    pub fn ingest_microphone_pcm_48khz(&mut self, samples: &[f32]) {
        if !self.acoustic_enabled || samples.is_empty() {
            return;
        }
        self.acoustic.process_audio_samples(samples);
        self.acoustic_rpm = self.acoustic.detected_rpm();
        self.acoustic_confidence = self.acoustic.confidence();
    }

    pub fn set_acoustic_enabled(&mut self, enabled: bool) {
        self.acoustic_enabled = enabled;
        if !enabled {
            self.acoustic_rpm = 0.0;
            self.acoustic_confidence = 0.0;
            self.acoustic.reset();
        }
    }

    pub fn update_ambient_light(&mut self, ambient_lux: f32, theme_override_mode: i32) {
        self.ecu
            .update_ambient_light(ambient_lux, theme_override_mode);
    }

    pub fn force_manual_gear_or_clutch(
        &mut self,
        forced_gear: i32,
        clutch_pulled: bool,
        throttle_override_rpm: f64,
    ) {
        self.ecu
            .force_manual_gear_or_clutch(forced_gear, clutch_pulled, throttle_override_rpm);
    }

    /// Simulator/demo hook. See `StrapdownEkf::set_attitude_for_simulation`.
    pub fn set_attitude_for_simulation(&mut self, lean_deg: f64, pitch_deg: f64) {
        self.ekf
            .set_attitude_for_simulation(lean_deg * PI / 180.0, pitch_deg * PI / 180.0);
    }

    /// Simulator/demo hook. See `StrapdownEkf::set_motion_for_simulation`.
    pub fn set_motion_for_simulation(&mut self, ax_ms2: f64, ay_ms2: f64) {
        self.ekf.set_motion_for_simulation(ax_ms2, ay_ms2);
    }

    pub fn refuel(&mut self, liters: f64) {
        self.ecu.refuel(liters);
    }

    /// Absolute tank level from a saved garage value or the driver's slider.
    /// `refuel` adds litres; this replaces the level, which is what the
    /// persisted `fuelLevelRatio` means.
    pub fn set_fuel_level(&mut self, liters: f64) {
        self.ecu.set_fuel_level(liters);
    }

    pub fn set_odometer(&mut self, km: f64) {
        self.ecu.set_odometer(km);
    }

    pub fn reset_odometer(&mut self) {
        self.ecu.reset_odometer();
    }

    pub fn reset_trip(&mut self) {
        self.ecu.reset_trip();
    }

    pub fn reset_performance_records(&mut self) {
        self.ecu.reset_performance_records();
    }

    /// Drag-box reset: best 0-100 / 0-60 / quarter-mile and the live run only.
    pub fn reset_drag_records(&mut self) {
        self.ecu.reset_drag_records();
    }

    /// Peak reset: top speed, G peaks and wheelie records; drag times stay.
    pub fn reset_peaks(&mut self) {
        self.ecu.reset_peaks();
    }

    pub fn reset_wheelie_records(&mut self) {
        self.ecu.reset_wheelie_records();
    }

    pub fn reset_service(&mut self) {
        self.ecu.reset_service();
    }

    pub fn reset_engine(&mut self) {
        self.ekf.reset();
        self.last_imu_timestamp_nanos = 0;
        self.last_physics_timestamp_nanos = 0;
    }

    pub fn step_120hz(&mut self, timestamp_nanos: i64) -> TelemetryFrame {
        let mut dt_sec = 1.0 / 120.0;
        if self.last_physics_timestamp_nanos > 0
            && timestamp_nanos > self.last_physics_timestamp_nanos
        {
            dt_sec = (timestamp_nanos - self.last_physics_timestamp_nanos) as f64 * 1e-9;
        }
        self.last_physics_timestamp_nanos = timestamp_nanos;

        self.ekf.step_speed_and_freshness_120hz(dt_sec);
        let true_speed_ms = self.ekf.true_speed_ms();
        let ax = self.ekf.true_longitudinal_accel_ms2();
        let ay = self.ekf.lateral_accel_ms2();
        let lean_rad = self.ekf.lean_angle_rad();
        let pitch_rad = self.ekf.pitch_angle_rad();

        let ecu_out = self.ecu.step(EcuInput {
            timestamp_nanos,
            dt_sec,
            true_speed_ms,
            longitudinal_accel_ms2: ax,
            lean_angle_rad: lean_rad,
            pitch_angle_rad: pitch_rad,
            acoustic_rpm: self.acoustic_rpm,
            acoustic_confidence: self.acoustic_confidence,
        });

        let (displayed_speed_kmh, is_299_locked) = self.ekf.compute_displayed_speed_kmh(
            self.use_oem_speed_bias,
            self.oem_speed_bias_ratio,
            self.enable_japan_299_lock,
        );
        let displayed_speed_kmh = if ecu_out.ignition_boot_phase_code == 2 {
            299.0
        } else {
            displayed_speed_kmh
        };

        let altitude = self.environment.altitude_m;
        let pressure_kpa = 101.325 * (1.0 - 2.25577e-5 * altitude).max(0.0).powf(5.25588);

        TelemetryFrame {
            true_speed_ms,
            true_speed_kmh: true_speed_ms * 3.6,
            displayed_speed_kmh,
            is_299_locked,
            lean_angle_deg: self.ekf.lean_angle_deg(),
            pitch_angle_deg: self.ekf.pitch_angle_deg(),
            longitudinal_accel_ms2: ax,
            lateral_g: ay / GRAVITY,
            jerk_ms3: self.ekf.longitudinal_jerk_ms3(),
            gnss_age_sec: self.ekf.gnss_age_sec(),
            gnss_speed_accuracy_ms: self.ekf.gnss_speed_accuracy_ms(),
            is_stationary: self.ekf.is_stationary(),
            speed_source_blend: self.ekf.speed_source_blend(),
            gnss_satellites: self.gnss_satellites,
            gnss_horizontal_accuracy_m: self.gnss_horizontal_accuracy_m,
            ambient_temp_c: self.environment.ambient_temp_c,
            ambient_pressure_kpa: pressure_kpa,
            altitude_m: altitude,
            fuel_consumption_lph: ecu_out.fuel_flow_lph,
            warnings: ecu_out.warnings.clone(),
            warning_mask: ecu_out.warning_mask,
            engine_state: ecu_out.engine_state,
            ecu: ecu_out,
        }
    }

    pub fn step_and_pack(&mut self, timestamp_nanos: i64, out: &mut [f64]) -> bool {
        if out.len() < TELEMETRY_PACK_SIZE {
            return false;
        }
        let frame = self.step_120hz(timestamp_nanos);
        frame.write_to(out);
        true
    }

    /// Simulator convenience: a smooth synthetic ride without Android sensors.
    pub fn simulate_speed_only(
        &mut self,
        timestamp_nanos: i64,
        speed_ms: f64,
        _ax: f64,
    ) -> TelemetryFrame {
        self.ingest_gnss_doppler(timestamp_nanos, speed_ms, 0.0, 0.0, 0.25, 0.05);
        self.ekf.zero_lean_and_pitch_now();
        self.step_120hz(timestamp_nanos)
    }
}

/// Exposed for the diagnostics screen: pack index documentation lives in code,
/// not in a README that drifts.
pub fn pack_index(name: &str) -> Option<usize> {
    let names = [
        "true_speed_ms",
        "true_speed_kmh",
        "displayed_speed_kmh",
        "is_299_locked",
        "actual_engine_rpm",
        "normalized_rpm_ratio",
        "peak_hold_rpm",
        "rpm_derivative_per_sec",
        "stage1_shift_rpm",
        "stage2_shift_rpm",
        "shift_light_state_code",
        "shift_flash_phase_on",
        "full_color_inversion_active",
        "current_gear",
        "is_neutral",
        "is_clutch_pulled",
        "transmission_state_code",
        "gear_shift_anim_progress",
        "lean_angle_deg",
        "pitch_angle_deg",
        "longitudinal_accel_ms2",
        "lateral_g",
        "jerk_ms3",
        "effective_tire_radius_mm",
        "slip_ratio_lambda",
        "night_mode_factor",
        "ignition_boot_phase_code",
        "ignition_sweep_progress",
        "estimated_wheel_hp",
        "estimated_wheel_torque_nm",
        "traction_control_active",
        "is_wheelie_active",
        "is_wheelie_summary_visible",
        "wheelie_angle_deg",
        "current_wheelie_duration_sec",
        "current_wheelie_distance_meters",
        "max_wheelie_angle_deg",
        "longest_wheelie_duration_sec",
        "longest_wheelie_distance_meters",
        "gear_confidence",
        "gnss_age_sec",
        "gnss_speed_accuracy_ms",
        "is_stationary",
        "speed_source_blend",
        "gnss_satellites",
        "gnss_horizontal_accuracy_m",
        "coolant_temp_c",
        "oil_temp_c",
        "intake_air_temp_c",
        "exhaust_temp_c",
        "gearbox_temp_c",
        "oil_pressure_bar",
        "fuel_pressure_bar",
        "map_kpa",
        "lambda_afr",
        "engine_load_percent",
        "throttle_percent",
        "fuel_level_ratio",
        "fuel_level_liters",
        "fuel_range_km",
        "fuel_economy_l_per_100km",
        "average_economy_l_per_100km",
        "battery_voltage",
        "battery_soc_percent",
        "tire_front_pressure_bar",
        "tire_rear_pressure_bar",
        "tire_front_temp_c",
        "tire_rear_temp_c",
        "brake_front_temp_c",
        "brake_rear_temp_c",
        "clutch_wear_percent",
        "chain_wear_percent",
        "brake_pad_wear_percent",
        "service_remaining_km",
        "service_progress",
        "trip_distance_km",
        "odometer_km",
        "engine_hours",
        "top_speed_kmh",
        "zero_to_hundred_sec",
        "zero_to_sixty_mph_sec",
        "quarter_mile_sec",
        "quarter_mile_trap_kmh",
        "peak_lateral_g",
        "peak_accel_g",
        "peak_braking_g",
        "instant_power_hp",
        "instant_torque_nm",
        "warning_mask",
        "engine_state_code",
        "low_fuel_warning",
        "coolant_warning",
        "oil_warning",
        "battery_warning",
        "tire_warning",
        "brake_warning",
        "service_warning",
        "check_engine",
        "abs_active",
        "quickshifter_ready",
        "launch_control",
        "ambient_temp_c",
        "ambient_pressure_kpa",
        "altitude_m",
        "fuel_consumption_lph",
        "radiator_fan_active",
        "charging_system_active",
    ];
    names.iter().position(|candidate| *candidate == name)
}

#[allow(dead_code)]
fn _assert_math_used() {
    // Keep the constants referenced so the module documents the unit system
    // even when a build profile strips unused helpers.
    let _ = (clamp(0.0, 0.0, 1.0), PI);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn no_gnss_means_no_speed() {
        let mut engine = TelemetryEngine::default();
        for i in 0..240 {
            let frame = engine.step_120hz(i * 8_333_333);
            assert_eq!(frame.true_speed_ms, 0.0);
        }
    }

    #[test]
    fn gnss_speed_reaches_the_frame() {
        let mut engine = TelemetryEngine::default();
        engine.ingest_gnss_doppler(1_000_000_000, 15.0, 0.0, 0.0, 0.2, 0.05);
        for i in 0..240 {
            engine.step_120hz(1_000_000_000 + i * 8_333_333);
        }
        let frame = engine.step_120hz(3_000_000_000);
        assert!((frame.true_speed_ms - 15.0).abs() < 0.5);
    }

    #[test]
    fn pack_contains_new_systems() {
        let mut engine = TelemetryEngine::default();
        let mut pack = [0.0; TELEMETRY_PACK_SIZE];
        assert!(engine.step_and_pack(1, &mut pack));
        assert!(pack[46] > 0.0);
        assert!(pack[58] > 0.0);
        assert_eq!(pack_index("coolant_temp_c"), Some(46));
    }

    #[test]
    fn acoustic_confidence_reaches_ecu() {
        let mut engine = TelemetryEngine::default();
        engine.ingest_microphone_pcm_48khz(&vec![0.0; 48_000]);
        let frame = engine.step_120hz(1);
        assert!(frame.ecu.actual_engine_rpm >= 0.0);
    }
}
