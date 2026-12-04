//! Deterministic 400 Hz ride replay. Prints CSV to stdout so the Rust engine can
//! be diffed against the C++ engine and against an earlier golden file.
//!
//! `cargo run --release --example replay > golden/ride_400hz.csv`

use motocross_core::{BikeConfig, Ecu};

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

fn main() {
    let dt = 0.0025;
    let mut ecu = Ecu::new(bike());
    let mut speed = 0.0f64;

    println!(
        "t,speed_ms,accel_ms2,rpm,gear,clutch,shift_state,stage1_rpm,stage2_rpm,peak_hold,night,wheelie_deg,hp,lambda"
    );

    for step in 0..24_000 {
        let t = step as f64 * dt;
        // 0-4 s idle, 4-14 s full-throttle pull, 14-20 s cruise, 20-26 s trail
        // brake, 26-32 s closed throttle, then idle again.
        let (target_speed, accel) = if t < 4.0 {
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
        };
        // First-order speed filter stands in for the GNSS/EKF output.
        speed += (target_speed - speed) * 0.08;

        let frame = ecu.step(
            (step as i64) * 2_500_000,
            dt,
            speed,
            accel,
            0.0,
            0.0,
            0.0,
            0.0,
        );

        if step % 40 == 0 {
            println!(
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
}
