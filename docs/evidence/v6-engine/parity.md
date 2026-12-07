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

- [ ] **A1**: Flag off = no-op. `mc_calls_total == 0` on 400 Hz path.
- [ ] **A2**: Shadow runs same frame. `stats.compared == stats.frames − stats.warmup_skipped − stats.skipped` (±1 at toggle).
- [ ] **A3**: Parity evidence. 60-min ride: `mismatch_frames == 0`, `transport_mismatch_frames == 0`, all parity slots max_ratio ≤ 1.0.
- [ ] **A4**: Budget. `step_us_max < 200 µs`, p99 < 200 µs on reference arm64 device.
- [ ] **A5**: 400 Hz path untouched. No `mc_*` calls in `nativeIngestImu400Hz`.
- [ ] **A6**: G-lane data integrity. 32-slot contract test green; odometer persists within 0.1 km.
- [ ] **A7**: Rollback. Toggle off mid-ride → C++ values next frame, no restart/data loss.
- [ ] **A8**: Build & package. Clean checkout → `scripts/build-rust-android.ps1` → `gradle assembleDebug` → APK with `libmotocross_ffi.so`.
- [ ] **A9**: Docs. README and `RUST_MIGRATION.md` corrected; `SHADOW_MODE_QA.md` records device results.

## Test Results (Desktop)

```
cargo test --workspace --release
# 104 core + 8 cluster + 11 integration + 15 FFI = 138 passed
```

## Device Test Results (TBD)

| Test | Result | Notes |
|------|--------|-------|
| A1: flag off no-op | TBD | |
| A2: same frame | TBD | |
| A3: 60-min parity | TBD | CSV attached |
| A4: budget | TBD | Admin → SHADOW stats |
| A5: 400 Hz clean | TBD | systrace |
| A6: G-lane integrity | TBD | 10-min ride |
| A7: rollback | TBD | toggle off mid-ride |
| A8: build & package | TBD | clean checkout |
| A9: docs | ✅ | this commit |

## Evidence Files

- `shadow-export-<timestamp>.csv` — full ring + histogram + stats
- `parity-screenshot-<timestamp>.png` — Admin → SHADOW panel