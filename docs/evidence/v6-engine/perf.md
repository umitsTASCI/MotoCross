# v6.0 Engine Performance Evidence

**Date**: 2026-12-07
**Branch**: `v6-integration` (rust-core-v6 @ 27a0da5 + v6-engine + v6-gauges merged)
**Build**: debug APK for device smoke; release compile gate on the host
**Device**: Android emulator `Medium_Phone_API_36.1` (x86_64), host Windows, host GPU

Everything below was run on this machine today. Anything not run says
**NOT MEASURED** — there are no estimates presented as measurements.

## Host gate — measured

| Step | Command | Exit code | Result |
|------|---------|-----------|--------|
| assembleDebug | `gradle :app:assembleDebug --no-daemon` | 0 | APK 15,295,825 bytes |
| testDebugUnitTest | `gradle :app:testDebugUnitTest --no-daemon` | 0 | 27 suites, 169 tests, 0 failures |
| lintDebug | `gradle :app:lintDebug --no-daemon` | 0 | BUILD SUCCESSFUL |
| Rust tests | `cargo test --workspace --release` (in `rust/`) | 0 | 138 tests passed |
| Rust Android libs | `scripts/build-rust-android.ps1` | 0 | 3 ABIs, SONAME `libmotocross_ffi.so`, spike OK |
| Fidelity gate | `node tools/fidelity/gate.cjs` | 0 | 12/12 models pass (2+ https sources, proves non-empty) |

## Device smoke — measured

| Step | Command | Result |
|------|---------|--------|
| Install | `smoke.ps1 -ApkPath app/build/outputs/apk/debug/app-debug.apk` | SMOKE TEST PASSED, exit 0 |
| Launch | `am start -n com.oemcluster.pro/.MainActivity` | window focused, app process alive |
| Crash check | `logcat` filter FATAL / UnsatisfiedLinkError | 0 lines |
| Screenshot | `screencap` -> `docs/evidence/v6-engine/smoke-v6.0.0.png` | 2400x1080, real content (dark theme, 2.3 % bright pixels) |

The debug APK is not the shipped build: the release APK is produced and signed
by CI on the tag. The smoke test proves the merged code boots, the native
libraries load and the UI renders.

## Cold start — measured, but not a device number

`tools/measure/coldstart.ps1` on the emulator, debug build, host under load:

| Run | Status | TotalTime | WaitTime |
|-----|--------|-----------|----------|
| 1 | timeout | not reported | 16,254 ms |

`am start -W` gives up after 5 s and prints `Status: timeout` when the first
frame is slower than that. On this emulator (software-adjacent rendering,
minimized window, concurrent Gradle builds on the host) the app exceeded it.
**This says nothing about a real phone.** Release-build cold start p50/p95 on a
reference device is **NOT MEASURED**; run the same script with `-Runs 10` on the
phone and paste the table here.

## Frame timing — measured on the emulator only, not usable as a device metric

`dumpsys gfxinfo com.oemcluster.pro` after several minutes of running:

| Metric | Value |
|--------|-------|
| Total frames rendered | 261 |
| Janky frames | 246 (94.25 %) |
| 50th percentile | 200 ms |
| 90th percentile | 900 ms |
| 50th gpu percentile | 17 ms |

The emulator's window was minimized and the host was building at the same time;
94 % jank is an emulator artifact, not a cluster cost. The cluster frame budget
on a real device (target: 8.3 ms at 120 Hz) is **NOT MEASURED**. Run
`tools/measure/frames.ps1` on the reference phone for a number that means
something.

## What this file does not claim

- No real-device cold-start or frame-time measurement exists yet.
- No 60-minute parity ride (A3), no arm64 per-step budget (A4), no 10-minute
  persistence run (A6) — those stay on the reference phone, as v5.11.0
  already recorded.
- The Rust step cost table from the admin panel is **NOT MEASURED** on device.
