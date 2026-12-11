//! Opt-in GPU parity: the presenter must read back exactly the CPU pixmap.
//!
//! Disabled by default because creating a wgpu instance is not part of the
//! deterministic contract and some hosts have no usable adapter. Enable it:
//!
//! ```text
//! MOTOCROSS_GPU_TESTS=1 cargo test -p motocross-render --test gpu_parity -- --nocapture
//! ```
//!
//! Vulkan and GL must not share one process on the Windows host used to build
//! v7: an instance containing both backends crashes in the AMD driver during
//! adapter enumeration. The GL path is measured by the `gpu_parity` binary in
//! its own process.

use motocross_render::gpu::render_offscreen;
use motocross_render::raster::render_draw_list;
use motocross_render::scene::Scene;
use motocross_render::text::TextEngine;

#[test]
fn vulkan_readback_is_byte_identical_to_the_cpu_pixmap() {
    if std::env::var("MOTOCROSS_GPU_TESTS").as_deref() != Ok("1") {
        eprintln!("skipped: set MOTOCROSS_GPU_TESTS=1 to exercise the GPU backend");
        return;
    }

    let scene = Scene::demo(480, 320);
    let mut text = TextEngine::new();
    let cpu = render_draw_list(scene.draw_list(), 480, 320, &mut text).expect("cpu render");
    let gpu = match render_offscreen(wgpu::Backends::VULKAN, &cpu) {
        Ok(pixmap) => pixmap,
        Err(error) => {
            eprintln!("skipped: no usable Vulkan adapter: {error}");
            return;
        }
    };
    assert_eq!(cpu.width(), gpu.width());
    assert_eq!(cpu.height(), gpu.height());
    assert_eq!(
        cpu.data(),
        gpu.data(),
        "GPU readback differs from the CPU pixmap"
    );
}
