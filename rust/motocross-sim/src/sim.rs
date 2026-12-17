//! 400 Hz vehicle physics: drivetrain, brakes, lean, wheelie, stoppie, grip and sticky crash.

use std::f64::consts::{PI, TAU};

use motocross_core::bike::{BikeConfig, GRAVITY, MAX_GEARS};
use motocross_core::tire;

use crate::controls::{Controls, Surface};
use crate::STEP_DT;

const GRIP_COEFF: f64 = 1.25;
const MAX_LEAN_RAD: f64 = 0.87;
const LEAN_RATE_RAD_S: f64 = 1.6;

#[derive(Debug, Clone, Copy, PartialEq, Default)]
pub struct SimState {
    pub time_s: f64,
    pub speed_ms: f64,
    pub rpm: f64,
    pub gear: u8,
    pub lean_rad: f64,
    pub pitch_rad: f64,
    pub heading_rad: f64,
    pub x_m: f64,
    pub y_m: f64,
    pub odometer_m: f64,
    pub accel_ms2: f64,
    pub effective_radius_mm: f64,
    pub wheelie: bool,
    pub stoppie: bool,
    pub crashed: bool,
}

/// Deterministic 400 Hz motorcycle simulator; `step()` allocates and locks nothing.
#[derive(Debug, Clone)]
pub struct Sim {
    bike: BikeConfig,
    surface: Surface,
    controls: Controls,
    state: SimState,
    prev_gear_up: bool,
    prev_gear_down: bool,
    shift_cooldown_s: f64,
}

impl Sim {
    pub fn new(bike: BikeConfig) -> Self {
        let bike = bike.sanitized();
        let state = initial_state(&bike);
        Self {
            bike,
            surface: Surface::Road,
            controls: Controls::default(),
            state,
            prev_gear_up: false,
            prev_gear_down: false,
            shift_cooldown_s: 0.0,
        }
    }

    pub fn reset(&mut self) {
        self.controls = Controls::default();
        self.state = initial_state(&self.bike);
        self.prev_gear_up = false;
        self.prev_gear_down = false;
        self.shift_cooldown_s = 0.0;
    }

    pub fn set_controls(&mut self, controls: Controls) {
        self.controls = controls.sanitized();
    }

    pub fn controls(&self) -> Controls {
        self.controls
    }

    pub fn set_surface(&mut self, surface: Surface) {
        self.surface = surface;
    }

    pub fn surface(&self) -> Surface {
        self.surface
    }

    pub fn state(&self) -> SimState {
        self.state
    }

    pub fn bike(&self) -> &BikeConfig {
        &self.bike
    }

    pub fn step(&mut self) {
        let dt = STEP_DT;
        let controls = self.controls;
        let bike = &self.bike;
        let old = self.state;
        let mu = self.surface.grip() * GRIP_COEFF;
        let lean_limit = mu.atan();
        let requested_lean = (controls.lean * MAX_LEAN_RAD).clamp(-MAX_LEAN_RAD, MAX_LEAN_RAD);
        let lowsided =
            !old.crashed && old.speed_ms > 2.0 && requested_lean.abs() > lean_limit + 0.08;

        if old.crashed || lowsided {
            let speed = (old.speed_ms - 8.0 * dt).max(0.0);
            let coast = 0.5 * (old.speed_ms + speed) * dt;
            let heading = old.heading_rad;
            let positive = old.lean_rad > 0.0
                || (old.lean_rad.is_nan() || old.lean_rad >= 0.0) && requested_lean >= 0.0;
            let lean_sign = if positive { 1.0 } else { -1.0 };
            self.prev_gear_up = controls.gear_up;
            self.prev_gear_down = controls.gear_down;
            self.state = SimState {
                time_s: old.time_s + dt,
                speed_ms: speed,
                rpm: (old.rpm - 6000.0 * dt).max(0.0),
                gear: old.gear,
                lean_rad: approach(old.lean_rad, lean_sign * 1.2, LEAN_RATE_RAD_S * dt),
                pitch_rad: approach(old.pitch_rad, 0.0, 2.2 * dt),
                heading_rad: heading,
                x_m: old.x_m + coast * heading.sin(),
                y_m: old.y_m + coast * heading.cos(),
                odometer_m: old.odometer_m + coast,
                accel_ms2: if speed > 0.0 { -8.0 } else { 0.0 },
                effective_radius_mm: old.effective_radius_mm,
                wheelie: false,
                stoppie: false,
                crashed: true,
            };
            return;
        }

        self.shift_cooldown_s = (self.shift_cooldown_s - dt).max(0.0);
        let up_edge = controls.gear_up && !self.prev_gear_up;
        let down_edge = controls.gear_down && !self.prev_gear_down;
        self.prev_gear_up = controls.gear_up;
        self.prev_gear_down = controls.gear_down;
        let gear = if self.shift_cooldown_s <= 0.0 && up_edge && old.gear < bike.max_gears() as u8 {
            self.shift_cooldown_s = bike.transmission.shift_cooldown_sec();
            old.gear + 1
        } else if self.shift_cooldown_s <= 0.0 && down_edge && old.gear > 0 {
            self.shift_cooldown_s = bike.transmission.shift_cooldown_sec();
            old.gear - 1
        } else {
            old.gear
        };

        let lean_bound = lean_limit.min(MAX_LEAN_RAD);
        let lean_target = requested_lean.clamp(-lean_bound, lean_bound);
        let lean_rad = approach(old.lean_rad, lean_target, LEAN_RATE_RAD_S * dt);
        let tan_lean = lean_rad.tan();
        let long_grip = (mu * mu - tan_lean * tan_lean).max(0.0).sqrt();
        let weight = bike.total_mass_kg * GRAVITY;
        let traction = weight * long_grip;

        let tire_out = tire::solve(bike, old.speed_ms, old.accel_ms2, lean_rad);
        let radius_mm = tire_out.effective_radius_mm;
        let radius_m = (radius_mm / 1000.0).max(0.01);
        let kinematic_rpm = if gear > 0 {
            tire_out.kinematic_rpm_per_gear[(gear as usize - 1).min(MAX_GEARS - 1)]
        } else {
            0.0
        };
        let free_rpm = bike.idle_rpm + controls.throttle * (bike.redline_rpm - bike.idle_rpm);
        let rpm_target = kinematic_rpm.max(free_rpm);
        let rpm = if rpm_target >= old.rpm {
            approach(old.rpm, rpm_target, 18_000.0 * dt)
        } else {
            approach(old.rpm, rpm_target, 24_000.0 * dt)
        }
        .clamp(0.0, bike.rev_limiter_rpm);

        let efficiency = bike.drivetrain_efficiency.clamp(0.75, 0.98);
        let total_ratio = if gear > 0 {
            bike.primary_reduction_ratio * bike.final_drive_ratio() * bike.gear_ratio(gear)
        } else {
            0.0
        };
        let throttle_eff = if rpm >= bike.rev_limiter_rpm {
            0.0
        } else {
            controls.throttle
        };
        let mut drive_force = 0.0;
        if total_ratio > 0.0 {
            if throttle_eff > 0.0 {
                drive_force =
                    (bike.torque_at(rpm) * total_ratio * efficiency / radius_m).min(traction);
            } else if kinematic_rpm > bike.idle_rpm {
                let brake_torque = 6.0 * (rpm / bike.redline_rpm).min(1.0);
                drive_force = -(brake_torque * total_ratio * efficiency / radius_m);
            }
        }
        let drive_force = drive_force.clamp(-traction, traction);
        let brake_force = if old.speed_ms > 0.0 {
            controls.brake * traction
        } else {
            0.0
        };
        let drag_force = 0.5 * 1.225 * bike.drag_cda * old.speed_ms * old.speed_ms;
        let rolling_force = if old.speed_ms > 0.05 {
            0.015 * weight
        } else {
            0.0
        };
        let accel = (drive_force - brake_force - drag_force - rolling_force) / bike.total_mass_kg;
        let raw_speed = old.speed_ms + accel * dt;
        let (speed, accel) = if raw_speed <= 0.0 {
            (0.0, 0.0)
        } else {
            (raw_speed, accel)
        };

        let wheelie_target = ((drive_force.max(0.0) / weight - 0.72) * 3.2).clamp(0.0, 0.75);
        let stoppie_mag = ((brake_force / weight - 0.55) * 2.0).clamp(0.0, 0.5);
        let pitch_target = if speed > 4.0 && brake_force > 0.0 && stoppie_mag > 0.0 {
            -stoppie_mag
        } else {
            wheelie_target
        };
        let pitch_rad = approach(old.pitch_rad, pitch_target, 2.2 * dt);

        let yaw_rate = if speed > 0.1 {
            (GRAVITY * lean_rad.tan() / speed.max(2.0)).clamp(-2.5, 2.5)
        } else {
            0.0
        };
        let heading_rad = wrap_heading(old.heading_rad + yaw_rate * dt);
        let distance = speed * dt;
        self.state = SimState {
            time_s: old.time_s + dt,
            speed_ms: speed,
            rpm,
            gear,
            lean_rad,
            pitch_rad,
            heading_rad,
            x_m: old.x_m + distance * heading_rad.sin(),
            y_m: old.y_m + distance * heading_rad.cos(),
            odometer_m: old.odometer_m + distance,
            accel_ms2: accel,
            effective_radius_mm: radius_mm,
            wheelie: pitch_rad > 0.15,
            stoppie: pitch_rad < -0.12,
            crashed: false,
        };
    }
}

fn initial_state(bike: &BikeConfig) -> SimState {
    let radius = tire::solve(bike, 0.0, 0.0, 0.0).effective_radius_mm;
    SimState {
        gear: 1,
        rpm: bike.idle_rpm,
        effective_radius_mm: radius,
        ..SimState::default()
    }
}

fn approach(current: f64, target: f64, max_delta: f64) -> f64 {
    current + (target - current).clamp(-max_delta, max_delta)
}

fn wrap_heading(rad: f64) -> f64 {
    (rad + PI).rem_euclid(TAU) - PI
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::STEP_HZ;

    const EPS: f64 = 1e-9;

    fn fresh() -> Sim {
        Sim::new(BikeConfig::default())
    }

    fn run(sim: &mut Sim, seconds: f64) {
        for _ in 0..(seconds * STEP_HZ).round() as u32 {
            sim.step();
        }
    }

    fn input(throttle: f64, brake: f64, lean: f64) -> Controls {
        Controls {
            throttle,
            brake,
            lean,
            ..Controls::default()
        }
    }

    fn drive(sim: &mut Sim, controls: Controls, seconds: f64) {
        sim.set_controls(controls);
        run(sim, seconds);
    }

    fn edge(up: bool, down: bool) -> Controls {
        Controls {
            gear_up: up,
            gear_down: down,
            ..Controls::default()
        }
    }

    fn shift_after(sim: &mut Sim, up: bool, down: bool, wait: f64) -> u8 {
        sim.set_controls(edge(up, down));
        sim.step();
        sim.set_controls(Controls::default());
        sim.step();
        run(sim, wait);
        sim.state().gear
    }

    #[test]
    fn starts_at_idle_in_first_gear() {
        let sim = fresh();
        let s = sim.state();
        assert_eq!(
            (s.gear, s.wheelie, s.stoppie, s.crashed),
            (1, false, false, false)
        );
        assert_eq!([s.speed_ms.to_bits(), s.time_s.to_bits()], [0; 2]);
        assert_eq!(s.accel_ms2.to_bits(), 0);
        assert_eq!(s.rpm.to_bits(), sim.bike().idle_rpm.to_bits());
        assert!(s.effective_radius_mm > 0.0);
        assert_eq!(sim.surface(), Surface::Road);
        let c = sim.controls();
        assert_eq!(
            [c.throttle.to_bits(), c.brake.to_bits(), c.lean.to_bits()],
            [0; 3]
        );
        assert!(!c.gear_up && !c.gear_down);
        assert_eq!(sim.bike().gear_count, 6);
    }

    #[test]
    fn launch_wheelies_then_second_gear_settles() {
        let mut sim = fresh();
        drive(&mut sim, input(1.0, 0.0, 0.0), 0.5);
        let first = sim.state();
        assert!((3.0..5.5).contains(&first.speed_ms));
        assert!((first.rpm - 10_000.0).abs() <= EPS);
        assert!(first.accel_ms2 > 5.0);
        assert!(first.wheelie && !first.stoppie && !first.crashed);
        assert!((0.4..0.6).contains(&first.pitch_rad));
        assert!(first.y_m > 0.5);
        assert_eq!([first.x_m.to_bits(), first.heading_rad.to_bits()], [0; 2]);
        assert_eq!(first.odometer_m.to_bits(), first.y_m.to_bits());
        let mut up = input(1.0, 0.0, 0.0);
        up.gear_up = true;
        drive(&mut sim, up, STEP_DT);
        assert_eq!(sim.state().gear, 2);
        drive(&mut sim, input(1.0, 0.0, 0.0), 0.5);
        let second = sim.state();
        assert_eq!((second.gear, second.wheelie), (2, false));
        assert!(!second.stoppie && !second.crashed);
        assert_eq!(second.pitch_rad.to_bits(), 0);
        assert!((6.0..9.0).contains(&second.speed_ms));
        assert!((second.rpm - 10_000.0).abs() <= EPS);
    }

    #[test]
    fn shifts_respect_edges_cooldown_and_gear_count() {
        let mut sim = Sim::new(BikeConfig {
            gear_count: 2,
            ..BikeConfig::default()
        });
        assert_eq!(shift_after(&mut sim, true, false, 0.5), 2);
        assert_eq!(shift_after(&mut sim, false, true, 0.25), 1);
        assert_eq!(shift_after(&mut sim, false, true, 0.25), 1);
        assert_eq!(shift_after(&mut sim, false, true, 0.5), 0);
        assert_eq!(shift_after(&mut sim, false, true, 0.5), 0);
        assert_eq!(shift_after(&mut sim, true, false, 0.5), 1);
        assert_eq!(shift_after(&mut sim, true, false, 0.5), 2);
        assert_eq!(shift_after(&mut sim, true, false, 0.5), 2);
    }

    #[test]
    fn neutral_free_revs_without_moving() {
        let mut sim = fresh();
        sim.set_controls(edge(false, true));
        sim.step();
        sim.set_controls(Controls::default());
        assert_eq!(sim.state().gear, 0);
        drive(&mut sim, input(1.0, 0.0, 0.0), 0.5);
        let s = sim.state();
        assert!(!s.crashed && !s.wheelie && !s.stoppie);
        assert_eq!([s.speed_ms, s.x_m, s.y_m].map(f64::to_bits), [0; 3]);
        assert_eq!(s.odometer_m.to_bits(), 0);
        assert!((s.rpm - 10_000.0).abs() <= EPS);
    }

    #[test]
    fn braking_stops_the_bike_and_triggers_stoppie() {
        let mut sim = fresh();
        drive(&mut sim, input(1.0, 0.0, 0.0), 1.5);
        let launch = sim.state();
        assert!((10.0..15.0).contains(&launch.speed_ms));
        drive(&mut sim, input(0.0, 1.0, 0.0), 0.25);
        let early = sim.state();
        assert!((8.5..10.5).contains(&early.speed_ms));
        assert!(early.accel_ms2 < -5.0);
        drive(&mut sim, input(0.0, 1.0, 0.0), 0.3);
        let late = sim.state();
        assert!((4.0..7.0).contains(&late.speed_ms));
        assert!(late.stoppie && !late.wheelie);
        assert!((late.pitch_rad + 0.5).abs() <= 1e-12);
        drive(&mut sim, input(0.0, 1.0, 0.0), 1.0);
        let stopped = sim.state();
        assert_eq!(stopped.speed_ms.to_bits(), 0);
        assert_eq!(stopped.accel_ms2.to_bits(), 0);
        assert_eq!(stopped.pitch_rad.to_bits(), 0);
        assert!(!stopped.stoppie && !stopped.wheelie && !stopped.crashed);
        drive(&mut sim, Controls::default(), 0.2);
        let held = sim.state();
        assert_eq!(held.odometer_m.to_bits(), stopped.odometer_m.to_bits());
        assert!(held.time_s > stopped.time_s);
    }

    #[test]
    fn lean_changes_heading_in_the_requested_direction() {
        for sign in [1.0, -1.0] {
            let mut sim = fresh();
            drive(&mut sim, input(1.0, 0.0, 0.3 * sign), 2.0);
            let s = sim.state();
            assert!((s.lean_rad - 0.3 * MAX_LEAN_RAD * sign).abs() <= EPS);
            assert!(s.heading_rad * sign > 0.2);
            assert!(s.x_m * sign > 0.0);
            assert!(!s.crashed && !s.stoppie);
            assert!(s.heading_rad.abs() <= PI);
        }
        let mut sim = fresh();
        sim.set_controls(input(0.0, 0.0, 1.0));
        sim.step();
        assert!((sim.state().lean_rad - LEAN_RATE_RAD_S * STEP_DT).abs() <= EPS);
        drive(&mut sim, input(0.0, 0.0, 1.0), 1.0);
        let full = sim.state();
        assert!((full.lean_rad - MAX_LEAN_RAD).abs() <= EPS);
        assert!(!full.crashed && full.heading_rad.abs() <= PI);
    }

    #[test]
    fn ice_reduces_grip_and_lowsides_into_a_sticky_crash() {
        let mut road = fresh();
        drive(&mut road, input(1.0, 0.0, 0.0), 1.0);
        let road_speed = road.state().speed_ms;
        let mut ice = fresh();
        ice.set_surface(Surface::Ice);
        drive(&mut ice, input(1.0, 0.0, 0.0), 1.0);
        let icy = ice.state();
        assert!(icy.speed_ms < road_speed * 0.6);
        assert!(!icy.wheelie && !icy.crashed);
        let limit = (Surface::Ice.grip() * GRIP_COEFF).atan();
        let curve = input(1.0, 0.0, 0.4);
        drive(&mut ice, curve, 1.5);
        let leaning = ice.state();
        assert!(!leaning.crashed && !leaning.stoppie);
        assert!((leaning.lean_rad - limit).abs() <= 1e-12);
        drive(&mut ice, input(1.0, 0.0, 1.0), STEP_DT);
        let crash = ice.state();
        assert!(crash.crashed && !crash.wheelie && !crash.stoppie);
        assert!(crash.speed_ms > 0.0 && crash.accel_ms2 < 0.0);
        ice.set_surface(Surface::Road);
        drive(&mut ice, input(1.0, 0.0, 0.0), 0.5);
        let slid = ice.state();
        assert!(slid.crashed && slid.speed_ms < crash.speed_ms);
        drive(&mut ice, Controls::default(), 2.0);
        let end = ice.state();
        assert!(end.crashed && end.lean_rad > limit);
        assert_eq!(end.speed_ms.to_bits(), 0);
        assert_eq!(end.accel_ms2.to_bits(), 0);
        assert_eq!(end.rpm.to_bits(), 0);
        ice.set_surface(Surface::Ice);
        ice.reset();
        let again_state = ice.state();
        assert_eq!((ice.surface(), again_state.crashed), (Surface::Ice, false));
        assert_eq!(again_state.gear, 1);
        assert_eq!(again_state.speed_ms.to_bits(), 0);
        assert_eq!(ice.controls().throttle.to_bits(), 0.0_f64.to_bits());
        drive(&mut ice, curve, 1.5);
        let again = ice.state();
        assert!(!again.crashed && !again.stoppie);
        assert!((again.lean_rad - limit).abs() <= 1e-12);
    }

    #[test]
    fn limiter_bounds_first_gear_and_top_gear_is_faster() {
        let mut sim = fresh();
        drive(&mut sim, input(1.0, 0.0, 0.0), 4.0);
        let first = sim.state();
        assert_eq!(first.gear, 1);
        assert!((14.0..16.5).contains(&first.speed_ms));
        assert!((first.rpm - 10_500.0).abs() <= 1.0);
        for expected in 2..=6 {
            assert_eq!(shift_after(&mut sim, true, false, 0.5), expected);
        }
        assert_eq!(sim.state().gear, 6);
        drive(&mut sim, input(1.0, 0.0, 0.0), 60.0);
        let top = sim.state();
        assert!(!top.crashed);
        assert!((45.0..52.0).contains(&top.speed_ms));
        assert!(top.speed_ms > first.speed_ms * 3.0);
        assert!(top.rpm > 9500.0 && top.rpm <= 10_500.0);
    }

    #[test]
    fn upshift_at_the_limiter_drops_rpm_to_the_next_ratio() {
        let mut sim = fresh();
        drive(&mut sim, input(1.0, 0.0, 0.0), 2.0);
        let before = sim.state();
        assert_eq!(before.gear, 1);
        assert!(before.rpm > 10_000.0 && before.rpm <= 10_500.0);
        sim.set_controls(edge(true, false));
        sim.step();
        drive(&mut sim, Controls::default(), 0.25);
        let after = sim.state();
        assert_eq!(after.gear, 2);
        assert!((6500.0..7600.0).contains(&after.rpm));
        assert!(after.rpm < before.rpm * 0.75);
        assert!((13.0..16.0).contains(&after.speed_ms));
    }

    #[test]
    fn replay_is_deterministic_and_reset_restores_the_start() {
        fn script(sim: &mut Sim) {
            drive(sim, input(0.4, 0.0, 0.0), 1.2);
            let mut shift = input(1.0, 0.0, 0.3);
            shift.gear_up = true;
            drive(sim, shift, STEP_DT);
            drive(sim, input(0.6, 0.0, -0.2), 0.8);
            drive(sim, input(0.0, 0.8, 0.0), 0.6);
        }
        fn snapshot(sim: &Sim) -> String {
            let state = sim.state();
            let controls = sim.controls();
            format!("{state:?} {controls:?}")
        }
        let mut sim = fresh();
        let start = snapshot(&sim);
        script(&mut sim);
        let first = snapshot(&sim);
        assert!(sim.state().odometer_m > 0.0);
        sim.reset();
        assert_eq!(snapshot(&sim), start);
        script(&mut sim);
        assert_eq!(snapshot(&sim), first);
        let mut other = fresh();
        script(&mut other);
        assert_eq!(snapshot(&other), first);
        let c = sim.controls();
        assert_eq!([c.throttle.to_bits(), c.lean.to_bits()], [0; 2]);
        assert_eq!(c.brake.to_bits(), 0.8_f64.to_bits());
        assert!(!c.gear_up && !c.gear_down);
    }
}
