//! Catalog loading and structural validation.

use std::collections::HashSet;
use std::fs;
use std::path::Path;

use motocross_data::CATALOG_SCHEMA_VERSION;

use super::ids;
use super::model::{
    Catalog, CatalogCounts, CatalogEntry, CatalogKind, GaugeFamily, EXPECTED_OEM_ENTRIES,
};
use super::CatalogError;

const GEOMETRY_SOURCES: &[&str] = &["catalog", "partial", "unmeasured", "custom-form"];

impl Catalog {
    /// Parse and validate catalog bytes.
    pub fn from_bytes(bytes: &[u8]) -> Result<Self, CatalogError> {
        let catalog: Self = serde_json::from_slice(bytes)?;
        catalog.validate()?;
        Ok(catalog)
    }

    /// Read, parse and validate a catalog file.
    pub fn load(path: impl AsRef<Path>) -> Result<Self, CatalogError> {
        let path = path.as_ref();
        let bytes = fs::read(path).map_err(|source| CatalogError::Io {
            path: path.to_path_buf(),
            source,
        })?;
        Self::from_bytes(&bytes)
    }

    /// Structural checks shared by the app, tests and `catalog_check`.
    pub fn validate(&self) -> Result<(), CatalogError> {
        if self.schema_version != CATALOG_SCHEMA_VERSION {
            return Err(CatalogError::SchemaVersion {
                expected: CATALOG_SCHEMA_VERSION,
                actual: self.schema_version,
            });
        }
        if self.entries.is_empty() {
            return Err(CatalogError::EmptyCatalog);
        }

        let mut ids = HashSet::with_capacity(self.entries.len());
        let mut model_numbers = HashSet::with_capacity(EXPECTED_OEM_ENTRIES);

        for entry in &self.entries {
            validate_entry(entry)?;

            if !ids.insert(entry.id.as_str()) {
                return Err(CatalogError::DuplicateId {
                    id: entry.id.clone(),
                });
            }

            if entry.kind == CatalogKind::Oem {
                let spec = entry.oem_spec()?;
                if !model_numbers.insert(spec.model_number) {
                    return Err(CatalogError::DuplicateModelNumber {
                        model_number: spec.model_number,
                    });
                }
            }
        }

        Ok(())
    }

    pub fn counts(&self) -> CatalogCounts {
        let mut counts = CatalogCounts::default();
        for entry in &self.entries {
            match entry.kind {
                CatalogKind::Oem => counts.oem += 1,
                CatalogKind::Custom => counts.custom += 1,
            }
            counts.total += 1;
        }
        counts
    }

    pub fn ids_unique(&self) -> bool {
        ids::unique_ids(&self.entries)
    }

    /// The T02 gate: the committed catalog is exactly 307 + 96.
    pub fn validate_expected_counts(&self) -> Result<(), CatalogError> {
        let expected = CatalogCounts::expected();
        let actual = self.counts();
        if actual == expected {
            Ok(())
        } else {
            Err(CatalogError::CountMismatch { expected, actual })
        }
    }
}

fn validate_entry(entry: &CatalogEntry) -> Result<(), CatalogError> {
    for (field, value) in [
        ("id", entry.id.as_str()),
        ("brand", entry.brand.as_str()),
        ("model", entry.model.as_str()),
        ("year", entry.year.as_str()),
        ("geometry.form", entry.geometry.form.as_str()),
        ("geometry.source", entry.geometry.source.as_str()),
    ] {
        if value.trim().is_empty() {
            return Err(CatalogError::EmptyField {
                id: entry.id.clone(),
                field,
            });
        }
    }

    ids::validate_id(entry.kind, &entry.id)?;

    if entry.geometry.width == Some(0) {
        return Err(CatalogError::InvalidGeometry {
            id: entry.id.clone(),
            field: "width",
        });
    }
    if entry.geometry.height == Some(0) {
        return Err(CatalogError::InvalidGeometry {
            id: entry.id.clone(),
            field: "height",
        });
    }
    if entry
        .geometry
        .aspect_ratio
        .is_some_and(|ratio| !ratio.is_finite() || ratio <= 0.0)
    {
        return Err(CatalogError::InvalidGeometry {
            id: entry.id.clone(),
            field: "aspectRatio",
        });
    }
    if !GEOMETRY_SOURCES.contains(&entry.geometry.source.as_str()) {
        return Err(CatalogError::InvalidGeometry {
            id: entry.id.clone(),
            field: "source",
        });
    }

    if !entry.spec.is_object() {
        return Err(CatalogError::SpecNotObject {
            id: entry.id.clone(),
        });
    }

    match entry.kind {
        CatalogKind::Oem => validate_oem_entry(entry),
        CatalogKind::Custom => validate_custom_entry(entry),
    }
}

fn validate_oem_entry(entry: &CatalogEntry) -> Result<(), CatalogError> {
    let spec = entry.oem_spec()?;

    if spec.model_number == 0 || spec.model_number as usize > EXPECTED_OEM_ENTRIES {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: format!(
                "OEM modelNumber {} is outside 1..={EXPECTED_OEM_ENTRIES}",
                spec.model_number
            ),
        });
    }
    for (field, value) in [
        ("skinId", spec.skin_id.as_str()),
        ("brand", spec.brand.as_str()),
        ("modelName", spec.model_name.as_str()),
        ("generationYears", spec.generation_years.as_str()),
        ("displayCategory", spec.display_category.as_str()),
        ("geometryType", spec.geometry_type.as_str()),
    ] {
        if value.trim().is_empty() {
            return Err(CatalogError::SpecInvalid {
                id: entry.id.clone(),
                message: format!("{field} must not be empty"),
            });
        }
    }
    if !spec.gauge_max_rpm.is_finite() || spec.gauge_max_rpm <= 0.0 {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "gaugeMaxRpm must be finite and positive".to_owned(),
        });
    }
    if !spec.gauge_redline_rpm.is_finite()
        || spec.gauge_redline_rpm < 0.0
        || spec.gauge_redline_rpm > spec.gauge_max_rpm
    {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "gaugeRedlineRpm must be finite, non-negative and <= gaugeMaxRpm".to_owned(),
        });
    }
    if spec.custom_config.is_some() {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "OEM entry must not carry customConfig".to_owned(),
        });
    }
    if !spec.fidelity_measurements.is_object() {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "fidelityMeasurements must be an object".to_owned(),
        });
    }

    compare(entry, "brand", &entry.brand, &spec.brand)?;
    compare(entry, "model", &entry.model, &spec.model_name)?;
    compare(entry, "year", &entry.year, &spec.generation_years)?;
    Ok(())
}

fn validate_custom_entry(entry: &CatalogEntry) -> Result<(), CatalogError> {
    let spec = entry.custom_design()?;
    for (field, value) in [
        ("id", spec.id.as_str()),
        ("name", spec.name.as_str()),
        ("form", spec.form.as_str()),
        ("typography", spec.typography.as_str()),
    ] {
        if value.trim().is_empty() {
            return Err(CatalogError::SpecInvalid {
                id: entry.id.clone(),
                message: format!("{field} must not be empty"),
            });
        }
    }
    if !spec.gauge_max_rpm.is_finite() || spec.gauge_max_rpm <= 0.0 {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "gaugeMaxRpm must be finite and positive".to_owned(),
        });
    }
    if !spec.gauge_redline_rpm.is_finite()
        || spec.gauge_redline_rpm < 0.0
        || spec.gauge_redline_rpm > spec.gauge_max_rpm
    {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "gaugeRedlineRpm must be finite, non-negative and <= gaugeMaxRpm".to_owned(),
        });
    }
    if entry.family != GaugeFamily::Custom {
        return Err(CatalogError::SpecInvalid {
            id: entry.id.clone(),
            message: "custom entry must use family=custom".to_owned(),
        });
    }
    compare(entry, "model", &entry.model, &spec.name)?;
    Ok(())
}

fn compare(
    entry: &CatalogEntry,
    field: &'static str,
    actual: &str,
    expected: &str,
) -> Result<(), CatalogError> {
    if actual == expected {
        Ok(())
    } else {
        Err(CatalogError::SpecMismatch {
            id: entry.id.clone(),
            field,
            expected: expected.to_owned(),
            actual: actual.to_owned(),
        })
    }
}
