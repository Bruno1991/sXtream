# CLAUDE.md — sXtream (Kotlin Multiplatform)

Guia técnico vivo do repositório, atualizado a cada fase.

## Comandos principais (Windows PowerShell)

Defina `JAVA_HOME` para JDK 17 (`C:\dev\jdk-17.0.2`) antes de rodar o Gradle:

```powershell
$env:JAVA_HOME = "C:\dev\jdk-17.0.2"
.\gradlew.bat verificarTudo                 # testes + build Android Debug + compilação Desktop
.\gradlew.bat :core:common:desktopTest      # testes unitários KMP comuns
.\gradlew.bat :tools:mock-xtream:test       # testes do painel simulado Ktor
.\gradlew.bat :tools:mock-xtream:run        # sobe mock-xtream em http://127.0.0.1:8790
.\gradlew.bat :apps:desktop:run             # abre o app Desktop
.\gradlew.bat :apps:android:assembleDebug   # gera APK debug
```

## Arquitetura resumida
- `build-logic/`: convention plugins (`sxtream.kmp.library`, `sxtream.android.app`, `sxtream.desktop.app`, `sxtream.compose`, `sxtream.test`).
- `core/*`: domínio puro, utilitários (`redact`, `AppClock`, `AppResult`), cliente Xtream, banco SQLDelight, EPG, segurança, controle parental, player, modelo de sync e atualização.
- `feature/*`: ViewModels multiplataforma e casos de uso (**sem Compose**).
- `ui/design`: tema Slate, tipografia e espaçamentos.
- `ui/adaptive`: telas Compose Multiplatform para toque e mouse (celular, tablet e PC).
- `ui/tv`: telas exclusivas em **Compose for TV** (`androidx.tv.material3`), somente Android.
- `apps/android` e `apps/desktop`: pontos de entrada e integrações nativas.
- `tools/mock-xtream`: servidor Ktor simulado para desenvolvimento e testes.

## Regras de dependência (obrigatórias)
1. `core/*` **nunca** depende de `feature/*` nem de `ui/*`.
2. `feature/*` **nunca** importa Compose (`ui/*` ou `compose.*`).
3. `ui/*` **nunca** acessa rede ou banco diretamente — apenas ViewModels (`feature/*`).
4. `apps/android` não pode depender de Google Play Services (compatibilidade com Fire Stick).

## Regras de segurança (obrigatórias)
- Nunca registrar, exibir em erro ou commitar credenciais Xtream, PINs ou chaves de assinatura.
- Toda string que pode conter URL do painel deve passar por `redact()` (`core/common`).
- `allowBackup="false"` e `data_extraction_rules.xml` excluindo todos os domínios no Android.
- Segredos de assinatura ficam apenas em `C:\dev\.env` (nunca dentro do repositório).

## Armadilhas registradas
- **Gradle 8.14.3 + AGP 8.13.2 + JDK 17:** escolhido na Fase 0 (ADR 0001) para manter compatibilidade total com `androidTarget()`, Compose Multiplatform `1.10.3`, SQLDelight `2.4.1` e JDK 17 sem quebras de plugins Gradle 9.
- **FTS4 no Android API 23:** escolhido no SQLDelight (ADR 0002) porque Android 6–8 em TV Boxes nem sempre trazem FTS5 compilado no SQLite nativo.
- **Avatares em Compose Resources:** os 9 PNGs em `ui/design/src/commonMain/composeResources/drawable/` usam `snake_case` (`avatar_*.png`) e correspondem ao enum `AvatarId` em `core/model` (`AvatarImage` em `ui/design`).
- **Foco D-pad na TV:** `CenterLockedBringIntoViewSpec` + `dpadRepeatThrottle` (~100 ms) + `focusRestorer()` em `ui/tv/TvFocus.kt` garantem rolagem centralizada subindo/descendo sem saltos em TV Box e Fire Stick.

## Status das fases
- **Fase 0 (Fundação):** concluída.
- **Fase 1 (Core):** concluída e validada (`core/model`, `core/common`, `core/xtream`, `core/database`, `core/epg`, `core/security`, `core/parental`, `core/player`, `core/update`), com revisão de segurança e testes contra `mock-xtream`.
- **Fase 2 (TV — Compose for TV + Media3 ExoPlayer + fluxo completo):** concluída e validada (`feature/*` ViewModels, `Media3PlayerController` com fallback TS/HLS e retry 401/403, Koin DI no Android, `ui/tv` completo, ícones mipmap/adaptativo e banner TV 16:9 gerados dos SVGs).
- **Fase 3 (Celular e Tablet — `ui/adaptive` KMP):** concluída e validada (`NavigationBar` em telas compactas, `NavigationRail` + 2 painéis em tablets, player fullscreen imersivo em paisagem com gestos de toque sobre `Media3PlayerController`, mesmos ViewModels da Fase 2).
- **Fase 4 (Desktop Windows e Linux):** concluída e validada (`DesktopSecretVault` com Windows DPAPI / Linux AES-256-GCM 0600, `VlcjPlayerController` + `SwingPanel`, Koin DI em `apps/desktop`, atalhos `F11`/`Alt+Enter`/`Esc`/`PageUp`/`PageDown`, ícones `.ico`/`.png` e configuração de empacotamento MSI/DEB).
- **Fase 5 (Sincronização em rede local — LAN):** concluída e validada (`core/sync-model` com `SyncCrypto` AES-256-GCM derivado da conta + `SyncMerger`, `core/sync-lan` com descoberta UDP `48621` + troca TCP cifrada bidirecional, `feature/sync` `LanSyncController`, botão "Sincronizar na LAN" nos Ajustes TV/Mobile/Desktop e testes entre dois nós).
