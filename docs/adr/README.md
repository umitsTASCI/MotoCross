# Architecture decision records

Decisions that shape the v7 Rust rewrite. An ADR here records a choice and its
consequences; it is not a promise that the feature exists. Check the status line
first.

| ADR | Title | Status |
| --- | --- | --- |
| [0001](0001-pure-rust-application.md) | The Android application is pure Rust | Accepted — implemented (T01) |
| [0002](0002-nativeactivity-cpu-raster-wgpu-presenter.md) | Deterministic CPU raster, `wgpu` whole-frame presenter | Accepted — implemented (T01/T04) |
| [0003](0003-reference-space-single-lanczos-fit.md) | Reference-space authoring and one whole-frame Lanczos fit | Accepted — implemented (T03–T05) |
| [0004](0004-t05-fidelity-gate-deviation.md) | T05 fidelity gate deviation | Accepted — 2026-12-13 |
| [0005](0005-release-gate.md) | v7.0.0 release gate | Accepted — **blocked** |
| [0006](0006-five-mode-shell.md) | Five-mode TFT shell instead of the seven-tab UI | Accepted in plan — not implemented |
| [0007](0007-gauge-studio.md) | Per-pixel gauge studio in Rust | Accepted in plan — not implemented |

Related documents: `PARITY.md` (measurements), `docs/MIGRATION-v7.md`,
`docs/ROLLBACK.md`, `SECURITY.md`, `CHANGELOG.md`.
