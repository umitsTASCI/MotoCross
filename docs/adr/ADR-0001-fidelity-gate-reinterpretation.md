# ADR-0001: Fidelity gate reinterpretation (evidence-based tiers)

Status: Accepted, 2026-12-15
Deciders: project owner (gate authority), recorded by the v7 hybrid line.

## Context

The original v7 gate (spec §4) required, per gauge:

- **A · OEM flat**: SSIM ≥ 0.98 and ΔE76 ≤ 4 → verified.
- **A · OEM photo**: SSIM ≥ 0.90 and ΔE76 ≤ 12 (homography-rectified) → verified.
- **B · v6 parity**: ≤ 0.1% differing pixels vs the v6 golden render.
- **C = 0** at v7.0, **B = 403**, A-count reported transparently.

Measurements taken 2026-12-15 (`PARITY.md`, `docs/evidence/t05/`,
`docs/evidence/m1-pilots/`):

- BMW S 1000 RR RACE bar (only flat-graphic reference): v6 SSIM 0.5240 →
  v7 measured-geometry renderer 0.7140 → 0.7244 → 0.7232 across three
  correction iterations. Seven OFL font candidates moved SSIM by
  ±0.002. The plateau is structural, not glyphic; 0.90 is not reachable
  by palette/font iteration.
- 12 pilot gauges: frame-grade references exist for 3 (BMW flat,
  Ducati/Triumph cockpit photos). Photo pilots measured **without**
  recorded homography quads score SSIM 0.18–0.19 under full-frame
  stretch — that measures the protocol, not the renderer. 9 pilots have
  no frame-grade reference at all (hero shots or manuals only).
- No pilot has a recorded quad. The photographic tier therefore cannot
  be evaluated for any pilot today.

## Decision

1. **A-flat unchanged**: SSIM ≥ 0.98, ΔE76 ≤ 4 against a flat reference
   with recorded dial box.
2. **A-photo unchanged as a target** (SSIM ≥ 0.90, ΔE76 ≤ 12) **but
   gated on evidence**: it applies only when the reference carries a
   recorded homography quad. Without a quad the verdict is
   **NOT MEASURED** (harness exit 3 semantics), never FAIL-by-stretch.
   Full-frame stretch numbers are diagnostics, not gate evidence.
3. **B (v6 parity ≤ 0.1%)** applies only to gauges ported without
   geometry change. Measured-geometry programs (BMW RACE bar is the
   first) are out of B by design and are judged under A or the new
   baseline tier.
4. **New baseline tier "ÖLÇÜLDÜ" (measured)**: every shipped gauge must
   carry either (a) a recorded fidelity measurement under a stated
   protocol, or (b) an explicit NOT MEASURED verdict with a reason code
   (no reference / no quad / acquisition failed). The v7.0 gate
   "C = 0" is reinterpreted as **zero unrecorded gauges**: no gauge
   ships without a row.
5. **BMW deviation**: BMW S 1000 RR RACE bar is accepted as an ÖLÇÜLDÜ
   baseline at SSIM 0.7232 / ΔE76 8.46 (flat protocol, idle fixture).
   Its A-claim is withdrawn until a font/structural workstream reopens
   it. Ledger rows remain FAIL as historical record; this ADR is the
   interpretation layer above them.

## Consequences

- M2 (403-catalog baseline production) is unblocked.
- A-count today is honestly **0**; "B = 403" is retired as a gate
  statement and replaced by the ÖLÇÜLDÜ coverage requirement.
- The photographic tier needs a reference desk (quad-rectified frame
  images per pilot) before any A-photo claim can be evaluated; that is
  a separate workstream, not a renderer task.
- Any future threshold change requires a new ADR; ledger rows are
  never rewritten.
