# Padrões do sXtream

Convenções do código Kotlin Multiplatform. Na dúvida, vale a convenção majoritária do código existente.

## Estrutura
- `core/*`: domínio e infraestrutura, sem Compose. `feature/*`: ViewModels e casos de uso, sem Compose.
  `ui/design`, `ui/adaptive` (toque e mouse) e `ui/tv` (Compose for TV, só Android). `apps/*`: pontos de entrada e DI.
- Source sets KMP: `commonMain`/`androidMain`/`desktopMain`; testes de lógica comum em `commonTest`.
  Exceção documentada: `ui/tv` é android-library pura (`src/main`, `src/test`).
- Um pacote por módulo: `com.saile.sxtream.<camada>.<módulo>` (ex.: `core.sync`, `core.sync.lan`). Nada de
  `syncmodel`/`synclan`.
- Um arquivo por conceito principal; acima de ~400 linhas, dividir por responsabilidade.

## Dependências e fronteiras
1. `core/*` não depende de `feature/*` nem de `ui/*`.
2. `feature/*` não importa Compose.
3. `ui/*` só fala com ViewModels; use `implementation` (não `api`) para não expor `core/database`/`core/xtream` à UI.
4. `ui/tv` e `ui/adaptive` não compartilham telas (duplicação intencional); helpers puros podem ir para `ui/design`.
5. Sem Google Play Services.

## Nomenclatura
- Identificadores em inglês (`PlayerController`, `loadCatalog`). Textos de interface, docs, commits e nomes de
  teste em português (testes com crase: ``fun `zap avança para o próximo canal`()``).
- Tarefa Gradle `verificarTudo` mantida (contrato de CI e docs).
- Eventos de UI: `onXChange` (não `onXChanged`). Rótulo da tela: "Configurações" (não "Ajustes").

## Erros, logs e configuração
- Operações que podem falhar devolvem `AppResult<T>` com `AppError` tipado. Não lançar exceção para a UI e não
  usar `String?` ou `null` como erro.
- `catch` genérico em código suspenso relança `CancellationException`.
- Log só por uma interface `AppLogger` em `core/common`, que passa tudo por `redact()`. Nada de `println`/`Log.*`
  direto. `runCatching` que engole erro precisa registrar o motivo.
- Tempo sempre por `AppClock` (nunca `System.currentTimeMillis()` em regra de negócio).
- Constantes nomeadas para timeouts, limites e TTLs (`CATALOG_TTL_MS`, não `6L * 3_600_000L`).
- Versões de bibliotecas só em `gradle/libs.versions.toml`.
- I/O e parse pesado em `withContext(Dispatchers.IO/Default)` dentro do repositório, nunca no ViewModel ou na tela.

## Formatação e ferramentas
- `.editorconfig`: UTF-8 sem BOM, LF, 4 espaços, `max_line_length = 120`, estilo `ktlint_official`.
- `.gitattributes`: `* text=auto eol=lf`, com `*.bat`/`*.ps1` em CRLF.
- Lint: ktlint (formatação) e detekt (qualidade) rodando no `verificarTudo` e no CI.
