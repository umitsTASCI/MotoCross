//! Automatic handlebar/mount alignment.
//!
//! Ported from `app/src/main/cpp/kalman/MountCalibrator.hpp/.cpp`:
//! 1. a static gravity average defines the bike's up axis `Z_b`;
//! 2. the first sustained forward acceleration defines `X_b` through a PCA
//!    covariance and a Jacobi eigenvector;
//! 3. `Y_b = Z_b × X_b` and `X_b = Y_b × Z_b` finish the orthonormal frame.
//!
//! The C++ class keeps its three basis vectors in phone coordinates and builds
//! `R_phone_to_bike` from them; this port does the same, including the
//! 48-sample (120 ms at 400 Hz) gravity window and the 60-sample PCA window.

use crate::math3::{Mat3d, Vec3d};

const GRAVITY_MPS2: f64 = 9.80665;
const GRAVITY_EPS: f64 = 1e-9;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct MountCalibrator {
    z_bike_in_phone: Vec3d,
    x_bike_in_phone: Vec3d,
    y_bike_in_phone: Vec3d,
    rotation_phone_to_bike: Mat3d,

    gravity_accumulator: Vec3d,
    static_sample_count: u32,
    gravity_aligned: bool,

    horizontal_accel_covariance: Mat3d,
    forward_direction_sign_accumulator: Vec3d,
    dynamic_pca_sample_count: u32,
    forward_pca_aligned: bool,
}

impl Default for MountCalibrator {
    fn default() -> Self {
        let mut calibrator = Self {
            z_bike_in_phone: Vec3d::new(0.0, 0.9659, 0.2588),
            x_bike_in_phone: Vec3d::new(0.0, -0.2588, 0.9659),
            y_bike_in_phone: Vec3d::new(-1.0, 0.0, 0.0),
            rotation_phone_to_bike: Mat3d::identity(),
            gravity_accumulator: Vec3d::ZERO,
            static_sample_count: 0,
            gravity_aligned: false,
            horizontal_accel_covariance: Mat3d::zero(),
            forward_direction_sign_accumulator: Vec3d::ZERO,
            dynamic_pca_sample_count: 0,
            forward_pca_aligned: false,
        };
        calibrator.rebuild_orthonormal_matrix();
        calibrator
    }
}

impl MountCalibrator {
    pub fn new() -> Self {
        Self::default()
    }

    /// The rider pressed "reset the phone attitude now": lock the current
    /// accelerometer vector as the new up axis if it looks like gravity.
    pub fn trigger_manual_zero_mount_calibration(&mut self, current_phone_accel: Vec3d) {
        let n = current_phone_accel.norm();
        if n > 5.0 && n < 15.0 {
            self.z_bike_in_phone = current_phone_accel.normalized(GRAVITY_EPS);
            self.gravity_aligned = true;
            self.rebuild_orthonormal_matrix();
        }
    }

    pub fn ingest_imu_sample(
        &mut self,
        accel_phone: Vec3d,
        gyro_phone: Vec3d,
        current_speed_ms: f64,
    ) {
        let accel_norm = accel_phone.norm();
        let gyro_norm = gyro_phone.norm();

        // 1. Static gravity vector (v == 0): Z_b = g_p / ||g_p||.
        if gyro_norm < 0.06 && (accel_norm - GRAVITY_MPS2).abs() < 0.45 {
            self.gravity_accumulator += accel_phone;
            self.static_sample_count += 1;

            if self.static_sample_count >= 48 {
                let avg_g = self.gravity_accumulator.normalized(GRAVITY_EPS);
                if !self.gravity_aligned {
                    self.z_bike_in_phone = avg_g;
                    self.gravity_aligned = true;
                } else {
                    // Soft exponential update, so a suspension squat does not
                    // rotate the whole cluster.
                    self.z_bike_in_phone = (self.z_bike_in_phone.scaled(0.96) + avg_g.scaled(0.04))
                        .normalized(GRAVITY_EPS);
                }
                self.gravity_accumulator = Vec3d::ZERO;
                self.static_sample_count = 0;
                self.rebuild_orthonormal_matrix();
            }
        }

        // 2. Dynamic forward acceleration (PCA).
        if self.gravity_aligned && current_speed_ms > 1.2 && gyro_norm < 0.18 {
            let vertical_component = accel_phone.dot(self.z_bike_in_phone);
            let a_horiz = accel_phone - self.z_bike_in_phone.scaled(vertical_component);
            let horiz_mag = a_horiz.norm();

            if horiz_mag > 1.1 && horiz_mag < 14.0 {
                self.horizontal_accel_covariance
                    .add_scaled_outer_product(a_horiz, 1.0);
                self.dynamic_pca_sample_count += 1;

                if horiz_mag > 1.5 {
                    self.forward_direction_sign_accumulator += a_horiz;
                }

                if self.dynamic_pca_sample_count >= 60 {
                    let mut principal_axis = self
                        .horizontal_accel_covariance
                        .largest_eigenvector_symmetric(25);
                    if principal_axis.norm_squared() > 0.5 {
                        if self.forward_direction_sign_accumulator.norm_squared() > 0.1 {
                            if principal_axis.dot(self.forward_direction_sign_accumulator) < 0.0 {
                                principal_axis = principal_axis.scaled(-1.0);
                            }
                        } else if principal_axis.dot(self.x_bike_in_phone) < 0.0 {
                            principal_axis = principal_axis.scaled(-1.0);
                        }

                        self.x_bike_in_phone = principal_axis.normalized(GRAVITY_EPS);
                        self.forward_pca_aligned = true;
                        self.rebuild_orthonormal_matrix();
                    }
                }
            }
        }
    }

    fn rebuild_orthonormal_matrix(&mut self) {
        self.z_bike_in_phone = self.z_bike_in_phone.normalized(GRAVITY_EPS);
        if self.z_bike_in_phone.norm_squared() < 0.5 {
            self.z_bike_in_phone = Vec3d::new(0.0, 0.9659, 0.2588);
        }

        let mut x_ortho = self.x_bike_in_phone
            - self
                .z_bike_in_phone
                .scaled(self.x_bike_in_phone.dot(self.z_bike_in_phone));
        if x_ortho.norm_squared() < 1e-6 {
            let fallback = if self.z_bike_in_phone.z.abs() < 0.8 {
                Vec3d::new(0.0, 0.0, 1.0)
            } else {
                Vec3d::new(1.0, 0.0, 0.0)
            };
            x_ortho = fallback
                - self
                    .z_bike_in_phone
                    .scaled(fallback.dot(self.z_bike_in_phone));
        }
        self.x_bike_in_phone = x_ortho.normalized(GRAVITY_EPS);

        self.y_bike_in_phone = self
            .z_bike_in_phone
            .cross(self.x_bike_in_phone)
            .normalized(GRAVITY_EPS);
        self.x_bike_in_phone = self
            .y_bike_in_phone
            .cross(self.z_bike_in_phone)
            .normalized(GRAVITY_EPS);

        self.rotation_phone_to_bike = Mat3d::from_rows(
            self.x_bike_in_phone,
            self.y_bike_in_phone,
            self.z_bike_in_phone,
        );
    }

    pub fn transform_accel_to_bike_frame(&self, accel_phone: Vec3d) -> Vec3d {
        self.rotation_phone_to_bike.multiply_vec(accel_phone)
    }

    pub fn transform_gyro_to_bike_frame(&self, gyro_phone: Vec3d) -> Vec3d {
        self.rotation_phone_to_bike.multiply_vec(gyro_phone)
    }

    pub fn rotation_phone_to_bike(&self) -> Mat3d {
        self.rotation_phone_to_bike
    }

    pub fn is_gravity_aligned(&self) -> bool {
        self.gravity_aligned
    }

    pub fn is_forward_pca_aligned(&self) -> bool {
        self.forward_pca_aligned
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn assert_orthonormal(m: Mat3d) {
        for (row, values) in m.m.iter().enumerate() {
            let r = Vec3d::new(values[0], values[1], values[2]);
            assert!((r.norm() - 1.0).abs() < 1e-9, "row {row} norm {}", r.norm());
            for (other, other_values) in m.m.iter().enumerate() {
                if row != other {
                    let o = Vec3d::new(other_values[0], other_values[1], other_values[2]);
                    assert!(r.dot(o).abs() < 1e-9, "rows {row}/{other} not orthogonal");
                }
            }
        }
    }

    #[test]
    fn the_default_mount_is_orthonormal() {
        assert_orthonormal(MountCalibrator::default().rotation_phone_to_bike());
    }

    #[test]
    fn the_bike_up_axis_maps_to_phone_z_in_the_default_mount() {
        let calibrator = MountCalibrator::default();
        let bike_up_in_phone = Vec3d::new(0.0, 0.9659, 0.2588).normalized(1e-9);
        let mapped = calibrator.transform_accel_to_bike_frame(bike_up_in_phone);
        assert!((mapped.x).abs() < 1e-6);
        assert!((mapped.y).abs() < 1e-6);
        assert!((mapped.z - 1.0).abs() < 1e-6);
    }

    #[test]
    fn forty_eight_static_samples_align_the_gravity_axis() {
        let mut calibrator = MountCalibrator::default();
        let gravity = Vec3d::new(0.0, 9.80665, 0.0);
        for _ in 0..48 {
            calibrator.ingest_imu_sample(gravity, Vec3d::ZERO, 0.0);
        }
        assert!(calibrator.is_gravity_aligned());
        assert_orthonormal(calibrator.rotation_phone_to_bike());
        let mapped = calibrator.transform_accel_to_bike_frame(gravity);
        assert!((mapped.z - 9.80665).abs() < 1e-6);
        assert!(mapped.x.abs() < 1e-6);
        assert!(mapped.y.abs() < 1e-6);
    }

    #[test]
    fn a_manual_zero_locks_the_current_accelerometer_vector() {
        let mut calibrator = MountCalibrator::default();
        calibrator.trigger_manual_zero_mount_calibration(Vec3d::new(1.0, 2.0, 9.0));
        assert!(calibrator.is_gravity_aligned());
        assert_orthonormal(calibrator.rotation_phone_to_bike());
        // A vector that is not gravity-like is rejected.
        let before = calibrator.rotation_phone_to_bike();
        calibrator.trigger_manual_zero_mount_calibration(Vec3d::new(0.0, 0.0, 0.0));
        assert_eq!(calibrator.rotation_phone_to_bike(), before);
    }

    #[test]
    fn sixty_forward_acceleration_samples_align_the_forward_axis() {
        let mut calibrator = MountCalibrator::default();
        let gravity = Vec3d::new(0.0, 9.80665, 0.0);
        for _ in 0..48 {
            calibrator.ingest_imu_sample(gravity, Vec3d::ZERO, 0.0);
        }
        // Forward acceleration in phone coordinates after the gravity align is
        // +X, with a small lateral wobble so the PCA is a real 3x3 problem.
        for i in 0..60 {
            let wobble = 0.05 * f64::from(i % 5);
            let accel = Vec3d::new(2.0, 9.80665, wobble);
            calibrator.ingest_imu_sample(accel, Vec3d::ZERO, 5.0);
        }
        assert!(calibrator.is_forward_pca_aligned());
        assert_orthonormal(calibrator.rotation_phone_to_bike());
        let forward = calibrator.transform_accel_to_bike_frame(Vec3d::new(1.0, 0.0, 0.0));
        assert!(forward.x > 0.99, "forward axis {}", forward.x);
    }
}
