# Auditoria de Código Legado
Data: 2026-12-19 | Escopo: s_Xtream_App inteiro | Linha de base dos testes: `verificarTudo` verde, 27 `@Test` em 17 arquivos

Linguagens: Kotlin (KMP: android + jvm desktop), Gradle KTS, SQLDelight, PowerShell e Python em `scripts/`.
Comandos: `.\gradlew.bat verificarTudo` (testes + build). Não há linter nem typecheck separados.
`git status`: **sujo** (8 modificados e 4 não rastreados do Gemini). Nenhum lote roda antes de decidir esse diff.

Evidência padrão: `git grep -w` em `.kt/.kts/.sq/.xml` fora de `build/`. Não há Koin por string, reflection nem
ProGuard (sem minify).

## Lote 1 (Risco Baixo): imports e placeholders
- [x] `core/sync-lan/.../LanSyncEngine.kt:11,14`: imports `Job` e `delay` não usados. Remover.
- [x] `ui/tv/.../TvHomeScreen.kt:6,22`: imports `background` e `RoundedCornerShape` não usados. Remover e confirmar compilando.
- [x] 10 marcadores de Fase 0 em `core/*` (`DatabaseModule`, `EpgModule`, `ModelModule`, `ParentalModule`, `PlayerModule`, `SecurityModule`, `SyncLanModule`, `SyncModelModule`, `UpdateModule`, `XtreamModule`): 0 referências. Remover.
- [x] 11 marcadores `feature/*/…/*Feature.kt`: 0 referências. Remover.

## Lote 2 (Risco Baixo/Médio): sem referência
- [x] `core/common/.../DispatcherProvider.kt`: 0 usos (B3 foi corrigido com um `CoroutineDispatcher` injetável na sessão). Remover.
- [ ] ~~`InMemorySecretVault`~~: **manter** (a auditoria errou: é usado nos testes de sessão e de PIN).
- [x] `CatalogStore.kt:139` `searchTitles`: 0 chamadas. Remover.
- [x] `core/common/build.gradle.kts:8` `kotlinx-datetime`: 0 imports. Dependência removida; fica no catálogo (a especificação prevê o uso).
- [x] Catálogo `gradle/libs.versions.toml`: `koin-compose` e `androidx-lifecycle-runtime-compose` sem uso. Remover.
- [x] `libs.ktor.client.okhttp` duplicado em `apps/android` e `apps/desktop` (já vem de `core/xtream`). Consolidar.
- [x] `docs/downloader.md`: texto colado de terceiro. Trocar por nota de 2 linhas.

## Lote 3 (Risco Médio): consolidação dentro da mesma fronteira
- [ ] `OnboardingViewModel.onServerChanged` (`:35-55`) e `SettingsViewModel.onServerChange` (`:77`): lógica de colar M3U duplicada. Extrair para `core/xtream`.
- [x] `6L * 3_600_000L` em `UpdateValidator` e `SXtreamSession`: **manter**. São prazos de assuntos diferentes (atualização do app e do catálogo), já com nome próprio.
- [ ] Testes de `SyncCrypto`/`SyncMerger` estão em `core/sync-lan`. Mover para `core/sync-model/src/commonTest`.

## Lote 4 (Revisão manual, item a item)
- [ ] `SXtream.sq:81-89` `sync_changelog`: tabela sem queries. Manter se o sync for refeito conforme a especificação; senão remover com migração `.sqm`.
- [x] `XmltvParser.kt`: só usado em teste, mas exigido pela especificação. Integrado ao guia completo na 1.3.0.
- [ ] `UpdateValidator.kt`: só usado em teste, mas exigido. **Manter e integrar.**
- [x] `GamesParser.gameState()`, `teamInitials()`: integrados ao Início (Jogos do dia).
- [ ] `androidx-navigation-compose`, `detekt` e `media3-session` declarados e não usados. A especificação exige os três: decidir entre usar e remover.
- [x] Player Desktop duplo: o híbrido JavaFX foi arquivado na branch local `arquivo/gemini-player-javafx`; a `main` usa só o VLCJ, como a especificação pede.
- [x] `scripts/` versionado; `release.ps1` só publica APK assinado com a chave de release; `sync-git.ps1` removido.

## Manter (fronteira intencional)
- Duplicação entre `ui/tv` e `ui/adaptive`: telas de TV não reaproveitam telas de toque (regra da especificação).
- `println` em `tools/mock-xtream/.../MockXtreamMain.kt:237`: é a CLI do mock, com credenciais fictícias.
