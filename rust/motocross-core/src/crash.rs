//! Crash detection from three signals that have to agree, in order.
//!
//! A single signal is cheap to fake. A pothole is an impact, a bike leaned
//! against a wall is a lean, and a red light is zero speed for a minute. The
//! machine only confirms when the impact *arms* it, the lean takes it down,
//! and the bike then stays leaned and stopped for a full hold: that sequence is
//! what a crash looks like, and nothing else in a ride reaches it.
//!
//! The order matters as much as the three signals. The impact opens a window;
//! if the bike is still upright when the window closes the impact was a bump
//! and the machine forgets it. Once down, the lean keeps the machine there
//! while the bike slides, and only the stop starts the confirmation hold, so a
//! lowside that slides for a second still confirms.
//!
//! Time is driven by `dt`, never by a clock, so a replay and a test reach the
//! same state. Nothing is allocated and no history is kept: the 60 s ring
//! buffer that makes the black box file belongs to a separate layer. The
//! confirmation is a one-shot flag, so a platform layer that polls slower than
//! the event rate still writes exactly one file per crash.

use crate::bike::GRAVITY;
use crate::math3::Vec3d;

/// The biggest step the machine will believe, in seconds.
///
/// A suspended app can hand over a two-second gap; clamping it keeps a stall
/// from confirming a crash on its own.
const MAX_STEP_S: f64 = 0.1;

fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

fn clamp_or(value: f64, low: f64, high: f64, fallback: f64) -> f64 {
    finite_or(value, fallback).clamp(low, high)
}

/// Where the detector is in the sequence impact -> down -> confirmed.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub enum CrashPhase {
    /// Nothing has happened, or the last event was written off.
    #[default]
    Upright,
    /// An impact landed; the machine is waiting for the bike to go down.
    Impact,
    /// The bike is on its side, waiting for the stop to be held long enough.
    Down,
    /// A crash is latched until the rider clears it or rides away.
    Confirmed,
}

/// Where the detector splits "a bump" from "a crash".
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct CrashConfig {
    /// A disabled detector answers every step with `false` and keeps its frame.
    pub enabled: bool,
    /// Specific-force magnitude, in g, that counts as an impact. At rest the
    /// accelerometer reads 1 g, so this sits well above it.
    pub impact_g: f64,
    /// How long the bike has to go down after an impact before the impact is
    /// written off as a bump.
    pub impact_window_s: f64,
    /// Lean at or past this angle means the bike is on its side. The default
    /// of 1.05 rad is 60 degrees.
    pub down_roll_rad: f64,
    /// Ground speed at or below this is "stopped" for the confirmation.
    pub zero_speed_ms: f64,
    /// How long the bike has to stay leaned and stopped before the crash is
    /// confirmed.
    pub confirm_s: f64,
    /// Lean below this counts as upright again, for recovery. The default of
    /// 0.35 rad is 20 degrees.
    pub recover_roll_rad: f64,
    /// Ground speed at or above this counts as riding again, for recovery.
    pub recover_speed_ms: f64,
    /// How long the bike has to be upright and rolling before a confirmed
    /// crash is released.
    pub recover_s: f64,
}

impl Default for CrashConfig {
    fn default() -> Self {
        Self {
            enabled: true,
            impact_g: 2.5,
            impact_window_s: 2.0,
            down_roll_rad: 1.05,
            zero_speed_ms: 1.5,
            confirm_s: 0.5,
            recover_roll_rad: 0.35,
            recover_speed_ms: 3.0,
            recover_s: 2.0,
        }
    }
}

impl CrashConfig {
    /// Return the config with every field inside its bounds.
    ///
    /// The recovery lean is bounded by the down lean, so a hostile config
    /// cannot ask for recovery above the angle that declares the bike down;
    /// the down lean is sanitized first so that bound is always positive.
    #[must_use]
    pub fn sanitized(self) -> Self {
        let down_roll_rad = clamp_or(self.down_roll_rad, 0.5, 1.5, 1.05);
        let recover_roll_rad = clamp_or(self.recover_roll_rad, 0.05, down_roll_rad - 0.05, 0.35);
        Self {
            enabled: self.enabled,
            impact_g: clamp_or(self.impact_g, 1.5, 8.0, 2.5),
            impact_window_s: clamp_or(self.impact_window_s, 0.1, 5.0, 2.0),
            down_roll_rad,
            zero_speed_ms: clamp_or(self.zero_speed_ms, 0.2, 8.0, 1.5),
            confirm_s: clamp_or(self.confirm_s, 0.1, 5.0, 0.5),
            recover_roll_rad,
            recover_speed_ms: clamp_or(self.recover_speed_ms, 0.5, 20.0, 3.0),
            recover_s: clamp_or(self.recover_s, 0.2, 30.0, 2.0),
        }
    }
}

/// What the cluster draws for the crash in progress, or for the last one.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct CrashFrame {
    /// Where the machine is now.
    pub phase: CrashPhase,
    /// The last sample's specific-force magnitude, in g.
    pub impact_g: f64,
    /// The largest impact seen during the event, in g.
    pub peak_impact_g: f64,
    /// The last sample's lean, in radians, positive to the right.
    pub roll_rad: f64,
    /// The largest lean seen during the event, in radians.
    pub peak_roll_rad: f64,
    /// The last sample's ground speed, in metres per second.
    pub speed_ms: f64,
    /// Seconds the bike has been leaned and stopped in this event.
    pub down_s: f64,
    /// Confirmed crashes since the last reset.
    pub event_count: u32,
    /// A confirmation the platform layer has not taken yet.
    pub pending: bool,
}

/// One sample of the three signals.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct CrashInput {
    /// Specific force in the bike frame, in metres per second squared.
    pub accel_mps2: Vec3d,
    /// Lean from the lean layer, in radians, positive to the right.
    pub roll_rad: f64,
    /// Ground speed from the EKF, in metres per second.
    pub speed_ms: f64,
}

/// The impact -> down -> confirmed machine.
#[derive(Debug, Clone)]
pub struct CrashDetector {
    config: CrashConfig,
    phase: CrashPhase,
    impact_elapsed_s: f64,
    down_s: f64,
    recover_elapsed_s: f64,
    frame: CrashFrame,
}

impl CrashDetector {
    /// Build a detector with a sanitized config and an empty frame.
    #[must_use]
    pub fn new(config: CrashConfig) -> Self {
        Self {
            config: config.sanitized(),
            phase: CrashPhase::Upright,
            impact_elapsed_s: 0.0,
            down_s: 0.0,
            recover_elapsed_s: 0.0,
            frame: CrashFrame::default(),
        }
    }

    /// The config in force, already sanitized.
    #[must_use]
    pub fn config(&self) -> CrashConfig {
        self.config
    }

    /// Replace the config, keeping the phase, the counters and the peaks.
    ///
    /// A threshold change mid-event restarts the in-flight holds, so the new
    /// threshold is never satisfied by time collected under the old one.
    pub fn set_config(&mut self, config: CrashConfig) {
        self.config = config.sanitized();
        self.impact_elapsed_s = 0.0;
        self.down_s = 0.0;
        self.recover_elapsed_s = 0.0;
        self.frame.down_s = 0.0;
    }

    /// Forget everything, including the confirmed crashes.
    pub fn reset(&mut self) {
        *self = Self::new(self.config);
    }

    /// The frame the cluster draws.
    #[must_use]
    pub fn frame(&self) -> CrashFrame {
        self.frame
    }

    /// Take the pending confirmation, if there is one.
    ///
    /// Recovery does not take the flag: a crash that happened is still a crash
    /// after the rider rides away, so the file is written even if the platform
    /// layer only polls after the bike is moving again.
    pub fn take_confirmation(&mut self) -> bool {
        let pending = self.frame.pending;
        self.frame.pending = false;
        pending
    }

    /// Release a confirmed crash without forgetting that it happened.
    ///
    /// This is the rider's "I am fine" button: the phase returns to upright and
    /// the pending flag is dropped, while the counter and the peaks stay so the
    /// crash card keeps its numbers.
    pub fn clear(&mut self) {
        self.phase = CrashPhase::Upright;
        self.impact_elapsed_s = 0.0;
        self.down_s = 0.0;
        self.recover_elapsed_s = 0.0;
        self.frame.phase = CrashPhase::Upright;
        self.frame.down_s = 0.0;
        self.frame.pending = false;
    }

    /// Take one sample, `dt_s` after the previous accepted one.
    ///
    /// Returns `false` when the sample was ignored and the state is untouched:
    /// a disabled detector, a non-finite or non-positive `dt_s`, a non-finite
    /// accelerometer axis, a non-finite lean, or a non-finite or negative
    /// speed. An accepted `dt_s` is clamped to [`MAX_STEP_S`].
    pub fn step(&mut self, input: CrashInput, dt_s: f64) -> bool {
        if !self.config.enabled {
            return false;
        }
        if !dt_s.is_finite() || dt_s <= 0.0 {
            return false;
        }
        let roll = input.roll_rad;
        let speed = input.speed_ms;
        let accel = input.accel_mps2;
        if !roll.is_finite()
            || !speed.is_finite()
            || speed < 0.0
            || !accel.x.is_finite()
            || !accel.y.is_finite()
            || !accel.z.is_finite()
        {
            return false;
        }
        let dt = dt_s.min(MAX_STEP_S);
        let impact_g = finite_or(accel.norm() / GRAVITY, 0.0);
        let lean = roll.abs();

        self.frame.impact_g = impact_g;
        self.frame.roll_rad = roll;
        self.frame.speed_ms = speed;

        match self.phase {
            CrashPhase::Upright => {
                if impact_g >= self.config.impact_g {
                    self.phase = CrashPhase::Impact;
                    self.impact_elapsed_s = 0.0;
                    self.down_s = 0.0;
                    self.recover_elapsed_s = 0.0;
                    self.frame.peak_impact_g = impact_g;
                    self.frame.peak_roll_rad = lean;
                    self.frame.down_s = 0.0;
                }
            }
            CrashPhase::Impact => {
                self.impact_elapsed_s += dt;
                self.frame.peak_impact_g = self.frame.peak_impact_g.max(impact_g);
                self.frame.peak_roll_rad = self.frame.peak_roll_rad.max(lean);
                if lean >= self.config.down_roll_rad {
                    self.phase = CrashPhase::Down;
                    self.down_s = 0.0;
                } else if self.impact_elapsed_s > self.config.impact_window_s {
                    self.phase = CrashPhase::Upright;
                }
            }
            CrashPhase::Down => {
                self.frame.peak_impact_g = self.frame.peak_impact_g.max(impact_g);
                self.frame.peak_roll_rad = self.frame.peak_roll_rad.max(lean);
                if lean < self.config.down_roll_rad {
                    self.phase = CrashPhase::Upright;
                    self.down_s = 0.0;
                    self.frame.down_s = 0.0;
                } else {
                    self.down_s = if speed <= self.config.zero_speed_ms {
                        self.down_s + dt
                    } else {
                        0.0
                    };
                    self.frame.down_s = self.down_s;
                    if self.down_s >= self.config.confirm_s {
                        self.phase = CrashPhase::Confirmed;
                        self.frame.event_count = self.frame.event_count.saturating_add(1);
                        self.frame.pending = true;
                    }
                }
            }
            CrashPhase::Confirmed => {
                if lean < self.config.recover_roll_rad && speed >= self.config.recover_speed_ms {
                    self.recover_elapsed_s += dt;
                    if self.recover_elapsed_s >= self.config.recover_s {
                        self.phase = CrashPhase::Upright;
                        self.recover_elapsed_s = 0.0;
                    }
                } else {
                    self.recover_elapsed_s = 0.0;
                }
            }
        }

        self.frame.phase = self.phase;
        true
    }
}

impl Default for CrashDetector {
    fn default() -> Self {
        Self::new(CrashConfig::default())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn close_to(actual: f64, expected: f64, tolerance: f64) {
        assert!(
            (actual - expected).abs() <= tolerance,
            "expected {expected}, got {actual}"
        );
    }

    fn config() -> CrashConfig {
        CrashConfig::default()
    }

    /// One sample with the specific force pointing straight up, so the
    /// magnitude is `accel_g` regardless of the bike frame.
    fn input(accel_g: f64, roll_rad: f64, speed_ms: f64) -> CrashInput {
        CrashInput {
            accel_mps2: Vec3d::new(0.0, 0.0, accel_g * GRAVITY),
            roll_rad,
            speed_ms,
        }
    }

    fn hold(detector: &mut CrashDetector, sample: CrashInput, steps: usize) {
        for _ in 0..steps {
            assert!(detector.step(sample, 0.01));
        }
    }

    /// A detector that has just confirmed a crash.
    fn confirmed() -> CrashDetector {
        let mut detector = CrashDetector::new(config());
        assert!(detector.step(input(3.0, 0.10, 12.0), 0.01));
        assert!(detector.step(input(1.0, 1.20, 0.40), 0.01));
        hold(&mut detector, input(1.0, 1.20, 0.40), 60);
        assert_eq!(detector.frame().phase, CrashPhase::Confirmed);
        detector
    }

    #[test]
    fn a_bump_alone_is_not_a_crash() {
        let mut detector = CrashDetector::new(config());
        assert!(detector.step(input(3.0, 0.10, 12.0), 0.01));
        assert_eq!(detector.frame().phase, CrashPhase::Impact);

        hold(&mut detector, input(1.0, 0.10, 12.0), 250);

        assert_eq!(detector.frame().phase, CrashPhase::Upright);
        assert_eq!(detector.frame().event_count, 0);
        assert!(!detector.frame().pending);
    }

    #[test]
    fn a_spike_then_lean_and_stop_confirms() {
        let mut detector = CrashDetector::new(config());
        assert!(detector.step(input(3.0, 0.10, 12.0), 0.01));
        close_to(detector.frame().peak_impact_g, 3.0, 1e-9);
        assert_eq!(detector.frame().event_count, 0);

        assert!(detector.step(input(1.0, 1.20, 0.40), 0.01));
        assert_eq!(detector.frame().phase, CrashPhase::Down);
        close_to(detector.frame().down_s, 0.0, 1e-12);

        hold(&mut detector, input(1.0, 1.20, 0.40), 60);

        let frame = detector.frame();
        assert_eq!(frame.phase, CrashPhase::Confirmed);
        assert_eq!(frame.event_count, 1);
        assert!(frame.pending);
        close_to(frame.peak_impact_g, 3.0, 1e-9);
        close_to(frame.peak_roll_rad, 1.20, 1e-9);
        assert!(frame.down_s >= 0.5);
        assert!(frame.down_s <= 0.61);
    }

    #[test]
    fn confirmation_waits_for_the_hold() {
        let mut detector = CrashDetector::new(config());
        assert!(detector.step(input(3.0, 0.10, 12.0), 0.01));
        assert!(detector.step(input(1.0, 1.20, 0.40), 0.01));

        hold(&mut detector, input(1.0, 1.20, 0.40), 40);
        assert_eq!(detector.frame().phase, CrashPhase::Down);
        assert_eq!(detector.frame().event_count, 0);
        assert!(!detector.frame().pending);

        hold(&mut detector, input(1.0, 1.20, 0.40), 20);
        assert_eq!(detector.frame().phase, CrashPhase::Confirmed);
        assert_eq!(detector.frame().event_count, 1);
    }

    #[test]
    fn the_flag_is_taken_once() {
        let mut detector = confirmed();
        assert!(detector.frame().pending);
        assert!(detector.take_confirmation());
        assert!(!detector.frame().pending);
        assert!(!detector.take_confirmation());

        hold(&mut detector, input(1.0, 0.20, 5.00), 210);
        assert_eq!(detector.frame().phase, CrashPhase::Upright);
        assert!(!detector.take_confirmation());
    }

    #[test]
    fn recovery_needs_upright_and_rolling() {
        let mut detector = confirmed();

        hold(&mut detector, input(1.0, 0.20, 0.50), 100);
        assert_eq!(detector.frame().phase, CrashPhase::Confirmed);

        hold(&mut detector, input(1.0, 0.20, 5.00), 100);
        assert_eq!(detector.frame().phase, CrashPhase::Confirmed);

        hold(&mut detector, input(1.0, 0.20, 5.00), 110);
        assert_eq!(detector.frame().phase, CrashPhase::Upright);
        assert_eq!(detector.frame().event_count, 1);
    }

    #[test]
    fn a_second_hit_while_confirmed_is_ignored() {
        let mut detector = confirmed();
        close_to(detector.frame().peak_impact_g, 3.0, 1e-9);

        assert!(detector.step(input(6.0, 1.20, 0.40), 0.01));

        let frame = detector.frame();
        assert_eq!(frame.phase, CrashPhase::Confirmed);
        assert_eq!(frame.event_count, 1);
        close_to(frame.impact_g, 6.0, 1e-9);
        close_to(frame.peak_impact_g, 3.0, 1e-9);
    }

    #[test]
    fn clear_releases_a_confirmed_crash() {
        let mut detector = confirmed();
        detector.clear();

        let frame = detector.frame();
        assert_eq!(frame.phase, CrashPhase::Upright);
        assert!(!frame.pending);
        assert_eq!(frame.event_count, 1);
        close_to(frame.peak_impact_g, 3.0, 1e-9);

        assert!(detector.step(input(4.0, 0.10, 10.0), 0.01));
        assert!(detector.step(input(1.0, 1.30, 0.20), 0.01));
        hold(&mut detector, input(1.0, 1.30, 0.20), 60);

        assert_eq!(detector.frame().event_count, 2);
        assert!(detector.frame().pending);
    }

    #[test]
    fn bad_samples_are_ignored() {
        let mut disabled = CrashDetector::new(CrashConfig {
            enabled: false,
            ..config()
        });
        assert!(!disabled.step(input(9.0, 1.30, 0.0), 0.01));
        assert_eq!(disabled.frame().phase, CrashPhase::Upright);

        let mut detector = CrashDetector::new(config());
        let nan_accel = CrashInput {
            accel_mps2: Vec3d::new(f64::NAN, 0.0, 0.0),
            ..input(1.0, 0.0, 5.0)
        };
        assert!(!detector.step(nan_accel, 0.01));
        assert!(!detector.step(input(1.0, f64::NAN, 5.0), 0.01));
        assert!(!detector.step(input(1.0, 0.0, f64::NAN), 0.01));
        assert!(!detector.step(input(1.0, 0.0, -1.0), 0.01));
        assert!(!detector.step(input(1.0, 0.0, 5.0), 0.0));
        assert!(!detector.step(input(1.0, 0.0, 5.0), f64::NAN));
        assert!(!detector.step(input(1.0, 0.0, 5.0), -0.01));
        assert_eq!(detector.frame().phase, CrashPhase::Upright);
        assert_eq!(detector.frame().event_count, 0);

        assert!(detector.step(input(1.0, 0.0, 5.0), 5.0));
        close_to(detector.frame().impact_g, 1.0, 1e-9);
        close_to(detector.frame().speed_ms, 5.0, 1e-12);
    }

    #[test]
    fn config_is_sanitized_on_the_way_in() {
        let hostile = CrashConfig {
            enabled: true,
            impact_g: 0.1,
            impact_window_s: -1.0,
            down_roll_rad: 9.0,
            zero_speed_ms: -2.0,
            confirm_s: 0.0,
            recover_roll_rad: 9.0,
            recover_speed_ms: 0.0,
            recover_s: 0.0,
        };
        let clean = hostile.sanitized();
        close_to(clean.impact_g, 1.5, 1e-12);
        close_to(clean.impact_window_s, 0.1, 1e-12);
        close_to(clean.down_roll_rad, 1.5, 1e-12);
        close_to(clean.zero_speed_ms, 0.2, 1e-12);
        close_to(clean.confirm_s, 0.1, 1e-12);
        close_to(clean.recover_roll_rad, 1.45, 1e-12);
        close_to(clean.recover_speed_ms, 0.5, 1e-12);
        close_to(clean.recover_s, 0.2, 1e-12);
        assert!(clean.recover_roll_rad < clean.down_roll_rad);

        assert_eq!(CrashDetector::new(hostile).config(), clean);

        let mut detector = confirmed();
        detector.set_config(hostile);
        assert_eq!(detector.config(), clean);
        assert_eq!(detector.frame().phase, CrashPhase::Confirmed);
        assert_eq!(detector.frame().event_count, 1);

        let nan = CrashConfig {
            impact_g: f64::NAN,
            down_roll_rad: f64::NAN,
            recover_roll_rad: f64::NAN,
            ..CrashConfig::default()
        };
        let clean = nan.sanitized();
        close_to(clean.impact_g, 2.5, 1e-12);
        close_to(clean.down_roll_rad, 1.05, 1e-12);
        close_to(clean.recover_roll_rad, 0.35, 1e-12);
    }
}
