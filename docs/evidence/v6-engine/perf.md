# v6.0 Engine Performance Evidence

**Machine**: (to be filled during device measurement)
**Date**: (to be filled)
**Build**: `gradle assembleRelease` (Rust primary, C++ watchdog fallback)

## Build Verification (Host) — Measured ✅

| Step | Command | Exit Code | Result |
|------|---------|-----------|--------|
| 1. compileReleaseKotlin | `gradle :app:compileReleaseKotlin` | 0 | ✅ SUCCESS |
| 2. assembleDebug (C++ fallback) | `gradle :app:assembleDebug` | 0 | ✅ SUCCESS |
| 3. testDebugUnitTest | `gradle :app:testDebugUnitTest` | 0 | ✅ 158 tests passed |
| 4. Rust tests | `cd rust && cargo test --workspace --release` | 0 | ✅ 138 tests passed |

**Commit SHAs**: `5ab0cc1` (feat), `5a25e31` (docs), `2b63e67` (test fix)

## Device Commands (Pending Measurement)

```powershell
# Build release APK with Rust engine
$env:JAVA_HOME="C:\Program Files\Java\jdk-17"
$env:ANDROID_HOME="C:\Users\hp\AppData\Local\Android\Sdk"
gradle assembleRelease

# Install on device
adb install -r app/build/outputs/apk/release/app-release.apk

# Enable shadow mode for parity comparison (Admin → SHADOW, 7-tap unlock)
# Ride for 5+ minutes covering: idle, acceleration, cruise, deceleration, gear shifts

# Export CSV from Admin → SHADOW → Copy CSV
# Paste into evidence/v6-engine/shadow-export-<timestamp>.csv
```

## Expected Metrics (from Admin → SHADOW stats) — PENDING DEVICE MEASUREMENT

| Metric | Target | Measured |
|--------|--------|----------|
| `last_step_us` (p50) | < 200 µs | **NOT MEASURED** |
| `max_step_us` (p99) | < 200 µs | **NOT MEASURED** |
| `mismatch_frames` | 0 | **NOT MEASURED** |
| `transport_mismatch_frames` | 0 | **NOT MEASURED** |
| `shadow_enabled` | 1 (comparison on) | **NOT MEASURED** |
| `rust_available` | 1 | **NOT MEASURED** |
| `cluster_valid` | 1 | **NOT MEASURED** |
| `mc_calls_total` | > 0 (proof of Rust calls) | **NOT MEASURED** |

## Parity Harness Results — PENDING DEVICE MEASUREMENT

After a 60-minute mixed ride (idle, pull, cruise, trail brake, closed throttle, control center open at 10 Hz):

- **Parity slots (ECU-owned)**: 4–17, 23–39 — all within declared tolerances **NOT MEASURED**
- **Transport slots (EKF-owned)**: 0–3, 18–22, 40–45 — bit-identical **NOT MEASURED**
- **Exact slots**: gear, neutral, clutch, transmission state, shift-light state, all boolean/lamp — exact match **NOT MEASURED**
- **Histogram**: all 46 slots show max_ratio ≤ 1.0 **NOT MEASURED**

## Rollback Verification — PENDING DEVICE MEASUREMENT

```powershell
# Force C++ path in release
gradle assembleRelease -Pmotocross.rustEngine=false
adb install -r app/build/outputs/apk/release/app-release.apk
# Verify: shadow stats show rust_available=0, cluster_valid=0, C++ telemetry only
```

## Top Bottleneck (if any)

TBD after measurement. If `max_step_us` > 200 µs, profile with `perf` or Android Studio profiler.

## Evidence Files — PENDING DEVICE MEASUREMENT

- `shadow-export-<timestamp>.csv` — raw shadow mode CSV export
- `perf-screenshot-<timestamp>.png` — Admin → SHADOW panel screenshot
- `device-info.txt` — `adb shell getprop ro.product.model`, `ro.build.version.sdk`, `ro.hardware`