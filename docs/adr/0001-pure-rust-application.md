# ADR 0001 — The Android application is pure Rust

- **Status:** Accepted — implemented in T01 (2026-12-11)
- **Recorded:** 2026-12-13
- **Related:** `docs/adr/0002-nativeactivity-cpu-raster-wgpu-presenter.md`, `docs/evidence/t01/`

## Context

v6 is a Kotlin/Compose application with a C++20 NDK core and a Rust engine
behind a JNI bridge (`motocross-ffi`). The owner's requirement for v7 is that
the application itself — not just the engine — is written in Rust: “tamamen rust
olacak uygulamam”. A Kotlin UI with a Rust core would satisfy neither the letter
nor the intent.

The only documented exception was a ~30-line Kotlin bootstrap if Android's
NativeActivity path could not be made to work. That gate passed in T01; the
fallback was not needed and no Kotlin exists in the v7 app path.

## Decision

The v7 Android app is a single Rust `cdylib` loaded by
`android.app.NativeActivity`:

- `<application android:hasCode="false">`, no `classes.dex`, no Kotlin, no Java,
  no AndroidX, no Compose.
- `android-activity 0.6` owns the native activity lifecycle; `wgpu` owns the
  surface; `cosmic-text`/`swash` own text shaping; `taffy`/`lyon` own layout and
  geometry.
- Packaging is Gradle-free: `scripts/build-v7-apk.ps1` runs `cargo ndk`,
  `aapt2 link`, `jar`, `zipalign` and `apksigner`, and refuses to sign an APK
  that contains a `classes.dex`.

## Consequences

- No AndroidX libraries: lifecycle, configuration changes, insets, focus,
  accessibility and back handling are ours to implement and test. TalkBack
  support is therefore a real T20 work item, not a free Compose feature.
- Android interaction is limited to NDK APIs and Rust crates; a new platform
  feature means new Rust code or a JNI bridge, never a Kotlin drop-in.
- The APK is small and has no JVM startup path; the debug APK is dominated by
  the unstripped `.so`.
- Debugging is `logcat` plus Rust logs (`android_logger`), with no Android
  Studio layout inspector.
- The toolchain constraint is real: host builds need the MSVC Rust toolchain
  (the GNU `dlltool` path fails), and the NDK version is pinned.

## Alternatives considered

- **Kotlin UI + Rust core (v6 shape).** Rejected: it is what v7 replaces.
- **Thin Kotlin bootstrap + Rust everything else.** Kept only as the documented
  fallback; not used.
- **A game engine (Bevy, Fyrox).** Rejected: a full render loop, asset pipeline
  and ECS for a gauge cluster adds weight and makes deterministic pixmaps
  harder.
- **`cargo-apk2`.** Rejected: its host build dependencies call the old MinGW
  `dlltool` on this host and cannot compile; the PowerShell packager does the
  same four steps without it.
