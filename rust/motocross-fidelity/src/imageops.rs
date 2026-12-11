//! Small RGB8 image buffer plus the exact 8-bit Lanczos path used by Pillow.
//!
//! Pillow's `Image.Resampling.LANCZOS` is a two-pass separable convolution
//! with normalised f64 coefficients quantised to 22-bit fixed point between
//! passes. The fidelity harness must agree with the v6 Python tool, so this
//! module ports that arithmetic instead of relying on a generic resampler.

use std::f64::consts::PI;

/// Interleaved RGB8 pixels.
#[derive(Clone, Debug)]
pub struct Rgb {
    pub width: u32,
    pub height: u32,
    pub data: Vec<u8>,
}

impl Rgb {
    pub fn new(width: u32, height: u32, data: Vec<u8>) -> Self {
        assert_eq!(data.len(), width as usize * height as usize * 3);
        Self {
            width,
            height,
            data,
        }
    }

    pub fn filled(width: u32, height: u32, color: [u8; 3]) -> Self {
        let mut data = Vec::with_capacity(width as usize * height as usize * 3);
        for _ in 0..width as usize * height as usize {
            data.extend_from_slice(&color);
        }
        Self {
            width,
            height,
            data,
        }
    }

    #[inline]
    pub fn pixel(&self, x: u32, y: u32) -> [u8; 3] {
        let index = (y as usize * self.width as usize + x as usize) * 3;
        [self.data[index], self.data[index + 1], self.data[index + 2]]
    }

    #[inline]
    pub fn set_pixel(&mut self, x: u32, y: u32, color: [u8; 3]) {
        let index = (y as usize * self.width as usize + x as usize) * 3;
        self.data[index] = color[0];
        self.data[index + 1] = color[1];
        self.data[index + 2] = color[2];
    }

    /// Axis-aligned crop using Pillow's `(left, upper, right, lower)` box.
    pub fn crop(&self, x1: u32, y1: u32, x2: u32, y2: u32) -> Self {
        assert!(x1 < x2 && y1 < y2 && x2 <= self.width && y2 <= self.height);
        let width = x2 - x1;
        let height = y2 - y1;
        let mut data = Vec::with_capacity(width as usize * height as usize * 3);
        for y in y1..y2 {
            let start = (y as usize * self.width as usize + x1 as usize) * 3;
            let end = start + width as usize * 3;
            data.extend_from_slice(&self.data[start..end]);
        }
        Self {
            width,
            height,
            data,
        }
    }

    /// Centre trim to `target_aspect` (width / height), matching the Python
    /// tool's `--aspect-fit crop`.
    pub fn centre_trim_to_aspect(&self, target_aspect: f64) -> (Self, AspectTrim) {
        let rw = self.width as f64;
        let rh = self.height as f64;
        if rw / rh > target_aspect {
            let new_w = (rh * target_aspect).round_ties_even() as u32;
            let left = (self.width - new_w) / 2;
            (
                self.crop(left, 0, left + new_w, self.height),
                AspectTrim::Width {
                    from: self.width,
                    to: new_w,
                    offset: left,
                },
            )
        } else if rw / rh < target_aspect {
            let new_h = (rw / target_aspect).round_ties_even() as u32;
            let top = (self.height - new_h) / 2;
            (
                self.crop(0, top, self.width, top + new_h),
                AspectTrim::Height {
                    from: self.height,
                    to: new_h,
                    offset: top,
                },
            )
        } else {
            (self.clone(), AspectTrim::None)
        }
    }

    /// Two-pass Lanczos3 resize with Pillow's 22-bit fixed-point arithmetic.
    pub fn resize_lanczos(&self, out_width: u32, out_height: u32) -> Self {
        if out_width == self.width && out_height == self.height {
            return self.clone();
        }
        if out_width == 0 || out_height == 0 {
            return Self::filled(out_width.max(1), out_height.max(1), [0, 0, 0]);
        }

        let horizontal = if out_width != self.width {
            Some(ResamplePlan::new(self.width, out_width))
        } else {
            None
        };
        let vertical = if out_height != self.height {
            Some(ResamplePlan::new(self.height, out_height))
        } else {
            None
        };

        let intermediate = match horizontal {
            Some(plan) => resample_horizontal(self, &plan),
            None => self.clone(),
        };
        match vertical {
            Some(plan) => resample_vertical(&intermediate, &plan, out_width),
            None => intermediate,
        }
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum AspectTrim {
    None,
    Width { from: u32, to: u32, offset: u32 },
    Height { from: u32, to: u32, offset: u32 },
}

const PRECISION_BITS: i64 = 22;
const HALF: i64 = 1 << (PRECISION_BITS - 1);

struct ResamplePlan {
    bounds: Vec<(usize, usize)>,
    coeffs: Vec<Vec<i64>>,
}

impl ResamplePlan {
    fn new(in_size: u32, out_size: u32) -> Self {
        let scale = in_size as f64 / out_size as f64;
        let filterscale = scale.max(1.0);
        let support = 3.0 * filterscale;
        let ksize = (support.ceil() as usize) * 2 + 1;
        let mut bounds = Vec::with_capacity(out_size as usize);
        let mut coeffs = Vec::with_capacity(out_size as usize);

        for out in 0..out_size {
            let center = (out as f64 + 0.5) * scale;
            let ss = 1.0 / filterscale;
            let mut xmin = (center - support + 0.5) as i64;
            if xmin < 0 {
                xmin = 0;
            }
            let mut xmax = (center + support + 0.5) as i64;
            if xmax > in_size as i64 {
                xmax = in_size as i64;
            }
            let count = (xmax - xmin).max(0) as usize;

            let mut weights = vec![0.0f64; count];
            let mut sum = 0.0;
            for (offset, weight) in weights.iter_mut().enumerate() {
                let sample = offset as f64 + xmin as f64 - center + 0.5;
                *weight = lanczos(sample * ss);
                sum += *weight;
            }
            if sum != 0.0 {
                for weight in &mut weights {
                    *weight /= sum;
                }
            }

            let mut quantised = vec![0i64; ksize];
            for (index, weight) in weights.iter().enumerate() {
                let value = weight * (1i64 << PRECISION_BITS) as f64;
                quantised[index] = if *weight < 0.0 {
                    (value - 0.5) as i64
                } else {
                    (value + 0.5) as i64
                };
            }

            bounds.push((xmin as usize, count));
            coeffs.push(quantised);
        }

        Self { bounds, coeffs }
    }
}

fn sinc(x: f64) -> f64 {
    if x == 0.0 {
        1.0
    } else {
        let x = x * PI;
        x.sin() / x
    }
}

fn lanczos(x: f64) -> f64 {
    if (-3.0..3.0).contains(&x) {
        sinc(x) * sinc(x / 3.0)
    } else {
        0.0
    }
}

fn clip8(value: i64) -> u8 {
    ((value >> PRECISION_BITS).clamp(0, 255)) as u8
}

fn resample_horizontal(source: &Rgb, plan: &ResamplePlan) -> Rgb {
    let out_width = plan.bounds.len() as u32;
    let mut data = Vec::with_capacity(out_width as usize * source.height as usize * 3);
    for y in 0..source.height {
        for (out_x, (xmin, count)) in plan.bounds.iter().enumerate() {
            let coeffs = &plan.coeffs[out_x];
            let mut sums = [HALF; 3];
            for (offset, coefficient) in coeffs.iter().enumerate().take(*count) {
                let source_x = xmin + offset;
                let index = (y as usize * source.width as usize + source_x) * 3;
                sums[0] += source.data[index] as i64 * coefficient;
                sums[1] += source.data[index + 1] as i64 * coefficient;
                sums[2] += source.data[index + 2] as i64 * coefficient;
            }
            data.push(clip8(sums[0]));
            data.push(clip8(sums[1]));
            data.push(clip8(sums[2]));
        }
    }
    Rgb::new(out_width, source.height, data)
}

fn resample_vertical(source: &Rgb, plan: &ResamplePlan, out_width: u32) -> Rgb {
    let out_height = plan.bounds.len() as u32;
    let mut data = Vec::with_capacity(out_width as usize * out_height as usize * 3);
    for (out_y, (ymin, count)) in plan.bounds.iter().enumerate() {
        let coeffs = &plan.coeffs[out_y];
        for x in 0..out_width {
            let mut sums = [HALF; 3];
            for (offset, coefficient) in coeffs.iter().enumerate().take(*count) {
                let source_y = ymin + offset;
                let index = (source_y * source.width as usize + x as usize) * 3;
                sums[0] += source.data[index] as i64 * coefficient;
                sums[1] += source.data[index + 1] as i64 * coefficient;
                sums[2] += source.data[index + 2] as i64 * coefficient;
            }
            data.push(clip8(sums[0]));
            data.push(clip8(sums[1]));
            data.push(clip8(sums[2]));
        }
    }
    Rgb::new(out_width, out_height, data)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn identical_size_is_a_no_op() {
        let image = Rgb::filled(4, 3, [10, 20, 30]);
        assert_eq!(image.resize_lanczos(4, 3).data, image.data);
    }

    #[test]
    fn resize_keeps_solid_colour() {
        let image = Rgb::filled(9, 7, [12, 200, 90]);
        let resized = image.resize_lanczos(23, 17);
        assert!(resized.data.chunks_exact(3).all(|p| p == [12, 200, 90]));
    }

    #[test]
    fn centre_trim_records_the_removed_width() {
        let image = Rgb::filled(100, 50, [0, 0, 0]);
        let (trimmed, trim) = image.centre_trim_to_aspect(1.0);
        assert_eq!(trimmed.width, 50);
        assert_eq!(
            trim,
            AspectTrim::Width {
                from: 100,
                to: 50,
                offset: 25
            }
        );
    }
}
