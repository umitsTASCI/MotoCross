//! OEM-specific gauge clusters.
//!
//! Each submodule owns the measured geometry for one cluster and builds a
//! [`motocross_render::DrawList`]. The render crate stays catalog-free; this
//! crate depends on it for the drawing primitives.

pub mod bmw_s1000rr_k67;
pub mod family_tft_bar;
