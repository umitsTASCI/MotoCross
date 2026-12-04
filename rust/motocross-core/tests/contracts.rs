//! Contract tests for the whole engine: the promises the Android app relies on
//! and that the C++ core already makes.

use motocross_core::bike::BikeConfig;
use motocross_core::drive::{CeilingMode, DriveWindow};
use motocross_core::gearbox::shift_up_rpm;
use motocross_core::shift_light::{targets, ShiftLightConfig, ShiftState};
use motocross_core::{Ecu, JniInputs, TelemetryFrame, WheelieSettings};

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

fn ecu() -> Ecu {
    Ecu::new(bike())
}

/// A deterministic 30 s ride: 10 s pull, 5 s cruise, 10 s trail-brake, 5 s idle.
fn ride_frame(step: usize) -> (f64, f64, f64, f64, f64, f64) {
    let t = step as f64 * 0.0025;
    let (speed, accel) = if t < 10.0 {
        (3.0 + 3.4 * t, 3.4)
    } else if t < 15.0 {
        (37.0, 0.05)
    } else if t < 25.0 {
        let d = t - 15.0;
        (37.0 - 2.2 * d, -2.2)
    } else {
        (15.0f64, -0.4)
    };
    let lean = if t > 15.0 && t < 22.0 { 0.35 } else { 0.0 };
    (speed, accel, lean, 0.0, 0.0, 0.0)
}

#[test]
fn ignition_self_test_runs_its_four_phases() {
    let mut ecu = ecu();
    ecu.trigger_ignition_sweep(0);

    let phase1 = ecu.step(100_000_000, 0.0025, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    assert_eq!(phase1.ignition_boot_phase_code, 1);
    assert_eq!(phase1.actual_engine_rpm, 0.0);

    let phase2 = ecu.step(600_000_000, 0.0025, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    assert_eq!(phase2.ignition_boot_phase_code, 2);
    assert!(phase2.actual_engine_rpm > 0.0);
    assert!(phase2.normalized_rpm_ratio > 0.0);

    let phase3 = ecu.step(1_400_000_000, 0.0025, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    assert_eq!(phase3.ignition_boot_phase_code, 3);

    let phase4 = ecu.step(2_200_000_000, 0.0025, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    assert_eq!(phase4.ignition_boot_phase_code, 4);
    assert!(phase4.actual_engine_rpm <= 10_750.0);
}

#[test]
fn night_mode_cross_fades_in_half_a_second() {
    let mut ecu = ecu();
    ecu.night_current = 0.0;
    ecu.update_ambient_light(10.0, 0);
    for step in 0..10 {
        ecu.step(step * 50_000_000, 0.050, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }
    assert!((ecu.night_current - 1.0).abs() < 1e-6);

    ecu.update_ambient_light(500.0, 0);
    for step in 0..10 {
        ecu.step(step * 50_000_000, 0.050, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }
    assert!(ecu.night_current < 1e-6);
}

#[test]
fn a_parked_bike_idles_in_neutral() {
    let mut ecu = ecu();
    let mut frame = TelemetryFrame::default();
    for step in 0..800 {
        frame = ecu.step(step * 2_500_000, 0.0025, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }
    assert_eq!(frame.current_gear, 0);
    assert!(frame.is_neutral);
    assert_eq!(frame.transmission_state_code, 0);
    assert!((frame.actual_engine_rpm - 1450.0).abs() < 5.0);
    assert_eq!(frame.estimated_wheel_hp, 0.0);
    assert_eq!(frame.estimated_wheel_torque_nm, 0.0);
}

#[test]
fn a_full_ride_never_skips_a_gear_and_never_leaves_the_limiter_envelope() {
    let mut ecu = ecu();
    let mut previous_gear = 0u8;
    let mut max_gear = 0u8;
    for step in 0..12_000 {
        let (speed, accel, lean, pitch, acoustic, confidence) = ride_frame(step);
        let frame = ecu.step(
            (step as i64) * 2_500_000,
            0.0025,
            speed,
            accel,
            lean,
            pitch,
            acoustic,
            confidence,
        );
        assert!(
            frame.current_gear == previous_gear || frame.current_gear.abs_diff(previous_gear) <= 1,
            "gear jumped {previous_gear} -> {} at step {step}",
            frame.current_gear
        );
        assert!(frame.actual_engine_rpm.is_finite());
        assert!(
            frame.actual_engine_rpm <= ecu.bike.rev_limiter_rpm + 250.0,
            "rpm {} above limiter envelope at step {step}",
            frame.actual_engine_rpm
        );
        assert!(frame.actual_engine_rpm >= 0.0);
        assert!((0.0..=1.0).contains(&frame.gear_confidence));
        assert!((0..=3).contains(&frame.shift_light_state_code));
        previous_gear = frame.current_gear;
        max_gear = max_gear.max(frame.current_gear);
    }
    assert!(
        max_gear >= 4,
        "the ride should reach at least 4th gear, got {max_gear}"
    );
}

#[test]
fn the_lamp_and_the_gearbox_read_the_same_target() {
    let bike = bike();
    let drive = DriveWindow::default();
    let config = ShiftLightConfig::default();
    for gear in 1..bike.max_gears() as u8 {
        for throttle in [0.0, 0.25, 0.6, 1.0] {
            let t = targets(&config, &bike, &drive, gear, throttle, 0.0, 0.0);
            let box_target = shift_up_rpm(&bike, &drive, &config, gear, throttle, 0.0);
            assert!(
                (t.base_optimal_rpm - box_target).abs() < 1e-6,
                "gear {gear} throttle {throttle}: lamp {} vs box {}",
                t.base_optimal_rpm,
                box_target
            );
        }
    }
}

#[test]
fn economy_is_earlier_than_sport_in_every_gear() {
    let bike = bike();
    let eco = DriveWindow {
        ceiling: CeilingMode::Economy,
        ..Default::default()
    };
    let sport = DriveWindow {
        ceiling: CeilingMode::Sport,
        ..Default::default()
    };
    for gear in 1..bike.max_gears() as u8 {
        let eco_rpm = eco.upshift_target_rpm(&bike, true, 9800.0, gear, 1.0);
        let sport_rpm = sport.upshift_target_rpm(&bike, true, 9800.0, gear, 1.0);
        assert!(
            eco_rpm <= sport_rpm + 1e-9,
            "gear {gear}: eco {eco_rpm} > sport {sport_rpm}"
        );
    }
}

#[test]
fn the_shift_lamp_reaches_stage_two_during_a_pull() {
    let mut ecu = ecu();
    let mut saw_stage1 = false;
    let mut saw_stage2 = false;
    for step in 0..4000 {
        let t = step as f64 * 0.0025;
        if t > 10.0 {
            break;
        }
        let speed = 3.0 + 5.4 * t;
        let frame = ecu.step(
            (step as i64) * 2_500_000,
            0.0025,
            speed,
            5.4,
            0.0,
            0.0,
            0.0,
            0.0,
        );
        saw_stage1 |= frame.shift_light_state_code == ShiftState::Approaching.code();
        saw_stage2 |= frame.shift_light_state_code == ShiftState::ShiftNow.code();
    }
    assert!(saw_stage1, "stage 1 never lit");
    assert!(saw_stage2, "stage 2 never lit during a hard pull");
}

#[test]
fn a_wheelie_is_detected_through_the_engine() {
    let mut ecu = ecu();
    let mut frame = TelemetryFrame::default();
    for step in 0..600 {
        frame = ecu.step(step * 2_500_000, 0.0025, 20.0, 0.2, 0.0, 0.0, 0.0, 0.0);
    }
    assert!(!frame.is_wheelie_active);

    for step in 600..900 {
        frame = ecu.step(step * 2_500_000, 0.0025, 20.0, 0.2, 0.0, 0.32, 0.0, 0.0);
    }
    assert!(
        frame.is_wheelie_active,
        "a 18 deg lift-off must start the wheelie"
    );
    assert!(frame.wheelie_angle_deg > 5.0);
    assert!(frame.current_wheelie_distance_meters > 1.0);

    ecu.set_ride_analyzer(WheelieSettings {
        enabled: false,
        ..Default::default()
    });
    let frame = ecu.step(900 * 2_500_000, 0.0025, 20.0, 0.2, 0.0, 0.32, 0.0, 0.0);
    assert!(!frame.is_wheelie_active);
}

#[test]
fn the_same_input_stream_produces_the_same_frames() {
    let mut a = ecu();
    let mut b = ecu();
    for step in 0..2000 {
        let (speed, accel, lean, pitch, acoustic, confidence) = ride_frame(step);
        let fa = a.step(
            step as i64 * 2_500_000,
            0.0025,
            speed,
            accel,
            lean,
            pitch,
            acoustic,
            confidence,
        );
        let fb = b.step(
            step as i64 * 2_500_000,
            0.0025,
            speed,
            accel,
            lean,
            pitch,
            acoustic,
            confidence,
        );
        assert_eq!(fa, fb, "non-deterministic frame at step {step}");
    }
}

#[test]
fn hostile_inputs_produce_finite_telemetry() {
    let mut ecu = ecu();
    let hostile = [f64::NAN, f64::INFINITY, f64::NEG_INFINITY, -1.0e9];
    for (index, value) in hostile.iter().enumerate() {
        let frame = ecu.step(
            i64::MIN / 2,
            *value,
            *value,
            *value,
            *value,
            *value,
            *value,
            *value,
        );
        let packed = frame.pack_jni(&JniInputs::default());
        assert!(
            packed.iter().all(|v| v.is_finite()),
            "non-finite telemetry for hostile input #{index}: {frame:?}"
        );
    }
}

#[test]
fn integrator_is_stable_across_frame_rates() {
    let mut fast = ecu();
    let mut slow = ecu();
    let mut fast_rpm = 0.0;
    let mut slow_rpm = 0.0;
    for step in 0..100 {
        fast_rpm = fast
            .step(
                (step as i64) * 2_500_000,
                0.0025,
                20.0,
                1.0,
                0.0,
                0.0,
                0.0,
                0.0,
            )
            .actual_engine_rpm;
    }
    for step in 0..31 {
        slow_rpm = slow
            .step(
                (step as i64) * 8_000_000,
                0.008,
                20.0,
                1.0,
                0.0,
                0.0,
                0.0,
                0.0,
            )
            .actual_engine_rpm;
    }
    // 0.25 s of simulation either way. Shift-confirmation granularity differs by
    // frame rate, so allow 10 %; the engine itself must not drift.
    let tolerance = fast_rpm.max(slow_rpm) * 0.10;
    assert!(
        (fast_rpm - slow_rpm).abs() <= tolerance,
        "400 Hz {fast_rpm:.0} vs 125 Hz {slow_rpm:.0}"
    );
}
