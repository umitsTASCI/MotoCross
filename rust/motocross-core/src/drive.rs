//! Drive-mode shift window (ECO / URBAN / SPORT / CUSTOM).
//!
//! One function decides the upshift target, and **both** the gearbox and the
//! shift light read it, so the lamp can never light at a different RPM than the
//! box shifts at. Ported from `setDriveModeSettings` /
//! `driveModeUpshiftTargetRpm`.

use crate::bike::BikeConfig;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CeilingMode {
    /// Full throttle still stops around the torque peak.
    Economy = 0,
    /// The mechanical wheel-torque crossover (factory behaviour).
    Urban = 1,
    /// Hold the power band to the redline.
    Sport = 2,
    /// The user's own full-throttle fraction.
    Custom = 3,
}

impl CeilingMode {
    pub fn from_code(code: i32) -> Self {
        match code {
            0 => Self::Economy,
            2 => Self::Sport,
            3 => Self::Custom,
            _ => Self::Urban,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct DriveWindow {
    pub ceiling: CeilingMode,
    /// Closed-throttle upshift fraction of the usable RPM span.
    pub upshift_light_fraction: f64,
    /// Full-throttle ceiling fraction of the usable RPM span.
    pub upshift_full_fraction: f64,
    /// Downshift fraction of the usable RPM span.
    pub downshift_fraction: f64,
    /// How fast throttle effort walks the target to the ceiling.
    pub aggression: f64,
}

impl Default for DriveWindow {
    fn default() -> Self {
        // URBAN is the default in the app and the only mode that needs no
        // one-time legal confirmation.
        Self {
            ceiling: CeilingMode::Urban,
            upshift_light_fraction: 0.45,
            upshift_full_fraction: 0.90,
            downshift_fraction: 0.30,
            aggression: 0.60,
        }
    }
}

impl DriveWindow {
    pub fn sanitized(mut self) -> Self {
        let finite = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };
        self.upshift_light_fraction = finite(self.upshift_light_fraction, 0.45).clamp(0.14, 0.90);
        self.upshift_full_fraction =
            finite(self.upshift_full_fraction, 0.90).clamp(self.upshift_light_fraction + 0.05, 1.0);
        let max_down_fraction = (self.upshift_light_fraction - 0.06).clamp(0.08, 0.70);
        self.downshift_fraction =
            finite(self.downshift_fraction, 0.30).clamp(0.08, max_down_fraction);
        self.aggression = finite(self.aggression, 0.60).clamp(0.0, 1.0);
        self
    }

    fn light_rpm(&self, bike: &BikeConfig) -> f64 {
        bike.idle_rpm + bike.usable_span() * self.upshift_light_fraction
    }

    fn full_rpm(&self, bike: &BikeConfig) -> f64 {
        bike.idle_rpm + bike.usable_span() * self.upshift_full_fraction
    }

    /// `driveModeUpshiftTargetRpm`.
    ///
    /// `auto_optimal` and `manual_stage2_rpm` come from the shift-light settings
    /// because the C++ engine keeps them in reach of this function: in manual
    /// lamp mode the user's Stage 2 RPM is an absolute ceiling.
    pub fn upshift_target_rpm(
        &self,
        bike: &BikeConfig,
        auto_optimal: bool,
        manual_stage2_rpm: f64,
        gear: u8,
        throttle_effort: f64,
    ) -> f64 {
        let max_gears = bike.max_gears();
        let g = (gear as usize).clamp(1, max_gears);
        let span = bike.usable_span();
        let light_rpm = self.light_rpm(bike);
        let full_rpm = self.full_rpm(bike);
        let mechanical_optimal = if auto_optimal {
            bike.optimal_shift_rpm_per_gear[g - 1]
        } else {
            manual_stage2_rpm
        };

        let mut ceiling_rpm = match self.ceiling {
            CeilingMode::Economy => full_rpm.min(bike.max_torque_rpm + span * 0.06),
            CeilingMode::Urban => mechanical_optimal,
            CeilingMode::Sport => full_rpm
                .min(bike.redline_rpm)
                .min(bike.rev_limiter_rpm * 0.97),
            CeilingMode::Custom => full_rpm,
        };

        if !auto_optimal {
            ceiling_rpm = ceiling_rpm.min(manual_stage2_rpm);
        }
        // The mechanical target must sit at least 4 % above the lamp, otherwise
        // lamp and gearbox would lock at the same instant.
        ceiling_rpm = ceiling_rpm.max(light_rpm + span * 0.04);
        ceiling_rpm = ceiling_rpm.min(bike.redline_rpm);

        // aggression 0 -> 1.35 exponent (slow walk), 1 -> 0.45 (near linear).
        let exponent = 1.35 - 0.9 * self.aggression;
        let effort = throttle_effort.clamp(0.0, 1.0);
        let target = light_rpm + (ceiling_rpm - light_rpm) * effort.powf(exponent);
        target.clamp(bike.idle_rpm + 900.0, bike.redline_rpm)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn bike() -> BikeConfig {
        let mut bike = BikeConfig {
            torque_curve: vec![
                (1500.0, 20.0),
                (4000.0, 31.0),
                (7000.0, 37.0),
                (10_000.0, 29.0),
            ],
            ..Default::default()
        };
        bike.recompute_optimal_shift_rpms();
        bike
    }

    #[test]
    fn target_rises_with_throttle() {
        let bike = bike();
        let drive = DriveWindow::default();
        let mut last = 0.0;
        for step in 0..=10 {
            let rpm = drive.upshift_target_rpm(&bike, true, 9800.0, 3, step as f64 / 10.0);
            assert!(rpm >= last);
            last = rpm;
        }
        assert!(last > 0.0);
    }

    #[test]
    fn economy_never_exceeds_sport_at_full_throttle() {
        let bike = bike();
        let eco = DriveWindow {
            ceiling: CeilingMode::Economy,
            ..Default::default()
        };
        let sport = DriveWindow {
            ceiling: CeilingMode::Sport,
            ..Default::default()
        };
        let eco_rpm = eco.upshift_target_rpm(&bike, true, 9800.0, 3, 1.0);
        let sport_rpm = sport.upshift_target_rpm(&bike, true, 9800.0, 3, 1.0);
        assert!(eco_rpm <= sport_rpm);
    }

    #[test]
    fn manual_lamp_mode_caps_the_target() {
        let bike = bike();
        let drive = DriveWindow {
            ceiling: CeilingMode::Sport,
            ..Default::default()
        };
        let rpm = drive.upshift_target_rpm(&bike, false, 6000.0, 3, 1.0);
        assert!(rpm <= bike.redline_rpm);
        // The 4 % rule lifts it above the lamp, never above the manual stage 2 cap.
        assert!(rpm <= 6000.0 + 1e-9);
    }

    #[test]
    fn aggression_moves_the_target() {
        let bike = bike();
        let lazy = DriveWindow {
            aggression: 0.0,
            ..Default::default()
        };
        let sharp = DriveWindow {
            aggression: 1.0,
            ..Default::default()
        };
        let lazy_rpm = lazy.upshift_target_rpm(&bike, true, 9800.0, 3, 0.5);
        let sharp_rpm = sharp.upshift_target_rpm(&bike, true, 9800.0, 3, 0.5);
        assert!(sharp_rpm >= lazy_rpm);
    }

    #[test]
    fn degenerate_fractions_are_repaired() {
        let drive = DriveWindow {
            ceiling: CeilingMode::Custom,
            upshift_light_fraction: 0.90,
            upshift_full_fraction: 0.20,
            downshift_fraction: 0.95,
            aggression: f64::NAN,
        }
        .sanitized();
        assert!(drive.upshift_light_fraction <= 0.90);
        assert!(drive.upshift_full_fraction > drive.upshift_light_fraction);
        assert!(drive.downshift_fraction < drive.upshift_light_fraction);
        assert!((drive.aggression - 0.60).abs() < 1e-9);
    }
}
