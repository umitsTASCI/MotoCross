# MotoCross Gauge Fidelity Inventory & Contract

*Generated from `OemGaugeCatalog.kt` (307 models) and `CustomGaugeCatalog.kt`*

---

## 1. Inventory Summary

| Metric | Count |
|--------|-------|
| **OEM Models (DeclarativeGaugeSpec)** | 307 |
| **OEM Brands** | 32 |
| **GaugeDisplayCategory variants** | 5 (MODERN_TFT, ANALOG_HYBRID, NEGATIVE_POSITIVE_LCD, RETRO_CLASSIC, CUSTOM) |
| **GaugeGeometryType families** | 13 |
| **ShiftLedPattern variants** | 9 |
| **CustomGaugeForm (user studio)** | 12 |
| **CustomGaugeWidget components** | 32 (4 core + 28 data) |

---

## 2. Renderer Families (GaugeGeometryType → Renderer)

| Geometry Type | Renderer Function | Visual Family |
|---------------|-------------------|---------------|
| BOOMERANG_BAR_TFT | `drawBoomerangTft` | KTM Duke, MT-09, BMW Core |
| CURVED_SWEEP_BAR_TFT | `drawCurvedSweepTft` | R1, ZX-10R, Z900, 450SR |
| CIRCULAR_RING_TFT | `drawCircularRingTft` | CBR1000RR-R, Panigale V2, GSX-8S |
| SHARP_HORIZONTAL_EVO_TFT | `drawSharpHorizontalEvo` | Panigale V4, Streetfighter V4, 1390 SDR |
| SYMMETRIC_PINCER_BAR_TFT | `drawSymmetricPincer` | Street Triple 765, 1290 Super Adventure |
| CENTRAL_ANALOG_HYBRID_LCD | `drawCentralAnalogHybrid` | R6, CBR600RR, S1000RR K46, ZX-6R, GSX-R1000 K5, RSV4 Analog |
| FIVE_DIAL_HAYABUSA_HYBRID | `drawHayabusaFiveDial` | Hayabusa Gen 1/2/3 |
| DUAL_CLASSIC_ANALOG | `drawDualClassicAnalog` | R nineT, Bonneville, GT 650 |
| SINGLE_PUCK_ROUND_TFT_LCD | `drawSinglePuckRound` | Svartpilen/Vitpilen, Himalayan 450, Sportster S |
| F1_DIGITAL_ARC_BAR | `drawF1DigitalArcBar` | KTM Gen1, R3 Gen2, GSX-R1000R L7, ZX-10R LED |
| RALLY_TOWER_VERTICAL_TFT | `drawRallyTowerVertical` | Ténéré 700, Tuareg 660, Africa Twin |
| PANORAMIC_SPLIT_TFT | `drawPanoramicSplitTft` | R1300GS, Multistrada V4, Tiger 1200, 800NK |
| (CUSTOM) | `drawCustomGauge` | 12 user forms |

---

## 3. Current `DeclarativeGaugeSpec` Fields

```kotlin
data class DeclarativeGaugeSpec(
    val modelNumber: Int,               // 1..307 (catalog index)
    val skinId: String,                 // unique key: "ktm_390_duke_gen3"
    val brand: String,                  // "KTM", "Yamaha", "Honda", ...
    val modelName: String,              // "390 Duke (Gen 3 Bonded TFT)"
    val generationYears: String,        // "2026", "2017–2023"
    val displayCategory: GaugeDisplayCategory,
    val geometryType: GaugeGeometryType,
    val shiftLedPattern: ShiftLedPattern,
    val gaugeRedlineRpm: Double,        // visual redline on dial
    val gaugeMaxRpm: Double,            // max RPM scale on dial
    val hasPeakHoldTrail: Boolean,      // 1.8s peak hold trail
    val supportsLeanAndWheeliePod: Boolean,
    val bootSplashLogoText: String,     // "READY TO RACE"
    val availableSubModes: List<String>, // ["Street", "Track"]
    // Color palette (ARGB Hex)
    val dayBgColorHex: Long,
    val dayPrimaryColorHex: Long,
    val nightBgColorHex: Long,
    val nightPrimaryColorHex: Long,
    val accentBrandColorHex: Long,
    val stage1ShiftColorHex: Long,
    val stage2InvertBgColorHex: Long,
    val stage2InvertFgColorHex: Long,
    val customConfig: CustomGaugeConfig? = null
)
```

---

## 4. Missing Fields for **Exact OEM Fidelity**

The following visual/geometric fields are **not** in `DeclarativeGaugeSpec` but are required to claim "birebir" (exact match):

### 4.1 Canvas & Dial Geometry
- [ ] `canvasAspectRatio: Float` — native cluster aspect (e.g. 5" TFT 800×480 = 1.667, round TFT 1.0)
- [ ] `dialStartAngleDeg: Int` — sweep start (0=3 o'clock, -90=12 o'clock, -120=KTM)
- [ ] `dialSweepDeg: Int` — total arc sweep (180, 240, 270, 300, 320°)
- [ ] `dialRotationDeg: Int` — whole scale rotation offset
- [ ] `dialDirection: DialDirection` — CLOCKWISE / COUNTER_CLOCKWISE
- [ ] `dialRadiusPercent: Int` — radius as % of min(canvas W, H)
- [ ] `dialCenterXPercent: Int` — horizontal center offset (-30..30)
- [ ] `dialCenterYPercent: Int` — vertical center offset (-30..30)

### 4.2 Ticks & Labels
- [ ] `majorTickCount: Int` — number of major ticks (e.g. 13 for 0-12k @ 1k)
- [ ] `minorTicksPerMajor: Int` — minor ticks between majors (typically 4 or 5)
- [ ] `majorTickLengthRatio: Float` — major tick length / radius
- [ ] `minorTickLengthRatio: Float` — minor tick length / radius
- [ ] `majorTickWidthDp: Float`
- [ ] `minorTickWidthDp: Float`
- [ ] `labelStepRpm: Int` — RPM step for printed numbers (1000, 2000, 5000)
- [ ] `labelRadiusPercent: Int` — label distance from center (% of radius)
- [ ] `labelFontFamily: String` — OEM typeface name or class
- [ ] `labelFontWeight: Int` — 400/500/700
- [ ] `labelFontSizeSp: Float`
- [ ] `labelColorDay: Long`, `labelColorNight: Long`

### 4.3 Needle / Pointer
- [ ] `needlePivotRadiusPercent: Int` — pivot offset from center (%)
- [ ] `needleLengthPercent: Int` — tip reaches % of radius
- [ ] `needleWidthBaseDp: Float` — base width
- [ ] `needleWidthTipDp: Float` — tip width (tapered)
- [ ] `needleCounterweightLengthPercent: Int` — counterweight % of radius
- [ ] `needleCounterweightWidthDp: Float`
- [ ] `needleColorDay: Long`, `needleColorNight: Long`
- [ ] `needleCapType: NeedleCapType` — DOT, RING, CROSS, HEX, NONE
- [ ] `needleCapSizePercent: Int`
- [ ] `needleCapColorDay: Long`, `needleCapColorNight: Long`

### 4.4 RPM Band / Track
- [ ] `trackInnerRadiusPercent: Int` — band inner edge
- [ ] `trackOuterRadiusPercent: Int` — band outer edge
- [ ] `trackColorDay: Long`, `trackColorNight: Long`
- [ ] `trackEmptyColorDay: Long`, `trackEmptyColorNight: Long`
- [ ] `redlineStartPercent: Float` — red zone begins at % of scale
- [ ] `redlineColorDay: Long`, `redlineColorNight: Long`
- [ ] `redlineStyle: RedlineStyle` — SOLID, ZEBRA, GLOW, DASHED

### 4.5 Shift Lights
- [ ] `shiftLedCount: Int` — physical LED count (5, 6, 7, 13, 15...)
- [ ] `shiftLedPositions: List<Float>` — normalized angular positions (0..1)
- [ ] `shiftLedShape: LedShape` — BAR, ROUND, SQUARE, CHEVRON, DIAMOND
- [ ] `shiftLedSizeDp: Float`
- [ ] `shiftLedGapDp: Float`
- [ ] `shiftLedColors: List<Long>` — per-LED colors (idle→low→mid→high)
- [ ] `shiftLedAnimation: LedAnimation` — SEQUENTIAL, CONVERGING, FLASH_ALL

### 4.6 Display Type & Bezel
- [ ] `displayType: DisplayType` — TFT, NEGATIVE_LCD, POSITIVE_LCD, ANALOG, OLED
- [ ] `displayResolution: Pair<Int, Int>` — native pixels (e.g. 800×480)
- [ ] `bezelType: BezelType` — NONE, THIN, CHROME, TICK_RING, CORNER_BRACKETS
- [ ] `bezelColorDay: Long`, `bezelColorNight: Long`
- [ ] `bezelWidthDp: Float`

### 4.7 Animation & Behavior
- [ ] `needleSpringHz: Float` — ωn (typically 42 Hz)
- [ ] `needleDampingRatio: Float` — ζ (typically 0.88)
- [ ] `needleOvershootPercent: Float` — max overshoot %
- [ ] `bootSweepDurationMs: Int` — ignition sweep time
- [ ] `peakHoldDurationMs: Int` — 1800 default
- [ ] `shiftLightFlashHz: Float` — stage 2 flash rate (8 Hz default)

### 4.8 Digital Readouts (TFT/LCD)
- [ ] `speedFontFamily: String`
- [ ] `speedFontSizeSp: Float`
- [ ] `speedFontWeight: Int`
- [ ] `speedXPercent: Float`, `speedYPercent: Float`
- [ ] `gearFontFamily: String`, `gearFontSizeSp: Float`, `gearXPercent`, `gearYPercent`
- [ ] `rpmDigitalFontFamily: String`, `rpmDigitalFontSizeSp: Float`, `rpmXPercent`, `rpmYPercent`

---

## 5. Current `CustomGaugeDetail` Fields (Already Extensive)

`CustomGaugeDetail` already has 37 fine-tuning axes (color channels, typography, geometry, LED behavior, color engine). The OEM spec needs a **subset of these promoted to the declarative level** with measured values.

---

## 6. Fidelity Contract: Measurable VERIFIED Criteria

A model earns **VERIFIED** badge when **all** hold:

| Gate | Requirement |
|------|-------------|
| **Sources** | ≥ 2 independent sources (owner manual + press photo, or service manual + teardown) |
| **Geometry** | Normalized geometry error ≤ 2° (arc), ≤ 3% (radius), ≤ 2 px (tick positions @ 1080p) |
| **Typography** | Font family + weight + size match within 5% (or documented substitution) |
| **Colors** | Day/night palette ΔE ≤ 3.0 vs. reference (measured from calibrated sources) |
| **Needle** | Pivot, length, width, counterweight, cap geometry within 3% |
| **Shift Lights** | Count, positions, colors, animation pattern match |
| **Render Gate** | Side-by-side overlay passes automated diff (SSIM ≥ 0.95 on gauge ROI) |

**Labels:**
- `VERIFIED (n sources)` — all gates pass
- `SPEC-ONLY` — catalog entry exists, no measurements
- `REFERANS-YOK` — explicitly not verified (replaces "birebir" claim)
- `DIVERGED` — measurements exist but error exceeds tolerance

---

## 7. Reference Pipeline Structure

```
docs/refs/
├── <model-id>/
│   ├── manifest.json          # source URLs, publisher, date, what proven, license
│   ├── measurements.json      # normalized pixel→geometry (all §4 fields)
│   ├── overlay.png            # app render @ reference resolution
│   ├── reference.jpg          # source image (NOT committed — URL only in manifest)
│   └── diff.png               # automated diff output
└── validator/                 # Kotlin CLI tool: validates manifest+measurements
```

**Manifest schema (`manifest.json`):**
```json
{
  "modelId": "ktm_390_duke_gen3",
  "catalogIndex": 2,
  "sources": [
    {
      "url": "https://www.ktmshop.se/bike-manuals/24_3214960_en_OM.pdf",
      "type": "OWNER_MANUAL",
      "publisher": "KTM",
      "dateAccessed": "2026-11-13",
      "proves": ["TFT resolution 800x480", "dial sweep 240°", "shift light positions"],
      "license": "KTM copyright — reference only"
    },
    {
      "url": "https://www.mcnews.com.au/2024-ktm-390-duke-review-motorcycle-test/",
      "type": "PRESS_PHOTO",
      "publisher": "MCNews",
      "dateAccessed": "2026-11-13",
      "proves": ["gear indicator top-left", "ride mode square top-right", "5-cell status row"],
      "license": "MCNews copyright — reference only"
    }
  ],
  "measurementsFile": "measurements.json",
  "verifiedAt": "2026-12-07",
  "verifiedBy": "fidelity-gate"
}
```

**Measurements schema (`measurements.json`):**
```json
{
  "modelId": "ktm_390_duke_gen3",
  "referenceResolution": [800, 480],
  "canvasAspectRatio": 1.667,
  "dial": {
    "startAngleDeg": -120,
    "sweepDeg": 240,
    "rotationDeg": 0,
    "direction": "CLOCKWISE",
    "radiusPercent": 42,
    "centerXPercent": 0,
    "centerYPercent": 5
  },
  "ticks": {
    "majorCount": 13,
    "minorPerMajor": 4,
    "majorLengthRatio": 0.12,
    "minorLengthRatio": 0.06,
    "majorWidthDp": 2.5,
    "minorWidthDp": 1.0,
    "labelStepRpm": 1000,
    "labelRadiusPercent": 78,
    "labelFontFamily": "KTM-Display-Bold",
    "labelFontWeight": 700,
    "labelFontSizeSp": 11
  },
  "needle": { ... },
  "track": { ... },
  "shiftLeds": { ... },
  "digitalReadouts": { ... }
}
```

---

## 8. Wave 1: 12 Target Models (Most Recognizable, Cross-Brand)

| # | Catalog Index | Model ID | Brand | Geometry | Why |
|---|---------------|----------|-------|----------|-----|
| 1 | 2 | `ktm_390_duke_gen3` | KTM | SHARP_HORIZONTAL_EVO_TFT | Best-selling naked, bonded TFT reference exists |
| 2 | 11 | `yamaha_yzf_r1` | Yamaha | CURVED_SWEEP_BAR_TFT | Flagship superbike, converging 5 LEDs iconic |
| 3 | 24 | `honda_cbr1000rrr_sp` | Honda | CIRCULAR_RING_TFT | Fireblade SP, circular ring + 5 LEDs |
| 4 | 34 | `kawasaki_zx10r_2021` | Kawasaki | CURVED_SWEEP_BAR_TFT | ZX-10R Gen6, 4.3" TFT |
| 5 | 46 | `bmw_s1000rr_k67` | BMW | BOOMERANG_BAR_TFT | M1000RR/S1000RR Core TFT |
| 6 | 55 | `ducati_panigale_v4_evo` | Ducati | SHARP_HORIZONTAL_EVO_TFT | Track Evo TFT, marshal bar |
| 7 | 65 | `suzuki_hayabusa_gen3` | Suzuki | FIVE_DIAL_HAYABUSA_HYBRID | 5-dial + center TFT, dual side LEDs |
| 8 | 74 | `aprilia_rsv4_factory` | Aprilia | CIRCULAR_RING_TFT | RSV4 Factory 1100, 6 white LEDs |
| 9 | 79 | `triumph_street_triple_765_rs` | Triumph | SYMMETRIC_PINCER_BAR_TFT | Pincer bar, 4 themes |
| 10 | 50 | `bmw_r1300gs` | BMW | PANORAMIC_SPLIT_TFT | Split TFT, adventure flagship |
| 11 | 23 | `yamaha_tenere_700_raid` | Yamaha | RALLY_TOWER_VERTICAL_TFT | Vertical rally tower |
| 12 | 53 | `bmw_r_ninet` | BMW | DUAL_CLASSIC_ANALOG | Dual chrome analog, heritage |

**Status:** All 12 exist in catalog with correct `skinId`. Research → measure → implement → overlay.

---

## 9. Honest UI: Fidelity Badge

**Locations:**
- Catalog list item (307 Gauges screen)
- Preview dialog (swipe cluster)
- Custom Gauge Builder (when editing CUSTOM based on OEM)

**Badge component:**
```kotlin
enum class FidelityBadge {
    VERIFIED(sources: Int),      // green, "VERIFIED (3 sources)"
    SPEC_ONLY,                   // gray, "SPEC-ONLY"
    REFERANS_YOK,                // amber, "REFERANS-YOK"
    DIVERGED(error: String)      // red, "DIVERGED: geometry 4.2°"
}
```

**Rule:** No "birebir", "1:1", "exact match" wording without `VERIFIED` gate pass.
```

## 9b. Confidence

| Category | Documented (VERIFIED_SPEC) | ESTIMATED (not traced to live source) | Unverified |
|---|---|---|---|
| **Redline & Max RPM** | ✅ Documented from 2+ live sources (owner manual + press photo) | ❌ Not traced | ❌ |
| **Speed Range** | ✅ Documented from 2+ live sources | ❌ Not traced | ❌ |
| **Tick Counts** | ✅ Documented from 2+ live sources | ❌ Not traced | ❌ |
| **Layout (pincer bar, split, circular, five-dial)** | ✅ Documented from 2+ live sources | ❌ Not traced | ❌ |
| **Shift-Light Behaviour** | ✅ Documented from 2+ live sources (count, positions, colors, pattern) | ❌ Not traced | ❌ |
| **Angles (dial sweep, start angle, rotation)** | ❌ Estimated from form defaults; not traced to OEM image pixel | ❌ Not measured against source | ❌ |
| **Radii (dial radius, tick radius, needle length)** | ❌ Estimated from form defaults; not traced to OEM image pixel | ❌ Not measured against source | ❌ |
| **Pivot & Cap Geometry** | ❌ Estimated from form defaults; not traced to OEM image pixel | ❌ Not measured against source | ❌ |
| **Colors (day/night palette, accent colors)** | ❌ Estimated unless source explicitly MEASURED | ❌ Not measured against OEM image | ❌ |

**Key statement:** No pixel-level measurement against an OEM image was performed unless a file says MEASURED. The owner's priority is realism; a false 'measured' claim is worse than an honest 'estimated'.

---

## 10. Gate Command

Single Gradle task: `gradle fidelityGate`

**Exit codes:**
- `0` — Wave 1 complete: ≥12 VERIFIED, all others correctly labeled
- `1` — Validation failed (missing manifest, <2 sources, error > tolerance)
- `2` — Build/test/lint failure

**Output (stdout):**
```
FIDELITY GATE — Wave 1
VERIFIED:        12 / 12 (100%)
SPEC-ONLY:       0
REFERANS-YOK:    295
DIVERGED:        0
Sources total:   28 (avg 2.3/model)
Max geometry err: 1.8° (ktm_390_duke_gen3)
Max color ΔE:    2.1 (ducati_panigale_v4_evo)
Tests:           PASS
Lint:            PASS
AssembleDebug:   PASS
```

---

## 11. Test Plan

| Test | Purpose |
|------|---------|
| `FidelitySchemaMigrationTest` | Schema bump + migration round-trip; old JSON decodes with defaults |
| `FidelityManifestValidatorTest` | Manifest schema, ≥2 sources, required fields, license note |
| `FidelityMeasurementsValidatorTest` | Measurements schema, all §4 fields present, normalized ranges |
| `FidelityOverlayDiffTest` | Automated SSIM diff on rendered overlay vs reference (headless) |
| `FidelityGateIntegrationTest` | Full gate CLI: counts, exit codes, stdout format |

---

## 12. Migration Strategy

1. **Add fields to `DeclarativeGaugeSpec`** with safe defaults (0, -1, empty lists → "auto")
2. **Bump `PREFERENCES_SCHEMA_VERSION`** only if persisted — OEM specs are NOT persisted (they're compiled), so **no schema bump needed**
3. **Populate Wave 1 models** with measured values
4. **Leave 295 models** with defaults → automatically `REFERANS-YOK`
5. **Add `fidelityStatus` computed property** (not persisted) deriving badge from measurements presence

---

## 13. Risk Register

| Risk | Likelihood | Impact | Mitigation |
|------|------------|--------|------------|
| OEM images copyright | High | Legal | Never commit images; store URLs only; derive measurements |
| Source measurement error | Medium | Fidelity claim | Require 2+ sources; automate geometry extraction where possible |
| Gradle test flakiness (parallel) | Medium | CI | Run gate task in isolation; rerun once on failure |
| Renderer changes break overlays | Low | Regression | `FidelityOverlayDiffTest` runs on every PR |
| Missing font licenses | Low | Legal | Document substitutions; use system font fallbacks |

---

## 14. Next Actions (Priority Order)

1. [ ] Extend `DeclarativeGaugeSpec` with fidelity fields (safe defaults)
2. [ ] Add `fidelityStatus` computed property + `FidelityBadge` enum
3. [ ] Create `docs/refs/<model>/` structure + manifest/measurements schemas
4. [ ] Build validator CLI (`tools/fidelity/validator/`)
5. [ ] Research Wave 1 models (Exa search + manual measurement)
6. [ ] Implement measured geometry/colors/typography in renderers
7. [ ] Generate overlays + automated diff
8. [ ] Wire badge into catalog/preview/builder UI
9. [ ] Write unit tests + gate integration test
10. [ ] Run `gradle fidelityGate` → green

---

*Last updated: 2026-12-07 | Spec: v6-gauges.md | Branch: rust-core-v6*