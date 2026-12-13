# ADR 0006 — Five-mode TFT shell instead of the seven-tab UI

- **Status:** Accepted in the v7 plan (T12) — **not implemented**
- **Recorded:** 2026-12-13
- **Related:** T12 `tft-shell`, T13 `garage-engine-system`, `motocross-ui`

## Context

v6's UI is organised as seven tabs around a settings-heavy control centre. It is
a phone app that happens to show a cluster. The v7 shell has to read like an
instrument cluster — a KTM-style TFT — with the live gauge as the primary
surface, not one tab among many.

## Decision

The app shell is five modes:

**SÜRÜŞ · GARAJ · MOTOR · STÜDYO · SİSTEM**

- A top segment strip: the rev band (0–16, redline) in SÜRÜŞ, mode position
  (5 segments) in every other mode; tapping a segment changes mode.
- A left rail with the five modes and the brand; in SÜRÜŞ it collapses to a thin
  handle and expands on touch (width animation at 120 Hz).
- A bottom context card: the corner card in SÜRÜŞ (GPX turn hint when a route
  is loaded, otherwise fuel/temperature/odometer), the mode's primary action
  elsewhere.
- SÜRÜŞ shows the live cluster full screen with speed/gear/revs and shift light.
- Landscape 2400×1080 first, portrait 1080×2400 stacked; orientation is a user
  setting.
- Design tokens: Barlow Condensed + IBM Plex Sans/Mono, near-black night /
  light day, red/amber/cyan, 56 dp targets, 4.5:1 contrast, tabular numerals.
- Motion: 180 ms mode transition, 1.2 s ignition sweep (skippable), reduced
  motion disables sweep and springs, short haptic.
- No Compose: every pixel is drawn by the Rust UI layer (`motocross-ui`).

## Consequences (once implemented)

- `motocross-ui` owns layout, input, focus, back-stack semantics and
  accessibility naming; none of that comes free from a platform toolkit.
- Back always goes one hierarchy level up and never changes mode.
- The shell is measurable: `cargo test -p motocross-ui shell` plus screenshot
  goldens for landscape and portrait.
- 120 Hz rail animation and haptics are claims that need the T20 measurements
  before they are advertised.

## Alternatives considered

- **Keep the seven tabs and restyle them.** Rejected: the information
  architecture is the problem, not the paint.
- **Bottom navigation bar.** Rejected: it is a phone idiom and steals vertical
  space from the cluster.
- **Tabs + drawer.** Rejected: two navigation metaphors, one hierarchy.
