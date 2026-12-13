# ADR 0002 — Deterministic CPU raster, `wgpu` whole-frame presenter

- **Status:** Accepted — implemented in T01/T04, hardened in T05
- **Recorded:** 2026-12-13
- **Related:** `rust/motocross-render/src/gpu.rs`, `rust/motocross-app/src/platform.rs`, `docs/evidence/t01/apk-gauge-presenter.txt`

## Context

The project's central claim is measured pixel fidelity: every visual change is
compared against a golden image and against an OEM reference with SSIM/ΔE. That
requires a renderer whose output does not depend on the GPU, driver or window
system. Android, however, needs a real surface, and software presentation
through the platform would be both slow and platform-specific.

## Decision

Split rendering from presentation:

- `motocross-render` rasterises the whole frame on the CPU into a deterministic
  `Pixmap` (tiny-skia, our own effects, our own text). Goldens and fidelity
  measurements run on that pixmap.
- `motocross-app` builds the scene **once** at the reference size (2236×1170),
  Lanczos-fits it to the surface, uploads it as one texture and draws one
  full-screen triangle with `wgpu`. It retries the other backend if one fails
  and falls back to the clear colour if a frame cannot be built or uploaded.
- The scene is rebuilt only on resize or when the cluster changes; telemetry
  never touches the static layer (`animated_telemetry_never_touches_the_static_layer`).

Two constraints were discovered and are part of this decision:

1. **One wgpu instance with both Vulkan and GLES crashes this host's AMD driver**
   (`0xc0000005`). GPU parity therefore runs Vulkan and GLES in **separate
   processes**, each asserting byte-identical readback against the CPU pixmap.
2. **The full-screen triangle must not index a local array with
   `@builtin(vertex_index)`.** The emulator's GLES stack (gfxstream +
   SwiftShader) miscompiled that into a degenerate triangle and produced a black
   frame. Vertices and UVs are derived arithmetically with `select`. Do not
   “simplify” it back into a lookup table.

## Consequences

- Goldens are meaningful: the same code produces the same bytes on every host.
- The Android frame is exactly the measured desktop frame after one resize, so
  a screen capture and the artifact can be compared directly.
- Per frame the app pays a full-frame RGBA upload (2400×1080 ≈ 10 MB) plus one
  draw call. That is the performance budget T20 has to measure; no fps claim is
  made before it does.
- GPU code stays tiny and reviewable; there is no GPU tessellation, no shader
  scene, no driver-dependent geometry.
- The off-screen readback probe was removed: the GLES driver logs
  `wgpu_hal::gles::adapter: Fake map` and returned zeros even for a cleared red
  target, so it proved nothing.

## Alternatives considered

- **Draw the scene with GPU primitives.** Rejected: path tessellation and
  blending differ across drivers, which breaks deterministic goldens and makes
  SSIM measurements non-reproducible.
- **Present through the platform (Canvas/Surface) from Rust.** Rejected: it
  reintroduces a JVM/NDK surface path and platform-dependent rasterisation.
- **Render directly at surface size.** Rejected: the fidelity artifact and the
  Android frame would stop being the same frame; T05 requires one whole-frame
  fit, not per-surface layout.
