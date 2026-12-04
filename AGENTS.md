# AGENTS.md

Guidance for coding agents working in **MotoCross (OEM-Cluster Pro)**.

## Web research (Exa)

This repo's agent sessions have Exa semantic web search. Use it for facts that live
outside the repository, not for code that is already here:

- OEM instrument-cluster layouts, TFT/NegLCD/analog-digital styles, shift-light behavior
  of the 105 catalog models (`app/src/main/java/com/oemcluster/pro/catalog/`,
  `.../renderer/Oem*Renderers.kt`).
- Motorcycle mechanical data: sprockets, gear ratios, primary reduction, tire sizes,
  idle/redline RPM, torque and power curves (`.../domain/BikeMechanicalProfile.kt`,
  `.../data/BikePresetCatalog.kt`).
- Current Android/NDK/Compose/CMake API behavior and release notes
  (prefer Exa, then Context7 for library docs).
- Release, regulatory, or unit-conversion facts that would otherwise be recalled
  from memory.

Do not use it to answer questions about this codebase, and do not use it where a
`grep`/`read` of the repo gives the answer.

### Tools available

| Tool | Use for |
| --- | --- |
| `exa_web_search_exa` (MCP) | Ranked web results with excerpts. Takes `query` **and** `objective`. |
| `exa_web_fetch_exa` (MCP) | Full page text for URLs you already have. |
| `websearch` (built-in) | Same Exa provider, one-shot search from the agent loop. |
| `POST https://api.exa.ai/search` | Scripted checks, batch lookups, JSON you want to parse. |
| `POST https://api.exa.ai/contents` | Extraction from known URLs, freshness control, per-URL status. |

### Rules

1. **Always send `objective` with a search.** It is required by the MCP tool and it is
   what makes the second search better than the first. State the goal of the step,
   which sources should rank first, what to exclude, and which facts to pull.
2. **Search is one request, not a form.** Send `query` plus `contents: { highlights: true }`
   and nothing else. Add a parameter only when this task needs it:
   `type: "deep"` for synthesis across many pages, `numResults` when the context
   budget is a deliberate choice, domain filters when the user asked for a hard
   allowlist/blocklist.
3. **Describe the page you want in natural language.** Subject, model name, year,
   document type ("owner's manual", "service manual", "spec sheet"), and the figure
   you need. Recency belongs in the query ("2026", "latest"), not in `maxAgeHours`
   (that controls crawl cache age, not publication date).
4. **Pick one content mode.** `highlights` by default; `text` only when broad page
   context is genuinely needed; `summary` only when Exa-side synthesis was asked for.
   Never stack them. On `/search` they live inside `contents`; on `/contents` they are
   top-level fields.
5. **Quote the source.** When a value in code, a preset, or a README table came from
   the web, keep the URL next to it (code comment, commit message, or the reply).
6. **Verify before trusting.** Cross-check the number against a second source, then
   write it into a test (`app/src/test/java/com/oemcluster/pro/BikeAndGaugeAuditTest.kt`)
   if it must stay correct.
7. **Don't build lists of companies, people, or long multi-hop research with `/search`.**
   That is the Exa Agent API (`POST https://api.exa.ai/agent`): set `effort` explicitly,
   poll until a terminal status, and check how the run ended before reading `output`.

### Raw request (Windows PowerShell)

The key lives in the `EXA_API_KEY` user environment variable. Never inline it.

```powershell
$body = '{"query":"2023 Yamaha MT-07 owner manual final drive gear ratio","contents":{"highlights":true}}'
Invoke-RestMethod -Uri 'https://api.exa.ai/search' -Method Post `
  -Headers @{ 'x-api-key' = $env:EXA_API_KEY } -ContentType 'application/json' -Body $body |
  Select-Object -ExpandProperty results | Select-Object title, url, @{ n = 'hl'; e = { $_.highlights[0] } }
```

`Authorization: Bearer $EXA_API_KEY` is accepted in place of the `x-api-key` header.

### Credentials

- `EXA_API_KEY` is a **user environment variable**; restart the editor or terminal after
  changing it.
- The Exa MCP server in `~/.config/opencode/opencode.json` reads it through
  `"x-api-key": "{env:EXA_API_KEY}"`. Never write the literal key into that file, into
  `.env` files, into `gradle.properties`, or into the app.
- The Android app has **no `INTERNET` permission** and speaks to no network. Adding an
  in-app Exa call is a product and security decision (key exposure in a distributed
  APK), not a refactor: it needs a proxy you control, plus `INTERNET` in
  `app/src/main/AndroidManifest.xml`. Do not add it on your own.

## Build

No Gradle wrapper scripts are committed (only `gradle/wrapper/gradle-wrapper.properties`).
CI installs Gradle 8.13 and calls it directly, so do the same locally:

```bash
gradle assembleDebug   # APK + Rust core (JDK 17, NDK 27.0.12077973; Gradle runs cargo)
gradle test            # JVM unit tests (catalog audit, gear guard, GPS, ride math)
gradle lintDebug       # Android lint; warnings pass, errors fail
cd rust && cargo test --workspace   # physics, EKF, ECU and acoustic parity
```

The telemetry/ECU core is Rust (`rust/crates/motocross-core`, `motocross-jni`), not C++. Gradle
invokes `cargo build --release` for `arm64-v8a`, `armeabi-v7a` and `x86_64` from `preBuild` and
packages `liboemcluster_native.so`; the NDK still supplies the cross linkers. A fresh machine
therefore needs the three targets before the first Android build:

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
```

CI runs `test` **and** `lintDebug` before `assembleRelease`, so a failing test or a lint error
stops a release instead of publishing it. The remaining lint warnings are deliberate — fixed
orientation for a dashboard, `HIGH_SAMPLING_RATE_SENSORS`, pinned dependency versions, the
`mipmap-anydpi-v26` qualifier adaptive icons need, and two KTX hints in the debug audit
activity and the renderer's canvas transform — so fix what is real and do not silence the
rest with a baseline or `abortOnError false`.

**The release dexer has one known trap.** AGP 8.9.1 dexes release builds with R8 8.9.32, whose
register allocator throws `NoSuchElementException` when a method with many live locals invokes a
very large constructor. `UnifiedTelemetryState` has 130 parameters (~198 register slots), and
`tick120HzFrame` broke the signed release build exactly this way while `assembleDebug` (D8 debug
mode) stayed green. Keep such a call in a small dedicated helper (`buildTelemetryState` in
`NativeTelemetryEngineBridge`) instead of the hot, local-heavy frame loop. Build-tools 35 and 36
`d8` dex the same classes cleanly, so the bug belongs to the AGP-bundled 8.9 dexer, not to the
code.

The Golden Rule of the README still applies: `BikeMechanicalProfile` (My Garage) is the
only mechanical source of truth, and the 307 catalog clusters are pure visual skins.

## Release

`.github/workflows/android-apk.yml` publishes a GitHub Release on every push to `main`
(and on `v*` tags). The tag, the release title, the artifact name and the APK filename are
**derived** from `app/build.gradle.kts` by the `Read and verify app version` step, so a release
is one edit: `versionCode` and `versionName`. The step refuses a `versionCode` that is not
`major*10000 + minor*100 + patch` (5.10.0 → 51000) and refuses a `v*` tag that disagrees with
`versionName`; the release body is written by hand in **`.github/release-notes.md`**, so add the
new section there in the same commit.

**The release body is a file, not a YAML block scalar.** v5.10.0 shipped a workflow that GitHub
refused to start — the run had zero jobs and was listed under its file path — and the only
difference from the working v5.9.19 file was that the ~160-line release body had grown inside
`body: |`. Each quarter of the same text parsed on its own, the whole text did not, and the same
body as plain filler of the same size did, so the cause is that block scalar, not the workflow.
The body therefore lives in `.github/release-notes.md` and is read through `body_path` after
`Render Release Notes` replaces its `__VERSION__` token — expressions are **not** expanded inside
a `body_path` file, which is why the token exists. Do not paste the notes back into the workflow.

**The upload glob is not a version to bump.** `files: MotoCross-v*.apk` deliberately carries
no version number: v5.9.3 was published with an empty asset list because that line still named
the previous APK while `Prepare APK Package` wrote the new one, and `softprops/action-gh-release`
only warns when a listed file does not exist. The `Verify Release Asset` step is the guard —
it fails the run when the newest release has no APK, so never delete it. Do not reintroduce a
literal file name there.

**Never ship a debug-signed APK.** Android only installs an update whose signing certificate
matches the installed package; a `gradle assembleDebug` build is signed with a per-machine
throwaway key, so each CI release used to be un-installable over the previous one and users
had to uninstall, losing their data. The workflow therefore builds `assembleRelease` and signs
it with the permanent key from the `MOTOCROSS_KEYSTORE_*` repository secrets
(`build.gradle.kts` reads `MOTOCROSS_KEYSTORE_PATH` / `_PASSWORD` / `MOTOCROSS_KEY_ALIAS` /
`MOTOCROSS_KEY_PASSWORD`). Keep the keystore backup outside the repository, keep those secrets
in place, and keep the `apksigner verify` step: it is what stops a silently unsigned build from
being published. A manual `assembleRelease` without those env vars is unsigned by design.

## Runtime health

`runtime/DeviceStatus` owns the only device-health policy in the app: battery percent,
charging, battery temperature and the frame cadence. `MainActivity` calls
`DeviceStatus.refresh(context)` every 15 s and the frame loop reads
`DeviceStatus.targetFps.value` — never query `BatteryManager`/`PowerManager` from a draw
path.

- **Cadence contract:** `policyFps` is pure and tested (`DeviceStatusPolicyTest`): 120 FPS
  cool, 60 from `THERMAL_STATUS_MODERATE` or 40 °C, 30 from `THERMAL_STATUS_SEVERE` or
  45 °C, and an unknown temperature never throttles. System thermal status always outranks
  battery temperature.
- **Throttling means fewer publishes, not a different clock.** The loop gates telemetry on
  `minPublishNanos` while `dt` stays the real frame interval, so odometers, trip averages
  and shift-light timing remain correct at 120, 60 and 30 FPS.
- The Control Center header reads the same flows (`batteryPercent`, `charging`); do not add
  a second battery poller.

## Vehicle systems

`domain/VehicleSystemsModel` owns the values a real cluster derives from the machine, not
from the sensors: coolant temperature, battery voltage, oil pressure, fuel level and the
damped speed needle. Before it, every gauge showed a constant 88 °C and 12.6 V, and the
temperature gauge never moved.

- **One model, both paths.** `NativeTelemetryEngineBridge.tick120HzFrame` (Rust engine) and
  `publishSimulationFrame` (Kotlin simulator) advance the same `VehicleSystemsModel.shared`,
  so switching between simulation and a real ride does not reset the tank or the engine
  temperature. `resetVehicleSystems()` is the only reset, and it belongs to a bike change.
- **Fuel has one owner per path.** On a real ride the Rust ECU owns the tank and `b[57]` is a
  measurement (`fuelExternallyOwned = true`); in the simulator the driver's slider is a command
  and this model burns the tank. Treating a measurement as a command reset the tank every frame
  and bypassed the 2 s gauge damping, and the needle would have shown the ECU level with no lag.
- **Wall-clock, not frame count.** `dt` is the real frame interval clamped to
  `0.001..0.25 s`; a backgrounded app cannot drain the tank or overheat the engine in one
  step. Thermal mass, thermostat opening, heat soak and fuel flow are physical units
  (J/K, W, L/h), so the numbers can be checked against a service manual instead of tuned
  to look nice.
- **The gauge is damped, the model is not.** `displayedSpeedKmh` is a spring-damper, the
  fuel gauge follows the tank through a 2 s low-pass, and the temperature display lags the
  coolant by 1.2 s. Draw the sample the model returns; never feed `displayedSpeedKmh` back
  in as the target of a second filter.
- **The radiator has a real duty cycle.** Conductance is `(25 + 8 * v_m/s + 100 * fan) * thermostat`
  W/K, so 20 hp at a standstill cycles the fan between 103 °C and 96 °C instead of pegging the
  135 °C clamp. The fan latch is state, not a per-frame comparison; without it the needle
  flickers at the threshold.
- **Warnings are derived, not hardcoded.** `isLowBatteryVoltage()` / `isLowOilPressure()`
  in `GaugeRenderKit.kt` read the model fields, and the thresholds (`LOW_CHARGE_VOLTAGE`,
  `LOW_OIL_PRESSURE_BAR`, `OVERHEAT_CELSIUS`) exist once in `VehicleSystemsModel.Companion`
  so the lamp and the model cannot disagree. The simulation reports a healthy charging system
  whenever the engine runs — a motorcycle stator turns with the crank — so those helpers are
  guards for real telemetry, not fault generators. The oil lamp lights below 450 rpm, during
  the self-check sweep, and on a genuine sub-0.85 bar reading (0.0 included).
- `VehicleSystemsModelTest` is the gate: warm-up, fan switching, charging, oil pressure,
  needle lag, fuel burn, driver refill, reserve states and hostile (NaN/infinite) input.

## Custom gauge studio

`CustomGaugeConfig` carries layout, palette and the 28 effect axes. Anything finer —
colours, fonts, tick/needle proportions, LED behaviour, colour engine — lives in the nested
`CustomGaugeDetail` (`app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeDetail.kt`),
edited in the builder with one `detail = detail.copy(...)`.

- **Identity contract:** `CustomGaugeDetail()` must render pixel-identically to a pre-detail
  build. Every new axis is a no-op at its default, `AUTO` resolves to
  `cfg.typography.digitFamily()`/`labelFamily()`, and `null` colours follow the palette.
  Apply inks through `detail.ink(hex, fallback)` in `CustomGaugeRenderer`, never by
  replacing the fallback expression, and keep the semantic alarm colours (`RL_RED` on fuel /
  temperature / gear tiles) out of the overrides.
- `majorTickEveryRpm` drives ticks and arc/bar/vertical labels; the five fixed-ladder forms
  (`DUAL_VERTICAL`, `STAIRCASE`, `SPLIT_COLUMNS`, `DOT_MATRIX`, and their own 5-label rows)
  keep five labels by design.
- `CustomGaugeDetail` is persisted inside `customGauges`, so adding it needed
  `PREFERENCES_SCHEMA_VERSION` 4 → 5, and the atmosphere axes moved it 5 → 6: with
  `ignoreUnknownKeys = true` an older APK would otherwise decode the document happily and
  silently drop the whole detail layer. Bump the
  constant for any nested persisted model, not only for top-level fields.
- `detail.sanitized()` is the only clamp; the renderer may re-clamp defensively but must not
  introduce ranges the model does not document.

### Atmosphere contract

Eight axes (`glassSheenPercent`, `vignettePercent`, `scanlinePercent`, `grainPercent`,
`panelCornerPercent`, `panelShadowPercent`, `ledBloomPercent`, `headerGlowPercent`) form the
"glass over the panel" layer. They are global: every form draws them, so they need no
`GaugeAxis` row.

- **Defaults are exact no-ops.** Sheen/vignette/scan/grain/header glow default to 0, panel corner
  and shadow to 0, and LED bloom to 100 (`ledBloomFactor` 1.0). `drawCustomAtmosphere` returns
  before its first draw call when the four screen-space axes are 0; the tile shadow and corner
  and the LED halo multiply by their default factor. `CustomGaugeDetailTest` pins this.
- **The layer is drawn last**, after the dock and before `drawStatusRail`, so it sits on top of
  the digits the way real cover glass does. It stops at the status rail (`ctx.showStatusRail`),
  never over it, and its opacities stay low enough that text remains readable at 100 %.
- **Grain is deterministic, not random.** The dot positions come from a fixed LCG seed, so the
  pattern does not shimmer between frames and a screenshot is reproducible.
- **Kits are recipes, not state.** `CustomGaugeStyleKit.applyTo(base)` writes only atmosphere
  fields and returns `sanitized()`; no "selected kit" field is persisted. A kit never touches
  palette, tick interval, needle length or the colour engine — `CustomGaugeDetailTest` enforces
  that — so applying a kit cannot silently undo a user's identity choices.
- `GaugeDesignAdvisor` is a pure readability check (redline vs scale, empty canvas, WCAG
  contrast, needle/track collision, heavy atmosphere). It reads `CustomGaugeConfig` only and
  never draws; its notes are TR/EN, and the builder shows the matching one.

### Design library contract

`catalog/CustomGaugeDesignLibrary.kt` holds the 40 curated showcase designs that bring the
built-in CUSTOM block from 8 to 48 (6×); `CustomGaugePalettes.kt` is the single colour table that
both the studio picker (`CustomGaugeCatalog.palettePresets`) and the library read by name.

- **The library is data, not a renderer branch.** Every design is a `CustomGaugeConfig` built
  from the 12 forms, 32 widgets and the existing effect/detail axes, so adding a design cannot
  change the drawing contract. Three mood presets (`TRACK`, `TOURING`, `RETRO`) supply the
  defaults and each design overrides only the axes that make it distinct.
- **Built-ins are immutable; "KOPYALA" forks them.** The gallery opens the builder with
  `forkForEditing(newCustomForkId(...))`, which returns a `user_<millis>` id, a "… KOPYA" name
  and `isBuiltIn = false`. Saving therefore creates an editable/deletable user design and never
  mutates the catalogue; `newCustomForkId` adds `_2`, `_3` … when two copies land in the same
  millisecond.
- **48 built-ins occupy model numbers 308–355**, user designs start at
  `CUSTOM_USER_MODEL_NUMBER_BASE` (1000). Append new designs at the end of `designs`: the order
  feeds `builtInSpecs`, while a saved selection is resolved by `skinId`, not by index.
- `CustomGaugeDesignLibraryTest` is the gate: 40 new + 8 originals, unique ids/names, every form
  at least three designs, distinct visual signatures, axes inside builder ranges,
  `detail.sanitized()` a no-op, palette equality and a persisted-document round trip. The
  catalogue audit test counts 48 built-ins and 356 entries with one user design.

### Builder navigation contract

`CustomGaugeBuilder` renders **32 sections in 6 collapsible groups** (`BUILDER_GROUPS`), ordered
KİMLİK, GÖVDE, ÖLÇEK & İBRE, RENK & IŞIK, VERİ, YERLEŞİM. Every section is wrapped in
`BuilderSectionGate(group, section, expandedBuilderGroups, simpleBuilder)`, which is the only
place that decides visibility. A new section therefore has to be added to `BUILDER_GROUPS` (and
to `SIMPLE_BUILDER_SECTIONS` when it belongs in Simple mode) or it never renders. Section labels
01–32 are display numbers, not identities: the stable identity is the gate's `section` string,
and the group header, the section count and the Simple/Expert row all derive from
`BUILDER_GROUPS`. Reordering means moving a chunk inside that list — do not renumber by hand.

### Capability contract

`catalog/GaugeCapabilities.kt` is the only place that answers "does this form draw this
axis?". Thirteen axes are form-specific — seven detail axes (`TICK_COLOR`, `NEEDLE_COLOR`,
`PEAK_MARKER_COLOR`, `TICK_SCALE`, `SCALE_RADIUS`, `NEEDLE_LENGTH`, `CAP_SIZE`) and six radial
ones (`DIAL_SWEEP`, `DIAL_ROTATION`, `DIAL_DIRECTION`, `DIAL_RADIUS`, `DIAL_START_ANGLE`,
`NEEDLE_CAP`) — and each declares the families that ignore it. `CustomGaugeForm.renderFamily`
maps the 12 form values to the 8 renderer branches, so left/right and top/bottom variants
share one row.

- **The note is information, not a lock.** `axisNote(form, axis, language)` returns the
  `BUILDER_AXIS_BLIND` warning for a row the selected form does not draw; the control stays
  editable because the value survives a form switch.
- **`GaugeCapabilityMatrixTest` is the gate.** It reads `CustomGaugeRenderer.kt`, splits it
  into function/property bodies, builds the call graph and compares the reachable axes with
  the table. Reflection cannot do this: the reads sit inside `private` `CustomGaugeDetail`
  extension properties (`ink`, `engine`, `tickScaleFactor`). Wiring an axis into a form, or
  dropping one, fails the test until the table is updated — so never edit the table alone.
- Every axis must be drawn by at least one family, and an axis missing from the table is
  treated as global (drawn by all).

### Freeform layout contract

`freeformLayout` + `widgetLayouts` place every component by its **centre** percentage. Three
pieces share that contract and must not drift apart:

- **`defaultWidgetLayouts(form, widgets)` is the only grid.** Core components keep the form
  family's old positions; data cards fill a bottom band (y 66–94 %) in up to six columns, and
  the card scale comes from the column/row pitch (`fitScale`, 40–100 %), so 28 selected data
  components stay disjoint instead of piling up. A saved layout is never rescaled.
- **`nearestFreeformWidget(x, y, aspect, maxDistance)` decides what a finger grabs.** It tests
  each component's hit box from `freeformHalfExtent(widget)` first (multiplied by that
  component's own `scalePercent`), then falls back to the closest centre within `maxDistance`.
  A drag therefore moves the component under the finger, never the previously selected one, and
  empty space returns `null`. A component whose drawing size changes needs a new row in
  `freeformHalfExtent`; `CustomGaugeLayoutTest` fails when one is missing or non-positive.
- **Digits grow their hit box with `fontScalePercent`.** `customSpeed` and `customRpmText` scale
  fully and `customGear` by 35 %, so the grab box multiplies the half extents by the same
  `fontFactor` (60–150 %). Without it a 150 % speed digit could be touched at its visible edge
  and nothing moved; `digitHitBoxesFollowTheFontScale` covers all three plus one non-digit card.
- **`freeformDragStep(deltaPercent, remainder)` is how a drag becomes a whole percent.** Pointer
  events deliver fractions of a percent, so rounding each delta alone swallows slow movement.
  The builder keeps one float remainder per axis, adds it to the next event and resets both at
  drag start, end and cancel. The visible step still rounds to the nearest integer, which keeps
  fast drags feeling exactly as before.
- **`coreReadoutLayouts(form, widgets, dockTopPercent)` clamps the body-off core readouts.** With
  `showGaugeBody = false`, speed/gear/RPM/LED are drawn on the default grid; on the bar forms the
  gear box (y 64 %, half-height 10 %) used to end below the dock top (70–72.8 %). The helper
  pulls each box up by its own half-height and scale, and the renderer passes `100f` when no data
  card draws a dock. `CustomGaugeLayoutTest` checks all 12 forms at both dock tops.
- **Reset deletes, it does not copy.** The per-widget reset drops that one layout, and the
  all-reset clears `widgetLayouts` entirely, so every component falls back to the live
  `defaultWidgetLayouts`. Writing the current grid into the document instead would freeze an
  old snapshot and later grid improvements would never reach that design.
- **`drawCustomWidget` is the single drawing entry point.** The freeform layer, the body-off
  core layer (`drawCustomCoreReadouts`) and any future layout call it, so "the speed component"
  cannot look different in two places.

`showGaugeBody = false` removes the arc, ticks, needle and band **only**: without a body the core
readouts are drawn at their default grid positions. `hiddenCoreReadouts` is the list the builder
warning prints, so a disabled core component is always named there — never hardcode that list in
the UI.

### Localization contract

The studio's navigation is catalogued, not literal: `BUILDER_GROUP_*` (6 titles + 6 subtitles),
`BUILDER_SECTION_01`–`32`, `BUILDER_MODE_*`, `BUILDER_UNIT_*`, `BUILDER_HEADER_*`, the
twenty-one `BUILDER_LAYOUT_*` labels, the nine `BUILDER_BODY_*` labels, the six
`BUILDER_SCALE_*` / `BUILDER_BAND_*` scale-band labels, the four `BUILDER_NOTE_*` help notes, the
two `BUILDER_PREVIEW_*` headers, the three `BUILDER_ACTION_*` dialog actions and the
thirty-two `BUILDER_WIDGET_*` component names live in `i18n/LocalizationManager.kt` and are read
through `tr(language, key)` in `CustomGaugeBuilder`.

- **Turkish is the reference render.** Every `TR` value is the exact string the screen showed
  before the catalog existed; a new key must not change TR output. `CustomGaugeBuilderDialog`
  takes `language: AppLanguage` (default `TR`) and `ControlCenterScreen` passes its own.
- **Section help is keyed by section identity, never by its printed title.** `sectionHelpTr` /
  `sectionHelpEn` use the same `section` string as `BuilderSectionGate`; the title-keyed
  `builderHelp` map is only for control labels. A new section needs a gate, a `BUILDER_SECTION_nn`
  key and (optionally) a help line in both maps.
- **Control help follows the same split.** `builderHelp` is keyed by the Turkish label; the
  catalogued layout controls read `layoutHelp(key, language)`, which serves the Turkish copy in
  `TR` and the English `layoutHelpEn` entry in the other eight languages. A translated label
  therefore never carries a Turkish paragraph, and adding a key to `layoutHelpEn` is the only
  place to extend that copy.
- **Non-Turkish help is served from the English copy** (`sectionHelpEn`) until translated help
  exists; do not fall back to Turkish prose under a translated header.
- `LocalizationQualityTest` is the gate: all keys in all 9 languages, no silent Turkish reuse
  (shared terms such as `N`, `TC`, `LAUNCH`, `SHIFT LED` are allowlisted), no Turkish-only
  letters (`ı ğ ş İ`) in other languages, and exactly 32 section + 29 navigation keys.
  `BuilderLocalizationCoverageTest` is the second gate: every `layoutHelp` key needs both the
  English `layoutHelpEn` entry and the unchanged Turkish `builderHelp` label, and every
  catalogued `BUILDER_LAYOUT_*` / `BUILDER_BODY_*` / `BUILDER_SCALE_*` / `BUILDER_BAND_*` /
  `BUILDER_NOTE_*` / `BUILDER_PREVIEW_*` / `BUILDER_ACTION_*` / `BUILDER_WIDGET_*` key must
  actually be read by the builder.
  `.github/workflows/android-apk.yml` runs `gradle test` **before** `assembleRelease`, so a
  broken catalog blocks the release. A new catalog entry is compiled, not persisted, so it moves
  no schema version; only stored fields do.

### Admin session

`runtime/AdminSession` keeps the diagnostics-panel lock in **its own** preferences file
(`motocross_admin_v1`), deliberately outside `cluster_document`: unlocking must not move
`PREFERENCES_SCHEMA_VERSION`, appear in a backup, or travel with user data. It opens from
Control Center → Simulator by tapping the **`Simülatörü etkinleştir` label** seven times inside
six seconds (`TAP_TARGET` / `TAP_WINDOW_MS`) — the label, not the switch, because seven switch
taps would toggle the simulation seven times. `ui/AdminPanel.kt` is read-only apart from the lock
and the clipboard copy and never touches the network: the "no `INTERNET` permission" promise
depends on that.

## Settings lock

`runtime/AppLock.kt` is the only PIN store. The lock gates the **control center**, not the
cluster: speed and RPM must keep drawing while the phone sits on the mount, so `MainActivity`
shows `AppLockScreen` in place of `ControlCenterScreen`, and `onStop()` calls
`AppLock.get(context).relock()` — leaving the app re-arms it.

- **Own file, no schema bump.** `motocross_lock_v1` sits outside `cluster_document` and is
  excluded by both backup rule files. The PIN is a 16-byte `SecureRandom` salt plus PBKDF2
  (`PBKDF2WithHmacSHA256`, `AppLock.ITERATIONS` = 120 000). Salt and round count are stored,
  so raising the round count later still verifies existing PINs.
- **The numbers live in `AppLockPolicy`, not in the UI.** PIN format (4–8 digits), lockout
  steps (5 → 30 s, 10 → 5 min, 15 → 15 min) and the `mm:ss` countdown are pure functions with
  `AppLockPolicyTest`; the screen and the store read the same object, so they cannot drift.
- **Attempts during the wait never reach the hash**, which is what makes the cooldown a real
  cost rather than a delay.
- **Recovery is the device credential, never a data wipe.** "I forgot the PIN" runs
  `KeyguardManager.createConfirmDeviceCredentialIntent`; on success the lock is removed and the
  garage is kept. A device without a screen lock gets a pointer to Android's clear-data screen —
  a "reset" button in the app would make the lock decorative.
- **Say what it is.** This is a steering lock: it stops someone holding the unlocked phone from
  changing settings or wiping the garage, not an attacker with root or `pm clear`. The UI copy
  says so and the code must not imply more.
- A new secrets file belongs in `res/xml/backup_rules.xml` **and**
  `res/xml/data_extraction_rules.xml`.

## Security contract

The app advertises "no `INTERNET` permission" and it has to stay true without a reviewer
noticing. `SecurityAuditTest` is that reviewer: it parses `AndroidManifest.xml` and fails the
build when a network permission appears, when a permission outside the five declared ones
(`HIGH_SAMPLING_RATE_SENSORS`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`,
`RECORD_AUDIO`, `WAKE_LOCK`) is added, when a second exported component exists, or when
`java.net.*`, okhttp, `HttpURLConnection` or a WebView appears under `src/main/java`.

- A new permission needs its reason written into `SecurityAuditTest.allowedPermissions` in the
  same commit, which is the point: the diff shows why.
- `res/xml/backup_rules.xml` (Android 11 and older) and `res/xml/data_extraction_rules.xml`
  (Android 12+) exclude `motocross_admin_v1` and `motocross_lock_v1` from cloud backup and
  device transfer. `cluster_document` is deliberately backed up — garage, odometers, trips and
  records should survive a phone change. A new secrets file belongs in both rule files.
- The Settings → USTLABS card prints `PackageManager`'s `requestedPermissions` instead of a
  literal list, so the screen cannot drift from the manifest.

## Persistent data

`ClusterPreferences` (`app/src/main/java/com/oemcluster/pro/data/AppPreferencesRepository.kt`)
is stored as one JSON document under `cluster_document` and carries
`PREFERENCES_SCHEMA_VERSION`. **Adding, renaming or removing a persisted field means bumping
that constant in the same commit.** On startup the repository reads only `schemaVersion`
first: a stored document *newer* than the APK blocks the whole app (`PreferencesLoadStatus`
→ `UpdateRequiredScreen`, no writes at all), an older one is copied to
`cluster_document_backup_v<n>` and then migrated with defaults, an unreadable one is kept
under `cluster_document_unreadable`. That is what makes a downgrade or an in-place APK
update unable to destroy the garage, odometers or ride records — do not "simplify" it into a
plain `decode`/`encode`, and keep every write behind `write()`'s `writable` guard.

The app has no `INTERNET` permission, so update guidance is a deep link to
`https://github.com/umitsTASCI/MotoCross/releases/latest` (`runtime/AppUpdate.kt`), never a
network self-updater.

