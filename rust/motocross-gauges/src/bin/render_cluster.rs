//! Renders one OEM cluster to PNG.
//!
//! ```text
//! cargo run -p motocross-gauges --bin render_cluster -- \
//!   --id bmw_s1000rr_k67 --submode race_bar \
//!   --out target/shots/bmw_race_bar_2400x1080.png
//! ```
//!
//! The scene is authored at the OEM reference resolution (2236x1170) and, for
//! any other requested size, resampled exactly once with a separable Lanczos-3
//! kernel. No cropping happens anywhere in this path.

use std::path::PathBuf;
use std::process::ExitCode;

use motocross_gauges::clusters::bmw_s1000rr_k67::race_bar::{
    build_race_bar, load_fixture, CLUSTER_ID, REFERENCE_HEIGHT, REFERENCE_WIDTH, SUBMODE,
};
use motocross_render::text::TextEngine;
use motocross_render::{render_draw_list, resize_lanczos};
use sha2::{Digest, Sha256};

const DEFAULT_WIDTH: u32 = 2400;
const DEFAULT_HEIGHT: u32 = 1080;

struct Args {
    id: String,
    submode: String,
    width: u32,
    height: u32,
    native: bool,
    fixture: Option<PathBuf>,
    out: Option<PathBuf>,
}

fn parse_args() -> Result<Args, String> {
    let mut args = Args {
        id: CLUSTER_ID.to_owned(),
        submode: SUBMODE.to_owned(),
        width: DEFAULT_WIDTH,
        height: DEFAULT_HEIGHT,
        native: false,
        fixture: None,
        out: None,
    };
    let mut iter = std::env::args().skip(1);
    while let Some(arg) = iter.next() {
        match arg.as_str() {
            "--id" => args.id = iter.next().ok_or("--id needs a value")?,
            "--submode" => args.submode = iter.next().ok_or("--submode needs a value")?,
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
                    .map_err(|_| "--height must be an integer")?
            }
            "--native" => args.native = true,
            "--fixture" => {
                args.fixture = Some(PathBuf::from(iter.next().ok_or("--fixture needs a value")?))
            }
            "--out" => args.out = Some(PathBuf::from(iter.next().ok_or("--out needs a value")?)),
            "--help" | "-h" => {
                return Err(
                    "usage: render_cluster [--id ID] [--submode NAME] [--width N] [--height N] [--native] [--fixture PATH] [--out PATH]"
                        .to_owned(),
                );
            }
            other => return Err(format!("unexpected argument {other:?}")),
        }
    }
    Ok(args)
}

fn default_fixture_path() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data")
        .join("fixtures")
        .join("bmw_race_bar.json")
}

fn default_output(args: &Args) -> PathBuf {
    let (width, height) = output_size(args);
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("target")
        .join("shots")
        .join(format!("bmw_race_bar_{width}x{height}.png"))
}

fn output_size(args: &Args) -> (u32, u32) {
    if args.native {
        (REFERENCE_WIDTH, REFERENCE_HEIGHT)
    } else {
        (args.width, args.height)
    }
}

fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(error) => {
            eprintln!("render_cluster: {error}");
            ExitCode::FAILURE
        }
    }
}

fn run() -> Result<(), String> {
    let args = parse_args()?;
    if args.id != CLUSTER_ID {
        return Err(format!("unknown cluster id {:?}", args.id));
    }
    if args.submode != SUBMODE {
        return Err(format!("unknown submode {:?}", args.submode));
    }

    let fixture_path = args.fixture.clone().unwrap_or_else(default_fixture_path);
    let fixture = load_fixture(&fixture_path)?;
    let list = build_race_bar(&fixture.telemetry);

    let mut text = TextEngine::new();
    let native = render_draw_list(&list, REFERENCE_WIDTH, REFERENCE_HEIGHT, &mut text)
        .ok_or("could not allocate the native render target")?;

    let (width, height) = output_size(&args);
    let pixmap = if (width, height) == (REFERENCE_WIDTH, REFERENCE_HEIGHT) {
        native
    } else {
        resize_lanczos(&native, width, height).ok_or("could not allocate the resized target")?
    };

    let out = args.out.clone().unwrap_or_else(|| default_output(&args));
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
        "id={} submode={} fixture={} size={}x{} primitives={} sha256={}",
        fixture.id,
        fixture.submode,
        fixture_path.display(),
        width,
        height,
        list.len(),
        hex
    );
    println!("out={}", out.display());
    Ok(())
}
