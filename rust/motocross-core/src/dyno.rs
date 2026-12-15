//! The test-run stopwatch, fed by the same 400 Hz stream.
//!
//! ```text
//!   launch       v >= launch_speed_ms, latched once per run
//!   start        t0 = clamp((v - v_nominal) / a, 0, 0.5)              [s]
//!   advance      d += 0.5*(v_prev + v)*dt                             [m]
//!                S += sin(slope)*dt                                  [s]
//!                t += dt
//!   flat         t_flat = t / (1 + g*S/(v_end - v_start))
//!   brake        armed at v >= brake_arm, runs from a <= -trigger until
//!                v <= stop_speed
//! ```
//!
//! The flat-road correction is exact for a constant grade and a constant
//! acceleration: `S = sin(slope)*t` and `dv = a*t` collapse the denominator to
//! `1 + g*sin(slope)/a`, so a climb reports the shorter time it would have taken
//! on the level and a descent the longer one. `S` integrates `sin(slope)` over
//! *time*, not over distance, which is what lets the units cancel against `dv`.
//!
//! A split opens on the sample that crosses its gate, so the speed gained since
//! the nominal gate is rolled back through the measured acceleration and added
//! to the stopwatch. That puts a 0-60 within one sample of the ideal number
//! instead of a quarter of a frame short.
//!
//! The stopwatch is fixed-size and allocation-free: `step` only copies, adds and
//! compares, never allocates, never reads a clock.

use crate::bike::GRAVITY;

/// Number of acceleration splits a run can measure.
pub const SPLIT_COUNT: usize = 4;

/// `0 -> 60 km/h`.
pub const SPLIT_0_60: usize = 0;
/// `0 -> 100 km/h`.
pub const SPLIT_0_100: usize = 1;
/// `100 -> 200 km/h`, measured from the 100 km/h crossing.
pub const SPLIT_100_200: usize = 2;
/// Standing-start distance split, 400 m by default.
pub const SPLIT_0_400M: usize = 3;

const _: () = assert!(SPLIT_0_400M + 1 == SPLIT_COUNT);

/// Gate for [`SPLIT_0_60`], `60/3.6` m/s.
pub const SPLIT_60_KMH_MS: f64 = 60.0 / 3.6;
/// Gate for [`SPLIT_0_100`] and the entry gate of [`SPLIT_100_200`].
pub const SPLIT_100_KMH_MS: f64 = 100.0 / 3.6;
/// Gate for [`SPLIT_100_200`], `200/3.6` m/s.
pub const SPLIT_200_KMH_MS: f64 = 200.0 / 3.6;

/// Longest single integration step the stopwatch will take, so a stalled frame
/// cannot teleport a split.
const MAX_STEP_S: f64 = 0.1;

/// Steepest grade the slope correction accepts, about 37 degrees.
const MAX_SLOPE_SIN: f64 = 0.6;

/// A correction that would consume more than this share of the run's energy is
/// rejected and the raw time stands.
const MIN_FLAT_DENOMINATOR: f64 = 0.2;

/// How far back a split may rewind its start from the sample that opened it.
const MAX_ROLLOUT_S: f64 = 0.5;

/// Returns `value` when it is finite, otherwise `fallback`.
fn finite_or(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

/// The `(split, gate speed)` pairs the stopwatch closes on speed alone.
const SPEED_GATES: [(usize, f64); 3] = [
    (SPLIT_0_60, SPLIT_60_KMH_MS),
    (SPLIT_0_100, SPLIT_100_KMH_MS),
    (SPLIT_100_200, SPLIT_200_KMH_MS),
];

/// One acceleration split, from its nominal gate to its target gate.
///
/// `flat_time_s` stays zero until the split closes. `slope_integral` is the
/// time-weighted `sin(grade)` of the road, in seconds.
#[derive(Debug, Clone, Copy, Default)]
pub struct Split {
    pub active: bool,
    pub finished: bool,
    pub time_s: f64,
    pub distance_m: f64,
    pub flat_time_s: f64,
    pub start_speed_ms: f64,
    pub end_speed_ms: f64,
    pub slope_integral: f64,
}

impl Split {
    /// A split that has opened, whatever it did afterwards.
    fn started(&self) -> bool {
        self.active || self.finished
    }

    /// Opens the split at `speed_ms`, rewinding `time_s` by the part of the
    /// frame that was spent below `nominal_speed_ms`.
    fn start(&mut self, nominal_speed_ms: f64, speed_ms: f64, accel_ms2: f64) {
        self.active = true;
        self.finished = false;
        self.distance_m = 0.0;
        self.start_speed_ms = speed_ms;
        self.end_speed_ms = speed_ms;
        self.slope_integral = 0.0;
        self.flat_time_s = 0.0;
        let deficit = speed_ms - nominal_speed_ms;
        let rollout = if accel_ms2 > 0.0 {
            deficit / accel_ms2
        } else {
            0.0
        };
        self.time_s = if rollout.is_finite() {
            rollout.clamp(0.0, MAX_ROLLOUT_S)
        } else {
            0.0
        };
    }

    /// Folds one sample into the split: trapezoid distance, slope over time.
    fn advance(&mut self, speed_ms: f64, slope_sin: f64, dt: f64) {
        if !self.active {
            return;
        }
        let mean = 0.5 * (self.end_speed_ms + speed_ms);
        self.distance_m += mean * dt;
        self.slope_integral += slope_sin * dt;
        self.time_s += dt;
        self.end_speed_ms = speed_ms;
    }

    /// Closes the split and derives the level-road time.
    fn close(&mut self, speed_ms: f64, gravity: f64) {
        if !self.active {
            return;
        }
        self.active = false;
        self.finished = true;
        self.end_speed_ms = speed_ms;
        self.time_s = self.time_s.max(0.0);
        self.flat_time_s = self.time_s;
        let delta_v = speed_ms - self.start_speed_ms;
        if delta_v > 0.0 {
            let denom = 1.0 + gravity * self.slope_integral / delta_v;
            if denom > MIN_FLAT_DENOMINATOR {
                self.flat_time_s = self.time_s / denom;
            }
        }
    }
}

/// How a run is measured.
#[derive(Debug, Clone, Copy)]
pub struct RunConfig {
    /// Speed that arms the launch latch and opens the standing splits.
    pub launch_speed_ms: f64,
    /// Length of the distance split, in metres.
    pub distance_split_m: f64,
    /// Speed the brake test arms at.
    pub brake_arm_speed_ms: f64,
    /// Speed the brake test counts as stopped.
    pub stop_speed_ms: f64,
    /// Deceleration that starts the brake measurement, in m/s^2.
    pub brake_trigger_decel: f64,
    /// Gravity the slope correction uses.
    pub gravity: f64,
}

impl Default for RunConfig {
    fn default() -> Self {
        Self {
            launch_speed_ms: 1.0,
            distance_split_m: 400.0,
            brake_arm_speed_ms: SPLIT_100_KMH_MS,
            stop_speed_ms: 0.5,
            brake_trigger_decel: 2.5,
            gravity: GRAVITY,
        }
    }
}

impl RunConfig {
    /// Replaces every non-finite field with its default and clamps the rest
    /// into a range the stopwatch can integrate.
    #[must_use]
    pub fn sanitized(self) -> Self {
        let default = Self::default();
        let stop = finite_or(self.stop_speed_ms, default.stop_speed_ms).clamp(0.0, 10.0);
        let arm = finite_or(self.brake_arm_speed_ms, default.brake_arm_speed_ms).clamp(5.0, 150.0);
        Self {
            launch_speed_ms: finite_or(self.launch_speed_ms, default.launch_speed_ms)
                .clamp(0.1, 20.0),
            distance_split_m: finite_or(self.distance_split_m, default.distance_split_m)
                .clamp(20.0, 10_000.0),
            // The arm gate has to be far enough above the stop gate that the
            // brake test cannot arm and finish inside the same frame.
            brake_arm_speed_ms: arm.max(stop + 5.0),
            stop_speed_ms: stop,
            brake_trigger_decel: finite_or(self.brake_trigger_decel, default.brake_trigger_decel)
                .clamp(0.5, 30.0),
            gravity: finite_or(self.gravity, default.gravity).clamp(0.0, 30.0),
        }
    }
}

/// A `100 -> 0` brake test, from the frame the brakes bite to the frame the
/// bike stops.
#[derive(Debug, Clone, Copy, Default)]
pub struct BrakeTest {
    /// The bike has been above the arm gate.
    pub armed: bool,
    /// The measurement is running.
    pub active: bool,
    /// The bike has stopped and the result is final.
    pub finished: bool,
    /// Speed when the brakes bit, or the peak speed seen while armed.
    pub entry_speed_ms: f64,
    pub distance_m: f64,
    pub time_s: f64,
    /// Largest deceleration seen during the stop, in m/s^2, positive.
    pub peak_decel_ms2: f64,
}

impl BrakeTest {
    /// Folds one sample in and reports whether it started or finished the
    /// measurement.
    fn update(
        &mut self,
        previous_speed_ms: f64,
        speed_ms: f64,
        accel_ms2: f64,
        dt: f64,
        config: &RunConfig,
    ) -> bool {
        if self.finished {
            return false;
        }
        if !self.armed {
            if speed_ms >= config.brake_arm_speed_ms {
                self.armed = true;
                self.entry_speed_ms = speed_ms;
            }
            return false;
        }
        if !self.active {
            if accel_ms2 <= -config.brake_trigger_decel {
                self.active = true;
                self.entry_speed_ms = speed_ms;
                self.distance_m = 0.0;
                self.time_s = 0.0;
                self.peak_decel_ms2 = -accel_ms2;
                return true;
            }
            if speed_ms > self.entry_speed_ms {
                self.entry_speed_ms = speed_ms;
            }
            return false;
        }
        self.distance_m += 0.5 * (previous_speed_ms + speed_ms) * dt;
        self.time_s += dt;
        let decel = -accel_ms2;
        if decel > self.peak_decel_ms2 {
            self.peak_decel_ms2 = decel;
        }
        if speed_ms <= config.stop_speed_ms {
            self.active = false;
            self.finished = true;
            return true;
        }
        false
    }
}

/// Everything one run measures.
#[derive(Debug, Clone, Copy, Default)]
pub struct RunSplits {
    pub splits: [Split; SPLIT_COUNT],
    pub brake: BrakeTest,
}

impl RunSplits {
    /// One split by index, or `None` when the index is out of range.
    #[must_use]
    pub fn split(&self, index: usize) -> Option<&Split> {
        self.splits.get(index)
    }

    /// True once every split and the brake test have closed.
    #[must_use]
    pub fn finished(&self) -> bool {
        self.splits.iter().all(|split| split.finished) && self.brake.finished
    }
}

/// The speed gate a split closes on, or `None` when it closes on distance.
fn gate_speed(index: usize) -> Option<f64> {
    for (slot, gate) in SPEED_GATES {
        if slot == index {
            return Some(gate);
        }
    }
    None
}

/// A whole test run: four acceleration splits and a brake test over one 400 Hz
/// stream.
///
/// State is private because the phases interlock: the launch latch opens three
/// splits exactly once, the 100-200 split only opens after the 100 km/h
/// crossing, and a closed split never reopens.
#[derive(Debug, Clone, Copy)]
pub struct PerformanceRun {
    config: RunConfig,
    launched: bool,
    elapsed_s: f64,
    distance_m: f64,
    previous_speed_ms: f64,
    splits: RunSplits,
}

impl Default for PerformanceRun {
    fn default() -> Self {
        Self {
            config: RunConfig::default(),
            launched: false,
            elapsed_s: 0.0,
            distance_m: 0.0,
            // A standing start is the natural first sample: the first `step`
            // sees zero previous speed and the trapezoid contributes nothing.
            previous_speed_ms: 0.0,
            splits: RunSplits::default(),
        }
    }
}

impl PerformanceRun {
    /// A run tuned by `config`, with every field already sanitized.
    #[must_use]
    pub fn new(config: RunConfig) -> Self {
        Self {
            config: config.sanitized(),
            ..Self::default()
        }
    }

    #[must_use]
    pub fn config(&self) -> &RunConfig {
        &self.config
    }

    /// Re-tunes the run without discarding what it has already measured.
    pub fn set_config(&mut self, config: RunConfig) {
        self.config = config.sanitized();
    }

    /// Clears every result and keeps the configuration.
    pub fn reset(&mut self) {
        *self = Self {
            config: self.config,
            ..Self::default()
        };
    }

    #[must_use]
    pub fn elapsed_s(&self) -> f64 {
        self.elapsed_s
    }

    #[must_use]
    pub fn distance_m(&self) -> f64 {
        self.distance_m
    }

    #[must_use]
    pub fn launched(&self) -> bool {
        self.launched
    }

    #[must_use]
    pub fn finished(&self) -> bool {
        self.splits.finished()
    }

    #[must_use]
    pub fn snapshot(&self) -> RunSplits {
        self.splits
    }

    #[must_use]
    pub fn split(&self, index: usize) -> Option<&Split> {
        self.splits.split(index)
    }

    #[must_use]
    pub fn brake(&self) -> &BrakeTest {
        &self.splits.brake
    }

    /// Folds one 400 Hz sample in and reports whether a split or the brake test
    /// closed on it.
    ///
    /// A non-finite or negative speed is rejected outright, as is a `dt` that
    /// is not strictly positive; `dt` is then clamped so a stalled frame cannot
    /// teleport a split past its gate.
    pub fn step(&mut self, speed_ms: f64, accel_ms2: f64, slope_sin: f64, dt: f64) -> bool {
        if !speed_ms.is_finite() || speed_ms < 0.0 {
            return false;
        }
        if !dt.is_finite() || dt <= 0.0 {
            return false;
        }
        let dt = dt.min(MAX_STEP_S);
        let slope = if slope_sin.is_finite() {
            slope_sin.clamp(-MAX_SLOPE_SIN, MAX_SLOPE_SIN)
        } else {
            0.0
        };
        let config = self.config;
        // The caller's acceleration is authoritative when it is usable; the
        // differentiated speed is the fallback for a frame that has none.
        let derived = (speed_ms - self.previous_speed_ms) / dt;
        let accel = if accel_ms2.is_finite() {
            accel_ms2
        } else {
            derived
        };

        self.elapsed_s += dt;
        self.distance_m += 0.5 * (self.previous_speed_ms + speed_ms) * dt;

        let mut closed = false;

        // Advance what is already running, then close what this sample reached.
        for (index, split) in self.splits.splits.iter_mut().enumerate() {
            if !split.active {
                continue;
            }
            let reached = match gate_speed(index) {
                Some(gate) => speed_ms >= gate,
                None => self.distance_m >= config.distance_split_m,
            };
            split.advance(speed_ms, slope, dt);
            if reached {
                split.close(speed_ms, config.gravity);
                closed = true;
            }
        }

        // The launch opens the three standing splits on the same sample, each
        // rewinding the part of the frame it spent below its own gate.
        if !self.launched && speed_ms >= config.launch_speed_ms {
            self.launched = true;
            for index in [SPLIT_0_60, SPLIT_0_100, SPLIT_0_400M] {
                let split = &mut self.splits.splits[index];
                if !split.started() {
                    split.start(0.0, speed_ms, accel);
                }
            }
        }
        if self.launched && speed_ms >= SPLIT_100_KMH_MS {
            let split = &mut self.splits.splits[SPLIT_100_200];
            if !split.started() {
                // A flying start measures from the crossing, so the clock
                // begins at zero rather than being rewound.
                split.start(speed_ms, speed_ms, accel);
            }
        }

        if self
            .splits
            .brake
            .update(self.previous_speed_ms, speed_ms, accel, dt, &config)
        {
            closed = true;
        }

        self.previous_speed_ms = speed_ms;
        closed
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// One 400 Hz frame.
    const DT: f64 = 0.005;
    /// Steps a helper may take before it counts as stuck.
    const GUARD: usize = 400_000;

    fn close_to(actual: f64, expected: f64, tolerance: f64) {
        assert!(
            (actual - expected).abs() <= tolerance,
            "expected {expected} +/- {tolerance}, got {actual}"
        );
    }

    /// Drives `run` from `start` to `target` m/s at `accel`, braking when the
    /// target is below the start.
    fn drive(run: &mut PerformanceRun, start: f64, target: f64, accel: f64, slope: f64) {
        let direction = if target >= start { 1.0 } else { -1.0 };
        let mut speed = start;
        let mut steps = 0;
        while (target - speed) * direction > 0.0 {
            speed += direction * accel * DT;
            if (target - speed) * direction < 0.0 {
                speed = target;
            }
            run.step(speed, direction * accel, slope, DT);
            steps += 1;
            assert!(steps < GUARD, "drive never reached {target} m/s");
        }
    }

    fn accelerate(run: &mut PerformanceRun, start: f64, target: f64) {
        drive(run, start, target, 5.0, 0.0);
    }

    /// Holds a standing start at `accel` until the distance split closes and
    /// returns the speed it closed at.
    fn run_to_distance(run: &mut PerformanceRun, accel: f64) -> f64 {
        let mut speed = 0.0;
        let mut steps = 0;
        while !run.split(SPLIT_0_400M).is_some_and(|split| split.finished) {
            speed += accel * DT;
            run.step(speed, accel, 0.0, DT);
            steps += 1;
            assert!(steps < GUARD, "run never reached the distance gate");
        }
        speed
    }

    /// Stops a finished acceleration run at `accel`.
    fn brake_to_stop(run: &mut PerformanceRun, start: f64) {
        drive(run, start, 0.0, 8.0, 0.0);
    }

    fn split(run: &PerformanceRun, index: usize) -> Split {
        *run.split(index).expect("split index is in range")
    }

    fn zero_to_sixty(slope: f64) -> Split {
        let mut run = PerformanceRun::default();
        drive(&mut run, 0.0, SPLIT_60_KMH_MS, 5.0, slope);
        split(&run, SPLIT_0_60)
    }

    /// Every number a run publishes, as raw bits so a comparison is exact.
    fn fingerprint(run: &PerformanceRun) -> [u64; 16] {
        let mut values = [0.0; 16];
        for (index, split) in run.snapshot().splits.iter().enumerate() {
            values[index * 3] = split.time_s;
            values[index * 3 + 1] = split.flat_time_s;
            values[index * 3 + 2] = split.distance_m;
        }
        let brake = run.brake();
        values[12] = brake.entry_speed_ms;
        values[13] = brake.distance_m;
        values[14] = brake.time_s;
        values[15] = brake.peak_decel_ms2;
        values.map(f64::to_bits)
    }

    #[test]
    fn standing_splits_measure_ideal_times() {
        let mut run = PerformanceRun::default();
        accelerate(&mut run, 0.0, SPLIT_200_KMH_MS);

        close_to(split(&run, SPLIT_0_60).time_s, 3.335, 0.01);
        close_to(split(&run, SPLIT_0_100).time_s, 5.56, 0.01);
        close_to(split(&run, SPLIT_100_200).time_s, 5.555, 0.01);
        // A 0-200 pull stops near 309 m, so the distance split is still open.
        assert!(split(&run, SPLIT_0_400M).active);
        assert!(!split(&run, SPLIT_0_400M).finished);
    }

    #[test]
    fn slope_changes_only_the_flat_time() {
        let level = zero_to_sixty(0.0);
        let uphill = zero_to_sixty(0.05);
        let downhill = zero_to_sixty(-0.05);

        // The stopwatch integrates dt, so the grade cannot move it at all, and
        // on the level the correction is the identity.
        assert_eq!(level.time_s.to_bits(), uphill.time_s.to_bits());
        assert_eq!(level.time_s.to_bits(), downhill.time_s.to_bits());
        assert_eq!(level.flat_time_s.to_bits(), level.time_s.to_bits());

        close_to(uphill.flat_time_s, 3.037, 0.001);
        close_to(downhill.flat_time_s, 3.697, 0.001);
        assert!(uphill.flat_time_s < level.time_s);
        assert!(downhill.flat_time_s > level.time_s);
    }

    #[test]
    fn brake_test_measures_from_the_bite() {
        let mut run = PerformanceRun::default();
        accelerate(&mut run, 0.0, SPLIT_100_KMH_MS);
        assert!(run.brake().armed);
        assert!(!run.brake().active);
        close_to(run.brake().entry_speed_ms, SPLIT_100_KMH_MS, 1e-9);

        brake_to_stop(&mut run, SPLIT_100_KMH_MS);
        let brake = run.brake();
        assert!(brake.finished);
        assert!(!brake.active);
        close_to(brake.entry_speed_ms, 27.7378, 0.001);
        close_to(brake.time_s, 3.405, 0.001);
        close_to(brake.distance_m, 48.07, 0.05);
        close_to(brake.peak_decel_ms2, 8.0, 1e-12);
    }

    #[test]
    fn closed_results_survive_later_samples() {
        let mut run = PerformanceRun::default();
        let speed = run_to_distance(&mut run, 5.0);
        brake_to_stop(&mut run, speed);
        assert!(run.finished());
        close_to(split(&run, SPLIT_0_400M).time_s, 12.65, 0.01);
        let before = fingerprint(&run);

        for _ in 0..16 {
            run.step(0.0, 0.0, 0.3, DT);
        }
        assert_eq!(before, fingerprint(&run));

        run.reset();
        assert!(!run.launched());
        assert!(!run.brake().armed);
        assert_eq!(split(&run, SPLIT_0_60).time_s.to_bits(), 0.0_f64.to_bits());

        let speed = run_to_distance(&mut run, 5.0);
        brake_to_stop(&mut run, speed);
        assert_eq!(before, fingerprint(&run));
    }

    #[test]
    fn unusable_samples_are_ignored() {
        let mut run = PerformanceRun::default();
        run.step(f64::NAN, 5.0, 0.0, DT);
        run.step(-1.0, 5.0, 0.0, DT);
        run.step(20.0, 5.0, 0.0, 0.0);
        run.step(20.0, 5.0, 0.0, f64::NAN);
        assert_eq!(run.elapsed_s().to_bits(), 0.0_f64.to_bits());
        assert_eq!(run.distance_m().to_bits(), 0.0_f64.to_bits());
        assert!(!run.launched());

        // A stalled frame cannot teleport a split: `dt` is clamped to 100 ms.
        run.step(20.0, 5.0, 0.0, 1.0);
        close_to(run.elapsed_s(), MAX_STEP_S, 1e-12);
        assert!(run.launched());

        // A frame without an acceleration is differentiated instead: 0.15 m/s
        // after one 5 ms frame is 30 m/s^2, so the launch rewinds the whole
        // frame it spent below its own 0.1 m/s gate.
        let mut fallback = PerformanceRun::new(RunConfig {
            launch_speed_ms: 0.1,
            ..RunConfig::default()
        });
        fallback.step(0.15, f64::NAN, 0.0, DT);
        close_to(split(&fallback, SPLIT_0_60).time_s, DT, 1e-12);
    }

    #[test]
    fn config_is_sanitized_on_the_way_in() {
        let run = PerformanceRun::new(RunConfig {
            launch_speed_ms: f64::NAN,
            distance_split_m: -5.0,
            brake_arm_speed_ms: 200.0,
            stop_speed_ms: -1.0,
            brake_trigger_decel: f64::INFINITY,
            gravity: f64::NAN,
        });
        let config = run.config();
        close_to(config.launch_speed_ms, 1.0, 1e-12);
        close_to(config.distance_split_m, 20.0, 1e-12);
        close_to(config.stop_speed_ms, 0.0, 1e-12);
        close_to(config.brake_arm_speed_ms, 150.0, 1e-12);
        close_to(config.brake_trigger_decel, 2.5, 1e-12);
        close_to(config.gravity, GRAVITY, 1e-12);
    }
}
