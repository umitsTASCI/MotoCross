<#
.SYNOPSIS
    Measure cold-start latency (TotalTime / WaitTime) over N runs.

.DESCRIPTION
    For each run:
      1. Force-stop the package.
      2. Drop caches (best-effort, requires root on some devices; ignored if not available).
      3. Launch the activity with `am start -W` and parse TotalTime and WaitTime.
    Prints every sample, then p50 and p95 for both metrics.
    Fails loudly if adb is missing, package not installed, or any launch reports an error.

.PARAMETER Package
    Application package name (default: com.oemcluster.pro).

.PARAMETER Activity
    Launcher activity component (default: com.oemcluster.pro/.MainActivity).

.PARAMETER Runs
    Number of runs (default: 10).

.PARAMETER ApkPath
    Optional APK to install before measuring. If provided, installs with -r -t.

.PARAMETER Help
    Show this help and exit.

.EXAMPLE
    PowerShell -File tools\measure\coldstart.ps1 -Runs 10

.EXAMPLE
    PowerShell -File tools\measure\coldstart.ps1 -Package com.oemcluster.pro -Activity "com.oemcluster.pro/.MainActivity" -Runs 20

.EXAMPLE
    PowerShell -File tools\measure\coldstart.ps1 -ApkPath app\build\outputs\apk\debug\app-debug.apk -Runs 10
#>
[CmdletBinding()]
param(
    [Parameter()]
    [string]$Package = "com.oemcluster.pro",

    [Parameter()]
    [string]$Activity = "com.oemcluster.pro/.MainActivity",

    [Parameter()]
    [int]$Runs = 10,

    [Parameter()]
    [string]$ApkPath,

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

# --- Pre-flight checks ---
$adb = "adb"
if (-not (Get-Command $adb -ErrorAction SilentlyContinue)) {
    Fail "adb not found in PATH. Install Android SDK platform-tools and add to PATH."
}

# Verify adb server and device
$devices = & $adb devices 2>&1
if ($LASTEXITCODE -ne 0) { Fail "adb devices failed: $devices" }
$online = $devices | Where-Object { $_ -match '^\S+\s+device$' }
if (-not $online) { Fail "No online device/emulator. Start an AVD or connect a device." }

# Optional APK install
if ($ApkPath) {
    if (-not (Test-Path $ApkPath)) { Fail "APK not found: $ApkPath" }
    Write-Host "Installing $ApkPath ..."
    $install = & $adb install -r -t $ApkPath 2>&1
    if ($LASTEXITCODE -ne 0 -or $install -notmatch 'Success') {
        Fail "APK install failed: $install"
    }
}

# Verify package is installed
$pkgs = & $adb shell pm list packages $Package 2>&1
if ($LASTEXITCODE -ne 0 -or $pkgs -notmatch "package:$Package") {
    Fail "Package $Package not installed. Install the APK first or pass -ApkPath."
}

Write-Host "Package: $Package"
Write-Host "Activity: $Activity"
Write-Host "Runs: $Runs"
Write-Host ""

$totalTimes = @()
$waitTimes  = @()
$timeouts   = 0

for ($i = 1; $i -le $Runs; $i++) {
    Write-Host "=== Run $i / $Runs ==="

    # 1. Force-stop
    & $adb shell am force-stop $Package 2>&1 | Out-Null

    # 2. Drop caches (best-effort; requires root on Android 8+, silently ignored otherwise)
    & $adb shell "sync && echo 3 > /proc/sys/vm/drop_caches" 2>&1 | Out-Null

    # 3. Cold start with -W (wait for launch to complete)
    $out = & $adb shell am start -W -n $Activity 2>&1
    if ($LASTEXITCODE -ne 0) {
        Fail "am start failed (run $i): $out"
    }

    # Parse TotalTime and WaitTime. `am start -W` prints "Status: timeout"
    # and no TotalTime when the first frame takes longer than its own 5 s
    # budget; that is a measurement, not a crash, so record it honestly.
    $total = if ($out -match 'TotalTime:\s*(\d+)') { [int]$matches[1] } else { $null }
    $wait = if ($out -match 'WaitTime:\s*(\d+)') { [int]$matches[1] } else { $null }
    $status = if ($out -match 'Status:\s*(\w+)') { $matches[1] } else { 'unknown' }

    if ($null -eq $wait) {
        Fail "Could not parse WaitTime (run $i). Raw output:`n$out"
    }

    if ($null -ne $total) { $totalTimes += $total }
    $waitTimes += $wait
    if ($status -eq 'timeout') { $timeouts++ }

    Write-Host "  Status:    $status"
    Write-Host "  TotalTime: $(if ($null -ne $total) { "$total ms" } else { 'not reported' })"
    Write-Host "  WaitTime:  $wait ms"
}

# --- Percentile helper ---
function Percentile($values, $p) {
    if (-not $values) { return $null }
    $sorted = $values | Sort-Object
    $n = $sorted.Count
    $idx = [math]::Ceiling($p * $n) - 1
    if ($idx -lt 0) { $idx = 0 }
    return $sorted[$idx]
}

# --- Summary ---
Write-Host ""
Write-Host "=== SUMMARY (ms) ==="
Write-Host ("Samples: {0}  (timeouts: {1})" -f $Runs, $timeouts)
Write-Host ("TotalTime  p50: {0}  p95: {1}  (n={2})" -f (Percentile $totalTimes 0.50), (Percentile $totalTimes 0.95), $totalTimes.Count)
Write-Host ("WaitTime   p50: {0}  p95: {1}" -f (Percentile $waitTimes  0.50), (Percentile $waitTimes  0.95))
Write-Host ""
Write-Host "Raw TotalTime:  $($totalTimes -join ', ')"
Write-Host "Raw WaitTime:   $($waitTimes  -join ', ')"

# Exit code 0 on success
exit 0