//! Centripetal-compensated lean angle, the two peak latches and the traction circle.
//!
//! ```text
//!   lean_rate        = gyro.x                                (right lean positive)
//!   lean_accel       = atan2(accel.y, max(accel.z, 1.0))      where gravity sits
//!   yaw_rate         = gyro.z*cos(lean) + gyro.y*sin(lean)     vertical projection, as in the EKF
//!   lean_centripetal = atan(-speed * yaw_rate / g)            steady-state bank of the corner
//!   lean_observed    = lean_accel + lean_centripetal
//!   lean             = (1-k)*(lean + lean_rate*dt) + k*lean_observed
//!
//!   f_right          = accel.z*sin(lean) - accel.y*cos(lean)  specific force along world right
//!   traction circle  = (long_accel/g, f_right/g), |.| / grip_limit_g
//! ```
//!
//! A leaning bike keeps gravity on its own up axis, so in a coordinated corner
//! the lateral accelerometer reads **zero** and the body-frame tilt angle is
//! blind to the bank. The `v*omega` term puts that bank back: it has the same
//! `theta_kinematic` shape the EKF blends inside `predict_400hz`, promoted here
//! to a first-class channel together with the peak latches and the G-G circle.
//! The accelerometer keeps the residual, so a slide the yaw-rate model does not
//! explain still moves `lean_observed` and shows up in the circle.
//!
//! Frame: `x` forward, `y` left, `z` up (the C4 mount convention, `up x forward`).
//! Lean is positive to the right and a positive `gyro.x` rolls right, so
//! `peak_left_deg` collects the negative half and `peak_right_deg` the positive
//! one, both as magnitudes. Wheelie stays in [`crate::wheelie`]; this module owns
//! the opposite sign, a stoppie being nose-down pitch under forward braking.
//!
//! `enabled` defaults to `false` and `push` then returns a zero frame without
//! touching a single field, so a caller can wire the meter in ahead of the FFI
//! surface before anyone decides to read it. Nothing here allocates, blocks or
//! reads the clock.

use crate::ekf::GRAVITY_MPS2;
use crate::math3::Vec3d;

const RAD_TO_DEG: f64 = 180.0 / std::f64::consts::PI;
const DEG_TO_RAD: f64 = std::f64::consts::PI / 180.0;
/// A motorcycle cannot stay on two wheels past this; the clamp only stops a
/// pathological input from parking the filter on the wrong side of vertical.
const MAX_LEAN_LIMIT_DEG: f64 = 80.0;
/// dt of the 400 Hz loop, used only when the caller hands us a non-finite dt.
const NOMINAL_DT: f64 = 0.0025;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct LeanConfig {
    pub enabled: bool,
    /// Weight of the observation per sample, not per second.
    pub complementary_gain: f64,
    /// Below this the `v*omega` term is noise, so only gravity is trusted.
    pub min_lean_speed_ms: f64,
    pub stoppie_enter_deg: f64,
    pub stoppie_exit_deg: f64,
    pub stoppie_min_speed_ms: f64,
    /// Forward deceleration the brakes must produce before a stoppie counts.
    pub stoppie_min_decel_ms2: f64,
    /// Assumed grip, the normaliser of `traction_ratio`.
    pub grip_limit_g: f64,
    pub max_lean_deg: f64,
}

impl Default for LeanConfig {
    fn default() -> Self {
        Self {
            enabled: false,
            complementary_gain: 0.02,
            min_lean_speed_ms: 1.5,
            stoppie_enter_deg: 8.0,
            stoppie_exit_deg: 6.0,
            stoppie_min_speed_ms: 1.8,
            stoppie_min_decel_ms2: 2.5,
            grip_limit_g: 1.0,
            max_lean_deg: 65.0,
        }
    }
}

impl LeanConfig {
    pub fn sanitized(mut self) -> Self {
        let defaults = Self::default();
        let finite = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };
        self.complementary_gain =
            finite(self.complementary_gain, defaults.complementary_gain).clamp(0.001, 0.2);
        self.min_lean_speed_ms =
            finite(self.min_lean_speed_ms, defaults.min_lean_speed_ms).clamp(0.5, 10.0);
        self.stoppie_enter_deg =
            finite(self.stoppie_enter_deg, defaults.stoppie_enter_deg).clamp(3.0, 30.0);
        self.stoppie_exit_deg = finite(self.stoppie_exit_deg, defaults.stoppie_exit_deg)
            .clamp(1.0, self.stoppie_enter_deg - 0.2);
        self.stoppie_min_speed_ms =
            finite(self.stoppie_min_speed_ms, defaults.stoppie_min_speed_ms).clamp(0.5, 10.0);
        self.stoppie_min_decel_ms2 =
            finite(self.stoppie_min_decel_ms2, defaults.stoppie_min_decel_ms2).clamp(0.5, 9.0);
        self.grip_limit_g = finite(self.grip_limit_g, defaults.grip_limit_g).clamp(0.5, 2.0);
        self.max_lean_deg =
            finite(self.max_lean_deg, defaults.max_lean_deg).clamp(20.0, MAX_LEAN_LIMIT_DEG);
        self
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct LeanFrame {
    /// Right-positive, centripetal-compensated.
    pub lean_deg: f64,
    pub lean_rate_dps: f64,
    /// Latched magnitudes, so both stay positive whichever way the bike fell.
    pub peak_left_deg: f64,
    pub peak_right_deg: f64,
    /// `-speed * yaw_rate`, the lateral acceleration the corner model expects.
    pub centripetal_ms2: f64,
    pub stoppie_active: bool,
    /// Peak of the current or the last event; `max_stoppie_deg` is the record.
    pub stoppie_deg: f64,
    pub stoppie_duration_sec: f64,
    pub max_stoppie_deg: f64,
    pub longest_stoppie_sec: f64,
    pub g_long: f64,
    pub g_lat: f64,
    pub g_total: f64,
    /// `g_total / grip_limit_g`, clamped to the 2 g the circle can draw.
    pub traction_ratio: f64,
}

#[derive(Debug, Clone)]
pub struct LeanGForce {
    pub config: LeanConfig,
    lean_rad: f64,
    lean_rate_dps: f64,
    peak_left_deg: f64,
    peak_right_deg: f64,
    centripetal_ms2: f64,
    g_long: f64,
    g_lat: f64,
    g_total: f64,
    traction_ratio: f64,
    stoppie_active: bool,
    stoppie_deg: f64,
    stoppie_duration_sec: f64,
    max_stoppie_deg: f64,
    longest_stoppie_sec: f64,
}

impl Default for LeanGForce {
    fn default() -> Self {
        Self::new(LeanConfig::default())
    }
}

impl LeanGForce {
    pub fn new(config: LeanConfig) -> Self {
        Self {
            config: config.sanitized(),
            lean_rad: 0.0,
            lean_rate_dps: 0.0,
            peak_left_deg: 0.0,
            peak_right_deg: 0.0,
            centripetal_ms2: 0.0,
            g_long: 0.0,
            g_lat: 0.0,
            g_total: 0.0,
            traction_ratio: 0.0,
            stoppie_active: false,
            stoppie_deg: 0.0,
            stoppie_duration_sec: 0.0,
            max_stoppie_deg: 0.0,
            longest_stoppie_sec: 0.0,
        }
    }

    /// Turning the meter off ends a running stoppie; the peaks stay until
    /// [`Self::reset_peaks`], exactly like the wheelie records.
    pub fn set_config(&mut self, config: LeanConfig) {
        self.config = config.sanitized();
        if !self.config.enabled {
            self.stoppie_active = false;
            self.stoppie_deg = 0.0;
            self.stoppie_duration_sec = 0.0;
        }
    }

    pub fn reset_peaks(&mut self) {
        self.peak_left_deg = 0.0;
        self.peak_right_deg = 0.0;
    }

    pub fn frame(&self) -> LeanFrame {
        if !self.config.enabled {
            return LeanFrame::default();
        }
        LeanFrame {
            lean_deg: self.lean_rad * RAD_TO_DEG,
            lean_rate_dps: self.lean_rate_dps,
            peak_left_deg: self.peak_left_deg,
            peak_right_deg: self.peak_right_deg,
            centripetal_ms2: self.centripetal_ms2,
            stoppie_active: self.stoppie_active,
            stoppie_deg: self.stoppie_deg,
            stoppie_duration_sec: self.stoppie_duration_sec,
            max_stoppie_deg: self.max_stoppie_deg,
            longest_stoppie_sec: self.longest_stoppie_sec,
            g_long: self.g_long,
            g_lat: self.g_lat,
            g_total: self.g_total,
            traction_ratio: self.traction_ratio,
        }
    }

    pub fn push(
        &mut self,
        dt: f64,
        accel_bike: Vec3d,
        gyro_bike: Vec3d,
        speed_ms: f64,
        pitch_rad: f64,
        long_accel_ms2: f64,
    ) -> LeanFrame {
        if !self.config.enabled {
            return LeanFrame::default();
        }

        let dt = if dt.is_finite() {
            dt.clamp(0.001, 0.050)
        } else {
            NOMINAL_DT
        };
        let speed = if speed_ms.is_finite() {
            speed_ms.max(0.0)
        } else {
            0.0
        };
        let ay = finite_or(accel_bike.y, 0.0);
        let az = finite_or(accel_bike.z, 0.0);
        let wx = finite_or(gyro_bike.x, 0.0);
        let wy = finite_or(gyro_bike.y, 0.0);
        let wz = finite_or(gyro_bike.z, 0.0);

        // Gyro prediction: a positive roll rate leans right.
        let predicted = self.lean_rad + wx * dt;

        // Where gravity sits in the bike frame. `max(1.0)` keeps an inverted or
        // unloaded accelerometer from turning the atan2 into a pole.
        let lean_accel = ay.atan2(az.max(1.0));

        // Vertical yaw rate, the projection the EKF already uses for its
        // kinematic lean.
        let yaw_rate = wz * predicted.cos() + wy * predicted.sin();
        let centripetal_ms2 = -speed * yaw_rate;
        let lean_centripetal = if speed >= self.config.min_lean_speed_ms {
            (centripetal_ms2 / GRAVITY_MPS2).atan()
        } else {
            0.0
        };

        let observation = lean_accel + lean_centripetal;
        let gain = self.config.complementary_gain;
        let blended = (1.0 - gain) * predicted + gain * observation;
        let limit = self.config.max_lean_deg * DEG_TO_RAD;
        self.lean_rad = if blended.is_finite() {
            blended.clamp(-limit, limit)
        } else {
            0.0
        };

        let lean_deg = self.lean_rad * RAD_TO_DEG;
        if lean_deg < 0.0 {
            self.peak_left_deg = self.peak_left_deg.max(-lean_deg);
        } else {
            self.peak_right_deg = self.peak_right_deg.max(lean_deg);
        }

        let pitch_deg = if pitch_rad.is_finite() {
            pitch_rad * RAD_TO_DEG
        } else {
            0.0
        };
        let long_accel = finite_or(long_accel_ms2, 0.0);
        self.update_stoppie(dt, speed, pitch_deg, long_accel);

        // Rotate the measured specific force into the world horizontal plane so
        // the circle keeps the cornering load a banked accelerometer hides.
        let f_right = az * self.lean_rad.sin() - ay * self.lean_rad.cos();
        let g_long = long_accel / GRAVITY_MPS2;
        let g_lat = f_right / GRAVITY_MPS2;
        let g_total = (g_long * g_long + g_lat * g_lat).sqrt();
        let traction_ratio = (g_total / self.config.grip_limit_g).clamp(0.0, 2.0);

        self.lean_rate_dps = wx * RAD_TO_DEG;
        self.centripetal_ms2 = centripetal_ms2;
        self.g_long = g_long;
        self.g_lat = g_lat;
        self.g_total = g_total;
        self.traction_ratio = traction_ratio;

        LeanFrame {
            lean_deg,
            lean_rate_dps: self.lean_rate_dps,
            peak_left_deg: self.peak_left_deg,
            peak_right_deg: self.peak_right_deg,
            centripetal_ms2: self.centripetal_ms2,
            stoppie_active: self.stoppie_active,
            stoppie_deg: self.stoppie_deg,
            stoppie_duration_sec: self.stoppie_duration_sec,
            max_stoppie_deg: self.max_stoppie_deg,
            longest_stoppie_sec: self.longest_stoppie_sec,
            g_long,
            g_lat,
            g_total,
            traction_ratio,
        }
    }

    fn update_stoppie(&mut self, dt: f64, speed: f64, pitch_deg: f64, long_accel: f64) {
        let nose_down_deg = (-pitch_deg).max(0.0);
        let braking = speed >= self.config.stoppie_min_speed_ms
            && long_accel <= -self.config.stoppie_min_decel_ms2;

        if !self.stoppie_active {
            if braking && nose_down_deg >= self.config.stoppie_enter_deg {
                self.stoppie_active = true;
                self.stoppie_duration_sec = dt;
                self.stoppie_deg = nose_down_deg;
                self.max_stoppie_deg = self.max_stoppie_deg.max(nose_down_deg);
                self.longest_stoppie_sec = self.longest_stoppie_sec.max(dt);
            }
        } else if braking && nose_down_deg >= self.config.stoppie_exit_deg {
            self.stoppie_duration_sec += dt;
            self.stoppie_deg = self.stoppie_deg.max(nose_down_deg);
            self.max_stoppie_deg = self.max_stoppie_deg.max(nose_down_deg);
            self.longest_stoppie_sec = self.longest_stoppie_sec.max(self.stoppie_duration_sec);
        } else {
            self.stoppie_active = false;
        }
    }
}

fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn enabled() -> LeanGForce {
        LeanGForce::new(LeanConfig {
            enabled: true,
            ..Default::default()
        })
    }

    /// Specific force of a coordinated corner: the lateral channel reads zero
    /// because gravity and the centripetal pull cancel, which is exactly why
    /// the accelerometer alone cannot see the bank.
    fn coordinated(speed_ms: f64, yaw_rate: f64, lean_rad: f64) -> Vec3d {
        let lateral = -speed_ms * yaw_rate;
        let f_y = GRAVITY_MPS2 * lean_rad.sin() - lateral * lean_rad.cos();
        let f_z = GRAVITY_MPS2 * lean_rad.cos() + lateral * lean_rad.sin();
        Vec3d::new(0.0, f_y, f_z)
    }

    #[test]
    fn the_centripetal_term_finds_the_bank_the_accelerometer_cannot_see() {
        let speed = 30.0;
        let yaw_rate = -0.15;
        let accel = coordinated(speed, yaw_rate, 0.43);
        let gyro = Vec3d::new(0.0, 0.0, yaw_rate);

        let mut moving = enabled();
        let mut frame = moving.frame();
        for _ in 0..1600 {
            frame = moving.push(0.0025, accel, gyro, speed, 0.0, 0.0);
        }
        assert!(
            (22.0..=26.0).contains(&frame.lean_deg),
            "a right-hand corner must read a right bank, got {}",
            frame.lean_deg
        );
        assert!(frame.peak_right_deg >= frame.lean_deg);

        let mut stopped = enabled();
        let mut frame = stopped.frame();
        for _ in 0..1600 {
            frame = stopped.push(0.0025, accel, gyro, 0.0, 0.0, 0.0);
        }
        assert!(
            frame.lean_deg.abs() < 1.0,
            "the same accelerometer reading is no bank at rest, got {}",
            frame.lean_deg
        );
    }

    #[test]
    fn a_stopped_bike_reads_its_lean_from_gravity() {
        let lean = 18.0_f64.to_radians();
        let accel = Vec3d::new(0.0, GRAVITY_MPS2 * lean.sin(), GRAVITY_MPS2 * lean.cos());
        let mut meter = enabled();
        let mut frame = meter.frame();
        for _ in 0..1600 {
            frame = meter.push(0.0025, accel, Vec3d::ZERO, 0.0, 0.0, 0.0);
        }
        assert!(
            (17.4..=18.6).contains(&frame.lean_deg),
            "gravity alone must give the lean back, got {}",
            frame.lean_deg
        );
        assert!(frame.peak_right_deg > 17.0);
        assert!(frame.peak_left_deg < 1.0);
    }

    #[test]
    fn peaks_latch_per_side_and_reset_together() {
        let mut meter = enabled();
        let right = coordinated(30.0, -0.15, 0.43);
        let mut frame = meter.frame();
        for _ in 0..1600 {
            frame = meter.push(0.0025, right, Vec3d::new(0.0, 0.0, -0.15), 30.0, 0.0, 0.0);
        }
        assert!(frame.peak_right_deg > 20.0, "got {}", frame.peak_right_deg);
        assert!(frame.peak_left_deg < 1.0);

        let left = coordinated(30.0, 0.15, -0.43);
        let mut frame = meter.frame();
        for _ in 0..2400 {
            frame = meter.push(0.0025, left, Vec3d::new(0.0, 0.0, 0.15), 30.0, 0.0, 0.0);
        }
        assert!(frame.peak_left_deg > 20.0, "got {}", frame.peak_left_deg);
        assert!(
            frame.peak_right_deg > 20.0,
            "the right peak must survive the left corner"
        );

        meter.reset_peaks();
        let frame = meter.frame();
        assert!(frame.peak_left_deg < 1e-9);
        assert!(frame.peak_right_deg < 1e-9);
        assert!(
            frame.lean_deg < -20.0,
            "clearing the latches must not clear the filter"
        );
    }

    #[test]
    fn a_stoppie_needs_braking_and_speed() {
        let flat = Vec3d::new(0.0, 0.0, GRAVITY_MPS2);
        let mut meter = enabled();
        let frame = meter.push(
            0.0025,
            flat,
            Vec3d::ZERO,
            20.0,
            -12.0_f64.to_radians(),
            -4.0,
        );
        assert!(frame.stoppie_active, "nose-down under 4 m/s2 is a stoppie");
        assert!((11.5..=12.5).contains(&frame.stoppie_deg));

        let mut frame = meter.frame();
        for _ in 0..400 {
            frame = meter.push(0.0025, flat, Vec3d::ZERO, 18.0, -9.0_f64.to_radians(), -3.0);
        }
        assert!(frame.stoppie_active);
        assert!(frame.stoppie_duration_sec > 0.9);

        let frame = meter.push(0.0025, flat, Vec3d::ZERO, 16.0, -2.0_f64.to_radians(), -1.0);
        assert!(!frame.stoppie_active, "the pitch released the event");
        assert!(frame.max_stoppie_deg >= 12.0);
        assert!(frame.longest_stoppie_sec > 0.9);

        let mut wheelie = enabled();
        let frame = wheelie.push(0.0025, flat, Vec3d::ZERO, 20.0, 12.0_f64.to_radians(), 4.0);
        assert!(!frame.stoppie_active, "a wheelie is the other sign");

        let mut coasting = enabled();
        let frame = coasting.push(0.0025, flat, Vec3d::ZERO, 20.0, -12.0_f64.to_radians(), 0.0);
        assert!(
            !frame.stoppie_active,
            "a downhill without brakes is not one"
        );

        let mut crawling = enabled();
        let frame = crawling.push(0.0025, flat, Vec3d::ZERO, 0.4, -12.0_f64.to_radians(), -4.0);
        assert!(!frame.stoppie_active, "a stoppie needs forward motion");
    }

    #[test]
    fn the_traction_circle_tracks_the_horizontal_force() {
        let mut meter = enabled();
        let accel = coordinated(30.0, -0.15, 0.43);
        let gyro = Vec3d::new(0.0, 0.0, -0.15);
        let mut frame = meter.frame();
        for _ in 0..1600 {
            frame = meter.push(0.0025, accel, gyro, 30.0, 0.0, 0.0);
        }
        assert!(
            (0.35..=0.50).contains(&frame.g_lat),
            "cornering load must reach the circle, got {}",
            frame.g_lat
        );
        assert!(frame.g_long.abs() < 0.05);
        assert!((frame.g_lat - frame.g_total).abs() < 0.05);
        assert!((0.35..=0.50).contains(&frame.traction_ratio));
    }

    #[test]
    fn a_disabled_meter_is_bit_exact_and_touches_nothing() {
        let mut meter = LeanGForce::default();
        let accel = Vec3d::new(0.0, 3.0, 9.0);
        let gyro = Vec3d::new(0.4, 0.0, -0.2);
        let frame = meter.push(0.0025, accel, gyro, 30.0, -0.2, 3.0);
        assert_eq!(frame, LeanFrame::default());
        assert!(meter.frame().lean_deg.to_bits() == 0);
        assert!(meter.peak_right_deg.to_bits() == 0);

        meter.set_config(LeanConfig {
            enabled: true,
            ..Default::default()
        });
        let frame = meter.push(0.0025, accel, gyro, 30.0, -0.2, 3.0);
        assert!(
            frame.lean_deg.is_finite() && frame.lean_deg.abs() < 2.0,
            "one enabled sample must move the filter, got {}",
            frame.lean_deg
        );
    }

    #[test]
    fn nan_inputs_and_bad_config_stay_finite() {
        let mut meter = LeanGForce::new(LeanConfig {
            enabled: true,
            complementary_gain: f64::NAN,
            max_lean_deg: 500.0,
            grip_limit_g: 0.0,
            stoppie_exit_deg: 90.0,
            ..Default::default()
        });
        let accel = Vec3d::new(f64::NAN, f64::NAN, f64::NAN);
        let gyro = Vec3d::new(f64::NAN, f64::NAN, f64::NAN);
        let frame = meter.push(f64::NAN, accel, gyro, f64::NAN, f64::NAN, f64::NAN);
        assert!(frame.lean_deg.is_finite());
        assert!(frame.g_long.is_finite());
        assert!(frame.g_lat.is_finite());
        assert!(frame.g_total.is_finite());
        assert!(frame.traction_ratio.is_finite());
        assert!(meter.config.max_lean_deg <= MAX_LEAN_LIMIT_DEG);
        assert!(meter.config.grip_limit_g >= 0.5);
        assert!(meter.config.stoppie_exit_deg <= meter.config.stoppie_enter_deg - 0.2);
    }
}
