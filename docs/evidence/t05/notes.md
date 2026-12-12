# T05 — BMW S1000RR K67 RACE bar evidence

Everything here was measured on this host with the Rust tooling in `rust/`.
Reference and render images are **not** committed; only hashes, boxes and
dimensions are.

## Inputs

| Item | Value |
| --- | --- |
| Reference | `https://www.hmi.gallery/wp-content/uploads/2026/07/bmw-s1000rr-tft-race-interface.png` |
| Reference SHA-256 | `72282c9ebed6f2aada0fed82eb3f41549ae55b1eee9bb085169d0111ee506f96` |
| Reference size | `2236×1170` |
| Reference dial box | `0,0,2236,1170` |
| Reference temp path | `%TEMP%\opencode\oem\bmw-s1000rr-tft-race-interface.png` (never committed) |
| Render, native | `target/shots/bmw_race_bar_2236x1170.png`, SHA-256 `8e987c8d7ca1d1e852879722621d9fe5877209fcd4485766f28a554236de3c33` |
| Render, artifact | `target/shots/bmw_race_bar_2400x1080.png`, SHA-256 `205006a42d29de90fdb7d433dc843cb2691aec26d86d07f4132e119185ecdbf3` |
| Artifact dial box | `0,0,2400,1080` |
| Fixture | `data/fixtures/bmw_race_bar.json` — 0 km/h, N, 1400 rpm, 10.8 km, 19:59, DTC 4, 40%, lean 0 |
| Scene | `rust/motocross-gauges/src/clusters/bmw_s1000rr_k67/race_bar.rs`, 634 primitives, spec hash `09807340b106438b5fc3af97b8fe0081018ae4eaed0f83cdec0513bdf94c7035` |

## Commands

```powershell
cargo +stable-x86_64-pc-windows-msvc run -j 2 -p motocross-gauges --bin render_cluster -- `
  --native --out target\shots\bmw_race_bar_2236x1170.png

cargo +stable-x86_64-pc-windows-msvc run -j 2 -p motocross-gauges --bin render_cluster -- `
  --width 2400 --height 1080 --out target\shots\bmw_race_bar_2400x1080.png

cargo +stable-x86_64-pc-windows-msvc run -j 2 -p motocross-fidelity -- `
  --reference "$env:TEMP\opencode\oem\bmw-s1000rr-tft-race-interface.png" `
  --render target\shots\bmw_race_bar_2400x1080.png `
  --out target\fidelity\t05 `
  --reference-dial-box 0,0,2236,1170 --render-dial-box 0,0,2400,1080 `
  --aspect-fit stretch
```

`--aspect-fit stretch` is deliberate. The ticket's earlier draft used `crop`,
which drops 3.5% of the width and 8% of the height before comparing. Both frames
map one full frame onto the other, so `stretch` keeps every authored fraction in
the comparison and nothing is cropped.

## Result

| Measurement | SSIM | ΔE76 mean | ΔE76 p95 | Verdict | Exit |
| --- | ---: | ---: | ---: | --- | ---: |
| v6 capture (before) | 0.523953 | 22.7516 | 91.8696 | FAIL | 2 |
| v7 native `2236×1170` | 0.714019 | 8.7112 | 60.9075 | FAIL | 2 |
| v7 artifact `2400×1080` | 0.713975 | 8.7056 | 59.9170 | FAIL | 2 |
| Change (artifact) | **+0.190022** | **−14.0460** | **−31.9526** | — | — |

Mask coverage is `0.8728` of the frame. The ledger thresholds are `SSIM ≥ 0.90`
and `ΔE76 mean ≤ 12`: the colour error now passes, the structural score does
not. The ticket's own gate is `SSIM ≥ 0.98` and `ΔE76 ≤ 4`; neither is met and
neither number is rounded, promoted or renamed.

## Where the residual lives

`regions.py` / `regions.txt` (8×8 SSIM, region shares of the whole-frame loss):

| Region | SSIM | Area | Loss |
| --- | ---: | ---: | ---: |
| power band | 0.6869 | 16.7% | 0.0524 |
| header | 0.7585 | 18.4% | 0.0444 |
| background bottom | 0.7702 | 16.2% | 0.0373 |
| red fan | 0.5582 | 7.7% | 0.0338 |
| background left | 0.6900 | 10.6% | 0.0330 |
| lap chips | 0.6445 | 8.5% | 0.0302 |
| DTC column | 0.6644 | 8.1% | 0.0271 |
| number row | 0.5667 | 5.9% | 0.0257 |
| background middle | 0.7782 | 9.2% | 0.0203 |
| trip + clock header | 0.7003 | 6.7% | 0.0202 |
| clock | 0.4184 | 1.9% | 0.0112 |
| lean arc | 0.4097 | 1.8% | 0.0106 |
| divider | 0.6739 | 3.0% | 0.0098 |
| gear panel | 0.5924 | 2.1% | 0.0086 |
| giant speed | 0.8046 | 2.0% | 0.0038 |

Three of these are known structural gaps rather than tuning gaps:

1. **Number row (8..16).** The OEM glyphs are hand-cut and about 1.76× wider
   than any shipped Barlow weight; the renderer blits font bitmaps with no
   horizontal scale, so matching them needs a `scale_x` text feature.
2. **Power band weave.** The OEM band carries a diagonal weave with residual
   σ ≈ 4.8 and a measured (y, x) period of (11.1, 12.9). Raising the render's
   weave amplitude to match that σ *lowered* region SSIM from 0.689 to 0.478,
   because uncorrelated variance costs more than a flat band does. Only a
   phase-locked reproduction helps, and the phase is not recoverable from the
   press frame.
3. **Red fan.** The OEM draws tapered radial spokes merging into a solid top
   band with a rounded bright right end; the render draws a solid mass with thin
   dark separators.

## Why 0.98 is not reachable here

`ceiling.py` / `ceiling.txt` measure the metric against this reference:

| Probe | SSIM | Meaning |
| --- | ---: | --- |
| shipped render | 0.715304 | current output |
| flat, local means matched | 0.753803 | the best any noise-free fill can do |
| render with 1 px blur | 0.721778 | removing high frequency changes almost nothing |
| reference vs itself, shifted 1 px | 0.874874 | cost of a single pixel of misregistration |
| reference vs itself | 1.000000 | sanity |

A locally flat image that carries the reference's own 8×8 means cannot exceed
`0.753803`, because the second SSIM term collapses to `C2 / (σ² + C2)` while the
reference keeps texture we do not reproduce. A perfect copy off by one pixel
scores `0.874874`, so `≥ 0.98` additionally requires sub-pixel registration
across the whole frame. The blur probe shows the remaining error is structural,
not texture: 1 px of blur buys 0.0065.

So the number is a property of comparing a clean vector render against a
photographed panel, not a target this scene can be tuned into. The ticket stays
open; the correct next step is the structural list above, then a re-measure.

## Renderer change that moved the number

`effects::mask_to_pixmap` premultiplied the glow mask by coverage only and then
composited at the colour's alpha, so translucent bright glows rendered nearly
opaque. It now premultiplies by `coverage × colour.a`; the new
`translucent_colour_stays_premultiplied` test pins it. Because the glow output
changed, all 32 `rust/motocross-render/tests/golden/` PNGs and their manifest
were regenerated with `render_golden`.

## Tests

```
cargo test -p motocross-gauges bmw_race_bar
  running 9 tests ... test result: ok. 9 passed; 0 failed
```

`rust/motocross-gauges/tests/bmw_race_bar.rs` pins:

- the reference frame constants and the measured band parallelogram,
- the settled primitive count (634) and the settled spec hash,
- every unclipped primitive inside `2236×1170`, with a balanced clip stack,
- the fixture contract (0 km/h, N, idle, DTC 4, 40%, lean 0),
- that changing gear, trip, clock, lean or the trip label **never** rewrites a
  non-text primitive (the static layer is built once),
- that a moving speed and a non-reference DTC level switch to the shaped-digit
  path instead of silently drawing the reference glyph.

## Not proven here

- **Frame rate / p99.** No Android device or emulator run is captured in this
  repository yet, so the `120 Hz, p99 < 8.3 ms` acceptance item is unverified.
  The desktop bench from T04 (`p50 0.950 ms`, `p99 1.853 ms` at 2400×1080) is a
  renderer number, not a device number, and is not used to claim the item.
- **DTC and power are authored for the reference values.** DTC 4 and the 40%
  wedge are measured geometry; other DTC levels fall back to a shaped digit, and
  the power wedge height is not yet bound to `power_percent`. Both are recorded
  as follow-ups, not as met criteria.
