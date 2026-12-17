//! JNI bridge for Simulation, Macro & Replay (`mc_sim_*`, `MC_API_VERSION = 5`, C25).

use std::collections::HashMap;
use std::mem::{size_of, MaybeUninit};
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, Mutex, OnceLock};

use jni::objects::{JByteArray, JClass, JDoubleArray};
use jni::sys::{jdouble, jint, jlong};
use jni::JNIEnv;
use motocross_ffi::sim::{
    mc_sim_advance, mc_sim_create, mc_sim_create_with_bike, mc_sim_destroy, mc_sim_get_frame,
    mc_sim_get_macro_frame, mc_sim_get_replay_state, mc_sim_run_macro, mc_sim_set_controls,
    mc_sim_set_enabled, mc_sim_set_replay_state, mc_sim_set_surface, mc_sim_start_replay,
    mc_sim_step, McSim, SIM_FRAME_SLOTS, SIM_MACRO_FRAME_SLOTS, SIM_REPLAY_STATE_SLOTS,
};
use motocross_ffi::{
    McBikeConfig, MC_ERR_ARGUMENT, MC_ERR_BAD_HANDLE, MC_ERR_NULL, MC_ERR_SHORT_BUFFER, MC_OK,
};

struct OwnedSim(*mut McSim);

// SAFETY: Every `McSim*` is stored behind `Arc<Mutex<OwnedSim>>`, serializing simulation
// steps, UI control updates, and snapshots with zero concurrent aliasing.
unsafe impl Send for OwnedSim {}

impl Drop for OwnedSim {
    fn drop(&mut self) {
        if !self.0.is_null() {
            // SAFETY: `self.0` came from `mc_sim_create*` and is destroyed once on Drop.
            unsafe { mc_sim_destroy(self.0) };
            self.0 = std::ptr::null_mut();
        }
    }
}

static NEXT_SIM_HANDLE: AtomicI64 = AtomicI64::new(1);
static SIM_HANDLES: OnceLock<Mutex<HashMap<i64, Arc<Mutex<OwnedSim>>>>> = OnceLock::new();

fn sim_map() -> &'static Mutex<HashMap<i64, Arc<Mutex<OwnedSim>>>> {
    SIM_HANDLES.get_or_init(|| Mutex::new(HashMap::new()))
}

fn insert_sim_ptr(ptr: *mut McSim) -> i64 {
    if ptr.is_null() {
        return 0;
    }
    let id = NEXT_SIM_HANDLE.fetch_add(1, Ordering::Relaxed);
    let entry = Arc::new(Mutex::new(OwnedSim(ptr)));
    if let Ok(mut map) = sim_map().lock() {
        map.insert(id, entry);
        id
    } else {
        0
    }
}

pub(crate) fn sim_create_handle() -> i64 {
    insert_sim_ptr(mc_sim_create())
}

pub(crate) fn sim_create_with_bike_bytes(bytes: &[u8]) -> i64 {
    if bytes.len() != size_of::<McBikeConfig>() {
        return 0;
    }
    let mut cfg = MaybeUninit::<McBikeConfig>::uninit();
    // SAFETY: `bytes.len() == size_of::<McBikeConfig>()` is verified above; copying
    // into aligned `MaybeUninit<McBikeConfig>` avoids unaligned reference UB.
    let cfg = unsafe {
        std::ptr::copy_nonoverlapping(
            bytes.as_ptr(),
            cfg.as_mut_ptr().cast::<u8>(),
            size_of::<McBikeConfig>(),
        );
        cfg.assume_init()
    };
    // SAFETY: `cfg` is initialized and valid for the duration of `mc_sim_create_with_bike`.
    let ptr = unsafe { mc_sim_create_with_bike(&cfg) };
    insert_sim_ptr(ptr)
}

pub(crate) fn sim_destroy_handle(handle: i64) {
    if handle <= 0 {
        return;
    }
    if let Ok(mut map) = sim_map().lock() {
        map.remove(&handle);
    }
}

fn with_sim<F>(handle: i64, f: F) -> i32
where
    F: FnOnce(*mut McSim) -> i32,
{
    if handle <= 0 {
        return MC_ERR_BAD_HANDLE;
    }
    let entry = match sim_map().lock() {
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

fn read_sim_slots(
    env: &JNIEnv<'_>,
    out: &JDoubleArray<'_>,
    slots: usize,
    fill: impl FnOnce(&mut [f64]) -> i32,
) -> i32 {
    if out.is_null() {
        return MC_ERR_NULL;
    }
    let Ok(len) = env.get_array_length(out) else {
        return MC_ERR_NULL;
    };
    if (len as usize) < slots {
        return MC_ERR_SHORT_BUFFER;
    }
    let mut buf = [0.0f64; SIM_MACRO_FRAME_SLOTS];
    let slice = &mut buf[..slots];
    let rc = fill(slice);
    if rc == MC_OK && env.set_double_array_region(out, 0, slice).is_err() {
        return MC_ERR_NULL;
    }
    rc
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimCreate(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
) -> jlong {
    sim_create_handle()
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimCreateWithBike(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    bike_config_bytes: JByteArray<'_>,
) -> jlong {
    if bike_config_bytes.is_null() {
        return 0;
    }
    let Ok(bytes) = env.convert_byte_array(&bike_config_bytes) else {
        return 0;
    };
    sim_create_with_bike_bytes(&bytes)
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimDestroy(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) {
    sim_destroy_handle(handle);
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimSetEnabled(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    enabled: jint,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_set_enabled(ptr, enabled) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimSetControls(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    throttle: jdouble,
    brake: jdouble,
    lean: jdouble,
    gear_up: jint,
    gear_down: jint,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_set_controls(ptr, throttle, brake, lean, gear_up, gear_down) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimSetSurface(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    surface_code: jint,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_set_surface(ptr, surface_code) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimRunMacro(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    macro_code: jint,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_run_macro(ptr, macro_code) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimStartReplay(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    recorded_frames: JDoubleArray<'_>,
    frame_count: jint,
) -> jint {
    if recorded_frames.is_null() {
        return MC_ERR_NULL;
    }
    if frame_count <= 0 {
        return MC_ERR_ARGUMENT;
    }
    let count = frame_count as usize;
    let Some(needed) = count.checked_mul(SIM_FRAME_SLOTS) else {
        return MC_ERR_ARGUMENT;
    };
    let Ok(array_len) = env.get_array_length(&recorded_frames) else {
        return MC_ERR_NULL;
    };
    if (array_len as usize) < needed {
        return MC_ERR_SHORT_BUFFER;
    }
    let mut frames = vec![0.0f64; needed];
    if env
        .get_double_array_region(&recorded_frames, 0, &mut frames)
        .is_err()
    {
        return MC_ERR_NULL;
    }
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is locked and `frames` holds `count * 15` readable doubles.
        unsafe { mc_sim_start_replay(ptr, frames.as_ptr(), count) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimSetReplayState(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    playing: jint,
    speed_code: jint,
    seek_ratio: jdouble,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_set_replay_state(ptr, playing, speed_code, seek_ratio) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimStep(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_step(ptr) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimAdvance(
    _env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    dt_sec: jdouble,
) -> jint {
    with_sim(handle, |ptr| {
        // SAFETY: `ptr` is valid and exclusively locked by `with_sim`.
        unsafe { mc_sim_advance(ptr, dt_sec) }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimGetFrame(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    out: JDoubleArray<'_>,
) -> jint {
    read_sim_slots(&env, &out, SIM_FRAME_SLOTS, |slice| {
        with_sim(handle, |ptr| {
            // SAFETY: `ptr` is locked and `slice` has length `SIM_FRAME_SLOTS`.
            unsafe { mc_sim_get_frame(ptr, slice.as_mut_ptr(), slice.len()) }
        })
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimGetMacroFrame(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    out: JDoubleArray<'_>,
) -> jint {
    read_sim_slots(&env, &out, SIM_MACRO_FRAME_SLOTS, |slice| {
        with_sim(handle, |ptr| {
            // SAFETY: `ptr` is locked and `slice` has length `SIM_MACRO_FRAME_SLOTS`.
            unsafe { mc_sim_get_macro_frame(ptr, slice.as_mut_ptr(), slice.len()) }
        })
    })
}

#[no_mangle]
pub extern "system" fn Java_com_oemcluster_pro_bridge_RustSimBridge_nativeSimGetReplayState(
    env: JNIEnv<'_>,
    _class: JClass<'_>,
    handle: jlong,
    out: JDoubleArray<'_>,
) -> jint {
    read_sim_slots(&env, &out, SIM_REPLAY_STATE_SLOTS, |slice| {
        with_sim(handle, |ptr| {
            // SAFETY: `ptr` is locked and `slice` has length `SIM_REPLAY_STATE_SLOTS`.
            unsafe { mc_sim_get_replay_state(ptr, slice.as_mut_ptr(), slice.len()) }
        })
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sim_handle_controls_advance_macro_and_replay_work() {
        assert_eq!(sim_create_with_bike_bytes(&[0u8; 16]), 0);

        let cfg = McBikeConfig::default();
        let mut raw_cfg = [0u8; size_of::<McBikeConfig>()];
        // SAFETY: `cfg` is initialized `McBikeConfig`; reading its POD bytes for test round-trip.
        unsafe {
            std::ptr::copy_nonoverlapping(
                (&cfg as *const McBikeConfig).cast::<u8>(),
                raw_cfg.as_mut_ptr(),
                raw_cfg.len(),
            );
        }
        let h = sim_create_with_bike_bytes(&raw_cfg);
        assert!(h > 0);

        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked by `with_sim`.
                unsafe { mc_sim_set_enabled(p, 1) }
            }),
            MC_OK
        );
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked by `with_sim`.
                unsafe { mc_sim_set_controls(p, 1.0, 0.0, 0.0, 0, 0) }
            }),
            MC_OK
        );
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked by `with_sim`.
                unsafe { mc_sim_advance(p, -0.5) }
            }),
            MC_ERR_ARGUMENT
        );
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked by `with_sim`.
                unsafe { mc_sim_advance(p, 0.5) }
            }),
            MC_OK
        );

        let mut frame = [0.0f64; SIM_FRAME_SLOTS];
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked and `frame` is sized.
                unsafe { mc_sim_get_frame(p, frame.as_mut_ptr(), frame.len()) }
            }),
            MC_OK
        );
        assert!((frame[0] - 0.25).abs() < 1e-9);
        assert!(frame[1] > 1.0);

        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked by `with_sim`.
                unsafe { mc_sim_run_macro(p, 1) }
            }),
            MC_OK
        );
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked by `with_sim`.
                unsafe { mc_sim_step(p) }
            }),
            MC_OK
        );
        let mut macro_buf = [0.0f64; SIM_MACRO_FRAME_SLOTS];
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked and `macro_buf` is sized.
                unsafe { mc_sim_get_macro_frame(p, macro_buf.as_mut_ptr(), macro_buf.len()) }
            }),
            MC_OK
        );
        assert_eq!(macro_buf[0].to_bits(), 1.0_f64.to_bits());

        let tape = [2.0f64; 2 * SIM_FRAME_SLOTS];
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked and `tape` holds 2 * 15 doubles.
                unsafe { mc_sim_start_replay(p, tape.as_ptr(), 2) }
            }),
            MC_OK
        );
        let mut rep_buf = [0.0f64; SIM_REPLAY_STATE_SLOTS];
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: `p` is locked and `rep_buf` is sized.
                unsafe { mc_sim_get_replay_state(p, rep_buf.as_mut_ptr(), rep_buf.len()) }
            }),
            MC_OK
        );
        assert_eq!(rep_buf[5].to_bits(), 2.0_f64.to_bits());

        sim_destroy_handle(h);
        assert_eq!(
            with_sim(h, |p| {
                // SAFETY: unreachable for destroyed handle, returns BAD_HANDLE.
                unsafe { mc_sim_step(p) }
            }),
            MC_ERR_BAD_HANDLE
        );
    }
}
