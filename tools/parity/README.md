# G1 parity harness: C++ `VirtualEcuPhysicsEngine` vs Rust `Ecu`

Drives the **C++** engine with the exact 400 Hz ride from
`rust/motocross-core/examples/replay.rs`, prints the same 14-column CSV, and
compares it row by row with the committed Rust golden file
`rust/motocross-core/golden/ride_400hz.csv`.

This is a measurement tool. It does not fix either engine, does not touch
`app/**`, `rust/**` or the golden file, and never regenerates the golden.

## Run

From the repository root:

```powershell
# build + replay + compare (exit 0 = gates pass, 1 = gate diff, 2 = setup problem)
powershell -NoProfile -ExecutionPolicy Bypass -File tools\parity\run.ps1

# build only
powershell -NoProfile -ExecutionPolicy Bypass -File tools\parity\build.ps1

# compare an already built exe (no compile)
powershell -NoProfile -ExecutionPolicy Bypass -File tools\parity\run.ps1 -SkipBuild

# negative test: plant one broken rpm cell, prove the harness fails on it
powershell -NoProfile -ExecutionPolicy Bypass -File tools\parity\negative-test.ps1
```

`run.ps1` also accepts `-Golden <path>` to compare against another golden copy
(that is how the negative test points it at the corrupted copy).

Generated files land in `tools/parity/out/` (git-ignored):

- `parity_replay.exe` — the replay driver linked against the real engine
- `cpp_ride_400hz.csv` — the C++ replay, 601 lines (header + 600 rows)
- `negative_golden.csv` — the corrupted copy the negative test plants a bug in
- `*.obj` — compiler output

## Toolchain

- MSVC `cl.exe` from **Visual Studio 18 Community**
  (`...\VC\Auxiliary\Build\vcvars64.bat` is loaded inside `cmd` first because
  `cl.exe` is not on `PATH`; a missing path exits 2).
- Flags: `/nologo /std:c++20 /utf-8 /EHsc /O2 /W4`.
- Exactly two translation units:
  `tools/parity/main.cpp` and
  `app/src/main/cpp/physics/VirtualEcuPhysicsEngine.cpp`.
  No JNI, no Android, no CMake, no Gradle, no stub symbols needed.

The command `build.ps1` actually executes (`<repo>` = repository root):

```bat
call "<VS>\VC\Auxiliary\Build\vcvars64.bat" >nul
cd /d "<repo>\tools\parity\out"
cl /nologo /std:c++20 /utf-8 /EHsc /O2 /W4 /I"<repo>\app\src\main\cpp\physics" ^
   "<repo>\tools\parity\main.cpp" ^
   "<repo>\app\src\main\cpp\physics\VirtualEcuPhysicsEngine.cpp" ^
   /Feparity_replay.exe
```

## Replay contract

`main.cpp` contains **no physics**. It only replays inputs, mirroring
`replay.rs` exactly:

| Item | Value |
| --- | --- |
| steps / dt | 24 000 × 0.0025 s (60 s at 400 Hz) |
| timestamp | `step * 2_500_000` ns |
| speed filter | `speed += (target - speed) * 0.08` |
| speed profile | 0-4 s 0 / 0; 4-14 s `3.0 + 3.2*(t-4)` / 3.2; 14-20 s 35.0 / 0; 20-26 s `35.0 - 2.4*(t-20)` / -2.4; 26-32 s 20.6 / -0.6; then 0 / 0 |
| printed rows | every 40th step (10 Hz), 600 rows |
| bike config | `NativeBikeMechanicalConfig{}` defaults + 5-point torque curve (1500/20, 4000/31, 7000/37, 9000/33, 10000/29), count = 5 |
| shift points | `setBikeMechanicalConfig` re-runs `recomputeOptimalShiftRpms()`, like `BikeConfig::recompute_optimal_shift_rpms()` in `replay.rs` |
| unused inputs | lean, pitch, acoustic rpm, acoustic confidence = 0 (as in `replay.rs`) |
| output format | the same `printf`/`println!` precision for all 14 columns |

## Comparison contract

Header must match byte for byte, and both files must have exactly 600 data
rows; otherwise the run aborts with exit 2.

| Column | Role | Requirement |
| --- | --- | --- |
| `rpm` | gate | ±1.0 |
| `gear` | gate | exact |
| `shift_state` | gate | exact |
| `lambda` | gate | ±1e-9 |
| `t`, `speed_ms`, `accel_ms2` | info | replay inputs; expected identical |
| `clutch`, `stage1_rpm`, `stage2_rpm`, `peak_hold`, `night`, `wheelie_deg`, `hp` | info | max deviation reported, never fails the run |

The golden is printed with a fixed number of decimals, so a gate tolerance is
widened by half of the last printed digit (e.g. rpm ±1 becomes ±1.05) —
otherwise the golden's own rounding, not the engine, would decide the verdict.
Info columns use the same half-digit threshold to distinguish real printed-digit
differences from rounding noise.

`lambda` is the column where this matters most: it is printed with four
decimals, so the contract's ±1e-9 is measured here at **±5e-5 resolution**.
The 1e-9 figure describes the contract between the engines; this CSV cannot
resolve anything finer, and printing more digits would change the golden bytes.

`run.ps1` prints the golden's SHA-256 **before and after** the run and fails if
it changed.

Golden under test (current):

```
6349840315D9BDF262413A5224288E94A35CCCC21597AD6C98747022914A6882
```

## Result (2026-12-05, branch `rust-core-v6`)

`run.ps1 -SkipBuild` exit **0**, 600/600 rows compared, **all 14 columns
max |diff| = 0**:

| Column | Role | max abs diff | Verdict |
| --- | --- | --- | --- |
| `rpm` | gate | 0 | PASS |
| `gear` | gate | 0 | PASS |
| `shift_state` | gate | 0 | PASS |
| `lambda` | gate | 0 | PASS |
| `t`, `speed_ms`, `accel_ms2` | info | 0 | identical inputs |
| `clutch`, `stage1_rpm`, `stage2_rpm`, `peak_hold`, `night`, `wheelie_deg`, `hp` | info | 0 | identical |

Verdict line: **`RESULT: 0/600 satir fark`** — the C++ replay is byte-identical
to the Rust golden on this ride.

### Closed finding: `peak_hold` (was 22 rows / 1190 rpm, now 0)

The first run of this harness found the only difference in the informational
`peak_hold` column, in two clusters (rows 156-169 and 277-284, max 1190 rpm at
2800 rpm/s decay):

- C++ `VirtualEcuPhysicsEngine::registerGearChange`
  (`app/src/main/cpp/physics/VirtualEcuPhysicsEngine.cpp`, section 4.6) sets
  `peakHoldTimerSec_ = 1.8` on **every upshift**, even when the displayed rpm is
  far below the stored peak. The hold therefore ended 1.8 s after the last gear
  change.
- Rust `Needle::update` restarted the 1.8 s hold **only when the displayed rpm
  reached the stored peak**, and no gearbox path touched the timer. The hold
  therefore ended 1.8 s after the last new peak, i.e. earlier whenever an
  upshift happened inside that window (13.7 s 4→5 and 14.2 s 5→6 for cluster 1,
  26.1 s 4→5 for cluster 2).
- Every earlier upshift was masked because a new peak followed within 1.8 s.

The Rust side was brought in line with the C++ contract: `Needle` now exposes
`refresh_peak_hold(rpm)` (`rust/motocross-core/src/needle.rs`), called from
`Ecu::step` when the gearbox reports a gear change
(`rust/motocross-core/src/lib.rs`). That is a deliberate behaviour change in
the Rust engine, so the golden had to be regenerated — the golden change is the
consequence of the fix, not new drift. After regeneration `peak_hold` matches on
all 600 rows and the G1 gate passes with 0 differences in every column.

### Not exercised by this ride: torque curve above the last point

`interpolateEngineTorque` decays the last torque point above 10 000 rpm
(`VirtualEcuPhysicsEngine.cpp`), while Rust `torque_at` clamps. This ride never
samples a displayed rpm above 10 000 at a printed row, so `hp`/wheel torque
match. A replay that holds >10 000 rpm at a print step would be needed to
expose it; it is not a G1 failure.

## Negative test

`negative-test.ps1` proves the `0/600` verdict is a real comparison and not an
empty loop:

1. copies the golden to `out/negative_golden.csv`,
2. breaks exactly one rpm cell (data row 100, t = 9.900 s, +5 rpm),
3. runs `run.ps1 -Golden <copy> -SkipBuild`,
4. asserts exit **1**, that `RESULT: 1/600 satir fark, 1 gated cells` is
   reported, and that the **first** reported difference is `row 100`,
   column `rpm`, with the planted values,
5. re-hashes the real golden and asserts it is unchanged.

Exit 0 = every assertion held; exit 1 = the harness failed to catch the planted
bug. The real golden is never written. Observed run:

```
negative: planted        = row 100 (t=9.900) rpm: 7986.8 -> 7991.8
negative: run.ps1 exit   = 1
negative: RESULT: 1/600 satir fark, 1 gated cells. First 1:
negative: golden unchanged    = True
NEGATIVE TEST PASSED: row 100 (t=9.900) col rpm caught, exit 1, golden untouched.
```

## Regenerating the golden

The golden is owned by the Rust crate and must be produced by the Rust replay,
never by this harness:

```powershell
cd rust
cargo run --release -p motocross-core --example replay > motocross-core/golden/ride_400hz.csv
```

Regenerate only when a Rust behaviour change is intended (as with the
`peak_hold` fix above), then rerun `run.ps1` and record the new SHA-256 here.

> PowerShell note: `>` in Windows PowerShell 5.1 writes UTF-16LE. Run that
> command from `cmd.exe`, Git Bash or the VS developer prompt, or pipe into
> `Set-Content -Encoding ascii`. The committed golden is plain ASCII/UTF-8 with
> LF line endings.

## Out of scope

This harness proves only the `stepPhysics120Hz` / `Ecu::step` scalar chain over
this one deterministic ride. It does **not** cover:

- **FFT / acoustic rpm**: `AcousticFftRpmDetector`, audio capture and the
  acoustic-confidence path (this ride feeds 0 / 0, so the acoustic branches stay
  idle);
- **cluster packet**: the 307 OEM layouts, renderers, Compose/UI code and
  cluster packet encoding (`cluster_packet.rs`);
- **telemetry slots**: the 46-slot pack order, JNI/FFI bridges, the Android app
  and shadow-mode comparison;
- **manual gear mode**: `forceManualGearOrClutch` / `ManualOverride`, forced
  gears, clutch override and throttle-rpm override are never entered;
- device-health policy, settings lock, persistence/schema migration;
- GPS/EKF behaviour: speed is the replay's filtered stand-in, as in `replay.rs`;
- wheelie, lean and pitch paths: this ride feeds zeros, so those branches are
  only exercised in their idle state.

## Files

| File | Purpose |
| --- | --- |
| `main.cpp` | replay driver: identical inputs + CSV print, zero physics |
| `build.ps1` | loads `vcvars64.bat`, compiles the two TUs into `out/` |
| `run.ps1` | builds (unless `-SkipBuild`), replays, compares, prints the max-deviation table |
| `negative-test.ps1` | plants one broken rpm cell and asserts the harness fails on it |
| `.gitignore` | keeps `out/` out of the tree |
