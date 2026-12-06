# G1 parity run: build the C++ replay, replay the 400 Hz ride, compare with the
# Rust golden file row by row.
#
#   powershell -ExecutionPolicy Bypass -File tools\parity\run.ps1
#   ... -SkipBuild        reuse the existing out\parity_replay.exe
#
# Exit 0 = every gated column is inside tolerance ("0/600 satir fark").
# Exit 1 = at least one gated cell differs; the first ten are printed.
# Exit 2 = setup problem (build failed, golden missing, row/header mismatch).
#
# Gated (docs/RUST_MIGRATION.md section 4, G1): rpm +/-1, gear exact,
# shift_state exact, lambda +/-1e-9. Every other column is informational: its
# maximum deviation is printed but it cannot fail the run.
#
# The golden CSV is READ ONLY. This script only reads it and prints its SHA-256
# before and after, so that claim is checkable.

[CmdletBinding()]
param(
    [string]$Golden = '',
    [switch]$SkipBuild
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$inv = [System.Globalization.CultureInfo]::InvariantCulture

$here = $PSScriptRoot
$root = (Resolve-Path (Join-Path $here '..\..')).Path
$outDir = Join-Path $here 'out'
$exe = Join-Path $outDir 'parity_replay.exe'
if ([string]::IsNullOrWhiteSpace($Golden)) {
    $Golden = Join-Path $root 'rust\motocross-core\golden\ride_400hz.csv'
}

# Decimals = precision the Rust example prints the column with. A tolerance
# smaller than half of the last printed digit is widened by that half-ulp,
# because otherwise the golden's own rounding would decide the verdict.
$columns = @(
    @{ Name = 't';           Decimals = 3; Tolerance = $null;  Role = 'info' },
    @{ Name = 'speed_ms';    Decimals = 3; Tolerance = $null;  Role = 'info' },
    @{ Name = 'accel_ms2';   Decimals = 2; Tolerance = $null;  Role = 'info' },
    @{ Name = 'rpm';         Decimals = 1; Tolerance = 1.0;    Role = 'gate' },
    @{ Name = 'gear';        Decimals = 0; Tolerance = 0.0;    Role = 'gate' },
    @{ Name = 'clutch';      Decimals = 0; Tolerance = $null;  Role = 'info' },
    @{ Name = 'shift_state'; Decimals = 0; Tolerance = 0.0;    Role = 'gate' },
    @{ Name = 'stage1_rpm';  Decimals = 0; Tolerance = $null;  Role = 'info' },
    @{ Name = 'stage2_rpm';  Decimals = 0; Tolerance = $null;  Role = 'info' },
    @{ Name = 'peak_hold';   Decimals = 1; Tolerance = $null;  Role = 'info' },
    @{ Name = 'night';       Decimals = 2; Tolerance = $null;  Role = 'info' },
    @{ Name = 'wheelie_deg'; Decimals = 2; Tolerance = $null;  Role = 'info' },
    @{ Name = 'hp';          Decimals = 2; Tolerance = $null;  Role = 'info' },
    @{ Name = 'lambda';      Decimals = 4; Tolerance = 1.0e-9; Role = 'gate' }
)

function Get-PrintResolution {
    param([int]$Decimals)
    return 0.5 * [Math]::Pow(10.0, -1.0 * $Decimals)
}

function Read-Rows {
    param([string]$Path, [string]$Label)
    if (-not (Test-Path -LiteralPath $Path)) { throw "$Label not found: $Path" }
    return @(Get-Content -LiteralPath $Path)
}

# --- 1. build ---------------------------------------------------------------
if (-not $SkipBuild) {
    & (Join-Path $here 'build.ps1')
    if ($LASTEXITCODE -ne 0) {
        Write-Host "PARITY ABORTED: build failed (exit $LASTEXITCODE)"
        exit 2
    }
}
if (-not (Test-Path -LiteralPath $exe)) {
    Write-Host "PARITY ABORTED: $exe is missing; run build.ps1"
    exit 2
}

# --- 2. replay --------------------------------------------------------------
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$goldenHashBefore = (Get-FileHash -LiteralPath $Golden -Algorithm SHA256).Hash

$cppCsv = Join-Path $outDir 'cpp_ride_400hz.csv'
& $exe | Set-Content -LiteralPath $cppCsv -Encoding ascii
if ($LASTEXITCODE -ne 0) {
    Write-Host "PARITY ABORTED: replay exited $LASTEXITCODE"
    exit 2
}

$goldenLines = Read-Rows -Path $Golden -Label 'golden'
$cppLines = Read-Rows -Path $cppCsv -Label 'C++ replay'

if ($goldenLines[0].TrimEnd("`r") -ne $cppLines[0].TrimEnd("`r")) {
    Write-Host 'PARITY ABORTED: header mismatch'
    Write-Host "  golden: $($goldenLines[0])"
    Write-Host "  c++   : $($cppLines[0])"
    exit 2
}

$goldenRows = @($goldenLines | Select-Object -Skip 1)
$cppRows = @($cppLines | Select-Object -Skip 1)
if ($goldenRows.Count -ne $cppRows.Count) {
    Write-Host "PARITY ABORTED: row count differs (golden $($goldenRows.Count), c++ $($cppRows.Count))"
    exit 2
}
if ($goldenRows.Count -ne 600) {
    Write-Host "PARITY ABORTED: expected 600 data rows, golden has $($goldenRows.Count)"
    exit 2
}

# --- 3. compare -------------------------------------------------------------
$maxDiff = @{}
foreach ($col in $columns) { $maxDiff[$col.Name] = 0.0 }
$gateRows = 0
$gateCells = 0
$infoRows = 0
$infoCells = 0
$gateExamples = New-Object System.Collections.Generic.List[string]
$infoExamples = New-Object System.Collections.Generic.List[string]

for ($r = 0; $r -lt $goldenRows.Count; $r++) {
    $g = @( ($goldenRows[$r].TrimEnd("`r")) -split ',' )
    $c = @( ($cppRows[$r].TrimEnd("`r")) -split ',' )
    if ($g.Count -ne $columns.Count -or $c.Count -ne $columns.Count) {
        Write-Host "PARITY ABORTED: row $($r + 1) has $($g.Count)/$($c.Count) columns; expected $($columns.Count)"
        exit 2
    }

    $rowGate = $false
    $rowInfo = $false
    for ($i = 0; $i -lt $columns.Count; $i++) {
        $col = $columns[$i]
        $gv = 0.0
        $cv = 0.0
        if (-not [double]::TryParse($g[$i], [System.Globalization.NumberStyles]::Float, $inv, [ref]$gv)) {
            Write-Host "PARITY ABORTED: golden row $($r + 1) column $($col.Name) is not numeric: '$($g[$i])'"
            exit 2
        }
        if (-not [double]::TryParse($c[$i], [System.Globalization.NumberStyles]::Float, $inv, [ref]$cv)) {
            Write-Host "PARITY ABORTED: replay row $($r + 1) column $($col.Name) is not numeric: '$($c[$i])'"
            exit 2
        }

        $diff = [Math]::Abs($gv - $cv)
        if ($diff -gt $maxDiff[$col.Name]) { $maxDiff[$col.Name] = $diff }
        $resolution = Get-PrintResolution $col.Decimals

        if ($col.Role -eq 'gate') {
            $limit = $col.Tolerance + $resolution
            if ($diff -gt $limit) {
                $rowGate = $true
                $gateCells++
                if ($gateExamples.Count -lt 10) {
                    $gateExamples.Add(('row {0} (t={1}) col {2}: expected {3}, found {4}, |diff|={5}' -f `
                        ($r + 1), $g[0], $col.Name, $g[$i], $c[$i], $diff.ToString('G6', $inv)))
                }
            }
        } elseif ($diff -gt $resolution) {
            # Printed digits already differ, so it is a real informational
            # deviation and not the golden's rounding noise.
            $rowInfo = $true
            $infoCells++
            if ($infoExamples.Count -lt 10) {
                $infoExamples.Add(('row {0} (t={1}) col {2}: expected {3}, found {4}, |diff|={5}' -f `
                    ($r + 1), $g[0], $col.Name, $g[$i], $c[$i], $diff.ToString('G6', $inv)))
            }
        }
    }
    if ($rowGate) { $gateRows++ }
    if ($rowInfo) { $infoRows++ }
}

# --- 4. report --------------------------------------------------------------
$rowCount = $goldenRows.Count
Write-Host ''
Write-Host "golden : $Golden"
Write-Host "sha256 : $goldenHashBefore"
Write-Host "replay : $cppCsv"
Write-Host "rows   : $rowCount (24 000 steps at 400 Hz, one row every 40 steps)"
Write-Host ''
Write-Host ('{0,-13} {1,-6} {2,12} {3,-32} {4}' -f 'column', 'role', 'max |diff|', 'limit', 'verdict')
Write-Host ('{0,-13} {1,-6} {2,12} {3,-32} {4}' -f '-------------', '------', '------------', '--------------------------------', '-------')
foreach ($col in $columns) {
    $max = [double]$maxDiff[$col.Name]
    if ($col.Role -eq 'gate') {
        $resolution = Get-PrintResolution $col.Decimals
        $limit = $col.Tolerance + $resolution
        $verdict = if ($max -le $limit) { 'PASS' } else { 'FAIL' }
        if ($col.Tolerance -eq 0.0) {
            $limitText = 'exact (+{0} print res.)' -f $resolution.ToString('G3', $inv)
        } else {
            $limitText = '<= {0} (+{1} print res.)' -f $col.Tolerance.ToString('G3', $inv), $resolution.ToString('G3', $inv)
        }
    } else {
        $verdict = if ($max -eq 0.0) { 'PASS' } else { 'INFO' }
        $limitText = 'not gated'
    }
    Write-Host ('{0,-13} {1,-6} {2,12} {3,-32} {4}' -f `
        $col.Name, $col.Role, $max.ToString('G6', $inv), $limitText, $verdict)
}

Write-Host ''
if ($infoRows -gt 0) {
    Write-Host ('INFO  : {0}/{1} rows differ in informational columns ({2} cells; not gated).' -f $infoRows, $rowCount, $infoCells)
    foreach ($example in $infoExamples) { Write-Host "        $example" }
    Write-Host ''
}

$afterHash = (Get-FileHash -LiteralPath $Golden -Algorithm SHA256).Hash
if ($afterHash -ne $goldenHashBefore) {
    Write-Host "PARITY FAILED: the golden file changed during the run ($goldenHashBefore -> $afterHash)"
    exit 2
}

if ($gateRows -eq 0) {
    Write-Host ('RESULT: 0/{0} satir fark -- rpm, gear, shift_state and lambda are inside tolerance.' -f $rowCount)
    Write-Host "golden sha256 unchanged: $afterHash"
    exit 0
}

Write-Host ('RESULT: {0}/{1} satir fark, {2} gated cells. First {3}:' -f $gateRows, $rowCount, $gateCells, $gateExamples.Count)
foreach ($example in $gateExamples) { Write-Host "  $example" }
Write-Host ''
Write-Host 'Root-cause hints: an rpm-only drift is the spring-damper needle, a gear or'
Write-Host 'shift_state cluster is the sequential box or the shift-light threshold, and a'
Write-Host 'lambda-only drift is the tire slip model in stepPhysics120Hz.'
Write-Host "golden sha256 unchanged: $afterHash"
exit 1
