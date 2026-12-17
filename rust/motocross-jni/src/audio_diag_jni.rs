//! JNI bridges for Audio (`mc_audio_*`), Diagnostics (`mc_engine_*`), and Ignition Sweep (C24).

use std::collections::HashMap;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::Instant;

use jni::objects::{JClass, JDoubleArray, JFloatArray, JObject};
use jni::sys::{jdouble, jfloat, jint, jlong};
use jni::JNIEnv;
use motocross_ffi::audio::{
    mc_audio_create, mc_audio_destroy, mc_audio_on_engine_ignition, mc_audio_on_fuel_pump_prime,
    mc_audio_on_key_click, mc_audio_on_quick_shift_cut, mc_audio_on_starter_crank,
    mc_audio_process, mc_audio_set_layout, mc_audio_set_live_engine_params, mc_audio_set_muted,
    mc_audio_set_volume, McAudio,
};
use motocross_ffi::bridge::{
    mc_engine_diagnostics_slots, mc_engine_get_diagnostics_snapshot, DIAG_SLOTS,
};
use motocross_ffi::{
    mc_engine_create, mc_engine_destroy, mc_engine_trigger_ignition_sweep, McEngine,
    MC_ERR_ARGUMENT, MC_ERR_BAD_HANDLE, MC_ERR_NULL, MC_ERR_SHORT_BUFFER,
};

struct OwnedAudio(*mut McAudio);

// SAFETY: Every access to the inner `McAudio*` goes through `Arc<Mutex<OwnedAudio>>`,
// serializing UI commands and the 48 kHz AudioTrack pull thread cleanly with zero aliasing.
unsafe impl Send for OwnedAudio {}

impl Drop for OwnedAudio {
    fn drop(&mut self) {
        if !self.0.is_null() {
            // SAFETY: `self.0` came from `mc_audio_create` and is destroyed once on Drop.
            unsafe { mc_audio_destroy(self.0) };
            self.0 = std::ptr::null_mut();
        }
    }
}

struct OwnedEngine(*mut McEngine);

// SAFETY: Access is serialized behind `OnceLock<Mutex<OwnedEngine>>`.
unsafe impl Send for OwnedEngine {}

impl Drop for OwnedEngine {
    fn drop(&mut self) {
        if !self.0.is_null() {
            // SAFETY: `self.0` came from `mc_engine_create` and is destroyed once.
            unsafe { mc_engine_destroy(self.0) };
            self.0 = std::ptr::null_mut();
        }
    }
}

static NEXT_AUDIO_HANDLE: AtomicI64 = AtomicI64::new(1);
static AUDIO_HANDLES: OnceLock<Mutex<HashMap<i64, Arc<Mutex<OwnedAudio>>>>> = OnceLock::new();
static ENGINE_HOLDER: OnceLock<Mutex<OwnedEngine>> = OnceLock::new();
static EPOCH: OnceLock<Instant> = OnceLock::new();

fn audio_map() -> &'static Mutex<HashMap<i64, Arc<Mutex<OwnedAudio>>>> {
    AUDIO_HANDLES.get_or_init(|| Mutex::new(HashMap::new()))
}

fn shared_engine() -> &'static Mutex<OwnedEngine> {
    ENGINE_HOLDER.get_or_init(|| Mutex::new(OwnedEngine(mc_engine_create())))
}

fn monotonic_nanos() -> i64 {
    let start = EPOCH.get_or_init(Instant::now);
    i64::try_from(start.elapsed().as_nanos()).unwrap_or(i64::MAX)
}

pub(crate) fn audio_create_handle(layout_code: i32) -> i64 {
    let ptr = mc_audio_create(layout_code);
    if ptr.is_null() {
        return 0;
    }
    let id = NEXT_AUDIO_HANDLE.fetch_add(1, Ordering::Relaxed);
    let entry = Arc::new(Mutex::new(OwnedAudio(ptr)));
    if let Ok(mut map) = audio_map().lock() {
        map.insert(id, entry);
        id
    } else {
        0
    }
}

pub(crate) fn audio_destroy_handle(handle: i64) {
    if handle <= 0 {
        return;
    }
    if let Ok(mut map) = audio_map().lock() {
        map.remove(&handle);
    }
}

fn with_audio<F>(handle: i64, f: F) -> i32
where
    F: FnOnce(*mut McAudio) -> i32,
{
    if handle <= 0 {
        return MC_ERR_BAD_HANDLE;
    }
    let entry = match audio_map().lock() {
        Ok(map) => map.get(&handle).cloned(),
        Err(_) => return MC_ERR_BAD_HANDLE,
    };
    let Some(entry) = entry else {
        return MC_ERR_BAD_HANDLE;
    };
    let Ok(guard) = entry.lock() else {
        return MC_ERR_BAD_HANDLE;
    };
    f(guard.0)
}

pub(crate) fn audio_process_slice(handle: i64, out: &mut [f32]) -> i32 {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is locked exclusively for this call and `out` is a writable slice.
        unsafe { mc_audio_process(ptr, out.as_mut_ptr(), out.len()) }
    })
}

pub(crate) fn diagnostics_snapshot_inner(out: &mut [f64]) -> i32 {
    if out.len() < DIAG_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    let Ok(guard) = shared_engine().lock() else {
        return MC_ERR_BAD_HANDLE;
    };
    // SAFETY: `guard.0` is a live process-lifetime engine and `out` holds >= DIAG_SLOTS doubles.
    unsafe { mc_engine_get_diagnostics_snapshot(guard.0, out.as_mut_ptr(), out.len()) }
}

pub(crate) fn trigger_ignition_sweep_inner() -> i32 {
    let ts_ns = monotonic_nanos();
    let Ok(guard) = shared_engine().lock() else {
        return MC_ERR_BAD_HANDLE;
    };
    // SAFETY: `guard.0` is a live process-lifetime engine.
    unsafe { mc_engine_trigger_ignition_sweep(guard.0, ts_ns) }
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioCreate(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    layout_code: jint,
) -> jlong {
    audio_create_handle(layout_code)
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioDestroy(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    audio_destroy_handle(handle);
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioProcess(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    out: JFloatArray<'_>,
    len: jint,
) -> jint {
    if out.is_null() {
        return MC_ERR_NULL;
    }
    if len <= 0 {
        return MC_ERR_ARGUMENT;
    }
    let wanted = len as usize;
    let Ok(array_len) = env.get_array_length(&out) else {
        return MC_ERR_NULL;
    };
    if (array_len as usize) < wanted {
        return MC_ERR_SHORT_BUFFER;
    }
    if wanted <= 512 {
        let mut stack = [0.0f32; 512];
        let rc = audio_process_slice(handle, &mut stack[..wanted]);
        if rc == 0
            && env
                .set_float_array_region(&out, 0, &stack[..wanted])
                .is_err()
        {
            return MC_ERR_NULL;
        }
        rc
    } else {
        let mut heap = vec![0.0f32; wanted];
        let rc = audio_process_slice(handle, &mut heap);
        if rc == 0 && env.set_float_array_region(&out, 0, &heap).is_err() {
            return MC_ERR_NULL;
        }
        rc
    }
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioOnKeyClick(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_on_key_click(ptr) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioOnFuelPumpPrime(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_on_fuel_pump_prime(ptr) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioOnStarterCrank(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_on_starter_crank(ptr) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioOnEngineIgnition(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_on_engine_ignition(ptr) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioOnQuickShiftCut(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_on_quick_shift_cut(ptr) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioSetMuted(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    muted: jint,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_set_muted(ptr, muted) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioSetVolume(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    volume: jfloat,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_set_volume(ptr, volume) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioSetLiveEngineParams(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    rpm: jdouble,
    throttle: jdouble,
    load: jdouble,
    rev_limit_rpm: jdouble,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_set_live_engine_params(ptr, rpm, throttle, load, rev_limit_rpm) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustAudioBridge_nativeAudioSetLayout(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    layout_code: jint,
) -> jint {
    with_audio(handle, |ptr| {
        // SAFETY: `ptr` is valid and locked by `with_audio`.
        unsafe { mc_audio_set_layout(ptr, layout_code) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustDiagnosticsBridge_nativeDiagnosticsSlots(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jint {
    mc_engine_diagnostics_slots() as jint
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustDiagnosticsBridge_nativeGetDiagnosticsSnapshot(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    out: JDoubleArray<'_>,
) -> jint {
    if out.is_null() {
        return MC_ERR_NULL;
    }
    let Ok(len) = env.get_array_length(&out) else {
        return MC_ERR_NULL;
    };
    if (len as usize) < DIAG_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    let mut buf = [0.0f64; DIAG_SLOTS];
    let rc = diagnostics_snapshot_inner(&mut buf);
    if rc == 0 && env.set_double_array_region(&out, 0, &buf).is_err() {
        return MC_ERR_NULL;
    }
    rc
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustBridge_nativeTriggerIgnitionSweep(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jint {
    trigger_ignition_sweep_inner()
}

#[cfg(test)]
mod tests {
    use super::*;
    use motocross_ffi::MC_OK;

    #[test]
    fn audio_handle_lifecycle_one_shots_and_pcm_render_work() {
        assert_eq!(audio_create_handle(-1), 0);
        assert_eq!(audio_create_handle(8), 0);

        let h = audio_create_handle(6); // INLINE_4
        assert!(h > 0);
        assert_eq!(
            with_audio(h, |p| {
                // SAFETY: `p` is locked by `with_audio`.
                unsafe { mc_audio_set_muted(p, 0) }
            }),
            MC_OK
        );
        assert_eq!(
            with_audio(h, |p| {
                // SAFETY: `p` is locked by `with_audio`.
                unsafe { mc_audio_set_volume(p, 0.9) }
            }),
            MC_OK
        );
        assert_eq!(
            with_audio(h, |p| {
                // SAFETY: `p` is locked by `with_audio`.
                unsafe { mc_audio_on_key_click(p) }
            }),
            MC_OK
        );
        assert_eq!(
            with_audio(h, |p| {
                // SAFETY: `p` is locked by `with_audio`.
                unsafe { mc_audio_on_starter_crank(p) }
            }),
            MC_OK
        );
        assert_eq!(
            with_audio(h, |p| {
                // SAFETY: `p` is locked by `with_audio`.
                unsafe { mc_audio_set_live_engine_params(p, 4_500.0, 0.6, 0.5, 13_000.0) }
            }),
            MC_OK
        );
        assert_eq!(
            with_audio(h, |p| {
                // SAFETY: `p` is locked by `with_audio`.
                unsafe { mc_audio_set_layout(p, 7) }
            }),
            MC_OK
        );

        let mut pcm = [0.0f32; 256];
        assert_eq!(audio_process_slice(h, &mut pcm), MC_OK);
        assert!(pcm.iter().any(|s| s.abs() > 1e-6));

        audio_destroy_handle(h);
        assert_eq!(audio_process_slice(h, &mut pcm), MC_ERR_BAD_HANDLE);
    }

    #[test]
    fn diagnostics_snapshot_and_ignition_sweep_succeed() {
        let mut short = [0.0f64; DIAG_SLOTS - 1];
        assert_eq!(diagnostics_snapshot_inner(&mut short), MC_ERR_SHORT_BUFFER);

        let mut diag = [f64::NAN; DIAG_SLOTS];
        assert_eq!(diagnostics_snapshot_inner(&mut diag), MC_OK);
        assert_eq!(diag[0].to_bits(), 1.0_f64.to_bits());
        assert!(diag.iter().all(|v| v.is_finite()));

        assert_eq!(trigger_ignition_sweep_inner(), MC_OK);
    }
}
