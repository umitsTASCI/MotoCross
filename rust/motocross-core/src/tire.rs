//! Toroidal dynamic tire radius and the kinematic RPM-per-gear ladder.
//!
//! Ported line-for-line from `stepPhysics120Hz` section 3.1/3.2:
//!
//! ```text
//! R_unloaded = rim_inch*25.4/2 + width_mm*(aspect%/100)
//! R_loaded   = R_unloaded * (k_squish - 0.004 * (a_x / g))
//! R_lean     = R_loaded - r_crown * (1 - cos(|lean|))
//! R_eff      = max(180, R_lean * (1 + 1.8e-6 * v^2))
//! lambda     = max(0, (a_x / g) * (0.035 / max(0.30, cos(lean))))
//! wheel_rpm  = v*(1+lambda)*60 / (2*pi*(R_eff/1000))
//! rpm_gear_n = wheel_rpm * i_primary * (Z_rear/Z_front) * i_gear[n]
//! ```

use crate::bike::{BikeConfig, GRAVITY, MAX_GEARS, PI};

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct TireOutcome {
    pub effective_radius_mm: f64,
    pub slip_ratio_lambda: f64,
    pub traction_control_active: bool,
    pub wheel_rpm: f64,
    /// Kinematic engine RPM in each gear at this instant; index 0 = 1st gear.
    pub kinematic_rpm_per_gear: [f64; MAX_GEARS],
}

impl Default for TireOutcome {
    fn default() -> Self {
        Self {
            effective_radius_mm: 306.9,
            slip_ratio_lambda: 0.0,
            traction_control_active: false,
            wheel_rpm: 0.0,
            kinematic_rpm_per_gear: [0.0; MAX_GEARS],
        }
    }
}

pub fn solve(
    bike: &BikeConfig,
    speed_ms: f64,
    longitudinal_accel: f64,
    lean_rad: f64,
) -> TireOutcome {
    let speed = if speed_ms.is_finite() {
        speed_ms.max(0.0)
    } else {
        0.0
    };
    let accel = if longitudinal_accel.is_finite() {
        longitudinal_accel
    } else {
        0.0
    };
    let lean = if lean_rad.is_finite() { lean_rad } else { 0.0 };

    let r_unloaded_mm = ((bike.rear_tire_rim_inch * 25.4) * 0.5)
        + (bike.rear_tire_width_mm * (bike.rear_tire_aspect_percent / 100.0));
    let r_loaded_mm = r_unloaded_mm * (bike.rear_tire_squish_factor - 0.004 * (accel / GRAVITY));

    let abs_lean = lean.abs().clamp(0.0, 1.20);
    let r_lean_mm = r_loaded_mm - bike.rear_tire_crown_radius_mm * (1.0 - abs_lean.cos());
    let r_eff_mm = (r_lean_mm * (1.0 + 1.8e-6 * speed * speed)).max(180.0);

    let cos_lean = abs_lean.cos().max(0.30);
    let slip_lambda = ((accel / GRAVITY) * (0.035 / cos_lean)).max(0.0);

    let wheel_rpm = (speed * (1.0 + slip_lambda) * 60.0) / (2.0 * PI * (r_eff_mm / 1000.0));

    let max_gears = bike.max_gears();
    let final_drive = bike.final_drive_ratio();
    let mut kinematic = [0.0; MAX_GEARS];
    for n in 0..MAX_GEARS {
        let g_ratio = if n < max_gears {
            bike.gear_ratios[n]
        } else {
            bike.gear_ratios[max_gears - 1]
        };
        kinematic[n] = wheel_rpm * bike.primary_reduction_ratio * final_drive * g_ratio;
    }

    TireOutcome {
        effective_radius_mm: r_eff_mm,
        slip_ratio_lambda: slip_lambda,
        // 0.012 is the first reachable value of this model (a_x ~ 3.4 m/s²).
        traction_control_active: slip_lambda > 0.012,
        wheel_rpm,
        kinematic_rpm_per_gear: kinematic,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn bike() -> BikeConfig {
        BikeConfig::default()
    }

    #[test]
    fn radius_matches_the_documented_formula_at_rest() {
        let bike = bike();
        let out = solve(&bike, 0.0, 0.0, 0.0);
        let expected = (17.0 * 25.4 / 2.0 + 150.0 * 0.60) * 0.974;
        assert!((out.effective_radius_mm - expected).abs() < 1e-6);
    }

    #[test]
    fn lean_shrinks_the_radius() {
        let bike = bike();
        let upright = solve(&bike, 20.0, 0.0, 0.0).effective_radius_mm;
        let leaned = solve(&bike, 20.0, 0.0, 0.9).effective_radius_mm;
        assert!(leaned < upright);
        assert!(leaned > 180.0);
    }

    #[test]
    fn speed_grows_the_radius() {
        let bike = bike();
        let slow = solve(&bike, 0.0, 0.0, 0.0).effective_radius_mm;
        let fast = solve(&bike, 80.0, 0.0, 0.0).effective_radius_mm;
        assert!(fast > slow);
    }

    #[test]
    fn acceleration_squishes_and_slips() {
        let bike = bike();
        let cruise = solve(&bike, 10.0, 0.0, 0.0);
        let launch = solve(&bike, 10.0, 4.0, 0.0);
        assert!(launch.effective_radius_mm < cruise.effective_radius_mm);
        assert!(launch.slip_ratio_lambda > 0.010);
        assert!(launch.traction_control_active);
        assert!(!cruise.traction_control_active);
    }

    #[test]
    fn kinematic_rpm_drops_with_each_gear_and_is_zero_at_standstill() {
        let bike = bike();
        let still = solve(&bike, 0.0, 0.0, 0.0);
        assert!(still.kinematic_rpm_per_gear.iter().all(|v| *v == 0.0));

        let rolling = solve(&bike, 15.0, 0.0, 0.0);
        for g in 1..bike.max_gears() {
            assert!(rolling.kinematic_rpm_per_gear[g] < rolling.kinematic_rpm_per_gear[g - 1]);
        }
    }

    #[test]
    fn cvt_style_reverse_ratios_still_produce_finite_numbers() {
        let mut bike = bike();
        bike.gear_ratios = [2.5, 0.0, f64::NAN, 1.0, 1.0, 1.0, 1.0, 1.0];
        let bike = bike.sanitized();
        let out = solve(&bike, 10.0, 0.0, 0.0);
        assert!(out.kinematic_rpm_per_gear.iter().all(|v| v.is_finite()));
    }
}
