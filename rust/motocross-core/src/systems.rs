//! The non-ECU half of a real cluster: temperature, fuel, odometer, lamps and
//! backlight, composed into one object the bridge can own.
//!
//! These systems deliberately live *beside* `Ecu::step` instead of inside it:
//! `Ecu` must keep producing the ported C++ golden bit-for-bit until the parity
//! gates in `docs/RUST_MIGRATION.md` pass. `ClusterSystems::step` is the new
//! surface the renderers read, and it is a pure function of its inputs plus
//! struct state, exactly like the ECU.

use crate::backlight::{BacklightFrame, BacklightModel};
use crate::fuel::{FuelFrame, FuelModel};
use crate::odometer::{Odometer, OdometerFrame};
use crate::telltale::{TellTaleController, TellTaleFrame, TellTaleStatus};
use crate::thermal::{ColdStart, TempZone, ThermalModel};

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ClusterInputs {
    pub dt_sec: f64,
    /// True ground speed, m/s.
    pub speed_ms: f64,
    /// Engine load 0..1 (idle..full throttle).
    pub load: f64,
    pub lean_rad: f64,
    pub ambient_lux: f32,
    pub lights_on: bool,
    pub ignition_on: bool,
    pub telltales: TellTaleStatus,
}

impl Default for ClusterInputs {
    fn default() -> Self {
        Self {
            dt_sec: 0.0025,
            speed_ms: 0.0,
            load: 0.0,
            lean_rad: 0.0,
            ambient_lux: 500.0,
            lights_on: false,
            ignition_on: false,
            telltales: TellTaleStatus::default(),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct ClusterFrame {
    /// Extra rpm added to the idle target while the engine is cold.
    pub cold_start_rpm_offset: f64,
    pub coolant_c: f64,
    pub coolant_fraction: f64,
    pub temp_zone: TempZone,
    pub fan_on: bool,
    pub fuel: FuelFrame,
    pub odometer: OdometerFrame,
    pub telltales: TellTaleFrame,
    pub backlight: BacklightFrame,
}

#[derive(Debug, Clone, PartialEq, Default)]
pub struct ClusterSystems {
    pub thermal: ThermalModel,
    pub fuel: FuelModel,
    pub odometer: Odometer,
    pub telltales: TellTaleController,
    pub backlight: BacklightModel,
    pub cold_start: ColdStart,
    prev_ignition_on: bool,
}

impl ClusterSystems {
    /// Cold bike on a cold morning: 22 °C coolant, ambient light measured by the
    /// caller, full tank, zero km.
    pub fn new(total_km: f64, tank_l: f64, ambient_c: f64) -> Self {
        Self {
            thermal: ThermalModel::new(ambient_c),
            fuel: FuelModel::new(14.0, tank_l),
            odometer: Odometer::new(total_km),
            ..Default::default()
        }
    }

    pub fn set_tank_capacity(&mut self, capacity_l: f64) {
        if !capacity_l.is_finite() || capacity_l <= 0.0 {
            return;
        }
        let ratio = (self.fuel.level_l / self.fuel.capacity_l.max(0.1)).clamp(0.0, 1.0);
        self.fuel.capacity_l = capacity_l.clamp(1.0, 40.0);
        self.fuel.level_l = self.fuel.capacity_l * ratio;
    }

    pub fn refuel(&mut self, litres: f64) {
        self.fuel.refuel(litres);
    }

    pub fn step(&mut self, input: ClusterInputs) -> ClusterFrame {
        let dt = if input.dt_sec.is_finite() {
            input.dt_sec.clamp(0.001, 1.0)
        } else {
            0.001
        };
        let speed = if input.speed_ms.is_finite() {
            input.speed_ms.max(0.0)
        } else {
            0.0
        };
        let load = if input.load.is_finite() {
            input.load.clamp(0.0, 1.0)
        } else {
            0.0
        };

        // Ignition edges own the cold-start flare and the tell-tale prove-out.
        if input.ignition_on && !self.prev_ignition_on {
            self.cold_start.start();
            self.telltales.ignition_on();
        } else if !input.ignition_on && self.prev_ignition_on {
            self.telltales.ignition_off();
        }
        self.prev_ignition_on = input.ignition_on;

        if input.ignition_on {
            self.cold_start.step(dt);
            self.thermal.step(dt, load, speed);
            self.odometer.add_distance(speed * dt);
        }

        let fuel = self
            .fuel
            .step(dt, speed, load, input.lean_rad, input.lights_on);
        let telltales = self.telltales.step(dt, &input.telltales);
        let backlight = self.backlight.step(dt as f32, input.ambient_lux);

        ClusterFrame {
            cold_start_rpm_offset: if input.ignition_on {
                self.cold_start.rpm_offset()
            } else {
                0.0
            },
            coolant_c: self.thermal.coolant_c,
            coolant_fraction: self.thermal.normalized(),
            temp_zone: self.thermal.zone(),
            fan_on: self.thermal.fan_on,
            fuel,
            odometer: self.odometer.frame(),
            telltales,
            backlight,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn key_on_starts_the_flare_and_the_lamp_test() {
        let mut systems = ClusterSystems::default();
        let frame = systems.step(ClusterInputs {
            ignition_on: true,
            ambient_lux: 20.0,
            ..Default::default()
        });
        assert!(frame.cold_start_rpm_offset > 0.0);
        assert!(frame.telltales.prove_out_active);
        assert!(frame.backlight.is_night);
    }

    #[test]
    fn a_ten_second_ride_warms_up_burns_fuel_and_turns_the_wheels() {
        let mut systems = ClusterSystems::new(1000.0, 14.0, 20.0);
        systems.step(ClusterInputs {
            ignition_on: true,
            ..Default::default()
        });
        let mut frame = systems.step(ClusterInputs {
            ignition_on: true,
            ..Default::default()
        });
        for _ in 0..12_000 {
            frame = systems.step(ClusterInputs {
                dt_sec: 0.0025,
                speed_ms: 25.0,
                load: 0.7,
                ignition_on: true,
                ..Default::default()
            });
        }
        assert!(
            frame.coolant_c > 40.0,
            "coolant did not warm: {}",
            frame.coolant_c
        );
        assert!(frame.fuel.litres < 14.0);
        assert!((frame.odometer.total_km - 1000.75).abs() < 0.02);
        assert!(frame.cold_start_rpm_offset >= 0.0);
    }

    #[test]
    fn a_parked_engine_with_the_key_on_does_not_warm_much() {
        let mut systems = ClusterSystems::new(0.0, 14.0, 20.0);
        let mut frame = systems.step(ClusterInputs {
            ignition_on: true,
            ..Default::default()
        });
        for _ in 0..800 {
            frame = systems.step(ClusterInputs {
                dt_sec: 0.0025,
                ignition_on: true,
                ..Default::default()
            });
        }
        assert!(frame.coolant_c < 40.0);
        assert_eq!(frame.odometer.total_km, 0.0);
    }

    #[test]
    fn refuelling_never_exceeds_the_tank() {
        let mut systems = ClusterSystems::new(0.0, 1.0, 22.0);
        systems.refuel(100.0);
        assert!((systems.fuel.level_l - 14.0).abs() < 1e-9);
    }

    #[test]
    fn the_frame_is_finite_under_hostile_input() {
        let mut systems = ClusterSystems::default();
        let frame = systems.step(ClusterInputs {
            dt_sec: f64::NAN,
            speed_ms: f64::NEG_INFINITY,
            load: f64::NAN,
            lean_rad: f64::INFINITY,
            ambient_lux: f32::NAN,
            lights_on: true,
            ignition_on: true,
            telltales: TellTaleStatus::default(),
        });
        assert!(frame.coolant_c.is_finite());
        assert!(frame.fuel.litres.is_finite());
        assert!(frame.odometer.total_km.is_finite());
        assert!(frame.backlight.brightness.is_finite());
    }
}
