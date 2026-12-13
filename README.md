> [!IMPORTANT]
> **v7 status (2026-12-13): the Rust rewrite is a preview, not this release.**
> The default branch still ships the v6 Kotlin/Compose app described below. The
> v7 rewrite lives on the `v7-rust` branch under `rust/`: a pure-Rust
> `NativeActivity` app with one measured screen (BMW S 1000 RR K67 RACE bar,
> `A = 0 / 403`, `B = 1 / 403`), no Kotlin UI, no `classes.dex`, debug-signed,
> and **not released**. Measurements: [`PARITY.md`](PARITY.md). Release gate
> and blockers: [`docs/adr/0005-release-gate.md`](docs/adr/0005-release-gate.md).
> Everything below this banner describes v6 unless it says otherwise.

<div align="center">

<img src="docs/motocross-banner.svg" alt="MotoCross — OEM-Cluster Pro Banner" width="100%" />

# 🏍️ MotoCross (`OEM-Cluster Pro`)
### 100% Authentic Motorcycle Instrument Cluster Simulator (307 Models), 400 Hz C++20 NDK Sensor Fusion, Virtual ECU Telemetry Engine & Wheelie Analyzer

[![Android APK Build](https://img.shields.io/github/actions/workflow/status/umitsTASCI/MotoCross/android-apk.yml?branch=main&style=for-the-badge&logo=android&label=APK%20BUILD&color=00E676)](https://github.com/umitsTASCI/MotoCross/actions)
[![Download Latest APK](https://img.shields.io/github/v/release/umitsTASCI/MotoCross?style=for-the-badge&logo=github&label=DOWNLOAD%20APK&color=FF6600)](https://github.com/umitsTASCI/MotoCross/releases/latest)
[![Platform](https://img.shields.io/badge/ANDROID-8.0%20--%2015%2B%20(API%2026--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#)
[![Engine](https://img.shields.io/badge/NDK%20CORE-C%2B%2B20%20%E2%80%A2%20400%20Hz%20EKF-00E5FF?style=for-the-badge&logo=cplusplus&logoColor=white)](#)
[![Render](https://img.shields.io/badge/RENDER-120%20FPS%20CANVAS-FFD600?style=for-the-badge)](#)
[![Models](https://img.shields.io/badge/OEM%20CLUSTERS-307%20MODELS%20%E2%80%A2%2032%20BRANDS-FF1744?style=for-the-badge)](#)
[![Developer](https://img.shields.io/badge/DEVELOPER-USTLABS-FF6A00?style=for-the-badge)](#)

</div>

---

## 🧪 v6.0.1 — The Rust Engine Is the Engine

- **Release builds run on Rust.** `mc_engine_step`, telemetry and the cluster bridge come from `motocross-ffi`; C++20 is the debug fallback selected at compile time by `MOTOCROSS_RUST_ENGINE`. The 46-double telemetry pack and the 32-double cluster packet are unchanged, so the screens look the same and only the compute path moved.
- **"Full Rust" means what it says.** Engine, telemetry, cluster and builder math are Rust; the Android UI is Compose/Kotlin. The README will not call the UI Rust.
- **Twelve flagship clusters now carry sources.** `docs/refs/` holds KTM 390 Duke Gen3, Yamaha YZF-R1, Honda CBR1000RR-R SP, Ducati Panigale V4 Evo, Kawasaki ZX-10R, BMW S 1000 RR, BMW R 1300 GS, BMW R nineT, Aprilia RSV4 Factory, Triumph Street Triple 765 RS, Yamaha Ténéré 700 Raid and Suzuki Hayabusa Gen3, each with a manifest of at least two live OEM or press sources and a measurements file. `node tools/fidelity/gate.cjs` fails if a source is missing, proves nothing, or a model has fewer than two.
- **The status vocabulary is honest.** `FidelityStatus` is `VERIFIED_SPEC / ESTIMATED / REFERANS_YOK / DIVERGED`. `VERIFIED_SPEC` needs two sources **and** measurable values traced to them; `ESTIMATED` marks geometry that was not traced (full-TFT dashes with no analog dial); everything outside the twelve stays `REFERANS-YOK`. No model is called "birebir" without a source.
- **Evidence is generated, not narrated.** `tools/fidelity/overlay.cjs` writes one reference table per model from the JSON in this repo. There are no invented section numbers, page numbers or error metrics — an unknown value is shown as unknown.
- **The shell is on design tokens.** Header, navigation, tab strip, panels and shared helpers read `McTheme`; 246 `CcColors` references and 18 raw hex colours are gone from `ControlCenterScreen.kt`, and `DesignTokenGuardTest` keeps them out. The tab bodies still contain `dp`/`sp` literals — that is the next step, and it is not claimed as finished.
- **The Custom Studio is reachable from the control centre** (`ControlCenterScreen.kt` → `StudioSection`), not a mock-up.

---

## 🧪 v5.11.0 — The Second Engine Runs Beside the First

- **Nothing changes on screen — and that is the release.** The cluster you see is still the one v5.10.0 drew, produced by the same C++20 400 Hz engine. v5.11.0 builds the machinery that proves the Rust port is faithful, and keeps it invisible.
- **Shadow mode runs both engines on the same frame.** With a hidden admin flag on, a second `mc_engine_step` follows the 120 Hz C++ tick with the same timestamp, `dt`, speed, accel, lean, pitch and acoustic values. The two 46-slot packs are compared after a 2.0 s warm-up; every difference lands in a 16-double ring, a per-slot histogram and an exportable CSV. The flag is off by default, lives in `motocross_admin_v1`, never enters the saved document, and clears with app data.
- **Flag off means zero Rust calls — and it is a number you can read.** Every `mc_*` entry point goes through one gate (`shadowSessionOpenLocked`), the handle is created on the first frame with the flag on and destroyed the moment it turns off, and `shadow_mc_calls_total` is published in the panel. The 400 Hz IMU path never touches Rust.
- **The frozen 46-slot contract stays frozen.** Cluster state — coolant, fuel, odometer, telltales, backlight — travels in a separate 32-double packet with its own `MC_CLUSTER_API_VERSION`; `mc_engine_step` still writes exactly 46 doubles and a short buffer returns an error before writing.
- **Golden replay parity is a gate, not a claim.** `tools/parity` replays 24 000 steps (600 CSV rows) through the real C++ engine and the Rust engine and diffs 14 columns — rpm ±1, gear and shift-light state exact, lambda at the golden's printed resolution. This build: **0 differing cells**. A negative test proves the harness fails when a single cell is disturbed.
- **It caught one before release.** `peak_hold_rpm` drifted on 22 of 600 rows (up to 1190 rpm): C++ refreshes the 1.8 s peak-hold timer on every upshift, Rust did not — and `peak_hold` is telemetry slot 6, a parity slot. Rust now mirrors the semantics, the golden was regenerated deliberately (that column only), and the gate is clean.
- **The release APK could not boot before this.** The Rust library carried no `SONAME`, so CMake linked it by absolute path and `DT_NEEDED` contained `C:/Users/.../libmotocross_ffi.so`; on the device the library failed to load and the app died in `onCreate`. The build script now passes `-Wl,-soname,libmotocross_ffi.so` and verifies all three ABIs with `llvm-readelf`; CMake links by name and CI runs the same check.
- **A missing native library is no longer a crash.** `NativeCallGuard` wraps the JNI entry points: if the library cannot load, sensor ingestion and the cluster read return neutral values and the app keeps running on the C++ path instead of throwing `UnsatisfiedLinkError` on the main thread.
- **Proof on this machine.** 138 Rust tests, clippy `-D warnings`, `cargo fmt --check`; 151 JVM tests, lint and `assembleRelease` (R8 + signed APK, `versionCode` 51100) green; both `.so` files load on an x86_64 emulator. The 60-minute parity ride (A3), the arm64 step budget (A4) and the 10-minute persistence run (A6) stay on the reference phone — see [`docs/SHADOW_MODE_QA.md`](docs/SHADOW_MODE_QA.md) for the evidence table, including what is still unmeasured.
- **No schema change.** The persisted document, its keys and the backup rules are compatible with v5.10.0, so an in-place update keeps the garage, odometers, trips and records.

---

## 🚀 v5.10.0 — The Cold Start Speaks Every Language

- **The ignition sequence is translated.** The USTlabs cold-start animation — its tagline, the "TORQUE CURVE · GEAR · SHIFT-LIGHT" line, the cluster/brand counters, "IGNITION SEQUENCE", "SYSTEM CHECK n%", "SYSTEM READY" and "TAP TO SKIP" — now comes from seven `LAUNCH_*` keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский instead of hardcoded English and Turkish.
- **The tachometer's green "ready" colour no longer compares a string.** It used to test the text against the literal `"SYSTEM READY"`, which would have silently stopped matching the moment that text was translated; the dial now takes a `ready` flag, so wording and colour cannot drift apart.
- **Counters are formatted, not concatenated.** The cluster and brand counts and the system-check percentage go through `String.format(Locale.US, …)`; `LocalizationQualityTest.everyPlaceholderSurvivesTranslation` fails the build if any language drops a `%d`.
- **The C++20 engine builds warning-free.** Four `-Wall -Wextra` warnings are gone: the unused `longitudinalJerkMs3` parameter and its JNI argument, the now-unused `jerkXMs3` local, and three dead fields (`upshiftDipDetected_`, `upshiftDipElapsedSec_`, `lastSpeedMs_`). No behaviour change — the shift detector still runs on `shiftCooldownSec_`.
- **The release tag and APK filename are derived from the build.** CI reads `versionCode`/`versionName`, refuses a `versionCode` that is not `major*10000+minor*100+patch`, refuses a `v*` tag that disagrees with `versionName`, and feeds the tag, release title, artifact name and APK filename — a version bump is one edit instead of four literals that can drift.
- **No schema change.** The persisted document, its keys and the backup rules are compatible with v5.9.19, so an in-place update keeps the garage, odometers, trips and records.

---

## 🧩 v5.9.18 — Every Component Name in Nine Languages

- **All 32 component names are translated.** Core readouts and data cards — "Speed", "Gear", "Digital RPM", "Shift LED", "Fuel", "Temp", "Range", "Odometer", "Trip A", "Clock", "Lean", "Battery", "Ride time", the 0-100 sprint, averages, peaks, power, torque, acceleration, wheelie timers and the GPS cards — come from thirty-two `BUILDER_WIDGET_*` keys in all nine languages.
- **The whole studio uses them.** The core and data component pickers, the free-placement selector, the body-off missing-readout warning and the drag readout all read `CustomGaugeWidget.localizedLabel(language)`, so no screen mixes translated controls with Turkish component names.
- **Türkçe is byte-identical.** Every TR value is the exact string the catalog's `label` returned in v5.9.17; the catalog keeps that Turkish label for internal use and the UI reads the catalogued one.
- **`BuilderLocalizationCoverageTest` counts the names too.** A `BUILDER_WIDGET_*` key that the builder never reads fails `gradle test`; `LocalizationQualityTest` treats `TRIP A`, `TRIP B` and `0-100` as international labels.
- **No rendering, layout or data change.** These are compiled labels; the garage, odometers and saved designs are untouched.

---

## 📝 v5.9.17 — The Studio's Text Speaks Nine Languages

- **The studio's prose now speaks nine languages.** Four explanatory notes — the palette introduction, the channel rule (AUTO follows the palette, a pinned channel survives), the hue-shift scope (accents only) and the gallery deletion rule — come from four `BUILDER_NOTE_*` keys in all nine languages.
- **The preview header and the dialog buttons follow.** "Live preview", the "drawn at 2.15:1" aspect line, "Cancel", "Save and select" and "Update" are catalogued as `BUILDER_PREVIEW_*` / `BUILDER_ACTION_*`, so the builder dialog no longer mixes translated controls with Turkish actions.
- **Türkçe is byte-identical.** Every TR value is the exact string v5.9.16 showed, so the reference screen did not move; the other eight languages read their own copy.
- **`BuilderLocalizationCoverageTest` counts the new keys too.** A catalogued `BUILDER_NOTE_*`, `BUILDER_PREVIEW_*` or `BUILDER_ACTION_*` key that the builder never reads fails `gradle test` before the release.
- **No rendering, layout or data change.** These are compiled labels; the garage, odometers and saved designs are untouched.

---

## 📐 v5.9.16 — Scale and Band Controls in Nine Languages

- **The scale-geometry and band controls are translated.** "Arc width", "scale rotation", "direction", "label step", "band thickness" and "accent tick" now come from six new `BUILDER_SCALE_*` / `BUILDER_BAND_*` keys in all nine languages. Every Turkish string is byte-identical to v5.9.15, so the TR screen did not move.
- **Their help lines survive the translation.** All six controls read `layoutHelp(key, language)`: the Turkish paragraph in TR (unchanged, still from `builderHelp`) and an English `layoutHelpEn` entry in the other eight languages — the same contract as the layout and body panels.
- **`BuilderLocalizationCoverageTest` now guards the new keys.** It fails the build if a `BUILDER_SCALE_*` / `BUILDER_BAND_*` key is catalogued but never read, if a `layoutHelp` key has no English copy, or if a Turkish help label went missing.
- **No rendering, layout or data change.** These are compiled labels; the garage, odometers and saved designs are untouched.

---

## 🔍 v5.9.15 — The Grab Box Follows the Digits

- **A large speed digit is grabbable along its whole width.** The free-placement hit box came from the component's `scalePercent` only, while `fontScalePercent` draws the speed and digital-RPM digits up to 150 % and the gear badge by +17.5 %. Touching the visible edge of an enlarged digit grabbed nothing, and the drag died on empty space.
- **The box grows exactly as the glyphs do.** `nearestFreeformWidget` multiplies the half extents by the same factor for `SPEED` and `RPM_DIGITAL` and by 35 % of the increase for `GEAR`; every data card keeps its box, so a bigger digit cannot steal a neighbouring card's touch.
- **`digitHitBoxesFollowTheFontScale` is the gate.** The test proves a touch just outside the 100 % box grabs the widget at 150 % for all three digit widgets, and still returns `null` for a data card.
- **No rendering, layout or data change.** Only the touch geometry moved; saved layouts, `CustomGaugeDetail`, the garage and odometers are untouched.

---

## ✋ v5.9.14 — A Haptic Grip and a Translation Gate

- **The studio answers when your finger grabs a component.** Dragging a component in the free-placement preview now fires one short haptic tick as the selection moves to the component under your finger. Empty space stays silent, so the tick also explains why nothing moves.
- **A new test locks the translation surface.** `BuilderLocalizationCoverageTest` reads `CustomGaugeBuilder.kt`: every `layoutHelp` key must have its English `layoutHelpEn` copy and its Turkish `builderHelp` label, and every catalogued `BUILDER_LAYOUT_*` / `BUILDER_BODY_*` key must actually be read by the builder. A forgotten copy or an orphaned key fails `gradle test` before the release.
- **Nothing else moves.** No persisted field, no renderer path, no cluster or engine change; the tick is the only runtime behaviour difference.

---

## 🧱 v5.9.13 — The Body Controls Speak Nine Languages

- **The texture, depth and panel controls are translated.** "Background texture", "panel bezel", "texture opacity", "edge glow", "panel edge line", "frame thickness", "header block", "bottom panel height" and "card spacing" now come from nine new `BUILDER_BODY_*` keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский. Every Turkish string is byte-identical to v5.9.12, and the Turkish help lines still appear because they are keyed by the unchanged Turkish label.
- **The chip values stay as they are.** Backdrop, bezel and panel-edge options are drawn from their enum short labels, so only the control titles needed translating; no saved design, palette or layout changes.
- **`LocalizationQualityTest` checks all nine keys** in every language: no missing key, no silent Turkish reuse and no Turkish-only letters.

---

## 🧭 v5.9.12 — Help That Survives Translation

- **A translated label no longer loses its explanation.** The builder's help lines are keyed by the Turkish label, so once the free-placement controls were translated the lookup stopped matching outside Türkçe and the paragraph vanished. The eleven catalogued controls now read `layoutHelp(key, language)`: the Turkish copy in TR (byte-identical to v5.9.11) and an English `layoutHelpEn` entry in the other eight languages.
- **The rule matches section help.** `sectionHelpEn` already served English copy until translated help exists; control help now follows the same contract, so a translated label never sits above a Turkish paragraph and the English text can be translated key by key later.
- **No rendering or data change.** The help lines are builder-only text; `CustomGaugeDetail`, the persisted document, the 307 clusters and the 400 Hz engine are untouched.

---

## 🗂️ v5.9.11 — Every Builder Label Now Comes From the Catalog

- **The free-placement and dial-geometry sections are translated.** The two switches of section 30 ("free placement" and "draw the body"), their descriptions, the manual start-angle switch, start angle, arc/ring radius, horizontal and vertical centre shift, and the footnote under them are now `BUILDER_LAYOUT_*` keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский. Eleven new keys; every Turkish string is identical to the previous build.
- **Turkish help lines are unchanged.** `builderHelp` is still keyed by the Turkish label, so the Turkish help paragraph under each slider appears exactly as before; the other eight languages show the translated label without a Turkish paragraph under it, the same rule the v5.9.10 layout sliders follow.
- **`LocalizationQualityTest` guards the new keys** in all nine languages — no missing key, no silent Turkish reuse, no Turkish-only letters.

---

## 🌍 v5.9.10 — The Layout Panel Speaks Every Language

- **The freeform layout panel is translated.** "Edited component", the drag hint, horizontal/vertical position, scale, rotation, skew, opacity and both reset buttons now come from the translation catalog in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский. They were the last hardcoded Turkish labels in the freeform layout block; the Turkish strings are unchanged.
- **"Place all automatically" now really resets.** It used to copy the current default grid into `widgetLayouts` and freeze that snapshot into the design. It now clears the saved placements, so every component falls back to the live `defaultWidgetLayouts` — the same contract the per-widget reset always had — and later grid improvements reach existing designs.
- **`LocalizationQualityTest` covers the ten new keys** in every language, with no Turkish fallback and no Turkish-only letters.

---

## 🧰 v5.9.9 — Maintenance Without a Behaviour Change

- **The gauge builder stops boxing its numbers.** All 28 numeric and colour state fields use `mutableIntStateOf` / `mutableLongStateOf`, and the two RPM doubles use `mutableDoubleStateOf`. The old `mutableStateOf(0)` allocated a boxed value on every slider move; the saved design and the rendered result are unchanged.
- **SharedPreferences writes go through the KTX editor.** Ten `edit().putX().apply()` chains in `AppLock`, `AdminSession`, `AppPreferencesRepository` and `BikeDatabaseRepository` became `edit { }` blocks with the same asynchronous apply semantics, and the update deep link uses `String.toUri()`.
- **CI pins the Gradle version this repository is verified with.** Wrapper and workflow move from 8.11.1 to 8.13, `actions/upload-artifact@v7` and `softprops/action-gh-release@v3` replace the last two Node 20 actions, and the signed build, lint gate and release-asset assertion stay as they are.
- **No schema change.** The persisted document, its keys and the backup rules remain compatible with v5.9.8, so an in-place update keeps the garage, odometers and records.

---

## 🎚️ v5.9.8 — Precision in the Drag and Above the Dock

- **A slow drag is no longer rounded to zero.** Each pointer event moved the layout by `roundToInt(delta)`; a 120 Hz touch stream delivers fractions of a percent, so eight 0.25 % events produced eight zeros and the component never moved. `CustomGaugeConfig.freeformDragStep` now rounds the visible step and carries the leftover into the next event — slow movement accumulates, fast drags keep the same snap, and the remainder resets on every drag start, end and cancel.
- **Body-off core readouts no longer hide under the dock.** With the body off, the gear digit on the bar forms sat at y = 64 % with a 10 %-tall box (bottom 74 %) while the data dock starts at 70–72.8 % depending on `dockHeightFactor`. `coreReadoutLayouts` pulls each core component up by its own drawn half-height and scale until its box ends above the dock, and leaves the default grid untouched when no data cards draw a dock.
- **The contract tests cover both.** `CustomGaugeLayoutTest` checks all four core readouts on all 12 forms at 70 % and 72.8 %, a missing dock meaning no movement, 8 × 0.25 % drags producing 2 % in both directions, and a fast 7.6 % drag still landing on 8.
- **CI moves off Node 20.** `actions/checkout@v5`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6` and `actions/upload-artifact@v5` replace the deprecated tags; Gradle 8.11.1, the lint gate and the APK signature checks are unchanged.

---

## 🧩 v5.9.7 — The Body Switches Off, the Readouts Stay

- **"GÖVDEYİ ÇİZ" now hides only the body.** Turning it off removed the arc, ticks, needle and band **and** the speed, gear and RPM digits with them, leaving a data dashboard with no speed on it. `drawCustomCoreReadouts` now places the four core components on the form's default grid, so the switch does exactly what its name says; a component you deselected is still not drawn.
- **A drag moves the component under your finger.** Freeform dragging used to move whichever component was selected last, so grabbing the speed digits could move the fuel card. `nearestFreeformWidget` tests each component's own hit box first — the speed digits, a 64 %-wide LED strip and an 18 % × 9u data card are very different targets — scaled by that component's `scalePercent`, then falls back to the nearest centre within 16 %. Empty space returns `null` and nothing moves.
- **28 data cards no longer pile up.** The default freeform grid used one fixed card size on three rows and overlapped once enough data components were selected. It now spans y 66–94 % in up to six columns and derives a card scale from the column/row pitch (`fitScale`, 40–100 %), so the default arrangement stays legible at any density. A saved layout is never rescaled.
- **The preview shows what you hold.** A crosshair marks the selected component's centre, because the drag target follows the finger rather than the selection.
- **The "off" warning covers every core readout.** `CustomGaugeConfig.hiddenCoreReadouts` lists all four core components; before, turning gear off was silent while only speed and RPM were named.
- **`CustomGaugeLayoutTest`** locks the three promises: every selected component gets exactly one grid slot, no two default data cards intersect on any of the 12 forms, and every component has a positive hit box (the LED strip is grabbable from its end).
- **`GaugeSpeedRpmContractTest`** walks the 12 OEM geometry entry points and fails the build if one of them reaches neither `speedValue` nor an RPM read — every cluster style has to show both.
- **Code health.** Two `StateFlow.value`-in-composition lint errors fixed with `remember`, `SDK_INT` guards that could never be false at minSdk 26 removed, four unused colours and an unused string deleted, `CcTextFieldColors` → `ccTextFieldColors`, and **`gradle lintDebug` now runs in CI** before the release build — a lint error blocks a publish instead of shipping.

---

## 🔐 v5.9.6 — The Control Center Asks for a PIN

- **The settings lock leaves the cluster alone.** Pick a 4–8 digit PIN in Settings → USTLABS; the control center — garage, settings, odometer reset — asks for it, while the live speed/RPM cluster stays on screen. The lock re-arms whenever the app goes to the background.
- **The PIN is never stored as text.** A 16-byte random salt and 120 000 rounds of PBKDF2-HMAC-SHA256 live in their own `motocross_lock_v1` preferences file, outside `cluster_document`: no schema bump, no PIN in a backup, and the diagnostics panel keeps its own lock. It is a steering lock, not a vault — root access or Android's clear-data always wins locally, and the app says so.
- **Wrong attempts cost time.** Five failures wait 30 seconds, ten wait 5 minutes, fifteen wait 15 minutes; a guess made during the wait never reaches the hash.
- **"I forgot the PIN" does not wipe your garage.** It asks the device's own screen lock and only then removes the lock; without a device screen lock the app points at Android's clear-data screen rather than inventing a weaker path.
- **`AppLockPolicyTest`** locks the PIN format, the three lockout steps, the `mm:ss` countdown, the reboot-stale deadline and the private prefs file name; `AppLock` reads its numbers from the same object.

---

## 🛡️ v5.9.5 — The No-Network Promise Is Now a Failing Test

- **`SecurityAuditTest` enforces what the README claimed.** It parses `AndroidManifest.xml` and fails when a network permission appears, when a permission outside the five sensor/GPS/audio/wake-lock ones is declared, when a second exported component is added, or when `java.net.*`, okhttp or a WebView shows up in the source. The release workflow runs `gradle test` before it builds, so none of those can reach an APK.
- **The diagnostics unlock stays out of backups.** `backup_rules.xml` (Android 11 and older) and `data_extraction_rules.xml` (Android 12+) exclude `motocross_admin_v1` and the reserved `motocross_lock_v1` from cloud backup and device-to-device transfer, while `cluster_document` — garage, odometers, trips, records — is still backed up and restored.
- **Settings prints the permissions the installed APK declares**, read from `PackageManager` rather than from a hardcoded sentence.

---

## 🎡 v5.9.4 — The Radial Controls Say Where They Apply

- **Six more axes are honest about their body family.** Arc width, scale rotation, direction, arc/ring radius, start angle and the needle-cap shape are read only by `drawCustomArc` and `drawCustomRing`; a bar, a vertical rail, a staircase, a split column or a dot matrix has no arc to sweep or rotate. Those rows in sections 12, 15 and 31 now carry the same warning line as the detail axes, in all nine languages.
- **Thirteen axes in one verified table.** `GaugeCapabilities` covers seven detail axes plus six radial ones, and `GaugeCapabilityMatrixTest` proves every row against the renderer's call graph — the reference forms (arc, ring) must draw all thirteen.
- **A release cannot go out empty any more.** The publish step uploads `MotoCross-v*.apk` rather than a hardcoded file name, and a new `Verify Release Asset` step fails the build when a release has no APK. v5.9.3 shipped without an asset; its APK has been attached.

---

## 🎯 v5.9.3 — The Studio Flags Axes Your Body Style Does Not Draw

- **A control that changes nothing now says so.** Seven fine-tuning axes exist only for some body families. Tick colour, tick scale and scale radius have no ticks on `DUAL_VERTICAL` / `STAIRCASE` / `SPLIT_COLUMNS`; needle colour, needle length and cap size have no needle on `BAR` / `VERTICAL` / `DUAL_VERTICAL` / `STAIRCASE` / `SPLIT_COLUMNS`; the peak marker is drawn only by arc, ring and the dot matrix. Each such row now carries a warning line in all nine languages instead of silently ignoring the knob.
- **The table is derived, not guessed.** `catalog/GaugeCapabilities.kt` maps the 12 form values to the 8 drawing families, and `GaugeCapabilityMatrixTest` parses `CustomGaugeRenderer.kt`, builds its call graph and asserts every axis is drawn exactly where the table says. Adding a read to a form without updating the table fails `gradle test`, which the release workflow runs before it builds.
- **Information, not a restriction.** The value is still stored and applies as soon as you switch to a form that draws it; defaults render pixel-identically and no schema field moved.

---

## 🌡️ v5.9.2 — Thermal-Aware Frame Pacing and a Live Battery Readout

- **The cluster adapts to the phone's temperature.** `runtime/DeviceStatus` reads Android's thermal status (API 29+) and the battery temperature every 15 s and sets a frame cadence: **120 FPS** cool, **60 FPS** from `MODERATE` or 40 °C, **30 FPS** from `SEVERE` or 45 °C. The frame loop skips telemetry publishes rather than drawing every frame; `dt` still comes from the real interval, so speed, odometer, trips and shift-light timing stay exact at every cadence.
- **Battery in the Control Center header.** `BATTERY` joins SPEED / GEAR / RPM / SHIFT — green while charging, orange under 30 %, red under 15 %, `--` when the value is unknown.
- **Policy is pure and tested.** `DeviceStatus.policyFps(thermalStatus, batteryTempC)` is a pure function; `DeviceStatusPolicyTest` covers the thresholds, the precedence of system thermal status over battery temperature, and unknown temperatures. No schema change: nothing new is persisted.

---

## 🌍 v5.9.1 — The Studio Speaks Nine Languages

- **The Custom Studio navigation is translated.** Six group headers (`IDENTITY` · `BODY` · `SCALE & NEEDLE` · `COLOR & LIGHT` · `DATA` · `LAYOUT`), their subtitles, the 31 section titles, the Simple/Expert bar and its counters, and the dialog header now come from `StringKey` instead of hardcoded Turkish — in **Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português, Русский** (60 new catalog entries, 212 keys × 9 languages).
- **Turkish output is identical.** Every TR value is the string the screen already showed, so nothing moves for an existing design or a screenshot comparison.
- **Section help survives the switch.** The one-line explanation under each section used to be looked up by its Turkish title; it is now keyed by the section identity (`name`, `range`, `freeform`, …) that `BuilderSectionGate` already owns, so translating a title cannot orphan its help. Outside Turkish the help is served from the English copy that ships in the app.
- **Four new quality gates** (`LocalizationQualityTest`): every language must carry every key and `keyCount()` must match; no language may silently repeat the Turkish text (a shared-term allowlist covers `N`, `TC`, `LAUNCH`, `SHIFT LED`, `Modern TFT`); Turkish-only letters `ı ğ ş İ` may not leak into another language; and the studio must keep exactly **31 section titles + 29 navigation strings**. CI now runs `gradle test` **before** `assembleRelease`, so a broken catalog stops the release instead of shipping.
- **No schema change.** v5.9.1 still reads and writes document schema **v5**; the translation catalog is compiled, not persisted.

---

## 🧭 v5.9.0 — Studio Order, Simple/Expert and the Hidden Diagnostics Panel

- **31 builder sections → 6 collapsible groups.** `KİMLİK` (name, typography, both font axes, type scale/glow, view switches) · `GÖVDE` (form, style package, texture, depth/edge glow, panel and header scale) · `ÖLÇEK & İBRE` (RPM range, scale geometry/direction, band thickness, arc/band/needle, needle physics, tick geometry) · `RENK & IŞIK` (palette, colour lab, the 19 channel colours, colour engine, shift-LED shape/brightness/palette) · `VERİ` (core and data components, gear pod, speed-unit typography, card corners) · `YERLEŞİM` (free placement, manual geometry). Section numbers run **01 → 31 in the same order as the groups**, so one feature's controls are adjacent instead of scattered across three unrelated places.
- **`BASİT` / `UZMAN` switch.** Simple keeps 11 controls — name, typography, view switches, form, style package, RPM range, palette, shift LED, core components, data components, free placement — and hides the fine-tuning. Expert shows all 31 sections. Nothing is deleted, no saved design changes and **no schema bump**: v5.9.0 still reads and writes schema **v5**.
- **Groups collapse.** Tapping a group header opens or closes it; the first two start open, so the builder no longer opens as a thirty-block wall that hides the live preview.
- **Hidden admin / diagnostics panel.** Tap the **`Simülatörü etkinleştir`** label **seven times within six seconds** (Control Center → Simulator) and an `ADMIN` tab joins the navigation. It reports build + ABI + device, battery level / temperature / charging, Android thermal status, heap, GNSS fix age / accuracy / satellites, whether the C++20 engine loaded, document size / schema / backup keys, missing translations, and the raw `cluster_document` JSON with copy-to-clipboard. Every value is read from the device — the app still has **no `INTERNET` permission**.
- **The admin lock is its own preferences file** (`motocross_admin_v1`), so it never enters the vehicle document, the schema version does not move and no backup carries it. `PANELİ KİLİTLE` closes it and removes the tab.

---

## 🔑 v5.8.1 — In-Place Updates (Stable Release Signing)

- **Why updates failed:** every APK until now was a CI **debug** build, and Android creates a fresh debug key on each ephemeral build machine. Two releases therefore carried different certificates, so the installer refused the update (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) and the only way in was uninstall → reinstall, which deletes the app's private storage: garage, odometers, trips, ride records and saved gauge designs.
- **Fix:** releases are now **signed release APKs** built with one permanent 4096-bit RSA key. The keystore lives only in GitHub Actions secrets (`MOTOCROSS_KEYSTORE_B64`, `MOTOCROSS_KEYSTORE_PASSWORD`, `MOTOCROSS_KEY_ALIAS`, `MOTOCROSS_KEY_PASSWORD`) and in a backup outside the repository; nothing is committed. `assembleRelease` picks it up from `MOTOCROSS_KEYSTORE_PATH`, and CI verifies the signature with `apksigner` before publishing.
- **One last uninstall:** the build currently installed came from the old throwaway key and cannot be reproduced, so moving to v5.8.1 still needs a single uninstall. From v5.8.1 onward each release installs straight over the previous one and Android keeps all app data.
- **Side effect:** the distributed APK is no longer `debuggable` (release build type), and it is ~2.8 MB smaller.

---

## 🎨 v5.8.0 — Custom Studio: Every Channel, Font and Geometry Axis Editable

- **19 independent colour channels:** large values, labels/units, ticks, needle, band fill, empty band, red zone, peak marker, four shift-LED bands (idle / low / mid / high), gear pod, gear digit, data-card panel, bezel, backdrop texture, edge glow and emblem. Each channel carries an **OTO** chip (follow the palette) and a **SABİT** chip plus a free `#RRGGBB` / `#AARRGGBB` field; a pinned channel survives a palette change while everything else keeps following it.
- **2 font-family axes with 13 real Android families each** — Sans (light / medium / black), Condensed, Serif, Monospace, Casual and Cursive — chosen separately for the big digits and for the labels/units. `Otomatik` resolves to the existing `TİPOGRAFİ` personality, so every previously saved design renders unchanged.
- **9 geometry axes:** major tick interval (250–4000 rpm or auto), tick scale (50–200 %), scale-number radius (70–130 %), needle length (50–120 %), hub-cap size (50–250 %), bezel width (40–260 %), header-block scale (70–140 %), dock height (60–150 %) and card spacing (0–250 %). They stack on top of the existing sweep/rotation/centre-offset axes instead of replacing them.
- **4 shift-LED behaviour axes:** LED height (50–200 %), unlit opacity (5–60 %), fill direction (**left → right, right → left, centre → out, edges → centre**) and a red-zone blink that follows the live flash phase of the telemetry.
- **Colour engine:** hue shift (−180…+180°), saturation (40–200 %) and brightness (50–180 %) transform the accent trio only, so a pinned channel is never recoloured and a whole design can be re-tinted without losing its locked inks.
- **37 new axes in one nested `CustomGaugeDetail`:** keeping them in one serializable object means an old JSON document still decodes (`detail` absent → defaults), and the whole layer is edited with a single `copy(...)` in the builder. The surprise button now randomises typography, tick/needle physics and the colour engine too.
- **Schema v5:** the detail layer is persisted, so `PREFERENCES_SCHEMA_VERSION` moves to 5. A v5.8 document opened by an older APK stops on the blocking update screen and nothing is written; an older document is backed up and migrated as before, so no design or ride data can be lost in either direction.

---

## 🎯 v5.7.0 — Lean & Wheelie On/Off + Sensitivity, Version Gate and Data-Safe Updates

- **Eğimölçer (lean) aç/kapa + hassasiyet:** a master switch and three sensitivity levels (`Düşük` ±4.0°, `Normal` ±1.5°, `Yüksek` 0° deadband) in **Settings → Eğim ve Teker Analizörü**. The deadband kills sensor twitch at a standstill while a real corner still reads live; switching the pod off publishes 0° to every gauge and stops new lean records without touching the ones already stored.
- **Teker ölçer (wheelie) aç/kapa + hassasiyet:** the master switch now gates the whole analyzer — off ends a running wheelie immediately, stops new records and keeps the old ones. Sensitivity drives the C++ state machine's enter/exit thresholds (`8.0/6.5°`, `5.0/3.8°`, `3.0/2.2°`) with hysteresis instead of the old fixed `5.0/3.8°` pair. Display mode (smart auto / always on / hidden OEM) moved next to these controls and stays a pure visibility choice.
- **One gate, three consumers:** `withRideTelemetrySettings` + `RideTelemetrySensitivity` feed the renderers, the ride-session records and the native analyzer with the same numbers, so the gauge, the record book and the C++ engine cannot disagree.
- **Version gate (no downgrade damage):** the settings/garage document carries **schema v4**. On the first launch after an update the old document is backed up as `cluster_document_backup_v<n>` and then upgraded in place; an unreadable document is backed up instead of overwritten. If the stored document was written by a **newer** MotoCross than the installed APK, the app does not open the cluster at all: a blocking screen explains it, shows both schema versions, links to the official GitHub Releases page, and exits without writing a byte — the garage, odometers, trips and records stay exactly as they were.
- **Update path inside the app:** **Settings → USTlabs / Application** shows the live version and data schema with a one-tap update page link. The app itself still has no `INTERNET` permission; the browser downloads the APK, which installs over `com.oemcluster.pro`, so Android keeps all app data.

---

## 🛣️ v5.6.0 — Drive Modes, Working Downshifts & Legal Notice

- **Four automatic shift strategies in Advanced Settings:** `ECO` upshifts around the torque peak and clamps full throttle to the economy band; `URBAN` (default) uses the mechanical wheel-torque crossover as its ceiling; `SPORT` holds the power band with late upshifts, early downshifts and a redline ceiling; `CUSTOM` exposes the light-throttle upshift, full-throttle ceiling, downshift threshold and throttle aggression as sliders. Live tiles show the resulting upshift RPM, Stage 1 warning and current gear for the active garage profile.
- **Downshifts fixed:** the old threshold was a fixed 15 % of the usable RPM span behind an over-tight anti-hunt ceiling, so in practice the box only dropped a gear near walking pace. Each mode now sets its own base threshold plus throttle, braking and a new coast/engine-brake term; the anti-hunt ceiling is derived from that mode's own full-throttle target, so a fresh downshift can never immediately upshift back.
- **One shift window for gearbox and light:** both read `driveModeUpshiftTargetRpm(gear, throttle)` in C++, so the displayed shift point and the actual upshift cannot disagree; in the last gear the light tracks the redline instead of a mode target, and manual shift-light mode keeps your Stage 1/2 values as a hard cap.
- **Legal notice:** a permanent notice sits in the drive-mode panel and any non-`URBAN` mode asks for a one-time confirmation. The modes only change the virtual gear and shift-light computation — the app never commands the motorcycle's throttle, ignition or gearbox.

---

## 🎛️ v5.5.0 — Freeform Gauge Studio, Manual Geometry & Inline Help

- **Freeform layout:** switch on **SERBEST YERLEŞİM** and every component leaves its fixed slot. Drag it directly on the live preview or place it with X/Y sliders; each component also gets its own **scale (40–260 %)**, **rotation (−180…180°)**, **horizontal skew (−45…45°)** and **opacity (15–100 %)**. Missing placements fall back to a form-aware automatic grid, so old designs never open empty.
- **Manual dial geometry:** arc and ring forms now accept a **radius (50–150 %)**, a **start angle (0–359°, or auto)**, a whole-body **center offset X/Y (−30…30 %)** and the existing sweep/rotation/direction axes. A **GÖVDEYİ ÇİZ** switch hides the arc, ticks, needle and band for a pure widget dashboard.
- **Help on every setting:** every numbered section, choice group, slider and colour channel carries a one-line explanation in the builder, so no axis is left undocumented. *(v5.9.0 regroups those sections into six labelled groups and adds the Simple/Expert switch.)*
- **Studio 2 (v5.4.0):** 12 structural layouts, **23 palettes**, **32 components** and **28 effect axes** — sweep width/rotation/direction, label step, needle width and hub cap, band thickness, accent ticks, backdrop opacity, edge glow, panel edge, speed-unit typography, LED brightness/spacing, dock corner radius and card dividers. Every axis is applied by `CustomGaugeRenderer`; **v5.8.0 adds 37 more** (19 colour channels, 2 font-family axes, 9 geometry axes, 4 LED behaviours and a 3-axis colour engine).
- **8 built-in showcase designs** — NEBULA 9000, SAKURA SPRINT, CARBON RONIN, TITAN RALLY, MIDNIGHT VOLT, SOLARIS HUD, ONYX RING and SAKURA PETAL. They ship with the app and are structurally undeletable, like the 307 OEM clusters; only designs you save can be edited or deleted.
- **Sequential gearbox invariant:** the C++ ECU can only move N→1 or ±1 gear per shift, and `GearSequenceGuard` enforces the same rule at display level (N→1 only, ±1 per change, 90 ms hold), so the readout can never jump 1→3.
- **One-block settings console:** Settings, Ride Data, Garage and Simulator render as a single inline console instead of stacked cards, and the simulator uses one narrow-layout scroll with a fixed preview plus a gear rocker.
- **Separate composition engine:** custom gauges go through `CustomGaugeRenderer`/`ClusterComposition`, not through the OEM renderers, so no factory layout can regress. A JVM integrity test locks catalog order, ids, palettes, widget coverage, freeform layouts and the no-delete invariant.

---

## 🆕 v5.0.0 — What's Changed in This Release

- **307 OEM clusters across 32 brands** (was 270 / 23): new Voge, Kove, Norton, Bimota, Brixton, Jawa, Beta, GasGas, Fantic and Sherco families, plus the missing Hero Mavrick 440 / Karizma XMR 210, CFMoto 450MT / 675NK / 800MT, BMW K 1300 R, Kawasaki ZX-12R, Aprilia RSV Mille RP and Suzuki TL1000R / Intruder M1800R clusters.
- **KTM 390 Duke Gen 3 (5" bonded TFT) redrawn 1:1** against the factory dash: large gear indicator top-left with clock and coolant temperature beside it, the thin diagonal tach sweep with white fill and red 10 000 zone, the ride-mode square top-right, and the five-cell `KTM LAUNCH · ABS · MTC · TIMER · DTC` row with hairline separators.
- **Analog needle calibration fixed for every hybrid dial:** needle and redline ratios now divide by the *last labeled tick* instead of the raw catalog maximum, so a 300 km/h dial labeled to 320 no longer overshoots by ~7 % and a 12 500 rpm tach no longer drifts against its own numbers.
- **Cluster layouts are no longer hash-random:** dual-analog dashes are limited to the models that actually have two dials (FJR1300, F4 750 Oro, ZX-12R, TL1000R, K 1300 R, RSV Mille); every sportbike in the family renders the real single-tach + LCD layout (BMW S1000RR K46 included).
- **Simulation mode now shares the native needle physics:** the same ωn = 42 / ζ = 0.88 spring-damper, the same ±150 rpm @ 14 Hz rev-limiter and the same idle-relative shift-light thresholds as the C++ engine — no more divergence between "real" and "simulated" readings.
- **Settings completed:** 12/24-hour clock, L/100 km · km/L · MPG fuel units, explicit screen-orientation mapping (auto / fixed landscape / fixed portrait) and a **persistent odometer card** with ODO write, trip A/B reset, drag-peak reset and a double-confirmed ODO reset.

---

## 🎯 Vision & Core Engineering Philosophy

**MotoCross (`OEM-Cluster Pro`)** is **not** a basic windshield HUD projection app. It is a pixel-perfect **Real Motorcycle Instrument Cluster & Virtual ECU Telemetry Engine** that transforms any handlebar-mounted Android smartphone or tablet into the factory original instrument cluster of **307 iconic motorcycle models** (*OEM TFT displays, Negative Black LCDs, Positive Transflective LCDs, and Analog-Digital Hybrid Tachometers*), powered by a **400 Hz C++20 NDK Strapdown Inertial Navigation Engine** and **48 kHz Acoustic DSP**.

> [!IMPORTANT]
> ### 🏆 THE GOLDEN RULE: Strict Separation of Mechanical Bike Profile vs. Visual Gauge Skin
> 1. **My Garage (`BikeMechanicalProfile`) = Single Source of Truth:** The motorcycle mechanical specifications configured in **My Garage** (*front/rear sprockets, 1st–6th gear ratios, primary reduction, tire dimensions, idle RPM, redline/rev-limiter RPM, and torque/power curves*) serve as the sole physical source of truth.
> 2. **307 Instrument Clusters = Pure Visual UI Skins (`DeclarativeGaugeSpec`):** Any dashboard selected from the **307-model catalog** (*e.g., BMW S1000RR, Yamaha YZF-R1, KTM 390 Duke, Ducati Panigale V4, Suzuki Hayabusa*) functions strictly as a high-precision visual UI skin.
> 3. **Real-World Scenario:** If you configure your own motorcycle as a **KTM 390 Duke** (or Yamaha MT-07, Honda CBR250R) in *My Garage* and select the **BMW S1000RR** or **Yamaha YZF-R6** instrument cluster on screen, the S1000RR dashboard displays **your motorcycle's true speed, true gear, and true RPM**, and triggers the S1000RR Shift-Light flasher at **your motorcycle's optimal shift RPM**!

---

## 📲 How to Install the App (Step-by-Step APK Installation Guide)

You can install **MotoCross** on your Android smartphone or tablet using any of the **4 methods** below:

### 🚀 Method 1: Direct APK Download & Sideload on Your Phone *(Easiest — No PC Required)*

Pre-built, ready-to-install `.apk` packages are published directly in this repository's **Releases** section:

1. **Download the APK from GitHub Releases:**
   * Open **[Releases](https://github.com/umitsTASCI/MotoCross/releases/latest)** on your Android phone (or click the orange **`DOWNLOAD APK`** badge at the top of this page).
   * Under **Assets**, tap **`MotoCross-v1.0.0.apk`** to download it directly to your device.
2. **Alternative Download via GitHub Actions Artifacts:**
   * Go to the **[Actions](https://github.com/umitsTASCI/MotoCross/actions)** tab, select the latest green **`MotoCross Android APK & C++20 NDK Build`** workflow run, and download the **`MotoCross-APK`** artifact bundle at the bottom of the page.
3. **Install on Android:**
   * Tap the downloaded **`MotoCross-v1.0.0.apk`** file in your phone's notification bar or **Downloads** folder.
   * If prompted with *"For your security, your phone currently isn't allowed to install unknown apps from this source"*, tap **Settings → Allow from this source**, navigate back, and tap **Install**.
   * Upon first launch, grant **Location (`ACCESS_FINE_LOCATION` — High-Accuracy GPS Doppler)** and **Microphone (`RECORD_AUDIO` — Acoustic FFT RPM Detection)** permissions.

---

### 💻 Method 2: One-Click Build & Install via Android Studio

If you want to build from source or customize the C++20 NDK / Kotlin codebase:

1. Install **[Android Studio](https://developer.android.com/studio)** (Ladybug / Meerkat or newer).
2. Open **SDK Manager → SDK Tools** and ensure the following components are installed:
   * `Android SDK Platform 36`
   * `NDK (Side by side)`
   * `CMake (3.22.1+)`
3. Clone this repository and open it in Android Studio:
   ```bash
   git clone https://github.com/umitsTASCI/MotoCross.git
   cd MotoCross
   ```
4. On your Android device, go to **Settings → About Phone**, tap **Build Number** 7 times to unlock **Developer Options**, and enable **USB Debugging**.
5. Connect your phone via USB and click the green **Run (`▶ app`)** button in Android Studio.

---

### ⚡ Method 3: Command Line Build (Gradle & ADB)

You can compile the APK and install it directly from your terminal:

```bash
# 1. Clone the repository
git clone https://github.com/umitsTASCI/MotoCross.git
cd MotoCross

# 2. Build the Debug APK
./gradlew assembleDebug
```

The compiled APK will be generated at:
```text
app/build/outputs/apk/debug/app-debug.apk
```

To install it immediately onto a USB-connected Android device via **ADB**:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

### 🏍️ Method 4: Handlebar Mounting & First-Ride Calibration

1. **Select Your Bike Profile (`My Garage`):** Open the top quick-control drawer, tap **`CONTROL CENTER → My Garage`**, and select your motorcycle model (*or enter custom sprocket teeth, gear ratios, tire size, and redline RPM*).
2. **Choose Any of the 307 Clusters:** Open the **`307 Gauges`** tab to filter by brand/model, or **swipe left/right** directly on the dashboard screen to switch clusters at 120 FPS.
3. **Zero-Lean & 3D Handlebar Mount Calibration:** Mount your phone securely on the handlebar, hold the motorcycle upright on level ground, and tap **`Zero Lean (0°)`** in the top bar. On your first forward acceleration, the **PCA (Principal Component Analysis)** engine automatically aligns your phone's arbitrary mount angle with the motorcycle's chassis axes.

---

## 🧠 System Architecture & Real-Time Data Flow

```mermaid
flowchart LR
    subgraph SENSORS["1. Hardware Sensor Layer"]
        IMU["400 Hz 6-Axis IMU\n(Accelerometer + Gyroscope)"]
        GNSS["1-10 Hz GNSS Doppler\n(3D Velocity + Lag Compensation)"]
        MIC["48 kHz PCM Microphone\n(Exhaust/Engine Acoustic Signal)"]
        LUX["Ambient Light (Lux)\n(Day / Night / Tunnel Hysteresis)"]
    end

    subgraph NDK["2. C++20 NDK Core Engine"]
        CAL["3D Mount Calibrator\n(Static Gravity + Dynamic PCA)"]
        EKF["15-State Extended Kalman Filter\n(512-Slot OOSM Ring Buffer)"]
        FFT["4096-Pt Radix-2 FFT\n+ 4-Harmonic Product Spectrum"]
        ECU["120 Hz Virtual ECU Physics\n• Toroidal Tire R_eff(θ, v)\n• 3-Layer Gear & Clutch State Machine\n• Wheelie Analyzer (°, s, m)"]
    end

    subgraph UI["3. 120 FPS Jetpack Compose & Canvas"]
        STATE["UnifiedTelemetryState\n(46-Double Zero-GC JNI Buffer)"]
        SKINS["307 OEM Cluster Skins\n(32 Brands • 13 Geometry Families)"]
    end

    IMU --> CAL --> EKF
    GNSS --> EKF
    MIC --> FFT --> ECU
    EKF --> ECU
    LUX --> ECU
    ECU --> STATE --> SKINS
```

---

## 🔥 Core Engineering Highlights

### 0. USTlabs Signature Boot Sequence (`3.5 s Cinematic Cold Start`)

Every cold start is signed by **USTlabs**. The native splash (Android 12+ `windowSplashScreenAnimatedIcon`) hands over to a Compose launch sequence: the USTlabs emblem draws itself inside the 270° OEM tachometer ring, the system-check bus ticks through *15-State EKF → Virtual ECU → OEM Skin Library*, and the needle performs a full welcome sweep (**0 → 299 km/h → 0**, **0 → 14 000 RPM → 0**) before the live cluster fades in. The sequence is skippable with a tap and can be toggled or replayed from **Settings → USTlabs / App**.

### 1. Zero-Latency Velocity, True Lean Angle & 15-State EKF (`400 Hz C++20 NDK`)
* **Automatic 3D Handlebar Mount Alignment (`MountCalibrator`):** Aligns arbitrary phone mounting angles $(X_p, Y_p, Z_p)$ to the motorcycle chassis frame $(X_b \text{ [Forward]}, Y_b \text{ [Left]}, Z_b \text{ [Up]})$ using static gravity normalization for $\mathbf{Z}_b$ and **Principal Component Analysis (PCA)** on initial forward acceleration vectors for $\mathbf{X}_b$.
* **15-State Extended Kalman Filter with 512-Slot OOSM Ring Buffer (`StrapdownINS15StateEKF`):** Eliminates the 150–400 ms lag of standard 1–10 Hz GPS receivers by integrating pitch-compensated forward acceleration every 2.5 ms (400 Hz). When a delayed GNSS 3D Doppler velocity measurement arrives, the filter rewinds to the historical ring-buffer slot ($t_k - \delta t_{\text{lag}}$), applies the Kalman innovation, and replays all intermediate 400 Hz IMU frames up to the present timestamp.
* **ECE-R39 Factory Bias vs. Pure GPS Speed & 299 km/h Japanese Lock:** Switchable between **100% True GPS Speed** and **OEM Factory Calibration (`+4.5%` to `+5.5%` + `1.5 km/h`)**, complete with the iconic **`299 km/h`** digital readout lock on post-2000 Japanese superbikes.

### 2. Bosch 6D IMU-Grade Wheelie Angle & Wheelie Meter (`Wheelie Analyzer`)
* **Road-Slope Compensated True Wheelie Pitch (`°`):** Tracks continuous road gradient ($\theta_{\text{road}}$) during normal riding and freezes the road slope estimate the instant front-wheel lift-off is detected ($\dot{\theta}_{\text{pitch}} > 12^\circ/\text{s}$ or $\theta_{\text{wheelie}} = \theta_{\text{pitch}} - \theta_{\text{road}} \ge 7.5^\circ$ at $v \ge 1.8\text{ m/s}$), preventing steep uphill roads from triggering false wheelie readings.
* **Live Wheelie Duration (`s`) & Distance (`m`):** Integrates real-time airtime duration (`currentWheelieDurationSec`) and true wheelie distance (`currentWheelieDistanceMeters` via $\int v_{\text{true}}\,dt$).
* **Balance Point (`35°–47°` Sweet Spot) & 3.2s Landing Summary Hold:** Renders a symmetrical right-wing telemetry pod featuring a semi-circular pitch gauge with a highlighted **`35°–47°` Balance Point** zone, dynamic chassis vector graphic, live angle, timer, and distance badges. Holds your summary on screen for **3.2 seconds** after touchdown and records session peaks in the **Trip & Drag Box** tab.
* **3 Display Modes:** `Smart Auto-Popup (Default — Pure OEM until wheelie lift-off)`, `Always Visible`, or `Hidden (OEM Pure)`.

### 3. Real RPM, Gear & Clutch Detection Without OBD / CAN-Bus
* **Toroidal Dynamic Tire Radius $R_{\text{eff}}(\theta, v)$:** Accounts for tire shoulder roll-off under cornering lean angle $\theta$, static load squish $\kappa_{\text{squish}}$, and high-speed centrifugal growth $\gamma_{\text{centrifugal}} \cdot v^2$:
  $$R_{\text{eff}}(\theta, v) = \left[ R_{\text{unloaded}} - r_{\text{crown}} \cdot (1 - \cos|\theta|) \right] \cdot (1 - \kappa_{\text{squish}}) + \gamma_{\text{centrifugal}} \cdot v^2$$
* **48 kHz Acoustic FFT + 4-Harmonic Product Spectrum (`AcousticFftRpmDetector`):** Samples engine/exhaust acoustics via a 4096-point Radix-2 Cooley-Tukey FFT with Hann windowing to extract fundamental firing frequency $f_0$, capturing free-revving RPM in Neutral (`N`), clutch-in coasting, and downshift rev-matching blips.
* **3-Layer Hybrid Gear & Clutch State Machine:**
  * **Layer 1 (Acoustic Divergence):** Detects clutch disengagement when acoustic RPM drops toward `idle_rpm` while wheel speed remains high.
  * **Layer 2 (400 Hz Longitudinal Jerk):** Detects 40–350 ms torque interruption valleys ($\Delta a_x < -1.8\text{ m/s}^2$) during upshifts and engine-braking spikes during downshifts.
  * **Layer 3 (Torque-Curve Feasibility):** Validates candidate gears against the active bike profile's aerodynamic drag and wheel torque curve.
* **Drive modes (`ECO` / `URBAN` / `SPORT` / `CUSTOM`):** the automatic gearbox and the shift-light share one normalised shift window (`DriveMode` / `DriveShiftWindow`, resolved in Kotlin and pushed down through `nativeConfigureDriveMode`). `ECO` upshifts around the torque peak and clamps full throttle to the economy band, `URBAN` uses the mechanical wheel-torque crossover, `SPORT` holds the power band (late upshift, early downshift, redline ceiling), and `CUSTOM` exposes the light-throttle/full-throttle/downshift fractions and throttle aggression as sliders. Downshift is no longer a fixed 15 % of the usable span: each mode sets its own base threshold plus throttle, braking and coast terms, and an anti-hunt ceiling derived from that mode's full-throttle target stops a fresh downshift from immediately upshifting again. Manual shift-light mode (`autoOptimalShift` off) keeps the rider's Stage 1/2 values, and in the last gear the light tracks the redline instead of the mode target. The modes only change the virtual gear and shift-light computation — the app never commands the motorcycle — so Advanced Settings shows a permanent legal notice and asks for a one-time confirmation before selecting any non-`URBAN` mode.

### 4. All 7 Authentic Physical Gauge Reactions Across 307 Clusters
1. **Ignition Boot & Needle Sweep:** Brand-authentic splash logos (*"READY TO RACE"*, *"M-Power"*, *"R-Spirit"*), full warning lamp self-check, and 0 → Redline → Idle sweep (`888` / `299` speed test).
2. **2nd-Order Spring-Damper Needle Physics:** Sub-stepped semi-implicit Euler solver ($\omega_n = 28\text{ rad/s}$ for stepper-motor analog needles; $\omega_n = 350\text{ rad/s}$ for crisp TFT bar graphs).
3. **Upshift RPM Drop & 1.8s Peak-Hold Trail:** Instant physical RPM drop matching the next gear ratio $G_{i+1}/G_i$, leaving a 1.8-second trailing peak marker.
4. **Downshift & Rev-Match Blip:** Instant jump to higher lower-gear RPM with Stage 1/2 Shift-Light activation.
5. **Clutch-In Free Drop:** Smooth damped decay to `idle_rpm` when the clutch is pulled in motion.
6. **2-Stage Shift-Light & 8 Hz Full Color Inversion:** Full screen color inversion on KTM/Ducati TFTs, converging dual-side LEDs on Yamaha R1, and M-Sport flashers on BMW S1000RR.
7. **12 Hz Over-Rev Limiter Bounce:** Simulated fuel/ignition cut jitter ($\pm 150\text{ RPM}$, 11 Hz needle shiver applied *after* the spring filter so it is not damped away) and a 12 Hz red strobe at `rev_limiter_rpm`.

### 5. Ride Mathematics (`RideSessionState`, `PerformanceCalculator`, `AccelerationModel`)
Every number the app shows is recomputed from the garage profile instead of being hard-coded:

* **Trapezoidal distance integration:** trip A/B, session and odometer integrate $d = \tfrac{1}{2}(v_{k-1}+v_k)\Delta t$. The old rectangle rule under-read distance while accelerating and over-read while braking; the quarter-mile distance uses the same rule.
* **Launch back-compensation:** a launch is only detectable at ~1.8 km/h, so the first $v/a$ seconds and $v^2/2a$ metres are added back (bounded to 0.35 s / 3 m), keeping 0–60 / 0–100 / 0–200 honest.
* **One optimal-shift algorithm everywhere:** the C++ `VirtualEcuPhysicsEngine` and Kotlin `BikeMechanicalProfile` search the real wheel-torque crossover $T(\text{RPM})\cdot i_n = T(\text{RPM}\cdot i_{n+1}/i_n)\cdot i_{n+1}$ from just above idle, so the shift-light, the gear table and the UI all quote the same RPM.
* **DYNO panel (`PerformanceCalculator`):** power-to-weight, peak wheel torque and the gear it occurs in, mean piston speed at redline, full-tank range, per-gear theoretical speed and optimal shift RPM.
* **Acceleration prediction (`AccelerationModel`):** a deterministic 2 ms longitudinal simulation with the torque curve, gear ratios, final drive, loaded tire radius, mass, $C_dA$, rolling resistance, tire traction limit, clutch slip at launch and the transmission's real shift time. It reports 0–60 / 0–100 / 0–200, quarter-mile time and trap speed, and the power-limited top speed (labelled `aero` or `vites`), which is compared live against the best measured 0–100 in the ride computer.
* **Fuel model (`RideSessionState.updateFuel`):** no fuel-flow sensor exists, so the ride computer integrates an estimate: idle flow $0.22 + 0.00055\cdot\text{cc}$ L/h plus $P_{\text{crank}}/0.88 \times 0.40$ L/kWh (wheel hp → crank kW, drivetrain 88 %, petrol BSFC ≈ 295 g/kWh). Consumption and remaining range are only counted after the session has moved at least once, so leaving the app open does not burn virtual fuel. The panel shows session and instant consumption in the unit chosen under Settings → Units (L/100 km, km/L or mpg, independent of the speed unit), factory consumption, tank level, remaining fuel and range.
* **Service tracker (`MaintenanceCalculator`):** kilometres since the last oil/filter service come from odometer minus the recorded service odometer; a first-time bike (or a used bike with no record) shows `KAYIT YOK` instead of a false overdue warning, and the counter only starts when the rider taps `SERVİS YAPILDI`. The interval is adjustable in 500 km steps (1 000–30 000 km, default 5 000), turns orange in the last 15 % and red once passed; an odometer rollback clamps to zero rather than producing negative distance.
* **Config sanitisation:** NaN, zero and out-of-range garage fields are clamped and the torque curve is sorted once on load, so a bad user edit can no longer silently break the whole physics chain.

---

## 🏍️ Complete Catalog of 307 Motorcycle Instrument Clusters (32 Brands)

| Brand | Models | Highlights |
| :--- | :---: | :--- |
| **Yamaha** | 34 | `YZF-R1`, `R1M`, `R6 (RJ11/RJ15/RJ27)`, `R7`, `R15 v4`, `MT-03` … `MT-10 SP`, `XSR900`, `Ténéré 700 Extreme`, `Tracer 9 GT` |
| **Honda** | 31 | `CBR1000RR-R Fireblade SP`, `CBR600RR (PC40/2024)`, `Africa Twin 1100`, `NC750X (DCT)`, `Rebel 500`, `CB400 Super Four`, `CRF450R` |
| **Kawasaki** | 30 | `Ninja ZX-10R / ZX-10RR`, `ZX-6R 636`, `ZX-4RR`, `ZX-12R`, `Ninja H2 / H2 SX`, `Z900RS`, `Vulcan S`, `Versys 650` |
| **Ducati** | 23 | `Panigale V4 / V2 / 899`, `Streetfighter V2/V4S`, `Monster 696/821/937/1200`, `Scrambler 1100`, `DesertX`, `Superleggera V4` |
| **KTM** | 22 | `390 Duke Gen2/Gen3 (5" Bonded TFT)`, `790/890/1290/1390 Duke`, `RC 125/200/390`, `EXC 450`, `390 Adventure`, `1190 Adventure` |
| **Suzuki** | 21 | `Hayabusa Gen-1/2/3`, `GSX-R1000R`, `GSX-R1000 K5/K7`, `GSX-8S/8R`, `SV650`, `V-Strom 650/800DE`, `TL1000R`, `Intruder M1800R` |
| **BMW Motorrad** | 20 | `S1000RR / M1000RR (K46/K67)`, `M 1000 XR`, `K 1300 R`, `F900GS`, `R 1300 GS Adventure`, `K 1600 GT`, `R 18` |
| **Triumph** | 17 | `Street Triple 765 RS`, `Speed Triple 1200`, `Daytona 675R / 660`, `Trident 660`, `Rocket 3 R`, `Tiger 850 Sport`, `Speed 400`, `Scrambler 400X` |
| **Bajaj** | 10 | `Pulsar NS160/NS200/RS200`, `NS400 Z`, `N250`, `Dominar 400`, `Avenger Street 220` |
| **Royal Enfield** | 10 | `Himalayan 450`, `Meteor 350`, `Hunter 350`, `Classic 350`, `Bullet 350`, `Super Meteor 650`, `Scram 411`, `Continental GT 650` |
| **Aprilia** | 9 | `RSV4 Factory`, `RSV Mille RP`, `RS 660`, `Tuono 660`, `RS 457`, `Dorsoduro 900/1200`, `Tuareg 660` |
| **Harley-Davidson** | 8 | `Sportster S`, `Street Glide`, `Road Glide`, `CVO Street Glide`, `Pan America 1250`, `Softail Street Bob`, `Fat Boy`, `Iron 883` |
| **Husqvarna** | 8 | `Svartpilen / Vitpilen 401`, `Vitpilen 801`, `Norden 901`, `701 Enduro / Supermoto`, `FE 450`, `FC 450` |
| **CFMoto** | 8 | `450SR / 450SS / 450NK`, `450MT`, `675SR-R / 675NK`, `800NK / 800MT Explore`, `250SR` |
| **TVS** | 7 | `Apache RTR 160 4V / 180 / 200 4V`, `RR310`, `RTR 310`, `Ronin 225`, `Raider 125` |
| **Benelli** | 7 | `TRK 502`, `Leoncino 500 / 125`, `752S`, `502C`, `Imperiale 400` |
| **Indian Motorcycle** | 6 | `FTR 1200 / FTR 1200 S`, `Scout 1200`, `Scout Bobber`, `Challenger 1800`, `Pursuit 1800` |
| **Hero** | 6 | `Xtreme 160R 4V`, `Xtreme 200S`, `Xpulse 200 4V / 210`, `Mavrick 440`, `Karizma XMR 210` |
| **MV Agusta** | 6 | `Brutale 800/1000 RR`, `F3 800`, `Rush 1000`, `F4 750 Oro`, `F4 RR` |
| **Moto Guzzi** | 4 | `V85 TT`, `V7 Stone`, `V9 Bobber`, `V100 Mandello` |
| **QJMotor** | 4 | `SRK 125 / 250 / 400 / 800` |
| **Voge** | 3 | `525DSX`, `RR 525`, `300 Rally` |
| **Zontes** | 3 | `ZT125X5`, `310R`, `703F` |
| **Kove** | 2 | `450 Rally`, `800X Pro` |
| **Norton** | 1 | `V4SV` |
| **Bimota** | 1 | `Tesi H2` |
| **Brixton** | 1 | `Cromwell 1200` |
| **Jawa** | 1 | `42 Bobber` |
| **Beta** | 1 | `RR 300 Racing 2T` |
| **GasGas** | 1 | `SM 700 / ES 700` |
| **Fantic** | 1 | `Caballero Scrambler 500` |
| **Sherco** | 1 | `300 SEF Factory` |
| | **307** | Scooter hariç — dünya geneli motosiklet kadranları |

Every dashboard above ships with its real circuit-grade mechanical preset (gearbox, ratios, sprockets, tires, torque curve) in the built-in **Garage database**; your own motorcycle is always the single source of truth for speed, gear, RPM and shift-light triggers.

---

## 📂 Project Structure

```text
MotoCross/
├── .github/workflows/
│   └── android-apk.yml                  # Automated CI/CD APK build & GitHub Release publisher
├── app/
│   ├── build.gradle.kts                 # Android + C++20 NDK / CMake configuration
│   └── src/main/
│       ├── AndroidManifest.xml          # 400 Hz Sensor, GNSS, Audio permissions & MotoCross setup
│       ├── cpp/                         # C++20 NDK Real-Time Telemetry Core
│       │   ├── CMakeLists.txt
│       │   ├── math/Matrix3x3.*         # 3x3 Matrix algebra & Jacobi eigensolver (PCA)
│       │   ├── kalman/MountCalibrator.* # Automatic 3D handlebar mount alignment
│       │   ├── kalman/StrapdownINS15StateEKF.* # 400 Hz 15-State EKF + 512-Slot OOSM Ring Buffer
│       │   ├── acoustic/AcousticFftRpmDetector.* # 48 kHz 4096-Pt Radix-2 FFT + 4-Harmonic HPS
│       │   ├── physics/VirtualEcuPhysicsEngine.* # 120 Hz Virtual ECU, Gear/Clutch & Wheelie Analyzer
│       │   └── jni/TelemetryJniBridge.cpp        # Lock-Free 46-Double Zero-Allocation JNI Bridge
│       ├── java/com/oemcluster/pro/
│       │   ├── MainActivity.kt                   # 120 FPS Main Host, Live Simulator & 4-Tab Control Center
│       │   ├── catalog/OemGaugeCatalog.kt         # Declarative catalog of 307 OEM clusters across 32 brands
│       │   ├── data/BikeDatabaseRepository.kt    # Factory motorcycle mechanical presets & custom tuning store
│       │   ├── domain/BikeMechanicalProfile.kt   # Sprockets, transmission, toroidal tire & torque curve model
│       │   ├── domain/UnifiedTelemetryState.kt   # Unidirectional telemetry packet (Speed, RPM, Gear, Lean, Wheelie)
│       │   ├── i18n/LocalizationManager.kt       # Instant 9-language runtime localization
│       │   ├── renderer/OemClusterCanvasRenderer.kt # 120 FPS Custom Canvas renderer & Wheelie Pod
│       │   ├── ui/LaunchSequence.kt              # USTlabs signature 3.5 s cold-start boot animation
│       │   └── sensors/                          # 400 Hz IMU, GNSS Doppler, Lux & 48 kHz PCM Audio managers
│       └── res/                                  # MotoCross adaptive vector launcher icons & themes
└── docs/
    └── motocross-banner.svg             # Vector hero banner
```

---

## 🌍 Instant 9-Language Runtime Localization

Switch languages instantaneously inside **Advanced Settings** without restarting the application:
`🇬🇧 English` • `🇹🇷 Türkçe` • `🇩🇪 Deutsch` • `🇮🇹 Italiano` • `🇪🇸 Español` • `🇫🇷 Français` • `🇯🇵 日本語` • `🇵🇹 Português` • `🇷🇺 Русский`
