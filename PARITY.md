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

## T05 deviation record (2026-12-13)

**Decision.** The owner accepted closing T05 at the measured result instead of
holding it open for the ticket's `SSIM ≥ 0.98 / ΔE ≤ 4` gate. This is a
recorded deviation, not a pass:

- **The rows above stay `FAIL`.** They are not upgraded, rounded or re-labelled.
  The ledger gate (`SSIM ≥ 0.90`, mean ΔE ≤ 12) is not met either; only the ΔE
  mean is inside it.
- **What was accepted:** artifact `0.713975 / 8.7056 / 59.9170`, native
  `0.714019 / 8.7112 / 60.9075`, against the reference above — `+0.190022` SSIM
  and `−14.0460` mean ΔE over the v6 capture, measured with the same tool and
  the same dial boxes.

**Why the gate is withdrawn rather than met.** `docs/evidence/t05/ceiling.txt`
(same window, C1 `6.5025`, C2 `58.5225`):

| Probe | SSIM | Meaning |
| --- | ---: | --- |
| analytic mean-matched | 0.753803 | any flat-filled image carrying the reference's local means |
| shipped render | 0.715304 | this render, measured by the probe |
| render, 1 px blur | 0.721778 | the same render with only high frequencies removed |
| reference shifted 1 px | 0.874874 | the reference against itself, one pixel off |
| reference vs itself | 1.000000 | sanity |

The best probe is `0.874874` against a `0.98` gate: unreachable for any image
that does not reproduce the photographed panel's own dither field and its exact
sub-pixel registration. `0.98` therefore describes the reference, not a target a
renderer can reach, and it is not used to open later rows.

`ceiling.py` reads the same native PNG with its own SSIM implementation and
reports `0.715304` where the Rust tool reports `0.714019`; the probe's absolute
values are only compared with each other (ceiling against render against
one-pixel shift), never used as the ledger row.

**Where the loss sits.** `docs/evidence/t05/regions.txt` (frame `0.715304`,
summed regional loss `0.3684`): power band `0.6869` / 16.7% area, header
`0.7585` / 18.4%, background bottom `0.7702` / 16.2%, red fan `0.5582` / 7.7%,
background left `0.6900` / 10.6%, lap chips `0.6445` / 8.5%, DTC column `0.6644`
/ 8.1%, number row `0.5667` / 5.9%; the clock (`0.4184`) and lean arc (`0.4097`)
are the worst small regions.

**Known structural gaps** (recorded, not hidden): the number row needs a
horizontal `scale_x` because the OEM glyphs are ~1.76× wider; the power-band
weave phase cannot be recovered from the press frame and matching its amplitude
lowers SSIM (`0.689` → `0.478`); the red fan is a flat mass instead of tapered
radial spokes; the lap chips are rectangular instead of clipped.

**What T05 did prove.** 634 primitives, no label-only element, every element
inside the frame (`cargo test -p motocross-gauges bmw_race_bar`, `9 passed`);
the static layer is built once and telemetry never touches it
(`animated_telemetry_never_touches_the_static_layer`); the Android presenter
draws the same scene (stripped x86_64 APK, `first frame presented: BMW RACE
bar`, `docs/evidence/t01/apk-gauge-presenter.txt`).

**Transferred, not claimed.** The ticket's 120 Hz / p99 < 8.3 ms item was never
measured on a device or emulator and moves to **T20** (hardening) unchanged. No
frame-rate claim is made for v7.

**Consequence for v7.0.0.** Pixel identity is `A = 0` of 403. Later clusters
aim at the ledger gate on their own references; they do not inherit the `0.98`
claim, and no row is promoted without both thresholds.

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

- T05: **closed with a documented deviation (2026-12-13)** — the rows stay
  **FAIL** at `0.713975 / 8.7056 / 59.9170`; the `0.98` gate is withdrawn, the
  ceiling evidence is recorded above, and the 120 Hz item moved to T20.
- T06: RACE PRO 1 photo, quad from `docs/refs/bmw_s1000rr_k67/reference.json`
  once T08 records the full SHA and corners. No guessed quad.
