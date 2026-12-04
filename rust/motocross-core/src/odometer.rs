//! Mechanical odometer and trip meters.
//!
//! G-lane realism items 7 from `docs/RUST_MIGRATION.md`. A real odometer is a
//! stack of gear-driven drums: the tenths drum turns continuously with distance,
//! and every drum above it sits still until the last 10 % of the drum below has
//! turned, then rolls to the next digit. Rendering that carry — instead of just
//! printing `floor(km)` — is what makes a digital cluster read as a real one.
//!
//! Rollover happens at 999 999.9 km, exactly like a six-digit mechanical counter.

pub const DIGITS: usize = 7; // 6 km digits + the tenths drum
const MAX_KM: f64 = 999_999.9;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct OdometerFrame {
    /// Position of every drum, 0..=9.999. Integer part is the digit, fraction is
    /// the carry. Index 0 is the tenths drum (least significant).
    pub wheel_positions: [f64; DIGITS],
    /// Total distance ever travelled, km.
    pub total_km: f64,
    /// Displayed digits, least significant first (the tenths drum included).
    pub digits: [u8; DIGITS],
    pub trip_a_km: f64,
    pub trip_b_km: f64,
    pub total_rolled_over: bool,
    pub trip_a_rolled_over: bool,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Odometer {
    total_km: f64,
    trip_a_km: f64,
    trip_b_km: f64,
    rollovers: u32,
}

impl Default for Odometer {
    fn default() -> Self {
        Self::new(0.0)
    }
}

impl Odometer {
    pub fn new(total_km: f64) -> Self {
        Self {
            total_km: sanitize_km(total_km),
            trip_a_km: 0.0,
            trip_b_km: 0.0,
            rollovers: 0,
        }
    }

    pub fn total_km(&self) -> f64 {
        self.total_km
    }

    pub fn trip_a_km(&self) -> f64 {
        self.trip_a_km
    }

    pub fn trip_b_km(&self) -> f64 {
        self.trip_b_km
    }

    /// Number of complete 999 999.9 km rollovers observed. Useful for a service
    /// history that must survive the counter wrapping.
    pub fn rollovers(&self) -> u32 {
        self.rollovers
    }

    pub fn add_distance(&mut self, metres: f64) {
        if !metres.is_finite() || metres <= 0.0 {
            return;
        }
        let km = metres / 1000.0;
        self.total_km += km;
        if self.total_km >= MAX_KM {
            // A six-digit counter shows 999 999.9 and then wraps to 000000.0.
            let wraps = (self.total_km / 1_000_000.0) as u32;
            self.rollovers += wraps;
            self.total_km %= 1_000_000.0;
        }
        self.trip_a_km += km;
        if self.trip_a_km >= MAX_KM {
            self.trip_a_km %= 1_000_000.0;
        }
        self.trip_b_km += km;
        if self.trip_b_km >= MAX_KM {
            self.trip_b_km %= 1_000_000.0;
        }
    }

    pub fn reset_trip_a(&mut self) {
        self.trip_a_km = 0.0;
    }

    pub fn reset_trip_b(&mut self) {
        self.trip_b_km = 0.0;
    }

    pub fn frame(&self) -> OdometerFrame {
        OdometerFrame {
            wheel_positions: wheel_positions(self.total_km),
            digits: digits(self.total_km),
            total_km: self.total_km,
            trip_a_km: self.trip_a_km,
            trip_b_km: self.trip_b_km,
            total_rolled_over: self.rollovers > 0,
            trip_a_rolled_over: self.trip_a_km >= MAX_KM - 0.05,
        }
    }

    /// `1234.5` -> `"1234.5"`; always six digits plus the tenths drum, which is
    /// what a real six-digit cluster shows.
    pub fn format_total(&self) -> String {
        let scaled = (self.total_km * 10.0).round() as u64;
        let km = scaled / 10;
        let tenth = scaled % 10;
        format!("{km:06}.{tenth}")
    }

    pub fn format_trip(km: f64) -> String {
        let km = sanitize_km(km);
        let scaled = (km * 10.0).round() as u64;
        format!("{:03}.{:01}", scaled / 10, scaled % 10)
    }
}

fn sanitize_km(km: f64) -> f64 {
    if km.is_finite() {
        km.clamp(0.0, MAX_KM)
    } else {
        0.0
    }
}

fn digits(km: f64) -> [u8; DIGITS] {
    let units = (sanitize_km(km) * 10.0).round() as u64; // tenths of a km
    let mut out = [0u8; DIGITS];
    let mut value = units;
    for slot in out.iter_mut() {
        *slot = (value % 10) as u8;
        value /= 10;
    }
    out
}

fn wheel_positions(km: f64) -> [f64; DIGITS] {
    let km = sanitize_km(km);
    let units = km * 10.0; // tenths drum revolutions
    let mut out = [0.0f64; DIGITS];
    out[0] = units.rem_euclid(10.0);
    for (d, slot) in out.iter_mut().enumerate().skip(1) {
        let digit = (units / 10f64.powi(d as i32)).floor() % 10.0;
        if d == DIGITS - 1 {
            // The most significant drum has nothing above it to carry into.
            *slot = digit;
            continue;
        }
        let below = units / 10f64.powi(d as i32 - 1);
        let carry = (below.rem_euclid(10.0) - 9.0).clamp(0.0, 1.0);
        *slot = digit + carry;
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_new_odometer_reads_zero() {
        let odometer = Odometer::default();
        let frame = odometer.frame();
        assert_eq!(frame.digits, [0; DIGITS]);
        assert_eq!(odometer.format_total(), "000000.0");
    }

    #[test]
    fn the_tenths_drum_turns_continuously_and_the_km_drum_waits() {
        let mut odometer = Odometer::new(0.0);
        odometer.add_distance(123.4); // 12.34 tenths, i.e. 0.1234 km?
                                      // 123.4 m = 0.1234 km -> tenths drum at 1.234
        let frame = odometer.frame();
        assert!((frame.wheel_positions[0] - 1.234).abs() < 1e-6);
        // The km drum must still read 0 (digit) and not have started carrying.
        assert!((frame.wheel_positions[1] - 0.0).abs() < 1e-9);
    }

    #[test]
    fn the_km_drum_carries_only_in_the_last_tenth_of_the_drum_below() {
        let odometer = Odometer::new(0.95); // tenths drum at 9.5 of its revolution
        let frame = odometer.frame();
        // Halfway through the carry: the km drum sits at 0.5.
        assert!(frame.wheel_positions[1] > 0.4 && frame.wheel_positions[1] < 0.6);

        let odometer = Odometer::new(0.85); // 8.5 through: not yet
        let frame = odometer.frame();
        assert!(frame.wheel_positions[1] < 1e-9);
    }

    #[test]
    fn distance_reaches_total_and_both_trips() {
        let mut odometer = Odometer::new(1000.0);
        odometer.add_distance(1500.0);
        assert!((odometer.total_km() - 1001.5).abs() < 1e-9);
        assert!((odometer.trip_a_km() - 1.5).abs() < 1e-9);
        assert!((odometer.trip_b_km() - 1.5).abs() < 1e-9);

        odometer.reset_trip_a();
        assert_eq!(odometer.trip_a_km(), 0.0);
        assert!((odometer.trip_b_km() - 1.5).abs() < 1e-9);
    }

    #[test]
    fn rollover_wraps_at_six_digits_and_is_counted() {
        let mut odometer = Odometer::new(999_999.8);
        odometer.add_distance(300.0); // 0.3 km -> crosses the end
        assert!(odometer.total_km() < 1.0);
        assert_eq!(odometer.rollovers(), 1);
        assert_eq!(odometer.format_total(), "000000.1");
    }

    #[test]
    fn hostile_distance_is_ignored() {
        let mut odometer = Odometer::new(f64::NAN);
        odometer.add_distance(f64::INFINITY);
        odometer.add_distance(-5.0);
        assert_eq!(odometer.total_km(), 0.0);
    }

    #[test]
    fn formatting_pads_like_a_mechanical_counter() {
        assert_eq!(Odometer::format_trip(12.34), "012.3");
        assert_eq!(Odometer::format_trip(999.99), "1000.0");
        assert_eq!(Odometer::new(12.0).format_total(), "000012.0");
    }
}
