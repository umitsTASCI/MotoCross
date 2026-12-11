//! MotoCross v7 gauge catalog.
//!
//! T02 imports the 307 OEM and 96 custom v6 designs into the typed catalog.
//! The count is asserted here so the contract cannot silently shrink while the
//! crate is still a shell.

#![forbid(unsafe_code)]

/// The v6 catalog total: 307 OEM clusters plus 96 custom studio designs.
pub const EXPECTED_CATALOG_ENTRIES: usize = 403;
