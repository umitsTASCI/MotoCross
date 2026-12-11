//! MotoCross v7 cluster user interface.
//!
//! T06 introduces the five shell modes and the KTM-TFT interaction model.
//! Keeping the crate present from T01 fixes the workspace contract early.

#![forbid(unsafe_code)]

pub const CRATE_VERSION: &str = env!("CARGO_PKG_VERSION");
