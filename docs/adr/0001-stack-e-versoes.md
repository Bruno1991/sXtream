# ADR 0001 — Stack e versões da Fase 0

- **Data:** 2026-12-17
- **Status:** Aceito

## Contexto
O projeto sXtream será reconstruído em Kotlin Multiplatform (Android + Desktop) rodando em ambiente local com **JDK 17** (`C:\dev\jdk-17.0.2`) e Android SDK `34`–`36`. Precisamos das versões estáveis mais recentes que funcionem em conjunto sem quebras entre Kotlin, AGP, Compose Multiplatform, SQLDelight, Ktor, Media3 e Koin.

## Decisão
- **Gradle `8.14.3` + AGP `8.13.2`** em vez de Gradle 9.x / AGP 9.5.x no bootstrap inicial: mantém compatibilidade imediata com `androidTarget()` em KMP, plugins de ecossistema e JDK 17.
- **Versões estáveis verificadas no Maven Central / Google Maven** registradas em `gradle/libs.versions.toml`:
  - Kotlin `2.5.0`, Compose Multiplatform `1.10.3`, `androidx.tv:tv-material` `1.0.1` (compatíveis com `compileSdk 36` e AGP `8.13.2`; Compose `1.13.0` exige `compileSdk 37` + AGP `9.1+`)
  - Media3 `1.11.1`, Ktor `3.1.3`, SQLDelight `2.4.1`, Coil `3.1.0`, Koin `4.2.2`, VLCJ `4.12.1` (Ktor `3.6.2` e Coil `3.7.0` puxam AARs com requisito de `compileSdk 37` / AGP `9.1+`)
  - `kotlinx-coroutines` `1.11.0`, `kotlinx-serialization` `1.13.0`, `kotlinx-datetime` `0.8.0`
- **Android:** `minSdk = 23`, `compileSdk = 36`, `targetSdk = 35`.

## Consequências
- Build rápido e estável em JDK 17 no Windows e no GitHub Actions (Linux + Windows).
- Migração futura para Gradle 9 / AGP 9 (`com.android.kotlin.multiplatform.library`) poderá ser feita de forma isolada quando todo o ecossistema KMP + SQLDelight suportar plenamente sem regressões.
