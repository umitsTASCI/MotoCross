//! Validate the committed catalog against its manifest.
//!
//! Usage:
//!   cargo run -p motocross-gauges --bin catalog_check -- \
//!     --manifest data/catalog/manifest.json

use std::env;
use std::fs;
use std::io;
use std::path::{Path, PathBuf};
use std::process::ExitCode;

use motocross_gauges::catalog::{Catalog, Manifest};

fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(error) => {
            eprintln!("catalog_check: {error}");
            ExitCode::FAILURE
        }
    }
}

fn run() -> Result<(), Box<dyn std::error::Error>> {
    let manifest_path = resolve_manifest_path(parse_manifest_path()?);
    let manifest = Manifest::load(&manifest_path)?;

    let catalog_path = manifest_path
        .parent()
        .unwrap_or_else(|| Path::new("."))
        .join(&manifest.catalog);
    let catalog_bytes = fs::read(&catalog_path)?;
    let catalog = Catalog::from_bytes(&catalog_bytes)?;

    manifest.verify(&catalog, &catalog_bytes)?;
    catalog.validate_expected_counts()?;

    let counts = catalog.counts();
    println!("oem={}", counts.oem);
    println!("custom={}", counts.custom);
    println!("total={}", counts.total);
    println!("ids_unique={}", catalog.ids_unique());
    println!("manifest=ok source={}", manifest.source.oem.source_ref);
    println!(
        "manifest_custom_source={}",
        manifest.source.custom.source_ref
    );
    Ok(())
}

/// `data/catalog/manifest.json` is written relative to the repository root,
/// while Cargo commands run from the `rust/` workspace. Accept both spellings
/// without requiring the caller to know which directory Cargo chose.
fn resolve_manifest_path(path: PathBuf) -> PathBuf {
    if path.is_file() || path.is_absolute() {
        return path;
    }
    let from_repository_root = Path::new("..").join(&path);
    if from_repository_root.is_file() {
        from_repository_root
    } else {
        path
    }
}

fn parse_manifest_path() -> Result<PathBuf, Box<dyn std::error::Error>> {
    let mut manifest_path = None;
    let mut args = env::args().skip(1);

    while let Some(arg) = args.next() {
        match arg.as_str() {
            "--manifest" => {
                let value = args.next().ok_or_else(|| {
                    io::Error::new(
                        io::ErrorKind::InvalidInput,
                        "--manifest requires a path argument",
                    )
                })?;
                manifest_path = Some(PathBuf::from(value));
            }
            "-h" | "--help" => {
                println!("usage: catalog_check --manifest <path>");
                std::process::exit(0);
            }
            other => {
                return Err(io::Error::new(
                    io::ErrorKind::InvalidInput,
                    format!("unknown argument: {other}"),
                )
                .into());
            }
        }
    }

    manifest_path.ok_or_else(|| {
        io::Error::new(io::ErrorKind::InvalidInput, "--manifest <path> is required").into()
    })
}
