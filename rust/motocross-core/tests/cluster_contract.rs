//! Contract tests for the 32-double cluster packet.
//!
//! The packet is the G-lane transport between `motocross-core` and the Android
//! bridge. Its slot order, version, ranges and rejection behaviour are frozen
//! in `docs/SHADOW_MODE.md` §2.3 and in `rust/motocross-ffi/include/motocross.h`;
//! this file is the Rust side of that promise. A slot that moves, a buffer that
//! is read before it is checked, or a NaN that reaches the renderer fails here.

use motocross_core::cluster_packet::{
    telltale_mask, temp_zone_code, CLUSTER_SCHEMA_VERSION, CLUSTER_SLOTS,
    SLOT_BACKLIGHT_BRIGHTNESS, SLOT_BACKLIGHT_IS_NIGHT, SLOT_BACKLIGHT_LUX,
    SLOT_BACKLIGHT_NIGHT_FACTOR, SLOT_COLD_START_RPM_OFFSET, SLOT_COOLANT_C, SLOT_COOLANT_FRACTION,
    SLOT_FAN_ON, SLOT_FUEL_DISPLAYED_PERCENT, SLOT_FUEL_EMPTY, SLOT_FUEL_LITRES, SLOT_FUEL_PERCENT,
    SLOT_FUEL_RESERVE, SLOT_FUEL_SLOSH_PERCENT, SLOT_ODOMETER_TOTAL_KM,
    SLOT_ODOMETER_TOTAL_ROLLED_OVER, SLOT_ODOMETER_TRIP_A_KM, SLOT_ODOMETER_TRIP_B_KM,
    SLOT_RESERVED_0, SLOT_SCHEMA_VERSION, SLOT_TELLTALE_MASK, SLOT_TELLTALE_PROVE_OUT_ACTIVE,
    SLOT_TEMP_ZONE, SLOT_WHEEL_POSITION_0, SLOT_WHEEL_POSITION_6,
};
use motocross_core::{ClusterFrame, ClusterInputs, ClusterSystems, TellTaleStatus};

fn ride_inputs(step: usize) -> ClusterInputs {
    let t = step as f64 * 0.0025;
    ClusterInputs {
        dt_sec: 0.0025,
        speed_ms: 25.0,
        load: 0.6,
        lean_rad: if (4.0..7.0).contains(&t) { 0.4 } else { 0.0 },
        ambient_lux: 20.0,
        lights_on: true,
        ignition_on: true,
        telltales: TellTaleStatus {
            oil_pressure_ok: true,
            battery_ok: true,
            tc_active: step.is_multiple_of(2),
            neutral: false,
            low_beam: true,
            ..Default::default()
        },
    }
}

/// Two thousand 400 Hz frames of a warm-up ride from a 1 000 km, full-tank bike.
fn ride(steps: usize) -> ClusterFrame {
    let mut systems = ClusterSystems::new(1_000.0, 14.0, 20.0);
    let mut frame = systems.step(ClusterInputs {
        ignition_on: true,
        ambient_lux: 20.0,
        ..Default::default()
    });
    for step in 0..steps {
        frame = systems.step(ride_inputs(step));
    }
    frame
}

fn approx(actual: f64, expected: f64) -> bool {
    (actual - expected).abs() < 1e-12
}

#[test]
fn the_packet_is_thirty_two_slots_in_the_documented_order() {
    let slots = [
        SLOT_SCHEMA_VERSION,
        SLOT_COOLANT_C,
        SLOT_COOLANT_FRACTION,
        SLOT_TEMP_ZONE,
        SLOT_FAN_ON,
        SLOT_COLD_START_RPM_OFFSET,
        SLOT_FUEL_PERCENT,
        SLOT_FUEL_DISPLAYED_PERCENT,
        SLOT_FUEL_LITRES,
        SLOT_FUEL_RESERVE,
        SLOT_FUEL_EMPTY,
        SLOT_FUEL_SLOSH_PERCENT,
        SLOT_ODOMETER_TOTAL_KM,
        SLOT_ODOMETER_TRIP_A_KM,
        SLOT_ODOMETER_TRIP_B_KM,
        SLOT_WHEEL_POSITION_0,
        SLOT_WHEEL_POSITION_0 + 1,
        SLOT_WHEEL_POSITION_0 + 2,
        SLOT_WHEEL_POSITION_0 + 3,
        SLOT_WHEEL_POSITION_0 + 4,
        SLOT_WHEEL_POSITION_0 + 5,
        SLOT_WHEEL_POSITION_6,
        SLOT_ODOMETER_TOTAL_ROLLED_OVER,
        SLOT_TELLTALE_MASK,
        SLOT_TELLTALE_PROVE_OUT_ACTIVE,
        SLOT_BACKLIGHT_NIGHT_FACTOR,
        SLOT_BACKLIGHT_BRIGHTNESS,
        SLOT_BACKLIGHT_LUX,
        SLOT_BACKLIGHT_IS_NIGHT,
        SLOT_RESERVED_0,
        SLOT_RESERVED_0 + 1,
        SLOT_RESERVED_0 + 2,
    ];
    assert_eq!(slots.len(), CLUSTER_SLOTS);
    for (expected, actual) in slots.iter().enumerate() {
        assert_eq!(*actual, expected, "slot {expected} moved");
    }
    assert_eq!(SLOT_WHEEL_POSITION_6 - SLOT_WHEEL_POSITION_0, 6);
    assert_eq!(SLOT_RESERVED_0, 29);
}

#[test]
fn every_slot_carries_the_field_the_table_names() {
    let frame = ride(2_000);
    let packed = frame.pack_cluster();
    assert_eq!(packed.len(), CLUSTER_SLOTS);

    assert!(approx(packed[SLOT_SCHEMA_VERSION], CLUSTER_SCHEMA_VERSION));
    assert!(approx(packed[SLOT_COOLANT_C], frame.coolant_c));
    assert!(approx(
        packed[SLOT_COOLANT_FRACTION],
        frame.coolant_fraction
    ));
    assert!(approx(
        packed[SLOT_TEMP_ZONE],
        temp_zone_code(frame.temp_zone)
    ));
    assert!(approx(
        packed[SLOT_FAN_ON],
        if frame.fan_on { 1.0 } else { 0.0 }
    ));
    assert!(approx(
        packed[SLOT_COLD_START_RPM_OFFSET],
        frame.cold_start_rpm_offset
    ));

    assert!(approx(packed[SLOT_FUEL_PERCENT], frame.fuel.percent));
    assert!(approx(
        packed[SLOT_FUEL_DISPLAYED_PERCENT],
        frame.fuel.displayed_percent
    ));
    assert!(approx(packed[SLOT_FUEL_LITRES], frame.fuel.litres));
    assert!(approx(
        packed[SLOT_FUEL_RESERVE],
        if frame.fuel.reserve { 1.0 } else { 0.0 }
    ));
    assert!(approx(
        packed[SLOT_FUEL_EMPTY],
        if frame.fuel.empty { 1.0 } else { 0.0 }
    ));
    assert!(approx(
        packed[SLOT_FUEL_SLOSH_PERCENT],
        frame.fuel.slosh_percent
    ));

    assert!(approx(
        packed[SLOT_ODOMETER_TOTAL_KM],
        frame.odometer.total_km
    ));
    assert!(approx(
        packed[SLOT_ODOMETER_TRIP_A_KM],
        frame.odometer.trip_a_km
    ));
    assert!(approx(
        packed[SLOT_ODOMETER_TRIP_B_KM],
        frame.odometer.trip_b_km
    ));
    for (index, position) in frame.odometer.wheel_positions.iter().enumerate() {
        assert!(
            approx(packed[SLOT_WHEEL_POSITION_0 + index], *position),
            "wheel position {index} is not slot {}",
            SLOT_WHEEL_POSITION_0 + index
        );
    }
    assert!(approx(
        packed[SLOT_ODOMETER_TOTAL_ROLLED_OVER],
        if frame.odometer.total_rolled_over {
            1.0
        } else {
            0.0
        }
    ));

    assert!(approx(
        packed[SLOT_TELLTALE_MASK],
        telltale_mask(&frame.telltales) as f64
    ));
    assert!(approx(
        packed[SLOT_TELLTALE_PROVE_OUT_ACTIVE],
        if frame.telltales.prove_out_active {
            1.0
        } else {
            0.0
        }
    ));

    assert!(approx(
        packed[SLOT_BACKLIGHT_NIGHT_FACTOR],
        frame.backlight.night_factor as f64
    ));
    assert!(approx(
        packed[SLOT_BACKLIGHT_BRIGHTNESS],
        frame.backlight.brightness as f64
    ));
    assert!(approx(
        packed[SLOT_BACKLIGHT_LUX],
        frame.backlight.lux as f64
    ));
    assert!(approx(
        packed[SLOT_BACKLIGHT_IS_NIGHT],
        if frame.backlight.is_night { 1.0 } else { 0.0 }
    ));

    assert!(approx(packed[SLOT_RESERVED_0], 0.0));
    assert!(approx(packed[SLOT_RESERVED_0 + 1], 0.0));
    assert!(approx(packed[SLOT_RESERVED_0 + 2], 0.0));
}

#[test]
fn a_short_buffer_is_rejected_without_writing_a_single_slot() {
    let frame = ride(10);
    let mut short = [7.0f64; CLUSTER_SLOTS - 1];
    assert!(!frame.write_cluster(&mut short));
    assert!(
        short.iter().all(|value| approx(*value, 7.0)),
        "a rejected write must not touch the caller's buffer"
    );
}

/// The core crate forbids `unsafe`, so it cannot receive a null pointer; the
/// FFI layer's null tests live in `motocross-ffi`. The zero-length buffer is
/// the closest safe analogue and must be rejected the same way.
#[test]
fn an_empty_buffer_is_rejected_without_writing() {
    let frame = ride(10);
    let mut empty: [f64; 0] = [];
    assert!(!frame.write_cluster(&mut empty));
}

#[test]
fn hostile_inputs_never_produce_a_nan_or_infinity() {
    let mut systems = ClusterSystems::default();
    let frame = systems.step(ClusterInputs {
        dt_sec: f64::NAN,
        speed_ms: f64::INFINITY,
        load: f64::NEG_INFINITY,
        lean_rad: f64::NAN,
        ambient_lux: f32::NAN,
        lights_on: true,
        ignition_on: true,
        telltales: TellTaleStatus {
            ..Default::default()
        },
    });
    let packed = frame.pack_cluster();
    assert!(
        packed.iter().all(|value| value.is_finite()),
        "non-finite cluster slot: {packed:?}"
    );
}

#[test]
fn every_slot_stays_inside_the_documented_range() {
    let frame = ride(2_000);
    let packed = frame.pack_cluster();

    assert!((0.0..=1.0).contains(&packed[SLOT_COOLANT_FRACTION]));
    assert!((0.0..=3.0).contains(&packed[SLOT_TEMP_ZONE]));
    assert!((0.0..=100.0).contains(&packed[SLOT_FUEL_PERCENT]));
    assert!((0.0..=100.0).contains(&packed[SLOT_FUEL_DISPLAYED_PERCENT]));
    assert!(packed[SLOT_FUEL_LITRES] >= 0.0);
    assert!((-3.0..=3.0).contains(&packed[SLOT_FUEL_SLOSH_PERCENT]));
    assert!((0.0..=999_999.9).contains(&packed[SLOT_ODOMETER_TOTAL_KM]));
    assert!((0.0..=999_999.9).contains(&packed[SLOT_ODOMETER_TRIP_A_KM]));
    assert!((0.0..=999_999.9).contains(&packed[SLOT_ODOMETER_TRIP_B_KM]));
    for (offset, value) in packed[SLOT_WHEEL_POSITION_0..=SLOT_WHEEL_POSITION_6]
        .iter()
        .enumerate()
    {
        assert!(
            (0.0..=9.999).contains(value),
            "wheel slot {} out of range: {value}",
            SLOT_WHEEL_POSITION_0 + offset
        );
    }
    let mask = packed[SLOT_TELLTALE_MASK] as u32;
    assert_eq!(mask & !0x1fff, 0, "bits 13..=31 must stay zero");
    assert!((0.0..=1.0).contains(&packed[SLOT_BACKLIGHT_NIGHT_FACTOR]));
    assert!((0.25..=1.0).contains(&packed[SLOT_BACKLIGHT_BRIGHTNESS]));
    assert!((0.0..=100_000.0).contains(&packed[SLOT_BACKLIGHT_LUX]));
}

#[test]
fn the_same_input_stream_produces_the_same_bytes() {
    let mut a = ClusterSystems::new(1_000.0, 14.0, 20.0);
    let mut b = ClusterSystems::new(1_000.0, 14.0, 20.0);
    let warmup = ClusterInputs {
        ignition_on: true,
        ambient_lux: 20.0,
        ..Default::default()
    };
    let fa = a.step(warmup);
    let fb = b.step(warmup);
    let mut first = fa.pack_cluster();
    assert_eq!(
        first.map(f64::to_bits),
        fb.pack_cluster().map(f64::to_bits),
        "the first frame already differs"
    );
    for step in 0..2_000 {
        let fa = a.step(ride_inputs(step));
        let fb = b.step(ride_inputs(step));
        first = fa.pack_cluster();
        assert_eq!(
            first.map(f64::to_bits),
            fb.pack_cluster().map(f64::to_bits),
            "non-deterministic cluster packet at step {step}"
        );
    }
    // The same frame written twice is the same bytes too.
    let frame = ride(2_000);
    assert_eq!(
        frame.pack_cluster().map(f64::to_bits),
        frame.pack_cluster().map(f64::to_bits)
    );
}

#[test]
fn the_seeded_odometer_and_fuel_survive_a_ride_and_the_trips_reset() {
    let mut systems = ClusterSystems::new(1_000.0, 14.0, 20.0);
    let mut frame = systems.step(ClusterInputs {
        ignition_on: true,
        ..Default::default()
    });
    for step in 0..4_000 {
        frame = systems.step(ride_inputs(step));
    }
    // 10 s at 25 m/s is 250 m.
    assert!((frame.odometer.total_km - 1_000.25).abs() < 0.02);
    assert!((frame.odometer.trip_a_km - 0.25).abs() < 0.02);
    assert!((frame.odometer.trip_b_km - 0.25).abs() < 0.02);
    assert!(frame.fuel.litres < 14.0);

    systems.odometer.reset_trip_a();
    let frame = systems.step(ride_inputs(4_001));
    assert!(frame.odometer.trip_a_km < 0.01);
    assert!(frame.odometer.trip_b_km > 0.25);

    systems.refuel(100.0);
    assert!((systems.fuel.level_l - systems.fuel.capacity_l).abs() < 1e-9);
    let frame = systems.step(ride_inputs(4_002));
    assert!(frame.fuel.litres > 13.99);
    assert!(!frame.fuel.reserve);
    assert!(frame.fuel.percent > 99.0);
}
