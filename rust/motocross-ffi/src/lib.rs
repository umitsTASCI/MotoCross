//! C ABI for `motocross-core`.
//!
//! This is the seam the Android app can adopt **before** the JNI rewrite: the
//! existing C++ `TelemetryJniBridge` keeps owning the EKF and calls
//! `mc_engine_step` for the ECU half, or a desktop CMake harness calls the same
//! functions for the G1 differential test in `docs/RUST_MIGRATION.md`.
//!
//! Rules:
//! - every pointer is null-checked and every buffer is length-checked;
//! - the handle carries a magic value, so a stale pointer is rejected instead
//!   of dereferenced;
//! - `unsafe` exists only in this crate; the core is `#![forbid(unsafe_code)]`;
//! - an engine is single-owner and not thread-safe. Android already serialises
//!   the 400 Hz sensor thread and the 120 Hz render thread behind one lock; the
//!   same discipline applies here.
//!
//! Return codes: `0` success, `-1` null pointer, `-2` buffer too short,
//! `-3` invalid or destroyed handle, `-4` argument outside its documented
//! range.

#![deny(unsafe_op_in_unsafe_fn)]
#![deny(clippy::float_cmp)]

use motocross_core::bike::MAX_GEARS;
use motocross_core::cluster_packet::{telltale_status_from_flags, CLUSTER_SLOTS};
use motocross_core::{
    BikeConfig, CeilingMode, ClusterInputs, ClusterSystems, DriveWindow, Ecu, JniInputs,
    ShiftLightConfig, TelemetryFrame, TransmissionType, WheelieSettings, TELEMETRY_SLOTS,
};

/// FAZ 1 bridge surface (spec §5). Additive symbols, declared in the header
/// ahead of its layout contract block.
pub mod bridge;

/// FAZ 2 audio bridge (spec §5, `MotoAudioBridge`).
pub mod audio;

/// C23 simulation, macro & replay bridge (`mc_sim_*`, `MC_API_VERSION = 5`).
pub mod sim;

pub const MC_OK: i32 = 0;
pub const MC_ERR_NULL: i32 = -1;
pub const MC_ERR_SHORT_BUFFER: i32 = -2;
pub const MC_ERR_BAD_HANDLE: i32 = -3;
/// An argument outside its documented range (for example `trip_id` that is
/// neither 1 nor 2). Added with the cluster surface; the older functions never
/// return it.
pub const MC_ERR_ARGUMENT: i32 = -4;

/// Bumped to 2 in v5.11.0: the cluster surface is additive, but the header is
/// frozen and the caller must be able to tell the two headers apart.
///
/// Bumped to 3 with the FAZ 1 drivetrain bridge
/// (`mc_engine_compute_drivetrain_what_if`): still additive, but a v2 caller
/// that resolves the new symbol against a v2 `.so` would read the wrong
/// contract, so the pair must announce themselves.
///
/// Bumped to 4 with the FAZ 2 audio bridge (`mc_audio_*`): additive again, but
/// a v3 caller must not mistake a v3 `.so` for one that renders audio.
///
/// Bumped to 5 with C23 (`mc_sim_*`): additive 400 Hz simulation, macro and
/// replay bridge.
pub const MC_API_VERSION: u32 = 5;
/// The cluster packet's own version. Slot 0 of every packet carries it as a
/// double, so a reader can verify a buffer before trusting it.
pub const MC_CLUSTER_API_VERSION: u32 = 1;

const MAGIC: u64 = 0x4d43_454e_4749_4e45; // "MCENGINE"

/// Layout-identical to `NativeBikeMechanicalConfig` in
/// `VirtualEcuPhysicsEngine.hpp` (536 bytes on every Android ABI and on the
/// desktop harness), so the existing C++ bridge can hand its struct straight to
/// [`mc_engine_configure_bike`] without a field-by-field adapter.
///
/// Field order is **not** the order of `BikeConfig`: it is the C++ order, plus
/// `optimal_shift_rpm_per_gear`, which the Rust core ignores because it
/// recomputes the optimal shift points itself. `MC_BIKE_CONFIG_SIZE` and the
/// `static_assert`s in `include/motocross.h` pin the contract; the
/// `the_c_bike_struct_is_layout_identical_to_the_cpp_source_of_truth` test pins
/// it from the Rust side. Reorder a field and both builds fail loudly.
#[repr(C)]
#[derive(Debug, Clone, Copy)]
pub struct McBikeConfig {
    pub cylinder_count: i32,
    pub front_sprocket_teeth: i32,
    pub rear_sprocket_teeth: i32,
    pub primary_reduction_ratio: f64,
    pub gear_count: i32,
    pub transmission_type_code: i32,
    pub drivetrain_efficiency: f64,
    pub gear_ratios: [f64; MAX_GEARS],

    pub rear_tire_width_mm: f64,
    pub rear_tire_aspect_percent: f64,
    pub rear_tire_rim_inch: f64,
    pub rear_tire_crown_radius_mm: f64,
    pub rear_tire_squish_factor: f64,

    pub idle_rpm: f64,
    pub max_torque_rpm: f64,
    pub max_torque_nm: f64,
    pub max_power_rpm: f64,
    pub redline_rpm: f64,
    pub rev_limiter_rpm: f64,
    pub total_mass_kg: f64,
    pub drag_cda: f64,

    pub torque_point_count: i32,
    pub torque_rpm_points: [f64; 16],
    pub torque_nm_points: [f64; 16],
    pub optimal_shift_rpm_per_gear: [f64; MAX_GEARS],
}

impl Default for McBikeConfig {
    fn default() -> Self {
        let bike = BikeConfig::default();
        let mut torque_rpm_points = [0.0; 16];
        let mut torque_nm_points = [0.0; 16];
        for (index, (rpm, torque)) in bike.torque_curve.iter().take(16).enumerate() {
            torque_rpm_points[index] = *rpm;
            torque_nm_points[index] = *torque;
        }
        Self {
            cylinder_count: bike.cylinder_count as i32,
            front_sprocket_teeth: bike.front_sprocket_teeth as i32,
            rear_sprocket_teeth: bike.rear_sprocket_teeth as i32,
            primary_reduction_ratio: bike.primary_reduction_ratio,
            gear_count: bike.gear_count as i32,
            transmission_type_code: bike.transmission.code(),
            drivetrain_efficiency: bike.drivetrain_efficiency,
            gear_ratios: bike.gear_ratios,
            rear_tire_width_mm: bike.rear_tire_width_mm,
            rear_tire_aspect_percent: bike.rear_tire_aspect_percent,
            rear_tire_rim_inch: bike.rear_tire_rim_inch,
            rear_tire_crown_radius_mm: bike.rear_tire_crown_radius_mm,
            rear_tire_squish_factor: bike.rear_tire_squish_factor,
            idle_rpm: bike.idle_rpm,
            max_torque_rpm: bike.max_torque_rpm,
            max_torque_nm: bike.max_torque_nm,
            max_power_rpm: bike.max_power_rpm,
            redline_rpm: bike.redline_rpm,
            rev_limiter_rpm: bike.rev_limiter_rpm,
            total_mass_kg: bike.total_mass_kg,
            drag_cda: bike.drag_cda,
            torque_point_count: bike.torque_curve.len().min(16) as i32,
            torque_rpm_points,
            torque_nm_points,
            optimal_shift_rpm_per_gear: bike.optimal_shift_rpm_per_gear,
        }
    }
}

/// Inputs for one 120 Hz step. `lean_angle_rad` / `pitch_angle_rad` are in
/// radians (the ECU's unit); the pack converts them to degrees for the renderer.
#[repr(C)]
#[derive(Debug, Clone, Copy)]
pub struct McStepInput {
    pub timestamp_nanos: i64,
    pub dt_sec: f64,
    pub true_speed_ms: f64,
    pub longitudinal_accel_ms2: f64,
    pub lean_angle_rad: f64,
    pub pitch_angle_rad: f64,
    pub acoustic_rpm: f64,
    pub acoustic_confidence: f64,

    /// `0` false, anything else true. Kept as int for a stable C ABI.
    pub is_299_locked: i32,
    pub displayed_speed_kmh: f64,
    pub longitudinal_jerk_ms3: f64,
    pub lateral_accel_g: f64,
    pub gnss_age_sec: f64,
    pub gnss_speed_accuracy_ms: f64,
    pub is_stationary: i32,
    pub speed_source_blend: f64,
    pub gnss_satellites: i32,
    pub gnss_horizontal_accuracy_m: f64,
}

impl Default for McStepInput {
    fn default() -> Self {
        Self {
            timestamp_nanos: 0,
            dt_sec: 1.0 / 120.0,
            true_speed_ms: 0.0,
            longitudinal_accel_ms2: 0.0,
            lean_angle_rad: 0.0,
            pitch_angle_rad: 0.0,
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
            is_299_locked: 0,
            displayed_speed_kmh: 0.0,
            longitudinal_jerk_ms3: 0.0,
            lateral_accel_g: 0.0,
            gnss_age_sec: 0.0,
            gnss_speed_accuracy_ms: 99.0,
            is_stationary: 1,
            speed_source_blend: 1.0,
            gnss_satellites: 0,
            gnss_horizontal_accuracy_m: 99.0,
        }
    }
}

/// Inputs for one cluster frame (`mc_engine_cluster_step`). A separate struct
/// from [`McStepInput`] on purpose: the 46-slot telemetry pack and the 32-slot
/// cluster pack are independent contracts, and the bridge can build this one
/// from the EKF-owned slots without touching the ECU call.
///
/// `telltale_flags` bit order (`docs/SHADOW_MODE.md` §2.3): 0 oil-pressure
/// fault, 1 battery fault, 2 coolant hot, 3 fuel reserve, 4 ABS fault,
/// 5 traction control active, 6 neutral, 7 high beam, 8 low beam, 9 turn left,
/// 10 turn right, 11 check engine, 12 ignored (the master warning is derived),
/// 13 hazard, 14 shift-now. Bits 15..=31 are ignored.
#[repr(C)]
#[derive(Debug, Clone, Copy)]
pub struct McClusterInput {
    pub dt_sec: f64,
    pub true_speed_ms: f64,
    pub lean_angle_rad: f64,
    /// Engine load 0..1 (idle..full throttle), an rpm proxy.
    pub load: f64,
    pub ambient_lux: f32,
    /// `0` false, anything else true.
    pub lights_on: i32,
    pub ignition_on: i32,
    pub telltale_flags: u32,
}

impl Default for McClusterInput {
    fn default() -> Self {
        Self {
            dt_sec: 1.0 / 120.0,
            true_speed_ms: 0.0,
            lean_angle_rad: 0.0,
            load: 0.0,
            ambient_lux: 500.0,
            lights_on: 0,
            ignition_on: 0,
            telltale_flags: 0,
        }
    }
}

/// Opaque to C. The magic value turns a stale pointer into `MC_ERR_BAD_HANDLE`
/// instead of undefined behaviour (as long as the allocation is still mapped).
pub struct McEngine {
    magic: u64,
    ecu: Ecu,
    /// The five G-lane models, seeded once and then owned for the session.
    cluster: ClusterSystems,
    /// The last frame [`mc_engine_step`] produced. A snapshot re-emits this
    /// instead of stepping the ECU again, so reading diagnostics does not
    /// advance the simulation. Seeded from `TelemetryFrame::default()`.
    pub(crate) last_frame: TelemetryFrame,
    /// The inputs that produced [`McEngine::last_frame`]. Slots 0–3, 18–22 and
    /// 40–45 of the telemetry pack come from here, not from the ECU, so a
    /// snapshot needs both halves.
    pub(crate) last_inputs: JniInputs,
    /// Successful [`mc_engine_step`] calls since the current bike was loaded.
    pub(crate) step_count: u64,
}

impl McEngine {
    fn new(bike: BikeConfig) -> Self {
        Self {
            magic: MAGIC,
            ecu: Ecu::new(bike),
            cluster: ClusterSystems::new(0.0, 14.0, 22.0),
            last_frame: TelemetryFrame::default(),
            last_inputs: JniInputs::default(),
            step_count: 0,
        }
    }
}

// SAFETY: the helper is private; the public functions document their contract.
unsafe fn checked_mut<'a>(engine: *mut McEngine) -> Option<&'a mut McEngine> {
    if engine.is_null() {
        return None;
    }
    // SAFETY: the caller guarantees a live, exclusively-borrowed handle.
    let engine = unsafe { &mut *engine };
    if engine.magic != MAGIC {
        return None;
    }
    Some(engine)
}

// SAFETY: the helper is private; the public functions document their contract.
unsafe fn checked_ref<'a>(engine: *const McEngine) -> Option<&'a McEngine> {
    if engine.is_null() {
        return None;
    }
    // SAFETY: the caller guarantees a live, shared-borrowed handle.
    let engine = unsafe { &*engine };
    if engine.magic != MAGIC {
        return None;
    }
    Some(engine)
}

fn bike_from_c(cfg: &McBikeConfig) -> BikeConfig {
    let count = cfg.torque_point_count.clamp(0, 16) as usize;
    let torque_curve = (0..count)
        .map(|index| (cfg.torque_rpm_points[index], cfg.torque_nm_points[index]))
        .filter(|(rpm, torque)| rpm.is_finite() && torque.is_finite())
        .collect();
    BikeConfig {
        cylinder_count: cfg.cylinder_count.clamp(1, 6) as u8,
        front_sprocket_teeth: cfg.front_sprocket_teeth.clamp(11, 25) as u16,
        rear_sprocket_teeth: cfg.rear_sprocket_teeth.clamp(24, 60) as u16,
        primary_reduction_ratio: cfg.primary_reduction_ratio,
        gear_count: cfg.gear_count.clamp(1, MAX_GEARS as i32) as u8,
        transmission: TransmissionType::from_code(cfg.transmission_type_code),
        drivetrain_efficiency: cfg.drivetrain_efficiency,
        gear_ratios: cfg.gear_ratios,
        rear_tire_width_mm: cfg.rear_tire_width_mm,
        rear_tire_aspect_percent: cfg.rear_tire_aspect_percent,
        rear_tire_rim_inch: cfg.rear_tire_rim_inch,
        rear_tire_crown_radius_mm: cfg.rear_tire_crown_radius_mm,
        rear_tire_squish_factor: cfg.rear_tire_squish_factor,
        idle_rpm: cfg.idle_rpm,
        max_torque_rpm: cfg.max_torque_rpm,
        max_torque_nm: cfg.max_torque_nm,
        max_power_rpm: cfg.max_power_rpm,
        redline_rpm: cfg.redline_rpm,
        rev_limiter_rpm: cfg.rev_limiter_rpm,
        total_mass_kg: cfg.total_mass_kg,
        drag_cda: cfg.drag_cda,
        torque_curve,
        ..Default::default()
    }
}

#[no_mangle]
pub extern "C" fn mc_engine_api_version() -> u32 {
    MC_API_VERSION
}

#[no_mangle]
pub extern "C" fn mc_engine_telemetry_slots() -> usize {
    TELEMETRY_SLOTS
}

/// `sizeof(McBikeConfig)` as the Rust side sees it. A C caller asserts this
/// against its own `sizeof` once at startup, so an ABI drift is a clean runtime
/// error instead of silently reading the wrong bike.
#[no_mangle]
pub extern "C" fn mc_engine_bike_config_size() -> usize {
    core::mem::size_of::<McBikeConfig>()
}

/// `sizeof(McStepInput)`, same purpose as [`mc_engine_bike_config_size`].
#[no_mangle]
pub extern "C" fn mc_engine_step_input_size() -> usize {
    core::mem::size_of::<McStepInput>()
}

/// Creates an engine with the default bike profile.
///
/// # Safety
/// The returned pointer must be released exactly once with
/// [`mc_engine_destroy`].
#[no_mangle]
pub extern "C" fn mc_engine_create() -> *mut McEngine {
    Box::into_raw(Box::new(McEngine::new(BikeConfig::default())))
}

/// Creates an engine from a C bike profile. A null profile means "defaults".
///
/// # Safety
/// `cfg` must be null or point to a valid `McBikeConfig`. The returned pointer
/// must be released exactly once with [`mc_engine_destroy`].
#[no_mangle]
pub unsafe extern "C" fn mc_engine_create_with_bike(cfg: *const McBikeConfig) -> *mut McEngine {
    let bike = if cfg.is_null() {
        BikeConfig::default()
    } else {
        // SAFETY: the caller guarantees the pointer is valid for the call.
        bike_from_c(unsafe { &*cfg })
    };
    let mut engine = McEngine::new(bike.clone());
    engine.ecu.set_bike_config(bike);
    Box::into_raw(Box::new(engine))
}

/// Releases an engine. Null is a no-op.
///
/// # Safety
/// `engine` must come from `mc_engine_create*` and must not be used afterwards.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_destroy(engine: *mut McEngine) {
    if engine.is_null() {
        return;
    }
    // Best-effort double-destroy guard: a live handle carries the magic value,
    // and destroy clears it. This cannot make a genuine double free safe (the
    // second call still reads freed memory), but it turns the common
    // use-after-destroy into a no-op instead of a second `Box::from_raw`.
    // SAFETY: the caller guarantees this pointer came from `mc_engine_create*`.
    let live = unsafe { (*engine).magic == MAGIC };
    if !live {
        return;
    }
    // SAFETY: the caller guarantees single ownership of this allocation.
    let mut boxed = unsafe { Box::from_raw(engine) };
    boxed.magic = 0;
    drop(boxed);
}

/// Applies a bike profile.
///
/// # Safety
/// `engine` must be a live handle and `cfg` a valid `McBikeConfig`.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_configure_bike(
    engine: *mut McEngine,
    cfg: *const McBikeConfig,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if cfg.is_null() {
        return MC_ERR_NULL;
    }
    // SAFETY: the caller guarantees the pointer is valid for the call.
    engine.ecu.set_bike_config(bike_from_c(unsafe { &*cfg }));
    MC_OK
}

/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_set_shift_light(
    engine: *mut McEngine,
    auto_optimal: i32,
    manual_stage1_rpm: f64,
    manual_stage2_rpm: f64,
    human_reaction_sec: f64,
    stage1_warn_delta_rpm: f64,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.ecu.set_shift_light(ShiftLightConfig {
        auto_optimal: auto_optimal != 0,
        manual_stage1_rpm,
        manual_stage2_rpm,
        human_reaction_sec,
        stage1_warn_delta_rpm,
    });
    MC_OK
}

/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_set_drive_mode(
    engine: *mut McEngine,
    ceiling_mode: i32,
    upshift_light_fraction: f64,
    upshift_full_fraction: f64,
    downshift_fraction: f64,
    aggression: f64,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.ecu.set_drive_mode(DriveWindow {
        ceiling: CeilingMode::from_code(ceiling_mode),
        upshift_light_fraction,
        upshift_full_fraction,
        downshift_fraction,
        aggression,
    });
    MC_OK
}

/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_set_wheelie(
    engine: *mut McEngine,
    enabled: i32,
    enter_deg: f64,
    exit_deg: f64,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.ecu.set_ride_analyzer(WheelieSettings {
        enabled: enabled != 0,
        enter_deg,
        exit_deg,
    });
    MC_OK
}

/// `gear < 0` releases the manual override, matching the Kotlin bridge.
///
/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_force_manual(
    engine: *mut McEngine,
    gear: i32,
    clutch_pulled: i32,
    throttle_rpm: f64,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine
        .ecu
        .force_manual_gear_or_clutch(gear, clutch_pulled != 0, throttle_rpm);
    MC_OK
}

/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_trigger_ignition_sweep(
    engine: *mut McEngine,
    timestamp_nanos: i64,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.ecu.trigger_ignition_sweep(timestamp_nanos);
    MC_OK
}

/// `theme_override`: 0 auto (< 45 lux), 1 day, 2 night.
///
/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_update_ambient_light(
    engine: *mut McEngine,
    ambient_lux: f32,
    theme_override: i32,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.ecu.update_ambient_light(ambient_lux, theme_override);
    MC_OK
}

/// One 120 Hz step. Writes exactly 46 doubles in the `TelemetryJniBridge.cpp`
/// order. Returns `MC_ERR_SHORT_BUFFER` and writes nothing if `out_len < 46`.
///
/// # Safety
/// `engine` must be a live handle, `input` must point to a valid `McStepInput`,
/// and `out` must point to at least `out_len` writable doubles.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_step(
    engine: *mut McEngine,
    input: *const McStepInput,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if input.is_null() || out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < TELEMETRY_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    // SAFETY: the caller guarantees both pointers are valid for their lengths.
    let input = unsafe { &*input };
    let frame = engine.ecu.step(
        input.timestamp_nanos,
        input.dt_sec,
        input.true_speed_ms,
        input.longitudinal_accel_ms2,
        input.lean_angle_rad,
        input.pitch_angle_rad,
        input.acoustic_rpm,
        input.acoustic_confidence,
    );
    let jni = JniInputs {
        true_speed_ms: input.true_speed_ms,
        true_speed_kmh: input.true_speed_ms * 3.6,
        displayed_speed_kmh: input.displayed_speed_kmh,
        is_299_locked: input.is_299_locked != 0,
        lean_angle_deg: input.lean_angle_rad.to_degrees(),
        pitch_angle_deg: input.pitch_angle_rad.to_degrees(),
        longitudinal_accel_ms2: input.longitudinal_accel_ms2,
        lateral_accel_g: input.lateral_accel_g,
        longitudinal_jerk_ms3: input.longitudinal_jerk_ms3,
        gnss_age_sec: input.gnss_age_sec,
        gnss_speed_accuracy_ms: input.gnss_speed_accuracy_ms,
        is_stationary: input.is_stationary != 0,
        speed_source_blend: input.speed_source_blend,
        gnss_satellites: input.gnss_satellites,
        gnss_horizontal_accuracy_m: input.gnss_horizontal_accuracy_m,
    };
    // Cache before the pack: a snapshot taken later re-emits exactly this pair,
    // and the counter never wraps (saturating keeps it defined for a session
    // that would otherwise run for 4.8 billion years at 120 Hz).
    engine.last_frame = frame;
    engine.last_inputs = jni;
    engine.step_count = engine.step_count.saturating_add(1);
    // SAFETY: out_len >= TELEMETRY_SLOTS and the pointer is non-null. The slice
    // is exactly the number of slots the pack writes; using the caller's larger
    // `out_len` would fabricate a slice past the real allocation and is UB even
    // if nothing beyond slot 45 is touched.
    let out_slice = unsafe { std::slice::from_raw_parts_mut(out, TELEMETRY_SLOTS) };
    if frame.write_jni(&jni, out_slice) {
        MC_OK
    } else {
        MC_ERR_SHORT_BUFFER
    }
}

/// The cluster packet's version (`MC_CLUSTER_API_VERSION`). Slot 0 of every
/// packet carries the same number as a double.
#[no_mangle]
pub extern "C" fn mc_engine_cluster_api_version() -> u32 {
    MC_CLUSTER_API_VERSION
}

/// `MC_CLUSTER_SLOTS` as the Rust side sees it (32).
#[no_mangle]
pub extern "C" fn mc_engine_cluster_slots() -> usize {
    CLUSTER_SLOTS
}

/// `sizeof(McClusterInput)`, so a C caller can reject an ABI drift at startup
/// exactly like it does for [`mc_engine_bike_config_size`].
#[no_mangle]
pub extern "C" fn mc_engine_cluster_input_size() -> usize {
    core::mem::size_of::<McClusterInput>()
}

/// Seeds the cluster session from the persisted preferences. Replaces the
/// existing cluster state, so call it once at startup (and again only after a
/// deliberate reset): `total_km` from the stored odometer, `tank_l` the current
/// litres in the tank, `ambient_c` the cold-start ambient temperature.
///
/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_cluster_seed(
    engine: *mut McEngine,
    total_km: f64,
    tank_l: f64,
    ambient_c: f64,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.cluster = ClusterSystems::new(total_km, tank_l, ambient_c);
    MC_OK
}

/// Adds litres to the tank, clamped to its capacity. A non-finite or negative
/// amount is ignored.
///
/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_cluster_refuel(engine: *mut McEngine, litres: f64) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    engine.cluster.refuel(litres);
    MC_OK
}

/// `trip_id`: 1 resets trip A, 2 resets trip B, anything else is
/// `MC_ERR_ARGUMENT`.
///
/// # Safety
/// `engine` must be a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_cluster_reset_trip(engine: *mut McEngine, trip_id: i32) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    match trip_id {
        1 => engine.cluster.odometer.reset_trip_a(),
        2 => engine.cluster.odometer.reset_trip_b(),
        _ => return MC_ERR_ARGUMENT,
    }
    MC_OK
}

/// One cluster frame: advances thermal, fuel, odometer, tell-tales and
/// backlight, then writes exactly `MC_CLUSTER_SLOTS` (32) doubles in the
/// `docs/SHADOW_MODE.md` §2.3 order. Returns `MC_ERR_SHORT_BUFFER` and writes
/// nothing if `out_len < 32`.
///
/// Slot 0 is `MC_CLUSTER_API_VERSION` as a double, so a reader can verify the
/// packet before trusting the rest.
///
/// # Safety
/// `engine` must be a live handle, `input` must point to a valid
/// `McClusterInput`, and `out` must point to at least `out_len` writable
/// doubles.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_cluster_step(
    engine: *mut McEngine,
    input: *const McClusterInput,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    // SAFETY: checked_mut validates the handle.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if input.is_null() || out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < CLUSTER_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    // SAFETY: the caller guarantees both pointers are valid for their lengths.
    let input = unsafe { &*input };
    let frame = engine.cluster.step(ClusterInputs {
        dt_sec: input.dt_sec,
        speed_ms: input.true_speed_ms,
        load: input.load,
        lean_rad: input.lean_angle_rad,
        ambient_lux: input.ambient_lux,
        lights_on: input.lights_on != 0,
        ignition_on: input.ignition_on != 0,
        telltales: telltale_status_from_flags(input.telltale_flags),
    });
    // SAFETY: out_len >= CLUSTER_SLOTS and the pointer is non-null. The slice
    // is exactly the slots the pack writes; a larger `out_len` would fabricate
    // a slice past the real allocation even if nothing beyond slot 31 is read.
    let out_slice = unsafe { std::slice::from_raw_parts_mut(out, CLUSTER_SLOTS) };
    if frame.write_cluster(out_slice) {
        MC_OK
    } else {
        MC_ERR_SHORT_BUFFER
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn step_input(step: i64) -> McStepInput {
        McStepInput {
            timestamp_nanos: step * 2_500_000,
            dt_sec: 0.0025,
            true_speed_ms: 20.0,
            longitudinal_accel_ms2: 0.4,
            displayed_speed_kmh: 72.0,
            ..Default::default()
        }
    }

    fn cluster_input(step: i64) -> McClusterInput {
        McClusterInput {
            dt_sec: 0.0025,
            true_speed_ms: 25.0,
            lean_angle_rad: if step > 100 { 0.35 } else { 0.0 },
            load: 0.6,
            ambient_lux: 20.0,
            lights_on: 1,
            ignition_on: 1,
            telltale_flags: 1u32 << 6,
        }
    }

    #[test]
    fn the_abi_reports_the_real_pack_size() {
        assert_eq!(mc_engine_api_version(), 5);
        assert_eq!(mc_engine_telemetry_slots(), 46);
        assert_eq!(mc_engine_telemetry_slots(), TELEMETRY_SLOTS);
        assert_eq!(mc_engine_cluster_api_version(), 1);
        assert_eq!(mc_engine_cluster_slots(), 32);
        assert_eq!(mc_engine_cluster_slots(), CLUSTER_SLOTS);
        assert_eq!(mc_engine_bike_config_size(), 536);
        assert_eq!(
            mc_engine_bike_config_size(),
            core::mem::size_of::<McBikeConfig>()
        );
        assert_eq!(
            mc_engine_step_input_size(),
            core::mem::size_of::<McStepInput>()
        );
        assert_eq!(
            mc_engine_cluster_input_size(),
            core::mem::size_of::<McClusterInput>()
        );
    }

    /// The C++ bridge hands `NativeBikeMechanicalConfig` straight to
    /// `mc_engine_create_with_bike` / `mc_engine_configure_bike`. These offsets
    /// are that struct's, so a field inserted in the wrong place fails here and
    /// in the parsed C header's `static_assert`s at the same time.
    #[test]
    fn the_c_bike_struct_is_layout_identical_to_the_cpp_source_of_truth() {
        use core::mem::{align_of, offset_of, size_of};
        assert_eq!(size_of::<McBikeConfig>(), 536);
        assert_eq!(align_of::<McBikeConfig>(), 8);
        assert_eq!(offset_of!(McBikeConfig, cylinder_count), 0);
        assert_eq!(offset_of!(McBikeConfig, front_sprocket_teeth), 4);
        assert_eq!(offset_of!(McBikeConfig, rear_sprocket_teeth), 8);
        assert_eq!(offset_of!(McBikeConfig, primary_reduction_ratio), 16);
        assert_eq!(offset_of!(McBikeConfig, gear_count), 24);
        assert_eq!(offset_of!(McBikeConfig, transmission_type_code), 28);
        assert_eq!(offset_of!(McBikeConfig, drivetrain_efficiency), 32);
        assert_eq!(offset_of!(McBikeConfig, gear_ratios), 40);
        assert_eq!(offset_of!(McBikeConfig, rear_tire_width_mm), 104);
        assert_eq!(offset_of!(McBikeConfig, idle_rpm), 144);
        assert_eq!(offset_of!(McBikeConfig, torque_point_count), 208);
        assert_eq!(offset_of!(McBikeConfig, torque_rpm_points), 216);
        assert_eq!(offset_of!(McBikeConfig, torque_nm_points), 344);
        assert_eq!(offset_of!(McBikeConfig, optimal_shift_rpm_per_gear), 472);
    }

    #[test]
    fn the_default_c_profile_keeps_the_real_bike() {
        let bike = bike_from_c(&McBikeConfig::default());
        assert_eq!(bike.gear_count, 6);
        assert_eq!(bike.front_sprocket_teeth, 15);
        assert_eq!(bike.rear_sprocket_teeth, 45);
        assert_eq!(bike.cylinder_count, 1);
        assert!((bike.drivetrain_efficiency - 0.93).abs() < 1e-12);
        assert!((bike.primary_reduction_ratio - 2.667).abs() < 1e-12);
        assert!(bike.torque_curve.is_empty());
        assert_eq!(bike.gear_ratios[0], 2.667);
        assert_eq!(bike.optimal_shift_rpm_per_gear[0], 9_800.0);
    }

    #[test]
    fn create_step_and_destroy_write_a_finite_pack() {
        let engine = mc_engine_create();
        assert!(!engine.is_null());
        let mut out = [f64::NAN; TELEMETRY_SLOTS];
        for step in 0..400 {
            let input = step_input(step);
            // SAFETY: the handle is live and both buffers are sized.
            let rc = unsafe { mc_engine_step(engine, &input, out.as_mut_ptr(), out.len()) };
            assert_eq!(rc, MC_OK, "step {step} failed with {rc}");
        }
        assert!(out.iter().all(|value| value.is_finite()));
        assert_eq!(out[0], 20.0);
        assert!((out[1] - 72.0).abs() < 1e-9);
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn a_short_buffer_is_rejected_and_not_written() {
        let engine = mc_engine_create();
        let input = step_input(0);
        let mut out = [7.0f64; TELEMETRY_SLOTS - 1];
        // SAFETY: the handle is live; the short buffer is intentional.
        let rc = unsafe { mc_engine_step(engine, &input, out.as_mut_ptr(), out.len()) };
        assert_eq!(rc, MC_ERR_SHORT_BUFFER);
        assert!(out.iter().all(|value| (*value - 7.0).abs() < f64::EPSILON));
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn null_pointers_are_rejected() {
        let engine = mc_engine_create();
        let input = step_input(0);
        let mut out = [0.0f64; TELEMETRY_SLOTS];
        // SAFETY: intentionally invalid inputs; the functions only inspect them.
        let bad_handle =
            unsafe { mc_engine_step(std::ptr::null_mut(), &input, out.as_mut_ptr(), out.len()) };
        assert_eq!(bad_handle, MC_ERR_BAD_HANDLE);
        // SAFETY: as above.
        let null_input =
            unsafe { mc_engine_step(engine, std::ptr::null(), out.as_mut_ptr(), out.len()) };
        assert_eq!(null_input, MC_ERR_NULL);
        // SAFETY: as above.
        let null_out = unsafe { mc_engine_step(engine, &input, std::ptr::null_mut(), 0) };
        assert_eq!(null_out, MC_ERR_NULL);
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn a_bike_profile_round_trips_through_the_c_abi() {
        let mut torque_rpm_points = [0.0; 16];
        let mut torque_nm_points = [0.0; 16];
        torque_rpm_points[..3].copy_from_slice(&[2_000.0, 6_000.0, 12_000.0]);
        torque_nm_points[..3].copy_from_slice(&[22.0, 40.0, 30.0]);
        let cfg = McBikeConfig {
            redline_rpm: 12_000.0,
            rev_limiter_rpm: 12_500.0,
            torque_point_count: 3,
            torque_rpm_points,
            torque_nm_points,
            ..Default::default()
        };

        // SAFETY: the pointer is valid for the call.
        let engine = unsafe { mc_engine_create_with_bike(&cfg) };
        assert!(!engine.is_null());
        // SAFETY: the handle is live.
        let rc = unsafe { mc_engine_configure_bike(engine, &cfg) };
        assert_eq!(rc, MC_OK);

        let mut out = [0.0f64; TELEMETRY_SLOTS];
        let input = McStepInput {
            timestamp_nanos: 0,
            ..step_input(0)
        };
        // SAFETY: the handle is live and both buffers are sized.
        assert_eq!(
            unsafe { mc_engine_step(engine, &input, out.as_mut_ptr(), out.len()) },
            MC_OK
        );
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn configuration_setters_accept_real_values() {
        let engine = mc_engine_create();
        // SAFETY: the handle is live and every pointer is either valid or null.
        unsafe {
            assert_eq!(
                mc_engine_set_shift_light(engine, 1, 8_800.0, 9_800.0, 0.18, 1_000.0),
                MC_OK
            );
            assert_eq!(
                mc_engine_set_drive_mode(engine, 2, 0.45, 0.90, 0.30, 0.60),
                MC_OK
            );
            assert_eq!(mc_engine_set_wheelie(engine, 1, 5.0, 3.8), MC_OK);
            assert_eq!(mc_engine_force_manual(engine, 3, 1, -1.0), MC_OK);
            assert_eq!(mc_engine_update_ambient_light(engine, 10.0, 0), MC_OK);
            assert_eq!(mc_engine_trigger_ignition_sweep(engine, 1_000), MC_OK);
            assert_eq!(
                mc_engine_set_shift_light(std::ptr::null_mut(), 1, 0.0, 0.0, 0.0, 0.0),
                MC_ERR_BAD_HANDLE
            );
            mc_engine_destroy(engine);
        }
    }

    /// The C header `static_assert`s these same numbers in C++; a Rust-side
    /// field insert fails here first.
    #[test]
    fn the_c_cluster_input_struct_is_pinned() {
        use core::mem::{align_of, offset_of, size_of};
        assert_eq!(size_of::<McClusterInput>(), 48);
        assert_eq!(align_of::<McClusterInput>(), 8);
        assert_eq!(offset_of!(McClusterInput, dt_sec), 0);
        assert_eq!(offset_of!(McClusterInput, true_speed_ms), 8);
        assert_eq!(offset_of!(McClusterInput, lean_angle_rad), 16);
        assert_eq!(offset_of!(McClusterInput, load), 24);
        assert_eq!(offset_of!(McClusterInput, ambient_lux), 32);
        assert_eq!(offset_of!(McClusterInput, lights_on), 36);
        assert_eq!(offset_of!(McClusterInput, ignition_on), 40);
        assert_eq!(offset_of!(McClusterInput, telltale_flags), 44);
    }

    #[test]
    fn cluster_step_writes_the_thirty_two_slot_packet() {
        use motocross_core::cluster_packet::{
            CLUSTER_SCHEMA_VERSION, SLOT_BACKLIGHT_IS_NIGHT, SLOT_ODOMETER_TOTAL_KM,
            SLOT_SCHEMA_VERSION, SLOT_TELLTALE_MASK, SLOT_WHEEL_POSITION_0, SLOT_WHEEL_POSITION_6,
        };
        let engine = mc_engine_create();
        assert!(!engine.is_null());
        let mut out = [f64::NAN; CLUSTER_SLOTS];
        for step in 0..400 {
            let input = cluster_input(step);
            // SAFETY: the handle is live and both buffers are sized.
            let rc = unsafe { mc_engine_cluster_step(engine, &input, out.as_mut_ptr(), out.len()) };
            assert_eq!(rc, MC_OK, "cluster step {step} failed with {rc}");
        }
        assert!(out.iter().all(|value| value.is_finite()));
        assert!((out[SLOT_SCHEMA_VERSION] - CLUSTER_SCHEMA_VERSION).abs() < f64::EPSILON);
        // 1 s at 25 m/s is 25 m.
        assert!((out[SLOT_ODOMETER_TOTAL_KM] - 0.025).abs() < 0.005);
        assert!((out[SLOT_BACKLIGHT_IS_NIGHT] - 1.0).abs() < f64::EPSILON);
        assert_ne!(out[SLOT_TELLTALE_MASK] as u32 & (1u32 << 6), 0);
        for (offset, value) in out[SLOT_WHEEL_POSITION_0..=SLOT_WHEEL_POSITION_6]
            .iter()
            .enumerate()
        {
            assert!(
                (0.0..=9.999).contains(value),
                "wheel slot {}",
                SLOT_WHEEL_POSITION_0 + offset
            );
        }
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn a_short_cluster_buffer_is_rejected_and_not_written() {
        let engine = mc_engine_create();
        let input = cluster_input(0);
        let mut out = [7.0f64; CLUSTER_SLOTS - 1];
        // SAFETY: the handle is live; the short buffer is intentional.
        let rc = unsafe { mc_engine_cluster_step(engine, &input, out.as_mut_ptr(), out.len()) };
        assert_eq!(rc, MC_ERR_SHORT_BUFFER);
        assert!(out.iter().all(|value| (*value - 7.0).abs() < f64::EPSILON));
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn cluster_null_pointers_and_foreign_handles_are_rejected() {
        let engine = mc_engine_create();
        let input = cluster_input(0);
        // A live allocation with the wrong magic: checked, never dereferenced
        // as an engine.
        let mut foreign = [0u64; 8];
        let mut out = [0.0f64; CLUSTER_SLOTS];
        // SAFETY: intentionally invalid handles/pointers; the function only
        // inspects them and returns before writing.
        unsafe {
            let fake = foreign.as_mut_ptr() as *mut McEngine;
            assert_eq!(
                mc_engine_cluster_step(fake, &input, out.as_mut_ptr(), out.len()),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(
                mc_engine_cluster_step(engine, std::ptr::null(), out.as_mut_ptr(), out.len()),
                MC_ERR_NULL
            );
            assert_eq!(
                mc_engine_cluster_step(engine, &input, std::ptr::null_mut(), 0),
                MC_ERR_NULL
            );
            assert_eq!(
                mc_engine_cluster_step(
                    std::ptr::null_mut(),
                    std::ptr::null(),
                    std::ptr::null_mut(),
                    0
                ),
                MC_ERR_BAD_HANDLE
            );
            mc_engine_destroy(engine);
        }
    }

    #[test]
    fn hostile_cluster_input_stays_finite_through_the_c_abi() {
        let engine = mc_engine_create();
        let input = McClusterInput {
            dt_sec: f64::NAN,
            true_speed_ms: f64::INFINITY,
            lean_angle_rad: f64::NAN,
            load: f64::NEG_INFINITY,
            ambient_lux: f32::NAN,
            lights_on: 1,
            ignition_on: 1,
            telltale_flags: u32::MAX,
        };
        let mut out = [f64::NAN; CLUSTER_SLOTS];
        // SAFETY: the handle is live and both buffers are sized.
        assert_eq!(
            unsafe { mc_engine_cluster_step(engine, &input, out.as_mut_ptr(), out.len()) },
            MC_OK
        );
        assert!(out.iter().all(|value| value.is_finite()));
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    #[test]
    fn the_same_cluster_stream_produces_the_same_bytes_through_the_c_abi() {
        let a = mc_engine_create();
        let b = mc_engine_create();
        let mut out_a = [0.0f64; CLUSTER_SLOTS];
        let mut out_b = [0.0f64; CLUSTER_SLOTS];
        for step in 0..600 {
            let input = cluster_input(step);
            // SAFETY: both handles are live and both buffers are sized.
            unsafe {
                assert_eq!(
                    mc_engine_cluster_step(a, &input, out_a.as_mut_ptr(), out_a.len()),
                    MC_OK
                );
                assert_eq!(
                    mc_engine_cluster_step(b, &input, out_b.as_mut_ptr(), out_b.len()),
                    MC_OK
                );
            }
            assert_eq!(
                out_a.map(f64::to_bits),
                out_b.map(f64::to_bits),
                "non-deterministic cluster packet at step {step}"
            );
        }
        // SAFETY: both handles are released exactly once.
        unsafe {
            mc_engine_destroy(a);
            mc_engine_destroy(b);
        }
    }

    #[test]
    fn cluster_seed_refuel_and_trip_reset_round_trip() {
        use motocross_core::cluster_packet::{
            SLOT_FUEL_LITRES, SLOT_FUEL_RESERVE, SLOT_ODOMETER_TOTAL_KM, SLOT_ODOMETER_TRIP_A_KM,
        };
        let engine = mc_engine_create();
        // SAFETY: the handle is live.
        unsafe {
            assert_eq!(mc_engine_cluster_seed(engine, 1_000.0, 1.0, 20.0), MC_OK);
        }
        let input = McClusterInput {
            ignition_on: 1,
            ..cluster_input(0)
        };
        let mut out = [0.0f64; CLUSTER_SLOTS];
        for _ in 0..400 {
            // SAFETY: the handle is live and the buffer is sized.
            assert_eq!(
                unsafe { mc_engine_cluster_step(engine, &input, out.as_mut_ptr(), out.len()) },
                MC_OK
            );
        }
        assert!((out[SLOT_ODOMETER_TOTAL_KM] - 1_000.025).abs() < 0.01);
        assert!((out[SLOT_ODOMETER_TRIP_A_KM] - 0.025).abs() < 0.01);
        assert!((out[SLOT_FUEL_RESERVE] - 1.0).abs() < f64::EPSILON);
        assert!(out[SLOT_FUEL_LITRES] < 1.0);

        // SAFETY: the handle is live; invalid ids and null handles are checked.
        unsafe {
            assert_eq!(mc_engine_cluster_reset_trip(engine, 1), MC_OK);
            assert_eq!(mc_engine_cluster_reset_trip(engine, 2), MC_OK);
            assert_eq!(mc_engine_cluster_reset_trip(engine, 3), MC_ERR_ARGUMENT);
            assert_eq!(mc_engine_cluster_reset_trip(engine, 0), MC_ERR_ARGUMENT);
            assert_eq!(
                mc_engine_cluster_reset_trip(std::ptr::null_mut(), 1),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(mc_engine_cluster_refuel(engine, 100.0), MC_OK);
            assert_eq!(
                mc_engine_cluster_refuel(std::ptr::null_mut(), 1.0),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(
                mc_engine_cluster_seed(std::ptr::null_mut(), 0.0, 0.0, 0.0),
                MC_ERR_BAD_HANDLE
            );
        }
        // SAFETY: the handle is live and the buffer is sized.
        assert_eq!(
            unsafe { mc_engine_cluster_step(engine, &input, out.as_mut_ptr(), out.len()) },
            MC_OK
        );
        assert!(out[SLOT_ODOMETER_TRIP_A_KM] < 0.001);
        assert!(out[SLOT_FUEL_LITRES] > 13.99);
        assert!((out[SLOT_FUEL_RESERVE] - 0.0).abs() < f64::EPSILON);
        // SAFETY: released exactly once.
        unsafe { mc_engine_destroy(engine) };
    }
}
