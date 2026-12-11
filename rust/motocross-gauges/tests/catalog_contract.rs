use std::fs;
use std::path::PathBuf;

use motocross_gauges::catalog::{Catalog, CatalogError, Manifest};

fn catalog_path() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data/catalog/v7-catalog.json")
}

fn manifest_path() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data/catalog/manifest.json")
}

#[test]
fn catalog_rejects_duplicate_id() {
    let mut catalog = Catalog::load(catalog_path()).expect("valid catalog");
    let duplicate = catalog.entries[0].clone();
    catalog.entries.push(duplicate);

    let error = catalog.validate().expect_err("duplicate id must fail");
    assert!(matches!(error, CatalogError::DuplicateId { .. }), "{error}");
}

#[test]
fn catalog_rejects_count_drift() {
    let mut catalog = Catalog::load(catalog_path()).expect("valid catalog");
    catalog.entries.pop();

    let error = catalog
        .validate_expected_counts()
        .expect_err("402 entries must fail the T02 gate");
    assert!(
        matches!(error, CatalogError::CountMismatch { .. }),
        "{error}"
    );
}

#[test]
fn manifest_rejects_catalog_hash_drift() {
    let manifest = Manifest::load(manifest_path()).expect("valid manifest");
    let bytes = fs::read(catalog_path()).expect("catalog bytes");
    let catalog = Catalog::from_bytes(&bytes).expect("valid catalog");
    let mut changed = bytes;
    changed.push(b'\n');

    let error = manifest
        .verify(&catalog, &changed)
        .expect_err("a changed catalog must fail");
    assert!(matches!(error, CatalogError::Manifest(_)), "{error}");
}
