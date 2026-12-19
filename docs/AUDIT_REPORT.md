# Relatório de Auditoria

Data: 2026-12-19 | Escopo: repositório inteiro | Foco: tudo | Commit auditado: `9c575d0`

O que [REVISAO-2026-12-19.md](REVISAO-2026-12-19.md) já registra como pendente não se repete aqui.

## Resumo

| Severidade | Quantidade | Corrigidos |
|---|---|---|
| Crítica | 0 | 0 |
| Alta | 4 | 4 |
| Média | 6 | 6 |
| Baixa | 4 | 1 |

Verificações automáticas: testes 75 de 75 | lint do Android sem erro | dependências não auditadas (não há ferramenta
configurada) | segredos: nenhum no código nem no histórico (só as credenciais `teste` do painel simulado)

## Mapa do sistema

- **Entradas:** `MainActivity` (escolhe TV ou toque), `desktop/Main.kt`, teclado e controle remoto, servidor TCP/UDP
  do sync em rede local.
- **Fronteiras de confiança:** respostas do painel Xtream (JSON de terceiros), pacotes da rede local, link M3U colado.
- **Dados sensíveis:** conta Xtream e hash do PIN, no cofre (`SecretVault`); URLs de vídeo levam usuário e senha.
- **Fluxo principal:** painel → `XtreamClient` → `SXtreamSession.refreshCatalog` → SQLite → ViewModels → telas →
  `PlayerViewModel` → Media3 ou VLC.
- **Concorrência:** importação em segundo plano (uma por vez), telas lendo em WAL, player na thread principal.

## Achados

### [A-01] PIN não protegia filmes, séries nem canais abertos pela Busca ou pelo Início: Alta | Confirmado
- **Onde:** `PlayerViewModel.playLive/playMovie/playEpisode`; só a lista Ao vivo e o zapping conferiam o bloqueio.
- **Cenário:** PIN definido, "Bloquear adulto" ligado e "Ocultar bloqueados" desligado (padrão) → abrir um filme
  adulto pela grade, ou um canal adulto pela Busca → toca sem pedir nada.
- **Correção:** o bloqueio é conferido no player, por onde tudo passa; o PIN é pedido ali mesmo.
- **Status:** [x] corrigido em `fcfedf5`, com teste

### [A-02] Trocar o PIN ou desligar o bloqueio não pedia o PIN atual: Alta | Confirmado
- **Onde:** `SettingsViewModel.openCreatePinDialog` e `updateParental`.
- **Cenário:** "Proteger ajustes" desligado (padrão) → Avançado → "Alterar PIN" → define um novo sem saber o atual.
- **Correção:** com PIN definido, as duas ações pedem o atual. A seção Avançado protegida volta a fechar quando o
  desbloqueio vence.
- **Status:** [x] corrigido em `fcfedf5`, com teste

### [A-03] Vídeo voltava a tocar depois de sair do player: Alta | Confirmado pelo código
- **Onde:** `Media3PlayerController.scheduleRetry` + `pause()`; `VlcjPlayerController.pause()`.
- **Cenário no Android:** canal falha, nova tentativa agendada para 1,5 a 4,5 s, a pessoa sai → a tentativa prepara o
  vídeo com `playWhenReady = true` e o som toca sem tela. **No PC:** o `pause()` do vlcj alterna; ao sair ele era
  chamado duas vezes e a segunda retomava.
- **Correção:** `stop()` no contrato do player cancela a tentativa; tentativas respeitam a pausa; `setPause(true)`.
- **Status:** [x] corrigido em `fcfedf5` (teste no ViewModel; os controladores nativos não têm teste automático)

### [A-04] Saída do perfil infantil era livre mesmo com PIN: Alta | Confirmado
- **Onde:** `ProfilesViewModel.selectProfile`.
- **Cenário:** PIN definido, perfil infantil ativo → tocar no avatar → escolher o perfil adulto.
- **Correção:** sair do infantil para um perfil comum pede o PIN, quando há um. Sem PIN, nada muda.
- **Status:** [x] corrigido em `fcfedf5`, com teste

### [A-05] Conexão com o painel ficava aberta depois de sair do canal: Média | Confirmado
- **Cenário:** conta de 1 conexão, sair do canal só pausava → abrir em outro aparelho é recusado.
- **Correção:** sair usa `stop()`, que fecha a conexão.
- **Status:** [x] corrigido em `fcfedf5`

### [A-06] Filme recomeçava do zero ao cair no endereço alternativo após 401/403: Média | Confirmado
- **Onde:** `Media3PlayerController.handlePlaybackError`, que passava posição 0 ao endereço alternativo.
- **Status:** [x] corrigido em `fcfedf5`

### [A-07] Page Up/Page Down no PC trocava de canal com o player fechado: Média | Confirmado
- **Onde:** `desktop/Main.kt` lê `player.ui.value.isLive`, que continuava verdadeiro depois de sair.
- **Status:** [x] corrigido em `fcfedf5`, com teste

### [A-08] Página de erro do painel virava ficha vazia até fechar o app: Média | Confirmado
- **Cenário:** painel responde 200 com HTML em `get_series_info` → ficha sem episódios fica guardada em memória.
- **Correção:** resposta que não é JSON é erro, como já era no catálogo.
- **Status:** [x] corrigido em `fcfedf5`

### [A-09] PIN, limpeza de cache e gravação de progresso na thread da interface: Média | Confirmado
- **Cenário:** PBKDF2 de 150 mil iterações e apagar 30 mil itens congelam a tela de uma TV box; a gravação periódica
  do progresso esperava a transação do catálogo.
- **Status:** [x] corrigido em `fcfedf5`. Favoritar e a gravação final ao sair continuam na thread da interface (uma linha cada);
  só esperam de verdade se o painel renomear categorias naquele instante.

### [A-10] Busca no perfil infantil podia vir vazia com resultados existentes (B13 da revisão): Média | Confirmado
- **Correção:** busca 10 vezes mais itens quando há filtro e corta depois. Continua sendo um limite, não uma garantia.
- **Status:** [x] corrigido em `fcfedf5`

### [A-11] Porta do sync podia ficar presa se o app saísse durante a abertura do socket: Baixa | Provável
- **Status:** [x] corrigido em `fcfedf5`

### [A-12] Descoberta na rede local sem `MulticastLock`: Baixa | Possível
- **Cenário:** alguns aparelhos filtram broadcast com o Wi-Fi em economia → "Nenhum aparelho encontrado".
- **Status:** [ ] aberto: precisa de dois aparelhos na mesma rede para confirmar

### [A-13] Falha do Android Keystore parece "sem conta e sem PIN": Baixa | Possível
- **Onde:** `AndroidSecretVault.get` devolve `null` em qualquer falha; `loadParental` volta ao padrão, sem bloqueio.
- **Status:** [ ] aberto

### [A-14] Progresso gravado durante um sync pode ser trocado pelo anterior: Baixa | Confirmado pelo código
- **Cenário:** o sync tira a cópia local, troca com o par e regrava; o que foi salvo nesse intervalo se perde até a
  próxima gravação (10 s).
- **Status:** [ ] aberto: resolver junto com os marcadores de exclusão do sync (B18)

## Recomendações de ferramentas
- Auditoria de dependências do Gradle (OWASP Dependency-Check ou Dependabot no GitHub).
- ktlint e detekt no `verificarTudo` (já previstos no [REFACTOR_PLAN.md](REFACTOR_PLAN.md)).
- Teste instrumentado do Media3 com servidor que devolve 403 e depois 200.

## Fora de escopo
Organização e padronização estão no [REFACTOR_PLAN.md](REFACTOR_PLAN.md).
