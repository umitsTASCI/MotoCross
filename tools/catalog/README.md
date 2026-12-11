# Catalog export (build-time only)

This directory owns the one-shot v6 -> v7 catalog export described by **T02**.
Nothing here is compiled into the Android APK; the app only reads the committed
JSON through `motocross-gauges`.

## Sources and the 403 count

| Part | Source ref | Commit | Count |
| --- | --- | --- | --- |
| OEM clusters | `v6.0.1` | `ed8a3ec444f672ec82eecf68f927da1644927fde` | **307** |
| Studio designs | `umitsTASCI/v6-studio-expand` | `85ebc6f6c504993351c610ae815a724837b60b33` | **96** |

The branch is based on the same `ed8a3ec` commit as `v6.0.1`, but it is the
only committed source that contains the 96 ready designs. `v6.0.1` itself has
only 8. Both refs and every consumed source-file hash are recorded in
`data/catalog/manifest.json`; no source is silently substituted.

The Kotlin source has 308 textual occurrences of `DeclarativeGaugeSpec(`: one is
the data-class declaration and 307 are entries. The exporter uses the runtime
`OemGaugeCatalog.allModels` list, so the declaration is never counted.

## Run the exporter

Prerequisites: JDK 17, a local checkout of the v6 repository, Android SDK
(`ANDROID_HOME` or `ANDROID_SDK_ROOT`), and this v7 checkout.

```powershell
powershell -ExecutionPolicy Bypass -File tools/catalog/export_catalog.ps1 `
  -SourceRepo <path-to-v6-checkout>
```

`-SourceRepo` is required unless `MOTOCROSS_V6_REPO` is set. The script never
falls back to a machine-specific path.

The script creates a detached worktree of the studio branch, copies the
`v6.0.1` OEM file into it, adds the `@Serializable` annotations needed by the
one-shot JVM exporter, runs `ExportCatalogTest`, writes:

- `data/catalog/v7-catalog.json`
- `data/catalog/manifest.json`

then runs `catalog_check`, verifies the JSON counts and the catalog SHA-256, and
removes the temporary worktree. Use `-KeepWorktree` to inspect it. Generated
files are deterministic except for `generatedAt` in the manifest; the catalog
itself has no timestamp.

The exporter is intentionally not a CI step. CI only runs the Rust data gate:

```powershell
cd rust
cargo test -p motocross-gauges catalog_counts -- --nocapture
cargo test -p motocross-gauges catalog_ids_unique
cargo run -p motocross-gauges --bin catalog_check -- --manifest data/catalog/manifest.json
```

## Manual fallback

If the script cannot run, the same steps are:

1. `git worktree add --detach <temp> umitsTASCI/v6-studio-expand`
2. Replace `app/src/main/java/com/oemcluster/pro/catalog/OemGaugeCatalog.kt`
   with the `v6.0.1` file (raw bytes, not a PowerShell text round-trip).
3. Add `@Serializable` to the OEM model classes/enums listed in
   `ExportCatalogTest.kt` and import `kotlinx.serialization.Serializable`.
4. Remove the branch's other unit tests, copy `ExportCatalogTest.kt` into
   `app/src/test/java/com/oemcluster/pro/`, and run
   `gradlew :app:testDebugUnitTest --tests com.oemcluster.pro.V7CatalogExportTest`.
5. Run `catalog_check` against the generated manifest.

`ExportCatalogTest.kt` is the source of truth for the JSON shape: every entry
has `id`, `kind`, `brand`, `model`, `year`, `family`, `geometry`, and a raw
`spec`. OEM geometry with no measured width/height/aspect stays `null` with
`source: "unmeasured"`; the exporter never fills in a guessed value.
