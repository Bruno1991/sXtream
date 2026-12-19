<#
.SYNOPSIS
    Roda todos os testes, compila Desktop e gera o APK Debug do sXtream.
#>
param(
    [switch]$SkipTests,
    [string]$JavaHome = "C:\dev\jdk-17.0.2"
)

$ErrorActionPreference = "Stop"
$env:JAVA_HOME = $JavaHome
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if ($SkipTests) {
    Write-Host "==> Compilando APK Debug e Desktop (sem testes)..." -ForegroundColor Cyan
    .\gradlew.bat :apps:android:assembleDebug :apps:desktop:compileKotlin --console=plain
} else {
    Write-Host "==> Executando verificarTudo (testes + Android Debug + Desktop)..." -ForegroundColor Cyan
    .\gradlew.bat verificarTudo --console=plain
}

if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$apk = Join-Path $root "apps\android\build\outputs\apk\debug\android-debug.apk"
Write-Host "`nOK! APK gerado em: $apk" -ForegroundColor Green
