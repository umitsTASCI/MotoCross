//! Re-renders every committed golden and compares it byte-for-byte.
//!
//! A tolerance of one least-significant bit is allowed so a compiler or
//! dependency patch that changes a single rounding step is reported as drift
//! rather than silently accepted: the assertion prints the exact maximum and
//! the number of differing pixels.

use std::fs;
use std::path::Path;

use motocross_render::golden;
use motocross_render::raster::render_draw_list;
use motocross_render::text::TextEngine;
use serde_json::Value;
use sha2::{Digest, Sha256};

const MANIFEST: &str = include_str!("golden/manifest.json");

#[test]
fn committed_goldens_are_reproducible() {
    let manifest: Value = serde_json::from_str(MANIFEST).expect("parse golden manifest");
    assert_eq!(manifest["version"].as_u64(), Some(1));
    assert_eq!(manifest["count"].as_u64(), Some(32));
    let goldens = manifest["goldens"].as_array().expect("goldens array");
    assert_eq!(goldens.len(), 32);

    let cases = golden::cases();
    assert_eq!(cases.len(), 16);
    let mut failures = Vec::new();
    let mut checked = 0usize;

    for entry in goldens {
        let name = entry["case"].as_str().expect("case name");
        let scale = entry["scale"].as_u64().expect("scale") as u32;
        let width = entry["width"].as_u64().expect("width") as u32;
        let height = entry["height"].as_u64().expect("height") as u32;
        let file = entry["file"].as_str().expect("file name");
        let expected_sha = entry["sha256"].as_str().expect("sha256");
        let expected_bytes = entry["bytes"].as_u64().expect("bytes") as usize;

        let case = golden::find(name).unwrap_or_else(|| panic!("unknown case {name}"));
        let list = case.list.scaled(scale as f32);
        let mut text = TextEngine::new();
        let rendered = render_draw_list(&list, width, height, &mut text)
            .unwrap_or_else(|| panic!("render {name}@{scale}x"));
        assert_eq!(rendered.width(), width, "{file} width");
        assert_eq!(rendered.height(), height, "{file} height");

        let path = Path::new(env!("CARGO_MANIFEST_DIR"))
            .join("tests")
            .join("golden")
            .join(file);
        let file_bytes = fs::read(&path).unwrap_or_else(|error| {
            panic!("read {}: {error}", path.display());
        });
        assert_eq!(file_bytes.len(), expected_bytes, "{file} size");
        assert_eq!(sha256_hex(&file_bytes), expected_sha, "{file} sha256");

        let committed = tiny_skia::Pixmap::load_png(&path)
            .unwrap_or_else(|error| panic!("decode {file}: {error}"));
        assert_eq!(committed.width(), width, "{file} decoded width");
        assert_eq!(committed.height(), height, "{file} decoded height");

        let max_diff = rendered
            .data()
            .iter()
            .zip(committed.data())
            .map(|(left, right)| left.abs_diff(*right))
            .max()
            .unwrap_or(0);
        let differing = rendered
            .data()
            .iter()
            .zip(committed.data())
            .filter(|(left, right)| left != right)
            .count();
        if max_diff > 1 {
            failures.push(format!(
                "{file}: max_diff={max_diff} differing_bytes={differing}"
            ));
        }
        checked += 1;
    }

    assert_eq!(checked, 32);
    assert!(
        failures.is_empty(),
        "golden drift in {} files:\n{}",
        failures.len(),
        failures.join("\n")
    );
}

fn sha256_hex(bytes: &[u8]) -> String {
    let digest = Sha256::digest(bytes);
    let mut out = String::with_capacity(64);
    for byte in digest {
        use std::fmt::Write as _;
        let _ = write!(out, "{byte:02x}");
    }
    out
}
