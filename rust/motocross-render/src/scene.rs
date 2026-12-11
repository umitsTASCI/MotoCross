//! Example gauge scene assembled from a T02 catalog entry.
//!
//! The scene is deliberately generic: it proves that the renderer can consume
//! the catalog, draw every primitive kind in one list, and hand the static and
//! dynamic parts to the compositor. OEM-specific geometry arrives with T05.

use motocross_gauges::{CatalogEntry, CatalogKind, GaugeFamily};

use crate::color::Srgba8;
use crate::draw_list::{
    Cap, DrawList, FontFamily, GradientStop, Point, Rect, Stroke, TextAlign, TextStyle,
};
use crate::shapes;

/// A complete scene: static drawing list plus moving needle geometry.
pub struct Scene {
    title: String,
    list: DrawList,
    needle: crate::cache::NeedleSpec,
    pivot: Point,
    width: u32,
    height: u32,
}

impl Scene {
    /// Builds a scene for a catalog entry.
    pub fn from_catalog(entry: &CatalogEntry, width: u32, height: u32) -> Self {
        let max_rpm = match entry.kind {
            CatalogKind::Oem => entry
                .oem_spec()
                .map(|spec| spec.gauge_max_rpm as f32)
                .unwrap_or(16_000.0),
            CatalogKind::Custom => entry
                .custom_design()
                .map(|design| design.gauge_max_rpm as f32)
                .unwrap_or(16_000.0),
        };
        let title = format!("{} {} {}", entry.brand, entry.model, entry.year);
        Self::build(title, max_rpm.max(1_000.0), entry.family, width, height)
    }

    /// A catalog-free scene used by tests and the desktop golden renderer.
    pub fn demo(width: u32, height: u32) -> Self {
        Self::build(
            "MotoCross v7".to_owned(),
            16_000.0,
            GaugeFamily::TftRing,
            width,
            height,
        )
    }

    fn build(title: String, max_rpm: f32, family: GaugeFamily, width: u32, height: u32) -> Self {
        let width = width.max(64);
        let height = height.max(64);
        let center = (width as f32 * 0.5, height as f32 * 0.5);
        let radius = width.min(height) as f32 * 0.42;
        let start_deg = 135.0f32;
        let sweep_deg = 270.0f32;

        let mut list = DrawList::with_capacity(64);
        list.rect(
            Rect::new(0.0, 0.0, width as f32, height as f32),
            Srgba8::rgb(4, 6, 9),
        );
        list.radial_gradient(
            center,
            radius * 1.35,
            vec![
                GradientStop::new(0.0, Srgba8::rgb(28, 33, 40)),
                GradientStop::new(0.55, Srgba8::rgb(13, 17, 22)),
                GradientStop::new(1.0, Srgba8::rgb(4, 6, 9)),
            ],
        );

        // Bezel: dark ring, hairline highlight and a family accent.
        list.ring(center, radius, 10.0, Srgba8::rgb(38, 44, 52));
        list.ring(center, radius - 9.0, 2.0, Srgba8::rgb(74, 180, 230));
        list.circle(
            center,
            radius * 0.985,
            Some(Srgba8::rgb(9, 11, 14)),
            Some(Stroke::new(2.0)),
            Srgba8::rgb(52, 58, 66),
        );

        // Ticks: 17 minor, 9 major, redline above 82%.
        let minor = shapes::radial_ticks(
            center,
            radius * 0.82,
            radius * 0.90,
            start_deg,
            sweep_deg,
            17,
        );
        for (index, (inner, outer)) in minor.iter().enumerate() {
            let major = index % 2 == 0;
            let ratio = index as f32 / 16.0;
            let color = if ratio >= 0.82 {
                Srgba8::rgb(232, 58, 54)
            } else if major {
                Srgba8::WHITE
            } else {
                Srgba8::rgb(120, 128, 138)
            };
            list.line(
                *inner,
                *outer,
                if major { 5.0 } else { 2.0 },
                color,
                Cap::Butt,
            );
        }

        // Numeric labels on every other tick.
        let labels = shapes::radial_ticks(
            center,
            radius * 0.68,
            radius * 0.68,
            start_deg,
            sweep_deg,
            9,
        );
        for (index, (point, _)) in labels.iter().enumerate() {
            let rpm = index as f32 * max_rpm / 8.0;
            let text = if rpm >= 1_000.0 {
                format!("{:.0}", rpm / 1_000.0)
            } else {
                "0".to_owned()
            };
            let color = if index as f32 / 8.0 >= 0.82 {
                Srgba8::rgb(232, 58, 54)
            } else {
                Srgba8::rgb(230, 234, 238)
            };
            list.text(
                (point.0 - 30.0, point.1 - 24.0),
                60.0,
                text,
                TextStyle::new(FontFamily::BarlowCondensedSemiBold, 34.0, color)
                    .with_weight(600)
                    .with_align(TextAlign::Center)
                    .with_line_height(38.0),
            );
        }

        // Redline arc.
        list.arc(
            center,
            radius * 0.755,
            start_deg + sweep_deg * 0.82,
            sweep_deg * 0.18,
            4.0,
            Srgba8::rgb(232, 58, 54),
            Cap::Butt,
        );

        // Center readout and title.
        list.text(
            (center.0 - radius * 0.55, center.1 - radius * 0.10),
            radius * 1.1,
            "0",
            TextStyle::new(
                FontFamily::BarlowCondensedSemiBold,
                radius * 0.42,
                Srgba8::WHITE,
            )
            .with_weight(600)
            .with_align(TextAlign::Center)
            .with_line_height(radius * 0.46),
        );
        list.text(
            (center.0 - radius * 0.55, center.1 + radius * 0.32),
            radius * 1.1,
            "km/h",
            TextStyle::new(
                FontFamily::BarlowCondensed,
                radius * 0.10,
                Srgba8::rgb(150, 160, 172),
            )
            .with_align(TextAlign::Center),
        );
        list.text(
            (center.0 - radius * 0.8, center.1 + radius * 0.62),
            radius * 1.6,
            title.clone(),
            TextStyle::new(
                FontFamily::BarlowCondensed,
                radius * 0.075,
                Srgba8::rgb(74, 180, 230),
            )
            .with_align(TextAlign::Center),
        );
        list.text(
            (center.0 - radius * 0.8, center.1 - radius * 0.55),
            radius * 1.6,
            format!("{:?}", family).to_uppercase(),
            TextStyle::new(
                FontFamily::BarlowCondensedSemiBold,
                radius * 0.065,
                Srgba8::rgb(150, 160, 172),
            )
            .with_weight(600)
            .with_align(TextAlign::Center),
        );

        // Two decorative horizontal accents prove gradient + inner shadow + glow.
        let accent = Rect::new(
            center.0 - radius * 0.5,
            center.1 + radius * 0.48,
            radius,
            10.0,
        );
        list.drop_shadow(accent, 5.0, Srgba8::new(0, 0, 0, 180), 5.0, 0.0, 3.0);
        list.linear_gradient(
            accent,
            (accent.x, accent.y),
            (accent.right(), accent.y),
            vec![
                GradientStop::new(0.0, Srgba8::rgb(20, 110, 160)),
                GradientStop::new(0.5, Srgba8::rgb(74, 180, 230)),
                GradientStop::new(1.0, Srgba8::rgb(20, 110, 160)),
            ],
        );
        list.inner_shadow(accent, 5.0, Srgba8::new(0, 0, 0, 140), 2.0, 2.0);
        list.glow(
            shapes::sample_arc(center, radius * 0.62, start_deg, sweep_deg, 24),
            Srgba8::new(74, 180, 230, 60),
            9.0,
        );

        let needle = crate::cache::NeedleSpec {
            pivot: center,
            length: radius * 0.80,
            base_half_width: radius * 0.045,
            tip_half_width: radius * 0.012,
            color: Srgba8::rgb(232, 58, 54),
            hub_radius: radius * 0.075,
            hub_color: Srgba8::rgb(26, 30, 36),
        };

        Self {
            title,
            list,
            needle,
            pivot: center,
            width,
            height,
        }
    }

    pub fn title(&self) -> &str {
        &self.title
    }

    pub fn draw_list(&self) -> &DrawList {
        &self.list
    }

    pub fn needle(&self) -> &crate::cache::NeedleSpec {
        &self.needle
    }

    pub fn pivot(&self) -> Point {
        self.pivot
    }

    pub fn size(&self) -> (u32, u32) {
        (self.width, self.height)
    }

    /// Needle angle in degrees for a normalised value in `0..=1`.
    pub fn needle_angle(&self, value: f32) -> f32 {
        let value = value.clamp(0.0, 1.0);
        135.0 + 270.0 * value
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn demo_scene_has_primitives_and_needle() {
        let scene = Scene::demo(640, 640);
        assert!(scene.draw_list().len() > 20);
        assert_eq!(scene.size(), (640, 640));
        assert_eq!(scene.needle_angle(0.0), 135.0);
        assert_eq!(scene.needle_angle(1.0), 405.0);
    }

    #[test]
    fn scene_is_deterministic() {
        let a = Scene::demo(400, 300);
        let b = Scene::demo(400, 300);
        assert_eq!(a.draw_list().spec_hash(), b.draw_list().spec_hash());
    }
}
