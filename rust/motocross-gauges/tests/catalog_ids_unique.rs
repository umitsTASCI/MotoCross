use std::collections::HashSet;
use std::path::PathBuf;

use motocross_gauges::catalog::{Catalog, EXPECTED_CATALOG_ENTRIES};

fn catalog_path() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data/catalog/v7-catalog.json")
}

#[test]
fn catalog_ids_unique() {
    let catalog = Catalog::load(catalog_path()).expect("catalog must load and validate");
    let ids = catalog
        .entries
        .iter()
        .map(|entry| entry.id.as_str())
        .collect::<HashSet<_>>();

    println!("ids_unique=true total={}", ids.len());
    assert_eq!(ids.len(), catalog.entries.len());
    assert_eq!(ids.len(), EXPECTED_CATALOG_ENTRIES);
    assert!(catalog.ids_unique());
}
