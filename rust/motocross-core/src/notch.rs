//! RPM-locked notch filter that takes the engine order out of the IMU signal.
//!
//! ```text
//! f0 = rpm * hz_per_rpm            (1x rotation order -> hz_per_rpm = 1/60)
//!
//! RBJ notch, a0 folded into the coefficients:
//!   w0    = 2*pi*f0/fs
//!   alpha = sin(w0)/(2Q)
//!   b     = [1, -2 cos w0, 1]       / (1 + alpha)
//!   a     = [1, -2 cos w0, 1-alpha] / (1 + alpha)
//!
//! RBJ low-pass in series, Q = 1/sqrt2 for a flat pass band:
//!   b     = [(1 - cos w0)/2, 1 - cos w0, (1 - cos w0)/2] / (1 + alpha)
//!
//! y[n] = b0 x[n] + b1 x[n-1] + b2 x[n-2] - a1 y[n-1] - a2 y[n-2]
//! ```
//!
//! The notch centre rides the current RPM, so one biquad removes the engine
//! order wherever the engine sits instead of carving a fixed hole that only
//! matches one speed. Coefficients are redesigned only after the RPM moved by
//! `retune_deadband_rpm`, which leaves ten multiplies per sample in the
//! steady state.
//!
//! `enabled` defaults to `false` and `process` then returns its input bit for
//! bit without touching the state. Hooking the filter in front of the EKF is a
//! separate change that re-baselines the 400 Hz golden ride: a notch switched
//! on by accident would move every sample it sees.

use core::f64::consts::{FRAC_1_SQRT_2, TAU};

/// Highest fraction of the sample rate a notch centre or a cutoff may sit at.
/// The bilinear design degenerates towards Nyquist, so keep a margin.
const MAX_RATE_FRACTION: f64 = 0.45;

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct NotchConfig {
    /// `false` leaves `process` a bit-exact pass-through.
    pub enabled: bool,
    /// Notch centre per rpm: `f = rpm * hz_per_rpm`. `1/60` is the 1x order.
    pub hz_per_rpm: f64,
    /// Notch sharpness: higher is narrower, 4 is about a tenth of an octave.
    pub q: f64,
    /// Centre frequency band, clamped so the notch never reaches Nyquist.
    pub min_hz: f64,
    pub max_hz: f64,
    /// RPM change that triggers a redesign; 0 retunes on every sample.
    pub retune_deadband_rpm: f64,
    /// Low-pass cutoff in Hz, 0 disables the low-pass.
    pub lpf_hz: f64,
    pub lpf_q: f64,
    /// Rate the IMU is sampled at; the 400 Hz loop passes its own rate.
    pub sample_rate_hz: f64,
}

impl Default for NotchConfig {
    fn default() -> Self {
        Self {
            enabled: false,
            hz_per_rpm: 1.0 / 60.0,
            q: 4.0,
            min_hz: 30.0,
            max_hz: 160.0,
            retune_deadband_rpm: 25.0,
            lpf_hz: 120.0,
            lpf_q: FRAC_1_SQRT_2,
            sample_rate_hz: 400.0,
        }
    }
}

impl NotchConfig {
    pub fn sanitized(mut self) -> Self {
        let finite = |v: f64, fallback: f64| if v.is_finite() { v } else { fallback };

        let rate = finite(self.sample_rate_hz, 400.0).clamp(50.0, 10_000.0);
        let ceiling = rate * MAX_RATE_FRACTION;

        self.sample_rate_hz = rate;
        self.min_hz = finite(self.min_hz, 30.0).clamp(1.0, ceiling);
        self.max_hz = finite(self.max_hz, 160.0).clamp(self.min_hz, ceiling);
        self.hz_per_rpm = finite(self.hz_per_rpm, 1.0 / 60.0).clamp(1e-4, 0.5);
        self.q = finite(self.q, 4.0).clamp(0.5, 40.0);
        self.lpf_hz = finite(self.lpf_hz, 120.0).clamp(0.0, ceiling);
        self.lpf_q = finite(self.lpf_q, FRAC_1_SQRT_2).clamp(0.2, 20.0);
        self.retune_deadband_rpm = finite(self.retune_deadband_rpm, 25.0).clamp(0.0, 2000.0);
        self
    }
}

/// Direct-form-I biquad; `a0` is folded into the stored coefficients.
#[derive(Debug, Clone, Copy, PartialEq)]
struct Biquad {
    b0: f64,
    b1: f64,
    b2: f64,
    a1: f64,
    a2: f64,
    x1: f64,
    x2: f64,
    y1: f64,
    y2: f64,
}

impl Biquad {
    /// `y[n] = x[n]`; also the shape a rejected design falls back to.
    const PASS_THROUGH: Self = Self {
        b0: 1.0,
        b1: 0.0,
        b2: 0.0,
        a1: 0.0,
        a2: 0.0,
        x1: 0.0,
        x2: 0.0,
        y1: 0.0,
        y2: 0.0,
    };

    fn notch(centre_hz: f64, q: f64, sample_rate_hz: f64) -> Self {
        if !design_is_valid(centre_hz, q, sample_rate_hz) {
            return Self::PASS_THROUGH;
        }
        let w0 = TAU * centre_hz / sample_rate_hz;
        let (sin_w0, cos_w0) = w0.sin_cos();
        let a0 = 1.0 + sin_w0 / (2.0 * q);
        Self {
            b0: 1.0 / a0,
            b1: -2.0 * cos_w0 / a0,
            b2: 1.0 / a0,
            a1: -2.0 * cos_w0 / a0,
            a2: (1.0 - sin_w0 / (2.0 * q)) / a0,
            ..Self::PASS_THROUGH
        }
    }

    fn low_pass(cutoff_hz: f64, q: f64, sample_rate_hz: f64) -> Self {
        if !design_is_valid(cutoff_hz, q, sample_rate_hz) {
            return Self::PASS_THROUGH;
        }
        let w0 = TAU * cutoff_hz / sample_rate_hz;
        let (sin_w0, cos_w0) = w0.sin_cos();
        let alpha = sin_w0 / (2.0 * q);
        let a0 = 1.0 + alpha;
        let one_minus_cos = 1.0 - cos_w0;
        Self {
            b0: 0.5 * one_minus_cos / a0,
            b1: one_minus_cos / a0,
            b2: 0.5 * one_minus_cos / a0,
            a1: -2.0 * cos_w0 / a0,
            a2: (1.0 - alpha) / a0,
            ..Self::PASS_THROUGH
        }
    }

    /// Copy the coefficients of a fresh design but keep the sample history, so
    /// a retune does not step the output.
    fn adopt(&mut self, fresh: Self) {
        self.b0 = fresh.b0;
        self.b1 = fresh.b1;
        self.b2 = fresh.b2;
        self.a1 = fresh.a1;
        self.a2 = fresh.a2;
    }

    #[inline]
    fn process(&mut self, x: f64) -> f64 {
        let y = self.b0 * x + self.b1 * self.x1 + self.b2 * self.x2
            - self.a1 * self.y1
            - self.a2 * self.y2;
        self.x2 = self.x1;
        self.x1 = x;
        self.y2 = self.y1;
        self.y1 = y;
        y
    }

    fn reset(&mut self) {
        self.x1 = 0.0;
        self.x2 = 0.0;
        self.y1 = 0.0;
        self.y2 = 0.0;
    }
}

/// A design is usable only below `MAX_RATE_FRACTION` of the sample rate and
/// with a finite positive Q; anything else would alias or blow up.
fn design_is_valid(hz: f64, q: f64, sample_rate_hz: f64) -> bool {
    hz.is_finite()
        && hz > 0.0
        && sample_rate_hz.is_finite()
        && sample_rate_hz > 0.0
        && hz < sample_rate_hz * MAX_RATE_FRACTION
        && q.is_finite()
        && q > 0.0
}

/// A notch whose centre follows the engine RPM, with a fixed low-pass after it.
///
/// All state is `f64`: the type does not allocate, lock or read the clock.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct RpmAdaptiveNotch {
    config: NotchConfig,
    notch: Biquad,
    low_pass: Biquad,
    /// Frequency the notch coefficients were last designed for.
    designed_hz: f64,
    /// RPM the deadband compares against; `NaN` until the first tuned sample.
    tuned_rpm: f64,
}

impl Default for RpmAdaptiveNotch {
    fn default() -> Self {
        Self::new(NotchConfig::default())
    }
}

impl RpmAdaptiveNotch {
    pub fn new(config: NotchConfig) -> Self {
        let config = config.sanitized();
        Self {
            low_pass: Biquad::low_pass(config.lpf_hz, config.lpf_q, config.sample_rate_hz),
            notch: Biquad::PASS_THROUGH,
            designed_hz: 0.0,
            tuned_rpm: f64::NAN,
            config,
        }
    }

    /// Replace the whole configuration and start from a clean history.
    pub fn set_config(&mut self, config: NotchConfig) {
        self.config = config.sanitized();
        self.notch = Biquad::PASS_THROUGH;
        self.low_pass = Biquad::low_pass(
            self.config.lpf_hz,
            self.config.lpf_q,
            self.config.sample_rate_hz,
        );
        self.designed_hz = 0.0;
        self.tuned_rpm = f64::NAN;
    }

    /// Flip the filter in or out of the signal path. Enabling starts from an
    /// empty history so the first filtered sample cannot carry a stale tail.
    pub fn set_enabled(&mut self, enabled: bool) {
        if self.config.enabled == enabled {
            return;
        }
        self.config.enabled = enabled;
        self.reset();
        self.tuned_rpm = f64::NAN;
    }

    /// Drop the sample history; the coefficients and the tuned RPM are kept.
    pub fn reset(&mut self) {
        self.notch.reset();
        self.low_pass.reset();
    }

    pub fn is_enabled(&self) -> bool {
        self.config.enabled
    }

    /// Notch centre of the last design in Hz; `0.0` before the first sample.
    pub fn centre_hz(&self) -> f64 {
        self.designed_hz
    }

    pub fn config(&self) -> NotchConfig {
        self.config
    }

    /// Filter one sample taken at `rpm`. Disabled: the sample is returned
    /// unchanged, bit for bit, and no state moves.
    #[inline]
    pub fn process(&mut self, rpm: f64, sample: f64) -> f64 {
        if !self.config.enabled {
            return sample;
        }
        self.retune(rpm);
        let notched = self.notch.process(sample);
        self.low_pass.process(notched)
    }

    fn retune(&mut self, rpm: f64) {
        if !rpm.is_finite() {
            return;
        }
        // False for a NaN `tuned_rpm`, which is how the first call gets through.
        if (rpm - self.tuned_rpm).abs() <= self.config.retune_deadband_rpm {
            return;
        }
        self.tuned_rpm = rpm;
        let target = (rpm * self.config.hz_per_rpm).clamp(self.config.min_hz, self.config.max_hz);
        if (target - self.designed_hz).abs() < 1e-9 {
            return;
        }
        self.designed_hz = target;
        self.notch.adopt(Biquad::notch(
            target,
            self.config.q,
            self.config.sample_rate_hz,
        ));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn enabled_default() -> NotchConfig {
        NotchConfig {
            enabled: true,
            ..Default::default()
        }
    }

    /// Run `seconds` of a pure tone through the filter and return the RMS of
    /// the input and of the output, skipping the first half so the start-up
    /// transient does not decide the verdict.
    fn tone_rms(filter: &mut RpmAdaptiveNotch, rpm: f64, hz: f64, seconds: f64) -> (f64, f64) {
        let fs = 400.0;
        let total = (fs * seconds) as usize;
        let settle = total / 2;
        let mut input = 0.0;
        let mut output = 0.0;
        for n in 0..total {
            let x = (TAU * hz * n as f64 / fs).sin();
            let y = filter.process(rpm, x);
            if n >= settle {
                input += x * x;
                output += y * y;
            }
        }
        let count = (total - settle) as f64;
        ((input / count).sqrt(), (output / count).sqrt())
    }

    /// Jury criterion for `1 + a1 z^-1 + a2 z^-2`: both poles inside the unit
    /// circle. A pass-through biquad has `a1 = a2 = 0`.
    fn is_stable(biquad: &Biquad) -> bool {
        let poles_inside = biquad.a2.abs() < 1.0 && biquad.a1.abs() < 1.0 + biquad.a2;
        poles_inside && biquad.b0.is_finite() && biquad.b1.is_finite() && biquad.b2.is_finite()
    }

    #[test]
    fn bypass_is_bit_identical_and_leaves_the_state_alone() {
        let mut filter = RpmAdaptiveNotch::default();
        assert!(!filter.is_enabled());
        for probe in [0.0, -0.0, 1.0, -1.0, 1e-12, 12.5, -3.75, f64::MAX] {
            for rpm in [0.0, 1500.0, 6000.0, 12_000.0, f64::NAN] {
                let out = filter.process(rpm, probe);
                assert_eq!(
                    out.to_bits(),
                    probe.to_bits(),
                    "bypass moved a sample at {rpm} rpm"
                );
            }
        }
        assert!(filter.centre_hz() < 1e-12);
    }

    #[test]
    fn the_engine_order_is_notched_out() {
        let mut filter = RpmAdaptiveNotch::new(enabled_default());
        // 6000 rpm on the 1x order is 100 Hz.
        let (input, output) = tone_rms(&mut filter, 6000.0, 100.0, 2.0);
        assert!(input > 0.5);
        assert!(output < 0.05 * input, "notch left {output} of {input} rms");
        assert!((99.0..=101.0).contains(&filter.centre_hz()));
    }

    #[test]
    fn a_tone_away_from_the_notch_passes() {
        let mut filter = RpmAdaptiveNotch::new(enabled_default());
        let (input, output) = tone_rms(&mut filter, 6000.0, 30.0, 2.0);
        let ratio = output / input;
        assert!(
            (0.85..=1.05).contains(&ratio),
            "30 Hz kept only {ratio} of its rms"
        );
    }

    #[test]
    fn the_notch_follows_the_rpm() {
        let mut slow = RpmAdaptiveNotch::new(enabled_default());
        let (input, output) = tone_rms(&mut slow, 3000.0, 50.0, 2.0);
        assert!(output < 0.05 * input);
        assert!((49.0..=51.0).contains(&slow.centre_hz()));

        let mut fast = RpmAdaptiveNotch::new(enabled_default());
        let (input, output) = tone_rms(&mut fast, 9000.0, 50.0, 2.0);
        assert!(output > 0.85 * input, "50 Hz survived at 9000 rpm");
        assert!((149.0..=151.0).contains(&fast.centre_hz()));
    }

    #[test]
    fn a_long_sweep_stays_finite_and_bounded() {
        let mut filter = RpmAdaptiveNotch::new(enabled_default());
        let mut seed: u64 = 0x2545_F491_4F6C_DD1D;
        let mut peak = 0.0_f64;
        for n in 0..10_000 {
            seed ^= seed << 13;
            seed ^= seed >> 7;
            seed ^= seed << 17;
            let noise = (seed >> 11) as f64 / (1u64 << 53) as f64 * 2.0 - 1.0;
            let rpm = 2000.0 + 9000.0 * (n as f64 * 0.0007).sin();
            let order = (TAU * (rpm / 60.0) * n as f64 / 400.0).sin();
            let y = filter.process(rpm, 0.6 * noise + 0.4 * order);
            assert!(y.is_finite(), "sample {n} is not finite");
            peak = peak.max(y.abs());
        }
        assert!(peak < 8.0, "peak {peak} suggests a ringing filter");
    }

    #[test]
    fn designs_are_stable_across_the_rev_range() {
        for rpm in [
            0.0, 400.0, 1500.0, 3000.0, 6000.0, 9000.0, 12_000.0, 30_000.0,
        ] {
            let mut filter = RpmAdaptiveNotch::new(enabled_default());
            filter.process(rpm, 0.0);
            assert!(is_stable(&filter.notch), "notch at {rpm} rpm");
            assert!(is_stable(&filter.low_pass), "low-pass at {rpm} rpm");
            let centre = filter.centre_hz();
            assert!(
                (30.0..=160.0).contains(&centre),
                "centre {centre} at {rpm} rpm"
            );
        }
    }

    #[test]
    fn a_broken_config_still_designs_a_usable_filter() {
        let filter = RpmAdaptiveNotch::new(NotchConfig {
            enabled: true,
            hz_per_rpm: f64::NAN,
            q: 0.0,
            min_hz: 500.0,
            max_hz: -10.0,
            retune_deadband_rpm: f64::INFINITY,
            lpf_hz: 1e9,
            lpf_q: f64::NAN,
            sample_rate_hz: f64::NAN,
        });
        let cleaned = filter.config();
        assert!(cleaned.sample_rate_hz > 0.0 && cleaned.sample_rate_hz.is_finite());
        assert!(cleaned.min_hz <= cleaned.max_hz);
        assert!(cleaned.max_hz < cleaned.sample_rate_hz * 0.5);
        assert!(cleaned.retune_deadband_rpm.is_finite());

        let mut filter = filter;
        filter.process(6000.0, 1.0);
        assert!(is_stable(&filter.notch));
    }
}
