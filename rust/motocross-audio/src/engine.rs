//! Live engine and exhaust voice, driven by crank angle: each layout fires its
//! cylinders at fixed offsets in the 720° cycle, so the voice triggers a damped
//! pulse per firing instead of playing a sampler. Intake roar, rumble, overrun
//! crackle and rev-limiter chop sit on top, and nothing reads a clock or
//! allocates, so an instant replays sample for sample.

use crate::rng::XorShift32;
use crate::{INV_SAMPLE_RATE, TWO_PI};

/// Crank degrees in one four-stroke cycle: two revolutions.
pub const CYCLE_DEGREES: f32 = 720.0;

/// Tachometer ceiling; anything faster is clipped.
pub const MAX_RPM: f64 = 20_000.0;

/// Matches `BikeConfig::rev_limiter_rpm`, so a fresh voice chops where the ECU does.
pub const DEFAULT_REV_LIMIT_RPM: f64 = 10_500.0;

/// Below this the engine counts as stalled and the voice stays silent.
pub const STALL_RPM: f64 = 1.0;

/// The pipe cannot sing below this, so an idling single still thumps.
const PIPE_FLOOR_HZ: f32 = 72.0;

/// Rev-limiter chop rate and the fraction of the period that is cut.
const CHOP_HZ: f32 = 22.0;
const CHOP_DUTY: f32 = 0.45;

/// Peak gain of one overrun pop.
const POP_GAIN: f32 = 0.28;

/// Cylinder layout, in the order the C ABI numbers them.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Layout {
    /// One cylinder: one firing every 720°.
    Single,
    /// Parallel twin, 180° crank: evenly spaced firings.
    Twin180,
    /// Parallel twin, 270° crank: 270° then 450°.
    Twin270,
    /// Parallel twin, 360° crank: two firings back to back.
    Twin360,
    /// 90° V-twin: same firing table as the 270° parallel twin.
    VTwin,
    /// Three inline cylinders, 240° apart.
    Inline3,
    /// Four inline cylinders, 180° apart.
    Inline4,
    /// Four cylinders in a V, fired like an inline four.
    V4,
}

impl Layout {
    /// Every layout, in wire-code order.
    pub const ALL: [Layout; 8] = [
        Layout::Single,
        Layout::Twin180,
        Layout::Twin270,
        Layout::Twin360,
        Layout::VTwin,
        Layout::Inline3,
        Layout::Inline4,
        Layout::V4,
    ];

    /// Stable wire code for the FFI and the replay format.
    pub fn code(self) -> i32 {
        match self {
            Layout::Single => 0,
            Layout::Twin180 => 1,
            Layout::Twin270 => 2,
            Layout::Twin360 => 3,
            Layout::VTwin => 4,
            Layout::Inline3 => 5,
            Layout::Inline4 => 6,
            Layout::V4 => 7,
        }
    }

    pub fn from_code(code: i32) -> Option<Self> {
        match code {
            0 => Some(Layout::Single),
            1 => Some(Layout::Twin180),
            2 => Some(Layout::Twin270),
            3 => Some(Layout::Twin360),
            4 => Some(Layout::VTwin),
            5 => Some(Layout::Inline3),
            6 => Some(Layout::Inline4),
            7 => Some(Layout::V4),
            _ => None,
        }
    }

    /// Power strokes in one 720° cycle.
    pub fn cylinders(self) -> usize {
        match self {
            Layout::Single => 1,
            Layout::Twin180 | Layout::Twin270 | Layout::Twin360 | Layout::VTwin => 2,
            Layout::Inline3 => 3,
            Layout::Inline4 | Layout::V4 => 4,
        }
    }

    /// Gaps between consecutive firings, in crank degrees; they sum to 720.
    pub fn intervals(self) -> &'static [f32] {
        match self {
            Layout::Single => &[720.0],
            Layout::Twin180 => &[180.0, 540.0],
            Layout::Twin270 | Layout::VTwin => &[270.0, 450.0],
            Layout::Twin360 => &[360.0, 360.0],
            Layout::Inline3 => &[240.0, 240.0, 240.0],
            Layout::Inline4 | Layout::V4 => &[180.0, 180.0, 180.0, 180.0],
        }
    }

    /// `(body, brightness)` - the fixed part of the timbre; a V is heavier than
    /// the parallel twin it shares its firing table with.
    fn character(self) -> (f32, f32) {
        match self {
            Layout::Single => (1.00, 0.85),
            Layout::Twin180 => (1.05, 1.00),
            Layout::Twin270 => (1.05, 0.95),
            Layout::Twin360 => (1.00, 0.90),
            Layout::VTwin => (1.12, 0.90),
            Layout::Inline3 => (0.95, 1.05),
            Layout::Inline4 => (0.92, 1.10),
            Layout::V4 => (1.00, 1.15),
        }
    }
}

/// What the ECU hands the audio thread once per control tick.
#[derive(Debug, Clone, Copy)]
pub struct EngineParams {
    pub rpm: f64,
    pub throttle: f64,
    pub load: f64,
    pub rev_limit_rpm: f64,
}

impl Default for EngineParams {
    fn default() -> Self {
        Self {
            rpm: 0.0,
            throttle: 0.0,
            load: 0.0,
            rev_limit_rpm: DEFAULT_REV_LIMIT_RPM,
        }
    }
}

impl EngineParams {
    /// Clamps every field into the range the synthesis assumes. `NaN` reads as
    /// the low bound, so a broken gauge can never poison the mix.
    pub fn sanitized(self) -> Self {
        Self {
            rpm: finite_clamp(self.rpm, 0.0, MAX_RPM),
            throttle: finite_clamp(self.throttle, 0.0, 1.0),
            load: finite_clamp(self.load, 0.0, 1.0),
            rev_limit_rpm: finite_clamp(self.rev_limit_rpm, 1_000.0, MAX_RPM),
        }
    }
}

fn finite_clamp(value: f64, low: f64, high: f64) -> f64 {
    if value.is_nan() {
        low
    } else {
        value.clamp(low, high)
    }
}

/// One running engine: crank phase, pulse envelope and the noise beds.
///
/// Construction allocates nothing, and [`set_params`](Self::set_params)
/// recomputes eight coefficients from the new rpm and touches nothing else.
#[derive(Debug, Clone)]
pub struct EngineVoice {
    layout: Layout,
    params: EngineParams,
    rng: XorShift32,
    /// Crank angle inside the current 720° cycle.
    crank_deg: f32,
    deg_per_sample: f32,
    fire_index: usize,
    /// Degrees of crank travel still owed before the next power stroke. A
    /// countdown, not an absolute angle: it wraps with the cycle on its own.
    deg_to_fire: f32,
    fires: u32,
    pulse_phase: f32,
    pulse_env: f32,
    pulse_decay: f32,
    body_inc: f32,
    body_gain: f32,
    intake_gain: f32,
    rumble_gain: f32,
    pop_env: f32,
    pop_decay: f32,
    chop_phase: f32,
    limiter_gain: f32,
    limiter_a: f32,
    lp150: f32,
    lp2200: f32,
    dc_r: f32,
    intake_a: f32,
    intake_b: f32,
    rumble_a: f32,
    dc_in: f32,
    dc_out: f32,
}

impl EngineVoice {
    pub fn new(layout: Layout) -> Self {
        let lp150 = one_pole(150.0);
        let lp2200 = one_pole(2_200.0);
        let seed = 0x5EED_1E55 ^ (layout.code() as u32).wrapping_mul(0x9E37_79B9);
        let mut voice = Self {
            layout,
            params: EngineParams::default(),
            rng: XorShift32::new(seed),
            crank_deg: 0.0,
            deg_per_sample: 0.0,
            fire_index: 0,
            deg_to_fire: 0.0,
            fires: 0,
            pulse_phase: 0.0,
            pulse_env: 0.0,
            pulse_decay: 0.0,
            body_inc: 0.0,
            body_gain: 0.0,
            intake_gain: 0.0,
            rumble_gain: 0.0,
            pop_env: 0.0,
            pop_decay: (-INV_SAMPLE_RATE / 0.012).exp(),
            chop_phase: 0.0,
            limiter_gain: 1.0,
            limiter_a: 1.0 - (-INV_SAMPLE_RATE / 0.0015).exp(),
            lp150,
            lp2200,
            dc_r: 1.0 - TWO_PI * 20.0 * INV_SAMPLE_RATE,
            intake_a: 0.0,
            intake_b: 0.0,
            rumble_a: 0.0,
            dc_in: 0.0,
            dc_out: 0.0,
        };
        voice.set_params(EngineParams::default());
        voice
    }

    pub fn layout(&self) -> Layout {
        self.layout
    }

    pub fn params(&self) -> EngineParams {
        self.params
    }

    pub fn crank_degrees(&self) -> f32 {
        self.crank_deg
    }

    /// Power strokes since construction, saturating.
    pub fn firings(&self) -> u32 {
        self.fires
    }

    /// Swaps the firing table mid-run. Same code is a no-op, so a control tick
    /// that repeats the current layout does not perturb the phase.
    pub fn set_layout(&mut self, layout: Layout) {
        if layout.code() == self.layout.code() {
            return;
        }
        self.layout = layout;
        self.fire_index = 0;
        let first = layout.intervals()[0];
        if self.deg_to_fire > first {
            self.deg_to_fire = first;
        }
    }

    pub fn set_params(&mut self, params: EngineParams) {
        let params = params.sanitized();
        self.params = params;
        let rpm = params.rpm as f32;
        let throttle = params.throttle as f32;
        let load = params.load as f32;
        let cylinders = self.layout.cylinders() as f32;
        let fire_hz = (rpm * cylinders / 120.0).max(0.0);
        let body_hz = fire_hz.max(PIPE_FLOOR_HZ);
        let tau = if fire_hz > 0.0 {
            (0.4 / fire_hz).max(0.0025)
        } else {
            0.0025
        };
        self.deg_per_sample = rpm * 6.0 * INV_SAMPLE_RATE;
        self.body_inc = TWO_PI * body_hz * INV_SAMPLE_RATE;
        self.pulse_decay = (-INV_SAMPLE_RATE / tau).exp();
        let (body, bright) = self.layout.character();
        self.body_gain = (0.11 + 0.05 * load) * body;
        self.intake_gain = (0.02 + 0.18 * throttle) * bright;
        self.rumble_gain = 0.12 + 0.28 * (rpm / MAX_RPM as f32);
    }

    /// One mono frame, added by the caller into its own mix.
    pub fn sample(&mut self) -> f32 {
        let params = self.params;
        if params.rpm < STALL_RPM {
            return 0.0;
        }
        self.crank_deg += self.deg_per_sample;
        if self.crank_deg >= CYCLE_DEGREES {
            self.crank_deg -= CYCLE_DEGREES;
        }
        self.deg_to_fire -= self.deg_per_sample;
        if self.deg_to_fire <= 0.0 {
            self.fire();
        }
        let throttle = params.throttle as f32;
        let white = self.rng.bipolar();
        let pulse = self.advance_pulse(throttle);
        let intake = self.intake(white);
        let rumble = self.rumble(white);
        let pop = self.crackle(params, throttle);
        let limiter = self.advance_limiter(params);
        let mixed = (pulse + intake + rumble + pop) * limiter;
        mixed.clamp(-1.0, 1.0)
    }

    /// Adds one mono frame to every sample of `out`, and reports how many
    /// frames it wrote. The caller owns the buffer; nothing is written past it.
    pub fn render_add(&mut self, out: &mut [f32]) -> usize {
        for frame in out.iter_mut() {
            *frame += self.sample();
        }
        out.len()
    }

    fn fire(&mut self) {
        self.pulse_env = 1.0;
        self.fires = self.fires.saturating_add(1);
        let gaps = self.layout.intervals();
        let gap = gaps[self.fire_index % gaps.len()];
        self.fire_index = (self.fire_index + 1) % gaps.len();
        self.deg_to_fire += gap;
    }

    fn advance_pulse(&mut self, throttle: f32) -> f32 {
        let env = self.pulse_env;
        self.pulse_env *= self.pulse_decay;
        if self.pulse_env < 1.0e-5 {
            self.pulse_env = 0.0;
        }
        self.pulse_phase += self.body_inc;
        if self.pulse_phase >= TWO_PI {
            self.pulse_phase -= TWO_PI;
        }
        let ph = self.pulse_phase;
        let wave = ph.sin()
            + (0.55 + 0.15 * throttle) * (2.0 * ph).sin()
            + (0.28 + 0.30 * throttle) * (3.0 * ph).sin()
            + (0.14 + 0.22 * throttle) * (5.0 * ph).sin();
        env * wave * self.body_gain
    }

    /// White noise minus its 150 Hz low-pass, then low-passed at 2.2 kHz: the
    /// intake roar sits between the exhaust thump and the valve hiss.
    fn intake(&mut self, white: f32) -> f32 {
        self.intake_a += (white - self.intake_a) * self.lp150;
        let band = white - self.intake_a;
        self.intake_b += (band - self.intake_b) * self.lp2200;
        self.intake_b * self.intake_gain
    }

    fn rumble(&mut self, white: f32) -> f32 {
        self.rumble_a += (white - self.rumble_a) * self.lp150;
        let low = self.rumble_a;
        let blocked = low - self.dc_in + self.dc_r * self.dc_out;
        self.dc_in = low;
        self.dc_out = blocked;
        blocked * self.rumble_gain
    }

    /// Closed throttle above 45 % of the limiter pops now and then: the
    /// overrun bark every rider expects when they roll off at speed.
    fn crackle(&mut self, params: EngineParams, throttle: f32) -> f32 {
        let overrun = params.rpm > 0.45 * params.rev_limit_rpm && throttle < 0.12;
        if overrun && (self.rng.next_u32() & 0x0F) == 0 {
            self.pop_env = 1.0;
        }
        self.pop_env *= self.pop_decay;
        self.pop_env * self.rng.bipolar() * POP_GAIN
    }

    /// At the limiter the ignition cuts 22 times a second, 45 % of each period.
    /// The gain rides a 1.5 ms one-pole so the cut has no click.
    fn advance_limiter(&mut self, params: EngineParams) -> f32 {
        let target = if params.rpm >= params.rev_limit_rpm {
            self.chop_phase += CHOP_HZ * INV_SAMPLE_RATE;
            if self.chop_phase >= 1.0 {
                self.chop_phase -= 1.0;
            }
            if self.chop_phase < CHOP_DUTY {
                0.0
            } else {
                1.0
            }
        } else {
            1.0
        };
        self.limiter_gain += (target - self.limiter_gain) * self.limiter_a;
        self.limiter_gain
    }
}

fn one_pole(hz: f32) -> f32 {
    1.0 - (-TWO_PI * hz * INV_SAMPLE_RATE).exp()
}

#[cfg(test)]
mod tests {
    use super::*;

    const FRAMES: usize = 48_000;

    fn params(rpm: f64) -> EngineParams {
        EngineParams {
            rpm,
            throttle: 0.6,
            load: 0.5,
            rev_limit_rpm: DEFAULT_REV_LIMIT_RPM,
        }
    }

    fn render(voice: &mut EngineVoice, frames: usize) -> Vec<f32> {
        let mut out = vec![0.0f32; frames];
        assert_eq!(voice.render_add(&mut out), frames);
        out
    }

    fn rms(samples: &[f32]) -> f32 {
        let sum: f32 = samples.iter().map(|s| s * s).sum();
        (sum / samples.len() as f32).sqrt()
    }

    /// Sample indices where a new power stroke began, read off the fire counter
    /// so a jump in the pulse envelope cannot be mistaken for one.
    fn firing_times(voice: &mut EngineVoice, frames: usize) -> Vec<usize> {
        let mut last = voice.firings();
        let mut times = Vec::new();
        for i in 0..frames {
            voice.sample();
            let now = voice.firings();
            if now != last {
                times.push(i);
                last = now;
            }
        }
        times
    }

    /// Longest gap between strokes over the shortest: the crank's lope.
    fn max_over_min(times: &[usize]) -> f32 {
        let mut min = usize::MAX;
        let mut max = 0usize;
        for pair in times.windows(2) {
            let gap = pair[1] - pair[0];
            min = min.min(gap);
            max = max.max(gap);
        }
        max as f32 / min as f32
    }

    /// Windows whose loudest sample stays under `limit` - the limiter has
    /// actually muted the engine, not merely dipped.
    fn quiet_windows(samples: &[f32], window: usize, limit: f32) -> usize {
        samples
            .chunks(window)
            .filter(|c| c.iter().fold(0.0f32, |m, s| m.max(s.abs())) < limit)
            .count()
    }

    /// Intake bed alone: the exhaust pulse and the crank rumble are zeroed, so
    /// the level is proportional to `intake_gain` and to nothing else.
    fn intake_only_rms(rpm: f64, throttle: f64) -> f32 {
        let mut voice = EngineVoice::new(Layout::Inline4);
        voice.set_params(EngineParams {
            rpm,
            throttle,
            load: 0.5,
            rev_limit_rpm: MAX_RPM,
        });
        voice.body_gain = 0.0;
        voice.rumble_gain = 0.0;
        rms(&render(&mut voice, 8_192))
    }

    #[test]
    fn layout_codes_round_trip() {
        for (index, layout) in Layout::ALL.iter().enumerate() {
            assert_eq!(layout.code(), index as i32);
            assert_eq!(
                Layout::from_code(index as i32).map(Layout::code),
                Some(index as i32)
            );
            let sum: f32 = layout.intervals().iter().sum();
            assert!((sum - CYCLE_DEGREES).abs() < 0.5, "{layout:?} covers {sum}");
            assert_eq!(layout.intervals().len(), layout.cylinders());
        }
        assert!(Layout::from_code(-1).is_none());
        assert!(Layout::from_code(8).is_none());
    }

    #[test]
    fn single_fires_once_per_cycle() {
        let mut voice = EngineVoice::new(Layout::Single);
        voice.set_params(params(6_000.0));
        let times = firing_times(&mut voice, FRAMES);
        assert_eq!(times.len(), 51);
        for pair in times.windows(2) {
            assert!((959..=960).contains(&(pair[1] - pair[0])), "gap drift");
        }
    }

    #[test]
    fn firing_rate_follows_displacement() {
        let expected = |cylinders: f64| FRAMES as f64 * 6_000.0 * cylinders / (120.0 * 48_000.0);
        for (layout, cylinders) in [
            (Layout::Single, 1.0),
            (Layout::Twin180, 2.0),
            (Layout::Inline3, 3.0),
            (Layout::Inline4, 4.0),
        ] {
            let mut voice = EngineVoice::new(layout);
            voice.set_params(params(6_000.0));
            let out = render(&mut voice, FRAMES);
            assert_eq!(out.len(), FRAMES);
            let fired = f64::from(voice.firings());
            let want = expected(cylinders);
            assert!((fired - want).abs() <= 2.0, "{layout:?}: {fired} of {want}");
        }
    }

    #[test]
    fn twin180_lopes() {
        let mut voice = EngineVoice::new(Layout::Twin180);
        voice.set_params(params(3_000.0));
        let times = firing_times(&mut voice, 24_000);
        assert!((23..=27).contains(&times.len()), "{} strokes", times.len());
        let ratio = max_over_min(&times);
        assert!(ratio > 2.5, "crank lope only {ratio}");
    }

    #[test]
    fn inline4_is_even() {
        let mut voice = EngineVoice::new(Layout::Inline4);
        voice.set_params(params(3_000.0));
        let times = firing_times(&mut voice, 24_000);
        assert!((50..=52).contains(&times.len()), "{} strokes", times.len());
        let ratio = max_over_min(&times);
        assert!(ratio <= 1.05, "even crank spread by {ratio}");
    }

    #[test]
    fn chunking_does_not_change_output() {
        let frames = 4_096;
        let mut whole = EngineVoice::new(Layout::Inline4);
        whole.set_params(params(7_500.0));
        let reference = render(&mut whole, frames);
        for chunk in [1usize, 7, 64, 511] {
            let mut voice = EngineVoice::new(Layout::Inline4);
            voice.set_params(params(7_500.0));
            let mut out = vec![0.0f32; frames];
            let mut cursor = 0;
            while cursor < frames {
                let end = (cursor + chunk).min(frames);
                assert_eq!(voice.render_add(&mut out[cursor..end]), end - cursor);
                cursor = end;
            }
            let same = reference
                .iter()
                .zip(&out)
                .all(|(a, b)| a.to_bits() == b.to_bits());
            assert!(same, "chunk {chunk} diverged");
        }
    }

    #[test]
    fn silence_below_stall() {
        let mut voice = EngineVoice::new(Layout::Twin180);
        voice.set_params(params(0.5));
        let out = render(&mut voice, 4_096);
        assert!(
            out.iter().all(|s| s.to_bits() == 0),
            "a stalled engine made noise"
        );
        assert_eq!(voice.firings(), 0);
    }

    #[test]
    fn throttle_opens_the_intake() {
        let ratio = intake_only_rms(9_000.0, 1.0) / intake_only_rms(9_000.0, 0.2);
        assert!(ratio > 2.5, "intake only opened {ratio}x");
        let mut quiet = EngineVoice::new(Layout::Inline4);
        quiet.set_params(params(9_000.0));
        let mut open = EngineVoice::new(Layout::Inline4);
        let mut loud = params(9_000.0);
        loud.throttle = 1.0;
        open.set_params(loud);
        assert!(rms(&render(&mut open, 8_192)) > rms(&render(&mut quiet, 8_192)));
    }

    #[test]
    fn rev_limiter_chops_the_ignition() {
        let mut limited = EngineVoice::new(Layout::Inline4);
        limited.set_params(params(DEFAULT_REV_LIMIT_RPM));
        let out = render(&mut limited, FRAMES);
        assert!(quiet_windows(&out, 240, 0.02) >= 6, "limiter never cut");
        let mut free = EngineVoice::new(Layout::Inline4);
        free.set_params(params(9_000.0));
        let out = render(&mut free, FRAMES);
        assert!(
            quiet_windows(&out, 240, 0.02) <= 1,
            "chop below the limiter"
        );
    }

    #[test]
    fn identical_firing_tables_still_sound_different() {
        assert_eq!(Layout::Twin270.cylinders(), Layout::VTwin.cylinders());
        let mut parallel = EngineVoice::new(Layout::Twin270);
        let mut vee = EngineVoice::new(Layout::VTwin);
        parallel.set_params(params(4_000.0));
        vee.set_params(params(4_000.0));
        assert!(vee.body_gain > parallel.body_gain, "the V must be heavier");
        assert!(vee.intake_gain < parallel.intake_gain, "and darker");
    }

    #[test]
    fn output_stays_in_headroom() {
        for layout in Layout::ALL {
            let mut voice = EngineVoice::new(layout);
            let mut p = params(MAX_RPM);
            p.throttle = 1.0;
            p.load = 1.0;
            p.rev_limit_rpm = MAX_RPM;
            voice.set_params(p);
            let out = render(&mut voice, 4_096);
            let inside = out.iter().all(|s| (-1.0..=1.0).contains(s));
            assert!(inside, "{layout:?} left the headroom");
        }
    }

    #[test]
    fn sanitized_params_stay_in_range() {
        let mut broken = params(1.0);
        broken.rpm = f64::NAN;
        broken.throttle = 7.0;
        broken.load = -3.0;
        broken.rev_limit_rpm = f64::INFINITY;
        let clean = broken.sanitized();
        assert_eq!(clean.rpm.to_bits(), 0.0f64.to_bits());
        assert_eq!(clean.throttle.to_bits(), 1.0f64.to_bits());
        assert_eq!(clean.load.to_bits(), 0.0f64.to_bits());
        assert_eq!(clean.rev_limit_rpm.to_bits(), MAX_RPM.to_bits());
        let mut voice = EngineVoice::new(Layout::Single);
        voice.set_params(broken);
        let limit = voice.params().rev_limit_rpm;
        assert_eq!(limit.to_bits(), MAX_RPM.to_bits());
    }

    #[test]
    fn identical_inputs_render_identically() {
        let mut a = EngineVoice::new(Layout::V4);
        let mut b = EngineVoice::new(Layout::V4);
        a.set_params(params(5_500.0));
        b.set_params(params(5_500.0));
        let x = render(&mut a, 4_096);
        let y = render(&mut b, 4_096);
        assert!(x.iter().zip(&y).all(|(m, n)| m.to_bits() == n.to_bits()));
    }

    #[test]
    fn set_layout_keeps_the_phase_sane() {
        let mut voice = EngineVoice::new(Layout::Single);
        voice.set_params(params(3_000.0));
        let before = firing_times(&mut voice, 2_000);
        assert!(!before.is_empty(), "the single never fired");
        let phase = voice.deg_to_fire.to_bits();
        voice.set_layout(Layout::Single);
        assert_eq!(voice.deg_to_fire.to_bits(), phase);
        voice.set_layout(Layout::Inline4);
        assert_eq!(voice.layout().code(), 6);
        let after = firing_times(&mut voice, 4_096);
        assert!((8..=9).contains(&after.len()), "{} strokes", after.len());
    }
}
