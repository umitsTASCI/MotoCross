//! Sprocket and tire What-If, moved out of the JNI bridge into the core.
//!
//! ```text
//!   final_ratio    = rear / front                  final_stock = stock_rear / stock_front
//!   r_unloaded_mm  = rim_inch*25.4*0.5 + tire_width_mm*(tire_aspect_percent/100)
//!   circumference  = 2*pi*(r_unloaded_mm * squish) / 1000                  [m]
//!   wheel_rpm(g)   = redline / (primary * final_ratio * gear[g])
//!   speed(g)       = wheel_rpm(g) * circumference * 60 / 1000            [km/h]
//!   stock_top      = the same solve at the stock sprocket pair
//!   top_delta_pct  = (top_speed / stock_top - 1) * 100
//!   torque_delta%  = (final_ratio / final_stock - 1) * 100
//!   cruise_rpm(v)  = (v*1000/(60*circumference)) * primary * final_ratio * top_gear
//!   chain_delta    = ((front - stock_front) + (rear - stock_rear)) / 2
//! ```
//!
//! Signs follow the rider's hand: a **smaller front** or a **larger rear**
//! sprocket raises `final_ratio`, so `torque_delta_pct` turns positive and
//! `top_speed_delta_pct` negative. `top_speed_delta_pct` is also the
//! **speedometer deviation**: the wheel pick-up still counts the stock ratio, so
//! a bike that truly reaches `top_speed` shows `top_speed / (1 + delta/100)` on
//! the dash once the gearing changes. `chain_links_delta` is the
//! fixed-centre-distance approximation `dlinks ~= (dfront + drear)/2` — a usable
//! hint for the parts list, not a CAD result.
//!
//! The numerics are ported token-for-token from the v6
//! `BikeMechanicalProfile.theoreticalSpeedKmh` solve that lived in
//! `motocross-jni::what_if`, including its evaluation order, so the bridge keeps
//! returning bit-identical doubles. Degenerate input (no gears, non-positive
//! sprocket, zero radius, zero primary) yields the all-zero result rather than
//! an error: the MOTOR screen already renders zeros for "no profile yet".

use crate::bike::MAX_GEARS;

/// Number of `f64`s [`DrivetrainWhatIf::pack`] writes; the JNI surface reads 16.
pub const WHATIF_SLOTS: usize = 16;

/// Slot of the valid gear count.
const SLOT_GEAR_COUNT: usize = 0;
/// Slot of gear 1, with the remaining seven speeds packed behind it.
const SLOT_GEAR_SPEEDS: usize = 1;
/// Slot of the candidate top speed in km/h.
const SLOT_TOP_SPEED: usize = SLOT_GEAR_SPEEDS + MAX_GEARS;
/// Slot of the top-speed deviation versus stock, in percent.
const SLOT_TOP_SPEED_DELTA: usize = SLOT_TOP_SPEED + 1;
/// Slot of the final-drive torque deviation versus stock, in percent.
const SLOT_TORQUE_DELTA: usize = SLOT_TOP_SPEED_DELTA + 1;
/// Slot of the engine RPM at a 100 km/h cruise.
const SLOT_CRUISE_100: usize = SLOT_TORQUE_DELTA + 1;
/// Slot of the engine RPM at a 120 km/h cruise.
const SLOT_CRUISE_120: usize = SLOT_CRUISE_100 + 1;
/// Slot of the chain-length approximation, in links.
const SLOT_CHAIN_LINKS: usize = SLOT_CRUISE_120 + 1;
/// Slot of the candidate final-drive ratio `rear/front`.
const SLOT_FINAL_RATIO: usize = SLOT_CHAIN_LINKS + 1;

// The packed layout and the reader's expectation must not drift apart.
const _: () = assert!(SLOT_FINAL_RATIO + 1 == WHATIF_SLOTS);

/// The bike as built: gearing, limiter and the rear tire's unloaded geometry.
///
/// `squish` is the loaded-over-unloaded radius fraction the v6 profile stores
/// (the stock profiles use `0.92`); `tire_aspect_percent` is the sidewall
/// number as written on the tire, so `60` for a `150/60-17`.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct DrivetrainGeometry {
    /// Primary reduction `i_primary`, crank to clutch.
    pub primary_ratio: f64,
    /// Rev limiter, in engine RPM.
    pub redline_rpm: f64,
    /// Tire section width, in millimetres.
    pub tire_width_mm: f64,
    /// Tire aspect ratio, in percent of the section width.
    pub tire_aspect_percent: f64,
    /// Rim diameter, in inches.
    pub rim_inch: f64,
    /// Loaded/unloaded radius fraction.
    pub squish: f64,
}

/// A sprocket pair; the part the rider actually swaps.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Sprockets {
    /// Front (countershaft) sprocket teeth.
    pub front: i32,
    /// Rear (wheel) sprocket teeth.
    pub rear: i32,
}

impl Sprockets {
    /// Builds a sprocket pair from tooth counts.
    pub const fn new(front: i32, rear: i32) -> Self {
        Self { front, rear }
    }

    /// Final-drive ratio `rear/front`, the only place it is formed.
    fn ratio(self) -> f64 {
        f64::from(self.rear) / f64::from(self.front)
    }
}

/// Result of a What-If, in the units the MOTOR screen shows.
///
/// [`Default`] is the "nothing to show" result: zero gears, zero speeds, zero
/// deltas. [`pack`](Self::pack) turns it into the all-zero JNI array.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct DrivetrainWhatIf {
    /// Gears the answer covers, `0..=MAX_GEARS`; `0` means the input was rejected.
    pub gear_count: usize,
    /// Top speed of each gear in km/h; index `0` is first gear, unused slots stay
    /// zero.
    pub gear_speeds_kmh: [f64; MAX_GEARS],
    /// Top speed in the highest gear, in km/h.
    pub top_speed_kmh: f64,
    /// Top-speed change versus the stock pair, in percent; negative is slower.
    pub top_speed_delta_pct: f64,
    /// Final-drive torque change versus the stock pair, in percent.
    pub torque_delta_pct: f64,
    /// Engine RPM needed for a 100 km/h cruise in top gear.
    pub cruise_100_rpm: f64,
    /// Engine RPM needed for a 120 km/h cruise in top gear.
    pub cruise_120_rpm: f64,
    /// Chain-length change versus stock, in links.
    pub chain_links_delta: f64,
    /// Candidate final-drive ratio `rear/front`.
    pub final_ratio: f64,
}

impl Default for DrivetrainWhatIf {
    fn default() -> Self {
        Self {
            gear_count: 0,
            gear_speeds_kmh: [0.0; MAX_GEARS],
            top_speed_kmh: 0.0,
            top_speed_delta_pct: 0.0,
            torque_delta_pct: 0.0,
            cruise_100_rpm: 0.0,
            cruise_120_rpm: 0.0,
            chain_links_delta: 0.0,
            final_ratio: 0.0,
        }
    }
}

impl DrivetrainWhatIf {
    /// Flattens the answer into the 16-double array the bridge hands to Kotlin.
    ///
    /// Layout, fixed by `nativeWhatIf` and `EngineCalc`:
    /// `[gear_count, speed_g1..speed_g8, top_speed, top_speed_delta_pct,
    /// torque_delta_pct, cruise_100_rpm, cruise_120_rpm, chain_links_delta,
    /// final_ratio]`, with the eight speed slots zero-padded. A rejected input
    /// therefore packs to `[0.0; 16]`.
    pub fn pack(&self) -> [f64; WHATIF_SLOTS] {
        let mut out = [0.0f64; WHATIF_SLOTS];
        out[SLOT_GEAR_COUNT] = self.gear_count as f64;
        for (slot, speed) in self.gear_speeds_kmh.iter().enumerate() {
            out[SLOT_GEAR_SPEEDS + slot] = *speed;
        }
        out[SLOT_TOP_SPEED] = self.top_speed_kmh;
        out[SLOT_TOP_SPEED_DELTA] = self.top_speed_delta_pct;
        out[SLOT_TORQUE_DELTA] = self.torque_delta_pct;
        out[SLOT_CRUISE_100] = self.cruise_100_rpm;
        out[SLOT_CRUISE_120] = self.cruise_120_rpm;
        out[SLOT_CHAIN_LINKS] = self.chain_links_delta;
        out[SLOT_FINAL_RATIO] = self.final_ratio;
        out
    }
}

/// Solves the What-If for one candidate sprocket pair.
///
/// `gear_ratios` is the profile's box, gear 1 first, clipped to
/// [`MAX_GEARS`](crate::bike::MAX_GEARS); a non-positive entry leaves its slot
/// at zero speed but still counts as a gear. Returns the all-zero result when
/// the input cannot describe a bike.
pub fn compute_drivetrain_what_if(
    geometry: &DrivetrainGeometry,
    stock: Sprockets,
    candidate: Sprockets,
    gear_ratios: &[f64],
) -> DrivetrainWhatIf {
    let gears = gear_ratios.len().min(MAX_GEARS);
    if gears == 0
        || candidate.front <= 0
        || candidate.rear <= 0
        || stock.front <= 0
        || stock.rear <= 0
    {
        return DrivetrainWhatIf::default();
    }
    let final_ratio = candidate.ratio();
    let stock_final = stock.ratio();
    let r_unloaded_mm = geometry.rim_inch * 25.4 * 0.5
        + geometry.tire_width_mm * (geometry.tire_aspect_percent / 100.0);
    let circumference_m = 2.0 * std::f64::consts::PI * (r_unloaded_mm * geometry.squish) / 1000.0;
    if circumference_m <= 0.0 || geometry.primary_ratio <= 0.0 || final_ratio <= 0.0 {
        return DrivetrainWhatIf::default();
    }

    let mut gear_speeds_kmh = [0.0f64; MAX_GEARS];
    for (index, &gear) in gear_ratios.iter().take(gears).enumerate() {
        if gear <= 0.0 {
            continue;
        }
        let wheel_rpm = geometry.redline_rpm / (geometry.primary_ratio * final_ratio * gear);
        gear_speeds_kmh[index] = wheel_rpm * circumference_m * 60.0 / 1000.0;
    }
    let top_gear = gear_ratios[gears - 1];
    let top_speed = gear_speeds_kmh[gears - 1];
    let stock_top = geometry.redline_rpm / (geometry.primary_ratio * stock_final * top_gear)
        * circumference_m
        * 60.0
        / 1000.0;
    DrivetrainWhatIf {
        gear_count: gears,
        gear_speeds_kmh,
        top_speed_kmh: top_speed,
        top_speed_delta_pct: if stock_top > 0.0 {
            (top_speed / stock_top - 1.0) * 100.0
        } else {
            0.0
        },
        torque_delta_pct: (final_ratio / stock_final - 1.0) * 100.0,
        cruise_100_rpm: cruise_rpm(
            100.0,
            circumference_m,
            geometry.primary_ratio,
            final_ratio,
            top_gear,
        ),
        cruise_120_rpm: cruise_rpm(
            120.0,
            circumference_m,
            geometry.primary_ratio,
            final_ratio,
            top_gear,
        ),
        chain_links_delta: ((candidate.front - stock.front) + (candidate.rear - stock.rear)) as f64
            / 2.0,
        final_ratio,
    }
}

/// Engine RPM held in `top_gear` at `kmh` on the given circumference.
fn cruise_rpm(
    kmh: f64,
    circumference_m: f64,
    primary_ratio: f64,
    final_ratio: f64,
    top_gear: f64,
) -> f64 {
    let wheel_rpm = kmh * 1000.0 / (60.0 * circumference_m);
    wheel_rpm * primary_ratio * final_ratio * top_gear
}

#[cfg(test)]
mod tests {
    use super::*;

    const GEARS: [f64; 6] = [2.923, 2.062, 1.545, 1.3, 1.15, 1.045];

    fn profile() -> DrivetrainGeometry {
        DrivetrainGeometry {
            primary_ratio: 2.0,
            redline_rpm: 11_000.0,
            tire_width_mm: 150.0,
            tire_aspect_percent: 60.0,
            rim_inch: 17.0,
            squish: 0.92,
        }
    }

    fn stock() -> Sprockets {
        Sprockets::new(13, 45)
    }

    #[test]
    fn stock_pair_reproduces_the_v6_profile() {
        let out = compute_drivetrain_what_if(&profile(), stock(), stock(), &GEARS);
        assert_eq!(out.gear_count, 6);
        assert!(
            (out.top_speed_kmh - 161.3).abs() < 0.5,
            "top speed {}",
            out.top_speed_kmh
        );
        assert!(
            out.top_speed_delta_pct.abs() < 1e-9,
            "stock gearing must report no deviation"
        );
        assert!(
            out.torque_delta_pct.abs() < 1e-12,
            "stock gearing must report no torque change"
        );
        assert!(
            (out.cruise_100_rpm - 6819.0).abs() < 5.0,
            "cruise100 {}",
            out.cruise_100_rpm
        );
        assert!((out.chain_links_delta).abs() < 1e-12);
        assert!((out.final_ratio - 45.0 / 13.0).abs() < 1e-12);
    }

    #[test]
    fn one_extra_front_tooth_trades_torque_for_speed() {
        let base = compute_drivetrain_what_if(&profile(), stock(), stock(), &GEARS);
        let taller =
            compute_drivetrain_what_if(&profile(), stock(), Sprockets::new(14, 45), &GEARS);
        assert_eq!(taller.gear_count, 6);
        assert!(
            (taller.torque_delta_pct + 7.142_857).abs() < 1e-5,
            "torque delta {}",
            taller.torque_delta_pct
        );
        assert!(
            taller.top_speed_kmh > base.top_speed_kmh,
            "taller gearing must raise the top speed"
        );
        assert!(
            taller.top_speed_delta_pct > 0.0,
            "the dash reads a deviation once the ratio changes"
        );
        assert!((taller.chain_links_delta - 0.5).abs() < 1e-12);
    }

    #[test]
    fn taller_gearing_lowers_cruise_rpm() {
        let taller =
            compute_drivetrain_what_if(&profile(), stock(), Sprockets::new(14, 45), &GEARS);
        let stock_pair = compute_drivetrain_what_if(&profile(), stock(), stock(), &GEARS);
        assert!(taller.cruise_100_rpm < stock_pair.cruise_100_rpm);
        assert!(taller.cruise_120_rpm < stock_pair.cruise_120_rpm);
        assert!(taller.final_ratio < stock_pair.final_ratio);
        // The cruise solve and the top-speed solve share one circumference:
        // rpm * (top_speed / 100) == redline at the limiter.
        let implied_redline = stock_pair.cruise_100_rpm * stock_pair.top_speed_kmh / 100.0;
        assert!(
            (implied_redline - 11_000.0).abs() < 1e-6,
            "implied redline {}",
            implied_redline
        );
    }

    #[test]
    fn gear_speeds_rise_with_each_gear() {
        let out = compute_drivetrain_what_if(&profile(), stock(), stock(), &GEARS);
        let mut previous = 0.0;
        for (index, speed) in out.gear_speeds_kmh.iter().take(out.gear_count).enumerate() {
            assert!(
                *speed > previous,
                "gear {} is not faster than the one below",
                index + 1
            );
            previous = *speed;
        }
        assert!((out.gear_speeds_kmh[out.gear_count - 1] - out.top_speed_kmh).abs() < 1e-12);
    }

    #[test]
    fn a_dead_ratio_keeps_its_gear_but_reports_no_speed() {
        let mut gears = GEARS;
        gears[2] = 0.0;
        let out = compute_drivetrain_what_if(&profile(), stock(), stock(), &gears);
        assert_eq!(out.gear_count, 6);
        assert!((out.gear_speeds_kmh[2]).abs() < 1e-12);
        assert!(out.gear_speeds_kmh[1] > 0.0);
        assert!(out.gear_speeds_kmh[3] > 0.0);
    }

    #[test]
    fn degenerate_input_packs_to_all_zero() {
        let cases = [
            compute_drivetrain_what_if(&profile(), stock(), Sprockets::new(0, 45), &GEARS),
            compute_drivetrain_what_if(&profile(), stock(), Sprockets::new(13, -1), &GEARS),
            compute_drivetrain_what_if(&profile(), Sprockets::new(13, 0), stock(), &GEARS),
            compute_drivetrain_what_if(&profile(), stock(), stock(), &[]),
        ];
        for out in cases {
            assert_eq!(out, DrivetrainWhatIf::default());
            assert_eq!(out.pack(), [0.0; WHATIF_SLOTS]);
        }

        let mut flat = profile();
        flat.squish = 0.0;
        assert_eq!(
            compute_drivetrain_what_if(&flat, stock(), stock(), &GEARS),
            DrivetrainWhatIf::default()
        );

        let mut direct = profile();
        direct.primary_ratio = 0.0;
        assert_eq!(
            compute_drivetrain_what_if(&direct, stock(), stock(), &GEARS),
            DrivetrainWhatIf::default()
        );
    }

    #[test]
    fn pack_mirrors_the_documented_layout() {
        let out = compute_drivetrain_what_if(&profile(), stock(), Sprockets::new(14, 48), &GEARS);
        let packed = out.pack();
        assert_eq!(packed[SLOT_GEAR_COUNT], out.gear_count as f64);
        assert!((packed[SLOT_GEAR_SPEEDS] - out.gear_speeds_kmh[0]).abs() < 1e-12);
        assert!(
            (packed[SLOT_GEAR_SPEEDS + MAX_GEARS - 1] - out.gear_speeds_kmh[MAX_GEARS - 1]).abs()
                < 1e-12
        );
        assert!((packed[SLOT_TOP_SPEED] - out.top_speed_kmh).abs() < 1e-12);
        assert!((packed[SLOT_TOP_SPEED_DELTA] - out.top_speed_delta_pct).abs() < 1e-12);
        assert!((packed[SLOT_TORQUE_DELTA] - out.torque_delta_pct).abs() < 1e-12);
        assert!((packed[SLOT_CRUISE_100] - out.cruise_100_rpm).abs() < 1e-12);
        assert!((packed[SLOT_CRUISE_120] - out.cruise_120_rpm).abs() < 1e-12);
        assert!((packed[SLOT_CHAIN_LINKS] - out.chain_links_delta).abs() < 1e-12);
        assert!((packed[SLOT_FINAL_RATIO] - out.final_ratio).abs() < 1e-12);
        assert_eq!(SLOT_FINAL_RATIO + 1, WHATIF_SLOTS);
    }

    #[test]
    fn an_eight_speed_box_is_clipped_not_rejected() {
        let nine = [2.9, 2.2, 1.8, 1.5, 1.3, 1.15, 1.05, 0.98, 0.92];
        let out = compute_drivetrain_what_if(&profile(), stock(), stock(), &nine);
        assert_eq!(out.gear_count, MAX_GEARS);
        let packed = out.pack();
        assert_eq!(packed[SLOT_GEAR_COUNT], MAX_GEARS as f64);
        // The top gear is the eighth entry, not the ninth.
        assert!((out.gear_speeds_kmh[MAX_GEARS - 1] - packed[SLOT_TOP_SPEED]).abs() < 1e-12);
        assert!(out.top_speed_kmh > 0.0);
    }
}
