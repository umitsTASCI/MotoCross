# Decisions

## 2026-12-08 — main = released line; old main preserved in a lane

- `main` is aligned to the released v6.0.1 line (`ed8a3ec`, versionCode 60001 / versionName 6.0.1) plus this docs-only commit. The GitHub default branch shows the shipped app again.
- Old `main` (`62b569d`, versionCode 60000 / versionName 6.0.0-PRO) is preserved unchanged on branch `legacy/main-parity-60000`. It holds the 4 unique commits: `f0090fe` (telemetry core moved into Rust), `1ee836e` (130-arg telemetry state out of the frame loop), `83ba03c` and `62b569d` (README), and `rust/parity/` goldens that exist nowhere else.
- Those 4 commits are **not** merged into `main` now. They are evaluated in a separate lane: port what is still valid into the v6 core with build/test evidence, or reject with a written reason.
- `rust-core-v6` (`ed8a3ec`) and tag `v6.0.1` are unchanged.
- Rollback: `git push --force-with-lease=refs/heads/main:<current> origin 62b569d:refs/heads/main` restores the previous default branch; `legacy/main-parity-60000` keeps the content either way.

## 2026-12-08 — 6.2 "single glance while riding": one-day paper mock test first

- Owner decision: before "single glance" becomes a 6.2 default, run the one-day paper mock test. Nothing in 6.2 changes until its result exists.
- Test: 10 riders, two paper mocks on the same unknown 20 km route — (A) map with a corner card, (B) gauge only with one glyph. Observers count touches and glance time.
- Pass condition: in B, glance time at least 30% shorter **and** "road feel" complaints at most 2 of 10; only then does single glance enter the 6.2 acceptance criteria.
- Reversal trigger: if at least 40% of riders who enable the 6.2 toggle are back on the map after two weeks, single glance stops being the default and becomes a track/highway mode.
- The existing 6.2 scope (map screen, route engine, PMTiles, foreground service) is not removed by this decision.
- All device metrics (battery, temperature, fps, recognition latency) remain NOT MEASURED.

## Format

One `##` section per decision, newest first: date, the decision, the evidence behind it, what reverses it. Add a line only when the owner or the delivery lead actually decided something.
