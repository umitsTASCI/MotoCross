//! GPX track playback: the recorded road in metres, and the geometry the
//! turn-by-turn and lap layers derive from it.
//!
//! The track arrives as WGS84 `(latitude, longitude)` degrees; everything that
//! consumes it -- curvature, safe speed, sector timing -- works in metres on a
//! local tangent plane. [`projection`] is that bridge and nothing else: it does
//! not read files, allocate, or know what a GPX document looks like.

pub mod curvature;
pub mod lap;
pub mod projection;

pub use curvature::{
    CornerRadar, CurvatureConfig, CurvatureSample, Maneuver, TurnDirection, DEFAULT_MU_SAFE,
};
pub use lap::{LapConfig, LapFrame, LapTimer, SECTOR_COUNT};
pub use projection::{EastNorth, EnuProjection, WGS84_A_M, WGS84_F};
