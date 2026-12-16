//! `motocross-audio` — deterministic 48 kHz procedural audio for MotoCross v7.
//!
//! Spec §4.2 replaces the sampled cockpit assets with synthesis: the key click,
//! the fuel-pump prime, the starter crank, the engine bark at ignition, the
//! quickshift ignition cut and — from C18 on — the live engine/exhaust voice
//! driven by rpm, throttle and cylinder layout.
//!
//! Rules carried over from `motocross-core`:
//! - the render path never allocates, locks, reads the clock or opens a file;
//! - every voice is a pure function of its kind, its seed and the number of
//!   frames already rendered, so a replay is sample-identical on any host;
//! - the caller owns the output buffer and no voice writes past it.
//!
//! The crate forbids `unsafe`: the AAudio/NDK boundary lives in
//! `motocross-platform-ndk` and the C ABI in `motocross-ffi`.

#![forbid(unsafe_code)]
#![deny(clippy::float_cmp)]

pub mod command;
pub mod engine;
pub mod mixer;
pub mod one_shot;
pub mod rng;

pub use command::{channel, Command, CommandReceiver, CommandSender};
pub use engine::{EngineParams, EngineVoice, Layout};
pub use mixer::{Mixer, MAX_TRANSIENTS};
pub use one_shot::{Transient, TransientKind};
pub use rng::XorShift32;

/// Sample rate of the AAudio stream and of every buffer in this crate.
pub const SAMPLE_RATE: u32 = 48_000;

/// Sample period in seconds, as one multiply instead of a divide.
pub const INV_SAMPLE_RATE: f32 = 1.0 / SAMPLE_RATE as f32;

/// Full turn in radians, so phase math reads as `TWO_PI * hz * t`.
pub const TWO_PI: f32 = std::f32::consts::TAU;
