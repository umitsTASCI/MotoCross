//! MotoCross v7 renderer.
//!
//! The scene model, vector rasterisation, text shaping and wgpu presenter are
//! introduced by T04. This module deliberately exposes only crate identity
//! until that ticket lands so the workspace can be built and packaged.

#![forbid(unsafe_code)]

pub const CRATE_VERSION: &str = env!("CARGO_PKG_VERSION");
