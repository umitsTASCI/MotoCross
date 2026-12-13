//! Renders one OEM cluster to PNG.
//!
//! ```text
//! cargo run -p motocross-gauges --bin render_cluster -- \
//!   --id bmw_s1000rr_k67 --submode race_bar \
//!   --out target/shots/bmw_race_bar_2400x1080.png
//! ```
//!
//! Each sub-mode is authored at its own measured reference resolution
//! (`race_bar` 2236x1170, `race_pro_1` 1340x720) and, for any other requested
//! size, resampled exactly once with a separable Lanczos-3 kernel. No cropping
//! happens anywhere in this path.

use std::path::PathBuf;
use std::process::ExitCode;

use motocross_gauges::clusters::bmw_s1000rr_k67::{race_bar, race_pro_1};
use motocross_render::draw_list::DrawList;
use motocross_render::text::TextEngine;
use motocross_render::{render_draw_list, resize_lanczos};
use sha2::{Digest, Sha256};

const DEFAULT_WIDTH: u32 = 2400;
const DEFAULT_HEIGHT: u32 = 1080;
const CLUSTER_ID: &str = "bmw_s1000rr_k67";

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
        submode: race_bar::SUBMODE.to_owned(),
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
            "--fixture" | "--telemetry" => {
                args.fixture = Some(PathBuf::from(iter.next().ok_or("--fixture needs a value")?))
            }
            "--out" => args.out = Some(PathBuf::from(iter.next().ok_or("--out needs a value")?)),
            "--help" | "-h" => {
                return Err(
                    "usage: render_cluster [--id ID] [--submode race_bar|race_pro_1] [--width N] [--height N] [--native] [--fixture PATH|--telemetry PATH] [--out PATH]"
                        .to_owned(),
                );
            }
            other => return Err(format!("unexpected argument {other:?}")),
        }
    }
    Ok(args)
}

fn fixtures_dir() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data")
        .join("fixtures")
}

fn default_fixture_path(submode: &str) -> PathBuf {
    fixtures_dir().join(format!("bmw_{submode}.json"))
}

fn default_output(args: &Args, width: u32, height: u32) -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("target")
        .join("shots")
        .join(format!("bmw_{}_{width}x{height}.png", args.submode))
}

struct Scene {
    list: DrawList,
    reference_width: u32,
    reference_height: u32,
}

fn load_scene(args: &Args) -> Result<Scene, String> {
    let fixture_path = args
        .fixture
        .clone()
        .unwrap_or_else(|| default_fixture_path(&args.submode));
    match args.submode.as_str() {
        race_bar::SUBMODE => {
            let fixture = race_bar::load_fixture(&fixture_path)?;
            Ok(Scene {
                list: race_bar::build_race_bar(&fixture.telemetry),
                reference_width: race_bar::REFERENCE_WIDTH,
                reference_height: race_bar::REFERENCE_HEIGHT,
            })
        }
        race_pro_1::SUBMODE => {
            let fixture = race_pro_1::load_fixture(&fixture_path)?;
            Ok(Scene {
                list: race_pro_1::build_race_pro_1(&fixture.telemetry),
                reference_width: race_pro_1::REFERENCE_WIDTH,
                reference_height: race_pro_1::REFERENCE_HEIGHT,
            })
        }
        other => Err(format!("unknown submode {other:?}")),
    }
}

fn output_size(args: &Args, scene: &Scene) -> (u32, u32) {
    if args.native {
        (scene.reference_width, scene.reference_height)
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
    let scene = load_scene(&args)?;

    let mut text = TextEngine::new();
    let native = render_draw_list(
        &scene.list,
        scene.reference_width,
        scene.reference_height,
        &mut text,
    )
    .ok_or("could not allocate the native render target")?;

    let (width, height) = output_size(&args, &scene);
    let pixmap = if (width, height) == (scene.reference_width, scene.reference_height) {
        native
    } else {
        resize_lanczos(&native, width, height).ok_or("could not allocate the resized target")?
    };

    let out = args
        .out
        .clone()
        .unwrap_or_else(|| default_output(&args, width, height));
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
        "id={} submode={} fixture={} native={}x{} size={}x{} primitives={} sha256={}",
        args.id,
        args.submode,
        args.fixture
            .clone()
            .unwrap_or_else(|| default_fixture_path(&args.submode))
            .display(),
        scene.reference_width,
        scene.reference_height,
        width,
        height,
        scene.list.len(),
        hex
    );
    println!("out={}", out.display());
    Ok(())
}
