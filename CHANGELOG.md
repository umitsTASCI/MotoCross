# Changelog

All notable changes to MotoCross. This file starts with the v7 Rust rewrite;
the v5/v6 history lives on the
[GitHub Releases](https://github.com/umitsTASCI/MotoCross/releases) page.

## [Unreleased] — 7.0.0 (versionCode 70000)

**Status: not published.** The Android app is one measured screen; 402 catalog
records have no screen yet. Publishing is gated on a release keystore, three
ABIs and T06–T21 (`docs/adr/0005-release-gate.md`).

### Added

- Pure-Rust Android application: `android-activity` NativeActivity, `wgpu`
  presenter, no Kotlin UI and no `classes.dex` (T01).
- Deterministic CPU renderer (`motocross-render`) with 32 golden images and a
  premultiplied-alpha contract.
- BMW S 1000 RR K67 RACE bar scene: 634 measured primitives, no label-only
  element, static layer built once (T05).
- 403-record catalog (307 OEM + 96 studio designs) with count, unique-ID and
  contract tests (T02).
- GPU parity: Vulkan and GLES read back byte-identical to the CPU pixmap, each
  in its own process.
- Fidelity tool (`motocross-fidelity`) with SSIM / ΔE76 and a Lanczos resize
  checked pixel-exact against Pillow.
- Android presenter: one whole-frame Lanczos fit on init/resize, clear-colour
  fallback when a frame cannot be produced.
- Documentation: `PARITY.md` ledger, T05 ceiling/region evidence, ADRs.

### Changed

- Workspace version 7.0.0; `motocross-gauges` now depends on
  `motocross-render`, so the scene model lives in the render crate.
- APK build is Gradle-free: `scripts/build-v7-apk.ps1` runs `cargo ndk`,
  `aapt2`, `zipalign` and `apksigner`.

### Fixed

- **GLES black frame.** The full-screen triangle indexed a local
  `array<vec2<f32>, 3>` with `@builtin(vertex_index)`; the emulator's GLES stack
  miscompiled it into a degenerate triangle. Vertices and UVs are now derived
  arithmetically.
- **Translucent glow masks** were premultiplied by coverage only, so bright
  glows rendered nearly opaque. They now multiply by coverage × colour alpha;
  all 32 renderer goldens were regenerated.

### Known limits

- Fidelity: artifact `0.713975 / 8.7056 / 59.9170`, native
  `0.714019 / 8.7112 / 60.9075` — **FAIL** on SSIM. The ticket's `0.98` gate is
  withdrawn with a measured ceiling of `0.753803`; see the T05 deviation record
  in `PARITY.md`. Numbers are never rounded.
- A = 0 / 403 clusters pixel-identical, B = 1 / 403 rendering, C = 0 measured on
  that single screen.
- No device run and no frame-rate claim; the 120 Hz / p99 item is T20.
- No release keystore: preview APKs are debug-signed and cannot update v6.0.1
  in place (`docs/ROLLBACK.md`).

## Earlier releases

- v6.0.1 "Çekirdek" and all v5/v6 builds: see the
  [releases page](https://github.com/umitsTASCI/MotoCross/releases).
