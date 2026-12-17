#requires -Version 5.1
<#
.SYNOPSIS
    Build-time export of the v6 OEM + studio catalog for MotoCross v7 T02.

.DESCRIPTION
    Creates a detached worktree of the studio branch, copies the v6.0.1 OEM
    source over it, adds the serialization annotations needed by the JVM
    exporter, runs ExportCatalogTest, then validates the result with the Rust
    catalog_check binary.

    This script is not part of the APK and must not run in normal CI.
#>
[CmdletBinding()]
param(
    [string]$SourceRepo = $env:MOTOCROSS_V6_REPO,
    [string]$Worktree = (Join-Path ([IO.Path]::GetTempPath()) "mc-v6-catalog-export"),
    [string]$OutDir,
    [string]$OemRef = "v6.0.1",
    [string]$CustomRef = "umitsTASCI/v6-studio-expand",
    [string]$JavaHome = "",
    [switch]$KeepWorktree
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
if ([string]::IsNullOrWhiteSpace($OutDir)) {
    $OutDir = Join-Path $repoRoot "data\catalog"
}
if ([string]::IsNullOrWhiteSpace($SourceRepo)) {
    throw "SourceRepo is required; pass -SourceRepo <v6 checkout> or set MOTOCROSS_V6_REPO."
}
if (-not (Test-Path $SourceRepo)) {
    throw "SourceRepo not found: $SourceRepo"
}
$SourceRepo = (Resolve-Path $SourceRepo).Path
$OutDir = [IO.Path]::GetFullPath($OutDir)

$oemRel = "app/src/main/java/com/oemcluster/pro/catalog/OemGaugeCatalog.kt"
$customCatalogRel = "app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeCatalog.kt"
$customDetailRel = "app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeDetail.kt"
$customOverrideRel = "app/src/main/java/com/oemcluster/pro/catalog/CustomGaugeWidgetOverride.kt"

function Assert-ExitCode([string]$Step) {
    if ($LASTEXITCODE -ne 0) {
        throw "$Step failed with exit code $LASTEXITCODE"
    }
}

function Add-SerializableAnnotations([string]$Path) {
    $text = [IO.File]::ReadAllText($Path, [Text.Encoding]::UTF8)
    $names = @(
        "GaugeDisplayCategory",
        "GaugeGeometryType",
        "ShiftLedPattern",
        "FidelitySourceType",
        "FidelityStatus",
        "DialDirection",
        "NeedleCapType",
        "RedlineStyle",
        "LedShape",
        "LedAnimation",
        "DisplayType",
        "BezelType",
        "FidelityMeasurements",
        "FidelitySource",
        "DeclarativeGaugeSpec"
    )
    foreach ($name in $names) {
        $pattern = '(?m)^((?:enum|data) class ' + [regex]::Escape($name) + '\b)'
        $replacement = '@Serializable' + "`n" + '$1'
        $text = [regex]::Replace($text, $pattern, $replacement)
    }
    $text = $text -replace '(?m)^(package [^\r\n]+)', ('$1' + "`n`nimport kotlinx.serialization.Serializable")
    [IO.File]::WriteAllText($Path, $text, (New-Object System.Text.UTF8Encoding($false)))
}

if (Test-Path $Worktree) {
    git -C $SourceRepo worktree remove --force $Worktree 2>$null
    if (Test-Path $Worktree) {
        Remove-Item -Recurse -Force $Worktree
    }
}
git -C $SourceRepo worktree prune
git -C $SourceRepo worktree add --detach $Worktree $CustomRef
Assert-ExitCode "git worktree add"

$oemPath = Join-Path $Worktree $oemRel
$redirect = "git -C `"$SourceRepo`" show `"$OemRef`:$oemRel`" > `"$oemPath`""
cmd /c $redirect
Assert-ExitCode "copy $OemRef OEM source"
if (-not (Test-Path $oemPath) -or (Get-Item $oemPath).Length -eq 0) {
    throw "OEM source copy is empty: $oemPath"
}
Add-SerializableAnnotations $oemPath

foreach ($testRoot in @("app\src\test", "app\src\testDebug")) {
    $testPath = Join-Path $Worktree $testRoot
    if (Test-Path $testPath) {
        Remove-Item -Recurse -Force $testPath
    }
}
$testDir = Join-Path $Worktree "app\src\test\java\com\oemcluster\pro"
New-Item -ItemType Directory -Force -Path $testDir | Out-Null
Copy-Item (Join-Path $PSScriptRoot "ExportCatalogTest.kt") (Join-Path $testDir "V7CatalogExportTest.kt") -Force

$androidSdk = $env:ANDROID_HOME
if ([string]::IsNullOrWhiteSpace($androidSdk)) { $androidSdk = $env:ANDROID_SDK_ROOT }
if ([string]::IsNullOrWhiteSpace($androidSdk)) {
    throw "Android SDK not found; set ANDROID_HOME or ANDROID_SDK_ROOT."
}
$androidSdk = (Resolve-Path $androidSdk).Path

if ([string]::IsNullOrWhiteSpace($JavaHome)) {
    if (Test-Path "C:\Program Files\Java\jdk-17\bin\java.exe") {
        $JavaHome = "C:\Program Files\Java\jdk-17"
    }
    elseif (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME)) {
        $JavaHome = $env:JAVA_HOME
    }
    else {
        throw "JDK 17 not found; pass -JavaHome <jdk17>"
    }
}
$JavaHome = (Resolve-Path $JavaHome).Path

$escapedSdk = $androidSdk.Replace('\', '\\')
[IO.File]::WriteAllText(
    (Join-Path $Worktree "local.properties"),
    "sdk.dir=$escapedSdk`n",
    (New-Object System.Text.UTF8Encoding($false))
)

$env:JAVA_HOME = $JavaHome
$env:ANDROID_HOME = $androidSdk
$env:V7_CATALOG_OUT = $OutDir
$env:V7_OEM_REF = $OemRef
$env:V7_CUSTOM_REF = $CustomRef
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

Push-Location $Worktree
try {
    & .\gradlew.bat :app:testDebugUnitTest `
        --tests "com.oemcluster.pro.V7CatalogExportTest" `
        --no-daemon --console=plain
    Assert-ExitCode "Gradle catalog export"
}
finally {
    Pop-Location
}

$catalogPath = Join-Path $OutDir "v7-catalog.json"
$manifestPath = Join-Path $OutDir "manifest.json"
if (-not (Test-Path $catalogPath) -or -not (Test-Path $manifestPath)) {
    throw "Exporter did not write both $catalogPath and $manifestPath"
}

$catalog = Get-Content $catalogPath -Raw -Encoding UTF8 | ConvertFrom-Json
$manifest = Get-Content $manifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
$entries = @($catalog.entries)
$oemCount = @($entries | Where-Object { $_.kind -eq "oem" }).Count
$customCount = @($entries | Where-Object { $_.kind -eq "custom" }).Count
$uniqueIds = @($entries | ForEach-Object { $_.id } | Sort-Object -Unique).Count
if ($entries.Count -ne 403 -or $oemCount -ne 307 -or $customCount -ne 96 -or $uniqueIds -ne 403) {
    throw "Unexpected catalog counts: total=$($entries.Count) oem=$oemCount custom=$customCount unique=$uniqueIds"
}
if ($manifest.counts.oem -ne 307 -or $manifest.counts.custom -ne 96 -or $manifest.counts.total -ne 403) {
    throw "Unexpected manifest counts"
}
$catalogSha = (Get-FileHash $catalogPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($manifest.catalogSha256 -ne $catalogSha) {
    throw "Manifest catalogSha256 does not match the generated catalog"
}

Push-Location (Join-Path $repoRoot "rust")
try {
    & cargo run -p motocross-gauges --bin catalog_check -- --manifest $manifestPath
    Assert-ExitCode "catalog_check"
}
finally {
    Pop-Location
}

Write-Host "T02_CATALOG_EXPORT_OK total=403 oem=307 custom=96 unique=403"
Write-Host "catalogSha256=$catalogSha"
Write-Host "oemCommit=$($manifest.source.oem.commit)"
Write-Host "customCommit=$($manifest.source.custom.commit)"

if (-not $KeepWorktree) {
    git -C $SourceRepo worktree remove --force $Worktree 2>$null
    if (Test-Path $Worktree) {
        Remove-Item -Recurse -Force $Worktree
    }
}
