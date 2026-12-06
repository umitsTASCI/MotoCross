//! Gearbox, clutch and gear-indicator state machine.
//!
//! Ported from section 3.3 of `stepPhysics120Hz`. Three layers agree before the
//! display moves: GNSS/kinematic Ratio, the 400 Hz longitudinal jerk detector
//! (manifested here as the acceleration terms in the shift window) and the
//! acoustic RPM match. A sequential box can only move N -> 1 or +/-1 per shift.

use crate::bike::{BikeConfig, GRAVITY};
use crate::drive::DriveWindow;
use crate::shift_light::ShiftLightConfig;
use crate::tire::TireOutcome;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TransmissionState {
    Neutral,
    Engaged,
    Upshift,
    Downshift,
    ClutchIn,
}

impl TransmissionState {
    pub fn code(self) -> i32 {
        match self {
            Self::Neutral => 0,
            Self::Engaged => 1,
            Self::Upshift => 2,
            Self::Downshift => 3,
            Self::ClutchIn => 4,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ManualOverride {
    /// -1 means "no override".
    pub gear: i32,
    pub clutch_pulled: bool,
    /// <= 0 means "use the kinematic RPM".
    pub throttle_rpm: f64,
}

#[derive(Debug, Clone, Copy)]
pub struct GearInput<'a> {
    pub bike: &'a BikeConfig,
    pub drive: &'a DriveWindow,
    pub shift: &'a ShiftLightConfig,
    pub tire: &'a TireOutcome,
    pub dt: f64,
    pub speed_ms: f64,
    pub long_accel_ms2: f64,
    pub acoustic_rpm: f64,
    pub acoustic_confidence: f64,
    pub manual: Option<ManualOverride>,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct GearSolution {
    pub target_rpm: f64,
    pub gear: u8,
    pub state: TransmissionState,
    pub confidence: f64,
    pub gear_changed: bool,
    /// Set for exactly one `step` after the box moved up a gear, including
    /// N -> 1. The caller re-arms the needle's peak hold with the rpm that was
    /// displayed when the shift was decided (`registerGearChange` in the C++
    /// engine, section 4.6).
    pub upshifted: bool,
}

#[derive(Debug, Clone)]
pub struct Gearbox {
    pub gear: u8,
    pub state: TransmissionState,
    pub clutch_pulled: bool,
    pub confidence: f64,
    cooldown_sec: f64,
    state_hold_sec: f64,
    cruise_timer_sec: f64,
    confirm_timer_sec: f64,
    pending_gear: u8,
    /// Set for exactly one `step` after a gear change so the caller can restart
    /// the digit transition animation.
    change_anim: bool,
}

impl Default for Gearbox {
    fn default() -> Self {
        Self {
            gear: 0,
            state: TransmissionState::Neutral,
            clutch_pulled: false,
            confidence: 0.65,
            cooldown_sec: 0.0,
            state_hold_sec: 0.0,
            cruise_timer_sec: 0.0,
            confirm_timer_sec: 0.0,
            pending_gear: 0,
            change_anim: false,
        }
    }
}

impl Gearbox {
    pub fn reset(&mut self) {
        *self = Self::default();
    }

    /// Drop a pending decision after a mode change, exactly like
    /// `setDriveModeSettings`: an old threshold must not trigger a wrong gear.
    pub fn drop_pending_decision(&mut self) {
        self.pending_gear = 0;
        self.confirm_timer_sec = 0.0;
    }

    pub fn cruise_timer_sec(&self) -> f64 {
        self.cruise_timer_sec
    }

    /// Applies one gear change. Returns true when the box moved up a gear, so
    /// the caller can re-arm the peak hold exactly like `registerGearChange`.
    fn register_change(
        &mut self,
        bike: &BikeConfig,
        new_gear: u8,
        state: TransmissionState,
    ) -> bool {
        let max_gears = bike.max_gears() as u8;
        let new_gear = new_gear.min(max_gears);
        if new_gear == self.gear {
            return false;
        }
        // Sequential box invariant: N->1 only, and one step at a time.
        let allowed = if self.gear == 0 {
            new_gear == 1
        } else if new_gear == 0 {
            true
        } else {
            new_gear.abs_diff(self.gear) == 1
        };
        if !allowed {
            return false;
        }
        let upshifted = new_gear > self.gear;
        self.state = state;
        self.gear = new_gear;
        self.state_hold_sec = matches!(
            state,
            TransmissionState::Upshift | TransmissionState::Downshift
        )
        .then_some(0.15)
        .unwrap_or(0.0);
        self.cooldown_sec = bike.transmission.shift_cooldown_sec();
        self.change_anim = true;
        upshifted
    }

    fn change_anim_flag(&mut self) -> bool {
        let flag = self.change_anim;
        self.change_anim = false;
        flag
    }

    pub fn step(&mut self, input: GearInput<'_>) -> GearSolution {
        let dt = input.dt.clamp(0.001, 0.050);
        self.cooldown_sec = (self.cooldown_sec - dt).max(0.0);
        self.state_hold_sec = (self.state_hold_sec - dt).max(0.0);

        let bike = input.bike;
        let max_gears = bike.max_gears();
        let speed = if input.speed_ms.is_finite() {
            input.speed_ms.max(0.0)
        } else {
            0.0
        };
        let accel = if input.long_accel_ms2.is_finite() {
            input.long_accel_ms2
        } else {
            0.0
        };

        if let Some(manual) = input.manual {
            let gear = manual.gear.clamp(0, max_gears as i32) as u8;
            let changed = gear != self.gear;
            if changed {
                // Forced/simulator gear changes bypass the sequential guard: the
                // simulator's rocker is the source of truth there.
                self.gear = gear;
                self.change_anim = true;
            }
            self.clutch_pulled = manual.clutch_pulled;
            self.confidence = 1.0;
            self.state = if gear == 0 {
                TransmissionState::Neutral
            } else if manual.clutch_pulled {
                TransmissionState::ClutchIn
            } else {
                TransmissionState::Engaged
            };
            let rpm = if manual.throttle_rpm > 0.0 {
                manual.throttle_rpm
            } else if gear == 0 {
                bike.idle_rpm
            } else {
                bike.idle_rpm
                    .max(input.tire.kinematic_rpm_per_gear[(gear - 1) as usize])
            };
            return GearSolution {
                target_rpm: rpm.clamp(0.0, bike.rev_limiter_rpm * 1.02),
                gear,
                state: self.state,
                confidence: 1.0,
                gear_changed: self.change_anim_flag(),
                upshifted: false,
            };
        }

        let acoustic_valid = input.acoustic_confidence > 0.50
            && input.acoustic_rpm > bike.idle_rpm * 0.80
            && input.acoustic_rpm < bike.rev_limiter_rpm * 1.10;
        let acoustic_rpm = if input.acoustic_rpm.is_finite() {
            input.acoustic_rpm
        } else {
            0.0
        };

        // Standstill hysteresis: stay in gear below 0.90 m/s on the way out,
        // drop to N below 0.55 m/s on the way in (~2.5 km/h).
        if (self.gear == 0 && speed < 0.90) || (self.gear > 0 && speed < 0.55) {
            let changed = self.gear != 0;
            self.gear = 0;
            self.state = TransmissionState::Neutral;
            self.clutch_pulled = false;
            self.confidence = 1.0;
            self.cruise_timer_sec = 0.0;
            self.confirm_timer_sec = 0.0;
            self.pending_gear = 0;
            self.change_anim |= changed;
            let target = if acoustic_valid && acoustic_rpm > bike.idle_rpm {
                acoustic_rpm
            } else {
                bike.idle_rpm
            };
            return GearSolution {
                target_rpm: target,
                gear: 0,
                state: TransmissionState::Neutral,
                confidence: 1.0,
                gear_changed: self.change_anim_flag(),
                upshifted: false,
            };
        }

        if bike.transmission == crate::bike::TransmissionType::Cvt {
            self.clutch_pulled = false;
            self.gear = 1;
            self.state = TransmissionState::Engaged;
            let throttle = ((accel + 0.25) / 2.60).clamp(0.0, 1.0);
            let low = bike.gear_ratios[0].max(0.5);
            let high = bike.gear_ratios[max_gears - 1].max(0.4);
            let speed_norm = (speed / 30.0).clamp(0.0, 1.0);
            let eff_ratio = low + (high - low) * (speed_norm - throttle * 0.28).clamp(0.0, 1.0);
            let cvt_kin = input.tire.wheel_rpm
                * bike.primary_reduction_ratio
                * bike.final_drive_ratio()
                * eff_ratio;
            let band_lo = bike.idle_rpm + 1600.0;
            let cvt_band = band_lo + (bike.max_power_rpm - band_lo) * throttle;
            let target =
                (0.55 * cvt_kin + 0.45 * cvt_band).clamp(bike.idle_rpm + 900.0, bike.redline_rpm);
            self.confidence = 0.96;
            return GearSolution {
                target_rpm: target,
                gear: 1,
                state: TransmissionState::Engaged,
                confidence: 0.96,
                gear_changed: self.change_anim_flag(),
                upshifted: false,
            };
        }

        let aero = 0.5 * 1.225 * bike.drag_cda * speed * speed;
        let rolling = 0.015 * bike.total_mass_kg * GRAVITY;
        let coasting_decel = -((aero + rolling) / bike.total_mass_kg.max(80.0));

        let coasting_without_engine_brake = speed > 1.2
            && (accel - coasting_decel).abs() < 0.32
            && acoustic_valid
            && acoustic_rpm < bike.idle_rpm * 1.45;

        if coasting_without_engine_brake {
            self.clutch_pulled = true;
            self.state = TransmissionState::ClutchIn;
            let target = acoustic_rpm.clamp(bike.idle_rpm, bike.rev_limiter_rpm * 0.5);
            self.confidence = 0.55;
            return GearSolution {
                target_rpm: target,
                gear: self.gear,
                state: TransmissionState::ClutchIn,
                confidence: 0.55,
                gear_changed: self.change_anim_flag(),
                upshifted: false,
            };
        }

        self.clutch_pulled = false;
        let mut resolved = self.gear;
        let mut upshifted = false;
        if resolved == 0 {
            upshifted |= self.register_change(bike, 1, TransmissionState::Engaged);
            resolved = self.gear;
        }
        resolved = resolved.clamp(1, max_gears as u8);

        if accel.abs() < 0.20 && speed > 5.0 {
            self.cruise_timer_sec += dt;
        } else {
            self.cruise_timer_sec = 0.0;
        }

        let throttle = ((accel - 0.15) / 3.10).clamp(0.0, 1.0);
        let braking = ((-accel - 0.80) / 3.50).clamp(0.0, 1.0);
        let coast = (-accel / 3.0).clamp(0.0, 1.0);

        let cur_kin = input.tire.kinematic_rpm_per_gear[(resolved - 1) as usize];
        let cur_up = shift_up_rpm(
            bike,
            input.drive,
            input.shift,
            resolved,
            throttle,
            self.cruise_timer_sec,
        );
        let down_rpm = shift_down_rpm(
            bike,
            input.drive,
            input.shift,
            resolved,
            throttle,
            braking,
            coast,
            self.cruise_timer_sec,
        );

        let acoustic_gear = if acoustic_valid {
            let mut best_gear = resolved;
            let mut best_cost = 1.0e9;
            for g in 1..=max_gears {
                let kin = input.tire.kinematic_rpm_per_gear[g - 1];
                if kin < bike.idle_rpm * 0.55 || kin > bike.rev_limiter_rpm * 1.08 {
                    continue;
                }
                let cost = (kin - acoustic_rpm).abs() / acoustic_rpm.max(1500.0);
                if cost < best_cost {
                    best_cost = cost;
                    best_gear = g as u8;
                }
            }
            best_gear
        } else {
            resolved
        };

        let mut desired = resolved;
        if cur_kin > bike.rev_limiter_rpm * 0.96 && resolved < max_gears as u8 {
            desired = resolved + 1;
        } else if acoustic_valid && self.cooldown_sec <= 0.0 {
            let current_cost = (cur_kin - acoustic_rpm).abs() / acoustic_rpm.max(1500.0);
            let step = match acoustic_gear.cmp(&resolved) {
                std::cmp::Ordering::Greater => 1,
                std::cmp::Ordering::Less => -1,
                std::cmp::Ordering::Equal => 0,
            };
            let candidate = (resolved as i32 + step).clamp(1, max_gears as i32) as u8;
            if candidate != resolved {
                let candidate_cost = (input.tire.kinematic_rpm_per_gear[(candidate - 1) as usize]
                    - acoustic_rpm)
                    .abs()
                    / acoustic_rpm.max(1500.0);
                if candidate_cost + 0.06 < current_cost {
                    desired = candidate;
                }
            }
        }

        if desired == resolved && self.cooldown_sec <= 0.0 {
            let not_hard_braking = accel > -0.65;
            if resolved < max_gears as u8 && not_hard_braking && cur_kin >= cur_up {
                desired = resolved + 1;
            } else if resolved > 1 && cur_kin <= down_rpm {
                desired = resolved - 1;
            }
        }

        let mut required_confirm = bike.transmission.shift_confirm_sec();
        if cur_kin > bike.rev_limiter_rpm * 0.96 || (braking > 0.35 && desired < resolved) {
            required_confirm = required_confirm.min(0.055);
        }

        if desired != resolved {
            if self.pending_gear == desired {
                self.confirm_timer_sec += dt;
            } else {
                self.pending_gear = desired;
                self.confirm_timer_sec = 0.0;
            }
            if self.confirm_timer_sec >= required_confirm {
                let state = if desired > resolved {
                    TransmissionState::Upshift
                } else {
                    TransmissionState::Downshift
                };
                upshifted |= self.register_change(bike, desired, state);
                resolved = self.gear;
                self.pending_gear = 0;
                self.confirm_timer_sec = 0.0;
                self.cruise_timer_sec = 0.0;
            }
        } else {
            self.pending_gear = 0;
            self.confirm_timer_sec = 0.0;
        }

        self.gear = resolved.clamp(1, max_gears as u8);
        let final_kin = input.tire.kinematic_rpm_per_gear[(self.gear - 1) as usize];
        let final_up = shift_up_rpm(
            bike,
            input.drive,
            input.shift,
            self.gear,
            throttle,
            self.cruise_timer_sec,
        );

        let (target, confidence) = if acoustic_valid {
            let blended = 0.62 * final_kin + 0.38 * acoustic_rpm;
            let rel_err = (final_kin - acoustic_rpm).abs() / acoustic_rpm.max(1200.0);
            (blended, (1.0 - rel_err * 1.8).clamp(0.35, 0.99))
        } else {
            let lower = down_rpm.max(bike.idle_rpm);
            let margin =
                (final_kin - lower).abs().min((final_up - final_kin).abs()) / final_up.max(1000.0);
            let mut confidence = (0.42 + margin * 0.9).clamp(0.40, 0.92);
            if self.cruise_timer_sec > 2.0 {
                confidence *= 0.88;
            }
            (final_kin, confidence)
        };
        self.confidence = confidence;

        if self.state_hold_sec <= 0.0 {
            self.state = TransmissionState::Engaged;
        }

        GearSolution {
            target_rpm: target.clamp(bike.idle_rpm, bike.rev_limiter_rpm * 1.02),
            gear: self.gear,
            state: self.state,
            confidence,
            gear_changed: self.change_anim_flag(),
            upshifted,
        }
    }
}

/// `shiftUpRpmFor`: the box's own upshift point for this gear.
pub fn shift_up_rpm(
    bike: &BikeConfig,
    drive: &DriveWindow,
    config: &ShiftLightConfig,
    gear: u8,
    throttle: f64,
    cruise_timer_sec: f64,
) -> f64 {
    let max_gears = bike.max_gears();
    if gear as usize >= max_gears {
        return bike.redline_rpm;
    }
    let cruise_adjust = if cruise_timer_sec > 1.6 {
        -bike.usable_span() * 0.05
    } else {
        0.0
    };
    (drive.upshift_target_rpm(
        bike,
        config.auto_optimal,
        config.manual_stage2_rpm,
        gear,
        throttle,
    ) + cruise_adjust)
        .clamp(
            bike.idle_rpm + 1200.0,
            bike.redline_rpm.min(bike.rev_limiter_rpm * 0.985),
        )
}

/// `shiftDownRpmFor`: base threshold plus brake/coast support, capped by the
/// anti-hunt ceiling derived from the same mode target the upshift uses.
// The argument list mirrors the C++ locals it was extracted from; collapsing it
// into a struct would hide which term is which at the call site.
#[allow(clippy::too_many_arguments)]
pub fn shift_down_rpm(
    bike: &BikeConfig,
    drive: &DriveWindow,
    config: &ShiftLightConfig,
    gear: u8,
    throttle: f64,
    braking: f64,
    coast: f64,
    cruise_timer_sec: f64,
) -> f64 {
    let max_gears = bike.max_gears();
    if gear <= 1 || gear as usize > max_gears {
        return bike.idle_rpm;
    }
    let i_prev = bike.gear_ratios[(gear - 2) as usize].max(0.1);
    let i_curr = bike.gear_ratios[(gear - 1) as usize].max(0.1);
    let step_ratio = i_curr / i_prev;
    let peak_prev_up = drive.upshift_target_rpm(
        bike,
        config.auto_optimal,
        config.manual_stage2_rpm,
        gear - 1,
        1.0,
    );
    let prev_up = shift_up_rpm(bike, drive, config, gear - 1, throttle, cruise_timer_sec);
    let up_ref = prev_up + (peak_prev_up - prev_up) * braking;
    let hysteresis_ceiling = up_ref * step_ratio * 0.85;
    let base_down = bike.idle_rpm
        + bike.usable_span()
            * (drive.downshift_fraction + 0.05 * throttle + 0.22 * braking + 0.10 * coast);
    hysteresis_ceiling
        .min(base_down)
        .clamp(bike.idle_rpm * 1.12, bike.redline_rpm * 0.70)
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::bike::TransmissionType;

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

    fn tire(bike: &BikeConfig, speed: f64) -> TireOutcome {
        crate::tire::solve(bike, speed, 0.0, 0.0)
    }

    #[test]
    fn a_standing_bike_stays_in_neutral() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        let tire = tire(&bike, 0.0);
        let sol = gearbox.step(GearInput {
            bike: &bike,
            drive: &DriveWindow::default(),
            shift: &ShiftLightConfig::default(),
            tire: &tire,
            dt: 0.004,
            speed_ms: 0.0,
            long_accel_ms2: 0.0,
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
            manual: None,
        });
        assert_eq!(sol.gear, 0);
        assert_eq!(sol.state, TransmissionState::Neutral);
        assert!((sol.target_rpm - bike.idle_rpm).abs() < 1e-9);
    }

    #[test]
    fn pull_away_enters_first_gear_only() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        let tire = tire(&bike, 6.0);
        let sol = gearbox.step(GearInput {
            bike: &bike,
            drive: &DriveWindow::default(),
            shift: &ShiftLightConfig::default(),
            tire: &tire,
            dt: 0.004,
            speed_ms: 6.0,
            long_accel_ms2: 2.0,
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
            manual: None,
        });
        assert_eq!(sol.gear, 1, "must not jump to a higher gear from N");
    }

    #[test]
    fn accelerating_never_skips_a_gear() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        let shift = ShiftLightConfig::default();
        let drive = DriveWindow::default();
        let mut previous = 0u8;
        for step in 0..4000 {
            let speed = 2.0 + step as f64 * 0.012;
            let tire = crate::tire::solve(&bike, speed, 3.0, 0.0);
            let sol = gearbox.step(GearInput {
                bike: &bike,
                drive: &drive,
                shift: &shift,
                tire: &tire,
                dt: 0.004,
                speed_ms: speed,
                long_accel_ms2: 3.0,
                acoustic_rpm: 0.0,
                acoustic_confidence: 0.0,
                manual: None,
            });
            assert!(
                sol.gear == previous || sol.gear.abs_diff(previous) <= 1,
                "gear jumped {previous} -> {}",
                sol.gear
            );
            previous = sol.gear;
        }
        assert!(
            previous > 3,
            "the box should have climbed gears, got {previous}"
        );
    }

    #[test]
    fn a_fresh_downshift_never_immediately_upshifts_back() {
        let bike = bike();
        let drive = DriveWindow::default();
        let shift = ShiftLightConfig::default();
        // The anti-hunt ceiling is derived from the *full-throttle* target of
        // the gear below (the C++ contract), so the proof is done there.
        for gear in 2..=6u8 {
            let down = shift_down_rpm(&bike, &drive, &shift, gear, 1.0, 0.0, 0.0, 0.0);
            let step_ratio =
                bike.gear_ratios[(gear - 1) as usize] / bike.gear_ratios[(gear - 2) as usize];
            let rpm_after = down / step_ratio;
            let up = shift_up_rpm(&bike, &drive, &shift, gear - 1, 1.0, 0.0);
            assert!(
                rpm_after < up,
                "gear {gear}: downshift at {down:.0} lands on {rpm_after:.0} >= upshift {up:.0}"
            );
        }
    }

    #[test]
    fn hard_braking_downshifts_and_recovers() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        let shift = ShiftLightConfig::default();
        let drive = DriveWindow::default();
        gearbox.gear = 5;
        let mut saw_downshift = false;
        for step in 0..800 {
            let speed = (18.0 - step as f64 * 0.02).max(0.2);
            let tire = crate::tire::solve(&bike, speed, -4.0, 0.0);
            let sol = gearbox.step(GearInput {
                bike: &bike,
                drive: &drive,
                shift: &shift,
                tire: &tire,
                dt: 0.004,
                speed_ms: speed,
                long_accel_ms2: -4.0,
                acoustic_rpm: 0.0,
                acoustic_confidence: 0.0,
                manual: None,
            });
            saw_downshift |= sol.state == TransmissionState::Downshift;
        }
        assert!(saw_downshift);
        assert!(gearbox.gear < 5);
    }

    #[test]
    fn an_upshift_is_flagged_for_the_peak_hold_refresh() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        let shift = ShiftLightConfig::default();
        let drive = DriveWindow::default();
        let mut previous = 0u8;
        let mut upshifts = 0;
        for step in 0..4000 {
            let speed = 2.0 + step as f64 * 0.012;
            let tire = crate::tire::solve(&bike, speed, 3.0, 0.0);
            let sol = gearbox.step(GearInput {
                bike: &bike,
                drive: &drive,
                shift: &shift,
                tire: &tire,
                dt: 0.004,
                speed_ms: speed,
                long_accel_ms2: 3.0,
                acoustic_rpm: 0.0,
                acoustic_confidence: 0.0,
                manual: None,
            });
            if sol.upshifted {
                assert!(sol.gear > previous, "upshift flagged without a higher gear");
                upshifts += 1;
            }
            if sol.gear < previous {
                assert!(!sol.upshifted, "downshift reported as an upshift");
            }
            previous = sol.gear;
        }
        assert!(upshifts >= 3, "expected several upshifts, got {upshifts}");
    }

    #[test]
    fn manual_override_reports_clutch_state() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        let tire = tire(&bike, 10.0);
        let sol = gearbox.step(GearInput {
            bike: &bike,
            drive: &DriveWindow::default(),
            shift: &ShiftLightConfig::default(),
            tire: &tire,
            dt: 0.004,
            speed_ms: 10.0,
            long_accel_ms2: 0.0,
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
            manual: Some(ManualOverride {
                gear: 3,
                clutch_pulled: true,
                throttle_rpm: -1.0,
            }),
        });
        assert_eq!(sol.gear, 3);
        assert_eq!(sol.state, TransmissionState::ClutchIn);
        assert!((sol.confidence - 1.0).abs() < 1e-9);
    }

    #[test]
    fn cvt_never_reports_a_gear_above_one() {
        let mut bike = bike();
        bike.transmission = TransmissionType::Cvt;
        let mut gearbox = Gearbox::default();
        let mut last = 0u8;
        for step in 0..500 {
            let speed = 1.0 + step as f64 * 0.05;
            let tire = crate::tire::solve(&bike, speed, 2.0, 0.0);
            let sol = gearbox.step(GearInput {
                bike: &bike,
                drive: &DriveWindow::default(),
                shift: &ShiftLightConfig::default(),
                tire: &tire,
                dt: 0.004,
                speed_ms: speed,
                long_accel_ms2: 2.0,
                acoustic_rpm: 0.0,
                acoustic_confidence: 0.0,
                manual: None,
            });
            last = sol.gear;
        }
        assert_eq!(last, 1);
    }

    #[test]
    fn confidence_always_in_range() {
        let bike = bike();
        let mut gearbox = Gearbox::default();
        for step in 0..600 {
            let speed = 1.0 + step as f64 * 0.03;
            let tire = crate::tire::solve(&bike, speed, 1.0, 0.0);
            let sol = gearbox.step(GearInput {
                bike: &bike,
                drive: &DriveWindow::default(),
                shift: &ShiftLightConfig::default(),
                tire: &tire,
                dt: 0.004,
                speed_ms: speed,
                long_accel_ms2: 1.0,
                acoustic_rpm: 3000.0 + step as f64,
                acoustic_confidence: 0.9,
                manual: None,
            });
            assert!((0.0..=1.0).contains(&sol.confidence));
        }
    }
}
