//! MotoCross v7 renderer.
//!
//! The renderer is a deterministic CPU rasteriser with a thin wgpu presenter:
//!
//! - [`draw_list`] is the retained scene description and its stable spec hash;
//! - [`raster`] rasterises the list with tiny-skia at 1x or 2x;
//! - [`text`] shapes Latin and Arabic runs from bundled OFL fonts;
//! - [`cache`] keeps the static layer and rotates only the needle sprite;
//! - [`gpu`] uploads the finished pixmap as a texture and presents it through
//!   wgpu on Vulkan or GLES.
//!
//! The CPU pixmap is the single source of pixels. Every backend presents the
//! same bytes, which is what lets a golden be compared across GLES and Vulkan
//! without a backend-specific reference.

#![forbid(unsafe_code)]

pub mod cache;
pub mod color;
pub mod draw_list;
pub mod effects;
pub mod golden;
pub mod gpu;
pub mod raster;
pub mod resize;
pub mod scene;
pub mod shapes;
pub mod text;

pub use cache::{blit_rotated, Compositor, NeedleSpec, NeedleSprite, StaticLayer};
pub use color::{contrast_ratio, delta_e76, Lab, Srgba8};
pub use draw_list::{
    Cap, DrawList, FontFamily, GradientStop, Point, Primitive, Rect, Stroke, TextAlign, TextStyle,
};
pub use gpu::{GpuError, Presenter};
pub use raster::{draw_list_on, render_draw_list, Canvas};
pub use resize::resize_lanczos;
pub use scene::Scene;
pub use text::TextEngine;

/// Crate version, pinned by the workspace.
pub const CRATE_VERSION: &str = env!("CARGO_PKG_VERSION");
