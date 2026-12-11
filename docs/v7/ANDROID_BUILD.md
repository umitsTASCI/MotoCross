# Building the v7 Android APK without Gradle

MotoCross v7 is a pure-Rust Android application. There is no Kotlin or Java
application class, no Compose UI, and no Gradle `app` module in the v7 build.
Android launches the framework's `android.app.NativeActivity`, which loads
`libmotocross_app.so` and calls the exported Rust `android_main`.

The packaging script performs the four jobs Gradle's Android plugin would
otherwise do:

1. `cargo ndk` compiles the `motocross-app` cdylib for each ABI.
2. `aapt2 link` builds `AndroidManifest.xml` and injects the version.
3. `jar` adds the native libraries and `zipalign` aligns the APK.
4. `apksigner` signs it with the debug key.

## Prerequisites

- Android SDK with API 35 platform: `platforms;android-35`
- NDK **27.0.12077973**
- Build tools **35.0.0** (`aapt2`, `zipalign`, `apksigner`)
- JDK 11 or newer (`jar`, `apksigner`)
- Rust with the Android targets:
  - `aarch64-linux-android`
  - `armv7-linux-androideabi`
  - `x86_64-linux-android`
- `cargo-ndk` 4.x
- On Windows, the **MSVC** Rust host toolchain
  (`stable-x86_64-pc-windows-msvc`).

The MSVC host is required on Windows because `jni`/`getrandom` host build
dependencies call `dlltool` when compiled by the GNU host. The old 32-bit
`C:\MinGW\bin\dlltool.exe` cannot emit 64-bit import libraries:

```text
dlltool.exe: Can't create .lib file: ... Invalid bfd target
```

The MSVC host uses `link.exe` instead. The Android target itself still uses
the NDK's clang; only host build scripts change toolchain.

## Build

From the repository root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass `
  -File scripts/build-v7-apk.ps1 -Abi x86_64,arm64-v8a
```

The script sets `RUSTUP_TOOLCHAIN` to the MSVC host when it is installed,
passes `-P 26` to cargo-ndk, and writes:

```text
rust/target/v7-apk/MotoCross-v7.0.0-debug.apk
```

For a release-profile build (still debug-signed here; release signing is the
release ticket's job):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass `
  -File scripts/build-v7-apk.ps1 -Abi arm64-v8a,x86_64 -Release
```

`-Install` additionally runs `adb install -r` and starts the activity.

## Install and verify

```powershell
adb install -r rust\target\v7-apk\MotoCross-v7.0.0-debug.apk
adb logcat -c
adb shell am force-stop com.oemcluster.pro
adb shell am start -W -n com.oemcluster.pro/android.app.NativeActivity
adb logcat -d | Select-String "motocross|android_main|first frame|FATAL"
```

Expected logcat lines:

```text
motocross_app::platform: android_main: MotoCross v7 NativeActivity
motocross_app::platform: surface configured: 2400x1080 Bgra8Unorm
motocross_app::platform: first frame presented: clear Color { ... }
```

Package metadata:

```powershell
aapt2 dump badging rust\target\v7-apk\MotoCross-v7.0.0-debug.apk
jar tf rust\target\v7-apk\MotoCross-v7.0.0-debug.apk | Select-String "classes.dex|lib/"
```

Expected:

```text
package: name='com.oemcluster.pro' versionCode='70000' versionName='7.0.0'
launchable-activity: name='android.app.NativeActivity'
native-code: 'arm64-v8a' 'x86_64'
lib/arm64-v8a/libmotocross_app.so
lib/x86_64/libmotocross_app.so
```

There is **no `classes.dex`**; `android:hasCode="false"` in the manifest is the
matching declaration.

## Linux and CI

The POSIX equivalent is `scripts/build-v7-apk.sh`:

```bash
bash scripts/build-v7-apk.sh --abi x86_64,arm64-v8a
```

It resolves the SDK/NDK, creates a debug keystore when one is missing, and
runs the same four packaging stages. `.github/workflows/rust-android.yml`
installs JDK 17, Android API 35, build-tools 35.0.0 and NDK 27.0.12077973,
then uploads the debug APK as an artifact.

## Why not `cargo-apk2`?

`cargo-apk2` was tried first and cannot compile on this Windows GNU host: its
own host build-dependency tree reaches the same broken `dlltool`. The manual
`cargo-ndk` path is deterministic, uses the same Android SDK tools Gradle
uses, and does not add a Kotlin bootstrap. The script is the documented
alternative for the T01 gate.

## Emulator proof

The T01 evidence in `docs/evidence/t01/` was captured on
`Medium_Phone_API_36.1` (API 36, x86_64, SwiftShader GLES 3.0):

- `emulator-first-frame.png` — clean 2400 x 1080 dark first frame
- `logcat-first-frame.txt` — `android_main`, surface, first frame
- `badging.txt`, `entries.txt`, `signature.txt`
- `stability.txt` — same PID before and after 10 s, empty crash buffer
- `build.txt`, `aarch64-build.txt`, `clippy-android.txt`, `tests.txt`

The exact commit and hashes are recorded in
`docs/evidence/t01/README.md`.
