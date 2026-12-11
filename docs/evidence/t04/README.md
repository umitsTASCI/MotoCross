# T04 - Renderer core (`motocross-render`) - Evidence

**Status:** software gates DELIVERED. The emulator/device frame-rate line is
**not yet measured**; the numbers below are desktop CPU measurements and are
labelled as such.
**Date:** 2026-12-11
**Scope:** `rust/motocross-render/**`, the OFL fonts under
`rust/motocross-render/assets/fonts/**`, and the four T04 test binaries.

The crate is a deterministic CPU rasteriser (`tiny-skia`) with `cosmic-text` /
`swash` shaping and `lyon` arc paths, presented through a thin `wgpu` backend
(`Rgba8Unorm` upload, fullscreen triangle, nearest sampling). The library is
`#![forbid(unsafe_code)]`.

## Evidence files

| File | Content |
| --- | --- |
| `cargo_test.txt` | `cargo test -p motocross-render -- --nocapture`; 42 passed, GPU test skipped by default, exit `0` |
| `cargo_clippy.txt` | `cargo clippy -p motocross-render --all-targets -- -D warnings`, exit `0` |
| `fmt.txt` | `cargo fmt --all -- --check`, exit `0` |
| `golden_run.txt` | `render_golden -- --out target\golden`; 32 PNGs, exit `0` |
| `bench_720.txt` | 600 frames at 1280x720, desktop CPU |
| `bench_1080.txt` | 600 frames at 2400x1080, desktop CPU |
| `gpu_vulkan_test.txt` | Opt-in Vulkan parity test, 1 passed, exit `0` |
| `gpu_vulkan.txt` / `gpu_gl.txt` | Per-backend parity binaries; both byte-identical, exit `0` |

## 1. Golden set

`tests/golden/` contains 32 committed PNGs: 16 cases at 1x (256x256) and 2x
(512x512). The 16 cases cover every primitive kind plus the catalog demo scene:

`rect`, `rounded_rect`, `circle`, `ring`, `line`, `arc`, `polygon`,
`linear_gradient`, `radial_gradient`, `glow`, `drop_shadow`, `inner_shadow`,
`text_latin`, `text_arabic`, `clip`, `demo_scene`.

`render_golden` regenerates the set; the regenerated manifest is byte-identical
to the committed one.

```text
committed manifest SHA-256:
b838badaf11d8b22b2563c1dfd24a9c89da1bd5c8d3e7593df62b343fc2cf1ac
files: 32
case count: 16 (1x + 2x)
```

`tests/golden.rs` re-renders each case with a fresh `TextEngine`, checks the
committed file SHA-256 and the decoded pixels. Drift tolerance is **1 LSB** per
channel; the current run reports `max_diff=0` for all 32 files. A 2x golden is
produced by `DrawList::scaled(2.0)` before rasterisation, so strokes, radii,
font sizes and clip polygons scale together.

## 2. Determinism

`tests/determinism.rs` passes three tests:

- `demo_scene_repeats_byte_identically`: the same `DrawList` rendered five times
  with a fresh text engine each time is byte-equal.
- `spec_hash_is_stable_across_scene_builds`: two independent builds of the demo
  scene have the same 32-byte spec hash.
- `scaled_golden_repeats_byte_identically`: the 2x Latin text case is byte-equal
  across engines.

## 3. Allocation

`tests/alloc.rs` installs a thread-local counting allocator. The static layer,
needle sprite and compositor are built first, two frames are warmed up, then ten
compositor frames are rendered with counting enabled:

```text
ten_compositor_frames_allocate_nothing ... ok
allocations = 0
frames = 12
```

Only the render thread is counted, so parallel test threads cannot pollute the
result.

## 4. Static layer and 600 frames

`tests/static_cache.rs` builds a 320x240 layer, renders 600 frames with a moving
needle, and asserts:

- `frames == 600`,
- `static_hash` and the static pixmap bytes are unchanged,
- the frame corner outside the needle sweep equals the static layer,
- the first and last frames differ (the needle moved).

The compositor restores only the tight rectangle touched by the **previous**
needle before drawing the next one. It does not rebuild or memcpy the full
static layer after construction. `max_bounds()` is the conservative square for
any angle; `last_bounds()` is the actual restore region.

## 5. Performance (desktop CPU, not a device claim)

Both runs use 1,000 primitives + 80 shaped texts and 600 measured frames after
30 warm-up frames. The bench is a desktop CPU compositor measurement; it does
not include Android, SwiftShader, surface presentation or vsync.

| Canvas | p50 | p99 | mean | Static SHA-256 |
| --- | ---: | ---: | ---: | --- |
| 1280x720 | 0.390 ms | 0.715 ms | 0.378 ms | `1134358b…e36c0` |
| 2400x1080 | 0.950 ms | 1.853 ms | 0.931 ms | `4d56990a…dd44` |

The 2400x1080 run uses a 653x653 conservative sweep square
(`max_dirty_bytes=1,705,636`), but the final frame only restores
`356x59` (`last_dirty_bytes=84,016`). The earlier full-frame memcpy version of
the same benchmark measured p50 26.313 ms / p99 33.486 ms; the tight-bounds
restore and fixed-point needle blit are the difference.

**Not claimed:** 60 fps on an Android emulator and p99 < 8.3 ms on a physical
device. No emulator or device was booted for this ticket, so acceptance line 3
stays open until that measurement exists. The desktop numbers show the
compositor itself is not the bottleneck.

## 6. GPU parity

`render_offscreen` uploads the CPU pixmap to an `Rgba8Unorm` texture and draws a
fullscreen triangle with nearest sampling, then reads the target back. The
480x320 demo scene gives:

| Backend | CPU SHA-256 | GPU SHA-256 | max abs diff | differing bytes | Exit |
| --- | --- | --- | ---: | ---: | ---: |
| Vulkan | `54b33664…f7adb4` | `54b33664…f7adb4` | 0 | 0 | 0 |
| GL (desktop 4.6) | `54b33664…f7adb4` | `54b33664…f7adb4` | 0 | 0 | 0 |

The opt-in Vulkan integration test passes with `MOTOCROSS_GPU_TESTS=1`
(`1 passed`, 1.45 s). The default suite skips GPU creation and prints
`skipped: set MOTOCROSS_GPU_TESTS=1 ...`; it never creates an instance.

On this Windows host, creating **one** wgpu instance with
`Backends::VULKAN | Backends::GL` crashes inside AMD driver enumeration
(`0xc0000005`, STATUS_ACCESS_VIOLATION). Vulkan alone and GL alone both work,
so parity is measured in two separate processes. This is a host driver quirk,
not a renderer difference: both backends read back the same bytes. The GL
result is desktop OpenGL 4.6 compatibility, not Android GLES; the presenter
path is identical, but Android GLES remains part of the device gate.

## 7. Gates

- `cargo fmt --all -- --check`: exit `0` (default GNU toolchain; the MSVC
  toolchain has no `rustfmt` component on this host).
- `cargo clippy -p motocross-render --all-targets -- -D warnings`: exit `0`.
- `rg unsafe rust/motocross-render/src`: only `#![forbid(unsafe_code)]`.
- `cargo test -p motocross-render`: exit `0`; 42 tests pass, of which the GPU
  test is a deliberate skip in the default run.

## 8. Reproduction

```powershell
cd rust
cargo test -p motocross-render -- --nocapture
cargo run -p motocross-render --bin render_golden -- --out target\golden
cargo run -p motocross-render --bin bench_120 -- --frames 600
cargo run -p motocross-render --bin bench_120 -- --frames 600 --width 2400 --height 1080

# GPU parity: one backend per process
$env:MOTOCROSS_GPU_TESTS = "1"
cargo test -p motocross-render --test gpu_parity -- --nocapture
Remove-Item Env:MOTOCROSS_GPU_TESTS
cargo run -p motocross-render --bin gpu_parity -- vulkan
cargo run -p motocross-render --bin gpu_parity -- gl
```

## 9. Asset and font policy

The crate embeds OFL fonts only (`assets/fonts/LICENSES.md`): Barlow Condensed
Regular/SemiBold for Latin and tabular digits, Noto Sans Arabic for the RTL
test. No OEM font, screenshot or reference image is committed. The Arabic case
uses explicit shaping and is rendered right-to-left by `cosmic-text`.

## 10. Open items

1. Emulator/device 60 fps and p99 < 8.3 ms (acceptance line 3).
2. Android GLES parity on a device; desktop GL 4.6 parity is proven above.
3. Dynamic value text is not yet a per-frame compositor path; the compositor
   rotates the needle only. T05 renders its fixture telemetry into the scene
   and T12/T17 own live value updates.
