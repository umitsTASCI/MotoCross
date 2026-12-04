//! Minimal 3D vector and 3x3 matrix math for the sensor-fusion modules.
//!
//! Ported from `app/src/main/cpp/math/Matrix3x3.hpp/.cpp` with the same
//! row-major layout, the same `normalized(1e-9)` zero guard and the same Jacobi
//! sweep used by the mount calibrator's PCA. Only the operations the EKF and
//! the mount calibrator actually call are here; the C++ matrix library has
//! more surface than this crate needs.

#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct Vec3d {
    pub x: f64,
    pub y: f64,
    pub z: f64,
}

impl Vec3d {
    pub const ZERO: Self = Self {
        x: 0.0,
        y: 0.0,
        z: 0.0,
    };

    pub const fn new(x: f64, y: f64, z: f64) -> Self {
        Self { x, y, z }
    }

    pub fn dot(self, rhs: Self) -> f64 {
        self.x * rhs.x + self.y * rhs.y + self.z * rhs.z
    }

    pub fn cross(self, rhs: Self) -> Self {
        Self {
            x: self.y * rhs.z - self.z * rhs.y,
            y: self.z * rhs.x - self.x * rhs.z,
            z: self.x * rhs.y - self.y * rhs.x,
        }
    }

    pub fn norm_squared(self) -> f64 {
        self.x * self.x + self.y * self.y + self.z * self.z
    }

    pub fn norm(self) -> f64 {
        self.norm_squared().sqrt()
    }

    /// Matches `Vec3d::normalized(double eps = 1e-9)`: a vector shorter than
    /// `eps` becomes zero instead of producing NaNs.
    pub fn normalized(self, eps: f64) -> Self {
        let n = self.norm();
        if n < eps {
            return Self::ZERO;
        }
        Self {
            x: self.x / n,
            y: self.y / n,
            z: self.z / n,
        }
    }

    pub fn scaled(self, scalar: f64) -> Self {
        Self {
            x: self.x * scalar,
            y: self.y * scalar,
            z: self.z * scalar,
        }
    }
}

impl core::ops::Add for Vec3d {
    type Output = Self;
    fn add(self, rhs: Self) -> Self {
        Self {
            x: self.x + rhs.x,
            y: self.y + rhs.y,
            z: self.z + rhs.z,
        }
    }
}

impl core::ops::Sub for Vec3d {
    type Output = Self;
    fn sub(self, rhs: Self) -> Self {
        Self {
            x: self.x - rhs.x,
            y: self.y - rhs.y,
            z: self.z - rhs.z,
        }
    }
}

impl core::ops::AddAssign for Vec3d {
    fn add_assign(&mut self, rhs: Self) {
        self.x += rhs.x;
        self.y += rhs.y;
        self.z += rhs.z;
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Mat3d {
    /// Row-major: `m[row][col]`.
    pub m: [[f64; 3]; 3],
}

impl Default for Mat3d {
    fn default() -> Self {
        Self::identity()
    }
}

impl Mat3d {
    pub const fn identity() -> Self {
        Self {
            m: [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]],
        }
    }

    pub const fn zero() -> Self {
        Self { m: [[0.0; 3]; 3] }
    }

    pub const fn from_rows(r0: Vec3d, r1: Vec3d, r2: Vec3d) -> Self {
        Self {
            m: [[r0.x, r0.y, r0.z], [r1.x, r1.y, r1.z], [r2.x, r2.y, r2.z]],
        }
    }

    pub fn multiply_vec(self, v: Vec3d) -> Vec3d {
        Vec3d {
            x: self.m[0][0] * v.x + self.m[0][1] * v.y + self.m[0][2] * v.z,
            y: self.m[1][0] * v.x + self.m[1][1] * v.y + self.m[1][2] * v.z,
            z: self.m[2][0] * v.x + self.m[2][1] * v.y + self.m[2][2] * v.z,
        }
    }

    /// `self += scale * v * vᵀ`, the only matrix mutation the PCA needs.
    pub fn add_scaled_outer_product(&mut self, v: Vec3d, scale: f64) {
        self.m[0][0] += scale * v.x * v.x;
        self.m[0][1] += scale * v.x * v.y;
        self.m[0][2] += scale * v.x * v.z;
        self.m[1][0] += scale * v.y * v.x;
        self.m[1][1] += scale * v.y * v.y;
        self.m[1][2] += scale * v.y * v.z;
        self.m[2][0] += scale * v.z * v.x;
        self.m[2][1] += scale * v.z * v.y;
        self.m[2][2] += scale * v.z * v.z;
    }

    /// Jacobi eigenvector of the largest eigenvalue, exactly like
    /// `Mat3d::largestEigenvectorSymmetric(int maxSweeps = 25)`.
    pub fn largest_eigenvector_symmetric(self, max_sweeps: usize) -> Vec3d {
        let mut a = self;
        let mut v = Mat3d::identity();

        for _ in 0..max_sweeps {
            let mut p = 0usize;
            let mut q = 1usize;
            let mut max_off_diag = a.m[0][1].abs();
            if a.m[0][2].abs() > max_off_diag {
                max_off_diag = a.m[0][2].abs();
                p = 0;
                q = 2;
            }
            if a.m[1][2].abs() > max_off_diag {
                max_off_diag = a.m[1][2].abs();
                p = 1;
                q = 2;
            }

            if max_off_diag < 1e-11 {
                break;
            }

            let app = a.m[p][p];
            let aqq = a.m[q][q];
            let apq = a.m[p][q];

            let tau = (aqq - app) / (2.0 * apq);
            let t = if tau >= 0.0 {
                1.0 / (tau + (1.0 + tau * tau).sqrt())
            } else {
                -1.0 / (-tau + (1.0 + tau * tau).sqrt())
            };
            let c = 1.0 / (1.0 + t * t).sqrt();
            let s = t * c;

            a.m[p][p] = app - t * apq;
            a.m[q][q] = aqq + t * apq;
            a.m[p][q] = 0.0;
            a.m[q][p] = 0.0;

            for r in 0..3 {
                if r != p && r != q {
                    let arp = a.m[r][p];
                    let arq = a.m[r][q];
                    a.m[r][p] = c * arp - s * arq;
                    a.m[p][r] = a.m[r][p];
                    a.m[r][q] = s * arp + c * arq;
                    a.m[q][r] = a.m[r][q];
                }
            }

            for row in &mut v.m {
                let vrp = row[p];
                let vrq = row[q];
                row[p] = c * vrp - s * vrq;
                row[q] = s * vrp + c * vrq;
            }
        }

        let mut best_col = 0usize;
        let mut best_val = a.m[0][0];
        if a.m[1][1] > best_val {
            best_val = a.m[1][1];
            best_col = 1;
        }
        if a.m[2][2] > best_val {
            best_col = 2;
        }

        Vec3d::new(v.m[0][best_col], v.m[1][best_col], v.m[2][best_col]).normalized(1e-9)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_short_vector_normalizes_to_zero_instead_of_nan() {
        assert_eq!(Vec3d::new(0.0, 0.0, 0.0).normalized(1e-9), Vec3d::ZERO);
        assert_eq!(Vec3d::new(1e-12, 0.0, 0.0).normalized(1e-9), Vec3d::ZERO);
    }

    #[test]
    fn cross_product_is_right_handed() {
        let x = Vec3d::new(1.0, 0.0, 0.0);
        let y = Vec3d::new(0.0, 1.0, 0.0);
        assert_eq!(x.cross(y), Vec3d::new(0.0, 0.0, 1.0));
    }

    #[test]
    fn jacobi_finds_the_dominant_axis_of_a_diagonal_covariance() {
        let mut covariance = Mat3d::zero();
        covariance.m[0][0] = 1.0;
        covariance.m[1][1] = 9.0;
        covariance.m[2][2] = 4.0;
        let axis = covariance.largest_eigenvector_symmetric(25);
        assert!((axis.x.abs()).abs() < 1e-9);
        assert!((axis.y.abs() - 1.0).abs() < 1e-9);
        assert!(axis.z.abs() < 1e-9);
    }

    #[test]
    fn jacobi_rotates_a_correlated_covariance_onto_the_diagonal() {
        // A sample cloud elongated along (1, 1, 0).
        let mut covariance = Mat3d::zero();
        for i in 0..20 {
            let t = f64::from(i) * 0.1;
            covariance.add_scaled_outer_product(Vec3d::new(t, t, 0.0), 1.0);
        }
        let axis = covariance.largest_eigenvector_symmetric(25);
        let expected = Vec3d::new(1.0, 1.0, 0.0).normalized(1e-9);
        assert!((axis.dot(expected) - 1.0).abs() < 1e-9);
    }

    #[test]
    fn the_matrix_round_trips_a_vector() {
        let m = Mat3d::from_rows(
            Vec3d::new(1.0, 2.0, 3.0),
            Vec3d::new(4.0, 5.0, 6.0),
            Vec3d::new(7.0, 8.0, 9.0),
        );
        assert_eq!(
            m.multiply_vec(Vec3d::new(1.0, 0.0, 0.0)),
            Vec3d::new(1.0, 4.0, 7.0)
        );
    }
}
