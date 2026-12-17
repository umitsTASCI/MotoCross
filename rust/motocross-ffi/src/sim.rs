//! C23 simulation, macro & replay bridge (`mc_sim_*`, `MC_API_VERSION = 5`).

use motocross_core::gpx::TurnDirection;
use motocross_core::BikeConfig;
use motocross_sim::{
    Controls, MacroFrame, MacroKind, MacroRunner, ReplayPlayer, ReplaySpeed, Sim, SimState,
    Surface, STEP_DT,
};

use crate::{
    bike_from_c, McBikeConfig, MC_ERR_ARGUMENT, MC_ERR_BAD_HANDLE, MC_ERR_NULL,
    MC_ERR_SHORT_BUFFER, MC_OK,
};

const SIM_MAGIC: u64 = 0x4d43_5349_4d5f_5635; // "MCSIM_V5"

pub const SIM_FRAME_SLOTS: usize = 15;
pub const SIM_MACRO_FRAME_SLOTS: usize = 18;
pub const SIM_REPLAY_STATE_SLOTS: usize = 6;
pub const SIM_MAX_ADVANCE_S: f64 = 0.25;

enum SimMode {
    Manual,
    Macro(Box<MacroRunner>),
    Replay(ReplayPlayer),
}

pub struct McSim {
    magic: u64,
    bike: BikeConfig,
    enabled: bool,
    sim: Sim,
    mode: SimMode,
    accum_s: f64,
}

impl McSim {
    fn new(bike: BikeConfig) -> Self {
        let bike = bike.sanitized();
        let sim = Sim::new(bike.clone());
        Self {
            magic: SIM_MAGIC,
            bike,
            enabled: true,
            sim,
            mode: SimMode::Manual,
            accum_s: 0.0,
        }
    }

    fn step_once(&mut self) {
        if !self.enabled {
            return;
        }
        match &mut self.mode {
            SimMode::Manual => self.sim.step(),
            SimMode::Macro(runner) => {
                runner.step();
            }
            SimMode::Replay(player) => {
                player.step();
            }
        }
    }

    fn current_state(&self) -> SimState {
        match &self.mode {
            SimMode::Manual => self.sim.state(),
            SimMode::Macro(runner) => runner.frame().sim,
            SimMode::Replay(player) => player.frame().unwrap_or_default(),
        }
    }
}

// SAFETY: helper is private; public entry points document handle validity.
unsafe fn checked_sim_mut<'a>(sim: *mut McSim) -> Option<&'a mut McSim> {
    if sim.is_null() {
        return None;
    }
    // SAFETY: caller guarantees `sim` points to a live, exclusively borrowed `McSim`.
    let handle = unsafe { &mut *sim };
    if handle.magic != SIM_MAGIC {
        return None;
    }
    Some(handle)
}

// SAFETY: helper is private; public entry points document handle validity.
unsafe fn checked_sim_ref<'a>(sim: *const McSim) -> Option<&'a McSim> {
    if sim.is_null() {
        return None;
    }
    // SAFETY: caller guarantees `sim` points to a live `McSim` for this call.
    let handle = unsafe { &*sim };
    if handle.magic != SIM_MAGIC {
        return None;
    }
    Some(handle)
}

fn finite_or_zero(v: f64) -> f64 {
    if v.is_finite() {
        v
    } else {
        0.0
    }
}

fn pack_sim_state(s: &SimState) -> [f64; SIM_FRAME_SLOTS] {
    [
        s.time_s,
        s.speed_ms,
        s.rpm,
        f64::from(s.gear),
        s.lean_rad,
        s.pitch_rad,
        s.heading_rad,
        s.x_m,
        s.y_m,
        s.odometer_m,
        s.accel_ms2,
        s.effective_radius_mm,
        if s.wheelie { 1.0 } else { 0.0 },
        if s.stoppie { 1.0 } else { 0.0 },
        if s.crashed { 1.0 } else { 0.0 },
    ]
}

fn maneuver_code(frame: &MacroFrame) -> i32 {
    if frame.arrived {
        3
    } else {
        match frame.maneuver {
            TurnDirection::Straight => 0,
            TurnDirection::Left => 1,
            TurnDirection::Right => 2,
        }
    }
}

fn pack_macro_frame(f: &MacroFrame) -> [f64; SIM_MACRO_FRAME_SLOTS] {
    [
        f64::from(f.kind.code()),
        f.time_s,
        f.duration_s,
        f.progress,
        if f.finished { 1.0 } else { 0.0 },
        f.sim.speed_ms,
        f.sim.rpm,
        f64::from(f.sim.gear),
        f.sim.lean_rad,
        f.coolant_temp_c,
        if f.is_cold_engine { 1.0 } else { 0.0 },
        f.virtual_redline_ratio,
        f.virtual_redline_rpm,
        f64::from(f.warnings.bits()),
        f64::from(maneuver_code(f)),
        f.distance_m,
        f64::from(f.ice_state.code()),
        f64::from(f.countdown_s_left),
    ]
}

fn unpack_sim_state(chunk: &[f64; SIM_FRAME_SLOTS]) -> SimState {
    let gear_raw = finite_or_zero(chunk[3]).round();
    SimState {
        time_s: finite_or_zero(chunk[0]).max(0.0),
        speed_ms: finite_or_zero(chunk[1]).max(0.0),
        rpm: finite_or_zero(chunk[2]).max(0.0),
        gear: gear_raw.clamp(0.0, 8.0) as u8,
        lean_rad: finite_or_zero(chunk[4]),
        pitch_rad: finite_or_zero(chunk[5]),
        heading_rad: finite_or_zero(chunk[6]),
        x_m: finite_or_zero(chunk[7]),
        y_m: finite_or_zero(chunk[8]),
        odometer_m: finite_or_zero(chunk[9]).max(0.0),
        accel_ms2: finite_or_zero(chunk[10]),
        effective_radius_mm: finite_or_zero(chunk[11]).max(0.0),
        wheelie: finite_or_zero(chunk[12]) >= 0.5,
        stoppie: finite_or_zero(chunk[13]) >= 0.5,
        crashed: finite_or_zero(chunk[14]) >= 0.5,
    }
}

#[no_mangle]
pub extern "C" fn mc_sim_create() -> *mut McSim {
    Box::into_raw(Box::new(McSim::new(BikeConfig::default())))
}

/// # Safety
/// `cfg` must be null or point to a valid [`McBikeConfig`]. Release once with [`mc_sim_destroy`].
#[no_mangle]
pub unsafe extern "C" fn mc_sim_create_with_bike(cfg: *const McBikeConfig) -> *mut McSim {
    let bike = if cfg.is_null() {
        BikeConfig::default()
    } else {
        // SAFETY: caller guarantees `cfg` is readable for this call.
        bike_from_c(unsafe { &*cfg })
    };
    Box::into_raw(Box::new(McSim::new(bike)))
}

/// # Safety
/// `sim` must be null or a pointer returned by `mc_sim_create*` and never used afterwards.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_destroy(sim: *mut McSim) {
    if sim.is_null() {
        return;
    }
    // SAFETY: caller guarantees `sim` came from `mc_sim_create*`.
    let live = unsafe { (*sim).magic == SIM_MAGIC };
    if !live {
        return;
    }
    // SAFETY: caller guarantees exclusive ownership on destruction.
    let mut boxed = unsafe { Box::from_raw(sim) };
    boxed.magic = 0;
    drop(boxed);
}

/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_set_enabled(sim: *mut McSim, enabled: i32) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    handle.enabled = enabled != 0;
    if !handle.enabled {
        handle.accum_s = 0.0;
    }
    MC_OK
}

/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_set_controls(
    sim: *mut McSim,
    throttle: f64,
    brake: f64,
    lean: f64,
    gear_up: i32,
    gear_down: i32,
) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    handle.mode = SimMode::Manual;
    handle.sim.set_controls(Controls {
        throttle,
        brake,
        lean,
        gear_up: gear_up != 0,
        gear_down: gear_down != 0,
    });
    MC_OK
}

/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_set_surface(sim: *mut McSim, surface_code: i32) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    let Some(surface) = Surface::from_code(surface_code) else {
        return MC_ERR_ARGUMENT;
    };
    handle.sim.set_surface(surface);
    MC_OK
}

/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_run_macro(sim: *mut McSim, macro_code: i32) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    let Some(kind) = MacroKind::from_code(macro_code) else {
        return MC_ERR_ARGUMENT;
    };
    handle.mode = SimMode::Macro(Box::new(MacroRunner::new(kind, handle.bike.clone())));
    handle.accum_s = 0.0;
    MC_OK
}

/// # Safety
/// `sim` must be a live handle and `recorded_frames` must point to `frame_count * 15` readable doubles.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_start_replay(
    sim: *mut McSim,
    recorded_frames: *const f64,
    frame_count: usize,
) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if recorded_frames.is_null() {
        return MC_ERR_NULL;
    }
    if frame_count == 0 {
        return MC_ERR_ARGUMENT;
    }
    let Some(total_doubles) = frame_count.checked_mul(SIM_FRAME_SLOTS) else {
        return MC_ERR_ARGUMENT;
    };
    // SAFETY: `recorded_frames` is non-null and holds `frame_count * 15` doubles for this call.
    let raw = unsafe { std::slice::from_raw_parts(recorded_frames, total_doubles) };
    let (chunks, _) = raw.as_chunks::<SIM_FRAME_SLOTS>();
    let states: Vec<SimState> = chunks.iter().map(unpack_sim_state).collect();
    let mut player = ReplayPlayer::new(states);
    player.play();
    handle.mode = SimMode::Replay(player);
    handle.accum_s = 0.0;
    MC_OK
}

/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_set_replay_state(
    sim: *mut McSim,
    playing: i32,
    speed_code: i32,
    seek_ratio: f64,
) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    let Some(speed) = ReplaySpeed::from_code(speed_code) else {
        return MC_ERR_ARGUMENT;
    };
    if !seek_ratio.is_finite() {
        return MC_ERR_ARGUMENT;
    }
    let SimMode::Replay(player) = &mut handle.mode else {
        return MC_ERR_ARGUMENT;
    };
    player.set_speed(speed);
    player.set_playing(playing != 0);
    if seek_ratio >= 0.0 {
        player.seek_ratio(seek_ratio);
    }
    MC_OK
}

/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_step(sim: *mut McSim) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    handle.step_once();
    MC_OK
}

/// Advances the simulation by `dt_s` seconds (clamped to `0.25 s`, 100 steps max).
/// Negative or non-finite `dt_s` returns [`MC_ERR_ARGUMENT`].
///
/// # Safety
/// `sim` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_advance(sim: *mut McSim, dt_s: f64) -> i32 {
    // SAFETY: checked_sim_mut validates handle magic.
    let Some(handle) = (unsafe { checked_sim_mut(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if !dt_s.is_finite() || dt_s < 0.0 {
        return MC_ERR_ARGUMENT;
    }
    if !handle.enabled {
        return MC_OK;
    }
    handle.accum_s += dt_s.min(SIM_MAX_ADVANCE_S);
    while handle.accum_s + 1e-12 >= STEP_DT {
        handle.accum_s = (handle.accum_s - STEP_DT).max(0.0);
        handle.step_once();
    }
    MC_OK
}

/// # Safety
/// `sim` must be live and `out` must point to at least `out_len` writable doubles.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_get_frame(sim: *const McSim, out: *mut f64, out_len: usize) -> i32 {
    // SAFETY: checked_sim_ref validates handle magic.
    let Some(handle) = (unsafe { checked_sim_ref(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < SIM_FRAME_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    let packed = pack_sim_state(&handle.current_state());
    // SAFETY: `out` is non-null and holds at least `SIM_FRAME_SLOTS` writable doubles.
    unsafe { std::slice::from_raw_parts_mut(out, SIM_FRAME_SLOTS) }.copy_from_slice(&packed);
    MC_OK
}

/// # Safety
/// `sim` must be live and `out` must point to at least `out_len` writable doubles.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_get_macro_frame(
    sim: *const McSim,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    // SAFETY: checked_sim_ref validates handle magic.
    let Some(handle) = (unsafe { checked_sim_ref(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < SIM_MACRO_FRAME_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    let SimMode::Macro(runner) = &handle.mode else {
        return MC_ERR_ARGUMENT;
    };
    let packed = pack_macro_frame(&runner.frame());
    // SAFETY: `out` is non-null and holds at least `SIM_MACRO_FRAME_SLOTS` writable doubles.
    unsafe { std::slice::from_raw_parts_mut(out, SIM_MACRO_FRAME_SLOTS) }.copy_from_slice(&packed);
    MC_OK
}

/// # Safety
/// `sim` must be live and `out` must point to at least `out_len` writable doubles.
#[no_mangle]
pub unsafe extern "C" fn mc_sim_get_replay_state(
    sim: *const McSim,
    out: *mut f64,
    out_len: usize,
) -> i32 {
    // SAFETY: checked_sim_ref validates handle magic.
    let Some(handle) = (unsafe { checked_sim_ref(sim) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if out.is_null() {
        return MC_ERR_NULL;
    }
    if out_len < SIM_REPLAY_STATE_SLOTS {
        return MC_ERR_SHORT_BUFFER;
    }
    let SimMode::Replay(player) = &handle.mode else {
        return MC_ERR_ARGUMENT;
    };
    let packed = [
        if player.is_playing() { 1.0 } else { 0.0 },
        f64::from(player.speed().code()),
        player.progress(),
        player.elapsed_s(),
        player.duration_s(),
        player.len() as f64,
    ];
    // SAFETY: `out` is non-null and holds at least `SIM_REPLAY_STATE_SLOTS` writable doubles.
    unsafe { std::slice::from_raw_parts_mut(out, SIM_REPLAY_STATE_SLOTS) }.copy_from_slice(&packed);
    MC_OK
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn null_and_forged_handles_and_short_buffers_are_rejected() {
        let null = std::ptr::null_mut();
        let mut buf = [f64::NAN; SIM_MACRO_FRAME_SLOTS];
        // SAFETY: intentionally passing null and short buffers; no invalid dereference occurs.
        unsafe {
            assert_eq!(mc_sim_set_enabled(null, 1), MC_ERR_BAD_HANDLE);
            assert_eq!(
                mc_sim_set_controls(null, 1.0, 0.0, 0.0, 0, 0),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(mc_sim_set_surface(null, 0), MC_ERR_BAD_HANDLE);
            assert_eq!(mc_sim_run_macro(null, 0), MC_ERR_BAD_HANDLE);
            assert_eq!(
                mc_sim_start_replay(null, buf.as_ptr(), 1),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(mc_sim_set_replay_state(null, 1, 1, -1.0), MC_ERR_BAD_HANDLE);
            assert_eq!(mc_sim_step(null), MC_ERR_BAD_HANDLE);
            assert_eq!(mc_sim_advance(null, 0.01), MC_ERR_BAD_HANDLE);
            assert_eq!(
                mc_sim_get_frame(null, buf.as_mut_ptr(), 15),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(
                mc_sim_get_macro_frame(null, buf.as_mut_ptr(), 18),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(
                mc_sim_get_replay_state(null, buf.as_mut_ptr(), 6),
                MC_ERR_BAD_HANDLE
            );
            mc_sim_destroy(null);
        }

        let cfg = McBikeConfig::default();
        // SAFETY: `cfg` is live; handle destroyed at end.
        let sim = unsafe { mc_sim_create_with_bike(&cfg) };
        assert!(!sim.is_null());
        // SAFETY: testing short buffers and mode guards with a live handle.
        unsafe {
            assert_eq!(
                mc_sim_get_frame(sim, buf.as_mut_ptr(), 14),
                MC_ERR_SHORT_BUFFER
            );
            assert!(buf.iter().all(|v| v.is_nan()));
            assert_eq!(
                mc_sim_get_macro_frame(sim, buf.as_mut_ptr(), 18),
                MC_ERR_ARGUMENT
            );
            assert_eq!(
                mc_sim_get_replay_state(sim, buf.as_mut_ptr(), 6),
                MC_ERR_ARGUMENT
            );
            assert_eq!(mc_sim_get_frame(sim, std::ptr::null_mut(), 15), MC_ERR_NULL);
            mc_sim_destroy(sim);
        }
    }

    #[test]
    fn advance_rejects_bad_dt_and_clamps_to_quarter_second() {
        let sim = mc_sim_create();
        let mut frame = [0.0; SIM_FRAME_SLOTS];
        // SAFETY: `sim` is live and `frame` is sized.
        unsafe {
            for bad in [-0.001, f64::NAN, f64::INFINITY, f64::NEG_INFINITY] {
                assert_eq!(mc_sim_advance(sim, bad), MC_ERR_ARGUMENT);
            }
            assert_eq!(mc_sim_set_controls(sim, 1.0, 0.0, 0.0, 0, 0), MC_OK);
            assert_eq!(mc_sim_advance(sim, 10.0), MC_OK);
            assert_eq!(
                mc_sim_get_frame(sim, frame.as_mut_ptr(), frame.len()),
                MC_OK
            );
            assert!((frame[0] - 0.25).abs() < 1e-9, "clamped time {}", frame[0]);
            assert!(frame[1] > 1.0 && frame[2] > 2_000.0);

            assert_eq!(mc_sim_set_enabled(sim, 0), MC_OK);
            assert_eq!(mc_sim_advance(sim, 0.1), MC_OK);
            assert_eq!(
                mc_sim_get_frame(sim, frame.as_mut_ptr(), frame.len()),
                MC_OK
            );
            assert!((frame[0] - 0.25).abs() < 1e-9);
            mc_sim_destroy(sim);
        }
    }

    #[test]
    fn macros_and_replay_run_and_emit_expected_slots() {
        let sim = mc_sim_create();
        let mut mframe = [0.0; SIM_MACRO_FRAME_SLOTS];
        // SAFETY: `sim` is live and buffers are properly sized.
        unsafe {
            assert_eq!(mc_sim_run_macro(sim, 99), MC_ERR_ARGUMENT);
            assert_eq!(mc_sim_run_macro(sim, 3), MC_OK); // CityTurnByTurn
            assert_eq!(mc_sim_advance(sim, 0.25), MC_OK);
            assert_eq!(
                mc_sim_get_macro_frame(sim, mframe.as_mut_ptr(), mframe.len()),
                MC_OK
            );
            assert_eq!(mframe[0].to_bits(), 3.0_f64.to_bits());
            assert!(mframe[1] > 0.24 && mframe[2] > 1.0);

            let mut tape = vec![0.0; 20 * SIM_FRAME_SLOTS];
            for i in 0..20 {
                let off = i * SIM_FRAME_SLOTS;
                tape[off] = i as f64 * STEP_DT;
                tape[off + 1] = (i as f64) * 1.5;
                tape[off + 2] = 4_000.0 + i as f64 * 100.0;
                tape[off + 3] = 2.0;
            }
            assert_eq!(mc_sim_start_replay(sim, std::ptr::null(), 1), MC_ERR_NULL);
            assert_eq!(mc_sim_start_replay(sim, tape.as_ptr(), 0), MC_ERR_ARGUMENT);
            assert_eq!(mc_sim_start_replay(sim, tape.as_ptr(), 20), MC_OK);
            assert_eq!(mc_sim_set_replay_state(sim, 1, 2, 0.5), MC_OK);

            let mut rstate = [0.0; SIM_REPLAY_STATE_SLOTS];
            assert_eq!(
                mc_sim_get_replay_state(sim, rstate.as_mut_ptr(), rstate.len()),
                MC_OK
            );
            assert_eq!(rstate[0].to_bits(), 1.0_f64.to_bits());
            assert_eq!(rstate[1].to_bits(), 2.0_f64.to_bits());
            assert!((rstate[2] - 0.5).abs() < 1e-6);
            assert_eq!(rstate[5].to_bits(), 20.0_f64.to_bits());

            assert_eq!(mc_sim_step(sim), MC_OK);
            let mut sframe = [0.0; SIM_FRAME_SLOTS];
            assert_eq!(
                mc_sim_get_frame(sim, sframe.as_mut_ptr(), sframe.len()),
                MC_OK
            );
            assert!((sframe[1] - 18.0).abs() < 1e-9);
            mc_sim_destroy(sim);
        }
    }
}
