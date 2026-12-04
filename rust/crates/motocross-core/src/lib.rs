//! MotoCross Rust core.
//!
//! The crate is deliberately dependency-free: it runs on Android, on a desktop
//! simulator and in unit tests with exactly the same arithmetic. Android
//! touches it only through `motocross-jni`.

pub mod acoustics;
pub mod config;
pub mod ecu;
pub mod ekf;
pub mod engine;
pub mod math;
pub mod mount;
pub mod telemetry;

pub use acoustics::AcousticRpmDetector;
pub use config::{
    AnalyzerConfig, BikeConfig, CoolingType, DriveWindow, EngineState, Environment, ShiftCeiling,
    ShiftLightConfig, TransmissionType,
};
pub use ecu::{EcuInput, EcuOutput, VirtualEcu, WarningLamps};
pub use ekf::StrapdownEkf;
pub use engine::TelemetryEngine;
pub use math::{Mat3, Vec3, GRAVITY};
pub use mount::MountCalibrator;
pub use telemetry::{TelemetryFrame, LEGACY_PACK_SIZE, TELEMETRY_PACK_SIZE};

/// Library version, surfaced in diagnostics so a bug report can name the core.
pub const CORE_VERSION: &str = env!("CARGO_PKG_VERSION");
