//! WGS84 latitude/longitude to a local East/North frame, for GPX playback.
//!
//! The bridge between a recorded track (degrees) and the dynamics that consume
//! it (metres) is one rotation of the Earth-centred frame:
//!
//! ```text
//!   N(phi)  = a / sqrt(1 - e2*sin(phi)^2)              prime-vertical radius
//!   X       = N*cos(phi)*cos(lambda)                   ECEF, metres
//!   Y       = N*cos(phi)*sin(lambda)
//!   Z       = N*(1 - e2)*sin(phi)
//!   east    = -sin(l0)*dX + cos(l0)*dY
//!   north   = -sin(p0)*cos(l0)*dX - sin(p0)*sin(l0)*dY + cos(p0)*dZ
//! ```
//!
//! `dX..dZ` are the differences from the origin and `(p0, l0)` is its latitude
//! and longitude. This is the textbook ECEF->ENU projection rather than a
//! metres-per-degree approximation, for three reasons: it is exact to the
//! chord/arc difference (relative `(dphi)^2/24`, sub-millimetre over a few
//! kilometres), the antimeridian needs no special case because `lambda` enters
//! only through `sin`/`cos`, and the cost is two `sin`, two `cos` and one
//! `sqrt` per fix.
//!
//! Altitude is ignored: both points are projected onto the ellipsoid. That
//! scales every horizontal offset by `1 + h/N` -- 0.016 % per 100 m of altitude,
//! 0.16 % at 1 km -- a uniform factor along a track, so a computed radius moves
//! by the same fraction and a segment shorter than a kilometre moves less than
//! consumer-GPS noise. It never changes a sign or a turn direction.

/// Equatorial radius of the WGS84 ellipsoid, in metres.
pub const WGS84_A_M: f64 = 6_378_137.0;

/// Flattening of the WGS84 ellipsoid, `1/298.257223563`.
pub const WGS84_F: f64 = 1.0 / 298.257_223_563;

/// First eccentricity squared, `f*(2 - f)`.
const WGS84_E2: f64 = WGS84_F * (2.0 - WGS84_F);

/// Degrees to radians.
const DEG_TO_RAD: f64 = std::f64::consts::PI / 180.0;

/// Returns `value` when it is finite, otherwise `fallback`.
fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

/// Prime-vertical radius of curvature at a given sine of latitude, in metres.
fn prime_vertical(sin_lat: f64) -> f64 {
    WGS84_A_M / (1.0 - WGS84_E2 * sin_lat * sin_lat).sqrt()
}

/// A local tangent-plane offset from a projection origin, in metres.
///
/// `east_m` grows toward the rider's right when they face north and `north_m`
/// toward true north; the frame is the usual ENU one with `up` dropped.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct EastNorth {
    /// Metres east of the origin.
    pub east_m: f64,
    /// Metres north of the origin.
    pub north_m: f64,
}

impl EastNorth {
    /// The origin itself.
    pub const ZERO: Self = Self {
        east_m: 0.0,
        north_m: 0.0,
    };

    /// Straight-line distance to `other`, in metres.
    pub fn distance_to(self, other: Self) -> f64 {
        let de = other.east_m - self.east_m;
        let dn = other.north_m - self.north_m;
        (de * de + dn * dn).sqrt()
    }
}

/// A local East/North frame anchored at one WGS84 coordinate.
///
/// The origin is sanitized once, in [`EnuProjection::new`]: a non-finite
/// latitude or longitude becomes `0`, latitude is clamped to `[-90, 90]` and
/// longitude to `[-180, 180]`. Everything a projection needs is precomputed, so
/// [`EnuProjection::project`] never repeats the origin's trigonometry.
#[derive(Debug, Clone, Copy)]
pub struct EnuProjection {
    /// Sanitized origin latitude, in degrees.
    lat0_deg: f64,
    /// Sanitized origin longitude, in degrees.
    lon0_deg: f64,
    /// Sine of the origin latitude.
    sin_lat0: f64,
    /// Cosine of the origin latitude.
    cos_lat0: f64,
    /// Sine of the origin longitude.
    sin_lon0: f64,
    /// Cosine of the origin longitude.
    cos_lon0: f64,
    /// ECEF `X` of the origin, in metres.
    x0_m: f64,
    /// ECEF `Y` of the origin, in metres.
    y0_m: f64,
    /// ECEF `Z` of the origin, in metres.
    z0_m: f64,
}

impl EnuProjection {
    /// Anchors a frame at `lat_deg`/`lon_deg`, sanitizing the origin.
    pub fn new(lat_deg: f64, lon_deg: f64) -> Self {
        let lat0_deg = finite_or(lat_deg, 0.0).clamp(-90.0, 90.0);
        let lon0_deg = finite_or(lon_deg, 0.0).clamp(-180.0, 180.0);
        let phi = lat0_deg * DEG_TO_RAD;
        let lambda = lon0_deg * DEG_TO_RAD;
        let sin_lat0 = phi.sin();
        let cos_lat0 = phi.cos();
        let sin_lon0 = lambda.sin();
        let cos_lon0 = lambda.cos();
        let n0 = prime_vertical(sin_lat0);
        Self {
            lat0_deg,
            lon0_deg,
            sin_lat0,
            cos_lat0,
            sin_lon0,
            cos_lon0,
            x0_m: n0 * cos_lat0 * cos_lon0,
            y0_m: n0 * cos_lat0 * sin_lon0,
            z0_m: n0 * (1.0 - WGS84_E2) * sin_lat0,
        }
    }

    /// The sanitized origin as `(latitude, longitude)` in degrees.
    pub fn origin_deg(&self) -> (f64, f64) {
        (self.lat0_deg, self.lon0_deg)
    }

    /// Projects a WGS84 coordinate into this frame, in metres.
    ///
    /// A non-finite `lat_deg` or `lon_deg` falls back to the origin on that
    /// axis, so a dropped fix reads as "no movement" instead of `NaN`.
    pub fn project(&self, lat_deg: f64, lon_deg: f64) -> EastNorth {
        let lat = finite_or(lat_deg, self.lat0_deg);
        let lon = finite_or(lon_deg, self.lon0_deg);
        let phi = lat * DEG_TO_RAD;
        let lambda = lon * DEG_TO_RAD;
        let sin_lat = phi.sin();
        let cos_lat = phi.cos();
        let n = prime_vertical(sin_lat);
        let dx = n * cos_lat * lambda.cos() - self.x0_m;
        let dy = n * cos_lat * lambda.sin() - self.y0_m;
        let dz = n * (1.0 - WGS84_E2) * sin_lat - self.z0_m;
        EastNorth {
            east_m: -self.sin_lon0 * dx + self.cos_lon0 * dy,
            north_m: -self.sin_lat0 * self.cos_lon0 * dx - self.sin_lat0 * self.sin_lon0 * dy
                + self.cos_lat0 * dz,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Asserts `actual` is within `tolerance` of `expected`.
    fn assert_close(actual: f64, expected: f64, tolerance: f64) {
        assert!(
            (actual - expected).abs() <= tolerance,
            "expected {expected} +/- {tolerance}, got {actual}"
        );
    }

    #[test]
    fn origin_projects_to_zero() {
        let origin = EnuProjection::new(41.0, 29.0);
        let here = origin.project(41.0, 29.0);
        assert_close(here.east_m, 0.0, 1e-9);
        assert_close(here.north_m, 0.0, 1e-9);
        assert!(here.distance_to(EastNorth::ZERO) <= 1e-9);
        assert_close(origin.origin_deg().0, 41.0, 1e-12);
        assert_close(origin.origin_deg().1, 29.0, 1e-12);
    }

    #[test]
    fn one_degree_of_latitude_is_the_meridional_arc() {
        let equator = EnuProjection::new(0.0, 0.0).project(1.0, 0.0);
        assert_close(equator.north_m, 110_568.774_824_566_64, 0.5);
        assert_close(equator.east_m, 0.0, 1e-9);

        // The same degree measured from the pole is longer: the polar radius
        // of curvature exceeds the equatorial one.
        let pole = EnuProjection::new(90.0, 0.0).project(89.0, 180.0);
        assert_close(pole.north_m, 111_688.194_355_735_89, 0.5);
        assert_close(pole.east_m, 0.0, 1e-6);
        assert!(pole.north_m > equator.north_m);
    }

    #[test]
    fn one_degree_of_longitude_shrinks_with_the_parallel() {
        let equator = EnuProjection::new(0.0, 0.0).project(0.0, 1.0);
        assert_close(equator.east_m, 111_313.839_236_676_14, 0.5);
        assert_close(equator.north_m, 0.0, 1e-9);

        // At 45 degrees the parallel is `cos(45)` as wide, and the chord dips
        // slightly below the tangent plane, so it also reads a little north.
        let mid = EnuProjection::new(45.0, 0.0).project(45.0, 1.0);
        assert_close(mid.east_m, 78_842.832_135_036_37, 0.5);
        assert_close(mid.north_m, 486.525_508_309_153_2, 0.5);
        assert!(mid.east_m < equator.east_m * 0.72);
    }

    #[test]
    fn east_and_north_follow_the_compass() {
        let origin = EnuProjection::new(41.0, 0.0);

        let north = origin.project(41.001, 0.0);
        assert_close(north.north_m, 111.053_917_531_264_72, 1e-3);
        assert_close(north.east_m, 0.0, 1e-9);

        let east = origin.project(41.0, 0.001);
        assert_close(east.east_m, 84.135_185_109_800_32, 1e-3);
        assert_close(east.north_m, 0.000_481_690_608_108_402_5, 1e-3);

        // A degree of longitude is shorter than one of latitude away from the
        // equator, and the offset is a compass vector, not a pair of signs.
        assert!(east.east_m > 0.0);
        assert!(north.north_m > east.east_m);

        let diagonal = EastNorth {
            east_m: 3.0,
            north_m: 4.0,
        };
        assert_close(diagonal.distance_to(EastNorth::ZERO), 5.0, 1e-12);
        assert_close(diagonal.distance_to(diagonal), 0.0, 1e-12);
        assert_close(origin.project(41.0, 0.0).distance_to(diagonal), 5.0, 1e-9);
    }

    #[test]
    fn non_finite_fixes_fall_back_to_the_origin() {
        let origin = EnuProjection::new(41.0, 29.0);
        for bad in [f64::NAN, f64::INFINITY, f64::NEG_INFINITY] {
            let here = origin.project(bad, bad);
            assert_close(here.east_m, 0.0, 1e-9);
            assert_close(here.north_m, 0.0, 1e-9);
        }
        let half = origin.project(41.0, f64::NAN);
        assert_close(half.east_m, 0.0, 1e-9);
        assert_close(half.north_m, 0.0, 1e-9);
    }

    #[test]
    fn the_antimeridian_is_just_another_longitude() {
        let origin = EnuProjection::new(0.0, 179.999);
        let across = origin.project(0.0, -179.999);
        assert_close(across.east_m, 222.638_981_545_148_3, 0.5);
        assert_close(across.north_m, 0.0, 1e-6);
    }

    #[test]
    fn the_origin_is_clamped_to_the_planet() {
        let clamped = EnuProjection::new(120.0, 200.0);
        assert_close(clamped.origin_deg().0, 90.0, 0.0);
        assert_close(clamped.origin_deg().1, 180.0, 0.0);
        let here = clamped.project(90.0, 180.0);
        assert_close(here.east_m, 0.0, 1e-9);
        assert_close(here.north_m, 0.0, 1e-9);

        let empty = EnuProjection::new(f64::NAN, f64::NEG_INFINITY);
        assert_close(empty.origin_deg().0, 0.0, 0.0);
        assert_close(empty.origin_deg().1, 0.0, 0.0);
    }
}
