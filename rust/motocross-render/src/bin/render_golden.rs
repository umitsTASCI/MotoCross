//! Renders the committed golden set.
//!
//! Run from the workspace:
//!
//! ```text
//! cargo run -p motocross-render --bin render_golden
//! ```
//!
//! Writes 16 cases at 1x and 2x into `tests/golden/` plus a manifest with the
//! SHA-256 of every file. The images are committed so the reproducibility test
//! can run without the binary.

use std::fs;
use std::path::{Path, PathBuf};

use motocross_render::golden;
use motocross_render::raster::render_draw_list;
use motocross_render::text::TextEngine;
use sha2::{Digest, Sha256};

fn main() {
    let mut args = std::env::args().skip(1);
    let mut root = None;
    while let Some(arg) = args.next() {
        if arg == "--out" {
            root = args.next().map(PathBuf::from);
        } else {
            root = Some(PathBuf::from(arg));
        }
    }
    let root = root.unwrap_or_else(|| {
        Path::new(env!("CARGO_MANIFEST_DIR"))
            .join("tests")
            .join("golden")
    });
    if root.exists() {
        for entry in fs::read_dir(&root).expect("read golden directory") {
            let path = entry.expect("dir entry").path();
            if path.extension().is_some_and(|extension| extension == "png")
                || path.file_name().is_some_and(|name| name == "manifest.json")
            {
                fs::remove_file(&path).expect("remove stale golden");
            }
        }
    }
    fs::create_dir_all(&root).expect("create golden directory");

    let mut text = TextEngine::new();
    let mut entries = String::new();
    let mut count = 0usize;
    for case in golden::cases() {
        for scale in [1u32, 2u32] {
            let list = if scale == 1 {
                case.list.clone()
            } else {
                case.list.scaled(scale as f32)
            };
            let width = case.width * scale;
            let height = case.height * scale;
            let pixmap = render_draw_list(&list, width, height, &mut text)
                .unwrap_or_else(|| panic!("could not rasterise {} at {scale}x", case.name));
            let file = format!("{}@{scale}x.png", case.name);
            let path = root.join(&file);
            pixmap
                .save_png(&path)
                .unwrap_or_else(|error| panic!("could not write {}: {error}", path.display()));
            let bytes = fs::read(&path).expect("read back golden");
            let hash = sha256_hex(&bytes);
            if count > 0 {
                entries.push_str(",\n");
            }
            entries.push_str(&format!(
                "    {{\n      \"case\": \"{}\",\n      \"scale\": {},\n      \"width\": {},\n      \"height\": {},\n      \"file\": \"{}\",\n      \"sha256\": \"{}\",\n      \"bytes\": {}\n    }}",
                case.name,
                scale,
                width,
                height,
                file,
                hash,
                bytes.len()
            ));
            count += 1;
            println!("{file} {width}x{height} sha256={hash}");
        }
    }

    let manifest = format!(
        "{{\n  \"version\": 1,\n  \"generatedBy\": \"cargo run -p motocross-render --bin render_golden\",\n  \"count\": {count},\n  \"goldens\": [\n{entries}\n  ]\n}}\n"
    );
    fs::write(root.join("manifest.json"), manifest).expect("write manifest");
    println!("wrote {count} goldens to {}", root.display());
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
