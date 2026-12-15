//! Static-layer frame benchmark.
//!
//! Builds one 1000-primitive + 80-text static layer, then measures 600
//! compositor frames. The report is a desktop CPU measurement; device fps must
//! be measured on the target before any frame-rate claim is made.
//!
//! ```text
//! cargo run -p motocross-render --bin bench_120 -- --frames 600 --width 2400 --height 1080
//! ```

use std::time::Instant;

use motocross_render::cache::{Compositor, NeedleSpec, NeedleSprite, StaticLayer};
use motocross_render::color::Srgba8;
use motocross_render::draw_list::{
    Cap, DrawList, FontFamily, GradientStop, Rect, Stroke, TextStyle,
};
use motocross_render::text::TextEngine;

const PRIMITIVES: usize = 1000;
const TEXTS: usize = 80;

struct Config {
    width: u32,
    height: u32,
    frames: usize,
}

fn main() {
    let config = parse_args();
    let width = config.width;
    let height = config.height;
    let width_f = width as f32;
    let height_f = height as f32;

    let mut list = DrawList::with_capacity(PRIMITIVES + TEXTS + 4);
    list.rect(
        Rect::new(0.0, 0.0, width_f, height_f),
        Srgba8::rgb(8, 10, 14),
    );
    list.radial_gradient(
        (width_f * 0.5, height_f * 0.5),
        width_f.max(height_f) * 0.7,
        vec![
            GradientStop::new(0.0, Srgba8::rgb(30, 38, 48)),
            GradientStop::new(1.0, Srgba8::rgb(6, 8, 12)),
        ],
    );

    let palette = [
        Srgba8::rgb(226, 62, 58),
        Srgba8::rgb(74, 190, 235),
        Srgba8::rgb(245, 166, 35),
        Srgba8::rgb(72, 196, 128),
        Srgba8::rgb(200, 208, 218),
    ];
    let columns = 40usize;
    let rows = PRIMITIVES.div_ceil(columns);
    let cell_width = (width_f - 36.0) / columns as f32;
    let cell_height = (height_f - 120.0) / rows as f32;
    let primitive_width = (cell_width * 0.72).max(6.0);
    let primitive_height = (cell_height * 0.62).max(5.0);
    for index in 0..PRIMITIVES {
        let color = palette[index % palette.len()];
        let x = 18.0 + (index % columns) as f32 * cell_width;
        let y = 24.0 + (index / columns) as f32 * cell_height;
        match index % 4 {
            0 => {
                list.rect(Rect::new(x, y, primitive_width, primitive_height), color);
            }
            1 => {
                list.circle(
                    (x + primitive_width * 0.5, y + primitive_height * 0.5),
                    primitive_width.min(primitive_height) * 0.5,
                    Some(color),
                    None,
                    Srgba8::TRANSPARENT,
                );
            }
            2 => {
                list.line(
                    (x, y),
                    (x + primitive_width, y + primitive_height),
                    2.0,
                    color,
                    Cap::Round,
                );
            }
            _ => {
                list.rounded_rect(
                    Rect::new(x, y, primitive_width, primitive_height),
                    primitive_height * 0.25,
                    None,
                    Some(Stroke::new(2.0)),
                    color,
                );
            }
        }
    }

    let text_columns = 8usize;
    let text_width = (width_f - 48.0) / text_columns as f32;
    for index in 0..TEXTS {
        let column = index % text_columns;
        let row = index / text_columns;
        list.text(
            (24.0 + column as f32 * text_width, 44.0 + row as f32 * 44.0),
            text_width * 0.92,
            format!("RPM {}", 1_000 + index * 190),
            TextStyle::new(
                FontFamily::BarlowCondensed,
                23.0,
                if row % 3 == 0 {
                    Srgba8::rgb(226, 62, 58)
                } else {
                    Srgba8::rgb(212, 220, 230)
                },
            )
            .with_line_height(26.0),
        );
    }

    let mut text = TextEngine::new();
    let layer = StaticLayer::build(&list, width, height, &mut text).expect("static layer");
    let hash = layer.hash_hex();
    let pivot = (width_f * 0.5, height_f * 0.5);
    let needle = NeedleSprite::build(&NeedleSpec {
        pivot,
        length: width_f.min(height_f) * 0.30,
        base_half_width: width_f.min(height_f) * 0.012,
        tip_half_width: width_f.min(height_f) * 0.003,
        color: Srgba8::rgb(226, 62, 58),
        hub_radius: width_f.min(height_f) * 0.025,
        hub_color: Srgba8::rgb(26, 30, 36),
    })
    .expect("needle");
    let mut compositor = Compositor::new(layer, needle, pivot).expect("compositor");
    let (left, top, right, bottom) = compositor.max_bounds();

    for frame in 0..30 {
        compositor.render(frame as f32 * 7.0);
    }

    let mut samples = Vec::with_capacity(config.frames);
    for frame in 0..config.frames {
        let angle = (frame as f32 * 270.0 / config.frames as f32) % 360.0;
        let started = Instant::now();
        let pixmap = compositor.render(angle);
        let elapsed = started.elapsed();
        assert_eq!(pixmap.width(), width);
        samples.push(elapsed.as_secs_f64() * 1_000.0);
    }

    samples.sort_by(|a, b| a.partial_cmp(b).unwrap());
    let p50 = samples[samples.len() / 2];
    let p99 = samples[samples.len() * 99 / 100];
    let total: f64 = samples.iter().sum();
    println!(
        "frames={} primitives={PRIMITIVES} texts={TEXTS} size={width}x{height} static_sha256={hash}",
        config.frames
    );
    println!(
        "max_bounds={left},{top},{right},{bottom} max_dirty_bytes={}",
        (right - left + 1) * (bottom - top + 1) * 4
    );
    if let Some((lo, to, ro, bo)) = compositor.last_bounds() {
        println!(
            "last_bounds={lo},{to},{ro},{bo} last_dirty_bytes={}",
            (ro - lo + 1) * (bo - to + 1) * 4
        );
    }
    println!(
        "cpu_frame_ms p50={p50:.3} p99={p99:.3} mean={:.3} total={total:.1}",
        total / samples.len() as f64
    );
    println!("note=desktop CPU compositor only; device frame rate is not measured by this binary");
}

fn parse_args() -> Config {
    let mut config = Config {
        width: 1280,
        height: 720,
        frames: 600,
    };
    let args: Vec<String> = std::env::args().collect();
    let mut index = 1;
    while index < args.len() {
        let value = args
            .get(index + 1)
            .and_then(|value| value.parse::<u32>().ok());
        match args[index].as_str() {
            "--width" => {
                if let Some(value) = value {
                    config.width = value.max(64);
                }
                index += 2;
            }
            "--height" => {
                if let Some(value) = value {
                    config.height = value.max(64);
                }
                index += 2;
            }
            "--frames" => {
                if let Some(value) = value {
                    config.frames = value.max(1) as usize;
                }
                index += 2;
            }
            _ => index += 1,
        }
    }
    config
}
