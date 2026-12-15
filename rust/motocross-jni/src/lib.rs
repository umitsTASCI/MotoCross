//! MotoCross v7 Kotlin/JNI bridge.
//!
//! The Compose shell owns the `SurfaceView`; this crate owns everything
//! behind it. Kotlin forwards the three surface callbacks and Rust drives
//! the wgpu presenter from a worker-free, call-synchronous state machine:
//! `nativeSurfaceCreated` builds the device and the static BMW RACE bar
//! frame, `nativeSurfaceChanged` (re)configures + fits + presents, and
//! `nativeSurfaceDestroyed` tears the surface down before releasing the
//! `ANativeWindow` it was created from.
//!
//! The pixel source is the deterministic CPU rasteriser from
//! `motocross-render` (T01.2 decision: tiny-skia stays behind the golden
//! rasteriser until the M1 GPU-scene gate). This crate only moves those
//! pixels onto the screen.

// This crate is the only place in the workspace where the NDK window handle
// and the wgpu raw-surface target meet, so the two lints that keep those
// boundaries auditable are enforced here crate-wide instead of per review.
#![deny(unsafe_op_in_unsafe_fn)]
#![deny(clippy::undocumented_unsafe_blocks)]

#[cfg(target_os = "android")]
use std::ffi::c_void;
#[cfg(target_os = "android")]
use std::sync::Mutex;
#[cfg(target_os = "android")]
use std::time::Instant;

use jni::objects::JObject;
use jni::sys::jstring;
use jni::JNIEnv;
#[cfg(target_os = "android")]
use log::{error, info, warn};

#[cfg(target_os = "android")]
use motocross_render::{render_draw_list, resize_lanczos, Presenter, TextEngine};
#[cfg(target_os = "android")]
use tiny_skia::Pixmap;

#[cfg(target_os = "android")]
use motocross_gauges::clusters::bmw_s1000rr_k67::race_bar::{
    build_race_bar, RaceBarTelemetry, REFERENCE_HEIGHT, REFERENCE_WIDTH,
};

/// Bridge build identifier reported to the Kotlin health check.
pub const BRIDGE_VERSION: &str = env!("CARGO_PKG_VERSION");

#[cfg(target_os = "android")]
mod platform {
    use super::*;
    use log::{error, info};
    use raw_window_handle::{
        AndroidDisplayHandle, AndroidNdkWindowHandle, DisplayHandle, HandleError,
        HasDisplayHandle, RawWindowHandle,
    };
    use std::ffi::c_void;
    use std::ptr::NonNull;

    // ANativeWindow is opaque; the NDK owns its layout. We only ever pass
    // the pointer back to the three functions below.
    type ANativeWindow = c_void;

    extern "C" {
        fn ANativeWindow_fromSurface(
            env: *mut c_void,
            surface: *mut c_void,
        ) -> *mut ANativeWindow;
        fn ANativeWindow_release(window: *mut ANativeWindow);
        fn ANativeWindow_getWidth(window: *mut ANativeWindow) -> i32;
        fn ANativeWindow_getHeight(window: *mut ANativeWindow) -> i32;
    }

    /// Empty Android display handle required by
    /// `InstanceDescriptor::new_with_display_handle`; it borrows nothing.
    #[derive(Debug)]
    struct AndroidDisplay;

    impl HasDisplayHandle for AndroidDisplay {
        fn display_handle(&self) -> Result<DisplayHandle<'_>, HandleError> {
            // SAFETY: `AndroidDisplayHandle` is an empty value; the
            // returned handle borrows no data from `self`.
            Ok(unsafe {
                DisplayHandle::borrow_raw(raw_window_handle::RawDisplayHandle::Android(
                    AndroidDisplayHandle::new(),
                ))
            })
        }
    }

    /// Owning `ANativeWindow` reference (`ANativeWindow_fromSurface` hands
    /// out a new reference; `release` balances it).
    pub struct WindowHandle(pub *mut ANativeWindow);

    // SAFETY: the handle is only dereferenced by the NDK calls in this
    // module while the owning `Renderer` sits behind the bridge `Mutex`;
    // surface callbacks are serialized by Android, and the Mutex serializes
    // every access from Rust. The raw pointer never escapes.
    unsafe impl Send for WindowHandle {}

    impl WindowHandle {
        /// SAFETY: `ptr` must be a live `ANativeWindow` reference owned by
        /// the caller transfer contract of `ANativeWindow_fromSurface`.
        pub unsafe fn from_owned(ptr: *mut ANativeWindow) -> Option<Self> {
            NonNull::new(ptr).map(|ptr| Self(ptr.as_ptr()))
        }

        pub fn size(&self) -> (u32, u32) {
            // SAFETY: `self.0` stays valid until `WindowHandle::drop`.
            let width = unsafe { ANativeWindow_getWidth(self.0) };
            // SAFETY: same live `self.0`, still owned by this handle.
            let height = unsafe { ANativeWindow_getHeight(self.0) };
            let width = u32::try_from(width).ok().filter(|w| *w > 0);
            let height = u32::try_from(height).ok().filter(|h| *h > 0);
            match (width, height) {
                (Some(w), Some(h)) => (w, h),
                _ => (0, 0),
            }
        }
    }

    impl Drop for WindowHandle {
        fn drop(&mut self) {
            // SAFETY: balanced with the fromSurface reference above; the
            // wgpu surface built on this window is dropped before us
            // (field order in `Renderer`).
            unsafe { ANativeWindow_release(self.0) };
        }
    }

    impl WindowHandle {
        pub fn ptr(&self) -> *mut c_void {
            self.0
        }
    }

    /// Acquires the `ANativeWindow` behind an `android.view.Surface`.
    ///
    /// SAFETY: `env`/`surface` are the live JNI arguments of the calling
    /// exported function; the returned reference is owned by the caller.
    pub unsafe fn window_from_surface(env: *mut c_void, surface: *mut c_void) -> Option<WindowHandle> {
        // SAFETY: `env`/`surface` are the live JNI arguments of the calling
        // exported function, as required by `ANativeWindow_fromSurface`; the
        // returned reference is already an owned acquire, handed to
        // `from_owned` which takes that ownership.
        let ptr = unsafe { ANativeWindow_fromSurface(env, surface) };
        // SAFETY: forwarded straight into the owning wrapper contract.
        unsafe { WindowHandle::from_owned(ptr) }
    }

    /// Static BMW RACE bar frame: rasterised once in reference space,
    /// resampled to the surface on every fit.
    pub struct GaugeFrame {
        reference: Pixmap,
        presenter: Presenter,
    }

    impl GaugeFrame {
        fn new(device: &wgpu::Device, format: wgpu::TextureFormat) -> Option<Self> {
            let list = build_race_bar(&RaceBarTelemetry::default());
            let text_started = Instant::now();
            let mut text = TextEngine::new();
            info!("text engine ready in {:?}", text_started.elapsed());
            let started = Instant::now();
            let reference = render_draw_list(&list, REFERENCE_WIDTH, REFERENCE_HEIGHT, &mut text)?;
            info!("raster pass in {:?}", started.elapsed());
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
            let Some(scaled) = resize_lanczos(&self.reference, width, height) else {
                error!("could not resample the gauge frame to {width}x{height}");
                return;
            };
            self.presenter.upload(device, queue, &scaled);
        }
    }

    /// wgpu state bound to one `ANativeWindow`.
    ///
    /// Declaration order is intentional: the surface is dropped before the
    /// window whose raw handle it holds.
    pub struct Renderer {
        surface: Option<wgpu::Surface<'static>>,
        // Held only for its Drop (release) and drop-order after `surface`.
        #[allow(dead_code)]
        window: Option<WindowHandle>,
        _instance: wgpu::Instance,
        _adapter: wgpu::Adapter,
        device: wgpu::Device,
        queue: wgpu::Queue,
        config: wgpu::SurfaceConfiguration,
        gauge: Option<GaugeFrame>,
    }

    impl Renderer {
        pub fn new(window: WindowHandle, backends: wgpu::Backends) -> Option<Self> {
            let (width, height) = window.size();
            if width == 0 || height == 0 {
                error!("ANativeWindow has no size yet: {width}x{height}");
                return None;
            }

            let mut instance_desc =
                wgpu::InstanceDescriptor::new_with_display_handle(Box::new(AndroidDisplay));
            instance_desc.backends = backends;
            let instance = wgpu::Instance::new(instance_desc);

            let raw_window = RawWindowHandle::AndroidNdk(AndroidNdkWindowHandle::new(
                NonNull::new(window.ptr()).expect("window pointer is non-null"),
            ));
            let target = wgpu::SurfaceTargetUnsafe::RawHandle {
                raw_display_handle: None,
                raw_window_handle: raw_window,
            };

            // SAFETY: `window` moves into `Renderer` below and is only
            // released after `surface` has been taken and dropped. The raw
            // handle remains valid for that whole interval.
            let surface = match unsafe { instance.create_surface_unsafe(target) } {
                Ok(surface) => surface,
                Err(err) => {
                    error!("create_surface_unsafe failed: {err}");
                    return None;
                }
            };

            let adapter = match pollster::block_on(instance.request_adapter(
                &wgpu::RequestAdapterOptions {
                    power_preference: wgpu::PowerPreference::default(),
                    force_fallback_adapter: false,
                    compatible_surface: Some(&surface),
                    apply_limit_buckets: false,
                },
            )) {
                Ok(adapter) => adapter,
                Err(err) => {
                    error!("request_adapter failed: {err}");
                    return None;
                }
            };
            info!("adapter: {:?}", adapter.get_info());

            let (device, queue) =
                match pollster::block_on(adapter.request_device(&wgpu::DeviceDescriptor {
                    label: Some("motocross-v7-hybrid"),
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
                wgpu::TextureFormat::Bgra8UnormSrgb,
                wgpu::TextureFormat::Rgba8UnormSrgb,
                wgpu::TextureFormat::Bgra8Unorm,
                wgpu::TextureFormat::Rgba8Unorm,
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
            })
        }

        pub fn resize(&mut self, width: u32, height: u32) {
            if width == 0 || height == 0 {
                return;
            }
            if width == self.config.width && height == self.config.height {
                self.present();
                return;
            }
            self.config.width = width;
            self.config.height = height;
            if let Some(surface) = self.surface.as_ref() {
                surface.configure(&self.device, &self.config);
                info!("surface resized: {width}x{height}");
            }
            if let Some(gauge) = self.gauge.as_mut() {
                gauge.fit(&self.device, &self.queue, width, height);
            }
            self.present();
        }

        pub fn present(&mut self) {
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
                wgpu::CurrentSurfaceTexture::Timeout
                | wgpu::CurrentSurfaceTexture::Occluded
                | wgpu::CurrentSurfaceTexture::Validation => {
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
                            load: wgpu::LoadOp::Clear(wgpu::Color::BLACK),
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
                if let Some(surface) = self.surface.as_ref() {
                    surface.configure(&self.device, &self.config);
                }
            }
        }
    }
}

/// Messages from the UI thread (JNI callbacks) to the surface worker.
/// Device creation and the one-time raster run on the worker so a
/// `surfaceCreated` callback never blocks the UI thread for seconds.
#[cfg(target_os = "android")]
enum SurfaceMsg {
    Resize(u32, u32),
    Destroy,
}

#[cfg(target_os = "android")]
static SURFACE_TX: Mutex<Option<std::sync::mpsc::Sender<SurfaceMsg>>> = Mutex::new(None);

/// Spawns the surface worker. Two window references are acquired up front:
/// a failed `Renderer::new` consumes (and releases) its window, so the
/// Vulkan fallback needs a second, untouched reference. On the GL-success
/// path the fallback reference is simply dropped (released) unused.
#[cfg(target_os = "android")]
fn spawn_surface_thread(first: platform::WindowHandle, second: platform::WindowHandle) {
    let (tx, rx) = std::sync::mpsc::channel::<SurfaceMsg>();
    if let Ok(mut slot) = SURFACE_TX.lock() {
        *slot = Some(tx);
    }
    let spawned = std::thread::Builder::new()
        .name("motocross-surface".to_string())
        .spawn(move || {
            let started = Instant::now();
            // GLES is the first proven backend on the emulator's
            // SwiftShader stack; Vulkan remains the device fallback.
            let mut renderer = platform::Renderer::new(first, wgpu::Backends::GL).or_else(|| {
                warn!("GLES renderer unavailable; retrying with Vulkan");
                platform::Renderer::new(second, wgpu::Backends::VULKAN)
            });
            match renderer.as_mut() {
                Some(renderer) => {
                    renderer.present();
                    info!(
                        "first frame presented in {:?} (surface worker)",
                        started.elapsed()
                    );
                }
                None => error!("renderer creation failed; surface left blank"),
            }
            for message in rx {
                match message {
                    SurfaceMsg::Resize(width, height) => {
                        if let Some(renderer) = renderer.as_mut() {
                            renderer.resize(width, height);
                        }
                    }
                    SurfaceMsg::Destroy => break,
                }
            }
            // Dropping the renderer drops the wgpu surface before the
            // ANativeWindow (field order), then releases the window.
            drop(renderer);
            info!("surface worker exiting");
        });
    if let Err(error) = spawned {
        error!("failed to spawn surface worker: {error}");
        if let Ok(mut slot) = SURFACE_TX.lock() {
            *slot = None;
        }
    }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn JNI_OnLoad(
    _vm: *mut jni::sys::JavaVM,
    _reserved: *mut std::ffi::c_void,
) -> jni::sys::jint {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Info)
            .with_tag("motocross-jni"),
    );
    info!("motocross_jni loaded (bridge {BRIDGE_VERSION})");
    jni::sys::JNI_VERSION_1_6
}

/// FFI sağlık testi: Kotlin tarafı bu dönüşü log'a yazar; uygulama açılışı
/// bu çağrıdan önce/sonra kilitlenmemelidir.
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeHealthCheck(
    env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jstring {
    let message = format!("motocross_jni {BRIDGE_VERSION} ok");
    match env.new_string(message) {
        Ok(string) => string.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeSurfaceCreated(
    env: JNIEnv<'_>,
    _this: JObject<'_>,
    surface: JObject<'_>,
) {
    // SAFETY: env/surface are the live JNI arguments of this call; the
    // returned ANativeWindow is a new owned reference that the worker thread
    // releases after its wgpu surface is gone.
    let first = unsafe {
        platform::window_from_surface(env.get_raw() as *mut c_void, surface.as_raw() as *mut c_void)
    };
    // SAFETY: same live env/surface; the second reference is acquired
    // independently and owned the same way as `first`.
    let second = unsafe {
        platform::window_from_surface(env.get_raw() as *mut c_void, surface.as_raw() as *mut c_void)
    };
    match (first, second) {
        (Some(first), Some(second)) => spawn_surface_thread(first, second),
        _ => error!("ANativeWindow_fromSurface returned null"),
    }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeSurfaceChanged(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
    width: jni::sys::jint,
    height: jni::sys::jint,
) {
    let Ok(width) = u32::try_from(width) else {
        return;
    };
    let Ok(height) = u32::try_from(height) else {
        return;
    };
    if let Ok(slot) = SURFACE_TX.lock() {
        if let Some(tx) = slot.as_ref() {
            let _ = tx.send(SurfaceMsg::Resize(width, height));
        }
    }
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeSurfaceDestroyed(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
) {
    let sender = SURFACE_TX.lock().ok().and_then(|mut slot| slot.take());
    match sender {
        Some(tx) => {
            let _ = tx.send(SurfaceMsg::Destroy);
            info!("surface destroyed; worker notified");
        }
        None => warn!("surface destroyed without a worker"),
    }
}

#[cfg(not(target_os = "android"))]
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeSurfaceCreated(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
    _surface: JObject<'_>,
) {
}

#[cfg(not(target_os = "android"))]
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeSurfaceChanged(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
    _width: jni::sys::jint,
    _height: jni::sys::jint,
) {
}

#[cfg(not(target_os = "android"))]
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeSurfaceDestroyed(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
) {
}

/// What-if sprocket/tire calculator (MOTOR screen backend).
///
/// Mirrors the v6 `BikeMechanicalProfile.theoreticalSpeedKmh` formulas:
/// loaded radius from tire size and squish, wheel speed from
/// `rpm / (primary * final * gear)`. Returns a packed 16-double array:
/// `[gear_count, speed_g1..g8 (0-padded), top_speed, top_speed_delta_pct,
/// torque_delta_pct, cruise_100_rpm, cruise_120_rpm, chain_links_delta,
/// final_ratio]`. Chain delta uses the standard approximation
/// `Δlinks ≈ (Δfront + Δrear) / 2` at fixed centre distance.
#[allow(clippy::too_many_arguments)]
pub fn what_if(
    front: i32,
    rear: i32,
    primary: f64,
    redline: f64,
    gear_ratios: &[f64],
    tire_width_mm: f64,
    tire_aspect_percent: f64,
    rim_inch: f64,
    squish: f64,
    stock_front: i32,
    stock_rear: i32,
) -> [f64; 16] {
    let mut out = [0.0f64; 16];
    let gears = gear_ratios.len().min(8);
    if gears == 0 || front <= 0 || rear <= 0 || stock_front <= 0 || stock_rear <= 0 {
        return out;
    }
    let final_ratio = f64::from(rear) / f64::from(front);
    let stock_final = f64::from(stock_rear) / f64::from(stock_front);
    let r_unloaded_mm = rim_inch * 25.4 * 0.5 + tire_width_mm * (tire_aspect_percent / 100.0);
    let circumference_m = 2.0 * std::f64::consts::PI * (r_unloaded_mm * squish) / 1000.0;
    if circumference_m <= 0.0 || primary <= 0.0 || final_ratio <= 0.0 {
        return out;
    }

    out[0] = gears as f64;
    let mut speeds = [0.0f64; 8];
    for (i, &gear) in gear_ratios.iter().take(gears).enumerate() {
        if gear <= 0.0 {
            continue;
        }
        let wheel_rpm = redline / (primary * final_ratio * gear);
        speeds[i] = wheel_rpm * circumference_m * 60.0 / 1000.0;
        out[1 + i] = speeds[i];
    }
    let top_gear = gear_ratios[gears - 1];
    let top_speed = speeds[gears - 1];
    let stock_top = redline / (primary * stock_final * top_gear) * circumference_m * 60.0 / 1000.0;
    out[9] = top_speed;
    out[10] = if stock_top > 0.0 {
        (top_speed / stock_top - 1.0) * 100.0
    } else {
        0.0
    };
    out[11] = (final_ratio / stock_final - 1.0) * 100.0;
    for (slot, kmh) in [(12usize, 100.0f64), (13usize, 120.0f64)] {
        let wheel_rpm = kmh * 1000.0 / (60.0 * circumference_m);
        out[slot] = wheel_rpm * primary * final_ratio * top_gear;
    }
    out[14] = ((front - stock_front) + (rear - stock_rear)) as f64 / 2.0;
    out[15] = final_ratio;
    out
}

/// MOTOR ekranı hesap köprüsü (bkz. `what_if`).
#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_cockpit_EngineCalc_nativeWhatIf(
    env: JNIEnv<'_>,
    _this: JObject<'_>,
    front: jni::sys::jint,
    rear: jni::sys::jint,
    primary: jni::sys::jdouble,
    redline: jni::sys::jdouble,
    gear_ratios: JObject<'_>,
    tire_width_mm: jni::sys::jdouble,
    tire_aspect: jni::sys::jdouble,
    rim_inch: jni::sys::jdouble,
    squish: jni::sys::jdouble,
    stock_front: jni::sys::jint,
    stock_rear: jni::sys::jint,
) -> jni::sys::jdoubleArray {
    let ratios: Vec<f64> = {
        let array = jni::objects::JDoubleArray::from(gear_ratios);
        let len = usize::try_from(env.get_array_length(&array).unwrap_or(0)).unwrap_or(0);
        let mut values = vec![0.0f64; len];
        if len > 0 {
            let _ = env.get_double_array_region(&array, 0, &mut values);
        }
        values
    };
    let packed = what_if(
        front,
        rear,
        primary,
        redline,
        &ratios,
        tire_width_mm,
        tire_aspect,
        rim_inch,
        squish,
        stock_front,
        stock_rear,
    );
    match env.new_double_array(16) {
        Ok(array) => {
            let _ = env.set_double_array_region(&array, 0, &packed);
            array.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[cfg(test)]
mod tests {
    use super::BRIDGE_VERSION;

    #[test]
    fn bridge_version_matches_package() {
        assert_eq!(BRIDGE_VERSION, env!("CARGO_PKG_VERSION"));
    }

    #[test]
    fn what_if_matches_profile_formulas() {
        let gears = [2.923, 2.062, 1.545, 1.3, 1.15, 1.045];
        let out = super::what_if(13, 45, 2.0, 11_000.0, &gears, 150.0, 60.0, 17.0, 0.92, 13, 45);
        assert_eq!(out[0], 6.0);
        assert!((out[9] - 161.3).abs() < 0.5, "top speed {}", out[9]);
        assert!(out[10].abs() < 1e-9, "stock delta must be zero");
        assert!((out[12] - 6819.0).abs() < 5.0, "cruise100 {}", out[12]);

        let taller = super::what_if(14, 45, 2.0, 11_000.0, &gears, 150.0, 60.0, 17.0, 0.92, 13, 45);
        assert!((taller[11] + 7.14).abs() < 0.05, "torque delta {}", taller[11]);
        assert!(taller[9] > out[9], "taller gearing must raise top speed");
        assert_eq!(taller[14], 0.5, "one extra front tooth adds half a link (approx)");
    }

    #[test]
    fn what_if_guards_bad_input() {
        let out = super::what_if(0, 45, 2.0, 11_000.0, &[2.9], 150.0, 60.0, 17.0, 0.92, 13, 45);
        assert_eq!(out, [0.0; 16]);
    }
}
