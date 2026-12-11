//! End-to-end contract tests for the fidelity CLI.
//!
//! Every fixture is generated into a temporary directory; no OEM image or
//! render is committed.

use std::path::Path;
use std::process::{Command, Output};

use image::{ImageFormat, Rgb, RgbImage};
use serde_json::Value;
use tempfile::TempDir;

fn texture(width: u32, height: u32) -> RgbImage {
    RgbImage::from_fn(width, height, |x, y| {
        Rgb([
            ((x * 13 + y * 7) % 256) as u8,
            ((x * 5 + y * 11) % 256) as u8,
            ((x * 3 + y * 17) % 256) as u8,
        ])
    })
}

fn save(path: &Path, image: &RgbImage) {
    image.save_with_format(path, ImageFormat::Png).unwrap();
}

fn run_pair(reference: &Path, render: &Path, out: &Path, extra: &[&str]) -> Output {
    let mut command = Command::new(env!("CARGO_BIN_EXE_motocross-fidelity"));
    command
        .arg("--reference")
        .arg(reference)
        .arg("--render")
        .arg(render)
        .arg("--out")
        .arg(out);
    command.args(extra);
    command.output().unwrap()
}

fn read_result(out: &Path) -> Value {
    let text = std::fs::read_to_string(out.join("result.json")).unwrap();
    serde_json::from_str(&text).unwrap()
}

#[test]
fn identical_pair_is_a_pass() {
    let temp = TempDir::new().unwrap();
    let image = texture(64, 64);
    let reference = temp.path().join("reference.png");
    let render = temp.path().join("render.png");
    save(&reference, &image);
    save(&render, &image);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-box",
            "0,0,64,64",
        ],
    );
    assert_eq!(output.status.code(), Some(0), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "PASS");
    assert!(result["ssim"].as_f64().unwrap() > 0.999);
    assert!(result["deltae_mean"].as_f64().unwrap() < 0.01);
}

#[test]
fn two_pixel_shift_is_a_fail() {
    let temp = TempDir::new().unwrap();
    let reference = temp.path().join("reference.png");
    let render = temp.path().join("render.png");
    save(&reference, &texture(64, 64));
    let shifted = RgbImage::from_fn(64, 64, |x, y| {
        let source_x = (x + 2) % 64;
        let source_y = (y + 2) % 64;
        let base = texture(64, 64);
        *base.get_pixel(source_x, source_y)
    });
    save(&render, &shifted);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-box",
            "0,0,64,64",
        ],
    );
    assert_eq!(output.status.code(), Some(2), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "FAIL");
    assert!(result["ssim"].as_f64().unwrap() < 0.90);
}

#[test]
fn letterbox_pair_is_measured_not_rejected() {
    let temp = TempDir::new().unwrap();
    let reference = temp.path().join("reference.png");
    let render = temp.path().join("render.png");
    let mut image = RgbImage::from_pixel(64, 64, Rgb([0, 0, 0]));
    for y in 16..48 {
        for x in 16..48 {
            image.put_pixel(
                x,
                y,
                Rgb([
                    ((x * 13 + y * 7) % 256) as u8,
                    ((x * 5 + y * 11) % 256) as u8,
                    ((x * 3 + y * 17) % 256) as u8,
                ]),
            );
        }
    }
    save(&reference, &image);
    save(&render, &image);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-box",
            "0,0,64,64",
        ],
    );
    assert_eq!(output.status.code(), Some(0), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "PASS");
    let coverage = result["mask_coverage"].as_f64().unwrap();
    assert!(coverage > 0.05 && coverage < 1.0, "{coverage}");
}

#[test]
fn missing_reference_is_not_measured() {
    let temp = TempDir::new().unwrap();
    let reference = temp.path().join("missing.png");
    let render = temp.path().join("render.png");
    save(&render, &texture(64, 64));
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-box",
            "0,0,64,64",
        ],
    );
    assert_eq!(output.status.code(), Some(3), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "NOT MEASURED");
    assert!(result["reason"].as_str().unwrap().contains("not found"));
}

#[test]
fn missing_arguments_are_a_usage_error() {
    let output = Command::new(env!("CARGO_BIN_EXE_motocross-fidelity"))
        .output()
        .unwrap();
    assert_eq!(output.status.code(), Some(4), "{output:?}");
}

#[test]
fn quad_rectification_recovers_the_same_content() {
    let temp = TempDir::new().unwrap();
    let reference_image = texture(64, 64);
    let reference = temp.path().join("reference.png");
    save(&reference, &reference_image);

    let mut render_image = RgbImage::from_pixel(80, 80, Rgb([0, 0, 0]));
    for y in 0..64 {
        for x in 0..64 {
            render_image.put_pixel(x + 8, y + 8, *reference_image.get_pixel(x, y));
        }
    }
    let render = temp.path().join("render.png");
    save(&render, &render_image);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-quad",
            "0,0,63,0,63,63,0,63",
            "--render-quad",
            "8,8,71,8,71,71,8,71",
        ],
    );
    assert_eq!(output.status.code(), Some(0), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "PASS");
    assert_eq!(result["quad"]["warped_size"]["reference"][0], 63);
    assert_eq!(result["quad"]["warped_size"]["render"][1], 63);
}

#[test]
fn aspect_crop_records_the_trim() {
    let temp = TempDir::new().unwrap();
    let reference_image = texture(64, 64);
    let reference = temp.path().join("reference.png");
    save(&reference, &reference_image);

    let mut render_image = RgbImage::from_pixel(128, 64, Rgb([0, 0, 200]));
    for y in 0..64 {
        for x in 0..64 {
            render_image.put_pixel(x + 32, y, *reference_image.get_pixel(x, y));
        }
    }
    let render = temp.path().join("render.png");
    save(&render, &render_image);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-box",
            "0,0,128,64",
            "--aspect-fit",
            "crop",
        ],
    );
    assert_eq!(output.status.code(), Some(0), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "PASS");
    let trim = &result["aspect_trim"];
    assert_eq!(trim["axis"], "width");
    assert_eq!(trim["from"], 128);
    assert_eq!(trim["to"], 64);
    assert_eq!(trim["offset"], 32);
}

#[test]
fn uniform_crop_is_not_measured() {
    let temp = TempDir::new().unwrap();
    let reference = temp.path().join("reference.png");
    let render = temp.path().join("render.png");
    let flat = RgbImage::from_pixel(64, 64, Rgb([90, 90, 90]));
    save(&reference, &flat);
    save(&render, &flat);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-box",
            "0,0,64,64",
        ],
    );
    assert_eq!(output.status.code(), Some(3), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "NOT MEASURED");
    assert!(result["reason"].as_str().unwrap().contains("uniform"));
}

#[test]
fn render_ratio_resolves_to_pixels() {
    let temp = TempDir::new().unwrap();
    let reference_image = texture(64, 64);
    let reference = temp.path().join("reference.png");
    save(&reference, &reference_image);

    let mut render_image = RgbImage::from_pixel(128, 128, Rgb([0, 0, 0]));
    for y in 0..64 {
        for x in 0..64 {
            render_image.put_pixel(x + 32, y + 32, *reference_image.get_pixel(x, y));
        }
    }
    let render = temp.path().join("render.png");
    save(&render, &render_image);
    let out = temp.path().join("out");

    let output = run_pair(
        &reference,
        &render,
        &out,
        &[
            "--reference-dial-box",
            "0,0,64,64",
            "--render-dial-ratio",
            "0.25,0.25,0.75,0.75",
        ],
    );
    assert_eq!(output.status.code(), Some(0), "{output:?}");
    let result = read_result(&out);
    assert_eq!(result["verdict"], "PASS");
    assert_eq!(result["box"]["render_box_source"], "ratio");
    assert_eq!(result["box"]["render_px"][0], 32);
    assert_eq!(result["box"]["render_px"][2], 96);
}
