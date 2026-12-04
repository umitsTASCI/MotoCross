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
//! `-3` invalid or destroyed handle.

#![deny(unsafe_op_in_unsafe_fn)]
#![deny(clippy::float_cmp)]

use motocross_core::bike::MAX_GEARS;
use motocross_core::{
    BikeConfig, CeilingMode, DriveWindow, Ecu, JniInputs, ShiftLightConfig, TransmissionType,
    WheelieSettings, TELEMETRY_SLOTS,
};

pub const MC_OK: i32 = 0;
pub const MC_ERR_NULL: i32 = -1;
pub const MC_ERR_SHORT_BUFFER: i32 = -2;
pub const MC_ERR_BAD_HANDLE: i32 = -3;

pub const MC_API_VERSION: u32 = 1;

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

/// Opaque to C. The magic value turns a stale pointer into `MC_ERR_BAD_HANDLE`
/// instead of undefined behaviour (as long as the allocation is still mapped).
pub struct McEngine {
    magic: u64,
    ecu: Ecu,
}

impl McEngine {
    fn new(bike: BikeConfig) -> Self {
        Self {
            magic: MAGIC,
            ecu: Ecu::new(bike),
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

    #[test]
    fn the_abi_reports_the_real_pack_size() {
        assert_eq!(mc_engine_api_version(), 1);
        assert_eq!(mc_engine_telemetry_slots(), 46);
        assert_eq!(mc_engine_telemetry_slots(), TELEMETRY_SLOTS);
        assert_eq!(mc_engine_bike_config_size(), 536);
        assert_eq!(
            mc_engine_bike_config_size(),
            core::mem::size_of::<McBikeConfig>()
        );
        assert_eq!(
            mc_engine_step_input_size(),
            core::mem::size_of::<McStepInput>()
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
}
