//! MotoCross v7 gauge catalog.
//!
//! T02 imports the 307 OEM and 96 custom v6 designs into the typed catalog.
//! The raw v6 spec is preserved per entry while the Rust-facing fields are
//! validated and exposed through [`catalog`].

#![forbid(unsafe_code)]

pub mod catalog;
pub mod clusters;

pub use catalog::{
    Catalog, CatalogCounts, CatalogEntry, CatalogError, CatalogKind, CustomDesign, GaugeFamily,
    GaugeGeometry, Manifest, OemSpec, EXPECTED_CATALOG_ENTRIES, EXPECTED_CUSTOM_ENTRIES,
    EXPECTED_OEM_ENTRIES,
};
