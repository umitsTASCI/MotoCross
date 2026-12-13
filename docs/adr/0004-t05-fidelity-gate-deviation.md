# ADR 0004 — T05 fidelity gate deviation

- **Status:** Accepted — 2026-12-13, by the project owner
- **Related:** `PARITY.md` → “T05 deviation record (2026-12-13)”, `docs/evidence/t05/ceiling.txt`, `docs/evidence/t05/regions.txt`

## Context

T05 set a gate of `SSIM ≥ 0.98` and `ΔE76 mean ≤ 4` for the BMW S 1000 RR K67
RACE bar against the flat OEM reference. The delivered scene measures:

| Pair | SSIM | ΔE76 mean | ΔE76 p95 |
| --- | ---: | ---: | ---: |
| v6 capture | 0.523953 | 22.7516 | 91.8696 |
| v7 artifact, 2400×1080 | 0.713975 | 8.7056 | 59.9170 |
| v7 native, 2236×1170 | 0.714019 | 8.7112 | 60.9075 |

The improvement is real (`+0.190022` SSIM, `−14.0460` mean ΔE) but the gate is
not met. Probing the ceiling showed why: a flat image carrying the reference's
local means scores at most `0.753803`, and the reference against itself shifted
by one pixel scores `0.874874`. `0.98` requires reproducing the photographed
panel's dither field and its exact sub-pixel registration — it is a property of
the reference, not a target a clean render can reach.

## Decision

Close T05 with a **documented deviation** instead of holding it open:

- The ledger rows stay **FAIL**; no number is rounded, promoted or re-labelled.
- The `0.98` gate is withdrawn for this reference and is not inherited by later
  clusters; they aim at the ledger gate (`SSIM ≥ 0.90`, mean ΔE ≤ 12).
- The ceiling and region-loss evidence are committed, so a reader can see both
  what was achieved and what is unreachable.
- The ticket's 120 Hz / p99 < 8.3 ms item is **transferred to T20** because no
  device or emulator measurement exists; it is not closed as passed.

## Consequences

- `A = 0 / 403` stays the honest v7 count: no cluster is claimed
  pixel-identical.
- Future fidelity work is judged against a gate that a renderer can influence,
  with the reference's own noise floor documented.
- The three structural gaps (glyph width / `scale_x`, band weave phase, tapered
  radial fan, lap-chip clipping) are recorded as future work, not as passing
  details.
- Nothing about this deviation makes v7.0.0 releasable; the release gate is
  ADR 0005.

## Alternatives considered

- **Keep T05 open indefinitely.** Rejected: the gate is unreachable by
  construction; an open ticket with a known-impossible target blocks the plan
  without improving the render.
- **Lower the gate silently to `0.71`.** Rejected: it would launder a failure
  into a pass and contradict the ledger's own rules.
- **Publish the SSIM without the ceiling evidence.** Rejected: it would invite
  the reader to believe `0.98` is merely unfinished work.
