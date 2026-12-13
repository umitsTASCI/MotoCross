# T01 evidence — pure-Rust NativeActivity shell

Ticket: **T01 — Rust workspace + NativeActivity iskeleti**
Date: **2026-12-11**
Branch: `v7-rust`, worktree `C:\Users\hp\MotoCross-v7`
Base: `v6.0.1` (`ed8a3ec`)

## Environment

- Windows host, Rust **1.100.1** `stable-x86_64-pc-windows-msvc`
- Android SDK platform `android-35`
- NDK **27.0.12077973**, build-tools **35.0.0**
- JDK 11 (`jar`, `apksigner`)
- Emulator `Medium_Phone_API_36.1`: API **36**, ABI **x86_64**,
  `Android Emulator OpenGL ES Translator (Google SwiftShader)`, GLES 3.0

The MSVC host is used because the GNU host's old `C:\MinGW\bin\dlltool.exe`
cannot create 64-bit import libraries for the `jni`/`getrandom` host build
dependencies (`Invalid bfd target`). The Android target still compiles with
the NDK's clang.

## Commands and exits

| Command | Exit |
| --- | --- |
| `cargo fmt --all -- --check` | 0 |
| `cargo test --workspace` | 0 (140 tests: 2 app + 104 core + 8 + 11 + 15) |
| `cargo clippy --workspace --all-targets -- -D warnings` | 0 |
| `cargo ndk -t x86_64 -P 26 clippy -p motocross-app -- -D warnings` | 0 |
| `cargo ndk -t arm64-v8a -P 26 build -p motocross-app` | 0 |
| `powershell -File scripts/build-v7-apk.ps1 -Abi x86_64` | 0 |
| `adb install -r ...debug.apk` | 0 |
| `adb shell am start -W -n com.oemcluster.pro/android.app.NativeActivity` | 0 |

Raw filtered command output: `build.txt`, `aarch64-build.txt`,
`clippy-android.txt`, `tests.txt`.

The aarch64 debug `.so` is 156,868,344 bytes,
SHA-256 `b4da5b0e57d383198a0344ffae766565f3ad1432c6f794542ad073881f781d0f`.
This is an unstripped debug artifact; the release packaging ticket strips it.

## APK

```text
path: rust/target/v7-apk/MotoCross-v7.0.0-debug.apk
size: 39,096,765 bytes
sha256: 9a7e3e0b285ced353d2885481bd705702aeda596fc60bbb9e5fcdaf29b3bd6b2
package: com.oemcluster.pro
versionCode: 70000
versionName: 7.0.0
minSdkVersion: 26
targetSdkVersion: 35
launchable-activity: android.app.NativeActivity
native-code: x86_64
```

APK entries:

```text
AndroidManifest.xml
resources.arsc
lib/x86_64/libmotocross_app.so
```

`classes.dex` count: **0**. The manifest declares
`android:hasCode="false"` and contains no Kotlin/Java application class.
`badging.txt`, `entries.txt` and `signature.txt` are captured from this APK.
Debug certificate SHA-256:
`60dc7e67b3dfe7d0dc3095961cf3c7273540d3124ae018e0b78a3015419b22c8`.

## Runtime

Logcat (`logcat-first-frame.txt`, PID 5379):

```text
nativeloader: Load .../lib/x86_64/libmotocross_app.so ... ok
motocross_app::platform: android_main: MotoCross v7 NativeActivity
motocross_app::platform: InitWindow
motocross_app::platform: adapter: ... SwiftShader ... backend: Gl
motocross_app::platform: surface configured: 2400x1080 Bgra8Unorm
motocross_app::platform: first frame presented: clear Color { r: 0.015, g: 0.02, b: 0.028, a: 1.0 }
```

`stability.txt`: PID `5379` before and after 10 seconds; crash-buffer
matches **0**. `foreground.txt`: `topResumedActivity` is
`com.oemcluster.pro/android.app.NativeActivity`.

The later gauge-presenter run (2026-12-13) is recorded in
`apk-gauge-presenter.txt`: the RACE bar rasterised at 2236x1170, was fitted to
2400x1080 and was presented on the same emulator. That file also documents the
GLES vertex-shader bug that produced a black frame and the fix.

## Screenshot

`emulator-first-frame.png`

- 2400 x 1080 PNG, 12,916 bytes
- SHA-256 `6d90e8c6351949adfe22b29d9be37904b73f5781604bbea2fcfe8a047485183b`
- 40,465 of 40,500 sampled pixels are dark (the clear frame); 35 are white
  system bars/antialiasing. The previous ANR-dialog screenshot was discarded.
- No emulator dialog is visible.
- The gauge-presenter capture is **not** committed: it reproduces the OEM
  gauge design, so only its dimensions, SHA-256 and pixel statistics live in
  `apk-gauge-presenter.txt`.

## Build path notes

- `cargo apk build`/`cargo-apk2` is not used. It cannot compile on the current
  Windows GNU host because its host build-dependencies reach the broken
  `dlltool`. The supported T01 path is the documented manual
  `cargo-ndk` + `aapt2` + `jar` + `zipalign` + `apksigner` pipeline.
- `scripts/build-v7-apk.ps1` is the Windows path;
  `scripts/build-v7-apk.sh` is the POSIX/CI path.
- `.github/workflows/rust-android.yml` packages the debug APK on Ubuntu. It
  was added in this ticket; its first hosted run happens when the branch is
  pushed.
- Version values live in `rust/Cargo.toml` (`7.0.0`) and are mirrored by the
  packaging scripts (`versionCode 70000`). The app has a test that asserts the
  package version and the NativeActivity manifest contract.
