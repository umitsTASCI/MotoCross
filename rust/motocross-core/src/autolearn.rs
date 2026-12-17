//! Gear Auto-Learn: the wizard that turns a real ride into ratios.
//!
//! ```text
//!   k_i      = rpm / speed_ms                     rpm per metre per second
//!   gate     : |k - mean_i| <= max_ratio_spread * mean_i
//!   mean_i   , var_i  : Welford update on accepted k
//!   S        = sum(b_i * mean_i) / sum(b_i * b_i)  b_i = factory ratio of gear i
//!   ratio_i  = mean_i / S                          reproduces b_i on a perfect ride
//! ```
//!
//! The rider selects a gear and holds it; every engaged, clutch-out sample above
//! `min_speed_ms` and inside the RPM window contributes to the gear the box
//! reports, not to a "current target" the UI guessed. The wizard therefore fills
//! gear cells in whatever order the ride visits them and only resolves once
//! every gear it asked for is either learned or explicitly skipped.
//!
//! The gate compares each sample with the running mean, so a missed shift or a
//! wheelspin spike is counted and dropped instead of dragging the mean. The
//! least-squares scale `S` is what keeps the result in the factory's units: a
//! ratio is only meaningful relative to the primary, final and tyre numbers the
//! profile already carries, and normalising by the factory table means a perfect
//! ride leaves `gear_ratios` untouched.
//!
//! There is deliberately no per-gear timeout. A wizard that skipped gear six
//! because twenty seconds passed would throw away the gear the rider has simply
//! not reached yet; `skip_current_gear` is the only way a gear is abandoned, and
//! the UI owns that decision.

use crate::bike::{BikeConfig, MAX_GEARS};
use crate::gearbox::TransmissionState;

/// Ratio bounds shared with `BikeConfig::sanitized`.
const MIN_RATIO: f64 = 0.2;
const MAX_RATIO: f64 = 4.0;

/// Sampling hygiene. The wizard counts samples, not seconds, so `dt` never
/// reaches it; the bounds are kept for the bridges that reject a stalled feed.
const MIN_SAMPLES_PER_GEAR: u16 = 8;
const MAX_SAMPLES_PER_GEAR: u16 = 400;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct GearLearnConfig {
    /// Inert until a caller turns the wizard on.
    pub enabled: bool,
    /// Gears to learn; clamped again to `BikeConfig::max_gears()` at `start`.
    pub learn_gears: u8,
    pub min_samples_per_gear: u16,
    pub min_gears_learned: u8,
    pub min_speed_ms: f64,
    pub max_speed_ms: f64,
    pub min_rpm: f64,
    pub max_rpm: f64,
    /// Half-width of the acceptance band, as a fraction of the running mean.
    /// The same number turns the observed spread into `confidence`.
    pub max_ratio_spread: f64,
}

impl Default for GearLearnConfig {
    fn default() -> Self {
        Self {
            enabled: false,
            learn_gears: 6,
            min_samples_per_gear: 40,
            min_gears_learned: 2,
            min_speed_ms: 3.0,
            max_speed_ms: 90.0,
            min_rpm: 2_000.0,
            max_rpm: 14_000.0,
            max_ratio_spread: 0.06,
        }
    }
}

impl GearLearnConfig {
    /// A config from a slider or a restored document must not be able to make
    /// the wizard learn nothing, learn nine gears, or accept a NaN band.
    pub fn sanitized(self) -> Self {
        let finite_or = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };
        let mut out = Self {
            enabled: self.enabled,
            learn_gears: self.learn_gears.clamp(1, MAX_GEARS as u8),
            min_samples_per_gear: self
                .min_samples_per_gear
                .clamp(MIN_SAMPLES_PER_GEAR, MAX_SAMPLES_PER_GEAR),
            min_gears_learned: self.min_gears_learned.clamp(1, MAX_GEARS as u8),
            min_speed_ms: finite_or(self.min_speed_ms, 3.0).clamp(1.0, 20.0),
            max_speed_ms: finite_or(self.max_speed_ms, 90.0).clamp(20.0, 160.0),
            min_rpm: finite_or(self.min_rpm, 2_000.0).clamp(800.0, 6_000.0),
            max_rpm: finite_or(self.max_rpm, 14_000.0).clamp(4_000.0, 20_000.0),
            max_ratio_spread: finite_or(self.max_ratio_spread, 0.06).clamp(0.01, 0.30),
        };
        // Keep both windows non-empty after clamping, and ask for no more
        // learned gears than the wizard is allowed to visit.
        out.max_speed_ms = out.max_speed_ms.max(out.min_speed_ms + 1.0);
        out.max_rpm = out.max_rpm.max(out.min_rpm + 500.0);
        out.min_gears_learned = out.min_gears_learned.min(out.learn_gears);
        out
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum GearLearnPhase {
    /// Nothing started, or the wizard was cancelled.
    #[default]
    Idle,
    /// Collecting samples; `GearLearnFrame::gear` is the lowest unfinished gear.
    Learning,
    /// Every gear is learned or skipped and enough of them are learned.
    Ready,
    /// `commit` wrote the ratios into the bike profile.
    Committed,
    /// Every gear resolved but too few of them were learned.
    Failed,
}

/// What the wizard shows the rider. Cheap to copy and safe to send over FFI.
#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct GearLearnFrame {
    pub phase: GearLearnPhase,
    /// Lowest gear that still needs samples, 0 when nothing is pending.
    pub gear: u8,
    pub gear_samples: u16,
    pub gears_learned: u8,
    pub gears_skipped: u8,
    /// Resolved gears over the requested ones, in `0..=1`.
    pub progress: f64,
    /// Spread confidence of `gear` in `0..=1`; 0 when it has no samples.
    pub confidence: f64,
    /// Samples thrown away by speed/RPM/gate checks.
    pub rejected_samples: u32,
}

/// One telemetry sample from the box, already in SI units.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct GearLearnInput {
    /// 1-based gear the box reports; 0 is neutral and never a sample.
    pub gear: u8,
    pub rpm: f64,
    pub speed_ms: f64,
    pub clutch_pulled: bool,
    pub state: TransmissionState,
}

impl Default for GearLearnInput {
    fn default() -> Self {
        Self {
            gear: 0,
            rpm: 0.0,
            speed_ms: 0.0,
            clutch_pulled: false,
            state: TransmissionState::Neutral,
        }
    }
}

#[derive(Debug, Clone, Copy, Default)]
struct GearCell {
    count: u16,
    /// Running mean of `k = rpm / speed_ms`.
    mean: f64,
    /// Welford's sum of squared deviations; kept so `confidence` needs no samples.
    m2: f64,
    skipped: bool,
}

#[derive(Debug, Clone)]
pub struct GearAutoLearn {
    pub config: GearLearnConfig,
    cells: [GearCell; MAX_GEARS],
    phase: GearLearnPhase,
    /// Gears this wizard was asked to learn, resolved against the bike at `start`.
    gears: u8,
    rejected_samples: u32,
    /// Scale of the committed ride: `rpm` per `m/s` per ratio unit.
    scale: f64,
}

impl Default for GearAutoLearn {
    fn default() -> Self {
        Self::new(GearLearnConfig::default())
    }
}

impl GearAutoLearn {
    pub fn new(config: GearLearnConfig) -> Self {
        Self {
            config: config.sanitized(),
            cells: [GearCell::default(); MAX_GEARS],
            phase: GearLearnPhase::Idle,
            gears: 0,
            rejected_samples: 0,
            scale: 0.0,
        }
    }

    pub fn phase(&self) -> GearLearnPhase {
        self.phase
    }

    /// Scale of the last commit, 0 before one.
    pub fn scale(&self) -> f64 {
        self.scale
    }

    pub fn set_config(&mut self, config: GearLearnConfig) {
        self.config = config.sanitized();
        if !self.config.enabled {
            self.cancel();
        }
    }

    /// Begin a fresh wizard for `bike`, capped at its gear count.
    pub fn start(&mut self, bike: &BikeConfig) -> GearLearnFrame {
        self.cancel();
        if self.config.enabled {
            self.gears = self.config.learn_gears.min(bike.max_gears() as u8).max(1);
            self.config.min_gears_learned = self.config.min_gears_learned.min(self.gears);
            self.phase = GearLearnPhase::Learning;
        }
        self.frame()
    }

    /// Drop every sample and go back to `Idle`.
    pub fn cancel(&mut self) -> GearLearnFrame {
        self.cells = [GearCell::default(); MAX_GEARS];
        self.gears = 0;
        self.rejected_samples = 0;
        self.scale = 0.0;
        self.phase = GearLearnPhase::Idle;
        self.frame()
    }

    /// Feed one sample. Anything that is not a clean, engaged, rolling gear pull
    /// is ignored without touching a cell; only the statistical gate increments
    /// `rejected_samples`.
    pub fn push(&mut self, input: GearLearnInput) -> GearLearnFrame {
        if !self.config.enabled || self.phase != GearLearnPhase::Learning {
            return self.frame();
        }
        if input.state != TransmissionState::Engaged || input.clutch_pulled {
            return self.frame();
        }
        let gear = input.gear as usize;
        if gear == 0 || gear > self.gears as usize {
            return self.frame();
        }
        let (rpm, speed) = (input.rpm, input.speed_ms);
        if !rpm.is_finite() || !speed.is_finite() {
            return self.frame();
        }
        if !(self.config.min_speed_ms..=self.config.max_speed_ms).contains(&speed)
            || !(self.config.min_rpm..=self.config.max_rpm).contains(&rpm)
        {
            return self.frame();
        }

        let k = rpm / speed;
        let cell = &mut self.cells[gear - 1];
        if cell.skipped || cell.count >= self.config.min_samples_per_gear {
            return self.frame();
        }
        if cell.count >= 2 {
            let band = self.config.max_ratio_spread * cell.mean;
            if (k - cell.mean).abs() > band {
                self.rejected_samples = self.rejected_samples.saturating_add(1);
                return self.frame();
            }
        }

        cell.count = cell.count.saturating_add(1);
        let delta = k - cell.mean;
        cell.mean += delta / cell.count as f64;
        cell.m2 += delta * (k - cell.mean);
        self.resolve();
        self.frame()
    }

    /// Abandon the lowest unfinished gear. The only way a gear is given up.
    pub fn skip_current_gear(&mut self) -> GearLearnFrame {
        if self.phase != GearLearnPhase::Learning {
            return self.frame();
        }
        let target = self.next_target();
        if target == 0 {
            return self.frame();
        }
        let cell = &mut self.cells[target as usize - 1];
        cell.skipped = true;
        cell.count = 0;
        cell.mean = 0.0;
        cell.m2 = 0.0;
        self.resolve();
        self.frame()
    }

    /// Write the learned ratios into `bike`, keeping the factory table's units.
    /// Refused unless the wizard is `Ready` and at least one gear can anchor
    /// the scale.
    pub fn commit(&mut self, bike: &mut BikeConfig) -> bool {
        if self.phase != GearLearnPhase::Ready {
            return false;
        }
        let gears = self.gears.min(bike.max_gears() as u8);
        let mut num = 0.0;
        let mut den = 0.0;
        for gear in 1..=gears {
            let cell = self.cell(gear);
            let factory = bike.gear_ratios[gear as usize - 1];
            if self.learned(gear) && factory.is_finite() && factory > 0.0 {
                num += factory * cell.mean;
                den += factory * factory;
            }
        }
        if !num.is_finite() || num <= 0.0 || den <= 0.0 {
            return false;
        }
        let scale = num / den;
        if !scale.is_finite() || scale <= 0.0 {
            return false;
        }
        for gear in 1..=gears {
            if !self.learned(gear) || self.cell(gear).mean <= 0.0 {
                continue;
            }
            bike.gear_ratios[gear as usize - 1] =
                (self.cell(gear).mean / scale).clamp(MIN_RATIO, MAX_RATIO);
        }
        self.scale = scale;
        self.phase = GearLearnPhase::Committed;
        true
    }

    /// Observed `rpm / speed_ms` for `gear`, 0 while unknown or skipped.
    pub fn rpm_per_ms(&self, gear: u8) -> f64 {
        if gear == 0 || gear > self.gears || self.cell(gear).skipped {
            return 0.0;
        }
        self.cell(gear).mean
    }

    /// `1 - relative_std / max_ratio_spread`, clamped to `0..=1`. A gear with
    /// fewer than two samples has no spread to trust yet.
    pub fn confidence(&self, gear: u8) -> f64 {
        if gear == 0 || gear > self.gears {
            return 0.0;
        }
        let cell = self.cell(gear);
        if cell.count < 2 || cell.mean <= 0.0 {
            return 0.0;
        }
        let variance = cell.m2 / (cell.count as f64 - 1.0);
        if !variance.is_finite() || variance <= 0.0 {
            return 1.0;
        }
        (1.0 - variance.sqrt() / cell.mean / self.config.max_ratio_spread).clamp(0.0, 1.0)
    }

    pub fn frame(&self) -> GearLearnFrame {
        let gear = if self.phase == GearLearnPhase::Learning {
            self.next_target()
        } else {
            0
        };
        let resolved = if self.gears == 0 {
            0
        } else {
            (1..=self.gears).filter(|g| self.done(*g)).count() as u8
        };
        GearLearnFrame {
            phase: self.phase,
            gear,
            gear_samples: if gear == 0 { 0 } else { self.cell(gear).count },
            gears_learned: self.learned_count(),
            gears_skipped: if self.gears == 0 {
                0
            } else {
                (1..=self.gears).filter(|g| self.cell(*g).skipped).count() as u8
            },
            progress: if self.gears == 0 {
                0.0
            } else {
                resolved as f64 / self.gears as f64
            },
            confidence: if gear == 0 {
                0.0
            } else {
                self.confidence(gear)
            },
            rejected_samples: self.rejected_samples,
        }
    }

    /// Callers check the gear first, so the index stays inside the array.
    fn cell(&self, gear: u8) -> &GearCell {
        &self.cells[gear as usize - 1]
    }

    fn learned(&self, gear: u8) -> bool {
        self.cell(gear).count >= self.config.min_samples_per_gear
    }

    fn done(&self, gear: u8) -> bool {
        let cell = self.cell(gear);
        cell.skipped || cell.count >= self.config.min_samples_per_gear
    }

    fn next_target(&self) -> u8 {
        (1..=self.gears).find(|gear| !self.done(*gear)).unwrap_or(0)
    }

    fn learned_count(&self) -> u8 {
        if self.gears == 0 {
            return 0;
        }
        (1..=self.gears).filter(|gear| self.learned(*gear)).count() as u8
    }

    fn resolve(&mut self) {
        if (1..=self.gears).any(|gear| !self.done(gear)) {
            return;
        }
        self.phase = if self.learned_count() >= self.config.min_gears_learned {
            GearLearnPhase::Ready
        } else {
            GearLearnPhase::Failed
        };
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Ride speed for every sample, comfortably inside the default window.
    const RIDE_SPEED: f64 = 20.0;
    /// `rpm per m/s` produced by one unit of gear ratio on the test ride.
    const FACTORY_SCALE: f64 = 200.0;

    fn enabled(learn_gears: u8, samples: u16) -> GearLearnConfig {
        GearLearnConfig {
            enabled: true,
            learn_gears,
            min_samples_per_gear: samples,
            ..Default::default()
        }
    }

    fn input(gear: u8, rpm: f64, speed_ms: f64) -> GearLearnInput {
        GearLearnInput {
            gear,
            rpm,
            speed_ms,
            clutch_pulled: false,
            state: TransmissionState::Engaged,
        }
    }

    /// Feed samples whose observed `rpm / speed` is `k`.
    fn feed(learn: &mut GearAutoLearn, gear: u8, k: f64, count: u16) {
        for _ in 0..count {
            learn.push(input(gear, k * RIDE_SPEED, RIDE_SPEED));
        }
    }

    #[test]
    fn a_disabled_wizard_records_nothing() {
        let bike = BikeConfig::default();
        let mut learn = GearAutoLearn::default();
        assert_eq!(learn.start(&bike).phase, GearLearnPhase::Idle);
        feed(&mut learn, 1, 500.0, 100);
        assert_eq!(learn.frame(), GearLearnFrame::default());
        assert_eq!(learn.rpm_per_ms(1).to_bits(), 0.0_f64.to_bits());

        let mut untouched = BikeConfig::default();
        assert!(!learn.commit(&mut untouched));
        assert_eq!(
            untouched.gear_ratios[0].to_bits(),
            bike.gear_ratios[0].to_bits()
        );
        assert_eq!(learn.phase(), GearLearnPhase::Idle);
    }

    #[test]
    fn a_factory_perfect_ride_learns_the_factory_ratios_back() {
        let bike = BikeConfig::default();
        let factory = bike.gear_ratios;
        let mut learn = GearAutoLearn::new(enabled(6, 8));
        assert_eq!(learn.start(&bike).gear, 1);
        for gear in 1..=6u8 {
            feed(
                &mut learn,
                gear,
                FACTORY_SCALE * factory[gear as usize - 1],
                8,
            );
        }
        let frame = learn.frame();
        assert_eq!(frame.phase, GearLearnPhase::Ready);
        assert_eq!(frame.gears_learned, 6);
        assert_eq!(frame.gears_skipped, 0);
        assert_eq!(frame.gear, 0);
        assert!((frame.progress - 1.0).abs() < 1e-12);
        assert!((learn.confidence(1) - 1.0).abs() < 1e-12);

        let mut tuned = BikeConfig::default();
        assert!(learn.commit(&mut tuned));
        assert_eq!(learn.phase(), GearLearnPhase::Committed);
        assert!((learn.scale() - FACTORY_SCALE).abs() < 1e-9);
        for gear in 0..6 {
            assert!((tuned.gear_ratios[gear] - factory[gear]).abs() < 1e-9);
        }
        // Gears the rider never reached stay exactly as they were.
        for gear in 6..MAX_GEARS {
            assert_eq!(
                tuned.gear_ratios[gear].to_bits(),
                factory[gear].to_bits(),
                "gear {}",
                gear + 1
            );
        }
        // Committing twice is refused: the ratios are already written.
        assert!(!learn.commit(&mut tuned));
    }

    #[test]
    fn one_spike_is_measured_against_the_running_mean_and_thrown_away() {
        let bike = BikeConfig::default();
        let mut learn = GearAutoLearn::new(enabled(1, 200));
        learn.start(&bike);
        feed(&mut learn, 1, 500.0, 20);
        let before = learn.rpm_per_ms(1);
        learn.push(input(1, 250.0 * RIDE_SPEED, RIDE_SPEED));
        let frame = learn.frame();
        assert_eq!(frame.rejected_samples, 1);
        assert_eq!(frame.gear_samples, 20);
        assert!((learn.rpm_per_ms(1) - before).abs() < 1e-12);
    }

    #[test]
    fn a_sample_counts_for_the_gear_the_box_reports_not_the_target() {
        let bike = BikeConfig::default();
        let mut learn = GearAutoLearn::new(enabled(3, 8));
        learn.start(&bike);
        feed(&mut learn, 3, 500.0, 8);
        let frame = learn.frame();
        assert_eq!(frame.gear, 1, "first gear is still pending");
        assert_eq!(frame.gears_learned, 1, "third gear is already done");
        assert!((frame.progress - 1.0 / 3.0).abs() < 1e-12);
    }

    #[test]
    fn skipping_a_gear_lets_the_wizard_finish_without_it() {
        // The wizard asked for six gears, the bike only has four.
        let mut bike = BikeConfig {
            gear_count: 4,
            ..BikeConfig::default()
        };
        let factory = bike.gear_ratios;
        let mut learn = GearAutoLearn::new(enabled(6, 8));
        learn.start(&bike);
        feed(&mut learn, 1, FACTORY_SCALE * factory[0], 8);
        let frame = learn.skip_current_gear();
        assert_eq!(frame.gears_skipped, 1);
        assert_eq!(frame.gear, 3, "second gear was the one skipped");
        feed(&mut learn, 3, FACTORY_SCALE * factory[2], 8);
        feed(&mut learn, 4, FACTORY_SCALE * factory[3], 8);
        let frame = learn.frame();
        assert_eq!(frame.phase, GearLearnPhase::Ready);
        assert_eq!(frame.gears_learned, 3);
        assert_eq!(frame.gears_skipped, 1);
        // A resolved wizard ignores further skips.
        assert_eq!(learn.skip_current_gear().gears_skipped, 1);

        assert!(learn.commit(&mut bike));
        assert!((bike.gear_ratios[0] - factory[0]).abs() < 1e-9);
        assert_eq!(
            bike.gear_ratios[1].to_bits(),
            factory[1].to_bits(),
            "the skipped gear keeps its factory value"
        );
        assert!((bike.gear_ratios[2] - factory[2]).abs() < 1e-9);
        assert!((bike.gear_ratios[3] - factory[3]).abs() < 1e-9);
    }

    #[test]
    fn clutch_shifts_crawling_and_nonsense_are_not_samples() {
        let bike = BikeConfig::default();
        let mut learn = GearAutoLearn::new(enabled(2, 40));
        learn.start(&bike);
        let good = input(1, 6_000.0, 15.0);
        learn.push(GearLearnInput {
            clutch_pulled: true,
            ..good
        });
        learn.push(GearLearnInput {
            state: TransmissionState::Upshift,
            ..good
        });
        learn.push(GearLearnInput {
            state: TransmissionState::ClutchIn,
            ..good
        });
        learn.push(input(1, 6_000.0, 1.0));
        learn.push(input(1, 900.0, 15.0));
        learn.push(input(1, 30_000.0, 15.0));
        learn.push(input(0, 6_000.0, 15.0));
        learn.push(input(7, 6_000.0, 15.0));
        learn.push(input(1, f64::NAN, 15.0));
        learn.push(input(1, 6_000.0, f64::NAN));
        learn.push(good);
        let frame = learn.frame();
        assert_eq!(frame.gear_samples, 1);
        assert_eq!(frame.rejected_samples, 0);
    }

    #[test]
    fn commit_refuses_until_the_wizard_is_ready() {
        let mut bike = BikeConfig::default();
        let before = bike.gear_ratios;
        let mut learn = GearAutoLearn::new(enabled(2, 40));
        assert!(!learn.commit(&mut bike));
        learn.start(&bike);
        assert!(!learn.commit(&mut bike));
        for (after, before) in bike.gear_ratios.iter().zip(before.iter()) {
            assert_eq!(after.to_bits(), before.to_bits());
        }
        assert_eq!(learn.phase(), GearLearnPhase::Learning);
    }

    #[test]
    fn a_noisy_gear_earns_a_low_confidence_and_a_thin_ride_fails() {
        let bike = BikeConfig::default();
        let mut learn = GearAutoLearn::new(GearLearnConfig {
            min_gears_learned: 3,
            ..enabled(3, 20)
        });
        learn.start(&bike);
        for i in 0..20 {
            let k = if i % 2 == 0 { 295.0 } else { 305.0 };
            learn.push(input(1, k * RIDE_SPEED, RIDE_SPEED));
        }
        let confidence = learn.confidence(1);
        assert!((0.5..0.9).contains(&confidence), "{}", confidence);

        learn.skip_current_gear();
        let frame = learn.skip_current_gear();
        assert_eq!(frame.phase, GearLearnPhase::Failed);
        assert_eq!(frame.gears_learned, 1);
        assert_eq!(frame.progress, 1.0);

        let mut frozen = bike;
        assert!(!learn.commit(&mut frozen));
        assert_eq!(learn.phase(), GearLearnPhase::Failed);
    }

    #[test]
    fn bad_config_is_sanitised_and_never_learns_more_gears_than_the_bike_has() {
        let broken = GearLearnConfig {
            learn_gears: 0,
            min_samples_per_gear: 0,
            min_gears_learned: 9,
            min_speed_ms: f64::NAN,
            max_speed_ms: -5.0,
            min_rpm: f64::INFINITY,
            max_rpm: f64::NAN,
            max_ratio_spread: 9.0,
            ..Default::default()
        }
        .sanitized();
        assert_eq!(broken.learn_gears, 1);
        assert_eq!(broken.min_samples_per_gear, MIN_SAMPLES_PER_GEAR);
        assert_eq!(broken.min_gears_learned, 1);
        assert_eq!(broken.min_speed_ms.to_bits(), 3.0_f64.to_bits());
        assert!(broken.max_speed_ms > broken.min_speed_ms);
        assert!(broken.max_rpm > broken.min_rpm);
        assert!((0.01..=0.30).contains(&broken.max_ratio_spread));
        assert!(!broken.enabled, "a fresh config stays inert");

        let bike = BikeConfig {
            gear_count: 2,
            ..BikeConfig::default()
        };
        let mut learn = GearAutoLearn::new(enabled(8, 8));
        learn.start(&bike);
        feed(&mut learn, 1, 500.0, 8);
        feed(&mut learn, 2, 400.0, 8);
        let frame = learn.frame();
        assert_eq!(frame.phase, GearLearnPhase::Ready);
        assert_eq!(frame.gears_learned, 2);
    }
}
