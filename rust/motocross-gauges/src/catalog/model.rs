//! Typed catalog model.
//!
//! The committed `spec` member stays a raw JSON value in this milestone. The
//! source export is intentionally lossless: T04 will turn the raw value into the
//! renderer-specific typed schema without dropping fields that v6 already has.

use serde::{Deserialize, Serialize};
use serde_json::Value;

use super::CatalogError;

pub const EXPECTED_OEM_ENTRIES: usize = 307;
pub const EXPECTED_CUSTOM_ENTRIES: usize = 96;
pub const EXPECTED_CATALOG_ENTRIES: usize = EXPECTED_OEM_ENTRIES + EXPECTED_CUSTOM_ENTRIES;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum CatalogKind {
    Oem,
    Custom,
}

impl CatalogKind {
    pub const fn as_str(self) -> &'static str {
        match self {
            Self::Oem => "oem",
            Self::Custom => "custom",
        }
    }

    pub const fn id_prefix(self) -> &'static str {
        match self {
            Self::Oem => "oem.",
            Self::Custom => "custom.",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum GaugeFamily {
    TftBar,
    TftRing,
    TftHorizontal,
    Analog,
    AnalogHybrid,
    Lcd,
    Retro,
    Custom,
}

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Deserialize, Serialize)]
pub struct CatalogCounts {
    pub oem: usize,
    pub custom: usize,
    pub total: usize,
}

impl CatalogCounts {
    pub const fn expected() -> Self {
        Self {
            oem: EXPECTED_OEM_ENTRIES,
            custom: EXPECTED_CUSTOM_ENTRIES,
            total: EXPECTED_CATALOG_ENTRIES,
        }
    }
}

#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct GaugeGeometry {
    pub form: String,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub aspect_ratio: Option<f32>,
    pub source: String,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct CatalogEntry {
    pub id: String,
    pub kind: CatalogKind,
    pub brand: String,
    pub model: String,
    pub year: String,
    pub family: GaugeFamily,
    pub geometry: GaugeGeometry,
    pub spec: Value,
}

impl CatalogEntry {
    pub fn oem_spec(&self) -> Result<OemSpec, CatalogError> {
        if self.kind != CatalogKind::Oem {
            return Err(CatalogError::WrongKind {
                id: self.id.clone(),
                expected: CatalogKind::Oem,
                actual: self.kind,
            });
        }
        serde_json::from_value(self.spec.clone()).map_err(|error| CatalogError::SpecParse {
            id: self.id.clone(),
            message: error.to_string(),
        })
    }

    pub fn custom_design(&self) -> Result<CustomDesign, CatalogError> {
        if self.kind != CatalogKind::Custom {
            return Err(CatalogError::WrongKind {
                id: self.id.clone(),
                expected: CatalogKind::Custom,
                actual: self.kind,
            });
        }
        serde_json::from_value(self.spec.clone()).map_err(|error| CatalogError::SpecParse {
            id: self.id.clone(),
            message: error.to_string(),
        })
    }
}

/// The subset of the OEM spec that the Rust side needs in T02.
///
/// All remaining fields stay in `CatalogEntry::spec`; this is a view, not a
/// replacement for the lossless raw JSON.
#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct OemSpec {
    pub model_number: u32,
    pub skin_id: String,
    pub brand: String,
    pub model_name: String,
    pub generation_years: String,
    pub display_category: String,
    pub geometry_type: String,
    pub gauge_redline_rpm: f64,
    pub gauge_max_rpm: f64,
    #[serde(default)]
    pub custom_config: Option<Value>,
    #[serde(default)]
    pub fidelity_measurements: Value,
    #[serde(default)]
    pub fidelity_sources: Vec<Value>,
}

/// The subset of a studio design that the Rust side needs in T02.
///
/// The whole `CustomGaugeConfig` remains available in `CatalogEntry::spec`.
#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CustomDesign {
    pub id: String,
    pub name: String,
    pub form: String,
    pub typography: String,
    pub gauge_max_rpm: f64,
    pub gauge_redline_rpm: f64,
    pub is_built_in: bool,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Catalog {
    pub schema_version: u32,
    pub entries: Vec<CatalogEntry>,
}
