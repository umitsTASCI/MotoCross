<#
.SYNOPSIS
    Builds motocross-ffi for the three Android ABIs with the pinned NDK and
    proves the Rust static library links with that NDK's clang.

.DESCRIPTION
    v5.11.0 W1 spike (`docs/SHADOW_MODE.md` §7 A8 / §8 risk 1). This script
    deliberately does not touch Gradle or CMake: it answers one question with
    evidence -- can the Rust C ABI become a `.so` for arm64-v8a, armeabi-v7a
    and x86_64, and does NDK 27.0.12077973 actually link it?

    What it does, per ABI:
      1. `cargo ndk -t <abi> -p 26 -o <out> build --release -p motocross-ffi`
         produces `target/<triple>/release/libmotocross_ffi.a` and copies
         `libmotocross_ffi.so` to `<out>/<abi>/`.
      2. Compiles a throw-away C++ translation unit that includes the frozen
         `motocross.h` with the NDK clang from the pinned NDK, which executes
         every `static_assert` in the header for that ABI.
      3. Links a throw-away C program against the staticlib with the same
         clang, calling `mc_engine_create`, `mc_engine_cluster_step` and
         `mc_engine_destroy`. A successful link is the proof that the Rust
         archive and the NDK runtime agree.
      4. Reads the ELF machine and the exported `mc_engine_*` symbols with the
         NDK's `llvm-readelf` / `llvm-nm`.

    The outputs live under `rust/target/` (git-ignored). A JSON summary is
    written next to them for the W2 hand-off; nothing outside `rust/target/`
    and this script is written.

.PARAMETER Abi
    ABIs to build. Default: arm64-v8a, armeabi-v7a, x86_64.

.PARAMETER NdkVersion
    NDK revision the build must use. Default 27.0.12077973 (app/build.gradle.kts
    pins the same value).

.PARAMETER ApiLevel
    Android API level passed to cargo-ndk and clang. Default 26 (the app's
    minSdk).

.PARAMETER SkipLinkProbe
    Build the .so files only; skip the header compile, link probe and ELF read.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/build-rust-android.ps1

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/build-rust-android.ps1 `
        -Abi arm64-v8a -SkipLinkProbe
#>
[CmdletBinding()]
param(
    [ValidateSet('arm64-v8a', 'armeabi-v7a', 'x86_64')]
    [string[]]$Abi = @('arm64-v8a', 'armeabi-v7a', 'x86_64'),
    [string]$NdkVersion = '27.0.12077973',
    [string]$ApiLevel = '26',
    [string]$OutputDir = '',
    [switch]$SkipLinkProbe
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$rustRoot = Join-Path $repoRoot 'rust'
$ffiRoot = Join-Path $rustRoot 'motocross-ffi'
$includeDir = Join-Path $ffiRoot 'include'
$headerFile = Join-Path $includeDir 'motocross.h'

if (-not (Test-Path $headerFile)) {
    throw "frozen header not found: $headerFile"
}
if (-not (Test-Path (Join-Path $rustRoot 'Cargo.toml'))) {
    throw "rust workspace not found: $rustRoot"
}
if (-not $OutputDir) {
    $OutputDir = Join-Path $rustRoot 'target\android-jniLibs'
}

$targets = [ordered]@{
    'arm64-v8a'   = 'aarch64-linux-android'
    'armeabi-v7a' = 'armv7-linux-androideabi'
    'x86_64'      = 'x86_64-linux-android'
}

function Resolve-PinnedNdk {
    param([string]$Version)

    $candidates = [System.Collections.Generic.List[string]]::new()
    foreach ($variable in @('ANDROID_NDK_HOME', 'ANDROID_NDK_ROOT')) {
        $value = [Environment]::GetEnvironmentVariable($variable)
        if ($value) { $candidates.Add($value) }
    }
    $sdkRoots = @(
        [Environment]::GetEnvironmentVariable('ANDROID_HOME'),
        [Environment]::GetEnvironmentVariable('ANDROID_SDK_ROOT'),
        (Join-Path $env:USERPROFILE 'AppData\Local\Android\Sdk')
    ) | Where-Object { $_ }

    foreach ($sdk in $sdkRoots) {
        $candidates.Add((Join-Path $sdk "ndk\$Version"))
    }

    $seen = @{}
    foreach ($candidate in $candidates) {
        if (-not $candidate -or $seen.ContainsKey($candidate)) { continue }
        $seen[$candidate] = $true
        $properties = Join-Path $candidate 'source.properties'
        if (-not (Test-Path $properties)) { continue }
        $revision = Select-String -Path $properties -Pattern '^\s*Pkg\.Revision\s*=\s*(.+)$' |
            Select-Object -First 1
        if (-not $revision) { continue }
        $found = $revision.Matches[0].Groups[1].Value.Trim()
        if ($found -eq $Version) { return $candidate }
    }

    throw @"
NDK $Version was not found.
Searched: $($candidates -join '; ')
Install it with sdkmanager "ndk;$Version", or point ANDROID_NDK_HOME at the
matching folder. The app pins ndkVersion = "$Version" in app/build.gradle.kts,
so building against another revision would not prove anything.
"@
}

function Resolve-ToolchainBin {
    param([string]$Ndk)

    $prebuilt = @('windows-x86_64', 'darwin-x86_64', 'linux-x86_64') |
        ForEach-Object { Join-Path $Ndk "toolchains\llvm\prebuilt\$_" } |
        Where-Object { Test-Path (Join-Path $_ 'bin') } |
        Select-Object -First 1
    if (-not $prebuilt) {
        throw "no llvm toolchain under $Ndk\toolchains\llvm\prebuilt"
    }
    return (Join-Path $prebuilt 'bin')
}

function Invoke-Native {
    param(
        [Parameter(Mandatory)][string]$FilePath,
        [Parameter(ValueFromRemainingArguments = $true)][string[]]$Arguments
    )

    & $FilePath @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "command failed with exit code ${LASTEXITCODE}: $FilePath $($Arguments -join ' ')"
    }
}

$ndk = Resolve-PinnedNdk -Version $NdkVersion
$toolchainBin = Resolve-ToolchainBin -Ndk $ndk
$clang = Join-Path $toolchainBin 'clang.exe'
$clangxx = Join-Path $toolchainBin 'clang++.exe'
$readelf = Join-Path $toolchainBin 'llvm-readelf.exe'
$nm = Join-Path $toolchainBin 'llvm-nm.exe'
foreach ($tool in @($clang, $clangxx, $readelf, $nm)) {
    if (-not (Test-Path $tool)) { throw "NDK tool missing: $tool" }
}

$cargoNdkVersion = (& cargo ndk --version 2>&1 | Out-String).Trim()
if ($LASTEXITCODE -ne 0) {
    throw "cargo-ndk is not available; install it with: cargo install cargo-ndk --locked"
}

$env:ANDROID_NDK_HOME = $ndk

Write-Host "NDK       : $ndk"
Write-Host "cargo ndk : $cargoNdkVersion"
Write-Host "clang     : $((& $clang --version 2>&1 | Select-Object -First 1).Trim())"
Write-Host "output    : $OutputDir"
Write-Host ''

$installed = & rustup target list --installed 2>$null
foreach ($abiName in $Abi) {
    $triple = $targets[$abiName]
    if ($installed -notcontains $triple) {
        throw "rust target $triple is not installed; run: rustup target add $triple"
    }
}

# Only ever clean inside rust/target.
$targetRoot = (Join-Path $rustRoot 'target')
$resolvedOutput = [System.IO.Path]::GetFullPath($OutputDir)
if (-not $resolvedOutput.StartsWith([System.IO.Path]::GetFullPath($targetRoot), [StringComparison]::OrdinalIgnoreCase)) {
    throw "refusing to clean $resolvedOutput; OutputDir must live under $targetRoot"
}
if (Test-Path $resolvedOutput) {
    Remove-Item -Recurse -Force $resolvedOutput
}
New-Item -ItemType Directory -Force -Path $resolvedOutput | Out-Null

$cargoNdkArguments = @('ndk')
foreach ($abiName in $Abi) { $cargoNdkArguments += @('-t', $abiName) }
$cargoNdkArguments += @('--platform', $ApiLevel, '-o', $resolvedOutput, 'build', '--release', '-p', 'motocross-ffi')

# Android linker `DT_NEEDED` satırını dosya yolundan değil SONAME'den alır. Rust
# cdylib varsayılan olarak SONAME taşımadığı için, kitaplık tam yoluyla
# linklendiğinde linker cihazda bulunmayan mutlak Windows yolunu `DT_NEEDED`'e
# gömüyordu (emülatörde `dlopen failed: library "C:/.../libmotocross_ffi.so"
# not found`). Burada açıkça SONAME verilir; `DT_NEEDED` yalnız
# `libmotocross_ffi.so` olur.
$sonameRustFlag = '-C link-arg=-Wl,-soname,libmotocross_ffi.so'
$previousRustFlags = [Environment]::GetEnvironmentVariable('RUSTFLAGS')
$env:RUSTFLAGS = if ($previousRustFlags) { "$previousRustFlags $sonameRustFlag" } else { $sonameRustFlag }

Push-Location $rustRoot
try {
    Invoke-Native -FilePath 'cargo' -Arguments $cargoNdkArguments
} finally {
    Pop-Location
    if ($null -eq $previousRustFlags) {
        Remove-Item Env:RUSTFLAGS -ErrorAction SilentlyContinue
    } else {
        $env:RUSTFLAGS = $previousRustFlags
    }
}

$rows = @()
$probeDir = Join-Path $targetRoot 'ndk-link-probe'
New-Item -ItemType Directory -Force -Path $probeDir | Out-Null

foreach ($abiName in $Abi) {
    $triple = $targets[$abiName]
    $releaseDir = Join-Path $rustRoot "target\$triple\release"
    $soPath = Join-Path $resolvedOutput "$abiName\libmotocross_ffi.so"
    $staticLib = Join-Path $releaseDir 'libmotocross_ffi.a'
    if (-not (Test-Path $soPath)) { throw "cargo-ndk did not produce $soPath" }
    if (-not (Test-Path $staticLib)) { throw "cargo-ndk did not produce $staticLib" }

    $row = [ordered]@{
        abi        = $abiName
        triple     = $triple
        ndk        = $NdkVersion
        clang      = (& $clang --version 2>&1 | Select-Object -First 1).Trim()
        so_path    = $soPath
        so_bytes   = (Get-Item $soPath).Length
        static_path = $staticLib
        static_bytes = (Get-Item $staticLib).Length
        elf_machine = ''
        soname     = ''
        needed     = @()
        exported   = @()
        probe_path = ''
        probe_bytes = 0
    }

    # SONAME sözleşmesi (v5.11.0 düzeltmesi): `DT_NEEDED` satırı yol değil
    # yalnız `libmotocross_ffi.so` olmalı. Link probe'tan bağımsız doğrulanır.
    $dynamic = & $readelf -d $soPath
    $sonameLine = $dynamic | Select-String -Pattern '\(SONAME\)' | Select-Object -First 1
    $row.soname = if ($sonameLine) { ($sonameLine -split '\[|\]')[1] } else { '' }
    $row.needed = @($dynamic | Select-String -Pattern '\(NEEDED\)' |
        ForEach-Object { ($_ -split '\[|\]')[1] })
    if ($row.soname -ne 'libmotocross_ffi.so') {
        throw "$soPath has SONAME '$($row.soname)'; expected libmotocross_ffi.so"
    }
    foreach ($neededEntry in $row.needed) {
        if ($neededEntry -match '^[A-Za-z]:|/|\\') {
            throw "$soPath embeds a path in DT_NEEDED: $neededEntry"
        }
    }

    if (-not $SkipLinkProbe) {
        $headerProbe = Join-Path $probeDir "header-$abiName.cpp"
        "// generated by scripts/build-rust-android.ps1`n#include `"motocross.h`"`nint main() { return 0; }" |
            Set-Content -Encoding Ascii -Path $headerProbe
        $headerObject = Join-Path $probeDir "header-$abiName.o"
        Invoke-Native -FilePath $clangxx -Arguments @(
            "--target=$triple$ApiLevel", '-std=c++17', '-c', "-I$includeDir",
            $headerProbe, '-o', $headerObject
        )

        $probeSource = Join-Path $probeDir "probe-$abiName.c"
        @'
/* generated by scripts/build-rust-android.ps1: links the Rust archive and
   calls the frozen cluster ABI, so a successful link is the NDK proof. */
#include "motocross.h"
#include <stdio.h>

int main(void) {
    McEngine* engine = mc_engine_create();
    if (!engine) {
        return 1;
    }
    McClusterInput input;
    input.dt_sec = 1.0 / 120.0;
    input.true_speed_ms = 25.0;
    input.lean_angle_rad = 0.0;
    input.load = 0.6;
    input.ambient_lux = 20.0f;
    input.lights_on = 1;
    input.ignition_on = 1;
    input.telltale_flags = MC_TT_NEUTRAL | MC_TT_LOW_BEAM;

    double cluster[MC_CLUSTER_SLOTS];
    int rc = mc_engine_cluster_step(engine, &input, cluster, MC_CLUSTER_SLOTS);
    printf("api=%u cluster_api=%u slots=%zu input_size=%zu step=%d schema=%.0f\n",
           mc_engine_api_version(), mc_engine_cluster_api_version(),
           mc_engine_cluster_slots(), mc_engine_cluster_input_size(), rc,
           cluster[MC_CLUSTER_SLOT_SCHEMA_VERSION]);
    mc_engine_destroy(engine);
    return (rc == MC_OK && cluster[MC_CLUSTER_SLOT_SCHEMA_VERSION] == 1.0) ? 0 : 2;
}
'@ | Set-Content -Encoding Ascii -Path $probeSource
        $probeBinary = Join-Path $probeDir "probe-$abiName"
        Invoke-Native -FilePath $clang -Arguments @(
            "--target=$triple$ApiLevel", '-std=c11', '-fPIE', '-pie', "-I$includeDir",
            $probeSource, $staticLib, '-o', $probeBinary, '-llog', '-ldl', '-lm'
        )
        $row.probe_path = $probeBinary
        $row.probe_bytes = (Get-Item $probeBinary).Length

        $machine = & $readelf -h $soPath | Select-String -Pattern '^\s*Machine:' | Select-Object -First 1
        $row.elf_machine = ($machine -replace '^\s*Machine:\s*', '').Trim()
        $symbols = & $nm -D --defined-only $soPath |
            Select-String -Pattern '\bmc_engine_' |
            ForEach-Object { ($_ -split '\s+')[-1] } |
            Where-Object { $_ -like 'mc_engine_*' } |
            Sort-Object -Unique
        $row.exported = @($symbols)
        if (-not ($symbols -contains 'mc_engine_cluster_step')) {
            throw "$soPath does not export mc_engine_cluster_step"
        }
    }

    $rows += [pscustomobject]$row
}

Write-Host ''
Write-Host 'ABI            .so bytes   .a bytes    ELF machine           SONAME                 probe bytes  cluster_step exported'
Write-Host '-------------  ----------  ----------  --------------------  ---------------------  -----------  --------------------'
foreach ($row in $rows) {
    $exported = if ($SkipLinkProbe) { 'n/a' } else {
        if ($row.exported -contains 'mc_engine_cluster_step') { 'yes' } else { 'no' }
    }
    $probeBytes = if ($SkipLinkProbe) { 'n/a' } else { "$($row.probe_bytes)" }
    Write-Host ('{0,-13}  {1,10}  {2,10}  {3,-20}  {4,-21}  {5,11}  {6,-20}' -f `
        $row.abi, $row.so_bytes, $row.static_bytes, $row.elf_machine, $row.soname, $probeBytes, $exported)
}

$reportPath = Join-Path $targetRoot 'rust-android-spike.json'
$report = [ordered]@{
    generated_at = (Get-Date).ToString('o')
    ndk = $ndk
    ndk_version = $NdkVersion
    cargo_ndk = $cargoNdkVersion
    api_level = $ApiLevel
    skip_link_probe = [bool]$SkipLinkProbe
    abis = $rows
}
$report | ConvertTo-Json -Depth 5 | Set-Content -Encoding UTF8 -Path $reportPath
Write-Host ''
Write-Host "report: $reportPath"
Write-Host 'spike: OK'
