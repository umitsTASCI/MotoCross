use std::path::PathBuf;

use motocross_gauges::catalog::{
    Catalog, CatalogCounts, CatalogKind, EXPECTED_CATALOG_ENTRIES, EXPECTED_CUSTOM_ENTRIES,
    EXPECTED_OEM_ENTRIES,
};

fn catalog_path() -> PathBuf {
    PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("..")
        .join("data/catalog/v7-catalog.json")
}

#[test]
fn catalog_counts() {
    let catalog = Catalog::load(catalog_path()).expect("catalog must load and validate");
    let counts = catalog.counts();

    println!(
        "oem={} custom={} total={}",
        counts.oem, counts.custom, counts.total
    );

    assert_eq!(
        counts,
        CatalogCounts {
            oem: EXPECTED_OEM_ENTRIES,
            custom: EXPECTED_CUSTOM_ENTRIES,
            total: EXPECTED_CATALOG_ENTRIES,
        }
    );
    catalog
        .validate_expected_counts()
        .expect("T02 expected counts");

    let mut oem_entries = catalog
        .entries
        .iter()
        .filter(|entry| entry.kind == CatalogKind::Oem)
        .collect::<Vec<_>>();
    oem_entries.sort_by_key(|entry| entry.oem_spec().expect("typed OEM spec").model_number);

    assert_eq!(oem_entries.len(), EXPECTED_OEM_ENTRIES);
    for (index, entry) in oem_entries.iter().enumerate() {
        let spec = entry.oem_spec().expect("typed OEM spec");
        assert_eq!(spec.model_number, (index + 1) as u32);
        assert_eq!(entry.brand, spec.brand);
        assert_eq!(entry.model, spec.model_name);
        assert_eq!(entry.year, spec.generation_years);
    }

    println!("oem_source_match=true");
}
