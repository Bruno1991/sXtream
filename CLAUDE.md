# CLAUDE.md — sXtream (Kotlin Multiplatform)

Guia técnico vivo do repositório, atualizado a cada fase.

## Comandos principais (Windows PowerShell)

Defina `JAVA_HOME` para JDK 17 (`C:\dev\jdk-17.0.2`) antes de rodar o Gradle:

```powershell
$env:JAVA_HOME = "C:\dev\jdk-17.0.2"
.\gradlew.bat verificarTudo                 # testes + build Android Debug + compilação Desktop
.\gradlew.bat :core:common:desktopTest      # testes unitários KMP comuns
.\gradlew.bat :tools:mock-xtream:test       # testes do painel simulado Ktor
.\gradlew.bat :tools:mock-xtream:run        # sobe mock-xtream em http://127.0.0.1:8790
.\gradlew.bat :apps:desktop:run             # abre o app Desktop
.\gradlew.bat :apps:android:assembleDebug   # gera APK debug
.\gradlew.bat :apps:android:assemblePrevia  # APK otimizado como o de release, com a chave de debug
```

## Arquitetura resumida
- `build-logic/`: convention plugins (`sxtream.kmp.library`, `sxtream.android.app`, `sxtream.desktop.app`, `sxtream.compose`, `sxtream.test`).
- `core/*`: domínio puro, utilitários (`redact`, `AppClock`, `AppResult`), cliente Xtream, banco SQLDelight, EPG, segurança, controle parental, player, modelo de sync e atualização.
- `feature/*`: ViewModels multiplataforma e casos de uso (**sem Compose**).
- `ui/design`: tema, ícones (`SxIcons`, desenhados no projeto) e avatares.
- `ui/adaptive`: telas Compose Multiplatform para toque e mouse. Abas Início, Ao vivo, Filmes, Séries e Conta: barra
  inferior no celular, trilho lateral nas telas largas. A organização segue a de um app de referência escolhido pelo
  usuário; nenhum código, ícone, imagem ou marca de terceiros entra no repositório.
- `ui/tv`: telas exclusivas em **Compose for TV** (`androidx.tv.material3`), somente Android.
- `apps/android` e `apps/desktop`: pontos de entrada e integrações nativas.
- `tools/mock-xtream`: servidor Ktor simulado para desenvolvimento e testes.

## Regras de dependência (obrigatórias)
1. `core/*` **nunca** depende de `feature/*` nem de `ui/*`.
2. `feature/*` **nunca** importa Compose (`ui/*` ou `compose.*`).
3. `ui/*` **nunca** acessa rede ou banco diretamente — apenas ViewModels (`feature/*`).
4. `apps/android` não pode depender de Google Play Services (compatibilidade com Fire Stick).

## Regras de segurança (obrigatórias)
- Nunca registrar, exibir em erro ou commitar credenciais Xtream, PINs ou chaves de assinatura.
- Toda string que pode conter URL do painel deve passar por `redact()` (`core/common`).
- `allowBackup="false"` e `data_extraction_rules.xml` excluindo todos os domínios no Android.
- Segredos de assinatura ficam apenas em `C:\dev\.env` (nunca dentro do repositório).

## Armadilhas registradas
- **Gradle 8.14.3 + AGP 8.13.2 + JDK 17:** escolhido na Fase 0 (ADR 0001) para manter compatibilidade total com `androidTarget()`, Compose Multiplatform `1.10.3`, SQLDelight `2.4.1` e JDK 17 sem quebras de plugins Gradle 9.
- **FTS4 no Android API 23:** escolhido no SQLDelight (ADR 0002) porque Android 6–8 em TV Boxes nem sempre trazem FTS5 compilado no SQLite nativo.
- **Avatares em Compose Resources:** os 9 PNGs em `ui/design/src/commonMain/composeResources/drawable/` usam `snake_case` (`avatar_*.png`) e correspondem ao enum `AvatarId` em `core/model` (`AvatarImage` em `ui/design`).
- **Foco D-pad na TV:** `CenterLockedBringIntoViewSpec` + `dpadRepeatThrottle` (~100 ms) + `focusRestorer()` em `ui/tv/TvFocus.kt` garantem rolagem centralizada subindo/descendo sem saltos em TV Box e Fire Stick.
- **Cor do texto na TV:** a `Surface` de `androidx.tv.material3` só informa a cor ao `Text` do próprio pacote; com o `Text` do Material comum sai preto no escuro. `TvButton` e `TvCardSurface` já fazem a ponte: use-os.
- **Foco na TV:** toda tela nova põe `Modifier.initialFocus()` no item principal (senão o primeiro OK só acende um item), diálogo é `TvDialog` (camada por cima deixa o controle passear atrás) e campo de texto é `TvTextField` (Cima/Baixo saem do campo). Área de fundo focável atrás de botões faz Voltar parar nela.
- **Testar a TV no emulador de celular:** o app escolhe a interface de TV quando falta o recurso `touchscreen`. Com `adb root`, montar por cima de `/vendor/etc/permissions` uma cópia sem essas linhas (`mount -o bind`), depois `stop; start`.
- **Catálogo permanente:** abre sempre do banco, sem validade; após 6 h confere o painel em segundo plano
  (`SXtreamSession.refreshInBackground`) e `CatalogStore.syncMediaItems` grava só a diferença. O protocolo Xtream não
  tem consulta incremental: a lista é baixada inteira, por isso a conferência automática não roda em rede tarifada.
  Telas novas que listam catálogo herdam de `CatalogViewModel` e chamam `vm.load()` e depois `vm.keepUpdated()`.
- **Fluidez se mede na prévia:** Compose em APK debug engasga muito mais. Use `assemblePrevia` (não depurável, R8) para
  testar no aparelho e medir com `dumpsys gfxinfo`; instala por cima do debug, pois a assinatura é a mesma.
- **Só a categoria aberta é lida do banco:** `openCatalog` devolve as categorias e `categoryItems` os itens. Na visão
  "Todos" de filmes/séries, `CategoryGridViewModel` pagina via `SXtreamSession.catalogPage` (`LIMIT`/`OFFSET`, 120 por
  página) em vez de carregar o catálogo inteiro (`loadCatalog`).
- **Categorias Ao Vivo unificadas por qualidade/codec:** `mergeLiveCategories` (`core/xtream/TextCleaner.kt`) agrupa
  subdiretórios duplicados por qualidade/codec ou prefixo (ex.: `Canais | SBT`, `SBT H264`, `SBT H265`, `SBT Full HD`
  → `SBT`) e preserva/herda a tag de qualidade (`HD`, `Full HD`, `4K`, `H264`, `H265`) no nome de cada canal.
- **API DezPila (CRD Hub) e failover multi-DNS:** `DezPilaApiClient` (`core/xtream`) oferece login por CPF/CNPJ,
  resolução automática de DNS principal/reserva e pareamento por Código QR (sem downgrade HTTPS→HTTP); `XtreamClient`
  rotaciona automaticamente para `Account.backupServers` em falhas de rede/timeout.
- **Busca FTS com `CROSS JOIN`:** com `INNER JOIN` o SQLite varre os itens e repete o `MATCH` em cada um (segundos).
- **Bloqueio por PIN é conferido no player** (`PlayerViewModel.heldByPin`), por onde tudo toca; a tela não precisa
  conferir. Ao sair use `stop()`, que fecha a conexão: há painéis que só aceitam uma.
- **Sincronização também com o Kodi:** o add-on `s_Xtream_Addon` implementa o protocolo v3 em Python. Mudar `SyncCrypto`,
  `LanSyncEngine` ou `SyncSnapshot` exige mudar `app/lan_sync.py` lá; `KodiInteropTest` guarda o
  vetor comum. Campo novo no `SyncSnapshot` precisa de valor padrão, para as versões antigas continuarem lendo.
  O servidor não entra na chave: a mesma conta chega por DNS diferentes.
- **Favorito removido deixa registro** (`favorite_removed|perfil|item` em `cache_meta`): sem ele a sincronização o traria
  de volta. Apague favorito por `UserDataStore`, nunca direto na consulta.
- **Favoritos e progresso por conta, perfis em comum:** `UserDataStore.accountScope` separa as contas em `profile_id`
  (`main` na primeira, `c2:main` na segunda), sem migração. Quem decide o escopo é `AccountScopes`, com a mesma regra
  do add-on; consulta nova nessas tabelas passa por `scoped()`.
- **Um cartão por canal ao vivo:** `groupLiveChannels` (`core/xtream/LiveVariants.kt`) junta as qualidades do canal e
  escolhe a que toca pelo limite de qualidade e de internet. Mesma regra do add-on (`domain/live_channels.py`): mude nos
  dois. Favorito vale para o canal inteiro; o que está gravado é a transmissão escolhida.
- **Guia completo:** `LiveGuide` baixa a grade da Claro TV+ (16 MB) e, se falhar, o XMLTV do painel; o guia curto cobre o
  resto. Sozinho, só em rede sem cobrança. Fica em `epg_entity` com o prefixo `guia:`, sem migração. Nomes em
  `ChannelNames.kt` e `ChannelAliases.kt` espelham o `normalizer.py` do add-on. **Teste nunca chama a Claro de verdade:**
  passe `GuideSource(claroUrl = "http://127.0.0.1:9")` à sessão.
- **Backup dos favoritos:** `FavoritesBackup` usa o formato do `app/backup.py` do add-on; um abre o arquivo do outro.
- **Android 6 e 7 (sem desugaring):** `java.time`, `java.util.Base64` e `PBKDF2WithHmacSHA256` não existem lá. Use
  `kotlin.io.encoding.Base64` e `Pbkdf2`.
- **Segurar OK na TV:** o diálogo aberto com a tecla apertada recebe o resto dela. O `TvDialog` ignora o OK até um toque
  novo. `input keyevent --longpress` não mostra o problema; teste com `sendevent`.
- **Trabalho demorado iniciado por botão** roda no escopo do ViewModel, não no da tela: trocar de aba cancelaria.
- **Edição sem `.sqm`:** o banco ainda não tem migrações. Mudar tabela exige a primeira migração, senão quem já tem o
  app perde perfis e favoritos.

## Status real (revisão de 19/12/2026)
As fases 0–5 foram implementadas pelo Gemini em 17/12/2026 **sem as aprovações e verificações exigidas** pela
especificação (`PROMPT-sXtream-kotlin.md`, fora do git). Nenhuma fase está "validada". O que falta e o que
diverge está em `docs/REVISAO-2026-12-19.md`; o plano de padronização em `docs/REFACTOR_PLAN.md` e a limpeza em
`docs/LEGACY_AUDIT.md`. A auditoria de bugs e segurança está em `docs/AUDIT_REPORT.md`. Não marque fase como concluída sem evidência (testes, aparelho) e OK do usuário.

- Existe: core (cliente Xtream, parse, banco, PIN, parental, cofres), ViewModels, telas TV e adaptativas, player
  Media3 (Android) e VLCJ (Desktop; exige VLC 64-bit instalado), sync em LAN simplificado.
- Divergências principais: sync sem pareamento ECDH/SAS, HLC nem tombstone (chave derivada da conta Xtream);
  navegação manual em vez de Navigation Compose; sem PiP, MediaSession nem MSI
  publicado.
- O player híbrido JavaFX que o Gemini deixou sem commit foi arquivado na branch local
  `arquivo/gemini-player-javafx` e não está na `main`.

## Release e atualização do app
- Só com OK do usuário. Suba `versionName` em `gradle.properties`, faça o commit e rode
  `python scripts/publicar.py "o que mudou"`: testes, APK e manifesto assinados, tag `vX.Y.Z`, push e Release com
  `sXtream.apk`, `app_manifest.json` e `app_manifest.json.sig`. `--so-gerar` deixa os arquivos em `build/release` para
  testar antes. Nunca publicar APK debug.
- **Atualização, mesmo método do sFoto:** `core/update` lê o manifesto da última Release, confere a assinatura ECDSA
  com `config/manifest_public_key.txt`, baixa com retomada e SHA-256 e entrega ao instalador (`apps/android`, pacote
  `update`). Ao abrir, em qualquer internet; a cada 6 h (`UpdateWorker`), só em Wi-Fi ou cabo sem cobrança. Só no APK de
  release: prévia e debug têm outra assinatura. O aviso e o botão de atualizar aparecem tanto na **tela de login**
  (antes de autenticar, em Celular e TV) quanto na aba Conta e em Configurações na TV.
- Chaves em `C:\dev\.secrets`: `sxtream-release.jks` (APK, variáveis `SXTREAM_*` do `.env`) e
  `sxtream-manifest-signing.pem` (manifesto). Perder a primeira impede instalar por cima; perder a segunda impede o
  aviso de atualização.
- As v1.0.0 a 1.0.2 são APK debug: para instalar a 1.1.0 é preciso desinstalar antes.
- **Ícones:** `scripts/generate-icons.py`. Banner 16:9 (`drawable-*/banner`) para Android TV; ícone 16:9 em
  `drawable-television-*/ic_launcher`, com o nome dentro do quadrado central, porque o Fire TV pode usar o ícone no lugar
  do banner e cortá-lo. Ícone em `drawable`, não em `mipmap` (relato de ícone sumido no Fire OS 7).
