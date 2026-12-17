//! Family TFT bar baseline tests: every subtype builds a non-empty,
//! deterministic scene inside its reference frame; the KTM entry spec
//! hash is pinned (regenerate only from a measured/structural change).

use motocross_gauges::clusters::family_tft_bar::{
    build_bar, from_spec_json, BarKind, BarParams, BarTelemetry,
};
use motocross_render::Srgba8;
use serde_json::Value;

fn params(kind: BarKind) -> BarParams {
    BarParams {
        reference_width: 800,
        reference_height: 480,
        kind,
        max_rpm: 12_000.0,
        redline_rpm: 10_000.0,
        label_step_rpm: 1_000.0,
        bg: Srgba8::rgb(10, 12, 16),
        band_dim: Srgba8::rgb(40, 48, 56),
        band_lit: Srgba8::rgb(230, 238, 244),
        band_red: Srgba8::rgb(238, 78, 58),
        text: Srgba8::rgb(230, 238, 244),
        accent: Srgba8::rgb(255, 140, 40),
        shift_leds: true,
        mode_label: "ROAD".to_owned(),
    }
}

#[test]
fn every_kind_builds_inside_frame() {
    for kind in [BarKind::Boomerang, BarKind::Pincer, BarKind::Curved] {
        let p = params(kind);
        let list = build_bar(&p, &BarTelemetry::default());
        assert!(list.len() > 40, "{kind:?} scene too small: {}", list.len());
        let again = build_bar(&p, &BarTelemetry::default());
        assert_eq!(
            list.spec_hash_hex(),
            again.spec_hash_hex(),
            "{kind:?} not deterministic"
        );
    }
}

#[test]
fn catalog_entry_builds() {
    let catalog: Value =
        serde_json::from_str(include_str!("../../../data/catalog/v7-catalog.json"))
            .expect("catalog parses");
    let entry = catalog["entries"]
        .as_array()
        .expect("entries array")
        .iter()
        .find(|e| e["id"] == "oem.ktm.390-duke-gen-2.2017-2023.ktm-390-duke-gen2")
        .expect("ktm entry exists");
    let p = from_spec_json(entry, None);
    assert_eq!(p.kind, BarKind::Boomerang);
    assert_eq!(p.max_rpm, 12_000.0);
    assert_eq!(p.redline_rpm, 10_000.0);
    let list = build_bar(&p, &BarTelemetry::default());
    assert!(list.len() > 40);
}

const SETTLED_KTM_SPEC_HASH: &str =
    "cead426cb24ffe1d21875fc67a936cd3735db5b09679f8bc49ebdafc3fb58562";

#[test]
fn ktm_spec_hash_is_settled() {
    let catalog: Value =
        serde_json::from_str(include_str!("../../../data/catalog/v7-catalog.json"))
            .expect("catalog parses");
    let entry = catalog["entries"]
        .as_array()
        .expect("entries array")
        .iter()
        .find(|e| e["id"] == "oem.ktm.390-duke-gen-2.2017-2023.ktm-390-duke-gen2")
        .expect("ktm entry exists");
    let p = from_spec_json(entry, None);
    let list = build_bar(&p, &BarTelemetry::default());
    assert_eq!(
        list.spec_hash_hex(),
        SETTLED_KTM_SPEC_HASH,
        "family scene drifted; review the diff then re-pin SETTLED_KTM_SPEC_HASH"
    );
}
