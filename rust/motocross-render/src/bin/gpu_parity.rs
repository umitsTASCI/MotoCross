//! Backend parity probe.
//!
//! Renders one CPU pixmap, presents it through a single wgpu backend offscreen,
//! reads the target back and compares every byte.
//!
//! Vulkan and GL must run in separate processes: creating one instance with
//! both backends crashes inside this host's AMD driver enumeration
//! (`0xc0000005`). The process exits explicitly so backend teardown cannot be
//! confused with a render failure.
//!
//! ```text
//! cargo run -p motocross-render --bin gpu_parity -- vulkan
//! cargo run -p motocross-render --bin gpu_parity -- gl
//! ```

use std::path::Path;

use motocross_render::gpu::render_offscreen;
use motocross_render::raster::render_draw_list;
use motocross_render::scene::Scene;
use motocross_render::text::TextEngine;
use sha2::{Digest, Sha256};

fn main() {
    let selector = std::env::args()
        .nth(1)
        .unwrap_or_else(|| "vulkan".to_owned());
    let backends = match selector.as_str() {
        "vulkan" => wgpu::Backends::VULKAN,
        "gl" => wgpu::Backends::GL,
        other => {
            eprintln!("unknown backend {other:?}; expected vulkan or gl");
            std::process::exit(2);
        }
    };

    let (width, height) = (480u32, 320u32);
    let scene = Scene::demo(width, height);
    let mut text = TextEngine::new();
    let cpu = render_draw_list(scene.draw_list(), width, height, &mut text)
        .expect("CPU reference pixmap");

    let gpu = match render_offscreen(backends, &cpu) {
        Ok(pixmap) => pixmap,
        Err(error) => {
            eprintln!("backend={selector} result=unavailable error={error}");
            std::process::exit(2);
        }
    };

    let mut max_diff = 0u8;
    let mut differing = 0usize;
    for (expected, actual) in cpu.data().iter().zip(gpu.data()) {
        let diff = expected.abs_diff(*actual);
        if diff != 0 {
            differing += 1;
        }
        max_diff = max_diff.max(diff);
    }

    if let Some(target) = std::env::args().nth(2) {
        let path = Path::new(&target);
        if let Some(parent) = path.parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        let _ = gpu.save_png(path);
    }

    println!(
        "backend={selector} size={}x{} cpu_sha256={} gpu_sha256={} max_abs_diff={} differing_bytes={}",
        cpu.width(),
        cpu.height(),
        sha256_hex(cpu.data()),
        sha256_hex(gpu.data()),
        max_diff,
        differing
    );
    std::process::exit(if max_diff == 0 { 0 } else { 1 });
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
