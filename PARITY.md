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
| 2026-12-10 | `bmw_s1000rr_k67` | RACE PRO 1 | `dab504efcaaf3ff706ecde5af191f3334cdc0a9317e24b0e0ae1a4d6597a2871` | `235,40,1300,830` → `0,0,2400,1080` | Python `image_compare.py` (v6 night capture) | 0.3555 | 29.92 | 90.86 | **FAIL** |
| 2026-12-10 | `bmw_s1000rr_k67` | RACE PRO 1 | `dab504efcaaf3ff706ecde5af191f3334cdc0a9317e24b0e0ae1a4d6597a2871` | `235,40,1300,830` → `0,0,2400,1080` | Python `image_compare.py` (v6 day capture) | 0.2710 | 66.42 | 87.61 | **FAIL** |
| 2026-12-13 | `bmw_s1000rr_k67` | RACE PRO 1 | `dab504efcaaf3ff706ecde5af191f3334cdc0a9317e24b0e0ae1a4d6597a2871` | `235,40,1300,830`; quad `241.7,362.9,1288.0,86.8,1428.2,635.8,350.8,942.6` → `0,0,2400,1080` | Rust `motocross-fidelity` (v7.0.0, quad-rectified) | 0.451164 | 21.8904 | 59.7509 | **FAIL** |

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

## T06 v7.0.0 RACE PRO 1

Same photo family as the v6 rows above, now rectified. The photo is a cockpit shot
at an angle, so the scene is authored straight in a metric H frame and the
comparison warps the reference plane with a quad instead of cropping an
axis-aligned box.

- **Reference:** HMI Gallery
  `https://www.hmi.gallery/wp-content/uploads/2023/08/bmw-s1000rr-race-pro-one.jpg`,
  1600×900, 155,332 B, SHA-256
  `dab504efcaaf3ff706ecde5af191f3334cdc0a9317e24b0e0ae1a4d6597a2871`.
  Kept in `%TEMP%`, never in the repository. Full provenance, the BRAKE-box
  homography and the quad are in
  `docs/refs/bmw_s1000rr_k67/reference.json` (`additionalScreens[race_pro_1]`).
- **Rectification:** the printed BRAKE box `(1077,319) (1288,262) (1311,353)
  (1099,411)` maps to `275×120`; the white tach rail is circular under that H
  (circle fit `R = 336 px`, horizontal vs vertical within 2%), so the frame is
  metric. Scene frame `x = -1010..330`, `y = -220..500` = 1340×720, mapping
  `scene = H + (1010,220)`. Quad (TL, TR, BR, BL) in the 1600×980 padded copy:
  `241.7,362.9,1288.0,86.8,1428.2,635.8,350.8,942.6`.
- **Render:** 225 primitives at the OEM idle fixture (0 km/h, N, 0 rpm, 5.5 km,
  10:30, DTC −2, brake 2, lean 00/00); needle and hub are drawn only above the
  0 stop. Artifact 2400×1080 SHA-256
  `a6d78551d54f8a94e9ec8fa153be5fa53a30716d1e5c60fec3739558fb414133`, native
  1340×720 `48f202faddf2287e0a017f9da91f5f36c06a8f80f8758531f4e6ccd443c52585`,
  spec `b48c5ffc3e66c2bc496b7fc1d96242781f959096f69faf84c7d2c74595766fe1`.
  One Lanczos-3 pass from native to delivery; no crop anywhere.
- **Commands:**
  - `cargo run -p motocross-gauges --bin render_cluster -- --id bmw_s1000rr_k67 --submode race_pro_1 --telemetry ../data/fixtures/bmw_race_pro_1.json --out ../target/shots/bmw_race_pro_1_2400x1080.png`
  - `cargo run -p motocross-fidelity -- --reference <bmw-race-pro-one-pad.png> --render <png> --reference-quad 241.7,362.9,1288.0,86.8,1428.2,635.8,350.8,942.6 --render-dial-box 0,0,2400,1080 --out ../docs/evidence/t06/fidelity`
  - The fidelity CLI accepts exactly one reference region; the quad is the one
    used. The ticket's box `235,40,1300,830` is recorded for provenance only.

| Pair | SSIM | ΔE76 mean | ΔE76 p95 | Verdict |
| --- | ---: | ---: | ---: | --- |
| Before — v6 night capture, box only | 0.3555 | 29.92 | 90.86 | FAIL |
| Before — v6 day capture, box only | 0.2710 | 66.42 | 87.61 | FAIL |
| After — v7 artifact, 2400×1080, quad | 0.451164 | 21.8904 | 59.7509 | FAIL |
| Change vs v6 night | **+0.095664** | **−8.0296** | **−31.1091** | — |
| Change vs v6 day | **+0.180164** | **−44.5296** | **−27.8591** | — |

The v6 rows are box-only measurements with the Python tool, which scales the
render into the axis-aligned crop and compares the round dial as an ellipse; the
v7 row is the first quad-rectified run. The deltas are therefore "same photo,
better alignment and renderer", not a controlled A/B. Each row is valid inside
its own alignment, and none is promoted.

**Why the gate is unreachable, not merely unmet.** `docs/evidence/t06/inputs.txt`
(same window `8`, C1 `6.5025`, C2 `58.5225`, Rec.709 luma, CIE76 ΔE):

| Probe | SSIM | ΔE76 mean / p95 |
| --- | ---: | ---: |
| raw render | 0.4512 | 21.890 / 59.751 |
| per-channel histogram match | 0.5667 | 18.940 / 52.221 |
| + Gaussian σ2 | 0.6012 | 17.686 / 40.549 |
| + Gaussian σ3 | 0.6013 | 17.638 / 39.275 |
| reference shifted 1 px (0,1) | 0.9385 | — |
| reference shifted (1,1) | 0.8970 | — |
| reference shifted 2 px (0,2) | 0.8331 | — |
| reference blurred σ2 | 0.9023 | — |

Any flat image carrying the photo's local means tops out at `0.5667`; even with
σ3 blur it reaches `0.6013 / 17.638`. The reference against itself drops below
`0.90` at a `(1,1)` shift, and the photo's lifted blacks, haze, glare and bloom
are not present in a clean OEM render. The `0.90 / 12` gate therefore describes
this photograph, not a renderer target. A PASS is not claimed.

**T08 clean-source scan (2026-12-13).** No clean/flat OEM RACE PRO 1 source was
found. The HMI 1600×900 photo and the BMW 2024 1920×1080 `mediacopy-02` photo
are both cockpit photos (the latter is near-frontal but ~700 px wide, with
handlebar-clamp occlusion and chromatic fringing); the 2018 PressClub set has
the RACE bar and Sport 2, not RACE PRO 1; the manual illustration is 404×274
annotated; the only clean digital OEM asset is the RACE bar (T03). Verdict
`NOT_FOUND`, evidence `docs/evidence/t08/race-pro-1-reference-desk.md` and
`reference.json#raceProOneCleanScan`. T06 therefore remains closed; no v7 PASS
row is added. A 2026-12-14 follow-up re-checked the BMW UK 2023/2018 assets,
the 2021 and 2024 manual editions, the full ibike gallery (49 available
files) and the Canada 2020 brochure; it found no new gate-capable source and
the verdict is unchanged.

**Where the loss sits.** The dial centre matches the photo almost exactly
(median `(28,60,96)` vs `(27,60,97)`), as do the lit brake rows
(`(56,96,138)` vs `(56,94,132)`) and the red band (`(185,50,62)` vs
`(190,48,58)`). The loss is the photo's background: right `(29,30,37)` vs
`(7,16,26)`, top `(37,35,51)` vs `(5,14,22)`, left `(53,50,55)` vs `(5,12,20)`,
and whole-scene luma mean `74.2` vs `42.8`. The fine stripes visible inside the
photo's red band are TFT/camera moiré, not an authored texture.

**What T06 did prove.** `cargo test -p motocross-gauges --test bmw_race_pro_1`
(10 tests): the 1340×720 frame and measured scale; the OEM idle fixture; the
needle only above zero; 225 settled primitives and the spec hash; every hard
edge inside the frame; telemetry text never touching the static layer; brake
level repainting only the ladder; the 2400×1080 delivery frame pinned by pixel
hash. The visual check (`cmp_full2.png`, `cmp_lean2.png`, `cmp_tach.png` and the
panel crops in `%TEMP%`) confirmed the rail, ticks, red band 197°–346°, boxy 0
stop ring, hatched zero flag, DTC badge/scale, lean arc, brake ladder and clock.
Images are not committed.

**Consequence for A/B/C.** The cluster still opens and renders, so **B stays
1/403** (one cluster, now two screens) and **C stays 0** (no render failures).
No cluster is pixel-identical to its reference, so **A stays 0/403**; T06 does
not raise it. The rows above stay `FAIL`.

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
- T06: **closed at the measured result (2026-12-13)** — the RACE PRO 1 rows
  stay **FAIL** at `0.451164 / 21.8904 / 59.7509`; the `0.90 / 12` gate is
  unreachable against this photo (ceiling `0.6013 / 17.638`), recorded above.
  A stays 0/403, B stays 1/403, C 0.
