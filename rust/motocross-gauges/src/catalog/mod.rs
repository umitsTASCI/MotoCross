//! The v6 catalog moved into Rust without losing the source spec.

mod error;
mod ids;
mod loader;
mod manifest;
mod model;

pub use error::CatalogError;
pub use manifest::{sha256_hex, IdRule, Manifest, ManifestSources, SourceFile, SourceRef};
pub use model::{
    Catalog, CatalogCounts, CatalogEntry, CatalogKind, CustomDesign, GaugeFamily, GaugeGeometry,
    OemSpec, EXPECTED_CATALOG_ENTRIES, EXPECTED_CUSTOM_ENTRIES, EXPECTED_OEM_ENTRIES,
};
