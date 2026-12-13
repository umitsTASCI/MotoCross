## 🏍️ MotoCross (`OEM-Cluster Pro`) v__VERSION__ — the Rust preview

**The Android app is now written in Rust end to end: one `NativeActivity`, no Kotlin UI, no `classes.dex`, no Gradle in the APK path. One screen is measured against its OEM reference; the other 402 catalog entries have no screen yet. This is a preview of the rewrite, not the feature-complete v7.**

---

### What actually runs in this APK

- **Pure Rust, no JVM UI.** `android:hasCode="false"`; `lib/<abi>/libmotocross_app.so` is loaded by `android.app.NativeActivity`. `scripts/build-v7-apk.ps1` compiles with `cargo ndk`, links the manifest with `aapt2`, aligns and signs — no Gradle app module, and the script refuses to sign an APK that contains a `classes.dex`.
- **One screen: BMW S 1000 RR K67 RACE bar.** 634 measured primitives — the narrowing boomerang bar with the 8–16 red band, speed, gear, DTC column, lean arc, three lap chips and the clock — rendered deterministically on the CPU, then presented as one whole frame through `wgpu` (Vulkan or GLES; the presenter falls back to the clear colour if a frame cannot be built or uploaded).
- **Same composition everywhere.** The scene is authored in the OEM reference space (2236×1170) and resized **once** with Lanczos to the surface — the same whole-frame fit the desktop renderer uses. Nothing is cropped, so the panel and a screenshot show the same frame.
- **GPU readback is byte-identical to the CPU pixmap** on both Vulkan and GLES (tested in separate processes; one wgpu instance with both backends crashes this host's AMD driver, so the parity runs never share one).
- **No permissions at all.** The manifest declares no `uses-permission` — no `INTERNET`, no storage, no location. Accelerometer, gyroscope and GPS appear only as optional `uses-feature` entries for later telemetry work. `allowBackup="false"`.
- **Build facts:** `com.oemcluster.pro`, versionCode `70000`, versionName `7.0.0`, minSdk 26, targetSdk 35, Rust workspace 7.0.0.
- **Catalog data:** 307 OEM clusters + 96 studio designs = 403 records, exported from v6 and covered by tests (`catalog_counts`, unique IDs). There is no UI in front of them yet.

### Measured, not rounded

The RACE bar is measured against the HMI Gallery OEM frame (2236×1170, SHA-256 `72282c9e…`), full frame to full frame:

| Pair | SSIM | ΔE76 mean | ΔE76 p95 | Verdict |
| --- | ---: | ---: | ---: | --- |
| v6 capture, 2400×1080 | 0.523953 | 22.7516 | 91.8696 | FAIL |
| v7 artifact, 2400×1080 | 0.713975 | 8.7056 | 59.9170 | FAIL |
| v7 native, 2236×1170 | 0.714019 | 8.7112 | 60.9075 | FAIL |

- That is `+0.190022` SSIM and `−14.0460` mean ΔE, and still **FAIL**: the ledger requires `SSIM ≥ 0.90`, and only the ΔE mean is inside its threshold. The numbers are not rounded and the row is not promoted.
- The `SSIM ≥ 0.98` target of the original ticket is **withdrawn, not met**. `docs/evidence/t05/ceiling.txt` measures why: a flat image carrying the reference's own local means scores `0.753803`, and the reference against itself shifted by one pixel scores `0.874874`. `0.98` describes the photographed panel's dither field and its exact sub-pixel registration, not something a clean render can reach. The record lives in `PARITY.md` → “T05 deviation record (2026-12-13)”.
- Known, documented gaps: the number row needs a horizontal glyph scale (OEM glyphs ~1.76× wider), the power-band weave phase is unrecoverable from the press frame, the red fan is a flat mass instead of tapered radial spokes, and the lap chips are rectangular instead of clipped.

### A / B / C — the honest count

| Letter | Meaning | v7.0.0 |
| --- | --- | ---: |
| **A** | clusters measured pixel-identical to their OEM reference | **0 / 403** |
| **B** | clusters that open and render | **1 / 403** (the RACE bar) |
| **C** | clusters that crash or fail to render | **0**, measured only on that one screen |

`C = 0` is not a boast: the surface that could fail on the other 402 records does not exist yet, so it is not a measured guarantee for them.

### What this build does not have

- **402 of 403 screens**, the 5-mode shell, the gauge studio (96/96 axes, 35/35 sections, 7/7 groups, 19 layer kinds, 0.1 px inspector, 800% zoom), rider telemetry from sensors, ride recording, import/export. Those are T06–T21 in the delivery plan and they are not in this APK.
- **No device run and no frame-rate claim.** The only Android run so far is an x86_64 emulator with SwiftShader (software GL), using a stripped single-ABI test APK; its first raster takes 2.6 s because the CPU is emulated. The 120 Hz / p99 < 8.3 ms item moved to T20 and no fps number is claimed here.
- **No release signing key.** Release builds require a keystore that is not present, so any APK built today is debug-signed. A debug-signed APK **cannot install over v6.0.1**; see below.

### Upgrade and rollback

- v7 stores **nothing** on disk yet; it never opens the v6 `cluster_document`, so v6 data is untouched. Details: `docs/MIGRATION-v7.md`.
- v7 debug builds use the debug key, so they do not upgrade v6 in place. Uninstall the v7 preview (or v6), then install the build you want. Steps and the signing-key rule: `docs/ROLLBACK.md`.
- There is **no file-based export** of the v6 cluster document yet — `.mcbackup` arrives with T18. Keep v6 installed if the data matters, or rely on Android's own backup (v6 declares `allowBackup="true"` with backup rules).

### For maintainers

- Ledger: `PARITY.md`. Evidence: `docs/evidence/t05/`, `docs/evidence/t01/apk-gauge-presenter.txt`.
- Build: `powershell -ExecutionPolicy Bypass -File scripts/build-v7-apk.ps1 -Abi arm64-v8a,armeabi-v7a,x86_64 -Release`.
- This release is **gated**: v7.0.0 is not published until a release keystore, three ABIs and T06–T21 land. See `docs/adr/0005-release-gate.md`.
