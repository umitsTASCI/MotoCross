# Pixel parity ledger

One row is one measurement against one alignment. A number here is not proof of
pixel identity, and a row is never upgraded to PASS without both thresholds:
**SSIM ≥ 0.90** and **mean ΔE76 ≤ 12**. Images are not committed; the URLs,
temporary paths, SHA-256 hashes and dial boxes live in
`docs/evidence/t03/inputs.txt`.

**Gate interpretation (2026-12-15):** see
`docs/adr/ADR-0001-fidelity-gate-reinterpretation.md`. In short: the
photographic tier requires a recorded homography quad, otherwise the
verdict is NOT MEASURED (never FAIL-by-stretch); parity tier B applies
only to unchanged ports; every shipped gauge must carry a recorded
measurement or an explicit NOT MEASURED reason ("ÖLÇÜLDÜ" coverage).
The BMW rows below remain FAIL as historical record under the
superseded reading; BMW's current standing is an ÖLÇÜLDÜ baseline at
SSIM 0.7232 per ADR-0001.

| Date | Model | Screen | Reference SHA-256 | Dial box (reference → render) | Tool | SSIM | ΔE76 mean | ΔE76 p95 | Verdict |
| --- | --- | --- | --- | --- | --- | ---: | ---: | ---: | --- |
| 2026-12-11 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Rust `motocross-fidelity` | 0.523953 | 22.7516 | 91.8696 | **FAIL** |
| 2026-12-11 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Python `image_compare.py` (v6 reference) | 0.524013 | 22.7442 | 91.8722 | **FAIL** |
| 2026-12-15 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Rust `motocross-fidelity` (v7 render, idle fixture) | 0.713975 | 8.7056 | 59.9170 | **FAIL** |
| 2026-12-15 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Rust `motocross-fidelity` (v7 iter2: bg/divider/plus/rail) | 0.724368 | 8.4455 | 58.5734 | **FAIL** |
| 2026-12-15 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Rust `motocross-fidelity` (v7 iter3: chip stroke/label weight) | 0.723242 | 8.4639 | 58.7272 | **FAIL** |
| 2026-12-15 | `bmw_s1000rr_k67` | RACE PRO 1 | `dab504efcaaf3ff706ecde5af191f3334cdc0a9317e24b0e0ae1a4d6597a2871` | quad `241.7,362.9…` → `0,0,2400,1080` | Rust `motocross-fidelity` (v7, quad protocol) | 0.4512 | 21.8904 | 59.7509 | **FAIL** |

## T03 baseline

- **Reference:** BMW S 1000 RR K67 RACE bar, 2236×1170, HMI Gallery
  `https://www.hmi.gallery/wp-content/uploads/2026/07/bmw-s1000rr-tft-race-interface.png`.
  The file is kept in `%TEMP%`, never in the repository.
- **Render:** v6 capture `46_s1_night.jpg`, 2400×1080, `ClusterAuditActivity`
  (`index 45`, `subMode 1`, `night 1`), SHA-256
  `72baaec4ab3ec3d1a97d138a954f2f9ab89833ac7affae943bdaac147b6c71fc`.
- **Rust command:** `motocross-fidelity --reference <bmw.png> --render
  <46_s1_night.jpg> --reference-dial-box 0,0,2236,1170 --render-dial-box
  0,0,2400,1080 --out <dir>`.
- **Result:** `FAIL`, exit `2`, as expected for the v6 render. The v7 renderer
  rows are added by T05/T06; this row is the regression floor, not a v7 success.

## Cross-check

| Metric | Difference (Rust − Python) | Required | Result |
| --- | ---: | ---: | --- |
| SSIM | 6.0e-5 | ≤ 1e-4 | ok |
| ΔE76 mean | 0.0074 | ≤ 0.01 | ok |
| ΔE76 p95 | 0.0026 | ≤ 0.01 | ok |

The remaining difference is JPEG decoding: `jpeg-decoder 0.3.2` is not
bit-identical to the libjpeg build used by Pillow. The Lanczos resize port was
checked pixel-exact against Pillow on the same 2400×1080 → 2236×1170 pair
(`docs/evidence/t03/resize_exactness.txt`), and the SSIM/ΔE window math follows
the same contract. The Rust row is the measured value; it is not copied from
the Python row.

## Pilot baseline (M1, 2026-12-15)

Full-frame stretch protocol (no homography quads exist for any pilot).
Detail: `docs/evidence/m1-pilots/README.md`.

| Pilot | Reference | SSIM | ΔE76 | Verdict |
| --- | --- | ---: | ---: | --- |
| `bmw_s1000rr_k67` (v7 iter3) | flat graphic 2236x1170 | 0.7232 | 8.46 | FAIL vs 0.90 |
| `bmw_s1000rr_k67` (v6) | flat graphic 2236x1170 | 0.5240 | 22.74 | FAIL |
| `ducati_panigale_v4_evo` (v6) | cockpit photo 1620x1080 | 0.1899 | 73.37 | FAIL (no quad) |
| `triumph_street_triple_765_rs` (v6) | cockpit photo 1024x661 | 0.1765 | 80.36 | FAIL (no quad) |
| other 9 pilots | no frame-grade reference | — | — | NOT MEASURED |

## Family baseline (M2, 2026-12-15)

Parameterized TFT-bar program (`family_tft_bar`) rendered all 50
`tft_bar` entries deterministically (`docs/evidence/m2-family/`).
Fidelity status for the family: NOT MEASURED (no frame-grade
references yet, except BMW's bespoke program above). Rows are added
per gauge as references arrive.

## Next rows

- T05 (2026-12-15): measured **FAIL** — SSIM 0.7140 < 0.90 (ΔE76 mean
  8.71 ≤ 12 passes). T05.2 iterations 2–3 plateau at SSIM ~0.72; the
  residual gap is glyph-level (BMW custom font vs Barlow), not palette.
  Evidence and root-cause notes: `docs/evidence/t05/README.md`. M2 stays
  blocked until a re-measure passes.
- T06: RACE PRO 1 photo, quad from `docs/refs/bmw_s1000rr_k67/reference.json`
  once T08 records the full SHA and corners. No guessed quad.
