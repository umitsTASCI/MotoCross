<div align="center">

<img src="docs/motocross-banner.svg" alt="MotoCross v7.0.0 — Hybrid Motorcycle TFT Cockpit" width="100%" />

# MotoCross v7.0.0

**100% Offline, OEM-Grade Hybrid Motorcycle TFT Cockpit — Rust 400 Hz Physics/DSP/wgpu Engine + Jetpack Compose HMI**

**English** · [Türkçe (README.tr.md)](README.tr.md)

[![Version](https://img.shields.io/badge/VERSION-v7.0.0%20(%2370000)-FFB020?style=flat-square&labelColor=0D1117)](https://github.com/umitsTASCI/MotoCross/releases/tag/v7.0.0)
[![Backend](https://img.shields.io/badge/BACKEND-RUST%20(NO--UNSAFE%20CORE)-F74C00?style=flat-square&labelColor=0D1117)](#hybrid-architecture)
[![Frontend](https://img.shields.io/badge/FRONTEND-KOTLIN%20%2F%20COMPOSE-7F52FF?style=flat-square&labelColor=0D1117)](#workspace--repository-map)
[![Renderer](https://img.shields.io/badge/RENDERER-WGPU%20(120%20Hz%20TARGET)-00D4FF?style=flat-square&labelColor=0D1117)](#why-motocross-v7)
[![Privacy](https://img.shields.io/badge/PRIVACY-0%20INTERNET%20PERMISSIONS-16E07B?style=flat-square&labelColor=0D1117)](SECURITY.md)
[![API](https://img.shields.io/badge/ABI-C--ABI%20v5%20%E2%80%A2%2038%20JNI-E6EDF3?style=flat-square&labelColor=0D1117)](docs/ffi-frontend-requests.md)
[![Tests](https://img.shields.io/badge/TESTS-711%20PASSING%20(453%20RUST%20%2B%20258%20KOTLIN)-16E07B?style=flat-square&labelColor=0D1117)](#build--verification-from-source)
[![License](https://img.shields.io/badge/LICENSE-PROPRIETARY%20CORE%20%C2%B7%20MIT%2FAPACHE--2.0%20TOOLING-8B949E?style=flat-square&labelColor=0D1117)](#license--author)

</div>

---

## Showcase

Real Android captures from the v7 cockpit (`docs/media/`):

<table>
  <tr>
    <td width="50%">
      <img src="docs/media/01-ignition.png" alt="Interactive Ignition and Starter Sequence" width="100%" />
      <br /><sub><strong>1. Interactive Ignition &amp; Starter</strong> — Triple-clamp key cylinder (<code>LOCK → OFF → IGN → START</code>), 6-lamp prove-out, fuel-pump prime, haptic pulse &amp; background <code>wgpu</code> warm-up.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/02-ride-ducati-v4.png" alt="Ride Cockpit — Ducati Panigale V4 Layout" width="100%" />
      <br /><sub><strong>2. Live Ride Cockpit</strong> — High-contrast OEM cluster layout, top RPM strip + shift light, tabular telemetry, compact lean/G-G strip, collapsible left rail.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/media/03-ride-yamaha-r1.png" alt="Ride Cockpit — Yamaha YZF-R1 YRC Layout" width="100%" />
      <br /><sub><strong>3. Multi-Manufacturer OEM Library</strong> — Yamaha R1 YRC telemetry bar with PWR/TCS/SCS/LIF/QSS/EBM/BC indicators and brake/accel telemetry bars.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/04-ride-daylight-ktm.png" alt="Daylight TFT Palette — KTM 1290 Super Adventure" width="100%" />
      <br /><sub><strong>4. High-Glare Daylight TFT Palette</strong> — Crisp high-contrast daylight framing alongside OLED Night, Night Vision, and Colorblind-safe palettes.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/media/05-motor-simulation.png" alt="MOTOR Simulation Test Bench" width="100%" />
      <br /><sub><strong>5. 400 Hz Simulation Bench (MOTOR)</strong> — Spring-return throttle/brake levers, 64 dp quick-shifter rocker, lean/wheelie/stoppie, 6 deterministic macros, 48 kHz procedural sound.</sub>
    </td>
    <td width="50%">
      <img src="docs/media/06-motor-dyno.png" alt="Virtual Road Dyno and Lap Delta" width="100%" />
      <br /><sub><strong>6. Virtual Road Dyno &amp; Sector Delta</strong> — Interactive HP/Nm scrub curve, grade-corrected 0–100 / 100–200 / 0–400 m chronometers, offline GPS 3-sector lap timer.</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="docs/media/07-garage-fleet.png" alt="Multi-Bike Garage and Maintenance Tracker" width="100%" />
      <br /><sub><strong>7. Multi-Bike Garage &amp; Maintenance</strong> — One-tap active bike swap (gearing, tire, firing order, gauge, maintenance intervals, fuel/DTE, GPX/CSV/JSON archive replay).</sub>
    </td>
    <td width="50%">
      <img src="docs/media/08-system-diagnostics.png" alt="System Diagnostics and Offline Proof" width="100%" />
      <br /><sub><strong>8. Diagnostics &amp; Zero-Network Proof</strong> — Live sensor matrix, Rust JNI status, crash-safe permission state, SAF <code>.mcbackup</code>, verified <code>INTERNET = 0</code>.</sub>
    </td>
  </tr>
</table>

---

## Why MotoCross v7?

- **Zero-Network Privacy (`INTERNET = 0`):** `AndroidManifest.xml` contains zero `INTERNET` or network permissions, enforced by `aapt2 dump permissions` on every APK build and unit tests (`SecurityAuditTest`). GPX routes, custom gauges, and backups move strictly through Android Storage Access Framework (SAF).
- **Interactive Ignition & 48 kHz Procedural Engine Audio (`motocross-audio`):** Zero pre-recorded MP3 loops. Rust synthesizes mono 48 kHz float PCM key clicks, fuel-pump primes, starter cranking, ignition bark, quick-shift cuts, and continuous multi-cylinder engine acoustics across 8 firing configurations (`Single`, `Parallel Twin 180°/270°/360°`, `V-Twin`, `Inline-3`, `Inline-4`, `V4`) streamed over a low-latency Android `AudioTrack` pull thread synchronized to the active bike profile.
- **400 Hz Deterministic Physics Core & Simulator (`motocross-core` + `motocross-sim`):** 15-state strapdown EKF, mechanical gearing/tire What-If solver, 6 deterministic driving scenarios (`IdleWarmup`, `WotZeroToHundred`, `MountainTwisties`, `CityTurnByTurn`, `FaultMatrix`, `CrashAndIcePreview`), seekable `0.5x–4x` ride replay (`ReplayPlayer`), and a byte-pinned 400 Hz golden replay test (600 CSV rows, 42,819 bytes, `0` diff).
- **5-Mode Glove-Friendly TFT HMI:** Industrial chamfered/hairline UI with `>= 56 dp` touch targets (`>= 64 dp` critical riding controls), tabular numerals (`tnum`), 7 palettes (Night, OLED Black, Daylight LCD, Night Vision, and 3 Colorblind-safe schemes), 10 runtime languages including full Arabic RTL, physical volume/BT handlebar key bindings, cold-engine virtual redline, offline GPX blind-corner radar, and an automated crash-countdown Emergency ICE Card.
- **OEM Catalog & Custom Studio Pro:** Unified catalog of **403 entries** (**307 OEM clusters across 32 brands + 96 custom presets**), A/B Fidelity Inspector (`SSIM` / `ΔE76`), and a 3-panel Per-Pixel Designer with 19 layer types, `800%` zoom/pan, `200`-step undo/redo, conditional rules, photo tracing, and `.mcgauge` import/export.
- **Honest OEM Fidelity Discipline (`ADR-0001`):** Measured visual parity is tracked in [`PARITY.md`](PARITY.md) and [`docs/adr/ADR-0001-fidelity-gate-reinterpretation.md`](docs/adr/ADR-0001-fidelity-gate-reinterpretation.md). Today `A`-tier verified count is **0**; the bespoke BMW S 1000 RR K67 `race_bar` builder stands at the `ÖLÇÜLDÜ` baseline (`SSIM 0.7232`, `ΔE76 mean 8.46` against the flat OEM graphic), and `family_tft_bar` renders all 50 `tft_bar` models deterministically (`NOT MEASURED` until frame-grade quad references are added).

---

## Hybrid Architecture

```mermaid
flowchart LR
  subgraph Android["Android Frontend (Kotlin & Jetpack Compose)"]
    HMI["5-Mode TFT Cockpit\n(SURUS · GARAJ · MOTOR · STUDYO · SISTEM)"]
    AUDIO_OUT["AudioTrack Pull Thread\n(48 kHz Mono Float PCM)"]
    PLATFORM["Platform Services\n(IMU/GPS · Haptics · SAF · Handlebar Keys)"]
  end

  subgraph Bridge["FFI / JNI Seam (MC_API_VERSION = 5)"]
    JNI["motocross-jni (cdylib)\n38 Exported JNI Entry Points"]
    FFI["motocross-ffi (C ABI + motocross.h)\n46-Slot Telemetry · 32-Slot Cluster · 15/18/6 Sim"]
  end

  subgraph Rust["Rust Workspace"]
    CORE["motocross-core\n(forbid unsafe · 400 Hz EKF · GPX · Drivetrain)"]
    SIM["motocross-sim\n(forbid unsafe · 400 Hz Physics · Macros · Replay)"]
    AUDIO["motocross-audio\n(forbid unsafe · Procedural DSP Mixer)"]
    RENDER["motocross-render & motocross-gauges\n(tiny-skia + Cosmic Text + wgpu Presenter)"]
    FID["motocross-fidelity\n(SSIM & Delta E76 Harness)"]
  end

  HMI -->|"SurfaceView ANativeWindow"| JNI
  HMI -->|"Controls, Macros, Replay, Diagnostics"| JNI
  AUDIO_OUT -->|"256-sample PCM Pull"| JNI
  PLATFORM -->|"Sensors, What-If, Profile Swap"| JNI
  JNI --> FFI
  FFI --> CORE
  FFI --> SIM
  FFI --> AUDIO
  JNI --> RENDER
  FID -.->|"Offline Gate Evidence"| RENDER
```

---

## Workspace & Repository Map

### Rust Crates (`rust/`)

| Crate | Responsibility | Safety Invariant |
|---|---|---|
| `motocross-core` | 400 Hz EKF telemetry, `BikeConfig`, What-If drivetrain, cluster thermal/fuel/odometer/telltales, GPX ENU & corner curvature | `#![forbid(unsafe_code)]` |
| `motocross-audio` | Lock-free ring command mixer & procedural 48 kHz engine/cockpit DSP across 8 firing layouts | `#![forbid(unsafe_code)]` |
| `motocross-sim` | Deterministic 400 Hz simulator (`Controls`, `Surface`), 6 `MacroRunner` scenarios, `0.5x–4x` seekable `ReplayPlayer` | `#![forbid(unsafe_code)]` |
| `motocross-render` | Deterministic CPU `DrawList` rasteriser (`tiny-skia` + `cosmic-text`), Lanczos-3 resampler & `wgpu` surface presenter | `#![forbid(unsafe_code)]` |
| `motocross-gauges` | Typed 403-entry gauge catalog (`307 OEM + 96 custom`), BMW K67 (`race_bar`, `race_pro_1`) & parameterized `family_tft_bar` | `#![forbid(unsafe_code)]` |
| `motocross-fidelity` | Frame comparison harness computing SSIM & CIE ΔE76 metrics against measured references | — |
| `motocross-data` | Embedded v6->v7 schema migration helpers & catalog seed data | — |
| `motocross-ffi` | Frozen/additive C ABI v5 (`mc_engine_*`, `mc_audio_*`, `mc_sim_*`) + static assertions in `include/motocross.h` | `#![deny(unsafe_op_in_unsafe_fn)]` |
| `motocross-jni` | Android `cdylib` (`libmotocross_jni.so`) exporting 38 JNI entry points + `wgpu` worker thread (`ANativeWindow`) | `#![deny(unsafe_op_in_unsafe_fn)]` + `#![deny(clippy::undocumented_unsafe_blocks)]` |

### Android Packages (`app/src/main/java/com/oemcluster/pro/`)

| Package | Responsibility |
|---|---|
| `cockpit/` | TFT token system (`CockpitTokens`, 7 themes), `IgnitionScreen`, `CockpitShell`, `RideScreen`, `MotorScreen` (4 tabs), `GarageScreen`, `CustomGaugeStudioWorkspace`, `SystemScreen` |
| `bridge/` | `RustBridge` (`wgpu`, health, sweep), `RustAudioBridge` (48 kHz `AudioTrack`), `RustSimBridge` (`15/18/6` slots), `RustDiagnosticsBridge`, `MotoCrossBridge` |
| `platform/` | `TftHaptics`, `HardwareKeyController`, `SafDocumentBridge`, `GpxRouteLoader`, `ThermalAndDisplayController`, `PermissionCoordinator` |
| `runtime/` & `sensors/` | `SimulationController`, 400 Hz sensor bridge, 10 Hz GNSS Doppler speed monitor |
| `i18n/` | Instant runtime localization across 10 languages (`TR`, `EN`, `AR-RTL`, `DE`, `IT`, `ES`, `FR`, `JA`, `PT`, `RU`) |

---

## Build & Verification from Source

### Prerequisites

- **JDK 17** (`JAVA_HOME`)
- **Android SDK 35** (`build-tools;35.0.0`) & **Android NDK `27.0.12077973`** (`ANDROID_NDK_HOME`)
- **Rust toolchain (`1.100.1` MSVC on Windows)** + `cargo-ndk 4.1.2` + Android targets:
  ```powershell
  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
  ```

### 1. Rust Workspace Tests, Clippy & Golden Replay

```powershell
Set-Location rust
cargo +msvc test --workspace
cargo +msvc clippy --workspace --all-targets -- -D warnings
cargo +msvc test -p motocross-core --test golden_replay
```

### 2. Android Native Libraries (`.so` for `arm64-v8a`, `armeabi-v7a`, `x86_64`)

```powershell
# 1) Build motocross-ffi + C++ header static_assert check + NDK link probe (cleans target/android-jniLibs first)
powershell -ExecutionPolicy Bypass -File scripts/build-rust-android.ps1

# 2) Build motocross-jni into the same target/android-jniLibs folder
$env:RUSTFLAGS = "-C link-arg=-Wl,-soname,libmotocross_jni.so"
Set-Location rust
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 --platform 26 -o target\android-jniLibs build --release -p motocross-jni
Remove-Item Env:RUSTFLAGS -ErrorAction SilentlyContinue
```

### 3. Android APK Build, Kotlin Unit Tests & Zero-Internet Verification

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_NDK_HOME = "$env:ANDROID_HOME\ndk\27.0.12077973"

.\gradlew.bat assembleDebug testDebugUnitTest --console=plain
& "$env:ANDROID_HOME\build-tools\35.0.0\aapt2.exe" dump permissions app\build\outputs\apk\debug\app-debug.apk
```

Expected permission output includes **zero `INTERNET` lines**.

---

## Roadmap & Current Status

- [x] **400 Hz Deterministic Core & Replay:** EKF telemetry, 32-slot cluster packet, What-If drivetrain solver, 6 driving macros, seekable replay (`MC_API_VERSION = 5`), 0-diff golden replay gate.
- [x] **48 kHz Procedural Cockpit & Exhaust Audio:** Lock-free Rust mixer wired end-to-end via `RustAudioBridge` and Android `AudioTrack` across 8 engine firing layouts.
- [x] **5-Mode TFT Cockpit & Custom Studio Pro:** Interactive ignition, Turn-by-Turn + GPX blind-corner radar, 4-tab `MOTOR` workbench, multi-bike `GARAJ`, 19-layer `800%` zoom designer, 2-tier `SİSTEM`, Arabic RTL, hardware keys.
- [x] **Full JNI Integration (`libmotocross_jni.so`):** 38 exported JNI entry points + dynamic `wgpu` surface skin/telemetry push packaged across 3 Android ABIs.
- [ ] **Live Device Telemetry Road QA:** Extended on-phone rides verifying 48 kHz acoustic FFT migration to Rust, sustained `wgpu` thermal FPS pacing, and real-road GPS lap/sector accuracy.
- [ ] **Remaining OEM Reference Parity (`ADR-0001`):** Acquiring homography-rectified frame references for pilot clusters to unlock `A`-tier SSIM/ΔE76 verification.

---

## License & Author

- **Licensing:** Core simulation, vehicle physics, procedural audio, and FFI crates (`motocross-core`, `motocross-sim`, `motocross-audio`, `motocross-ffi`) are **Proprietary**. Workspace rendering, catalog, fidelity, data, and JNI crates (`motocross-render`, `motocross-gauges`, `motocross-fidelity`, `motocross-data`, `motocross-jni`) are dual-licensed under **MIT OR Apache-2.0**. Bundled fonts carry their individual OFL/open licenses in [`rust/motocross-render/assets/fonts/LICENSES.md`](rust/motocross-render/assets/fonts/LICENSES.md).
- **Author:** Ümit Samet Taşçı (**`ustlabs`**) — [`github.com/umitsTASCI`](https://github.com/umitsTASCI)
