//! FAZ 2 audio bridge — spec §5, `MotoAudioBridge`.
//!
//! Twelve symbols that let Kotlin drive the [`motocross_audio::Mixer`] without
//! touching Rust types: one opaque handle, five cockpit one-shots, master
//! volume/mute, live engine parameters and the firing layout. Every control
//! call only pushes a command into the crate's lock-free ring, so a UI thread
//! never blocks the 48 kHz render thread; [`mc_audio_process`] is the only
//! symbol that renders, and it drains the ring at the top of the block.
//!
//! The handle carries a magic value, like [`McEngine`](crate::McEngine), so a
//! stale pointer is rejected instead of dereferenced. A full ring drops the
//! command and still answers [`MC_OK`]: audio control is advisory and the next
//! UI frame re-sends the state it cares about.

use motocross_audio::{
    channel, Command, CommandSender, EngineParams, Layout, Mixer, TransientKind,
};

use crate::{MC_ERR_ARGUMENT, MC_ERR_BAD_HANDLE, MC_ERR_NULL, MC_OK};

/// Marks a live [`McAudio`]; `0` marks one already destroyed.
const AUDIO_MAGIC: u64 = 0x4d43_4155_4449_4f00; // "MCAUDIO\0"

/// Owns the mixer the render thread calls and the producer half of its ring.
pub struct McAudio {
    magic: u64,
    mixer: Mixer,
    sender: CommandSender,
}

// SAFETY: the helper is private; the public functions document their contract.
unsafe fn checked_audio<'a>(audio: *mut McAudio) -> Option<&'a mut McAudio> {
    if audio.is_null() {
        return None;
    }
    // SAFETY: the caller guarantees a live, exclusively-borrowed handle.
    let audio = unsafe { &mut *audio };
    if audio.magic != AUDIO_MAGIC {
        return None;
    }
    Some(audio)
}

// SAFETY: the helper is private; the public functions document their contract.
unsafe fn push(audio: *mut McAudio, command: Command) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    match unsafe { checked_audio(audio) } {
        Some(handle) => {
            handle.sender.push(command);
            MC_OK
        }
        None => MC_ERR_BAD_HANDLE,
    }
}

/// Creates a mixer for `layout_code` (see `MC_LAYOUT_*` in the header).
///
/// Returns null for a code outside `0..=7`, so the caller has one failure
/// branch instead of a second query. The returned pointer must be released
/// exactly once with [`mc_audio_destroy`].
#[no_mangle]
pub extern "C" fn mc_audio_create(layout_code: i32) -> *mut McAudio {
    let Some(layout) = Layout::from_code(layout_code) else {
        return std::ptr::null_mut();
    };
    let (sender, receiver) = channel();
    Box::into_raw(Box::new(McAudio {
        magic: AUDIO_MAGIC,
        mixer: Mixer::new(layout, receiver),
        sender,
    }))
}

/// Releases an audio handle. Null is a no-op, and so is an already-destroyed
/// handle.
///
/// # Safety
/// `audio` must come from [`mc_audio_create`] and must not be used afterwards.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_destroy(audio: *mut McAudio) {
    if audio.is_null() {
        return;
    }
    // SAFETY: the caller guarantees this pointer came from `mc_audio_create`.
    let live = unsafe { (*audio).magic == AUDIO_MAGIC };
    if !live {
        return;
    }
    // SAFETY: the caller guarantees single ownership of this allocation.
    let mut boxed = unsafe { Box::from_raw(audio) };
    boxed.magic = 0;
    drop(boxed);
}

/// Renders `len` frames of mono audio into `out`, returning [`MC_OK`].
///
/// The ring is drained at the top of the block, so a command pushed before the
/// call is heard in that same block. `out` is overwritten, not mixed into.
///
/// # Safety
/// `audio` must be a live handle and `out` must point at `len` writable floats.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_process(audio: *mut McAudio, out: *mut f32, len: usize) -> i32 {
    if out.is_null() {
        return MC_ERR_NULL;
    }
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    let Some(handle) = (unsafe { checked_audio(audio) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    // SAFETY: `out` is non-null and `len` floats are writable for the call.
    let buffer = unsafe { std::slice::from_raw_parts_mut(out, len) };
    handle.mixer.process(buffer);
    MC_OK
}

/// Plays the key-click one-shot.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_on_key_click(audio: *mut McAudio) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    unsafe { push(audio, Command::Trigger(TransientKind::KeyClick)) }
}

/// Plays the fuel-pump prime one-shot.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_on_fuel_pump_prime(audio: *mut McAudio) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    unsafe { push(audio, Command::Trigger(TransientKind::FuelPumpPrime)) }
}

/// Plays the starter-crank one-shot.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_on_starter_crank(audio: *mut McAudio) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    unsafe { push(audio, Command::Trigger(TransientKind::StarterCrank)) }
}

/// Plays the engine-ignition bark one-shot.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_on_engine_ignition(audio: *mut McAudio) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    unsafe { push(audio, Command::Trigger(TransientKind::EngineBark)) }
}

/// Plays the quick-shift cut one-shot.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_on_quick_shift_cut(audio: *mut McAudio) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    unsafe { push(audio, Command::Trigger(TransientKind::QuickShiftCut)) }
}

/// Sets master mute; any non-zero value mutes.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_set_muted(audio: *mut McAudio, muted: i32) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    unsafe { push(audio, Command::SetMuted(muted != 0)) }
}

/// Sets master volume, clamped to `0.0..=1.0` by the mixer.
///
/// Returns [`MC_ERR_ARGUMENT`] for NaN or an infinity, with nothing queued.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_set_volume(audio: *mut McAudio, volume: f32) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    let Some(handle) = (unsafe { checked_audio(audio) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    if !volume.is_finite() {
        return MC_ERR_ARGUMENT;
    }
    handle.sender.push(Command::SetVolume(volume));
    MC_OK
}

/// Sets the live engine state. The mixer sanitises it on apply, so NaN or an
/// out-of-range value never reaches the oscillator.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_set_live_engine_params(
    audio: *mut McAudio,
    rpm: f64,
    throttle: f64,
    load: f64,
    rev_limit_rpm: f64,
) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    let Some(handle) = (unsafe { checked_audio(audio) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    handle.sender.push(Command::SetParams(EngineParams {
        rpm,
        throttle,
        load,
        rev_limit_rpm,
    }));
    MC_OK
}

/// Switches the firing layout mid-stream; the voice keeps its phase.
///
/// Returns [`MC_ERR_ARGUMENT`] for a code outside `0..=7`, with nothing queued.
///
/// # Safety
/// `audio` must be null or a live handle.
#[no_mangle]
pub unsafe extern "C" fn mc_audio_set_layout(audio: *mut McAudio, layout_code: i32) -> i32 {
    // SAFETY: the caller guarantees `audio` is null or a live handle.
    let Some(handle) = (unsafe { checked_audio(audio) }) else {
        return MC_ERR_BAD_HANDLE;
    };
    let Some(layout) = Layout::from_code(layout_code) else {
        return MC_ERR_ARGUMENT;
    };
    handle.sender.push(Command::SetLayout(layout));
    MC_OK
}

#[cfg(test)]
mod tests {
    use super::*;

    const BLOCK: usize = 2_048;

    fn create(layout_code: i32) -> *mut McAudio {
        let audio = mc_audio_create(layout_code);
        assert!(!audio.is_null());
        audio
    }

    fn destroy(audio: *mut McAudio) {
        // SAFETY: `audio` came from `mc_audio_create` and is destroyed once.
        unsafe { mc_audio_destroy(audio) };
    }

    fn render(audio: *mut McAudio, frames: usize) -> Vec<f32> {
        let mut buffer = vec![0.0f32; frames];
        // SAFETY: `audio` is live and `buffer` holds `frames` writable floats.
        let rc = unsafe { mc_audio_process(audio, buffer.as_mut_ptr(), frames) };
        assert_eq!(rc, MC_OK);
        buffer
    }

    fn peak(buffer: &[f32]) -> f32 {
        buffer
            .iter()
            .fold(0.0f32, |peak, sample| peak.max(sample.abs()))
    }

    fn silence(buffer: &[f32]) -> bool {
        buffer
            .iter()
            .all(|sample| sample.to_bits() == 0.0f32.to_bits())
    }

    /// Renders 85 ms so the 60 Hz gain ramp has snapped to its target.
    fn settle(audio: *mut McAudio) -> Vec<f32> {
        for _ in 0..4 {
            render(audio, 1_024);
        }
        render(audio, 1_024)
    }

    #[test]
    fn create_accepts_exactly_the_eight_wire_codes() {
        assert!(mc_audio_create(-1).is_null());
        assert!(mc_audio_create(8).is_null());
        for code in 0..=7 {
            let audio = create(code);
            // SAFETY: `audio` is live and exclusively owned here.
            let layout = unsafe { (*audio).mixer.layout() };
            assert_eq!(layout.code(), code);
            destroy(audio);
        }
    }

    #[test]
    fn every_symbol_rejects_a_null_handle() {
        let null = std::ptr::null_mut();
        let mut out = [0.0f32; 8];
        // SAFETY: every call passes a null handle on purpose; none of them
        // dereferences a pointer.
        let codes = unsafe {
            [
                mc_audio_process(null, out.as_mut_ptr(), out.len()),
                mc_audio_on_key_click(null),
                mc_audio_on_fuel_pump_prime(null),
                mc_audio_on_starter_crank(null),
                mc_audio_on_engine_ignition(null),
                mc_audio_on_quick_shift_cut(null),
                mc_audio_set_muted(null, 1),
                mc_audio_set_volume(null, 0.5),
                mc_audio_set_live_engine_params(null, 1_000.0, 0.5, 0.5, 9_000.0),
                mc_audio_set_layout(null, 1),
            ]
        };
        assert_eq!(codes, [MC_ERR_BAD_HANDLE; 10]);
        // SAFETY: both pointers are null on purpose; the buffer check wins.
        let rc = unsafe { mc_audio_process(null, std::ptr::null_mut(), 0) };
        assert_eq!(rc, MC_ERR_NULL);
        // SAFETY: null is explicitly allowed.
        unsafe { mc_audio_destroy(null) };
    }

    #[test]
    fn process_checks_the_buffer_before_the_handle() {
        let audio = create(0);
        let mut buffer = [0.0f32; 4];
        // SAFETY: `audio` is live, `buffer` is writable, and the first call
        // passes a null `out` on purpose.
        unsafe {
            assert_eq!(
                mc_audio_process(audio, std::ptr::null_mut(), 4),
                MC_ERR_NULL
            );
            assert_eq!(mc_audio_process(audio, buffer.as_mut_ptr(), 4), MC_OK);
        }
        destroy(audio);
    }

    #[test]
    fn a_forged_handle_is_rejected_and_destroy_leaves_it_alone() {
        let (sender, receiver) = channel();
        let forged = Box::into_raw(Box::new(McAudio {
            magic: 0,
            mixer: Mixer::new(Layout::Single, receiver),
            sender,
        }));
        let mut buffer = [0.0f32; 4];
        // SAFETY: `forged` is a live allocation owned by this test; the magic
        // is deliberately wrong, so every call must refuse to touch it.
        unsafe {
            assert_eq!(
                mc_audio_process(forged, buffer.as_mut_ptr(), 4),
                MC_ERR_BAD_HANDLE
            );
            assert_eq!(mc_audio_set_muted(forged, 1), MC_ERR_BAD_HANDLE);
            assert_eq!((*forged).magic, 0);
            mc_audio_destroy(forged);
            assert_eq!((*forged).magic, 0);
            drop(Box::from_raw(forged));
        }
    }

    #[test]
    fn volume_and_mute_reach_exact_silence_and_come_back() {
        let audio = create(0);
        // SAFETY: `audio` is live for the whole test.
        unsafe {
            assert_eq!(
                mc_audio_set_live_engine_params(audio, 3_000.0, 1.0, 1.0, 9_000.0),
                MC_OK
            );
            assert_eq!(mc_audio_set_volume(audio, 0.0), MC_OK);
        }
        assert!(silence(&settle(audio)));
        // SAFETY: `audio` is live.
        unsafe { assert_eq!(mc_audio_set_volume(audio, 0.5), MC_OK) };
        assert!(peak(&settle(audio)) > 0.0);
        // SAFETY: `audio` is live.
        unsafe { assert_eq!(mc_audio_set_muted(audio, 1), MC_OK) };
        assert!(silence(&settle(audio)));
        // SAFETY: `audio` is live.
        unsafe { assert_eq!(mc_audio_set_muted(audio, 0), MC_OK) };
        assert!(peak(&settle(audio)) > 0.0);
        destroy(audio);
    }

    #[test]
    fn each_one_shot_is_audible_on_a_stalled_engine() {
        let triggers: [unsafe extern "C" fn(*mut McAudio) -> i32; 5] = [
            mc_audio_on_key_click,
            mc_audio_on_fuel_pump_prime,
            mc_audio_on_starter_crank,
            mc_audio_on_engine_ignition,
            mc_audio_on_quick_shift_cut,
        ];
        for trigger in triggers {
            let audio = create(0);
            // SAFETY: `audio` is live and the function pointer is one of ours.
            let rc = unsafe { trigger(audio) };
            assert_eq!(rc, MC_OK);
            assert!(peak(&render(audio, BLOCK)) > 0.0);
            destroy(audio);
        }
    }

    #[test]
    fn a_non_finite_volume_is_rejected() {
        let audio = create(0);
        // SAFETY: `audio` is live for the whole test.
        unsafe {
            assert_eq!(mc_audio_set_volume(audio, f32::NAN), MC_ERR_ARGUMENT);
            assert_eq!(mc_audio_set_volume(audio, f32::INFINITY), MC_ERR_ARGUMENT);
            assert_eq!(
                mc_audio_set_volume(audio, f32::NEG_INFINITY),
                MC_ERR_ARGUMENT
            );
        }
        destroy(audio);
    }

    #[test]
    fn non_finite_engine_params_are_sanitised_not_rejected() {
        let audio = create(0);
        // SAFETY: `audio` is live for the whole test.
        unsafe {
            assert_eq!(
                mc_audio_set_live_engine_params(audio, f64::NAN, f64::NAN, f64::NAN, f64::NAN),
                MC_OK
            );
        }
        let block = render(audio, BLOCK);
        assert!(block.iter().all(|sample| sample.is_finite()));
        // SAFETY: `audio` is live.
        let rpm = unsafe { (*audio).mixer.params().rpm };
        assert_eq!(rpm.to_bits(), 0.0f64.to_bits());
        destroy(audio);
    }

    #[test]
    fn a_layout_switch_keeps_the_engine_state_and_bad_codes_are_rejected() {
        let audio = create(0);
        // SAFETY: `audio` is live for the whole test.
        unsafe {
            assert_eq!(
                mc_audio_set_live_engine_params(audio, 9_000.0, 1.0, 0.5, 9_500.0),
                MC_OK
            );
            assert_eq!(mc_audio_set_layout(audio, 99), MC_ERR_ARGUMENT);
            assert_eq!(mc_audio_set_layout(audio, -1), MC_ERR_ARGUMENT);
            assert_eq!(mc_audio_set_layout(audio, 3), MC_OK);
        }
        assert!(peak(&render(audio, BLOCK)) > 0.0);
        // SAFETY: `audio` is live.
        unsafe {
            assert_eq!((*audio).mixer.layout(), Layout::Twin360);
            assert_eq!((*audio).mixer.params().rpm.to_bits(), 9_000.0f64.to_bits());
        }
        destroy(audio);
    }

    #[test]
    fn a_full_ring_drops_commands_without_failing_the_caller() {
        let audio = create(0);
        for _ in 0..100 {
            // SAFETY: `audio` is live for the whole test.
            assert_eq!(unsafe { mc_audio_set_muted(audio, 1) }, MC_OK);
        }
        // SAFETY: `audio` is live.
        let dropped = unsafe { (*audio).sender.dropped() };
        assert!(dropped > 0);
        destroy(audio);
    }
}
