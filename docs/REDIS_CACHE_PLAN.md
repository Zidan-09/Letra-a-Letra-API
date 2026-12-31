# Plano de Implementação — Redis como Camada de Cache

> **Natureza deste documento:** planejamento técnico e análise arquitetural.
> Nenhuma implementação foi feita: este arquivo é o único artefato desta etapa.
> Todas as afirmações sobre a aplicação foram derivadas da leitura do código-fonte
> atual (módulos `lal-core`, `api-quarkus` e `api`), dos `pom.xml`, de
> `application.properties`, dos Dockerfiles/Composes e dos relatórios em `docs/`
> (Fases 10–13). Onde o código não permite concluir, o item está marcado como
> **PENDÊNCIA** e deve ser confirmado antes da fase correspondente.

| Campo | Valor |
|---|---|
| Data da análise | 2026-12-31 |
| Escopo analisado | `lal-core` (domínio+aplicação), `api-quarkus` (Quarkus 3.20.3, produção Native), `api` (Spring Boot 4.1.2, legado/rollback) |
| Banco | PostgreSQL 16, Hibernate ORM (`ddl=validate`), EntityManager/JPQL + JDBC com stored procedures `sp_*` |
| Cache atual | **Inexistente.** Não há Redis, Caffeine `@Cacheable` nem 2nd-level cache do Hibernate no classpath (`api-quarkus/pom.xml`, `api/pom.xml`) |
| Objetivo da 1ª implementação | Reduzir consultas repetidas e baratas-de-ler/caras-de-repetir, **sem** alterar semântica de segurança nem introduzir cache em dado de gameplay em tempo real |

---

## 1. Diagnóstico da arquitetura atual

### 1.1 Módulos e runtimes

| Módulo | Papel | Evidência |
|---|---|---|
| `lal-core` | Domínio + aplicação compartilhados (features, casos de uso, portas). **Sem dependência de framework** (só SLF4J) | `lal-core/pom.xml` |
| `api-quarkus` | **Runtime de produção** — Quarkus 3.20.3 LTS, Java 21, RESTEasy Reactive, websockets-next, Hibernate ORM, Agroal, Narayana JTA, SmallRye Scheduler/Mailer, build **Native musl-static** | `api-quarkus/pom.xml`, `Dockerfile`, `readme.md` |
| `api` | Spring Boot 4.1.2 legado, mantido como referência/rollback até o fim da estabilização | `api/pom.xml`, `readme.md` |

Implicação direta para o cache: **a implementação deve nascer em `api-quarkus`**.
Se um dia o rollback para Spring for necessário, o cache simplesmente não existirá
nesse runtime (o código continua correto, apenas sem a otimização) — desde que o
contrato de cache viva como porta no `lal-core` e a implementação Redis viva só no
Quarkus. Decisão sobre paridade Spring×Quarkus: **PENDÊNCIA D1** (§13).

### 1.2 Organização (Feature First + Clean Architecture)

```
lal-core/src/main/java/com/letraaletra/api/
├── features/<feature>/            # 18 features: admin, audit, friend, game, inventory,
│   │                              # items, levels, matchmaking, offers, participant,
│   │                              # player, queue, ranking, reward, shop, ticket,
│   │                              # transaction, user
│   ├── domain/                    # entidades, VOs, exceções, interfaces de repositório
│   └── application/               # usecase/*UseCase, input/*Input, output/*Output, port/
└── shared/                        # application/port (UseCase, AdminChecker,
                                   # TransactionalExecutorService...), domain de segurança

api-quarkus/.../features/<feature>/infrastructure/
├── controller/*Resource.java      # JAX-RS fino: mapper → UseCase<I,O> → ApiResponseHandler
├── config/*Config.java            # CDI @Produces: new TransactionalUseCase<>(new XxxUseCase(...), transactions)
├── persistence/postgres/adapter/Jpa*Repository.java   # EntityManager/JPQL + JDBC sp_* com fallback
├── persistence/memory/            # filas, atores de jogo, temas (estado em RAM da JVM)
└── service/, scheduler/, websocket/
api-quarkus/.../shared/infrastructure/   # JwtAuthenticationMechanism, filtros,
                                         # websocket kernel, TransactionExecutor, AfterCommitRunner
```

Regras vigentes (AGENTS.md + teste `SharedArchitectureIsolationTest`):
`infrastructure → application → domain`; `shared` não importa `features.*`;
casos de uso dependem só de interfaces (repositórios/portas).

**Consequência para o design do cache (§7):** nenhum código Redis pode entrar no
`lal-core` além de uma interface de porta; todo o restante é infraestrutura do
`api-quarkus`. Os pontos de extensão naturais já existem: os `*Config.java`
(decoradores de caso de uso) e os adaptadores `Jpa*Repository`.

### 1.3 Persistência e custo real das consultas

- PostgreSQL 16 (dev/prod), schema validado pelo Hibernate (`validate`), DDL em
  `docker/postgres/*.sql` (tabelas + functions/procedures `sp_user_*`, `sp_offer_*`,
  `sp_level_*`, índices).
- Padrão dos adaptadores Quarkus (opção B da migração): **tenta a stored procedure
  via JDBC (Agroal); se a procedure não existir (SQLState 42883/42P01/42501),
  cai para JPQL equivalente**. Há helpers repetidos (`isProcedureMissing`).
- Pool de conexões: **nenhuma propriedade `quarkus.datasource.*pool*` explícita**
  em `api-quarkus/src/main/resources/application.properties` → vale o default do
  Agroal. **PENDÊNCIA C2** (§12.3): confirmar tamanho do pool em produção, porque
  ele é o teto real de concorrência leitores×Postgres e muda a conta de benefício.
- Não há profiling de SQL em produção (bind parameters desligados em prod).

### 1.4 Autenticação — o custo transversal mais importante

Fluxo por requisição HTTP autenticada (`JwtAuthenticationMechanism`, proactive):

1. Parse/validação do JWT HS256 (`jjwt`, 15 min em prod).
2. `RolePrincipalResolver.resolve()` **consulta o Postgres em toda requisição**:
   - `UserPrincipalResolver`: `userRepository.find(id)` (procedure `sp_user_find_by_id`
     com JOIN stats+wallet+ban, **mais** uma query separada de efeitos ativos em
     `attachEffects`) → verifica `isBanned()` e `tokenVersion == token.tokenVersion`.
   - `AdminPrincipalResolver`: `adminRepository.find(id)` → verifica `tokenVersion`.
3. Em casos de uso administrativos, `CheckIfIsAdminService.check()` (porta
   `AdminChecker`) **carrega o `Admin` de novo** do banco para avaliar
   `permissions.can(key, action)` — granular por `PermissionKey`
   (USER, LOGS, ADMIN, ITEMS, GAME, LEVELS, OFFERS, TRANSACTIONS, AUDIT, TICKET)
   com ações VIEW/CREATE/EDIT/DELETE/TOGGLE.

Ou seja: **toda requisição autenticada paga ≥1 ida ao Postgres só para se
autenticar**, e requisições admin pagam ≥2. Com 1.000 usuários simultâneos
fazendo polling (loja, perfil, inventário, amigos), esse custo é multiplicado
pela frequência de polling, não pelo tamanho dos dados.

Refresh tokens são opacos, com rotação e sessão única por usuário persistida em
`user_session` (`currentTokenHash`/`previousTokenHash`, texto de recuperação 5 min,
lock pessimista `PESSIMISTIC_WRITE` em `findByUserIdForUpdate`/`findByTokenHashForUpdate`).

> **Leitura estratégica:** cachear o *snapshot do principal* (identidade + flags de
> segurança + `tokenVersion`) é o maior ganho transversal possível — mas é também
> a única proposta deste plano que mexe com segurança. Por isso ela fica para a
> Fase 3, atrás de uma barreira explícita de invalidação (§6.3), e **nunca** pode
> cachear `passwordHash`, `googleId` ou a entidade `User` completa.

### 1.5 Inventário de endpoints e quem lê o quê

Leitura feita sobre os `*Resource.java` do Quarkus (226 anotações JAX-RS) e os
controllers Spring equivalentes. A API HTTP tem ~55 rotas em 13 resources:

| Grupo | Rotas (Quarkus) | Fonte de dados real |
|---|---|---|
| Usuário | `POST /user`, `POST /user/auth[/google\|/refresh\|/logout\|/forgot-password\|…]`, `GET /user/me`, `PATCH /user/nickname`, `GET /user`, `GET /user/username/{username}`, `GET /user/transactions`, admin: `PATCH /user/{id}/ban\|unban\|grant-reward\|wallet/revoke` | Postgres (procedures/JPQL) |
| Inventário | `GET /user/items`, `GET /user/{userId}/items`, `POST /user/items/{itemId}/consume\|equip`, `DELETE /user/items/{itemId}` | Postgres + resolve cada `Item` |
| Itens (admin) | `POST/PUT/GET /admin/items[/{id}]`, `PATCH …/enable\|disable`, `DELETE …/{id}` | Postgres (`item`) + storage R2/local |
| Jogo (HTTP) | `GET /game`, `GET /game/public`, `GET /game/active`, `GET /game/code/{code}`, `GET /game/active/room-name/{roomName}` | **RAM da JVM** — `InMemoryGameQueryService` sobre `GameActorManager` (atores em `ConcurrentHashMap`) |
| Níveis | `GET /level`, `GET /level/{id}`, `GET /level/value/{value}`, `POST /level`, `PUT /level/{id}` | Postgres (`sp_level_*` + `level_reward`) |
| Ofertas/Loja | `GET /offer[/{id}]`, `GET /shop/offers`, `POST /shop/offers/{id}/buy`, CRUD admin em `/offer` | Postgres (`sp_offer_*`, `sp_buy_offer`, `offer_reward`) |
| Amigos | `GET /friend[/pending[/sent]]`, `POST /friend/request`, `PATCH /friend/accept\|reject\|remove\|cancel` | Postgres (`friend`) + usuários + equipados |
| Transações | `GET /transaction[/{id}\|/user/{userId}\|/user/username/{username}]`, `GET /user/transactions` | Postgres (JOIN 4 tabelas derivando `referenceName`) |
| Tickets | `POST /ticket`, `GET /ticket/my`, `GET /ticket/{id}`, admin: `GET /admin/ticket…`, `PATCH /admin/ticket/{id}/resolve` | Postgres (SQL nativo + JOIN user/admin) |
| Admin | `POST /admin`, `POST /admin/auth…`, `GET /admin[/me\|/email/{email}]`, `PUT/DELETE /admin/{id}`, `PATCH /admin/activate` | Postgres |
| Auditoria/Logs | `GET /admin/audit…`, `GET /admin/logs/…` | Postgres (`audit_event`) / **filesystem** (`logs/`) |
| Transversal | `GET /actuator/health` (corpo fixo `UP`), probes `__security-probe`, `__error-probe` | — |

### 1.6 WebSocket e estado em memória (fora do escopo de cache HTTP)

- Kernel próprio (`MainWebSocketEndpoint`, `WsRequestRouter`, `RoomRequestHandler`,
  registry em memória com sessão única por usuário, `AfterCommitRunner` para
  side-effects pós-commit — padrão que este plano reutiliza para invalidação).
- Salas/partidas: actor model por `Game` (`GameActorManager`, mailbox serializada);
  gameplay (`player`), matchmaking e ranking rodam com schedulers de 10 ms sobre
  estado **em memória da JVM** (filas `InMemoryQueueRepository`, atores, temas de
  `resources/data/themes.json` já carregados em `ConcurrentHashMap`).
- `/ws/admin`: streaming de métricas a cada 1 s (`MetricsScheduler` →
  `GetApplicationStatusService` → `countUsers()` no Postgres + contadores em RAM).
- `OfferExpirationScheduler`: a cada 60 s expira ofertas no Postgres
  (`expireOffers()` bulk JPQL) — **é um escritor periódico do catálogo** e precisa
  invalidar o cache da loja.

> **Limite honesto do Redis neste plano:** cache-aside HTTP **não** resolve a
> escalabilidade horizontal do gameplay. Atores de sala, filas de matchmaking e o
> registry WS são estado local de processo; mover isso para Redis (pub/sub,
> estruturas compartilhadas) é um projeto distinto e muito maior. Este plano cobre
> apenas o alívio do Postgres nas leituras HTTP. Ver §13, Decisão R4.

### 1.7 Infraestrutura atual

| Aspecto | Dev (`docker-compose.yml`) | Prod (`docker-compose.prod.yml`) |
|---|---|---|
| Postgres | `postgres:16`, porta 5432 publicada, volume, healthcheck | `postgres:16`, **sem porta no host** (rede interna), `restart: unless-stopped` |
| Mail | MailHog local | SMTP Gmail |
| App | build local, `8080:8080`, env `.env.dev` | imagem Native `letra-a-letra-api:2.0.4` importada (`docker load`), **sem porta publicada** — exposta só via `api-nginx` na rede externa `proxy`, `expose: 8080` |
| Redis | **não existe** | **não existe** |

Padrões a preservar ao adicionar o Redis (§9): serviço **sem porta no host em
produção**, healthcheck, `env_file`, rede interna do compose, segredos só via `.env`.

### 1.8 Observabilidade atual (relevante para medir o cache)

- **Não há Micrometer/Prometheus no Quarkus** (`MeterCheckerImp` resolve gauges
  via MXBeans; o comentário no código confirma a ausência de `quarkus-micrometer`).
- `/actuator/health` é um resource próprio com corpo fixo — não reflete dependências.
- Logs estruturados com MDC por operação (`MdcOperationContext`, categorias
  `AUDIT_ADMIN`/`AUDIT_GAME`); console admin recebe métricas por WS a cada 1 s.
- Benchmarks existentes: `tools/benchmark/bench-phase10.mjs` + relatório
  `docs/benchmark/FASE-10-REPORT.md` (mix sequencial de leitura ~728 req/s e
  P99 2,69 ms no Quarkus JVM, **sequencial, DB local, sem concorrência real**).

> **PENDÊNCIA M1:** não existem métricas de produção por endpoint (frequência,
> latência, SQLs/requisição). Toda priorização deste plano é derivada de leitura
> de código (nº de queries por caso de uso) + natureza do dado. A Fase 0 do plano
> existe justamente para medir antes de otimizar.

---

## 2. Problemas identificados

| # | Problema | Evidência no código |
|---|---|---|
| P1 | **Autenticação bate no Postgres em toda requisição** (JOIN de 3 tabelas + query de efeitos; admin bate 2×) | `UserPrincipalResolver`, `AdminPrincipalResolver`, `CheckIfIsAdminService` |
| P2 | **`GET /user/me` paga a query completa do agregado `User` + inventário + 1 query de `Item` por item possuído** (N+1) | `GetMyProfileUseCase` → `UserEquippedItemsService.equipped()` (`findItemsByOwner` + `itemRepository.findById` por item) |
| P3 | **`GET /user/items` tem N+1 estrutural**: carrega todos os `UserItem` do dono e resolve cada `Item` via `ItemLookup.getById` antes de filtrar em memória | `GetUserItemsUseCase` (map+filter em memória) |
| P4 | **Listas de amigos são as mais caras**: página de amizades + `findUsersById` + `equippedFor` por amigo (= inventário + N `Item`s por amigo) | `GetFriendListUseCase`, `GetFriendPendingRequestsUseCase` |
| P5 | **Catálogos compartilhados são relidos do-zero por todos os usuários**: ofertas ativas da loja (`sp_offer_find_active`), níveis e seus rewards, definições de item. Dado muda raramente (escrita admin) e é lido por todos | `GetActiveOffersUseCase` (`execute(null)` — idêntico para qualquer chamador), `JpaOfferRepository`, `JpaLevelRepository`, `JpaItemRepository` |
| P6 | **Listagens paginadas repetem query de dados + `COUNT(*)`** com os mesmos parâmetros (transações, tickets, usuários, ofertas admin) | `pageDetails(...)` em `JpaTransactionRepository`/`JpaTicketRepository`; `paged(...)` em `JpaUserRepository` |
| P7 | **Procedures `sp_*` + fallback EM dobram o custo de leitura fria** quando a procedure está ausente (exceção + segunda query); sem cache, todo miss paga esse caminho | `isProcedureMissing` nos adaptadores de user/offer/level |
| P8 | **Escritores invisíveis ao cache ingênuo**: compra (`sp_buy_offer` debita carteira, concede itens e grava transações **dentro do Postgres**, fora da camada JPA), grants/revokes admin, fim de partida atualizando stats, scheduler de expiração de ofertas a cada 60 s | `ShopPurchaseAdapter`, `BuyOfferUseCase`, `GrantUserRewardUseCase`, `RevokeUserWalletUseCase`, `OfferExpirationScheduler`, `UpdateStatsService` |
| P9 | **Estado de jogo/fila/WS é local ao processo** — impede múltiplas instâncias hoje, independentemente de cache | `GameActorManager`, `InMemoryQueueRepository`, `InMemoryWsConnectionRegistry` |
| P10 | **Sem telemetria de cache/endpoint**, não há como provar ganho nem detectar regressão de latência sem medir antes/depois | ausência de micrometer (§1.8) |

---

## 3. Oportunidades de cache — análise por operação

Critério de inclusão (todos devem valer): (a) leitura repetida, (b) payload
estável entre escritas, (c) invalidação enumerável além do TTL, (d) serialização
simples e segura. Critério de exclusão: dado autoritativo de sessão/segurança,
estado efêmero de partida, ou payload cuja autorização depende do chamador e não
possa ser revalidada antes do hit.

### 3.1 Catálogos compartilhados (o melhor custo-benefício)

**`GET /shop/offers`** — `GetActiveOffersUseCase.execute(null)` devolve
`List<Offer>` com rewards. Idêntico para os 1.000 usuários; muda só quando admin
cria/edita/ativa/desativa/apaga oferta ou o scheduler expira ofertas (60 s).
Custo hoje: 1 chamada de procedure por requisição por usuário — em polling de
loja é a query mais repetida da aplicação. Risco de stale baixo: a compra
revalida tudo no Postgres (`sp_buy_offer` falha se a oferta estiver inativa/
expirada), então servir catálogo com segundos de atraso **não** vende oferta
inválida — apenas pode mostrar por instantes uma oferta que a compra recusará.
Benefício: elimina ~100% dessas queries entre escritas.

**`GET /level`, `/level/{id}`, `/level/value/{value}`** — catálogo de níveis com
rewards, lido por todos, escrito só por admin (`CreateLevelUseCase`/
`UpdateLevelUseCase`). Custo por leitura: procedure + rewards. Atenção:
`findBiggestLevel()`/`findByLevel()` são usados no caminho de level-up
(**PENDÊNCIA C3**: confirmar chamadores); por isso a invalidação explícita na
escrita é obrigatória, e o TTL é só rede de segurança (§6).

**Definições de item (`ItemLookup.getById`/`ItemRepository.findById`)** — não é
endpoint, é a leitura interna que alimenta inventário, perfil equipado, compra e
consumo. Cachear no adaptador (`JpaItemRepository`) reduz P2/P3/P4 de um golpe:
o N+1 continua existindo em nº de chamadas, mas cada chamada vira memória Redis.

### 3.2 Snapshot do principal (maior ganho, maior risco)

`UserPrincipalResolver`/`AdminPrincipalResolver` hoje executam 1–2 queries por
requisição autenticada. Um snapshot mínimo e dedicado:

```text
{ userId, username, isAdmin, isSuper, banned, tokenVersion, permissions[] (admin) }
```

nunca contendo `passwordHash`/`googleId`/e-mail, com TTL curto e **evicção
after-commit em toda escrita relevante** (ban/unban, rotação de `tokenVersion`,
reset de senha, logout, `UpdateAdmin`/`DeleteAdmin`). É a Fase 3 — separada de
tudo porque um erro aqui vira brecha de segurança (§6.3 detalha o desenho).

### 3.3 Leituras por usuário (isoladas por `userId`)

- **`GET /user/me`** — payload = agregado `User` (stats, wallet, ban) + equipados
  do perfil. Escrita frequente o suficiente para exigir TTL curto + evicção em
  `userRepository.save(...)` (carteira muda em compra/grant/revoke; stats mudam
  no fim de partida; nickname muda username). Como **todos** esses caminhos
  convergem para `save()` do repositório, um decorador de escrita no adaptador é
  o ponto único de invalidação (§7.3).
- **`GET /user/items`** — cachear a lista **base por dono** (sem filtros) e
  aplicar `kind/category/context/equipped` em memória sobre o hit, espelhando o
  `matches()` atual. Isso evita explosão de chaves por combinação de filtros e
  mantém uma única chave para invalidar. Escrita: consume/equip/revoke/grant/
  compra/nickname-consome — todos via `InventoryPersistence.save(...)`.
- **`GET /friend`, `/friend/pending`, `/friend/pending/sent`** — payloads por
  espectador (`viewerId`), com usuários e equipados embutidos (P4). TTL curto +
  evicção dos dois lados da relação em accept/reject/remove/cancel/send.
  É o caso mais complexo: a chave precisa do `viewerId` **e** a invalidação
  precisa conhecer ambas as pontas (o input dos casos de uso de escrita tem os
  dois ids — viável).
- **`GET /user/transactions` e `/ticket/my`** — listas por usuário, append-mostly.
  TTL curto; invalidação na criação de `Transaction` (compra, grant, revoke) e
  na criação/resolução de ticket. Benefício moderate: são telas secundárias.
- **`GET /user/username/{username}` e `GET /user`** — **não entram na primeira
  onda**: são buscas textuais (`LIKE` com ordenação por relevância em
  `JpaUserRepository.search`) e listagem administrativa paginada; cardinalidade
  de parâmetros alta, benefício incerto sem métricas. Reavaliar na Fase 0 com dados.

### 3.4 O que explicitamente NÃO deve ser cacheado

| Recurso | Motivo |
|---|---|
| `GET /game`, `/game/public`, `/game/active`, `/game/code/{code}`, `/game/active/room-name/{roomName}` | Leem **atores em RAM** (`InMemoryGameQueryService`), não o Postgres. Estado muda a cada `PLAYER_ACTION`; cachear aqui só adicionaria staleness sem economizar SQL. O custo real é varrer atores em memória — problema de concorrência local, não de cache. |
| Gameplay/matchmaking/ranking/turnos via WS (`player`, `queue`, `participant`, `game` actor) | Consistência imediata por design (actor model). Redis não substitui o actor. |
| Sessões/refresh (`UserSessionRepository`), códigos de reset, tokens de admin | Autoritativos e transacionais, com lock pessimista e janela de recuperação anti-reuso de token. Cache here = risco de replay. Fora de escopo. |
| Saldo/carteira para decisão (buy, grant, revoke) | A decisão já é da procedure/JPA no Postgres com a transação do caso de uso. O cache guarda **exibição** (`/user/me`), nunca a fonte da decisão. |
| `GET /admin/audit…`, `/admin/logs…`, listagens admin (`/admin`, `/transaction` global, `/admin/ticket`) | Ferramentas operacionais: frescor importa, filtros têm cardinalidade infinita, volume baixo. `countUsers()` do scheduler de 1 s é 1 query/s — irrelevante perto dos itens acima. |
| `GET /ticket/{id}` | A checagem de dono/admin ocorre **dentro** do caso de uso; um decorador de cache desligaria essa checagem no hit. Excluído até a autorização ser extraída para fora do caminho cacheável (§5.3). |
| Uploads/converters de imagem de item (`AdminItemsResource` multipart, R2) | Escrita pesada e rara; nada a cachear. |
| Rate limit (`RateLimitFilter`) | Hoje é contador em memória por instância. Torná-lo multi-instância via Redis é melhoria legítima, mas é **outra feature** (contadores atómicos, não cache-aside) — registrada como candidata futura, fora deste plano (§13, R5). |

---

## 4. Matriz de endpoints e estratégias recomendadas

Prioridades: **P0** = maior ganho/risco baixo (Fases 1–2) · **P1** = ganho
alto/risco controlado (Fases 3–4) · **P2** = ganho moderado ou depende de medição
(Fase 5) · **—** = não cachear.

| Endpoint / operação | Dados retornados | Freq. potencial | Custo hoje (queries/req) | Estratégia | TTL proposto* | Invalidação (além do TTL) | Prioridade |
|---|---|---|---|---|---|---|---|
| `GET /shop/offers` | Ofertas ativas + rewards (catálogo) | Altíssima (polling de loja, todos os usuários) | 1 procedure (`sp_offer_find_active`) fria | Cache-aside **compartilhado**, chave única de catálogo | 60 s + jitter 20% | CRUD/enable/disable/delete de oferta; scheduler `OfferExpirationScheduler` (60 s) | **P0** |
| `GET /level`, `/level/{id}`, `/level/value/{value}` | Níveis + rewards | Alta (progressão/tela de níveis) | 1 procedure + rewards por nível | Cache-aside compartilhado (lista paginada por chave normalizada; detalhe por id/value) | 300 s + jitter 20% | `CreateLevel`/`UpdateLevel` (únicas escritas) | **P0** |
| `ItemRepository.findById` / `ItemLookup.getById` (interno) | Definição do item (polimórfica consumível/equipável) | Altíssima (N+1 de inventário/perfil/amigos/compra) | 1 JPQL por item, ×N por requisição | Cache-aside no adaptador `JpaItemRepository` (decorador) | 300 s + jitter 20% | create/update/enable/disable/delete de item. **Efeito cascata em inventário/perfil: ver §6.4** | **P0** |
| Autenticação (resolvers) | Snapshot de principal (sem segredos) | **Todas** as requisições autenticadas | 1–2 queries (`find` + efeitos; admin + checker) | Cache-aside de snapshot dedicado, TTL curto | 30 s + jitter 20% | After-commit em: troca de `tokenVersion`, ban/unban, reset de senha, logout, update/delete de admin, salvamento do agregado `User`/`Admin` | **P1 (Fase 3, gate de segurança)** |
| `GET /user/me` | Perfil + wallet/stats + equipados | Altíssima (polling pós-partida/telas) | `find` (JOIN 3× + efeitos) + inventário + N×item | Cache-aside por `userId`, snapshot DTO (mapeado do output, sem `passwordHash`/`tokenVersion`/`googleId`/e-mail além do já exposto) | 30 s + jitter 20% | After-commit em qualquer `userRepository.save` e mudança de inventário do dono | **P1 (Fase 4)** |
| `GET /user/items` | Inventário do dono (filtrado em memória) | Alta | 1 + N×`Item` | Cache-aside da **lista base por dono**; filtro aplicado sobre hit | 60 s + jitter 20% | After-commit em consume/equip/revoke/grant/compra/nickname | **P1 (Fase 4)** |
| `GET /friend` (+pending/sent) | Amizades/pendências + usuários + equipados | Média-alta | Página + `findUsersById` + equipados (N×(inventário+N×item)) | Cache-aside por `viewerId` + página normalizada | 30 s + jitter 20% | send/accept/reject/remove/cancel (evict viewer **e** outra ponta); mudança de perfil/inventário dos usuários listados só via TTL (aceito, §6.5) | **P2 (Fase 5)** |
| `GET /user/transactions` | Extrato do dono (paginado) | Média | JOIN 4 tabelas + COUNT | Cache-aside por `userId`+página normalizada | 60 s + jitter 20% | After-commit em `TransactionRepository.save` (compra/grant/revoke) | **P2 (Fase 5)** |
| `GET /ticket/my` | Tickets do dono (paginado) | Baixa-média | SQL nativo + JOIN + COUNT | Cache-aside por `userId`+página normalizada | 60 s + jitter 20% | Criar ticket; resolver ticket (evict do dono) | **P2 (Fase 5)** |
| `GET /offer[/{id}]` (admin) | Ofertas (todas) | Baixa (admin) | 1 procedure + rewards | Mesmo cache de catálogo da loja quando o payload for o de catálogo; listagem admin paginada **sem** cache na 1ª onda | — | — | **— (reavaliar)** |
| `GET /user`, `GET /user/username/{username}` | Busca/listagem de usuários | Baixa-média | Página + COUNT (+ ordenação `LIKE`) | Sem cache na 1ª onda (cardinalidade/privacidade de e-mail) | — | — | **— (reavaliar pós-Fase 0)** |
| `GET /game*` (todos) | Salas vivas (atores RAM) | Alta | 0 SQL (memória) | **Não cachear** | — | — | **—** |
| Sessões, reset codes, tokens, saldo decisório | Dados autoritativos | — | — | **Não cachear** | — | — | **—** |
| `GET /admin/audit…`, logs, `countUsers` (scheduler) | Operacional | Baixa | 1–2 | **Não cachear** | — | — | **—** |

\* TTLs são **pontos de partida justificados** (§6.2), a serem calibrados com as
métricas da Fase 0/§10 — não valores finais. Todos com jitter de ±20%.

Mermaid — leitura atual × leitura com cache (catálogos e perfil):

```mermaid
flowchart LR
    U[Usuário autenticado] --> API[api-quarkus Native]
    API -->|a cada requisição| PG1[(PostgreSQL<br/>resolve principal)]
    API -->|sp_offer_find_active| PG1
    API -->|find User + efeitos<br/>+ inventário + N× Item| PG1
    PG1 -.->|CPU/conexões sob<br/>1.000 usuários em polling| SCALE[Degradação<br/>observada]
    style SCALE fill:#f8d7da
```

```mermaid
flowchart LR
    U[Usuário autenticado] --> API[api-quarkus Native]
    API --> R{Redis hit?}
    R -- sim --> API
    R -- não --> PG[(PostgreSQL<br/>fonte da verdade)]
    PG --> API
    API -->|SET com TTL+jitter| R
    W[Escritas: compra, grant,<br/>ban, CRUD admin, scheduler] -->|evict after-commit| R
    style R fill:#d4edda
    style PG fill:#fff3cd
```

---

## 5. Isolamento e segurança

### 5.1 Regra de ouro

**Autorização sempre antes do hit.** Um decorador de cache que devolva o output
sem executar o caso de uso também pula qualquer checagem que esteja *dentro* do
caso de uso. Portanto, só entram no cache casos de uso em que:

1. a identidade relevante já está materializada no **input** (ex.: `GetMyProfileInput.id`,
   `GetUserItemsInput.userId` vindo do principal em `/user/items`,
   `GetFriendListInput.userId`), e a chave usa **essa** identidade; ou
2. o payload é **idêntico para qualquer chamador autenticado** (catálogos), e a
   rota já exige autenticação pela política padrão (`quarkus.http.auth.permission`).

Casos em que a checagem está dentro do delegate e **não** pode ser pulada são
excluídos (§3.4): `GetTicketById`, listagens admin com `AdminChecker`,
`GetUserItemsById` (`GET /user/{userId}/items`).

> **PENDÊNCIA S1 (pré-requisito de qualquer cache por usuário):** confirmar a
> autorização de leitura das rotas cujo resource passa o principal mas o caso de
> uso lido não invoca `AdminChecker` visivelmente — `GetUsersUseCase`,
> `FindUserByUsernameUseCase`, `GetUserItemsUseCase` (via `/{userId}/items`) —
> e dos catálogos de leitura (`GetOffersUseCase`, `FindOfferUseCase`,
> `GetLevelsUseCase`, `ListItemsUseCase`). Se alguma dessas rotas hoje expõe
> dado de outro usuário a qualquer autenticado, isso é um bug de autorização
> **pré-existente** a corrigir antes de cachear; o cache não deve consolidá-lo.

### 5.2 O que nunca vai para o Redis

- `passwordHash`, `googleId`, hashes de refresh/reset token, códigos de reset.
- A entidade de domínio `User`/`Admin` serializada como está (contém os campos
  acima e coleções mutáveis — `ActiveEffects`, `Permissions`).
- Qualquer payload de sessão (`UserSession`) ou de decisão financeira.
- Chaves/e-mails/username em texto puro como segmento de chave (vaza em
  `KEYS`/logs/`MONITOR`): usar UUIDs; para buscas por username (se um dia
  cacheadas), usar `sha256(lower(username))` truncado.

### 5.3 Vazamento entre usuários — como é evitado por construção

- Chave sempre inclui o `userId` **do dono do dado** (derivado do principal
  validado, nunca de parâmetro livre): `...:users:{userId}:profile:v1`.
- Cache compartilhado **somente** para catálogos cujo payload não depende do
  chamador (ofertas ativas, níveis, definição de item) — e esses payloads não
  contêm dado pessoal (oferta/item/nível não referenciam usuário).
- Listagens de amigos/transações usam `viewerId`/`userId` do principal; o
  `userId` alvo de `GET /user/{userId}/items` **não** é chave confiável até a
  PENDÊNCIA S1 ser resolvida — essa rota fica fora da Fase 4.
- Respostas autenticadas jamais são servidas a anônimos: as rotas sociais
  continuam atrás de `@Authenticated`/política padrão; o hit só ocorre **depois**
  do `JwtAuthenticationMechanism` resolver o principal.
- O Redis não é acessível fora da rede interna (§9); mesmo assim, todo valor é
  tratado como dado sensível em repouso se contiver perfil (sem e-mail/hash —
  §5.2 — o risco residual é baixo, mas a senha do Redis é obrigatória em prod).

### 5.4 Permissões e revogação (admin)

Listagens/detalhes admin **não** são cacheados na 1ª onda justamente porque o
payload permitido varia por `PermissionKey×Action`. Se um dia entrarem, a chave
deverá incluir `adminId` e a checagem `AdminChecker` deverá rodar **antes** de
consultar o cache — nunca o inverso. Mudança de permissões (`UpdateAdminUseCase`)
evicta as chaves do admin afetado.

### 5.5 Convenção de chaves Redis

Formato geral: `lal:{env}:v{versao}:{dominio}:{escopo}:{detalhe}`

- `env` ∈ `dev|test|prod` (separa ambientes se um dia compartilharem instância).
- `versao` = versão do **schema do payload** (não da aplicação): `v1`.
- `{dominio}` = nome da feature em `lal-core` (user, shop/offers, levels, items,
  inventory, friend, transaction, ticket, security).

| Chave | Escopo | Exemplo |
|---|---|---|
| `lal:prod:v1:shop:active-offers` | Compartilhado (catálogo) | `lal:prod:v1:shop:active-offers` |
| `lal:prod:v1:levels:list:p{page}s{size}o{sort}` | Compartilhado | `lal:prod:v1:levels:list:p0s20o-level,asc` |
| `lal:prod:v1:levels:id:{levelId}` / `:value:{n}` | Compartilhado | `lal:prod:v1:levels:value:12` |
| `lal:prod:v1:items:id:{itemId}` | Compartilhado | `lal:prod:v1:items:id:9f2c…` |
| `lal:prod:v1:security:principal:user:{userId}` | **Por usuário** | snapshot mínimo (§4) |
| `lal:prod:v1:security:principal:admin:{adminId}` | **Por admin** | idem, com permissões |
| `lal:prod:v1:users:{userId}:profile` | **Por usuário** | payload de `GET /user/me` |
| `lal:prod:v1:users:{userId}:inventory` | **Por usuário** | lista base de `UserItemDetails` |
| `lal:prod:v1:users:{userId}:friends:p{page}s{size}o{sort}` | **Por espectador** | página de amigos |
| `lal:prod:v1:users:{userId}:friends:pending:received` / `:sent` | **Por usuário** | pendências |
| `lal:prod:v1:users:{userId}:transactions:p{page}s{size}o{sort}` | **Por usuário** | extrato |
| `lal:prod:v1:users:{userId}:tickets:p{page}s{size}o{sort}` | **Por usuário** | meus tickets |
| `lal:prod:v1:lock:{hash-da-chave}` | Lock distribuído (só se §6.6 exigir) | single-flight entre instâncias |

Normalização obrigatória antes de montar a chave: `page/size/sort` **já
sanitizados** por `PageQuery.sanitize` (page ≥ 0, size 1–50 default 20, sorts
por whitelist) — assim `?size=999` e `?size=50` colidem para a mesma chave,
como deve ser. IDs sempre em forma canônica `UUID.toString()` minúscula.

Sets de invalidação por usuário (evicção por padrão, sem `KEYS` em produção):
manter, quando necessário, um índice `...:users:{userId}:keys` (SET) com as
chaves paginadas daquele usuário, para evict em lote via `DEL`. Sem índice,
listagens paginadas expiram por TTL e só a chave-objeto é evictada — decisão por
cache na implementação (§7.4), documentada aqui como as duas opções.

---

## 6. Estratégia de TTL, invalidação e consistência

### 6.1 Princípio

**TTL é rede de segurança, não o mecanismo de consistência.** Toda escrita
enumerável evicta explicitamente, **after-commit** (§6.3). O TTL existe para
(a) escritores não enumeráveis (ex.: procedure executada fora da JVM, scheduler),
(b) limitar a janela de erro se uma evicção falhar, e (c) dar teto de memória.

### 6.2 Justificativa dos TTLs propostos

| Cache | TTL | Justificativa |
|---|---|---|
| Ofertas ativas | 60 s ±20% | O escritor periódico (`OfferExpirationScheduler`) roda a cada 60 s: TTL = período do scheduler + evicção explícita dele torna o stale máximo ~1 ciclo mesmo se a evicção falhar. Compra é revalidada no Postgres, então stale aqui é só cosmético. |
| Níveis / itens (catálogo) | 300 s ±20% | Escrita é admin, raríssima; dado muda na ordem de dias. 5 min limita o estrago de uma evicção perdida sem custo: o hit-rate entre escritas admin continua ~100%. |
| Principal (user/admin) | 30 s ±20% | Janela máxima de revogação residual (ban/troca de versão) **caso** a evicção explícita falhe. Menor TTL aqui = menor janela de segurança, custo = 1 leitura Redis a cada 30 s por usuário ativo (irrelevante). |
| Perfil `/user/me` | 30 s ±20% | Carteira/stats mudam por partida e por economia; 30 s + evicção em todo `save` do agregado mantém exibição coerente com a prática (saldo exibido pode atrasar segundos, decisão nunca). |
| Inventário (por dono) | 60 s ±20% | Muda em consumo/equipamento/compra — todos conversam com `InventoryPersistence.save`; TTL cobre escritores fora da JVM. |
| Amigos (página/pendências) | 30 s ±20% | A outra ponta pode agir a qualquer momento (accept/remove via WS/HTTP) sem sermos notificados no cache do espectador; 30 s é o compromisso entre custo da query (P4) e frescor social. Evicção explícita cobre os dois lados quando a escrita passa pela nossa JVM. |
| Transações / tickets do dono | 60 s ±20% | Append-mostly; escrita nossa evicta; TTL cobre o resto. |

Jitter de ±20% sobre todos: evita expiração sincronizada (avalanche) de chaves
criadas juntas (ex.: warm-up pós-restart).

### 6.3 Invalidação after-commit (a peça central)

O projeto já tem o mecanismo correto: `AfterCommitRunner`
(`shared/infrastructure/websocket`), que registra `Synchronization` no Narayana
e só executa a ação em `afterCompletion(COMMITTED)` — hoje usado para fechar
sessões WS pós-ban. O desenho do cache reutiliza exatamente esse runner:

- **Nunca** evictar dentro da transação: evictar antes do commit abre a janela
  em que uma leitura concorrente repopula o cache com o dado antigo
  (race clássica delete→read→set).
- Fluxo: escrita commita → runner executa evicções → próxima leitura repopula.
- Fallback do runner sem transação ativa = executar já (comportamento atual,
  aceitável para escritas não-transacionais como o scheduler).
- Rollback ⇒ nenhuma evicção ⇒ cache permanece coerente com o banco (que também
  não mudou). Correto por construção.

Onde plugar (detalhe em §7): um decorador fino sobre os casos de uso de escrita
(em `*Config.java`, fora do `TransactionalUseCase`) ou um hook no adaptador de
repositório (§7.3) — a escolha é **por ponto de escrita**, conforme a tabela §6.5.

### 6.4 O efeito cascata dos catálogos (o caso difícil)

`GET /user/items`, `/user/me` e `/friend` **embutem definições de item**.
Se um admin edita/desabilita um item, todas as listas que o embutem ficam
stale até o TTL — e não existe índice “usuários que possuem o item X” barato.

Opções (decisão na Fase 2, registrada aqui com recomendação):

| Opção | Como funciona | Prós/contras |
|---|---|---|
| **A. Versionamento de namespace (recomendada)** | Edição de item incrementa `lal:{env}:v1:items:version`; as chaves de inventário/perfil incluem essa versão. Bump = 1 `INCR`, invalida tudo de uma vez. | Simples, O(1), sem varredura. Custo: derruba todo o cache de inventário numa edição de item (raríssima) — aceitável. |
| B. Só TTL | Aceitar ≤300 s de item velho embutido | Simples, mas `/user/me` e inventário exibem item desabilitado/editado por até 5 min. |
| C. Índice invertido item→donos | SET por item com donos; evict em cascata | Preciso, porém índice novo para manter (esquecer de atualizar = bug). Overengineering para a frequência real. |

A opção A é a mesma técnica de *key versioning* e resolve também o caso
“nível editado aparece velho em ... ” quando/se níveis forem embutidos em
payloads futuros — hoje não são.

### 6.5 Mapa de invalidação (escrita → chaves)

| Escrita (caso de uso / adapter) | Chaves a evictar (after-commit) |
|---|---|
| `RegisterOffer` / `EnableOffer` / `DisableOffer` / `DeleteOffer` | `shop:active-offers` |
| `OfferExpirationScheduler.expireOffers` (60 s) | `shop:active-offers` (só quando expira algo — ele já sabe as IDs) |
| `BuyOfferUseCase` (+ `sp_buy_offer`) | `users:{buyerId}:profile`, `…:inventory`, `…:transactions:*` |
| `CreateLevel` / `UpdateLevel` | `levels:list:*`, `levels:id:{id}`, `levels:value:{n}` |
| `CreateItem` / `UpdateItem` / `EnableItem` / `DisableItem` / `DeleteItem` | `items:id:{itemId}` + bump `items:version` (cascata §6.4) |
| `ConsumeItem` / `EquipItem` / `RevokeItem` / `GrantItem` (reward) | `users:{ownerId}:inventory`, `…:profile` |
| `GrantUserReward` / `RevokeUserWallet` (admin) | `users:{targetId}:profile`, `…:inventory` (se item), `…:transactions:*` |
| `ChangeNickname` | `users:{userId}:profile` (+ `…:inventory` — consome o item), `…:friends:*` dos dois lados via TTL/evicção da própria lista |
| `BanUser` / `UnbanUser` | `security:principal:user:{id}`, `users:{id}:profile` (+ fecha WS — já existe) |
| Qualquer troca de `tokenVersion` (login único, refresh, reset de senha, logout) | `security:principal:user:{id}` — ver §6.6 |
| `UpdateAdmin` / `DeleteAdmin` / reset de senha admin / ativação | `security:principal:admin:{id}` (+ `admin/me` se um dia cacheado) |
| `Send/Accept/Reject/Remove/CancelFriendRequest` | `users:{a}:friends:*`, `users:{b}:friends:*` (ambas as pontas) |
| `CreateTicket` / `ResolveTicket` | `users:{ownerId}:tickets:*` |
| Fim de partida (`UpdateStatsService`, registro de resultado) | `users:{id}:profile` (stats/nível mudaram) |
| Qualquer `userRepository.save(...)` / `adminRepository.save(...)` | `security:principal:*:{id}` + `users:{id}:profile` — **gancho único no decorador de escrita** (§7.3), cobre inclusive caminhos não enumerados acima |

> A última linha é o que torna o desenho robusto: em vez de depender de lembrar
> de cada caso de uso, o ponto de convergência das escritas de agregado
> (`JpaUserRepository.save` / `JpaAdminRepository.save` / `InventoryPersistence`)
> concentra a evicção. A tabela acima é a especificação de teste (§11), não a
> implementação literal caso por caso.

### 6.6 Consistência do snapshot do principal (Fase 3 — desenho obrigatório)

O snapshot replica três fatos de segurança: `banned`, `tokenVersion` (user) e
`tokenVersion + permissions + isSuper` (admin). Regras:

1. O snapshot guarda a `tokenVersion` **do banco no momento do load**. Um token
   antigo (versão divergente) deve falhar **mesmo com hit** — a comparação
   token×snapshot acontece em toda requisição, igual à comparação atual
   token×banco. A diferença é só a fonte da versão.
2. Toda mutação de `tokenVersion`/ban/permissões no Postgres precisa evictar o
   snapshot **no mesmo commit** (after-commit do caso de uso que salvou).
   Caminhos a enumerar e testar: `AuthUser`/`GoogleAuth` (emitem sessão),
   `RefreshSession`, `ResetPasswordUser`, `Logout`, `Ban/Unban`,
   `AuthAdmin`, `ActivateAccount`, `ResetAdminPassword`, `UpdateAdmin`,
   `DeleteAdmin`.
3. Se a evicção falhar (Redis fora), o TTL de 30 s limita a janela a ≤30 s de
   sessão recém-revogada ainda aceita — e o refresh (opaco, no Postgres, sem
   cache) continua sendo a barreira: um access token de 15 min com versão velha
   não obtém refresh token novo. **Risco residual aceito explicitamente**;
   alternativa de risco zero é não cachear principal e aceitar P1 para sempre.
   Decisão final exigida antes da Fase 3 (R2, §13).
4. `isBanned` com expiração: `BanInfo` tem `expiresAt` opcional. O snapshot deve
   guardar a data de expiração do ban e considerar “banido” apenas se
   `expiresAt == null || expiresAt > now` — replicando o `LEFT JOIN … AND
   (b.expiresAt IS NULL OR b.expiresAt > CURRENT_TIMESTAMP)` do `FIND_DETAILS`,
   para um ban expirado não ficar “congelado” no cache até o TTL.

### 6.7 Stampede, penetration, avalanche

| Fenômeno | Onde dói aqui | Mitigação proposta (proporcional) |
|---|---|---|
| **Stampede** (N requisições simultâneas no mesmo miss) | `shop:active-offers` (1 chave, 1.000 usuários), principal/perfil logo após restart | **Single-flight em processo**: `ConcurrentHashMap<String, CompletableFuture>` no adaptador — só a 1ª thread executa a query, as demais aguardam o mesmo future (com timeout). Suficiente para 1 instância. Lock distribuído (`SET NX PX` + unlock com token) **somente se** a Fase 6 introduzir múltiplas instâncias — desenho previsto (§5.5, chave `lock:`), não implementado antes disso. |
| **Penetration** (UUIDs inexistentes martelados) | Detalhes por id (`levels:id`, `items:id`) | Sem cache negativo na 1ª onda: rotas exigem auth, ids são UUIDs não-enumeráveis, e `ItemNotFound`/`LevelNotFound` são baratos. Cachear “não existe” por 60 s é melhoria possível pós-medição. |
| **Avalanche** (expiração em massa) | Warm-up após restart do Redis/app | Jitter ±20% em todos os TTLs + single-flight. |

### 6.8 Serialização (restrição do Native)

Outputs de caso de uso contêm **entidades de domínio mutáveis e polimórficas**
(`User`, `Offer`, `Item` → `ConsumableItem`/`EquippableItem`, `Reward` →
`SoftCoinsReward`/`HardGemsReward`/`ItemGrantReward`). Serializar isso direto
via Jackson no Native exige reflection registrada e é frágil. Desenho:

- Cachear **DTOs/record snapshots dedicados** no pacote infrastructure de cada
  feature (records, como os `*Response` de presentation já são), com mappers
  explícitos `Output ↔ Snapshot`. O snapshot de perfil, por exemplo, parte do
  `GetMyProfileResponse` (que já é o que o cliente vê) — nunca do `User`.
- JSON (Jackson, já no classpath via `quarkus-rest-jackson`), **nunca**
  serialização Java (`ObjectOutputStream` é inviável no Native e perigoso).
- Campo de versão do schema no payload (`"v":1`) além do `v1` na chave —
  permite evolução sem flush global.
- Registrar os snapshots em `NativeReflectionRegistration`/
  `quarkus.native.resources.includes` conforme o padrão existente de jjwt/themes.
- Tamanho esperado: perfil ~1–2 KB, inventário ~5–20 KB, principal <1 KB,
  ofertas/níveis/itens <50 KB no total. Sem compressão (CPU > ganho nessa escala).

---

## 7. Arquitetura proposta da integração

### 7.1 Vista geral

```mermaid
flowchart TD
    subgraph lal-core["lal-core (framework-free)"]
        PORT["shared/application/port<br/>CachePort (interface nova)"]
        UC["*UseCase / repositórios (inalterados)"]
    end
    subgraph quarkus["api-quarkus (infrastructure)"]
        CFG["features/*/config/*Config.java<br/>@Produces com decoradores"]
        DEC["decoradores cache-aside<br/>(infra, por feature)"]
        ADP["RedisCacheAdapter<br/>shared/infrastructure/cache/"]
        MUT["Mutiny Redis client<br/>(quarkus-redis-client)"]
    end
    PORT -.-> ADP
    CFG --> DEC --> UC
    DEC --> ADP --> MUT --> REDIS[(Redis 7<br/>rede interna)]
    style PORT fill:#d4edda
    style REDIS fill:#f8d7da
```

### 7.2 Contrato (a única peça no `lal-core`)

```java
// lal-core/.../shared/application/port/CachePort.java  (proposta)
public interface CachePort {
    Optional<String> get(String key);
    void set(String key, String value, Duration ttl);
    void evict(String... keys);
    long increment(String key);          // bump de versão (items:version)
}
```

Deliberadamente mínima: strings (JSON pronto), sempre com TTL, sem tipos de
domínio. Se a Fase 0 optar pela extensão `quarkus-cache`+Redis em vez do cliente
direto, este contrato continua o mesmo — muda só o adapter (§13, D2).

Regras do adapter (fail-open, §8): qualquer exceção de conexão/timeout/serialização
em leitura ⇒ miss; em escrita/evicção ⇒ log warn + métrica + seguir. O adapter
**nunca** lança para o caso de uso.

### 7.3 Onde o cache-aside entra (três pontos, nenhum genérico demais)

Padrão atual de wiring (`FriendConfig` como exemplo): cada `@Produces` monta
`TransactionalUseCase<>(new XxxUseCase(...), transactions)`. O cache entra como
decorador **por fora** da transação nas leituras — assim um hit nem abre JTA
(hoje leituras também abrem transação via `TransactionalUseCase`):

```java
@Produces
UseCase<GetMyProfileInput, GetMyProfileOutput> getMyProfileUseCase(...) {
    var base = new TransactionalUseCase<>(new GetMyProfileUseCase(repo, equipped), tx);
    return new CachedGetMyProfileUseCase(base, cache, snapshotMapper); // novo, infra
}
```

1. **Decoradores de caso de uso de leitura** (perfil, inventário, amigos,
   transações, tickets, catálogos de listagem): chave derivada do input
   normalizado (principal/página/filtros), hit devolve output reconstruído do
   snapshot, miss delega e grava.
2. **Decorador de repositório para catálogos** (`JpaItemRepository.findById/getById`,
   `JpaOfferRepository.getActiveOffers/findById`, `JpaLevelRepository.find/findByLevel/get`):
   prefira-se decorar o **adaptador** (não o caso de uso) quando o mesmo dado é
   lido por vários casos de uso. Isso resolve o N+1 de itens sem tocar em nenhum
   caso de uso. O decorador implementa a mesma interface de domínio e delega ao
   `Jpa*` existente — envolvido na config da feature.
3. **Gancho de evicção na escrita**: decorador fino sobre os adaptadores
   `JpaUserRepository.save/saveAll`, `JpaAdminRepository.save/delete` e sobre os
   pontos de `InventoryPersistence.save`/`TransactionRepository.save` que agenda
   (via `AfterCommitRunner`) as evicções da tabela §6.5. Para escritas de
   catálogo (offer/level/item), o gancho equivalente evicta/bumpa versão.
   **Alternativa**: decorador de caso de uso de escrita que agenda evicções
   usando dados do input/output (ex.: `BanUserInput.userId`). Usar o gancho no
   adaptador quando a convergência é nele (`save` do agregado); usar decorador
   de caso de uso quando só ele conhece as duas pontas (amizades).

O que **não** fazer: anotar `@Cacheable`/`@CacheResult` nos casos de uso do
`lal-core` (acopla framework ao núcleo e quebra a paridade com o módulo Spring),
nem cachear em controller/resource (o resource Quarkus é fino; cachear ali
pularia mapper e autorização e misturaria HTTP com regra).

### 7.4 Serialização, chaves e TTLs — responsabilidades

| Responsabilidade | Dono |
|---|---|
| Montar chave (normalização page/size/sort/ids) | Decorador da feature (`infrastructure/cache/` da feature ou config) |
| Snapshot ↔ Output (mapper, sem campos sensíveis) | Feature infrastructure (record + mapper, testável sem Redis) |
| GET/SET/DEL/INCR, timeouts, fail-open, single-flight, jitter | `RedisCacheAdapter` (shared infra) — **único** lugar que fala com o cliente |
| TTL por cache | Constante nomeada no decorador da feature, documentada na tabela §4 |
| Evicções after-commit | Gancho de escrita (§7.3.3) via `AfterCommitRunner` existente |

### 7.5 Configuração

Novas propriedades em `api-quarkus/src/main/resources/application.properties`
(seguindo o padrão `%dev/%test/%prod` existente) e variáveis no `.env`:

```properties
# exemplo (valores finais na Fase 0/1)
app.cache.enabled=${CACHE_ENABLED:false}
app.cache.redis.host=${REDIS_HOST:redis}
app.cache.redis.port=${REDIS_PORT:6379}
app.cache.redis.password=${REDIS_PASSWORD:}
app.cache.redis.key-prefix=${REDIS_KEY_PREFIX:lal:dev:}
app.cache.redis.connect-timeout-ms=200
app.cache.redis.command-timeout-ms=250
```

- `app.cache.enabled=false` = adapter no-op (nem tenta conectar): rollback
  instantâneo por configuração, sem redeploy de código.
- Cliente: **`quarkus-redis-client`** (Mutiny, `MutinyRedisClient`, `await` com
  timeout) é a recomendação — controle total de TTL/evicção/fail-open e suporte
  a Native. A alternativa `quarkus-cache` (anotações) foi rejeitada para a 1ª
  onda por esconder timeout/fail-open e dificultar evicção after-commit
  multi-chave; decisão final e validação Native na Fase 0 (**D2**).
- Bloqueio: resources são `@Blocking` (worker pool). Chamadas ao Redis devem ser
  curtas e com timeout (§8) para não segurar threads; nada de `.await().indefinitely()`.

---

## 8. Resiliência — comportamento sob falha do Redis

Princípio: **Redis é otimização, nunca dependência de disponibilidade.**
O Postgres continua sendo a única fonte da verdade; todo caminho de cache tem
fallback transparente para o banco.

| Cenário | Comportamento exigido |
|---|---|
| Redis indisponível na subida da API | API sobe; adapter entra em modo no-op após a 1ª falha de conexão; todas as leituras vão ao Postgres. Nenhum healthcheck de liveness pode depender do Redis. |
| Timeout/lentidão numa leitura | Trata como miss (timeout de comando 250 ms como teto inicial — calibrar na Fase 0) e segue para o Postgres. |
| Falha em `SET`/evicção | Loga (warn, com throttling para não inundar o log sob queda prolongada), incrementa contador de erro, **segue o fluxo normal** — a resposta ao cliente não muda. A janela de stale resultante é limitada pelo TTL. |
| Redis reinicia (cache frio) | Stampede contido por single-flight + jitter; Postgres absorve os misses. Nenhum dado é perdido porque nada autoritativo vive no Redis (sem persistência, §9). |
| Queda repetida (flapping) | **Circuit-breaker simples no adapter**: após N falhas consecutivas (ex.: 5), suspende tentativas por 30 s (janela configurável), depois sonda com uma chamada. Implementação caseira (~30 linhas, estado em `AtomicInteger`/`AtomicLong`) — não justificar SmallRye Fault Tolerance só para isso. Evita transformar "Redis lento" em "toda requisição paga timeout+SQL". |
| Retry | **Sem retry** em `SET`/evicção. Em `GET`, no máximo 1 retry imediato apenas se a Fase 0 mostrar latência de cauda aceitável — default: zero (retry sob stampede multiplica carga). |
| Serialização desserializada corrompida / schema novo | Trata como miss, evicta a chave, loga. A versão no payload/chave (§6.8) previne interpretar formato velho como válido. |

Interação com o pool do Postgres sob falha do Redis: o pior caso volta exatamente
ao comportamento atual (sem cache). Não há cenário em que a presença do Redis
pior a latência além de ~250 ms num miss com Redis degradado — e o circuit-breaker
elimina até isso após as primeiras falhas.

---

## 9. Infraestrutura e Docker (proposta — não aplicada nesta etapa)

### 9.1 Serviço Redis

```yaml
# adendo proposto aos dois composes (NÃO aplicado — apenas desenho)
redis:
  image: redis:7-alpine
  container_name: lal-redis
  restart: unless-stopped
  command: >
    redis-server
    --requirepass ${REDIS_PASSWORD}
    --maxmemory 256mb
    --maxmemory-policy volatile-lru
    --appendonly no
    --save ""
  environment:
    REDIS_PASSWORD: ${REDIS_PASSWORD}
  healthcheck:
    test: ["CMD-SHELL", "redis-cli -a $${REDIS_PASSWORD} --no-auth-warning ping | grep PONG"]
    interval: 5s
    timeout: 3s
    retries: 5
  # DEV apenas: ports: ["127.0.0.1:6379:6379"]  (loopback, nunca 0.0.0.0)
  # PROD: sem ports — rede interna do compose, como o postgres de produção.
```

Justificativas:

| Decisão | Motivo |
|---|---|
| `redis:7-alpine`, pinar digest na implementação | Mesma família de imagens mínimas já usadas (`postgres:16`, `alpine:3.19` no runtime); Alpine reduz superfície e casa com o restante do stack. |
| **Sem persistência** (`--appendonly no --save ""`) | Cache é descartável por definição aqui: nenhum dado autoritativo vai ao Redis (§5.2). Persistência só adicionaria disco/CPU e falsa sensação de fonte da verdade. Restart = cache frio, comportamento projetado (§8). |
| `--maxmemory 256mb` (inicial) | Estimativa §6.8: 1.000 usuários × (perfil 2 KB + inventário 20 KB + principal 1 KB + listas) + catálogos ≈ 30–60 MB. 256 MB dá folga de ~4×; **recalibrar com `INFO memory` na Fase 0/6**. |
| `volatile-lru` | Só existem chaves com TTL (regra §7.2); a política expulsa as menos recentes **entre elas** em vez de falhar escrita. `noeviction` seria perigoso se uma chave sem TTL nascer por engano. |
| Senha obrigatória (`REDIS_PASSWORD` no `.env`, nunca no compose versionado) | Mesmo padrão dos segredos atuais (`DB_PASSWORD`, `JWT_SECRET`). Em prod, sem porta publicada, a senha é defesa em profundidade. |
| Healthcheck + `depends_on: service_healthy` opcional no `app` | Segue o padrão postgres/mail. **Não** bloquear a subida da API se o Redis demorar: a API é fail-open (§8) — healthcheck serve para observabilidade/compose, não como gate rígido. |

Diferenças dev×prod do desenho: em dev expõe `127.0.0.1:6379` para inspeção
(`redis-cli` local) e aceita senha vazia via `.env.dev`; em prod nada é publicado,
`REDIS_KEY_PREFIX=lal:prod:`, limites de memória do container via
`deploy.resources.limits` equivalentes ao `maxmemory` (configurar os dois de forma
consistente — teto do container ≥ `maxmemory` + overhead).

Rede: nenhum serviço novo precisa da rede externa `proxy`; o Redis fica só na
rede `default` interna, ao lado de `postgres` e `app`, exatamente como `postgres`
em produção hoje.

### 9.2 O que muda em cada ambiente (quando implementar)

| Arquivo | Mudança |
|---|---|
| `docker-compose.yml` (dev) | Serviço `redis` + `REDIS_*` no `app` + porta loopback |
| `docker-compose.prod.yml` | Serviço `redis` (sem porta) + env no `app`; `depends_on` apenas informacional |
| `.env.dev` / `.env` (fora do git) | `REDIS_PASSWORD`, `REDIS_KEY_PREFIX`, `CACHE_ENABLED` |
| `api-quarkus/src/main/resources/application.properties` | Bloco `app.cache.*` (§7.5) |
| `api-quarkus/pom.xml` | Dependência do cliente Redis escolhida na Fase 0 (D2) — **nenhuma dependência nova do `lal-core`** |

---

## 10. Observabilidade

Objetivo: provar ganho (hits, SQLs evitados, latência) e detectar abuso
(staleness, evictions) sem introduzir um sistema novo de monitoramento.

### 10.1 Métricas do adapter (fonte primária)

Contadores mantidos pelo `RedisCacheAdapter` (em memória do processo; formato de
exposição decidido na Fase 0 — **D3**):

| Métrica | Tipo | Uso |
|---|---|---|
| `cache_requests_total{cache}` | counter | Denominador do hit-rate por cache (offers, levels, items, profile, …) |
| `cache_hits_total{cache}` / `cache_misses_total{cache}` | counter | Hit-rate = hits/(hits+misses); meta por cache na §12 |
| `cache_errors_total{operation}` | counter | Saúde do Redis (get/set/evict separados) |
| `cache_latency_seconds{operation}` | histogram | Cauda do Redis; alerta se p99 > timeout |
| `cache_singleflight_waits_total` | counter | Contenção de recomputação |
| `cache_db_queries_avoided_total{cache}` | counter | **A métrica de negócio**: incrementada a cada hit (1 hit = ≥1 query evitada; para `items:id` em inventário, vale o nº de itens resolvidos) |

Exposição recomendada (decisão D3 na Fase 0), em ordem de preferência:

1. **SmallRye Metrics** (`quarkus-smallrye-metrics`, `/q/metrics`) — padrão
   Quarkus, scrape externo simples. Custo: 1 dependência + endpoint novo a
   proteger (não expor publicamente; cf. `/actuator/health` atual).
2. Contadores próprios somados ao payload já existente do console admin
   (`GetSystemStatus`/`MeterChecker` via MXBeans) — zero dependência, mas
   visibilidade menor.
3. Apenas `INFO memory` do Redis + logs — insuficiente sozinho (não mede hit).

### 10.2 Métricas do próprio Redis (externas, sem código)

`INFO keyspace/stats/memory`: `used_memory`, `evicted_keys`, `keyspace_hits/misses`
(global — complementar aos contadores por cache), `connected_clients`,
`maxmemory_hits` (evictions por limite — sinal de `maxmemory` subdimensionado),
`expired_keys`. Coleta: `redis-cli INFO` periódico/logs do container; em prod,
scrape se um dia houver Prometheus (não há hoje — **PENDÊNCIA O1**).

### 10.3 Antes/depois (linha de base)

Repetir o harness existente (`tools/benchmark/bench-phase10.mjs`,
`docs/benchmark/FASE-10-REPORT.md`) com dois acréscimos deliberados — o benchmark
atual é sequencial e não exercita concorrência: (a) clientes concorrentes
(10/100/1000 usuários virtuais simulando polling de loja/perfil/inventário/amigos),
(b) contadores de queries do Postgres (`pg_stat_statements` se disponível, senão
`log` de duração) para contar SQLs evitados. Metas quantitativas por fase em §12.

### 10.4 Logs

Eventos de cache em nível DEBUG com MDC atual (`cache=MISS/HIT key=…` sem valores),
WARN em erro de Redis com throttling (§8), e **nunca** logar payload (perfil tem
dado pessoal). O log de auditoria de negócio (`AUDIT_*`) permanece intacto — cache
não é trilha de auditoria.

---

## 11. Estratégia de testes

A base atual: `lal-core` com unitários JUnit5+Mockito por caso de uso;
`api-quarkus` com 41 testes (`@QuarkusTest` + Dev Services Postgres, contract
tests com RestAssured, testes de adaptador JPA). Nenhum teste existente pode ser
removido; as regras de negócio novas ganham testes nas camadas correspondentes.

### 11.1 Por tipo de teste

| Teste | Onde | O que prova |
|---|---|---|
| Unitário do `RedisCacheAdapter` com `CachePort` fake / Redis mockado | `api-quarkus` unit | Fail-open: exceção/timeout em get/set/evict ⇒ miss/no-op, nenhuma exceção escapa; circuit-breaker abre/fecha; jitter dentro da faixa |
| Unitário dos decoradores (fake `CachePort` em memória) | `api-quarkus` unit (decoradores vivem lá) + `lal-core` se houver mapper puro | Hit devolve output do snapshot **sem chamar o delegate**; miss chama 1× e grava; chave contém `userId` dono; filtros equivalentes normalizam para a mesma chave; snapshot não contém campo sensível (teste estrutural por reflexão no record) |
| Unitário de mapeadores snapshot↔output | feature infrastructure | Round-trip, polimorfismo de item/reward, versão de schema |
| Integração com Redis real (Dev Service/Testcontainers do cliente escolhido) | `api-quarkus` `@QuarkusTest` | SET/GET/DEL reais, expiração por TTL (TTL curto de teste), `INCR` de versão |
| Contract tests dos endpoints cacheados (RestAssured) | estender `*ContractTest` existentes | Resposta idêntica com cache quente/frio; **isolamento**: usuário B nunca recebe payload de A (perfil, inventário, amigos, extrato); catálogo igual para todos |
| Invalidação after-commit | integração: escrita (buy/grant/ban/CRUD) seguida de leitura | Valor novo imediatamente após commit; **rollback não evicta** (forçar exceção no caso de uso e reler o valor antigo); ban torna o perfil/principal inválidos na requisição seguinte |
| Falha do Redis | integração: parar o Redis / desligar `CACHE_ENABLED` | Endpoint responde 200 com dado do Postgres (latência maior, sem erro); API sobe com Redis fora |
| Concorrência / stampede | teste com N threads no mesmo miss (adapter) | Delegate executado 1× (single-flight); demais recebem o mesmo resultado |
| Regressão WS/gameplay | suites existentes `GameWebSocketContractTest`, matchmaking, E2E `tools/runner.js` | Nenhuma mudança de comportamento em salas/filas/turnos |
| Carga antes/depois | harness §10.3 adaptado | Mesmo mix com/sem cache: SQLs no Postgres, p50/p95/p99 por endpoint, erros = 0 |

### 11.2 Casos de segurança obrigatórios (Fase 3)

- Token com `tokenVersion` velha + snapshot em cache ⇒ 401 (comparação ocorre no hit).
- Banir usuário ⇒ requisição seguinte com token ainda válido é recusada
  (principal snapshot evictado + flag `banned`).
- Troca de senha / novo login (rotação de versão) ⇒ token anterior recusado.
- Admin com permissão revogada ⇒ `AdminChecker` nega mesmo havendo qualquer
  cache (rotas admin não cacheadas; se um dia forem, checagem precede o hit).
- Ban expirado (`expiresAt` no passado) ⇒ usuário **não** aparece banido após o
  reload — testar a regra de expiração dentro do snapshot (§6.6.4).

---

## 12. Plano de implementação incremental

Ordem pensada por **impacto × risco**: sobem primeiro catálogos (compartilhados,
sem dado pessoal, compra revalidada no banco), depois o principal (transversal,
exige gate de segurança), depois compostos por usuário, por último os sociais
mais acoplados. Cada fase é implantável e reversível sozinha (`CACHE_ENABLED`
+ flag por cache no adapter).

### Fase 0 — Spike de cliente, medição de base e decisões pendentes

- **Objetivo:** responder D1–D3 e as pendências C2/M1/S1 com evidência, antes de escrever cache.
- **Arquivos/pesquisa:** `api-quarkus/pom.xml` (clientes Redis × Native), `application.properties` (pool Agroal), harness `tools/benchmark/`, leitura dos casos de uso de autorização listados em S1.
- **Funcionalidades:** protótipo descartável do cliente Redis em branch (subir `redis:7-alpine` local, GET/SET/DEL com timeout, build Native de smoke); medir queries/req e latência concorrente (10/100/1000) dos endpoints candidatos; confirmar tamanhos de payload.
- **Testes:** build Native do protótipo; benchmark registrado em `docs/` (novo relatório, no padrão Fase 10).
- **Critérios de conclusão:** cliente escolhido e validado em Native; tabela de queries/req medida; S1 respondida (autorizações confirmadas ou bugs registrados); TTLs iniciais de §6.2 confirmados/ajustados.
- **Riscos:** cliente Redis com reflection pesada no Native (mitigação: registrar snapshots, §6.8); pool do Postgres pequeno demais mascarando o ganho (achei-lo-ia na medição).

### Fase 1 — Infraestrutura + adapter fail-open (sem cachear endpoint)

- **Objetivo:** Redis no ar nos dois composes, porta `CachePort` no `lal-core`, `RedisCacheAdapter` no Quarkus — provar resiliência **antes** de depender dele.
- **Arquivos prováveis:** `lal-core/.../shared/application/port/CachePort.java`; `api-quarkus/.../shared/infrastructure/cache/RedisCacheAdapter.java` (+ config); `api-quarkus/pom.xml` (cliente); `docker-compose*.yml`; `application.properties`; `.env*` (chaves novas, valores fora do git).
- **Funcionalidades:** config `app.cache.*` (§7.5); timeouts; circuit-breaker caseiro; single-flight; métricas do adapter (§10.1, formato D3); healthcheck do serviço Redis.
- **Testes:** unitários do adapter (fail-open, breaker, chave com/sem prefixo); integração subindo com Redis desligado (API funcional, cache no-op); smoke Native.
- **Critérios de conclusão:** API sobe e atende com Redis parado e com Redis lento (timeout artificial); nenhum endpoint usa cache ainda (comportamento idêntico); hit/miss zerados nos contadores.
- **Riscos:** baixo. É a fase que compra o direito de errar nas seguintes.

### Fase 2 — Catálogos compartilhados (P0)

- **Objetivo:** eliminar as leituras repetidas de ofertas, níveis e itens.
- **Arquivos prováveis:** decoradores em `features/shop`, `features/offers`, `features/levels`, `features/items` (infrastructure) + ganchos nos `*Config.java` e nos adaptadores `JpaOffer/JpaLevel/JpaItemRepository`; gancho no `OfferExpirationScheduler`.
- **Funcionalidades:** cache-aside de `shop:active-offers` (60 s), níveis (lista/detalhe/value, 300 s), `items:id` (300 s) com `items:version` (§6.4-A); evicções nas escritas de catálogo e no scheduler de expiração.
- **Testes:** contract (loja idêntica quente/fria para dois usuários); invalidação por CRUD admin e por expiração forçada; snapshot sem dado pessoal; medição SQL antes/depois.
- **Critérios de conclusão:** ≥90% de hit-rate nos catálogos em janela sem escrita admin por 5 min; nenhuma query `sp_offer_find_active`/`sp_level_*` entre hits (contagem no Postgres); compra continua recusando oferta desabilitada/expirada mesmo com catálogo quente.
- **Riscos:** cascata item→inventário (resolvida pelo versionamento); stale cosmético de loja ≤60 s (aceito, compra revalida).

### Fase 3 — Snapshot do principal (P1, gate de segurança)

- **Objetivo:** parar de consultar o Postgres para autenticar cada requisição.
- **Arquivos prováveis:** snapshot record + mapper (shared infra/security); decoradores de `UserPrincipalResolver`/`AdminPrincipalResolver` e de `CheckIfIsAdminService`; gancho de evicção em `JpaUserRepository.save/saveAll` e `JpaAdminRepository.save/delete`; pontos de rotação de `tokenVersion`.
- **Funcionalidades:** snapshot mínimo (§4/§6.6) com TTL 30 s + jitter; comparação de `tokenVersion` e regra de expiração de ban **dentro** do hit; evicção after-commit em todas as mutações enumeradas em §6.6.2.
- **Testes:** bateria §11.2 completa (revogação, ban, rotação, expiração de ban) — **bloqueante**.
- **Critérios de conclusão:** nenhuma query de principal por requisição em regime (hit-rate >95% por usuário ativo); testes de revogação verdes; revisão de segurança do desenho aprovada (R2).
- **Riscos:** janela residual de sessão revogada se uma evicção falhar — limitada a 30 s e mitigada pelo refresh não-cacheado (§6.6.3). Se o gate rejeitar, a fase é **adiada inteira** sem prejuízo das demais.

### Fase 4 — Perfil e inventário por usuário (P1)

- **Objetivo:** cachear `GET /user/me` e `GET /user/items` (hoje P2+P3).
- **Arquivos prováveis:** decoradores + snapshots em `features/user` e `features/inventory` (infrastructure); ganchos em `InventoryPersistence`/adaptadores de escrita listados em §6.5; wiring em `UserConfig`/`InventoryConfig`.
- **Funcionalidades:** snapshot de perfil a partir do `*Response` (sem campos sensíveis); inventário como lista-base por dono com filtro pós-hit; chave de inventário/perfil sensível a `items:version`.
- **Testes:** isolamento entre usuários; invalidação por compra/consume/equip/grant/nickname/fim de partida; rollback não evicta; equivalência quente/frio dos filtros.
- **Critérios de conclusão:** `GET /user/me` e `/user/items` sem SQL em regime (exceto 1ª leitura/escrita do dono); saldo exibido nunca diverge do banco além da janela de invalidação/TTL em teste de concorrência escrita×leitura.
- **Riscos:** writers fora da JVM (só procedures chamadas pelos nossos casos de uso hoje — enumerados em §6.5); payload de inventário grande para usuários “colecionadores” (medir na Fase 0; teto de tamanho no adapter: acima de N KB, não cacheia).

### Fase 5 — Sociais e extratos (P2)

- **Objetivo:** amigos (páginas/pendências), extrato do dono e meus tickets.
- **Arquivos prováveis:** decoradores em `features/friend`, `features/transaction` (leitura do dono), `features/ticket`; wiring nos respectivos `*Config.java`; evicção bilateral nas escritas de amizade.
- **Funcionalidades:** chaves por espectador/dono com página normalizada; TTL 30 s (amigos) / 60 s (extrato/tickets); índice de chaves por usuário se necessário (§5.5).
- **Testes:** isolamento (A não vê pendência de B); accept/remove dos dois lados reflete na leitura seguinte; extrato atualizado após compra/grant.
- **Critérios de conclusão:** hit-rate >80% em amigos sob polling simulado; staleness social ≤ TTL comprovada em teste; nenhum `findUsersById`/equipados por requisição em regime.
- **Riscos:** custo de snapshot (payload composto) — se a Fase 0 mostrar payload grande demais, limitar a cachear a página de amizades sem equipados e deixar equipados para o cache de perfil/inventário dos usuários (composição §7.3.2).

### Fase 6 — Endurecimento e decisão de escala

- **Objetivo:** calibrar com carga realista e decidir o que continua fora.
- **Atividades:** teste de carga 1.000 usuários virtuais (harness §10.3) com/sem cache; ajustar TTLs/`maxmemory`; avaliar lock distribuído **somente se** surgir 2ª instância; reavaliar item-a-item as linhas “—” da matriz §4 com métricas; registrar relatório no padrão `docs/benchmark/`.
- **Critérios de conclusão:** relatório antes/depois aprovado; hit-rates e SQLs evitados por cache registrados; decisão explícita sobre multi-instância (que **exige** antes o projeto de externalizar atores/filas/WS — fora deste plano, §13-R4).
- **Riscos:** tratar sintoma (polling) em vez de causa (cliente que poderia usar push WS para amigos/perfil) — registrar como oportunidade de produto, não de cache.

### 12.3 Pendências consolidadas

| ID | Pendência | Onde resolver |
|---|---|---|
| C2 | Tamanho real do pool Agroal em produção (default?) e nº de conexões do Postgres | Fase 0 |
| C3 | Chamadores de `findBiggestLevel`/`findByLevel` no level-up (stale afetaria recompensa?) | Fases 0/2 |
| C4 | Caminho exato de escrita de stats no fim de partida (`UpdateStatsService` → `save`?) | Fase 4 (gancho cobre se convergir em `save`) |
| S1 | Autorização real de `GET /user`, `/user/username/{u}`, `/user/{id}/items`, leituras de catálogo | Fase 0 (bloqueante p/ Fase 4) |
| M1 | Métricas de produção por endpoint (frequência/polling real) | Fase 0 |
| O1 | Sistema de coleta externo (Prometheus/Grafana?) existe fora do repo? | Fase 1 (D3) |
| D1 | Paridade com módulo Spring `api/` (cache só no Quarkus?) | Fase 0 |
| D2 | Cliente Redis: `quarkus-redis-client` × `quarkus-cache` (recomendado o primeiro) | Fase 0 |
| D3 | Exposição de métricas (SmallRye Metrics × MXBeans existentes × só logs) | Fase 0/1 |
| R2 | Aceite do risco residual do snapshot do principal (janela ≤30 s) | Gate da Fase 3 |

---

## 13. Riscos técnicos e decisões arquiteturais

| ID | Decisão / risco | Posição deste plano |
|---|---|---|
| R1 | **Cachear no caso de uso × no repositório × no HTTP** | Híbrido proporcional (§7.3): decorador de leitura onde o input já traz a identidade; decorador de adaptador para catálogos lidos por muitos casos de uso; HTTP está fora (misturaria transporte com regra e pularia autorização). |
| R2 | **Snapshot do principal é aceitável?** | Tecnicamente desenhável com segurança (§6.6), mas a decisão é de produto/segurança, não de performance. Fica atrás de gate próprio (Fase 3). Se rejeitado, o plano perde o maior ganho transversal e mantém todos os demais. |
| R3 | **TTL como consistência** | Rejeitado como mecanismo único. TTL é teto de erro; consistência vem de evicção after-commit enumerada (§6.5) + revalidação nas decisões (compra/saldo/sessão nunca leem cache). |
| R4 | **Redis resolve escala horizontal?** | **Não, contra o jogo em si.** Salas/filas/WS são estado local (P9). Este plano alivia o Postgres; escalar a API para N instâncias exige externalizar atores, filas e registry (projeto separado, com Redis pub/sub ou equivalente). Não prometer o contrário. |
| R5 | **Rate limit multi-instância no Redis** | Candidato legítimo (contadores atómicos por `userId`/IP), mas é feature nova com semântica própria (janela deslizante × fixa atual) — fora do escopo de cache deste plano; registrar para quando R4 for atacado. |
| R6 | **Serializar domínio direto** | Rejeitado (§6.8): mutabilidade, polimorfismo e campos sensíveis. Snapshots dedicados por feature, versionados. |
| R7 | **Persistência do Redis** | Desligada de propósito (§9.1): nada autoritativo vive no cache; persistir só adiciona custo e risco de ressuscitar dado velho após deploy de schema. |
| R8 | **Overengineering a evitar** | Sem lock distribuído, sem cache-negativo, sem compressão, sem índice invertido item→donos, sem abstração genérica de cache por anotação — cada um só entra se a medição da Fase 0/6 exigir. |
| R9 | **Módulo Spring (`api/`)** | Recomendado: não implementar lá (D1). O `lal-core` recebe apenas a interface `CachePort`; se o rollback voltar a ser necessário, o sistema funciona sem cache e perde só performance. |
| R10 | **Stale em “favor” do jogador** (ex.: saldo exibido pré-compra) | Aceito apenas em **exibição**: perfil/inventário podem atrasar ≤TTL/evicção; toda decisão (comprar, consumir, equipar, autenticar refresh) relê o Postgres na transação do caso de uso. |

### Resumo executivo das decisões

1. **Escopo curto e seguro:** 1 instância, cache-aside fail-open, só `api-quarkus`.
2. **Ordem:** catálogos (loja/níveis/itens) → principal (gate de segurança) → perfil/inventário → sociais/extratos.
3. **Consistência:** evicção after-commit reutilizando `AfterCommitRunner`; TTL curto onde a segurança importa (principal/perfil/amigos), longo onde o dado é catálogo.
4. **Segurança:** autorização antes do hit; chave sempre com o dono do dado; snapshot sem segredos; Redis privado por rede+senha.
5. **Nada de gameplay:** salas, filas, turnos e sessões ficam fora — cache HTTP não toca o actor model nem o refresh token.
6. **Medir antes:** Fase 0 existe para trocar as estimativas deste documento (contagem de queries por leitura de código) por números, e para fechar D1–D3/S1.

---

*Fim do plano. Nenhum arquivo de código, configuração ou infraestrutura foi alterado nesta etapa — apenas este documento foi criado.*
