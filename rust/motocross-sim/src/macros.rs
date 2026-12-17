//! Six deterministic 400 Hz cockpit macros driven through [`MacroRunner`].
//! [`MacroRunner::step`] uses no clock, allocator, randomness or lock.

use motocross_core::bike::BikeConfig;
use motocross_core::gpx::TurnDirection;

use crate::controls::{Controls, Surface};
use crate::sim::{Sim, SimState};
use crate::{STEP_DT, STEP_HZ};

const COLD_COOLANT_C: f64 = 20.0;
const COLD_ENGINE_C: f64 = 65.0;
const WARM_COOLANT_START_C: f64 = 85.0;
const WARM_COOLANT_MAX_C: f64 = 90.0;
const WARM_RATE_C_S: f64 = 1.5;
const COLD_REDLINE_MIN_RATIO: f64 = 0.62;
const SHIFT_PULSE_STEPS: u64 = 130;
const HUNDRED_KMH_MS: f64 = 100.0 / 3.6;
const CRASH_COUNTDOWN_S: u8 = 15;
const ICE_STEP: u64 = 200;
const CITY_TARGET_SPEED_MS: f64 = 12.0;
const CITY_TURN_ZONE_M: f64 = 35.0;
const MOUNTAIN_SEGMENTS: [(u64, f64, f64, f64); 10] = [
    (1_600, 0.55, 0.0, 0.0),
    (1_600, 0.32, 0.0, 0.55),
    (400, 0.0, 0.35, 0.0),
    (1_600, 0.32, 0.0, -0.55),
    (400, 0.0, 0.35, 0.0),
    (1_600, 0.36, 0.0, 0.6),
    (400, 0.0, 0.35, 0.0),
    (1_600, 0.32, 0.0, -0.6),
    (2_000, 0.5, 0.0, 0.0),
    (1_600, 0.3, 0.0, 0.35),
];
const CITY_LEGS: [(TurnDirection, f64); 5] = [
    (TurnDirection::Straight, 90.0),
    (TurnDirection::Left, 80.0),
    (TurnDirection::Right, 80.0),
    (TurnDirection::Left, 80.0),
    (TurnDirection::Straight, 90.0),
];

/// Identifier of a deterministic cockpit macro.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
#[repr(i32)]
pub enum MacroKind {
    #[default]
    IdleWarmup = 0,
    WotZeroToHundred = 1,
    MountainTwisties = 2,
    CityTurnByTurn = 3,
    FaultMatrix = 4,
    CrashAndIcePreview = 5,
}

impl MacroKind {
    pub const ALL: [Self; 6] = [
        Self::IdleWarmup,
        Self::WotZeroToHundred,
        Self::MountainTwisties,
        Self::CityTurnByTurn,
        Self::FaultMatrix,
        Self::CrashAndIcePreview,
    ];

    pub fn code(self) -> i32 {
        self as i32
    }

    pub fn from_code(code: i32) -> Option<Self> {
        Self::ALL.get(usize::try_from(code).ok()?).copied()
    }

    pub fn label(self) -> &'static str {
        match self {
            Self::IdleWarmup => "idle_warmup",
            Self::WotZeroToHundred => "wot_zero_to_hundred",
            Self::MountainTwisties => "mountain_twisties",
            Self::CityTurnByTurn => "city_turn_by_turn",
            Self::FaultMatrix => "fault_matrix",
            Self::CrashAndIcePreview => "crash_and_ice_preview",
        }
    }

    pub fn duration_s(self) -> f64 {
        match self {
            Self::IdleWarmup => 50.0,
            Self::WotZeroToHundred => 12.0,
            Self::MountainTwisties => 32.0,
            Self::CityTurnByTurn => 45.0,
            Self::FaultMatrix => 16.0,
            Self::CrashAndIcePreview => 20.0,
        }
    }
}

/// Warning lamp bits produced by [`MacroKind::FaultMatrix`].
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct WarningFlags(u32);

impl WarningFlags {
    pub const NONE: Self = Self(0);
    pub const OIL_PRESSURE: Self = Self(1 << 0);
    pub const COOLANT: Self = Self(1 << 1);
    pub const BATTERY: Self = Self(1 << 2);
    pub const FUEL: Self = Self(1 << 3);
    pub const ABS: Self = Self(1 << 4);
    pub const TRACTION_CONTROL: Self = Self(1 << 5);
    pub const CHECK_ENGINE: Self = Self(1 << 6);
    pub const MASTER_WARNING: Self = Self(1 << 7);
    pub const PROVE_OUT: Self = Self(0xFF);

    pub const fn bits(self) -> u32 {
        self.0
    }

    pub const fn is_empty(self) -> bool {
        self.0 == 0
    }

    pub const fn contains(self, other: Self) -> bool {
        self.0 & other.0 == other.0
    }

    pub const fn or(self, other: Self) -> Self {
        Self(self.0 | other.0)
    }
}

/// Crash-preview state machine exposed by [`MacroKind::CrashAndIcePreview`].
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
#[repr(i32)]
pub enum CrashPreviewState {
    #[default]
    Idle = 0,
    CountingDown = 1,
    IceActive = 2,
}

impl CrashPreviewState {
    pub const ALL: [Self; 3] = [Self::Idle, Self::CountingDown, Self::IceActive];

    pub fn code(self) -> i32 {
        self as i32
    }

    pub fn from_code(code: i32) -> Option<Self> {
        Self::ALL.get(usize::try_from(code).ok()?).copied()
    }
}

/// One rendered 400 Hz frame of a running macro.
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct MacroFrame {
    pub kind: MacroKind,
    pub time_s: f64,
    pub duration_s: f64,
    pub progress: f64,
    pub finished: bool,
    pub sim: SimState,
    pub coolant_temp_c: f64,
    pub is_cold_engine: bool,
    pub virtual_redline_ratio: f64,
    pub virtual_redline_rpm: f64,
    pub warnings: WarningFlags,
    pub maneuver: TurnDirection,
    pub maneuver_text: &'static str,
    pub maneuver_index: u8,
    pub maneuver_count: u8,
    pub distance_m: f64,
    pub arrived: bool,
    pub ice_state: CrashPreviewState,
    pub countdown_s_left: u8,
    pub zero_to_hundred_s: Option<f64>,
}

const FAULT_SEGMENTS: [WarningFlags; 8] = [
    WarningFlags::PROVE_OUT,
    WarningFlags::OIL_PRESSURE,
    WarningFlags::COOLANT,
    WarningFlags::BATTERY,
    WarningFlags::FUEL,
    WarningFlags::ABS,
    WarningFlags::TRACTION_CONTROL,
    WarningFlags::NONE,
];
const FAULT_SEGMENT_STEPS: u64 = 800;
const COUNTDOWN_STEPS: u64 = CRASH_COUNTDOWN_S as u64 * 400;
const CRASH_ACTIVE_STEP: u64 = ICE_STEP + 1 + COUNTDOWN_STEPS;

/// Deterministic driver that advances one macro at 400 Hz.
#[derive(Debug, Clone)]
pub struct MacroRunner {
    kind: MacroKind,
    sim: Sim,
    total_steps: u64,
    step_count: u64,
    coolant_c: f64,
    shift_holdoff: u64,
    zero_to_hundred_s: Option<f64>,
}

impl MacroRunner {
    pub fn new(kind: MacroKind, bike: BikeConfig) -> Self {
        Self {
            kind,
            sim: Sim::new(bike),
            total_steps: (kind.duration_s() * STEP_HZ).round() as u64,
            step_count: 0,
            coolant_c: initial_coolant(kind),
            shift_holdoff: 0,
            zero_to_hundred_s: None,
        }
    }

    pub fn with_default_bike(kind: MacroKind) -> Self {
        Self::new(kind, BikeConfig::default())
    }

    pub fn kind(&self) -> MacroKind {
        self.kind
    }

    pub fn sim(&self) -> &Sim {
        &self.sim
    }

    pub fn frame(&self) -> MacroFrame {
        let kind = self.kind;
        let duration_s = kind.duration_s();
        let time_s = self.step_count as f64 * STEP_DT;
        let progress = (time_s / duration_s).clamp(0.0, 1.0);
        let state = self.sim.state();
        let ratio = virtual_redline_ratio(self.coolant_c);
        let warnings = if kind == MacroKind::FaultMatrix {
            fault_warning(self.step_count)
        } else {
            WarningFlags::NONE
        };
        let city = if kind == MacroKind::CityTurnByTurn {
            let (index, maneuver, distance_m, arrived) = city_status(state.odometer_m);
            (
                maneuver,
                index as u8,
                CITY_LEGS.len() as u8,
                distance_m,
                arrived,
            )
        } else {
            (TurnDirection::Straight, 0, 0, 0.0, false)
        };
        let (maneuver, maneuver_index, maneuver_count, distance_m, arrived) = city;
        let text = if kind == MacroKind::CityTurnByTurn {
            maneuver_text(maneuver, arrived)
        } else {
            ""
        };
        let (ice_state, countdown_s_left) = if kind == MacroKind::CrashAndIcePreview {
            crash_state(self.step_count)
        } else {
            (CrashPreviewState::Idle, 0)
        };
        let zero_to_hundred_s = if kind == MacroKind::WotZeroToHundred {
            self.zero_to_hundred_s
        } else {
            None
        };
        MacroFrame {
            kind,
            time_s,
            duration_s,
            progress,
            finished: self.step_count >= self.total_steps,
            sim: state,
            coolant_temp_c: self.coolant_c,
            is_cold_engine: self.coolant_c < COLD_ENGINE_C,
            virtual_redline_ratio: ratio,
            virtual_redline_rpm: ratio * self.sim.bike().redline_rpm,
            warnings,
            maneuver,
            maneuver_text: text,
            maneuver_index,
            maneuver_count,
            distance_m,
            arrived,
            ice_state,
            countdown_s_left,
            zero_to_hundred_s,
        }
    }

    pub fn step(&mut self) -> MacroFrame {
        if self.step_count >= self.total_steps {
            return self.frame();
        }
        let kind = self.kind;
        let state = self.sim.state();
        let mut controls = controls_for(kind, self.step_count, state.odometer_m, state.speed_ms);
        let bike = self.sim.bike();
        auto_shift(
            kind,
            &mut controls,
            state.rpm,
            state.gear,
            bike.redline_rpm,
            bike.max_gears() as u8,
            &mut self.shift_holdoff,
        );
        if kind == MacroKind::CrashAndIcePreview && self.step_count >= ICE_STEP {
            self.sim.set_surface(Surface::Ice);
        }
        self.sim.set_controls(controls);
        self.sim.step();
        self.step_count += 1;
        self.coolant_c = advance_coolant(self.coolant_c);
        if kind == MacroKind::WotZeroToHundred
            && self.zero_to_hundred_s.is_none()
            && self.sim.state().speed_ms >= HUNDRED_KMH_MS
        {
            self.zero_to_hundred_s = Some(self.step_count as f64 * STEP_DT);
        }
        self.frame()
    }

    pub fn run_to_end(&mut self) -> MacroFrame {
        while self.step_count < self.total_steps {
            self.step();
        }
        self.frame()
    }
}

fn initial_coolant(kind: MacroKind) -> f64 {
    if kind == MacroKind::IdleWarmup {
        COLD_COOLANT_C
    } else {
        WARM_COOLANT_START_C
    }
}

fn advance_coolant(coolant_c: f64) -> f64 {
    (coolant_c + WARM_RATE_C_S * STEP_DT).min(WARM_COOLANT_MAX_C)
}

fn virtual_redline_ratio(coolant_c: f64) -> f64 {
    let warm_fraction =
        ((coolant_c - COLD_COOLANT_C) / (COLD_ENGINE_C - COLD_COOLANT_C)).clamp(0.0, 1.0);
    COLD_REDLINE_MIN_RATIO + (1.0 - COLD_REDLINE_MIN_RATIO) * warm_fraction
}

fn fault_warning(step_count: u64) -> WarningFlags {
    FAULT_SEGMENTS[(step_count.saturating_sub(1) / FAULT_SEGMENT_STEPS).min(7) as usize]
}

fn city_status(odometer_m: f64) -> (usize, TurnDirection, f64, bool) {
    let mut travelled = if odometer_m.is_finite() {
        odometer_m.max(0.0)
    } else {
        0.0
    };
    for (index, &(direction, length_m)) in CITY_LEGS.iter().enumerate() {
        if travelled < length_m {
            return (index, direction, length_m - travelled, false);
        }
        travelled -= length_m;
    }
    (CITY_LEGS.len(), TurnDirection::Straight, 0.0, true)
}

fn maneuver_text(direction: TurnDirection, arrived: bool) -> &'static str {
    if arrived {
        "arrived"
    } else {
        match direction {
            TurnDirection::Straight => "straight",
            TurnDirection::Left => "left",
            TurnDirection::Right => "right",
        }
    }
}

fn drive(throttle: f64, brake: f64, lean: f64) -> Controls {
    Controls {
        throttle,
        brake,
        lean,
        ..Controls::default()
    }
}

fn city_controls(odometer_m: f64, speed_ms: f64) -> Controls {
    let (_, direction, remaining_m, arrived) = city_status(odometer_m);
    if arrived {
        return drive(0.0, 1.0, 0.0);
    }
    let (throttle, brake) = if speed_ms < CITY_TARGET_SPEED_MS - 0.2 {
        (1.0, 0.0)
    } else if speed_ms > CITY_TARGET_SPEED_MS + 0.4 {
        (0.0, 0.35)
    } else {
        (0.0, 0.0)
    };
    let lean = match direction {
        TurnDirection::Straight => 0.0,
        TurnDirection::Left if remaining_m <= CITY_TURN_ZONE_M => 0.42,
        TurnDirection::Right if remaining_m <= CITY_TURN_ZONE_M => -0.42,
        _ => 0.0,
    };
    drive(throttle, brake, lean)
}

fn mountain_controls(step_count: u64) -> Controls {
    let mut start = 0;
    for &(steps, throttle, brake, lean) in &MOUNTAIN_SEGMENTS {
        if step_count < start + steps {
            return drive(throttle, brake, lean);
        }
        start += steps;
    }
    Controls::default()
}

fn controls_for(kind: MacroKind, step_count: u64, odometer_m: f64, speed_ms: f64) -> Controls {
    match kind {
        MacroKind::WotZeroToHundred => drive(1.0, 0.0, 0.0),
        MacroKind::MountainTwisties => mountain_controls(step_count),
        MacroKind::CityTurnByTurn => city_controls(odometer_m, speed_ms),
        MacroKind::CrashAndIcePreview => {
            if step_count < ICE_STEP {
                drive(1.0, 0.0, 0.0)
            } else if step_count == ICE_STEP {
                drive(1.0, 0.0, 1.0)
            } else {
                drive(0.0, 0.0, 1.0)
            }
        }
        MacroKind::IdleWarmup | MacroKind::FaultMatrix => Controls::default(),
    }
}

fn shift_ratio(kind: MacroKind) -> Option<f64> {
    match kind {
        MacroKind::WotZeroToHundred => Some(0.95),
        MacroKind::MountainTwisties => Some(0.88),
        MacroKind::CityTurnByTurn => Some(0.76),
        _ => None,
    }
}

fn auto_shift(
    kind: MacroKind,
    controls: &mut Controls,
    rpm: f64,
    gear: u8,
    redline_rpm: f64,
    max_gears: u8,
    holdoff: &mut u64,
) {
    *holdoff = holdoff.saturating_sub(1);
    if let Some(ratio) = shift_ratio(kind) {
        if *holdoff == 0
            && controls.throttle > 0.0
            && rpm >= ratio * redline_rpm
            && gear < max_gears
        {
            controls.gear_up = true;
            *holdoff = SHIFT_PULSE_STEPS;
        }
    }
}

fn crash_state(step_count: u64) -> (CrashPreviewState, u8) {
    if step_count <= ICE_STEP {
        return (CrashPreviewState::Idle, 0);
    }
    if step_count >= CRASH_ACTIVE_STEP {
        return (CrashPreviewState::IceActive, 0);
    }
    let seconds = (CRASH_ACTIVE_STEP - step_count).div_ceil(400).min(255) as u8;
    (CrashPreviewState::CountingDown, seconds)
}

#[cfg(test)]
mod tests {
    use super::*;
    use CrashPreviewState as C;
    use TurnDirection as T;
    use WarningFlags as W;

    fn close(a: f64, b: f64, eps: f64) -> bool {
        (a - b).abs() <= eps
    }

    fn advance(r: &mut MacroRunner, n: u64) {
        for _ in 0..n {
            r.step();
        }
    }

    #[test]
    fn codes_bits_and_states_round_trip() {
        for kind in MacroKind::ALL {
            assert_eq!(MacroKind::from_code(kind.code()), Some(kind));
            assert!(!kind.label().is_empty() && kind.duration_s() > 0.0);
        }
        assert_eq!(MacroKind::from_code(-1), None);
        assert_eq!(MacroKind::from_code(6), None);
        assert_eq!((W::NONE.bits(), W::PROVE_OUT.bits()), (0, 0xFF));
        assert_eq!(W::OIL_PRESSURE.or(W::FUEL).bits(), 9);
        assert!(W::PROVE_OUT.contains(W::MASTER_WARNING) && W::NONE.is_empty());
        for state in C::ALL {
            assert_eq!(C::from_code(state.code()), Some(state));
        }
        assert_eq!((C::from_code(-1), C::from_code(3)), (None, None));
    }

    #[test]
    fn idle_warmup_raises_virtual_redline_to_warm() {
        let mut r = MacroRunner::with_default_bike(MacroKind::IdleWarmup);
        let cold = r.frame();
        assert!(cold.is_cold_engine && close(cold.coolant_temp_c, 20.0, 1e-12));
        assert!(close(cold.virtual_redline_ratio, 0.62, 1e-12));
        assert!(close(cold.virtual_redline_rpm, 6200.0, 1e-9));
        advance(&mut r, 11_600);
        let cool = r.frame();
        let ratio = 0.62 + 0.38 * (43.5 / 45.0);
        assert!(cool.is_cold_engine && close(cool.coolant_temp_c, 63.5, 1e-6));
        assert!(close(cool.virtual_redline_ratio, ratio, 1e-9));
        advance(&mut r, 600);
        let warm = r.frame();
        assert!(!warm.is_cold_engine && close(warm.coolant_temp_c, 65.75, 1e-6));
        assert_eq!(warm.virtual_redline_ratio.to_bits(), 1.0_f64.to_bits());
        assert_eq!(warm.virtual_redline_rpm.to_bits(), 10_000.0_f64.to_bits());
        let hot = MacroRunner::with_default_bike(MacroKind::WotZeroToHundred).frame();
        assert!(!hot.is_cold_engine && close(hot.coolant_temp_c, 85.0, 1e-12));
    }

    #[test]
    fn macros_finish_deterministically_and_hold_end_frame() {
        for kind in MacroKind::ALL {
            let first = MacroRunner::with_default_bike(kind).run_to_end();
            let second = MacroRunner::with_default_bike(kind).run_to_end();
            assert!(first.finished && close(first.progress, 1.0, 1e-12));
            assert_eq!(format!("{first:?}"), format!("{second:?}"));
            if kind != MacroKind::WotZeroToHundred {
                assert!(first.zero_to_hundred_s.is_none());
            }
            let mut r = MacroRunner::with_default_bike(kind);
            let done = r.run_to_end();
            assert_eq!(format!("{done:?}"), format!("{first:?}"));
            assert_eq!(format!("{:?}", r.step()), format!("{first:?}"));
            assert_eq!(r.kind(), kind);
        }
    }

    #[test]
    fn wot_macro_records_first_hundred_kmh_crossing() {
        let mut r = MacroRunner::with_default_bike(MacroKind::WotZeroToHundred);
        let mut prev = r.frame();
        loop {
            let f = r.step();
            if let Some(s) = f.zero_to_hundred_s {
                assert!(prev.zero_to_hundred_s.is_none());
                assert!(prev.sim.speed_ms < HUNDRED_KMH_MS && f.sim.speed_ms >= HUNDRED_KMH_MS);
                assert_eq!(s.to_bits(), f.time_s.to_bits());
                break;
            }
            assert!(f.sim.speed_ms < HUNDRED_KMH_MS);
            prev = f;
        }
        let end = r.run_to_end();
        assert!((0.0..12.0).contains(&end.zero_to_hundred_s.unwrap()));
    }

    #[test]
    fn mountain_macro_leans_both_ways_without_crashing() {
        let mut r = MacroRunner::with_default_bike(MacroKind::MountainTwisties);
        let (mut hi, mut lo) = (-10.0_f64, 10.0_f64);
        while !r.frame().finished {
            let f = r.step();
            hi = hi.max(f.sim.lean_rad);
            lo = lo.min(f.sim.lean_rad);
            assert!(!f.sim.crashed);
        }
        let sim = r.frame().sim;
        assert!(hi > 0.4 && lo < -0.4 && sim.gear > 1 && !sim.crashed);
    }

    #[test]
    fn city_macro_runs_maneuver_flow_and_stops_on_arrival() {
        let mut r = MacroRunner::with_default_bike(MacroKind::CityTurnByTurn);
        let mut seen: Vec<&'static str> = Vec::new();
        let (mut prev_odo, mut left, mut right) = (0.0_f64, 0.0_f64, 0.0_f64);
        while !r.frame().finished {
            let f = r.step();
            assert!(f.sim.odometer_m >= prev_odo);
            prev_odo = f.sim.odometer_m;
            if seen.last().copied() != Some(f.maneuver_text) {
                seen.push(f.maneuver_text);
            }
            if f.maneuver_text == "left" {
                left = left.max(f.sim.lean_rad);
            } else if f.maneuver_text == "right" {
                right = right.min(f.sim.lean_rad);
            }
        }
        let end = r.frame();
        let names = ["straight", "left", "right", "left", "straight", "arrived"];
        assert_eq!(seen, names);
        assert!(left > 0.3 && right < -0.3 && end.arrived && !end.sim.crashed);
        let tail = (end.maneuver_index, end.maneuver_count, end.maneuver_text);
        assert_eq!(tail, (5, 5, "arrived"));
        assert_eq!(end.sim.speed_ms.to_bits(), 0.0_f64.to_bits());
        assert!(close(end.distance_m, 0.0, 1e-12));
    }

    #[test]
    fn city_status_clamps_and_controls_track_speed_and_turns() {
        let cases: [(f64, usize, T, f64, bool); 8] = [
            (-5.0, 0, T::Straight, 90.0, false),
            (f64::NAN, 0, T::Straight, 90.0, false),
            (f64::INFINITY, 0, T::Straight, 90.0, false),
            (100.0, 1, T::Left, 70.0, false),
            (150.0, 1, T::Left, 20.0, false),
            (250.0, 3, T::Left, 80.0, false),
            (419.9, 4, T::Straight, 0.1, false),
            (420.0, 5, T::Straight, 0.0, true),
        ];
        for (odo, index, dir, remaining, arrived) in cases {
            let (i, d, rem, a) = city_status(odo);
            assert_eq!((i, d, a), (index, dir, arrived));
            assert!(close(rem, remaining, 1e-9));
        }
        let bits = |c: Controls| (c.throttle.to_bits(), c.brake.to_bits(), c.lean.to_bits());
        let one = 1.0_f64.to_bits();
        assert_eq!(bits(city_controls(420.0, 10.0)), (0, one, 0));
        assert_eq!(bits(city_controls(0.0, 5.0)), (one, 0, 0));
        let left = bits(city_controls(150.0, 5.0));
        assert_eq!(left, (one, 0, 0.42_f64.to_bits()));
        let right = bits(city_controls(220.0, 13.0));
        assert_eq!(right, (0, 0.35_f64.to_bits(), (-0.42_f64).to_bits()));
        assert_eq!(bits(city_controls(0.0, 12.0)), (0, 0, 0));
        assert_eq!(maneuver_text(T::Right, false), "right");
        assert_eq!(maneuver_text(T::Left, true), "arrived");
    }

    #[test]
    fn fault_macro_walks_every_warning_segment_and_clears() {
        let mut r = MacroRunner::with_default_bike(MacroKind::FaultMatrix);
        let mut seen = vec![r.frame().warnings];
        while !r.frame().finished {
            let w = r.step().warnings;
            if seen.last().copied() != Some(w) {
                seen.push(w);
            }
        }
        assert_eq!(seen, FAULT_SEGMENTS);
        let (a, b, c) = (fault_warning(0), fault_warning(800), fault_warning(801));
        assert_eq!((a, b, c), (W::PROVE_OUT, W::PROVE_OUT, W::OIL_PRESSURE));
        assert_eq!(fault_warning(4_801), W::TRACTION_CONTROL);
        assert_eq!(fault_warning(5_601), W::NONE);
        assert_eq!(fault_warning(u64::MAX), W::NONE);
    }

    #[test]
    fn crash_macro_counts_down_and_then_holds_ice_state() {
        let mut r = MacroRunner::with_default_bike(MacroKind::CrashAndIcePreview);
        for _ in 0..200 {
            let f = r.step();
            assert_eq!((f.ice_state, f.countdown_s_left), (C::Idle, 0));
            assert!(!f.sim.crashed);
        }
        assert_eq!(r.sim().surface(), Surface::Road);
        let crash = r.step();
        assert!(crash.sim.crashed && r.sim().surface() == Surface::Ice);
        assert!(crash.sim.lean_rad > 0.0);
        let c = (crash.ice_state, crash.countdown_s_left);
        assert_eq!(c, (C::CountingDown, 15));
        advance(&mut r, 5_999);
        let almost = r.frame();
        let a = (almost.ice_state, almost.countdown_s_left);
        assert_eq!(a, (C::CountingDown, 1));
        let active = r.step();
        let b = (active.ice_state, active.countdown_s_left);
        assert_eq!(b, (C::IceActive, 0));
        assert_eq!(crash_state(200), (C::Idle, 0));
        assert_eq!(crash_state(6_201), (C::IceActive, 0));
        let end = r.run_to_end();
        assert!(end.finished && end.ice_state == C::IceActive && end.sim.lean_rad > 1.19);
    }
}
