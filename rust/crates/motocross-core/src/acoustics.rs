//! Acoustic RPM detection: 48 kHz -> 40 Hz high-pass -> Hann window ->
//! 4096-point radix-2 FFT -> 4-harmonic product spectrum -> parabolic peak.
//!
//! This is the Rust port of `AcousticFftRpmDetector`. It is intentionally
//! allocation-light: the FFT buffer lives on the detector and is reused, and
//! the HPS spectrum is computed in place.

use crate::math::{clamp, PI};

pub const FFT_SIZE: usize = 4096;
pub const SAMPLE_RATE_HZ: f64 = 48_000.0;
pub const HIGH_PASS_CUTOFF_HZ: f64 = 18.0;
const HALF_BINS: usize = FFT_SIZE / 2;
const HPS_BINS: usize = HALF_BINS / 4;

#[derive(Clone, Copy, Debug, Default)]
struct Complex {
    re: f64,
    im: f64,
}

impl Complex {
    fn mul(self, other: Self) -> Self {
        Self {
            re: self.re * other.re - self.im * other.im,
            im: self.re * other.im + self.im * other.re,
        }
    }

    fn add(self, other: Self) -> Self {
        Self {
            re: self.re + other.re,
            im: self.im + other.im,
        }
    }

    fn sub(self, other: Self) -> Self {
        Self {
            re: self.re - other.re,
            im: self.im - other.im,
        }
    }

    fn magnitude(self) -> f64 {
        (self.re * self.re + self.im * self.im).sqrt()
    }
}

#[derive(Clone, Debug)]
pub struct AcousticRpmDetector {
    cylinder_count: i32,
    min_valid_rpm: f64,
    max_valid_rpm: f64,

    b0: f64,
    b1: f64,
    b2: f64,
    a1: f64,
    a2: f64,
    x1: f64,
    x2: f64,
    y1: f64,
    y2: f64,

    hann: [f64; FFT_SIZE],
    ring: [f64; FFT_SIZE],
    fft: [Complex; FFT_SIZE],
    hps: [f64; HPS_BINS],
    write_pos: usize,
    samples_since_fft: usize,

    detected_rpm: f64,
    confidence: f64,
}

impl Default for AcousticRpmDetector {
    fn default() -> Self {
        Self::new()
    }
}

impl AcousticRpmDetector {
    pub fn new() -> Self {
        let mut detector = Self {
            cylinder_count: 1,
            min_valid_rpm: 1000.0,
            max_valid_rpm: 15_000.0,
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            x1: 0.0,
            x2: 0.0,
            y1: 0.0,
            y2: 0.0,
            hann: [0.0; FFT_SIZE],
            ring: [0.0; FFT_SIZE],
            fft: [Complex::default(); FFT_SIZE],
            hps: [0.0; HPS_BINS],
            write_pos: 0,
            samples_since_fft: 0,
            detected_rpm: 0.0,
            confidence: 0.0,
        };
        detector.init_high_pass();
        detector.init_hann();
        detector
    }

    pub fn set_engine_configuration(
        &mut self,
        cylinder_count: i32,
        idle_rpm: f64,
        rev_limiter_rpm: f64,
    ) {
        self.cylinder_count = cylinder_count.clamp(1, 6);
        self.min_valid_rpm = (idle_rpm * 0.70).max(700.0);
        self.max_valid_rpm = (rev_limiter_rpm * 1.05).min(19_000.0);
    }

    fn init_high_pass(&mut self) {
        let w0 = 2.0 * PI * HIGH_PASS_CUTOFF_HZ / SAMPLE_RATE_HZ;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = sin_w0 / 2.0_f64.sqrt();
        let a0 = 1.0 + alpha;
        self.b0 = ((1.0 + cos_w0) * 0.5) / a0;
        self.b1 = -(1.0 + cos_w0) / a0;
        self.b2 = ((1.0 + cos_w0) * 0.5) / a0;
        self.a1 = (-2.0 * cos_w0) / a0;
        self.a2 = (1.0 - alpha) / a0;
        self.x1 = 0.0;
        self.x2 = 0.0;
        self.y1 = 0.0;
        self.y2 = 0.0;
    }

    fn init_hann(&mut self) {
        for (i, value) in self.hann.iter_mut().enumerate() {
            *value = 0.5 * (1.0 - (2.0 * PI * i as f64 / (FFT_SIZE - 1) as f64).cos());
        }
    }

    fn high_pass(&mut self, sample: f32) -> f64 {
        let x0 = sample as f64;
        let y0 = self.b0 * x0 + self.b1 * self.x1 + self.b2 * self.x2
            - self.a1 * self.y1
            - self.a2 * self.y2;
        self.x2 = self.x1;
        self.x1 = x0;
        self.y2 = self.y1;
        self.y1 = y0;
        y0
    }

    pub fn process_audio_samples(&mut self, samples: &[f32]) {
        for sample in samples {
            let filtered = self.high_pass(*sample);
            self.ring[self.write_pos] = filtered;
            self.write_pos = (self.write_pos + 1) % FFT_SIZE;
            self.samples_since_fft += 1;
            if self.samples_since_fft >= 1024 {
                self.samples_since_fft = 0;
                self.execute_fft_and_hps();
            }
        }
    }

    fn radix2_fft(buf: &mut [Complex; FFT_SIZE]) {
        let mut j = 0usize;
        for i in 1..FFT_SIZE {
            let mut bit = FFT_SIZE >> 1;
            while j & bit != 0 {
                j ^= bit;
                bit >>= 1;
            }
            j ^= bit;
            if i < j {
                buf.swap(i, j);
            }
        }

        let mut len = 2usize;
        while len <= FFT_SIZE {
            let angle = -2.0 * PI / len as f64;
            let wlen = Complex {
                re: angle.cos(),
                im: angle.sin(),
            };
            let half = len >> 1;
            let mut base = 0usize;
            while base < FFT_SIZE {
                let mut w = Complex { re: 1.0, im: 0.0 };
                for k in 0..half {
                    let u = buf[base + k];
                    let v = buf[base + k + half].mul(w);
                    buf[base + k] = u.add(v);
                    buf[base + k + half] = u.sub(v);
                    w = w.mul(wlen);
                }
                base += len;
            }
            len <<= 1;
        }
    }

    fn execute_fft_and_hps(&mut self) {
        let mut mean = 0.0;
        for i in 0..FFT_SIZE {
            mean += self.ring[(self.write_pos + i) % FFT_SIZE];
        }
        mean /= FFT_SIZE as f64;

        let mut rms_energy = 0.0;
        for i in 0..FFT_SIZE {
            let idx = (self.write_pos + i) % FFT_SIZE;
            let value = self.ring[idx] - mean;
            rms_energy += value * value;
            self.fft[i] = Complex {
                re: value * self.hann[i],
                im: 0.0,
            };
        }
        rms_energy = (rms_energy / FFT_SIZE as f64).sqrt();
        if rms_energy < 1e-4 {
            self.confidence *= 0.85;
            return;
        }

        Self::radix2_fft(&mut self.fft);

        let mut magnitude = [0.0f64; HALF_BINS];
        for (bin, value) in magnitude.iter_mut().enumerate() {
            *value = self.fft[bin].magnitude() + 1e-9;
        }

        let bin_hz = SAMPLE_RATE_HZ / FFT_SIZE as f64;
        let min_firing_hz =
            HIGH_PASS_CUTOFF_HZ.max(self.min_valid_rpm * self.cylinder_count as f64 / 120.0);
        let max_firing_hz = self.max_valid_rpm * self.cylinder_count as f64 / 120.0;
        let min_bin = 2usize.max((min_firing_hz / bin_hz).floor() as usize);
        let max_bin = (HPS_BINS - 2).min((max_firing_hz / bin_hz).ceil() as usize);
        if min_bin >= max_bin {
            return;
        }

        let mut hps_peak = min_bin;
        let mut max_hps = 0.0;
        let mut sum_hps = 0.0;
        for k in min_bin..=max_bin {
            let log_geo = 0.25
                * (magnitude[k].ln()
                    + magnitude[2 * k].ln()
                    + magnitude[3 * k].ln()
                    + magnitude[4 * k].ln());
            let y = log_geo.exp();
            self.hps[k] = y;
            sum_hps += y;
            if y > max_hps {
                max_hps = y;
                hps_peak = k;
            }
        }

        // Strongest raw bin. A pure tone has no harmonics, so the product
        // spectrum can peak on the skirt of the fundamental: the original
        // detector reported a clean 60 Hz tone as 1406 rpm (bin 2) instead of
        // 3600 rpm (bin 5).
        let mut argmax_bin = min_bin;
        for k in min_bin..=max_bin {
            if magnitude[k] > magnitude[argmax_bin] {
                argmax_bin = k;
            }
        }

        // Trust the harmonic product only when the chosen fundamental carries
        // a real share of the band energy. Otherwise fall back to the raw
        // spectrum, which is exactly right for a single-tone signal and is
        // what stops a wind whistle from inventing an idle speed.
        let use_hps = magnitude[hps_peak] >= 0.30 * magnitude[argmax_bin];
        let peak_bin = if use_hps { hps_peak } else { argmax_bin };
        let spectrum: &[f64] = if use_hps { &self.hps } else { &magnitude };

        let mut fine_bin = peak_bin as f64;
        if peak_bin > min_bin && peak_bin < max_bin {
            let alpha = (spectrum[peak_bin - 1] + 1e-18).ln();
            let beta = (spectrum[peak_bin] + 1e-18).ln();
            let gamma = (spectrum[peak_bin + 1] + 1e-18).ln();
            let denom = alpha - 2.0 * beta + gamma;
            if denom.abs() > 1e-9 {
                let delta = 0.5 * (alpha - gamma) / denom;
                fine_bin += clamp(delta, -0.5, 0.5);
            }
        }

        let peak_hz = fine_bin * bin_hz;
        let raw_rpm = peak_hz * 120.0 / self.cylinder_count as f64;

        // Spectral SNR. The product spectrum already averages four bins, so
        // its own peak-to-mean ratio is the right confidence for an engine
        // with harmonics. A single-tone signal is scored against the bins
        // outside the peak's main lobe instead, which is what makes a clean
        // tone read as "certain" rather than "barely plausible".
        let band_bins = (max_bin - min_bin + 1) as f64;
        let snr = if use_hps {
            let average_hps = sum_hps / band_bins;
            if average_hps > 1e-18 {
                max_hps / average_hps
            } else {
                1.0
            }
        } else {
            let mut noise_sum = 0.0;
            let mut noise_bins = 0usize;
            for (k, value) in magnitude.iter().enumerate().take(max_bin + 1).skip(min_bin) {
                if k.abs_diff(peak_bin) > 3 {
                    noise_sum += *value;
                    noise_bins += 1;
                }
            }
            let noise_mean = noise_sum / noise_bins.max(1) as f64;
            magnitude[peak_bin] / noise_mean.max(1e-18)
        };
        self.confidence = clamp((snr - 3.0) / 18.0, 0.0, 1.0);
        if self.confidence > 0.25 {
            self.detected_rpm = if self.detected_rpm <= 0.0 {
                raw_rpm
            } else {
                0.65 * self.detected_rpm + 0.35 * raw_rpm
            };
        }
    }

    pub fn detected_rpm(&self) -> f64 {
        self.detected_rpm
    }

    pub fn confidence(&self) -> f64 {
        self.confidence
    }

    pub fn is_valid(&self) -> bool {
        self.confidence > 0.35
    }

    pub fn reset(&mut self) {
        self.ring = [0.0; FFT_SIZE];
        self.fft = [Complex::default(); FFT_SIZE];
        self.hps = [0.0; HPS_BINS];
        self.write_pos = 0;
        self.samples_since_fft = 0;
        self.detected_rpm = 0.0;
        self.confidence = 0.0;
        self.init_high_pass();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn feed_tone(detector: &mut AcousticRpmDetector, firing_hz: f64, samples: usize) {
        let mut buffer = Vec::with_capacity(1024);
        for i in 0..samples {
            let t = i as f64 / SAMPLE_RATE_HZ;
            let fundamental = (2.0 * PI * firing_hz * t).sin();
            let harmonic2 = 0.55 * (2.0 * PI * 2.0 * firing_hz * t).sin();
            let harmonic3 = 0.30 * (2.0 * PI * 3.0 * firing_hz * t).sin();
            let harmonic4 = 0.20 * (2.0 * PI * 4.0 * firing_hz * t).sin();
            buffer.push(((fundamental + harmonic2 + harmonic3 + harmonic4) * 0.22) as f32);
            if buffer.len() == 1024 {
                detector.process_audio_samples(&buffer);
                buffer.clear();
            }
        }
        if !buffer.is_empty() {
            detector.process_audio_samples(&buffer);
        }
    }

    #[test]
    fn detects_four_cylinder_tone() {
        let mut detector = AcousticRpmDetector::new();
        detector.set_engine_configuration(4, 1200.0, 12_000.0);
        // 3000 RPM, 4 cylinders -> 100 Hz firing frequency.
        feed_tone(&mut detector, 100.0, 48_000);
        assert!(
            detector.confidence() > 0.2,
            "confidence {}",
            detector.confidence()
        );
        assert!(
            (detector.detected_rpm() - 3000.0).abs() < 180.0,
            "rpm {}",
            detector.detected_rpm()
        );
    }

    #[test]
    fn silence_decays_confidence() {
        let mut detector = AcousticRpmDetector::new();
        detector.set_engine_configuration(1, 1000.0, 9000.0);
        feed_tone(&mut detector, 50.0, 48_000);
        detector.process_audio_samples(&vec![0.0; 96_000]);
        assert!(
            detector.confidence() < 0.2,
            "confidence {}",
            detector.confidence()
        );
    }
}
