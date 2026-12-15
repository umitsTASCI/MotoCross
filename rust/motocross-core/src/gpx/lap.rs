//! Lap timing over the recorded line: three sectors and a live delta.
//!
//! The timer is a state machine over `(distance along the lap, monotonic
//! clock)`. Resolving a fix into that distance is the track layer's job; this
//! module never reads a file, allocates, or asks a clock of its own, so a
//! replay and a test drive it the same way.
//!
//! A lap ends when the distance wraps: the rider crosses the line and the
//! resolved distance falls back to near zero. Two guards keep a noisy fix from
//! manufacturing laps -- the previous fix has to be at least half a lap along,
//! and the new one has to drop by at least half a lap -- and a lap that lasts
//! less than `min_lap_time_s` is counted as rejected rather than swallowed, so
//! a bad line shows up in the frame instead of quietly becoming a best lap.
//!
//! Sector and line crossings are interpolated between the two fixes that
//! straddle them. At 1 Hz a 20 m stride puts the line up to 20 m away from the
//! fix that noticed it, and rounding to that fix would charge the whole stride
//! to the lap; the interpolation assumes the rider held the same speed across
//! that one stride, which is the assumption a roadside beacon makes too.
//!
//! The delta compares the lap in progress against the best lap of the session
//! at the same distance. Inside a sector the reference moves at the best lap's
//! own average speed through that sector, so the delta is exact at every
//! sector boundary and as good as that average in between. A ghost from
//! another session would need a store, and this crate has no I/O.

/// Sectors per lap.
pub const SECTOR_COUNT: usize = 3;

/// A wrap only counts when the previous fix was at least this far along the
/// lap and the distance dropped by at least as much.
const WRAP_GUARD: f64 = 0.5;

fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

fn clamp_or(value: f64, low: f64, high: f64, fallback: f64) -> f64 {
    finite_or(value, fallback).clamp(low, high)
}

/// Where the timer splits a lap.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct LapConfig {
    /// A disabled timer answers every push with `false` and keeps its frame.
    pub enabled: bool,
    /// Length of one lap along the line, in metres.
    pub lap_length_m: f64,
    /// A lap shorter than this is a wrap of a jittered fix, not a lap.
    pub min_lap_time_s: f64,
    /// Smallest allowed distance between two sector boundaries, as a fraction
    /// of the lap.
    pub min_sector_gap: f64,
    /// The two interior boundaries as fractions of the lap, in `(0, 1)`.
    pub sector_fractions: [f64; 2],
}

impl Default for LapConfig {
    fn default() -> Self {
        Self {
            enabled: true,
            lap_length_m: 1_200.0,
            min_lap_time_s: 20.0,
            min_sector_gap: 0.15,
            sector_fractions: [1.0 / 3.0, 2.0 / 3.0],
        }
    }
}

impl LapConfig {
    /// The config with every field inside its guard band.
    ///
    /// The fractions are clamped in dependency order: the first one against
    /// the gap, the second against the first, because the pair is an interval.
    #[must_use]
    pub fn sanitized(self) -> Self {
        let min_sector_gap = clamp_or(self.min_sector_gap, 0.02, 0.45, 0.15);
        let lap_length_m = clamp_or(self.lap_length_m, 100.0, 100_000.0, 1_200.0);
        let min_lap_time_s = clamp_or(self.min_lap_time_s, 1.0, 600.0, 20.0);
        let low = clamp_or(
            self.sector_fractions[0],
            min_sector_gap,
            1.0 - min_sector_gap,
            1.0 / 3.0,
        );
        let high_floor = (low + min_sector_gap).min(1.0 - min_sector_gap);
        let high = clamp_or(
            self.sector_fractions[1],
            high_floor,
            1.0 - min_sector_gap,
            2.0 / 3.0,
        );
        Self {
            enabled: self.enabled,
            lap_length_m,
            min_lap_time_s,
            min_sector_gap,
            sector_fractions: [low, high],
        }
    }
}

/// What the cluster draws for the lap in progress.
#[derive(Debug, Clone, Copy, Default, PartialEq)]
pub struct LapFrame {
    /// Elapsed time of the lap in progress; zero until the first crossing.
    pub lap_time_s: f64,
    /// `lap_time_s` minus the best lap's time at the same distance. Positive
    /// is time lost. Only meaningful while `delta_available`.
    pub delta_s: f64,
    /// True once a best lap exists to compare against.
    pub delta_available: bool,
    /// Sector in progress, `0..SECTOR_COUNT`.
    pub sector: u8,
    /// Laps accepted since the last reset.
    pub completed_laps: u32,
    /// Wraps thrown away by a guard since the last reset.
    pub rejected_laps: u32,
    /// Last accepted lap; zero until one lands.
    pub last_lap_s: f64,
    /// Fastest accepted lap; zero until one lands.
    pub best_lap_s: f64,
    /// Sector times of the last accepted lap.
    pub last_sectors: [f64; SECTOR_COUNT],
    /// Sector times of the best lap: the delta's reference.
    pub reference_sectors: [f64; SECTOR_COUNT],
}

/// A three-sector lap timer.
#[derive(Debug, Clone)]
pub struct LapTimer {
    config: LapConfig,
    started: bool,
    armed: bool,
    prev_distance_m: f64,
    prev_time_s: f64,
    lap_start_s: f64,
    sector_start_s: f64,
    sector: u8,
    lap_sectors: [f64; SECTOR_COUNT],
    frame: LapFrame,
}

impl Default for LapTimer {
    fn default() -> Self {
        Self::new(LapConfig::default())
    }
}

impl LapTimer {
    /// A timer that splits laps by `config`, with every field sanitized.
    #[must_use]
    pub fn new(config: LapConfig) -> Self {
        Self {
            config: config.sanitized(),
            started: false,
            armed: false,
            prev_distance_m: 0.0,
            prev_time_s: 0.0,
            lap_start_s: 0.0,
            sector_start_s: 0.0,
            sector: 0,
            lap_sectors: [0.0; SECTOR_COUNT],
            frame: LapFrame::default(),
        }
    }

    /// The config in force.
    #[must_use]
    pub fn config(&self) -> LapConfig {
        self.config
    }

    /// Replace the config, keeping the accepted laps and the reference.
    ///
    /// The geometry may have changed under the lap in progress, so that lap is
    /// dropped: the timer re-arms at the next line crossing, exactly as it did
    /// on the first one.
    pub fn set_config(&mut self, config: LapConfig) {
        self.config = config.sanitized();
        self.rearm();
    }

    /// Forget everything: laps, best, reference and the fix history.
    pub fn reset(&mut self) {
        let config = self.config;
        *self = Self::new(config);
    }

    /// The frame for the lap in progress.
    #[must_use]
    pub fn frame(&self) -> LapFrame {
        self.frame
    }

    /// True once a line crossing has started the clock.
    #[must_use]
    pub fn armed(&self) -> bool {
        self.armed
    }

    /// Take one fix: distance along the lap in metres, clock in seconds.
    ///
    /// Returns `false` when the fix was ignored -- the timer is disabled, a
    /// value is not finite, the distance is negative, or the clock did not
    /// advance -- and leaves the state untouched.
    pub fn push(&mut self, distance_m: f64, time_s: f64) -> bool {
        if !self.config.enabled {
            return false;
        }
        if !distance_m.is_finite() || !time_s.is_finite() || distance_m < 0.0 {
            return false;
        }
        if !self.started {
            self.started = true;
            self.prev_distance_m = distance_m;
            self.prev_time_s = time_s;
            return true;
        }
        if time_s <= self.prev_time_s {
            return false;
        }
        let prev_d = self.prev_distance_m;
        let prev_t = self.prev_time_s;

        if self.wraps(prev_d, distance_m) {
            let lap = self.config.lap_length_m;
            let line_t = crossing_time(prev_d, prev_t, distance_m + lap, time_s, lap);
            if self.armed {
                self.close_lap(line_t);
            }
            self.open_lap(line_t);
        } else if self.armed {
            self.advance_sectors(prev_d, prev_t, distance_m, time_s);
        }

        self.prev_distance_m = distance_m;
        self.prev_time_s = time_s;
        if self.armed {
            self.refresh_frame(distance_m, time_s);
        }
        true
    }

    /// A wrap needs both ends: the rider was past half a lap, and the fix fell
    /// back by at least half a lap. A fix that merely steps back a few metres
    /// is noise, not a line.
    fn wraps(&self, prev_d: f64, distance_m: f64) -> bool {
        let half = WRAP_GUARD * self.config.lap_length_m;
        prev_d >= half && prev_d - distance_m >= half
    }

    /// Distance of a sector's end: the two fractions, then the lap itself.
    fn boundary(&self, index: u8) -> f64 {
        let lap = self.config.lap_length_m;
        match index {
            0 => lap * self.config.sector_fractions[0],
            1 => lap * self.config.sector_fractions[1],
            _ => lap,
        }
    }

    fn open_lap(&mut self, start_s: f64) {
        self.armed = true;
        self.lap_start_s = start_s;
        self.sector_start_s = start_s;
        self.sector = 0;
        self.lap_sectors = [0.0; SECTOR_COUNT];
    }

    fn close_lap(&mut self, line_t: f64) {
        let lap_s = line_t - self.lap_start_s;
        let mut sectors = self.lap_sectors;
        sectors[SECTOR_COUNT - 1] = line_t - self.sector_start_s;

        let clean = lap_s >= self.config.min_lap_time_s
            && sectors.iter().all(|s| *s > 0.0 && s.is_finite());
        if !clean {
            self.frame.rejected_laps = self.frame.rejected_laps.saturating_add(1);
            return;
        }

        self.frame.last_lap_s = lap_s;
        self.frame.last_sectors = sectors;
        self.frame.completed_laps = self.frame.completed_laps.saturating_add(1);
        if self.frame.best_lap_s <= 0.0 || lap_s < self.frame.best_lap_s {
            self.frame.best_lap_s = lap_s;
            self.frame.reference_sectors = sectors;
        }
    }

    fn advance_sectors(&mut self, prev_d: f64, prev_t: f64, distance_m: f64, time_s: f64) {
        while (self.sector as usize) < SECTOR_COUNT - 1 {
            let boundary = self.boundary(self.sector);
            if distance_m < boundary {
                break;
            }
            let cross_t = crossing_time(prev_d, prev_t, distance_m, time_s, boundary);
            self.lap_sectors[self.sector as usize] = cross_t - self.sector_start_s;
            self.sector_start_s = cross_t;
            self.sector += 1;
        }
    }

    fn refresh_frame(&mut self, distance_m: f64, time_s: f64) {
        let lap_time = (time_s - self.lap_start_s).max(0.0);
        self.frame.lap_time_s = lap_time;
        self.frame.sector = self.sector;
        let reference = self.frame.reference_sectors;
        let usable = self.frame.best_lap_s > 0.0 && reference.iter().all(|s| *s > 0.0);
        if usable {
            self.frame.delta_s = lap_time - self.reference_elapsed(distance_m);
            self.frame.delta_available = true;
        } else {
            self.frame.delta_s = 0.0;
            self.frame.delta_available = false;
        }
    }

    /// The best lap's clock at `distance_m`, moving at its own average speed
    /// through the sector that distance falls in.
    fn reference_elapsed(&self, distance_m: f64) -> f64 {
        let lap = self.config.lap_length_m;
        let b0 = lap * self.config.sector_fractions[0];
        let b1 = lap * self.config.sector_fractions[1];
        let s = self.frame.reference_sectors;
        let d = distance_m.clamp(0.0, lap);
        if d <= b0 {
            s[0] * (d / b0)
        } else if d <= b1 {
            s[0] + s[1] * ((d - b0) / (b1 - b0))
        } else {
            s[0] + s[1] + s[2] * ((d - b1) / (lap - b1))
        }
    }

    fn rearm(&mut self) {
        self.armed = false;
        self.sector = 0;
        self.lap_sectors = [0.0; SECTOR_COUNT];
        self.lap_start_s = 0.0;
        self.sector_start_s = 0.0;
        self.frame.lap_time_s = 0.0;
        self.frame.delta_s = 0.0;
        self.frame.delta_available = false;
        self.frame.sector = 0;
    }
}

/// When a rider at `prev` moved to `end` passed `target`, assuming the speed
/// held across that one stride.
fn crossing_time(prev_d: f64, prev_t: f64, end_d: f64, end_t: f64, target: f64) -> f64 {
    let span = end_d - prev_d;
    if span <= 0.0 || span.is_nan() {
        return end_t;
    }
    let frac = ((target - prev_d) / span).clamp(0.0, 1.0);
    prev_t + frac * (end_t - prev_t)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn close_to(actual: f64, expected: f64, eps: f64) {
        assert!(
            (actual - expected).abs() <= eps,
            "expected {expected}, got {actual}"
        );
    }

    fn lap_config() -> LapConfig {
        LapConfig {
            lap_length_m: 1_200.0,
            min_lap_time_s: 20.0,
            ..LapConfig::default()
        }
    }

    /// Feed fixes from `from_m` to `to_m` at a constant speed, returning the
    /// clock at the last one.
    fn ride(
        timer: &mut LapTimer,
        from_m: f64,
        to_m: f64,
        speed_ms: f64,
        start_s: f64,
        stride_m: f64,
    ) -> f64 {
        let mut d = from_m;
        loop {
            let t = start_s + (d - from_m) / speed_ms;
            assert!(timer.push(d, t));
            if d >= to_m {
                return t;
            }
            d = (d + stride_m).min(to_m);
        }
    }

    /// Hand the timer the first fix past the line at `line_s`, riding at the
    /// speed of the new lap. The fix on the line itself is the caller's last
    /// push, so this one only has to wrap.
    fn cross(timer: &mut LapTimer, line_s: f64, speed_ms: f64) -> f64 {
        let offset = 2.0;
        let t = line_s + offset / speed_ms;
        assert!(timer.push(offset, t));
        t
    }

    /// A timer that has just crossed the line at t = 60 s.
    fn armed_timer() -> LapTimer {
        let mut timer = LapTimer::new(lap_config());
        ride(&mut timer, 300.0, 1_195.0, 20.0, 0.0, 5.0);
        assert!(!timer.armed());
        assert!(timer.push(1_200.0, 60.0));
        assert!(timer.push(1.0, 60.05));
        assert!(timer.armed());
        timer
    }

    #[test]
    fn the_first_line_crossing_starts_the_clock() {
        let mut timer = LapTimer::new(lap_config());
        ride(&mut timer, 300.0, 1_195.0, 20.0, 0.0, 5.0);
        assert!(!timer.armed());
        assert_eq!(timer.frame().completed_laps, 0);
        close_to(timer.frame().lap_time_s, 0.0, 1e-12);

        assert!(timer.push(1_200.0, 60.0));
        assert!(timer.push(2.0, 60.1));
        assert!(timer.armed());
        assert_eq!(timer.frame().completed_laps, 0);
        close_to(timer.frame().lap_time_s, 0.1, 1e-9);
        assert_eq!(timer.frame().sector, 0);
        assert!(!timer.frame().delta_available);
    }

    #[test]
    fn three_sector_times_add_up_to_the_lap() {
        let mut timer = armed_timer();
        ride(&mut timer, 5.0, 1_200.0, 20.0, 60.25, 5.0);
        assert!(timer.push(2.0, 120.1));

        let frame = timer.frame();
        assert_eq!(frame.completed_laps, 1);
        assert_eq!(frame.rejected_laps, 0);
        close_to(frame.last_lap_s, 60.0, 1e-9);
        for (index, sector) in frame.last_sectors.iter().enumerate() {
            assert!((19.9..=20.1).contains(sector), "sector {index} = {sector}");
        }
        let sum: f64 = frame.last_sectors.iter().sum();
        close_to(sum, frame.last_lap_s, 1e-9);
        close_to(frame.best_lap_s, 60.0, 1e-9);
        assert_eq!(frame.reference_sectors, frame.last_sectors);
    }

    #[test]
    fn the_delta_is_negative_while_ahead_and_positive_while_behind() {
        let mut timer = armed_timer();
        ride(&mut timer, 5.0, 1_200.0, 20.0, 60.25, 5.0);
        let lap_two = cross(&mut timer, 120.0, 18.0);

        ride(&mut timer, 7.0, 600.0, 18.0, lap_two + 5.0 / 18.0, 5.0);
        let frame = timer.frame();
        assert!(frame.delta_available);
        close_to(frame.lap_time_s, 600.0 / 18.0, 1e-9);
        close_to(frame.delta_s, 600.0 / 18.0 - 30.0, 1e-9);

        ride(&mut timer, 605.0, 1_200.0, 18.0, 120.0 + 605.0 / 18.0, 5.0);
        let lap_three = cross(&mut timer, 120.0 + 1_200.0 / 18.0, 21.0);
        ride(&mut timer, 7.0, 600.0, 21.0, lap_three + 5.0 / 21.0, 5.0);
        let frame = timer.frame();
        assert!(frame.delta_available);
        close_to(frame.delta_s, 600.0 / 21.0 - 30.0, 1e-9);
        close_to(frame.best_lap_s, 60.0, 1e-9);
    }

    #[test]
    fn a_faster_lap_becomes_the_reference() {
        let mut timer = armed_timer();
        ride(&mut timer, 5.0, 1_200.0, 20.0, 60.25, 5.0);
        let lap_two = cross(&mut timer, 120.0, 21.0);
        ride(&mut timer, 7.0, 1_200.0, 21.0, lap_two + 5.0 / 21.0, 5.0);
        let lap_three = cross(&mut timer, 120.0 + 1_200.0 / 21.0, 21.0);

        let frame = timer.frame();
        assert_eq!(frame.completed_laps, 2);
        close_to(frame.best_lap_s, 1_200.0 / 21.0, 1e-9);
        close_to(frame.last_lap_s, 1_200.0 / 21.0, 1e-9);
        close_to(frame.reference_sectors[0], 400.0 / 21.0, 1e-9);

        ride(&mut timer, 7.0, 600.0, 21.0, lap_three + 5.0 / 21.0, 5.0);
        let frame = timer.frame();
        close_to(frame.delta_s, 0.0, 1e-9);
    }

    #[test]
    fn a_lap_under_the_minimum_is_rejected_not_recorded() {
        let mut timer = armed_timer();
        ride(&mut timer, 5.0, 1_195.0, 100.0, 60.09, 5.0);
        assert!(timer.push(1_200.0, 72.0));
        assert!(timer.push(2.0, 72.02));

        let frame = timer.frame();
        assert_eq!(frame.completed_laps, 0);
        assert_eq!(frame.rejected_laps, 1);
        close_to(frame.last_lap_s, 0.0, 1e-12);
        close_to(frame.best_lap_s, 0.0, 1e-12);
        assert!(!frame.delta_available);
        assert!(timer.armed());
    }

    #[test]
    fn stepping_back_near_the_line_is_not_a_lap() {
        let mut timer = armed_timer();
        ride(&mut timer, 5.0, 1_195.0, 20.0, 60.25, 5.0);
        assert!(timer.push(1_190.0, 120.0));

        let frame = timer.frame();
        assert_eq!(frame.completed_laps, 0);
        assert_eq!(frame.rejected_laps, 0);
        assert!(timer.armed());
        assert!((59.9..=60.1).contains(&frame.lap_time_s));
    }

    #[test]
    fn a_bad_fix_or_a_backwards_clock_changes_nothing() {
        let mut timer = armed_timer();
        let before = timer.frame();
        assert!(!timer.push(f64::NAN, 100.0));
        assert!(!timer.push(500.0, f64::INFINITY));
        assert!(!timer.push(500.0, 1.0));
        assert!(!timer.push(-5.0, 100.0));
        assert_eq!(timer.frame(), before);
    }

    #[test]
    fn a_sector_boundary_lands_between_the_fixes_that_straddle_it() {
        let mut timer = LapTimer::new(lap_config());
        assert!(timer.push(700.0, 0.0));
        assert!(timer.push(1_195.0, 10.0));
        assert!(timer.push(1_200.0, 10.1));
        assert!(timer.push(1.0, 10.2));
        assert!(timer.armed());

        assert!(timer.push(395.0, 29.0));
        assert!(timer.push(405.0, 31.0));
        let frame = timer.frame();
        assert_eq!(frame.sector, 1);
        close_to(frame.lap_time_s, 31.0 - 10.1, 1e-9);

        ride(&mut timer, 410.0, 1_195.0, 20.0, 31.25, 5.0);
        assert!(timer.push(1_200.0, 70.75));
        assert!(timer.push(2.0, 70.85));
        let frame = timer.frame();
        close_to(frame.last_sectors[0], 19.9, 1e-9);
        close_to(frame.last_sectors[1], 20.75, 1e-9);
        close_to(frame.last_sectors[2], 20.0, 1e-9);
        close_to(frame.last_lap_s, 60.65, 1e-9);
    }

    #[test]
    fn new_geometry_re_arms_at_the_next_crossing() {
        let mut timer = armed_timer();
        ride(&mut timer, 5.0, 1_200.0, 20.0, 60.25, 5.0);
        assert!(timer.push(2.0, 120.1));
        assert_eq!(timer.frame().completed_laps, 1);

        timer.set_config(LapConfig {
            lap_length_m: 800.0,
            ..lap_config()
        });
        assert!(!timer.armed());
        assert_eq!(timer.frame().completed_laps, 1);
        assert!(timer.frame().best_lap_s > 0.0);
        close_to(timer.frame().lap_time_s, 0.0, 1e-12);

        assert!(timer.push(500.0, 130.0));
        assert!(timer.push(5.0, 140.0 + 5.0 / 30.0));
        assert!(timer.armed());
        close_to(timer.frame().lap_time_s, 5.0 / 30.0, 1e-9);
    }

    #[test]
    fn a_disabled_timer_never_arms() {
        let mut timer = LapTimer::new(LapConfig {
            enabled: false,
            ..lap_config()
        });
        assert!(!timer.push(700.0, 0.0));
        assert!(!timer.push(10.0, 1.0));
        assert!(!timer.armed());
        assert_eq!(timer.frame(), LapFrame::default());
    }
}
