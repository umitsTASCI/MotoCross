# T03 - Fidelity harness and BMW RACE bar baseline - Evidence

**Status:** DELIVERED. The harness contract passes; the measured v6 baseline is
the expected `FAIL`.
**Date:** 2026-12-11
**Scope:** `rust/motocross-fidelity/**`, `tools/fidelity/**` (reference tool,
unchanged), the first rows of `PARITY.md`, and
`docs/refs/bmw_s1000rr_k67/reference.json`.

The harness does not claim that two images are identical. It reports SSIM and
CIE76 delta-E on one explicit alignment, and a verdict is `PASS` only when
`SSIM >= 0.90` and `mean dE76 <= 12`. The BMW RACE bar pair is the v6 regression
floor and correctly reports `FAIL`.

## Evidence files

| File | Content |
| --- | --- |
| `rust_run.txt` | Rust CLI on the BMW pair; `FAIL`, exit `2` |
| `python_run.txt` | Python reference CLI on the same pair; `FAIL`, exit `2` |
| `rust_result.json` / `rust_result.md` | Rust result document and Markdown summary |
| `python_result.json` / `python_result.md` | Python result document and Markdown summary |
| `cross_check.txt` | Rust vs Python SSIM and dE deltas against the tolerances |
| `cargo_test.txt` | `cargo test -p motocross-fidelity` - 15 tests, exit `0` |
| `cargo_clippy.txt` | `cargo clippy -p motocross-fidelity --all-targets -- -D warnings`, exit `0` |
| `workspace_gates.txt` | `cargo fmt --check`, `cargo test --workspace`, workspace clippy - all `EXIT=0` |
| `resize_exactness.txt` | Rust Lanczos vs Pillow on 2400x1080 -> 2236x1170; exact, max abs `0` |
| `inputs.txt` | Temporary paths, source URL, SHA-256, dimensions and dial boxes |
| `python_selftest.txt` | The unchanged Python reference tool's own 9 tests, exit `0` |

## 1. Inputs (not committed)

| Role | Source | SHA-256 | Size | Dial box |
| --- | --- | --- | --- | --- |
| Reference | `https://www.hmi.gallery/wp-content/uploads/2026/07/bmw-s1000rr-tft-race-interface.png` | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | 2236x1170 | `0,0,2236,1170` |
| Render | v6 `46_s1_night.jpg`; `ClusterAuditActivity` (`index 45`, `subMode 1`, `night 1`) | `72baaec4ab3ec3d1a97d138a954f2f9ab89833ac7affae943bdaac147b6c71fc` | 2400x1080 | `0,0,2400,1080` |

Both files live under `%TEMP%` during measurement and are not part of the
repository. `inputs.txt` records the temporary paths as they were at run time.

## 2. BMW RACE bar baseline

| Tool | SSIM | dE76 mean | dE76 p95 | Size | Mask | Verdict | Exit |
| --- | ---: | ---: | ---: | --- | ---: | --- | ---: |
| Rust `motocross-fidelity` | 0.523953 | 22.7516 | 91.8696 | 2236x1170 | 0.9495 | `FAIL` | 2 |
| Python `image_compare.py` (v6 reference) | 0.524013 | 22.7442 | 91.8722 | 2236x1170 | 0.9495 | `FAIL` | 2 |

The ticket expects `SSIM 0.5240 +/- 0.001`, `dE mean 22.74 +/- 0.05`, `p95
91.87 +/- 0.10`, verdict `FAIL`, exit `2`. The Rust measurement is inside every
range. The CLI prints three decimals, so the Rust mean appears as `22.752`
while the Python baseline prints `22.744`; the JSON rows above are the exact
values and the difference is covered by the decoder tolerance in section 3.

## 3. Rust / Python cross-check

| Metric | Rust | Python | Absolute difference | Required | Result |
| --- | ---: | ---: | ---: | ---: | --- |
| SSIM | 0.523953 | 0.524013 | 6.0e-5 | <= 1e-4 | ok |
| dE76 mean | 22.7516 | 22.7442 | 0.0074 | <= 0.01 | ok |
| dE76 p95 | 91.8696 | 91.8722 | 0.0026 | <= 0.01 | ok |
| Mask coverage | 0.9495 | 0.9495 | 0 | - | match |
| Size | 2236x1170 | 2236x1170 | 0 | - | match |

The only intentional difference is JPEG decoding: Rust uses `jpeg-decoder
0.3.2`, while the v6 Python tool uses Pillow's libjpeg build. The Lanczos
resize path was checked separately and is pixel-exact against Pillow on the
same 2400x1080 -> 2236x1170 geometry (`resize_exactness.txt`: `exact=True`,
`max_abs=0`, 7,848,360 bytes in both implementations). The metric code is the
same windowed SSIM and Lab/dE76 contract.

## 4. Tests

`cargo test -p motocross-fidelity` runs 15 tests: 6 library unit tests and 9
end-to-end contract tests. The six cases named by the ticket are covered:

| Ticket case | Test | Result |
| --- | --- | --- |
| Same pair has SSIM 1.0 | `identical_pair_is_a_pass` | ok |
| 2 px shift fails | `two_pixel_shift_is_a_fail` | ok |
| Letterbox is measured | `letterbox_pair_is_measured_not_rejected` | ok |
| Missing file exits 3 | `missing_reference_is_not_measured` | ok |
| Bad CLI exits 4 | `missing_arguments_are_a_usage_error` | ok |
| Quad rectification | `quad_rectification_recovers_the_same_content` | ok |

The remaining integration tests cover the aspect crop record, uniform-crop
`NOT MEASURED`, render-ratio resolution and the reference-box path. The six
unit tests cover Pillow-compatible percentile interpolation, the Lab white
point, identical-image metrics, crop offsets, solid-colour resize and the
no-op resize.

## 5. Gates

All workspace gates pass with `EXIT=0` (`workspace_gates.txt`):

- `cargo fmt --all -- --check` on the default
  `stable-x86_64-pc-windows-gnu` toolchain (rustfmt 1.11.0).
- `cargo test --workspace` on `stable-x86_64-pc-windows-msvc`.
- `cargo clippy --workspace --all-targets -- -D warnings` on the same MSVC
  toolchain.

The crate-specific clippy run is `--all-targets`, which is stricter than the
ticket's `cargo clippy -p motocross-fidelity -- -D warnings`.

## 6. Resize exactness

`resize_exactness.txt` builds a deterministic 2400x1080 RGB input (linear
ramps, a 16 px checkerboard and bounded noise), resizes it to 2236x1170 with
the Rust `imageops::Rgb::resize_lanczos` path and with Pillow
`Image.Resampling.LANCZOS`, and compares the raw bytes:

```text
input=2400x1080 output=2236x1170
expected_bytes=7848360 actual_bytes=7848360
exact=True
max_abs=0 differing_values=0
pillow=12.1.1 numpy=2.4.4
EXIT=0
```

The temporary probe and raw files were deleted before this commit. The probe
was never part of the deliverable.

## 7. Asset policy

No OEM image, render, JPEG, PNG or heatmap is committed. The reference and
render are referenced by URL/temporary path, SHA-256, dimensions and dial box
only. A recursive scan of `docs/refs`, `data`, `docs/evidence/t03` and `rust`
for `*.png`, `*.jpg` and `*.jpeg` returns no files. The heatmap produced by the
comparison stays in `%TEMP%`.

## 8. Reproduction

```powershell
# Reference: download to %TEMP%, verify the SHA, then run either tool.
python tools/fidelity/image_compare.py `
  --reference "$env:TEMP\bmw-race-bar.png" `
  --render "$env:TEMP\46_s1_night.jpg" `
  --reference-dial-box 0,0,2236,1170 `
  --render-dial-box 0,0,2400,1080 `
  --out "$env:TEMP\cmp_race_bar"

rust\target\release\motocross-fidelity.exe `
  --reference "$env:TEMP\bmw-race-bar.png" `
  --render "$env:TEMP\46_s1_night.jpg" `
  --reference-dial-box 0,0,2236,1170 `
  --render-dial-box 0,0,2400,1080 `
  --out "$env:TEMP\cmp_race_bar_rust"
```

Both commands exit `2` and print `FAIL` for this v6 render. A v7 renderer row
is added by T05/T06; this ticket is the reproducible floor, not a v7 success.
