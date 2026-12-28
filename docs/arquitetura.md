# Arquitetura — sXtream (Kotlin Multiplatform)

## Visão geral
O sXtream adota arquitetura **offline-first** em camadas com fluxo unidirecional de dados (**UDF**: `UiState` imutável em `StateFlow` + ações explícitas), compartilhando domínio, rede, persistência, EPG, controle parental, segurança e modelo de sincronização entre **Android** (celular, tablet, TV box, Android TV e Fire Stick) e **Desktop (JVM/Windows)**.

## Camadas e módulos

```
apps/android (Media3, Keystore, TV x Celular)    apps/desktop (VLCJ, DPAPI, MSI)
        │                                                │
   ui/tv (Compose for TV)     ui/adaptive (Material 3)   │
        └───────────────┬────────────────┴───────────────┘
                    ui/design (Tema Slate)
                        │
             feature/* (ViewModels, sem Compose)
                        │
             core/* (Domínio, Rede, Banco, Sync, Player)
```

## Regras de fronteira
- `core/*`: código puro e multiplataforma, sem referência a `feature/*` ou `ui/*`.
- `feature/*`: ViewModels multiplataforma e casos de uso, sem dependência de Compose.
- `ui/*`: interface declarativa pura; consome apenas `StateFlow` e despacha ações para `feature/*`.
- `tools/mock-xtream`: servidor Ktor isolado usado para desenvolvimento local e testes de integração.

## Evolução por fase
- **Fase 0 (Fundação):** 27 módulos estruturados em Gradle Kotlin DSL + `build-logic/`, paleta Slate em `ui/design`, `tools/mock-xtream` (Ktor CIO) e CI Linux/Windows.
- **Fase 1 (Core):** `core/model`, `core/common`, `core/xtream` (Ktor OkHttp), `core/database` (SQLDelight + FTS4), `core/epg` (XMLTV SAX), `core/security` (PBKDF2 + AndroidKeyStore AES-256-GCM), `core/parental`, `core/player` (contrato) e `core/update` (validador SHA-256 + allowlist).
- **Fase 2 (TV):**
  - `SXtreamSession` offline-first (TTL 6h de catálogo, filtros infantis/parentais, EPG curto, favoritos, progresso e builders de `PlayRequest` com fallback TS ↔ HLS e `streamBase`).
  - ViewModels multiplataforma sem Compose em `feature/onboarding`, `feature/profiles`, `feature/home`, `feature/live`, `feature/movies`, `feature/series`, `feature/details`, `feature/search`, `feature/settings` e `feature/player`.
  - `Media3PlayerController` (`core/player/androidMain`) com `DefaultHttpDataSource` (User-Agent, `Accept: */*`, `CookieManager`, cross-protocol redirects), fallback automático, retry em HTTP 401/403 (1,2 s) e erros transitórios, seleção de faixas de áudio/legenda, modos de proporção (`FIT`/`ZOOM`/`FILL`), audio focus e `handleAudioBecomingNoisy`.
  - Injeção de dependências com **Koin** em `SXtreamApplication` e `MainActivity`.
  - Interface completa em **Compose for TV** (`ui/tv`) com `CenterLockedBringIntoViewSpec`, `dpadRepeatThrottle`, `focusRestorer()`, 9 avatares PNG (`AvatarImage`), e ícones Android + banner TV 16:9 gerados a partir dos SVGs em `design/`.
- **Fase 3 (Celular e Tablet):**
  - `ui/adaptive` em Kotlin Multiplatform (`commonMain`, `androidMain`, `desktopMain`) compartilhando 100% dos ViewModels (`feature/*`) e do `Media3PlayerController` (Android).
  - Layout responsivo por largura (`COMPACT` < 600 dp com `NavigationBar` inferior e chips de categoria; `MEDIUM`/`EXPANDED` >= 600 dp com `NavigationRail` lateral e 2 painéis).
  - Player de toque com tela cheia imersiva em paisagem (`AdaptivePlayerFullscreenEffect`), duplo toque ±10 s em VOD, slider de progresso, zapping CH+/CH− com EPG ao vivo, áudio/legendas e proporção.
- **Fase 4 (Desktop Windows e Linux):**
  - `DesktopSecretVault` (`core/security/desktopMain`) usando **Windows DPAPI** (`CryptProtectData`/`CryptUnprotectData` via JNA) no Windows e **AES-256-GCM** com chave local `0600` no Linux.
  - `VlcjPlayerController` (`core/player/desktopMain`) sobre `vlcj 4.12.1` + `SwingPanel` em `ui/adaptive/desktopMain`, com detecção graciosa de LibVLC, fallback automático para `fallbackUrl`, faixas de áudio/legenda e proporção.
  - `apps/desktop` conectado com Koin (`DesktopModule`), banco SQLDelight persistente em `%LOCALAPPDATA%\sXtream\sxtream.db` (ou `$XDG_DATA_HOME/sXtream/sxtream.db`), atalhos de janela (`F11`, `Alt+Enter`, `Esc`, `PageUp`/`PageDown`) e empacotamento nativo `MSI`/`DEB` com ícones gerados dos SVGs.
- **Fase 5 (Sincronização em rede local — LAN — estado atual):**
  - `core/sync-model`: `SyncSnapshot`, `SyncMerger` (last-write-wins determinístico preservando `Profile.MAIN_ID` e limite de 6 perfis) e `SyncCrypto` (`accountTag` SHA-256 sem expor credenciais + `syncKey` PBKDF2-HMAC-SHA256 60k + AES-256-GCM com AAD).
  - `core/sync-lan`: `LanSyncEngine` com descoberta UDP broadcast/unicast na porta `48621` e troca TCP cifrada bidirecional em 1 round-trip (limite 4 MB por payload).
  - `feature/sync`: `LanSyncController` integrado ao `SettingsViewModel` (botão simples "Sincronizar na LAN" em TV, Celular, Tablet e Desktop) e listener ativo enquanto o app está aberto.
- **v1.2.0 (DezPila API, Multi-DNS, Unificação de Canais e Melhorias de Escala):**
  - `DezPilaApiClient` (`core/xtream`): login por CPF/CNPJ (`POST /v1/login.php`), resolução de DNS principal + reserva (`GET /v1/app.php?action=config`) e login por Código QR (`POST /tv-api.php`), integrados ao `OnboardingViewModel` (Adaptive + TV) e `SXtreamSession`.
  - Failover automático multi-DNS em `Account.backupServers` + `XtreamClient` (rotação em erros de rede/timeout sem downgrade HTTPS→HTTP), editável em Configurações.
  - Unificação de categorias Ao Vivo por qualidade/codec (`cleanLiveCategoryTitle` / `mergeLiveCategories` em `TextCleaner.kt`), eliminando subdiretórios duplicados (`H264`, `H265`, `Full HD`, `4K`, `Canais |`) e preservando/herdando a qualidade diretamente no título de cada canal.
  - Paginação SQLDelight (`catalogPage` com `LIMIT`/`OFFSET`, 120 itens/página) na visão "Todos" de filmes/séries (`CategoryGridViewModel`), botão rápido **Formato: TS / HLS** no overlay do player (Adaptive + TV), prateleira **Top 10** na Home, WAL no SQLite Desktop e sincronização de transações no `CatalogStore`.
- **v1.3.0 (paridade com o add-on do Kodi):**
  - Cartão por canal: `groupLiveChannels` (`core/xtream/LiveVariants.kt`) junta as qualidades e escolhe a transmissão pelo limite de qualidade e de internet (`DisplayPrefs`).
  - Guia completo: `GuideSource` (`core/epg`) lê aos poucos a grade da Claro TV+ e o XMLTV do painel (puro, gzip ou zip, com teto de tamanho); `LiveGuide` (`feature/onboarding`) escolhe a fonte e grava em `epg_entity` com o prefixo `guia:`. O EPG curto do painel cobre o canal que faltar.
  - Backup dos favoritos: `FavoritesBackup` (`feature/onboarding`), no formato do add-on, e `TextFilePicker` (`ui/design`), que abre o seletor de arquivos do Android ou do Windows.
  - Android 6 e 7: `Pbkdf2` (`core/security`) calcula a chave do PIN quando o sistema não tem `PBKDF2WithHmacSHA256`.
