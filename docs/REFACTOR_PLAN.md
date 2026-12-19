# Plano de Refatoração

Data: 2026-12-19 | Linha de base: `verificarTudo` verde, 27 testes (79 depois da auditoria) | Padrão: [STANDARDS.md](STANDARDS.md)

**Pré-requisito:** `git status` limpo (resolvido em 19/12: player JavaFX arquivado na branch
`arquivo/gemini-player-javafx`, `scripts/` e versão 1.0.2 commitados).

**Aviso:** nenhum teste cobre telas ou foco. Todo lote acima do 2 tem risco **Alto**.

## Lote 1: Tooling (sem tocar em código)
- [x] `.editorconfig` conforme o STANDARDS.
- [x] `.gitattributes` (entra junto com a normalização do Lote 2, que vai mexer em quase todos os arquivos).
- [ ] ktlint e detekt (o plugin já está no catálogo com `apply false`) no `verificarTudo`, em modo relatório.
- [ ] CI Windows rodando também `:core:player:desktopTest` e os testes de `ui/*`.

## Lote 2: Formatação mecânica (commit separado, hash em `.git-blame-ignore-revs`)
- [x] Normalizar EOL (24 arquivos mistos e 2 CRLF) e remover BOM (24 arquivos).
- [ ] `ktlintFormat` e ordenação de imports.

## Lote 3: Nomes internos
- [x] `onServerChanged` → `onServerChange` (`OnboardingViewModel`).
- [x] Rótulo "Ajustes" → "Configurações" (`TvSection.SETTINGS`).

## Lote 4: Padrões de código
- [ ] `AppResult` em `parseServerInput` (`UrlParser.kt:59`), `SXtreamSession.setPin`, `PinHasher.validatePin` e `SyncCrypto.decrypt`.
- [ ] `AppLogger` com `redact()`; registrar o motivo nos `runCatching` que hoje engolem erro.
- [ ] Constantes nomeadas: timeouts do `LanSyncEngine`, TTL de 6 h e limites de consulta.
- [ ] `System.currentTimeMillis()` → `AppClock` em `LanSyncEngine.kt` (`TvFocus.kt` já usa o horário do evento).

## Lote 5: Estrutura de arquivos (`git mv`)
- [x] `AppResult`/`AppError` de `AppClock.kt` para `AppResult.kt`.
- [ ] Unificar pacotes `syncmodel`/`synclan` em `core.sync`/`core.sync.lan`.
- [ ] Testes de lógica comum de `desktopTest` para `commonTest` onde não dependem do mock Ktor.

## Lote 6: Arquitetura e contratos (revisão manual, item a item)
- [ ] Dividir `SXtreamSession` (700 linhas, 10 responsabilidades) em repositórios de conta, perfis, catálogo,
      parental e `PlayRequestFactory`, num módulo `core/data` (hoje mora em `feature/onboarding`).
- [ ] `feature/onboarding` e `ui/tv` usam `api(...)`: trocar por `implementation` para a fronteira valer no build.
- [ ] Dividir `AdaptiveBrowseScreens.kt` (465), `TvBrowseScreens.kt` (437) e `TvPlayerScreen.kt` (414).
- [ ] Persistência do parental: formato caseiro com `\u001F` → JSON serializável (exige migração do salvo).
- [ ] Navegação manual × Navigation Compose com rotas tipadas (especificação): decidir por ADR.

## Avaliado em 19/12 e adiado (com motivo)
- [ ] Tabela de ligação `(kind, category_id, item_key)`: a leitura por categoria varre o tipo com `LIKE`. Num banco
      sintético no PC, 55 ms → 8 ms por carga do Início. Exige a primeira migração `.sqm`; medir no aparelho antes.
- [ ] Reordenar em memória ao trocar Painel/A–Z/Recentes em vez de reler o banco.
- [ ] Guardar em um lugar só as listas recentes (`CategoryGridViewModel.recent` e `SXtreamSession.infos`).
- [ ] Unir `openCatalog` e `loadCatalog`, depois que o Ao vivo também ler por categoria.
- [ ] Interface de TV: usa o tema novo, mas a organização ainda é a antiga (sem carrossel nem "Ver tudo").

## Fora de escopo (bugs)
[AUDIT_REPORT.md](AUDIT_REPORT.md), itens A-12 a A-14, e os que seguem.
Detalhes em [REVISAO-2026-12-19.md](REVISAO-2026-12-19.md), seção 7 (o que foi corrigido em 19/12 e o que falta).
