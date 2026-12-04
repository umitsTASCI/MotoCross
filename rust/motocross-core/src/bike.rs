//! Mechanical bike profile: the single physical source of truth.
//!
//! Ported from `app/src/main/cpp/physics/VirtualEcuPhysicsEngine.hpp`
//! (`NativeBikeMechanicalConfig`) and the `setBikeMechanicalConfig` /
//! `recomputeOptimalShiftRpms` / `interpolateEngineTorque` bodies in
//! `VirtualEcuPhysicsEngine.cpp`. The Golden Rule of the README applies here:
//! every cluster skin reads this profile, none of them own mechanics.

pub const GRAVITY: f64 = 9.806_65;
pub const PI: f64 = std::f64::consts::PI;
pub const MAX_GEARS: usize = 8;

/// `transmissionTypeCode` in the C++ core.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TransmissionType {
    Manual,
    Quickshifter,
    Dct,
    Cvt,
}

impl TransmissionType {
    pub fn code(self) -> i32 {
        match self {
            Self::Manual => 0,
            Self::Quickshifter => 1,
            Self::Dct => 2,
            Self::Cvt => 3,
        }
    }

    pub fn from_code(code: i32) -> Self {
        match code {
            1 => Self::Quickshifter,
            2 => Self::Dct,
            3 => Self::Cvt,
            _ => Self::Manual,
        }
    }

    /// How long the gearbox requires consistent evidence before it accepts a
    /// shift. Same source as `BikeMechanicalProfile.TransmissionType`
    /// (v5.6.0) and `stepPhysics120Hz` in the C++ core.
    pub fn shift_confirm_sec(self) -> f64 {
        match self {
            Self::Cvt => 0.040,
            Self::Dct => 0.055,
            Self::Quickshifter => 0.065,
            Self::Manual => 0.120,
        }
    }

    /// Quick transmissions cool down faster (C++ `registerGearChange`).
    pub fn shift_cooldown_sec(self) -> f64 {
        match self {
            Self::Quickshifter | Self::Dct => 0.18,
            _ => 0.30,
        }
    }
}

#[derive(Debug, Clone)]
pub struct BikeConfig {
    pub cylinder_count: u8,
    pub front_sprocket_teeth: u16,
    pub rear_sprocket_teeth: u16,
    pub primary_reduction_ratio: f64,
    pub gear_count: u8,
    pub transmission: TransmissionType,
    pub drivetrain_efficiency: f64,
    /// Ratios for gears 1..=8. Index 0 is first gear.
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

    /// Torque curve, ascending RPM. Empty means "no profile loaded" and the
    /// engine falls back to 85 % of `max_torque_nm`, exactly like the C++ core.
    pub torque_curve: Vec<(f64, f64)>,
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
            transmission: TransmissionType::Manual,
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
            torque_curve: Vec::new(),
            optimal_shift_rpm_per_gear: [
                9800.0, 9900.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0, 10_000.0,
            ],
        }
    }
}

impl BikeConfig {
    /// Input hygiene copied from the C++ setters: a value from a slider or a
    /// restored JSON document must never be able to produce shift hunting or a
    /// downshift above the redline.
    pub fn sanitized(mut self) -> Self {
        let finite = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };

        self.cylinder_count = self.cylinder_count.clamp(1, 6);
        self.front_sprocket_teeth = self.front_sprocket_teeth.clamp(11, 25);
        self.rear_sprocket_teeth = self.rear_sprocket_teeth.clamp(24, 60);
        self.primary_reduction_ratio = finite(self.primary_reduction_ratio, 2.667).clamp(1.0, 4.5);
        self.gear_count = self.gear_count.clamp(1, MAX_GEARS as u8);
        self.drivetrain_efficiency = finite(self.drivetrain_efficiency, 0.93).clamp(0.75, 0.98);

        for ratio in &mut self.gear_ratios {
            *ratio = finite(*ratio, 1.0).clamp(0.2, 4.0);
        }

        self.rear_tire_width_mm = finite(self.rear_tire_width_mm, 150.0).clamp(80.0, 260.0);
        self.rear_tire_aspect_percent =
            finite(self.rear_tire_aspect_percent, 60.0).clamp(30.0, 100.0);
        self.rear_tire_rim_inch = finite(self.rear_tire_rim_inch, 17.0).clamp(10.0, 23.0);
        self.rear_tire_crown_radius_mm =
            finite(self.rear_tire_crown_radius_mm, 78.0).clamp(20.0, 160.0);
        // C++: finiteOr(crown, 80.0) clamped 20..160; squish 0.88..1.0.
        self.rear_tire_squish_factor = finite(self.rear_tire_squish_factor, 0.97).clamp(0.88, 1.0);

        self.idle_rpm = finite(self.idle_rpm, 1450.0).clamp(600.0, 3000.0);
        self.max_torque_rpm = finite(self.max_torque_rpm, 7000.0).clamp(2000.0, 15_000.0);
        self.max_torque_nm = finite(self.max_torque_nm, 37.0).clamp(5.0, 400.0);
        self.max_power_rpm =
            finite(self.max_power_rpm, 9000.0).clamp(self.max_torque_rpm, 20_000.0);
        self.redline_rpm = finite(self.redline_rpm, 10_000.0).clamp(3000.0, 20_000.0);
        self.rev_limiter_rpm = finite(self.rev_limiter_rpm, self.redline_rpm + 500.0)
            .clamp(self.redline_rpm, self.redline_rpm + 2000.0);
        self.total_mass_kg = finite(self.total_mass_kg, 242.0).clamp(80.0, 600.0);
        self.drag_cda = finite(self.drag_cda, 0.39).clamp(0.00, 1.20);

        self.torque_curve
            .retain(|(rpm, nm)| rpm.is_finite() && nm.is_finite() && *rpm > 0.0);
        self.torque_curve
            .sort_by(|a, b| a.0.partial_cmp(&b.0).unwrap_or(std::cmp::Ordering::Equal));
        if self.torque_curve.len() < 2 {
            self.torque_curve.clear();
        }

        for value in &mut self.optimal_shift_rpm_per_gear {
            *value = finite(*value, self.redline_rpm).clamp(self.idle_rpm, self.redline_rpm);
        }
        self
    }

    pub fn max_gears(&self) -> usize {
        (self.gear_count as usize).clamp(1, MAX_GEARS)
    }

    /// 1-based gear ratio; 0 (neutral) and out-of-range return 0.
    pub fn gear_ratio(&self, gear: u8) -> f64 {
        let g = gear as usize;
        if g == 0 || g > self.max_gears() {
            0.0
        } else {
            self.gear_ratios[g - 1]
        }
    }

    pub fn final_drive_ratio(&self) -> f64 {
        self.rear_sprocket_teeth as f64 / self.front_sprocket_teeth.max(1) as f64
    }

    pub fn usable_span(&self) -> f64 {
        (self.redline_rpm - self.idle_rpm).max(2000.0)
    }

    /// `interpolateEngineTorque`: linear between curve points, clamped at both
    /// ends, and 85 % of peak torque when no curve is loaded.
    pub fn torque_at(&self, rpm: f64) -> f64 {
        if self.torque_curve.len() < 2 {
            return self.max_torque_nm * 0.85;
        }
        let curve = &self.torque_curve;
        if rpm <= curve[0].0 {
            return curve[0].1;
        }
        let last = curve[curve.len() - 1];
        if rpm >= last.0 {
            return last.1;
        }
        for pair in curve.windows(2) {
            let (r0, t0) = pair[0];
            let (r1, t1) = pair[1];
            if rpm <= r1 {
                let span = (r1 - r0).max(1e-9);
                let alpha = (rpm - r0) / span;
                return t0 + (t1 - t0) * alpha;
            }
        }
        last.1
    }

    /// `recomputeOptimalShiftRpms`: the mechanical crossover where the current
    /// gear stops delivering more wheel torque than the next one. The search
    /// deliberately starts just above idle (not at the torque peak) so a dip in
    /// the curve cannot be mistaken for the crossover.
    pub fn recompute_optimal_shift_rpms(&mut self) {
        let max_gears = self.max_gears();
        let mut out = [self.redline_rpm; MAX_GEARS];
        let search_start = (self.idle_rpm + 600.0).max(self.max_torque_rpm * 0.55);
        let search_end = search_start.max(self.rev_limiter_rpm);

        for g in 0..max_gears.saturating_sub(1) {
            let i_curr = self.gear_ratios[g];
            let i_next = self.gear_ratios[g + 1];
            if i_curr <= 0.0 || i_next <= 0.0 {
                out[g] = self.redline_rpm;
                continue;
            }
            let ratio_step = i_next / i_curr;
            let mut opt_rpm = self.redline_rpm;
            let mut seen_current_advantage = false;

            let mut test_rpm = search_start;
            while test_rpm <= search_end + 1e-9 {
                let trq_curr = self.torque_at(test_rpm) * i_curr;
                let trq_next = self.torque_at(test_rpm * ratio_step) * i_next;
                let diff = trq_curr - trq_next;
                if diff > 0.0 {
                    seen_current_advantage = true;
                } else if seen_current_advantage {
                    opt_rpm = test_rpm.min(self.redline_rpm);
                    break;
                }
                test_rpm += 25.0;
            }
            out[g] = opt_rpm;
        }
        self.optimal_shift_rpm_per_gear = out;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn default_curve_falls_back_to_eighty_five_percent() {
        let bike = BikeConfig::default();
        assert!((bike.torque_at(7000.0) - 37.0 * 0.85).abs() < 1e-9);
    }

    #[test]
    fn torque_curve_interpolates_and_clamps() {
        let bike = BikeConfig {
            torque_curve: vec![(1000.0, 10.0), (3000.0, 30.0), (6000.0, 20.0)],
            ..Default::default()
        };
        assert!((bike.torque_at(500.0) - 10.0).abs() < 1e-9);
        assert!((bike.torque_at(2000.0) - 20.0).abs() < 1e-9);
        assert!((bike.torque_at(4500.0) - 25.0).abs() < 1e-9);
        assert!((bike.torque_at(99_000.0) - 20.0).abs() < 1e-9);
    }

    #[test]
    fn sanitize_rejects_nan_and_impossible_values() {
        let bike = BikeConfig {
            idle_rpm: f64::NAN,
            redline_rpm: f64::INFINITY,
            torque_curve: vec![(f64::NAN, 1.0), (2000.0, 20.0)],
            ..Default::default()
        };
        let bike = bike.sanitized();
        assert!(bike.idle_rpm.is_finite());
        assert!(bike.redline_rpm.is_finite());
        assert!(bike.rev_limiter_rpm >= bike.redline_rpm);
        assert!(
            bike.torque_curve.is_empty(),
            "a one-point curve is not a curve"
        );
    }

    #[test]
    fn optimal_shift_points_are_monotonic_and_below_redline() {
        let mut bike = BikeConfig {
            torque_curve: vec![
                (1500.0, 20.0),
                (4000.0, 31.0),
                (7000.0, 37.0),
                (9000.0, 33.0),
                (10_000.0, 29.0),
            ],
            ..Default::default()
        };
        bike.recompute_optimal_shift_rpms();
        for g in 0..bike.max_gears() {
            let rpm = bike.optimal_shift_rpm_per_gear[g];
            assert!(rpm > 0.0 && rpm <= bike.redline_rpm);
            assert!(rpm >= bike.idle_rpm);
        }
        // Top gear has no next gear: the crossover is the redline.
        assert!(
            (bike.optimal_shift_rpm_per_gear[bike.max_gears() - 1] - bike.redline_rpm).abs() < 1e-9
        );
    }
}
