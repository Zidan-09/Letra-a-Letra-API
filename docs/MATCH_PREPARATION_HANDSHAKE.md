# Match Preparation Handshake

## Contexto atual (pré-handshake)

Fluxo existente de matchmaking:

1. Clientes enviam `MATCHMAKING_GAME` (casual) / `RANKING_GAME` (ranking) por WebSocket.
2. `MatchmakingScheduler` (loop @Scheduled 10 ms) pareia dois jogadores da fila via `QueuePairProvider`.
3. `MatchmakingAssembler` cria o `Game`, enfileira `JoinGameActorCommand` para os dois e
   `StartMatchGameActorCommand` — que chama `Game.start(board)`: status `WAITING -> RUNNING`,
   gera `GameState` (com `turnEndsAt = now+45s`) e **inicia imediatamente** o `TurnTimeoutManager`.
4. `MatchmakingSender` envia `MATCHMAKING_GAME`/`RANKING_GAME` com status `FOUNDED` e os dados
   completos da partida para ambos. A partida já está "rodando" nesse instante.

### Mecanismos existentes relevantes

- **Atores por partida**: `GameActorManager` (mapa em memória) + `GameActor` com mailbox
  serializada (`ConcurrentLinkedQueue` + `AtomicBoolean`). Cada comando roda dentro de uma
  transação (`transactionExecutor`) e persiste via `SaveGame`. É o único mecanismo de
  concorrência do domínio — comandos da mesma partida nunca executam em paralelo.
- **Timeouts**: `DelayQueueTurnTimeoutManager` (fila de atraso + loop @Scheduled 10 ms),
  `ScheduledRoomTimeoutManager` (`ScheduledExecutorService`, 5 min) e `DisconnectManager`
  (`ScheduledExecutorService`, 60 s de grace period de desconexão, cancelado no reconnect).
- **Desconexão/reconexão**: `ParticipantDisconnectListener` → `DisconnectUseCase` marca o
  participante desconectado e agenda remoção em 60 s; `ParticipantReconnectListener` →
  `ReconnectUseCase` atualiza a sessão e cancela o timer. Funciona para qualquer status.
- **Persistência**: `JpaGameRepository.save` grava `status` (VARCHAR(50), sem CHECK) via
  stored procedure `sp_game_save`. O estado vivo da partida é em memória (`ConcurrentHashMap`
  de atores); não há suporte a múltiplas instâncias (fila, registry WS e atores são locais ao
  processo — ver `docs/REDIS_CACHE_PLAN.md` P9).

## Novo desenho

Novo estado `PREPARING` em `GameStatus` (conceitual: `WAITING_FOR_PLAYERS` = `WAITING`,
`IN_PROGRESS` = `RUNNING`, `CANCELLED` = `CANCELED`):

```
WAITING ──(pareamento)──▶ PREPARING ──(2× READY)──▶ RUNNING
                              │
                              └──(timeout 30s / leave / remoção por disconnect)──▶ CANCELED
```

- `MatchmakingAssembler`: passa a usar `PrepareMatchGameActorCommand` (cria o `GameState`
  mas **não** inicia o turno nem marca `RUNNING`), agenda o timeout de preparação (30 s) e
  envia a mensagem existente de partida encontrada (agora com `turnEndsAt = null` e
  `preparationDeadline`).
- `READY` (novo `MatchReadyWsRequest`, `{"type":"READY","gameId":"..."}`): validado pela
  autenticação da sessão WS (handshake), pelo `userId` da sessão e pela participação no jogo
  (`UserNotInGameException` se não pertence). Processado como `MarkPlayerReadyActorCommand`
  na mailbox do ator → idempotente. Quando o segundo jogador confirma, o mesmo comando
  transiciona atomicamente `PREPARING -> RUNNING`, registra `startedAt`, inicia o
  `TurnTimeoutManager` e o use case envia `START` para ambos.
- Timeout: `PreparationTimeoutManager` (port no domínio; impl. `ScheduledExecutorService`
  em Spring e Quarkus, mesmo padrão de `ScheduledRoomTimeoutManager`). Ao disparar, enfileira
  `CancelPreparationActorCommand`: se ainda `PREPARING`, marca `CANCELED`, libera os usuários
  (`leaveGame`) e notifica `PREPARATION_EXPIRED`. READY tardia após cancelamento/início é
  no-op (não lança erro, não altera estado).
- Desconexão durante `PREPARING`: grace period existente de 60 s é maior que os 30 s de
  preparação, logo o timeout de preparação vence e cancela a partida. Reconexão antes dos
  30 s preserva o estado (participante e prontidão intactos). Saída explícita
  (`LEFT_GAME`) durante `PREPARING` cancela a partida e notifica o adversário.

### Concorrência

Todas as transições passam pela mailbox serializada do `GameActor` da partida: READY,
timeout, leave e remoção por desconexão são comandos sequenciais. A transição para `RUNNING`
ocorre dentro de um único comando e só a partir de `PREPARING` — portanto acontece no máximo
uma vez, mesmo com READYs simultâneos, timeout concorrente ou workers concorrentes. O estado
persistido é gravado pelo `SaveGame` do ator a cada comando, consistente com a memória.

### Persistência

Nenhuma migração: `status` é `VARCHAR(50)` livre, então `PREPARING` é aceito. Prontidão e
deadline vivem no agregado `Game` em memória (mesmo regime dos demais estados de partida,
que já não sobrevivem a restart/múltiplas instâncias). Uma partida em `PREPARING` perdida por
restart simplesmente não é recuperada — comportamento idêntico ao de uma partida `RUNNING`.

## Protocolo WebSocket

```
READY (cliente → servidor):
  {"type":"READY","gameId":"<uuid>"}

MATCHMAKING_GAME / RANKING_GAME (servidor → ambos, ao parear) — inalterado, acrescido de:
  {"event":"MATCHMAKING_GAME","status":"FOUNDED","turnEndsAt":null,
   "preparationDeadline":"<ISO-8601>","gameId":"<uuid>","data":{...}}

START (servidor → ambos, após os 2 READY):
  {"event":"START","gameId":"<uuid>","startAt":"<ISO-8601>"}   // instante oficial de início

PREPARATION_EXPIRED (servidor → ambos, timeout/cancelamento na preparação):
  {"event":"PREPARATION_EXPIRED","gameId":"<uuid>","reason":"TIMEOUT"}
```

## Estado da implementação e pendências

Implementado e validado (branch `feature/match-preparation-handshake`, sem commit/push
até a separação em commits convencionais):

- Domínio (`lal-core`): `Preparation`, estado `PREPARING`, comandos de ator
  `PrepareMatchGameActorCommand`/`MarkPlayerReadyActorCommand`/`CancelPreparationActorCommand`,
  use cases `MarkPlayerReadyUseCase`/`CancelPreparationUseCase` e suporte a `PREPARING` em
  leave/remoção por desconexão. `StartMatchGameActorCommand` mantido apenas como comando
  legado `@Deprecated` que delega para o novo fluxo.
- Infraestrutura (Spring `api` e Quarkus `api-quarkus`): handler/mapper de `READY`,
  `ScheduledPreparationTimeoutManager`, `MatchPreparationNotifier`, DTOs de `START`/
  `PREPARATION_EXPIRED`, `FOUNDED` com `preparationDeadline`, registro de reflexão nativa.
- Testes unitários: domínio, comandos de ator, use cases, handler/mapper WS, scheduler de
  timeout e registro de subtipos WS.
- E2E (`tools/`): `tools/flows/match-preparation.flow.js` com 8 cenários (READY bilateral/
  duplicado/tardio → `START` único; corrida de READY; timeout → `PREPARATION_EXPIRED`;
  jogada em `PREPARING` rejeitada; desconexão/reconexão preservando READY; `LEFT_GAME` →
  `CANCELED`; READY de terceiro rejeitado; nova fila após encerramento). Flows existentes
  atualizados para enviar `READY` e aguardar `START` (`matchmaking`, `ranking`, `game-match`,
  `turn`, seed, `leftOnMatch`, bot). Validação local contra Spring + Postgres/Redis/MailHog em
  Docker: cenários novos 8/8 e flows `matchmaking`/`ranking`/`game-match`/`turn` aprovados.
  Testes unitários alvo verdes; build `lal-core`/`api` SUCCESS.

### Pendente / incompleto

- **Fluxo real com dois clientes em staging** (incluindo o caminho Quarkus de produção com
  imagem nativa) ainda não validado; a validação E2E foi feita apenas contra o Spring local.
- **Corrida READY × timeout na borda de 30s sob carga**: garantida por construção (mailbox
  serializada do ator), mas sem teste dedicado de estresse concorrente.
- **Handshake via `RANKING_GAME`**: código espelhado e flow atualizado, porém sem cenário E2E
  específico de timeout/reconexão em ranking (os 8 cenários cobrem matchmaking casual).
- **Reconexão após timeout/cancelamento**: READY tardio é no-op (coberto no cenário de
  timeout), mas não há cenário E2E de reconectar depois que a partida já foi cancelada.
- **Restart/multi-instância durante `PREPARING`**: estado vive em memória, como já ocorria
  com `RUNNING`; partida em preparação perdida por restart não é recuperada (limitação
  arquitetural pré-existente, não introduzida por esta mudança).
- **Suítes Quarkus `@QuarkusTest` com DevServices**: 2 erros pré-existentes
  (`ErrorContractTest`, `RateLimitContractTest`) por ausência de Docker/datasource — não são
  regressão desta mudança, mas seguem sem rodar localmente.
- **Pré-existentes fora do escopo**: `Dockerfile` com marcadores de conflito de merge
  (`<<<<<<< HEAD`) quebrando `docker compose build app`; serviço `redis` do compose inválido
  com `REDIS_PASSWORD` vazio.

