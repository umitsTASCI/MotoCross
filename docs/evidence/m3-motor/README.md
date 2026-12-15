# M3 Step 2 evidence — MOTOR what-if screen

Date: 2026-12-15
Branch: `v7-hybrid`
Commits: JNI what-if (`motocross-jni`), MOTOR UI (`EngineScreen`)

## What landed

- Rust `what_if` in `motocross-jni` (mirrors
  `BikeMechanicalProfile.theoreticalSpeedKmh`): per-gear redline speeds,
  top-speed delta, wheel-torque delta, cruise RPM at 100/120 km/h,
  chain-link delta approximation. Host unit tests pin the KTM-case
  numbers (top 161.3 km/h at 13/45 test constants, torque −7.14% at 14T).
- `EngineCalc.kt` JNI bridge + `EngineScreen.kt`: glove-friendly
  steppers (ÖN/ARKA DİŞLİ), tire preset chips, live results against the
  selected profile's stock gearing. Default profile resolved from
  `BikePresetCatalog` (first preset with ≥5 gears): KTM 390 Duke (Gen 2).

## Emulator proof (Medium_Phone_API_36.1)

| Shot | Content |
| --- | --- |
| `motor.png` | MOTOR screen at stock 15T/45T: top speed 166.8 km/h (+0.0%), gear table V1 52.5 … V6 166.8, tire presets |
| `motor-16t.png` | after tapping front +1 (16T): top speed 177.9 km/h (+6.7%), V5 row 146.5 → 156.3 |

Both OCR-verified. No "hesap köprüsü yüklenemedi" fallback path taken;
process stable, zero FATAL in logcat.

## Commands and exits

| Command | Exit |
| --- | --- |
| `cargo test -p motocross-jni` | 0 |
| `cargo ndk -t x86_64 build --release -p motocross-jni` | 0 (symbol `Java_…_EngineCalc_nativeWhatIf` verified in .so) |
| `.\gradlew.bat assembleDebug testDebugUnitTest` | 0 |
