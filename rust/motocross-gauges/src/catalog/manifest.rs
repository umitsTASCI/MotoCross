//! Manifest parsing and catalog integrity checks.

use std::fs;
use std::path::Path;

use serde::Deserialize;
use sha2::{Digest, Sha256};

use super::{Catalog, CatalogCounts, CatalogError};

#[derive(Debug, Clone, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Manifest {
    pub schema_version: u32,
    pub generated_at: String,
    pub catalog: String,
    pub catalog_sha256: String,
    pub source: ManifestSources,
    pub counts: CatalogCounts,
    pub id_rule: IdRule,
    pub ids_unique: bool,
}

#[derive(Debug, Clone, Deserialize)]
pub struct ManifestSources {
    pub oem: SourceRef,
    pub custom: SourceRef,
}

#[derive(Debug, Clone, Deserialize)]
pub struct SourceRef {
    #[serde(rename = "ref")]
    pub source_ref: String,
    pub commit: String,
    pub files: Vec<SourceFile>,
}

#[derive(Debug, Clone, Deserialize)]
pub struct SourceFile {
    pub path: String,
    pub sha256: String,
    pub bytes: u64,
}

#[derive(Debug, Clone, Deserialize)]
pub struct IdRule {
    pub oem: String,
    pub custom: String,
}

impl Manifest {
    pub fn load(path: impl AsRef<Path>) -> Result<Self, CatalogError> {
        let path = path.as_ref();
        let bytes = fs::read(path).map_err(|source| CatalogError::Io {
            path: path.to_path_buf(),
            source,
        })?;
        serde_json::from_slice(&bytes).map_err(CatalogError::Json)
    }

    /// Verifies that the manifest describes this exact catalog and that the
    /// source references are complete enough to reproduce it.
    pub fn verify(&self, catalog: &Catalog, catalog_bytes: &[u8]) -> Result<(), CatalogError> {
        if self.schema_version != catalog.schema_version {
            return Err(CatalogError::SchemaVersion {
                expected: catalog.schema_version,
                actual: self.schema_version,
            });
        }
        if self.generated_at.trim().is_empty() {
            return Err(CatalogError::Manifest(
                "generatedAt must not be empty".to_owned(),
            ));
        }
        if self.catalog.trim().is_empty() {
            return Err(CatalogError::Manifest(
                "catalog filename must not be empty".to_owned(),
            ));
        }
        if !self.ids_unique {
            return Err(CatalogError::Manifest(
                "idsUnique must be true for a released catalog".to_owned(),
            ));
        }
        if !is_sha256_hex(&self.catalog_sha256) {
            return Err(CatalogError::Manifest(
                "catalogSha256 must be 64 hexadecimal characters".to_owned(),
            ));
        }

        let actual_counts = catalog.counts();
        if self.counts != actual_counts {
            return Err(CatalogError::CountMismatch {
                expected: self.counts,
                actual: actual_counts,
            });
        }

        let actual_digest = sha256_hex(catalog_bytes);
        if !self.catalog_sha256.eq_ignore_ascii_case(&actual_digest) {
            return Err(CatalogError::Manifest(format!(
                "catalogSha256 mismatch: manifest={} actual={actual_digest}",
                self.catalog_sha256
            )));
        }

        self.source.oem.validate("source.oem")?;
        self.source.custom.validate("source.custom")?;
        Ok(())
    }
}

impl SourceRef {
    fn validate(&self, name: &str) -> Result<(), CatalogError> {
        if self.source_ref.trim().is_empty() {
            return Err(CatalogError::Manifest(format!(
                "{name}.ref must not be empty"
            )));
        }
        if !is_git_commit(&self.commit) {
            return Err(CatalogError::Manifest(format!(
                "{name}.commit must be a 40-character hexadecimal git commit"
            )));
        }
        if self.files.is_empty() {
            return Err(CatalogError::Manifest(format!(
                "{name}.files must not be empty"
            )));
        }
        for file in &self.files {
            if file.path.trim().is_empty() {
                return Err(CatalogError::Manifest(format!(
                    "{name} contains a file with an empty path"
                )));
            }
            if !is_sha256_hex(&file.sha256) {
                return Err(CatalogError::Manifest(format!(
                    "{name} file {} has an invalid sha256",
                    file.path
                )));
            }
            if file.bytes == 0 {
                return Err(CatalogError::Manifest(format!(
                    "{name} file {} has zero bytes",
                    file.path
                )));
            }
        }
        Ok(())
    }
}

pub fn sha256_hex(bytes: &[u8]) -> String {
    format!("{:x}", Sha256::digest(bytes))
}

fn is_sha256_hex(value: &str) -> bool {
    value.len() == 64 && value.bytes().all(|byte| byte.is_ascii_hexdigit())
}

fn is_git_commit(value: &str) -> bool {
    value.len() == 40 && value.bytes().all(|byte| byte.is_ascii_hexdigit())
}
