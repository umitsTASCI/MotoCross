//! 15-state strapdown speed/attitude filter.
//!
//! Ported from `app/src/main/cpp/kalman/StrapdownINS15StateEKF.hpp/.cpp`.
//! The C++ state layout is preserved exactly:
//!
//! | index | meaning |
//! |---|---|
//! | 0..2 | local position [m] |
//! | 3..5 | chassis/NED velocity [m/s] |
//! | 6..8 | roll (lean), pitch, yaw [rad] |
//! | 9..11 | accelerometer bias [m/s²] |
//! | 12..14 | gyroscope bias [rad/s] |
//!
//! Speed is **never** integrated from the accelerometer: the true speed is the
//! GNSS Doppler magnitude, smoothed at 120 Hz and faded out when the fix goes
//! stale (2.5 s → 4.5 s). The IMU only supplies attitude, bias and the
//! acceleration/jerk readouts.
//!
//! Deliberate deviations from the C++ source, all of them write-only state in
//! the current update path:
//! - the 512-slot OOSM ring buffer and the 15-entry diagonal covariance are
//!   not carried: `updateGnssDopplerOosm` never reads them, and they cost
//!   ~156 KB per engine. Restoring OOSM means restoring both together with the
//!   update that consumes them;
//! - `P_v_bax_`, `P_v_pitch_`, `stationaryTimerSec_`, `lastGnssArrivalNanos_`
//!   and `lastAcceptedGnssMs_` are written but never read, so they are gone.
//!
//! Everything an output can observe is ported line by line, including the
//! clamps, the 0.985/0.015 complementary blend and the ZUPT residual path.

use crate::math3::Vec3d;

pub const GRAVITY_MPS2: f64 = 9.80665;
pub const SPEED_HARD_LIMIT_MS: f64 = 100.0;
const PITCH_LIMIT_RAD: f64 = 1.20;
const LEAN_LIMIT_RAD: f64 = 1.22;

/// One observable snapshot of the filter. Mirrors the getters the C++ header
/// exposes, with the renderer's degree units precomputed.
#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct EkfOutput {
    pub true_speed_ms: f64,
    pub true_speed_kmh: f64,
    pub longitudinal_accel_ms2: f64,
    pub lateral_accel_ms2: f64,
    pub longitudinal_jerk_ms3: f64,
    pub lean_angle_rad: f64,
    pub lean_angle_deg: f64,
    pub pitch_angle_rad: f64,
    pub pitch_angle_deg: f64,
    pub accel_bias_x: f64,
    pub gnss_age_sec: f64,
    pub gnss_speed_accuracy_ms: f64,
    pub is_stationary: bool,
    pub speed_source_blend: f64,
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct StrapdownEkf {
    state: [f64; 15],

    last_true_ax_ms2: f64,
    stationary_residual_ax_ms2: f64,
    prev_true_ax_ms2: f64,
    last_true_ay_ms2: f64,
    filtered_jerk_x_ms3: f64,

    has_gnss_fix: bool,
    gnss_speed_ms: f64,
    gnss_speed_accuracy_ms: f64,
    gnss_age_sec: f64,
    last_gnss_measurement_nanos: i64,
    gnss_still_timer_sec: f64,
    stationary: bool,
    filtered_gnss_accel_ms2: f64,

    output_speed_ms: f64,
}

impl Default for StrapdownEkf {
    fn default() -> Self {
        Self::new()
    }
}

impl StrapdownEkf {
    pub fn new() -> Self {
        Self {
            state: [0.0; 15],
            last_true_ax_ms2: 0.0,
            stationary_residual_ax_ms2: 0.0,
            prev_true_ax_ms2: 0.0,
            last_true_ay_ms2: 0.0,
            filtered_jerk_x_ms3: 0.0,
            has_gnss_fix: false,
            gnss_speed_ms: 0.0,
            gnss_speed_accuracy_ms: 0.0,
            gnss_age_sec: 0.0,
            last_gnss_measurement_nanos: 0,
            gnss_still_timer_sec: 0.0,
            stationary: true,
            filtered_gnss_accel_ms2: 0.0,
            output_speed_ms: 0.0,
        }
    }

    pub fn reset(&mut self) {
        *self = Self::new();
    }

    /// 400 Hz prediction step. `speed_integration_allowed == false` keeps the
    /// acceleration output on the GNSS-derived value instead of the IMU.
    pub fn predict_400hz(
        &mut self,
        _timestamp_nanos: i64,
        dt_sec: f64,
        accel_bike: Vec3d,
        gyro_bike: Vec3d,
        speed_integration_allowed: bool,
    ) {
        self.propagate_single_step(dt_sec, accel_bike, gyro_bike, speed_integration_allowed);
    }

    /// 120 Hz smoothing/freshness step. This is the only place the displayed
    /// speed is allowed to move toward the GNSS target.
    ///
    /// The exact `== 0.0` target check mirrors the C++ `effectiveTarget == 0.0`
    /// snap: a fully faded fix is exactly zero, and the comparison is what
    /// clears the residual so the needle does not creep.
    #[allow(clippy::float_cmp)]
    pub fn step_speed_and_freshness_120hz(&mut self, dt_sec: f64) {
        let safe_dt = dt_sec.clamp(0.0, 0.25);
        if !self.has_gnss_fix {
            self.gnss_speed_ms = 0.0;
            self.state[3] = 0.0;
            self.output_speed_ms = 0.0;
            self.filtered_gnss_accel_ms2 = 0.0;
            self.stationary = true;
            return;
        }

        self.gnss_age_sec += safe_dt;
        let effective_target = self.compute_raw_true_speed_ms();
        if self.gnss_age_sec > 4.5 {
            self.filtered_gnss_accel_ms2 = 0.0;
        }

        let tau = if effective_target <= 0.05 || effective_target < self.output_speed_ms {
            0.10
        } else {
            0.13
        };
        let alpha = if safe_dt > 0.0 {
            1.0 - (-safe_dt / tau).exp()
        } else {
            0.0
        };
        self.output_speed_ms += (effective_target - self.output_speed_ms) * alpha;

        if effective_target == 0.0 && self.output_speed_ms < 0.20 {
            self.output_speed_ms = 0.0;
            self.filtered_gnss_accel_ms2 = 0.0;
        }

        self.state[3] = self.output_speed_ms;
        self.state[0] += self.output_speed_ms * safe_dt;
        self.stationary = self.output_speed_ms < 0.22 && effective_target < 0.22;
    }

    /// Accepts a GNSS Doppler fix. The vertical component is intentionally
    /// ignored: GPS altitude noise would inject speed spikes, exactly like the
    /// C++ signature documents.
    pub fn update_gnss_doppler_ooosm(
        &mut self,
        measurement_timestamp_nanos: i64,
        v_north_ms: f64,
        v_east_ms: f64,
        _v_down_ms: f64,
        speed_accuracy_ms: f64,
        gnss_lag_sec: f64,
    ) {
        if !v_north_ms.is_finite() || !v_east_ms.is_finite() || !speed_accuracy_ms.is_finite() {
            return;
        }
        let v_gnss = (v_north_ms * v_north_ms + v_east_ms * v_east_ms).sqrt();
        if !v_gnss.is_finite() || !(0.0..=105.0).contains(&v_gnss) {
            return;
        }
        let accepted_speed_ms = v_gnss.min(SPEED_HARD_LIMIT_MS);
        let acc = if speed_accuracy_ms.is_finite() {
            speed_accuracy_ms
        } else {
            2.0
        }
        .clamp(0.05, 8.0);

        let previous = self.last_gnss_measurement_nanos;
        let fix_dt_sec = if previous > 0 && measurement_timestamp_nanos > previous {
            ((measurement_timestamp_nanos - previous) as f64 * 1e-9).clamp(0.04, 2.5)
        } else {
            0.20
        };

        if self.has_gnss_fix && (0.04..=2.5).contains(&fix_dt_sec) {
            let raw_accel =
                ((accepted_speed_ms - self.gnss_speed_ms) / fix_dt_sec).clamp(-16.0, 14.0);
            let acc_alpha = 1.0 - (-fix_dt_sec / 0.25).exp();
            self.filtered_gnss_accel_ms2 += acc_alpha * (raw_accel - self.filtered_gnss_accel_ms2);
        } else if accepted_speed_ms < 0.1 {
            self.filtered_gnss_accel_ms2 = 0.0;
        }

        self.has_gnss_fix = true;
        self.gnss_speed_ms = accepted_speed_ms;
        self.gnss_speed_accuracy_ms = acc;
        self.gnss_age_sec = if gnss_lag_sec.is_finite() {
            gnss_lag_sec
        } else {
            0.08
        }
        .clamp(0.0, 1.5);
        self.last_gnss_measurement_nanos = measurement_timestamp_nanos;
        self.state[3] = accepted_speed_ms;

        if accepted_speed_ms < 0.1 {
            self.gnss_still_timer_sec += fix_dt_sec;
            if self.gnss_still_timer_sec >= 0.5 {
                self.state[9] =
                    (self.state[9] + self.stationary_residual_ax_ms2 * 0.02).clamp(-1.5, 1.5);
            }
            if self.output_speed_ms < 0.25 {
                self.output_speed_ms = 0.0;
                self.filtered_gnss_accel_ms2 = 0.0;
                self.stationary = true;
            }
        } else {
            self.gnss_still_timer_sec = 0.0;
            self.stationary = false;
        }
    }

    /// Returns `(displayed_kmh, is_299_locked)`.
    pub fn compute_displayed_speed_kmh(
        &self,
        use_oem_factory_bias_mode: bool,
        oem_bias_ratio: f64,
        enable_japan_299_lock: bool,
    ) -> (f64, bool) {
        let v_true_kmh = self.get_true_speed_ms() * 3.6;
        if v_true_kmh < 1.0 {
            return (0.0, false);
        }

        let mut v_display_kmh = v_true_kmh;
        if use_oem_factory_bias_mode {
            let clamped_bias = oem_bias_ratio.clamp(0.0, 0.10);
            v_display_kmh = v_true_kmh * (1.0 + clamped_bias) + 1.5;
        }

        if enable_japan_299_lock && v_display_kmh >= 299.0 {
            (299.0, true)
        } else {
            (v_display_kmh, false)
        }
    }

    pub fn zero_lean_and_pitch_now(&mut self) {
        self.state[6] = 0.0;
        self.state[7] = 0.0;
    }

    pub fn get_true_speed_ms(&self) -> f64 {
        self.output_speed_ms.clamp(0.0, SPEED_HARD_LIMIT_MS)
    }

    pub fn get_true_speed_kmh(&self) -> f64 {
        self.get_true_speed_ms() * 3.6
    }

    pub fn get_true_longitudinal_accel_ms2(&self) -> f64 {
        self.last_true_ax_ms2
    }

    pub fn get_lateral_accel_ms2(&self) -> f64 {
        self.last_true_ay_ms2
    }

    pub fn get_longitudinal_jerk_ms3(&self) -> f64 {
        self.filtered_jerk_x_ms3
    }

    pub fn get_lean_angle_rad(&self) -> f64 {
        self.state[6]
    }

    pub fn get_lean_angle_deg(&self) -> f64 {
        self.state[6] * (180.0 / core::f64::consts::PI)
    }

    pub fn get_pitch_angle_rad(&self) -> f64 {
        self.state[7]
    }

    pub fn get_pitch_angle_deg(&self) -> f64 {
        self.state[7] * (180.0 / core::f64::consts::PI)
    }

    pub fn get_accel_bias_x(&self) -> f64 {
        self.state[9]
    }

    /// Seconds since the last accepted fix; `1e9` when no fix ever arrived.
    pub fn get_gnss_age_sec(&self) -> f64 {
        if !self.has_gnss_fix {
            return 1.0e9;
        }
        self.gnss_age_sec.max(0.0)
    }

    pub fn get_gnss_speed_accuracy_ms(&self) -> f64 {
        self.gnss_speed_accuracy_ms
    }

    pub fn is_stationary(&self) -> bool {
        self.stationary
    }

    /// 0.0 = dead reckoning only, 1.0 = fresh GNSS Doppler.
    pub fn get_speed_source_blend(&self) -> f64 {
        if !self.has_gnss_fix {
            return 0.0;
        }
        let age = self.get_gnss_age_sec();
        if age <= 2.5 {
            1.0
        } else if age >= 4.5 {
            0.0
        } else {
            1.0 - ((age - 2.5) / 2.0)
        }
    }

    pub fn output(&self) -> EkfOutput {
        EkfOutput {
            true_speed_ms: self.get_true_speed_ms(),
            true_speed_kmh: self.get_true_speed_kmh(),
            longitudinal_accel_ms2: self.get_true_longitudinal_accel_ms2(),
            lateral_accel_ms2: self.get_lateral_accel_ms2(),
            longitudinal_jerk_ms3: self.get_longitudinal_jerk_ms3(),
            lean_angle_rad: self.get_lean_angle_rad(),
            lean_angle_deg: self.get_lean_angle_deg(),
            pitch_angle_rad: self.get_pitch_angle_rad(),
            pitch_angle_deg: self.get_pitch_angle_deg(),
            accel_bias_x: self.get_accel_bias_x(),
            gnss_age_sec: self.get_gnss_age_sec(),
            gnss_speed_accuracy_ms: self.get_gnss_speed_accuracy_ms(),
            is_stationary: self.is_stationary(),
            speed_source_blend: self.get_speed_source_blend(),
        }
    }

    /// Test/diagnostic access to the raw 15-state vector.
    pub fn state(&self) -> &[f64; 15] {
        &self.state
    }

    fn compute_raw_true_speed_ms(&self) -> f64 {
        if !self.has_gnss_fix {
            return 0.0;
        }
        let age = self.get_gnss_age_sec();
        if age <= 2.5 {
            return self.gnss_speed_ms.clamp(0.0, SPEED_HARD_LIMIT_MS);
        }
        let fade = (1.0 - ((age - 2.5) / 2.0)).clamp(0.0, 1.0);
        (self.gnss_speed_ms * fade).clamp(0.0, SPEED_HARD_LIMIT_MS)
    }

    fn propagate_single_step(
        &mut self,
        dt: f64,
        accel_bike: Vec3d,
        gyro_bike: Vec3d,
        speed_integration_allowed: bool,
    ) {
        // Timestamp gaps (GC/thread pause) must not make the speed jump in one
        // step; the C++ clamps a 400 Hz step to 0.5..20 ms.
        let safe_dt = dt.clamp(0.0005, 0.020);

        let wx = gyro_bike.x - self.state[12];
        let wy = gyro_bike.y - self.state[13];
        let wz = gyro_bike.z - self.state[14];

        let total_accel_norm = accel_bike.norm();
        let gyro_norm = gyro_bike.norm();
        let accel_deviation = (total_accel_norm - GRAVITY_MPS2).abs();
        let location_speed = self.output_speed_ms.clamp(0.0, SPEED_HARD_LIMIT_MS);

        let imu_quiet = gyro_norm < 0.045 && accel_deviation < 0.22;
        let imu_stationary = location_speed < 0.35 && imu_quiet;

        // Pitch: gyro integration, accelerometer absolute correction only when
        // the bike is genuinely still.
        let mut pitch_rad = self.state[7] - wy * safe_dt;
        if imu_stationary {
            let accel_pitch = (accel_bike.x / GRAVITY_MPS2).clamp(-0.7, 0.7).asin();
            pitch_rad = 0.985 * pitch_rad + 0.015 * accel_pitch;
        }
        self.state[7] = pitch_rad.clamp(-PITCH_LIMIT_RAD, PITCH_LIMIT_RAD);

        let raw_unbiased_ax = accel_bike.x - GRAVITY_MPS2 * self.state[7].sin() - self.state[9];
        let ax_true = if self.stationary {
            0.0
        } else if speed_integration_allowed {
            raw_unbiased_ax.clamp(-11.5, 11.5)
        } else {
            self.filtered_gnss_accel_ms2
        };
        let ay_true = (accel_bike.y - self.state[10]).clamp(-12.0, 12.0);

        if imu_stationary {
            self.stationary_residual_ax_ms2 =
                0.90 * self.stationary_residual_ax_ms2 + 0.10 * raw_unbiased_ax.clamp(-2.0, 2.0);
        } else {
            self.stationary_residual_ax_ms2 = 0.0;
        }

        let raw_jerk_x = (ax_true - self.prev_true_ax_ms2) / safe_dt;
        self.filtered_jerk_x_ms3 = if self.stationary {
            0.0
        } else {
            0.82 * self.filtered_jerk_x_ms3 + 0.18 * raw_jerk_x.clamp(-80.0, 80.0)
        };
        self.prev_true_ax_ms2 = ax_true;
        self.last_true_ax_ms2 = ax_true;
        self.last_true_ay_ms2 = ay_true;

        // Speed is always position/GNSS based.
        self.state[3] = self.compute_raw_true_speed_ms();

        let lean_prev = self.state[6];
        let yaw_rate_world = wz * lean_prev.cos() + wy * lean_prev.sin();
        self.state[8] += yaw_rate_world * safe_dt;

        let theta_kinematic = (-(location_speed * yaw_rate_world) / GRAVITY_MPS2).atan();
        let theta_gyro_integrated = lean_prev + wx * safe_dt;
        let mut theta_lean = 0.985 * theta_gyro_integrated + 0.015 * theta_kinematic;

        if location_speed < 1.5 && wz.abs() < 0.08 {
            let static_roll = accel_bike.y.atan2(accel_bike.z.max(1.0));
            theta_lean = 0.98 * theta_lean + 0.02 * static_roll;
        }
        self.state[6] = theta_lean.clamp(-LEAN_LIMIT_RAD, LEAN_LIMIT_RAD);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const DT400: f64 = 0.0025;
    const DT120: f64 = 1.0 / 120.0;

    fn gravity_only() -> (Vec3d, Vec3d) {
        (Vec3d::new(0.0, 0.0, GRAVITY_MPS2), Vec3d::ZERO)
    }

    #[test]
    fn a_fresh_filter_is_stationary_and_finite() {
        let ekf = StrapdownEkf::new();
        let output = ekf.output();
        assert!(output.true_speed_ms.abs() < f64::EPSILON);
        assert!(output.is_stationary);
        assert!(output.speed_source_blend.abs() < f64::EPSILON);
        assert!((output.gnss_age_sec - 1.0e9).abs() < 1.0);
        assert!(output.lean_angle_deg.is_finite());
    }

    #[test]
    fn a_gnss_fix_sets_the_speed_and_the_blend() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler_ooosm(1_000_000_000, 12.0, 0.0, 0.0, 0.4, 0.085);
        for _ in 0..120 {
            ekf.step_speed_and_freshness_120hz(DT120);
        }
        let output = ekf.output();
        assert!(
            (output.true_speed_ms - 12.0).abs() < 0.2,
            "speed {}",
            output.true_speed_ms
        );
        assert!((output.speed_source_blend - 1.0).abs() < 1e-9);
        assert!(!output.is_stationary);
    }

    #[test]
    fn the_speed_fades_out_between_two_and_a_half_and_four_and_a_half_seconds() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler_ooosm(0, 10.0, 0.0, 0.0, 0.3, 0.0);
        // 2.0 s of freshness: full blend.
        for _ in 0..240 {
            ekf.step_speed_and_freshness_120hz(DT120);
        }
        assert!((ekf.get_speed_source_blend() - 1.0).abs() < 1e-9);
        // Cross 4.5 s: the blend reaches zero and the target is zero, but the
        // output still has one 120 Hz step of momentum. Two more seconds of
        // decay must drain it to nothing.
        for _ in 0..300 {
            ekf.step_speed_and_freshness_120hz(DT120);
        }
        assert!(ekf.get_speed_source_blend().abs() < f64::EPSILON);
        assert!(
            ekf.get_true_speed_ms() < 0.6,
            "speed {}",
            ekf.get_true_speed_ms()
        );
        for _ in 0..240 {
            ekf.step_speed_and_freshness_120hz(DT120);
        }
        assert!(
            ekf.get_true_speed_ms() < 1e-6,
            "speed {}",
            ekf.get_true_speed_ms()
        );
    }

    #[test]
    fn the_japan_lock_caps_the_displayed_speed_at_299() {
        let mut ekf = StrapdownEkf::new();
        for step in 0..600 {
            if step % 100 == 0 {
                ekf.update_gnss_doppler_ooosm(step as i64 * 100_000_000, 100.0, 0.0, 0.0, 0.1, 0.0);
            }
            ekf.step_speed_and_freshness_120hz(DT120);
        }
        assert!(ekf.get_true_speed_ms() > 90.0);
        let (displayed, locked) = ekf.compute_displayed_speed_kmh(false, 0.05, true);
        assert!(locked);
        assert!((displayed - 299.0).abs() < f64::EPSILON);
        let (unlocked, is_locked) = ekf.compute_displayed_speed_kmh(false, 0.05, false);
        assert!(!is_locked);
        assert!(unlocked >= 299.0);
    }

    #[test]
    fn oem_bias_is_clamped_to_ten_percent() {
        let mut ekf = StrapdownEkf::new();
        for step in 0..600 {
            if step % 100 == 0 {
                ekf.update_gnss_doppler_ooosm(step as i64 * 100_000_000, 20.0, 0.0, 0.0, 0.3, 0.0);
            }
            ekf.step_speed_and_freshness_120hz(DT120);
        }
        let (normal, _) = ekf.compute_displayed_speed_kmh(false, 0.05, false);
        let (biased, _) = ekf.compute_displayed_speed_kmh(true, 0.5, false);
        // 0.5 is clamped to 0.10 and the ECE-R39 +1.5 km/h offset applies.
        assert!((biased - (normal * 1.10 + 1.5)).abs() < 1e-6);
    }

    #[test]
    fn bad_gnss_packets_are_rejected() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler_ooosm(0, f64::NAN, 0.0, 0.0, 0.3, 0.0);
        ekf.update_gnss_doppler_ooosm(0, 200.0, 0.0, 0.0, 0.3, 0.0);
        assert!((ekf.get_gnss_age_sec() - 1.0e9).abs() < 1.0);
        ekf.update_gnss_doppler_ooosm(0, 0.0, 0.0, 0.0, f64::INFINITY, 0.0);
        assert!((ekf.get_gnss_age_sec() - 1.0e9).abs() < 1.0);
    }

    #[test]
    fn ten_thousand_steps_stay_finite() {
        let mut ekf = StrapdownEkf::new();
        let mut seed = 0x1234_5678_9abc_def0u64;
        let mut next = || {
            seed = seed
                .wrapping_mul(6364136223846793005)
                .wrapping_add(1442695040888963407);
            ((seed >> 11) as f64 / (1u64 << 53) as f64) * 2.0 - 1.0
        };
        for step in 0..10_000i64 {
            let accel = Vec3d::new(next() * 12.0, next() * 12.0, GRAVITY_MPS2 + next() * 3.0);
            let gyro = Vec3d::new(next(), next(), next());
            ekf.predict_400hz(step * 2_500_000, DT400, accel, gyro, true);
            if step % 4 == 0 {
                ekf.step_speed_and_freshness_120hz(DT120);
            }
            if step % 40 == 0 {
                let speed = (step as f64 * 0.01).min(60.0);
                ekf.update_gnss_doppler_ooosm(
                    step * 2_500_000,
                    speed,
                    next() * 0.2,
                    0.0,
                    0.3,
                    0.085,
                );
            }
            let output = ekf.output();
            for value in [
                output.true_speed_ms,
                output.true_speed_kmh,
                output.longitudinal_accel_ms2,
                output.lateral_accel_ms2,
                output.longitudinal_jerk_ms3,
                output.lean_angle_rad,
                output.pitch_angle_rad,
                output.accel_bias_x,
                output.gnss_age_sec,
                output.gnss_speed_accuracy_ms,
                output.speed_source_blend,
            ] {
                assert!(value.is_finite(), "step {step}: non-finite output");
            }
            assert!(output.lean_angle_rad.abs() <= LEAN_LIMIT_RAD + 1e-9);
            assert!(output.pitch_angle_rad.abs() <= PITCH_LIMIT_RAD + 1e-9);
        }
    }

    #[test]
    fn stationary_inputs_do_not_accumulate_lean() {
        let mut ekf = StrapdownEkf::new();
        let (accel, gyro) = gravity_only();
        for step in 0..4000 {
            ekf.predict_400hz(step * 2_500_000, DT400, accel, gyro, true);
        }
        assert!(ekf.get_lean_angle_rad().abs() < 1e-9);
        assert!(ekf.get_pitch_angle_rad().abs() < 1e-9);
        assert!(ekf.get_true_longitudinal_accel_ms2().abs() < f64::EPSILON);
        assert!(ekf.get_longitudinal_jerk_ms3().abs() < f64::EPSILON);
    }

    #[test]
    fn reset_returns_to_the_factory_state() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler_ooosm(0, 30.0, 0.0, 0.0, 0.3, 0.0);
        ekf.step_speed_and_freshness_120hz(0.1);
        ekf.reset();
        assert_eq!(ekf.output(), StrapdownEkf::new().output());
        assert!(ekf.state().iter().all(|value| value.abs() < f64::EPSILON));
    }
}
