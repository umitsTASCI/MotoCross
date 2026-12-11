//! MotoCross v7 pixel-fidelity harness.
//!
//! T03 fills in image loading, crop/scale alignment, windowed SSIM and CIE76
//! delta-E with the same PASS contract as the v6 Python tool.

#![forbid(unsafe_code)]

pub mod cli;
pub mod compare;
pub mod imageops;
pub mod load;
pub mod metrics;

/// Flat-reference Tier A gate from the approved v7 plan.
pub const TIER_A_FLAT_MIN_SSIM: f64 = 0.98;
/// Flat-reference Tier A mean delta-E ceiling.
pub const TIER_A_FLAT_MAX_DELTA_E: f64 = 4.0;
