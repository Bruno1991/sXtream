# Plano de Refatoração

Data: 2026-12-19 | Linha de base: `verificarTudo` verde, 27 testes | Padrão: [STANDARDS.md](STANDARDS.md)

**Pré-requisito:** `git status` limpo. Hoje há 8 arquivos modificados e 4 não rastreados (player JavaFX, `scripts/`,
versão 1.0.2). Decidir antes: commitar, descartar ou reescrever.

**Aviso:** a cobertura é baixa (27 testes, nenhum de UI ou de foco). Todo lote acima do 2 tem risco **Alto**.

## Lote 1: Tooling (sem tocar em código)
- [ ] `.editorconfig` e `.gitattributes` conforme o STANDARDS.
- [ ] ktlint e detekt (o plugin já está no catálogo com `apply false`) no `verificarTudo`, em modo relatório.
- [ ] CI Windows rodando também `:core:player:desktopTest` e os testes de `ui/*`.

## Lote 2: Formatação mecânica (commit separado, hash em `.git-blame-ignore-revs`)
- [ ] Normalizar EOL (24 arquivos mistos e 2 CRLF) e remover BOM (24 arquivos).
- [ ] `ktlintFormat` e ordenação de imports.

## Lote 3: Nomes internos
- [ ] `onServerChanged` → `onServerChange` (`OnboardingViewModel`).
- [ ] Rótulo "Ajustes" → "Configurações" (`TvSection.SETTINGS`).

## Lote 4: Padrões de código
- [ ] `AppResult` em `parseServerInput` (`UrlParser.kt:59`), `SXtreamSession.setPin`, `PinHasher.validatePin` e `SyncCrypto.decrypt`.
- [ ] `AppLogger` com `redact()`; registrar o motivo nos `runCatching` que hoje engolem erro.
- [ ] Constantes nomeadas: timeouts do `LanSyncEngine`, TTL de 6 h e limites de consulta.
- [ ] `System.currentTimeMillis()` → `AppClock` (`TvFocus.kt`, `LanSyncEngine.kt:140,144`).
- [ ] JavaFX (se ficar) para o version catalog.

## Lote 5: Estrutura de arquivos (`git mv`)
- [ ] `AppResult`/`AppError` de `AppClock.kt` para `AppResult.kt`.
- [ ] Unificar pacotes `syncmodel`/`synclan` em `core.sync`/`core.sync.lan`.
- [ ] Testes de lógica comum de `desktopTest` para `commonTest` onde não dependem do mock Ktor.

## Lote 6: Arquitetura e contratos (revisão manual, item a item)
- [ ] Dividir `SXtreamSession` (418 linhas, 10 responsabilidades) em repositórios de conta, perfis, catálogo,
      parental e `PlayRequestFactory`, num módulo `core/data` (hoje mora em `feature/onboarding`).
- [ ] `feature/onboarding` e `ui/tv` usam `api(...)`: trocar por `implementation` para a fronteira valer no build.
- [ ] Dividir `AdaptiveBrowseScreens.kt` (485), `AdaptiveApp.kt` (430) e `TvBrowseScreens.kt` (428).
- [ ] Persistência do parental: formato caseiro com `\u001F` → JSON serializável (exige migração do salvo).
- [ ] Navegação manual × Navigation Compose com rotas tipadas (especificação): decidir por ADR.

## Fora de escopo (bugs: corrigir separado, com teste vermelho primeiro)
Detalhes em [REVISAO-2026-12-19.md](REVISAO-2026-12-19.md).
- B1 Desktop não abre na 2ª execução (reproduzido) · B2 catálogo truncado em 5000 · B3 trabalho pesado na thread de UI
- B4 resposta vazia apaga o cache · B5 regex de adulto · B6 perfil infantil falha aberto
- B7/B8/B9 foco, Voltar e throttle na TV · B10–B20 demais
- S1–S7 segurança (sync derivado da senha, tag em broadcast, DoS, APK debug na release)
- Diff do player JavaFX (fechar sem toolkit, `pause` alternado no VLC, fallback duplo)
