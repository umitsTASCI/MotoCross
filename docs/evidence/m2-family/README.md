# M2 family baseline — parameterized TFT bar program

Date: 2026-12-15
Branch: `v7-hybrid`

## What landed

- `rust/motocross-gauges/src/clusters/family_tft_bar.rs`: one
  parameterized geometry program for all three `tft_bar` subtypes
  (BOOMERANG_BAR_TFT ×22, CURVED_SWEEP_BAR_TFT ×24,
  SYMMETRIC_PINCER_BAR_TFT ×4). Inputs: catalog spec (geometry type,
  redline/max RPM, night palette, shift pattern, sub-modes) plus the
  v6 `measurements.json` where one exists (pilots). Segmented RPM band
  (24 segments, redline zone), scale numbers/ticks, speed/gear/clock/
  trip/mode readouts, shift LEDs. BMW keeps its bespoke measured
  program (`race_bar`); this family path is the baseline for the rest.
- `render_family` bin: entry id → 2400x1080 PNG (one Lanczos-3 pass).
- Tests: subtype builds, determinism, KTM spec hash pinned
  (`cead426c…`).

## Baseline run (50 entries)

All 50 rendered successfully (`baseline.csv`: geometry type, SHA-256
of the 2400x1080 RGBA buffer, status). Images live in
`%TEMP%\opencode\family-baseline\`, not committed (hashes recorded).

Notable: `ktm-790-adventure` and `ktm-890-adventure` produce identical
renders (identical spec parameters in the catalog) — a catalog-data
observation, not a renderer bug.

## Measurement status (ADR-0001)

Every family render is **RENDERED_NOT_MEASURED_NO_REF**: no
frame-grade reference exists for these 50 today (BMW bespoke program
excluded — it has its own flat-protocol rows). Fidelity rows are
filled per gauge when a reference (flat or quad-rectified photo)
arrives; until then the baseline renders prove determinism and
coverage, not fidelity.
