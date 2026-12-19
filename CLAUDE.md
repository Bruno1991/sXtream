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
- **Catálogo permanente:** abre sempre do banco, sem validade; após 6 h confere o painel em segundo plano
  (`SXtreamSession.refreshInBackground`) e `CatalogStore.syncMediaItems` grava só a diferença. O protocolo Xtream não
  tem consulta incremental: a lista é baixada inteira, por isso a conferência automática não roda em rede tarifada.
  Telas novas que listam catálogo chamam `vm.load()` e depois `vm.keepUpdated()`.

## Status real (revisão de 19/12/2026)
As fases 0–5 foram implementadas pelo Gemini em 17/12/2026 **sem as aprovações e verificações exigidas** pela
especificação (`PROMPT-sXtream-kotlin.md`, fora do git). Nenhuma fase está "validada". O que falta e o que
diverge está em `docs/REVISAO-2026-12-19.md`; o plano de padronização em `docs/REFACTOR_PLAN.md` e a limpeza em
`docs/LEGACY_AUDIT.md`. Não marque fase como concluída sem evidência (testes, aparelho) e OK do usuário.

- Existe: core (cliente Xtream, parse, banco, PIN, parental, cofres), ViewModels, telas TV e adaptativas, player
  Media3 (Android) e VLCJ (Desktop; exige VLC 64-bit instalado), sync em LAN simplificado.
- Divergências principais: sync sem pareamento ECDH/SAS, HLC nem tombstone (chave derivada da conta Xtream);
  navegação manual em vez de Navigation Compose; sem atualizador, PiP, MediaSession, XMLTV, paginação nem MSI
  publicado.
- O player híbrido JavaFX que o Gemini deixou sem commit foi arquivado na branch local
  `arquivo/gemini-player-javafx` e não está na `main`.

## Release
- Só com OK do usuário, a partir de commit limpo (tag = commit do binário) e **assinada com a chave de release**
  (`SXTREAM_KEYSTORE_FILE`, `SXTREAM_KEYSTORE_PASSWORD`, `SXTREAM_KEY_ALIAS`, `SXTREAM_KEY_PASSWORD` em
  `C:\dev\.env`): `.\scripts\release.ps1 -Version X.Y.Z`. Nunca publicar APK debug.
- As v1.0.0–1.0.2 publicadas pelo Gemini são APK debug (assinatura "Android Debug"); a primeira release assinada
  não instala por cima delas sem desinstalar.
