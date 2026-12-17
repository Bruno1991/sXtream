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

## Fase 0 (estado atual)
- Todos os 27 módulos estruturados e compilando com Gradle Kotlin DSL e `build-logic/`.
- `core/common` com `redact()`, `AppClock` e `AppResult`/`AppError`.
- `ui/design` com a paleta Slate (claro e escuro) e tokens de espaçamento (incluindo margens seguras de TV 48 dp / 27 dp).
- `ui/adaptive` e `ui/tv` com telas de verificação abrindo no Android (detecção via `UiModeManager` / `FEATURE_LEANBACK`) e no Desktop.
- `tools/mock-xtream` respondendo aos endpoints Xtream (`player_api.php`, `xmltv.php`, `/live`, `/movie`, `/series`) com modo `quirky` configurável.
