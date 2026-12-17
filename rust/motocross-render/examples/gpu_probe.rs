//! Diagnostic probe: which wgpu backend can be instantiated headlessly on this
//! host? Exits without running GPU teardown so a backend crash is visible in
//! the exit code instead of being attributed to normal process cleanup.

fn main() {
    let selector = std::env::args()
        .nth(1)
        .unwrap_or_else(|| "vulkan".to_owned());
    let backends = match selector.as_str() {
        "gl" => wgpu::Backends::GL,
        "both" => wgpu::Backends::VULKAN | wgpu::Backends::GL,
        _ => wgpu::Backends::VULKAN,
    };
    eprintln!("probe backend={backends:?}");
    match motocross_render::gpu::HeadlessDevice::new(backends) {
        Ok(device) => {
            eprintln!("adapter={:?}", device.adapter.get_info());
        }
        Err(error) => eprintln!("error={error}"),
    }
    std::process::exit(0);
}
