//! Corner radar: the radius of the bend through the last three fixes, the
//! speed it can be taken at, and the maneuvers the track decomposes into.
//!
//! Three consecutive fixes lie on exactly one circle, and Menger's formula
//! gives its radius without fitting anything:
//!
//! ```text
//!   cross = (B - A) x (C - A)                    z component, east/north
//!   dot   = (B - A) . (C - B)
//!   kappa = 2*|cross| / (|AB| * |BC| * |CA|)
//!   R     = 1 / kappa
//!   v_rec = safety_margin * sqrt(mu_safe * g * R)
//! ```
//!
//! The sample belongs to the middle fix: by the time the third fix arrives the
//! rider is already at `B`, so the reading trails the newest fix by one fix and
//! not by a filter window. Smoothing the radius over time would move the apex
//! behind the rider, which is why it is not done.
//!
//! `cross`'s sign is the turn's sign, positive being a left-hander in an
//! east/north frame, and `atan2(cross, dot)` is the angle the track turns
//! through at `B`, in `(-180, 180]`. Using `dot` instead of `|AB|*|BC|` keeps a
//! hairpin at 170 degrees rather than letting it fold back to -190.
//!
//! `v_rec` is a friction-circle bound only. `mu_safe` is a declared constant,
//! not a measurement, so the number is a warning threshold rather than a
//! target.

use super::projection::EastNorth;
use crate::bike::GRAVITY;

/// Friction coefficient the recommended speed assumes by default.
pub const DEFAULT_MU_SAFE: f64 = 0.65;

/// Returns `value` when it is finite, otherwise `fallback`.
fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

/// `finite_or(value, fallback)` clamped into `[low, high]`.
fn clamp_or(value: f64, low: f64, high: f64, fallback: f64) -> f64 {
    finite_or(value, fallback).clamp(low, high)
}

/// Which way the track turns through the middle fix of a triple.
#[derive(Debug, Clone, Copy, Default, PartialEq, Eq)]
pub enum TurnDirection {
    /// The triple is straighter than
    /// [`CurvatureConfig::straight_radius_m`].
    #[default]
    Straight,
    /// Positive cross product: the heading turns counter-clockwise.
    Left,
    /// Negative cross product.
    Right,
}

/// Tuning for [`CornerRadar`].
///
/// [`CurvatureConfig::sanitized`] is the only writer of the copy the radar
/// keeps, so every field is inside its documented range once the radar owns
/// one.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct CurvatureConfig {
    /// When false the radar ignores every fix and stays on the straight sample.
    pub enabled: bool,
    /// Friction coefficient the recommended speed assumes, `[0.10, 1.50]`.
    pub mu_safe: f64,
    /// Gravity used by the friction circle, m/s^2, `[1.0, 50.0]`.
    pub gravity: f64,
    /// Shortest leg between two fixes that still means anything, m,
    /// `[0.10, 50.0]`.
    pub min_leg_m: f64,
    /// Longest leg before a dropped fix is assumed, m, `[2*min_leg_m, 5000]`.
    pub max_leg_m: f64,
    /// Radius at or above which the track counts as straight, m, `[10, 5000]`.
    pub straight_radius_m: f64,
    /// Radius below which a triple is treated as noise, m,
    /// `[1.0, straight_radius_m]`.
    pub min_radius_m: f64,
    /// Angle a maneuver must accumulate to be recorded, degrees, `[0, 90]`.
    pub min_heading_deg: f64,
    /// Multiplier applied to the friction-circle speed, `[0.10, 1.00]`.
    pub safety_margin: f64,
}

impl Default for CurvatureConfig {
    fn default() -> Self {
        Self {
            enabled: true,
            mu_safe: DEFAULT_MU_SAFE,
            gravity: GRAVITY,
            min_leg_m: 2.0,
            max_leg_m: 250.0,
            straight_radius_m: 400.0,
            min_radius_m: 4.0,
            min_heading_deg: 3.0,
            safety_margin: 0.9,
        }
    }
}

impl CurvatureConfig {
    /// Clamps every field into its documented range, in dependency order:
    /// `min_leg_m` before `max_leg_m`, and `straight_radius_m` before
    /// `min_radius_m`, so neither pair can invert and panic in `clamp`.
    #[must_use]
    pub fn sanitized(self) -> Self {
        let min_leg_m = clamp_or(self.min_leg_m, 0.10, 50.0, 2.0);
        let straight_radius_m = clamp_or(self.straight_radius_m, 10.0, 5000.0, 400.0);
        Self {
            enabled: self.enabled,
            mu_safe: clamp_or(self.mu_safe, 0.10, 1.50, DEFAULT_MU_SAFE),
            gravity: clamp_or(self.gravity, 1.0, 50.0, GRAVITY),
            min_leg_m,
            max_leg_m: clamp_or(self.max_leg_m, min_leg_m * 2.0, 5000.0, 250.0),
            straight_radius_m,
            min_radius_m: clamp_or(self.min_radius_m, 1.0, straight_radius_m, 4.0),
            min_heading_deg: clamp_or(self.min_heading_deg, 0.0, 90.0, 3.0),
            safety_margin: clamp_or(self.safety_margin, 0.10, 1.0, 0.9),
        }
    }
}

/// What the last accepted triple says about the track under the middle fix.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct CurvatureSample {
    /// Menger radius of the triple, m. Capped at `straight_radius_m` when the
    /// track is straight, so the value is always usable as a divisor.
    pub radius_m: f64,
    /// `safety_margin * sqrt(mu_safe * g * radius_m)`, m/s.
    pub speed_limit_ms: f64,
    /// Which way the track turns at the middle fix.
    pub direction: TurnDirection,
    /// Signed angle the track turns through at the middle fix, degrees:
    /// positive left, negative right, `0.0` when straight.
    pub heading_change_deg: f64,
}

/// A sustained corner: opened by the first triple that is not straight, and
/// closed when the track straightens or turns the other way.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct Maneuver {
    /// True while the rider is still inside the corner.
    pub active: bool,
    /// Direction the maneuver opened with.
    pub direction: TurnDirection,
    /// Tightest radius seen, m. `0.0` while no maneuver has been seen.
    pub apex_radius_m: f64,
    /// Recommended speed at `apex_radius_m`, m/s.
    pub apex_speed_ms: f64,
    /// Total angle turned through, degrees, always non-negative.
    pub heading_change_deg: f64,
}

/// The straight-line sample of a configuration.
fn straight_sample(config: &CurvatureConfig) -> CurvatureSample {
    let radius_m = config.straight_radius_m;
    CurvatureSample {
        radius_m,
        speed_limit_ms: speed_limit(config, radius_m),
        direction: TurnDirection::Straight,
        heading_change_deg: 0.0,
    }
}

/// Friction-circle speed for a radius, m/s.
fn speed_limit(config: &CurvatureConfig, radius_m: f64) -> f64 {
    config.safety_margin * (config.mu_safe * config.gravity * radius_m).sqrt()
}

/// Sliding Menger curvature over the projected track.
///
/// One [`CornerRadar::push`] per projected fix. The radar keeps the last three
/// fixes and recomputes the circle through them; the sample applies at the
/// middle fix, so it trails the newest fix by one fix.
pub struct CornerRadar {
    config: CurvatureConfig,
    a: EastNorth,
    b: EastNorth,
    c: EastNorth,
    filled: u8,
    sample: CurvatureSample,
    maneuver: Maneuver,
    last_maneuver: Maneuver,
    completed: u32,
}

impl CornerRadar {
    /// A radar with no fixes yet. The sample reads as a straight track at
    /// `straight_radius_m`, so a consumer never divides by zero.
    #[must_use]
    pub fn new(config: CurvatureConfig) -> Self {
        let config = config.sanitized();
        Self {
            config,
            a: EastNorth::ZERO,
            b: EastNorth::ZERO,
            c: EastNorth::ZERO,
            filled: 0,
            sample: straight_sample(&config),
            maneuver: Maneuver::default(),
            last_maneuver: Maneuver::default(),
            completed: 0,
        }
    }

    /// The sanitized configuration in force.
    #[must_use]
    pub fn config(&self) -> &CurvatureConfig {
        &self.config
    }

    /// Replaces the configuration and forgets the window: geometry measured
    /// under the old constants is not re-read under the new ones.
    pub fn set_config(&mut self, config: CurvatureConfig) {
        self.config = config.sanitized();
        self.restart();
    }

    /// Forgets the window and the corner in progress, keeping the tally of
    /// completed maneuvers.
    pub fn restart(&mut self) {
        self.a = EastNorth::ZERO;
        self.b = EastNorth::ZERO;
        self.c = EastNorth::ZERO;
        self.filled = 0;
        self.sample = straight_sample(&self.config);
        self.maneuver = Maneuver::default();
    }

    /// Forgets everything, including the maneuvers already recorded.
    pub fn reset(&mut self) {
        self.restart();
        self.last_maneuver = Maneuver::default();
        self.completed = 0;
    }

    /// Feeds one projected fix and returns `true` when it produced a sample.
    ///
    /// A fix is rejected, leaving the previous sample in place and consuming
    /// no window slot, when the radar is disabled, the fix is not finite, a
    /// leg falls outside `[min_leg_m, max_leg_m]`, or the radius is below
    /// `min_radius_m`.
    pub fn push(&mut self, fix: EastNorth) -> bool {
        if !self.config.enabled {
            return false;
        }
        if !fix.east_m.is_finite() || !fix.north_m.is_finite() {
            return false;
        }
        self.a = self.b;
        self.b = self.c;
        self.c = fix;
        self.filled = self.filled.saturating_add(1).min(3);
        if self.filled < 3 {
            return false;
        }

        let ab = self.a.distance_to(self.b);
        let bc = self.b.distance_to(self.c);
        let ac = self.a.distance_to(self.c);
        if ab < self.config.min_leg_m || bc < self.config.min_leg_m || ac < self.config.min_leg_m {
            return false;
        }
        if ab > self.config.max_leg_m || bc > self.config.max_leg_m {
            return false;
        }

        let de_ab = self.b.east_m - self.a.east_m;
        let dn_ab = self.b.north_m - self.a.north_m;
        let de_bc = self.c.east_m - self.b.east_m;
        let dn_bc = self.c.north_m - self.b.north_m;
        let cross =
            de_ab * (self.c.north_m - self.a.north_m) - dn_ab * (self.c.east_m - self.a.east_m);
        let dot = de_ab * de_bc + dn_ab * dn_bc;
        let kappa = 2.0 * cross.abs() / (ab * bc * ac);
        let radius_m = if kappa > 0.0 && kappa.is_finite() {
            1.0 / kappa
        } else {
            f64::INFINITY
        };

        if radius_m >= self.config.straight_radius_m {
            let sample = straight_sample(&self.config);
            return self.accept(sample);
        }
        if radius_m < self.config.min_radius_m {
            return false;
        }
        let direction = if cross > 0.0 {
            TurnDirection::Left
        } else {
            TurnDirection::Right
        };
        let sample = CurvatureSample {
            radius_m,
            speed_limit_ms: speed_limit(&self.config, radius_m),
            direction,
            heading_change_deg: cross.atan2(dot).to_degrees(),
        };
        self.accept(sample)
    }

    /// The most recent accepted sample.
    #[must_use]
    pub fn sample(&self) -> CurvatureSample {
        self.sample
    }

    /// The corner the rider is in, if any.
    #[must_use]
    pub fn maneuver(&self) -> Maneuver {
        self.maneuver
    }

    /// The last maneuver long enough to be worth announcing.
    #[must_use]
    pub fn last_maneuver(&self) -> Maneuver {
        self.last_maneuver
    }

    /// How many maneuvers have been closed and recorded since the last reset.
    #[must_use]
    pub fn completed(&self) -> u32 {
        self.completed
    }

    /// True once three fixes have been accepted.
    #[must_use]
    pub fn is_filled(&self) -> bool {
        self.filled >= 3
    }

    /// Stores a sample and folds it into the maneuver machine.
    fn accept(&mut self, sample: CurvatureSample) -> bool {
        self.sample = sample;
        self.update_maneuver();
        true
    }

    /// Extends, opens or closes the maneuver in progress.
    fn update_maneuver(&mut self) {
        if self.sample.direction == TurnDirection::Straight {
            self.close_maneuver();
            return;
        }
        if self.maneuver.active && self.maneuver.direction == self.sample.direction {
            self.maneuver.apex_radius_m = self.maneuver.apex_radius_m.min(self.sample.radius_m);
            self.maneuver.apex_speed_ms =
                self.maneuver.apex_speed_ms.min(self.sample.speed_limit_ms);
            self.maneuver.heading_change_deg += self.sample.heading_change_deg.abs();
            return;
        }
        self.close_maneuver();
        self.maneuver = Maneuver {
            active: true,
            direction: self.sample.direction,
            apex_radius_m: self.sample.radius_m,
            apex_speed_ms: self.sample.speed_limit_ms,
            heading_change_deg: self.sample.heading_change_deg.abs(),
        };
    }

    /// Records the maneuver in progress when it turned far enough to count.
    fn close_maneuver(&mut self) {
        if !self.maneuver.active {
            return;
        }
        let finished = Maneuver {
            active: false,
            ..self.maneuver
        };
        self.maneuver = Maneuver::default();
        if finished.heading_change_deg >= self.config.min_heading_deg {
            self.last_maneuver = finished;
            self.completed = self.completed.saturating_add(1);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn close_to(actual: f64, expected: f64, tolerance: f64) {
        assert!(
            (actual - expected).abs() <= tolerance,
            "expected {expected} +/- {tolerance}, got {actual}"
        );
    }

    /// A point on a circle that touches the origin from the north side.
    fn on_circle(radius_m: f64, angle_rad: f64) -> EastNorth {
        EastNorth {
            east_m: radius_m * angle_rad.sin(),
            north_m: radius_m * (1.0 - angle_rad.cos()),
        }
    }

    fn at(east_m: f64, north_m: f64) -> EastNorth {
        EastNorth { east_m, north_m }
    }

    #[test]
    fn a_straight_track_reports_the_straight_radius() {
        let mut radar = CornerRadar::new(CurvatureConfig::default());
        let straight_radius_m = radar.config().straight_radius_m;
        assert!(!radar.push(EastNorth::ZERO));
        assert!(!radar.push(at(50.0, 0.0)));
        assert!(radar.push(at(100.0, 0.0)));
        let sample = radar.sample();
        assert_eq!(sample.direction, TurnDirection::Straight);
        close_to(sample.radius_m, straight_radius_m, 1e-12);
        close_to(sample.heading_change_deg, 0.0, 1e-12);
        close_to(
            sample.speed_limit_ms,
            0.9 * (DEFAULT_MU_SAFE * GRAVITY * straight_radius_m).sqrt(),
            1e-9,
        );
    }

    #[test]
    fn a_right_angle_reads_the_menger_radius() {
        let mut radar = CornerRadar::new(CurvatureConfig::default());
        radar.push(EastNorth::ZERO);
        radar.push(at(50.0, 0.0));
        assert!(radar.push(at(50.0, 50.0)));
        let sample = radar.sample();
        close_to(sample.radius_m, 35.355_339_059, 1e-9);
        assert_eq!(sample.direction, TurnDirection::Left);
        close_to(sample.heading_change_deg, 90.0, 1e-9);
        close_to(sample.speed_limit_ms, 13.510_99, 1e-4);
    }

    #[test]
    fn the_mirrored_triple_turns_the_other_way() {
        let mut radar = CornerRadar::new(CurvatureConfig::default());
        radar.push(EastNorth::ZERO);
        radar.push(at(50.0, 0.0));
        assert!(radar.push(at(50.0, -50.0)));
        let sample = radar.sample();
        close_to(sample.radius_m, 35.355_339_059, 1e-9);
        assert_eq!(sample.direction, TurnDirection::Right);
        close_to(sample.heading_change_deg, -90.0, 1e-9);
    }

    #[test]
    fn legs_outside_the_guard_band_are_ignored() {
        let mut short = CornerRadar::new(CurvatureConfig::default());
        short.push(EastNorth::ZERO);
        short.push(at(50.0, 0.0));
        assert!(short.push(at(50.0, 50.0)));
        let before = short.sample();
        assert!(!short.push(at(50.5, 50.0)));
        assert_eq!(short.sample(), before);

        let mut long = CornerRadar::new(CurvatureConfig::default());
        long.push(EastNorth::ZERO);
        long.push(at(50.0, 0.0));
        assert!(long.push(at(50.0, 50.0)));
        let before = long.sample();
        assert!(!long.push(at(50.0, 400.0)));
        assert_eq!(long.sample(), before);
    }

    #[test]
    fn a_corner_opens_a_maneuver_and_straightening_closes_it() {
        let mut radar = CornerRadar::new(CurvatureConfig::default());
        radar.push(EastNorth::ZERO);
        radar.push(at(50.0, 0.0));
        radar.push(at(50.0, 50.0));
        assert!(radar.maneuver().active);
        assert_eq!(radar.maneuver().direction, TurnDirection::Left);
        close_to(radar.maneuver().apex_radius_m, 35.355_339_059, 1e-9);
        assert_eq!(radar.completed(), 0);

        assert!(radar.push(at(50.0, 100.0)));
        assert!(!radar.maneuver().active);
        assert_eq!(radar.completed(), 1);
        let last = radar.last_maneuver();
        assert_eq!(last.direction, TurnDirection::Left);
        close_to(last.apex_radius_m, 35.355_339_059, 1e-9);
        close_to(last.apex_speed_ms, 13.510_99, 1e-4);
        close_to(last.heading_change_deg, 90.0, 1e-9);

        radar.reset();
        assert_eq!(radar.completed(), 0);
        assert_eq!(radar.last_maneuver(), Maneuver::default());
        assert!(!radar.is_filled());
    }

    #[test]
    fn a_shallow_bend_is_not_worth_announcing() {
        let mut radar = CornerRadar::new(CurvatureConfig::default());
        radar.push(EastNorth::ZERO);
        radar.push(at(15.0, 0.0));
        assert!(radar.push(at(30.0, 0.59)));
        let sample = radar.sample();
        assert_eq!(sample.direction, TurnDirection::Left);
        assert!(
            (380.0..=383.0).contains(&sample.radius_m),
            "expected a ~381 m radius, got {}",
            sample.radius_m
        );
        assert!(radar.maneuver().active);

        assert!(radar.push(at(45.0, 1.18)));
        assert!(!radar.maneuver().active);
        assert_eq!(radar.completed(), 0);
        assert!(!radar.last_maneuver().active);
    }

    #[test]
    fn the_recommended_speed_follows_the_square_root_of_the_radius() {
        let mut wide = CornerRadar::new(CurvatureConfig::default());
        wide.push(on_circle(100.0, 0.0));
        wide.push(on_circle(100.0, 0.3));
        assert!(wide.push(on_circle(100.0, 0.6)));

        let mut tight = CornerRadar::new(CurvatureConfig::default());
        tight.push(on_circle(25.0, 0.0));
        tight.push(on_circle(25.0, 0.3));
        assert!(tight.push(on_circle(25.0, 0.6)));

        close_to(wide.sample().radius_m, 100.0, 1e-9);
        close_to(tight.sample().radius_m, 25.0, 1e-9);
        close_to(wide.sample().speed_limit_ms, 22.7227, 1e-4);
        close_to(
            tight.sample().speed_limit_ms / wide.sample().speed_limit_ms,
            0.5,
            1e-12,
        );
    }

    #[test]
    fn a_disabled_radar_and_a_bad_fix_never_produce_a_sample() {
        let disabled_config = CurvatureConfig {
            enabled: false,
            ..CurvatureConfig::default()
        };
        let mut disabled = CornerRadar::new(disabled_config);
        assert!(!disabled.push(EastNorth::ZERO));
        assert!(!disabled.push(at(50.0, 0.0)));
        assert!(!disabled.push(at(50.0, 50.0)));
        assert!(!disabled.is_filled());
        assert_eq!(disabled.sample().direction, TurnDirection::Straight);

        let mut radar = CornerRadar::new(CurvatureConfig::default());
        radar.push(EastNorth::ZERO);
        radar.push(at(50.0, 0.0));
        assert!(!radar.push(at(f64::NAN, 50.0)));
        assert!(!radar.push(at(50.0, f64::INFINITY)));
        assert!(!radar.is_filled());
        assert!(radar.push(at(50.0, 50.0)));
        assert!(radar.is_filled());
        close_to(radar.sample().radius_m, 35.355_339_059, 1e-9);
    }

    #[test]
    fn hostile_config_is_clamped_in_dependency_order() {
        let config = CurvatureConfig {
            enabled: true,
            mu_safe: f64::NAN,
            gravity: -5.0,
            min_leg_m: 0.0,
            max_leg_m: 0.0,
            straight_radius_m: 1.0,
            min_radius_m: 9000.0,
            min_heading_deg: f64::INFINITY,
            safety_margin: 4.0,
        }
        .sanitized();
        close_to(config.mu_safe, DEFAULT_MU_SAFE, 1e-12);
        close_to(config.gravity, 1.0, 1e-12);
        close_to(config.min_leg_m, 0.10, 1e-12);
        close_to(config.max_leg_m, 0.20, 1e-12);
        close_to(config.straight_radius_m, 10.0, 1e-12);
        close_to(config.min_radius_m, 10.0, 1e-12);
        close_to(config.min_heading_deg, 3.0, 1e-12);
        close_to(config.safety_margin, 1.0, 1e-12);

        let mut radar = CornerRadar::new(CurvatureConfig::default());
        radar.set_config(CurvatureConfig {
            straight_radius_m: 1000.0,
            ..CurvatureConfig::default()
        });
        close_to(radar.config().straight_radius_m, 1000.0, 1e-12);
        close_to(radar.sample().radius_m, 1000.0, 1e-12);
    }
}
