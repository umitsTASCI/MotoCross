//! Virtual ECU: the mechanical heart of MotoCross.
//!
//! This is a faithful port of the C++20 `VirtualEcuPhysicsEngine` (same
//! constants, same hysteresis, same sequential-gear invariant) plus the v6
//! systems that make the cluster behave like a real motorcycle:
//!
//! * thermal model (coolant, oil, intake, exhaust, gearbox)
//! * fuel model (level, range, instantaneous and average economy)
//! * electrical model (battery voltage, charging, state of charge)
//! * tire and brake thermal models with pressure warnings
//! * wear model (clutch, chain, brake pads) and service countdown
//! * performance computer (0-100, 0-60 mph, 1/4 mile, top speed, G peaks)
//! * warning-lamp policy with real hysteresis
//!
//! Nothing here knows about Android. `motocross-jni` and `motocross-sim` are
//! thin adapters, so every rule below is testable on a desktop.

use crate::config::{
    AnalyzerConfig, BikeConfig, DriveWindow, EngineState, Environment, ShiftCeiling,
    ShiftLightConfig, TransmissionType, MAX_GEARS,
};
use crate::math::{clamp, finite_or, smoothing_alpha, smoothstep, GRAVITY, PI};

pub const TELEMETRY_EXTENSION_BASE: usize = 46;

// ---- v6 vehicle systems constants -----------------------------------------
// The coolant loop is a lumped thermal mass, not a target-temperature filter:
// heat in = idle + load heat, heat out = radiator conductance * delta-T. The
// same numbers live in `VehicleSystemsModel.kt`, so the simulator and the
// native engine cannot drift apart.
const THERMAL_MASS_J_PER_K: f64 = 22_000.0;
const IDLE_HEAT_W: f64 = 1_600.0;
const HEAT_PER_CRANK_KW: f64 = 350.0;
const HEAT_SOAK_TAU_SEC: f64 = 90.0;
const TEMP_DISPLAY_TAU_SEC: f64 = 1.2;
const ALTERNATOR_RISE_RPM: f64 = 1_200.0;

#[derive(Clone, Copy, Debug)]
pub struct EcuInput {
    pub timestamp_nanos: i64,
    pub dt_sec: f64,
    pub true_speed_ms: f64,
    pub longitudinal_accel_ms2: f64,
    pub lean_angle_rad: f64,
    pub pitch_angle_rad: f64,
    pub acoustic_rpm: f64,
    pub acoustic_confidence: f64,
}

impl Default for EcuInput {
    fn default() -> Self {
        Self {
            timestamp_nanos: 0,
            dt_sec: 1.0 / 120.0,
            true_speed_ms: 0.0,
            longitudinal_accel_ms2: 0.0,
            lean_angle_rad: 0.0,
            pitch_angle_rad: 0.0,
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
        }
    }
}

#[derive(Clone, Debug, Default)]
pub struct WarningLamps {
    pub low_fuel: bool,
    pub coolant_hot: bool,
    pub oil_pressure_low: bool,
    pub battery_low: bool,
    pub tire_pressure: bool,
    pub brake_hot: bool,
    pub service_due: bool,
    pub check_engine: bool,
    pub abs_active: bool,
    pub traction_control: bool,
    pub quickshifter_ready: bool,
    pub launch_control: bool,
}

#[derive(Clone, Debug)]
pub struct EcuOutput {
    pub effective_tire_radius_mm: f64,
    pub slip_ratio_lambda: f64,
    pub kinematic_rpm_per_gear: [f64; MAX_GEARS],

    pub current_gear: i32,
    pub is_neutral: bool,
    pub is_clutch_pulled: bool,
    pub transmission_state_code: i32,

    pub actual_engine_rpm: f64,
    pub normalized_rpm_ratio: f64,
    pub peak_hold_rpm: f64,
    pub rpm_derivative_per_sec: f64,

    pub stage1_shift_rpm: f64,
    pub stage2_shift_rpm: f64,
    pub shift_light_state_code: i32,
    pub shift_flash_phase_on: bool,
    pub full_color_inversion_active: bool,

    pub gear_shift_anim_progress: f32,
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

    // ---- v6 systems -------------------------------------------------------
    pub engine_state: EngineState,
    pub engine_load_percent: f64,
    pub throttle_percent: f64,
    pub coolant_temp_c: f64,
    pub oil_temp_c: f64,
    pub intake_air_temp_c: f64,
    pub exhaust_temp_c: f64,
    pub gearbox_temp_c: f64,
    pub oil_pressure_bar: f64,
    pub fuel_pressure_bar: f64,
    pub map_kpa: f64,
    pub lambda_afr: f64,

    pub fuel_level_ratio: f64,
    pub fuel_level_liters: f64,
    pub fuel_range_km: f64,
    pub fuel_economy_l_per_100km: f64,
    pub average_economy_l_per_100km: f64,
    pub fuel_flow_lph: f64,
    pub battery_voltage: f64,
    pub battery_soc_percent: f64,
    pub radiator_fan_active: bool,
    pub charging_system_active: bool,

    pub tire_front_pressure_bar: f64,
    pub tire_rear_pressure_bar: f64,
    pub tire_front_temp_c: f64,
    pub tire_rear_temp_c: f64,
    pub brake_front_temp_c: f64,
    pub brake_rear_temp_c: f64,

    pub clutch_wear_percent: f64,
    pub chain_wear_percent: f64,
    pub brake_pad_wear_percent: f64,
    pub service_remaining_km: f64,
    pub service_progress: f64,

    pub trip_distance_km: f64,
    pub odometer_km: f64,
    pub engine_hours: f64,
    pub top_speed_kmh: f64,
    pub zero_to_hundred_sec: f64,
    pub zero_to_sixty_mph_sec: f64,
    pub quarter_mile_sec: f64,
    pub quarter_mile_trap_kmh: f64,
    pub peak_lateral_g: f64,
    pub peak_accel_g: f64,
    pub peak_braking_g: f64,
    pub instant_power_hp: f64,
    pub instant_torque_nm: f64,

    pub warnings: WarningLamps,
    pub warning_mask: u32,
}

impl Default for EcuOutput {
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
            engine_state: EngineState::Idle,
            engine_load_percent: 0.0,
            throttle_percent: 0.0,
            coolant_temp_c: 22.0,
            oil_temp_c: 22.0,
            intake_air_temp_c: 22.0,
            exhaust_temp_c: 22.0,
            gearbox_temp_c: 22.0,
            oil_pressure_bar: 1.2,
            fuel_pressure_bar: 3.0,
            map_kpa: 35.0,
            lambda_afr: 14.7,
            fuel_level_ratio: 1.0,
            fuel_level_liters: 14.0,
            fuel_range_km: 0.0,
            fuel_economy_l_per_100km: 0.0,
            average_economy_l_per_100km: 0.0,
            fuel_flow_lph: 0.0,
            battery_voltage: 12.6,
            battery_soc_percent: 92.0,
            radiator_fan_active: false,
            charging_system_active: false,
            tire_front_pressure_bar: 2.3,
            tire_rear_pressure_bar: 2.5,
            tire_front_temp_c: 22.0,
            tire_rear_temp_c: 22.0,
            brake_front_temp_c: 22.0,
            brake_rear_temp_c: 22.0,
            clutch_wear_percent: 0.0,
            chain_wear_percent: 0.0,
            brake_pad_wear_percent: 0.0,
            service_remaining_km: 5000.0,
            service_progress: 0.0,
            trip_distance_km: 0.0,
            odometer_km: 0.0,
            engine_hours: 0.0,
            top_speed_kmh: 0.0,
            zero_to_hundred_sec: 0.0,
            zero_to_sixty_mph_sec: 0.0,
            quarter_mile_sec: 0.0,
            quarter_mile_trap_kmh: 0.0,
            peak_lateral_g: 0.0,
            peak_accel_g: 0.0,
            peak_braking_g: 0.0,
            instant_power_hp: 0.0,
            instant_torque_nm: 0.0,
            warnings: WarningLamps::default(),
            warning_mask: 0,
        }
    }
}

#[derive(Clone, Debug)]
pub struct VirtualEcu {
    bike: BikeConfig,
    environment: Environment,
    shift_light: ShiftLightConfig,
    drive: DriveWindow,
    analyzers: AnalyzerConfig,

    current_gear: i32,
    transmission_state_code: i32,
    is_clutch_pulled: bool,

    current_displayed_rpm: f64,
    current_rpm_velocity: f64,
    filtered_rpm_derivative: f64,
    rev_limiter_bounce_amp_rpm: f64,

    shift_cooldown_sec: f64,
    shift_state_hold_sec: f64,
    gear_shift_anim_progress: f32,
    gear_confidence: f64,
    cruise_timer_sec: f64,
    shift_confirm_sec: f64,
    pending_gear: i32,

    peak_hold_rpm: f64,
    peak_hold_timer_sec: f64,

    ignition_boot_phase_code: i32,
    ignition_start_nanos: i64,

    target_night_factor: f32,
    current_night_factor: f32,

    manual_forced_gear: i32,
    manual_clutch_override: bool,
    manual_throttle_rpm: f64,

    wheelie_active: bool,
    road_slope_baseline_rad: f64,
    prev_pitch_rad: f64,
    current_wheelie_duration_sec: f64,
    current_wheelie_distance_meters: f64,
    current_wheelie_peak_angle_deg: f64,
    max_wheelie_angle_deg: f64,
    longest_wheelie_duration_sec: f64,
    longest_wheelie_distance_meters: f64,
    wheelie_summary_hold_sec: f64,

    // ---- v6 state ---------------------------------------------------------
    engine_running: bool,
    cranking: bool,
    coolant_temp_c: f64,
    display_coolant_temp_c: f64,
    engine_off_seconds: f64,
    oil_temp_c: f64,
    intake_air_temp_c: f64,
    exhaust_temp_c: f64,
    gearbox_temp_c: f64,
    tire_front_temp_c: f64,
    tire_rear_temp_c: f64,
    brake_front_temp_c: f64,
    brake_rear_temp_c: f64,
    fuel_level_l: f64,
    fuel_used_l: f64,
    fuel_distance_km: f64,
    battery_soc_percent: f64,
    battery_voltage: f64,
    clutch_wear_percent: f64,
    chain_wear_percent: f64,
    brake_pad_wear_percent: f64,
    odometer_km: f64,
    trip_km: f64,
    engine_hours: f64,
    top_speed_kmh: f64,
    accel_run_active: bool,
    accel_run_time: f64,
    accel_run_distance_m: f64,
    zero_to_hundred_sec: f64,
    zero_to_sixty_mph_sec: f64,
    quarter_mile_sec: f64,
    quarter_mile_trap_kmh: f64,
    quarter_mile_done: bool,
    peak_lateral_g: f64,
    peak_accel_g: f64,
    peak_braking_g: f64,
    idle_rpm_error_ema: f64,
    fan_on: bool,
    low_fuel_latched: bool,
    service_due_latched: bool,
}

impl Default for VirtualEcu {
    fn default() -> Self {
        Self::new(BikeConfig::default())
    }
}

impl VirtualEcu {
    pub fn new(bike: BikeConfig) -> Self {
        let bike = bike.sanitized();
        let mut ecu = Self {
            environment: Environment::default(),
            shift_light: ShiftLightConfig::default(),
            drive: DriveWindow::default(),
            analyzers: AnalyzerConfig::default(),
            current_gear: 0,
            transmission_state_code: 0,
            is_clutch_pulled: false,
            current_displayed_rpm: bike.idle_rpm,
            current_rpm_velocity: 0.0,
            filtered_rpm_derivative: 0.0,
            rev_limiter_bounce_amp_rpm: 0.0,
            shift_cooldown_sec: 0.0,
            shift_state_hold_sec: 0.0,
            gear_shift_anim_progress: 1.0,
            gear_confidence: 0.65,
            cruise_timer_sec: 0.0,
            shift_confirm_sec: 0.0,
            pending_gear: 0,
            peak_hold_rpm: bike.idle_rpm,
            peak_hold_timer_sec: 0.0,
            ignition_boot_phase_code: 4,
            ignition_start_nanos: 0,
            target_night_factor: 1.0,
            current_night_factor: 1.0,
            manual_forced_gear: -1,
            manual_clutch_override: false,
            manual_throttle_rpm: -1.0,
            wheelie_active: false,
            road_slope_baseline_rad: 0.0,
            prev_pitch_rad: 0.0,
            current_wheelie_duration_sec: 0.0,
            current_wheelie_distance_meters: 0.0,
            current_wheelie_peak_angle_deg: 0.0,
            max_wheelie_angle_deg: 0.0,
            longest_wheelie_duration_sec: 0.0,
            longest_wheelie_distance_meters: 0.0,
            wheelie_summary_hold_sec: 0.0,
            engine_running: true,
            cranking: false,
            coolant_temp_c: 22.0,
            display_coolant_temp_c: 22.0,
            engine_off_seconds: 0.0,
            oil_temp_c: 22.0,
            intake_air_temp_c: 22.0,
            exhaust_temp_c: 22.0,
            gearbox_temp_c: 22.0,
            tire_front_temp_c: 22.0,
            tire_rear_temp_c: 22.0,
            brake_front_temp_c: 22.0,
            brake_rear_temp_c: 22.0,
            fuel_level_l: bike.fuel_capacity_l,
            fuel_used_l: 0.0,
            fuel_distance_km: 0.0,
            battery_soc_percent: 92.0,
            battery_voltage: 12.6,
            clutch_wear_percent: 0.0,
            chain_wear_percent: 0.0,
            brake_pad_wear_percent: 0.0,
            odometer_km: bike.odometer_km,
            trip_km: 0.0,
            engine_hours: 0.0,
            top_speed_kmh: 0.0,
            accel_run_active: false,
            accel_run_time: 0.0,
            accel_run_distance_m: 0.0,
            zero_to_hundred_sec: 0.0,
            zero_to_sixty_mph_sec: 0.0,
            quarter_mile_sec: 0.0,
            quarter_mile_trap_kmh: 0.0,
            quarter_mile_done: false,
            peak_lateral_g: 0.0,
            peak_accel_g: 0.0,
            peak_braking_g: 0.0,
            idle_rpm_error_ema: 0.0,
            fan_on: false,
            low_fuel_latched: false,
            service_due_latched: false,
            bike,
        };
        ecu.bike.recompute_optimal_shift_rpms();
        ecu.reset_systems();
        ecu
    }

    pub fn bike(&self) -> &BikeConfig {
        &self.bike
    }

    pub fn environment(&self) -> Environment {
        self.environment
    }

    pub fn set_environment(&mut self, environment: Environment) {
        self.environment = environment.sanitized();
    }

    pub fn set_bike_config(&mut self, config: BikeConfig) {
        let previous_capacity = self.bike.fuel_capacity_l;
        self.bike = config.sanitized();
        self.bike.recompute_optimal_shift_rpms();
        if self.current_displayed_rpm < self.bike.idle_rpm {
            self.current_displayed_rpm = self.bike.idle_rpm;
        }
        if self.current_gear > self.bike.gear_count {
            self.current_gear = self.bike.gear_count;
        }
        // A profile change must not silently refill or overflow the tank.
        if (self.bike.fuel_capacity_l - previous_capacity).abs() > 1e-6 {
            let ratio = if previous_capacity > 0.0 {
                clamp(self.fuel_level_l / previous_capacity, 0.0, 1.0)
            } else {
                1.0
            };
            self.fuel_level_l = self.bike.fuel_capacity_l * ratio;
        }
        self.fuel_level_l = clamp(self.fuel_level_l, 0.0, self.bike.fuel_capacity_l);
    }

    pub fn set_shift_light_settings(
        &mut self,
        auto_optimal: bool,
        stage1_rpm: f64,
        stage2_rpm: f64,
        human_reaction_sec: f64,
        stage1_warn_delta_rpm: f64,
    ) {
        self.shift_light.auto_optimal_mode = auto_optimal;
        self.shift_light.manual_stage1_rpm = finite_or(stage1_rpm, 8800.0);
        self.shift_light.manual_stage2_rpm = finite_or(stage2_rpm, 9800.0);
        self.shift_light.human_reaction_time_sec = clamp(human_reaction_sec, 0.0, 0.350);
        self.shift_light.stage1_warn_delta_rpm = clamp(stage1_warn_delta_rpm, 300.0, 3000.0);
    }

    pub fn set_drive_mode(
        &mut self,
        ceiling_mode: i32,
        upshift_light_fraction: f64,
        upshift_full_fraction: f64,
        downshift_fraction: f64,
        aggression: f64,
    ) {
        self.drive = DriveWindow {
            ceiling: ShiftCeiling::from_code(ceiling_mode),
            upshift_light_fraction,
            upshift_full_fraction,
            downshift_fraction,
            aggression,
        }
        .sanitized();
        self.pending_gear = 0;
        self.shift_confirm_sec = 0.0;
    }

    pub fn set_ride_analyzers(&mut self, wheelie_enabled: bool, enter_deg: f64, exit_deg: f64) {
        let mut cfg = AnalyzerConfig {
            wheelie_enabled,
            wheelie_enter_deg: enter_deg,
            wheelie_exit_deg: exit_deg,
        }
        .sanitized();
        cfg.wheelie_enabled = wheelie_enabled;
        self.analyzers = cfg;
        if !wheelie_enabled {
            self.wheelie_active = false;
            self.wheelie_summary_hold_sec = 0.0;
            self.current_wheelie_duration_sec = 0.0;
            self.current_wheelie_distance_meters = 0.0;
            self.current_wheelie_peak_angle_deg = 0.0;
        }
    }

    pub fn set_engine_running(&mut self, running: bool) {
        self.engine_running = running;
        if !running {
            self.cranking = false;
            self.current_gear = 0;
            self.transmission_state_code = 0;
        }
    }

    pub fn set_cranking(&mut self, cranking: bool) {
        self.cranking = cranking;
    }

    pub fn refuel(&mut self, liters: f64) {
        if liters.is_finite() && liters > 0.0 {
            self.fuel_level_l = clamp(self.fuel_level_l + liters, 0.0, self.bike.fuel_capacity_l);
            self.low_fuel_latched = false;
        }
    }

    /// Service-bay / simulator hook: set the tank directly.
    pub fn set_fuel_level(&mut self, liters: f64) {
        self.fuel_level_l = clamp(
            finite_or(liters, self.fuel_level_l),
            0.0,
            self.bike.fuel_capacity_l,
        );
    }

    /// Service-bay / simulator hook: set the odometer directly (km).
    pub fn set_odometer(&mut self, km: f64) {
        self.odometer_km = clamp(finite_or(km, self.odometer_km), 0.0, 999_999.9);
    }

    /// User reset from the cluster: the odometer and the service baseline both
    /// restart at zero, otherwise the next service countdown would inherit the
    /// old distance.
    pub fn reset_odometer(&mut self) {
        self.odometer_km = 0.0;
        self.bike.last_service_odometer_km = 0.0;
        self.service_due_latched = false;
    }

    pub fn reset_service(&mut self) {
        self.bike.last_service_odometer_km = self.odometer_km;
        self.service_due_latched = false;
    }

    pub fn trigger_ignition_sweep(&mut self, timestamp_nanos: i64) {
        self.ignition_boot_phase_code = 1;
        self.ignition_start_nanos = timestamp_nanos;
        self.cranking = true;
        self.engine_running = true;
    }

    pub fn update_ambient_light(&mut self, ambient_lux: f32, theme_override_mode: i32) {
        self.target_night_factor = match theme_override_mode {
            1 => 0.0,
            2 => 1.0,
            _ => {
                if ambient_lux < 45.0 {
                    1.0
                } else {
                    0.0
                }
            }
        };
    }

    pub fn force_manual_gear_or_clutch(
        &mut self,
        forced_gear: i32,
        clutch_pulled: bool,
        throttle_override_rpm: f64,
    ) {
        if forced_gear != self.manual_forced_gear && forced_gear >= 0 {
            self.gear_shift_anim_progress = 0.0;
            if self.current_displayed_rpm > self.peak_hold_rpm {
                self.peak_hold_rpm = self.current_displayed_rpm;
                self.peak_hold_timer_sec = 1.8;
            }
        }
        self.manual_forced_gear = forced_gear;
        self.manual_clutch_override = clutch_pulled;
        self.manual_throttle_rpm = throttle_override_rpm;
    }

    pub fn clear_manual_override(&mut self) {
        self.manual_forced_gear = -1;
        self.manual_clutch_override = false;
        self.manual_throttle_rpm = -1.0;
    }

    fn reset_systems(&mut self) {
        let ambient = self.environment.ambient_temp_c;
        self.coolant_temp_c = ambient;
        self.display_coolant_temp_c = ambient;
        self.engine_off_seconds = 0.0;
        self.fan_on = false;
        self.oil_temp_c = ambient;
        self.intake_air_temp_c = ambient;
        self.exhaust_temp_c = ambient;
        self.gearbox_temp_c = ambient;
        self.tire_front_temp_c = ambient;
        self.tire_rear_temp_c = ambient;
        self.brake_front_temp_c = ambient;
        self.brake_rear_temp_c = ambient;
    }

    fn max_gears(&self) -> i32 {
        clamp(self.bike.gear_count as f64, 1.0, MAX_GEARS as f64) as i32
    }

    fn final_drive_ratio(&self) -> f64 {
        self.bike.rear_sprocket_teeth as f64 / self.bike.front_sprocket_teeth.max(1) as f64
    }

    fn drive_mode_upshift_target_rpm(&self, gear: i32, throttle_effort: f64) -> f64 {
        let max_gears = self.max_gears();
        let g = gear.clamp(1, max_gears);
        let span = (self.bike.redline_rpm - self.bike.idle_rpm).max(2000.0);
        let light_rpm = self.bike.idle_rpm + span * self.drive.upshift_light_fraction;
        let full_rpm = self.bike.idle_rpm + span * self.drive.upshift_full_fraction;
        let mechanical_optimal = if self.shift_light.auto_optimal_mode {
            self.bike.optimal_shift_rpm_per_gear[(g - 1) as usize]
        } else {
            self.shift_light.manual_stage2_rpm
        };

        let mut ceiling_rpm = match self.drive.ceiling {
            ShiftCeiling::Economy => full_rpm.min(self.bike.max_torque_rpm + span * 0.06),
            ShiftCeiling::Urban => mechanical_optimal,
            ShiftCeiling::Sport => full_rpm
                .min(self.bike.redline_rpm)
                .min(self.bike.rev_limiter_rpm * 0.97),
            ShiftCeiling::Custom => full_rpm,
        };

        if !self.shift_light.auto_optimal_mode {
            ceiling_rpm = ceiling_rpm.min(self.shift_light.manual_stage2_rpm);
        }
        ceiling_rpm = ceiling_rpm.max(light_rpm + span * 0.04);
        ceiling_rpm = ceiling_rpm.min(self.bike.redline_rpm);

        let exponent = 1.35 - 0.9 * self.drive.aggression;
        let effort = clamp(throttle_effort, 0.0, 1.0);
        let target = light_rpm + (ceiling_rpm - light_rpm) * effort.powf(exponent);
        clamp(target, self.bike.idle_rpm + 900.0, self.bike.redline_rpm)
    }

    fn register_gear_change(&mut self, new_gear: i32, transmission_code: i32) {
        let max_gears = self.max_gears();
        let previous_gear = self.current_gear;
        let mut new_gear = new_gear.clamp(0, max_gears);
        if new_gear == previous_gear {
            return;
        }

        // Sequential gearbox invariant: never jump 1 -> 3, and N only to 1.
        if previous_gear <= 0 {
            new_gear = new_gear.min(1);
        } else {
            let step = if new_gear > previous_gear { 1 } else { -1 };
            new_gear = (previous_gear + step).clamp(0, max_gears);
        }
        if new_gear == previous_gear {
            return;
        }

        if new_gear > previous_gear {
            self.peak_hold_rpm = self.peak_hold_rpm.max(self.current_displayed_rpm);
            self.peak_hold_timer_sec = 1.8;
        }
        let transmission_code = if transmission_code == 2 || transmission_code == 3 {
            if new_gear > previous_gear {
                2
            } else {
                3
            }
        } else {
            transmission_code
        };
        self.current_gear = new_gear;
        self.transmission_state_code = transmission_code;
        self.gear_shift_anim_progress = 0.0;
        self.shift_cooldown_sec = match self.bike.transmission_type {
            TransmissionType::Quickshifter | TransmissionType::Dct => 0.18,
            _ => 0.30,
        };
        self.shift_state_hold_sec = if transmission_code == 2 || transmission_code == 3 {
            0.15
        } else {
            0.0
        };
    }

    /// One 120 Hz physics tick. Returns the complete cluster-facing state.
    pub fn step(&mut self, input: EcuInput) -> EcuOutput {
        let mut out = EcuOutput::default();
        let safe_dt = clamp(input.dt_sec, 0.001, 0.050);
        let speed = clamp(input.true_speed_ms, 0.0, 100.0);
        let ax = clamp(finite_or(input.longitudinal_accel_ms2, 0.0), -16.0, 16.0);
        let lean = clamp(finite_or(input.lean_angle_rad, 0.0), -1.22, 1.22);
        let pitch = clamp(finite_or(input.pitch_angle_rad, 0.0), -1.20, 1.20);
        let acoustic_valid = input.acoustic_confidence > 0.50
            && input.acoustic_rpm > self.bike.idle_rpm * 0.80
            && input.acoustic_rpm < self.bike.rev_limiter_rpm * 1.10;

        // Day/night 500 ms fade.
        let night_step = (safe_dt / 0.500) as f32;
        if self.current_night_factor < self.target_night_factor {
            self.current_night_factor =
                (self.current_night_factor + night_step).min(self.target_night_factor);
        } else if self.current_night_factor > self.target_night_factor {
            self.current_night_factor =
                (self.current_night_factor - night_step).max(self.target_night_factor);
        }
        out.night_mode_factor = self.current_night_factor;

        // Ignition boot & needle sweep: logo 0.55 s, up 0.80 s, down 0.75 s.
        if self.ignition_boot_phase_code != 4 {
            let elapsed = (input.timestamp_nanos - self.ignition_start_nanos) as f64 * 1e-9;
            if elapsed < 0.55 {
                self.ignition_boot_phase_code = 1;
                out.ignition_boot_phase_code = 1;
                out.ignition_sweep_progress = 0.0;
                out.actual_engine_rpm = 0.0;
                out.normalized_rpm_ratio = 0.0;
                out.engine_state = EngineState::Cranking;
                self.update_ancillaries(&mut out, safe_dt, 0.0, ax, lean);
                return out;
            } else if elapsed < 1.35 {
                self.ignition_boot_phase_code = 2;
                let sweep_up = ((elapsed - 0.55) / 0.80) as f32;
                out.ignition_boot_phase_code = 2;
                out.ignition_sweep_progress = sweep_up.clamp(0.0, 1.0);
                out.actual_engine_rpm =
                    self.bike.rev_limiter_rpm * out.ignition_sweep_progress as f64;
                out.normalized_rpm_ratio =
                    out.actual_engine_rpm / self.bike.redline_rpm.max(1000.0);
                out.shift_light_state_code = if out.ignition_sweep_progress > 0.85 {
                    3
                } else {
                    1
                };
                out.shift_flash_phase_on = true;
                out.engine_state = EngineState::Cranking;
                self.update_ancillaries(&mut out, safe_dt, 0.0, ax, lean);
                return out;
            } else if elapsed < 2.10 {
                self.ignition_boot_phase_code = 3;
                let sweep_down = 1.0 - ((elapsed - 1.35) / 0.75) as f32;
                out.ignition_boot_phase_code = 3;
                out.ignition_sweep_progress = sweep_down.clamp(0.0, 1.0);
                out.actual_engine_rpm = self.bike.idle_rpm
                    + (self.bike.rev_limiter_rpm - self.bike.idle_rpm)
                        * out.ignition_sweep_progress as f64;
                out.normalized_rpm_ratio =
                    out.actual_engine_rpm / self.bike.redline_rpm.max(1000.0);
                out.engine_state = EngineState::Cranking;
                self.update_ancillaries(&mut out, safe_dt, 0.0, ax, lean);
                return out;
            } else {
                self.ignition_boot_phase_code = 4;
                self.cranking = false;
            }
        }
        out.ignition_boot_phase_code = 4;
        out.ignition_sweep_progress = 1.0;

        // Toroidal dynamic tire radius.
        let r_unloaded_mm = (self.bike.rear_tire_rim_inch * 25.4) * 0.5
            + self.bike.rear_tire_width_mm * (self.bike.rear_tire_aspect_percent / 100.0);
        let r_loaded_mm =
            r_unloaded_mm * (self.bike.rear_tire_squish_factor - 0.004 * (ax / GRAVITY));
        let abs_lean = lean.abs().clamp(0.0, 1.20);
        let r_lean_mm = r_loaded_mm - self.bike.rear_tire_crown_radius_mm * (1.0 - abs_lean.cos());
        let r_eff_mm = (r_lean_mm * (1.0 + 1.8e-6 * speed * speed)).max(180.0);
        out.effective_tire_radius_mm = r_eff_mm;

        // Slip ratio and kinematic RPM.
        let cos_lean = abs_lean.cos().max(0.30);
        let slip_lambda = ((ax / GRAVITY) * (0.035 / cos_lean)).max(0.0);
        out.slip_ratio_lambda = slip_lambda;
        out.traction_control_active = slip_lambda > 0.012;

        let wheel_rpm = (speed * (1.0 + slip_lambda) * 60.0) / (2.0 * PI * (r_eff_mm / 1000.0));
        let final_drive = self.final_drive_ratio();
        let max_gears = self.max_gears();
        for n in 0..MAX_GEARS {
            let g_ratio = if (n as i32) < max_gears {
                self.bike.gear_ratios[n]
            } else {
                self.bike.gear_ratios[(max_gears - 1) as usize]
            };
            out.kinematic_rpm_per_gear[n] =
                wheel_rpm * self.bike.primary_reduction_ratio * final_drive * g_ratio;
        }

        if self.shift_cooldown_sec > 0.0 {
            self.shift_cooldown_sec = (self.shift_cooldown_sec - safe_dt).max(0.0);
        }
        if self.shift_state_hold_sec > 0.0 {
            self.shift_state_hold_sec = (self.shift_state_hold_sec - safe_dt).max(0.0);
        }

        let aero_drag_force = 0.5 * 1.225 * self.bike.drag_cda * speed * speed;
        let rolling_force = 0.015 * self.bike.total_mass_kg * GRAVITY;
        let coasting_decel =
            -((aero_drag_force + rolling_force) / self.bike.total_mass_kg.max(80.0));

        // Every branch below assigns both values exactly once; the compiler
        // proves the assignment and the reader agree, so no dead defaults.
        let mut target_rpm: f64;
        let mut gear_confidence: f64;

        if !self.engine_running {
            self.current_gear = 0;
            self.is_clutch_pulled = true;
            self.transmission_state_code = 0;
            target_rpm = 0.0;
            out.engine_state = EngineState::Off;
            gear_confidence = 1.0;
        } else if self.manual_forced_gear >= 0 {
            let resolved_gear = self.manual_forced_gear.clamp(0, max_gears);
            self.current_gear = resolved_gear;
            self.is_clutch_pulled = self.manual_clutch_override;
            gear_confidence = 1.0;
            if resolved_gear == 0 {
                self.transmission_state_code = 0;
                target_rpm = if self.manual_throttle_rpm > 0.0 {
                    self.manual_throttle_rpm
                } else {
                    self.bike.idle_rpm
                };
            } else if self.is_clutch_pulled {
                self.transmission_state_code = 4;
                target_rpm = if self.manual_throttle_rpm > 0.0 {
                    self.manual_throttle_rpm
                } else {
                    self.bike.idle_rpm
                };
            } else {
                self.transmission_state_code = 1;
                target_rpm = if self.manual_throttle_rpm > 0.0 {
                    self.manual_throttle_rpm
                } else {
                    self.bike
                        .idle_rpm
                        .max(out.kinematic_rpm_per_gear[(resolved_gear - 1) as usize])
                };
            }
        } else if (self.current_gear <= 0 && speed < 0.90)
            || (self.current_gear > 0 && speed < 0.55)
        {
            // Coming to a stop: click down through the box. A real sequential
            // gearbox cannot jump 4 -> N, and the Kotlin guard would have to
            // hide the jump; stepping here keeps the engine's own invariant.
            if self.current_gear > 0 && self.shift_cooldown_sec <= 0.0 {
                let next_gear = self.current_gear - 1;
                self.register_gear_change(next_gear, 3);
            }
            self.is_clutch_pulled = self.current_gear > 0;
            self.transmission_state_code = if self.current_gear > 0 { 4 } else { 0 };
            target_rpm = if self.current_gear > 0 {
                self.bike.idle_rpm
            } else if acoustic_valid && input.acoustic_rpm > self.bike.idle_rpm {
                input.acoustic_rpm
            } else {
                self.bike.idle_rpm
            };
            gear_confidence = 1.0;
            self.cruise_timer_sec = 0.0;
            self.shift_confirm_sec = 0.0;
            self.pending_gear = 0;
        } else if self.bike.transmission_type == TransmissionType::Cvt {
            self.is_clutch_pulled = false;
            self.current_gear = 1;
            self.transmission_state_code = 1;
            let throttle_effort = clamp((ax + 0.25) / 2.60, 0.0, 1.0);
            let low_ratio = self.bike.gear_ratios[0].max(0.5);
            let high_ratio = self.bike.gear_ratios[(max_gears - 1) as usize].max(0.4);
            let speed_norm = clamp(speed / 30.0, 0.0, 1.0);
            let eff_ratio = low_ratio
                + (high_ratio - low_ratio) * clamp(speed_norm - throttle_effort * 0.28, 0.0, 1.0);
            let cvt_kin_rpm =
                wheel_rpm * self.bike.primary_reduction_ratio * final_drive * eff_ratio;
            let band_floor = self.bike.idle_rpm + 1600.0;
            let cvt_band_rpm =
                band_floor + (self.bike.max_power_rpm - band_floor) * throttle_effort;
            target_rpm = clamp(
                0.55 * cvt_kin_rpm + 0.45 * cvt_band_rpm,
                self.bike.idle_rpm + 900.0,
                self.bike.redline_rpm,
            );
            gear_confidence = 0.96;
        } else {
            let mut resolved_gear = self.current_gear;
            let coasting = speed > 1.2
                && (ax - coasting_decel).abs() < 0.32
                && acoustic_valid
                && input.acoustic_rpm < self.bike.idle_rpm * 1.45;

            if coasting {
                self.is_clutch_pulled = true;
                self.transmission_state_code = 4;
                target_rpm = clamp(
                    input.acoustic_rpm,
                    self.bike.idle_rpm,
                    self.bike.rev_limiter_rpm * 0.5,
                );
                gear_confidence = 0.55;
            } else {
                self.is_clutch_pulled = false;
                if resolved_gear <= 0 {
                    resolved_gear = 1;
                    self.register_gear_change(1, 1);
                }
                resolved_gear = resolved_gear.clamp(1, max_gears);

                if ax.abs() < 0.20 && speed > 5.0 {
                    self.cruise_timer_sec += safe_dt;
                } else {
                    self.cruise_timer_sec = 0.0;
                }

                let usable_span = (self.bike.redline_rpm - self.bike.idle_rpm).max(2000.0);
                let throttle_effort = clamp((ax - 0.15) / 3.10, 0.0, 1.0);
                let braking_effort = clamp((-ax - 0.80) / 3.50, 0.0, 1.0);

                let shift_up_rpm_for = |ecu: &Self, g: i32| -> f64 {
                    if g < 1 || g >= max_gears {
                        return ecu.bike.redline_rpm;
                    }
                    let cruise_adjust = if ecu.cruise_timer_sec > 1.6 {
                        -usable_span * 0.05
                    } else {
                        0.0
                    };
                    clamp(
                        ecu.drive_mode_upshift_target_rpm(g, throttle_effort) + cruise_adjust,
                        ecu.bike.idle_rpm + 1200.0,
                        ecu.bike.redline_rpm.min(ecu.bike.rev_limiter_rpm * 0.985),
                    )
                };

                let shift_down_rpm_for = |ecu: &Self, g: i32| -> f64 {
                    if g <= 1 || g > max_gears {
                        return ecu.bike.idle_rpm;
                    }
                    let i_prev = ecu.bike.gear_ratios[(g - 2) as usize].max(0.1);
                    let i_curr = ecu.bike.gear_ratios[(g - 1) as usize].max(0.1);
                    let step_ratio = i_curr / i_prev;
                    let peak_prev_up = ecu.drive_mode_upshift_target_rpm(g - 1, 1.0);
                    let prev_up = shift_up_rpm_for(ecu, g - 1);
                    let up_ref = prev_up + (peak_prev_up - prev_up) * braking_effort;
                    let hysteresis_ceiling = up_ref * step_ratio * 0.85;
                    let coast_effort = clamp(-ax / 3.0, 0.0, 1.0);
                    let base_down = ecu.bike.idle_rpm
                        + usable_span
                            * (ecu.drive.downshift_fraction
                                + 0.05 * throttle_effort
                                + 0.22 * braking_effort
                                + 0.10 * coast_effort);
                    clamp(
                        hysteresis_ceiling.min(base_down),
                        ecu.bike.idle_rpm * 1.12,
                        ecu.bike.redline_rpm * 0.70,
                    )
                };

                let mut acoustic_gear = resolved_gear;
                let mut acoustic_best_cost = 1.0e9;
                if acoustic_valid {
                    for g in 1..=max_gears {
                        let kin = out.kinematic_rpm_per_gear[(g - 1) as usize];
                        if kin < self.bike.idle_rpm * 0.55 || kin > self.bike.rev_limiter_rpm * 1.08
                        {
                            continue;
                        }
                        let cost =
                            (kin - input.acoustic_rpm).abs() / input.acoustic_rpm.max(1500.0);
                        if cost < acoustic_best_cost {
                            acoustic_best_cost = cost;
                            acoustic_gear = g;
                        }
                    }
                }

                let cur_kin = out.kinematic_rpm_per_gear
                    [(resolved_gear - 1).clamp(0, max_gears - 1) as usize];
                let cur_up_rpm = shift_up_rpm_for(self, resolved_gear);
                let down_rpm = shift_down_rpm_for(self, resolved_gear);

                let mut desired_gear = resolved_gear;
                if cur_kin > self.bike.rev_limiter_rpm * 0.96 && resolved_gear < max_gears {
                    desired_gear = resolved_gear + 1;
                } else if acoustic_valid && self.shift_cooldown_sec <= 0.0 {
                    let current_cost =
                        (cur_kin - input.acoustic_rpm).abs() / input.acoustic_rpm.max(1500.0);
                    let step = if acoustic_gear > resolved_gear {
                        1
                    } else if acoustic_gear < resolved_gear {
                        -1
                    } else {
                        0
                    };
                    let candidate_gear = (resolved_gear + step).clamp(1, max_gears);
                    if candidate_gear != resolved_gear {
                        let candidate_cost = (out.kinematic_rpm_per_gear
                            [(candidate_gear - 1) as usize]
                            - input.acoustic_rpm)
                            .abs()
                            / input.acoustic_rpm.max(1500.0);
                        if candidate_cost + 0.06 < current_cost {
                            desired_gear = candidate_gear;
                        }
                    }
                }

                if desired_gear == resolved_gear && self.shift_cooldown_sec <= 0.0 {
                    let not_hard_braking = ax > -0.65;
                    if resolved_gear < max_gears && not_hard_braking && cur_kin >= cur_up_rpm {
                        desired_gear = resolved_gear + 1;
                    } else if resolved_gear > 1 && cur_kin <= down_rpm {
                        desired_gear = resolved_gear - 1;
                    }
                }

                let mut req_confirm_sec = self.bike.transmission_type.shift_confirm_sec();
                if cur_kin > self.bike.rev_limiter_rpm * 0.96
                    || (braking_effort > 0.35 && desired_gear < resolved_gear)
                {
                    req_confirm_sec = req_confirm_sec.min(0.055);
                }
                if desired_gear != resolved_gear {
                    if self.pending_gear == desired_gear {
                        self.shift_confirm_sec += safe_dt;
                    } else {
                        self.pending_gear = desired_gear;
                        self.shift_confirm_sec = 0.0;
                    }
                    if self.shift_confirm_sec >= req_confirm_sec {
                        self.register_gear_change(
                            desired_gear,
                            if desired_gear > resolved_gear { 2 } else { 3 },
                        );
                        resolved_gear = self.current_gear;
                        self.pending_gear = 0;
                        self.shift_confirm_sec = 0.0;
                        self.cruise_timer_sec = 0.0;
                    }
                } else {
                    self.pending_gear = 0;
                    self.shift_confirm_sec = 0.0;
                }

                self.current_gear = resolved_gear.clamp(0, max_gears);
                if self.current_gear <= 0 {
                    self.current_gear = 1;
                }

                let final_kin = out.kinematic_rpm_per_gear[(self.current_gear - 1) as usize];
                let final_up_rpm = shift_up_rpm_for(self, self.current_gear);

                if acoustic_valid {
                    target_rpm = 0.62 * final_kin + 0.38 * input.acoustic_rpm;
                    let rel_err =
                        (final_kin - input.acoustic_rpm).abs() / input.acoustic_rpm.max(1200.0);
                    gear_confidence = clamp(1.0 - rel_err * 1.8, 0.35, 0.99);
                } else {
                    let lower = down_rpm.max(self.bike.idle_rpm);
                    let margin = (final_kin - lower)
                        .abs()
                        .min((final_up_rpm - final_kin).abs())
                        / final_up_rpm.max(1000.0);
                    gear_confidence = clamp(0.42 + margin * 0.9, 0.40, 0.92);
                    if self.cruise_timer_sec > 2.0 {
                        gear_confidence *= 0.88;
                    }
                    target_rpm = final_kin;
                }

                target_rpm = clamp(
                    target_rpm,
                    self.bike.idle_rpm,
                    self.bike.rev_limiter_rpm * 1.02,
                );
                if self.shift_state_hold_sec <= 0.0 {
                    self.transmission_state_code = 1;
                }
            }
        }
        self.gear_confidence = gear_confidence;

        // Rev limiter.
        let mut hitting_limiter = false;
        if target_rpm >= self.bike.rev_limiter_rpm {
            hitting_limiter = true;
            target_rpm = self.bike.rev_limiter_rpm;
        }

        // Second-order spring-damper needle, semi-implicit Euler at 2 ms.
        let prev_rpm = self.current_displayed_rpm;
        let omega_n = 42.0;
        let zeta = 0.88;
        let substeps = ((safe_dt / 0.002).ceil() as i32).max(1);
        let h = safe_dt / substeps as f64;
        for _ in 0..substeps {
            let error = target_rpm - self.current_displayed_rpm;
            let accel =
                omega_n * omega_n * error - 2.0 * zeta * omega_n * self.current_rpm_velocity;
            self.current_rpm_velocity += accel * h;
            self.current_displayed_rpm += self.current_rpm_velocity * h;
        }
        self.current_displayed_rpm = self.current_displayed_rpm.max(0.0);

        let bounce_active =
            hitting_limiter || self.current_displayed_rpm >= self.bike.rev_limiter_rpm - 80.0;
        let bounce_target = if bounce_active { 150.0 } else { 0.0 };
        let bounce_tau = if bounce_active { 0.035 } else { 0.140 };
        let bounce_alpha = clamp(safe_dt / bounce_tau, 0.0, 1.0);
        self.rev_limiter_bounce_amp_rpm +=
            (bounce_target - self.rev_limiter_bounce_amp_rpm) * bounce_alpha;

        let instant_deriv = (self.current_displayed_rpm - prev_rpm) / safe_dt;
        self.filtered_rpm_derivative = 0.82 * self.filtered_rpm_derivative + 0.18 * instant_deriv;

        if self.current_displayed_rpm >= self.peak_hold_rpm {
            self.peak_hold_rpm = self.current_displayed_rpm;
            self.peak_hold_timer_sec = 1.8;
        } else if self.peak_hold_timer_sec > 0.0 {
            self.peak_hold_timer_sec -= safe_dt;
        } else {
            self.peak_hold_rpm = self
                .current_displayed_rpm
                .max(self.peak_hold_rpm - 2800.0 * safe_dt);
        }

        if self.gear_shift_anim_progress < 1.0 {
            self.gear_shift_anim_progress =
                (self.gear_shift_anim_progress + (safe_dt / 0.160) as f32).min(1.0);
        }

        let throttle_for_light = clamp((ax - 0.15) / 3.10, 0.0, 1.0);
        let usable_span_light = (self.bike.redline_rpm - self.bike.idle_rpm).max(2000.0);
        let cruise_light_adjust = if self.cruise_timer_sec > 1.6 {
            -usable_span_light * 0.05
        } else {
            0.0
        };
        let base_opt_rpm = if !self.shift_light.auto_optimal_mode {
            self.shift_light.manual_stage2_rpm
        } else if self.current_gear >= max_gears {
            self.bike.redline_rpm
        } else {
            clamp(
                self.drive_mode_upshift_target_rpm(self.current_gear, throttle_for_light)
                    + cruise_light_adjust,
                self.bike.idle_rpm + 1200.0,
                self.bike.rev_limiter_rpm * 0.985,
            )
        };

        let positive_rate = self.filtered_rpm_derivative.max(0.0);
        let reaction_lead = (positive_rate * self.shift_light.human_reaction_time_sec).min(1400.0);
        let dynamic_stage2 = if self.shift_light.auto_optimal_mode {
            (base_opt_rpm - reaction_lead).max(self.bike.idle_rpm + 2000.0)
        } else {
            self.shift_light.manual_stage2_rpm
        };
        let dynamic_stage1 = if self.shift_light.auto_optimal_mode {
            (dynamic_stage2 - self.shift_light.stage1_warn_delta_rpm)
                .max(self.bike.idle_rpm + 1200.0)
        } else {
            self.shift_light.manual_stage1_rpm
        };

        let time_sec = input.timestamp_nanos as f64 * 1e-9;
        let mut shift_state = 0;
        let mut flash_on = false;
        let mut color_invert = false;
        if hitting_limiter || self.current_displayed_rpm >= self.bike.rev_limiter_rpm - 80.0 {
            shift_state = 3;
            flash_on = (time_sec * 12.0).rem_euclid(1.0) < 0.5;
            color_invert = flash_on;
        } else if self.current_displayed_rpm >= dynamic_stage2 {
            shift_state = 2;
            flash_on = (time_sec * 8.0).rem_euclid(1.0) < 0.5;
            color_invert = flash_on;
        } else if self.current_displayed_rpm >= dynamic_stage1 {
            shift_state = 1;
            flash_on = true;
        }

        let engine_trq = self.bike.torque_at_rpm(self.current_displayed_rpm);
        let gear_ratio = if self.current_gear >= 1 && self.current_gear <= max_gears {
            self.bike.gear_ratios[(self.current_gear - 1) as usize]
        } else {
            0.0
        };
        let eff = clamp(self.bike.drivetrain_efficiency, 0.75, 0.98);
        let wheel_torque = if !self.is_clutch_pulled && self.current_gear > 0 {
            engine_trq * self.bike.primary_reduction_ratio * final_drive * gear_ratio * eff
        } else {
            0.0
        };
        let engine_power_kw =
            (engine_trq * self.current_displayed_rpm * 2.0 * PI) / (60.0 * 1000.0);
        let wheel_hp = if !self.is_clutch_pulled && self.current_gear > 0 {
            engine_power_kw * 1.34102209 * eff
        } else {
            0.0
        };

        out.current_gear = self.current_gear;
        out.is_neutral = self.current_gear == 0;
        out.is_clutch_pulled = self.is_clutch_pulled;
        out.transmission_state_code = self.transmission_state_code;
        let limiter_shiver = if bounce_active {
            self.rev_limiter_bounce_amp_rpm * (time_sec * 2.0 * PI * 11.0).sin()
        } else {
            0.0
        };
        out.actual_engine_rpm = clamp(
            self.current_displayed_rpm + limiter_shiver,
            0.0,
            self.bike.rev_limiter_rpm + 250.0,
        );
        out.normalized_rpm_ratio = self.current_displayed_rpm / self.bike.redline_rpm.max(1000.0);
        out.peak_hold_rpm = self.peak_hold_rpm;
        out.rpm_derivative_per_sec = self.filtered_rpm_derivative;
        out.stage1_shift_rpm = dynamic_stage1;
        out.stage2_shift_rpm = dynamic_stage2;
        out.shift_light_state_code = shift_state;
        out.shift_flash_phase_on = flash_on;
        out.full_color_inversion_active = color_invert;
        out.gear_shift_anim_progress = self.gear_shift_anim_progress;
        out.estimated_wheel_hp = wheel_hp;
        out.estimated_wheel_torque_nm = wheel_torque;
        out.gear_confidence = self.gear_confidence;
        out.instant_power_hp = wheel_hp;
        out.instant_torque_nm = wheel_torque;

        // Wheelie analyzer with slope baseline.
        let pitch_rate = (pitch - self.prev_pitch_rad) / safe_dt;
        self.prev_pitch_rad = pitch;
        if !self.wheelie_active && pitch_rate.abs() < 0.21 {
            let alpha = clamp(safe_dt / 2.5, 0.0, 0.05);
            self.road_slope_baseline_rad =
                (1.0 - alpha) * self.road_slope_baseline_rad + alpha * pitch;
        }
        let raw_wheelie_deg = (pitch - self.road_slope_baseline_rad) * (180.0 / PI);
        let clean_wheelie_deg = clamp(raw_wheelie_deg, 0.0, 72.0);
        let abs_lean_deg = lean.abs() * (180.0 / PI);
        let can_wheelie = self.analyzers.wheelie_enabled && speed > 1.8 && abs_lean_deg < 22.0;

        if !self.wheelie_active {
            if can_wheelie && clean_wheelie_deg >= self.analyzers.wheelie_enter_deg {
                self.wheelie_active = true;
                self.current_wheelie_duration_sec = safe_dt;
                self.current_wheelie_distance_meters = speed * safe_dt;
                self.current_wheelie_peak_angle_deg = clean_wheelie_deg;
                self.wheelie_summary_hold_sec = 3.2;
                self.max_wheelie_angle_deg = self.max_wheelie_angle_deg.max(clean_wheelie_deg);
                self.longest_wheelie_duration_sec = self
                    .longest_wheelie_duration_sec
                    .max(self.current_wheelie_duration_sec);
                self.longest_wheelie_distance_meters = self
                    .longest_wheelie_distance_meters
                    .max(self.current_wheelie_distance_meters);
            } else if self.wheelie_summary_hold_sec > 0.0 {
                self.wheelie_summary_hold_sec = (self.wheelie_summary_hold_sec - safe_dt).max(0.0);
            }
        } else if can_wheelie && clean_wheelie_deg >= self.analyzers.wheelie_exit_deg {
            self.current_wheelie_duration_sec += safe_dt;
            self.current_wheelie_distance_meters += speed * safe_dt;
            self.current_wheelie_peak_angle_deg =
                self.current_wheelie_peak_angle_deg.max(clean_wheelie_deg);
            self.max_wheelie_angle_deg = self.max_wheelie_angle_deg.max(clean_wheelie_deg);
            self.longest_wheelie_duration_sec = self
                .longest_wheelie_duration_sec
                .max(self.current_wheelie_duration_sec);
            self.longest_wheelie_distance_meters = self
                .longest_wheelie_distance_meters
                .max(self.current_wheelie_distance_meters);
            self.wheelie_summary_hold_sec = 3.2;
        } else {
            self.wheelie_active = false;
        }

        out.is_wheelie_active = self.wheelie_active;
        out.is_wheelie_summary_visible = self.wheelie_active || self.wheelie_summary_hold_sec > 0.0;
        out.wheelie_angle_deg = if self.wheelie_active {
            clean_wheelie_deg
        } else if self.wheelie_summary_hold_sec > 0.0 {
            self.current_wheelie_peak_angle_deg
        } else {
            0.0
        };
        out.current_wheelie_duration_sec = self.current_wheelie_duration_sec;
        out.current_wheelie_distance_meters = self.current_wheelie_distance_meters;
        out.max_wheelie_angle_deg = self.max_wheelie_angle_deg;
        out.longest_wheelie_duration_sec = self.longest_wheelie_duration_sec;
        out.longest_wheelie_distance_meters = self.longest_wheelie_distance_meters;

        out.engine_state = if self.cranking {
            EngineState::Cranking
        } else if self.coolant_temp_c >= 112.0 {
            EngineState::Overheated
        } else if self.current_displayed_rpm < self.bike.idle_rpm * 1.08 {
            EngineState::Idle
        } else {
            EngineState::Running
        };

        self.update_ancillaries(&mut out, safe_dt, speed, ax, lean);
        out
    }

    /// Thermal, fuel, electrical, wear, service and performance models.
    /// Kept separate from the drivetrain so each one can be reasoned about.
    fn update_ancillaries(&mut self, out: &mut EcuOutput, dt: f64, speed: f64, ax: f64, lean: f64) {
        let rpm = if self.engine_running {
            self.current_displayed_rpm.max(0.0)
        } else {
            0.0
        };
        let rpm_ratio = clamp(rpm / self.bike.redline_rpm.max(1000.0), 0.0, 1.15);
        let engine_load = clamp((ax.max(0.0) / 4.0) * 0.65 + rpm_ratio * 0.55, 0.0, 1.0);
        let throttle = clamp(engine_load * 1.12, 0.0, 1.0);

        // ---- thermal ------------------------------------------------------
        // Lumped coolant loop: combustion heat in, radiator heat out. The
        // conductance grows with ram air and jumps when the fan latches, so a
        // standing bike cycles the fan instead of pegging the 135 C clamp.
        let ambient = self.environment.ambient_temp_c;
        let crank_kw = if self.engine_running {
            (self.bike.torque_at_rpm(rpm) * rpm * 2.0 * PI) / (60.0 * 1000.0)
        } else {
            0.0
        };
        let warm_factor = smoothstep(50.0, 82.0, self.coolant_temp_c);
        let heat_w = if self.engine_running {
            self.engine_off_seconds = 0.0;
            (IDLE_HEAT_W + HEAT_PER_CRANK_KW * crank_kw) * (1.0 + 1.4 * (1.0 - warm_factor))
        } else {
            self.engine_off_seconds += dt;
            260.0 * (-self.engine_off_seconds / HEAT_SOAK_TAU_SEC).exp()
        };
        // The thermostat cracks open at 78 C and is fully open at 86 C.
        let thermostat = smoothstep(78.0, 86.0, self.coolant_temp_c);
        // The fan relay latches: 103 C on, 96 C off. A per-frame comparison
        // would flicker the needle at the threshold.
        if self.coolant_temp_c >= 103.0 {
            self.fan_on = true;
        } else if self.coolant_temp_c <= 96.0 {
            self.fan_on = false;
        }
        let fan_w_per_k = if self.fan_on { 100.0 } else { 0.0 };
        let conductance_w_per_k = (25.0 + 8.0 * speed.max(0.0) + fan_w_per_k) * thermostat;
        let cooling_w = conductance_w_per_k * (self.coolant_temp_c - ambient);
        self.coolant_temp_c = (self.coolant_temp_c
            + (heat_w - cooling_w) / THERMAL_MASS_J_PER_K * dt)
            .clamp(ambient - 5.0, 135.0);
        self.display_coolant_temp_c += (self.coolant_temp_c - self.display_coolant_temp_c)
            * smoothing_alpha(dt, TEMP_DISPLAY_TAU_SEC);

        let oil_target = if self.engine_running {
            self.coolant_temp_c + 8.0 + engine_load * 6.0
        } else {
            ambient
        };
        self.oil_temp_c += (oil_target - self.oil_temp_c) * smoothing_alpha(dt, 150.0);
        let speed_cooling = clamp(speed / 25.0, 0.0, 1.0);
        let intake_target = if self.engine_running {
            ambient + 6.0 + (1.0 - speed_cooling) * 16.0 + engine_load * 4.0
        } else {
            ambient
        };
        self.intake_air_temp_c +=
            (intake_target - self.intake_air_temp_c) * smoothing_alpha(dt, 18.0);
        let exhaust_target = if self.engine_running {
            260.0 + engine_load * 430.0 + rpm_ratio * 160.0
        } else {
            ambient
        };
        self.exhaust_temp_c += (exhaust_target - self.exhaust_temp_c) * smoothing_alpha(dt, 9.0);
        let gearbox_target = if self.engine_running {
            self.oil_temp_c + 4.0 + engine_load * 8.0
        } else {
            ambient
        };
        self.gearbox_temp_c += (gearbox_target - self.gearbox_temp_c) * smoothing_alpha(dt, 90.0);

        // ---- tires and brakes ---------------------------------------------
        let lean_deg = lean.abs() * (180.0 / PI);
        let tire_target = ambient + 4.0 + speed * 0.30 + lean_deg * 0.55 + ax.abs() * 1.2;
        self.tire_rear_temp_c += (tire_target - self.tire_rear_temp_c) * smoothing_alpha(dt, 160.0);
        self.tire_front_temp_c +=
            (tire_target - 4.0 - self.tire_front_temp_c) * smoothing_alpha(dt, 170.0);

        let decel = (-ax).max(0.0);
        let brake_energy = decel * self.bike.total_mass_kg * speed;
        self.brake_front_temp_c += brake_energy * 0.00055;
        self.brake_rear_temp_c += brake_energy * 0.00028;
        let brake_cool_tau = 22.0 + 18.0 * speed_cooling;
        self.brake_front_temp_c +=
            (ambient + 4.0 - self.brake_front_temp_c) * smoothing_alpha(dt, brake_cool_tau);
        self.brake_rear_temp_c +=
            (ambient + 3.0 - self.brake_rear_temp_c) * smoothing_alpha(dt, brake_cool_tau);

        let front_pressure =
            self.bike.tire_front_cold_bar * (1.0 + (self.tire_front_temp_c - 20.0) * 0.0034);
        let rear_pressure =
            self.bike.tire_rear_cold_bar * (1.0 + (self.tire_rear_temp_c - 20.0) * 0.0034);

        // ---- fuel ----------------------------------------------------------
        let displacement_factor = (self.bike.displacement_cc / 400.0).sqrt().max(0.6);
        let idle_flow_lph = 0.52 * displacement_factor;
        let bsfc_g_per_kwh = 310.0 - 70.0 * engine_load;
        let load_flow_lph = crank_kw * bsfc_g_per_kwh / 745.0;
        let fuel_flow_lph = if self.engine_running {
            idle_flow_lph + load_flow_lph
        } else {
            0.0
        };
        let used_l = fuel_flow_lph * dt / 3600.0;
        self.fuel_level_l = (self.fuel_level_l - used_l).max(0.0);
        self.fuel_used_l += used_l;
        let distance_km = speed * dt / 1000.0;
        self.fuel_distance_km += distance_km;
        self.trip_km += distance_km;
        self.odometer_km += distance_km;
        if self.engine_running {
            self.engine_hours += dt / 3600.0;
        }
        self.top_speed_kmh = self.top_speed_kmh.max(speed * 3.6);

        let instant_economy = if speed > 1.0 && fuel_flow_lph > 0.0 {
            fuel_flow_lph / (speed * 3.6) * 100.0
        } else {
            0.0
        };
        let average_economy = if self.fuel_distance_km > 0.05 && self.fuel_used_l > 0.001 {
            self.fuel_used_l / self.fuel_distance_km * 100.0
        } else {
            0.0
        };
        let remaining_ratio = clamp(
            self.fuel_level_l / self.bike.fuel_capacity_l.max(0.1),
            0.0,
            1.0,
        );
        let economy_for_range = if self.fuel_distance_km > 1.0 && average_economy > 0.5 {
            average_economy
        } else if instant_economy > 0.5 && instant_economy < 25.0 {
            instant_economy
        } else {
            4.5
        };
        let range_km = (self.fuel_level_l / economy_for_range * 100.0).max(0.0);

        // ---- electrical ----------------------------------------------------
        // A motorcycle stator turns with the crank, so a running engine always
        // charges; the regulator just holds a lower voltage at idle. Reporting
        // "no charge" below 1200 rpm lit the warning lamp on every healthy idle.
        let charging_active = self.engine_running;
        if self.engine_running {
            self.battery_soc_percent = (self.battery_soc_percent + dt * 0.02).min(98.0);
            self.battery_voltage = if self.cranking {
                10.4
            } else if rpm < ALTERNATOR_RISE_RPM {
                13.6 + (rpm / ALTERNATOR_RISE_RPM) * 0.4
            } else {
                14.15 - 0.25 * clamp(rpm_ratio, 0.0, 1.0)
            };
        } else {
            self.battery_soc_percent = (self.battery_soc_percent - dt * 0.00002).max(0.0);
            self.battery_voltage = 11.9 + 0.7 * (self.battery_soc_percent / 100.0);
        }
        if self.cranking {
            self.battery_voltage = 10.4;
        }

        // ---- wear and service ---------------------------------------------
        let launch_wear = if speed < 4.0 && ax > 1.2 && self.current_gear > 0 {
            ax * 0.0009
        } else {
            0.0
        };
        self.clutch_wear_percent = (self.clutch_wear_percent + launch_wear).min(100.0);
        let chain_wear_per_km = 0.00035
            + 0.00025 * clamp(rpm_ratio, 0.0, 1.0)
            + 0.00020 * clamp(ax.abs() / 5.0, 0.0, 1.0);
        self.chain_wear_percent =
            (self.chain_wear_percent + distance_km * chain_wear_per_km).min(100.0);
        let brake_wear = brake_energy * 1.8e-8;
        self.brake_pad_wear_percent = (self.brake_pad_wear_percent + brake_wear).min(100.0);

        let service_span = self.bike.service_interval_km.max(500.0);
        let since_service = (self.odometer_km - self.bike.last_service_odometer_km).max(0.0);
        let service_remaining = (service_span - since_service).max(0.0);

        // ---- performance computer -----------------------------------------
        let speed_kmh = speed * 3.6;
        if speed < 0.5 && ax.abs() < 0.3 {
            self.accel_run_active = false;
            self.accel_run_time = 0.0;
            self.accel_run_distance_m = 0.0;
            self.quarter_mile_done = false;
        }
        if ax > 0.6 && speed_kmh < 5.0 {
            self.accel_run_active = true;
            self.accel_run_time = 0.0;
            self.accel_run_distance_m = 0.0;
            self.quarter_mile_done = false;
        }
        if self.accel_run_active {
            self.accel_run_time += dt;
            self.accel_run_distance_m += speed * dt;
            if self.zero_to_hundred_sec <= 0.0 && speed_kmh >= 100.0 {
                self.zero_to_hundred_sec = self.accel_run_time;
            }
            if self.zero_to_sixty_mph_sec <= 0.0 && speed_kmh >= 96.5606 {
                self.zero_to_sixty_mph_sec = self.accel_run_time;
            }
            if !self.quarter_mile_done && self.accel_run_distance_m >= 402.336 {
                self.quarter_mile_done = true;
                self.quarter_mile_sec = self.accel_run_time;
                self.quarter_mile_trap_kmh = speed_kmh;
            }
        }

        let lateral_g = (speed * lean.abs().sin() / GRAVITY).abs();
        self.peak_lateral_g = self.peak_lateral_g.max(lateral_g);
        self.peak_accel_g = self.peak_accel_g.max(ax / GRAVITY);
        self.peak_braking_g = self.peak_braking_g.max((-ax) / GRAVITY);

        // ---- warning policy ------------------------------------------------
        if remaining_ratio < 0.15 {
            self.low_fuel_latched = true;
        }
        if remaining_ratio > 0.22 {
            self.low_fuel_latched = false;
        }
        if service_remaining < 300.0 {
            self.service_due_latched = true;
        }
        if service_remaining > 600.0 {
            self.service_due_latched = false;
        }

        let oil_pressure = if self.engine_running {
            (0.9 + rpm_ratio * 3.7).max(0.4)
        } else {
            0.0
        };
        let battery_low = !self.engine_running && self.battery_voltage < 12.0;
        let tire_warning = (front_pressure - self.bike.tire_front_cold_bar).abs()
            > self.bike.tire_front_cold_bar * 0.22
            || (rear_pressure - self.bike.tire_rear_cold_bar).abs()
                > self.bike.tire_rear_cold_bar * 0.22;
        let brake_hot = self.brake_front_temp_c > 380.0 || self.brake_rear_temp_c > 300.0;
        let coolant_hot = self.coolant_temp_c > 108.0;
        let oil_low = self.engine_running && oil_pressure < 0.8;
        let check_engine =
            coolant_hot || oil_low || self.coolant_temp_c.is_nan() || self.oil_temp_c > 130.0;

        let warnings = WarningLamps {
            low_fuel: self.low_fuel_latched,
            coolant_hot,
            oil_pressure_low: oil_low,
            battery_low,
            tire_pressure: tire_warning,
            brake_hot,
            service_due: self.service_due_latched,
            check_engine,
            abs_active: ax < -5.0 && speed > 2.0,
            traction_control: out.traction_control_active,
            quickshifter_ready: self.bike.transmission_type == TransmissionType::Quickshifter
                && rpm_ratio > 0.45,
            launch_control: self.accel_run_active && speed_kmh < 40.0,
        };
        let mut mask = 0u32;
        for (bit, active) in [
            warnings.low_fuel,
            warnings.coolant_hot,
            warnings.oil_pressure_low,
            warnings.battery_low,
            warnings.tire_pressure,
            warnings.brake_hot,
            warnings.service_due,
            warnings.check_engine,
            warnings.abs_active,
            warnings.traction_control,
            warnings.quickshifter_ready,
            warnings.launch_control,
        ]
        .iter()
        .enumerate()
        {
            if *active {
                mask |= 1 << bit;
            }
        }

        out.engine_load_percent = engine_load * 100.0;
        out.throttle_percent = throttle * 100.0;
        out.coolant_temp_c = self.display_coolant_temp_c;
        out.oil_temp_c = self.oil_temp_c;
        out.intake_air_temp_c = self.intake_air_temp_c;
        out.exhaust_temp_c = self.exhaust_temp_c;
        out.gearbox_temp_c = self.gearbox_temp_c;
        out.oil_pressure_bar = oil_pressure;
        out.fuel_pressure_bar = if self.engine_running {
            3.0 + engine_load * 0.5
        } else {
            0.0
        };
        out.map_kpa = if self.engine_running {
            32.0 + throttle * 69.0
        } else {
            101.3
        };
        out.lambda_afr = if self.engine_running {
            14.7 - engine_load * 2.2
        } else {
            14.7
        };
        out.fuel_level_ratio = remaining_ratio;
        out.fuel_level_liters = self.fuel_level_l;
        out.fuel_range_km = range_km;
        out.fuel_economy_l_per_100km = instant_economy;
        out.average_economy_l_per_100km = average_economy;
        out.fuel_flow_lph = fuel_flow_lph;
        out.battery_voltage = self.battery_voltage;
        out.battery_soc_percent = self.battery_soc_percent;
        out.radiator_fan_active = self.fan_on;
        out.charging_system_active = charging_active;
        out.tire_front_pressure_bar = front_pressure;
        out.tire_rear_pressure_bar = rear_pressure;
        out.tire_front_temp_c = self.tire_front_temp_c;
        out.tire_rear_temp_c = self.tire_rear_temp_c;
        out.brake_front_temp_c = self.brake_front_temp_c;
        out.brake_rear_temp_c = self.brake_rear_temp_c;
        out.clutch_wear_percent = self.clutch_wear_percent;
        out.chain_wear_percent = self.chain_wear_percent;
        out.brake_pad_wear_percent = self.brake_pad_wear_percent;
        out.service_remaining_km = service_remaining;
        out.service_progress = clamp(since_service / service_span, 0.0, 1.0);
        out.trip_distance_km = self.trip_km;
        out.odometer_km = self.odometer_km;
        out.engine_hours = self.engine_hours;
        out.top_speed_kmh = self.top_speed_kmh;
        out.zero_to_hundred_sec = self.zero_to_hundred_sec;
        out.zero_to_sixty_mph_sec = self.zero_to_sixty_mph_sec;
        out.quarter_mile_sec = self.quarter_mile_sec;
        out.quarter_mile_trap_kmh = self.quarter_mile_trap_kmh;
        out.peak_lateral_g = self.peak_lateral_g;
        out.peak_accel_g = self.peak_accel_g;
        out.peak_braking_g = self.peak_braking_g;
        out.warnings = warnings;
        out.warning_mask = mask;
        out.traction_control_active = out.warnings.traction_control;

        // Idle stability: standard deviation proxy, shown on the diagnostics pod.
        if self.engine_running && rpm < self.bike.idle_rpm * 1.10 {
            let err = rpm - self.bike.idle_rpm;
            self.idle_rpm_error_ema = 0.95 * self.idle_rpm_error_ema + 0.05 * err * err;
        }
        let _ = self.idle_rpm_error_ema;
    }

    /// Reset every trip-level accumulator. Records (top speed, best times) stay.
    pub fn reset_trip(&mut self) {
        self.trip_km = 0.0;
        self.fuel_used_l = 0.0;
        self.fuel_distance_km = 0.0;
        self.engine_hours = 0.0;
    }

    /// Reset the performance records as a user would from the cluster.
    pub fn reset_performance_records(&mut self) {
        self.top_speed_kmh = 0.0;
        self.zero_to_hundred_sec = 0.0;
        self.zero_to_sixty_mph_sec = 0.0;
        self.quarter_mile_sec = 0.0;
        self.quarter_mile_trap_kmh = 0.0;
        self.peak_lateral_g = 0.0;
        self.peak_accel_g = 0.0;
        self.peak_braking_g = 0.0;
        self.quarter_mile_done = false;
        self.accel_run_active = false;
        self.accel_run_time = 0.0;
        self.accel_run_distance_m = 0.0;
    }

    /// Drag-box reset: best 0-100 / 0-60 / quarter-mile and the live run only.
    /// Top speed and the G peaks belong to "peaks", not to the drag box.
    pub fn reset_drag_records(&mut self) {
        self.zero_to_hundred_sec = 0.0;
        self.zero_to_sixty_mph_sec = 0.0;
        self.quarter_mile_sec = 0.0;
        self.quarter_mile_trap_kmh = 0.0;
        self.quarter_mile_done = false;
        self.accel_run_active = false;
        self.accel_run_time = 0.0;
        self.accel_run_distance_m = 0.0;
    }

    /// Peak reset: top speed, G peaks and wheelie records; drag times stay.
    pub fn reset_peaks(&mut self) {
        self.top_speed_kmh = 0.0;
        self.peak_lateral_g = 0.0;
        self.peak_accel_g = 0.0;
        self.peak_braking_g = 0.0;
        self.reset_wheelie_records();
    }

    pub fn reset_wheelie_records(&mut self) {
        self.max_wheelie_angle_deg = 0.0;
        self.longest_wheelie_duration_sec = 0.0;
        self.longest_wheelie_distance_meters = 0.0;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn run(ecu: &mut VirtualEcu, seconds: f64, speed: f64, ax: f64) -> EcuOutput {
        let mut last = EcuOutput::default();
        let steps = (seconds * 120.0) as i64;
        for i in 0..steps {
            last = ecu.step(EcuInput {
                timestamp_nanos: i * 8_333_333,
                dt_sec: 1.0 / 120.0,
                true_speed_ms: speed,
                longitudinal_accel_ms2: ax,
                ..EcuInput::default()
            });
        }
        last
    }

    #[test]
    fn starts_in_neutral_at_idle() {
        let mut ecu = VirtualEcu::default();
        let out = run(&mut ecu, 2.0, 0.0, 0.0);
        assert_eq!(out.current_gear, 0);
        assert!(out.is_neutral);
        assert!((out.actual_engine_rpm - ecu.bike().idle_rpm).abs() < 80.0);
    }

    #[test]
    fn accelerates_through_gears_sequentially() {
        let mut ecu = VirtualEcu::default();
        let mut previous = 0;
        for step in 0..(120 * 40) {
            let t = step as f64 / 120.0;
            let speed = (t * 3.2).min(42.0);
            let ax = if speed < 42.0 { 2.6 } else { 0.0 };
            let out = ecu.step(EcuInput {
                timestamp_nanos: step * 8_333_333,
                dt_sec: 1.0 / 120.0,
                true_speed_ms: speed,
                longitudinal_accel_ms2: ax,
                ..EcuInput::default()
            });
            assert!(
                (out.current_gear - previous).abs() <= 1,
                "gear jumped from {previous} to {}",
                out.current_gear
            );
            previous = out.current_gear;
        }
        assert!(previous >= 3, "expected at least 3rd gear, got {previous}");
    }

    #[test]
    fn shift_light_is_ordered() {
        let mut ecu = VirtualEcu::default();
        let out = run(&mut ecu, 3.0, 30.0, 0.0);
        assert!(out.stage1_shift_rpm < out.stage2_shift_rpm);
    }

    #[test]
    fn fuel_level_only_falls_and_range_is_positive() {
        let mut ecu = VirtualEcu::default();
        let before = ecu.fuel_level_l;
        let out = run(&mut ecu, 120.0, 20.0, 0.5);
        assert!(ecu.fuel_level_l < before);
        assert!(out.fuel_range_km > 0.0);
        assert!(
            (out.fuel_level_ratio - ecu.fuel_level_l / ecu.bike().fuel_capacity_l).abs() < 1e-6
        );
    }

    #[test]
    fn coolant_warms_up_and_stays_below_boiling() {
        let mut ecu = VirtualEcu::default();
        let out = run(&mut ecu, 600.0, 25.0, 0.4);
        assert!(out.coolant_temp_c > 70.0);
        assert!(out.coolant_temp_c < 112.0);
        assert!(out.oil_temp_c > 60.0);
    }

    #[test]
    fn battery_charges_when_running() {
        let mut ecu = VirtualEcu::default();
        let out = run(&mut ecu, 5.0, 10.0, 0.0);
        assert!(out.battery_voltage > 12.8);
        assert!(out.battery_voltage < 15.0);
    }

    #[test]
    fn tire_pressure_rises_with_temperature() {
        let mut ecu = VirtualEcu::default();
        let cold = ecu.bike().tire_rear_cold_bar;
        let out = run(&mut ecu, 300.0, 30.0, 1.0);
        assert!(out.tire_rear_pressure_bar > cold);
        assert!(out.tire_rear_pressure_bar < cold * 1.4);
    }

    #[test]
    fn service_countdown_follows_distance() {
        let mut ecu = VirtualEcu::default();
        let out = run(&mut ecu, 60.0, 30.0, 0.0);
        assert!(out.service_remaining_km < ecu.bike().service_interval_km);
        assert!(out.odometer_km > 0.0);
    }

    #[test]
    fn performance_timer_records_zero_to_hundred() {
        let mut ecu = VirtualEcu::default();
        for step in 0..(120 * 30) {
            let t = step as f64 / 120.0;
            let speed = (t * 4.0).min(40.0);
            let out = ecu.step(EcuInput {
                timestamp_nanos: step * 8_333_333,
                dt_sec: 1.0 / 120.0,
                true_speed_ms: speed,
                longitudinal_accel_ms2: if speed < 40.0 { 4.0 } else { 0.0 },
                ..EcuInput::default()
            });
            if speed * 3.6 >= 100.0 {
                assert!(out.zero_to_hundred_sec > 0.0);
                break;
            }
        }
        assert!(ecu.zero_to_hundred_sec > 0.0);
    }

    #[test]
    fn wheelie_starts_and_stops_with_hysteresis() {
        let mut ecu = VirtualEcu::default();
        let mut active = false;
        for step in 0..(120 * 4) {
            let t = step as f64 / 120.0;
            let pitch = if (0.5..2.0).contains(&t) { 0.20 } else { 0.02 };
            let out = ecu.step(EcuInput {
                timestamp_nanos: step * 8_333_333,
                dt_sec: 1.0 / 120.0,
                true_speed_ms: 10.0,
                pitch_angle_rad: pitch,
                ..EcuInput::default()
            });
            if out.is_wheelie_active {
                active = true;
            }
        }
        assert!(active);
        assert!(
            !ecu.step(EcuInput {
                timestamp_nanos: 5_000_000_000,
                dt_sec: 1.0 / 120.0,
                true_speed_ms: 10.0,
                pitch_angle_rad: 0.0,
                ..EcuInput::default()
            })
            .is_wheelie_active
        );
    }

    #[test]
    fn warnings_are_a_bitmask() {
        let mut ecu = VirtualEcu::default();
        let out = run(&mut ecu, 2.0, 0.0, 0.0);
        assert_eq!(out.warning_mask & 1, 0);
        ecu.fuel_level_l = 0.1;
        let out = run(&mut ecu, 1.0, 0.0, 0.0);
        assert!(out.warnings.low_fuel);
        assert_eq!(out.warning_mask & 1, 1);
    }
}
