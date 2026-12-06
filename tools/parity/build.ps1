# Builds tools/parity/out/parity_replay.exe with MSVC (cl.exe, VS 18 Community).
#
# cl.exe is not on PATH, so the build runs inside cmd that first loads
# vcvars64.bat. Only the two translation units the physics engine actually needs
# are compiled -- no JNI, no Android, no CMake.
#
#   powershell -ExecutionPolicy Bypass -File tools\parity\build.ps1
#
# Exit 0 = build ok, exit 2 = toolchain missing, otherwise cl's exit code.

$ErrorActionPreference = 'Stop'

$here = $PSScriptRoot
$root = (Resolve-Path (Join-Path $here '..\..')).Path
$outDir = Join-Path $here 'out'
$vcvars = 'C:\Program Files\Microsoft Visual Studio\18\Community\VC\Auxiliary\Build\vcvars64.bat'

if (-not (Test-Path -LiteralPath $vcvars)) {
    Write-Host "parity: vcvars64.bat not found: $vcvars"
    exit 2
}

$physicsDir = Join-Path $root 'app\src\main\cpp\physics'
$mainCpp = Join-Path $here 'main.cpp'
$engineCpp = Join-Path $physicsDir 'VirtualEcuPhysicsEngine.cpp'

New-Item -ItemType Directory -Force -Path $outDir | Out-Null

# Object files and the executable land in $outDir: cmd changes into it first, so
# no /Fo or /Fd switch has to carry a quoted directory ending in a backslash
# (cmd reads the closing \" as an escaped quote and mangles the command line).
$command = 'call "' + $vcvars + '" >nul && cd /d "' + $outDir + '" && ' +
    'cl /nologo /std:c++20 /utf-8 /EHsc /O2 /W4 ' +
    '/I"' + $physicsDir + '" ' +
    '"' + $mainCpp + '" ' +
    '"' + $engineCpp + '" ' +
    '/Feparity_replay.exe'

Write-Host 'parity: cl /std:c++20 /utf-8 /EHsc /O2 /W4 (VS 18 Community)'
cmd /d /c $command
$code = $LASTEXITCODE
if ($code -ne 0) {
    Write-Host "parity: build FAILED (exit $code)"
    exit $code
}

Write-Host "parity: build ok -> $(Join-Path $outDir 'parity_replay.exe')"
exit 0
