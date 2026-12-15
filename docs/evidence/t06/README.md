# T06 evidence — BMW RACE PRO 1 fidelity (photo tier, quad protocol)

Date: 2026-12-15
Branch: `v7-hybrid`
Verdict: **FAIL** under ADR-0001 A-photo (SSIM 0.4512 < 0.90,
ΔE76 mean 21.89 > 12) — legitimately measured, quad recorded.

## Inputs (not committed)

- Photo: `bmw-s1000rr-race-pro-one.jpg` 1600x900, 155,332 B,
  SHA-256 `dab504ef…2871` (verified on disk).
- Padded copy: photo at (0,0) on black 1600x980 canvas,
  SHA-256 `38908804…f1` — byte-identical to the origin T06 run.
- Quad (clockwise from TL, source px on padded canvas):
  `241.7,362.9 1288.0,86.8 1428.2,635.8 350.8,942.6`
  (from the BRAKE-box homography; provenance: origin
  `docs/evidence/t06/inputs.txt`, geometry program
  `rust/motocross-gauges/src/clusters/bmw_s1000rr_k67/race_pro_1.rs`).

## Commands and exits

| Command | Exit |
| --- | --- |
| `cargo run --release -p motocross-gauges --bin render_cluster -- --submode race_pro_1 --out docs/evidence/t06/bmw_race_pro_1_2400x1080.png` | 0 (225 primitives, idle fixture) |
| `cargo run --release -p motocross-fidelity -- --reference <pad> --reference-quad 241.7,362.9,1288.0,86.8,1428.2,635.8,350.8,942.6 --render <png> --render-dial-box 0,0,2400,1080 --out docs/evidence/t06/fidelity-out` | 2 (FAIL) |

Determinism cross-check: render RGBA SHA-256
`a6d78551…4133` matches the origin T06 run exactly; ΔE/p95 match to
all printed digits. The hybrid landing of `race_pro_1` is faithful.

## Family status note (M2 step 3 start)

TFT-bar family (50 entries) has no second measurable pilot today:
Triumph's reference photo shows the ride-mode **menu**, not the riding
display; Kawasaki/Yamaha R1 galleries yielded no riding frame;
Ducati's cockpit photo is strongly angled with no recoverable quad.
RACE PRO 1 (tft_ring family) is therefore the first quad-protocol
measurement in the hybrid line. A-photo remains FAIL; under ADR-0001
it is recorded as ÖLÇÜLDÜ with this verdict.
