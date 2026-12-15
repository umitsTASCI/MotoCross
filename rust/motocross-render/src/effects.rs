//! Deterministic effects that tiny-skia does not provide directly.
//!
//! Glows, drop shadows and inner shadows are alpha masks blurred by three box
//! passes, then coloured and composited. The blur is integer-only, so the same
//! mask bytes are produced on every host and backend.

use tiny_skia::{Mask, Pixmap, Transform};

use crate::color::Srgba8;
use crate::draw_list::Rect;

/// Three-pass box blur approximating a Gaussian of `sigma` pixels.
pub fn blur_mask(mask: &mut Mask, sigma: f32) {
    let sigma = sigma.max(0.0);
    if sigma < 0.5 {
        return;
    }
    let radius = ((sigma * 0.85).round() as usize).clamp(1, 256);
    let width = mask.width() as usize;
    let height = mask.height() as usize;
    let mut scratch = vec![0u8; width * height];

    for _ in 0..3 {
        blur_rows(mask.data_mut(), &mut scratch, width, height, radius);
        // Transpose through scratch, blur columns, transpose back.
        transpose(&scratch, mask.data_mut(), width, height);
        blur_rows(mask.data_mut(), &mut scratch, height, width, radius);
        transpose(&scratch, mask.data_mut(), height, width);
    }
}

fn blur_rows(input: &[u8], output: &mut [u8], width: usize, height: usize, radius: usize) {
    let window = (radius * 2 + 1) as u32;
    for y in 0..height {
        let row = &input[y * width..(y + 1) * width];
        let out = &mut output[y * width..(y + 1) * width];
        // Prime the sliding window with the left edge clamped.
        let mut sum = u32::from(row[0]) * (radius as u32 + 1);
        for x in 1..=radius {
            sum += u32::from(row[x.min(width - 1)]);
        }
        for (x, value) in out.iter_mut().enumerate() {
            *value = ((sum + window / 2) / window) as u8;
            let remove = row[x.saturating_sub(radius)];
            let add = row[(x + radius + 1).min(width - 1)];
            sum = sum + u32::from(add) - u32::from(remove);
        }
    }
}

fn transpose(input: &[u8], output: &mut [u8], width: usize, height: usize) {
    for y in 0..height {
        for x in 0..width {
            output[x * height + y] = input[y * width + x];
        }
    }
}

/// Converts an alpha mask to a premultiplied colour pixmap.
pub fn mask_to_pixmap(mask: &Mask, color: Srgba8) -> Option<Pixmap> {
    let width = mask.width();
    let height = mask.height();
    let mut pixmap = Pixmap::new(width, height)?;
    let data = pixmap.data_mut();
    for (index, alpha) in mask.data().iter().enumerate() {
        if *alpha == 0 {
            continue;
        }
        let a = u16::from(*alpha);
        // The pixmap is premultiplied: the stored colour is `channel * alpha`,
        // where `alpha` already includes the requested colour's own alpha.
        // Multiplying by the mask alone leaves translucent bright colours with
        // rgb far above their alpha, which source-over then adds almost
        // opaquely (an opaque white glow instead of a faint halo).
        let alpha = ((a * u16::from(color.a) + 127) / 255) as u8;
        let coverage = u16::from(alpha);
        let scale = |channel: u8| -> u8 { ((u16::from(channel) * coverage + 127) / 255) as u8 };
        let offset = index * 4;
        data[offset] = scale(color.r);
        data[offset + 1] = scale(color.g);
        data[offset + 2] = scale(color.b);
        data[offset + 3] = alpha;
    }
    Some(pixmap)
}

/// Builds a mask covering a rounded rectangle.
pub fn rounded_rect_mask(width: u32, height: u32, rect: Rect, radius: f32) -> Option<Mask> {
    let path = crate::shapes::rounded_rect_path(rect, radius)?;
    let mut mask = Mask::new(width, height)?;
    mask.fill_path(
        &path,
        tiny_skia::FillRule::Winding,
        true,
        Transform::identity(),
    );
    Some(mask)
}

/// Builds a mask covering a polygon.
pub fn polygon_mask(width: u32, height: u32, points: &[(f32, f32)]) -> Option<Mask> {
    let path = crate::shapes::polygon_path(points, true)?;
    let mut mask = Mask::new(width, height)?;
    mask.fill_path(
        &path,
        tiny_skia::FillRule::Winding,
        true,
        Transform::identity(),
    );
    Some(mask)
}

/// Coloured, blurred copy of `mask` translated by `(dx, dy)`.
///
/// The returned pixmap has the same dimensions as the mask; the caller draws it
/// at the origin of the canvas.
pub fn blurred_layer(mask: &Mask, color: Srgba8, sigma: f32, dx: f32, dy: f32) -> Option<Pixmap> {
    let width = mask.width();
    let height = mask.height();
    let mut shifted = Mask::new(width, height)?;
    let source = mask.data();
    if dx == 0.0 && dy == 0.0 {
        shifted.data_mut().copy_from_slice(source);
    } else {
        let sx = dx.round() as i32;
        let sy = dy.round() as i32;
        for y in 0..height as i32 {
            for x in 0..width as i32 {
                let src_x = x - sx;
                let src_y = y - sy;
                if src_x < 0 || src_y < 0 || src_x >= width as i32 || src_y >= height as i32 {
                    continue;
                }
                shifted.data_mut()[(y as usize) * (width as usize) + x as usize] =
                    source[(src_y as usize) * (width as usize) + src_x as usize];
            }
        }
    }
    blur_mask(&mut shifted, sigma);
    mask_to_pixmap(&shifted, color)
}

/// Inner shadow: `shape * (255 - blur(shape offset by dy))`.
pub fn inner_shadow_layer(shape: &Mask, color: Srgba8, sigma: f32, dy: f32) -> Option<Pixmap> {
    let width = shape.width();
    let height = shape.height();
    let blurred = blurred_layer(shape, Srgba8::WHITE, sigma, 0.0, dy)?;
    let mut out = Mask::new(width, height)?;
    let shape_data = shape.data();
    let blur_data = blurred.data();
    for index in 0..shape_data.len() {
        // blurred is premultiplied white; its red channel is the blurred alpha.
        let lit = 255u16 - u16::from(blur_data[index * 4]);
        let value = (u16::from(shape_data[index]) * lit + 127) / 255;
        out.data_mut()[index] = value as u8;
    }
    mask_to_pixmap(&out, color)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn blur_preserves_a_constant_field() {
        let mut mask = Mask::new(16, 16).expect("mask");
        mask.data_mut().fill(200);
        blur_mask(&mut mask, 4.0);
        assert!(mask.data().iter().all(|value| *value == 200));
    }

    #[test]
    fn blur_spreads_a_single_pixel() {
        let mut mask = Mask::new(11, 11).expect("mask");
        mask.data_mut()[5 * 11 + 5] = 255;
        blur_mask(&mut mask, 2.0);
        assert!(mask.data().iter().filter(|value| **value > 0).count() > 1);
    }

    #[test]
    fn mask_to_pixmap_is_premultiplied() {
        let mut mask = Mask::new(1, 1).expect("mask");
        mask.data_mut()[0] = 128;
        let pixmap = mask_to_pixmap(&mask, Srgba8::rgb(255, 0, 0)).expect("pixmap");
        assert_eq!(pixmap.data(), &[128, 0, 0, 128]);
    }

    #[test]
    fn translucent_colour_stays_premultiplied() {
        let mut mask = Mask::new(1, 1).expect("mask");
        mask.data_mut()[0] = 255;
        let pixmap = mask_to_pixmap(&mask, Srgba8::new(255, 255, 255, 12)).expect("pixmap");
        // Premultiplied invariant: rgb <= alpha, so a 12/255 white glow is faint
        // instead of an opaque white fill.
        assert_eq!(pixmap.data(), &[12, 12, 12, 12]);
    }

    #[test]
    fn inner_shadow_lights_the_top_edge() {
        let mask = rounded_rect_mask(32, 32, Rect::new(4.0, 4.0, 24.0, 24.0), 6.0).expect("mask");
        let shadow = inner_shadow_layer(&mask, Srgba8::BLACK, 2.0, 3.0).expect("layer");
        let alpha_at_corner = shadow.data()[0];
        let alpha_top_edge = shadow.data()[(6 * 32 + 16) * 4 + 3];
        let alpha_center = shadow.data()[(16 * 32 + 16) * 4 + 3];
        assert_eq!(alpha_at_corner, 0);
        assert!(alpha_top_edge > 0, "top edge should catch the inner shadow");
        assert!(
            alpha_center < alpha_top_edge,
            "centre should be less shadowed than the top edge"
        );
    }
}
