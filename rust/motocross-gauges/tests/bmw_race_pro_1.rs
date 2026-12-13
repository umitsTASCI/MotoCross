//! T06 acceptance tests for the BMW S1000RR K67 RACE PRO 1 round analog.
//!
//! These tests pin the measured 1340x720 rectified scene, not a rendered
//! bitmap: the spec hash changes the moment any authored coordinate, colour or
//! glyph moves, and the geometry tests keep every hard edge inside the frame.
//! The final test renders the 2400x1080 delivery frame through the same
//! Lanczos path as `render_cluster` and pins its pixel hash.

use motocross_gauges::clusters::bmw_s1000rr_k67::race_pro_1::{
    build_race_pro_1, load_fixture, needle_angle, RaceProTelemetry, CLUSTER_ID, REFERENCE_HEIGHT,
    REFERENCE_WIDTH, SUBMODE,
};
use motocross_render::draw_list::{DrawList, Primitive};
use motocross_render::text::TextEngine;
use motocross_render::{render_draw_list, resize_lanczos};
use sha2::{Digest, Sha256};

/// SHA-256 of the settled primitive stream, straight from
/// [`DrawList::spec_hash_hex`]. Regenerate only from a measured change.
const SETTLED_SPEC_HASH: &str = "b48c5ffc3e66c2bc496b7fc1d96242781f959096f69faf84c7d2c74595766fe1";

/// SHA-256 of the 2400x1080 RGBA pixel buffer after the single Lanczos pass.
const SETTLED_2400X1080_HASH: &str =
    "a6d78551d54f8a94e9ec8fa153be5fa53a30716d1e5c60fec3739558fb414133";

fn fixture_path() -> std::path::PathBuf {
    std::path::Path::new(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data")
        .join("fixtures")
        .join("bmw_race_pro_1.json")
}

/// Every primitive that is not telemetry text, in draw order.
fn static_layer(list: &DrawList) -> Vec<String> {
    list.primitives()
        .iter()
        .filter(|primitive| !matches!(primitive, Primitive::Text { .. }))
        .map(|primitive| format!("{primitive:?}"))
        .collect()
}

fn texts(list: &DrawList) -> Vec<&str> {
    list.primitives()
        .iter()
        .filter_map(|primitive| match primitive {
            Primitive::Text { text, .. } => Some(text.as_str()),
            _ => None,
        })
        .collect()
}

/// Conservative estimate of a shaped run's width: Barlow digits and capitals
/// average well under 0.5 em, and the wrap width caps anything longer.
fn text_width(text: &str, size: f32) -> f32 {
    text.chars().count() as f32 * size * 0.5
}

/// Outer bounds of an arc, sampled over its actual sweep so a partial arc is
/// not mistaken for its full circle.
fn arc_bounds(
    center: (f32, f32),
    radius: f32,
    start_deg: f32,
    sweep_deg: f32,
    width: f32,
) -> (f32, f32, f32, f32) {
    let mut x0 = f32::MAX;
    let mut y0 = f32::MAX;
    let mut x1 = f32::MIN;
    let mut y1 = f32::MIN;
    let steps = 512;
    for step in 0..=steps {
        let angle = (start_deg + sweep_deg * step as f32 / steps as f32).to_radians();
        let x = center.0 + radius * angle.cos();
        let y = center.1 + radius * angle.sin();
        x0 = x0.min(x);
        y0 = y0.min(y);
        x1 = x1.max(x);
        y1 = y1.max(y);
    }
    let grow = width * 0.5;
    (x0 - grow, y0 - grow, x1 + grow, y1 + grow)
}

/// Approximate outer bounds of a primitive, in reference-space pixels.
fn bounds(primitive: &Primitive) -> Option<(f32, f32, f32, f32)> {
    let grow = |x0: f32, y0: f32, x1: f32, y1: f32, by: f32| (x0 - by, y0 - by, x1 + by, y1 + by);
    Some(match primitive {
        Primitive::Rect { rect, .. } => (rect.x, rect.y, rect.x + rect.w, rect.y + rect.h),
        Primitive::RoundedRect { rect, .. } => (rect.x, rect.y, rect.x + rect.w, rect.y + rect.h),
        Primitive::Circle { center, radius, .. }
        | Primitive::RadialGradientCircle { center, radius, .. } => (
            center.0 - radius,
            center.1 - radius,
            center.0 + radius,
            center.1 + radius,
        ),
        Primitive::Ring {
            center,
            radius,
            width,
            ..
        } => (
            center.0 - radius - width,
            center.1 - radius - width,
            center.0 + radius + width,
            center.1 + radius + width,
        ),
        Primitive::Line {
            from, to, width, ..
        } => grow(
            from.0.min(to.0),
            from.1.min(to.1),
            from.0.max(to.0),
            from.1.max(to.1),
            width * 0.5,
        ),
        Primitive::Arc {
            center,
            radius,
            start_deg,
            sweep_deg,
            width,
            ..
        } => arc_bounds(*center, *radius, *start_deg, *sweep_deg, *width),
        Primitive::Polygon { points, .. }
        | Primitive::GlowPolygon { points, .. }
        | Primitive::ClipPush { points } => {
            let x0 = points.iter().map(|p| p.0).fold(f32::MAX, f32::min);
            let y0 = points.iter().map(|p| p.1).fold(f32::MAX, f32::min);
            let x1 = points.iter().map(|p| p.0).fold(f32::MIN, f32::max);
            let y1 = points.iter().map(|p| p.1).fold(f32::MIN, f32::max);
            (x0, y0, x1, y1)
        }
        Primitive::LinearGradientRect { rect, .. } => {
            (rect.x, rect.y, rect.x + rect.w, rect.y + rect.h)
        }
        Primitive::DropShadow {
            rect,
            sigma,
            dx,
            dy,
            ..
        } => grow(
            rect.x + dx,
            rect.y + dy,
            rect.x + rect.w + dx,
            rect.y + rect.h + dy,
            sigma * 3.0,
        ),
        Primitive::InnerShadow {
            rect, sigma, dy, ..
        } => grow(
            rect.x,
            rect.y + dy,
            rect.x + rect.w,
            rect.y + rect.h + dy,
            sigma * 3.0,
        ),
        Primitive::Text {
            origin,
            max_width,
            style,
            text,
        } => (
            origin.0,
            origin.1,
            origin.0 + max_width.min(text_width(text, style.size)),
            origin.1 + style.line_height,
        ),
        Primitive::ClipPop => return None,
    })
}

#[test]
fn reference_frame_is_the_measured_rectification() {
    assert_eq!(REFERENCE_WIDTH, 1340);
    assert_eq!(REFERENCE_HEIGHT, 720);
    assert_eq!(CLUSTER_ID, "bmw_s1000rr_k67");
    assert_eq!(SUBMODE, "race_pro_1");
}

#[test]
fn fixture_is_the_oem_idle_frame() {
    let fixture = load_fixture(&fixture_path()).expect("fixture loads");
    let t = fixture.telemetry.clone();
    assert_eq!(
        t,
        RaceProTelemetry::default(),
        "the Android shell renders RaceProTelemetry::default(); it must stay the measured frame"
    );
    assert_eq!(t.speed_kmh, 0, "OEM frame shows 0 km/h");
    assert_eq!(t.gear, "N", "OEM frame is neutral");
    assert_eq!(t.rpm, 0, "OEM frame is at the zero stop");
    assert_eq!(t.clock, "10:30");
    assert_eq!(t.dtc_level, "-2");
    assert_eq!(t.brake_level, 2);
    assert_eq!(t.lap, 1);
    assert_eq!(t.lean_deg, 0);
    assert_eq!(t.lean_max_deg, 0);
    assert_eq!(t.trip_label, "TRIP");
    assert!((t.trip_km - 5.5).abs() < f32::EPSILON);
}

#[test]
fn needle_angle_follows_the_measured_scale() {
    let close = |a: f32, b: f32| (a - b).abs() < 0.01;
    assert!(close(needle_angle(0), 169.7));
    assert!(close(needle_angle(4_000), 191.9));
    assert!(close(needle_angle(8_000), 216.7));
    assert!(close(needle_angle(9_000), 240.7));
    assert!(close(needle_angle(10_000), 268.1));
    assert!(close(needle_angle(11_000), 294.7));
    assert!(close(needle_angle(12_000), 318.3));
    assert!(close(needle_angle(13_000), 343.9));
    assert!(close(needle_angle(15_000), 368.2));
    // Between 4k and 8k the sweep is linear at the measured stops.
    assert!(close(needle_angle(6_000), 204.3));
    // Above the last stop the needle parks at the red-band end.
    assert!(close(needle_angle(20_000), 368.2));
}

#[test]
fn needle_and_hub_appear_only_above_zero() {
    let idle = build_race_pro_1(&RaceProTelemetry::default());
    let moving = build_race_pro_1(&RaceProTelemetry {
        rpm: 8_000,
        ..RaceProTelemetry::default()
    });
    assert_eq!(
        moving.len(),
        idle.len() + 2,
        "the needle polygon and the hub circle are the only dynamic shapes"
    );
    assert!(
        !idle
            .primitives()
            .iter()
            .any(|p| matches!(p, Primitive::Polygon { .. })),
        "the OEM photo shows no needle at the 0 stop"
    );
    assert!(
        moving
            .primitives()
            .iter()
            .any(|p| matches!(p, Primitive::Polygon { .. })),
        "a turning engine draws the needle"
    );
}

#[test]
fn primitive_count_is_settled() {
    let list = build_race_pro_1(&RaceProTelemetry::default());
    assert_eq!(list.len(), 225, "settled primitive count");
}

#[test]
fn spec_hash_is_settled() {
    let list = build_race_pro_1(&RaceProTelemetry::default());
    let actual = list.spec_hash_hex();
    assert_eq!(
        actual, SETTLED_SPEC_HASH,
        "scene spec drifted; review the diff then re-pin SETTLED_SPEC_HASH"
    );
}

#[test]
fn hard_geometry_stays_inside_the_reference_frame() {
    let list = build_race_pro_1(&RaceProTelemetry::default());
    let width = REFERENCE_WIDTH as f32;
    let height = REFERENCE_HEIGHT as f32;
    let mut clip_depth = 0_usize;
    for (index, primitive) in list.primitives().iter().enumerate() {
        match primitive {
            Primitive::ClipPush { .. } => {
                clip_depth += 1;
                continue;
            }
            Primitive::ClipPop => {
                clip_depth = clip_depth.saturating_sub(1);
                continue;
            }
            _ => {}
        }
        let Some((x0, y0, x1, y1)) = bounds(primitive) else {
            continue;
        };
        assert!(
            x0.is_finite() && y0.is_finite() && x1.is_finite() && y1.is_finite(),
            "primitive {index} has non-finite bounds: {primitive:?}"
        );
        // Gradients and glows are clipped by the canvas, so only their centre
        // has to be on screen; clipped geometry is bounded by its clip path.
        let soft = matches!(
            primitive,
            Primitive::RadialGradientCircle { .. }
                | Primitive::GlowPolygon { .. }
                | Primitive::DropShadow { .. }
                | Primitive::InnerShadow { .. }
        );
        if soft {
            assert!(
                x0 < width && y0 < height && x1 > 0.0 && y1 > 0.0,
                "primitive {index} is entirely off screen: ({x0},{y0})-({x1},{y1})"
            );
            continue;
        }
        if clip_depth > 0 {
            continue;
        }
        assert!(
            x0 >= -2.0 && y0 >= -2.0 && x1 <= width + 2.0 && y1 <= height + 2.0,
            "primitive {index} leaves the reference frame: ({x0},{y0})-({x1},{y1}) {primitive:?}"
        );
    }
    assert_eq!(clip_depth, 0, "unbalanced clip stack");
}

#[test]
fn telemetry_text_never_touches_the_static_layer() {
    let base = build_race_pro_1(&RaceProTelemetry::default());
    let base_static = static_layer(&base);
    let mutations: [(&str, RaceProTelemetry); 5] = [
        (
            "gear",
            RaceProTelemetry {
                gear: "4".to_owned(),
                ..RaceProTelemetry::default()
            },
        ),
        (
            "trip",
            RaceProTelemetry {
                trip_km: 128.4,
                ..RaceProTelemetry::default()
            },
        ),
        (
            "clock",
            RaceProTelemetry {
                clock: "07:31".to_owned(),
                ..RaceProTelemetry::default()
            },
        ),
        (
            "lean",
            RaceProTelemetry {
                lean_deg: 42,
                lean_max_deg: 48,
                ..RaceProTelemetry::default()
            },
        ),
        (
            "dtc level",
            RaceProTelemetry {
                dtc_level: "4".to_owned(),
                ..RaceProTelemetry::default()
            },
        ),
    ];
    for (label, telemetry) in mutations {
        let other = build_race_pro_1(&telemetry);
        assert_eq!(
            static_layer(&other),
            base_static,
            "{label} rewrote the static layer"
        );
        assert_ne!(
            texts(&other),
            texts(&base),
            "{label} changed no telemetry text"
        );
    }
}

#[test]
fn brake_level_repaints_only_the_ladder() {
    let low = build_race_pro_1(&RaceProTelemetry {
        brake_level: 0,
        ..RaceProTelemetry::default()
    });
    let high = build_race_pro_1(&RaceProTelemetry {
        brake_level: 3,
        ..RaceProTelemetry::default()
    });
    assert_eq!(low.len(), high.len(), "the ladder has a fixed row count");
    let changed = low
        .primitives()
        .iter()
        .zip(high.primitives())
        .filter(|(a, b)| format!("{a:?}") != format!("{b:?}"))
        .count();
    assert_eq!(
        changed, 14,
        "only the seven newly lit rows (two rects each) repaint"
    );
}

#[test]
fn deterministic_2400x1080_delivery_frame() {
    let list = build_race_pro_1(&RaceProTelemetry::default());
    let mut text = TextEngine::new();
    let native = render_draw_list(&list, REFERENCE_WIDTH, REFERENCE_HEIGHT, &mut text)
        .expect("native target allocates");
    let frame = resize_lanczos(&native, 2400, 1080).expect("delivery target allocates");
    let mut hasher = Sha256::new();
    hasher.update(frame.data());
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(64);
    for byte in digest {
        use std::fmt::Write as _;
        let _ = write!(hex, "{byte:02x}");
    }
    assert_eq!(
        hex, SETTLED_2400X1080_HASH,
        "the 2400x1080 delivery frame drifted"
    );
}
