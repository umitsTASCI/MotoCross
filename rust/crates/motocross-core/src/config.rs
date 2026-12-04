//! Bike mechanical configuration, ride modes and validated user settings.
//!
//! The Golden Rule of MotoCross applies here too: this is the only mechanical
//! source of truth. Every gauge skin merely renders the numbers produced from
//! one `BikeConfig`.

use crate::math::{clamp, finite_or};

pub const MAX_GEARS: usize = 8;
pub const MAX_TORQUE_POINTS: usize = 16;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum TransmissionType {
    Manual,
    Quickshifter,
    Dct,
    Cvt,
}

impl TransmissionType {
    pub fn from_code(code: i32) -> Self {
        match code {
            1 => Self::Quickshifter,
            2 => Self::Dct,
            3 => Self::Cvt,
            _ => Self::Manual,
        }
    }

    pub fn code(self) -> i32 {
        match self {
            Self::Manual => 0,
            Self::Quickshifter => 1,
            Self::Dct => 2,
            Self::Cvt => 3,
        }
    }

    /// Shift confirmation delay, matching `BikeMechanicalProfile.TransmissionType`.
    pub fn shift_confirm_sec(self) -> f64 {
        match self {
            Self::Manual => 0.120,
            Self::Quickshifter => 0.065,
            Self::Dct => 0.055,
            Self::Cvt => 0.040,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ShiftCeiling {
    /// Stay around peak torque: lowest fuel burn.
    Economy,
    /// Mechanical optimum: the factory behaviour.
    Urban,
    /// Pull to redline.
    Sport,
    /// The rider's own window.
    Custom,
}

impl ShiftCeiling {
    pub fn from_code(code: i32) -> Self {
        match code {
            0 => Self::Economy,
            1 => Self::Urban,
            2 => Self::Sport,
            _ => Self::Custom,
        }
    }

    pub fn code(self) -> i32 {
        match self {
            Self::Economy => 0,
            Self::Urban => 1,
            Self::Sport => 2,
            Self::Custom => 3,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum CoolingType {
    Liquid,
    AirOil,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Default)]
pub enum EngineState {
    #[default]
    Off,
    Cranking,
    FastIdle,
    Idle,
    Running,
    Overheated,
}

impl EngineState {
    pub fn code(self) -> i32 {
        match self {
            Self::Off => 0,
            Self::Cranking => 1,
            Self::FastIdle => 2,
            Self::Idle => 3,
            Self::Running => 4,
            Self::Overheated => 5,
        }
    }
}

#[derive(Clone, Debug)]
pub struct BikeConfig {
    pub cylinder_count: i32,
    pub front_sprocket_teeth: i32,
    pub rear_sprocket_teeth: i32,
    pub primary_reduction_ratio: f64,
    pub gear_count: i32,
    pub transmission_type: TransmissionType,
    pub drivetrain_efficiency: f64,
    pub gear_ratios: [f64; MAX_GEARS],

    pub rear_tire_width_mm: f64,
    pub rear_tire_aspect_percent: f64,
    pub rear_tire_rim_inch: f64,
    pub rear_tire_crown_radius_mm: f64,
    pub rear_tire_squish_factor: f64,

    pub idle_rpm: f64,
    pub max_torque_rpm: f64,
    pub max_torque_nm: f64,
    pub max_power_rpm: f64,
    pub redline_rpm: f64,
    pub rev_limiter_rpm: f64,
    pub total_mass_kg: f64,
    pub drag_cda: f64,

    pub torque_curve_count: usize,
    pub torque_rpm_points: [f64; MAX_TORQUE_POINTS],
    pub torque_nm_points: [f64; MAX_TORQUE_POINTS],

    // ---- v6 additions -----------------------------------------------------
    pub displacement_cc: f64,
    pub fuel_capacity_l: f64,
    pub cooling_type: CoolingType,
    pub tire_front_cold_bar: f64,
    pub tire_rear_cold_bar: f64,
    pub battery_capacity_ah: f64,
    pub service_interval_km: f64,
    pub last_service_odometer_km: f64,
    pub odometer_km: f64,
    pub wet_mass_kg: f64,
    pub rider_mass_kg: f64,

    pub optimal_shift_rpm_per_gear: [f64; MAX_GEARS],
}

impl Default for BikeConfig {
    fn default() -> Self {
        Self {
            cylinder_count: 1,
            front_sprocket_teeth: 15,
            rear_sprocket_teeth: 45,
            primary_reduction_ratio: 2.667,
            gear_count: 6,
            transmission_type: TransmissionType::Manual,
            drivetrain_efficiency: 0.93,
            gear_ratios: [2.667, 1.857, 1.421, 1.143, 0.956, 0.840, 0.780, 0.730],
            rear_tire_width_mm: 150.0,
            rear_tire_aspect_percent: 60.0,
            rear_tire_rim_inch: 17.0,
            rear_tire_crown_radius_mm: 78.0,
            rear_tire_squish_factor: 0.974,
            idle_rpm: 1450.0,
            max_torque_rpm: 7000.0,
            max_torque_nm: 37.0,
            max_power_rpm: 9000.0,
            redline_rpm: 10_000.0,
            rev_limiter_rpm: 10_500.0,
            total_mass_kg: 242.0,
            drag_cda: 0.39,
            torque_curve_count: 0,
            torque_rpm_points: [0.0; MAX_TORQUE_POINTS],
            torque_nm_points: [0.0; MAX_TORQUE_POINTS],
            displacement_cc: 400.0,
            fuel_capacity_l: 14.0,
            cooling_type: CoolingType::Liquid,
            tire_front_cold_bar: 2.3,
            tire_rear_cold_bar: 2.5,
            battery_capacity_ah: 8.0,
            service_interval_km: 5000.0,
            last_service_odometer_km: 0.0,
            odometer_km: 0.0,
            wet_mass_kg: 180.0,
            rider_mass_kg: 80.0,
            optimal_shift_rpm_per_gear: [9800.0; MAX_GEARS],
        }
    }
}

impl BikeConfig {
    pub fn effective_gear_count(&self) -> usize {
        clamp(self.gear_count as f64, 1.0, MAX_GEARS as f64) as usize
    }

    pub fn final_drive_ratio(&self) -> f64 {
        self.rear_sprocket_teeth as f64 / self.front_sprocket_teeth.max(1) as f64
    }

    pub fn gear_ratio(&self, gear: usize) -> f64 {
        let max = self.effective_gear_count();
        if gear >= 1 && gear <= max {
            self.gear_ratios[gear - 1]
        } else {
            self.gear_ratios[max - 1]
        }
    }

    /// Input hygiene: a garage profile is user-editable, so one zero/NaN field
    /// must never silently poison the whole chain sprocket -> wheel -> RPM.
    pub fn sanitized(mut self) -> Self {
        self.gear_count = clamp(self.gear_count as f64, 1.0, MAX_GEARS as f64) as i32;
        self.cylinder_count = clamp(self.cylinder_count as f64, 1.0, 6.0) as i32;
        self.idle_rpm = clamp(finite_or(self.idle_rpm, 1450.0), 500.0, 4000.0);
        self.redline_rpm = (self.idle_rpm + 1500.0).max(clamp(
            finite_or(self.redline_rpm, 10_000.0),
            4000.0,
            20_000.0,
        ));
        self.rev_limiter_rpm = clamp(
            finite_or(self.rev_limiter_rpm, self.redline_rpm + 500.0),
            self.redline_rpm,
            self.redline_rpm + 1500.0,
        );
        self.max_torque_rpm = clamp(
            finite_or(self.max_torque_rpm, self.idle_rpm + 3000.0),
            self.idle_rpm,
            self.redline_rpm,
        );
        self.max_power_rpm = clamp(
            finite_or(self.max_power_rpm, self.redline_rpm * 0.92),
            self.idle_rpm,
            self.redline_rpm,
        );
        self.max_torque_nm = clamp(finite_or(self.max_torque_nm, 40.0), 5.0, 400.0);
        self.total_mass_kg = clamp(finite_or(self.total_mass_kg, 240.0), 80.0, 700.0);
        self.drag_cda = clamp(finite_or(self.drag_cda, 0.35), 0.10, 1.20);
        self.drivetrain_efficiency = clamp(finite_or(self.drivetrain_efficiency, 0.93), 0.75, 0.99);
        self.primary_reduction_ratio =
            clamp(finite_or(self.primary_reduction_ratio, 2.5), 1.0, 4.5);
        self.front_sprocket_teeth = self.front_sprocket_teeth.clamp(9, 30);
        self.rear_sprocket_teeth = self.rear_sprocket_teeth.clamp(20, 70);
        self.rear_tire_width_mm = clamp(finite_or(self.rear_tire_width_mm, 160.0), 80.0, 260.0);
        self.rear_tire_aspect_percent =
            clamp(finite_or(self.rear_tire_aspect_percent, 60.0), 30.0, 90.0);
        self.rear_tire_rim_inch = clamp(finite_or(self.rear_tire_rim_inch, 17.0), 10.0, 23.0);
        self.rear_tire_crown_radius_mm =
            clamp(finite_or(self.rear_tire_crown_radius_mm, 80.0), 20.0, 160.0);
        self.rear_tire_squish_factor =
            clamp(finite_or(self.rear_tire_squish_factor, 0.97), 0.88, 1.0);
        self.displacement_cc = clamp(finite_or(self.displacement_cc, 400.0), 50.0, 2000.0);
        self.fuel_capacity_l = clamp(finite_or(self.fuel_capacity_l, 14.0), 3.0, 35.0);
        self.tire_front_cold_bar = clamp(finite_or(self.tire_front_cold_bar, 2.3), 1.4, 3.4);
        self.tire_rear_cold_bar = clamp(finite_or(self.tire_rear_cold_bar, 2.5), 1.4, 3.4);
        self.battery_capacity_ah = clamp(finite_or(self.battery_capacity_ah, 8.0), 2.0, 30.0);
        self.service_interval_km =
            clamp(finite_or(self.service_interval_km, 5000.0), 500.0, 30_000.0);
        self.last_service_odometer_km = clamp(
            finite_or(self.last_service_odometer_km, 0.0),
            0.0,
            999_999.0,
        );
        self.odometer_km = clamp(finite_or(self.odometer_km, 0.0), 0.0, 999_999.0);
        self.wet_mass_kg = clamp(finite_or(self.wet_mass_kg, 180.0), 50.0, 500.0);
        self.rider_mass_kg = clamp(finite_or(self.rider_mass_kg, 80.0), 20.0, 250.0);

        for ratio in &mut self.gear_ratios {
            let r = finite_or(*ratio, 1.0);
            *ratio = if r > 0.05 { r.min(6.0) } else { 1.0 };
        }

        // Collect valid torque points, sort by RPM.
        let mut points: Vec<(f64, f64)> = Vec::with_capacity(MAX_TORQUE_POINTS);
        for i in 0..self.torque_curve_count.min(MAX_TORQUE_POINTS) {
            let rpm = finite_or(self.torque_rpm_points[i], -1.0);
            let nm = finite_or(self.torque_nm_points[i], -1.0);
            if rpm > 0.0 && nm >= 0.0 {
                points.push((rpm, nm));
            }
        }
        points.sort_by(|a, b| a.0.partial_cmp(&b.0).unwrap_or(core::cmp::Ordering::Equal));
        for (i, (rpm, nm)) in points.iter().enumerate() {
            self.torque_rpm_points[i] = *rpm;
            self.torque_nm_points[i] = *nm;
        }
        self.torque_curve_count = if points.len() >= 2 { points.len() } else { 0 };
        self
    }

    /// Interpolated crank torque in Nm at the given engine RPM.
    pub fn torque_at_rpm(&self, rpm: f64) -> f64 {
        let n = self.torque_curve_count.min(MAX_TORQUE_POINTS);
        if n == 0 {
            return self.max_torque_nm * 0.85;
        }
        if rpm <= self.torque_rpm_points[0] {
            return self.torque_nm_points[0];
        }
        if rpm >= self.torque_rpm_points[n - 1] {
            let over = rpm - self.torque_rpm_points[n - 1];
            return (self.torque_nm_points[n - 1] * (1.0 - over / 800.0)).max(0.0);
        }
        for i in 0..n - 1 {
            let r0 = self.torque_rpm_points[i];
            let r1 = self.torque_rpm_points[i + 1];
            if rpm >= r0 && rpm <= r1 {
                let span = (r1 - r0).max(1.0);
                let t = (rpm - r0) / span;
                return self.torque_nm_points[i]
                    + t * (self.torque_nm_points[i + 1] - self.torque_nm_points[i]);
            }
        }
        self.max_torque_nm
    }

    /// Mathematical optimum shift point: the RPM where the current gear's
    /// wheel torque equals the next gear's wheel torque.
    pub fn recompute_optimal_shift_rpms(&mut self) {
        let max_gears = self.effective_gear_count();
        let search_start = (self.idle_rpm + 600.0).max(self.max_torque_rpm * 0.55);
        let search_end = search_start.max(self.rev_limiter_rpm);

        for g in 0..max_gears.saturating_sub(1) {
            let i_curr = self.gear_ratios[g];
            let i_next = self.gear_ratios[g + 1];
            if i_curr <= 0.0 || i_next <= 0.0 {
                self.optimal_shift_rpm_per_gear[g] = self.redline_rpm;
                continue;
            }
            let ratio_step = i_next / i_curr;
            let mut opt_rpm = self.redline_rpm;
            let mut seen_current_advantage = false;
            let mut test_rpm = search_start;
            while test_rpm <= search_end + 1e-9 {
                let trq_curr = self.torque_at_rpm(test_rpm) * i_curr;
                let trq_next = self.torque_at_rpm(test_rpm * ratio_step) * i_next;
                let diff = trq_curr - trq_next;
                if diff > 0.0 {
                    seen_current_advantage = true;
                } else if seen_current_advantage {
                    opt_rpm = test_rpm.min(self.redline_rpm);
                    break;
                }
                test_rpm += 25.0;
            }
            self.optimal_shift_rpm_per_gear[g] = opt_rpm;
        }
        for g in max_gears.saturating_sub(1)..MAX_GEARS {
            self.optimal_shift_rpm_per_gear[g] = self.redline_rpm;
        }
    }
}

#[derive(Clone, Copy, Debug)]
pub struct ShiftLightConfig {
    pub auto_optimal_mode: bool,
    pub manual_stage1_rpm: f64,
    pub manual_stage2_rpm: f64,
    pub human_reaction_time_sec: f64,
    pub stage1_warn_delta_rpm: f64,
}

impl Default for ShiftLightConfig {
    fn default() -> Self {
        Self {
            auto_optimal_mode: true,
            manual_stage1_rpm: 8800.0,
            manual_stage2_rpm: 9800.0,
            human_reaction_time_sec: 0.18,
            stage1_warn_delta_rpm: 1000.0,
        }
    }
}

#[derive(Clone, Copy, Debug)]
pub struct DriveWindow {
    pub ceiling: ShiftCeiling,
    pub upshift_light_fraction: f64,
    pub upshift_full_fraction: f64,
    pub downshift_fraction: f64,
    pub aggression: f64,
}

impl Default for DriveWindow {
    fn default() -> Self {
        Self {
            ceiling: ShiftCeiling::Urban,
            upshift_light_fraction: 0.45,
            upshift_full_fraction: 0.90,
            downshift_fraction: 0.30,
            aggression: 0.60,
        }
    }
}

impl DriveWindow {
    /// Clamp a window coming from UI sliders so it can never cause shift hunting.
    pub fn sanitized(mut self) -> Self {
        self.upshift_light_fraction =
            clamp(finite_or(self.upshift_light_fraction, 0.45), 0.14, 0.90);
        self.upshift_full_fraction = clamp(
            finite_or(self.upshift_full_fraction, 0.90),
            self.upshift_light_fraction + 0.05,
            1.0,
        );
        let max_down = 0.70f64.min(self.upshift_light_fraction - 0.06).max(0.08);
        self.downshift_fraction = clamp(finite_or(self.downshift_fraction, 0.30), 0.08, max_down);
        self.aggression = clamp(finite_or(self.aggression, 0.60), 0.0, 1.0);
        self
    }
}

#[derive(Clone, Copy, Debug)]
pub struct AnalyzerConfig {
    pub wheelie_enabled: bool,
    pub wheelie_enter_deg: f64,
    pub wheelie_exit_deg: f64,
}

impl Default for AnalyzerConfig {
    fn default() -> Self {
        Self {
            wheelie_enabled: true,
            wheelie_enter_deg: 5.0,
            wheelie_exit_deg: 3.8,
        }
    }
}

impl AnalyzerConfig {
    pub fn sanitized(mut self) -> Self {
        let enter = clamp(finite_or(self.wheelie_enter_deg, 5.0), 2.0, 20.0);
        self.wheelie_enter_deg = enter;
        self.wheelie_exit_deg = clamp(finite_or(self.wheelie_exit_deg, 3.8), 1.0, enter - 0.2);
        self
    }
}

#[derive(Clone, Copy, Debug)]
pub struct Environment {
    pub ambient_temp_c: f64,
    pub altitude_m: f64,
    pub humidity_percent: f64,
}

impl Default for Environment {
    fn default() -> Self {
        Self {
            ambient_temp_c: 22.0,
            altitude_m: 0.0,
            humidity_percent: 50.0,
        }
    }
}

impl Environment {
    pub fn sanitized(self) -> Self {
        Self {
            ambient_temp_c: clamp(finite_or(self.ambient_temp_c, 22.0), -30.0, 55.0),
            altitude_m: clamp(finite_or(self.altitude_m, 0.0), -400.0, 6000.0),
            humidity_percent: clamp(finite_or(self.humidity_percent, 50.0), 0.0, 100.0),
        }
    }

    /// Air density with altitude and temperature (approximate ISA + humidity).
    pub fn air_density_kg_m3(self) -> f64 {
        let temp_k = self.ambient_temp_c + 273.15;
        let pressure = 101_325.0 * (1.0 - 2.25577e-5 * self.altitude_m).max(0.0).powf(5.25588);
        let vapor = self.humidity_percent / 100.0
            * 610.78
            * (17.27 * self.ambient_temp_c / (self.ambient_temp_c + 237.3)).exp();
        ((pressure - vapor) / (287.05 * temp_k)).max(0.6)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sanitize_rejects_nan_and_out_of_range() {
        let cfg = BikeConfig {
            idle_rpm: f64::NAN,
            redline_rpm: 500.0,
            rev_limiter_rpm: f64::INFINITY,
            gear_count: 42,
            gear_ratios: [f64::NAN; MAX_GEARS],
            ..BikeConfig::default()
        }
        .sanitized();
        assert!(cfg.idle_rpm >= 500.0);
        assert!(cfg.redline_rpm >= cfg.idle_rpm + 1500.0);
        assert!(cfg.rev_limiter_rpm >= cfg.redline_rpm);
        assert_eq!(cfg.gear_count, 8);
        assert!(cfg.gear_ratios.iter().all(|r| *r > 0.05));
    }

    #[test]
    fn torque_curve_is_sorted_and_interpolated() {
        let mut cfg = BikeConfig {
            torque_curve_count: 3,
            ..BikeConfig::default()
        };
        cfg.torque_rpm_points[0] = 8000.0;
        cfg.torque_nm_points[0] = 30.0;
        cfg.torque_rpm_points[1] = 3000.0;
        cfg.torque_nm_points[1] = 20.0;
        cfg.torque_rpm_points[2] = 6000.0;
        cfg.torque_nm_points[2] = 37.0;
        let cfg = cfg.sanitized();
        assert_eq!(cfg.torque_curve_count, 3);
        assert_eq!(cfg.torque_rpm_points[0], 3000.0);
        assert!((cfg.torque_at_rpm(4500.0) - 28.5).abs() < 1e-9);
    }

    #[test]
    fn optimal_shift_stays_below_redline() {
        let mut cfg = BikeConfig::default();
        cfg.recompute_optimal_shift_rpms();
        for g in 0..cfg.effective_gear_count() {
            assert!(cfg.optimal_shift_rpm_per_gear[g] <= cfg.redline_rpm);
        }
    }

    #[test]
    fn drive_window_clamps_into_a_non_hunting_band() {
        let w = DriveWindow {
            ceiling: ShiftCeiling::Custom,
            upshift_light_fraction: 0.99,
            upshift_full_fraction: 0.10,
            downshift_fraction: 0.90,
            aggression: f64::NAN,
        }
        .sanitized();
        assert!(w.upshift_light_fraction <= 0.90);
        assert!(w.upshift_full_fraction >= w.upshift_light_fraction + 0.05);
        assert!(w.downshift_fraction < w.upshift_light_fraction);
        assert_eq!(w.aggression, 0.60);
    }
}
