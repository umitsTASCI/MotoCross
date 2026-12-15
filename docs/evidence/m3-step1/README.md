# M3 Step 1 evidence — 5-mode cockpit skeleton + SÜRÜŞ screen

Date: 2026-12-15
Branch: `v7-hybrid`
Commits: `829ab40` (tokens/fonts), `0688a56` (SÜRÜŞ screen),
`ee51f22` (shell + MainActivity wiring)

## What landed

- **Tokens/fonts**: Barlow Condensed + IBM Plex Sans/Mono (OFL),
  day/night high-contrast palettes, tabular numerals, ≥56 dp targets.
- **Shell**: `CockpitShell` — SÜRÜŞ / GARAJ / MOTOR / STÜDYO / SİSTEM on
  a left rail that auto-collapses to a thin handle in RIDE. GARAJ hosts
  the existing v6 app content; other modes are step-1 placeholders.
- **SÜRÜŞ**: segmented RPM/mode top strip, center Rust wgpu
  `SurfaceView` (BMW RACE bar), turn-by-turn overlay card (arrow +
  distance + maneuver; contextual summary when no route), fuel/clock
  left column, trip/odo/gear right column. Demo state until the
  sensor step.

## Commands and exits

| Command | Exit |
| --- | --- |
| `.\gradlew.bat assembleDebug testDebugUnitTest` (JDK 17) | 0 |
| `cargo test --workspace` (MSVC default) | 0 |
| `aapt2 dump badging` INTERNET lines | 0 (manifest untouched) |
| Emulator `Medium_Phone_API_36.1`: install, launch, rail tap, GARAJ tap | pid stable, no FATAL |

First cold launch on the freshly booted emulator hit a process-attach
timeout (system killed the start); immediate relaunch succeeded
(`TotalTime 15386` cold, subsequent composition normal). Rust worker
presented the first BMW frame in 5.62 s (known emulator raster cost,
off the UI thread).

## Screencap evidence (2400x1080)

- `ride.png`: SPORT pill, TRIP/YAKIT/km/h labels, BMW scale numbers
  (10–16) from the Rust surface; center region 119,881 near-white +
  13,530 red pixels (RACE bar present).
- `nav-crop.png`: overlay card reads "Sonraki viraj · 180 m" /
  "ORT 71 km/h" (contextual branch, no route).
- `rail-expanded.png`: rail labels SURUS/GARAJ/MOTOR visible after
  tapping the collapsed handle.
- `garage.png`: mode switch to GARAJ shows the existing v6 content
  (MOTOCROSS onboarding, "internet izni yok" line).

Logcat: `motocross_jni 7.0.0 ok`, `RustBridge hazır=true`,
`first frame presented in 5.62s (surface worker)`, zero FATAL.
