//! Deterministic 400 Hz vehicle physics for the C22 macros, replay and simulator bridge.

#![forbid(unsafe_code)]
#![deny(clippy::float_cmp)]

pub mod controls;
pub mod macros;
pub mod sim;

pub use controls::{Controls, Surface};
pub use macros::{CrashPreviewState, MacroFrame, MacroKind, MacroRunner, WarningFlags};
pub use sim::{Sim, SimState};

pub const STEP_HZ: f64 = 400.0;
pub const STEP_DT: f64 = 1.0 / STEP_HZ;
