//! Shift-light mathematics with human reaction-time compensation.
//!
//! ```text
//! RPM_stage2 = RPM_opt - rpm_rate * tau_human      (lead capped at 1400 rpm)
//! RPM_stage1 = RPM_stage2 - delta_warn             (default 1000 rpm)
//! stage2 flash 8 Hz, limiter flash 12 Hz
//! ```
//!
//! Ported from `setShiftLightSettings` and section 3.4/4.3/4.4/4.5 of
//! `stepPhysics120Hz`.

use crate::bike::BikeConfig;
use crate::drive::DriveWindow;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ShiftLightConfig {
    /// Auto: target comes from the drive window. Manual: the user's own stages.
    pub auto_optimal: bool,
    pub manual_stage1_rpm: f64,
    pub manual_stage2_rpm: f64,
    /// Rider reaction time; the lamp lights this much earlier.
    pub human_reaction_sec: f64,
    /// Gap between Stage 1 warning and Stage 2 shift-now.
    pub stage1_warn_delta_rpm: f64,
}

impl Default for ShiftLightConfig {
    fn default() -> Self {
        Self {
            auto_optimal: true,
            manual_stage1_rpm: 8800.0,
            manual_stage2_rpm: 9800.0,
            human_reaction_sec: 0.18,
            stage1_warn_delta_rpm: 1000.0,
        }
    }
}

impl ShiftLightConfig {
    pub fn sanitized(mut self) -> Self {
        let finite = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };
        self.human_reaction_sec = finite(self.human_reaction_sec, 0.18).clamp(0.0, 0.350);
        self.stage1_warn_delta_rpm =
            finite(self.stage1_warn_delta_rpm, 1000.0).clamp(300.0, 3000.0);
        self.manual_stage1_rpm = finite(self.manual_stage1_rpm, 8800.0);
        self.manual_stage2_rpm = finite(self.manual_stage2_rpm, 9800.0);
        self
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ShiftTargets {
    pub stage1_rpm: f64,
    pub stage2_rpm: f64,
    pub base_optimal_rpm: f64,
    pub reaction_lead_rpm: f64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ShiftState {
    Normal,
    /// Stage 1: approaching, steady lamp.
    Approaching,
    /// Stage 2: shift now, 8 Hz flash and full colour inversion.
    ShiftNow,
    /// Limiter: 12 Hz flash, red alarm, ±150 rpm needle bounce.
    OverRev,
}

impl ShiftState {
    pub fn code(self) -> i32 {
        match self {
            Self::Normal => 0,
            Self::Approaching => 1,
            Self::ShiftNow => 2,
            Self::OverRev => 3,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ShiftLamp {
    pub state: ShiftState,
    pub flash_phase_on: bool,
    pub full_color_inversion: bool,
}

/// Both the gearbox and the lamp read this, so they cannot disagree.
pub fn targets(
    config: &ShiftLightConfig,
    bike: &BikeConfig,
    drive: &DriveWindow,
    gear: u8,
    throttle_effort: f64,
    cruise_timer_sec: f64,
    rpm_derivative: f64,
) -> ShiftTargets {
    let max_gears = bike.max_gears();
    let usable_span = bike.usable_span();
    let cruise_light_adjust = if cruise_timer_sec > 1.6 {
        -usable_span * 0.05
    } else {
        0.0
    };

    let base_optimal_rpm = if !config.auto_optimal {
        config.manual_stage2_rpm
    } else if gear as usize >= max_gears {
        // No upshift exists in top gear: the lamp tracks the redline, otherwise
        // ECO would flash "shift up" in 6th.
        bike.redline_rpm
    } else {
        (drive.upshift_target_rpm(
            bike,
            config.auto_optimal,
            config.manual_stage2_rpm,
            gear,
            throttle_effort,
        ) + cruise_light_adjust)
            .clamp(bike.idle_rpm + 1200.0, bike.rev_limiter_rpm * 0.985)
    };

    let positive_rate = rpm_derivative.max(0.0);
    let reaction_lead_rpm = (positive_rate * config.human_reaction_sec).min(1400.0);

    let stage2_rpm = if config.auto_optimal {
        (base_optimal_rpm - reaction_lead_rpm).max(bike.idle_rpm + 2000.0)
    } else {
        config.manual_stage2_rpm
    };
    let stage1_rpm = if config.auto_optimal {
        (stage2_rpm - config.stage1_warn_delta_rpm).max(bike.idle_rpm + 1200.0)
    } else {
        config.manual_stage1_rpm
    };

    ShiftTargets {
        stage1_rpm,
        stage2_rpm,
        base_optimal_rpm,
        reaction_lead_rpm,
    }
}

pub fn lamp(
    targets: &ShiftTargets,
    rpm: f64,
    rev_limiter_rpm: f64,
    hitting_rev_limiter: bool,
    time_sec: f64,
) -> ShiftLamp {
    if hitting_rev_limiter || rpm >= rev_limiter_rpm - 80.0 {
        let flash = (time_sec * 12.0).rem_euclid(1.0) < 0.5;
        return ShiftLamp {
            state: ShiftState::OverRev,
            flash_phase_on: flash,
            full_color_inversion: flash,
        };
    }
    if rpm >= targets.stage2_rpm {
        let flash = (time_sec * 8.0).rem_euclid(1.0) < 0.5;
        return ShiftLamp {
            state: ShiftState::ShiftNow,
            flash_phase_on: flash,
            full_color_inversion: flash,
        };
    }
    if rpm >= targets.stage1_rpm {
        return ShiftLamp {
            state: ShiftState::Approaching,
            flash_phase_on: true,
            full_color_inversion: false,
        };
    }
    ShiftLamp {
        state: ShiftState::Normal,
        flash_phase_on: false,
        full_color_inversion: false,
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
    fn stage_one_always_precedes_stage_two() {
        let bike = bike();
        let config = ShiftLightConfig::default();
        for gear in 1..=6 {
            for derivative in [0.0, 500.0, 20_000.0] {
                let t = targets(
                    &config,
                    &bike,
                    &DriveWindow::default(),
                    gear,
                    0.7,
                    0.0,
                    derivative,
                );
                assert!(t.stage1_rpm < t.stage2_rpm);
                assert!(t.stage2_rpm <= t.base_optimal_rpm + 1e-9);
            }
        }
    }

    #[test]
    fn reaction_lead_is_capped() {
        let bike = bike();
        let t = targets(
            &ShiftLightConfig::default(),
            &bike,
            &DriveWindow::default(),
            3,
            0.5,
            0.0,
            999_999.0,
        );
        assert!((t.reaction_lead_rpm - 1400.0).abs() < 1e-9);
    }

    #[test]
    fn top_gear_tracks_the_redline() {
        let bike = bike();
        let config = ShiftLightConfig::default();
        let t = targets(
            &config,
            &bike,
            &DriveWindow {
                ceiling: crate::drive::CeilingMode::Economy,
                ..Default::default()
            },
            6,
            0.0,
            0.0,
            0.0,
        );
        assert!((t.base_optimal_rpm - bike.redline_rpm).abs() < 1e-9);
    }

    #[test]
    fn manual_mode_uses_the_user_numbers() {
        let bike = bike();
        let config = ShiftLightConfig {
            auto_optimal: false,
            manual_stage1_rpm: 7000.0,
            manual_stage2_rpm: 8000.0,
            ..Default::default()
        };
        let t = targets(&config, &bike, &DriveWindow::default(), 4, 1.0, 0.0, 5000.0);
        assert!((t.stage1_rpm - 7000.0).abs() < 1e-9);
        assert!((t.stage2_rpm - 8000.0).abs() < 1e-9);
    }

    #[test]
    fn lamp_stages_and_flash_rates() {
        let t = ShiftTargets {
            stage1_rpm: 7000.0,
            stage2_rpm: 8000.0,
            base_optimal_rpm: 8500.0,
            reaction_lead_rpm: 0.0,
        };
        assert_eq!(
            lamp(&t, 6000.0, 10_500.0, false, 1.0).state,
            ShiftState::Normal
        );
        assert_eq!(
            lamp(&t, 7500.0, 10_500.0, false, 1.0).state,
            ShiftState::Approaching
        );
        assert_eq!(
            lamp(&t, 8100.0, 10_500.0, false, 1.0).state,
            ShiftState::ShiftNow
        );
        assert_eq!(
            lamp(&t, 8300.0, 10_500.0, true, 1.0).state,
            ShiftState::OverRev
        );

        // 8 Hz means the phase flips every 62.5 ms; 12 Hz every 41.6 ms.
        let a = lamp(&t, 8100.0, 10_500.0, false, 0.0).flash_phase_on;
        let b = lamp(&t, 8100.0, 10_500.0, false, 0.0625).flash_phase_on;
        assert_ne!(a, b);
        let c = lamp(&t, 10_500.0, 10_500.0, true, 0.0).flash_phase_on;
        let d = lamp(&t, 10_500.0, 10_500.0, true, 0.0417).flash_phase_on;
        assert_ne!(c, d);
    }
}
