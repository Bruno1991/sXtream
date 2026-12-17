# sXtream

Player de listas **Xtream Codes** reconstruído do zero em **Kotlin Multiplatform** para **Android** (celular, tablet, TV box, Android TV e Fire Stick no mesmo APK) e **PC (Windows/Linux)** via Compose Multiplatform.

## Status atual — Fase 0 (Fundação)
- Estrutura completa de módulos (`core/*`, `feature/*`, `ui/*`, `apps/*`, `tools/mock-xtream`) com *convention plugins* em `build-logic/` e catálogo único em `gradle/libs.versions.toml`.
- Tema oficial **Slate** (`#F8FAFC`, `#EEF2F6`, `#334155`, `#64748B`, `#0F172A`, claro e escuro) em `ui/design`.
- Telas iniciais rodando em **Android** (detecção automática TV × celular/tablet), **Compose for TV** (`ui/tv`) e **Desktop** (`apps/desktop`).
- Painel Xtream simulado em **Ktor Server** (`tools/mock-xtream`) com usuário `teste` / senha `teste123`.

## Como desenvolver e testar

Requisitos: **JDK 17** e **Android SDK** (configure `sdk.dir` em `local.properties`).

```powershell
# Validar tudo (testes common + mock-xtream + build Android Debug + compilação Desktop)
.\gradlew.bat verificarTudo

# Rodar o painel Xtream simulado em http://127.0.0.1:8790 (usuário teste / senha teste123)
.\gradlew.bat :tools:mock-xtream:run

# Abrir o app Desktop (Windows)
.\gradlew.bat :apps:desktop:run

# Gerar APK debug
.\gradlew.bat :apps:android:assembleDebug
```

## Documentação
- [CLAUDE.md](CLAUDE.md): comandos, regras de dependência, segurança e armadilhas.
- [docs/arquitetura.md](docs/arquitetura.md): estrutura de módulos e fluxo de dados.
- [docs/adr/0001-stack-e-versoes.md](docs/adr/0001-stack-e-versoes.md): decisões de versões e build.
