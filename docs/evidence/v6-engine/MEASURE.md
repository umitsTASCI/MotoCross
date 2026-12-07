# v6.0 Measurement Harness — How-To for Integration Lane

**Package**: `com.oemcluster.pro`
**Launcher Activity**: `com.oemcluster.pro/.MainActivity`
**Manifest Source**: `app/src/main/AndroidManifest.xml` (lines 31–41)

---

## 1. Cold-Start Latency — `tools/measure/coldstart.ps1`

### What it measures
- **TotalTime**: Time from `am start` to first frame drawn (ms).
- **WaitTime**: Time from `am start` to first frame *ready* (includes window focus).
- Reports **p50** and **p95** over N runs (default 10).

### Command
```powershell
# Debug APK
PowerShell -File tools\measure\coldstart.ps1 -ApkPath app\build\outputs\apk\debug\app-debug.apk -Runs 10

# Release APK (requires signing env)
PowerShell -File tools\measure\coldstart.ps1 -ApkPath app\build\outputs\apk\release\app-release.apk -Runs 10

# Already-installed package (no install)
PowerShell -File tools\measure\coldstart.ps1 -Runs 10
```

### Output → Paste into `perf.md`
| Metric | Target | Measured |
|--------|--------|----------|
| `coldstart_total_p50_ms` | — | `<p50 from script>` |
| `coldstart_total_p95_ms` | — | `<p95 from script>` |
| `coldstart_wait_p50_ms`  | — | `<p50 from script>` |
| `coldstart_wait_p95_ms`  | — | `<p95 from script>` |

### Failure modes (script exits non-zero)
- `adb` not in PATH.
- No online device/emulator.
- Package not installed and `-ApkPath` not given.
- APK install fails.
- `am start -W` returns error or non-zero exit.
- Cannot parse TotalTime/WaitTime from output.

---

## 2. Gauge Frame Timing — `tools/measure/frames.ps1`

### What it measures
- **Frame-time p50 / p95** (ms) from `dumpsys gfxinfo framestats` FRAME_TIMES column.
- **Janky-frame %**: frames exceeding **2× refresh period** (default 120 Hz → > 16.67 ms).
- Prints raw parsed frame count for sanity.

### Required human actions during measurement window
1. App must be on **Live Cluster** screen (not Control Center).
2. Perform continuous motion for the duration (default 10 s):
   - Swipe left/right to change gauges, **or**
   - Let the built-in simulation run (Control Center → Simulator → Enable).
3. **Do not** open Control Center (throttles to 10 Hz).
4. Keep app in foreground.

### Command
```powershell
# 10 seconds, 120 Hz assumed
PowerShell -File tools\measure\frames.ps1 -DurationSec 10 -RefreshRateHz 120

# 15 seconds, 60 Hz device
PowerShell -File tools\measure\frames.ps1 -DurationSec 15 -RefreshRateHz 60
```

### Output → Paste into `perf.md`
| Metric | Target | Measured |
|--------|--------|----------|
| `frame_p50_ms`       | < 8.33 ms (120 Hz) | `<p50 from script>` |
| `frame_p95_ms`       | < 8.33 ms (120 Hz) | `<p95 from script>` |
| `janky_pct`          | < 1% | `<janky_pct from script>` |
| `frames_parsed`      | — | `<frame count from script>` |

### Failure modes
- `adb` missing / no device.
- Package not installed.
- `gfxinfo reset` or `framestats` fails.
- Zero frames parsed (wrong screen, Control Center open, or parsing bug — raw output printed).

---

## 3. Smoke Test — `tools/measure/smoke.ps1`

### What it does
1. Installs APK (or uses already-installed package).
2. Launches activity.
3. Waits for **first frame** (polls `dumpsys gfxinfo`).
4. Captures logcat (warnings/errors/fatals) for the package.
5. Takes screenshot to given path.
6. **Exits non-zero** on crash:
   - `FATAL EXCEPTION` in package logcat.
   - System `AndroidRuntime` FATAL.
   - Process dies (`pidof` returns nothing).

### Command
```powershell
# Debug APK
PowerShell -File tools\measure\smoke.ps1 -ApkPath app\build\outputs\apk\debug\app-debug.apk -ScreenshotPath evidence\smoke-debug.png

# Release APK
PowerShell -File tools\measure\smoke.ps1 -ApkPath app\build\outputs\apk\release\app-release.apk -ScreenshotPath evidence\smoke-release.png

# Already installed (no APK)
PowerShell -File tools\measure\smoke.ps1 -ScreenshotPath evidence\smoke-existing.png
```

### Output → Evidence
- Screenshot saved to `-ScreenshotPath` (default `smoke-<timestamp>.png`).
- Logcat excerpt printed on failure.
- Exit code **0 = passed**, **1 = crashed/failed**.

---

## Dry-Run / Help Check (prove scripts parse)

Run each with `-Help` — should exit 0 and print usage:

```powershell
PowerShell -File tools\measure\coldstart.ps1 -Help
# Exit code: 0

PowerShell -File tools\measure\frames.ps1 -Help
# Exit code: 0

PowerShell -File tools\measure\smoke.ps1 -Help
# Exit code: 0
```

---

## Commit SHA

All four files committed in:
```
git log --oneline -1
# <SHA> docs(v6.0): add measurement harness scripts and MEASURE.md
```

Files:
- `tools/measure/coldstart.ps1`
- `tools/measure/frames.ps1`
- `tools/measure/smoke.ps1`
- `docs/evidence/v6-engine/MEASURE.md`