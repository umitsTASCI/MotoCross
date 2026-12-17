//! Automatic mount alignment from three seconds of standing still.
//!
//! ```text
//!   up    = mean(a / |a|) over `window_sec` of accepted samples
//!   roll  = atan2(up.x, up.z)        pitch = asin(clamp(-up.y, -1, 1))
//!   level frame rows (x, up x x, up)  bike frame rows (f, up x f, up)
//!   tests invert it: up = (sin r cos p, -sin p, cos r cos p)
//! ```
//!
//! Stage one turns gravity, seen while the bike stands still, into a yaw-free
//! `R_{pitch,roll}`; stage two takes the first straight acceleration as the
//! horizontal axis gravity cannot give. A turn is rejected, never averaged, and
//! one sample that is not straight throws the forward window away. Each sample is
//! compared with the running mean, so a phone rolled while "standing" restarts
//! the three seconds instead of locking a tilted up axis. Both stages freeze
//! once done.

use crate::ekf::GRAVITY_MPS2;
use crate::math3::{Mat3d, Vec3d};

/// Accepted steps, mirroring the EKF's own `safe_dt` window.
const MIN_DT_SEC: f64 = 0.0005;
const MAX_DT_SEC: f64 = 0.020;
/// Normalisation floor, the same zero guard `Vec3d::normalized` uses.
const EPS: f64 = 1e-9;
/// Samples the running-mean guard needs before it can reject anything.
const DRIFT_GUARD_SAMPLES: u32 = 8;

/// Tuning for [`AutoAlignCalibrator`]. [`AutoAlignConfig::default`] is the
/// shipped setup and `sanitized` is the only supported way to build a variant.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct AutoAlignConfig {
    pub window_sec: f64,
    pub static_gyro_rads: f64,
    pub static_accel_tolerance: f64,
    pub static_speed_ms: f64,
    pub gravity_mps2: f64,
    pub drift_tolerance_rad: f64,
    pub straight_speed_ms: f64,
    pub straight_yaw_rads: f64,
    pub accel_threshold_ms2: f64,
    pub forward_window_samples: u32,
}

impl Default for AutoAlignConfig {
    fn default() -> Self {
        Self {
            window_sec: 3.0,
            static_gyro_rads: 0.12,
            static_accel_tolerance: 0.6,
            static_speed_ms: 0.6,
            gravity_mps2: GRAVITY_MPS2,
            drift_tolerance_rad: 0.05,
            straight_speed_ms: 3.0,
            straight_yaw_rads: 0.35,
            accel_threshold_ms2: 1.2,
            forward_window_samples: 120,
        }
    }
}

impl AutoAlignConfig {
    /// Replaces non-finite fields with the default and clamps the rest, so a
    /// settings struct rebuilt from a file can never stall the state machine.
    pub fn sanitized(mut self) -> Self {
        let d = Self::default();
        self.window_sec = finite_or(self.window_sec, d.window_sec).clamp(0.5, 30.0);
        self.static_gyro_rads =
            finite_or(self.static_gyro_rads, d.static_gyro_rads).clamp(0.01, 1.0);
        self.static_accel_tolerance =
            finite_or(self.static_accel_tolerance, d.static_accel_tolerance).clamp(0.1, 2.0);
        self.static_speed_ms = finite_or(self.static_speed_ms, d.static_speed_ms).clamp(0.0, 5.0);
        self.gravity_mps2 = finite_or(self.gravity_mps2, d.gravity_mps2).clamp(9.0, 11.0);
        self.drift_tolerance_rad =
            finite_or(self.drift_tolerance_rad, d.drift_tolerance_rad).clamp(0.005, 0.35);
        self.straight_speed_ms =
            finite_or(self.straight_speed_ms, d.straight_speed_ms).clamp(1.0, 40.0);
        self.straight_yaw_rads =
            finite_or(self.straight_yaw_rads, d.straight_yaw_rads).clamp(0.05, 2.0);
        self.accel_threshold_ms2 =
            finite_or(self.accel_threshold_ms2, d.accel_threshold_ms2).clamp(0.2, 10.0);
        self.forward_window_samples = self.forward_window_samples.clamp(8, 1_600);
        self
    }
}

fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

/// Which of the two axes [`AutoAlignCalibrator`] already knows.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AlignState {
    /// Still collecting the three seconds of standing still.
    Collecting,
    /// `R_{pitch,roll}` is known; the forward axis is not.
    Gravity,
    /// Up and forward are both known; nothing changes any more.
    Locked,
}

/// Two-stage auto alignment: gravity for the level frame, the first straight
/// acceleration for the bike's forward axis. `level_frame` row 2 is the up
/// axis and, once locked, row 0 of `rotation_phone_to_bike` is forward.
#[derive(Debug, Clone, Copy)]
pub struct AutoAlignCalibrator {
    config: AutoAlignConfig,
    state: AlignState,
    gravity_sum: Vec3d,
    window_sec: f64,
    static_samples: u32,
    up: Vec3d,
    forward_sum: Vec3d,
    forward_samples: u32,
    forward: Vec3d,
    pitch_deg: f64,
    roll_deg: f64,
}

impl Default for AutoAlignCalibrator {
    fn default() -> Self {
        Self::new(AutoAlignConfig::default())
    }
}

impl AutoAlignCalibrator {
    pub fn new(config: AutoAlignConfig) -> Self {
        Self {
            config: config.sanitized(),
            state: AlignState::Collecting,
            gravity_sum: Vec3d::ZERO,
            window_sec: 0.0,
            static_samples: 0,
            up: Vec3d::ZERO,
            forward_sum: Vec3d::ZERO,
            forward_samples: 0,
            forward: Vec3d::ZERO,
            pitch_deg: 0.0,
            roll_deg: 0.0,
        }
    }

    /// Re-arms both stages: call after the phone was moved on its mount.
    pub fn reset(&mut self) {
        let config = self.config;
        *self = Self::new(config);
    }

    pub fn state(&self) -> AlignState {
        self.state
    }

    /// Phone pitch in degrees, positive nose up, once the up axis is known.
    pub fn pitch_deg(&self) -> f64 {
        self.pitch_deg
    }

    /// Phone roll in degrees, positive right side down.
    pub fn roll_deg(&self) -> f64 {
        self.roll_deg
    }

    /// Yaw-free level frame: maps the phone into a frame whose `z` is up.
    /// Identity until the up axis is known.
    pub fn level_frame(&self) -> Mat3d {
        if self.up == Vec3d::ZERO {
            Mat3d::identity()
        } else {
            level_frame_for(self.up)
        }
    }

    /// Full mount rotation. Equals [`Self::level_frame`] until the lock and
    /// only then gains the bike's heading around `up`.
    pub fn rotation_phone_to_bike(&self) -> Mat3d {
        if self.state == AlignState::Locked {
            bike_frame_for(self.forward, self.up)
        } else {
            self.level_frame()
        }
    }

    /// One IMU sample plus the speed estimate; `dt_sec` is the loop step.
    pub fn push(&mut self, accel_phone: Vec3d, gyro_phone: Vec3d, speed_ms: f64, dt_sec: f64) {
        if !dt_sec.is_finite() || self.state == AlignState::Locked {
            return;
        }
        let dt = dt_sec.clamp(MIN_DT_SEC, MAX_DT_SEC);
        match self.state {
            AlignState::Collecting => self.collect_gravity(accel_phone, gyro_phone, speed_ms, dt),
            AlignState::Gravity => self.collect_forward(accel_phone, gyro_phone, speed_ms),
            AlignState::Locked => {}
        }
    }

    fn collect_gravity(&mut self, accel: Vec3d, gyro: Vec3d, speed_ms: f64, dt: f64) {
        let magnitude = accel.norm();
        let standing_still = gyro.norm() <= self.config.static_gyro_rads
            && (magnitude - self.config.gravity_mps2).abs() <= self.config.static_accel_tolerance
            && speed_ms.is_finite()
            && speed_ms.abs() <= self.config.static_speed_ms;
        if !standing_still {
            return;
        }
        let direction = accel.normalized(EPS);
        if direction == Vec3d::ZERO {
            return;
        }
        if self.static_samples >= DRIFT_GUARD_SAMPLES {
            let running = self.gravity_sum.normalized(EPS);
            if direction.dot(running) < self.config.drift_tolerance_rad.cos() {
                self.gravity_sum = direction;
                self.window_sec = dt;
                self.static_samples = 1;
                return;
            }
        }
        self.gravity_sum += direction;
        self.window_sec += dt;
        self.static_samples += 1;
        if self.window_sec >= self.config.window_sec {
            self.finish_gravity();
        }
    }

    fn finish_gravity(&mut self) {
        let up = self.gravity_sum.normalized(EPS);
        if up == Vec3d::ZERO {
            self.gravity_sum = Vec3d::ZERO;
            self.window_sec = 0.0;
            self.static_samples = 0;
            return;
        }
        self.up = up;
        self.roll_deg = up.x.atan2(up.z).to_degrees();
        self.pitch_deg = (-up.y).clamp(-1.0, 1.0).asin().to_degrees();
        self.forward_sum = Vec3d::ZERO;
        self.forward_samples = 0;
        self.state = AlignState::Gravity;
    }

    fn collect_forward(&mut self, accel: Vec3d, gyro: Vec3d, speed_ms: f64) {
        let yaw_rate = gyro.dot(self.up);
        let horizontal = accel - self.up.scaled(accel.dot(self.up));
        let straight = yaw_rate.is_finite()
            && yaw_rate.abs() <= self.config.straight_yaw_rads
            && speed_ms.is_finite()
            && speed_ms >= self.config.straight_speed_ms
            && horizontal.norm() >= self.config.accel_threshold_ms2;
        if !straight {
            self.forward_sum = Vec3d::ZERO;
            self.forward_samples = 0;
            return;
        }
        self.forward_sum += horizontal;
        self.forward_samples += 1;
        if self.forward_samples >= self.config.forward_window_samples {
            self.finish_forward();
        }
    }

    fn finish_forward(&mut self) {
        let forward = self.forward_sum.normalized(EPS);
        if forward == Vec3d::ZERO {
            self.forward_sum = Vec3d::ZERO;
            self.forward_samples = 0;
            return;
        }
        self.forward = forward;
        self.state = AlignState::Locked;
    }
}

/// Level frame for a known up axis: `z = up`, `x` the phone's own x projected
/// into the level plane, `y = up x x`.
fn level_frame_for(up: Vec3d) -> Mat3d {
    let x = projected_phone_x(up);
    if x == Vec3d::ZERO {
        return Mat3d::identity();
    }
    Mat3d::from_rows(x, up.cross(x).normalized(EPS), up)
}

/// The phone's x axis without its `up` component, falling back to y then z so
/// a phone lying on its side still yields a frame.
fn projected_phone_x(up: Vec3d) -> Vec3d {
    for candidate in [
        Vec3d::new(1.0, 0.0, 0.0),
        Vec3d::new(0.0, 1.0, 0.0),
        Vec3d::new(0.0, 0.0, 1.0),
    ] {
        let axis = (candidate - up.scaled(up.dot(candidate))).normalized(EPS);
        if axis != Vec3d::ZERO {
            return axis;
        }
    }
    Vec3d::ZERO
}

/// Mount frame from a forward axis and an up axis; `x` is `forward` projected
/// into the level plane, `y = up x x`.
fn bike_frame_for(forward: Vec3d, up: Vec3d) -> Mat3d {
    let x = (forward - up.scaled(up.dot(forward))).normalized(EPS);
    if x == Vec3d::ZERO {
        return level_frame_for(up);
    }
    Mat3d::from_rows(x, up.cross(x).normalized(EPS), up)
}

#[cfg(test)]
mod tests {
    use super::*;

    const DT: f64 = 0.0025;
    const G: f64 = 9.806_65;

    fn up_from(roll_deg: f64, pitch_deg: f64) -> Vec3d {
        let (r, p) = (roll_deg.to_radians(), pitch_deg.to_radians());
        Vec3d::new(r.sin() * p.cos(), -p.sin(), r.cos() * p.cos())
    }

    fn feed(cal: &mut AutoAlignCalibrator, up: Vec3d, samples: usize) {
        for _ in 0..samples {
            cal.push(up.scaled(G), Vec3d::ZERO, 0.0, DT);
        }
    }

    fn calibrated() -> AutoAlignCalibrator {
        let mut cal = AutoAlignCalibrator::default();
        feed(&mut cal, Vec3d::new(0.0, 0.0, 1.0), 1_240);
        cal
    }

    fn assert_orthonormal(frame: Mat3d) {
        let rows = frame.m.map(|r| Vec3d::new(r[0], r[1], r[2]));
        for (i, a) in rows.iter().enumerate() {
            assert!((a.norm() - 1.0).abs() < 1e-9);
            for b in &rows[i + 1..] {
                assert!(a.dot(*b).abs() < 1e-9);
            }
        }
    }

    #[test]
    fn the_gravity_window_recovers_the_angles_it_was_fed() {
        let level = calibrated();
        assert_eq!(level.state(), AlignState::Gravity);
        assert!(level.pitch_deg().abs() < 1e-9);
        assert!(level.roll_deg().abs() < 1e-9);
        assert!(level.level_frame().multiply_vec(level.up).z > 0.999_999);

        let mut tilted = AutoAlignCalibrator::default();
        let up = up_from(12.0, -8.0);
        feed(&mut tilted, up, 1_240);
        assert!((11.99..=12.01).contains(&tilted.roll_deg()));
        assert!((-8.01..=-7.99).contains(&tilted.pitch_deg()));
        let mapped = tilted.level_frame().multiply_vec(up);
        assert!(mapped.x.abs() < 1e-9);
        assert!(mapped.y.abs() < 1e-9);
        assert!(mapped.z > 0.999_999);
        assert_orthonormal(tilted.level_frame());

        let broken = AutoAlignConfig {
            window_sec: f64::NAN,
            static_gyro_rads: -1.0,
            ..Default::default()
        }
        .sanitized();
        assert_eq!(broken.window_sec.to_bits(), 3.0_f64.to_bits());
        assert!((0.01..=1.0).contains(&broken.static_gyro_rads));
    }

    #[test]
    fn only_time_spent_standing_still_counts_towards_the_window() {
        let mut cal = AutoAlignCalibrator::default();
        let up = Vec3d::new(0.0, 0.0, 1.0);
        for i in 0..2_000 {
            let tilt = ((i % 2) as f64) * 20.0;
            cal.push(up_from(0.0, tilt).scaled(G), Vec3d::ZERO, 0.0, DT);
        }
        assert_eq!(cal.state(), AlignState::Collecting);
        assert!(cal.window_sec < 0.05);
        assert_eq!(cal.up, Vec3d::ZERO);

        feed(&mut cal, up, 400);
        assert!((0.995..=1.01).contains(&cal.window_sec));
        for _ in 0..200 {
            cal.push(Vec3d::new(3.0, 0.0, G), Vec3d::new(0.0, 1.2, 0.0), 9.0, DT);
        }
        assert!((0.995..=1.01).contains(&cal.window_sec));
        feed(&mut cal, up, 820);
        assert_eq!(cal.state(), AlignState::Gravity);
        assert!(cal.window_sec >= 3.0);
    }

    #[test]
    fn the_first_straight_acceleration_locks_the_frame_for_good() {
        let mut cal = calibrated();
        for _ in 0..120 {
            cal.push(Vec3d::new(2.0, 0.0, G), Vec3d::ZERO, 5.0, DT);
        }
        assert_eq!(cal.state(), AlignState::Locked);
        assert!((-1e-9..=1e-9).contains(&(cal.forward.x - 1.0)));
        assert!(cal.forward.y.abs() < 1e-12);
        let frame = cal.rotation_phone_to_bike();
        let mapped = frame.multiply_vec(Vec3d::new(2.0, 0.0, G));
        assert!((-1e-9..=1e-9).contains(&(mapped.x - 2.0)));
        assert!(mapped.y.abs() < 1e-9);
        assert!((-1e-9..=1e-9).contains(&(mapped.z - G)));
        assert_orthonormal(frame);

        let pitch = cal.pitch_deg();
        let noise = Vec3d::new(-3.0, 4.0, G);
        let spin = Vec3d::new(1.0, 1.0, 1.0);
        for _ in 0..400 {
            cal.push(noise, spin, 12.0, DT);
        }
        assert_eq!(cal.state(), AlignState::Locked);
        assert_eq!(cal.pitch_deg().to_bits(), pitch.to_bits());
        cal.reset();
        assert_eq!(cal.state(), AlignState::Collecting);
        assert_eq!(cal.window_sec.to_bits(), 0.0_f64.to_bits());
        assert_eq!(cal.level_frame(), Mat3d::identity());
    }

    #[test]
    fn a_turn_and_a_cruise_never_lock_the_forward_axis() {
        let mut cal = calibrated();
        for i in 0..600 {
            let angle = (i as f64) * 0.004;
            let accel = Vec3d::new(2.0 * angle.cos(), 2.0 * angle.sin(), G);
            cal.push(accel, Vec3d::new(0.0, 0.0, 0.9), 8.0, DT);
        }
        assert_eq!(cal.state(), AlignState::Gravity);
        for _ in 0..600 {
            cal.push(Vec3d::new(0.0, 0.0, G), Vec3d::ZERO, 8.0, DT);
        }
        assert_eq!(cal.state(), AlignState::Gravity);
        assert_eq!(cal.rotation_phone_to_bike(), cal.level_frame());
    }
}
