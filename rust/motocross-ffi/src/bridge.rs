//! FAZ 1 bridge surface — spec §5, `MotoCrossBridge`.
//!
//! These symbols are additive: they sit beside the frozen v5.11.0 surface in
//! [`crate`] and are declared in `include/motocross.h` ahead of its layout
//! contract block. Nothing here owns state — the drivetrain What-If is a pure
//! function of the bike profile and the candidate sprocket pair — so there is
//! no handle, no global and no allocation. The caller owns the output buffer.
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

use crate::{McBikeConfig, MC_ERR_ARGUMENT, MC_ERR_NULL, MC_ERR_SHORT_BUFFER, MC_OK};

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

#[cfg(test)]
mod tests {
    use super::*;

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
}
