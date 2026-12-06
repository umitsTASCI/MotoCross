# Shadow mode — MotoCross v5.11.0 architecture

Status: **proposed for v5.11.0** · Lane: architecture (read-only; this document is the only change)
Branch: `rust-core-v6` @ `e32c08d` · Version: 5.10.0-PRO (51000) → target 5.11.0-PRO (51100)
Contract for: `docs/RUST_MIGRATION.md` §4 **G2**, §5 **P1**, and the G-lane hand-off to the renderer.

This document answers the six v5.11.0 decisions, fixes the contracts the mobile and test
lanes build against, and records the file ownership that keeps parallel writers out of
each other's files. It writes no code.

Verified before writing:

- `cargo test --workspace --release` → **116 passed, 0 failed** (97 core unit + 11 core
  contracts + 8 FFI), exit 0, on `rust-core-v6` @ `e32c08d`.
- `cargo run --release --example replay` → 24 000 `Ecu::step` calls plus 600 CSV rows in
  **37–42 ms** wall clock (7 cold runs, x86_64, process start and stdout included) — an
  upper bound of **≤1.7 µs/step**. The arm64 gate is still required (A4).
- `stepPhysics120Hz` clamps `dt` to `[0.001, 0.050]`; `Ecu::step` clamps to
  `[0.001, 0.050]`. The two engines cannot diverge on a 10 Hz publish frame because of
  different `dt` handling.
- `TelemetryJniBridge.cpp` already copies the 46 doubles into a local pack under
  `g_engine.mutex`; the shadow step can reuse that copy after the lock is released.

---

## 0. Decisions at a glance

| # | Question | Decision | Reason in one line |
|---|---|---|---|
| 1 | Where shadow runs | Same 120 Hz physics tick, **after** the C++ engine lock, one extra `mc_engine_step` per published frame | Same frame, no new thread or queue, 400 Hz sensor path untouched |
| 2 | G-lane transport | **Second, versioned JNI packet** (32 doubles); 46-slot pack stays frozen | Preserves G1/G3, rollback is a flag, one source of truth |
| 3 | Mismatch log | 16-double ring row + 46-slot counters, memory-only, read in Admin → SHADOW | Exact evidence, no disk I/O while riding |
| 4 | Flag policy | Hidden diagnostics only, **default off**, stored in `motocross_admin_v1`, watchdog auto-off | No user-visible behaviour, no schema bump, fails safe |
| 5 | File ownership | 5 lanes, 3 windows, one writer per file | No parallel writer ever touches the same file |
| 6 | Wheelie threshold | **1.8 m/s (≈6.5 km/h) is canonical**; README line corrected | Code, Rust test and golden already pin it; no engine change |

---

## 1. Where shadow mode runs

### 1.1 Decision

The shadow engine runs **in-process, on the existing 120 Hz physics tick**, in
`nativeStepAndReadTelemetry120Hz`, **after** the C++ engine mutex has been released.

Per published frame:

1. **Under `g_engine.mutex`:** run `stepPhysics120Hz`, copy the 46-double C++ pack into a
   local array, copy the eight ECU inputs plus the EKF-owned slots into a local
   `McStepInput`. Release the lock.
2. **Under `shadowMutex` only:** if the shadow flag is on and the Rust handle exists, call
   `mc_engine_step` into a preallocated 46-double buffer, compare, update counters and
   (on a mismatch) the ring row. Release.
3. `SetDoubleArrayRegion` with the **C++ pack**. The renderer always sees the C++ result.

No new thread. No queue. No second sensor subscription.

### 1.2 Why this option

| Option | Extra wakeups | Same-frame guarantee | Ordering / lock risk | Cost |
|---|---|---|---|---|
| **In-tick, outside the lock (chosen)** | 0 | exact — same inputs, same `dt`, same timestamp | lock order is one-way: engine lock → copy → release → shadow lock | one `Ecu::step` + 46 compares per published frame |
| Separate native thread | 120/s | no — scheduler jitter, snapshot ring needed | must copy inputs, own priority, may run after the C++ state advanced | thread + ring + priority tuning; harder to prove same-frame |
| Input queue to a worker | 120/s | no — consumer latency | backpressure, allocation, queue depth policy | queue + drop policy; the ECU is stateful and must not reorder |

G2 says “runs both engines on the same sensor frame”. A thread or a queue weakens that
guarantee for no benefit: the Rust step is pure math on one thread's state, it does not
block, allocate or touch Android.

### 1.3 Cost and battery

- The **400 Hz IMU callback is unchanged**: `nativeIngestImu400Hz` makes zero `mc_*`
  calls. The G5 budget (< 0.2 ms per 400 Hz frame) is preserved **by construction**, not
  by hoping the added work fits.
- The added work is on the 120 Hz render thread: one `Ecu::step` (pure scalar math, no
  allocation) plus a 46-slot compare. At 120 Hz that is ≤1.7 µs/step on the desktop upper
  bound; expect a few µs on a mid-range arm64. Against an 8.33 ms frame budget it is
  < 0.1 %. At the 60/30 FPS cadence the loop publishes less often, so the shadow runs
  less often too — it follows `tick120HzFrame`, not a fixed clock.
- Battery: no new wakeups, no new radio/GPS/sensor activity, no disk writes. The extra
  CPU is one short burst on a thread that already runs at the display cadence. The
  measurable risk is low-end thermal headroom, which the existing `DeviceStatus` cadence
  policy and the shadow watchdog (1.5) cover.
- The 46-double compare and the input copy add ≈0.4 KB of memory traffic per frame
  (≈50 KB/s at 120 Hz) — below measurement noise.

### 1.4 Threading, locking and lifecycle

- The Rust `McEngine` is single-owner and not thread-safe. It is created only when the
  flag is turned on (lazily — never at startup while the flag is off), after the session
  seed is frozen, and destroyed when the flag is turned off, when the watchdog disables
  the session, or at process/Activity exit. A dedicated `shadowMutex` protects it in case
  the caller thread ever changes; the engine lock and the shadow lock are **never held at
  the same time**.
- The shadow step uses the **same** `timestamp_nanos`, `dt`, speed, accel, lean, pitch and
  acoustic values as `stepPhysics120Hz`. The EKF-owned slots are passed through
  `McStepInput` exactly as they are written into the C++ pack.
- Every configuration call is mirrored to the Rust handle **before the next step**:
  `setBikeMechanicalConfig`, `setShiftLightSettings`, `setDriveModeSettings`,
  `setRideAnalyzerSettings`, `updateAmbientLightLux`, `triggerIgnitionSweep`. A missed
  mirror is a guaranteed step-function mismatch; the mobile lane owns an audit of every
  `nativeConfigure*` method against this list.
- The shadow never resets more state than the C++ does. `nativeResetEngine` resets the EKF
  in C++; it does not reset the C++ ECU, so it does not reset the Rust ECU either. A
  profile change that resets the Kotlin gear guard is mirrored only if the C++ state
  actually resets.
- Warm-up: the first **2.0 s of engine time** after creation/enable and after any reset is
  excluded from the mismatch counters (`warmup_skipped` in the stats). Frames with
  `dt > 50 ms` are counted as `skipped`, not compared: both engines clamp to 50 ms, but
  these frames are outside the documented envelope and should not pollute G2 evidence.

### 1.5 Comparison classes

- **Parity slots** (ECU-owned): 4–17, 23–39. These are the slots the Rust core produces
  itself. A difference here is a real parity defect and uses the tolerances in §3.2.
- **Transport slots** (EKF-owned): 0–3, 18–22, 40–45. The bridge injects the same values
  into both packs; these must be **bit-identical**. A difference is a
  `transport_mismatch` (a bridge bug), counted separately and never hidden in the parity
  histogram.
- **Exact slots**: gear, neutral, clutch, transmission state, shift-light state and every
  boolean/lamp. No tolerance: a difference is a mismatch.

### 1.6 Failure behaviour

- `mc_engine_create` fails (null) → the flag stays off, the panel shows `rust_available =
  0`, the C++ path is untouched.
- The Rust step exceeds the watchdog threshold (step > 0.2 ms on 1 % of frames after
  warm-up, or mismatch rate > 0.5 % over 1 000 compared frames) → the shadow disables
  itself for the session, writes one diagnostic row and the panel shows the reason. The
  user sees no change.
- Any exception/abort in Rust kills the process because the release profile uses
  `panic = "abort"`. The FFI functions are the only `unsafe` boundary and are
  length/null-checked; G4 fuzz is a precondition for enabling the flag outside test
  devices.

---

## 2. G-lane state transport (thermal, fuel, odometer, telltales, backlight)

### 2.1 Decision

Add a **second JNI packet**, read through a separate method, with its own version and
slot count. The 46-double telemetry pack is not extended and its order does not move.

```
Kotlin: nativeStepAndReadTelemetry120Hz(ts, out46)   // unchanged
Kotlin: nativeReadClusterState(out32)                 // new, same 120 Hz tick
C ABI:  mc_engine_step(...)                           // unchanged
        mc_engine_cluster_step(engine, &cluster_input, out32, 32)
        mc_engine_cluster_seed(engine, total_km, tank_l, ambient_c)
        mc_engine_cluster_refuel(engine, litres)
        mc_engine_cluster_reset_trip(engine, trip_id)
```

`mc_engine_step` keeps writing exactly 46 doubles. `mc_engine_cluster_step` writes exactly
`MC_CLUSTER_SLOTS` (32) doubles and returns `MC_ERR_SHORT_BUFFER` without writing on a
short buffer. `MC_API_VERSION` becomes 2; `MC_CLUSTER_API_VERSION` starts at 1 and is
carried in slot 0.

### 2.2 Why not (a) or (c)

| Option | Cost | Rollback | Contract impact | Verdict |
|---|---|---|---|---|
| (a) extend the 46 slots | touch the Kotlin reader, G1/G3, the golden column contract, every pack test; the C++ engine cannot fill the new slots, so the shadow compare loses its reference | revert an ABI that already shipped in an APK | breaks the frozen 46-slot contract the migration is built on | rejected |
| (b) second packet (chosen) | one extra JNI crossing + one `ClusterSystems::step` per published frame (≈30 KB/s at 120 Hz) | renderer flag off; native method returns 0 rows; no persisted schema change | additive, versioned, append-only | **chosen** |
| (c) compute in Kotlin | five models duplicated in Kotlin, own tests, two sources of truth | delete the Kotlin models | contradicts “Rust is the single source of real-time truth” | rejected |

### 2.3 Packet contract (32 doubles, append-only)

| Slot | Field | Unit / range | Notes |
|---|---|---|---|
| 0 | `schema_version` | 1.0 | bump only for an incompatible change |
| 1 | `coolant_c` | °C | |
| 2 | `coolant_fraction` | 0..1 | dial sweep |
| 3 | `temp_zone` | 0 cold, 1 normal, 2 warm, 3 hot | enum, exact |
| 4 | `fan_on` | 0/1 | |
| 5 | `cold_start_rpm_offset` | rpm | 0 when warm |
| 6 | `fuel_percent` | 0..100 | raw level |
| 7 | `fuel_displayed_percent` | 0..100 | damped gauge |
| 8 | `fuel_litres` | L | |
| 9 | `fuel_reserve` | 0/1 | 12 % threshold |
| 10 | `fuel_empty` | 0/1 | |
| 11 | `fuel_slosh_percent` | ±3 | diagnostic |
| 12 | `odometer_total_km` | km | 999 999.9 rollover |
| 13 | `odometer_trip_a_km` | km | |
| 14 | `odometer_trip_b_km` | km | |
| 15–21 | `wheel_positions[0..6]` | 0..9.999 | 0 = tenths drum, 6 = hundred-thousands |
| 22 | `odometer_total_rolled_over` | 0/1 | |
| 23 | `telltale_mask` | 13 bits | bit order below |
| 24 | `telltale_prove_out_active` | 0/1 | 1.5 s |
| 25 | `backlight_night_factor` | 0..1 | |
| 26 | `backlight_brightness` | 0.25..1.0 | |
| 27 | `backlight_lux` | lx | smoothed |
| 28 | `backlight_is_night` | 0/1 | 45/55 lux hysteresis |
| 29–31 | reserved | 0.0 | append-only growth |

`telltale_mask` bit order (LSB first): 0 oil pressure, 1 battery, 2 coolant hot, 3 fuel
reserve, 4 ABS, 5 traction control, 6 neutral, 7 high beam, 8 low beam, 9 turn left,
10 turn right, 11 check engine, 12 master warning. Bits 13–31 are zero.

**No invented lamps.** In v5.11.0 the bridge supplies only the signals the app actually
has: neutral, TC, shift-now, fuel reserve (from the previous cluster frame), coolant hot
(from the previous cluster frame), and the ignition prove-out. ABS, oil, battery, beams,
turn signals and check engine stay 0 and must stay undrawn (or keep their current static
behaviour) until a real input exists. A renderer must not light a lamp because a slot is
present.

### 2.4 Inputs and ownership

- `ClusterInputs` mapping: `dt`, `speed_ms`, `lean_rad` from the same step inputs;
  `load = clamp((rpm − idleRpm) / (redlineRpm − idleRpm), 0, 1)` — an rpm proxy, documented
  as such; `ambient_lux` from the last `nativeUpdateAmbientLight`; `lights_on` from the
  app's light state; `ignition_on` from the same state that triggers the ignition sweep;
  `telltales` from the previous cluster frame plus the C++ pack's neutral/TC.
- **Seed once at startup** from the persisted preferences: `total_km =
  prefs.odometerKm`, `tank_l = capacity × prefs.fuelLevelRatio` (14 L default if the bike
  profile has no tank capacity yet), `ambient_c` = 22 °C default. Rust owns the live
  state for the session.
- **Persist at the existing 1 Hz flush**, not per frame: `odometerKm =
  OdometerAnchor.observe(cluster.odometer_total_km)`, `tripAKm`, `tripBKm`,
  `fuelLevelRatio = cluster.fuel_displayed_percent / 100`. `OdometerAnchor` stays the
  monotonic gate, so a bad native value can never move the stored odometer backwards.
- **Commands** (refuel, trip reset) go to Rust first and are reflected by the next packet;
  the Kotlin prefs are updated on the next 1 Hz flush. A force-stop loses at most 1 s of
  distance.
- The Kotlin side never writes the packet; it is read-only state. No new persisted field
  and no `PREFERENCES_SCHEMA_VERSION` bump: the existing `odometerKm`, `tripAKm`,
  `tripBKm`, `fuelLevelRatio` are reused.

### 2.5 Rollback

A renderer flag (`clusterStateEnabled`) selects between the v5.10.0 static values and the
32-slot packet. Turning it off needs no native rebuild, no schema migration and no data
restore. The native method may keep returning rows; nothing reads them.

---

## 3. Mismatch log

### 3.1 Row format (16 doubles)

| Slot | Column | Meaning |
|---|---|---|
| 0 | `t_ms` | monotonic milliseconds of the frame |
| 1 | `frame` | published-frame counter |
| 2 | `dt_ms` | frame dt |
| 3 | `speed_ms` | true speed |
| 4 | `rpm_cpp` | C++ slot 4 |
| 5 | `rpm_rust` | Rust slot 4 |
| 6 | `rpm_delta` | `rpm_rust − rpm_cpp` |
| 7 | `gear_cpp` | C++ slot 13 |
| 8 | `gear_rust` | Rust slot 13 |
| 9 | `shift_cpp` | C++ slot 10 |
| 10 | `shift_rust` | Rust slot 10 |
| 11 | `lambda_delta` | slot 24 difference |
| 12 | `flags_cpp` | 14-bit mask of the boolean/lamp slots |
| 13 | `flags_rust` | same mask, Rust |
| 14 | `mismatch_mask` | 46-bit mask of every slot outside tolerance |
| 15 | `worst_ratio` | max `abs(delta) / tolerance` over parity slots; >1 is a violation |

`flags_*` bits: 0 299-lock, 1 shift flash, 2 full inversion, 3 neutral, 4 clutch, 5 TC,
6 wheelie active, 7 wheelie summary, 8 stationary, 9 shift state != 0, 10 gear == 0,
11 gear > 0, 12 night factor > 0.5, 13 spare. The mask is a convenience column; the
`mismatch_mask` is the authoritative one.

### 3.2 Tolerances (parity slots)

| Slots | Tolerance |
|---|---|
| 0–3, 18–22, 40–45 (transport) | **bit-exact**; counted as `transport_mismatch`, not parity |
| 4, 6, 8, 9 (rpm family) | ±1 rpm |
| 5 (`normalizedRpmRatio`) | ±1e-4 |
| 7 (`rpmDerivativePerSec`) | ±10 rpm/s |
| 10–16, 26, 30–32 (enum/bool) | exact |
| 17, 27 (animation/sweep progress) | ±0.001 |
| 23 (`effectiveTireRadiusMm`) | ±0.01 mm |
| 24 (`slipRatioLambda`) | ±1e-9 (G1 contract) |
| 25 (`nightModeFactor`) | ±1e-4 |
| 28, 29 (wheel hp / torque) | ±0.05 |
| 33–38 (wheelie angle/duration/distance/records) | ±0.01°, ±0.002 s, ±0.01 m |
| 39 (`gearConfidence`) | ±1e-4 |

NaN in either pack is always a mismatch (never a “close enough”). A difference is counted
only when `abs(cpp − rust) > tolerance`; `worst_ratio` uses the same tolerance as the
denominator so the histogram is comparable across units.

### 3.3 Storage, limits and reading

- **Memory only.** A ring of 4 096 rows × 16 doubles = **512 KiB** maximum. No file is
  written while riding; no logcat spam. One row is recorded per **100 ms** of mismatching
  frames at most; the ring then stops and `ring_overruns` increments. Counters (46 ×
  `uint32` + 46 × `double` max ratio ≈ 368 B) are always updated.
- **Read it in the hidden Admin panel**: Admin → SHADOW shows frames, compared, mismatch
  rate, transport mismatches, warm-up/skipped, last/max step µs, ring rows/overruns and a
  46-row table (slot, count, max ratio). “Copy CSV” serialises the ring and the histogram;
  the clipboard auto-clears after 45 s like the existing diagnostics copy. “Reset”
  clears counters and the ring.
- The stats packet is **18 doubles**: `frames`, `compared`, `warmup_skipped`, `skipped`,
  `mismatch_frames`, `transport_mismatch_frames`, `ring_rows`, `ring_overruns`,
  `last_step_us`, `max_step_us`, `session_disabled`, `disabled_reason`, `rust_available`,
  `cluster_valid`, `api_version`, `cluster_api_version`, `shadow_enabled` and
  `mc_calls_total`. The last one counts every `mc_*` call for the life of the process and
  is not cleared by “Reset”; with the flag off it must read 0 (A1).
- No new permission, no network, no backup. The admin flag lives in
  `motocross_admin_v1`, which is already excluded by both backup rule files.
- The histogram is the G2 evidence: after warm-up, every parity slot's count is 0 on a
  clean release run; a non-zero count names the slot and the max ratio. A “flat”
  histogram means no slot stands above the rest; the acceptance criterion is stricter —
  zero violations in the documented envelope (A3).

---

## 4. Flag policy

- **Hidden diagnostics only.** No switch in Control Center, Settings or the builder. The
  only entry point is Admin → SHADOW, behind the existing 7-tap `AdminSession` unlock.
- **Default off**, in release and debug alike. Turning it on is a deliberate QA action;
  a debug-only default would make the G2 evidence depend on the build type.
- **Stored in `motocross_admin_v1`** under `shadow_mode_enabled`, next to the admin lock.
  It never enters `cluster_document`, never bumps `PREFERENCES_SCHEMA_VERSION`, never goes
  to backup or device transfer, and disappears when the app data is cleared.
- **Off switches**: (1) the same admin toggle; (2) the watchdog auto-disable (§1.6);
  (3) process death → the Rust handle is destroyed, the flag stays as stored; (4)
  uninstall/clear data → default off again.
- The flag is read once per published frame. When off, there is no Rust call, no compare,
  no memory traffic and no behavioural difference from v5.10.0.
- The flag is never a user promise: no UI copy says “shadow mode is running”, and the
  renderer never reads the flag.

---

## 5. File ownership (v5.11.0)

Lanes: **A** architecture/docs · **R** Rust/FFI · **M** mobile/Android · **T** test ·
**P** release/devops. Windows: **W0** this document · **W1** Rust API freeze · **W2**
integration in parallel · **W3** evidence, version, docs.

| Path | Writer | Window | Change |
|---|---|---|---|
| `docs/SHADOW_MODE.md` | A | W0 | this contract; later amended only by a decision record |
| `rust/motocross-ffi/src/lib.rs` | R | W1 | `MC_API_VERSION=2`, cluster struct/functions, seed/refuel/reset, tests |
| `rust/motocross-ffi/include/motocross.h` | R | W1 | cluster slots/version/structs/`static_assert`s; **frozen at end of W1** |
| `rust/motocross-core/tests/cluster_contract.rs` | R | W1 | new Rust-side slot/round-trip contract |
| `scripts/build-rust-android.ps1` | R | W1 | new: `cargo-ndk` per ABI → `rust/target/<abi>/release` |
| `.github/workflows/rust-core.yml` | R | W1 | run the new test target; keep clippy `-D warnings` |
| `app/src/main/cpp/jni/TelemetryJniBridge.cpp` | M | W2 | shadow lifecycle, compare/ring, cluster call, mirrored config, new JNI |
| `app/src/main/cpp/CMakeLists.txt` | M | W2 | import/link the staticlib, add `motocross.h` include |
| `app/build.gradle.kts` | M | W2 | Rust build task/dependency **only**; never the version fields |
| `app/src/main/java/.../sensors/NativeTelemetryEngineBridge.kt` | M | W2 | new externals, flag, cluster read, 46-slot reader unchanged |
| `app/src/main/java/.../domain/ClusterTelemetryState.kt` | M | W2 | new typed 32-slot state |
| `app/src/main/java/.../runtime/ShadowMode.kt` | M | W2 | new: admin flag + watchdog |
| `app/src/main/java/.../ui/AdminPanel.kt` | M | W2 | SHADOW section, stats, CSV copy/reset |
| `app/src/main/java/.../MainActivity.kt` | M | W2 | seed at init, 1 Hz persist, command wiring only |
| `app/src/test/java/.../ShadowModeContractTest.kt` | T | W2 | new: flag default, ring cap, CSV parser, tolerance table |
| `app/src/test/java/.../ClusterPacketContractTest.kt` | T | W2 | new: 32 slots, version, mask bits, seed/persist rounding |
| `app/src/test/java/.../TelemetrySlotContractTest.kt` | T | W2 | new: the 46 indices still match the Kotlin reader |
| `docs/SHADOW_MODE_QA.md` | T | W2 | new: device matrix, evidence template, 400 Hz/step measurements |
| `.github/workflows/android-apk.yml` | P | W2 | add the `scripts/build-rust-android.ps1` step before Gradle |
| `.github/release-notes.md` | P | W3 | v5.11.0 section |
| `app/build.gradle.kts` (version lines 47–48) | P | W3 | `versionCode 51100`, `versionName 5.11.0-PRO`, **separate commit after M** |
| `README.md` | A | W3 | wheelie line → 1.8 m/s (≈6.5 km/h) |
| `docs/RUST_MIGRATION.md` | A | W3 | 116-test status, deviation #3 resolved, link to this document |

**Conflict rules**

1. One writer per path. The only shared file is `app/build.gradle.kts`: M owns the Rust
   build wiring in W2, P owns the two version lines in W3 in a separate commit. Neither
   touches the other's block.
2. T writes **only** under `app/src/test/**` and `docs/SHADOW_MODE_QA.md`. T never edits
   production code, the native bridge, the packet header or the version file.
3. `motocross.h` is frozen at the end of W1. A change after the freeze is an API version
   bump plus a written hand-off to M; M does not start W2 against a moving header.
4. No lane fixes another lane's file. A cross-lane fix goes to the owner and lands in the
   owner's lane.
5. `app/src/main/java/.../data/AppPreferencesRepository.kt`,
   `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` are **not touched**:
   the admin flag reuses the already-excluded `motocross_admin_v1`, and the G-lane reuses
   the existing persisted fields.

**Hand-off order**

`W1 header freeze` → `W2 M + T + P (parallel, disjoint files)` → `M green on the device`
→ `W3 P version/notes + A docs corrections` → release. If the header slips, M starts with
a mock of the declared 32-slot constants and swaps to the real call once frozen; the test
lane can write the contract tests against the frozen header immediately.

---

## 6. Wheelie lift-off threshold

**v5.11.0 accepts `v ≥ 1.8 m/s` (≈6.5 km/h) as canonical.** The C++ comment, the Rust
`wheelie` test and the 400 Hz golden already pin 1.8 m/s; the README's “8 km/h” is the
error and is corrected in the same release. No engine change, no golden move, no new
tolerance.

---

## 7. Acceptance criteria (v5.11.0 gate)

- **A1 — flag off is a no-op.** `gradle test` and `gradle assembleDebug` green; a recorded
  ride with the flag off produces the same 46-slot values as v5.10.0 (empty diff), and the
  native library makes zero `mc_*` calls on the 400 Hz path.
- **A2 — shadow runs on the same frame.** With the flag on,
  `stats.compared == stats.frames − stats.warmup_skipped − stats.skipped` (±1 at toggle),
  and a debug counter shows one `mc_engine_step` per compared frame.
- **A3 — parity evidence.** A 60-minute mixed ride (idle, pull, cruise, trail brake,
  closed throttle, control center open at 10 Hz) on the reference arm64 device: after
  warm-up, `mismatch_frames == 0`, `transport_mismatch_frames == 0`, and every parity
  slot's max ratio ≤ 1.0. Exported CSV + histogram attached to the QA report.
- **A4 — budget.** On the reference mid-range arm64 device: `step_us_max < 200` and p99 <
  200 for the Rust step; 120 Hz frame time delta < 0.2 ms versus flag off; no allocation
  in `Ecu::step` (counting allocator, release build). The desktop upper bound of 1.7 µs is
  not a substitute.
- **A5 — 400 Hz path untouched.** `nativeIngestImu400Hz` contains no `mc_*` call; a
  systrace shows no new work on the sensor thread; the IMU dropped-sample rate is
  unchanged versus v5.10.0.
- **A6 — G-lane data integrity.** 32-slot contract test green; a 10-minute ride persists
  `odometerKm` within 0.1 km of seed + integrated distance; trip A/B reset and refuel
  clamping work; a force-stop loses ≤1 s; `OdometerAnchor` still blocks a backwards value.
- **A7 — rollback.** Toggling the flag off mid-ride returns to the C++-only values on the
  next frame without a restart, data loss or schema change.
- **A8 — build and package.** A clean checkout runs `scripts/build-rust-android.ps1` for
  `arm64-v8a`, `armeabi-v7a`, `x86_64`; `gradle assembleDebug` produces one
  `liboemcluster_native.so` that contains the `mc_engine_*` symbols; the app boots with
  `isNativeEngineLoaded == true`; both CI workflows are green.
- **A9 — docs.** README and `docs/RUST_MIGRATION.md` corrected; this document linked from
  the P1 row; `SHADOW_MODE_QA.md` records the device results.

---

## 8. Open risks

1. **Android build integration is the critical path.** There is no `cargo-ndk`/CMake
   wiring in the repository today. Mitigation: W1 spike builds the staticlib for the
   three ABIs and links it into `oemcluster_native` before the API grows; fallback is a
   separate `libmotocross_ffi.so` in `jniLibs`, at the cost of a second `.so` and load
   order. If this slips, shadow mode slips — not the safety of the release, because the
   flag stays off.
2. **Floating-point contraction.** C++ uses `-ffp-contract=fast`; Rust does not contract
   by default. Sub-ULP differences are absorbed by the tolerance table, but a systematic
   drift through the needle integrator would exceed rpm ±1. That is a G1 blocker, not a
   reason to widen the tolerance. The 60-minute A3 ride is the early detector.
3. **Configuration mirror gaps.** A missed `nativeConfigure*` mirror produces a
   step-function mismatch that looks like a parity bug. Mitigation: an audit list in the
   bridge plus a test that every `nativeConfigure*` method reaches the Rust handle.
4. **Odometer split-brain.** Rust owns the session, Kotlin owns the durable prefs. The
   seed/persist protocol (§2.4) and `OdometerAnchor` are mandatory; a force-stop loses at
   most 1 s. Do not let the renderer write the odometer directly.
5. **`panic = "abort"`.** A Rust panic kills the process. The FFI boundary is checked and
   G4 fuzzing is a precondition for enabling the flag outside test devices; the flag is
   off for users in v5.11.0, so the blast radius is the QA fleet.
6. **Low-end thermal headroom.** One extra step per published frame is small, but the
   watchdog is the backstop: step > 0.2 ms or mismatch > 0.5 % disables the shadow for the
   session and records why.

---

## 9. Out of scope for v5.11.0

- Replacing the JNI symbols with Rust (P2) or deleting the C++ engine.
- Any change to the 46-slot pack, its order or `TELEMETRY_PACK_SIZE`.
- A third engine, a background service, a new permission, a network path or a schema bump.
- The renderer's visual design for the G-lane data (designer lane); this document only
  guarantees the data contract.
- The wheelie threshold change itself (none is needed; §6 is a documentation fix).
