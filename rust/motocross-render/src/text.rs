//! Deterministic text shaping and rasterisation.
//!
//! The process owns exactly one [`FontSystem`] built from the three bundled
//! font files. System fonts are never consulted for a golden, so a Windows
//! desktop and an Android device shape the same runs with the same glyph
//! images. RTL is handled by cosmic-text's bidi pass; the Arabic test pins it.

use cosmic_text::{
    Attrs, Buffer, Color as CosmicColor, Family, FontSystem, Metrics, Shaping, Style, SwashCache,
    SwashContent, Weight,
};
use tiny_skia::{Mask, Pixmap};

use crate::color::Srgba8;
use crate::draw_list::{Point, TextAlign, TextStyle};

const BARLOW_CONDENSED_REGULAR: &[u8] =
    include_bytes!("../assets/fonts/BarlowCondensed-Regular.ttf");
const BARLOW_CONDENSED_SEMIBOLD: &[u8] =
    include_bytes!("../assets/fonts/BarlowCondensed-SemiBold.ttf");
const BARLOW_CONDENSED_BOLD: &[u8] = include_bytes!("../assets/fonts/BarlowCondensed-Bold.ttf");
const BARLOW_CONDENSED_BOLD_ITALIC: &[u8] =
    include_bytes!("../assets/fonts/BarlowCondensed-BoldItalic.ttf");
const BARLOW_REGULAR: &[u8] = include_bytes!("../assets/fonts/Barlow-Regular.ttf");
const BARLOW_MEDIUM: &[u8] = include_bytes!("../assets/fonts/Barlow-Medium.ttf");
const BARLOW_SEMIBOLD: &[u8] = include_bytes!("../assets/fonts/Barlow-SemiBold.ttf");
const BARLOW_BOLD: &[u8] = include_bytes!("../assets/fonts/Barlow-Bold.ttf");
const BARLOW_ITALIC: &[u8] = include_bytes!("../assets/fonts/Barlow-Italic.ttf");
const BARLOW_BOLD_ITALIC: &[u8] = include_bytes!("../assets/fonts/Barlow-BoldItalic.ttf");
const NOTO_ARABIC: &[u8] = include_bytes!("../assets/fonts/NotoSansArabic-Variable.ttf");

/// Font engine shared by every scene in a process.
pub struct TextEngine {
    font_system: FontSystem,
    cache: SwashCache,
}

impl TextEngine {
    pub fn new() -> Self {
        let mut db = cosmic_text::fontdb::Database::new();
        for data in [
            BARLOW_CONDENSED_REGULAR,
            BARLOW_CONDENSED_SEMIBOLD,
            BARLOW_CONDENSED_BOLD,
            BARLOW_CONDENSED_BOLD_ITALIC,
            BARLOW_REGULAR,
            BARLOW_MEDIUM,
            BARLOW_SEMIBOLD,
            BARLOW_BOLD,
            BARLOW_ITALIC,
            BARLOW_BOLD_ITALIC,
            NOTO_ARABIC,
        ] {
            db.load_font_data(data.to_vec());
        }
        db.set_sans_serif_family("Barlow");
        let font_system = FontSystem::new_with_locale_and_db("en-US".to_owned(), db);
        Self {
            font_system,
            cache: SwashCache::new(),
        }
    }

    /// Returns `(width, height)` of the shaped text in device pixels.
    pub fn measure(&mut self, text: &str, style: &TextStyle, max_width: f32) -> (f32, f32) {
        let mut buffer = self.buffer(text, style, max_width);
        buffer.shape_until_scroll(&mut self.font_system, false);
        let mut width: f32 = 0.0;
        let mut height: f32 = 0.0;
        for run in buffer.layout_runs() {
            width = width.max(run.line_w);
            height = height.max(run.line_top + run.line_height);
        }
        (width, height)
    }

    /// Draws `text` with its top-left at `origin`.
    ///
    /// Returns the shaped (width, height). Glyphs are blended source-over into
    /// the canvas pixmap; an active clip mask is honoured per pixel.
    pub fn draw(
        &mut self,
        canvas: &mut crate::raster::Canvas<'_>,
        origin: Point,
        max_width: f32,
        text: &str,
        style: &TextStyle,
    ) -> (f32, f32) {
        let mut buffer = self.buffer(text, style, max_width);
        buffer.shape_until_scroll(&mut self.font_system, false);

        let mut width: f32 = 0.0;
        let mut height: f32 = 0.0;
        let mut glyphs = Vec::new();
        for run in buffer.layout_runs() {
            width = width.max(run.line_w);
            height = height.max(run.line_top + run.line_height);
            for glyph in run.glyphs {
                glyphs.push((
                    glyph.physical((origin.0, origin.1 + run.line_y), 1.0),
                    style,
                ));
            }
        }

        let canvas_width = canvas.width();
        let canvas_height = canvas.height();
        let (pixmap, clip) = canvas.pixmap_and_clip();
        for (physical, style) in glyphs {
            let Some(image) = self
                .cache
                .get_image(&mut self.font_system, physical.cache_key)
                .as_ref()
            else {
                continue;
            };
            let left = physical.x + image.placement.left;
            let top = physical.y - image.placement.top;
            let glyph_width = image.placement.width as i32;
            let glyph_height = image.placement.height as i32;
            if glyph_width <= 0 || glyph_height <= 0 {
                continue;
            }

            blend_glyph(
                pixmap,
                clip,
                &image.data,
                image.content,
                left,
                top,
                glyph_width,
                glyph_height,
                style.color,
                canvas_width,
                canvas_height,
            );
        }
        (width, height)
    }

    fn buffer(&mut self, text: &str, style: &TextStyle, max_width: f32) -> Buffer {
        let metrics = Metrics::new(style.size, style.line_height);
        let mut buffer = Buffer::new(&mut self.font_system, metrics);
        buffer.set_size(Some(max_width.max(1.0)), None);
        let family = style.family.family_name();
        let attrs = Attrs::new()
            .family(Family::Name(family))
            .weight(Weight(style.weight))
            .style(if style.family.is_italic() {
                Style::Italic
            } else {
                Style::Normal
            })
            .color(CosmicColor::rgba(
                style.color.r,
                style.color.g,
                style.color.b,
                style.color.a,
            ));
        let align = match style.align {
            TextAlign::Left => cosmic_text::Align::Left,
            TextAlign::Center => cosmic_text::Align::Center,
            TextAlign::Right => cosmic_text::Align::Right,
        };
        buffer.set_text(text, &attrs, Shaping::Advanced, Some(align));
        buffer
    }
}

impl Default for TextEngine {
    fn default() -> Self {
        Self::new()
    }
}

#[allow(clippy::too_many_arguments)]
fn blend_glyph(
    pixmap: &mut Pixmap,
    clip: Option<&Mask>,
    data: &[u8],
    content: SwashContent,
    left: i32,
    top: i32,
    width: i32,
    height: i32,
    color: Srgba8,
    canvas_width: u32,
    canvas_height: u32,
) {
    let clip_data = clip.map(Mask::data);
    let multiply = |channel: u8, alpha: u8| -> u8 {
        ((u16::from(channel) * u16::from(alpha) + 127) / 255) as u8
    };

    let dst = pixmap.data_mut();
    for y in 0..height {
        let py = top + y;
        if py < 0 || py >= canvas_height as i32 {
            continue;
        }
        for x in 0..width {
            let px = left + x;
            if px < 0 || px >= canvas_width as i32 {
                continue;
            }
            let index = (y * width + x) as usize;
            let (src_r, src_g, src_b, coverage) = match content {
                SwashContent::Mask => {
                    let coverage = data.get(index).copied().unwrap_or(0);
                    (color.r, color.g, color.b, coverage)
                }
                SwashContent::SubpixelMask => {
                    let base = index * 3;
                    let r = data.get(base).copied().unwrap_or(0);
                    let g = data.get(base + 1).copied().unwrap_or(0);
                    let b = data.get(base + 2).copied().unwrap_or(0);
                    let coverage = ((u16::from(r) + u16::from(g) + u16::from(b)) / 3) as u8;
                    (color.r, color.g, color.b, coverage)
                }
                SwashContent::Color => {
                    let base = index * 4;
                    let r = data.get(base).copied().unwrap_or(0);
                    let g = data.get(base + 1).copied().unwrap_or(0);
                    let b = data.get(base + 2).copied().unwrap_or(0);
                    let a = data.get(base + 3).copied().unwrap_or(0);
                    (r, g, b, a)
                }
            };

            let mut coverage = multiply(coverage, color.a);
            if let Some(mask) = clip_data {
                let mask_index = (py as usize) * (canvas_width as usize) + px as usize;
                coverage = multiply(coverage, mask.get(mask_index).copied().unwrap_or(0));
            }
            if coverage == 0 {
                continue;
            }

            let dst_index = (py as usize * canvas_width as usize + px as usize) * 4;
            let sa = u16::from(coverage);
            let inv = 255 - sa;
            let blend = |src: u8, dst: u8| -> u8 {
                let src = (u16::from(src) * sa + 127) / 255;
                (src + (u16::from(dst) * inv + 127) / 255).min(255) as u8
            };
            dst[dst_index] = blend(src_r, dst[dst_index]);
            dst[dst_index + 1] = blend(src_g, dst[dst_index + 1]);
            dst[dst_index + 2] = blend(src_b, dst[dst_index + 2]);
            dst[dst_index + 3] =
                (sa + (u16::from(dst[dst_index + 3]) * inv + 127) / 255).min(255) as u8;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::raster::Canvas;

    fn engine() -> TextEngine {
        TextEngine::new()
    }

    fn style(family: crate::draw_list::FontFamily) -> TextStyle {
        TextStyle::new(family, 48.0, Srgba8::WHITE)
    }

    #[test]
    fn latin_text_measures_non_zero() {
        let mut engine = engine();
        let (width, height) = engine.measure(
            "123 km/h",
            &style(crate::draw_list::FontFamily::BarlowCondensed),
            600.0,
        );
        assert!(width > 50.0, "width = {width}");
        assert!(height >= 40.0, "height = {height}");
    }

    #[test]
    fn rtl_arabic_shapes_and_paints() {
        let mut engine = engine();
        let arabic = style(crate::draw_list::FontFamily::NotoSansArabic);
        let (width, _) = engine.measure("مرحبا", &arabic, 400.0);
        assert!(width > 20.0, "arabic width = {width}");

        let mut pixmap = Pixmap::new(256, 128).expect("pixmap");
        let mut canvas = Canvas::new(&mut pixmap);
        engine.draw(&mut canvas, (10.0, 10.0), 200.0, "مرحبا", &arabic);
        assert!(
            pixmap.data().chunks_exact(4).any(|pixel| pixel[3] > 0),
            "arabic glyphs left no pixels"
        );
    }

    #[test]
    fn shaping_is_repeatable() {
        let mut engine = engine();
        let style = style(crate::draw_list::FontFamily::BarlowCondensed);
        let mut a = Pixmap::new(200, 80).expect("pixmap");
        let mut b = Pixmap::new(200, 80).expect("pixmap");
        engine.draw(
            &mut Canvas::new(&mut a),
            (5.0, 5.0),
            180.0,
            "RACE 14",
            &style,
        );
        engine.draw(
            &mut Canvas::new(&mut b),
            (5.0, 5.0),
            180.0,
            "RACE 14",
            &style,
        );
        assert_eq!(a.data(), b.data());
    }
}
