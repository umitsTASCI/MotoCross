//! Small, dependency-free 3D math used by the sensor fusion and mount calibration.

use core::ops::{Add, Mul, Sub};

pub const GRAVITY: f64 = 9.806_65;
pub const PI: f64 = core::f64::consts::PI;

#[derive(Clone, Copy, Debug, Default, PartialEq)]
pub struct Vec3 {
    pub x: f64,
    pub y: f64,
    pub z: f64,
}

impl Vec3 {
    pub const ZERO: Self = Self {
        x: 0.0,
        y: 0.0,
        z: 0.0,
    };

    pub const fn new(x: f64, y: f64, z: f64) -> Self {
        Self { x, y, z }
    }

    pub fn norm_squared(self) -> f64 {
        self.x * self.x + self.y * self.y + self.z * self.z
    }

    pub fn norm(self) -> f64 {
        self.norm_squared().sqrt()
    }

    pub fn normalized(self) -> Self {
        let n = self.norm();
        if n > 1e-12 {
            self * (1.0 / n)
        } else {
            Self::ZERO
        }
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

    pub fn is_finite(self) -> bool {
        self.x.is_finite() && self.y.is_finite() && self.z.is_finite()
    }
}

impl Add for Vec3 {
    type Output = Self;
    fn add(self, rhs: Self) -> Self {
        Self::new(self.x + rhs.x, self.y + rhs.y, self.z + rhs.z)
    }
}

impl Sub for Vec3 {
    type Output = Self;
    fn sub(self, rhs: Self) -> Self {
        Self::new(self.x - rhs.x, self.y - rhs.y, self.z - rhs.z)
    }
}

impl Mul<f64> for Vec3 {
    type Output = Self;
    fn mul(self, rhs: f64) -> Self {
        Self::new(self.x * rhs, self.y * rhs, self.z * rhs)
    }
}

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Mat3 {
    /// Row-major storage.
    pub m: [[f64; 3]; 3],
}

impl Default for Mat3 {
    fn default() -> Self {
        Self::identity()
    }
}

impl Mat3 {
    pub const fn identity() -> Self {
        Self {
            m: [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]],
        }
    }

    pub const fn zero() -> Self {
        Self { m: [[0.0; 3]; 3] }
    }

    pub fn from_rows(r0: Vec3, r1: Vec3, r2: Vec3) -> Self {
        Self {
            m: [[r0.x, r0.y, r0.z], [r1.x, r1.y, r1.z], [r2.x, r2.y, r2.z]],
        }
    }

    pub fn multiply_vec(self, v: Vec3) -> Vec3 {
        Vec3::new(
            self.m[0][0] * v.x + self.m[0][1] * v.y + self.m[0][2] * v.z,
            self.m[1][0] * v.x + self.m[1][1] * v.y + self.m[1][2] * v.z,
            self.m[2][0] * v.x + self.m[2][1] * v.y + self.m[2][2] * v.z,
        )
    }

    pub fn add_scaled_outer_product(&mut self, v: Vec3, scale: f64) {
        let a = [v.x, v.y, v.z];
        for r in 0..3 {
            for c in 0..3 {
                self.m[r][c] += scale * a[r] * a[c];
            }
        }
    }

    /// Jacobi eigenvalue iteration; returns the normalized eigenvector of the
    /// largest eigenvalue of a symmetric matrix.
    pub fn largest_eigenvector_symmetric(self, max_sweeps: usize) -> Vec3 {
        let mut a = self;
        let mut v = Self::identity();

        for _ in 0..max_sweeps {
            let mut p = 0usize;
            let mut q = 1usize;
            let mut max_off = a.m[0][1].abs();
            if a.m[0][2].abs() > max_off {
                max_off = a.m[0][2].abs();
                p = 0;
                q = 2;
            }
            if a.m[1][2].abs() > max_off {
                max_off = a.m[1][2].abs();
                p = 1;
                q = 2;
            }
            if max_off < 1e-11 {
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

            for row in v.m.iter_mut() {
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

        Vec3::new(v.m[0][best_col], v.m[1][best_col], v.m[2][best_col]).normalized()
    }
}

pub fn clamp(v: f64, lo: f64, hi: f64) -> f64 {
    v.max(lo).min(hi)
}

pub fn finite_or(v: f64, fallback: f64) -> f64 {
    if v.is_finite() {
        v
    } else {
        fallback
    }
}

/// Smooth Hermite interpolation between 0 and 1 across `[edge0, edge1]`.
pub fn smoothstep(edge0: f64, edge1: f64, value: f64) -> f64 {
    if edge1 <= edge0 {
        return if value < edge0 { 0.0 } else { 1.0 };
    }
    let t = clamp((value - edge0) / (edge1 - edge0), 0.0, 1.0);
    t * t * (3.0 - 2.0 * t)
}

/// Exponential smoothing factor for a first-order lag with time constant `tau`.
pub fn smoothing_alpha(dt: f64, tau: f64) -> f64 {
    if dt <= 0.0 || tau <= 0.0 {
        0.0
    } else {
        1.0 - (-dt / tau).exp()
    }
}

/// Wrap an angle to `(-PI, PI]`.
pub fn wrap_pi(mut angle: f64) -> f64 {
    while angle > PI {
        angle -= 2.0 * PI;
    }
    while angle <= -PI {
        angle += 2.0 * PI;
    }
    angle
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pca_finds_dominant_axis() {
        let mut covariance = Mat3::zero();
        for i in 0..50 {
            let v = Vec3::new(1.0, 0.001 * (i as f64), 0.0);
            covariance.add_scaled_outer_product(v, 1.0);
        }
        let axis = covariance.largest_eigenvector_symmetric(30);
        assert!(axis.x.abs() > 0.99);
    }

    #[test]
    fn wrap_keeps_angles_physical() {
        assert!((wrap_pi(3.0 * PI) - PI).abs() < 1e-9);
        assert!((wrap_pi(-3.0 * PI) - PI).abs() < 1e-9);
    }
}
