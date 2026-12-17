# ADR 0002 — Uso de FTS4 no SQLDelight para compatibilidade com Android API 23

- **Data:** 2026-12-17
- **Status:** Aceito

## Contexto
O sXtream precisa de busca instantânea sem acentos em catálogos de 50 mil+ itens, mantendo `minSdk = 23` (Android 6.0 / Fire Stick 2ª geração e TV Boxes baratas). Em aparelhos Android 6–8, o SQLite embutido pelo fabricante frequentemente compila `FTS4`, mas **nem sempre inclui `FTS5`**; empacotar uma biblioteca SQLite nativa alternativa adicionaria ~2 MB ao APK.

## Decisão
Usar `CREATE VIRTUAL TABLE media_fts USING fts4(item_key, kind, search_text, tokenize=unicode61)` no `core/database`, alimentando `search_text` já normalizado em NFD sem diacríticos (`searchKey()`).

## Consequências
- Funciona nativamente em **Android API 23+** e na **JVM Desktop** sem dependências nativas extras.
- Busca por prefixo (`MATCH 'termo*'`) permanece sub-milissegundo em dezenas de milhares de itens.
- Caso o `minSdk` suba para 28+ no futuro, a migração para FTS5 é trivial (apenas uma tabela virtual derivada, sem perda de dados).
