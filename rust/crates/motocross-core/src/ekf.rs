//! 15-state strapdown INS extended Kalman filter.
//!
//! State layout:
//! `[0..2]` position error, `[3..5]` NED velocity, `[6..8]` roll/pitch/yaw,
//! `[9..11]` accelerometer bias, `[12..14]` gyroscope bias.
//!
//! Speed is deliberately *position/GNSS based*: the accelerometer never
//! integrates speed, so a bump or a wheelie cannot invent motion. The IMU
//! contributes attitude, lean, pitch, G-forces and jerk.

use crate::math::{clamp, finite_or, Vec3, GRAVITY, PI};

pub const STATE_DIM: usize = 15;
pub const SPEED_HARD_LIMIT_MS: f64 = 100.0;

#[derive(Clone, Debug)]
pub struct StrapdownEkf {
    state: [f64; STATE_DIM],
    covariance: [f64; STATE_DIM],

    last_true_ax_ms2: f64,
    stationary_residual_ax_ms2: f64,
    prev_true_ax_ms2: f64,
    last_true_ay_ms2: f64,
    filtered_jerk_x_ms3: f64,
    last_lean_rate_rad_s: f64,
    last_yaw_rate_rad_s: f64,

    has_gnss_fix: bool,
    gnss_speed_ms: f64,
    gnss_speed_accuracy_ms: f64,
    gnss_age_sec: f64,
    last_predict_timestamp_nanos: i64,
    last_gnss_arrival_nanos: i64,
    last_gnss_measurement_nanos: i64,
    stationary_timer_sec: f64,
    gnss_still_timer_sec: f64,
    stationary: bool,
    last_accepted_gnss_ms: f64,
    filtered_gnss_accel_ms2: f64,
    output_speed_ms: f64,
    bias_calibration_sec: f64,
}

impl Default for StrapdownEkf {
    fn default() -> Self {
        Self::new()
    }
}

impl StrapdownEkf {
    pub fn new() -> Self {
        let mut ekf = Self {
            state: [0.0; STATE_DIM],
            covariance: [0.0; STATE_DIM],
            last_true_ax_ms2: 0.0,
            stationary_residual_ax_ms2: 0.0,
            prev_true_ax_ms2: 0.0,
            last_true_ay_ms2: 0.0,
            filtered_jerk_x_ms3: 0.0,
            last_lean_rate_rad_s: 0.0,
            last_yaw_rate_rad_s: 0.0,
            has_gnss_fix: false,
            gnss_speed_ms: 0.0,
            gnss_speed_accuracy_ms: 0.0,
            gnss_age_sec: 0.0,
            last_predict_timestamp_nanos: 0,
            last_gnss_arrival_nanos: 0,
            last_gnss_measurement_nanos: 0,
            stationary_timer_sec: 0.0,
            gnss_still_timer_sec: 0.0,
            stationary: true,
            last_accepted_gnss_ms: 0.0,
            filtered_gnss_accel_ms2: 0.0,
            output_speed_ms: 0.0,
            bias_calibration_sec: 0.0,
        };
        ekf.reset();
        ekf
    }

    pub fn reset(&mut self) {
        self.state = [0.0; STATE_DIM];
        self.covariance = [0.0; STATE_DIM];
        self.covariance[0] = 1.0;
        self.covariance[1] = 1.0;
        self.covariance[2] = 1.0;
        self.covariance[3] = 0.25;
        self.covariance[4] = 0.10;
        self.covariance[5] = 0.10;
        self.covariance[6] = 0.01;
        self.covariance[7] = 0.01;
        self.covariance[8] = 0.05;
        self.covariance[9] = 0.08;
        self.covariance[10] = 0.08;
        self.covariance[11] = 0.08;
        self.covariance[12] = 0.002;
        self.covariance[13] = 0.002;
        self.covariance[14] = 0.002;

        self.last_true_ax_ms2 = 0.0;
        self.stationary_residual_ax_ms2 = 0.0;
        self.prev_true_ax_ms2 = 0.0;
        self.last_true_ay_ms2 = 0.0;
        self.filtered_jerk_x_ms3 = 0.0;
        self.last_lean_rate_rad_s = 0.0;
        self.last_yaw_rate_rad_s = 0.0;

        self.has_gnss_fix = false;
        self.gnss_speed_ms = 0.0;
        self.gnss_speed_accuracy_ms = 0.0;
        self.gnss_age_sec = 0.0;
        self.last_predict_timestamp_nanos = 0;
        self.last_gnss_arrival_nanos = 0;
        self.last_gnss_measurement_nanos = 0;
        self.stationary_timer_sec = 0.0;
        self.gnss_still_timer_sec = 0.0;
        self.stationary = true;
        self.last_accepted_gnss_ms = 0.0;
        self.filtered_gnss_accel_ms2 = 0.0;
        self.output_speed_ms = 0.0;
        self.bias_calibration_sec = 0.0;
    }

    pub fn gnss_age_sec(&self) -> f64 {
        if !self.has_gnss_fix {
            return 1.0e9;
        }
        self.gnss_age_sec.max(0.0)
    }

    pub fn speed_source_blend(&self) -> f64 {
        if !self.has_gnss_fix {
            return 0.0;
        }
        let age = self.gnss_age_sec();
        if age <= 2.5 {
            1.0
        } else if age >= 4.5 {
            0.0
        } else {
            1.0 - ((age - 2.5) / 2.0)
        }
    }

    pub fn true_speed_ms(&self) -> f64 {
        clamp(self.output_speed_ms, 0.0, SPEED_HARD_LIMIT_MS)
    }

    pub fn true_speed_kmh(&self) -> f64 {
        self.true_speed_ms() * 3.6
    }

    fn raw_true_speed_ms(&self) -> f64 {
        if !self.has_gnss_fix {
            return 0.0;
        }
        let age = self.gnss_age_sec();
        if age <= 2.5 {
            return clamp(self.gnss_speed_ms, 0.0, SPEED_HARD_LIMIT_MS);
        }
        let fade = clamp(1.0 - ((age - 2.5) / 2.0), 0.0, 1.0);
        clamp(self.gnss_speed_ms * fade, 0.0, SPEED_HARD_LIMIT_MS)
    }

    pub fn step_speed_and_freshness_120hz(&mut self, dt_sec: f64) {
        let dt = clamp(dt_sec, 0.0, 0.25);
        if !self.has_gnss_fix {
            self.gnss_speed_ms = 0.0;
            self.state[3] = 0.0;
            self.output_speed_ms = 0.0;
            self.filtered_gnss_accel_ms2 = 0.0;
            self.stationary = true;
            return;
        }

        self.gnss_age_sec += dt;
        let effective_target = self.raw_true_speed_ms();
        if self.gnss_age_sec > 4.5 {
            self.filtered_gnss_accel_ms2 = 0.0;
        }

        let tau = if effective_target <= 0.05 || effective_target < self.output_speed_ms {
            0.10
        } else {
            0.13
        };
        let alpha = if dt > 0.0 {
            1.0 - (-dt / tau).exp()
        } else {
            0.0
        };
        self.output_speed_ms += (effective_target - self.output_speed_ms) * alpha;

        if effective_target == 0.0 && self.output_speed_ms < 0.20 {
            self.output_speed_ms = 0.0;
            self.filtered_gnss_accel_ms2 = 0.0;
        }

        self.state[3] = self.output_speed_ms;
        self.state[0] += self.output_speed_ms * dt;
        self.stationary = self.output_speed_ms < 0.22 && effective_target < 0.22;
    }

    pub fn zero_lean_and_pitch_now(&mut self) {
        self.state[6] = 0.0;
        self.state[7] = 0.0;
    }

    /// Simulator/demo hook: inject a known attitude without pretending the IMU
    /// produced it. Android never calls this.
    pub fn set_attitude_for_simulation(&mut self, lean_rad: f64, pitch_rad: f64) {
        self.state[6] = clamp(lean_rad, -1.22, 1.22);
        self.state[7] = clamp(pitch_rad, -1.20, 1.20);
    }

    /// Simulator/demo hook: inject longitudinal/lateral acceleration so the
    /// performance computer and G-peaks can be exercised without an IMU.
    pub fn set_motion_for_simulation(&mut self, ax_ms2: f64, ay_ms2: f64) {
        self.last_true_ax_ms2 = clamp(finite_or(ax_ms2, 0.0), -16.0, 16.0);
        self.last_true_ay_ms2 = clamp(finite_or(ay_ms2, 0.0), -12.0, 12.0);
        self.prev_true_ax_ms2 = self.last_true_ax_ms2;
    }

    fn propagate_single_step(
        &mut self,
        dt: f64,
        accel_bike: Vec3,
        gyro_bike: Vec3,
        speed_integration_allowed: bool,
    ) {
        let safe_dt = clamp(dt, 0.0005, 0.020);

        let wx = gyro_bike.x - self.state[12];
        let wy = gyro_bike.y - self.state[13];
        let wz = gyro_bike.z - self.state[14];

        let total_accel_norm = accel_bike.norm();
        let gyro_norm = gyro_bike.norm();
        let accel_deviation = (total_accel_norm - GRAVITY).abs();
        let location_speed = clamp(self.output_speed_ms, 0.0, SPEED_HARD_LIMIT_MS);

        let imu_quiet = gyro_norm < 0.045 && accel_deviation < 0.22;
        let imu_stationary = location_speed < 0.35 && imu_quiet;

        if imu_stationary {
            self.stationary_timer_sec += safe_dt;
        } else if location_speed > 0.6 || gyro_norm > 0.08 || accel_deviation > 0.35 {
            self.stationary_timer_sec = 0.0;
        }

        // Slow gyro-bias learning while the bike is genuinely still. This is the
        // v6 addition: a cold phone mounted at an angle used to hold a constant
        // yaw/roll rate forever, which made the lean pod drift.
        if imu_stationary {
            self.bias_calibration_sec += safe_dt;
            if self.bias_calibration_sec > 1.0 {
                let k = 0.0015;
                self.state[12] = clamp(self.state[12] * (1.0 - k) + gyro_bike.x * k, -0.06, 0.06);
                self.state[13] = clamp(self.state[13] * (1.0 - k) + gyro_bike.y * k, -0.06, 0.06);
                self.state[14] = clamp(self.state[14] * (1.0 - k) + gyro_bike.z * k, -0.06, 0.06);
            }
        } else {
            self.bias_calibration_sec = 0.0;
        }

        // Pitch: gyro integration (nose-up positive => -wy); accelerometer
        // absolute correction only while stationary.
        let mut pitch_rad = self.state[7] - wy * safe_dt;
        if imu_stationary {
            let accel_pitch = (accel_bike.x / GRAVITY).clamp(-0.7, 0.7).asin();
            pitch_rad = 0.985 * pitch_rad + 0.015 * accel_pitch;
        }
        self.state[7] = clamp(pitch_rad, -1.20, 1.20);

        let raw_unbiased_ax = accel_bike.x - GRAVITY * self.state[7].sin() - self.state[9];
        let ax_true = if self.stationary {
            0.0
        } else if speed_integration_allowed {
            clamp(raw_unbiased_ax, -11.5, 11.5)
        } else {
            self.filtered_gnss_accel_ms2
        };
        let ay_true = clamp(accel_bike.y - self.state[10], -12.0, 12.0);

        if imu_stationary {
            self.stationary_residual_ax_ms2 =
                0.90 * self.stationary_residual_ax_ms2 + 0.10 * clamp(raw_unbiased_ax, -2.0, 2.0);
        } else {
            self.stationary_residual_ax_ms2 = 0.0;
        }

        let raw_jerk_x = (ax_true - self.prev_true_ax_ms2) / safe_dt;
        self.filtered_jerk_x_ms3 = if self.stationary {
            0.0
        } else {
            0.82 * self.filtered_jerk_x_ms3 + 0.18 * clamp(raw_jerk_x, -80.0, 80.0)
        };
        self.prev_true_ax_ms2 = ax_true;
        self.last_true_ax_ms2 = ax_true;
        self.last_true_ay_ms2 = ay_true;

        self.state[3] = self.raw_true_speed_ms();

        let lean_prev = self.state[6];
        let yaw_rate_world = wz * lean_prev.cos() + wy * lean_prev.sin();
        self.state[8] += yaw_rate_world * safe_dt;
        self.state[8] = crate::math::wrap_pi(self.state[8]);

        let theta_kinematic = (-(location_speed * yaw_rate_world) / GRAVITY).atan();
        let theta_gyro_integrated = lean_prev + wx * safe_dt;
        let mut theta_lean = 0.985 * theta_gyro_integrated + 0.015 * theta_kinematic;

        if location_speed < 1.5 && wz.abs() < 0.08 {
            let static_roll = accel_bike.y.atan2(accel_bike.z.max(1.0));
            theta_lean = 0.98 * theta_lean + 0.02 * static_roll;
        }
        self.last_lean_rate_rad_s = (theta_lean - lean_prev) / safe_dt;
        self.last_yaw_rate_rad_s = yaw_rate_world;
        self.state[6] = clamp(theta_lean, -1.22, 1.22);

        let q_bias_a = 1e-4 * safe_dt;
        let q_pitch = 5e-4 * safe_dt;
        self.covariance[7] += q_pitch;
        self.covariance[9] += q_bias_a;
    }

    pub fn predict_400hz(
        &mut self,
        timestamp_nanos: i64,
        dt_sec: f64,
        accel_bike: Vec3,
        gyro_bike: Vec3,
        speed_integration_allowed: bool,
    ) {
        if timestamp_nanos > 0 {
            self.last_predict_timestamp_nanos =
                self.last_predict_timestamp_nanos.max(timestamp_nanos);
        }
        self.propagate_single_step(dt_sec, accel_bike, gyro_bike, speed_integration_allowed);
    }

    pub fn update_gnss_doppler(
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
        if !v_gnss.is_finite() || v_gnss < 0.0 || v_gnss > 105.0 {
            return;
        }
        let accepted_speed_ms = v_gnss.min(SPEED_HARD_LIMIT_MS);
        let acc = clamp(
            if speed_accuracy_ms.is_finite() {
                speed_accuracy_ms
            } else {
                2.0
            },
            0.05,
            8.0,
        );

        let previous = self.last_gnss_measurement_nanos;
        let fix_dt_sec = if previous > 0 && measurement_timestamp_nanos > previous {
            clamp(
                (measurement_timestamp_nanos - previous) as f64 * 1e-9,
                0.04,
                2.5,
            )
        } else {
            0.20
        };

        if self.has_gnss_fix && (0.04..=2.5).contains(&fix_dt_sec) {
            let raw_accel = clamp(
                (accepted_speed_ms - self.gnss_speed_ms) / fix_dt_sec,
                -16.0,
                14.0,
            );
            let alpha = 1.0 - (-fix_dt_sec / 0.25).exp();
            self.filtered_gnss_accel_ms2 += alpha * (raw_accel - self.filtered_gnss_accel_ms2);
        } else if accepted_speed_ms < 0.1 {
            self.filtered_gnss_accel_ms2 = 0.0;
        }

        self.has_gnss_fix = true;
        self.gnss_speed_ms = accepted_speed_ms;
        self.last_accepted_gnss_ms = accepted_speed_ms;
        self.gnss_speed_accuracy_ms = acc;
        self.gnss_age_sec = clamp(
            if gnss_lag_sec.is_finite() {
                gnss_lag_sec
            } else {
                0.08
            },
            0.0,
            1.5,
        );
        self.last_gnss_measurement_nanos = measurement_timestamp_nanos;
        self.last_gnss_arrival_nanos = self.last_predict_timestamp_nanos.max(1);
        self.state[3] = accepted_speed_ms;

        if accepted_speed_ms < 0.1 {
            self.gnss_still_timer_sec += fix_dt_sec;
            if self.gnss_still_timer_sec >= 0.5 {
                self.state[9] = clamp(
                    self.state[9] + self.stationary_residual_ax_ms2 * 0.02,
                    -1.5,
                    1.5,
                );
            }
            if self.output_speed_ms < 0.25 {
                self.output_speed_ms = 0.0;
                self.filtered_gnss_accel_ms2 = 0.0;
                self.stationary = true;
            }
        } else {
            self.gnss_still_timer_sec = 0.0;
            self.stationary_timer_sec = 0.0;
            self.stationary = false;
        }
    }

    pub fn compute_displayed_speed_kmh(
        &self,
        use_oem_factory_bias_mode: bool,
        oem_bias_ratio: f64,
        enable_japan_299_lock: bool,
    ) -> (f64, bool) {
        let v_true_kmh = self.true_speed_ms() * 3.6;
        if v_true_kmh < 1.0 {
            return (0.0, false);
        }

        let mut v_display_kmh = v_true_kmh;
        if use_oem_factory_bias_mode {
            let clamped_bias = clamp(oem_bias_ratio, 0.0, 0.10);
            v_display_kmh = v_true_kmh * (1.0 + clamped_bias) + 1.5;
        }

        if enable_japan_299_lock && v_display_kmh >= 299.0 {
            (299.0, true)
        } else {
            (v_display_kmh, false)
        }
    }

    pub fn true_longitudinal_accel_ms2(&self) -> f64 {
        self.last_true_ax_ms2
    }

    pub fn lateral_accel_ms2(&self) -> f64 {
        self.last_true_ay_ms2
    }

    pub fn longitudinal_jerk_ms3(&self) -> f64 {
        self.filtered_jerk_x_ms3
    }

    pub fn lean_angle_rad(&self) -> f64 {
        self.state[6]
    }

    pub fn lean_angle_deg(&self) -> f64 {
        self.state[6] * (180.0 / PI)
    }

    pub fn pitch_angle_rad(&self) -> f64 {
        self.state[7]
    }

    pub fn pitch_angle_deg(&self) -> f64 {
        self.state[7] * (180.0 / PI)
    }

    pub fn yaw_angle_rad(&self) -> f64 {
        self.state[8]
    }

    pub fn yaw_rate_rad_s(&self) -> f64 {
        self.last_yaw_rate_rad_s
    }

    pub fn lean_rate_rad_s(&self) -> f64 {
        self.last_lean_rate_rad_s
    }

    pub fn accel_bias_x(&self) -> f64 {
        self.state[9]
    }

    pub fn gnss_speed_accuracy_ms(&self) -> f64 {
        self.gnss_speed_accuracy_ms
    }

    pub fn is_stationary(&self) -> bool {
        self.stationary
    }

    pub fn has_gnss_fix(&self) -> bool {
        self.has_gnss_fix
    }

    pub fn raw_gnss_speed_ms(&self) -> f64 {
        self.gnss_speed_ms
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn no_gnss_means_no_speed() {
        let mut ekf = StrapdownEkf::new();
        for _ in 0..100 {
            ekf.predict_400hz(1, 0.0025, Vec3::new(3.0, 0.0, GRAVITY), Vec3::ZERO, true);
            ekf.step_speed_and_freshness_120hz(0.0083);
        }
        assert_eq!(ekf.true_speed_ms(), 0.0);
        assert!(ekf.is_stationary());
    }

    #[test]
    fn gnss_doppler_moves_the_speed_state() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler(1_000_000_000, 10.0, 0.0, 0.0, 0.3, 0.05);
        for _ in 0..120 {
            ekf.step_speed_and_freshness_120hz(1.0 / 120.0);
        }
        assert!((ekf.true_speed_ms() - 10.0).abs() < 0.1);
    }

    #[test]
    fn speed_fades_when_gnss_is_lost() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler(1_000_000_000, 20.0, 0.0, 0.0, 0.3, 0.05);
        for _ in 0..120 {
            ekf.step_speed_and_freshness_120hz(1.0 / 120.0);
        }
        for _ in 0..600 {
            ekf.step_speed_and_freshness_120hz(1.0 / 120.0);
        }
        assert!(ekf.true_speed_ms() < 0.2);
    }

    #[test]
    fn japan_lock_stops_at_299() {
        let mut ekf = StrapdownEkf::new();
        ekf.update_gnss_doppler(1_000_000_000, 90.0, 0.0, 0.0, 0.1, 0.05);
        for _ in 0..300 {
            ekf.step_speed_and_freshness_120hz(1.0 / 120.0);
        }
        let (display, locked) = ekf.compute_displayed_speed_kmh(false, 0.0, true);
        assert!(locked);
        assert_eq!(display, 299.0);
    }

    #[test]
    fn lean_is_bounded() {
        let mut ekf = StrapdownEkf::new();
        for i in 0..2000 {
            ekf.predict_400hz(
                i,
                0.0025,
                Vec3::new(0.0, 4.0, GRAVITY),
                Vec3::new(3.0, 0.0, 2.0),
                true,
            );
        }
        assert!(ekf.lean_angle_rad().abs() <= 1.22);
        assert!(ekf.pitch_angle_rad().abs() <= 1.20);
    }
}
