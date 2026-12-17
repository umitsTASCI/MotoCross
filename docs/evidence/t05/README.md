# T05 evidence — BMW RACE bar fidelity gate

Ticket: **T05 — BMW ölçüm kapısı**
Date: 2026-12-15
Branch: `v7-hybrid`
Verdict: **FAIL** (SSIM 0.7140 < 0.90; ΔE76 mean 8.71 ≤ 12 passes)

Same alignment contract as the T03 baseline rows in `PARITY.md`:
reference dial box `0,0,2236,1170`, render dial box `0,0,2400,1080`,
reference SHA-256 `72282c9e…506f96` (verified on disk before the run).

## Commands and exits

| Command | Exit |
| --- | --- |
| `cargo run --release -p motocross-gauges --bin render_cluster -- --out docs/evidence/t05/bmw_race_bar_2400x1080.png` | 0 (634 primitives, idle fixture `data/fixtures/bmw_race_bar.json`) |
| `cargo run --release -p motocross-fidelity -- --reference <ref> --render <png> --reference-dial-box 0,0,2236,1170 --render-dial-box 0,0,2400,1080 --out docs/evidence/t05/fidelity-out` | 2 (FAIL, expected) |

Harness output: `FAIL ssim=0.7140 deltae_mean=8.706 deltae_p95=59.917 size=2236x1170`.
Full numbers in `fidelity-out/result.json`; per-pixel map in
`fidelity-out/diff_heatmap.png`. Mask coverage 0.8728 (letterbox rule).

Progress vs the v6 baseline (SSIM 0.5240 / ΔE 22.74 / p95 91.87): the v7
geometry program closes roughly half the ΔE gap. It does not pass.

## Where the error lives (PIL block analysis, 4x6 grid, mean abs diff)

```text
 6.5  10.7  10.4  15.4  22.1  18.3
11.5  23.5  17.4  17.1  19.7  16.5
27.6  25.1   8.9   5.5  17.0  27.4
15.0  13.9  15.6  14.8  12.2  28.9
```

Global MAD 16.7. Error is distributed, not one bad widget. Corner
backgrounds run ~11 levels darker in the render than the reference
(TL ref (30,30,33) vs render (19,20,24); BL (17,18,22) vs (7,8,12)).

## Ranked hypotheses (unverified, next iteration)

1. **State mismatch** — the press reference shows a specific speed/RPM
   state; the fixture is the idle frame. Digit/bar regions then differ by
   construction (consistent with p95 59.9).
2. **Background measurement drift** — authored background/gradient sits
   ~11 levels below the reference corners.
3. **Text rendering** — glyph weight/advance differences spread a
   low-level error across every text cell (quiet cells still MAD 10–22).

## Next steps before re-measure

1. Read the reference digits/bar state; build a state-matched fixture.
2. Re-sample background/gradient from the reference; adjust palette.
3. Re-render, re-measure. Gate stays closed (M2 blocked) until PASS.

## Iteration 2 (2026-12-15)

State read from the reference (OCR + component analysis): speed **0**
(same ring digit position/area as the fixture), gear **N**, trip
**10.8 km**, clock **19:59**, mode **RACE** — the fixture already matched;
the earlier "state mismatch" hypothesis is rejected for digits.

Measured corrections applied:

- Header gradient stops adjusted by per-stop final-pixel deltas at y=170
  (clean stops measured; content-contaminated stops interpolated).
- Bottom cyan rail removed (absent at background level in the reference;
  only the centre notch retained). Primitive count 634 → 631.
- `±` strokes widened 9 → 13 px, recentred on the measured rows.
- Divider shifted +3 px — **wrong direction**, reverted in iteration 3
  (component analysis showed the original placement was correct).

Result: SSIM 0.7244, ΔE 8.45, p95 58.57 — still **FAIL**.

## Iteration 3 (2026-12-15)

- Divider revert + dimmed gradient shoulders (narrower bright core to the
  measured x-extent).
- Chip-1 stroke: width 4 → 6, colour → rgb(180,232,248) (reference border
  peaks near-white (226,245,252); ours was (117,213,245)).
- DTC scale labels: BarlowMedium → BarlowSemiBold (reference carries
  ~35% more bright ink in label zones at equal peak brightness).

Result: SSIM 0.7232, ΔE 8.46, p95 58.73 — plateau at ~0.72, still **FAIL**.

## Conclusion

Palette/geometry micro-corrections are exhausted. The residual gap is
glyph-level: BMW's custom typeface vs Barlow (stroke weight, advance,
italic shear) across every label — SSIM with an 8 px window punishes
exactly that. Closing it needs a font-matching workstream (measure glyph
outlines from the reference, or accept a lower tier with documented
deviation). Gate remains closed; M2 stays blocked.

## Iteration 4 — font trials (T05.3, 2026-12-15)

Reference glyphs measured first: scale digits are wide (bbox ratio 1.23
for `8` sheared, ~10° slant, stroke ~8 px at 61 px cap height); our
Barlow digits measure 42 px wide where the reference measures 76 px at
the same centres. Seven OFL candidates were downloaded and measured by
true-outline bbox ratio, then trialled in the BoldItalic slot (family
renamed to Barlow via fontTools so fontdb selection stays valid):

| Font (BoldItalic slot) | SSIM | ΔE76 mean | Note |
| --- | ---: | ---: | --- |
| Barlow (iter3 baseline) | 0.7232 | 8.464 | incumbent |
| Roboto Condensed 700i | 0.7211 | 8.574 | valid trial, worse |
| Montserrat 700i | 0.7220 | 8.401 | valid trial; `1` ratio 0.47 ≈ ref 0.48 |
| Inter 800i / Arimo 700i / Fira / Asap / Plex | 0.7238 | 8.436 | **invalid**: renamed files fell back (identical fallback signature) |

Process trap found: `cargo clean -p <pkg>` removed 0 files in this
workspace, so early swap trials silently reused stale binaries;
touching `text.rs` is the reliable rebuild trigger for `include_bytes!`
font changes. All trial scores above are from touch-rebuilt binaries.

Conclusion: font choice inside the sans-italic family moves SSIM by
±0.002 — glyphs are **not** the dominant residual. The ~0.72 plateau is
structural (chip interiors, band/pool forms, full-frame stretch
alignment), so vector glyph extraction alone cannot reach 0.90 either.
Gate remains closed pending a user decision (see PARITY.md next rows).
