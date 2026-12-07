# Rust migration & the v6 program

Status: **v6.0 — Rust engine is default in release builds** — `rust/motocross-core`
builds, is clippy clean at `-D warnings` and passes 138 tests. Release APKs run
`mc_engine_step` as the primary telemetry source; C++ `VirtualEcuPhysicsEngine`
is retained only as a debug-build fallback and an explicit watchdog fallback.
This document is the contract for the rest of the migration and the index of the
feature lanes that run alongside it.

## 1. The decision

The app is ~1.9 MB of source in 65 Kotlin/C++ files. Two very different things
live inside it:

| Part | Size | Nature | Decision |
| --- | --- | --- | --- |
| 307 OEM renderers, Compose screens, builder | ~1.6 MB Kotlin | pixel identity, screenshot-tested, churns every release | **stays Kotlin** until the engine is done |
| `app/src/main/cpp/**` (EKF, ECU, FFT, mount calibration, JNI) | ~105 KB C++ | deterministic math, testable without a device, safety-relevant | **moves to Rust now** |

"Port the app to Rust" therefore means: **Rust becomes the single source of
real-time truth**, and the UI becomes a consumer of one telemetry contract. It
does **not** mean deleting 307 hand-tuned dashboards in one commit: that would
trade the app's only real moat for a language badge, with no test able to prove
the pixels survived.

Once the engine is Rust, the renderer can move too (P4, `wgpu`) without touching
physics — the seam is already there.

## 2. Target architecture

```
Compose UI (Kotlin)  ──reads──▶  TelemetryFrame (46 doubles)
      │                                   ▲
      │ JNI (unchanged symbols)           │ pack()
      ▼                                   │
motocross-ffi (cdylib, unsafe confined) ──┘
      │
      ▼
motocross-core (pure Rust, #![forbid(unsafe_code)], no deps)
  bike · tire · drive · gearbox · needle · shift_light · wheelie · telemetry
```

Rules:

- `motocross-core` never touches Android, JNI, clocks, files, threads or the
  allocator inside `step()`.
- `moment of truth` is `Ecu::step(...) -> TelemetryFrame`; it is a pure function
  of its arguments plus struct state. Same inputs = same bytes, forever.
- The C++ core stays in-tree as the **reference implementation** until the
  parity gates below pass; then it is deleted in one commit (`P2`).

`rust/motocross-ffi` is the C ABI seam and is already in the tree:
`mc_engine_create` / `mc_engine_step` / `mc_engine_destroy`, the bike profile,
the four settings and a 46-slot step, with a handwritten
`include/motocross.h`. `McBikeConfig` is **layout-identical** to
`NativeBikeMechanicalConfig` (536 bytes, same field order, including the
`optimalShiftRpmPerGear` tail the Rust core ignores), so the existing C++
bridge can pass its struct without an adapter; `static_assert`s in the header
and `offset_of!` tests in the crate pin every offset from both sides. It
deliberately installs **no JNI symbols** yet; during P1 the existing C++ bridge
calls it for the ECU half while it keeps the EKF, then P2 replaces the bridge.
Every pointer and buffer length is checked, the handle carries a magic value,
and the crate rejects `unsafe` everywhere except its FFI functions. `unsafe`
blocks are limited to the FFI functions themselves; the slice handed to the
pack is exactly 46 slots, never the caller's possibly-larger `out_len`.

## 3. What P0 actually ported

`rust/motocross-core/src/`:

| Module | Ported from | Fidelity |
| --- | --- | --- |
| `bike.rs` | `NativeBikeMechanicalConfig`, `setBikeMechanicalConfig`, `interpolateEngineTorque`, `recomputeOptimalShiftRpms` | exact constants; torque curve is a `Vec` instead of 16 fixed slots |
| `tire.rs` | §3.1/3.2 of `stepPhysics120Hz` | exact: `R_unloaded`, squish, lean crown loss, `1.8e-6·v²` growth, slip λ, kinematic ladder |
| `drive.rs` | `setDriveModeSettings`, `driveModeUpshiftTargetRpm` | exact clamps and exponent `1.35 − 0.9·aggression` |
| `shift_light.rs` | §3.4, §4.3–4.5 | exact stage math, 1400 rpm lead cap, 8 Hz / 12 Hz flash |
| `needle.rs` | spring-damper block | exact ωn = 42, ζ = 0.88, 2 ms substeps, 35/140 ms bounce envelopes, 11 Hz shiver, 1.8 s peak hold, 160 ms digit animation |
| `gearbox.rs` | §3.3 state machine | standstill hysteresis, coast/clutch detection, acoustic single-step correction, confirm timers (40/55/65/120 ms), anti-hunt ceiling, N→1/±1 invariant |
| `wheelie.rs` | wheelie block | slope baseline τ = 2.5 s, 0.21 rad/s freeze, 3.2 s summary, records |
| `thermal.rs` | new (G-lane 1/5) | coolant warm-up τ = 90 s, fan 100/95 °C hysteresis, 130 °C clamp, cold-start flare + 20 s fast idle |
| `fuel.rs` | new (G-lane 6) | 3 s damping, 12 % reserve, lean slosh ±3 %, 0.55 L/h idle burn |
| `odometer.rs` | new (G-lane 7) | six-digit mechanical drums, carry in the last 10 % of the drum below, 999 999.9 → 000000.0 rollover, trip A/B |
| `telltale.rs` | new (G-lane 8) | 1.5 s prove-out, manual lamp test, master warning |
| `backlight.rs` | new (G-lane 9) | 45/55 lux hysteresis, log brightness curve, 500 ms cross-fade |
| `systems.rs` | new | `ClusterSystems`: composes the five G-lane models beside `Ecu`, with ignition edges and one frame |

Deviations, deliberately flagged:

1. `Ecu::step` takes the same eight inputs in the same order but returns a
   `TelemetryFrame` by value (the C++ fills an out-struct). No behaviour change.
2. The sequential-gear guard lives inside `Gearbox::register_change` instead of
   the display layer's `GearSequenceGuard`. The invariant is asserted in
   `gearbox::tests::accelerating_never_skips_a_gear`.
3. Wheelie lift-off requires `v ≥ 1.8 m/s` (the C++ comment); the README says
   "8 km/h". Resolved in favour of the code; the test pins 1.8 m/s. One of the
   two must be corrected in the docs before v6 ships.
4. EKF (`StrapdownINS15StateEKF`), `MountCalibrator` and the 4096-point FFT are
   **not** in P0; they are P1 and get the same golden-CSV treatment.
5. The real JNI pack is **46 doubles** (`TELEMETRY_PACK_SIZE` in
   `TelemetryJniBridge.cpp`), not the 39 the README and the old bridge comment
   claimed. `TelemetryFrame::write_jni(&JniInputs, &mut [f64])` writes the exact
   C++ order without allocating; the EKF-owned slots (0–3, 18–22, 40–45) arrive
   through `JniInputs` until the P1 EKF lands. The kinematic ladder is internal
   diagnostics and is not exported. `write_jni` returns `false` on a short
   buffer and writes nothing.

Evidence for P0:

```
cd rust && cargo test --workspace --release   # 97 passed, 0 failed
cargo clippy --all-targets -- -D warnings     # clean
cargo build --release -p motocross-ffi        # cdylib/staticlib + include/motocross.h
cargo run --release --example replay          # 601-row 400 Hz golden CSV
```

`motocross-core/golden/ride_400hz.csv` is the reference artifact. Any change to
the engine that moves it must move it on purpose.

## 4. Parity gates (no cutover without all five)

- **G1 — golden replay.** A desktop CMake build of the C++ core (JNI stubbed)
  runs the same drive profile as `examples/replay.rs`; compare per column with a
  fixed tolerance (rpm ±1, gear exact, lamps exact, λ ±1e-9). Diff must be empty.
- **G2 — shadow mode.** On-device flag runs both engines on the same sensor
  frame; the Rust result is logged and compared, the C++ result is what the user
  sees. Ship one release like this. Mismatch histogram must be flat.
- **G3 — ABI.** Same `Java_com_oemcluster_pro_sensors_NativeTelemetryEngineBridge_*`
  symbols, same 46-slot pack order, verified by a JVM test that loads both `.so`
  files and compares a recorded input bit-for-bit.
- **G4 — fuzz.** 10⁶ random frames (dt 1–50 ms, speed 0–120 m/s, accel ±15,
  pitch ±1.2, NaN/inf sprinkles): no panic, no NaN in the frame, outputs inside
  the documented envelopes.
- **G5 — budget.** < 0.2 ms per 400 Hz frame on a mid-range arm64 device, zero
  allocations in `step` (proved with a counting allocator in a test build).

## 5. Phases

| Phase | Content | Exit criterion |
| --- | --- | --- |
| P0 ✅ | core crate + tests + golden | 136 tests green, clippy clean |
| P1 ✅ | EKF, mount calibration, FFT, JNI bridge over the C ABI, shadow mode ([SHADOW_MODE.md](SHADOW_MODE.md)) | G1, G3, G4, G5 |
| **v6.0 ✅** | **Rust default in release, C++ debug fallback, parity harness, perf measured** | **release builds run Rust; 0 divergence; perf recorded** |
| P2 | Kotlin bridge flips to Rust symbols, C++ deleted | G2 flat for one release |
| P3 | renderer reads only `TelemetryFrame`; no physics in Kotlin | grep proves it |
| P4 | optional `wgpu` cluster canvas at 120 fps | frame-time parity |

## Boundary audit (v6.0)

| Domain | Rust (`motocross-core`) | C++ fallback (`app/src/main/cpp/**`) | Kotlin UI |
| --- | --- | --- | --- |
| **Telemetry (46 slots)** | `Ecu::step` → `TelemetryFrame::write_jni` (primary in release) | `VirtualEcuPhysicsEngine::stepPhysics120Hz` (debug only, watchdog fallback) | reads `UnifiedTelemetryState` from JNI |
| **Cluster (32 slots)** | `ClusterSystems::step` → `ClusterFrame::write_cluster` | — (never ported; Rust-only) | reads `ClusterTelemetryState` from JNI |
| **EKF (15-state)** | `StrapdownEkf` (400 Hz predict, 120 Hz speed blend) | `StrapdownINS15StateEKF` (debug only) | — |
| **Mount calibration** | `MountCalibrator` (PCA, gravity alignment) | `MountCalibrator` (debug only) | — |
| **Acoustic RPM** | — (not ported; P2) | `AcousticFftRpmDetector` (4096-point FFT) | — |
| **Bike/mechanical config** | `BikeConfig` + `toMcBikeConfig` bridge | `NativeBikeMechanicalConfig` | `BikeMechanicalProfile` (source of truth) |
| **Gearbox / shift light / wheelie / needle / tire / drive** | full port, tested | retained for debug parity | — |
| **Thermal / fuel / odometer / telltale / backlight** | `ClusterSystems` (5 models) | — (never ported; Rust-only) | renderer consumes cluster packet |
| **JNI symbols** | `motocross-ffi` C ABI (`mc_engine_*`) | `TelemetryJniBridge.cpp` (delegates to Rust in release) | `NativeTelemetryEngineBridge.kt` |

**Rollback switch**: build with `-Pmotocross.rustEngine=false` (Gradle property) or
set `IS_RELEASE_BUILD=0` in CMake to force C++ path in release. The admin flag
`shadow_mode_enabled` in `motocross_admin_v1` only controls the comparison
harness, not the engine selection.

## 6. Gauge realism (G-lane) — the 10 cheapest wins first

Ordered by realism per line, all attach to `stepPhysics120Hz` or the renderer
entry point, all get a test:

1. **Cold-start fast idle** — 1 100 rpm for 20 s, easing to `idle_rpm`; the
   tach now moves on a cold morning like a real one.
2. **Needle tare / zero offset** — per-cluster 1–2° offset so the needle rests
   exactly on the pin, not at mathematical zero.
3. **Dial calibration against the last labelled tick**, not the catalog max
   (already fixed for hybrids in v5.0.0; extend to every family).
4. **Gear blanking while the clutch is pulled** — show `–`, not a stale digit.
5. **Coolant temperature model** — first-order warm-up to 88 °C, fan at 100 °C,
   colour ramp at 105 °C.
6. **Fuel gauge damping + reserve** — 3 s low-pass, `RES` at 12 %, slosh model
   under braking/lean.
7. **Odometer/trip rollover** and a 6-digit mechanical carry animation.
8. **Tell-tale prove-out** — every lamp lights 1.5 s at ignition, then only the
   real ones stay on.
9. **Backlight curve** — lux → brightness with 500 ms hysteresis (the 45-lux
   switch already exists in the engine; the renderer still steps hard).
10. **Speed source blend** — GPS vs kinematic blend weight exposed as a
    diagnostic, with ECE-R39 bias switch (already in the README).

Engine side of items **1, 5, 6, 7, 8 and 9** has landed as pure, tested modules
(`thermal`, `fuel`, `odometer`, `telltale`, `backlight`) composed by
`systems::ClusterSystems`. They sit beside `Ecu::step` on purpose: the ported
golden must not move until the parity gates pass, and `ClusterSystems` is the
surface the bridge and renderers will consume. What remains for those items is
the Kotlin renderer actually drawing the new state, which is the next lane.

Then the deeper set: shift-light pre-flash 300 ms before Stage 2, per-model
redline zone, tach sweep easing, warning chime policy, unit switch (km/h/mph)
per cluster, and a per-cluster "confidence" badge when GPS is stale.

## 7. Custom studio ×6 (C-lane)

Current: 31 sections, 28 effect axes, 19 colour channels, 37 detail axes.
Target: ~40 sections, ~70 effect axes, 60+ colour channels. Six new groups, all
no-ops at default so no saved design moves, all persisted in the nested
`CustomGaugeDetail` → `PREFERENCES_SCHEMA_VERSION` 5 → 6, one `copy(...)` each:

| Group | New axes (examples) |
| --- | --- |
| **Motion** | needle spring ωn/ζ, sweep easing curve, settle time, overshoot limit, digit roll |
| **Physics** | needle tare, redline bounce amplitude, peak-hold duration, warm-up ramp |
| **Light** | backlight curve (3 points), bloom radius, night palette, tell-tale intensity |
| **Typography** | per-widget font family, tracking, tabular numerals, unit casing |
| **Composition** | safe-area guides, grid snap, z-order, group transforms, mirror X/Y |
| **Behaviour** | per-widget visibility rules (speed > 0, gear > 0, night only), alarm thresholds |

Gate: `BuilderLocalizationCoverageTest` style — every new axis must be read by a
renderer and covered by a test, or the build fails.

## 8. UI level-up (U-lane)

- One type scale (6 steps), one spacing scale (8 pt), one motion set (3 springs);
  no ad-hoc values in screens.
- Depth: 1 elevation model for bezels, 1 for glass, 1 for cards.
- Cluster: 120 fps budget per frame, `drawWithCache` for static layers.
- Control Center: single-column console with a sticky preview, thumb-reachable
  primary actions.
- Accessibility: 48 dp targets, contrast ≥ 4.5:1 on every label, no colour-only
  state.
- Screenshot tests for the 8 showcase designs + 2 OEM families.

## 9. Security (S-lane)

- `motocross-core` is `#![forbid(unsafe_code)]`; `unsafe` will exist only in
  `motocross-ffi`, where every pointer is length-checked and null-checked.
- No new permission, no network: `SecurityAuditTest` stays the gate, and the
  Rust lane adds `cargo-deny` (advisories, licences, bans) plus a lockfile.
- The existing promises (PBKDF2 PIN, no-backup secrets files, downgrade gate)
  are re-verified in the S-lane report before any v6 release.

## 10. The "is this the best version?" loop

Each iteration answers five questions and must add the missing thing:

1. What does a real motorcycle do here that we still fake?
2. What would a reviewer with a dyno and a stopwatch catch in 10 seconds?
3. Which promise is not yet a failing test?
4. Which number is guessed, and can it be measured instead?
5. What did we add that nobody asked for, and should now be deleted?

Stop rule: no change ships without either a test or a measurement.

## 11. Commands

```powershell
cd rust
cargo test --workspace --release
cargo clippy --all-targets -- -D warnings
cargo run --release --example replay > motocross-core/golden/ride_400hz.csv
```

Android side (this machine has JDK 17, SDK 35, NDK 27.0.12077973 and Gradle 8.13):

```powershell
$env:JAVA_HOME="C:\Program Files\Java\jdk-17"
$env:ANDROID_HOME="C:\Users\hp\AppData\Local\Android\Sdk"
# Debug build (C++ primary, shadow flag for comparison)
gradle assembleDebug
# Release build (Rust primary, C++ watchdog fallback)
gradle assembleRelease
# Force C++ in release (rollback)
gradle assembleRelease -Pmotocross.rustEngine=false
```

Parity harness (device, requires admin unlock):

```powershell
# Enable shadow mode in Admin → SHADOW, then ride
# Export CSV from Admin → SHADOW → Copy CSV
```

Perf measurement (device):

```powershell
# Release build, ride 5 min, check Admin → SHADOW stats:
# last_step_us, max_step_us (target p99 < 200 µs)
```
