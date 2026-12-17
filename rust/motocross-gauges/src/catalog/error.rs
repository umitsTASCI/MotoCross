//! Catalog and manifest errors.

use std::error::Error;
use std::fmt;
use std::io;
use std::path::PathBuf;

use super::{CatalogCounts, CatalogKind};

#[derive(Debug)]
pub enum CatalogError {
    Io {
        path: PathBuf,
        source: io::Error,
    },
    Json(serde_json::Error),
    SchemaVersion {
        expected: u32,
        actual: u32,
    },
    EmptyCatalog,
    EmptyField {
        id: String,
        field: &'static str,
    },
    DuplicateId {
        id: String,
    },
    DuplicateModelNumber {
        model_number: u32,
    },
    KindIdMismatch {
        id: String,
        kind: CatalogKind,
    },
    WrongKind {
        id: String,
        expected: CatalogKind,
        actual: CatalogKind,
    },
    SpecNotObject {
        id: String,
    },
    SpecParse {
        id: String,
        message: String,
    },
    SpecInvalid {
        id: String,
        message: String,
    },
    SpecMismatch {
        id: String,
        field: &'static str,
        expected: String,
        actual: String,
    },
    InvalidGeometry {
        id: String,
        field: &'static str,
    },
    CountMismatch {
        expected: CatalogCounts,
        actual: CatalogCounts,
    },
    Manifest(String),
}

impl fmt::Display for CatalogError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Self::Io { path, source } => {
                write!(f, "cannot read {}: {source}", path.display())
            }
            Self::Json(source) => write!(f, "invalid catalog JSON: {source}"),
            Self::SchemaVersion { expected, actual } => {
                write!(f, "schemaVersion mismatch: expected {expected}, got {actual}")
            }
            Self::EmptyCatalog => write!(f, "catalog contains no entries"),
            Self::EmptyField { id, field } => {
                write!(f, "catalog entry {id} has an empty {field}")
            }
            Self::DuplicateId { id } => write!(f, "duplicate catalog id: {id}"),
            Self::DuplicateModelNumber { model_number } => {
                write!(f, "duplicate OEM modelNumber: {model_number}")
            }
            Self::KindIdMismatch { id, kind } => write!(
                f,
                "catalog id {id} does not match kind {} (expected {} prefix)",
                kind.as_str(),
                kind.id_prefix()
            ),
            Self::WrongKind {
                id,
                expected,
                actual,
            } => write!(
                f,
                "catalog entry {id} has kind {}, expected {}",
                actual.as_str(),
                expected.as_str()
            ),
            Self::SpecNotObject { id } => {
                write!(f, "catalog entry {id} spec must be a JSON object")
            }
            Self::SpecParse { id, message } => {
                write!(f, "catalog entry {id} has an invalid spec: {message}")
            }
            Self::SpecInvalid { id, message } => {
                write!(f, "catalog entry {id} is invalid: {message}")
            }
            Self::SpecMismatch {
                id,
                field,
                expected,
                actual,
            } => write!(
                f,
                "catalog entry {id} {field} mismatch: expected {expected:?}, got {actual:?}"
            ),
            Self::InvalidGeometry { id, field } => {
                write!(f, "catalog entry {id} has invalid geometry {field}")
            }
            Self::CountMismatch { expected, actual } => write!(
                f,
                "catalog counts mismatch: expected oem={} custom={} total={}, got oem={} custom={} total={}",
                expected.oem, expected.custom, expected.total, actual.oem, actual.custom, actual.total
            ),
            Self::Manifest(message) => write!(f, "manifest error: {message}"),
        }
    }
}

impl Error for CatalogError {
    fn source(&self) -> Option<&(dyn Error + 'static)> {
        match self {
            Self::Io { source, .. } => Some(source),
            Self::Json(source) => Some(source),
            _ => None,
        }
    }
}

impl From<serde_json::Error> for CatalogError {
    fn from(source: serde_json::Error) -> Self {
        Self::Json(source)
    }
}
