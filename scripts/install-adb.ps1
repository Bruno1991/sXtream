<#
.SYNOPSIS
    Compila (opcionalmente) e instala o APK Debug no aparelho conectado via ADB.
#>
param(
    [string]$Serial = "",
    [switch]$SkipBuild,
    [string]$AdbPath = "C:\dev\platform-tools\adb.exe"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

if (-not $SkipBuild) {
    & (Join-Path $PSScriptRoot "build.ps1") -SkipTests
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

$apk = Join-Path $root "apps\android\build\outputs\apk\debug\android-debug.apk"
if (-not (Test-Path $apk)) {
    throw "APK não encontrado em $apk"
}

$adbArgs = @()
if ($Serial) { $adbArgs += @("-s", $Serial) }

Write-Host "==> Instalando APK via ADB..." -ForegroundColor Cyan
& $AdbPath @adbArgs install -r $apk
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "==> Abrindo sXtream..." -ForegroundColor Cyan
& $AdbPath @adbArgs shell am start -n com.saile.sxtream/.MainActivity
Write-Host "OK! Instalado e iniciado." -ForegroundColor Green
