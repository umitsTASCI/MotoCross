//! Static-layer caching and the allocation-free frame compositor.
//!
//! A gauge's background, ticks, labels and bezels are expensive and never
//! change between frames. They are rasterised once, hashed against the
//! [`DrawList`] that produced them, and memcpy'd into the frame. Only the
//! needle sprite is transformed per frame.

use tiny_skia::Pixmap;

use crate::color::Srgba8;
use crate::draw_list::{DrawList, Point};
use crate::raster::render_draw_list;
use crate::text::TextEngine;

/// A rasterised layer that only changes when its spec hash changes.
pub struct StaticLayer {
    hash: [u8; 32],
    pixmap: Pixmap,
}

impl StaticLayer {
    pub fn build(list: &DrawList, width: u32, height: u32, text: &mut TextEngine) -> Option<Self> {
        let pixmap = render_draw_list(list, width, height, text)?;
        Some(Self {
            hash: list.spec_hash(),
            pixmap,
        })
    }

    pub fn from_pixmap(hash: [u8; 32], pixmap: Pixmap) -> Self {
        Self { hash, pixmap }
    }

    pub fn hash(&self) -> [u8; 32] {
        self.hash
    }

    pub fn hash_hex(&self) -> String {
        let mut out = String::with_capacity(64);
        for byte in self.hash {
            use std::fmt::Write as _;
            let _ = write!(out, "{byte:02x}");
        }
        out
    }

    pub fn pixmap(&self) -> &Pixmap {
        &self.pixmap
    }

    pub fn width(&self) -> u32 {
        self.pixmap.width()
    }

    pub fn height(&self) -> u32 {
        self.pixmap.height()
    }

    /// Proves that a rebuilt layer would produce the same spec.
    pub fn matches(&self, list: &DrawList) -> bool {
        self.hash == list.spec_hash()
    }
}

/// Geometry of the moving needle, authored once.
#[derive(Debug, Clone)]
pub struct NeedleSpec {
    pub pivot: Point,
    pub length: f32,
    pub base_half_width: f32,
    pub tip_half_width: f32,
    pub color: Srgba8,
    pub hub_radius: f32,
    pub hub_color: Srgba8,
}

/// A pre-rendered needle at 0° (pointing up), rotated by the compositor.
pub struct NeedleSprite {
    pixmap: Pixmap,
    /// Pivot in sprite coordinates.
    pivot: Point,
    /// Maximum distance from the pivot to any drawn pixel.
    pub extent: f32,
    length: f32,
    base_half_width: f32,
    hub_radius: f32,
}

impl NeedleSprite {
    pub fn build(spec: &NeedleSpec) -> Option<Self> {
        let margin = spec.hub_radius.max(spec.base_half_width) + 4.0;
        let reach = spec.length.max(spec.hub_radius) + margin;
        let size = (reach * 2.0).ceil().max(8.0) as u32;
        let pivot = (reach, reach);

        let mut pixmap = Pixmap::new(size, size)?;
        let mut canvas = crate::raster::Canvas::new(&mut pixmap);
        let tip = (pivot.0, pivot.1 - spec.length);
        let base_left = (pivot.0 - spec.base_half_width, pivot.1);
        let base_right = (pivot.0 + spec.base_half_width, pivot.1);
        let tip_left = (pivot.0 - spec.tip_half_width, pivot.1 - spec.length * 0.82);
        let tip_right = (pivot.0 + spec.tip_half_width, pivot.1 - spec.length * 0.82);
        canvas.fill_polygon(
            &[tip, tip_right, base_right, base_left, tip_left],
            spec.color,
        );
        canvas.fill_circle(pivot, spec.hub_radius, spec.hub_color);

        let extent = spec.length.max(spec.hub_radius).max(spec.base_half_width) + 2.0;
        Some(Self {
            pixmap,
            pivot,
            extent,
            length: spec.length,
            base_half_width: spec.base_half_width,
            hub_radius: spec.hub_radius,
        })
    }

    pub fn pixmap(&self) -> &Pixmap {
        &self.pixmap
    }

    /// Tight inclusive destination rectangle covered by the needle at
    /// `angle_deg`, clipped to the pixmap.
    ///
    /// The needle triangle and hub are convex, so the union of their rotated
    /// corner bounds plus antialias padding contains every touched pixel.
    pub fn bounds(
        &self,
        width: u32,
        height: u32,
        pivot: Point,
        angle_deg: f32,
    ) -> (usize, usize, usize, usize) {
        let (sin, cos) = angle_deg.to_radians().sin_cos();
        let rotate = |x: f32, y: f32| (pivot.0 + x * cos - y * sin, pivot.1 + x * sin + y * cos);
        let tip = rotate(0.0, -self.length);
        let base_left = rotate(-self.base_half_width, 0.0);
        let base_right = rotate(self.base_half_width, 0.0);
        let hub = self.hub_radius;
        let pad = 2.0;
        let min_x = tip.0.min(base_left.0).min(base_right.0).min(pivot.0 - hub) - pad;
        let max_x = tip.0.max(base_left.0).max(base_right.0).max(pivot.0 + hub) + pad;
        let min_y = tip.1.min(base_left.1).min(base_right.1).min(pivot.1 - hub) - pad;
        let max_y = tip.1.max(base_left.1).max(base_right.1).max(pivot.1 + hub) + pad;
        let left = (min_x.floor() as i64).clamp(0, width as i64 - 1) as usize;
        let top = (min_y.floor() as i64).clamp(0, height as i64 - 1) as usize;
        let right = (max_x.ceil() as i64).clamp(0, width as i64 - 1) as usize;
        let bottom = (max_y.ceil() as i64).clamp(0, height as i64 - 1) as usize;
        (left, top, right, bottom)
    }
}

/// Static background plus a rotating needle, composited without allocation.
///
/// Only the tight rectangle the previous needle touched is restored from the
/// static layer before the next needle is drawn. A 2400x1080 frame therefore
/// memcpys roughly the needle area, not the whole 10 MB background.
pub struct Compositor {
    static_layer: StaticLayer,
    frame: Pixmap,
    needle: NeedleSprite,
    pivot: Point,
    max_bounds: (usize, usize, usize, usize),
    last_bounds: Option<(usize, usize, usize, usize)>,
    frames: u64,
}

impl Compositor {
    pub fn new(static_layer: StaticLayer, needle: NeedleSprite, pivot: Point) -> Option<Self> {
        let mut frame = Pixmap::new(static_layer.width(), static_layer.height())?;
        frame
            .data_mut()
            .copy_from_slice(static_layer.pixmap().data());
        let max_bounds = dirty_rect(
            static_layer.width(),
            static_layer.height(),
            pivot,
            needle.extent,
        );
        Some(Self {
            static_layer,
            frame,
            needle,
            pivot,
            max_bounds,
            last_bounds: None,
            frames: 0,
        })
    }

    pub fn static_layer(&self) -> &StaticLayer {
        &self.static_layer
    }

    pub fn static_hash(&self) -> [u8; 32] {
        self.static_layer.hash()
    }

    pub fn frames(&self) -> u64 {
        self.frames
    }

    /// Conservative square that can contain the needle at any angle. Use it
    /// only for diagnostics; [`Self::last_bounds`] is the actual per-frame
    /// restore region.
    pub fn max_bounds(&self) -> (usize, usize, usize, usize) {
        self.max_bounds
    }

    /// Tight rectangle restored before the most recent frame, or `None`
    /// before the first needle is drawn.
    pub fn last_bounds(&self) -> Option<(usize, usize, usize, usize)> {
        self.last_bounds
    }

    /// Composites the static layer and the needle at `angle_deg`.
    ///
    /// The frame buffer and the static layer are reused; this function performs
    /// no heap allocation.
    pub fn render(&mut self, angle_deg: f32) -> &Pixmap {
        if let Some(bounds) = self.last_bounds {
            restore_region(&mut self.frame, self.static_layer.pixmap(), bounds);
        }
        blit_rotated(&mut self.frame, &self.needle, self.pivot, angle_deg);
        self.last_bounds = Some(self.needle.bounds(
            self.frame.width(),
            self.frame.height(),
            self.pivot,
            angle_deg,
        ));
        self.frames += 1;
        &self.frame
    }

    /// Frame bytes after the most recent [`Self::render`].
    pub fn frame(&self) -> &Pixmap {
        &self.frame
    }
}

/// Inclusive square, clipped to the pixmap, that contains the needle at every
/// angle.
fn dirty_rect(width: u32, height: u32, pivot: Point, extent: f32) -> (usize, usize, usize, usize) {
    let reach = extent.ceil() as i64;
    let left = (pivot.0 as i64 - reach).max(0) as usize;
    let top = (pivot.1 as i64 - reach).max(0) as usize;
    let right = ((pivot.0 as i64 + reach).min(width as i64 - 1)).max(0) as usize;
    let bottom = ((pivot.1 as i64 + reach).min(height as i64 - 1)).max(0) as usize;
    (left, top, right, bottom)
}

/// Copies one inclusive rectangle from the static layer into the frame.
fn restore_region(
    frame: &mut Pixmap,
    static_layer: &Pixmap,
    (left, top, right, bottom): (usize, usize, usize, usize),
) {
    if left > right || top > bottom {
        return;
    }
    let width = frame.width() as usize;
    let row_bytes = (right - left + 1) * 4;
    let frame_data = frame.data_mut();
    let static_data = static_layer.data();
    for y in top..=bottom {
        let start = (y * width + left) * 4;
        let end = start + row_bytes;
        frame_data[start..end].copy_from_slice(&static_data[start..end]);
    }
}

/// Rotates a pre-rendered sprite around `pivot` and blends it source-over.
///
/// Bilinear sampling in premultiplied space; every loop bound is derived from
/// the sprite, so no temporary buffer is needed.
pub fn blit_rotated(dst: &mut Pixmap, sprite: &NeedleSprite, pivot: Point, angle_deg: f32) {
    let angle = angle_deg.to_radians();
    let (sin, cos) = angle.sin_cos();
    let dst_width = dst.width() as i32;
    let (left, top, right, bottom) = sprite.bounds(dst.width(), dst.height(), pivot, angle_deg);
    let (left, top, right, bottom) = (left as i32, top as i32, right as i32, bottom as i32);
    if left > right || top > bottom {
        return;
    }

    let src = sprite.pixmap.data();
    let src_width = sprite.pixmap.width() as i32;
    let src_height = sprite.pixmap.height() as i32;
    let src_width_usize = src_width as usize;
    let dst_data = dst.data_mut();
    let dst_width_usize = dst_width as usize;

    // Inverse rotation sampled incrementally: one add per pixel instead of
    // four multiplies. Fractional weights are 8-bit fixed point.
    let start_x = left as f32 + 0.5 - pivot.0;
    let start_y = top as f32 + 0.5 - pivot.1;
    let mut row_sx = start_x * cos + start_y * sin + sprite.pivot.0;
    let mut row_sy = -start_x * sin + start_y * cos + sprite.pivot.1;

    for y in top..=bottom {
        let mut sx = row_sx;
        let mut sy = row_sy;
        let mut index = (y as usize * dst_width_usize + left as usize) * 4;
        for _ in left..=right {
            if sx >= 0.0 && sy >= 0.0 && sx < src_width as f32 && sy < src_height as f32 {
                let x0 = sx as i32;
                let y0 = sy as i32;
                let x1 = (x0 + 1).min(src_width - 1);
                let y1 = (y0 + 1).min(src_height - 1);
                let fx = ((sx - x0 as f32) * 256.0) as u32;
                let fy = ((sy - y0 as f32) * 256.0) as u32;
                let wx0 = 256 - fx;
                let wy0 = 256 - fy;
                let w00 = wx0 * wy0;
                let w10 = fx * wy0;
                let w01 = wx0 * fy;
                let w11 = fx * fy;

                let i00 = (y0 as usize * src_width_usize + x0 as usize) * 4;
                let i10 = (y0 as usize * src_width_usize + x1 as usize) * 4;
                let i01 = (y1 as usize * src_width_usize + x0 as usize) * 4;
                let i11 = (y1 as usize * src_width_usize + x1 as usize) * 4;

                if src[i00 + 3] | src[i10 + 3] | src[i01 + 3] | src[i11 + 3] == 0 {
                    sx += cos;
                    sy -= sin;
                    index += 4;
                    continue;
                }

                let mix = |channel: usize| -> u32 {
                    (u32::from(src[i00 + channel]) * w00
                        + u32::from(src[i10 + channel]) * w10
                        + u32::from(src[i01 + channel]) * w01
                        + u32::from(src[i11 + channel]) * w11
                        + 32768)
                        >> 16
                };
                let alpha = mix(3);
                if alpha == 0 {
                    sx += cos;
                    sy -= sin;
                    index += 4;
                    continue;
                }
                let inverse = 255 - alpha;
                let blend = |source: u32, destination: u8| -> u8 {
                    (source + (u32::from(destination) * inverse + 127) / 255).min(255) as u8
                };
                dst_data[index] = blend(mix(0), dst_data[index]);
                dst_data[index + 1] = blend(mix(1), dst_data[index + 1]);
                dst_data[index + 2] = blend(mix(2), dst_data[index + 2]);
                dst_data[index + 3] =
                    (alpha + (u32::from(dst_data[index + 3]) * inverse + 127) / 255).min(255) as u8;
            }
            sx += cos;
            sy -= sin;
            index += 4;
        }
        row_sx += sin;
        row_sy += cos;
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::draw_list::Rect;

    fn layer() -> StaticLayer {
        let mut list = DrawList::new();
        list.rect(Rect::new(0.0, 0.0, 64.0, 64.0), Srgba8::rgb(10, 10, 12));
        let mut text = TextEngine::new();
        StaticLayer::build(&list, 64, 64, &mut text).expect("layer")
    }

    fn needle() -> NeedleSprite {
        NeedleSprite::build(&NeedleSpec {
            pivot: (32.0, 32.0),
            length: 26.0,
            base_half_width: 3.0,
            tip_half_width: 0.8,
            color: Srgba8::rgb(240, 40, 30),
            hub_radius: 5.0,
            hub_color: Srgba8::rgb(20, 20, 20),
        })
        .expect("needle")
    }

    #[test]
    fn needle_changes_pixels_but_not_the_static_hash() {
        let layer = layer();
        let hash = layer.hash();
        let mut compositor = Compositor::new(layer, needle(), (32.0, 32.0)).expect("compositor");
        let first = compositor.render(0.0).data().to_vec();
        let second = compositor.render(90.0).data().to_vec();
        assert_ne!(first, second, "needle must move");
        assert_eq!(compositor.static_hash(), hash);
        assert_eq!(compositor.frames(), 2);
    }

    #[test]
    fn cached_layer_matches_its_spec() {
        let mut list = DrawList::new();
        list.rect(Rect::new(0.0, 0.0, 16.0, 16.0), Srgba8::BLACK);
        let mut text = TextEngine::new();
        let layer = StaticLayer::build(&list, 16, 16, &mut text).expect("layer");
        assert!(layer.matches(&list));
        list.rect(Rect::new(0.0, 0.0, 1.0, 1.0), Srgba8::WHITE);
        assert!(!layer.matches(&list));
    }

    #[test]
    fn a_rotated_needle_erases_the_previous_tip() {
        let mut list = DrawList::new();
        list.rect(Rect::new(0.0, 0.0, 256.0, 256.0), Srgba8::rgb(10, 10, 12));
        let mut text = TextEngine::new();
        let layer = StaticLayer::build(&list, 256, 256, &mut text).expect("layer");
        let needle = NeedleSprite::build(&NeedleSpec {
            pivot: (128.0, 128.0),
            length: 60.0,
            base_half_width: 4.0,
            tip_half_width: 1.0,
            color: Srgba8::rgb(240, 40, 30),
            hub_radius: 7.0,
            hub_color: Srgba8::rgb(20, 20, 20),
        })
        .expect("needle");
        let mut compositor = Compositor::new(layer, needle, (128.0, 128.0)).expect("compositor");

        let up = compositor.render(0.0);
        let old_tip = (128usize, 90usize);
        assert!(
            is_needle(pixel(up, old_tip)),
            "needle should point up: {:?}",
            pixel(up, old_tip)
        );

        let down = compositor.render(180.0);
        assert!(
            !is_needle(pixel(down, old_tip)),
            "the previous needle tip must be restored from the static layer: {:?}",
            pixel(down, old_tip)
        );
        assert!(
            is_needle(pixel(down, (128, 166))),
            "the new needle should point down: {:?}",
            pixel(down, (128, 166))
        );

        let (left, top, right, bottom) = compositor.max_bounds();
        assert!(left > 0 && top > 0 && right < 255 && bottom < 255);
        let (lo, to, ro, bo) = compositor.last_bounds().expect("last bounds");
        assert!(
            ro - lo < right - left,
            "a downward needle should not touch the full sweep square"
        );
        assert!(bo > to);
    }

    #[test]
    fn needle_extent_covers_the_tip_at_every_angle() {
        let spec = NeedleSpec {
            pivot: (128.0, 128.0),
            length: 60.0,
            base_half_width: 4.0,
            tip_half_width: 1.0,
            color: Srgba8::rgb(240, 40, 30),
            hub_radius: 7.0,
            hub_color: Srgba8::rgb(20, 20, 20),
        };
        let sprite = NeedleSprite::build(&spec).expect("needle");
        assert!(sprite.extent >= spec.length);
        assert!(
            sprite.extent < sprite.pixmap.width() as f32 * 0.5 + 1.0,
            "extent must stay inside the sprite"
        );
    }

    #[test]
    fn diagonal_needles_stay_inside_their_bounds() {
        let mut list = DrawList::new();
        list.rect(Rect::new(0.0, 0.0, 256.0, 256.0), Srgba8::rgb(10, 10, 12));
        let mut text = TextEngine::new();
        let layer = StaticLayer::build(&list, 256, 256, &mut text).expect("layer");
        let pivot = (128.0f32, 128.0f32);
        let length = 60.0f32;
        let needle = NeedleSprite::build(&NeedleSpec {
            pivot,
            length,
            base_half_width: 4.0,
            tip_half_width: 1.0,
            color: Srgba8::rgb(240, 40, 30),
            hub_radius: 7.0,
            hub_color: Srgba8::rgb(20, 20, 20),
        })
        .expect("needle");
        let mut compositor = Compositor::new(layer, needle, pivot).expect("compositor");

        for angle in [45.0f32, 135.0, 225.0, 315.0] {
            let frame = compositor.render(angle);
            let (sin, cos) = angle.to_radians().sin_cos();
            // 12 px back from the tip along the needle axis.
            let (sx, sy) = (0.0, -(length - 12.0));
            let x = (pivot.0 + sx * cos - sy * sin).round() as isize;
            let y = (pivot.1 + sx * sin + sy * cos).round() as isize;
            let mut best = [0u8, 0, 0, 0];
            for oy in -2..=2 {
                for ox in -2..=2 {
                    let probe = pixel(frame, ((x + ox) as usize, (y + oy) as usize));
                    if probe[0] > best[0] {
                        best = probe;
                    }
                }
            }
            assert!(
                is_needle(best),
                "angle {angle}: expected needle near ({x},{y}), got {best:?}"
            );
            let (left, top, right, bottom) = compositor.last_bounds().expect("bounds");
            let x = x as usize;
            let y = y as usize;
            assert!(
                x >= left && x <= right && y >= top && y <= bottom,
                "angle {angle}: ({x},{y}) outside bounds {left},{top},{right},{bottom}"
            );
        }
    }

    fn pixel(pixmap: &Pixmap, (x, y): (usize, usize)) -> [u8; 4] {
        let index = (y * pixmap.width() as usize + x) * 4;
        let data = &pixmap.data()[index..index + 4];
        [data[0], data[1], data[2], data[3]]
    }

    fn is_needle([r, g, _b, a]: [u8; 4]) -> bool {
        a > 200 && r > 180 && g < 120
    }
}
