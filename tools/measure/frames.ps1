<#
.SYNOPSIS
    Measure gauge frame timing using dumpsys gfxinfo framestats.

.DESCRIPTION
    1. Reset gfxinfo for the package.
    2. Instruct the human (or automate via adb input) to drive a few seconds of motion on the gauge screen.
    3. Read framestats, parse the FRAME_TIMES column, and compute:
       - Frame-time p50 / p95 (ms)
       - Janky-frame percentage (frames > 2x refresh period, i.e. > 16.67 ms for 60 Hz, > 8.33 ms for 120 Hz)
    Prints the raw frame count and parsed count so a wrong read is obvious.

.PARAMETER Package
    Application package name (default: com.oemcluster.pro).

.PARAMETER DurationSec
    Seconds to wait while the human drives motion (default: 10).

.PARAMETER RefreshRateHz
    Assumed display refresh rate for jank threshold (default: 120).

.PARAMETER Help
    Show this help and exit.

.EXAMPLE
    PowerShell -File tools\measure\frames.ps1 -DurationSec 15

.EXAMPLE
    PowerShell -File tools\measure\frames.ps1 -Package com.oemcluster.pro -DurationSec 10 -RefreshRateHz 120

.NOTES
    The human must:
      - Have the app on the Live Cluster screen (not Control Center).
      - Perform continuous motion: swipe left/right to change gauges, or let the simulation run.
      - Do NOT open Control Center (it throttles to 10 Hz).
    The script does NOT automate input; it only times the window and reads framestats.
#>
[CmdletBinding()]
param(
    [Parameter()]
    [string]$Package = "com.oemcluster.pro",

    [Parameter()]
    [int]$DurationSec = 10,

    [Parameter()]
    [int]$RefreshRateHz = 120,

    [Parameter()]
    [switch]$Help
)

if ($Help) {
    Get-Help $MyInvocation.MyCommand.Definition -Full
    exit 0
}

function Fail($msg) {
    Write-Error "FATAL: $msg"
    exit 1
}

$adb = "adb"
if (-not (Get-Command $adb -ErrorAction SilentlyContinue)) {
    Fail "adb not found in PATH."
}

$devices = & $adb devices 2>&1
if ($LASTEXITCODE -ne 0) { Fail "adb devices failed: $devices" }
$online = $devices | Where-Object { $_ -match '^\S+\s+device$' }
if (-not $online) { Fail "No online device/emulator." }

$pkgs = & $adb shell pm list packages $Package 2>&1
if ($LASTEXITCODE -ne 0 -or $pkgs -notmatch "package:$Package") {
    Fail "Package $Package not installed."
}

$jankThresholdMs = 1000.0 / $RefreshRateHz * 2.0  # 2x refresh period = janky
Write-Host "Package: $Package"
Write-Host "Refresh rate (assumed): $RefreshRateHz Hz -> jank threshold > $([math]::Round($jankThresholdMs, 2)) ms"
Write-Host "Measurement window: $DurationSec seconds"
Write-Host ""

# 1. Reset gfxinfo
Write-Host "Resetting gfxinfo..."
$reset = & $adb shell dumpsys gfxinfo $Package reset 2>&1
if ($LASTEXITCODE -ne 0) { Fail "gfxinfo reset failed: $reset" }

# 2. Instruct human
Write-Host ""
Write-Host "============================================================"
Write-Host "  NOW: Drive motion on the Live Cluster screen for $DurationSec seconds."
Write-Host "  - Swipe left/right to change gauges, or let simulation run."
Write-Host("  - Do NOT open Control Center (throttles to 10 Hz).")
Write-Host "  - Keep the app in foreground."
Write-Host "============================================================"
Write-Host ""

# Countdown
for ($s = $DurationSec; $s -ge 1; $s--) {
    Write-Host "  $s..." -NoNewline
    Start-Sleep -Seconds 1
    Write-Host "`r     `r" -NoNewline
}
Write-Host ""

# 3. Read framestats
Write-Host "Reading framestats..."
$out = & $adb shell dumpsys gfxinfo $Package framestats 2>&1
if ($LASTEXITCODE -ne 0) { Fail "gfxinfo framestats failed: $out" }

# Parse framestats output.
# Format (API 24+): each frame line has comma-separated values.
# The FRAME_TIMES column is the 1st field after the header (nanoseconds since last frame).
# Header line starts with "Frame stats:" or similar, then column names.
# We look for lines that have many comma-separated numbers.
$lines = $out -split "`r?`n"
$frameTimesNs = @()
$inDataSection = $false

foreach ($line in $lines) {
    $line = $line.Trim()
    if ($line -match '^Frame stats:') {
        $inDataSection = $true
        continue
    }
    if (-not $inDataSection) { continue }
    if ($line -match '^[A-Z]') { continue }  # skip section headers
    if ($line -notmatch '^\d') { continue }   # data lines start with a number (frame index)

    $parts = $line -split ','
    if ($parts.Count -lt 12) { continue }  # expect at least 12 columns

    # Column 0 = frame index, Column 1 = FRAME_TIME (ns since previous frame)
    # https://developer.android.com/studio/profile/dev-options#gfxinfo
    $frameTimeNs = $parts[1].Trim()
    if ($frameTimeNs -match '^\d+$') {
        $frameTimesNs += [long]$frameTimeNs
    }
}

$frameCount = $frameTimesNs.Count
if ($frameCount -eq 0) {
    Fail "No frame times parsed. Raw output (first 30 lines):`n$($lines[0..29] -join "`n")"
}

# Convert to ms
$frameTimesMs = $frameTimesNs | ForEach-Object { $_ / 1000000.0 }

# Percentile helper
function Percentile($values, $p) {
    $sorted = $values | Sort-Object
    $n = $sorted.Count
    $idx = [math]::Ceiling($p * $n) - 1
    if ($idx -lt 0) { $idx = 0 }
    return $sorted[$idx]
}

# Janky frames: > 2x refresh period
$janky = $frameTimesMs | Where-Object { $_ -gt $jankThresholdMs }
$jankyPct = ($janky.Count / $frameCount) * 100.0

# --- Summary ---
Write-Host ""
Write-Host "=== FRAME TIMING SUMMARY ==="
Write-Host ("Frames parsed:       {0}" -f $frameCount)
Write-Host ("Frame-time p50:      {0:N2} ms" -f (Percentile $frameTimesMs 0.50))
Write-Host ("Frame-time p95:      {0:N2} ms" -f (Percentile $frameTimesMs 0.95))
Write-Host ("Jank threshold:      > {0:N2} ms (2x @ {1} Hz)" -f $jankThresholdMs, $RefreshRateHz)
Write-Host ("Janky frames:        {0} / {1} = {2:N1}%" -f $janky.Count, $frameCount, $jankyPct)
Write-Host ("Min / Max frame:     {0:N2} / {1:N2} ms" -f ($frameTimesMs | Measure-Object -Minimum -Maximum).Minimum, ($frameTimesMs | Measure-Object -Minimum -Maximum).Maximum)
Write-Host ""
Write-Host "Raw frame times (ms, first 20): $($frameTimesMs[0..([math]::Min(19, $frameCount-1))] -join ', ')"

exit 0