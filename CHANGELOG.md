# Changelog

All notable changes to **MotoCross (`com.oemcluster.pro`)** are documented in this file following [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [7.0.0] - 2026-12-18 (`versionCode = 70000`)

### Added
- **Hybrid Rust + Compose TFT Cockpit:** Five-mode glove-friendly cockpit (`SÜRÜŞ`, `GARAJ`, `MOTOR`, `STÜDYO`, `SİSTEM`) built with tabular typography (`Barlow Condensed` / `IBM Plex`), chamfered HUD containers, `>= 56 dp` touch targets, 7 palettes (including Daylight LCD, Night Vision, and Colorblind-safe), and 10 runtime languages including Arabic RTL (`LayoutDirection.Rtl`).
- **Interactive Ignition & 48 kHz Procedural Audio (`motocross-audio`):** Custom `IgnitionScreen` triple-clamp cylinder (`LOCK → OFF → IGN → START`) wired to a lock-free Rust 48 kHz float PCM synthesizer (`key click`, `fuel pump prime`, `starter crank`, `ignition bark`, `quick-shift cut`, and live 8-layout exhaust synthesis over Android `AudioTrack`).
- **400 Hz Simulation, Macros & Replay (`motocross-sim`, C-ABI v5):** Added 14 `mc_sim_*` C-ABI and JNI endpoints (`MC_API_VERSION = 5`) powering the `MOTOR` simulation workbench, 6 deterministic macros, `0.5x–4x` seekable `ReplayPlayer`, What-If gearing/tire table, Road Dyno curve, and guided calibration tabs.
- **Offline GPX Turn-by-Turn & Emergency ICE Card:** SAF GPX import with live route snap & blind-corner warnings, plus crash countdown overlay and full-brightness ICE card.
- **Custom Studio Pro & Multi-Bike Garage:** 403-entry catalog (`307 OEM + 96 custom`), A/B Fidelity Inspector, 19-layer `800%` zoom designer with 200-step undo/redo and `.mcgauge`/`.mcbackup` SAF portability.
- **Dynamic `wgpu` Surface JNI Hooks:** Exported 38 total JNI entry points in `libmotocross_jni.so` (`arm64-v8a`, `armeabi-v7a`, `x86_64`), including `nativeWarmUp`, `nativeIsReady`, `nativeSetGaugeSkin`, and `nativePushTelemetry`.

### Changed
- Upgraded Android R8/ProGuard rules to preserve `com.oemcluster.pro.bridge.**` and `EngineCalc`.
- Extended `.github/workflows/android-apk.yml` to compile `motocross-jni` alongside `motocross-ffi` with explicit ELF `SONAME`s.
- Sanitized local machine paths from contributor docs and test utilities.

### Security & Privacy
- Preserved zero `INTERNET` or network permissions (`aapt2 dump permissions` verified `INTERNET_COUNT=0`).
- Kept `#![forbid(unsafe_code)]` enforced on `motocross-core`, `motocross-sim`, `motocross-audio`, `motocross-render`, and `motocross-gauges`; `#![deny(unsafe_op_in_unsafe_fn)]` and `#![deny(clippy::undocumented_unsafe_blocks)]` enforced on `motocross-jni`.

### Verification
- `cargo +msvc test --workspace`: **453 passed, 0 failed**
- `cargo +msvc clippy --workspace --all-targets -- -D warnings`: **0 warnings/errors**
- `golden_replay`: **2 passed, 0 diff** (400 Hz SHA-256 `6349840315D9BDF262413A5224288E94A35CCCC21597AD6C98747022914A6882`)
- `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain`: **47 suites, 258 passed, 0 failed**

---

## [6.0.1] - 2026-12-08 (`versionCode = 60001`)

### Changed
- Switched release builds (`MOTOCROSS_RUST_ENGINE=1`) to run ECU telemetry and the 32-slot cluster bridge via Rust (`motocross-ffi`), keeping C++20 as the debug fallback.
- Documented 12 pilot clusters with source manifests and introduced explicit `ADR-0001` fidelity vocabulary (`VERIFIED_SPEC`, `ESTIMATED`, `REFERANS_YOK`, `DIVERGED`).

## [5.11.0] - 2026-12-07 (`versionCode = 51100`)

### Added
- Dual-engine Shadow Mode harness comparing C++20 and Rust 46-slot packs over 24,000 steps with 0 differing parity cells.
- Explicit `-Wl,-soname,libmotocross_ffi.so` linker enforcement across `arm64-v8a`, `armeabi-v7a`, and `x86_64`.

## [5.10.0] - 2026-12-05 (`versionCode = 51000`)

### Added
- Nine-language launch sequence localization and automated CI tag/version consistency checks.
