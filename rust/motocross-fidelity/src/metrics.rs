//! SSIM, CIE76 delta-E and the letterbox mask used by the fidelity gate.

use crate::imageops::Rgb;

pub const SSIM_WINDOW: usize = 8;
pub const SSIM_L: f64 = 255.0;
pub const SSIM_C1: f64 = (0.01 * SSIM_L) * (0.01 * SSIM_L);
pub const SSIM_C2: f64 = (0.03 * SSIM_L) * (0.03 * SSIM_L);
pub const BLANK_DARK: f64 = 12.0;
pub const BLANK_LIGHT: f64 = 243.0;
pub const MIN_MASK_COVERAGE: f64 = 0.05;
pub const EPS: f64 = 1e-12;

/// Why a pair cannot produce a comparable number.
#[derive(Debug, Clone, PartialEq)]
pub enum MetricsError {
    Uniform(&'static str),
    TooSmall { width: u32, height: u32 },
    MaskCoverage(f64),
    NoComparablePixels,
}

impl std::fmt::Display for MetricsError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::Uniform(role) => write!(
                f,
                "{role} dial crop is uniform (no dial content in the box; letterbox?)"
            ),
            Self::TooSmall { width, height } => write!(
                f,
                "dial crop {width}x{height} is smaller than the {SSIM_WINDOW}x{SSIM_WINDOW} SSIM window"
            ),
            Self::MaskCoverage(coverage) => write!(
                f,
                "only {:.1}% of the crop is comparable (both images blank elsewhere; letterbox mask swallowed the dial)",
                coverage * 100.0
            ),
            Self::NoComparablePixels => {
                write!(f, "no comparable pixels survived the letterbox mask")
            }
        }
    }
}

/// Everything a measurement reports besides the verdict.
#[derive(Debug, Clone)]
pub struct Metrics {
    pub ssim: f64,
    pub deltae_mean: f64,
    pub deltae_p95: f64,
    pub mask_coverage: f64,
    pub heatmap: Rgb,
}

/// Compute SSIM, mean/p95 delta-E76 and the difference heatmap.
pub fn compute(reference: &Rgb, render: &Rgb) -> Result<Metrics, MetricsError> {
    debug_assert_eq!(reference.width, render.width);
    debug_assert_eq!(reference.height, render.height);

    let width = reference.width as usize;
    let height = reference.height as usize;
    if width < SSIM_WINDOW || height < SSIM_WINDOW {
        return Err(MetricsError::TooSmall {
            width: reference.width,
            height: reference.height,
        });
    }

    if color_std(reference) < 1.0 {
        return Err(MetricsError::Uniform("reference"));
    }
    if color_std(render) < 1.0 {
        return Err(MetricsError::Uniform("render"));
    }

    let mut luma_a = Vec::with_capacity(width * height);
    let mut luma_b = Vec::with_capacity(width * height);
    for y in 0..height {
        for x in 0..width {
            luma_a.push(luma(reference.pixel(x as u32, y as u32)));
            luma_b.push(luma(render.pixel(x as u32, y as u32)));
        }
    }

    let ssim = ssim_mean(&luma_a, &luma_b, width, height);

    let total = width * height;
    let mut mask = vec![false; total];
    let mut covered = 0usize;
    for index in 0..total {
        let blank_a = luma_a[index] < BLANK_DARK || luma_a[index] > BLANK_LIGHT;
        let blank_b = luma_b[index] < BLANK_DARK || luma_b[index] > BLANK_LIGHT;
        if !(blank_a && blank_b) {
            mask[index] = true;
            covered += 1;
        }
    }
    let coverage = covered as f64 / total as f64;
    if coverage < MIN_MASK_COVERAGE {
        return Err(MetricsError::MaskCoverage(coverage));
    }

    let mut deltas = Vec::with_capacity(covered);
    for y in 0..height {
        for x in 0..width {
            if !mask[y * width + x] {
                continue;
            }
            let reference_pixel = reference.pixel(x as u32, y as u32);
            let render_pixel = render.pixel(x as u32, y as u32);
            let lab_a = srgb_to_lab(reference_pixel);
            let lab_b = srgb_to_lab(render_pixel);
            let dl = lab_a[0] - lab_b[0];
            let da = lab_a[1] - lab_b[1];
            let db = lab_a[2] - lab_b[2];
            deltas.push((dl * dl + da * da + db * db).sqrt());
        }
    }
    if deltas.is_empty() {
        return Err(MetricsError::NoComparablePixels);
    }

    let deltae_mean = deltas.iter().sum::<f64>() / deltas.len() as f64;
    let deltae_p95 = percentile_95(&mut deltas);
    let heatmap = difference_heatmap(reference, render);

    Ok(Metrics {
        ssim,
        deltae_mean,
        deltae_p95,
        mask_coverage: coverage,
        heatmap,
    })
}

fn luma(pixel: [u8; 3]) -> f64 {
    0.2126 * pixel[0] as f64 + 0.7152 * pixel[1] as f64 + 0.0722 * pixel[2] as f64
}

fn color_std(image: &Rgb) -> f64 {
    let n = image.data.len() as f64;
    let mean = image.data.iter().map(|v| *v as f64).sum::<f64>() / n;
    let variance = image
        .data
        .iter()
        .map(|v| {
            let delta = *v as f64 - mean;
            delta * delta
        })
        .sum::<f64>()
        / n;
    variance.sqrt()
}

fn integral(values: &[f64], width: usize, height: usize) -> Vec<f64> {
    let stride = width + 1;
    let mut out = vec![0.0; stride * (height + 1)];
    for y in 0..height {
        let mut row_sum = 0.0;
        for x in 0..width {
            row_sum += values[y * width + x];
            out[(y + 1) * stride + (x + 1)] = out[y * stride + (x + 1)] + row_sum;
        }
    }
    out
}

#[inline]
fn box_sum(integral: &[f64], stride: usize, x: usize, y: usize, window: usize) -> f64 {
    integral[(y + window) * stride + (x + window)]
        - integral[y * stride + (x + window)]
        - integral[(y + window) * stride + x]
        + integral[y * stride + x]
}

fn ssim_mean(a: &[f64], b: &[f64], width: usize, height: usize) -> f64 {
    let window = SSIM_WINDOW;
    let n = (window * window) as f64;
    let mut a2 = Vec::with_capacity(a.len());
    let mut b2 = Vec::with_capacity(b.len());
    let mut ab = Vec::with_capacity(a.len());
    for index in 0..a.len() {
        a2.push(a[index] * a[index]);
        b2.push(b[index] * b[index]);
        ab.push(a[index] * b[index]);
    }
    let stride = width + 1;
    let ia = integral(a, width, height);
    let ib = integral(b, width, height);
    let ia2 = integral(&a2, width, height);
    let ib2 = integral(&b2, width, height);
    let iab = integral(&ab, width, height);

    let mut sum = 0.0;
    let mut count = 0usize;
    let max_y = height - window + 1;
    let max_x = width - window + 1;
    for y in 0..max_y {
        for x in 0..max_x {
            let mu_a = box_sum(&ia, stride, x, y, window) / n;
            let mu_b = box_sum(&ib, stride, x, y, window) / n;
            let var_a = (box_sum(&ia2, stride, x, y, window) / n - mu_a * mu_a).max(0.0);
            let var_b = (box_sum(&ib2, stride, x, y, window) / n - mu_b * mu_b).max(0.0);
            let cov = box_sum(&iab, stride, x, y, window) / n - mu_a * mu_b;
            let numerator = (2.0 * mu_a * mu_b + SSIM_C1) * (2.0 * cov + SSIM_C2);
            let denominator = (mu_a * mu_a + mu_b * mu_b + SSIM_C1) * (var_a + var_b + SSIM_C2);
            sum += numerator / denominator.max(EPS);
            count += 1;
        }
    }
    sum / count as f64
}

fn srgb_to_lab(pixel: [u8; 3]) -> [f64; 3] {
    let mut linear = [0.0f64; 3];
    for (index, channel) in pixel.iter().enumerate() {
        let c = *channel as f64 / 255.0;
        linear[index] = if c <= 0.04045 {
            c / 12.92
        } else {
            ((c + 0.055) / 1.055).powf(2.4)
        };
    }

    let x = 0.4124564 * linear[0] + 0.3575761 * linear[1] + 0.1804375 * linear[2];
    let y = 0.2126729 * linear[0] + 0.7151522 * linear[1] + 0.0721750 * linear[2];
    let z = 0.0193339 * linear[0] + 0.1191920 * linear[1] + 0.9503041 * linear[2];

    let delta = 6.0 / 29.0;
    let delta3 = delta * delta * delta;
    let f = |value: f64| {
        if value > delta3 {
            value.cbrt()
        } else {
            value / (3.0 * delta * delta) + 4.0 / 29.0
        }
    };
    let fx = f(x / 0.95047);
    let fy = f(y);
    let fz = f(z / 1.08883);

    [116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz)]
}

fn percentile_95(values: &mut [f64]) -> f64 {
    values.sort_by(|a, b| a.partial_cmp(b).unwrap_or(std::cmp::Ordering::Equal));
    let n = values.len();
    if n == 0 {
        return 0.0;
    }
    let rank = 0.95 * (n as f64 - 1.0);
    let lower = rank.floor() as usize;
    let upper = rank.ceil() as usize;
    let weight = rank - lower as f64;
    values[lower] + (values[upper] - values[lower]) * weight
}

fn difference_heatmap(reference: &Rgb, render: &Rgb) -> Rgb {
    let mut heat = Rgb::filled(reference.width, reference.height, [0, 0, 0]);
    for y in 0..reference.height {
        for x in 0..reference.width {
            let a = reference.pixel(x, y);
            let b = render.pixel(x, y);
            let diff = (a[0] as f64 - b[0] as f64).abs()
                + (a[1] as f64 - b[1] as f64).abs()
                + (a[2] as f64 - b[2] as f64).abs();
            let t = (diff / 3.0 / 255.0).clamp(0.0, 1.0);
            let color = [
                (128.0 + 127.0 * t).clamp(0.0, 255.0) as u8,
                (128.0 * (1.0 - t)).clamp(0.0, 255.0) as u8,
                (128.0 * (1.0 - t)).clamp(0.0, 255.0) as u8,
            ];
            heat.set_pixel(x, y, color);
        }
    }
    heat
}

/// UTC timestamp in the Python tool's RFC3339 shape.
pub fn rfc3339_now() -> String {
    let seconds = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|duration| duration.as_secs())
        .unwrap_or(0);
    let days = (seconds / 86_400) as i64;
    let day_seconds = (seconds % 86_400) as u32;
    let (year, month, day) = civil_from_days(days);
    let hour = day_seconds / 3_600;
    let minute = (day_seconds % 3_600) / 60;
    let second = day_seconds % 60;
    format!("{year:04}-{month:02}-{day:02}T{hour:02}:{minute:02}:{second:02}Z")
}

fn civil_from_days(days: i64) -> (i64, u32, u32) {
    let z = days + 719_468;
    let era = if z >= 0 { z } else { z - 146_096 } / 146_097;
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1_460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = doy - (153 * mp + 2) / 5 + 1;
    let m = if mp < 10 { mp + 3 } else { mp - 9 };
    (if m <= 2 { y + 1 } else { y }, m as u32, d as u32)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn percentile_uses_linear_interpolation() {
        let mut values = vec![0.0, 10.0, 20.0, 30.0, 40.0];
        assert!((percentile_95(&mut values) - 38.0).abs() < 1e-12);
    }

    #[test]
    fn lab_black_and_white_are_expected() {
        let black = srgb_to_lab([0, 0, 0]);
        assert!(black[0].abs() < 1e-9);
        assert!(black[1].abs() < 1e-9);
        assert!(black[2].abs() < 1e-9);
        let white = srgb_to_lab([255, 255, 255]);
        // The published matrix rows sum to the D65 white point only to seven
        // decimals, so L* lands a few micro-units from 100.
        assert!((white[0] - 100.0).abs() < 1e-4);
        assert!(white[1].abs() < 1e-4);
        assert!(white[2].abs() < 1e-4);
    }

    #[test]
    fn identical_images_have_zero_delta_e_and_one_ssim() {
        let mut image = Rgb::filled(32, 32, [0, 0, 0]);
        for y in 0..32 {
            for x in 0..32 {
                image.set_pixel(x, y, [((x * 7) % 256) as u8, ((y * 11) % 256) as u8, 90]);
            }
        }
        let metrics = compute(&image, &image).unwrap();
        assert!((metrics.ssim - 1.0).abs() < 1e-9);
        assert!(metrics.deltae_mean.abs() < 1e-9);
        // A few pixels are blank in both images, so the mask is not the whole
        // crop even when the pair is identical.
        assert!(metrics.mask_coverage > 0.9);
    }
}
