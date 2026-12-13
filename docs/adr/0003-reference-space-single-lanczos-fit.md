# ADR 0003 — Reference-space authoring and one whole-frame Lanczos fit

- **Status:** Accepted — implemented in T03/T04/T05
- **Recorded:** 2026-12-13
- **Related:** `PARITY.md`, `docs/evidence/t03/`, `docs/evidence/t05/`

## Context

OEM references arrive at the panel's own resolution (the BMW RACE bar is
2236×1170), the delivery artifact is 2400×1080, and Android surfaces have
arbitrary sizes. Comparing a render to a reference is only honest if the same
content is compared — cropping or per-surface relayout silently changes the
measurement.

## Decision

- Author every scene in the reference space of its own panel and store geometry
  in those coordinates.
- Render natively at the reference size for measurement, and produce the
  2400×1080 delivery artifact by a **single whole-frame Lanczos resize**.
- On Android, build the frame once at the reference size and apply the same
  whole-frame Lanczos fit on init/resize. Never crop.
- The fidelity tool is invoked with `--aspect-fit stretch` for these pairs:
  full frame onto full frame. `--aspect-fit crop` was rejected because it
  discards 3.5% of the width and 8% of the height, i.e. it changes the content
  being compared.

## Consequences

- The ledger rows compare like with like, and the Android screenshot is the same
  composition as the artifact.
- A single resize is a measurable fidelity cost: the reference against itself
  misaligned by one pixel scores `0.874874`, which bounds how much SSIM any
  resampling pipeline can retain (`docs/evidence/t05/ceiling.txt`).
- The Lanczos implementation is checked pixel-exact against Pillow on the
  2400×1080 → 2236×1170 pair (`docs/evidence/t03/resize_exactness.txt`), so the
  resize is not a source of unexplained drift.
- Every future cluster must carry its own reference space; there is no shared
  “design canvas” that would let layouts drift between models.

## Alternatives considered

- **Author at 2400×1080 and stretch references to it.** Rejected: it moves the
  measurement off the panel's native geometry and hides aspect differences.
- **Per-surface layout (responsive rules).** Rejected for the fidelity path:
  it makes each surface a different scene. Responsive layout may still exist in
  the shell (T12), not in the measured cluster.
- **Crop to a common aspect.** Rejected: it drops real pixels from the
  comparison and inflates the score.
