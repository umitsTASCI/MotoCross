//! Path construction and tessellation.
//!
//! Arcs are authored with `lyon`, which turns the SVG arc command into exact
//! cubic Bézier segments; tiny-skia then rasterises those segments with its
//! analytic anti-aliasing. Keeping one geometry source stops hand-rolled
//! circle approximations from drifting between primitives.

use lyon::math::{point as lyon_point, Angle};
use lyon::path::PathEvent;

use crate::draw_list::{Point, Rect};

/// Converts a point list into a tiny-skia path.
pub fn polygon_path(points: &[Point], close: bool) -> Option<tiny_skia::Path> {
    if points.len() < 2 {
        return None;
    }
    let mut builder = tiny_skia::PathBuilder::new();
    builder.move_to(points[0].0, points[0].1);
    for point in &points[1..] {
        builder.line_to(point.0, point.1);
    }
    if close {
        builder.close();
    }
    builder.finish()
}

/// Circle path.
pub fn circle_path(center: Point, radius: f32) -> Option<tiny_skia::Path> {
    if radius <= 0.0 || !radius.is_finite() {
        return None;
    }
    let mut builder = tiny_skia::PathBuilder::new();
    builder.push_circle(center.0, center.1, radius);
    builder.finish()
}

/// Filled ring path: outer circle plus inner circle, drawn with the even-odd
/// rule by the caller.
pub fn ring_path(center: Point, radius: f32, width: f32) -> Option<tiny_skia::Path> {
    let inner = radius - width;
    if radius <= 0.0 || inner <= 0.0 {
        return None;
    }
    let mut builder = tiny_skia::PathBuilder::new();
    builder.push_circle(center.0, center.1, radius);
    builder.push_circle(center.0, center.1, inner);
    builder.finish()
}

/// Arc as an open cubic path, in degrees, clockwise in screen space.
///
/// `start_deg = 0` points right and positive angles turn clockwise because
/// the renderer's Y axis points down.
pub fn arc_path(
    center: Point,
    radius: f32,
    start_deg: f32,
    sweep_deg: f32,
) -> Option<tiny_skia::Path> {
    if radius <= 0.0 || !radius.is_finite() || sweep_deg == 0.0 || !sweep_deg.is_finite() {
        return None;
    }

    let start_point = lyon_point(
        center.0 + radius * start_deg.to_radians().cos(),
        center.1 + radius * start_deg.to_radians().sin(),
    );

    let mut builder = lyon::path::Path::builder().with_svg();
    builder.move_to(start_point);
    builder.arc(
        lyon_point(center.0, center.1),
        lyon::math::vector(radius, radius),
        Angle::degrees(sweep_deg),
        Angle::degrees(0.0),
    );
    let path = builder.build();

    let mut out = tiny_skia::PathBuilder::new();
    let mut started = false;
    for event in path.iter() {
        match event {
            PathEvent::Begin { at } => {
                out.move_to(at.x, at.y);
                started = true;
            }
            PathEvent::Line { to, .. } => {
                if started {
                    out.line_to(to.x, to.y);
                }
            }
            PathEvent::Quadratic { ctrl, to, .. } => {
                if started {
                    out.quad_to(ctrl.x, ctrl.y, to.x, to.y);
                }
            }
            PathEvent::Cubic {
                ctrl1, ctrl2, to, ..
            } => {
                if started {
                    out.cubic_to(ctrl1.x, ctrl1.y, ctrl2.x, ctrl2.y, to.x, to.y);
                }
            }
            PathEvent::End { close, .. } => {
                if close {
                    out.close();
                }
            }
        }
    }
    out.finish()
}

/// Rounded rectangle with a cubic corner radius.
pub fn rounded_rect_path(rect: Rect, radius: f32) -> Option<tiny_skia::Path> {
    let radius = radius.min(rect.w * 0.5).min(rect.h * 0.5).max(0.0);
    if rect.w <= 0.0 || rect.h <= 0.0 || !rect.w.is_finite() || !rect.h.is_finite() {
        return None;
    }
    if radius <= f32::EPSILON {
        return Some(tiny_skia::PathBuilder::from_rect(rect.to_tiny_skia()?));
    }

    // Circle-to-Bézier constant; the maximum radial error is below 0.02%.
    const KAPPA: f32 = 0.552_284_8;
    let k = radius * KAPPA;
    let (l, t, r, b) = (rect.x, rect.y, rect.right(), rect.bottom());

    let mut builder = tiny_skia::PathBuilder::new();
    builder.move_to(l + radius, t);
    builder.line_to(r - radius, t);
    builder.cubic_to(r - radius + k, t, r, t + radius - k, r, t + radius);
    builder.line_to(r, b - radius);
    builder.cubic_to(r, b - radius + k, r - radius + k, b, r - radius, b);
    builder.line_to(l + radius, b);
    builder.cubic_to(l + radius - k, b, l, b - radius + k, l, b - radius);
    builder.line_to(l, t + radius);
    builder.cubic_to(l, t + radius - k, l + radius - k, t, l + radius, t);
    builder.close();
    builder.finish()
}

/// Samples an arc into points, used for glow masks and geometric hit tests.
pub fn sample_arc(
    center: Point,
    radius: f32,
    start_deg: f32,
    sweep_deg: f32,
    segments: usize,
) -> Vec<Point> {
    let segments = segments.max(1);
    let mut points = Vec::with_capacity(segments + 1);
    for step in 0..=segments {
        let t = step as f32 / segments as f32;
        let angle = (start_deg + sweep_deg * t).to_radians();
        points.push((
            center.0 + radius * angle.cos(),
            center.1 + radius * angle.sin(),
        ));
    }
    points
}

/// Builds the tapered wedge used by bar-style tachometers.
pub fn tapered_bar(
    left: Point,
    right: Point,
    left_half_height: f32,
    right_half_height: f32,
) -> Vec<Point> {
    vec![
        (left.0, left.1 - left_half_height),
        (right.0, right.1 - right_half_height),
        (right.0, right.1 + right_half_height),
        (left.0, left.1 + left_half_height),
    ]
}

/// Places `count` tick marks on an arc and returns their inner/outer endpoints.
pub fn radial_ticks(
    center: Point,
    inner_radius: f32,
    outer_radius: f32,
    start_deg: f32,
    sweep_deg: f32,
    count: usize,
) -> Vec<(Point, Point)> {
    if count < 2 {
        return Vec::new();
    }
    let mut ticks = Vec::with_capacity(count);
    for index in 0..count {
        let t = index as f32 / (count - 1) as f32;
        let angle = (start_deg + sweep_deg * t).to_radians();
        let (sin, cos) = angle.sin_cos();
        ticks.push((
            (center.0 + inner_radius * cos, center.1 + inner_radius * sin),
            (center.0 + outer_radius * cos, center.1 + outer_radius * sin),
        ));
    }
    ticks
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rounded_rect_is_inside_its_box() {
        let rect = Rect::new(10.0, 20.0, 100.0, 60.0);
        let path = rounded_rect_path(rect, 12.0).expect("path");
        let bounds = path.bounds();
        assert!((bounds.left() - 10.0).abs() < 0.01);
        assert!((bounds.top() - 20.0).abs() < 0.01);
        assert!((bounds.right() - 110.0).abs() < 0.01);
        assert!((bounds.bottom() - 80.0).abs() < 0.01);
    }

    #[test]
    fn radius_is_clamped_to_half_the_short_side() {
        let rect = Rect::new(0.0, 0.0, 40.0, 20.0);
        let path = rounded_rect_path(rect, 500.0).expect("path");
        assert!(path.bounds().width() > 39.9);
        assert!(path.bounds().height() > 19.9);
    }

    #[test]
    fn lyon_arc_hits_both_endpoints() {
        let path = arc_path((100.0, 100.0), 50.0, 0.0, 180.0).expect("path");
        let bounds = path.bounds();
        assert!((bounds.left() - 50.0).abs() < 0.1, "left={}", bounds.left());
        assert!((bounds.right() - 150.0).abs() < 0.1);
        assert!((bounds.top() - 100.0).abs() < 0.2);
        assert!((bounds.bottom() - 150.0).abs() < 0.1);
    }

    #[test]
    fn tick_count_and_angles() {
        let ticks = radial_ticks((0.0, 0.0), 10.0, 20.0, 0.0, 90.0, 3);
        assert_eq!(ticks.len(), 3);
        assert!((ticks[0].1 .0 - 20.0).abs() < 1e-4);
        assert!((ticks[2].1 .1 - 20.0).abs() < 1e-3);
    }

    #[test]
    fn degenerate_inputs_are_none() {
        assert!(arc_path((0.0, 0.0), 0.0, 0.0, 90.0).is_none());
        assert!(arc_path((0.0, 0.0), 10.0, 0.0, 0.0).is_none());
        assert!(circle_path((0.0, 0.0), -1.0).is_none());
        assert!(ring_path((0.0, 0.0), 10.0, 10.0).is_none());
        assert!(polygon_path(&[(0.0, 0.0)], true).is_none());
    }
}
