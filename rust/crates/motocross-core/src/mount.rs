//! Automatic handlebar mount alignment (3D mount matrix).
//!
//! 1. Static gravity vector (`v = 0`): `Z_b = g_p / ||g_p||`.
//! 2. Dynamic forward acceleration (PCA): the horizontal acceleration vectors
//!    are projected onto their principal axis to find `X_b`.
//! 3. Orthonormal matrix `R_phone^bike` from `Y_b = Z_b x X_b`.

use crate::math::{Mat3, Vec3};

#[derive(Clone, Debug)]
pub struct MountCalibrator {
    z_bike_in_phone: Vec3,
    x_bike_in_phone: Vec3,
    y_bike_in_phone: Vec3,
    rotation_phone_to_bike: Mat3,

    gravity_accumulator: Vec3,
    static_sample_count: i32,
    gravity_aligned: bool,

    horizontal_accel_covariance: Mat3,
    forward_direction_sign_accumulator: Vec3,
    dynamic_pca_sample_count: i32,
    forward_pca_aligned: bool,
}

impl Default for MountCalibrator {
    fn default() -> Self {
        let mut m = Self {
            z_bike_in_phone: Vec3::new(0.0, 0.9659, 0.2588),
            x_bike_in_phone: Vec3::new(0.0, -0.2588, 0.9659),
            y_bike_in_phone: Vec3::new(-1.0, 0.0, 0.0),
            rotation_phone_to_bike: Mat3::identity(),
            gravity_accumulator: Vec3::ZERO,
            static_sample_count: 0,
            gravity_aligned: false,
            horizontal_accel_covariance: Mat3::zero(),
            forward_direction_sign_accumulator: Vec3::ZERO,
            dynamic_pca_sample_count: 0,
            forward_pca_aligned: false,
        };
        m.rebuild_orthonormal_matrix();
        m
    }
}

impl MountCalibrator {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn trigger_manual_zero(&mut self, current_phone_accel: Vec3) {
        let n = current_phone_accel.norm();
        if n > 5.0 && n < 15.0 {
            self.z_bike_in_phone = current_phone_accel.normalized();
            self.gravity_aligned = true;
            self.rebuild_orthonormal_matrix();
        }
    }

    pub fn ingest_imu_sample(
        &mut self,
        accel_phone: Vec3,
        gyro_phone: Vec3,
        current_speed_ms: f64,
    ) {
        let accel_norm = accel_phone.norm();
        let gyro_norm = gyro_phone.norm();

        if gyro_norm < 0.06 && (accel_norm - 9.80665).abs() < 0.45 {
            self.gravity_accumulator = self.gravity_accumulator + accel_phone;
            self.static_sample_count += 1;

            if self.static_sample_count >= 48 {
                let avg_g = self.gravity_accumulator.normalized();
                if !self.gravity_aligned {
                    self.z_bike_in_phone = avg_g;
                    self.gravity_aligned = true;
                } else {
                    self.z_bike_in_phone =
                        (self.z_bike_in_phone * 0.96 + avg_g * 0.04).normalized();
                }
                self.gravity_accumulator = Vec3::ZERO;
                self.static_sample_count = 0;
                self.rebuild_orthonormal_matrix();
            }
        }

        if self.gravity_aligned && current_speed_ms > 1.2 && gyro_norm < 0.18 {
            let vertical_component = accel_phone.dot(self.z_bike_in_phone);
            let a_horiz = accel_phone - self.z_bike_in_phone * vertical_component;
            let horiz_mag = a_horiz.norm();

            if horiz_mag > 1.1 && horiz_mag < 14.0 {
                self.horizontal_accel_covariance
                    .add_scaled_outer_product(a_horiz, 1.0);
                self.dynamic_pca_sample_count += 1;

                if horiz_mag > 1.5 {
                    self.forward_direction_sign_accumulator =
                        self.forward_direction_sign_accumulator + a_horiz;
                }

                if self.dynamic_pca_sample_count >= 60 {
                    let mut principal_axis = self
                        .horizontal_accel_covariance
                        .largest_eigenvector_symmetric(25);
                    if principal_axis.norm_squared() > 0.5 {
                        if self.forward_direction_sign_accumulator.norm_squared() > 0.1 {
                            if principal_axis.dot(self.forward_direction_sign_accumulator) < 0.0 {
                                principal_axis = principal_axis * -1.0;
                            }
                        } else if principal_axis.dot(self.x_bike_in_phone) < 0.0 {
                            principal_axis = principal_axis * -1.0;
                        }
                        self.x_bike_in_phone = principal_axis.normalized();
                        self.forward_pca_aligned = true;
                        self.rebuild_orthonormal_matrix();
                    }
                }
            }
        }
    }

    fn rebuild_orthonormal_matrix(&mut self) {
        self.z_bike_in_phone = self.z_bike_in_phone.normalized();
        if self.z_bike_in_phone.norm_squared() < 0.5 {
            self.z_bike_in_phone = Vec3::new(0.0, 0.9659, 0.2588);
        }

        let mut x_ortho = self.x_bike_in_phone
            - self.z_bike_in_phone * self.x_bike_in_phone.dot(self.z_bike_in_phone);
        if x_ortho.norm_squared() < 1e-6 {
            let fallback = if self.z_bike_in_phone.z.abs() < 0.8 {
                Vec3::new(0.0, 0.0, 1.0)
            } else {
                Vec3::new(1.0, 0.0, 0.0)
            };
            x_ortho = fallback - self.z_bike_in_phone * fallback.dot(self.z_bike_in_phone);
        }
        self.x_bike_in_phone = x_ortho.normalized();

        self.y_bike_in_phone = self
            .z_bike_in_phone
            .cross(self.x_bike_in_phone)
            .normalized();
        self.x_bike_in_phone = self
            .y_bike_in_phone
            .cross(self.z_bike_in_phone)
            .normalized();

        self.rotation_phone_to_bike = Mat3::from_rows(
            self.x_bike_in_phone,
            self.y_bike_in_phone,
            self.z_bike_in_phone,
        );
    }

    pub fn transform_accel_to_bike_frame(&self, accel_phone: Vec3) -> Vec3 {
        self.rotation_phone_to_bike.multiply_vec(accel_phone)
    }

    pub fn transform_gyro_to_bike_frame(&self, gyro_phone: Vec3) -> Vec3 {
        self.rotation_phone_to_bike.multiply_vec(gyro_phone)
    }

    pub fn is_gravity_aligned(&self) -> bool {
        self.gravity_aligned
    }

    pub fn is_forward_pca_aligned(&self) -> bool {
        self.forward_pca_aligned
    }

    pub fn rotation(&self) -> Mat3 {
        self.rotation_phone_to_bike
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn manual_zero_aligns_gravity() {
        let mut mount = MountCalibrator::new();
        mount.trigger_manual_zero(Vec3::new(0.0, 9.7, 0.4));
        assert!(mount.is_gravity_aligned());
        let z = mount
            .transform_accel_to_bike_frame(Vec3::new(0.0, 9.7, 0.4))
            .normalized();
        assert!(z.z > 0.99);
    }

    #[test]
    fn static_samples_align_without_manual_zero() {
        let mut mount = MountCalibrator::new();
        for _ in 0..60 {
            mount.ingest_imu_sample(Vec3::new(0.1, 9.8, 0.2), Vec3::ZERO, 0.0);
        }
        assert!(mount.is_gravity_aligned());
    }
}
