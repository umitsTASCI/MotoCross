# MotoCross v7.0.0 — Hybrid Rust + Compose TFT Cockpit

**100% offline hybrid motorcycle TFT cockpit (`versionCode = 70000`) uniting a 400 Hz Rust physics/DSP/wgpu engine with an OEM-grade Jetpack Compose HMI.**

---

## Highlights in `v7.0.0`

- **Interactive Ignition & 48 kHz Procedural Exhaust Audio (`motocross-audio`):** Custom triple-clamp key switch (`LOCK → OFF → IGN → START`), 6-lamp prove-out, haptic pulses, and lock-free Rust 48 kHz float PCM engine synthesis across 8 firing configurations (`Single`, `Parallel Twin 180°/270°/360°`, `V-Twin`, `I3`, `I4`, `V4`) via `RustAudioBridge` + Android `AudioTrack`.
- **400 Hz Simulation Workbench & Replay (`motocross-sim`, `MC_API_VERSION = 5`):** 14 `mc_sim_*` C-ABI & JNI endpoints driving live throttle/brake/lean controls, 6 deterministic macros, `0.5x–4x` seekable `ReplayPlayer`, What-If gearing/tire solver, Road Dyno curve, and calibration wizards.
- **5-Mode Glove-Friendly TFT HMI:** `SÜRÜŞ`, `GARAJ`, `MOTOR`, `STÜDYO`, `SİSTEM` with `>= 56 dp` touch targets, tabular numerals (`tnum`), 7 palettes (Daylight LCD, OLED Night, Night Vision, Colorblind-safe), Arabic RTL + 9 other languages, hardware handlebar keys, cold-engine virtual redline, offline SAF GPX Turn-by-Turn & blind-corner radar, and an Emergency ICE Card.
- **Custom Studio Pro & Multi-Bike Garage:** 403-entry catalog (`307 OEM + 96 custom`), A/B Fidelity Inspector, 19-layer `800%` zoom designer with 200-step undo and `.mcgauge`/`.mcbackup` portability.
- **Dynamic `wgpu` Surface JNI Bridge (`libmotocross_jni.so`):** 38 exported JNI entry points (`arm64-v8a`, `armeabi-v7a`, `x86_64`) including `nativeWarmUp`, `nativeIsReady`, `nativeSetGaugeSkin`, and `nativePushTelemetry`.

---

## Verification Summary (Real Machine & Build Gates)

| Gate | Result |
|---|---|
| `cargo +msvc test --workspace` | **453 passed, 0 failed** (`exit 0`) |
| `cargo +msvc clippy --workspace --all-targets -- -D warnings` | **0 warnings / 0 errors** (`exit 0`) |
| `cargo +msvc test -p motocross-core --test golden_replay` | **2 passed, 0 diff** (400 Hz, 42,819 B) |
| `.\gradlew.bat assembleDebug testDebugUnitTest --console=plain` | **47 suites, 258 passed, 0 failed** (`exit 0`) |
| `aapt2 dump permissions MotoCross-v7.0.0-debug.apk` | **`INTERNET_COUNT = 0`** (100% offline) |
| Native `.so` ABIs inside APK (`motocross_ffi` + `motocross_jni`) | `arm64-v8a`, `armeabi-v7a`, `x86_64` (6 `.so` files) |

---

## Package Note & Checksum Verification

- **Attached APK:** `MotoCross-v7.0.0-debug.apk` is built from the exact `v7.0.0` (`70000`) source tree with all 6 Rust `.so` libraries (`libmotocross_ffi.so` + `libmotocross_jni.so` across `arm64-v8a`, `armeabi-v7a`, `x86_64`). It is **debug-signed** (unsigned with a production release keystore because no production keystore was present on the local build machine) and intended for direct sideloading / live-device verification. CI workflows on `main` / `v*` produce production-signed release APKs when signing secrets are configured.
- Verify integrity after download using `SHA256SUMS.txt`:

```powershell
# Windows PowerShell
Get-FileHash .\MotoCross-v7.0.0-debug.apk -Algorithm SHA256
Get-Content .\SHA256SUMS.txt
```

```bash
# Linux / macOS
sha256sum -c SHA256SUMS.txt
```
