//! Renders one catalog entry through the parameterized TFT bar family
//! program to a 2400x1080 PNG (one Lanczos-3 resample, no crop).
//!
//! ```text
//! cargo run -p motocross-gauges --bin render_family -- \
//!   --id oem.ktm.390-duke-gen-2.2017-2023.ktm-390-duke-gen2 \
//!   --out target/shots/family_ktm.png
//! ```

use std::path::PathBuf;
use std::process::ExitCode;

use motocross_gauges::clusters::family_tft_bar::{build_bar, from_spec_json, BarTelemetry};
use motocross_render::text::TextEngine;
use motocross_render::{render_draw_list, resize_lanczos};
use serde_json::Value;
use sha2::{Digest, Sha256};

struct Args {
    id: String,
    width: u32,
    height: u32,
    measurements: Option<PathBuf>,
    out: Option<PathBuf>,
}

fn parse_args() -> Result<Args, String> {
    let mut args = Args {
        id: String::new(),
        width: 2400,
        height: 1080,
        measurements: None,
        out: None,
    };
    let mut iter = std::env::args().skip(1);
    while let Some(arg) = iter.next() {
        match arg.as_str() {
            "--id" => args.id = iter.next().ok_or("--id needs a value")?,
            "--width" => {
                args.width = iter
                    .next()
                    .ok_or("--width needs a value")?
                    .parse()
                    .map_err(|_| "--width must be an integer")?
            }
            "--height" => {
                args.height = iter
                    .next()
                    .ok_or("--height needs a value")?
                    .parse()
                    .map_err(|_| "--height needs a value")?
            }
            "--measurements" => {
                args.measurements = Some(PathBuf::from(
                    iter.next().ok_or("--measurements needs a value")?,
                ))
            }
            "--out" => args.out = Some(PathBuf::from(iter.next().ok_or("--out needs a value")?)),
            "--help" | "-h" => {
                return Err(
                    "usage: render_family --id ENTRY_ID [--width N] [--height N] \
                     [--measurements PATH] [--out PATH]"
                        .to_owned(),
                )
            }
            other => return Err(format!("unexpected argument {other:?}")),
        }
    }
    if args.id.is_empty() {
        return Err("--id is required".to_owned());
    }
    Ok(args)
}

fn run() -> Result<(), String> {
    let args = parse_args()?;
    let root = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../..");
    let catalog_text = std::fs::read_to_string(root.join("data/catalog/v7-catalog.json"))
        .map_err(|e| format!("read catalog: {e}"))?;
    let catalog: Value =
        serde_json::from_str(&catalog_text).map_err(|e| format!("parse catalog: {e}"))?;
    let entries = catalog
        .get("entries")
        .and_then(Value::as_array)
        .ok_or("catalog has no entries array")?;
    let entry = entries
        .iter()
        .find(|e| e.get("id").and_then(Value::as_str) == Some(args.id.as_str()))
        .ok_or_else(|| format!("unknown entry id {:?}", args.id))?;

    let measurements = match &args.measurements {
        Some(path) => {
            let text =
                std::fs::read_to_string(path).map_err(|e| format!("read measurements: {e}"))?;
            Some(
                serde_json::from_str::<Value>(&text)
                    .map_err(|e| format!("parse measurements: {e}"))?,
            )
        }
        None => None,
    };

    let params = from_spec_json(entry, measurements.as_ref());
    let list = build_bar(&params, &BarTelemetry::default());

    let mut text = TextEngine::new();
    let native = render_draw_list(
        &list,
        params.reference_width,
        params.reference_height,
        &mut text,
    )
    .ok_or("could not allocate the native render target")?;
    let pixmap = if (args.width, args.height) == (params.reference_width, params.reference_height) {
        native
    } else {
        resize_lanczos(&native, args.width, args.height)
            .ok_or("could not allocate the resized target")?
    };

    let out = args.out.clone().unwrap_or_else(|| {
        root.join("target/shots").join(format!(
            "family_{}_{}x{}.png",
            args.id.replace(['.', '/'], "_"),
            args.width,
            args.height
        ))
    });
    if let Some(parent) = out.parent() {
        std::fs::create_dir_all(parent)
            .map_err(|error| format!("create {}: {error}", parent.display()))?;
    }
    pixmap
        .save_png(&out)
        .map_err(|error| format!("write {}: {error}", out.display()))?;

    let mut hasher = Sha256::new();
    hasher.update(pixmap.data());
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(digest.len() * 2);
    for byte in digest {
        use std::fmt::Write as _;
        let _ = write!(hex, "{byte:02x}");
    }
    println!(
        "id={} kind={:?} native={}x{} size={}x{} primitives={} sha256={}",
        args.id,
        params.kind,
        params.reference_width,
        params.reference_height,
        args.width,
        args.height,
        list.len(),
        hex
    );
    println!("out={}", out.display());
    Ok(())
}

fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(error) => {
            eprintln!("render_family: {error}");
            ExitCode::FAILURE
        }
    }
}
