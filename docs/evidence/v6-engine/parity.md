# v6.0 Parity Report

**Target**: 0 divergence outside declared float tolerances
**Harness**: Shadow mode (Admin → SHADOW), same-frame comparison
**Reference**: C++ `VirtualEcuPhysicsEngine` vs Rust `Ecu::step` + `ClusterSystems::step`

## Tolerance Table (from SHADOW_MODE.md §3.2)

| Slots | Description | Tolerance |
|-------|-------------|-----------|
| 0–3, 18–22, 40–45 | Transport (EKF-owned) | bit-exact |
| 4, 6, 8, 9 | RPM family | ±1 rpm |
| 5 | normalizedRpmRatio | ±1e-4 |
| 7 | rpmDerivativePerSec | ±10 rpm/s |
| 10–16, 26, 30–32 | Enum/boolean | exact |
| 17, 27 | Animation/sweep progress | ±0.001 |
| 23 | effectiveTireRadiusMm | ±0.01 mm |
| 24 | slipRatioLambda | ±1e-9 (G1 contract) |
| 25 | nightModeFactor | ±1e-4 |
| 28, 29 | Wheel HP / torque | ±0.05 |
| 33–38 | Wheelie angle/duration/distance/records | ±0.01° / ±0.002 s / ±0.01 m |
| 39 | gearConfidence | ±1e-4 |

## Acceptance Criteria (SHADOW_MODE.md §7)

| Criterion | Status | Evidence |
|-----------|--------|----------|
| **A1**: Flag off = no-op. `mc_calls_total == 0` on 400 Hz path. | **NOT MEASURED** (device) | Requires device ride with flag off |
| **A2**: Shadow runs same frame. `stats.compared == stats.frames − stats.warmup_skipped − stats.skipped` (±1 at toggle). | **NOT MEASURED** (device) | Requires device ride with shadow enabled |
| **A3**: Parity evidence. 60-min ride: `mismatch_frames == 0`, `transport_mismatch_frames == 0`, all parity slots max_ratio ≤ 1.0. | **NOT MEASURED** (device) | Requires 60-min device ride |
| **A4**: Budget. `step_us_max < 200 µs`, p99 < 200 µs on reference arm64 device. | **NOT MEASURED** (device) | Requires Admin → SHADOW stats on device |
| **A5**: 400 Hz path untouched. No `mc_*` calls in `nativeIngestImu400Hz`. | **SOURCE-VERIFIED** ✅ | `TelemetryJniBridge.cpp` has no `mc_*` in `nativeIngestImu400Hz` |
| **A6**: G-lane data integrity. 32-slot contract test green; odometer persists within 0.1 km. | **PARTIAL** ✅/📱 | Rust tests pass (138); device ride pending |
| **A7**: Rollback. Toggle off mid-ride → C++ values next frame, no restart/data loss. | **NOT MEASURED** (device) | Requires device toggle test |
| **A8**: Build & package. Clean checkout → `scripts/build-rust-android.ps1` → `gradle assembleDebug` → APK with `libmotocross_ffi.so`. | **HOST-VERIFIED** ✅ | `gradle :app:assembleDebug` exit 0 |
| **A9**: Docs. README and `RUST_MIGRATION.md` corrected; `SHADOW_MODE_QA.md` records device results. | **PARTIAL** ✅/📱 | `RUST_MIGRATION.md` updated; `SHADOW_MODE_QA.md` pending device |

## Test Results (Desktop) — MEASURED ✅

```
cargo test --workspace --release
# 104 core + 8 cluster + 11 integration + 15 FFI = 138 passed

gradle :app:testDebugUnitTest
# 158 tests passed
```

## Device Test Results — PENDING DEVICE MEASUREMENT

| Test | Result | Notes |
|------|--------|-------|
| A1: flag off no-op | **NOT MEASURED** | Requires device ride with flag off |
| A2: same frame | **NOT MEASURED** | Requires device ride with shadow enabled |
| A3: 60-min parity | **NOT MEASURED** | Requires 60-min device ride, CSV export |
| A4: budget | **NOT MEASURED** | Requires Admin → SHADOW stats on device |
| A5: 400 Hz clean | **SOURCE-VERIFIED** ✅ | Code inspection confirms no `mc_*` in IMU path |
| A6: G-lane integrity | **NOT MEASURED** | Requires 10-min device ride |
| A7: rollback | **NOT MEASURED** | Requires device toggle test |
| A8: build & package | **HOST-VERIFIED** ✅ | `gradle :app:assembleDebug` exit 0 |
| A9: docs | **PARTIAL** ✅/📱 | `RUST_MIGRATION.md` done; QA doc pending device |

## Evidence Files — PENDING DEVICE MEASUREMENT

- `shadow-export-<timestamp>.csv` — full ring + histogram + stats
- `parity-screenshot-<timestamp>.png` — Admin → SHADOW panel