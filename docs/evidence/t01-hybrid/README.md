# T01.2 evidence — hybrid first frame (Compose SurfaceView + Rust wgpu)

Ticket: **T01.2 — ilk GPU karesi**
Date: 2026-12-15
Branch: `v7-hybrid`, worktree `C:\Users\hp\MotoCross-v7`
Base: `v6.0.1` (`ed8a3ec`), renderer landing `a231a26`

## What was built

- `rust/motocross-jni` (cdylib `libmotocross_jni.so`): JNI bridge.
  `nativeSurfaceCreated` acquires two `ANativeWindow` references and spawns
  a worker thread that builds the wgpu device (GL first, Vulkan fallback),
  rasterises the static BMW RACE bar frame once, fits it to the surface and
  presents. `nativeSurfaceChanged`/`Destroyed` are message sends; the UI
  thread never waits on raster/device work.
- Kotlin `bridge/RustBridge.kt` + `bridge/GaugeSurfaceView.kt`; MainActivity
  hosts the view as a 320x180dp inset preview (full-screen SÜRÜŞ mode is M3).

## Gate results (honest)

| Gate | Result |
| --- | --- |
| Emulator opens, zero crash | **PASS** — pid alive across HOME/relaunch cycle (`logcat.txt`) |
| First frame presented | **PASS** — BMW RACE bar pixels on screen (`inset-crop.png`) |
| First frame < 1.5 s | **FAIL on this emulator** — see timings; re-gate at M1 on device |
| No `INTERNET` permission | **PASS** — aapt2 badging: 0 INTERNET lines, 3 ABI native-code |

### First-frame timings (worker-internal, SwiftShader x86_64 emulator)

| Run | Text engine | Raster pass | adapter+fit+present | Total |
| --- | --- | --- | --- | --- |
| debug profile, UI-thread (superseded) | — | 2.80 s | — | 4.02 s |
| release, worker | 3.7 ms | 5.04–8.71 s | ~0.8 s | 6.13–9.42 s |
| release, final binary (cold) | 2.5 ms | 4.77 s | ~0.9 s | 5.73 s |
| release, final binary (HOME relaunch) | 3.5 ms | 6.35 s | ~1.5 s | 7.93 s |

Root cause: the one-time CPU raster of the full 2236x1170 reference frame
(634 primitives incl. per-glyph shaping) on the emulated CPU. Text engine
init (2–4 ms) and adapter creation (~0.1 s) are negligible. M1 fixes:
surface-resolution raster (no reference-frame resize), glyph/shape cache,
device measurement. The 120 Hz claim is **not** made here.

Pixel proof (`first-frame.png`, 2400x1080): inset region has 23,610
near-white pixels and 4,286 red-zone pixels (RACE bar tick band + redline
zone at idle fixture); control region (top-right) has 0 of either.

## Commands and exits

| Command | Exit |
| --- | --- |
| `cargo test --workspace` (host, after renderer landing) | 0 |
| `cargo clippy --workspace --all-targets -- -D warnings` | 0 |
| `cargo ndk -t x86_64 clippy -p motocross-jni -- -D warnings` | 0 |
| `cargo ndk -t x86_64,arm64-v8a,armeabi-v7a build --release -p motocross-ffi -p motocross-jni` | 0 |
| `.\gradlew.bat assembleDebug` (JDK 17) | 0 — `app-debug.apk` 46.8 MB, versionCode 70000 / 7.0.0 |
| `adb install -r` + `am start` + HOME/relaunch cycle | pid stable, no FATAL |

Note: the debug APK carries release-profile Rust libraries (timing proof);
release-variant packaging is an M7 concern. `libmotocross_jni.so` is stripped
with `llvm-strip` before packaging (261 MB debug → ~10 MB).
