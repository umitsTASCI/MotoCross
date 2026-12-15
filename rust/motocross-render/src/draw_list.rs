//! The renderer's retained scene description.
//!
//! A [`DrawList`] is an owned, ordered list of primitives in device pixels.
//! It is built once for a static gauge layer and hashed so [`crate::cache`] can
//! prove that a cached layer still matches the spec that produced it.

use sha2::{Digest, Sha256};

use crate::color::Srgba8;

/// Device-space point.
pub type Point = (f32, f32);

/// Axis-aligned rectangle in device pixels.
#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct Rect {
    pub x: f32,
    pub y: f32,
    pub w: f32,
    pub h: f32,
}

impl Rect {
    pub const fn new(x: f32, y: f32, w: f32, h: f32) -> Self {
        Self { x, y, w, h }
    }

    pub const fn from_ltrb(left: f32, top: f32, right: f32, bottom: f32) -> Self {
        Self::new(left, top, right - left, bottom - top)
    }

    pub fn inset(self, amount: f32) -> Self {
        Self::new(
            self.x + amount,
            self.y + amount,
            (self.w - 2.0 * amount).max(0.0),
            (self.h - 2.0 * amount).max(0.0),
        )
    }

    pub const fn center(self) -> Point {
        (self.x + self.w * 0.5, self.y + self.h * 0.5)
    }

    pub const fn right(self) -> f32 {
        self.x + self.w
    }

    pub const fn bottom(self) -> f32 {
        self.y + self.h
    }

    pub const fn contains(self, point: Point) -> bool {
        point.0 >= self.x
            && point.0 <= self.x + self.w
            && point.1 >= self.y
            && point.1 <= self.y + self.h
    }

    pub fn to_tiny_skia(self) -> Option<tiny_skia::Rect> {
        tiny_skia::Rect::from_xywh(self.x, self.y, self.w, self.h)
    }
}

/// Line cap used by strokes and standalone lines.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum Cap {
    #[default]
    Butt,
    Round,
    Square,
}

impl Cap {
    pub const fn to_tiny_skia(self) -> tiny_skia::LineCap {
        match self {
            Self::Butt => tiny_skia::LineCap::Butt,
            Self::Round => tiny_skia::LineCap::Round,
            Self::Square => tiny_skia::LineCap::Square,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct Stroke {
    pub width: f32,
    pub cap: Cap,
}

impl Stroke {
    pub const fn new(width: f32) -> Self {
        Self {
            width,
            cap: Cap::Butt,
        }
    }

    pub const fn with_cap(width: f32, cap: Cap) -> Self {
        Self { width, cap }
    }

    pub fn to_tiny_skia(self) -> Option<tiny_skia::Stroke> {
        if self.width <= 0.0 || !self.width.is_finite() {
            return None;
        }
        Some(tiny_skia::Stroke {
            width: self.width,
            line_cap: self.cap.to_tiny_skia(),
            ..tiny_skia::Stroke::default()
        })
    }
}

/// One colour stop of a gradient; `offset` is clamped to `0..=1`.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct GradientStop {
    pub offset: f32,
    pub color: Srgba8,
}

impl GradientStop {
    pub const fn new(offset: f32, color: Srgba8) -> Self {
        Self { offset, color }
    }

    pub fn to_tiny_skia(self) -> tiny_skia::GradientStop {
        tiny_skia::GradientStop::new(self.offset.clamp(0.0, 1.0), self.color.to_tiny_skia())
    }
}

/// Bundled font family. The enum closes the set: no font file name can leak
/// from a scene and no platform font can change a golden.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum FontFamily {
    BarlowCondensed,
    BarlowCondensedSemiBold,
    NotoSansArabic,
    Barlow,
    BarlowMedium,
    BarlowSemiBold,
    BarlowBold,
    BarlowItalic,
    BarlowBoldItalic,
    BarlowCondensedBold,
    BarlowCondensedBoldItalic,
}

impl FontFamily {
    pub const fn family_name(self) -> &'static str {
        match self {
            Self::BarlowCondensed
            | Self::BarlowCondensedSemiBold
            | Self::BarlowCondensedBold
            | Self::BarlowCondensedBoldItalic => "Barlow Condensed",
            Self::Barlow
            | Self::BarlowMedium
            | Self::BarlowSemiBold
            | Self::BarlowBold
            | Self::BarlowItalic
            | Self::BarlowBoldItalic => "Barlow",
            Self::NotoSansArabic => "Noto Sans Arabic",
        }
    }

    /// Whether the bundled face for this variant is an italic cut.
    pub const fn is_italic(self) -> bool {
        matches!(
            self,
            Self::BarlowItalic | Self::BarlowBoldItalic | Self::BarlowCondensedBoldItalic
        )
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Default)]
pub enum TextAlign {
    #[default]
    Left,
    Center,
    Right,
}

#[derive(Debug, Clone, PartialEq)]
pub struct TextStyle {
    pub family: FontFamily,
    pub size: f32,
    pub line_height: f32,
    /// Raw OpenType weight, `400` or `600` for the bundled families.
    pub weight: u16,
    pub color: Srgba8,
    pub align: TextAlign,
}

impl TextStyle {
    pub fn new(family: FontFamily, size: f32, color: Srgba8) -> Self {
        let weight = match family {
            FontFamily::BarlowMedium => 500,
            FontFamily::BarlowSemiBold | FontFamily::BarlowCondensedSemiBold => 600,
            FontFamily::BarlowBold
            | FontFamily::BarlowBoldItalic
            | FontFamily::BarlowCondensedBold
            | FontFamily::BarlowCondensedBoldItalic => 700,
            _ => 400,
        };
        Self {
            family,
            size,
            line_height: size * 1.16,
            weight,
            color,
            align: TextAlign::Left,
        }
    }

    pub fn with_weight(mut self, weight: u16) -> Self {
        self.weight = weight;
        self
    }

    pub fn with_align(mut self, align: TextAlign) -> Self {
        self.align = align;
        self
    }

    pub fn with_line_height(mut self, line_height: f32) -> Self {
        self.line_height = line_height;
        self
    }
}

/// One retained drawing command.
#[derive(Debug, Clone, PartialEq)]
pub enum Primitive {
    Rect {
        rect: Rect,
        color: Srgba8,
    },
    RoundedRect {
        rect: Rect,
        radius: f32,
        fill: Option<Srgba8>,
        stroke: Option<Stroke>,
        stroke_color: Srgba8,
    },
    Circle {
        center: Point,
        radius: f32,
        fill: Option<Srgba8>,
        stroke: Option<Stroke>,
        stroke_color: Srgba8,
    },
    Ring {
        center: Point,
        radius: f32,
        width: f32,
        color: Srgba8,
    },
    Line {
        from: Point,
        to: Point,
        width: f32,
        color: Srgba8,
        cap: Cap,
    },
    Arc {
        center: Point,
        radius: f32,
        start_deg: f32,
        sweep_deg: f32,
        width: f32,
        color: Srgba8,
        cap: Cap,
    },
    Polygon {
        points: Vec<Point>,
        fill: Option<Srgba8>,
        stroke: Option<Stroke>,
        stroke_color: Srgba8,
    },
    LinearGradientRect {
        rect: Rect,
        from: Point,
        to: Point,
        stops: Vec<GradientStop>,
    },
    RadialGradientCircle {
        center: Point,
        radius: f32,
        stops: Vec<GradientStop>,
    },
    GlowPolygon {
        points: Vec<Point>,
        color: Srgba8,
        sigma: f32,
    },
    DropShadow {
        rect: Rect,
        radius: f32,
        color: Srgba8,
        sigma: f32,
        dx: f32,
        dy: f32,
    },
    InnerShadow {
        rect: Rect,
        radius: f32,
        color: Srgba8,
        sigma: f32,
        dy: f32,
    },
    Text {
        origin: Point,
        max_width: f32,
        text: String,
        style: TextStyle,
    },
    ClipPush {
        points: Vec<Point>,
    },
    ClipPop,
}

/// Ordered scene description with a stable SHA-256 spec hash.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct DrawList {
    primitives: Vec<Primitive>,
}

impl DrawList {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn with_capacity(capacity: usize) -> Self {
        Self {
            primitives: Vec::with_capacity(capacity),
        }
    }

    pub fn len(&self) -> usize {
        self.primitives.len()
    }

    pub fn is_empty(&self) -> bool {
        self.primitives.is_empty()
    }

    pub fn primitives(&self) -> &[Primitive] {
        &self.primitives
    }

    pub fn push(&mut self, primitive: Primitive) -> &mut Self {
        self.primitives.push(primitive);
        self
    }

    pub fn rect(&mut self, rect: Rect, color: Srgba8) -> &mut Self {
        self.push(Primitive::Rect { rect, color })
    }

    pub fn rounded_rect(
        &mut self,
        rect: Rect,
        radius: f32,
        fill: Option<Srgba8>,
        stroke: Option<Stroke>,
        stroke_color: Srgba8,
    ) -> &mut Self {
        self.push(Primitive::RoundedRect {
            rect,
            radius,
            fill,
            stroke,
            stroke_color,
        })
    }

    pub fn circle(
        &mut self,
        center: Point,
        radius: f32,
        fill: Option<Srgba8>,
        stroke: Option<Stroke>,
        stroke_color: Srgba8,
    ) -> &mut Self {
        self.push(Primitive::Circle {
            center,
            radius,
            fill,
            stroke,
            stroke_color,
        })
    }

    pub fn ring(&mut self, center: Point, radius: f32, width: f32, color: Srgba8) -> &mut Self {
        self.push(Primitive::Ring {
            center,
            radius,
            width,
            color,
        })
    }

    pub fn line(
        &mut self,
        from: Point,
        to: Point,
        width: f32,
        color: Srgba8,
        cap: Cap,
    ) -> &mut Self {
        self.push(Primitive::Line {
            from,
            to,
            width,
            color,
            cap,
        })
    }

    #[allow(clippy::too_many_arguments)]
    pub fn arc(
        &mut self,
        center: Point,
        radius: f32,
        start_deg: f32,
        sweep_deg: f32,
        width: f32,
        color: Srgba8,
        cap: Cap,
    ) -> &mut Self {
        self.push(Primitive::Arc {
            center,
            radius,
            start_deg,
            sweep_deg,
            width,
            color,
            cap,
        })
    }

    pub fn polygon(
        &mut self,
        points: Vec<Point>,
        fill: Option<Srgba8>,
        stroke: Option<Stroke>,
        stroke_color: Srgba8,
    ) -> &mut Self {
        self.push(Primitive::Polygon {
            points,
            fill,
            stroke,
            stroke_color,
        })
    }

    pub fn linear_gradient(
        &mut self,
        rect: Rect,
        from: Point,
        to: Point,
        stops: Vec<GradientStop>,
    ) -> &mut Self {
        self.push(Primitive::LinearGradientRect {
            rect,
            from,
            to,
            stops,
        })
    }

    pub fn radial_gradient(
        &mut self,
        center: Point,
        radius: f32,
        stops: Vec<GradientStop>,
    ) -> &mut Self {
        self.push(Primitive::RadialGradientCircle {
            center,
            radius,
            stops,
        })
    }

    pub fn glow(&mut self, points: Vec<Point>, color: Srgba8, sigma: f32) -> &mut Self {
        self.push(Primitive::GlowPolygon {
            points,
            color,
            sigma,
        })
    }

    pub fn drop_shadow(
        &mut self,
        rect: Rect,
        radius: f32,
        color: Srgba8,
        sigma: f32,
        dx: f32,
        dy: f32,
    ) -> &mut Self {
        self.push(Primitive::DropShadow {
            rect,
            radius,
            color,
            sigma,
            dx,
            dy,
        })
    }

    pub fn inner_shadow(
        &mut self,
        rect: Rect,
        radius: f32,
        color: Srgba8,
        sigma: f32,
        dy: f32,
    ) -> &mut Self {
        self.push(Primitive::InnerShadow {
            rect,
            radius,
            color,
            sigma,
            dy,
        })
    }

    pub fn text(
        &mut self,
        origin: Point,
        max_width: f32,
        text: impl Into<String>,
        style: TextStyle,
    ) -> &mut Self {
        self.push(Primitive::Text {
            origin,
            max_width,
            text: text.into(),
            style,
        })
    }

    pub fn clip_push(&mut self, points: Vec<Point>) -> &mut Self {
        self.push(Primitive::ClipPush { points })
    }

    pub fn clip_pop(&mut self) -> &mut Self {
        self.push(Primitive::ClipPop)
    }

    /// Returns a copy with every device-space measurement multiplied by
    /// `factor`. Angles and colour components are unchanged.
    ///
    /// This is how a 1x golden becomes a 2x golden: the layout is scaled
    /// before rasterisation, so strokes, radii and text sizes scale together.
    pub fn scaled(&self, factor: f32) -> Self {
        let s = |x: f32| x * factor;
        let point = |p: Point| (s(p.0), s(p.1));
        let rect = |r: Rect| Rect::new(s(r.x), s(r.y), s(r.w), s(r.h));
        let stroke = |stroke: Stroke| Stroke::with_cap(s(stroke.width), stroke.cap);
        let primitives = self
            .primitives
            .iter()
            .map(|primitive| match primitive {
                Primitive::Rect { rect: r, color } => Primitive::Rect {
                    rect: rect(*r),
                    color: *color,
                },
                Primitive::RoundedRect {
                    rect: r,
                    radius,
                    fill,
                    stroke: outline,
                    stroke_color,
                } => Primitive::RoundedRect {
                    rect: rect(*r),
                    radius: s(*radius),
                    fill: *fill,
                    stroke: outline.map(stroke),
                    stroke_color: *stroke_color,
                },
                Primitive::Circle {
                    center,
                    radius,
                    fill,
                    stroke: outline,
                    stroke_color,
                } => Primitive::Circle {
                    center: point(*center),
                    radius: s(*radius),
                    fill: *fill,
                    stroke: outline.map(stroke),
                    stroke_color: *stroke_color,
                },
                Primitive::Ring {
                    center,
                    radius,
                    width,
                    color,
                } => Primitive::Ring {
                    center: point(*center),
                    radius: s(*radius),
                    width: s(*width),
                    color: *color,
                },
                Primitive::Line {
                    from,
                    to,
                    width,
                    color,
                    cap,
                } => Primitive::Line {
                    from: point(*from),
                    to: point(*to),
                    width: s(*width),
                    color: *color,
                    cap: *cap,
                },
                Primitive::Arc {
                    center,
                    radius,
                    start_deg,
                    sweep_deg,
                    width,
                    color,
                    cap,
                } => Primitive::Arc {
                    center: point(*center),
                    radius: s(*radius),
                    start_deg: *start_deg,
                    sweep_deg: *sweep_deg,
                    width: s(*width),
                    color: *color,
                    cap: *cap,
                },
                Primitive::Polygon {
                    points,
                    fill,
                    stroke: outline,
                    stroke_color,
                } => Primitive::Polygon {
                    points: points.iter().map(|p| point(*p)).collect(),
                    fill: *fill,
                    stroke: outline.map(stroke),
                    stroke_color: *stroke_color,
                },
                Primitive::LinearGradientRect {
                    rect: r,
                    from,
                    to,
                    stops,
                } => Primitive::LinearGradientRect {
                    rect: rect(*r),
                    from: point(*from),
                    to: point(*to),
                    stops: stops.clone(),
                },
                Primitive::RadialGradientCircle {
                    center,
                    radius,
                    stops,
                } => Primitive::RadialGradientCircle {
                    center: point(*center),
                    radius: s(*radius),
                    stops: stops.clone(),
                },
                Primitive::GlowPolygon {
                    points,
                    color,
                    sigma,
                } => Primitive::GlowPolygon {
                    points: points.iter().map(|p| point(*p)).collect(),
                    color: *color,
                    sigma: s(*sigma),
                },
                Primitive::DropShadow {
                    rect: r,
                    radius,
                    color,
                    sigma,
                    dx,
                    dy,
                } => Primitive::DropShadow {
                    rect: rect(*r),
                    radius: s(*radius),
                    color: *color,
                    sigma: s(*sigma),
                    dx: s(*dx),
                    dy: s(*dy),
                },
                Primitive::InnerShadow {
                    rect: r,
                    radius,
                    color,
                    sigma,
                    dy,
                } => Primitive::InnerShadow {
                    rect: rect(*r),
                    radius: s(*radius),
                    color: *color,
                    sigma: s(*sigma),
                    dy: s(*dy),
                },
                Primitive::Text {
                    origin,
                    max_width,
                    text,
                    style,
                } => Primitive::Text {
                    origin: point(*origin),
                    max_width: s(*max_width),
                    text: text.clone(),
                    style: TextStyle {
                        size: s(style.size),
                        line_height: s(style.line_height),
                        ..style.clone()
                    },
                },
                Primitive::ClipPush { points } => Primitive::ClipPush {
                    points: points.iter().map(|p| point(*p)).collect(),
                },
                Primitive::ClipPop => Primitive::ClipPop,
            })
            .collect();
        Self { primitives }
    }

    /// Stable 32-byte digest of the primitive list. Two lists hash equal only
    /// when every primitive, coordinate and colour is bit-identical.
    pub fn spec_hash(&self) -> [u8; 32] {
        let mut hasher = SpecHasher(Sha256::new());
        hasher.u32(self.primitives.len() as u32);
        for primitive in &self.primitives {
            hasher.primitive(primitive);
        }
        hasher.0.finalize().into()
    }

    /// Lower-case hex form of [`Self::spec_hash`].
    pub fn spec_hash_hex(&self) -> String {
        let digest = self.spec_hash();
        let mut out = String::with_capacity(64);
        for byte in digest {
            use std::fmt::Write as _;
            let _ = write!(out, "{byte:02x}");
        }
        out
    }
}

struct SpecHasher(Sha256);

impl SpecHasher {
    fn u8(&mut self, value: u8) {
        self.0.update([value]);
    }

    fn u32(&mut self, value: u32) {
        self.0.update(value.to_le_bytes());
    }

    fn f32(&mut self, value: f32) {
        // Canonicalise -0.0 so equal geometry always hashes equally.
        let value = if value == 0.0 { 0.0 } else { value };
        self.0.update(value.to_bits().to_le_bytes());
    }

    fn color(&mut self, color: Srgba8) {
        self.0.update(color.to_array());
    }

    fn point(&mut self, point: Point) {
        self.f32(point.0);
        self.f32(point.1);
    }

    fn points(&mut self, points: &[Point]) {
        self.u32(points.len() as u32);
        for point in points {
            self.point(*point);
        }
    }

    fn stroke(&mut self, stroke: Option<Stroke>) {
        match stroke {
            Some(stroke) => {
                self.u8(1);
                self.f32(stroke.width);
                self.u8(match stroke.cap {
                    Cap::Butt => 0,
                    Cap::Round => 1,
                    Cap::Square => 2,
                });
            }
            None => self.u8(0),
        }
    }

    fn primitive(&mut self, primitive: &Primitive) {
        match primitive {
            Primitive::Rect { rect, color } => {
                self.u8(0);
                self.rect(*rect);
                self.color(*color);
            }
            Primitive::RoundedRect {
                rect,
                radius,
                fill,
                stroke,
                stroke_color,
            } => {
                self.u8(1);
                self.rect(*rect);
                self.f32(*radius);
                self.optional_color(*fill);
                self.stroke(*stroke);
                self.color(*stroke_color);
            }
            Primitive::Circle {
                center,
                radius,
                fill,
                stroke,
                stroke_color,
            } => {
                self.u8(2);
                self.point(*center);
                self.f32(*radius);
                self.optional_color(*fill);
                self.stroke(*stroke);
                self.color(*stroke_color);
            }
            Primitive::Ring {
                center,
                radius,
                width,
                color,
            } => {
                self.u8(3);
                self.point(*center);
                self.f32(*radius);
                self.f32(*width);
                self.color(*color);
            }
            Primitive::Line {
                from,
                to,
                width,
                color,
                cap,
            } => {
                self.u8(4);
                self.point(*from);
                self.point(*to);
                self.f32(*width);
                self.color(*color);
                self.u8(match cap {
                    Cap::Butt => 0,
                    Cap::Round => 1,
                    Cap::Square => 2,
                });
            }
            Primitive::Arc {
                center,
                radius,
                start_deg,
                sweep_deg,
                width,
                color,
                cap,
            } => {
                self.u8(5);
                self.point(*center);
                self.f32(*radius);
                self.f32(*start_deg);
                self.f32(*sweep_deg);
                self.f32(*width);
                self.color(*color);
                self.u8(match cap {
                    Cap::Butt => 0,
                    Cap::Round => 1,
                    Cap::Square => 2,
                });
            }
            Primitive::Polygon {
                points,
                fill,
                stroke,
                stroke_color,
            } => {
                self.u8(6);
                self.points(points);
                self.optional_color(*fill);
                self.stroke(*stroke);
                self.color(*stroke_color);
            }
            Primitive::LinearGradientRect {
                rect,
                from,
                to,
                stops,
            } => {
                self.u8(7);
                self.rect(*rect);
                self.point(*from);
                self.point(*to);
                self.stops(stops);
            }
            Primitive::RadialGradientCircle {
                center,
                radius,
                stops,
            } => {
                self.u8(8);
                self.point(*center);
                self.f32(*radius);
                self.stops(stops);
            }
            Primitive::GlowPolygon {
                points,
                color,
                sigma,
            } => {
                self.u8(9);
                self.points(points);
                self.color(*color);
                self.f32(*sigma);
            }
            Primitive::DropShadow {
                rect,
                radius,
                color,
                sigma,
                dx,
                dy,
            } => {
                self.u8(10);
                self.rect(*rect);
                self.f32(*radius);
                self.color(*color);
                self.f32(*sigma);
                self.f32(*dx);
                self.f32(*dy);
            }
            Primitive::InnerShadow {
                rect,
                radius,
                color,
                sigma,
                dy,
            } => {
                self.u8(11);
                self.rect(*rect);
                self.f32(*radius);
                self.color(*color);
                self.f32(*sigma);
                self.f32(*dy);
            }
            Primitive::Text {
                origin,
                max_width,
                text,
                style,
            } => {
                self.u8(12);
                self.point(*origin);
                self.f32(*max_width);
                self.u32(text.len() as u32);
                self.0.update(text.as_bytes());
                self.u8(match style.family {
                    FontFamily::BarlowCondensed => 0,
                    FontFamily::BarlowCondensedSemiBold => 1,
                    FontFamily::NotoSansArabic => 2,
                    FontFamily::Barlow => 3,
                    FontFamily::BarlowMedium => 4,
                    FontFamily::BarlowSemiBold => 5,
                    FontFamily::BarlowBold => 6,
                    FontFamily::BarlowItalic => 7,
                    FontFamily::BarlowBoldItalic => 8,
                    FontFamily::BarlowCondensedBold => 9,
                    FontFamily::BarlowCondensedBoldItalic => 10,
                });
                self.f32(style.size);
                self.f32(style.line_height);
                self.u32(u32::from(style.weight));
                self.color(style.color);
                self.u8(match style.align {
                    TextAlign::Left => 0,
                    TextAlign::Center => 1,
                    TextAlign::Right => 2,
                });
            }
            Primitive::ClipPush { points } => {
                self.u8(13);
                self.points(points);
            }
            Primitive::ClipPop => self.u8(14),
        }
    }

    fn rect(&mut self, rect: Rect) {
        self.f32(rect.x);
        self.f32(rect.y);
        self.f32(rect.w);
        self.f32(rect.h);
    }

    fn optional_color(&mut self, color: Option<Srgba8>) {
        match color {
            Some(color) => {
                self.u8(1);
                self.color(color);
            }
            None => self.u8(0),
        }
    }

    fn stops(&mut self, stops: &[GradientStop]) {
        self.u32(stops.len() as u32);
        for stop in stops {
            self.f32(stop.offset);
            self.color(stop.color);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn hash_is_stable_and_sensitive() {
        let mut a = DrawList::new();
        a.rect(Rect::new(0.0, 0.0, 10.0, 10.0), Srgba8::WHITE);
        let mut b = DrawList::new();
        b.rect(Rect::new(0.0, 0.0, 10.0, 10.0), Srgba8::WHITE);
        assert_eq!(a.spec_hash(), b.spec_hash());

        b.rect(Rect::new(0.0, 0.0, 11.0, 10.0), Srgba8::WHITE);
        assert_ne!(a.spec_hash(), b.spec_hash());
    }

    #[test]
    fn negative_zero_hashes_like_zero() {
        let mut a = DrawList::new();
        a.rect(Rect::new(0.0, 0.0, 10.0, 10.0), Srgba8::WHITE);
        let mut b = DrawList::new();
        b.rect(Rect::new(-0.0, 0.0, 10.0, 10.0), Srgba8::WHITE);
        assert_eq!(a.spec_hash(), b.spec_hash());
    }

    #[test]
    fn hash_hex_is_64_lowercase_chars() {
        let mut list = DrawList::new();
        list.line((0.0, 0.0), (1.0, 1.0), 1.0, Srgba8::BLACK, Cap::Round);
        let hex = list.spec_hash_hex();
        assert_eq!(hex.len(), 64);
        assert!(hex
            .chars()
            .all(|c| c.is_ascii_hexdigit() && !c.is_ascii_uppercase()));
    }

    #[test]
    fn rect_helpers() {
        let rect = Rect::from_ltrb(10.0, 20.0, 110.0, 70.0);
        assert_eq!(rect, Rect::new(10.0, 20.0, 100.0, 50.0));
        assert_eq!(rect.center(), (60.0, 45.0));
        assert!(rect.contains((10.0, 20.0)));
        assert!(!rect.contains((9.9, 20.0)));
        assert_eq!(rect.inset(5.0), Rect::new(15.0, 25.0, 90.0, 40.0));
    }

    #[test]
    fn scaling_by_one_is_identity() {
        let mut list = DrawList::new();
        list.rounded_rect(
            Rect::new(4.0, 5.0, 6.0, 7.0),
            2.0,
            Some(Srgba8::WHITE),
            Some(Stroke::with_cap(1.5, Cap::Round)),
            Srgba8::BLACK,
        );
        list.text(
            (1.0, 2.0),
            100.0,
            "speed",
            TextStyle::new(FontFamily::BarlowCondensed, 12.0, Srgba8::WHITE),
        );
        assert_eq!(list.scaled(1.0), list);
    }

    #[test]
    fn scaling_doubles_geometry_and_text() {
        let mut list = DrawList::new();
        list.rect(Rect::new(3.0, 4.0, 5.0, 6.0), Srgba8::WHITE);
        list.line((1.0, 2.0), (3.0, 4.0), 2.0, Srgba8::WHITE, Cap::Round);
        list.text(
            (10.0, 20.0),
            100.0,
            "rpm",
            TextStyle::new(FontFamily::BarlowCondensed, 12.0, Srgba8::WHITE).with_line_height(14.0),
        );
        let doubled = list.scaled(2.0);
        match &doubled.primitives()[0] {
            Primitive::Rect { rect, .. } => {
                assert_eq!(*rect, Rect::new(6.0, 8.0, 10.0, 12.0));
            }
            other => panic!("unexpected primitive: {other:?}"),
        }
        match &doubled.primitives()[1] {
            Primitive::Line { width, .. } => assert_eq!(*width, 4.0),
            other => panic!("unexpected primitive: {other:?}"),
        }
        match &doubled.primitives()[2] {
            Primitive::Text {
                style, max_width, ..
            } => {
                assert_eq!(style.size, 24.0);
                assert_eq!(style.line_height, 28.0);
                assert_eq!(*max_width, 200.0);
            }
            other => panic!("unexpected primitive: {other:?}"),
        }
    }
}
