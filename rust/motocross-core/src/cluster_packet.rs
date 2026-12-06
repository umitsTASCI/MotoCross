//! The 32-double cluster packet: thermal, fuel, odometer, tell-tales and
//! backlight in one frame.
//!
//! Contract: `docs/SHADOW_MODE.md` §2.3. The surface is **versioned and
//! append-only**: slot 0 carries [`CLUSTER_SCHEMA_VERSION`], the slot indices
//! never move, and new fields either take one of the reserved tail slots or are
//! appended after slot 31 behind a version bump. `include/motocross.h` pins the
//! same order for the Android bridge and `tests/cluster_contract.rs` pins it
//! from the Rust side.
//!
//! Every value is written finite: a hostile input can never leak a NaN or an
//! infinity into the renderer. The writer allocates nothing and is a pure
//! function of the frame it is handed, so the same frame always produces the
//! same bytes.

use crate::systems::ClusterFrame;
use crate::telltale::{TellTaleFrame, TellTaleStatus};
use crate::thermal::TempZone;

/// Number of doubles in the cluster pack (`MC_CLUSTER_SLOTS`).
pub const CLUSTER_SLOTS: usize = 32;

/// Slot 0. Bump only for an incompatible change; an append-only growth keeps
/// this value, because the old slots still mean what they meant.
pub const CLUSTER_SCHEMA_VERSION: f64 = 1.0;

pub const SLOT_SCHEMA_VERSION: usize = 0;
pub const SLOT_COOLANT_C: usize = 1;
pub const SLOT_COOLANT_FRACTION: usize = 2;
pub const SLOT_TEMP_ZONE: usize = 3;
pub const SLOT_FAN_ON: usize = 4;
pub const SLOT_COLD_START_RPM_OFFSET: usize = 5;
pub const SLOT_FUEL_PERCENT: usize = 6;
pub const SLOT_FUEL_DISPLAYED_PERCENT: usize = 7;
pub const SLOT_FUEL_LITRES: usize = 8;
pub const SLOT_FUEL_RESERVE: usize = 9;
pub const SLOT_FUEL_EMPTY: usize = 10;
pub const SLOT_FUEL_SLOSH_PERCENT: usize = 11;
pub const SLOT_ODOMETER_TOTAL_KM: usize = 12;
pub const SLOT_ODOMETER_TRIP_A_KM: usize = 13;
pub const SLOT_ODOMETER_TRIP_B_KM: usize = 14;
/// Slots 15..=21: `wheel_positions[0..=6]`, the tenths drum first.
pub const SLOT_WHEEL_POSITION_0: usize = 15;
pub const SLOT_WHEEL_POSITION_6: usize = 21;
pub const SLOT_ODOMETER_TOTAL_ROLLED_OVER: usize = 22;
pub const SLOT_TELLTALE_MASK: usize = 23;
pub const SLOT_TELLTALE_PROVE_OUT_ACTIVE: usize = 24;
pub const SLOT_BACKLIGHT_NIGHT_FACTOR: usize = 25;
pub const SLOT_BACKLIGHT_BRIGHTNESS: usize = 26;
pub const SLOT_BACKLIGHT_LUX: usize = 27;
pub const SLOT_BACKLIGHT_IS_NIGHT: usize = 28;
/// Slots 29..=31 are reserved and always `0.0`; append here.
pub const SLOT_RESERVED_0: usize = 29;

/// Tell-tale bits, LSB first. Bits 0..=12 are the output lamp order of
/// `docs/SHADOW_MODE.md` §2.3; bits 13 and 14 are **input-only** signals that
/// have no lamp in v1, and bit 12 is ignored on input because the master
/// warning is derived, never supplied.
pub const TT_OIL_PRESSURE: u32 = 1 << 0;
pub const TT_BATTERY: u32 = 1 << 1;
pub const TT_COOLANT_HOT: u32 = 1 << 2;
pub const TT_FUEL_RESERVE: u32 = 1 << 3;
pub const TT_ABS: u32 = 1 << 4;
pub const TT_TC: u32 = 1 << 5;
pub const TT_NEUTRAL: u32 = 1 << 6;
pub const TT_HIGH_BEAM: u32 = 1 << 7;
pub const TT_LOW_BEAM: u32 = 1 << 8;
pub const TT_TURN_LEFT: u32 = 1 << 9;
pub const TT_TURN_RIGHT: u32 = 1 << 10;
pub const TT_CHECK_ENGINE: u32 = 1 << 11;
pub const TT_MASTER_WARNING: u32 = 1 << 12;
pub const TT_HAZARD: u32 = 1 << 13;
pub const TT_SHIFT_NOW: u32 = 1 << 14;

impl ClusterFrame {
    /// Writes exactly [`CLUSTER_SLOTS`] doubles into `out`. Returns `false` and
    /// writes nothing if the buffer is short.
    pub fn write_cluster(&self, out: &mut [f64]) -> bool {
        if out.len() < CLUSTER_SLOTS {
            return false;
        }
        out[SLOT_SCHEMA_VERSION] = CLUSTER_SCHEMA_VERSION;
        out[SLOT_COOLANT_C] = finite(self.coolant_c, 0.0);
        out[SLOT_COOLANT_FRACTION] = finite(self.coolant_fraction, 0.0).clamp(0.0, 1.0);
        out[SLOT_TEMP_ZONE] = temp_zone_code(self.temp_zone);
        out[SLOT_FAN_ON] = bool_slot(self.fan_on);
        out[SLOT_COLD_START_RPM_OFFSET] = finite(self.cold_start_rpm_offset, 0.0).max(0.0);

        out[SLOT_FUEL_PERCENT] = finite(self.fuel.percent, 0.0).clamp(0.0, 100.0);
        out[SLOT_FUEL_DISPLAYED_PERCENT] =
            finite(self.fuel.displayed_percent, 0.0).clamp(0.0, 100.0);
        out[SLOT_FUEL_LITRES] = finite(self.fuel.litres, 0.0).max(0.0);
        out[SLOT_FUEL_RESERVE] = bool_slot(self.fuel.reserve);
        out[SLOT_FUEL_EMPTY] = bool_slot(self.fuel.empty);
        out[SLOT_FUEL_SLOSH_PERCENT] = finite(self.fuel.slosh_percent, 0.0).clamp(-3.0, 3.0);

        out[SLOT_ODOMETER_TOTAL_KM] = finite(self.odometer.total_km, 0.0).clamp(0.0, 999_999.9);
        out[SLOT_ODOMETER_TRIP_A_KM] = finite(self.odometer.trip_a_km, 0.0).clamp(0.0, 999_999.9);
        out[SLOT_ODOMETER_TRIP_B_KM] = finite(self.odometer.trip_b_km, 0.0).clamp(0.0, 999_999.9);
        for (index, position) in self.odometer.wheel_positions.iter().enumerate() {
            // A drum never rests past 9.999; the carry for the drum above is
            // encoded in the last tenth of the revolution, not in this value.
            out[SLOT_WHEEL_POSITION_0 + index] = finite(*position, 0.0).clamp(0.0, 9.999);
        }
        out[SLOT_ODOMETER_TOTAL_ROLLED_OVER] = bool_slot(self.odometer.total_rolled_over);

        out[SLOT_TELLTALE_MASK] = telltale_mask(&self.telltales) as f64;
        out[SLOT_TELLTALE_PROVE_OUT_ACTIVE] = bool_slot(self.telltales.prove_out_active);

        out[SLOT_BACKLIGHT_NIGHT_FACTOR] =
            finite(self.backlight.night_factor as f64, 0.0).clamp(0.0, 1.0);
        out[SLOT_BACKLIGHT_BRIGHTNESS] =
            finite(self.backlight.brightness as f64, 0.25).clamp(0.25, 1.0);
        out[SLOT_BACKLIGHT_LUX] = finite(self.backlight.lux as f64, 0.0).clamp(0.0, 100_000.0);
        out[SLOT_BACKLIGHT_IS_NIGHT] = bool_slot(self.backlight.is_night);

        out[SLOT_RESERVED_0] = 0.0;
        out[SLOT_RESERVED_0 + 1] = 0.0;
        out[SLOT_RESERVED_0 + 2] = 0.0;
        true
    }

    /// Convenience for tests and desktop tools; the FFI path uses
    /// [`ClusterFrame::write_cluster`] so the hot loop never builds an array.
    pub fn pack_cluster(&self) -> [f64; CLUSTER_SLOTS] {
        let mut out = [0.0f64; CLUSTER_SLOTS];
        // `debug_assert!` would not evaluate the call in a release build; the
        // write must happen first.
        let wrote = self.write_cluster(&mut out);
        debug_assert!(wrote);
        out
    }
}

/// `0` cold, `1` normal, `2` warm, `3` hot. Exact enum codes, never scaled.
pub fn temp_zone_code(zone: TempZone) -> f64 {
    match zone {
        TempZone::Cold => 0.0,
        TempZone::Normal => 1.0,
        TempZone::Warm => 2.0,
        TempZone::Hot => 3.0,
    }
}

/// The 13-bit lamp mask of §2.3, built from the controller's frame.
pub fn telltale_mask(frame: &TellTaleFrame) -> u32 {
    bit(frame.oil_pressure, TT_OIL_PRESSURE)
        | bit(frame.battery, TT_BATTERY)
        | bit(frame.coolant, TT_COOLANT_HOT)
        | bit(frame.fuel, TT_FUEL_RESERVE)
        | bit(frame.abs, TT_ABS)
        | bit(frame.tc, TT_TC)
        | bit(frame.neutral, TT_NEUTRAL)
        | bit(frame.high_beam, TT_HIGH_BEAM)
        | bit(frame.low_beam, TT_LOW_BEAM)
        | bit(frame.turn_left, TT_TURN_LEFT)
        | bit(frame.turn_right, TT_TURN_RIGHT)
        | bit(frame.check_engine, TT_CHECK_ENGINE)
        | bit(frame.master_warning, TT_MASTER_WARNING)
}

/// Decodes the caller's tell-tale conditions. Bits 0..=11 match the lamp order
/// above with fault semantics (`oil pressure` set = low pressure); bit 12 is
/// ignored because the master warning is derived; bits 13/14 carry hazard and
/// shift-now, which have no lamp in v1. Bits 15..=31 are ignored.
pub fn telltale_status_from_flags(flags: u32) -> TellTaleStatus {
    TellTaleStatus {
        oil_pressure_ok: flags & TT_OIL_PRESSURE == 0,
        battery_ok: flags & TT_BATTERY == 0,
        coolant_hot: flags & TT_COOLANT_HOT != 0,
        fuel_reserve: flags & TT_FUEL_RESERVE != 0,
        abs_fault: flags & TT_ABS != 0,
        tc_active: flags & TT_TC != 0,
        neutral: flags & TT_NEUTRAL != 0,
        high_beam: flags & TT_HIGH_BEAM != 0,
        low_beam: flags & TT_LOW_BEAM != 0,
        turn_left: flags & TT_TURN_LEFT != 0,
        turn_right: flags & TT_TURN_RIGHT != 0,
        hazard: flags & TT_HAZARD != 0,
        shift_now: flags & TT_SHIFT_NOW != 0,
        check_engine: flags & TT_CHECK_ENGINE != 0,
    }
}

#[inline]
fn finite(value: f64, fallback: f64) -> f64 {
    if value.is_finite() {
        value
    } else {
        fallback
    }
}

#[inline]
fn bool_slot(value: bool) -> f64 {
    if value {
        1.0
    } else {
        0.0
    }
}

#[inline]
fn bit(condition: bool, mask: u32) -> u32 {
    if condition {
        mask
    } else {
        0
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::systems::ClusterInputs;

    #[test]
    fn the_named_slots_are_dense_and_ordered() {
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
        assert_eq!(SLOT_WHEEL_POSITION_6, SLOT_WHEEL_POSITION_0 + 6);
        assert_eq!(SLOT_RESERVED_0, 29);
    }

    #[test]
    fn a_default_frame_packs_thirty_two_finite_values() {
        let mut systems = crate::systems::ClusterSystems::default();
        let frame = systems.step(ClusterInputs::default());
        let packed = frame.pack_cluster();
        assert_eq!(packed.len(), CLUSTER_SLOTS);
        assert!(packed.iter().all(|value| value.is_finite()));
        assert!(
            (packed[SLOT_SCHEMA_VERSION] - CLUSTER_SCHEMA_VERSION).abs() < f64::EPSILON,
            "schema slot {} vs version {}",
            packed[SLOT_SCHEMA_VERSION],
            CLUSTER_SCHEMA_VERSION
        );
        assert_eq!(packed[SLOT_RESERVED_0], 0.0);
        assert_eq!(packed[SLOT_RESERVED_0 + 1], 0.0);
        assert_eq!(packed[SLOT_RESERVED_0 + 2], 0.0);
    }

    #[test]
    fn every_lamp_bit_matches_the_documented_order() {
        fn frame_with(lamp: usize) -> TellTaleFrame {
            let mut frame = TellTaleFrame {
                prove_out_active: false,
                oil_pressure: false,
                battery: false,
                coolant: false,
                fuel: false,
                abs: false,
                tc: false,
                neutral: false,
                high_beam: false,
                low_beam: false,
                turn_left: false,
                turn_right: false,
                check_engine: false,
                master_warning: false,
            };
            match lamp {
                0 => frame.oil_pressure = true,
                1 => frame.battery = true,
                2 => frame.coolant = true,
                3 => frame.fuel = true,
                4 => frame.abs = true,
                5 => frame.tc = true,
                6 => frame.neutral = true,
                7 => frame.high_beam = true,
                8 => frame.low_beam = true,
                9 => frame.turn_left = true,
                10 => frame.turn_right = true,
                11 => frame.check_engine = true,
                12 => frame.master_warning = true,
                _ => panic!("there is no lamp {lamp}"),
            }
            frame
        }

        for lamp in 0..=12 {
            assert_eq!(telltale_mask(&frame_with(lamp)), 1u32 << lamp, "bit {lamp}");
        }
    }

    #[test]
    fn the_input_flags_round_trip_through_the_status() {
        let flags = TT_OIL_PRESSURE
            | TT_BATTERY
            | TT_COOLANT_HOT
            | TT_FUEL_RESERVE
            | TT_ABS
            | TT_TC
            | TT_NEUTRAL
            | TT_HIGH_BEAM
            | TT_LOW_BEAM
            | TT_TURN_LEFT
            | TT_TURN_RIGHT
            | TT_CHECK_ENGINE
            | TT_HAZARD
            | TT_SHIFT_NOW;
        let status = telltale_status_from_flags(flags);
        assert!(!status.oil_pressure_ok);
        assert!(!status.battery_ok);
        assert!(status.coolant_hot);
        assert!(status.fuel_reserve);
        assert!(status.abs_fault);
        assert!(status.tc_active);
        assert!(status.neutral);
        assert!(status.high_beam);
        assert!(status.low_beam);
        assert!(status.turn_left);
        assert!(status.turn_right);
        assert!(status.check_engine);
        assert!(status.hazard);
        assert!(status.shift_now);

        let healthy = telltale_status_from_flags(0);
        assert!(healthy.oil_pressure_ok);
        assert!(healthy.battery_ok);
        assert!(!healthy.coolant_hot);
        // Bit 12 is the output master warning; an input must not set it.
        let master_only = telltale_status_from_flags(TT_MASTER_WARNING);
        assert!(master_only.oil_pressure_ok);
        assert!(!master_only.abs_fault);
        assert!(!master_only.hazard);
    }

    #[test]
    fn each_temperature_zone_has_its_exact_code() {
        assert_eq!(temp_zone_code(TempZone::Cold), 0.0);
        assert_eq!(temp_zone_code(TempZone::Normal), 1.0);
        assert_eq!(temp_zone_code(TempZone::Warm), 2.0);
        assert_eq!(temp_zone_code(TempZone::Hot), 3.0);
    }
}
