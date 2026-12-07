<#
.SYNOPSIS
    Install APK, launch, wait for first frame, capture logcat errors, screenshot.

.DESCRIPTION
    1. Install the given APK (or skip if -ApkPath omitted and package already installed).
    2. Launch the activity.
    3. Wait for the first frame (poll dumpsys gfxinfo until frame count > 0).
    4. Capture logcat for the package (warnings/errors/fatals) from launch to now.
    5. Take a screenshot to the given path.
    6. Exit non-zero on crash (FATAL EXCEPTION in logcat, or process died).

.PARAMETER ApkPath
    Path to APK to install (required for fresh install; optional if already installed).

.PARAMETER Package
    Application package name (default: com.oemcluster.pro).

.PARAMETER Activity
    Launcher activity component (default: com.oemcluster.pro/.MainActivity).

.PARAMETER ScreenshotPath
    Output path for screenshot PNG (default: ./smoke-<timestamp>.png).

.PARAMETER WaitForFrameTimeoutSec
    Max seconds to wait for first frame (default: 30).

.PARAMETER LogcatBufferSec
    Seconds of logcat buffer to capture after launch (default: 10).

.PARAMETER Help
    Show this help and exit.

.EXAMPLE
    PowerShell -File tools\measure\smoke.ps1 -ApkPath app\build\outputs\apk\debug\app-debug.apk

.EXAMPLE
    PowerShell -File tools\measure\smoke.ps1 -ApkPath app\build\outputs\apk\release\app-release.apk -ScreenshotPath evidence\smoke-release.png

.EXAMPLE
    PowerShell -File tools\measure\smoke.ps1 -Package com.oemcluster.pro  # uses already-installed package
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory=$false)]
    [string]$ApkPath,

    [Parameter()]
    [string]$Package = "com.oemcluster.pro",

    [Parameter()]
    [string]$Activity = "com.oemcluster.pro/.MainActivity",

    [Parameter()]
    [string]$ScreenshotPath = "",

    [Parameter()]
    [int]$WaitForFrameTimeoutSec = 30,

    [Parameter()]
    [int]$LogcatBufferSec = 10,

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

# Screenshot path default
if (-not $ScreenshotPath) {
    $ts = Get-Date -Format "yyyyMMdd-HHmmss"
    $ScreenshotPath = "smoke-$ts.png"
}
$ScreenshotPath = [IO.Path]::GetFullPath($ScreenshotPath)

# 1. Optional APK install
if ($ApkPath) {
    if (-not (Test-Path $ApkPath)) { Fail "APK not found: $ApkPath" }
    Write-Host "Installing $ApkPath ..."
    $install = & $adb install -r -t $ApkPath 2>&1
    if ($LASTEXITCODE -ne 0 -or $install -notmatch 'Success') {
        Fail "APK install failed: $install"
    }
} else {
    # Verify package exists
    $pkgs = & $adb shell pm list packages $Package 2>&1
    if ($LASTEXITCODE -ne 0 -or $pkgs -notmatch "package:$Package") {
        Fail "Package $Package not installed. Provide -ApkPath or install first."
    }
}

# 2. Clear logcat for clean capture
Write-Host "Clearing logcat..."
& $adb logcat -c 2>&1 | Out-Null

# 3. Launch activity
Write-Host "Launching $Activity ..."
$launch = & $adb shell am start -n $Activity 2>&1
if ($LASTEXITCODE -ne 0 -or $launch -match 'Error|Exception') {
    Fail "am start failed: $launch"
}
Write-Host "Launch output: $launch"

$launchTime = Get-Date

# 4. Wait for first frame (poll gfxinfo)
Write-Host "Waiting for first frame (timeout: ${WaitForFrameTimeoutSec}s)..."
$frameFound = $false
for ($i = 1; $i -le $WaitForFrameTimeoutSec; $i++) {
    Start-Sleep -Seconds 1
    $gfx = & $adb shell dumpsys gfxinfo $Package 2>&1
    if ($gfx -match 'Total frames rendered:\s*(\d+)' -and [int]$matches[1] -gt 0) {
        $frameFound = $true
        Write-Host "First frame detected at ${i}s (frames: $($matches[1]))"
        break
    }
    if ($i % 5 -eq 0) { Write-Host "  ... ${i}s" }
}

if (-not $frameFound) {
    Fail "Timeout waiting for first frame after ${WaitForFrameTimeoutSec}s. gfxinfo output:`n$gfx"
}

# 5. Capture logcat for the package
Write-Host "Capturing logcat (last ${LogcatBufferSec}s)..."
Start-Sleep -Seconds 1  # let any final logs flush
$logcat = & $adb logcat -d -t 5000 $Package:W *:S 2>&1
# Also capture any FATAL from system
$logcatFatal = & $adb logcat -d -t 5000 *:F 2>&1

# 6. Screenshot
Write-Host "Taking screenshot to $ScreenshotPath ..."
$ss = & $adb exec-out screencap -p > $ScreenshotPath 2>&1
if ($LASTEXITCODE -ne 0 -or -not (Test-Path $ScreenshotPath)) {
    Fail "Screenshot failed: $ss"
}
Write-Host "Screenshot saved: $ScreenshotPath"

# 7. Analyze for crashes
$crashed = $false
$crashReason = ""

if ($logcat -match 'FATAL EXCEPTION') {
    $crashed = $true
    $crashReason = "FATAL EXCEPTION in logcat"
}
if ($logcatFatal -match "FATAL EXCEPTION|AndroidRuntime.*Error") {
    $crashed = $true
    $crashReason += "; system FATAL"
}
# Check if process died (pid gone)
$pid = & $adb shell pidof $Package 2>&1
if ($LASTEXITCODE -ne 0 -or -not ($pid -match '^\d+$')) {
    $crashed = $true
    $crashReason += "; process not running (pidof failed)"
}

# --- Summary ---
Write-Host ""
Write-Host "=== SMOKE TEST RESULT ==="
Write-Host "Package:         $Package"
Write-Host "Activity:        $Activity"
$apkDisplay = if ([string]::IsNullOrEmpty($ApkPath)) { 'already installed' } else { $ApkPath }
Write-Host "APK:             $apkDisplay"
$frameDisplay = if ($frameFound) { 'OK' } else { 'TIMEOUT' }
Write-Host "First frame:     $frameDisplay"
Write-Host "Screenshot:      $ScreenshotPath"
$logcatCount = ($logcat -split "`r?`n" | Where-Object { $_ -match '\S' } | Measure-Object).Count
Write-Host "Logcat lines:    $logcatCount"
$fatalCount = ($logcatFatal -split "`r?`n" | Where-Object { $_ -match '\S' } | Measure-Object).Count
Write-Host "Fatal lines:     $fatalCount"
$procDisplay = if ([string]::IsNullOrEmpty($pid)) { 'NO' } else { "YES ($($pid.Trim()))" }
Write-Host "Process alive:   $procDisplay"
$crashDisplay = if ([string]::IsNullOrEmpty($crashReason)) { 'NO' } else { "YES - $crashReason" }
Write-Host "Crashed:         $crashDisplay"

if ($crashed) {
    Write-Host ""
    Write-Host "--- LOGCRAT EXCERPT (warnings/errors) ---"
    $logcat -split "`r?`n" | Where-Object { $_ -match '(WARN|ERROR|FATAL|Exception)' } | Select-Object -First 50 | ForEach-Object { Write-Host $_ }
    Write-Host ""
    Write-Host "--- SYSTEM FATAL ---"
    $logcatFatal -split "`r?`n" | Select-Object -First 30 | ForEach-Object { Write-Host $_ }
    exit 1
}

Write-Host ""
Write-Host "SMOKE TEST PASSED"
exit 0