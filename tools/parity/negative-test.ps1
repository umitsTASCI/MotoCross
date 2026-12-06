# Negative test for the G1 parity harness.
#
# Purpose: prove the "0/600 satir fark" verdict comes from a real comparison.
# The script copies the golden to out/negative_golden.csv, breaks exactly one
# rpm cell (data row 100, t = 9.900 s, +5 rpm), runs
# `run.ps1 -Golden <copy> -SkipBuild` and asserts that:
#   1. run.ps1 exits 1 (a gated column is out of tolerance),
#   2. the first reported difference is that row, column `rpm`,
#   3. the real golden file is byte-for-byte unchanged afterwards (SHA-256).
#
# Exit 0 = every assertion held, 1 = the harness did not catch the planted bug.
# The corrupted copy stays in out/ as evidence; out/ is git-ignored.

[CmdletBinding()]
param()

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$inv = [System.Globalization.CultureInfo]::InvariantCulture

$here   = $PSScriptRoot
$root   = (Resolve-Path (Join-Path $here '..\..')).Path
$golden = Join-Path $root 'rust\motocross-core\golden\ride_400hz.csv'
$outDir = Join-Path $here 'out'
$copy   = Join-Path $outDir 'negative_golden.csv'
$runner = Join-Path $here 'run.ps1'

$targetRow = 100          # 1-based data row => file line 101 => t = 9.900 s
$targetCol = 3            # rpm
$targetName = 'rpm'
$bump = 5.0

function Fail([string]$message) {
    Write-Host "NEGATIVE TEST FAILED: $message"
    exit 1
}

if (-not (Test-Path -LiteralPath $golden)) { Fail "golden missing: $golden" }
if (-not (Test-Path -LiteralPath $runner)) { Fail "run.ps1 missing: $runner" }

New-Item -ItemType Directory -Force -Path $outDir | Out-Null

$shaBefore = (Get-FileHash -LiteralPath $golden -Algorithm SHA256).Hash
Write-Host "negative: golden        = $golden"
Write-Host "negative: golden sha256 = $shaBefore"

# --- plant the bug ----------------------------------------------------------
$lines = @(Get-Content -LiteralPath $golden)
if ($lines.Count -ne 601) { Fail "expected 601 lines in golden, got $($lines.Count)" }

$fileIndex = $targetRow   # index 0 is the header, so index 100 is data row 100
$parts = @(($lines[$fileIndex].TrimEnd("`r")) -split ',')
if ($parts.Count -ne 14) { Fail "row $targetRow has $($parts.Count) columns, expected 14" }

$expectedRpm = $parts[$targetCol]
$brokenRpm = ([double]::Parse($expectedRpm, $inv) + $bump).ToString('0.0', $inv)
$expectedTime = $parts[0]
$parts[$targetCol] = $brokenRpm
$lines[$fileIndex] = $parts -join ','
[System.IO.File]::WriteAllLines($copy, $lines)

Write-Host ("negative: planted        = row {0} (t={1}) {2}: {3} -> {4}" -f `
    $targetRow, $expectedTime, $targetName, $expectedRpm, $brokenRpm)
Write-Host "negative: corrupted copy = $copy"

# --- run the harness against the corrupted copy -----------------------------
$log = @(& powershell.exe -NoProfile -ExecutionPolicy Bypass -File $runner -Golden $copy -SkipBuild 2>&1 |
    ForEach-Object { "$_" })
$exitCode = $LASTEXITCODE
Write-Host "negative: run.ps1 exit   = $exitCode"

$firstDiff = $null
$resultLine = $null
foreach ($line in $log) {
    if ($null -eq $resultLine -and $line -match '^RESULT:') { $resultLine = $line.Trim() }
    if ($null -eq $firstDiff -and
        $line -match '^\s+row (\d+) \(t=([0-9.]+)\) col ([A-Za-z0-9_]+): expected ([^,]+), found ([^,]+),') {
        $firstDiff = [pscustomobject]@{
            Row      = [int]$Matches[1]
            Time     = $Matches[2]
            Column   = $Matches[3]
            Expected = $Matches[4]
            Found    = $Matches[5]
        }
    }
}

if ($null -ne $resultLine) { Write-Host "negative: $resultLine" }

# --- assertions -------------------------------------------------------------
if ($exitCode -ne 1) {
    Fail "run.ps1 exited $exitCode, expected 1 (a broken gate cell must fail the run)"
}
if ($null -eq $resultLine -or $resultLine -notmatch '^RESULT: 1/600') {
    Fail "run.ps1 did not report 'RESULT: 1/600 ...' (got '$resultLine')"
}
if ($null -eq $firstDiff) {
    Fail "run.ps1 printed no difference line at all"
}
if ($firstDiff.Row -ne $targetRow) {
    Fail "first difference is row $($firstDiff.Row), expected row $targetRow"
}
if ($firstDiff.Column -ne $targetName) {
    Fail "first difference is column '$($firstDiff.Column)', expected '$targetName'"
}
if ($firstDiff.Time -ne $expectedTime) {
    Fail "first difference is at t=$($firstDiff.Time), expected t=$expectedTime"
}
if ($firstDiff.Expected -ne $brokenRpm -or $firstDiff.Found -ne $expectedRpm) {
    Fail ("first difference values are '{0}' -> '{1}', expected '{2}' -> '{3}'" -f `
        $firstDiff.Expected, $firstDiff.Found, $brokenRpm, $expectedRpm)
}

$shaAfter = (Get-FileHash -LiteralPath $golden -Algorithm SHA256).Hash
Write-Host "negative: golden sha256 after = $shaAfter"
if ($shaAfter -ne $shaBefore) {
    Fail "the real golden changed during the negative test ($shaBefore -> $shaAfter)"
}
Write-Host "negative: golden unchanged    = True"
Write-Host ""
Write-Host ("NEGATIVE TEST PASSED: row {0} (t={1}) col {2} caught, exit 1, golden untouched." -f `
    $firstDiff.Row, $firstDiff.Time, $firstDiff.Column)
exit 0
