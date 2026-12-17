//! T05 acceptance tests for the BMW S1000RR K67 RACE bar.
//!
//! These tests pin the measured scene, not a rendered bitmap: the spec hash
//! changes the moment any authored coordinate, colour or glyph moves, and the
//! geometry tests keep every hard edge inside the 2236x1170 reference frame.

use motocross_gauges::clusters::bmw_s1000rr_k67::race_bar::{
    band_polygon, build_race_bar, load_fixture, RaceBarTelemetry, CLUSTER_ID, REFERENCE_HEIGHT,
    REFERENCE_WIDTH, SUBMODE,
};
use motocross_render::draw_list::{DrawList, Primitive};

/// SHA-256 of the settled primitive stream, straight from
/// [`DrawList::spec_hash_hex`]. Regenerate only from a measured change.
const SETTLED_SPEC_HASH: &str = "f0e467855bf246f379b7b1836cdc37a30b6b8dc1573168c25d42df42789a2ca0";

fn fixture_path() -> std::path::PathBuf {
    std::path::Path::new(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data")
        .join("fixtures")
        .join("bmw_race_bar.json")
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
            width,
            ..
        } => (
            center.0 - radius - width,
            center.1 - radius - width,
            center.0 + radius + width,
            center.1 + radius + width,
        ),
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
fn reference_frame_is_the_measured_press_size() {
    assert_eq!(REFERENCE_WIDTH, 2236);
    assert_eq!(REFERENCE_HEIGHT, 1170);
    assert_eq!(CLUSTER_ID, "bmw_s1000rr_k67");
    assert_eq!(SUBMODE, "race_bar");
}

#[test]
fn fixture_is_the_oem_idle_frame() {
    let fixture = load_fixture(&fixture_path()).expect("fixture loads");
    let t = fixture.telemetry.clone();
    assert_eq!(
        t,
        RaceBarTelemetry::default(),
        "the Android shell renders RaceBarTelemetry::default(); it must stay the measured frame"
    );
    assert_eq!(t.speed_kmh, 0, "OEM frame shows 0 km/h");
    assert_eq!(t.gear, "N", "OEM frame is neutral");
    assert_eq!(t.rpm, 1_400, "OEM frame is at idle");
    assert_eq!(t.clock, "19:59");
    assert_eq!(t.dtc_level, 4);
    assert_eq!(t.power_percent, 40);
    assert_eq!(t.lean_deg, 0);
    assert_eq!(t.lean_max_deg, 0);
    assert_eq!(t.trip_label, "TRIP");
    assert!((t.trip_km - 10.8).abs() < f32::EPSILON);
}

#[test]
fn band_polygon_is_the_measured_parallelogram() {
    assert_eq!(
        band_polygon(),
        vec![
            (628.0, 493.0),
            (1728.0, 493.0),
            (1589.0, 779.0),
            (494.0, 779.0),
        ]
    );
}

#[test]
fn primitive_count_is_settled() {
    let list = build_race_bar(&RaceBarTelemetry::default());
    assert_eq!(list.len(), 631, "settled primitive count");
}

#[test]
fn spec_hash_is_settled() {
    let list = build_race_bar(&RaceBarTelemetry::default());
    let actual = list.spec_hash_hex();
    assert_eq!(
        actual, SETTLED_SPEC_HASH,
        "scene spec drifted; review the diff then re-pin SETTLED_SPEC_HASH"
    );
}

#[test]
fn hard_geometry_stays_inside_the_reference_frame() {
    let list = build_race_bar(&RaceBarTelemetry::default());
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
fn animated_telemetry_never_touches_the_static_layer() {
    let base = build_race_bar(&RaceBarTelemetry::default());
    let base_static = static_layer(&base);
    let mutations: [(&str, RaceBarTelemetry); 5] = [
        (
            "gear",
            RaceBarTelemetry {
                gear: "4".to_owned(),
                ..RaceBarTelemetry::default()
            },
        ),
        (
            "trip",
            RaceBarTelemetry {
                trip_km: 128.4,
                ..RaceBarTelemetry::default()
            },
        ),
        (
            "clock",
            RaceBarTelemetry {
                clock: "07:31".to_owned(),
                ..RaceBarTelemetry::default()
            },
        ),
        (
            "lean",
            RaceBarTelemetry {
                lean_deg: 42,
                lean_max_deg: 48,
                ..RaceBarTelemetry::default()
            },
        ),
        (
            "trip label",
            RaceBarTelemetry {
                trip_label: "LAP".to_owned(),
                ..RaceBarTelemetry::default()
            },
        ),
    ];
    for (label, telemetry) in mutations {
        let other = build_race_bar(&telemetry);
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
fn speed_zero_uses_the_measured_ring_and_other_values_the_shaped_digit() {
    let zero = build_race_bar(&RaceBarTelemetry::default());
    let moving = build_race_bar(&RaceBarTelemetry {
        speed_kmh: 214,
        ..RaceBarTelemetry::default()
    });
    assert!(
        zero.primitives()
            .iter()
            .any(|p| matches!(p, Primitive::Polygon { .. })),
        "the idle frame keeps the measured ring contour"
    );
    assert!(
        texts(&moving).contains(&"214"),
        "a moving speed draws the shaped readout: {:?}",
        texts(&moving)
    );
    assert!(!texts(&zero).contains(&"214"));
}

#[test]
fn dtc_level_switches_between_cut_glyph_and_shaped_digit() {
    let cut = build_race_bar(&RaceBarTelemetry::default());
    let shaped = build_race_bar(&RaceBarTelemetry {
        dtc_level: 6,
        ..RaceBarTelemetry::default()
    });
    assert!(
        !texts(&cut).contains(&"4") && !texts(&cut).contains(&"6"),
        "level 4 is the measured cut glyph, not shaped text"
    );
    assert!(
        texts(&shaped).contains(&"6"),
        "level 6 falls back to the shaped digit: {:?}",
        texts(&shaped)
    );
}
