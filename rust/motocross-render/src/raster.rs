//! CPU rasterisation of [`DrawList`]s into tiny-skia pixmaps.
//!
//! The rasteriser is the golden source of truth: every backend presents these
//! bytes. All paints force tiny-skia's high-precision pipeline so a golden does
//! not change with the optimiser's pipeline choice.

use tiny_skia::{FillRule, Mask, Paint, Pixmap, PixmapPaint, Shader, Transform};

use crate::color::Srgba8;
use crate::draw_list::{DrawList, Point, Primitive, Rect};
use crate::effects;
use crate::shapes;
use crate::text::TextEngine;

/// Drawing surface bound to one pixmap.
pub struct Canvas<'a> {
    pixmap: &'a mut Pixmap,
    clip: Option<Mask>,
    clip_stack: Vec<Option<Mask>>,
}

impl<'a> Canvas<'a> {
    pub fn new(pixmap: &'a mut Pixmap) -> Self {
        Self {
            pixmap,
            clip: None,
            clip_stack: Vec::new(),
        }
    }

    pub fn width(&self) -> u32 {
        self.pixmap.width()
    }

    pub fn height(&self) -> u32 {
        self.pixmap.height()
    }

    pub fn pixmap_mut(&mut self) -> &mut Pixmap {
        self.pixmap
    }

    pub fn pixmap(&self) -> &Pixmap {
        self.pixmap
    }

    /// Splits the mutable pixmap borrow from the shared clip mask so text
    /// blending can access both at once.
    pub fn pixmap_and_clip(&mut self) -> (&mut Pixmap, Option<&Mask>) {
        let Self { pixmap, clip, .. } = self;
        (pixmap, clip.as_ref())
    }

    pub fn clip_mask(&self) -> Option<&Mask> {
        self.clip.as_ref()
    }

    pub fn clear(&mut self, color: Srgba8) {
        self.pixmap.fill(color.to_tiny_skia());
    }

    pub fn fill_rect(&mut self, rect: Rect, color: Srgba8) {
        let Some(rect) = rect.to_tiny_skia() else {
            return;
        };
        let paint = solid_paint(color);
        self.pixmap
            .fill_rect(rect, &paint, Transform::identity(), self.clip.as_ref());
    }

    pub fn fill_path(&mut self, path: &tiny_skia::Path, color: Srgba8) {
        self.fill_path_rule(path, color, FillRule::Winding);
    }

    pub fn fill_path_rule(&mut self, path: &tiny_skia::Path, color: Srgba8, rule: FillRule) {
        let paint = solid_paint(color);
        self.pixmap.fill_path(
            path,
            &paint,
            rule,
            Transform::identity(),
            self.clip.as_ref(),
        );
    }

    pub fn stroke_path(
        &mut self,
        path: &tiny_skia::Path,
        color: Srgba8,
        width: f32,
        cap: tiny_skia::LineCap,
    ) {
        if width <= 0.0 {
            return;
        }
        let paint = solid_paint(color);
        let stroke = tiny_skia::Stroke {
            width,
            line_cap: cap,
            ..tiny_skia::Stroke::default()
        };
        self.pixmap.stroke_path(
            path,
            &paint,
            &stroke,
            Transform::identity(),
            self.clip.as_ref(),
        );
    }

    pub fn fill_rounded_rect(&mut self, rect: Rect, radius: f32, color: Srgba8) {
        if let Some(path) = shapes::rounded_rect_path(rect, radius) {
            self.fill_path(&path, color);
        }
    }

    pub fn fill_circle(&mut self, center: Point, radius: f32, color: Srgba8) {
        if let Some(path) = shapes::circle_path(center, radius) {
            self.fill_path(&path, color);
        }
    }

    pub fn stroke_circle(&mut self, center: Point, radius: f32, color: Srgba8, width: f32) {
        if let Some(path) = shapes::circle_path(center, radius) {
            self.stroke_path(&path, color, width, tiny_skia::LineCap::Butt);
        }
    }

    pub fn fill_ring(&mut self, center: Point, radius: f32, width: f32, color: Srgba8) {
        if let Some(path) = shapes::ring_path(center, radius, width) {
            self.fill_path_rule(&path, color, FillRule::EvenOdd);
        }
    }

    pub fn fill_polygon(&mut self, points: &[Point], color: Srgba8) {
        if let Some(path) = shapes::polygon_path(points, true) {
            self.fill_path(&path, color);
        }
    }

    pub fn stroke_polygon(&mut self, points: &[Point], color: Srgba8, width: f32) {
        if let Some(path) = shapes::polygon_path(points, true) {
            self.stroke_path(&path, color, width, tiny_skia::LineCap::Butt);
        }
    }

    pub fn stroke_line(
        &mut self,
        from: Point,
        to: Point,
        color: Srgba8,
        width: f32,
        cap: tiny_skia::LineCap,
    ) {
        let path = shapes::polygon_path(&[from, to], false);
        if let Some(path) = path {
            self.stroke_path(&path, color, width, cap);
        }
    }

    #[allow(clippy::too_many_arguments)]
    pub fn stroke_arc(
        &mut self,
        center: Point,
        radius: f32,
        start_deg: f32,
        sweep_deg: f32,
        color: Srgba8,
        width: f32,
        cap: tiny_skia::LineCap,
    ) {
        if let Some(path) = shapes::arc_path(center, radius, start_deg, sweep_deg) {
            self.stroke_path(&path, color, width, cap);
        }
    }

    pub fn linear_gradient(
        &mut self,
        rect: Rect,
        from: Point,
        to: Point,
        stops: &[crate::draw_list::GradientStop],
    ) {
        let Some(rect) = rect.to_tiny_skia() else {
            return;
        };
        let stops = stops.iter().map(|stop| stop.to_tiny_skia()).collect();
        let Some(shader) = tiny_skia::LinearGradient::new(
            tiny_skia::Point::from_xy(from.0, from.1),
            tiny_skia::Point::from_xy(to.0, to.1),
            stops,
            tiny_skia::SpreadMode::Pad,
            Transform::identity(),
        ) else {
            return;
        };
        let paint = Paint {
            shader,
            force_hq_pipeline: true,
            ..Paint::default()
        };
        self.pixmap
            .fill_rect(rect, &paint, Transform::identity(), self.clip.as_ref());
    }

    pub fn radial_gradient(
        &mut self,
        center: Point,
        radius: f32,
        stops: &[crate::draw_list::GradientStop],
    ) {
        let Some(path) = shapes::circle_path(center, radius) else {
            return;
        };
        let stops = stops.iter().map(|stop| stop.to_tiny_skia()).collect();
        let point = tiny_skia::Point::from_xy(center.0, center.1);
        let Some(shader) = tiny_skia::RadialGradient::new(
            point,
            point,
            radius,
            stops,
            tiny_skia::SpreadMode::Pad,
            Transform::identity(),
        ) else {
            return;
        };
        let paint = Paint {
            shader,
            force_hq_pipeline: true,
            ..Paint::default()
        };
        self.pixmap.fill_path(
            &path,
            &paint,
            FillRule::Winding,
            Transform::identity(),
            self.clip.as_ref(),
        );
    }

    pub fn glow_polygon(&mut self, points: &[Point], color: Srgba8, sigma: f32) {
        let Some(mut mask) = effects::polygon_mask(self.width(), self.height(), points) else {
            return;
        };
        effects::blur_mask(&mut mask, sigma);
        if let Some(layer) = effects::mask_to_pixmap(&mask, color) {
            self.draw_layer(&layer);
        }
    }

    pub fn drop_shadow(
        &mut self,
        rect: Rect,
        radius: f32,
        color: Srgba8,
        sigma: f32,
        dx: f32,
        dy: f32,
    ) {
        let Some(mask) = effects::rounded_rect_mask(self.width(), self.height(), rect, radius)
        else {
            return;
        };
        if let Some(layer) = effects::blurred_layer(&mask, color, sigma, dx, dy) {
            self.draw_layer(&layer);
        }
    }

    pub fn inner_shadow(&mut self, rect: Rect, radius: f32, color: Srgba8, sigma: f32, dy: f32) {
        let Some(mask) = effects::rounded_rect_mask(self.width(), self.height(), rect, radius)
        else {
            return;
        };
        if let Some(layer) = effects::inner_shadow_layer(&mask, color, sigma, dy) {
            self.draw_layer(&layer);
        }
    }

    pub fn draw_layer(&mut self, layer: &Pixmap) {
        self.pixmap.draw_pixmap(
            0,
            0,
            layer.as_ref(),
            &PixmapPaint::default(),
            Transform::identity(),
            self.clip.as_ref(),
        );
    }

    /// Pushes an intersection clip. A malformed polygon is a no-op but still
    /// balanced by [`Self::pop_clip`].
    pub fn push_clip(&mut self, points: &[Point]) {
        let previous = self.clip.take();
        self.clip_stack.push(previous);
        let Some(path) = shapes::polygon_path(points, true) else {
            self.clip = self.clip_stack.pop().flatten();
            return;
        };
        if self.width() == 0 || self.height() == 0 {
            return;
        }
        let Some(mut mask) = Mask::new(self.width(), self.height()) else {
            return;
        };
        if let Some(previous) = self.clip_stack.last().and_then(Option::as_ref) {
            mask.data_mut().copy_from_slice(previous.data());
            mask.intersect_path(&path, FillRule::Winding, true, Transform::identity());
        } else {
            mask.fill_path(&path, FillRule::Winding, true, Transform::identity());
        }
        self.clip = Some(mask);
    }

    pub fn pop_clip(&mut self) {
        self.clip = self.clip_stack.pop().flatten();
    }
}

fn solid_paint(color: Srgba8) -> Paint<'static> {
    Paint {
        shader: Shader::SolidColor(color.to_tiny_skia()),
        force_hq_pipeline: true,
        ..Paint::default()
    }
}

/// Renders a list onto a fresh transparent pixmap.
pub fn render_draw_list(
    list: &DrawList,
    width: u32,
    height: u32,
    text_engine: &mut TextEngine,
) -> Option<Pixmap> {
    let mut pixmap = Pixmap::new(width, height)?;
    pixmap.fill(tiny_skia::Color::TRANSPARENT);
    draw_list_on(&mut pixmap, list, text_engine);
    Some(pixmap)
}

/// Draws a list onto an existing pixmap, preserving its contents.
pub fn draw_list_on(pixmap: &mut Pixmap, list: &DrawList, text_engine: &mut TextEngine) {
    let mut canvas = Canvas::new(pixmap);
    for primitive in list.primitives() {
        match primitive {
            Primitive::Rect { rect, color } => canvas.fill_rect(*rect, *color),
            Primitive::RoundedRect {
                rect,
                radius,
                fill,
                stroke,
                stroke_color,
            } => {
                if let Some(fill) = fill {
                    canvas.fill_rounded_rect(*rect, *radius, *fill);
                }
                if let Some(stroke) = stroke {
                    if let Some(path) = shapes::rounded_rect_path(*rect, *radius) {
                        canvas.stroke_path(
                            &path,
                            *stroke_color,
                            stroke.width,
                            stroke.cap.to_tiny_skia(),
                        );
                    }
                }
            }
            Primitive::Circle {
                center,
                radius,
                fill,
                stroke,
                stroke_color,
            } => {
                if let Some(fill) = fill {
                    canvas.fill_circle(*center, *radius, *fill);
                }
                if let Some(stroke) = stroke {
                    canvas.stroke_circle(*center, *radius, *stroke_color, stroke.width);
                }
            }
            Primitive::Ring {
                center,
                radius,
                width,
                color,
            } => canvas.fill_ring(*center, *radius, *width, *color),
            Primitive::Line {
                from,
                to,
                width,
                color,
                cap,
            } => canvas.stroke_line(*from, *to, *color, *width, cap.to_tiny_skia()),
            Primitive::Arc {
                center,
                radius,
                start_deg,
                sweep_deg,
                width,
                color,
                cap,
            } => canvas.stroke_arc(
                *center,
                *radius,
                *start_deg,
                *sweep_deg,
                *color,
                *width,
                cap.to_tiny_skia(),
            ),
            Primitive::Polygon {
                points,
                fill,
                stroke,
                stroke_color,
            } => {
                if let Some(fill) = fill {
                    canvas.fill_polygon(points, *fill);
                }
                if let Some(stroke) = stroke {
                    canvas.stroke_polygon(points, *stroke_color, stroke.width);
                }
            }
            Primitive::LinearGradientRect {
                rect,
                from,
                to,
                stops,
            } => canvas.linear_gradient(*rect, *from, *to, stops),
            Primitive::RadialGradientCircle {
                center,
                radius,
                stops,
            } => canvas.radial_gradient(*center, *radius, stops),
            Primitive::GlowPolygon {
                points,
                color,
                sigma,
            } => canvas.glow_polygon(points, *color, *sigma),
            Primitive::DropShadow {
                rect,
                radius,
                color,
                sigma,
                dx,
                dy,
            } => canvas.drop_shadow(*rect, *radius, *color, *sigma, *dx, *dy),
            Primitive::InnerShadow {
                rect,
                radius,
                color,
                sigma,
                dy,
            } => canvas.inner_shadow(*rect, *radius, *color, *sigma, *dy),
            Primitive::Text {
                origin,
                max_width,
                text,
                style,
            } => {
                text_engine.draw(&mut canvas, *origin, *max_width, text, style);
            }
            Primitive::ClipPush { points } => canvas.push_clip(points),
            Primitive::ClipPop => canvas.pop_clip(),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::color::Srgba8;

    #[test]
    fn rects_cover_exact_pixels() {
        let mut pixmap = Pixmap::new(4, 4).expect("pixmap");
        let mut canvas = Canvas::new(&mut pixmap);
        canvas.fill_rect(Rect::new(1.0, 1.0, 2.0, 2.0), Srgba8::rgb(255, 0, 0));
        let data = pixmap.data();
        let pixel = |x: usize, y: usize| -> [u8; 4] {
            let index = (y * 4 + x) * 4;
            data[index..index + 4].try_into().unwrap()
        };
        assert_eq!(pixel(0, 0), [0, 0, 0, 0]);
        assert_eq!(pixel(1, 1), [255, 0, 0, 255]);
        assert_eq!(pixel(2, 2), [255, 0, 0, 255]);
        assert_eq!(pixel(3, 3), [0, 0, 0, 0]);
    }

    #[test]
    fn clip_intersection_limits_marks() {
        let mut pixmap = Pixmap::new(8, 8).expect("pixmap");
        let mut canvas = Canvas::new(&mut pixmap);
        canvas.push_clip(&[(0.0, 0.0), (4.0, 0.0), (4.0, 8.0), (0.0, 8.0)]);
        canvas.fill_rect(Rect::new(0.0, 0.0, 8.0, 8.0), Srgba8::WHITE);
        canvas.pop_clip();
        let data = pixmap.data();
        assert_eq!(data[3], 255, "left half should be painted");
        let right = (4 * 4 + 6) * 4;
        assert_eq!(data[right + 3], 0, "right half should be clipped");
    }

    #[test]
    fn render_is_repeatable() {
        let mut list = DrawList::new();
        list.rect(Rect::new(0.0, 0.0, 32.0, 32.0), Srgba8::rgb(4, 8, 16));
        list.ring((16.0, 16.0), 12.0, 3.0, Srgba8::rgb(220, 30, 40));
        let mut text = TextEngine::new();
        let a = render_draw_list(&list, 32, 32, &mut text).expect("a");
        let b = render_draw_list(&list, 32, 32, &mut text).expect("b");
        assert_eq!(a.data(), b.data());
    }
}
