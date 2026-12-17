# Security & Privacy Policy (`MotoCross v7.0.0`)

## 1. Zero-Network Privacy Guarantee

MotoCross (`com.oemcluster.pro`) is engineered as a **100% offline** motorcycle telemetry cockpit.

- **No `INTERNET` permission:** `app/src/main/AndroidManifest.xml` does not request `android.permission.INTERNET` or `ACCESS_NETWORK_STATE`.
- **Automated enforcement:** Every APK build is verified with `aapt2 dump permissions` (`INTERNET_COUNT = 0`) and `SecurityAuditTest`.
- **Zero telemetry exfiltration:** Ride logs, GPX tracks, vehicle mechanical profiles, ICE medical/contact cards, and custom gauge `.mcgauge` / `.mcbackup` files stay on-device unless explicitly exported by the user via Android Storage Access Framework (SAF).

## 2. Android Permission Matrix

| Permission / Feature | Purpose | Crash-Safe Behavior if Denied |
|---|---|---|
| `INTERNET` | **NOT REQUESTED (`0` occurrences)** | Offline by design |
| `HIGH_SAMPLING_RATE_SENSORS` | 400 Hz accelerometer & gyroscope fusion for EKF lean/pitch | Falls back gracefully without crash |
| `ACCESS_FINE_LOCATION` / `COARSE` | 10 Hz GNSS Doppler speed, GPX blind-corner radar & lap timing | Simulation & drivetrain speed modes remain active |
| `RECORD_AUDIO` | Optional 48 kHz acoustic FFT/HPS engine RPM estimation | ECU/simulator & playback audio stay functional |
| `WAKE_LOCK` & `VIBRATE` | Keep TFT cockpit awake on handlebar mounts & deliver mechanical haptics | Screen & visual HUD degrade safely |

## 3. Native Memory-Safety Architecture

- **Safe Rust Domains (`#![forbid(unsafe_code)]`):** `motocross-core`, `motocross-sim`, `motocross-audio`, `motocross-render`, and `motocross-gauges` strictly forbid `unsafe` Rust code at the compiler level.
- **Audited FFI / JNI Seams:** `motocross-ffi` (`#![deny(unsafe_op_in_unsafe_fn)]`) and `motocross-jni` (`#![deny(unsafe_op_in_unsafe_fn)]`, `#![deny(clippy::undocumented_unsafe_blocks)]`) validate handle magic numbers, reject null/short buffers, sanitize NaN/Inf inputs, and require an explicit `// SAFETY:` justification on every `unsafe` block.

## 4. Reporting a Vulnerability

If you discover a security issue, native crash (JNI/NDK memory fault), or unintended permission/privacy regression:

1. **Do not** disclose sensitive exploit details publicly in an open issue if user data or device safety is affected.
2. Contact the maintainer (**Ümit Samet Taşçı / `ustlabs`**) via GitHub profile security contact or open a minimal private advisory via **GitHub Security Advisories** on `umitsTASCI/MotoCross`.
3. Include your app `versionName`/`versionCode`, Android API level, device ABI (`arm64-v8a` / `x86_64`), and relevant `adb logcat` crash traces.
