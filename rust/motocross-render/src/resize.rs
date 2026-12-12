//! Deterministic high-quality pixmap resampling.
//!
//! The OEM reference is 2236x1170 while the delivery artifact is 2400x1080.
//! The scene is authored in reference space and resized once with a separable
//! Lanczos-3 kernel, so the layout fractions survive the aspect change without
//! cropping. Alpha is forced opaque because every gauge frame is opaque.

use tiny_skia::Pixmap;

/// Resamples `src` to `width` x `height` with a separable Lanczos-3 kernel.
///
/// Returns `None` for a zero-sized target. A same-size request returns a
/// byte-for-byte clone so callers can treat resizing as idempotent.
pub fn resize_lanczos(src: &Pixmap, width: u32, height: u32) -> Option<Pixmap> {
    if width == 0 || height == 0 {
        return None;
    }
    let sw = src.width() as usize;
    let sh = src.height() as usize;
    if sw == 0 || sh == 0 {
        return None;
    }
    if sw == width as usize && sh == height as usize {
        return Some(src.clone());
    }

    let src_data = src.data();
    let dw = width as usize;
    let dh = height as usize;
    let x_weights = axis_weights(sw, dw);
    let y_weights = axis_weights(sh, dh);

    // Horizontal pass into an f32 scratch buffer.
    let mut tmp = vec![0.0f32; dw * sh * 4];
    for y in 0..sh {
        for (ox, taps) in x_weights.iter().enumerate() {
            let mut acc = [0.0f32; 4];
            for &(sx, weight) in taps {
                let index = (y * sw + sx) * 4;
                for channel in 0..4 {
                    acc[channel] += f32::from(src_data[index + channel]) * weight;
                }
            }
            let out = (y * dw + ox) * 4;
            tmp[out..out + 4].copy_from_slice(&acc);
        }
    }

    // Vertical pass straight into the destination pixmap.
    let mut out = Pixmap::new(width, height)?;
    let out_data = out.data_mut();
    for (oy, taps) in y_weights.iter().enumerate() {
        for x in 0..dw {
            let mut acc = [0.0f32; 4];
            for &(sy, weight) in taps {
                let index = (sy * dw + x) * 4;
                for channel in 0..4 {
                    acc[channel] += tmp[index + channel] * weight;
                }
            }
            let index = (oy * dw + x) * 4;
            out_data[index] = acc[0].round().clamp(0.0, 255.0) as u8;
            out_data[index + 1] = acc[1].round().clamp(0.0, 255.0) as u8;
            out_data[index + 2] = acc[2].round().clamp(0.0, 255.0) as u8;
            out_data[index + 3] = 255;
        }
    }
    Some(out)
}

fn axis_weights(src: usize, dst: usize) -> Vec<Vec<(usize, f32)>> {
    let scale = src as f32 / dst as f32;
    let filter_scale = scale.max(1.0);
    let support = 3.0 * filter_scale;
    let last = src.saturating_sub(1) as i32;
    let mut result = Vec::with_capacity(dst);
    for index in 0..dst {
        let center = (index as f32 + 0.5) * scale - 0.5;
        let left = (center - support).floor() as i32;
        let right = (center + support).ceil() as i32;
        let mut taps: Vec<(usize, f32)> = Vec::with_capacity((right - left + 1) as usize);
        let mut sum = 0.0f32;
        for tap in left..=right {
            let weight = lanczos3((tap as f32 - center) / filter_scale);
            if weight == 0.0 {
                continue;
            }
            let source = tap.clamp(0, last) as usize;
            taps.push((source, weight));
            sum += weight;
        }
        if sum == 0.0 {
            let source = center.round().clamp(0.0, last as f32) as usize;
            taps.clear();
            taps.push((source, 1.0));
        } else {
            for tap in &mut taps {
                tap.1 /= sum;
            }
        }
        result.push(taps);
    }
    result
}

fn lanczos3(x: f32) -> f32 {
    if x == 0.0 {
        return 1.0;
    }
    let ax = x.abs();
    if ax >= 3.0 {
        return 0.0;
    }
    let pix = std::f32::consts::PI * x;
    (pix.sin() / pix) * ((pix / 3.0).sin() / (pix / 3.0))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn solid(width: u32, height: u32, rgba: [u8; 4]) -> Pixmap {
        let mut pixmap = Pixmap::new(width, height).expect("pixmap");
        for pixel in pixmap.data_mut().chunks_exact_mut(4) {
            pixel.copy_from_slice(&rgba);
        }
        pixmap
    }

    #[test]
    fn identity_is_byte_exact() {
        let source = solid(7, 5, [10, 20, 30, 255]);
        let out = resize_lanczos(&source, 7, 5).expect("resize");
        assert_eq!(out.data(), source.data());
    }

    #[test]
    fn dimensions_and_opaque_alpha() {
        let source = solid(20, 10, [100, 120, 140, 255]);
        let out = resize_lanczos(&source, 40, 15).expect("resize");
        assert_eq!((out.width(), out.height()), (40, 15));
        assert!(out.data().chunks_exact(4).all(|pixel| pixel[3] == 255));
    }

    #[test]
    fn solid_stays_solid() {
        let source = solid(16, 16, [12, 34, 56, 255]);
        let out = resize_lanczos(&source, 31, 9).expect("resize");
        for pixel in out.data().chunks_exact(4) {
            assert!((i32::from(pixel[0]) - 12).abs() <= 1);
            assert!((i32::from(pixel[1]) - 34).abs() <= 1);
            assert!((i32::from(pixel[2]) - 56).abs() <= 1);
        }
    }

    #[test]
    fn zero_target_is_none() {
        let source = solid(4, 4, [0, 0, 0, 255]);
        assert!(resize_lanczos(&source, 0, 10).is_none());
        assert!(resize_lanczos(&source, 10, 0).is_none());
    }
}
