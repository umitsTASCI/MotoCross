## 🏍️ MotoCross (`OEM-Cluster Pro`) v__VERSION__ — Ready-to-Install Android APK
**Nine-language boot sequence · 307 Instrument Clusters · 400 Hz C++20 NDK 15-State EKF**

---

### New in v5.11.0 — "Gölge" (Shadow)

- **Nothing changes on screen — and that is the release.** v5.11.0 turns on the machinery that proves the new Rust engine is a faithful port of the C++20 engine: the cluster you see is still the one you saw in v5.10.0, drawn from the same C++ 400 Hz path.
- **Shadow mode runs the Rust engine beside the C++ one.** With the hidden admin flag on, one extra `mc_engine_step` follows the 120 Hz C++ tick on the same frame, fed the same timestamp, `dt`, speed, accel, lean, pitch and acoustic values. The two 46-slot packs are compared after a 2.0 s warm-up; every difference lands in a 16-double ring (one row per 100 ms, 512 KiB) with a per-slot histogram and an exportable CSV. The flag is **off by default**, lives in `motocross_admin_v1`, never enters the saved document, and disappears when app data is cleared.
- **Flag off means zero Rust calls — no ifs.** Every `mc_*` entry point goes through one gate (`shadowSessionOpenLocked`), the engine handle is created on the first frame with the flag on and destroyed the moment it is turned off, and a counter (`shadow_mc_calls_total`) is published in the panel so "zero" is a number you can read, not a promise. The 400 Hz IMU path never touches the Rust engine.
- **A second, versioned packet for cluster state.** The frozen 46-double telemetry pack is untouched; a separate 32-double packet carries coolant, fuel, odometer, telltales and backlight with its own `MC_CLUSTER_API_VERSION`. `mc_engine_step` still writes exactly 46 doubles, and a short buffer returns an error before writing anything.
- **Golden replay parity is now a gate, not a claim.** `tools/parity` replays 24 000 steps (600 CSV rows) through the real C++ engine and the Rust engine and diffs 14 columns: rpm ±1, gear exact, shift-light state exact, lambda at the golden's printed resolution (±5e-5). Result for this build: **0 differing cells**. A negative test proves the harness fails when any cell is disturbed.
- **It already caught one.** `peak_hold_rpm` drifted on 22 of 600 rows (up to 1190 rpm): C++ refreshes the 1.8 s peak-hold timer on every upshift, Rust did not. `peak_hold` is telemetry slot 6 — a parity slot — so the shadow would have counted a mismatch on every ride with an upshift and tripped its own 0.5 % watchdog. Rust now mirrors the C++ semantics, the golden replay was regenerated deliberately (that column only), and the gate is clean.
- **The release APK could not boot before this.** The Rust library carried no `SONAME`, so CMake linked it by absolute path and the linker baked `C:/Users/.../libmotocross_ffi.so` into `DT_NEEDED`; on the device the native library failed to load and the app died in `onCreate`. The build script now passes `-Wl,-soname,libmotocross_ffi.so` and verifies it with `llvm-readelf` for all three ABIs, CMake links by name, and CI runs the same check.
- **A missing native library is no longer a crash.** `NativeCallGuard` wraps every JNI entry point: if the library cannot load, calibration, sensor ingestion and the cluster read return neutral values and the app keeps running with the C++-only behaviour instead of throwing `UnsatisfiedLinkError` on the main thread.
- **The release build compiles its own Rust.** The APK workflow installs a pinned Rust toolchain and `cargo-ndk`, builds `arm64-v8a`, `armeabi-v7a` and `x86_64` before Gradle, and refuses to continue if any `.so` is missing its `SONAME` or carries an absolute path. No hand-built binary is shipped.
- **Proof on a device.** The debug APK was installed on an x86_64 emulator: both `.so` files load, `FATAL EXCEPTION` and `UnsatisfiedLinkError` count zero, the cluster draws. The 60-minute mixed-ride parity run (A3) and the arm64 step budget (A4) stay on the reference phone; until they are recorded, the shadow flag stays admin-only and off.
- **Docs corrected.** The README now states the real wheelie lift-off floor — 1.8 m/s in both engines, not 8 km/h — and `docs/RUST_MIGRATION.md` links the shadow-mode contract.
- **No persisted-schema change.** `cluster_document`, its keys and the backup rules are compatible with v5.10.0; garage, odometers, trips, records and saved designs survive an in-place update.

### 🚀 New in v5.10.0 — "Kontak" (Ignition)
- **The cold-start sequence speaks every language the app does.** The USTlabs ignition animation — its tagline, the "TORQUE CURVE · GEAR · SHIFT-LIGHT" line, the cluster/brand counters, "IGNITION SEQUENCE", "SYSTEM CHECK n%", "SYSTEM READY" and "TAP TO SKIP" — now comes from seven `LAUNCH_*` keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский instead of hardcoded English and Turkish.
- **The tachometer no longer matches a translated string.** Its green "ready" colour was chosen by comparing the text with the literal `"SYSTEM READY"`, which would have silently stopped working the moment that text was translated; it now takes a `ready` flag, so the colour and the wording can never drift apart.
- **`%d` counters are formatted, not concatenated.** The cluster and brand counts and the system-check percentage go through `String.format(Locale.US, …)`, and `LocalizationQualityTest.everyPlaceholderSurvivesTranslation` fails the build if any language drops a placeholder.
- **The C++20 engine builds warning-free.** Four `-Wall -Wextra` warnings are gone: the unused `longitudinalJerkMs3` parameter (and its JNI argument), the now-unused `jerkXMs3` local, and three dead fields (`upshiftDipDetected_`, `upshiftDipElapsedSec_`, `lastSpeedMs_`). No behaviour change — the shift detector still runs on `shiftCooldownSec_` and the EKF still publishes jerk in the telemetry pack.
- **The release tag and APK filename are derived from the build.** A new CI step reads `versionCode`/`versionName`, refuses a `versionCode` that is not `major*10000+minor*100+patch`, refuses a `v*` tag that disagrees with `versionName`, and feeds the tag, release title, artifact name and APK filename — so a version bump is one edit instead of four literals that can drift.
- **No schema change.** The persisted document, its keys and the backup rules are byte-for-byte compatible with v5.9.19; an in-place update keeps the garage, odometers, trips and records.

### 🏷️ v5.9.19 — "Etiket" (Label)
- **The last Turkish-only controls in the studio are translated.** The drag readout ("SÜRÜKLE … EĞİK"), the "KIRMIZIDA YANIP SÖNSÜN" LED chip, the "SÜRPRİZ TASARLA" button, the "KANALLARI SIFIRLA" action, the "SABİT" channel pin and the gallery counters ("≈ N kombinasyon", "N bileşen seçili", the preview footer count) now come from ten new keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский.
- **The body-off warning is one sentence with a hole in it.** `BUILDER_HIDDEN_READOUTS` carries a `%s` placeholder and the missing-readout list is formatted into it, so every language controls its own word order instead of gluing a translated list onto a Turkish prefix.
- **`everyPlaceholderSurvivesTranslation` is the new gate.** It compares every `%d` / `%s` in every key with the Turkish reference across all nine languages; a translation that drops a placeholder fails `gradle test` before the release, so no language shows a bare number or a dangling word.
- **Türkçe is byte-identical.** Every TR value is the exact string v5.9.18 showed, so the reference screen did not move; the other eight languages read their own copy.
- **`BuilderLocalizationCoverageTest` covers the new families.** A `BUILDER_DRAG_*`, `BUILDER_LED_*`, `BUILDER_COUNT_*`, `BUILDER_HIDDEN_*` or `BUILDER_CHANNEL_*` key that the builder never reads fails the build.
- **No rendering, layout or data change.** These are compiled labels; `cluster_document`, the garage, odometers, trips, saved designs and the 400 Hz engine are untouched.
- **Also in this build:** the v5.9.18 component names, v5.9.17 studio notes and dialog actions, v5.9.16 scale-band labels and every release below.

### 🧩 v5.9.18 — "Bileşen" (Component)
- **All 32 component names are translated.** Core readouts and data cards — "Speed", "Gear", "Digital RPM", "Shift LED", "Fuel", "Temp", "Range", "Odometer", "Trip A", "Clock", "Lean", "Battery", "Ride time", the 0-100 sprint, averages, peaks, power, torque, acceleration, wheelie timers and the GPS cards — come from thirty-two `BUILDER_WIDGET_*` keys in all nine languages.
- **The whole studio uses them.** The core and data component pickers, the free-placement selector, the body-off missing-readout warning and the drag readout all read `CustomGaugeWidget.localizedLabel(language)`, so no screen mixes translated controls with Turkish component names.
- **Türkçe is byte-identical.** Every TR value is the exact string the catalog's `label` returned in v5.9.17; the catalog keeps that Turkish label for internal use and the UI reads the catalogued one.
- **`BuilderLocalizationCoverageTest` counts the names too.** A `BUILDER_WIDGET_*` key that the builder never reads fails `gradle test`, and `LocalizationQualityTest` adds the international `TRIP A` / `TRIP B` / `0-100` labels to its shared-term allowlist rather than letting them read as untranslated Turkish.
- **No rendering, layout or data change.** These are compiled labels; `cluster_document`, the garage, odometers, trips, saved designs and the 400 Hz engine are untouched.
- **Also in this build:** the v5.9.17 studio notes and dialog actions, v5.9.16 scale-band labels, v5.9.15 hit-box fix, v5.9.14 haptic grip and translation gate and every release below.

### 📝 v5.9.17 — "Metin" (Text)
- **The studio's prose now speaks nine languages.** Four explanatory notes — the palette introduction, the channel rule (AUTO follows the palette, a pinned channel survives), the hue-shift scope (accents only) and the gallery deletion rule — come from four `BUILDER_NOTE_*` keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский.
- **The preview header and the dialog buttons follow.** "Live preview", the "drawn at 2.15:1" aspect line, "Cancel", "Save and select" and "Update" are catalogued as `BUILDER_PREVIEW_*` / `BUILDER_ACTION_*`, so the builder dialog no longer mixes translated controls with Turkish actions.
- **Türkçe is byte-identical.** Every TR value is the exact string v5.9.16 showed, so the reference screen did not move; the other eight languages read their own copy instead of Turkish prose.
- **`BuilderLocalizationCoverageTest` counts the new keys too.** A catalogued `BUILDER_NOTE_*`, `BUILDER_PREVIEW_*` or `BUILDER_ACTION_*` key that the builder never reads fails `gradle test` before the release.
- **No rendering, layout or data change.** These are compiled labels; `cluster_document`, the garage, odometers, trips, saved designs and the 400 Hz engine are untouched.
- **Also in this build:** the v5.9.16 scale-band labels, v5.9.15 hit-box fix, v5.9.14 haptic grip and translation gate, v5.9.13 body labels, v5.9.12 help fix and every release below.

### 📐 v5.9.16 — "Ölçek" (Scale)
- **The scale-geometry and band controls are translated.** "Arc width", "scale rotation", "direction", "label step", "band thickness" and "accent tick" now come from six new `BUILDER_SCALE_*` / `BUILDER_BAND_*` keys in Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский. Every Turkish string is byte-identical to v5.9.15, so the TR screen did not move.
- **Their help lines survive the translation.** All six controls read `layoutHelp(key, language)`: the Turkish paragraph in TR (unchanged, still from `builderHelp`) and an English `layoutHelpEn` entry in the other eight languages — the same contract as the layout and body panels.
- **`BuilderLocalizationCoverageTest` now guards the new keys.** It fails the build if a `BUILDER_SCALE_*` / `BUILDER_BAND_*` key is catalogued but never read, if a `layoutHelp` key has no English copy, or if a Turkish help label went missing.
- **No rendering, layout or data change.** These are compiled labels; `cluster_document`, the garage, odometers, trips, saved designs and the 400 Hz engine are untouched.
- **Also in this build:** the v5.9.15 hit-box fix, v5.9.14 haptic grip and translation gate, v5.9.13 body labels, v5.9.12 help fix, v5.9.11 catalogued geometry panel and every release below.

### 🔍 v5.9.15 — "İsabet" (Hit)
- **A large speed digit is grabbable along its whole width.** The free-placement hit box was derived only from the component's `scalePercent`, while `fontScalePercent` draws the speed and digital-RPM digits up to 150 % and the gear badge by +17.5 %. Touching the visible edge of an enlarged digit therefore grabbed nothing, and the drag died on empty space.
- **The box now grows exactly as the glyphs do.** `nearestFreeformWidget` multiplies the half extents by the same factor for `SPEED` and `RPM_DIGITAL` and by 35 % of the increase for `GEAR`; fuel, temperature and every other card keeps its box, so a bigger digit cannot steal a neighbouring card's touch.
- **`digitHitBoxesFollowTheFontScale` is the gate.** The new test proves a touch just outside the 100 % box grabs the widget at 150 %, for all three digit widgets, and still returns `null` for a data card. Reverting the multiplier fails the test.
- **No rendering, layout or data change.** Only the touch geometry moved; saved layouts, `CustomGaugeDetail`, the garage, odometers and the 400 Hz engine are untouched.
- **Also in this build:** the v5.9.14 haptic grip and translation gate, v5.9.13 body labels, v5.9.12 help fix, v5.9.11 catalogued geometry panel, v5.9.10 layout translation and reset fix and every release below.

### ✋ v5.9.14 — "Dokunma" (Touch)
- **The studio answers when your finger grabs a component.** Dragging a component in the free-placement preview now fires one short haptic tick as the selection moves to the component under your finger. Empty space stays silent, so the tick also tells you why nothing moves.
- **A new test locks the translation surface.** `BuilderLocalizationCoverageTest` reads `CustomGaugeBuilder.kt`: every `layoutHelp` key must have its English `layoutHelpEn` copy and its Turkish `builderHelp` label, and every catalogued `BUILDER_LAYOUT_*` / `BUILDER_BODY_*` key must actually be read by the builder. A forgotten copy or an orphaned key now fails `gradle test` before the release, not after.
- **Nothing else moves.** No persisted field, no renderer path, no cluster or engine change; the tick is the only runtime behaviour difference and the Turkish screen is otherwise identical.
- **Also in this build:** the v5.9.13 body labels, v5.9.12 help fix, v5.9.11 catalogued geometry panel, v5.9.10 layout translation and reset fix, v5.9.9 maintenance pass, v5.9.8 drag precision and dock clearance and every release below.

### 🧱 v5.9.13 — "Gövde" (Body)
- **The texture, depth and panel controls are translated.** "Background texture", "panel bezel", "texture opacity", "edge glow", "panel edge line", "frame thickness", "header block", "bottom panel height" and "card spacing" now come from nine new `BUILDER_BODY_*` keys in all nine languages. Every Turkish string is byte-identical to v5.9.12, and the Turkish help lines still appear because those are keyed by the unchanged Turkish label.
- **The chip values stay as they are.** Backdrop, bezel and panel-edge options are drawn from their enum short labels, so only the control titles needed translating; no saved design, palette or layout changes.
- **`LocalizationQualityTest` checks all nine keys** in every language: no missing key, no silent Turkish reuse and no Turkish-only letters.
- **No schema change.** These are compiled constants; the garage, odometers, trips and ride records are untouched by an in-place update.
- **Also in this build:** the v5.9.12 help fix, v5.9.11 catalogued geometry panel, v5.9.10 layout translation and reset fix, v5.9.9 maintenance pass, v5.9.8 drag precision and dock clearance and every release below.

### 🧭 v5.9.12 — "Yardım" (Help)
- **A translated label no longer loses its explanation.** The builder's help lines are keyed by the Turkish label, so once the free-placement controls were translated the lookup stopped matching outside Türkçe and the paragraph vanished. The eleven catalogued controls now read `layoutHelp(key, language)`: the Turkish copy in TR (byte-identical to v5.9.11) and an English `layoutHelpEn` entry in the other eight languages.
- **The rule matches section help.** `sectionHelpEn` already served English copy until translated help exists; control help now follows the same contract, so a translated label never sits above a Turkish paragraph and the English text can be translated key by key later.
- **No rendering or data change.** The help lines are builder-only text: `CustomGaugeDetail`, the persisted document, the 307 clusters and the 400 Hz engine are untouched, and the `TR` screen is exactly the previous build.
- **Also in this build:** the v5.9.11 catalogued geometry panel, v5.9.10 layout translation and reset fix, v5.9.9 maintenance pass, v5.9.8 drag precision and dock clearance, v5.9.7 layout work and every release below.

### 🗂️ v5.9.11 — "Katalog" (Catalog)
- **The free-placement and geometry sections now read from the catalog.** The two switches of section 30 ("free placement" and "draw the body"), their descriptions, the manual start-angle switch, start angle, arc/ring radius, horizontal and vertical centre shift, and the footnote under them are now `BUILDER_LAYOUT_*` keys in all nine languages. Eleven new keys; every Turkish string is byte-identical to the previous build.
- **Turkish help lines are unchanged.** `builderHelp` is still keyed by the Turkish label, so the Turkish help paragraph under each slider appears exactly as before; in the other eight languages the translated label is shown without a Turkish paragraph under it.
- **`LocalizationQualityTest` guards the new keys** in all nine languages — no missing key, no silent Turkish reuse, no Turkish-only letters.
- **No schema change.** Translation keys are compiled constants, not persisted fields; an in-place update keeps garage, odometers, trips and records.
- **Also in this build:** the v5.9.10 layout translation and reset fix, v5.9.9 maintenance pass, v5.9.8 drag precision and dock clearance, v5.9.7 layout work and every release below.

### 🌍 v5.9.10 — "Yerelleştirme" (Localization)
- **The freeform layout panel is translated.** "Edited component", the drag hint, horizontal/vertical position, scale, rotation, skew, opacity and both reset buttons now come from the translation catalog in all nine languages. These were the last hardcoded Turkish labels in the freeform layout block; the Turkish strings are byte-identical to the previous build.
- **"Place all automatically" now really resets.** It used to copy the current default grid into `widgetLayouts`, freezing that snapshot into the design. It now clears the saved placements, so every component falls back to the live `defaultWidgetLayouts` — the same contract the per-widget reset always had — and later grid improvements reach existing designs.
- **`LocalizationQualityTest` covers the ten new keys** in every language, with no Turkish fallback and no Turkish-only letters. The 31 section titles and 29 navigation keys it already guarded are unchanged.
- **No schema change.** Placements are still the same persisted `widgetLayouts` list; clearing it is a normal edit, and an in-place update keeps garage, odometers and records.
- **Also in this build:** the v5.9.9 maintenance pass, v5.9.8 drag precision and dock clearance, v5.9.7 layout work and every release below.

### 🧰 v5.9.9 — "Bakım" (Maintenance)
- **The gauge builder stops boxing its numbers.** All 28 numeric and colour state fields in `CustomGaugeBuilder` now use `mutableIntStateOf` / `mutableLongStateOf`, and the two RPM doubles use `mutableDoubleStateOf`. The old `mutableStateOf(0)` allocated a boxed value on every slider move; nothing about the saved design or the rendered result changes.
- **SharedPreferences writes go through the KTX editor.** Ten `edit().putX().apply()` chains in `AppLock`, `AdminSession`, `AppPreferencesRepository` and `BikeDatabaseRepository` became `edit { }` blocks with the same asynchronous apply semantics, and the update deep link uses `String.toUri()`.
- **CI pins the Gradle version this repository is verified with.** The wrapper and workflow move from 8.11.1 to 8.13, `actions/upload-artifact@v7` and `softprops/action-gh-release@v3` replace the last two Node 20 actions, and the signed build, lint gate and release-asset assertion are unchanged.
- **No schema change.** The persisted document, its keys and the backup rules are byte-for-byte compatible with v5.9.8; an in-place update keeps garage, odometers and records.
- **Also in this build:** the v5.9.8 drag precision and dock clearance, v5.9.7 layout work, the v5.9.6 lock and every release below.

### 🎚️ v5.9.8 — "Hassasiyet" (Precision)
- **A slow drag is no longer rounded to zero.** Each pointer event moved the layout by `roundToInt(delta)`, and a 120 Hz touch stream delivers fractions of a percent: eight 0.25 % events produced eight zeros and the component stayed put. `CustomGaugeConfig.freeformDragStep` now rounds the visible step and carries the leftover into the next event, so slow movement accumulates, fast drags still snap exactly as before, and the remainder is reset at every drag start, end and cancel.
- **Body-off core readouts no longer sit under the dock.** With the body off, the gear digit on the bar forms was placed at y = 64 % with a 10 %-tall box — bottom 74 %, while the data dock starts between 70 % and 72.8 % depending on `dockHeightFactor`. `coreReadoutLayouts` now pulls each core component up by its own drawn half-height and scale until its box ends above the dock, and leaves the default grid alone when no data cards draw a dock at all.
- **The layout tests cover both fixes.** `CustomGaugeLayoutTest` asserts that all four core readouts clear the dock on all 12 forms at 70 % and 72.8 %, that no dock means no movement, and that 8 × 0.25 % drags produce 2 % of motion in both directions while a fast 7.6 % drag still lands on 8.
- **CI moves to Node 24.** `actions/checkout@v5`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6` and `actions/upload-artifact@v5` replace the deprecated Node 20 tags; the pinned Gradle 8.11.1, the lint gate and every APK signature check are unchanged.
- **Also in this build:** the v5.9.7 body-off readouts and per-widget hit boxes, v5.9.6 lock, v5.9.5 security audit, v5.9.4 radial axes and every release below.

### 🧩 v5.9.7 — "Yerleşim" (Layout)
- **"GÖVDEYİ ÇİZ" now hides only the body.** Switching it off removed the arc, ticks, needle and band **and** the speed, gear and RPM digits with them, leaving a data dashboard with no speed on it. `drawCustomCoreReadouts` now places the four core components on the form's default grid, so the switch does what its name says; a component you deselected is still not drawn.
- **A drag moves the component under your finger.** Freeform dragging used to move whichever component was selected last, so grabbing the speed digits could move the fuel card. `nearestFreeformWidget` tests each component's own hit box first — the speed digits, a 64 %-wide LED strip and an 18 % × 9u data card are very different targets — scaled by that component's `scalePercent`, then falls back to the nearest centre within 16 %. Empty space returns `null` and nothing moves.
- **28 data cards no longer pile up.** The default freeform grid used one fixed card size on three rows and overlapped once enough data components were selected. It now spans y 66–94 % in up to six columns and derives a card scale from the column/row pitch (`fitScale`, 40–100 %), so the default arrangement stays legible at any density. A saved layout is never rescaled.
- **The preview shows what you hold.** A crosshair marks the selected component's centre in the live preview, because the drag target now follows the finger rather than the selection.
- **The "off" warning covers every core readout.** `CustomGaugeConfig.hiddenCoreReadouts` lists all four core components, so turning gear off is reported too; before, only speed and RPM were named.
- **`CustomGaugeLayoutTest`** locks the three promises: every selected component gets exactly one grid slot, no two default data cards intersect on any of the 12 forms, and every component has a positive hit box (the LED strip is grabbable from its end).
- **`GaugeSpeedRpmContractTest`** walks the 12 OEM geometry entry points and fails the build if one of them reaches neither `speedValue` nor an RPM read — every cluster style has to show both.
- **Code health.** Two `StateFlow.value`-in-composition lint errors fixed with `remember`, `SDK_INT` guards that could never be false at minSdk 26 removed, four unused colours and an unused string deleted, `CcTextFieldColors` → `ccTextFieldColors`, and **`gradle lintDebug` now runs in CI** before the release build — a lint error blocks a publish instead of shipping.
- **Also in this build:** the v5.9.6 lock, v5.9.5 security audit, v5.9.4 radial axes and every release below.

### 🔐 v5.9.6 — "Kilit" (Lock)
- **A settings lock that leaves the cluster alone.** Pick a 4–8 digit PIN in Settings → USTLABS and the control center — garage, settings, odometer reset — asks for it, while the live speed/RPM cluster stays on screen. The lock re-arms whenever the app goes to the background, so a phone left on the mount does not hand over the garage.
- **The PIN is never stored as text.** A 16-byte random salt and 120 000 rounds of PBKDF2-HMAC-SHA256 are kept in their own `motocross_lock_v1` preferences file, outside `cluster_document`: no schema bump, no PIN in a backup, and the diagnostics panel keeps its own separate lock. It is a steering lock, not a vault — the app says so, because root access or Android's clear-data always wins locally.
- **Wrong attempts cost time.** Five failures wait 30 seconds, ten wait 5 minutes, fifteen wait 15 minutes, and a guess made during the wait never reaches the hash. The countdown is a language-neutral `mm:ss`.
- **"I forgot the PIN" does not wipe your garage.** It asks the device's own screen lock and only then removes the lock; on a phone with no screen lock the app refuses to invent a weaker path and points at Android's clear-data screen instead.
- **Five new JVM tests** (`AppLockPolicyTest`) lock the PIN format, the three lockout steps, the countdown, the reboot-stale deadline and the private prefs file name; `AppLock` reads its numbers from the same `AppLockPolicy` object.
- **Small fix:** the ignition animation said `v1.0.5-PRO` since the first build; it now reads `BuildConfig.VERSION_NAME`, so it cannot drift again.
- **Also in this build:** the v5.9.5 security audit, v5.9.4 radial axes, v5.9.3 studio audit, v5.9.2 health work and v5.9.1 translations below.

### 🛡️ v5.9.5 — "Güvenlik" (Security)
- **"No network" is enforced, not just claimed.** `SecurityAuditTest` parses `AndroidManifest.xml` and fails when a network permission appears, when a permission outside the five sensor/GPS/audio/wake-lock ones is declared, when a second exported component is added, or when `java.net.*`, okhttp or a WebView shows up in the source. All four gates run in the release workflow before the APK is built.
- **The diagnostics unlock no longer travels in a backup.** `backup_rules.xml` (Android 11 and older) and `data_extraction_rules.xml` (Android 12+) keep `motocross_admin_v1` and the reserved `motocross_lock_v1` out of cloud backup and device-to-device transfer, while `cluster_document` — garage, odometers, trips, records — is still backed up and restored.
- **Settings prints the permissions the installed APK actually declares**, read from `PackageManager` instead of a hardcoded sentence, next to the reminder that the diagnostics and app locks never enter a backup.
- **Also in this build:** the v5.9.4 radial-axis audit, v5.9.3 studio audit, v5.9.2 health work and v5.9.1 translations below.

### 🎡 v5.9.4 — "Yay" (Arc)
- **The six radial controls now say when they do not apply.** Arc width, scale rotation, direction, arc/ring radius, start angle and the needle-cap shape are read only by `drawCustomArc` and `drawCustomRing` — a bar, a vertical rail, a staircase, a split column or a dot matrix has no arc to sweep or rotate. Those rows in sections 12, 15 and 31 now carry the same warning line as v5.9.3's detail axes, in all nine languages.
- **Thirteen axes, one verified table.** `GaugeCapabilities` covers seven detail axes and six radial ones; `GaugeCapabilityMatrixTest` proves every row against the renderer's call graph, and the reference forms (arc, ring) must draw all thirteen.
- **The pipeline can no longer publish an empty release.** The publish step uploads `MotoCross-v*.apk` instead of a hardcoded file name, and a new step fails the build when a release ends up with no APK asset. v5.9.3 went out without one — that is the silent failure this closes; its APK is attached now.
- **Also in this build:** the v5.9.3 studio audit, v5.9.2 health work and v5.9.1 studio translation below.

### 🎯 v5.9.3 — "Atölye Denetimi" (Studio Audit)
- **The studio now says when an axis will not be drawn.** Seven of the fine-tuning axes exist only for some body families: tick colour, tick scale and scale radius have no ticks on `DUAL_VERTICAL` / `STAIRCASE` / `SPLIT_COLUMNS`; needle colour, needle length and cap size have no needle on `BAR` / `VERTICAL` / `DUAL_VERTICAL` / `STAIRCASE` / `SPLIT_COLUMNS`; the peak marker is drawn only by arc, ring and the dot matrix. Turning one of those knobs used to change nothing at all, with no explanation. Each such row now carries a warning line — *"This form does not draw this axis"* — in all nine languages.
- **The table comes from the renderer, not from a guess.** `catalog/GaugeCapabilities.kt` maps the 12 form values to the 8 drawing families; `GaugeCapabilityMatrixTest` reads `CustomGaugeRenderer.kt`, builds its call graph and asserts that every axis is drawn exactly where the table claims. Wiring an axis into a new form without updating the table fails the build.
- **Nothing is locked or deleted.** The value is still stored and applies the instant you switch to a form that draws it; the note is information, not a restriction. Defaults render exactly as before and no schema field moved.
- **Also in this build:** the v5.9.2 health work and the v5.9.1 studio translation below.

### 🌡️ v5.9.2 — "Sağlık" (Health)
- **The cluster stops cooking the phone.** `runtime/DeviceStatus` reads the Android thermal status (API 29+) and the battery temperature every 15 seconds and picks a frame cadence: **120 FPS** when cool, **60 FPS** from `MODERATE` or 40 °C, **30 FPS** from `SEVERE` or 45 °C. The render loop skips telemetry publishes instead of drawing every frame, and `dt` still comes from the real interval, so speed, odometer, trips and shift-light timing stay correct at every cadence.
- **Battery in the Control Center header.** A `BATTERY` readout joins SPEED / GEAR / RPM / SHIFT: green while charging, orange under 30 %, red under 15 %. Unknown values show `--` rather than a fake number.
- **The policy is a pure function** (`policyFps`) with five JVM tests: thresholds, system-thermal precedence and unknown temperature. No schema change — nothing new is persisted.
- **Also in this build:** the v5.9.1 studio translation work below.

### 🌍 v5.9.1 — "Dil" (Language)
- **The Custom Studio navigates in your language.** All **six group headers** (IDENTITY · BODY · SCALE & NEEDLE · COLOR & LIGHT · DATA · LAYOUT), their subtitles, the **31 section titles**, the Simple/Expert bar, its counters and the dialog header are now read from the translation catalog instead of hardcoded Turkish — in **Türkçe, English, Deutsch, Italiano, Español, Français, 日本語, Português and Русский**.
- **Turkish stays pixel-identical.** Every TR value is the exact string the screen showed before, so an existing design or screenshot does not move by a pixel.
- **Section help is keyed by section identity, not by its printed title.** The one-line explanation under each header therefore survives a language switch; outside Turkish it is served from the English copy that ships with the app.
- **Four new test gates** (`LocalizationQualityTest`): every language must carry every key, no language may silently reuse the Turkish text, Turkish-only letters (ı, ğ, ş, İ) may not leak into other languages, and the studio must keep exactly 31 section titles plus its 29 navigation strings. The release workflow now runs `gradle test` **before** it builds, so a broken catalog stops the release instead of shipping.
- **No schema change.** v5.9.1 still reads and writes document schema v5.

### 🧭 Previous release — v5.9.0 "Düzen" (Order)
- **31 builder sections → 6 collapsible groups.** **KİMLİK** (name, typography, view switches) · **GÖVDE** (form, style package, texture, depth, panel scale) · **ÖLÇEK & İBRE** (RPM range, scale geometry, band, needle physics, tick geometry) · **RENK & IŞIK** (palette, colour lab, 19 channel colours, colour engine, shift-LED family) · **VERİ** (core/data components, gear pod, speed-unit typography, card corners) · **YERLEŞİM** (free placement, manual geometry). Section numbers now read 01 → 31 in the same order the groups are listed; before, one feature's controls could sit in three unrelated places.
- **BASİT / UZMAN switch.** Simple shows 11 controls — name, typography, view switches, form, style package, RPM range, palette, shift LED, core components, data components, free placement. Expert shows all 31 sections. No control is deleted and no saved design changes.
- **Admin & diagnostics panel (hidden).** Tap the **"Simülatörü etkinleştir"** label seven times within six seconds (Simulator tab); an **ADMIN** tab appears in the navigation rail. It reads local state only: build + ABI + device, battery level / temperature / charging, Android thermal status (API 29+), heap, GNSS fix age / accuracy / satellites, whether the C++20 engine loaded, document size and schema, backup keys, missing translations, and the raw `cluster_document` JSON with copy-to-clipboard. No network, no analytics, no account — the app still has **no `INTERNET` permission**.
- **The admin lock lives in its own preferences file** (`motocross_admin_v1`): it never enters the vehicle document, the schema version does not move and no backup carries it. **PANELİ KİLİTLE** closes it and the tab disappears again.

### 🎛️ Studio Recap — 12 Forms · 23 Palettes · 32 Components · 40 Fine-Tuning Axes
- **SERBEST YERLEŞİM** places every component anywhere (drag or X/Y) with per-component scale (40–260 %), rotation (−180…180°), horizontal skew (−45…45°) and opacity (15–100 %); missing placements fall back to a form-aware grid. **GÖVDEYİ ÇİZ** hides the arc, ticks, needle and band for a pure widget dashboard.
- **19 independent colour channels, 2 font-family axes with 13 real Android families each, 9 geometry axes, 4 shift-LED behaviour axes and a hue / saturation / brightness colour engine.** Every channel carries an **OTO** (follow the palette) and a **SABİT** (pin) chip, so a pinned colour survives a palette change.

### 🔑 In-place updates
- Releases are signed with one permanent 4096-bit RSA key and CI verifies the certificate before publishing, so every update installs over the previous build and keeps your garage, odometers, trips and records.

### 📲 Direct Installation on Android:
1. Download the **MotoCross APK** from the **Assets** section below directly to your Android smartphone or tablet.
2. Tap the downloaded APK file and allow installation from unknown sources if prompted.
3. Launch **MotoCross** and grant **Location (High-Accuracy GPS Doppler)** and **Microphone (Acoustic FFT RPM)** permissions.
