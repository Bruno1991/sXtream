# Auditoria de Código Legado
Data: 2026-12-19 | Escopo: s_Xtream_App inteiro | Linha de base dos testes: `verificarTudo` verde, 27 `@Test` em 17 arquivos

Linguagens: Kotlin (KMP: android + jvm desktop), Gradle KTS, SQLDelight, PowerShell e Python em `scripts/`.
Comandos: `.\gradlew.bat verificarTudo` (testes + build). Não há linter nem typecheck separados.
`git status`: **sujo** (8 modificados e 4 não rastreados do Gemini). Nenhum lote roda antes de decidir esse diff.

Evidência padrão: `git grep -w` em `.kt/.kts/.sq/.xml` fora de `build/`. Não há Koin por string, reflection nem
ProGuard (sem minify).

## Lote 1 (Risco Baixo): imports e placeholders
- [ ] `core/sync-lan/.../LanSyncEngine.kt:11,14`: imports `Job` e `delay` não usados. Remover.
- [ ] `ui/tv/.../TvHomeScreen.kt:6,22`: imports `background` e `RoundedCornerShape` não usados. Remover e confirmar compilando.
- [ ] 10 marcadores de Fase 0 em `core/*` (`DatabaseModule`, `EpgModule`, `ModelModule`, `ParentalModule`, `PlayerModule`, `SecurityModule`, `SyncLanModule`, `SyncModelModule`, `UpdateModule`, `XtreamModule`): 0 referências. Remover.
- [ ] 11 marcadores `feature/*/…/*Feature.kt`: 0 referências. Remover.

## Lote 2 (Risco Baixo/Médio): sem referência
- [ ] `core/common/.../DispatcherProvider.kt`: 0 usos. Remover, ou injetar e usar para corrigir B3 (decisão junto com o bug).
- [ ] `core/security/.../SecretVault.kt:11` `InMemorySecretVault`: 0 usos fora do arquivo. Mover para fixture de teste.
- [ ] `CatalogStore.kt:139` `searchTitles`: 0 chamadas. Remover.
- [ ] `core/common/build.gradle.kts:8` `kotlinx-datetime`: 0 imports. Remover.
- [ ] Catálogo `gradle/libs.versions.toml`: `koin-compose` e `androidx-lifecycle-runtime-compose` sem uso. Remover.
- [ ] `libs.ktor.client.okhttp` duplicado em `apps/android` e `apps/desktop` (já vem de `core/xtream`). Consolidar.
- [ ] `docs/downloader.md`: texto colado de terceiro. Trocar por nota de 2 linhas.

## Lote 3 (Risco Médio): consolidação dentro da mesma fronteira
- [ ] `OnboardingViewModel.onServerChanged` (`:35-55`) e `SettingsViewModel.onServerChange` (`:77`): lógica de colar M3U duplicada. Extrair para `core/xtream`.
- [ ] `6L * 3_600_000L` em `UpdateValidator.kt:27` e `SXtreamSession.kt:416`: constante única.
- [ ] Testes de `SyncCrypto`/`SyncMerger` estão em `core/sync-lan`. Mover para `core/sync-model/src/commonTest`.

## Lote 4 (Revisão manual, item a item)
- [ ] `SXtream.sq:81-89` `sync_changelog`: tabela sem queries. Manter se o sync for refeito conforme a especificação; senão remover com migração `.sqm`.
- [ ] `XmltvParser.kt`: só usado em teste, mas exigido pela especificação. **Manter e integrar.**
- [ ] `UpdateValidator.kt`: só usado em teste, mas exigido. **Manter e integrar.**
- [ ] `GamesParser.gameState()`, `teamInitials()`: só em teste. Integrar na Home ou remover.
- [ ] `androidx-navigation-compose`, `detekt` e `media3-session` declarados e não usados. A especificação exige os três: decidir entre usar e remover.
- [ ] Player Desktop duplo (`VlcjPlayerController` × `DesktopHybridPlayerController` + `NativeDesktopMediaEngine`, não commitados). Decidir por ADR qual fica.
- [ ] `scripts/` não versionado e referenciado pelo `CLAUDE.md`. Corrigir `release.ps1` (APK debug) antes de versionar.

## Manter (fronteira intencional)
- Duplicação entre `ui/tv` e `ui/adaptive`: telas de TV não reaproveitam telas de toque (regra da especificação).
- `println` em `tools/mock-xtream/.../MockXtreamMain.kt:237`: é a CLI do mock, com credenciais fictícias.
