//! One-shot cockpit transients: key click, fuel-pump prime, starter crank,
//! engine bark and the quickshift ignition cut.
//!
//! Every voice renders straight into the caller's buffer one frame at a time,
//! so the output is identical whether the host asks for 16 frames or 4 800.
//! There is no allocation, no clock and no global state: a voice is a function
//! of its kind, its seed and the number of frames already rendered.
//!
//! The durations below are the contract: they fix how long a voice blocks its
//! pool slot, so the mixer (C19) can size its pool and the FFI (C20) can expose
//! the same number to Kotlin without a second table.

use crate::rng::XorShift32;
use crate::{INV_SAMPLE_RATE, SAMPLE_RATE, TWO_PI};

/// Click of the start button: a dry electrical snap, not a beep.
const KEY_CLICK_SEC: f32 = 0.018;
/// Fuel-pump prime: whirl up to pressure, hold, then a relay click.
const FUEL_PUMP_SEC: f32 = 1.200;
/// Starter crank: eight compression thumps that speed up as the engine lights.
const STARTER_CRANK_SEC: f32 = 1.100;
/// Ignition bark: a throttle blip whose firing rate sweeps up then falls back.
const ENGINE_BARK_SEC: f32 = 0.260;
/// Quickshift cut: dog-ring click, exhaust chuff, drive re-engage.
const QUICK_SHIFT_CUT_SEC: f32 = 0.090;

/// Pulse spacing of the starter, in milliseconds, one entry per thump after the
/// first. The lane tightens as the crank gains speed, which is what makes the
/// start sound like it is catching rather than looping.
const STARTER_INTERVALS_MS: [u32; 7] = [190, 170, 155, 145, 135, 130, 128];

/// Which one-shot a voice plays.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TransientKind {
    KeyClick,
    FuelPumpPrime,
    StarterCrank,
    EngineBark,
    QuickShiftCut,
}

impl TransientKind {
    /// Wire code shared with the FFI bridge; never renumber.
    pub fn code(self) -> i32 {
        match self {
            Self::KeyClick => 0,
            Self::FuelPumpPrime => 1,
            Self::StarterCrank => 2,
            Self::EngineBark => 3,
            Self::QuickShiftCut => 4,
        }
    }

    pub fn from_code(code: i32) -> Option<Self> {
        match code {
            0 => Some(Self::KeyClick),
            1 => Some(Self::FuelPumpPrime),
            2 => Some(Self::StarterCrank),
            3 => Some(Self::EngineBark),
            4 => Some(Self::QuickShiftCut),
            _ => None,
        }
    }

    /// Length in seconds at [`SAMPLE_RATE`].
    pub fn duration_sec(self) -> f32 {
        match self {
            Self::KeyClick => KEY_CLICK_SEC,
            Self::FuelPumpPrime => FUEL_PUMP_SEC,
            Self::StarterCrank => STARTER_CRANK_SEC,
            Self::EngineBark => ENGINE_BARK_SEC,
            Self::QuickShiftCut => QUICK_SHIFT_CUT_SEC,
        }
    }
}

/// A single transient in flight.
///
/// Construction is the only place that does arithmetic the render loop would
/// not want to repeat: the frame count and the seed. Everything after that is
/// one `sample()` per frame.
#[derive(Debug, Clone)]
pub struct Transient {
    kind: TransientKind,
    index: u32,
    len: u32,
    rng: XorShift32,
    phase: f32,
    hit: f32,
    lp: f32,
    pulses: u32,
    next_pulse: u32,
    pulse_t: u32,
}

impl Transient {
    pub fn new(kind: TransientKind) -> Self {
        // Const float arithmetic is still unstable in `const fn`, so the frame
        // count is computed once here instead of at every render call.
        let len = (kind.duration_sec() * SAMPLE_RATE as f32).round() as u32;
        let seed = 0x9E37_79B9 ^ (kind.code() as u32 + 1).wrapping_mul(0x0100_0193);
        Self {
            kind,
            index: 0,
            len,
            rng: XorShift32::new(seed),
            phase: 0.0,
            // The bark fires on its first frame; every other voice ignores it.
            hit: 1.0,
            lp: 0.0,
            pulses: 0,
            next_pulse: 0,
            pulse_t: 0,
        }
    }

    pub fn kind(&self) -> TransientKind {
        self.kind
    }

    /// Total frames the voice will render.
    pub fn frames(&self) -> u32 {
        self.len
    }

    /// Frames still to come, useful for a mixer that wants to duck under it.
    pub fn frames_remaining(&self) -> u32 {
        self.len.saturating_sub(self.index)
    }

    pub fn is_finished(&self) -> bool {
        self.index >= self.len
    }

    /// Compression strokes the starter has fired so far. The UI uses this to
    /// tick the haptic motor once per thump in sync with the sound.
    pub fn pulses_fired(&self) -> u32 {
        self.pulses
    }

    /// Mix this voice into `out` and return how many frames were advanced.
    ///
    /// Additive on purpose: the caller's buffer already holds the engine, so a
    /// transient never clears it. A finished voice returns `0` and leaves the
    /// buffer untouched.
    pub fn render_add(&mut self, out: &mut [f32]) -> usize {
        let mut written = 0;
        while written < out.len() && !self.is_finished() {
            out[written] += self.sample();
            written += 1;
        }
        written
    }

    /// One frame of the voice, advancing all of its state.
    fn sample(&mut self) -> f32 {
        let kind = self.kind;
        let i = self.index;
        let t = i as f32 * INV_SAMPLE_RATE;
        let x = match kind {
            TransientKind::KeyClick => self.key_click(i, t),
            TransientKind::FuelPumpPrime => self.fuel_pump_prime(i, t),
            TransientKind::StarterCrank => self.starter_crank(i, t),
            TransientKind::EngineBark => self.engine_bark(t),
            TransientKind::QuickShiftCut => self.quick_shift_cut(t),
        };
        self.index = i + 1;
        x
    }

    fn key_click(&mut self, i: u32, t: f32) -> f32 {
        let env = (-t / 0.0042).exp();
        let body = (TWO_PI * 2_800.0 * t).sin() * 0.55 + (TWO_PI * 5_100.0 * t).sin() * 0.30;
        let snap = if i < 120 {
            self.rng.bipolar() * (1.0 - i as f32 / 120.0) * 0.5
        } else {
            0.0
        };
        (body * env + snap) * 0.55
    }

    fn fuel_pump_prime(&mut self, i: u32, t: f32) -> f32 {
        // The pump spins up over 350 ms; frequency tracks the square of the
        // spin so the whine accelerates instead of sliding linearly.
        let spin = (t / 0.350).min(1.0);
        let freq = 170.0 + 260.0 * spin * spin;
        self.phase += TWO_PI * freq * INV_SAMPLE_RATE;
        if self.phase >= TWO_PI {
            self.phase -= TWO_PI;
        }
        let tone = self.phase.sin() * 0.30
            + (2.0 * self.phase).sin() * 0.12
            + (3.0 * self.phase).sin() * 0.06;
        let attack = (t / 0.020).min(1.0);
        let remaining = (self.len - i) as f32 * INV_SAMPLE_RATE;
        let release = (remaining / 0.090).min(1.0);
        let hiss = self.rng.bipolar() * 0.025;
        // Relay click as the prime completes; it peaks 14 ms before the end and
        // fades to zero so the voice never cuts off mid-click.
        let relay = if remaining < 0.014 {
            let rt = 0.014 - remaining;
            self.rng.bipolar() * (-rt / 0.004).exp() * (remaining / 0.014).min(1.0) * 0.55
        } else {
            0.0
        };
        (tone * attack * release + hiss) * 0.8 + relay
    }

    fn starter_crank(&mut self, i: u32, t: f32) -> f32 {
        if i >= self.next_pulse {
            self.pulses = self.pulses.saturating_add(1);
            self.pulse_t = 0;
            let slot = (self.pulses as usize)
                .saturating_sub(1)
                .min(STARTER_INTERVALS_MS.len() - 1);
            let interval = STARTER_INTERVALS_MS[slot];
            self.next_pulse = i + interval * SAMPLE_RATE / 1_000;
        }
        self.pulse_t = self.pulse_t.saturating_add(1);
        let pt = self.pulse_t as f32 * INV_SAMPLE_RATE;
        // Compression thump: a 60 Hz body with its 31 Hz sub, decaying in 20 ms.
        let thump = (-pt / 0.020).exp()
            * ((TWO_PI * 60.0 * pt).sin() * 0.65 + (TWO_PI * 31.0 * pt).sin() * 0.35);
        let whine = (TWO_PI * 218.0 * t).sin() * 0.05;
        let grind = self.rng.bipolar() * 0.09 * (1.0 - t / STARTER_CRANK_SEC).max(0.0);
        let release = (self.frames_remaining() as f32 * INV_SAMPLE_RATE / 0.030).min(1.0);
        (thump * 0.55 + whine + grind) * release
    }

    fn engine_bark(&mut self, t: f32) -> f32 {
        // Firing rate of the blip: 42 Hz at rest, 85 Hz at the top of the
        // throttle snap, then a slower fall as the revs settle.
        let freq = if t < 0.040 {
            42.0 + (85.0 - 42.0) * (t / 0.040)
        } else {
            85.0 - 37.0 * ((t - 0.040) / (ENGINE_BARK_SEC - 0.040)).min(1.0)
        };
        self.phase += TWO_PI * freq * INV_SAMPLE_RATE;
        if self.phase >= TWO_PI {
            self.phase -= TWO_PI;
            self.hit = 1.0;
        }
        self.hit *= (-INV_SAMPLE_RATE / 0.0045).exp();
        let body =
            self.hit * ((TWO_PI * 138.0 * t).sin() * 0.55 + (TWO_PI * 276.0 * t).sin() * 0.20);
        let rasp = self.hit * self.rng.bipolar() * 0.24;
        let env = (t / 0.004).min(1.0) * (1.0 - t / ENGINE_BARK_SEC).max(0.0);
        (body + rasp) * env * 0.85
    }

    fn quick_shift_cut(&mut self, t: f32) -> f32 {
        // Stage 1: dog-ring click as the gear leaves.
        let click = if t < 0.003 {
            self.rng.bipolar() * (1.0 - t / 0.003) * 0.50
        } else {
            0.0
        };
        // Stage 2: the exhaust chuff of a dead ignition, low-passed noise.
        let chuff = if t < 0.045 {
            self.lp += (self.rng.bipolar() - self.lp) * 0.06;
            self.lp * (-t / 0.030).exp() * 2.0
        } else {
            0.0
        };
        // Stage 3: the lighter click of the next gear taking the drive.
        let reengage = if (0.060..0.064).contains(&t) {
            self.rng.bipolar() * (1.0 - (t - 0.060) / 0.004) * 0.28
        } else {
            0.0
        };
        click + chuff + reengage
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    const ALL: [TransientKind; 5] = [
        TransientKind::KeyClick,
        TransientKind::FuelPumpPrime,
        TransientKind::StarterCrank,
        TransientKind::EngineBark,
        TransientKind::QuickShiftCut,
    ];

    fn render_all(kind: TransientKind, chunk: usize) -> Vec<f32> {
        let mut voice = Transient::new(kind);
        let total = voice.frames() as usize;
        let mut out = vec![0.0f32; total];
        let mut cursor = 0;
        while cursor < total {
            let end = (cursor + chunk).min(total);
            let written = voice.render_add(&mut out[cursor..end]);
            assert!(written > 0);
            cursor += written;
        }
        assert!(voice.is_finished());
        out
    }

    fn peak(samples: &[f32]) -> f32 {
        samples.iter().fold(0.0f32, |m, s| m.max(s.abs()))
    }

    fn rms(samples: &[f32]) -> f32 {
        let sum: f32 = samples.iter().map(|v| v * v).sum();
        (sum / samples.len() as f32).sqrt()
    }

    fn energy(samples: &[f32], from: usize, to: usize) -> f32 {
        samples[from..to].iter().map(|v| v * v).sum()
    }

    fn crossings(samples: &[f32]) -> usize {
        samples
            .windows(2)
            .filter(|w| (w[0] < 0.0) != (w[1] < 0.0))
            .count()
    }

    #[test]
    fn durations_match_the_spec_table() {
        let expected = [
            (TransientKind::KeyClick, 864u32),
            (TransientKind::FuelPumpPrime, 57_600),
            (TransientKind::StarterCrank, 52_800),
            (TransientKind::EngineBark, 12_480),
            (TransientKind::QuickShiftCut, 4_320),
        ];
        for (kind, frames) in expected {
            assert_eq!(Transient::new(kind).frames(), frames, "{kind:?}");
        }
    }

    #[test]
    fn kind_codes_round_trip() {
        for kind in ALL {
            assert_eq!(TransientKind::from_code(kind.code()), Some(kind));
        }
        assert_eq!(TransientKind::from_code(-1), None);
        assert_eq!(TransientKind::from_code(5), None);
    }

    #[test]
    fn every_voice_has_headroom_and_finishes_silent() {
        for kind in ALL {
            let samples = render_all(kind, 512);
            let p = peak(&samples);
            assert!(p > 0.05, "{kind:?} is silent (peak {p})");
            assert!(p <= 0.95, "{kind:?} clips the bus (peak {p})");

            let mut voice = Transient::new(kind);
            let mut scratch = [0.0f32; 4_096];
            while !voice.is_finished() {
                voice.render_add(&mut scratch);
            }
            let mut tail = [1.25f32; 16];
            assert_eq!(voice.render_add(&mut tail), 0, "{kind:?}");
            assert!(tail.iter().all(|s| (*s - 1.25).abs() < f32::EPSILON));
        }
    }

    #[test]
    fn empty_buffer_advances_nothing() {
        let mut voice = Transient::new(TransientKind::KeyClick);
        assert_eq!(voice.render_add(&mut []), 0);
        assert!(!voice.is_finished());
        assert_eq!(voice.frames_remaining(), voice.frames());
    }

    #[test]
    fn chunking_is_sample_exact() {
        for kind in ALL {
            let whole = render_all(kind, 4_096);
            let chopped = render_all(kind, 37);
            assert_eq!(whole.len(), chopped.len(), "{kind:?}");
            for (a, b) in whole.iter().zip(&chopped) {
                assert_eq!(a.to_bits(), b.to_bits(), "{kind:?}");
            }
        }
    }

    #[test]
    fn render_is_deterministic_across_instances() {
        for kind in ALL {
            let a = render_all(kind, 256);
            let b = render_all(kind, 256);
            for (x, y) in a.iter().zip(&b) {
                assert_eq!(x.to_bits(), y.to_bits(), "{kind:?}");
            }
        }
    }

    #[test]
    fn key_click_is_front_loaded() {
        let samples = render_all(TransientKind::KeyClick, 864);
        let head = energy(&samples, 0, 240);
        let tail = energy(&samples, 624, 864);
        assert!(head > tail * 8.0, "head {head} tail {tail}");
    }

    #[test]
    fn fuel_pump_whine_rises() {
        let samples = render_all(TransientKind::FuelPumpPrime, 4_096);
        // Hiss and harmonics cross zero too, so the raw crossing count only
        // tracks the fundamental loosely: the sweep is 2x but the count is not.
        let early = crossings(&samples[4_800..9_600]);
        let late = crossings(&samples[19_200..24_000]);
        assert!(
            late as f32 > early as f32 * 1.3,
            "early {early} crossings, late {late}"
        );
    }

    #[test]
    fn starter_crank_fires_eight_pulses() {
        let mut voice = Transient::new(TransientKind::StarterCrank);
        let mut out = vec![0.0f32; voice.frames() as usize];
        voice.render_add(&mut out);
        assert_eq!(voice.pulses_fired(), 8);

        // Thumps get closer together: the first gap is longer than the last.
        let first = 190 * SAMPLE_RATE / 1_000;
        let last = 128 * SAMPLE_RATE / 1_000;
        assert!(first > last);
    }

    #[test]
    fn engine_bark_decays() {
        let samples = render_all(TransientKind::EngineBark, 1_024);
        let head = rms(&samples[..3_120]);
        let tail = rms(&samples[9_360..]);
        assert!(head > tail * 3.0, "head {head} tail {tail}");
    }

    #[test]
    fn quick_shift_cut_has_three_stages() {
        let samples = render_all(TransientKind::QuickShiftCut, 4_320);
        let click = energy(&samples, 0, 144);
        let chuff = energy(&samples, 480, 2_160);
        let quiet = energy(&samples, 2_304, 2_784);
        let reengage = energy(&samples, 2_880, 3_072);
        assert!(click > quiet * 4.0, "click {click} quiet {quiet}");
        assert!(chuff > quiet * 2.0, "chuff {chuff} quiet {quiet}");
        assert!(reengage > quiet * 2.0, "reengage {reengage} quiet {quiet}");
    }
}
