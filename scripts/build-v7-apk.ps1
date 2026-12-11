<#
.SYNOPSIS
    Builds the pure-Rust MotoCross v7 NativeActivity APK without Gradle.

.DESCRIPTION
    T01 packaging path. The v7 application has no Kotlin/Java application
    code and no Gradle app module: Android loads `libmotocross_app.so` through
    `android.app.NativeActivity`. This script performs the same four steps a
    Gradle Android app plugin would perform:

      1. `cargo ndk` compiles `motocross-app` as a cdylib for each requested
         ABI with the pinned NDK.
      2. `aapt2 link` compiles the manifest and injects versionCode/name.
      3. `jar` adds `lib/<abi>/libmotocross_app.so`; `zipalign` aligns the APK.
      4. `apksigner` signs it with the debug key by default.

    It deliberately does not invoke `cargo-apk2`: that tool cannot compile on
    the current x86_64-pc-windows-gnu host because its host build-dependencies
    call the old MinGW `dlltool`. The script uses the MSVC Rust toolchain when
    it is installed, so the same host builds Android targets without dlltool.

.PARAMETER Abi
    Android ABI(s) to package. Default: x86_64 (the emulator gate).

.PARAMETER Release
    Build `--release` and name the APK `MotoCross-v7.0.0.apk`. Without this
    switch the debug profile is used and the APK is `MotoCross-v7.0.0-debug.apk`.

.PARAMETER ApiLevel
    NDK API level passed to cargo-ndk. Default 26 (the app's minSdk).

.PARAMETER Install
    After signing, install the APK with adb and launch the NativeActivity.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/build-v7-apk.ps1

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/build-v7-apk.ps1 `
        -Abi arm64-v8a,x86_64 -Release
#>
[CmdletBinding()]
param(
    [ValidateSet('arm64-v8a', 'armeabi-v7a', 'x86_64')]
    [string[]]$Abi = @('x86_64'),
    [switch]$Release,
    [string]$ApiLevel = '26',
    [string]$NdkVersion = '27.0.12077973',
    [string]$BuildToolsVersion = '35.0.0',
    [string]$CompileSdk = 'android-35',
    [switch]$Install
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$rustRoot = Join-Path $repoRoot 'rust'
$manifest = Join-Path $rustRoot 'motocross-app\AndroidManifest.xml'
$appCrate = Join-Path $rustRoot 'motocross-app'
if (-not (Test-Path $manifest)) { throw "manifest not found: $manifest" }
if (-not (Test-Path (Join-Path $rustRoot 'Cargo.toml'))) {
    throw "rust workspace not found: $rustRoot"
}

$versionName = '7.0.0'
$versionCode = '70000'
$packageName = 'com.oemcluster.pro'
$activityName = 'android.app.NativeActivity'
$libName = 'motocross_app'
$profile = if ($Release) { 'release' } else { 'debug' }
$apkName = if ($Release) { "MotoCross-v$versionName.apk" } else { "MotoCross-v$versionName-debug.apk" }

function Resolve-AndroidSdk {
    $candidates = @(
        [Environment]::GetEnvironmentVariable('ANDROID_HOME'),
        [Environment]::GetEnvironmentVariable('ANDROID_SDK_ROOT'),
        (Join-Path $env:LOCALAPPDATA 'Android\Sdk'),
        (Join-Path $env:USERPROFILE 'AppData\Local\Android\Sdk')
    ) | Where-Object { $_ -and (Test-Path $_) }
    $sdk = $candidates | Select-Object -First 1
    if (-not $sdk) { throw 'Android SDK not found; set ANDROID_HOME.' }
    return (Resolve-Path $sdk).Path
}

function Resolve-PinnedNdk {
    param([string]$Sdk, [string]$Version)
    $candidates = @(
        [Environment]::GetEnvironmentVariable('ANDROID_NDK_HOME'),
        [Environment]::GetEnvironmentVariable('ANDROID_NDK_ROOT'),
        (Join-Path $Sdk "ndk\$Version")
    ) | Where-Object { $_ -and (Test-Path $_) }
    foreach ($candidate in $candidates) {
        $properties = Join-Path $candidate 'source.properties'
        if (-not (Test-Path $properties)) { continue }
        $revision = Select-String -Path $properties -Pattern '^\s*Pkg\.Revision\s*=\s*(.+)$' |
            Select-Object -First 1
        if (-not $revision) { continue }
        if ($revision.Matches[0].Groups[1].Value.Trim() -eq $Version) {
            return (Resolve-Path $candidate).Path
        }
    }
    throw "NDK $Version not found. Install ndk;$Version with sdkmanager."
}

function Resolve-Tool {
    param([string]$Sdk, [string]$BuildTools, [string]$Name)
    $tool = Join-Path $Sdk "build-tools\$BuildTools\$Name"
    if (-not (Test-Path $tool)) { throw "Android build tool not found: $tool" }
    return $tool
}

function Invoke-Checked {
    param(
        [Parameter(Mandatory)][string]$FilePath,
        [Parameter(Mandatory)][string[]]$Arguments
    )
    & $FilePath @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "command failed (exit $LASTEXITCODE): $FilePath $($Arguments -join ' ')"
    }
}

$sdk = Resolve-AndroidSdk
$ndk = Resolve-PinnedNdk -Sdk $sdk -Version $NdkVersion
$androidJar = Join-Path $sdk "platforms\$CompileSdk\android.jar"
if (-not (Test-Path $androidJar)) { throw "android.jar not found: $androidJar" }
$aapt2 = Resolve-Tool -Sdk $sdk -BuildTools $BuildToolsVersion -Name 'aapt2.exe'
$zipalign = Resolve-Tool -Sdk $sdk -BuildTools $BuildToolsVersion -Name 'zipalign.exe'
$apksigner = Resolve-Tool -Sdk $sdk -BuildTools $BuildToolsVersion -Name 'apksigner.bat'
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$debugKeystore = Join-Path $env:USERPROFILE '.android\debug.keystore'
if (-not (Test-Path $debugKeystore)) {
    throw "debug keystore not found: $debugKeystore"
}

$env:ANDROID_HOME = $sdk
$env:ANDROID_NDK_HOME = $ndk

# The Android target is unaffected by the host toolchain, but the host
# build-dependencies (jni -> walkdir -> winapi-util -> windows-sys and
# cc -> jobserver -> getrandom) need a Windows linker that can emit 64-bit
# import libraries. The GNU host's old dlltool cannot; the MSVC host can.
$msvcToolchain = 'stable-x86_64-pc-windows-msvc'
$installed = & rustup toolchain list
if ($LASTEXITCODE -ne 0) { throw 'rustup toolchain list failed' }
if ($installed -match [regex]::Escape($msvcToolchain)) {
    $env:RUSTUP_TOOLCHAIN = $msvcToolchain
    Write-Host "host toolchain: $msvcToolchain"
} else {
    Write-Warning "MSVC Rust host toolchain not installed; falling back to the active host."
}

$outRoot = Join-Path $rustRoot 'target\v7-apk'
$nativeOut = Join-Path $outRoot 'native'
$stage = Join-Path $outRoot 'stage'
$unsigned = Join-Path $outRoot 'unsigned.apk'
$aligned = Join-Path $outRoot 'aligned.apk'
$signed = Join-Path $outRoot $apkName
New-Item -ItemType Directory -Force -Path $outRoot, $nativeOut, $stage | Out-Null
Remove-Item -Force -ErrorAction SilentlyContinue $unsigned, $aligned, $signed
Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $nativeOut, $stage
New-Item -ItemType Directory -Force -Path $nativeOut, $stage | Out-Null

$cargoBuildArgs = @('build', '-p', 'motocross-app')
if ($Release) { $cargoBuildArgs += '--release' }
Push-Location $rustRoot
try {
    foreach ($targetAbi in $Abi) {
        Write-Host "==> cargo ndk: $targetAbi (API $ApiLevel, $profile)"
        $ndkArgs = @('ndk', '-t', $targetAbi, '-P', $ApiLevel, '-o', $nativeOut) + $cargoBuildArgs
        Invoke-Checked -FilePath 'cargo' -Arguments $ndkArgs
    }
} finally {
    Pop-Location
}

foreach ($targetAbi in $Abi) {
    $so = Join-Path $nativeOut "$targetAbi\lib$libName.so"
    if (-not (Test-Path $so)) { throw "native library missing after cargo ndk: $so" }
    $dest = Join-Path $stage "lib\$targetAbi"
    New-Item -ItemType Directory -Force -Path $dest | Out-Null
    Copy-Item -Force $so (Join-Path $dest "lib$libName.so")
}

Write-Host '==> aapt2 link'
$aaptArgs = @(
    'link', '-o', $unsigned, '--manifest', $manifest, '-I', $androidJar,
    '--min-sdk-version', $ApiLevel, '--target-sdk-version', '35',
    '--version-code', $versionCode, '--version-name', $versionName,
    '--no-compile-sdk-metadata'
)
Invoke-Checked -FilePath $aapt2 -Arguments $aaptArgs

Write-Host '==> add native libraries'
Push-Location $stage
try {
    Invoke-Checked -FilePath 'jar' -Arguments @('uf', $unsigned, 'lib')
} finally {
    Pop-Location
}

Write-Host '==> zipalign'
Invoke-Checked -FilePath $zipalign -Arguments @('-f', '-p', '4', $unsigned, $aligned)

Write-Host '==> apksigner'
$signArgs = @(
    'sign', '--ks', $debugKeystore, '--ks-pass', 'pass:android',
    '--key-pass', 'pass:android', '--ks-key-alias', 'androiddebugkey',
    '--out', $signed, $aligned
)
Invoke-Checked -FilePath $apksigner -Arguments $signArgs

Write-Host '==> verify'
Invoke-Checked -FilePath $apksigner -Arguments @('verify', '--print-certs', $signed)
$badging = & $aapt2 dump badging $signed
if ($LASTEXITCODE -ne 0) { throw 'aapt2 dump badging failed' }
$badging | Select-String -Pattern 'package:|launchable-activity:|native-code:|sdkVersion:|targetSdkVersion:' |
    ForEach-Object { $_.Line }
$entries = & jar tf $signed
if ($entries -match 'classes\.dex') {
    throw 'APK contains classes.dex; the pure-Rust app must have no JVM bytecode'
}
$nativeEntries = @($entries | Where-Object { $_ -match "^lib/.*/lib$libName\.so$" })
if ($nativeEntries.Count -ne $Abi.Count) {
    throw "expected $($Abi.Count) native libraries, found $($nativeEntries.Count)"
}
$nativeEntries | ForEach-Object { "native: $_" }
$hash = (Get-FileHash -Algorithm SHA256 $signed).Hash.ToLowerInvariant()
"apk: $signed"
"sha256: $hash"
"size: $((Get-Item $signed).Length) bytes"

if ($Install) {
    if (-not (Test-Path $adb)) { throw "adb not found: $adb" }
    Write-Host '==> install and launch'
    Invoke-Checked -FilePath $adb -Arguments @('install', '-r', $signed)
    Invoke-Checked -FilePath $adb -Arguments @('shell', 'am', 'force-stop', $packageName)
    Invoke-Checked -FilePath $adb -Arguments @('shell', 'am', 'start', '-W', '-n', "$packageName/$activityName")
}

Write-Output $signed
exit 0
