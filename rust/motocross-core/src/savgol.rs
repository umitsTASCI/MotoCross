//! Savitzky-Golay smoothing for the virtual dyno's power and torque curve.
//!
//! A least-squares polynomial of `order` is fitted through a `window`-wide
//! neighbourhood and evaluated at its centre:
//!
//! ```text
//! X[i][j] = i^j                  i = -m..=m,  j = 0..=order
//! (X^T X) beta = X^T e_0          e_0 picks the centre sample
//! c_i = sum_j beta_j * i^j        the smoothing kernel
//! y[n - m] = sum_i c_i * x[n + i]
//! ```
//!
//! The kernel is designed once in `new`, on the stack: `process` is a fixed
//! `window` multiply-accumulate over a ring buffer, so the 400 Hz path never
//! allocates and never locks. An 11-tap quadratic keeps a dyno pull's peak
//! within a fraction of a horsepower while white noise loses more than half
//! its RMS.
//!
//! Two edges are deliberate. While the ring is still filling the input is
//! returned untouched, so a cold start cannot invent a transient. Once the
//! window is full the output is the polynomial evaluated at the window centre,
//! which trails the newest sample by `window / 2`. `enabled` defaults to
//! `false`, and `process` is then a bit-exact pass-through that leaves the
//! ring alone: a filter switched on by accident cannot move a golden sample.

/// Widest window the kernel carries; odd so the centre tap exists.
pub const MAX_TAPS: usize = 31;

/// Highest polynomial order the normal equations solve; a cubic is enough for
/// a dyno pull and keeps the system at 4x4.
const MAX_ORDER: usize = 4;

const _: () = assert!(MAX_TAPS % 2 == 1 && MAX_TAPS > MAX_ORDER);

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct SavgolConfig {
    /// `false` leaves `process` a bit-exact pass-through.
    pub enabled: bool,
    /// Window length; even values are rounded down by `sanitized`.
    pub window: usize,
    /// Polynomial order; always kept below `window`.
    pub order: usize,
}

impl Default for SavgolConfig {
    fn default() -> Self {
        Self {
            enabled: false,
            window: 11,
            order: 2,
        }
    }
}

impl SavgolConfig {
    pub fn sanitized(self) -> Self {
        let window = self.window.clamp(3, MAX_TAPS);
        // Bit test rather than `% 2` so the crate stays on its declared MSRV.
        let window = if window & 1 == 0 { window - 1 } else { window };
        Self {
            enabled: self.enabled,
            window,
            order: self.order.min(MAX_ORDER).min(window - 1),
        }
    }
}

/// Solve `(X^T X) beta = X^T e_0` for a symmetric window of `2 * half + 1`
/// points. `None` means a pivot vanished, which only a degenerate design can
/// reach because `sanitized` keeps the order below the window length.
fn fit_centre_kernel(half: usize, order: usize) -> Option<[f64; MAX_ORDER + 1]> {
    let n = order + 1;
    let mut augmented = [[0.0_f64; MAX_ORDER + 2]; MAX_ORDER + 1];
    for (j, row) in augmented.iter_mut().enumerate().take(n) {
        for (k, value) in row.iter_mut().enumerate().take(n) {
            let mut sum = 0.0;
            for i in -(half as isize)..=(half as isize) {
                sum += (i as f64).powi((j + k) as i32);
            }
            *value = sum;
        }
        row[n] = if j == 0 { 1.0 } else { 0.0 };
    }

    // Gauss-Jordan with partial pivoting on at most a 5x6 augmented matrix.
    for col in 0..n {
        let mut pivot = col;
        for (row, values) in augmented.iter().enumerate().skip(col + 1) {
            if values[col].abs() > augmented[pivot][col].abs() {
                pivot = row;
            }
        }
        if augmented[pivot][col].abs() < 1e-12 {
            return None;
        }
        augmented.swap(col, pivot);
        let inverse = 1.0 / augmented[col][col];
        for value in augmented[col].iter_mut().skip(col) {
            *value *= inverse;
        }
        let pivot_row = augmented[col];
        for (row, values) in augmented.iter_mut().enumerate() {
            if row == col {
                continue;
            }
            let factor = values[col];
            for (k, value) in values.iter_mut().enumerate().skip(col) {
                *value -= factor * pivot_row[k];
            }
        }
    }

    let mut beta = [0.0; MAX_ORDER + 1];
    for (j, value) in beta.iter_mut().enumerate().take(n) {
        *value = augmented[j][n];
    }
    Some(beta)
}

/// Evaluate the fitted polynomial at every tap and fold the sum to one, so the
/// DC gain is exact even when the solve leaves a rounding crumb behind.
fn design(window: usize, order: usize) -> [f64; MAX_TAPS] {
    let half = window / 2;
    let mut kernel = [0.0; MAX_TAPS];
    let Some(beta) = fit_centre_kernel(half, order) else {
        kernel[half] = 1.0;
        return kernel;
    };
    for (index, value) in kernel.iter_mut().enumerate().take(window) {
        let i = index as f64 - half as f64;
        let mut sum = 0.0;
        for (j, coefficient) in beta.iter().enumerate().take(order + 1) {
            sum += coefficient * i.powi(j as i32);
        }
        *value = sum;
    }
    let total: f64 = kernel.iter().take(window).sum();
    if total.is_finite() && total.abs() > 1e-12 {
        let inverse = 1.0 / total;
        for value in kernel.iter_mut().take(window) {
            *value *= inverse;
        }
    }
    kernel
}

/// A fixed-window polynomial smoother with no heap state.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct SavitzkyGolay {
    config: SavgolConfig,
    kernel: [f64; MAX_TAPS],
    ring: [f64; MAX_TAPS],
    /// Index of the oldest sample once the ring is full.
    oldest: usize,
    filled: usize,
}

impl Default for SavitzkyGolay {
    fn default() -> Self {
        Self::new(SavgolConfig::default())
    }
}

impl SavitzkyGolay {
    pub fn new(config: SavgolConfig) -> Self {
        let config = config.sanitized();
        Self {
            kernel: design(config.window, config.order),
            config,
            ring: [0.0; MAX_TAPS],
            oldest: 0,
            filled: 0,
        }
    }

    /// Replace the design and start from an empty window.
    pub fn set_config(&mut self, config: SavgolConfig) {
        *self = Self::new(config);
    }

    /// Enabling starts from an empty window, so the first smoothed sample
    /// cannot carry a tail from before the filter was switched off.
    pub fn set_enabled(&mut self, enabled: bool) {
        if self.config.enabled == enabled {
            return;
        }
        self.config.enabled = enabled;
        self.reset();
    }

    pub fn reset(&mut self) {
        self.ring = [0.0; MAX_TAPS];
        self.oldest = 0;
        self.filled = 0;
    }

    pub fn is_enabled(&self) -> bool {
        self.config.enabled
    }

    pub fn config(&self) -> SavgolConfig {
        self.config
    }

    /// Kernel the current design smooths with: `window` taps summing to one.
    pub fn kernel(&self) -> &[f64] {
        &self.kernel[..self.config.window]
    }

    /// Samples the output trails the newest input by once the window is full.
    pub fn latency_samples(&self) -> usize {
        self.config.window / 2
    }

    /// Smooth one sample. Disabled: the sample is returned unchanged, bit for
    /// bit, and no state moves. A non-finite sample is stored as `0.0` while
    /// enabled, so one bad reading cannot poison the next whole window.
    #[inline]
    pub fn process(&mut self, sample: f64) -> f64 {
        if !self.config.enabled {
            return sample;
        }
        let taps = self.config.window;
        let value = if sample.is_finite() { sample } else { 0.0 };
        self.ring[self.oldest] = value;
        self.oldest += 1;
        if self.oldest == taps {
            self.oldest = 0;
        }
        self.filled = (self.filled + 1).min(taps);
        if self.filled < taps {
            return value;
        }
        // `oldest` is the index of the oldest sample, so the ring wraps there:
        // the right part is the older half of the window and the left part the
        // younger half that was written after it.
        let (younger, older) = self.ring[..taps].split_at(self.oldest);
        let mut smoothed = 0.0;
        for (coefficient, sample) in self
            .kernel
            .iter()
            .take(taps)
            .zip(older.iter().chain(younger))
        {
            smoothed += coefficient * sample;
        }
        smoothed
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn enabled(window: usize, order: usize) -> SavgolConfig {
        SavgolConfig {
            enabled: true,
            window,
            order,
        }
    }

    #[test]
    fn bypass_is_bit_exact_and_touches_nothing() {
        let mut filter = SavitzkyGolay::default();
        assert!(!filter.is_enabled());
        for probe in [
            0.0,
            -0.0,
            1.5,
            -3.25,
            1e-12,
            f64::MAX,
            f64::NAN,
            f64::INFINITY,
        ] {
            let out = filter.process(probe);
            assert_eq!(out.to_bits(), probe.to_bits(), "bypass moved {probe}");
        }
        assert_eq!(filter.filled, 0);
    }

    #[test]
    fn a_straight_line_survives_the_window() {
        let mut filter = SavitzkyGolay::new(enabled(11, 2));
        let half = filter.latency_samples();
        for n in 0..200 {
            let y = filter.process(3.0 + 0.75 * n as f64);
            if n >= 10 {
                let expected = 3.0 + 0.75 * (n - half) as f64;
                assert!(
                    (y - expected).abs() < 1e-12,
                    "line moved at {n}: {y} vs {expected}"
                );
            }
        }
    }

    #[test]
    fn a_parabola_passes_through_an_order_two_design() {
        let mut filter = SavitzkyGolay::new(enabled(9, 2));
        let half = filter.latency_samples();
        for n in 0..160 {
            let x = n as f64 - 80.0;
            let y = filter.process(1.0 - 0.4 * x + 0.03 * x * x);
            if n >= 8 {
                let centre = (n - half) as f64 - 80.0;
                let expected = 1.0 - 0.4 * centre + 0.03 * centre * centre;
                assert!(
                    (y - expected).abs() < 1e-9,
                    "parabola bent at {n}: {y} vs {expected}"
                );
            }
        }
    }

    #[test]
    fn white_noise_loses_more_than_a_third_of_its_rms() {
        let mut filter = SavitzkyGolay::new(enabled(11, 2));
        let mut seed: u64 = 0x9E37_79B9_7F4A_7C15;
        let (mut input_sq, mut output_sq) = (0.0, 0.0);
        for n in 0..4000 {
            seed = seed
                .wrapping_mul(6_364_136_223_846_793_005)
                .wrapping_add(1_442_695_040_888_963_407);
            let noise = ((seed >> 11) as f64 / (1u64 << 53) as f64) * 2.0 - 1.0;
            let y = filter.process(noise);
            if n >= 20 {
                input_sq += noise * noise;
                output_sq += y * y;
            }
        }
        // An 11-tap quadratic has a kernel norm of 0.4556.
        let ratio = (output_sq / input_sq).sqrt();
        assert!((0.30..=0.55).contains(&ratio), "noise ratio {ratio}");
    }

    #[test]
    fn the_kernel_is_symmetric_and_has_unit_dc_gain() {
        let filter = SavitzkyGolay::new(enabled(15, 3));
        let kernel = filter.kernel();
        assert_eq!(kernel.len(), 15);
        let mut total = 0.0;
        for (index, coefficient) in kernel.iter().enumerate() {
            assert!(
                (*coefficient - kernel[14 - index]).abs() < 1e-12,
                "tap {index} is not symmetric"
            );
            total += coefficient;
        }
        assert!((total - 1.0).abs() < 1e-12);
    }

    #[test]
    fn order_zero_is_the_plain_moving_average() {
        let filter = SavitzkyGolay::new(enabled(5, 0));
        for coefficient in filter.kernel() {
            assert!((*coefficient - 0.2).abs() < 1e-12);
        }
    }

    #[test]
    fn a_broken_config_still_designs_usable_taps() {
        let config = SavgolConfig {
            enabled: true,
            window: 0,
            order: 99,
        }
        .sanitized();
        assert_eq!(config.window, 3);
        assert_eq!(config.order, 2);
        let even = SavgolConfig {
            window: 10,
            ..Default::default()
        }
        .sanitized();
        assert_eq!(even.window, 9);

        let mut filter = SavitzkyGolay::new(SavgolConfig {
            enabled: true,
            window: 0,
            order: 99,
        });
        for _ in 0..64 {
            assert!(filter.process(1.0).is_finite());
        }
    }
}
