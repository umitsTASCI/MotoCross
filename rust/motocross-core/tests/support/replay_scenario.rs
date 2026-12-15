//! The 400 Hz ride behind the golden artifact.
//!
//! `examples/replay.rs` prints it to produce `golden/ride_400hz.csv`, and
//! `tests/golden_replay.rs` re-runs it under `cargo test`. Both pull the file in
//! with `#[path]`, so the generator and the checker share one scenario and
//! cannot drift apart.

use std::fmt::Write as _;

use motocross_core::{BikeConfig, Ecu};

/// Header of the golden CSV.
pub const HEADER: &str = "t,speed_ms,accel_ms2,rpm,gear,clutch,shift_state,stage1_rpm,stage2_rpm,peak_hold,night,wheelie_deg,hp,lambda";

/// 32 s at 400 Hz.
pub const STEPS: usize = 24_000;

/// One CSV row per 0.1 s.
pub const SAMPLE_EVERY: usize = 40;

const DT_SEC: f64 = 0.0025;
const TIMESTAMP_STEP_NANOS: i64 = 2_500_000;

fn bike() -> BikeConfig {
    let mut bike = BikeConfig {
        torque_curve: vec![
            (1500.0, 20.0),
            (4000.0, 31.0),
            (7000.0, 37.0),
            (9000.0, 33.0),
            (10_000.0, 29.0),
        ],
        ..Default::default()
    };
    bike.recompute_optimal_shift_rpms();
    bike
}

/// Scripted ride: target speed and longitudinal acceleration at time `t`.
fn profile(t: f64) -> (f64, f64) {
    // 0-4 s idle, 4-14 s full-throttle pull, 14-20 s cruise, 20-26 s trail
    // brake, 26-32 s closed throttle, then idle again.
    if t < 4.0 {
        (0.0, 0.0)
    } else if t < 14.0 {
        (3.0 + 3.2 * (t - 4.0), 3.2)
    } else if t < 20.0 {
        (35.0, 0.0)
    } else if t < 26.0 {
        (35.0 - 2.4 * (t - 20.0), -2.4)
    } else if t < 32.0 {
        (20.6, -0.6)
    } else {
        (0.0, 0.0)
    }
}

/// Rides the scenario and returns the CSV exactly as `examples/replay.rs` prints
/// it: `HEADER` plus one row per sampled step, every line `\n`-terminated.
pub fn replay_csv() -> String {
    let mut ecu = Ecu::new(bike());
    let mut speed = 0.0f64;
    let mut csv = String::with_capacity(HEADER.len() + 1 + (STEPS / SAMPLE_EVERY) * 72);

    csv.push_str(HEADER);
    csv.push('\n');

    for step in 0..STEPS {
        let t = step as f64 * DT_SEC;
        let (target_speed, accel) = profile(t);
        // First-order speed filter stands in for the GNSS/EKF output.
        speed += (target_speed - speed) * 0.08;

        let frame = ecu.step(
            (step as i64) * TIMESTAMP_STEP_NANOS,
            DT_SEC,
            speed,
            accel,
            0.0,
            0.0,
            0.0,
            0.0,
        );

        if step % SAMPLE_EVERY == 0 {
            let _ = writeln!(
                csv,
                "{:.3},{:.3},{:.2},{:.1},{},{},{},{:.0},{:.0},{:.1},{:.2},{:.2},{:.2},{:.4}",
                t,
                speed,
                accel,
                frame.actual_engine_rpm,
                frame.current_gear,
                frame.is_clutch_pulled as u8,
                frame.shift_light_state_code,
                frame.stage1_shift_rpm,
                frame.stage2_shift_rpm,
                frame.peak_hold_rpm,
                frame.night_mode_factor,
                frame.wheelie_angle_deg,
                frame.estimated_wheel_hp,
                frame.slip_ratio_lambda,
            );
        }
    }

    csv
}
