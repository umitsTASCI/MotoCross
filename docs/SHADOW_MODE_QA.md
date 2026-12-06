# Shadow mode — QA record (v5.11.0)

This is the evidence sheet for the acceptance criteria in
[`SHADOW_MODE.md`](SHADOW_MODE.md) §7. It records what was measured, on what, and what
is still open. A criterion is only "met" when the evidence column names a command, a
device and a result — a code reading is not parity evidence.

Legend: **met** · **partial** (mechanism proven, the ride/device half is missing) ·
**open** · **not applicable to this build**

| # | Criterion | Status | Evidence |
|---|---|---|---|
| A1 | Flag off is a no-op | partial | Every `mc_*` entry point goes through `shadowSessionOpenLocked()` (`TelemetryJniBridge.cpp`); the handle is created only when the flag is turned on (never at startup with the flag off) and destroyed on toggle-off, watchdog disable and Activity end. `shadow_mc_calls_total` is published in slot 17 of the 18-double stats packet. `ShadowModeLifecycleTest` proves the Kotlin side makes zero session calls with the flag off; the 60-minute flag-off ride with `mc_calls_total == 0` and an empty 46-slot diff is **not recorded yet** (reference phone). |
| A2 | Shadow runs on the same frame | open | `stats.compared == frames − warmup_skipped − skipped` is implemented and shown in the admin panel, but it has not been read back on a device yet. |
| A3 | Parity evidence (60 min ride, reference phone) | open | Needs the reference arm64 device: 60-minute mixed ride, `mismatch_frames == 0`, `transport_mismatch_frames == 0`, CSV + histogram exported. Desktop G1 (below) is not a substitute for A3. |
| A4 | Budget on reference device | open | `step_us_max < 200`, p99 `< 200`, frame-time delta `< 0.2 ms`, no allocation in `Ecu::step`. Not measurable on this machine — no arm64 device attached. |
| A5 | 400 Hz path untouched | partial | Static check: the body of `nativeIngestImu400Hz` contains no `mc_*` call (`TelemetryJniBridge.cpp`, function at line 789). A systrace comparison and the IMU dropped-sample rate still need the phone. |
| A6 | G-lane data integrity | partial | The 32-slot contract is covered by `rust/motocross-core/tests/cluster_contract.rs` (`cargo test --release -p motocross-core --test cluster_contract`, wired into `.github/workflows/rust-core.yml`). The 10-minute persistence ride, trip reset, refuel clamping and force-stop loss are **not measured yet**. |
| A7 | Rollback (flag off mid-ride) | partial | `nativeSetShadowEnabled(false)` destroys the handle and clears the packet in C++; the Kotlin side calls `destroyClusterEngine()`. The mid-ride switch itself needs the phone. |
| A8 | Build and package | partial | `scripts/build-rust-android.ps1` builds three ABIs and gates on `SONAME`/`DT_NEEDED`; `gradle assembleDebug` produces an APK whose `liboemcluster_native.so` links `libmotocross_ffi.so` **by name** (verified with `llvm-readelf` over all 12 `.so` files in the APK; zero absolute paths). The APK installs and boots on an x86_64 emulator (`FATAL EXCEPTION` = 0, `UnsatisfiedLinkError` = 0, both libraries `ok`, cluster drawn). **The release APK itself was verified on this machine**, rebuilt after the review round (`assembleRelease`, R8, the real release key, `versionCode` 51100): 6 468 245 bytes, SHA256 `6778727545C0C4F794733FF32D9908579DEDFB063E0E818EEEA6DEFBC1553B6B`; `apksigner verify` passes with the USTlabs certificate (v2 scheme), `aapt2` badging reports `5.11.0-PRO` and the three ABIs, and every ABI carries `libmotocross_ffi.so` + `liboemcluster_native.so` + `libc++_shared.so` (arm64 364 480 / armeabi-v7a 272 872 / x86_64 403 280 bytes for the FFI library). On a freshly wiped x86_64 emulator (`pm uninstall`, then `adb install`): install `Success`, cold start 7.9 s, `nativeloader … libmotocross_ffi.so … ok` and `… liboemcluster_native.so … ok` from inside the APK, process alive after the first frame, zero `FATAL EXCEPTION`, zero `UnsatisfiedLinkError`, zero app ANR and an empty crash buffer, and the cluster draws (speed arc, gear, `STREET`, `RANGE 288 km · 88 °C`, `ODO 0 KM · TRIP 0.0 · SES 0.0`, `FUEL 78 %`). Note for the record: with a second emulator instance running on the same host the app's input dispatch timed out once (host at 65 % CPU, 38 system ANR traces in eight minutes); the run above was taken after killing that instance, with the host idle. **The two CI workflows cannot be read from this machine** — the GitHub token cannot see the private repository — so their green state is confirmed by the owner on the Actions page, not here. |
| A9 | Docs | met | README wheelie threshold corrected to 1.8 m/s, `RUST_MIGRATION.md` P1 links `SHADOW_MODE.md`, test count updated, this file added. |

## G1 golden replay (desktop, engine parity)

Single command: `powershell -File tools/parity/run.ps1`.

| Item | Value |
|---|---|
| Steps / rows | 24 000 steps, 600 CSV rows |
| Compared columns | t, speed, accel, rpm, gear, clutch, shift_state, stage1, stage2, peak_hold, night, wheelie, hp, lambda |
| Tolerances | rpm ±1, gear exact, shift_state exact, lambda ±1e-9 contract (measured at ±5e-5: the golden prints four decimals) |
| Result | **0 differing cells in all 14 columns** |
| Golden SHA256 | `6349840315D9BDF262413A5224288E94A35CCCC21597AD6C98747022914A6882` |
| Negative control | A single disturbed `rpm` cell makes the harness exit 1 and name that row/column |

The first run of this gate found a real defect: `peak_hold_rpm` differed on 22 of 600
rows (up to 1190 rpm) because C++ refreshes the 1.8 s peak-hold timer on every upshift
(`VirtualEcuPhysicsEngine.cpp`, `registerGearChange`) and Rust did not. `peak_hold` is
telemetry slot 6, a parity slot, so the shadow would have counted a mismatch on every
upside shift and tripped its own 0.5 % watchdog. Rust now mirrors the C++ semantics
(`Needle::refresh_peak_hold`, called from `Ecu::step` after the gearbox decision and
before the needle update), and the golden replay was regenerated deliberately — the only
changed column is `peak_hold`. 138 Rust tests, clippy `-D warnings` and `fmt --check` are
green.

## Device session (to fill in)

Run this on the reference phone, with the release APK:

1. Install the release APK over v5.10.0 — the garage, odometers, trips and records must survive.
2. Admin → SHADOW, leave the flag **off**, ride 10 minutes. Export the stats: `shadow_mc_calls_total` must read **0** and `mismatch_frames` must be 0 (nothing compared).
3. Turn the flag **on**, ride 60 minutes of mixed work (idle, pull, cruise, trail brake, closed throttle, control centre open at 10 Hz). Expected: `mismatch_frames = 0`, `transport_mismatch_frames = 0`, every parity slot's max ratio ≤ 1.0, `step_us_max < 200`, p99 < 200.
4. Export the CSV and the histogram and attach them here with the phone model and the build's `versionCode`.
5. While riding, toggle the flag off once (A7): the cluster must not blink, lose data or restart.
6. Force-stop the app and reopen it: at most 1 s of odometer integration may be lost (A6).

## Known limits of this build

- The manual gear path (`forceManualGearOrClutch` in C++) is not mirrored in Rust; the
  replay and the golden do not use it, so parity is unaffected on the normal path. In
  manual mode a 1.8 s peak-hold difference is possible when the displayed rpm lands
  exactly on the held peak.
- Shadow mode is hidden, admin-only and off by default. v5.11.0 changes nothing the rider
  can see; the G-lane visuals stay out of this release on purpose.
