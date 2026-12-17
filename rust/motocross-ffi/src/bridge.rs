//! FAZ 1 bridge surface — spec §5, `MotoCrossBridge`.
//!
//! These symbols are additive: they sit beside the frozen v5.11.0 surface in
//! [`crate`] and are declared in `include/motocross.h` ahead of its layout
//! contract block. The caller owns every output buffer; nothing here allocates.
//!
//! Two groups live in this module. The drivetrain What-If is a pure function of
//! the bike profile and the candidate sprocket pair: no handle, no global. The
//! session symbols — active bike, telemetry snapshot, diagnostics snapshot —
//! borrow the one [`McEngine`] handle created by the frozen surface and re-emit
//! the frame the last [`mc_engine_step`](crate::mc_engine_step) cached, so
//! reading a snapshot never advances the simulation. [`motocross_abi_v1`]
//! publishes the whole set as one versioned table, so a caller resolves it once
//! at load time instead of looking up each symbol by name.
//!
//! The stock baseline is the profile's own
//! `front_sprocket_teeth`/`rear_sprocket_teeth`, matching
//! `EngineCalc.nativeWhatIf`'s `stock_front`/`stock_rear`: the answer is always
//! "versus the setup this bike runs now", so the UI never has to carry a second
//! copy of the current sprockets.

use motocross_core::bike::MAX_GEARS;
use motocross_core::drivetrain::{
    compute_drivetrain_what_if, DrivetrainGeometry, Sprockets, WHATIF_SLOTS,
};
use motocross_core::{JniInputs, TelemetryFrame, TELEMETRY_SLOTS};

use crate::{
    bike_from_c, checked_mut, checked_ref, McBikeConfig, McEngine, MC_ERR_ARGUMENT,
    MC_ERR_BAD_HANDLE, MC_ERR_NULL, MC_ERR_SHORT_BUFFER, MC_OK,
};

/// Number of doubles [`mc_engine_compute_drivetrain_what_if`] writes.
///
/// Exposed as a symbol so Kotlin can size its buffer from the loaded library
/// instead of hard-coding 16 next to a header it does not compile.
#[no_mangle]
pub extern "C" fn mc_engine_drivetrain_what_if_slots() -> usize {
    WHATIF_SLOTS
}

/// Solves the drivetrain What-If for one candidate sprocket pair.
///
/// `bike` supplies both the geometry and the stock sprocket pair;
/// `candidate_front`/`candidate_rear` are the teeth being tried. The answer is
/// written as exactly [`WHATIF_SLOTS`] doubles in the `nativeWhatIf` order:
/// `[gear_count, speed_g1..speed_g8, top_speed, top_speed_delta_pct,
/// torque_delta_pct, cruise_100_rpm, cruise_120_rpm, chain_links_delta,
/// final_ratio]`.
///
/// Returns [`MC_OK`], or [`MC_ERR_NULL`] (`bike` or `out` null),
/// [`MC_ERR_SHORT_BUFFER`] (`out_len < WHATIF_SLOTS`, nothing written), or
/// [`MC_ERR_ARGUMENT`] (a candidate count `<= 0`, nothing written). A profile
/// whose own sprocket pair is degenerate is not an error: the core answers the
/// all-zero pack, which the caller already renders as "no change".
///
/// A `gear_count` outside `1..=MAX_GEARS` is clamped rather than rejected, the
/// same way [`crate::mc_engine_configure_bike`] treats it.
///
/// # Safety
///
/// `bike` must point at a readable [`McBikeConfig`] and `out` at `out_len`
/// writable doubles, both valid for the duration of the call.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_compute_drivetrain_what_if(
    bike: *const McBikeConfig,
    candidate_front: i32,
    candidate_rear: i32,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    if bike.is_null() || out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < WHATIF_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    if candidate_front <= 0 || candidate_rear <= 0 {
        return MC_ERR_ARGUMENT;
    }
    // SAFETY: `bike` is non-null and, by this function's contract, readable for
    // the whole call.
    let config = unsafe { &*bike };
    let gear_count = config.gear_count.clamp(1, MAX_GEARS as i32) as usize;
    let geometry = DrivetrainGeometry {
        primary_ratio: config.primary_reduction_ratio,
        redline_rpm: config.redline_rpm,
        tire_width_mm: config.rear_tire_width_mm,
        tire_aspect_percent: config.rear_tire_aspect_percent,
        rim_inch: config.rear_tire_rim_inch,
        squish: config.rear_tire_squish_factor,
    };
    let packed = compute_drivetrain_what_if(
        &geometry,
        Sprockets::new(config.front_sprocket_teeth, config.rear_sprocket_teeth),
        Sprockets::new(candidate_front, candidate_rear),
        &config.gear_ratios[..gear_count],
    )
    .pack();
    // SAFETY: `out` is non-null and `out_len >= WHATIF_SLOTS`, so the slice lies
    // inside the caller's buffer; `packed` is exactly that long.
    let slots = unsafe { std::slice::from_raw_parts_mut(out, WHATIF_SLOTS) };
    slots.copy_from_slice(&packed);
    MC_OK
}

/// Version of the diagnostics pack, written into slot 0 of every pack.
///
/// A reader checks slot 0 before reading the rest, so a later pack layout can
/// grow without the Kotlin side guessing which one it got.
pub const DIAG_VERSION: f64 = 1.0;

/// Number of doubles [`mc_engine_get_diagnostics_snapshot`] writes.
///
/// The pack covers the diagnostic half of the cached frame plus the session
/// step counter; the display half (gear ratios, tire radius and the rest) is
/// already in the telemetry pack.
pub const DIAG_SLOTS: usize = 16;

/// Version of the [`McAbiV1`] table layout.
///
/// This versions the table itself, not the frozen symbol surface
/// ([`crate::MC_API_VERSION`]) and not either pack schema
/// ([`crate::MC_API_VERSION`] is the symbol surface; [`DIAG_VERSION`] is the
/// diagnostics schema).
pub const MC_ABI_VERSION: u32 = 1;

/// Packs the diagnostics snapshot out of the cached session.
///
/// Slot order:
///
/// | slot | meaning |
/// | ---- | ------- |
/// | 0 | [`DIAG_VERSION`] |
/// | 1 | `mc_engine_step` calls since this bike was loaded |
/// | 2 | current gear |
/// | 3 | gear confidence |
/// | 4 | normalized rpm ratio |
/// | 5 | estimated wheel hp |
/// | 6 | estimated wheel torque, Nm |
/// | 7 | max wheelie angle, deg |
/// | 8 | longest wheelie duration, s |
/// | 9 | longest wheelie distance, m |
/// | 10 | ignition boot phase code |
/// | 11 | night mode factor |
/// | 12 | traction control active |
/// | 13 | neutral |
/// | 14 | clutch pulled |
/// | 15 | transmission state code |
///
/// Booleans are `1.0`/`0.0` so the pack stays a plain `double[]`. Pure and
/// allocation-free, like the telemetry re-pack it sits beside.
fn diagnostics_pack(engine: &McEngine) -> [f64; DIAG_SLOTS] {
    let frame = &engine.last_frame;
    [
        DIAG_VERSION,
        engine.step_count as f64,
        f64::from(frame.current_gear),
        frame.gear_confidence,
        frame.normalized_rpm_ratio,
        frame.estimated_wheel_hp,
        frame.estimated_wheel_torque_nm,
        frame.max_wheelie_angle_deg,
        frame.longest_wheelie_duration_sec,
        frame.longest_wheelie_distance_meters,
        f64::from(frame.ignition_boot_phase_code),
        f64::from(frame.night_mode_factor),
        if frame.traction_control_active {
            1.0
        } else {
            0.0
        },
        if frame.is_neutral { 1.0 } else { 0.0 },
        if frame.is_clutch_pulled { 1.0 } else { 0.0 },
        f64::from(frame.transmission_state_code),
    ]
}

/// Number of doubles [`mc_engine_get_diagnostics_snapshot`] writes.
///
/// Exposed like the other `*_slots` symbols so Kotlin sizes its buffer from
/// the loaded library instead of hard-coding 16.
#[no_mangle]
pub extern "C" fn mc_engine_diagnostics_slots() -> usize {
    DIAG_SLOTS
}

/// Loads a new bike profile into a live session.
///
/// Recalibrates the ECU from `cfg` with the same clamps
/// [`crate::mc_engine_configure_bike`] applies, resizes the cluster tank to
/// `tank_capacity_l` litres (the bike profile carries no fuel field), then
/// clears the cached frame and the step counter so a snapshot taken after the
/// swap can never mix two bikes. Every argument is validated before the first
/// mutation, so a rejected call leaves the engine exactly as it was.
///
/// Returns [`MC_OK`], [`MC_ERR_BAD_HANDLE`] (null or stale `engine`),
/// [`MC_ERR_NULL`] (`cfg` null), or [`MC_ERR_ARGUMENT`] (`tank_capacity_l`
/// not finite or `<= 0.0`).
///
/// # Safety
///
/// `engine` must be a live handle and `cfg` must point at a readable
/// [`McBikeConfig`], both valid for the duration of the call.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_set_active_bike(
    engine: *mut McEngine,
    cfg: *const McBikeConfig,
    tank_capacity_l: f64,
) -> i32 {
    // SAFETY: `checked_mut` validates the handle before anything is touched.
    let Some(engine) = (unsafe { checked_mut(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if cfg.is_null() {
        return MC_ERR_NULL;
    }
    if tank_capacity_l <= 0.0 || !tank_capacity_l.is_finite() {
        return MC_ERR_ARGUMENT;
    }
    // SAFETY: `cfg` is non-null and, by this function's contract, readable for
    // the whole call.
    let config = unsafe { &*cfg };
    engine.ecu.set_bike_config(bike_from_c(config));
    engine.cluster.set_tank_capacity(tank_capacity_l);
    engine.last_frame = TelemetryFrame::default();
    engine.last_inputs = JniInputs::default();
    engine.step_count = 0;
    MC_OK
}

/// Re-emits the telemetry frame the last [`crate::mc_engine_step`] produced.
///
/// Writes exactly [`TELEMETRY_SLOTS`] doubles in the same slot order as
/// `mc_engine_step`, sized by [`crate::mc_engine_telemetry_slots`]. The cached
/// frame and the inputs that produced it are both stored, because several
/// slots come from those inputs rather than from the frame. Reading a snapshot
/// never advances the simulation.
///
/// Returns [`MC_OK`], [`MC_ERR_BAD_HANDLE`] (null or stale `engine`),
/// [`MC_ERR_NULL`] (`out` null), or [`MC_ERR_SHORT_BUFFER`]
/// (`out_len < TELEMETRY_SLOTS`, nothing written).
///
/// # Safety
///
/// `engine` must be a live handle and `out` must point at `out_len` writable
/// doubles, both valid for the duration of the call.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_get_telemetry_snapshot(
    engine: *const McEngine,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    // SAFETY: `checked_ref` validates the handle before anything is read.
    let Some(engine) = (unsafe { checked_ref(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < TELEMETRY_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    // SAFETY: `out` is non-null and `out_len >= TELEMETRY_SLOTS`, so the slice
    // lies inside the caller's buffer; `write_jni` writes exactly that many
    // slots.
    let slots = unsafe { std::slice::from_raw_parts_mut(out, TELEMETRY_SLOTS) };
    if engine.last_frame.write_jni(&engine.last_inputs, slots) {
        MC_OK
    } else {
        MC_ERR_SHORT_BUFFER
    }
}

/// Writes the [`DIAG_SLOTS`]-slot diagnostics pack for the cached session.
///
/// Slot 0 is [`DIAG_VERSION`] and slot 1 counts `mc_engine_step` calls since
/// the bike was loaded; the rest of the order is documented on
/// [`diagnostics_pack`]. Every slot is finite. Like the telemetry snapshot this
/// is a pure re-pack and does not advance the simulation.
///
/// Returns [`MC_OK`], [`MC_ERR_BAD_HANDLE`] (null or stale `engine`),
/// [`MC_ERR_NULL`] (`out` null), or [`MC_ERR_SHORT_BUFFER`]
/// (`out_len < DIAG_SLOTS`, nothing written).
///
/// # Safety
///
/// `engine` must be a live handle and `out` must point at `out_len` writable
/// doubles, both valid for the duration of the call.
#[no_mangle]
pub unsafe extern "C" fn mc_engine_get_diagnostics_snapshot(
    engine: *const McEngine,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    // SAFETY: `checked_ref` validates the handle before anything is read.
    let Some(engine) = (unsafe { checked_ref(engine) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < DIAG_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    let packed = diagnostics_pack(engine);
    // SAFETY: `out` is non-null and `out_len >= DIAG_SLOTS`, so the slice lies
    // inside the caller's buffer; `packed` is exactly that long.
    let slots = unsafe { std::slice::from_raw_parts_mut(out, DIAG_SLOTS) };
    slots.copy_from_slice(&packed);
    MC_OK
}

/// The FAZ 1 entry points as one immutable, versioned table.
///
/// A caller resolves [`motocross_abi_v1`] once, checks `abi_version` and
/// `struct_size` against its own build, then reaches the session symbols
/// without a per-symbol lookup. The table never changes at runtime and grows
/// only by appending fields to a new `McAbiV2`; the offsets below are frozen
/// for [`MC_ABI_VERSION`].
///
/// Layout: four `u32` header words, then one `usize` and five pointers, so the
/// struct is 64 bytes on 64-bit targets and 40 bytes on 32-bit ones. It holds
/// no floats, which keeps it `Sync` and free of comparison ambiguity.
#[repr(C)]
pub struct McAbiV1 {
    /// Table layout version: [`MC_ABI_VERSION`].
    pub abi_version: u32,
    /// `size_of::<McAbiV1>()`, so a caller built against a newer table detects
    /// what it is talking to before reading past it.
    pub struct_size: u32,
    /// Frozen symbol surface: [`crate::MC_API_VERSION`].
    pub api_version: u32,
    /// Zero. Keeps the pointers 8-byte aligned on 64-bit targets.
    pub reserved: u32,
    /// [`WHATIF_SLOTS`].
    pub drivetrain_what_if_slots: usize,
    /// [`mc_engine_compute_drivetrain_what_if`].
    pub compute_drivetrain_what_if:
        unsafe extern "C" fn(*const McBikeConfig, i32, i32, *mut f64, usize) -> i32,
    /// [`mc_engine_set_active_bike`].
    pub set_active_bike: unsafe extern "C" fn(*mut McEngine, *const McBikeConfig, f64) -> i32,
    /// [`mc_engine_get_telemetry_snapshot`].
    pub get_telemetry_snapshot: unsafe extern "C" fn(*const McEngine, *mut f64, usize) -> i32,
    /// [`mc_engine_get_diagnostics_snapshot`].
    pub get_diagnostics_snapshot: unsafe extern "C" fn(*const McEngine, *mut f64, usize) -> i32,
    /// [`mc_engine_diagnostics_slots`].
    pub diagnostics_slots: extern "C" fn() -> usize,
}

/// The single table [`motocross_abi_v1`] hands out.
///
/// Built from constant function items and integers, so it lives in read-only
/// memory and needs no initialization or teardown.
static ABI_V1: McAbiV1 = McAbiV1 {
    abi_version: MC_ABI_VERSION,
    struct_size: core::mem::size_of::<McAbiV1>() as u32,
    api_version: crate::MC_API_VERSION,
    reserved: 0,
    drivetrain_what_if_slots: WHATIF_SLOTS,
    compute_drivetrain_what_if: mc_engine_compute_drivetrain_what_if,
    set_active_bike: mc_engine_set_active_bike,
    get_telemetry_snapshot: mc_engine_get_telemetry_snapshot,
    get_diagnostics_snapshot: mc_engine_get_diagnostics_snapshot,
    diagnostics_slots: mc_engine_diagnostics_slots,
};

/// Returns the FAZ 1 ABI table.
///
/// The pointer is valid for the lifetime of the process and must never be
/// freed. Read `abi_version` and `struct_size` first; both are frozen for
/// [`MC_ABI_VERSION`].
#[no_mangle]
pub extern "C" fn motocross_abi_v1() -> *const McAbiV1 {
    &ABI_V1
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{
        mc_engine_cluster_step, mc_engine_create_with_bike, mc_engine_destroy, mc_engine_step,
        McClusterInput, McStepInput,
    };
    use motocross_core::cluster_packet::{CLUSTER_SLOTS, SLOT_FUEL_LITRES};

    fn profile() -> McBikeConfig {
        McBikeConfig::default()
    }

    /// The v6 reference drivetrain the core pins, laid over a full C config.
    ///
    /// Only the drivetrain fields differ from [`McBikeConfig::default`]; the
    /// tire size that profile runs (150/60-17) is already the default one.
    fn with_v6_drivetrain(mut config: McBikeConfig) -> McBikeConfig {
        config.front_sprocket_teeth = 13;
        config.rear_sprocket_teeth = 45;
        config.primary_reduction_ratio = 2.0;
        config.redline_rpm = 11_000.0;
        config.rear_tire_squish_factor = 0.92;
        config.gear_count = 6;
        config.gear_ratios = [2.923, 2.062, 1.545, 1.3, 1.15, 1.045, 0.0, 0.0];
        config
    }

    /// Runs the symbol and returns the packet, asserting the success code.
    fn what_if(config: &McBikeConfig, front: i32, rear: i32) -> [f64; WHATIF_SLOTS] {
        let mut out = [f64::NAN; WHATIF_SLOTS];
        // SAFETY: `config` is a live local and `out` has WHATIF_SLOTS slots.
        let rc = unsafe {
            mc_engine_compute_drivetrain_what_if(config, front, rear, out.as_mut_ptr(), out.len())
        };
        assert_eq!(rc, MC_OK);
        out
    }

    #[test]
    fn the_slots_symbol_matches_the_core() {
        assert_eq!(mc_engine_drivetrain_what_if_slots(), WHATIF_SLOTS);
        assert_eq!(mc_engine_drivetrain_what_if_slots(), 16);
    }

    #[test]
    fn null_pointers_are_rejected_before_anything_else() {
        let config = profile();
        let mut out = [0.0f64; WHATIF_SLOTS];
        // SAFETY: null is deliberately passed for `bike`; `out` is valid.
        let null_bike = unsafe {
            mc_engine_compute_drivetrain_what_if(
                std::ptr::null(),
                14,
                48,
                out.as_mut_ptr(),
                out.len(),
            )
        };
        assert_eq!(null_bike, MC_ERR_NULL);
        // SAFETY: `config` is live; null is deliberately passed for `out`.
        let null_out = unsafe {
            mc_engine_compute_drivetrain_what_if(
                &config,
                14,
                48,
                std::ptr::null_mut(),
                WHATIF_SLOTS,
            )
        };
        assert_eq!(null_out, MC_ERR_NULL);
    }

    #[test]
    fn a_short_buffer_is_rejected_without_writing() {
        let config = profile();
        let mut out = [f64::NAN; WHATIF_SLOTS];
        // SAFETY: `out` really has WHATIF_SLOTS slots; the length says one less.
        let rc = unsafe {
            mc_engine_compute_drivetrain_what_if(
                &config,
                14,
                48,
                out.as_mut_ptr(),
                WHATIF_SLOTS - 1,
            )
        };
        assert_eq!(rc, MC_ERR_SHORT_BUFFER);
        assert!(out.iter().all(|slot| slot.is_nan()));
    }

    #[test]
    fn a_non_positive_candidate_is_an_argument_error() {
        let config = profile();
        let mut out = [f64::NAN; WHATIF_SLOTS];
        for (front, rear) in [(0, 48), (14, 0), (-1, 48), (14, -3)] {
            // SAFETY: `config` is live and `out` has WHATIF_SLOTS slots.
            let rc = unsafe {
                mc_engine_compute_drivetrain_what_if(
                    &config,
                    front,
                    rear,
                    out.as_mut_ptr(),
                    out.len(),
                )
            };
            assert_eq!(rc, MC_ERR_ARGUMENT, "front {front} rear {rear}");
            assert!(out.iter().all(|slot| slot.is_nan()));
        }
    }

    #[test]
    fn the_v6_profile_packs_the_v6_numbers() {
        let config = with_v6_drivetrain(profile());
        assert_eq!(config.front_sprocket_teeth, 13);
        assert_eq!(config.rear_sprocket_teeth, 45);
        let packed = what_if(&config, 13, 45);
        let gear_count = packed[0];
        assert!((gear_count - config.gear_count as f64).abs() < 0.5);
        let top_speed = packed[9];
        assert!((top_speed - 161.3).abs() < 0.5, "top speed {top_speed}");
        let cruise_100 = packed[12];
        assert!((cruise_100 - 6819.0).abs() < 5.0, "cruise 100 {cruise_100}");
        // Same pair as the profile: no change on either delta.
        assert!(packed[10].abs() < 1e-9, "top speed delta {}", packed[10]);
        assert!(packed[11].abs() < 1e-9, "torque delta {}", packed[11]);
        let final_ratio = packed[15];
        assert!((final_ratio - 45.0 / 13.0).abs() < 1e-12);
    }

    #[test]
    fn the_candidate_is_measured_against_the_profile_pair() {
        let config = profile();
        assert_eq!(config.front_sprocket_teeth, 15);
        assert_eq!(config.rear_sprocket_teeth, 45);
        // One tooth up front against the profile's own 15/45: taller gearing.
        let packed = what_if(&config, 16, 45);
        assert!(packed[10] > 0.0, "taller gearing raises top speed");
        assert!(packed[11] < 0.0, "taller gearing costs torque");
        let final_ratio = packed[15];
        assert!((final_ratio - 45.0 / 16.0).abs() < 1e-12);
        // Chain links: (+1 front, +0 rear) halves to +0.5.
        assert!((packed[14] - 0.5).abs() < 1e-9, "links {}", packed[14]);
    }

    #[test]
    fn a_bad_gear_count_is_clamped_not_sliced_past() {
        let mut config = profile();
        config.gear_count = 0;
        let packed = what_if(&config, 13, 45);
        assert!((packed[0] - 1.0).abs() < 0.5, "gears {}", packed[0]);
        config.gear_count = 99;
        let packed = what_if(&config, 13, 45);
        assert!(
            (packed[0] - MAX_GEARS as f64).abs() < 0.5,
            "gears {}",
            packed[0]
        );
    }

    #[test]
    fn a_degenerate_stock_pair_is_a_zero_answer_not_an_error() {
        let mut config = profile();
        config.front_sprocket_teeth = 0;
        let packed = what_if(&config, 14, 48);
        assert_eq!(packed, [0.0f64; WHATIF_SLOTS]);
    }

    /// Creates a session for `config`, panicking if the bridge refuses it.
    fn engine_with(config: &McBikeConfig) -> *mut McEngine {
        // SAFETY: `config` is a live local for the duration of this call.
        let engine = unsafe { mc_engine_create_with_bike(config) };
        assert!(!engine.is_null());
        engine
    }

    /// Destroys a session created by [`engine_with`].
    fn destroy(engine: *mut McEngine) {
        // SAFETY: `engine` came from `engine_with` and is destroyed exactly once.
        unsafe { mc_engine_destroy(engine) };
    }

    /// Runs one default step and returns the packet it wrote.
    fn step(engine: *mut McEngine) -> [f64; TELEMETRY_SLOTS] {
        let input = McStepInput::default();
        let mut out = [f64::NAN; TELEMETRY_SLOTS];
        // SAFETY: `engine` is live, `input` and `out` are locals of the right size.
        let rc = unsafe { mc_engine_step(engine, &input, out.as_mut_ptr(), out.len()) };
        assert_eq!(rc, MC_OK);
        out
    }

    /// Reads the telemetry snapshot without stepping the session.
    fn snapshot(engine: *const McEngine) -> [f64; TELEMETRY_SLOTS] {
        let mut out = [f64::NAN; TELEMETRY_SLOTS];
        // SAFETY: `engine` is live and `out` is a local of the right size.
        let rc = unsafe { mc_engine_get_telemetry_snapshot(engine, out.as_mut_ptr(), out.len()) };
        assert_eq!(rc, MC_OK);
        out
    }

    /// Reads the diagnostics snapshot without stepping the session.
    fn diagnostics(engine: *const McEngine) -> [f64; DIAG_SLOTS] {
        let mut out = [f64::NAN; DIAG_SLOTS];
        // SAFETY: `engine` is live and `out` is a local of the right size.
        let rc = unsafe { mc_engine_get_diagnostics_snapshot(engine, out.as_mut_ptr(), out.len()) };
        assert_eq!(rc, MC_OK);
        out
    }

    /// Steps the cluster once and returns the fuel level it reports.
    fn fuel_litres(engine: *mut McEngine) -> f64 {
        let input = McClusterInput::default();
        let mut out = [f64::NAN; CLUSTER_SLOTS];
        // SAFETY: `engine` is live, `input` and `out` are locals of the right size.
        let rc = unsafe { mc_engine_cluster_step(engine, &input, out.as_mut_ptr(), out.len()) };
        assert_eq!(rc, MC_OK);
        out[SLOT_FUEL_LITRES]
    }

    /// The telemetry pack a fresh session emits before any step.
    fn default_pack() -> [f64; TELEMETRY_SLOTS] {
        let frame = TelemetryFrame::default();
        let inputs = JniInputs::default();
        let mut out = [f64::NAN; TELEMETRY_SLOTS];
        assert!(frame.write_jni(&inputs, &mut out));
        out
    }

    /// Asserts both packs hold the same doubles, comparing raw bits.
    fn assert_same_pack(left: &[f64], right: &[f64]) {
        assert_eq!(left.len(), right.len());
        for (index, (a, b)) in left.iter().zip(right).enumerate() {
            assert_eq!(a.to_bits(), b.to_bits(), "slot {index}: {a} vs {b}");
        }
    }

    #[test]
    fn the_abi_table_reports_its_own_layout() {
        let config = with_v6_drivetrain(profile());
        // SAFETY: `motocross_abi_v1` returns a process-lifetime static.
        let table = unsafe { &*motocross_abi_v1() };
        assert_eq!(table.abi_version, MC_ABI_VERSION);
        assert_eq!(table.struct_size as usize, core::mem::size_of::<McAbiV1>());
        let expected_size = if cfg!(target_pointer_width = "64") {
            64
        } else {
            40
        };
        assert_eq!(table.struct_size as usize, expected_size);
        assert_eq!(table.api_version, crate::MC_API_VERSION);
        assert_eq!(table.reserved, 0);
        assert_eq!(table.drivetrain_what_if_slots, WHATIF_SLOTS);
        assert_eq!((table.diagnostics_slots)(), DIAG_SLOTS);

        let mut through_table = [f64::NAN; WHATIF_SLOTS];
        // SAFETY: `config` is live and the entry carries the symbol's contract.
        let rc = unsafe {
            (table.compute_drivetrain_what_if)(
                &config,
                14,
                48,
                through_table.as_mut_ptr(),
                through_table.len(),
            )
        };
        assert_eq!(rc, MC_OK);
        assert_same_pack(&through_table, &what_if(&config, 14, 48));
    }

    #[test]
    fn a_snapshot_before_the_first_step_is_the_default_pack() {
        let engine = engine_with(&profile());
        assert_same_pack(&snapshot(engine), &default_pack());
        let diag = diagnostics(engine);
        assert_eq!(diag[0].to_bits(), DIAG_VERSION.to_bits());
        assert_eq!(diag[1].to_bits(), 0.0f64.to_bits());
        destroy(engine);
    }

    #[test]
    fn a_telemetry_snapshot_repeats_the_last_step() {
        let engine = engine_with(&profile());
        let stepped = step(engine);
        let first = snapshot(engine);
        let second = snapshot(engine);
        assert_same_pack(&first, &stepped);
        assert_same_pack(&second, &stepped);
        let diag = diagnostics(engine);
        assert_eq!(diag[0].to_bits(), DIAG_VERSION.to_bits());
        assert_eq!(diag[1].to_bits(), 1.0f64.to_bits());
        destroy(engine);
    }

    #[test]
    fn set_active_bike_resizes_the_tank_and_restarts_the_session() {
        let engine = engine_with(&profile());
        step(engine);
        step(engine);
        assert_eq!(diagnostics(engine)[1].to_bits(), 2.0f64.to_bits());
        assert!((fuel_litres(engine) - 14.0).abs() < 0.05);

        let config = with_v6_drivetrain(profile());
        // SAFETY: `engine` is live and `config` is a live local.
        let rc = unsafe { mc_engine_set_active_bike(engine, &config, 9.5) };
        assert_eq!(rc, MC_OK);

        assert!((fuel_litres(engine) - 9.5).abs() < 0.05);
        assert_same_pack(&snapshot(engine), &default_pack());
        assert_eq!(diagnostics(engine)[1].to_bits(), 0.0f64.to_bits());
        step(engine);
        assert_eq!(diagnostics(engine)[1].to_bits(), 1.0f64.to_bits());
        destroy(engine);
    }

    #[test]
    fn set_active_bike_rejects_a_bad_tank_before_touching_the_engine() {
        let engine = engine_with(&profile());
        let config = profile();
        for tank in [0.0, -1.0, f64::NAN, f64::INFINITY, f64::NEG_INFINITY] {
            // SAFETY: `engine` is live and `config` is a live local.
            let rc = unsafe { mc_engine_set_active_bike(engine, &config, tank) };
            assert_eq!(rc, MC_ERR_ARGUMENT, "tank {tank}");
        }
        // SAFETY: null is deliberately passed for `cfg`; `engine` is live.
        let no_config = unsafe { mc_engine_set_active_bike(engine, std::ptr::null(), 9.5) };
        assert_eq!(no_config, MC_ERR_NULL);
        // SAFETY: null is deliberately passed for `engine`.
        let no_engine = unsafe { mc_engine_set_active_bike(std::ptr::null_mut(), &config, 9.5) };
        assert_eq!(no_engine, MC_ERR_BAD_HANDLE);
        assert!((fuel_litres(engine) - 14.0).abs() < 0.05);
        destroy(engine);
    }

    #[test]
    fn session_snapshots_reject_a_short_buffer_without_writing() {
        let engine = engine_with(&profile());

        let mut telemetry = [f64::NAN; TELEMETRY_SLOTS];
        // SAFETY: `engine` is live and the short length is deliberate; the
        // symbol must refuse before it writes.
        let short_telemetry = unsafe {
            mc_engine_get_telemetry_snapshot(engine, telemetry.as_mut_ptr(), TELEMETRY_SLOTS - 1)
        };
        assert_eq!(short_telemetry, MC_ERR_SHORT_BUFFER);
        assert!(telemetry.iter().all(|slot| slot.is_nan()));

        let mut diag = [f64::NAN; DIAG_SLOTS];
        // SAFETY: as above, with a `DIAG_SLOTS` buffer.
        let short_diag = unsafe {
            mc_engine_get_diagnostics_snapshot(engine, diag.as_mut_ptr(), DIAG_SLOTS - 1)
        };
        assert_eq!(short_diag, MC_ERR_SHORT_BUFFER);
        assert!(diag.iter().all(|slot| slot.is_nan()));

        // SAFETY: null is deliberately passed for `out`; `engine` is live.
        let no_out = unsafe {
            mc_engine_get_telemetry_snapshot(engine, std::ptr::null_mut(), TELEMETRY_SLOTS)
        };
        assert_eq!(no_out, MC_ERR_NULL);
        // SAFETY: null is deliberately passed for `engine`.
        let no_handle = unsafe {
            mc_engine_get_diagnostics_snapshot(std::ptr::null(), diag.as_mut_ptr(), diag.len())
        };
        assert_eq!(no_handle, MC_ERR_BAD_HANDLE);
        destroy(engine);
    }
}
