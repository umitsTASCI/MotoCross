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
