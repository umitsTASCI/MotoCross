# ADR 0007 — Per-pixel gauge studio in Rust

- **Status:** Accepted in the v7 plan (T14–T16) — **not implemented**
- **Recorded:** 2026-12-13
- **Related:** T14 `studio-document-model`, T15 `studio-canvas-inspector`, T16 `studio-panels-axes`, `motocross-studio`

## Context

v6 ships 96 custom designs built through a settings-heavy editor that cannot
address the full OEM spec surface and has no precise canvas. The v7 studio must
be able to reproduce an OEM gauge by hand, per pixel, and to edit all 403
records on the same document model.

## Decision

- A studio **document model** (T14) with 19 layer kinds, versioned, saved as
  `.mcgauge`.
- A **canvas and inspector** (T15) with 800% zoom, 0.1 px inspection and
  manipulation, pan/zoom that does not lose sub-pixel precision, and hit-testing
  that agrees with the rendered geometry.
- **Panels that expose the whole spec surface** (T16): 96/96 axes, 35/35
  sections, 7/7 groups — no placeholder panels, no read-only stubs.
- Everything is drawn by the Rust UI layer; the studio uses the same renderer as
  the cluster, so “what the canvas shows” and “what the gauge renders” cannot
  diverge.

## Consequences (once implemented)

- The document model is a compatibility surface: `.mcgauge` needs a schema, a
  migration path and round-trip tests before users can trust it.
- 0.1 px editing at 800% requires a stable coordinate transform and numeric
  entry; f32 rounding at high zoom has to be tested, not assumed.
- 96/96, 35/35 and 7/7 are acceptance counts: each axis, section and group must
  be reachable and functional, and the tests must prove the count rather than
  the menu.
- The studio is where “improve and diversify, don't just port” has to show: new
  layer kinds and interactions are expected, not a v6 screen re-skinned.

## Alternatives considered

- **Keep the v6 editor and extend it.** Rejected: its data model cannot address
  the spec surface and its canvas cannot do 0.1 px.
- **A separate web/desktop editor.** Rejected: it splits the product and the
  document model across runtimes.
- **Free-form vector editor without spec panels.** Rejected: pixel-faithful OEM
  reproduction needs the measured axes/sections, not just shapes.
