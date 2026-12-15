//! Golden case definitions shared by the renderer, the golden binary and the
//! reproducibility test.
//!
//! Every case is authored at 256x256 logical pixels over an opaque background.
//! The binary renders each case at 1x and 2x, so the committed PNGs exercise
//! both the base resolution and the scaled DPI path.

use crate::color::Srgba8;
use crate::draw_list::{
    Cap, DrawList, FontFamily, GradientStop, Rect, Stroke, TextAlign, TextStyle,
};
use crate::scene::Scene;

/// Logical edge length of every golden case.
pub const SIZE: u32 = 256;

/// One named scene rendered into `tests/golden/<name>@<scale>x.png`.
pub struct GoldenCase {
    pub name: &'static str,
    pub width: u32,
    pub height: u32,
    pub list: DrawList,
}

/// The complete set: one case per primitive kind plus the catalog demo scene.
pub fn cases() -> Vec<GoldenCase> {
    let mut out = Vec::with_capacity(16);
    out.push(case("rect", |list| {
        list.rect(
            Rect::new(32.0, 32.0, 192.0, 192.0),
            Srgba8::rgb(226, 62, 58),
        );
    }));
    out.push(case("rounded_rect", |list| {
        list.rounded_rect(
            Rect::new(36.0, 52.0, 184.0, 152.0),
            28.0,
            Some(Srgba8::rgb(64, 170, 224)),
            Some(Stroke::with_cap(6.0, Cap::Round)),
            Srgba8::rgb(235, 240, 245),
        );
    }));
    out.push(case("circle", |list| {
        list.circle(
            (128.0, 128.0),
            82.0,
            Some(Srgba8::rgb(72, 196, 128)),
            Some(Stroke::new(8.0)),
            Srgba8::WHITE,
        );
    }));
    out.push(case("ring", |list| {
        list.ring((128.0, 128.0), 84.0, 16.0, Srgba8::rgb(245, 166, 35));
    }));
    out.push(case("line", |list| {
        list.line(
            (40.0, 216.0),
            (216.0, 40.0),
            12.0,
            Srgba8::rgb(235, 240, 245),
            Cap::Round,
        );
        list.line(
            (40.0, 40.0),
            (216.0, 216.0),
            4.0,
            Srgba8::rgb(90, 100, 112),
            Cap::Butt,
        );
    }));
    out.push(case("arc", |list| {
        list.arc(
            (128.0, 128.0),
            86.0,
            -30.0,
            240.0,
            14.0,
            Srgba8::rgb(74, 190, 235),
            Cap::Round,
        );
    }));
    out.push(case("polygon", |list| {
        let star = star_points((128.0, 130.0), 92.0, 38.0, 5);
        list.polygon(
            star,
            Some(Srgba8::rgb(226, 62, 58)),
            Some(Stroke::with_cap(4.0, Cap::Round)),
            Srgba8::WHITE,
        );
    }));
    out.push(case("linear_gradient", |list| {
        list.linear_gradient(
            Rect::new(32.0, 56.0, 192.0, 144.0),
            (32.0, 56.0),
            (32.0, 200.0),
            vec![
                GradientStop::new(0.0, Srgba8::rgb(250, 186, 66)),
                GradientStop::new(0.5, Srgba8::rgb(226, 62, 58)),
                GradientStop::new(1.0, Srgba8::rgb(68, 24, 72)),
            ],
        );
    }));
    out.push(case("radial_gradient", |list| {
        list.radial_gradient(
            (128.0, 128.0),
            110.0,
            vec![
                GradientStop::new(0.0, Srgba8::rgb(78, 196, 240)),
                GradientStop::new(0.55, Srgba8::rgb(24, 74, 120)),
                GradientStop::new(1.0, Srgba8::rgb(8, 14, 22)),
            ],
        );
    }));
    out.push(case("glow", |list| {
        let hexagon = regular_polygon((128.0, 128.0), 64.0, 6, -90.0);
        list.glow(hexagon.clone(), Srgba8::new(80, 200, 255, 90), 8.0);
        list.polygon(
            hexagon,
            Some(Srgba8::rgb(24, 60, 84)),
            Some(Stroke::new(3.0)),
            Srgba8::rgb(140, 225, 255),
        );
    }));
    out.push(case("drop_shadow", |list| {
        let rect = Rect::new(60.0, 68.0, 136.0, 108.0);
        list.drop_shadow(rect, 14.0, Srgba8::new(0, 0, 0, 220), 7.0, 0.0, 8.0);
        list.rounded_rect(
            rect,
            14.0,
            Some(Srgba8::rgb(226, 62, 58)),
            None,
            Srgba8::TRANSPARENT,
        );
    }));
    out.push(case("inner_shadow", |list| {
        let rect = Rect::new(40.0, 40.0, 176.0, 176.0);
        list.rounded_rect(
            rect,
            20.0,
            Some(Srgba8::rgb(48, 56, 66)),
            None,
            Srgba8::TRANSPARENT,
        );
        list.inner_shadow(rect, 20.0, Srgba8::new(0, 0, 0, 210), 6.0, 4.0);
    }));
    out.push(case("text_latin", |list| {
        list.text(
            (0.0, 76.0),
            256.0,
            "MotoCross v7",
            TextStyle::new(
                FontFamily::BarlowCondensedSemiBold,
                44.0,
                Srgba8::rgb(240, 244, 248),
            )
            .with_align(TextAlign::Center)
            .with_line_height(50.0),
        );
        list.text(
            (0.0, 132.0),
            256.0,
            "KM/H 0123456789",
            TextStyle::new(
                FontFamily::BarlowCondensed,
                22.0,
                Srgba8::rgb(120, 190, 230),
            )
            .with_align(TextAlign::Center),
        );
    }));
    out.push(case("text_arabic", |list| {
        list.text(
            (0.0, 68.0),
            256.0,
            "موتوكروس",
            TextStyle::new(FontFamily::NotoSansArabic, 46.0, Srgba8::rgb(240, 244, 248))
                .with_align(TextAlign::Center)
                .with_line_height(58.0),
        );
        list.text(
            (0.0, 138.0),
            256.0,
            "سرعة ٠ كم/س",
            TextStyle::new(FontFamily::NotoSansArabic, 24.0, Srgba8::rgb(120, 190, 230))
                .with_align(TextAlign::Center),
        );
    }));
    out.push(case("clip", |list| {
        let diamond = vec![(128.0, 24.0), (232.0, 128.0), (128.0, 232.0), (24.0, 128.0)];
        list.clip_push(diamond);
        list.linear_gradient(
            Rect::new(0.0, 0.0, 256.0, 256.0),
            (0.0, 0.0),
            (256.0, 256.0),
            vec![
                GradientStop::new(0.0, Srgba8::rgb(250, 186, 66)),
                GradientStop::new(1.0, Srgba8::rgb(68, 24, 72)),
            ],
        );
        list.clip_pop();
        list.ring((128.0, 128.0), 82.0, 4.0, Srgba8::rgb(74, 190, 235));
    }));
    out.push(GoldenCase {
        name: "demo_scene",
        width: SIZE,
        height: SIZE,
        list: Scene::demo(SIZE, SIZE).draw_list().clone(),
    });
    out
}

/// Looks up a case by its committed name.
pub fn find(name: &str) -> Option<GoldenCase> {
    cases().into_iter().find(|case| case.name == name)
}

fn case(name: &'static str, draw: impl FnOnce(&mut DrawList)) -> GoldenCase {
    let mut list = DrawList::with_capacity(8);
    list.rect(
        Rect::new(0.0, 0.0, SIZE as f32, SIZE as f32),
        Srgba8::rgb(13, 16, 21),
    );
    draw(&mut list);
    GoldenCase {
        name,
        width: SIZE,
        height: SIZE,
        list,
    }
}

fn star_points(center: (f32, f32), outer: f32, inner: f32, points: usize) -> Vec<(f32, f32)> {
    let mut out = Vec::with_capacity(points * 2);
    for index in 0..points * 2 {
        let radius = if index % 2 == 0 { outer } else { inner };
        let angle = -90.0 + index as f32 * 180.0 / points as f32;
        let radians = angle.to_radians();
        out.push((
            center.0 + radius * radians.cos(),
            center.1 + radius * radians.sin(),
        ));
    }
    out
}

fn regular_polygon(
    center: (f32, f32),
    radius: f32,
    sides: usize,
    start_deg: f32,
) -> Vec<(f32, f32)> {
    let mut out = Vec::with_capacity(sides);
    for index in 0..sides {
        let angle = start_deg + index as f32 * 360.0 / sides as f32;
        let radians = angle.to_radians();
        out.push((
            center.0 + radius * radians.cos(),
            center.1 + radius * radians.sin(),
        ));
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_primitive_kind_has_a_case() {
        let names: Vec<_> = cases().iter().map(|case| case.name).collect();
        assert_eq!(names.len(), 16);
        for expected in [
            "rect",
            "rounded_rect",
            "circle",
            "ring",
            "line",
            "arc",
            "polygon",
            "linear_gradient",
            "radial_gradient",
            "glow",
            "drop_shadow",
            "inner_shadow",
            "text_latin",
            "text_arabic",
            "clip",
            "demo_scene",
        ] {
            assert!(names.contains(&expected), "missing case {expected}");
        }
    }

    #[test]
    fn cases_are_deterministic() {
        for case in cases() {
            let again = find(case.name).expect("case");
            assert_eq!(
                case.list.spec_hash(),
                again.list.spec_hash(),
                "{}",
                case.name
            );
        }
    }
}
