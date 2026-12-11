//! Stable catalog id validation.

use std::collections::HashSet;

use super::{CatalogEntry, CatalogError, CatalogKind};

/// The v6 id rule is deliberately narrow: lower-case ASCII plus `.`, `-`, `_`.
///
/// Anything else is rejected instead of normalised, so two source gauges can
/// never silently collapse onto one id.
pub fn validate_id(kind: CatalogKind, id: &str) -> Result<(), CatalogError> {
    let prefix = kind.id_prefix();
    let valid_shape = id
        .strip_prefix(prefix)
        .is_some_and(|suffix| !suffix.is_empty())
        && id
            .chars()
            .all(|c| c.is_ascii_lowercase() || c.is_ascii_digit() || matches!(c, '.' | '-' | '_'));

    if valid_shape {
        Ok(())
    } else {
        Err(CatalogError::KindIdMismatch {
            id: id.to_owned(),
            kind,
        })
    }
}

pub fn unique_ids(entries: &[CatalogEntry]) -> bool {
    let mut seen = HashSet::with_capacity(entries.len());
    entries.iter().all(|entry| seen.insert(entry.id.as_str()))
}
