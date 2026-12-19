<#
.SYNOPSIS
    Gera o APK release assinado com a chave do projeto, confere a assinatura e publica a Release no GitHub.
.DESCRIPTION
    Só publica a partir de commit limpo e já enviado, com versionName de gradle.properties igual a -Version.
    A tag aponta para esse commit, então o binário é reproduzível pela tag.
    A chave vem das variáveis SXTREAM_* de C:\dev\.env (nunca do repositório).
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$Version,
    [string]$Notes = "",
    [string]$Repo = "Bruno1991/sXtream",
    [string]$EnvFile = "C:\dev\.env",
    [string]$JavaHome = "C:\dev\jdk-17.0.2",
    [string]$BuildTools = ""
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$tag = if ($Version.StartsWith("v")) { $Version } else { "v$Version" }
$plainVersion = $tag.TrimStart("v")

# 1. Árvore limpa, versão conferida e commit já no remoto.
if (git status --porcelain) { throw "Há alterações não commitadas. Commite antes de publicar." }
$propsVersion = (Select-String -Path "gradle.properties" -Pattern "^versionName=(.+)$").Matches[0].Groups[1].Value.Trim()
if ($propsVersion -ne $plainVersion) {
    throw "gradle.properties tem versionName=$propsVersion; ajuste para $plainVersion, commite e rode de novo."
}
$head = (git rev-parse HEAD).Trim()
git fetch origin --quiet
if (-not (git branch -r --contains $head)) { throw "O commit $head ainda não está no remoto. Faça push antes." }

# 2. Variáveis da chave de release (só os nomes SXTREAM_* são carregados).
Get-Content $EnvFile | ForEach-Object {
    if ($_ -match '^\s*(SXTREAM_[A-Z_]+)\s*=\s*(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim().Trim('"'), "Process")
    }
}
foreach ($name in "SXTREAM_KEYSTORE_FILE", "SXTREAM_KEYSTORE_PASSWORD", "SXTREAM_KEY_ALIAS", "SXTREAM_KEY_PASSWORD") {
    if (-not [Environment]::GetEnvironmentVariable($name, "Process")) { throw "Variável $name ausente em $EnvFile." }
}

# 3. Testes + APK release.
$env:JAVA_HOME = $JavaHome
.\gradlew.bat verificarTudo :apps:android:assembleRelease --console=plain
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$apkSrc = Join-Path $root "apps\android\build\outputs\apk\release\android-release.apk"
if (-not (Test-Path $apkSrc)) { throw "APK release assinado não encontrado em $apkSrc." }

# 4. Confere que a assinatura não é a de debug.
if (-not $BuildTools) {
    $BuildTools = (Get-ChildItem "C:\dev\android-sdk\build-tools" -Directory | Sort-Object Name | Select-Object -Last 1).FullName
}
$certs = & (Join-Path $BuildTools "apksigner.bat") verify --print-certs $apkSrc
if ($LASTEXITCODE -ne 0) { throw "apksigner recusou o APK." }
if ($certs -match "CN=Android Debug") { throw "APK assinado com a chave de debug. Abortado." }

$stage = Join-Path $env:TEMP "sxtream-release-$tag"
New-Item -ItemType Directory -Force -Path $stage | Out-Null
$apkDst = Join-Path $stage "sXtream.apk"
Copy-Item $apkSrc $apkDst -Force

$hash = (Get-FileHash $apkDst -Algorithm SHA256).Hash.ToLower()
$shaFile = Join-Path $stage "sXtream.apk.sha256"
"$hash  sXtream.apk" | Set-Content $shaFile -NoNewline

if (-not $Notes) {
    $Notes = "Release $tag do sXtream (APK universal para TV Box, Fire Stick, Android TV, celular e tablet).`n`nSHA-256: $hash"
}

# 5. Publica com a tag no commit conferido.
Write-Host "==> Publicando release $tag ($head) em $Repo..." -ForegroundColor Cyan
gh release create $tag $apkDst $shaFile --repo $Repo --target $head --title "sXtream $tag" --notes $Notes
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "`nOK! Release $tag publicada:" -ForegroundColor Green
Write-Host "  https://bruno1991.github.io/sXtream/" -ForegroundColor White
