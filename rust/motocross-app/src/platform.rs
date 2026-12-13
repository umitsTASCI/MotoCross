//! Android lifecycle and the gauge frame.
//!
//! `android.app.NativeActivity` owns the window and calls the exported
//! `android_main` symbol from the Rust `cdylib`. The loop below follows
//! `android-activity`'s event contract:
//!
//! - a `NativeWindow` exists only between `InitWindow` and `TerminateWindow`;
//! - `poll_events` must be called regularly for the lifetime of the activity;
//! - the `wgpu::Surface` is dropped before the `NativeWindow` it came from.
//!
//! The BMW RACE bar is rasterised once into a reference-space pixmap, resampled
//! to the surface with Lanczos on init and on resize, and then presented every
//! frame from that texture. Only the texture upload depends on the surface
//! size; the scene itself is built exactly once.

use std::ffi::c_void;
use std::time::{Duration, Instant};

use android_activity::{AndroidApp, MainEvent, PollEvent};
use log::{error, info, warn};
use raw_window_handle::{
    AndroidDisplayHandle, AndroidNdkWindowHandle, DisplayHandle, HasDisplayHandle,
    RawDisplayHandle, RawWindowHandle,
};

use motocross_gauges::clusters::bmw_s1000rr_k67::race_bar::{
    build_race_bar, RaceBarTelemetry, REFERENCE_HEIGHT, REFERENCE_WIDTH,
};
use motocross_render::{render_draw_list, resize_lanczos, Presenter, TextEngine};
use tiny_skia::Pixmap;

/// Android has no display-server connection object. The empty display handle
/// is valid for the platform and borrows nothing, so the `'static` lifetime
/// used by wgpu is sound.
#[derive(Debug)]
struct AndroidDisplay;

impl HasDisplayHandle for AndroidDisplay {
    fn display_handle(&self) -> Result<DisplayHandle<'_>, raw_window_handle::HandleError> {
        // SAFETY: `AndroidDisplayHandle` is an empty value; the returned
        // handle borrows no data from `self`.
        Ok(unsafe {
            DisplayHandle::borrow_raw(RawDisplayHandle::Android(AndroidDisplayHandle::new()))
        })
    }
}

const CLEAR_COLOR: wgpu::Color = wgpu::Color {
    r: 0.015,
    g: 0.020,
    b: 0.028,
    a: 1.0,
};

/// Reference-space render of the RACE bar plus its surface-sized copy.
///
/// `reference` is the 2236x1170 native raster and never changes while the
/// activity lives; `presenter` owns the texture that the GPU draws.
struct GaugeFrame {
    reference: Pixmap,
    presenter: Presenter,
}

impl GaugeFrame {
    fn new(device: &wgpu::Device, format: wgpu::TextureFormat) -> Option<Self> {
        let list = build_race_bar(&RaceBarTelemetry::default());
        let mut text = TextEngine::new();
        let started = Instant::now();
        let reference = render_draw_list(&list, REFERENCE_WIDTH, REFERENCE_HEIGHT, &mut text)?;
        info!(
            "static RACE bar rasterised: {}x{} primitives={} in {:?}",
            reference.width(),
            reference.height(),
            list.len(),
            started.elapsed()
        );
        Some(Self {
            reference,
            presenter: Presenter::new(device, format),
        })
    }

    /// Resamples the reference frame to the surface and uploads it.
    fn fit(&mut self, device: &wgpu::Device, queue: &wgpu::Queue, width: u32, height: u32) {
        let started = Instant::now();
        let Some(scaled) = resize_lanczos(&self.reference, width, height) else {
            error!("could not resample the gauge frame to {width}x{height}");
            return;
        };
        let mut sum_rgb = 0u64;
        let mut lit = 0u64;
        for pixel in scaled.data().chunks_exact(4) {
            let rgb = u64::from(pixel[0]) + u64::from(pixel[1]) + u64::from(pixel[2]);
            sum_rgb += rgb;
            lit += u64::from(rgb > 0);
        }
        let pixels = u64::from(width) * u64::from(height);
        self.presenter.upload(device, queue, &scaled);
        info!(
            "gauge frame fitted to {width}x{height} in {:?} mean_rgb={:.2} lit={lit}/{pixels}",
            started.elapsed(),
            if pixels == 0 {
                0.0
            } else {
                sum_rgb as f64 / (pixels as f64 * 3.0)
            }
        );
    }
}

struct Renderer {
    // Declaration order is intentional: the surface is dropped before the
    // window whose raw handle it holds.
    surface: Option<wgpu::Surface<'static>>,
    window: Option<android_activity::ndk::native_window::NativeWindow>,
    _instance: wgpu::Instance,
    _adapter: wgpu::Adapter,
    device: wgpu::Device,
    queue: wgpu::Queue,
    config: wgpu::SurfaceConfiguration,
    gauge: Option<GaugeFrame>,
    first_frame: bool,
}

impl Renderer {
    fn new(app: &AndroidApp) -> Option<Self> {
        let window = app.native_window()?;
        let width = u32::try_from(window.width()).ok().filter(|w| *w > 0)?;
        let height = u32::try_from(window.height()).ok().filter(|h| *h > 0)?;

        // GLES is the first proven backend on the emulator's SwiftShader
        // stack; Vulkan remains compiled in for devices and later selection.
        let mut instance_desc =
            wgpu::InstanceDescriptor::new_with_display_handle(Box::new(AndroidDisplay));
        instance_desc.backends = wgpu::Backends::GL;
        let instance = wgpu::Instance::new(instance_desc);

        let raw_window =
            RawWindowHandle::AndroidNdk(AndroidNdkWindowHandle::new(window.ptr().cast::<c_void>()));
        let target = wgpu::SurfaceTargetUnsafe::RawHandle {
            raw_display_handle: None,
            raw_window_handle: raw_window,
        };

        // SAFETY: `window` is moved into `Renderer` below and is only
        // released after `surface` has been taken and dropped. The raw
        // handle remains valid for that whole interval.
        let surface = match unsafe { instance.create_surface_unsafe(target) } {
            Ok(surface) => surface,
            Err(err) => {
                error!("create_surface_unsafe failed: {err}");
                return None;
            }
        };

        let adapter =
            match pollster::block_on(instance.request_adapter(&wgpu::RequestAdapterOptions {
                power_preference: wgpu::PowerPreference::default(),
                force_fallback_adapter: false,
                compatible_surface: Some(&surface),
                apply_limit_buckets: false,
            })) {
                Ok(adapter) => adapter,
                Err(err) => {
                    error!("request_adapter failed: {err}");
                    return None;
                }
            };
        info!("adapter: {:?}", adapter.get_info());

        let (device, queue) =
            match pollster::block_on(adapter.request_device(&wgpu::DeviceDescriptor {
                label: Some("motocross-v7"),
                required_features: wgpu::Features::empty(),
                required_limits: adapter.limits(),
                experimental_features: wgpu::ExperimentalFeatures::disabled(),
                memory_hints: wgpu::MemoryHints::Performance,
                trace: wgpu::Trace::Off,
            })) {
                Ok(pair) => pair,
                Err(err) => {
                    error!("request_device failed: {err}");
                    return None;
                }
            };

        let caps = surface.get_capabilities(&adapter);
        let format = [
            wgpu::TextureFormat::Bgra8Unorm,
            wgpu::TextureFormat::Rgba8Unorm,
            wgpu::TextureFormat::Bgra8UnormSrgb,
            wgpu::TextureFormat::Rgba8UnormSrgb,
        ]
        .into_iter()
        .find(|format| caps.formats.contains(format))
        .or_else(|| caps.formats.first().copied())?;

        let config = wgpu::SurfaceConfiguration {
            usage: wgpu::TextureUsages::RENDER_ATTACHMENT,
            format,
            width,
            height,
            present_mode: wgpu::PresentMode::Fifo,
            desired_maximum_frame_latency: 2,
            alpha_mode: wgpu::CompositeAlphaMode::Auto,
            view_formats: vec![],
            color_space: wgpu::SurfaceColorSpace::Auto,
        };
        surface.configure(&device, &config);
        info!(
            "surface configured: {}x{} {:?} present_modes={:?}",
            width, height, format, caps.present_modes
        );

        let mut gauge = GaugeFrame::new(&device, format);
        if let Some(gauge) = gauge.as_mut() {
            gauge.fit(&device, &queue, width, height);
        } else {
            warn!("gauge frame unavailable; presenting the clear colour");
        }

        Some(Self {
            surface: Some(surface),
            window: Some(window),
            _instance: instance,
            _adapter: adapter,
            device,
            queue,
            config,
            gauge,
            first_frame: true,
        })
    }

    fn resize(&mut self, app: &AndroidApp) {
        let Some(window) = app.native_window() else {
            return;
        };
        let width = u32::try_from(window.width()).ok().filter(|w| *w > 0);
        let height = u32::try_from(window.height()).ok().filter(|h| *h > 0);
        let (Some(width), Some(height)) = (width, height) else {
            return;
        };
        if width == self.config.width && height == self.config.height {
            return;
        }
        self.config.width = width;
        self.config.height = height;
        if let Some(surface) = self.surface.as_ref() {
            surface.configure(&self.device, &self.config);
            info!("surface resized: {}x{}", width, height);
        }
        if let Some(gauge) = self.gauge.as_mut() {
            gauge.fit(&self.device, &self.queue, width, height);
        }
    }

    fn render(&mut self) {
        let Some(surface) = self.surface.as_ref() else {
            return;
        };
        let (frame, reconfiguring) = match surface.get_current_texture() {
            wgpu::CurrentSurfaceTexture::Success(frame) => (frame, false),
            wgpu::CurrentSurfaceTexture::Suboptimal(frame) => {
                warn!("suboptimal surface; reconfiguring after present");
                (frame, true)
            }
            wgpu::CurrentSurfaceTexture::Lost | wgpu::CurrentSurfaceTexture::Outdated => {
                surface.configure(&self.device, &self.config);
                return;
            }
            wgpu::CurrentSurfaceTexture::Timeout => {
                warn!("surface timeout");
                return;
            }
            wgpu::CurrentSurfaceTexture::Occluded => {
                return;
            }
            wgpu::CurrentSurfaceTexture::Validation => {
                error!("surface validation error");
                return;
            }
        };

        let view = frame
            .texture
            .create_view(&wgpu::TextureViewDescriptor::default());
        let mut encoder = self
            .device
            .create_command_encoder(&wgpu::CommandEncoderDescriptor {
                label: Some("motocross-frame"),
            });
        if let Some(gauge) = self.gauge.as_ref() {
            gauge.presenter.render(&mut encoder, &view);
        } else {
            let _pass = encoder.begin_render_pass(&wgpu::RenderPassDescriptor {
                label: Some("motocross-clear-pass"),
                color_attachments: &[Some(wgpu::RenderPassColorAttachment {
                    view: &view,
                    resolve_target: None,
                    ops: wgpu::Operations {
                        load: wgpu::LoadOp::Clear(CLEAR_COLOR),
                        store: wgpu::StoreOp::Store,
                    },
                    depth_slice: None,
                })],
                depth_stencil_attachment: None,
                timestamp_writes: None,
                occlusion_query_set: None,
                multiview_mask: None,
            });
        }
        self.queue.submit(Some(encoder.finish()));
        self.queue.present(frame);

        if reconfiguring {
            surface.configure(&self.device, &self.config);
        }

        if self.first_frame {
            info!(
                "first frame presented: {}",
                if self.gauge.is_some() {
                    "BMW RACE bar"
                } else {
                    "clear colour"
                }
            );
            self.first_frame = false;
        }
    }

    fn terminate(&mut self) {
        // The surface borrows the ANativeWindow through a raw handle. Drop it
        // first, then release the window reference.
        self.surface.take();
        self.window.take();
    }
}

impl Drop for Renderer {
    fn drop(&mut self) {
        self.terminate();
    }
}

/// Exported entry point called by `android.app.NativeActivity`.
#[no_mangle]
pub fn android_main(app: AndroidApp) {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Info)
            .with_tag("motocross"),
    );
    info!(
        "android_main: MotoCross v7 NativeActivity (render {})",
        motocross_render::CRATE_VERSION
    );

    let mut renderer: Option<Renderer> = None;
    let mut running = true;

    while running {
        app.poll_events(Some(Duration::from_millis(16)), |event| match event {
            PollEvent::Main(MainEvent::InitWindow { .. }) => {
                info!("InitWindow");
                renderer = Renderer::new(&app);
            }
            PollEvent::Main(MainEvent::TerminateWindow { .. }) => {
                info!("TerminateWindow");
                renderer = None;
            }
            PollEvent::Main(MainEvent::WindowResized { .. }) => {
                if let Some(renderer) = renderer.as_mut() {
                    renderer.resize(&app);
                }
            }
            PollEvent::Main(MainEvent::RedrawNeeded { .. }) => {
                if let Some(renderer) = renderer.as_mut() {
                    renderer.render();
                }
            }
            PollEvent::Main(MainEvent::ConfigChanged { .. }) => {
                if let Some(renderer) = renderer.as_mut() {
                    renderer.resize(&app);
                    renderer.render();
                }
            }
            PollEvent::Main(MainEvent::Destroy) => {
                info!("Destroy");
                running = false;
            }
            _ => {}
        });
    }

    info!("android_main exit");
}
