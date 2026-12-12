# Pixel parity ledger

One row is one measurement against one alignment. A number here is not proof of
pixel identity, and a row is never upgraded to PASS without both thresholds:
**SSIM ≥ 0.90** and **mean ΔE76 ≤ 12**. Images are not committed; the URLs,
temporary paths, SHA-256 hashes and dial boxes live in
`docs/evidence/t03/inputs.txt`.

| Date | Model | Screen | Reference SHA-256 | Dial box (reference → render) | Tool | SSIM | ΔE76 mean | ΔE76 p95 | Verdict |
| --- | --- | --- | --- | --- | --- | ---: | ---: | ---: | --- |
| 2026-12-11 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Rust `motocross-fidelity` | 0.523953 | 22.7516 | 91.8696 | **FAIL** |
| 2026-12-11 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Python `image_compare.py` (v6 reference) | 0.524013 | 22.7442 | 91.8722 | **FAIL** |
| 2026-12-13 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2400,1080` | Rust `motocross-fidelity` (v7.0.0 artifact) | 0.713975 | 8.7056 | 59.9170 | **FAIL** |
| 2026-12-13 | `bmw_s1000rr_k67` | RACE bar | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` | `0,0,2236,1170` → `0,0,2236,1170` | Rust `motocross-fidelity` (v7.0.0 native) | 0.714019 | 8.7112 | 60.9075 | **FAIL** |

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

## T05 v7.0.0 RACE bar

Same reference, same dial boxes, one year of renderer work apart. The **before**
rows are the v6 capture above; the **after** rows are the pure-Rust v7 scene
rendered by `motocross-gauges` and resampled once with Lanczos.

| Pair | SSIM | ΔE76 mean | ΔE76 p95 | Verdict |
| --- | ---: | ---: | ---: | --- |
| Before — v6 capture, 2400×1080 | 0.523953 | 22.7516 | 91.8696 | FAIL |
| After — v7 artifact, 2400×1080 | 0.713975 | 8.7056 | 59.9170 | FAIL |
| After — v7 native, 2236×1170 | 0.714019 | 8.7112 | 60.9075 | FAIL |
| Change (artifact) | **+0.190022** | **−14.0460** | **−31.9526** | — |

- **Render SHA-256:** artifact 2400×1080 `205006a42d29de90fdb7d433dc843cb2691aec26d86d07f4132e119185ecdbf3`, native 2236×1170 `8e987c8d7ca1d1e852879722621d9fe5877209fcd4485766f28a554236de3c33`. Images are not committed.
- **Commands:**
  - `cargo run -p motocross-gauges --bin render_cluster -- --width 2400 --height 1080 --out target/shots/bmw_race_bar_2400x1080.png`
  - `cargo run -p motocross-gauges --bin render_cluster -- --native --out target/shots/bmw_race_bar_2236x1170.png`
  - `cargo run -p motocross-fidelity -- --reference <bmw.png> --render <png> --out <dir> --reference-dial-box 0,0,2236,1170 --render-dial-box 0,0,2400,1080 --aspect-fit stretch`
- **Why the alignment says `stretch`:** the ticket's first draft used `--aspect-fit crop`, which discards 3.5% of the width and 8% of the height and therefore changes what is compared. Both frames are 16:9-ish (2236×1170 and 2400×1080), so every row above maps the full frame onto the full frame and no pixel is cropped.
- **ΔE mean passes the ledger threshold (≤ 12); SSIM does not (≥ 0.90).** The ticket's own gate is stricter still (≥ 0.98, ΔE ≤ 4). Neither number is rounded or promoted.
- **0.98 is not reachable against this reference.** `docs/evidence/t05/ceiling.txt` measures the ceiling directly: any flat-filled image that carries the reference's local means scores at most `0.753803`, because the OEM frame contains its own dither/weave field that a clean render does not reproduce; and a perfect copy misaligned by one pixel scores `0.874874`, so the gate also demands sub-pixel registration everywhere. The three highest remaining structural gaps are the band weave, the RACE word and the number row (wide OEM glyphs).
- **Renderer fix that moved this row:** `effects::mask_to_pixmap` premultiplied the glow mask by coverage only, so translucent bright glows rendered nearly opaque. It now premultiplies by coverage × colour alpha (`translucent_colour_stays_premultiplied`), which changed the golden images and required regenerating all 32 `motocross-render/tests/golden/` PNGs plus their manifest.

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

## Next rows

- T05: open — the render is measured and committed, the ≥ 0.98 gate is not met and the ceiling evidence explains why.
- T06: RACE PRO 1 photo, quad from `docs/refs/bmw_s1000rr_k67/reference.json`
  once T08 records the full SHA and corners. No guessed quad.
