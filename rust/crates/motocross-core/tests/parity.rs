//! Golden-vector parity with the original C++20 NDK core.
//!
//! `rust/parity/src/reference.cpp` drives the shipped C++ engine through
//! deterministic scenarios and writes the CSV files under
//! `rust/parity/golden/`. These tests replay the same inputs against the Rust
//! port, so a refactor that changes a filter, a sign or an order of operations
//! fails here instead of on a rider's dashboard.
//!
//! Two divergences are deliberate and are asserted as *behaviour*, not as
//! parity, because the reference data proves the C++ was wrong:
//!
//! * `acoustic.csv` records 1406.25 rpm for a clean 60 Hz tone on a
//!   two-cylinder engine. The correct firing frequency is 3600 rpm, and the
//!   90 Hz and 150 Hz cases never latch at all. The Rust detector is tested
//!   against the physical answer.
//! * `ecu.csv` stays in neutral until frame 449 (3.7 s) while the speed ramp
//!   has already reached 30 m/s. The Rust gearbox engages first gear as soon
//!   as the wheel turns; that is asserted directly.

use motocross_core::acoustics::AcousticRpmDetector;
use motocross_core::config::{BikeConfig, CoolingType, TransmissionType};
use motocross_core::ecu::{EcuInput, VirtualEcu};
use motocross_core::ekf::StrapdownEkf;
use motocross_core::engine::TelemetryEngine;
use motocross_core::math::{Mat3, Vec3, GRAVITY, PI};
use motocross_core::mount::MountCalibrator;
use motocross_core::telemetry::TELEMETRY_PACK_SIZE;

const DT_IMU: f64 = 1.0 / 400.0;
const DT_PHYSICS: f64 = 1.0 / 120.0;

fn golden(name: &str) -> Vec<Vec<f64>> {
    let path = format!(
        "{}/../../parity/golden/{}",
        env!("CARGO_MANIFEST_DIR"),
        name
    );
    let text = std::fs::read_to_string(&path)
        .unwrap_or_else(|error| panic!("cannot read {path}: {error}"));
    text.lines()
        .skip(1)
        .filter(|line| !line.trim().is_empty())
        .map(|line| {
            line.split(',')
                .map(|cell| {
                    cell.parse::<f64>()
                        .unwrap_or_else(|_| panic!("bad cell {cell:?} in {path}"))
                })
                .collect()
        })
        .collect()
}

/// Rotation from bike frame to phone frame: `Rz(yaw) * Ry(pitch) * Rx(roll)`.
fn bike_to_phone(roll_deg: f64, pitch_deg: f64, yaw_deg: f64) -> Mat3 {
    let (r, p, y) = (
        roll_deg * PI / 180.0,
        pitch_deg * PI / 180.0,
        yaw_deg * PI / 180.0,
    );
    let (cr, sr) = (r.cos(), r.sin());
    let (cp, sp) = (p.cos(), p.sin());
    let (cy, sy) = (y.cos(), y.sin());
    Mat3 {
        m: [
            [cy * cp, cy * sp * sr - sy * cr, cy * sp * cr + sy * sr],
            [sy * cp, sy * sp * sr + cy * cr, sy * sp * cr - cy * sr],
            [-sp, cp * sr, cp * cr],
        ],
    }
}

fn smoothstep(t: f64) -> f64 {
    let x = t.clamp(0.0, 1.0);
    x * x * (3.0 - 2.0 * x)
}

/// Idle, ramp to 50 m/s, brake to a stop. `ax` receives the derivative.
fn speed_profile(t: f64, ax: &mut f64) -> f64 {
    const V_MAX: f64 = 50.0;
    if t < 1.0 {
        *ax = 0.0;
        return 0.0;
    }
    if t < 6.0 {
        let u = (t - 1.0) / 5.0;
        *ax = V_MAX * 6.0 * u * (1.0 - u) / 5.0;
        return V_MAX * smoothstep(u);
    }
    if t < 7.0 {
        let u = t - 6.0;
        *ax = -V_MAX * 6.0 * u * (1.0 - u);
        return V_MAX * (1.0 - smoothstep(u));
    }
    *ax = 0.0;
    0.0
}

fn lean_profile(t: f64) -> f64 {
    if t < 1.0 {
        return 0.0;
    }
    24.0 * PI / 180.0 * ((t - 1.0) * 1.9).sin()
}

fn pitch_profile(t: f64) -> f64 {
    const MAX: f64 = 12.0 * PI / 180.0;
    if !(3.2..=4.4).contains(&t) {
        return 0.0;
    }
    if t < 3.4 {
        return MAX * smoothstep((t - 3.2) / 0.2);
    }
    if t < 4.2 {
        return MAX;
    }
    MAX * (1.0 - smoothstep((t - 4.2) / 0.2))
}

fn reference_bike() -> BikeConfig {
    BikeConfig {
        cylinder_count: 2,
        front_sprocket_teeth: 16,
        rear_sprocket_teeth: 43,
        primary_reduction_ratio: 2.647,
        gear_count: 6,
        transmission_type: TransmissionType::Quickshifter,
        drivetrain_efficiency: 0.93,
        gear_ratios: [2.846, 1.947, 1.545, 1.300, 1.130, 0.967, 0.844, 0.760],
        rear_tire_width_mm: 180.0,
        rear_tire_aspect_percent: 55.0,
        rear_tire_rim_inch: 17.0,
        rear_tire_crown_radius_mm: 84.0,
        rear_tire_squish_factor: 0.974,
        idle_rpm: 1250.0,
        max_torque_rpm: 6500.0,
        max_torque_nm: 68.0,
        max_power_rpm: 9000.0,
        redline_rpm: 10_000.0,
        rev_limiter_rpm: 10_500.0,
        total_mass_kg: 184.0,
        drag_cda: 0.39,
        torque_curve_count: 16,
        torque_rpm_points: [
            1000.0, 2000.0, 3000.0, 4000.0, 5000.0, 6000.0, 6500.0, 7000.0, 7500.0, 8000.0, 8500.0,
            9000.0, 9500.0, 10_000.0, 10_300.0, 10_500.0,
        ],
        torque_nm_points: [
            42.0, 52.0, 58.0, 62.0, 66.0, 68.0, 68.0, 66.0, 63.0, 59.0, 55.0, 51.0, 46.0, 39.0,
            32.0, 24.0,
        ],
        displacement_cc: 689.0,
        fuel_capacity_l: 14.0,
        cooling_type: CoolingType::Liquid,
        wet_mass_kg: 184.0,
        rider_mass_kg: 0.0,
        ..BikeConfig::default()
    }
    .sanitized()
}

#[test]
fn mount_calibration_matches_the_cpp_reference() {
    let rows = golden("mount.csv");
    assert!(!rows.is_empty());

    let mut mount = MountCalibrator::new();
    let r = bike_to_phone(8.0, 20.0, 5.0);

    let mut sample = 0usize;
    let mut worst = 0.0f64;
    for row in &rows {
        let target = row[0] as usize;
        while sample <= target {
            let t = sample as f64 * DT_IMU;
            let mut ax = 0.0;
            let speed = speed_profile(t, &mut ax);
            let lean = lean_profile(t);
            let a_bike = Vec3::new(ax, speed * speed * lean.tan() / 30.0, GRAVITY);
            mount.ingest_imu_sample(r.multiply_vec(a_bike), Vec3::ZERO, speed);
            sample += 1;
        }

        let m = mount.rotation();
        for index in 0..9 {
            let expected = row[1 + index];
            let actual = m.m[index / 3][index % 3];
            worst = worst.max((actual - expected).abs());
        }
        assert_eq!(
            mount.is_gravity_aligned(),
            row[10] > 0.5,
            "gravity flag at sample {target}"
        );
        assert_eq!(
            mount.is_forward_pca_aligned(),
            row[11] > 0.5,
            "PCA flag at sample {target}"
        );
    }

    assert!(
        worst < 1e-9,
        "mount rotation drifted from the reference by {worst:e}"
    );
}

#[test]
fn ekf_tracks_the_cpp_reference() {
    let rows = golden("ekf.csv");
    assert!(!rows.is_empty());

    let mut mount = MountCalibrator::new();
    let mut ekf = StrapdownEkf::new();
    let r = bike_to_phone(8.0, 20.0, 5.0);

    let mut imu_sample = 0i64;
    let mut worst_speed = 0.0f64;
    let mut worst_lean = 0.0f64;

    for row in &rows {
        let frame = row[0] as usize;
        let frame_time = frame as f64 * DT_PHYSICS;

        while imu_sample as f64 * DT_IMU < frame_time {
            let t = imu_sample as f64 * DT_IMU;
            let mut ax = 0.0;
            let speed = speed_profile(t, &mut ax);
            let lean = lean_profile(t);
            let lateral = speed * speed * lean.tan() / 30.0;
            let a_bike = Vec3::new(ax, lateral, GRAVITY);
            let a_phone = r.multiply_vec(a_bike);
            mount.ingest_imu_sample(a_phone, Vec3::ZERO, speed);
            ekf.predict_400hz(
                (t * 1e9) as i64,
                DT_IMU,
                mount.transform_accel_to_bike_frame(a_phone),
                Vec3::ZERO,
                mount.is_gravity_aligned(),
            );
            imu_sample += 1;
        }

        if frame % 12 == 0 {
            let gnss_time = frame_time - 0.05;
            let mut ignored = 0.0;
            let gnss_speed = if gnss_time > 0.0 {
                speed_profile(gnss_time, &mut ignored)
            } else {
                0.0
            };
            ekf.update_gnss_doppler((frame_time * 1e9) as i64, gnss_speed, 0.0, 0.0, 0.18, 0.05);
        }

        ekf.step_speed_and_freshness_120hz(DT_PHYSICS);

        worst_speed = worst_speed.max((ekf.true_speed_ms() - row[1]).abs());
        worst_lean = worst_lean.max((ekf.lean_angle_deg() - row[5]).abs());
    }

    assert!(
        worst_speed < 0.05,
        "true speed diverged by {worst_speed:.4} m/s"
    );
    assert!(
        worst_lean < 0.25,
        "lean angle diverged by {worst_lean:.4} deg"
    );
}

#[test]
fn acoustic_detects_engine_order_tones() {
    // 2 cylinders: firing frequency = rpm * cylinders / 120.
    let cases = [(60.0, 3600.0), (90.0, 5400.0), (150.0, 9000.0)];
    for (frequency, expected_rpm) in cases {
        let mut detector = AcousticRpmDetector::new();
        detector.set_engine_configuration(2, 1000.0, 11_000.0);

        let mut lcg: u32 = 0x1234_5678;
        let mut buffer = [0.0f32; 4096];
        // The phase must run continuously across buffers: restarting it every
        // 4096 samples inserts a click that no microphone would produce, and
        // the click's broadband energy is what defeated the confidence gate.
        let mut sample_index = 0usize;
        for _ in 0..3 {
            for value in buffer.iter_mut() {
                lcg = lcg.wrapping_mul(1_664_525).wrapping_add(1_013_904_223);
                let noise = (f64::from(lcg >> 8) / 16_777_216.0) * 2.0 - 1.0;
                let phase = 2.0 * PI * frequency * sample_index as f64 / 48_000.0;
                *value = (0.55 * phase.sin() + 0.08 * noise) as f32;
                sample_index += 1;
            }
            detector.process_audio_samples(&buffer);
        }

        let rpm = detector.detected_rpm();
        println!(
            "{frequency} Hz -> {rpm} rpm (confidence {})",
            detector.confidence()
        );
        assert!(
            (rpm - expected_rpm).abs() < expected_rpm * 0.03,
            "{frequency} Hz -> {rpm} rpm, expected {expected_rpm}"
        );
        assert!(
            detector.confidence() > 0.25,
            "{frequency} Hz confidence {}",
            detector.confidence()
        );
    }

    let mut silent = AcousticRpmDetector::new();
    silent.set_engine_configuration(4, 1000.0, 14_000.0);
    silent.process_audio_samples(&[0.0f32; 4096]);
    assert_eq!(silent.detected_rpm(), 0.0);
    assert_eq!(silent.confidence(), 0.0);
}

#[test]
fn acoustic_hps_prefers_the_fundamental_when_a_harmonic_is_louder() {
    // A real exhaust is harmonic-rich and the second order can be louder than
    // the firing fundamental. The raw argmax would then report double the
    // engine speed; the harmonic product spectrum has to win instead.
    let firing_hz = 8.0 * 48_000.0 / 4096.0; // exactly on an FFT bin: 93.75 Hz
    let expected_rpm = firing_hz * 120.0 / 2.0; // two cylinders
    let mut detector = AcousticRpmDetector::new();
    detector.set_engine_configuration(2, 1000.0, 11_000.0);

    let mut buffer = [0.0f32; 4096];
    let mut sample_index = 0usize;
    for _ in 0..4 {
        for value in buffer.iter_mut() {
            let phase = 2.0 * PI * firing_hz * sample_index as f64 / 48_000.0;
            // Fundamental present but quieter than the 2nd order, with the
            // 3rd/4th orders the HPS product needs.
            *value = (0.20 * phase.sin()
                + 0.55 * (2.0 * phase).sin()
                + 0.25 * (3.0 * phase).sin()
                + 0.12 * (4.0 * phase).sin()) as f32;
            sample_index += 1;
        }
        detector.process_audio_samples(&buffer);
    }

    let rpm = detector.detected_rpm();
    println!(
        "harmonic-rich -> {rpm} rpm (confidence {})",
        detector.confidence()
    );
    assert!(
        (rpm - expected_rpm).abs() < expected_rpm * 0.05,
        "HPS should report the fundamental {expected_rpm} rpm, got {rpm}"
    );
}

#[test]
fn ecu_engages_gear_immediately_on_a_rolling_start() {
    let mut ecu = VirtualEcu::new(reference_bike());

    let mut previous_gear = 0i32;
    let mut first_gear_frame = None;
    let mut wheelie_seen = false;

    for frame in 0..960usize {
        let t = frame as f64 * DT_PHYSICS;
        let mut ax = 0.0;
        let speed = speed_profile(t, &mut ax);
        let out = ecu.step(EcuInput {
            timestamp_nanos: (t * 1e9) as i64,
            dt_sec: DT_PHYSICS,
            true_speed_ms: speed,
            longitudinal_accel_ms2: ax,
            lean_angle_rad: lean_profile(t),
            pitch_angle_rad: pitch_profile(t),
            acoustic_rpm: 0.0,
            acoustic_confidence: 0.0,
        });

        // The sequential gearbox invariant the Kotlin guard also enforces.
        assert!(
            (out.current_gear - previous_gear).abs() <= 1,
            "gear jumped {previous_gear} -> {} at frame {frame}",
            out.current_gear
        );
        previous_gear = out.current_gear;

        if out.current_gear >= 1 && first_gear_frame.is_none() {
            first_gear_frame = Some(frame);
        }
        wheelie_seen |= out.is_wheelie_active;
        assert!((0..=3).contains(&out.shift_light_state_code));
    }

    let frame = first_gear_frame.expect("the ECU never selected first gear");
    assert!(
        frame < 180,
        "first gear only arrived at frame {frame} ({} s)",
        frame as f64 * DT_PHYSICS
    );
    assert!(
        wheelie_seen,
        "the 12 degree pitch window produced no wheelie"
    );
}

#[test]
fn telemetry_pack_matches_the_golden_ride() {
    let rows = golden("pack.csv");
    assert!(!rows.is_empty());

    let mut engine = TelemetryEngine::new(reference_bike());
    engine.configure_calibration_and_shift_light(true, 0.05, false, true, 8800.0, 9800.0, 0.18);
    engine.configure_drive_mode(1, 0.45, 0.90, 0.30, 0.60);
    engine.configure_ride_analyzers(true, 5.0, 3.8);
    engine.trigger_ignition_sweep(0);

    let r = bike_to_phone(8.0, 20.0, 5.0);
    let mut pack = [0.0f64; TELEMETRY_PACK_SIZE];
    let mut imu_sample = 0i64;
    let mut worst_speed = 0.0f64;

    for row in &rows {
        let frame = row[0] as usize;
        let frame_time = frame as f64 * DT_PHYSICS;

        while imu_sample as f64 * DT_IMU < frame_time {
            let t = imu_sample as f64 * DT_IMU;
            let mut ax = 0.0;
            let speed = speed_profile(t, &mut ax);
            let lean = lean_profile(t);
            let a_bike = Vec3::new(ax, speed * speed * lean.tan() / 30.0, GRAVITY);
            let a_phone = r.multiply_vec(a_bike);
            engine.ingest_imu_400hz(
                (t * 1e9) as i64,
                a_phone.x,
                a_phone.y,
                a_phone.z,
                0.0,
                0.0,
                0.0,
            );
            imu_sample += 1;
        }

        if frame % 12 == 0 {
            let gnss_time = frame_time - 0.05;
            let mut ignored = 0.0;
            let gnss_speed = if gnss_time > 0.0 {
                speed_profile(gnss_time, &mut ignored)
            } else {
                0.0
            };
            engine.ingest_gnss_doppler((frame_time * 1e9) as i64, gnss_speed, 0.0, 0.0, 0.18, 0.05);
        }

        assert!(engine.step_and_pack((frame_time * 1e9) as i64, &mut pack));
        worst_speed = worst_speed.max((pack[0] - row[1]).abs());
    }

    assert!(
        worst_speed < 0.10,
        "pipeline true speed diverged from the reference by {worst_speed:.4} m/s"
    );
}
