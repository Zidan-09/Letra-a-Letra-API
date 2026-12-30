# Plano de Migração: Spring Boot → Quarkus

> **Documento de planejamento (v2).** Nenhuma alteração de código, dependência ou configuração foi feita na elaboração deste plano. Todos os dados são baseados em auditoria direta do código-fonte do repositório (auditoria original: 29/12/2026; revisão do plano: mesma data).
>
> **Prioridade absoluta:** preservar 100% do comportamento funcional e reduzir o consumo de memória sem comprometer a qualidade arquitetural existente. Todos os dados atuais do banco de dados devem ser mantidos — **a migração não altera o schema nem os dados do PostgreSQL.**

---

## Índice

1. [Resumo executivo](#1-resumo-executivo)
2. [Diagnóstico da arquitetura atual](#2-diagnóstico-da-arquitetura-atual)
3. [Inventário de tecnologias](#3-inventário-de-tecnologias)
4. [Inventário funcional](#4-inventário-funcional)
5. [Mapeamento Spring Boot → Quarkus](#5-mapeamento-spring-boot--quarkus)
6. [Arquitetura de destino](#6-arquitetura-de-destino)
   - 6.5 [Eliminação dos vazamentos no núcleo](#65-eliminação-dos-acoplamentos-externos-no-núcleo-domainapplication)
   - 6.6 [Compartilhamento do núcleo entre Spring e Quarkus](#66-estratégia-de-compartilhamento-do-núcleo-entre-spring-boot-e-quarkus)
   - 6.7 [Estratégia de WebSockets](#67-estratégia-de-websockets)
7. [Estratégia de migração](#7-estratégia-de-migração)
8. [Plano detalhado por fases](#8-plano-detalhado-por-fases)
9. [Estratégia de testes](#9-estratégia-de-testes)
10. [Estratégia de benchmarks](#10-estratégia-de-benchmarks)
11. [Alpine Linux e compilação Native](#11-alpine-linux-e-compilação-native)
12. [Plano de deploy](#12-plano-de-deploy)
13. [Riscos e mitigações](#13-riscos-e-mitigações)
14. [Critérios de aceitação](#14-critérios-de-aceitação)
15. [Checklist de conclusão](#15-checklist-de-conclusão)
16. [Pendências de investigação e decisões humanas](#16-pendências-de-investigação-e-decisões-humanas)

---

## 1. Resumo executivo

### 1.1 Situação encontrada

A API é uma aplicação Spring Boot **4.1.2** (Java 21, Maven, módulo único) com **1.360 classes em `src/main`** e **229 arquivos de teste** (763 testes na última execução, 0 falhas), organizadas em **18 features** seguindo Feature First + DDD + Clean Architecture.

O núcleo de negócio está bem isolado: **Domain (400 classes) e Application (331 classes) são Java puro**, sem dependência de JPA, Jackson, Lombok, validação ou injeção de framework. A auditoria de pureza confirmou:

- **0** imports de `jakarta.persistence`, `jakarta.validation`, `lombok`, `com.fasterxml` ou `org.hibernate` em Domain/Application.
- **0** imports de Infrastructure em Domain/Application (e vice-versa, exceto os casos listados abaixo).
- **0** imports de `shared` para `features` (garantido por teste de arquitetura existente).

**Exceções pontuais detectadas (75 arquivos)** — os únicos acoplamentos a framework nas camadas internas (detalhamento e plano de eliminação em §6.5):

| Vazamento | Escopo | Arquivos |
|---|---|---|
| `org.springframework.data.domain.Page` / `Sort` | Domain (contratos de repositório e records `*Page`) | 20 |
| `org.springframework.data.domain.Page` / `Sort` | Application (use cases, inputs, outputs, ports) | 53 |
| `org.springframework.web.socket.WebSocketSession` | Application (port `AdminSessionRepository`) | 1 |
| `jakarta.annotation.Nullable` | Application (port `AuditService`) | 1 |

Isso é uma **vantagem decisiva**: a migração não reescreve negócio — substitui-se a casca de infraestrutura (628 classes em `*/infrastructure/*`).

### 1.2 Objetivo da migração

Substituir o ecossistema Spring Boot (Web, Security, Data JPA, Scheduling, Mail, Actuator) pelo ecossistema Quarkus, mantendo:

- Domain e Application como núcleo Java puro, **eliminando os 75 acoplamentos restantes antes da migração** (§6.5).
- Uma **única cópia do núcleo** compartilhada durante a transição (§6.6) — sem divergência entre implementações.
- Todos os **87 endpoints HTTP**, seus contratos JSON, códigos de status e comportamento de erro.
- **2 endpoints WebSocket** (`/ws/game`, `/ws/admin`) com protocolo de mensagens idêntico (biblioteca escolhida via spike, §6.7).
- **4 tarefas agendadas** + 2 pools de `ScheduledExecutorService` + modelo de atores do jogo.
- Autenticação JWT, refresh tokens rotativos em banco, permissões de admin, rate limit e CORS.
- **Schema e dados do PostgreSQL inalterados.**

### 1.3 Números da auditoria

| Métrica | Valor |
|---|---|
| Classes `src/main` | 1.360 (Domain 400, Application 331, Infrastructure 628, raiz/shared) |
| Arquivos de teste | 229 (763 testes Surefire, 0 falhas) |
| Features | 18 (12 com controllers HTTP) |
| Controllers `@RestController` | 81 |
| Endpoints HTTP | 87 |
| Casos de uso (`*UseCase`) | 100 (99 + decorator `TransactionalUseCase`) |
| Ports (application + shared) | 43 |
| Contratos de repositório no domain | ~75 |
| Entidades JPA | 25 (+5 `@Embeddable`) |
| Interfaces Spring Data (`JpaRepository`) | 25 |
| Adaptadores JPA (`Jpa*Repository`) | 16 |
| `@Query` (28 JPQL + 11 nativas) | 39 |
| Stored procedures chamadas via `JdbcTemplate` | 6 |
| Imports cruzados entre features | 821 (12+ pares cíclicos) |
| Endpoints WebSocket | 2 (`/ws/game`, `/ws/admin`) |
| Tipos de mensagem WS de entrada (`@JsonTypeName`) | 14 + 11 sub-ações |
| Tipos de resposta WS | 25+ |
| `@Scheduled` | 4 |
| `CommandLineRunner` | 2 |
| `@ExceptionHandler` no advice global | 21 |
| Arquivos com Lombok | 173 (todos em infrastructure) |
| Testes E2E Node (`tools/`) | 17 arquivos + 17 flows |

---

## 2. Diagnóstico da arquitetura atual

### 2.1 Estrutura de módulos e pacotes

```
com.letraaletra.api
├── ApiApplication.java                 (1 classe raiz)
├── infrastructure/persistence/         (1 classe: ProcedureExceptionTranslator)
├── shared/
│   ├── domain/          (27 classes: DomainException, hierarchy, security contracts)
│   ├── application/     ( 8 classes: UseCase, TransactionalUseCase, 6 ports)
│   └── infrastructure/  (44 classes: config, filters, WS, audit, transaction, services)
└── features/<18 features>/
    ├── domain/          (373 classes)
    ├── application/     (323 classes: usecase, input, output, port)
    └── infrastructure/  (583 classes: controller, persistence, presentation, config,
                          websocket, scheduler, service, bootstrap, loader, backfill)
```

**Distribuição por feature (main/test):** game 238/26, user 202/43, admin 149/16, items 75/19, offers 71/16, friend 71/18, inventory 66/15, player 63/3, participant 62/11, levels 59/10, ticket 56/12, transaction 42/0, audit 37/9, matchmaking 25/3, ranking 24/3, shop 15/4, queue 13/0, reward 11/2.

### 2.2 Ports & adapters

- **Ports de domínio** (`features/*/domain/repository/**`, ~75 interfaces): `ItemRepository`, `GameRepository`, `FindUsers`, `GetLevels`, etc.
- **Ports de aplicação** (`features/*/application/port/**`, 37) + `shared/application/port` (6): `EmailSenderService`, `TransactionalExecutorService`, `AdminChecker`, `WsSessionCloser`, `RefreshTokenGenerator`, `GoogleTokenService`, `GameQueryService`, etc.
- **Adaptadores** em `features/*/infrastructure/**`, `@Service`/`@Repository`/`@Component`, injetados por construtor.
- **Wiring**: use cases são **POJOs puros** (sem anotação), montados em classes `*Config` (16 arquivos) e envolvidos por `new TransactionalUseCase<>(useCase, transactionExecutor)` — **98 ocorrências**. Controllers injetam `UseCase<Input, Output>` por interface.

### 2.3 Violações arquiteturais detectadas (fatos)

1. **`Page`/`Sort` do Spring Data em Domain (20) e Application (53)** — acoplamento tecnológico no núcleo. **Plano de eliminação em §6.5 (Fase 1).**
2. **`WebSocketSession` (Spring) na port `AdminSessionRepository`** (application) — substituir por abstração própria (§6.5).
3. **`jakarta.annotation.Nullable`** na port `AuditService` — avaliar `Optional` ou contrato documentado (§6.5).
4. **Acoplamento cíclico entre features**: 821 imports cruzados, 12+ pares cíclicos (participant↔game, player↔game, user↔inventory, matchmaking↔queue, game↔user...). **Não bloqueia a migração** (tudo permanece no mesmo núcleo), mas **impede modularização por feature** (§6.6) e exige ordem de migração cuidadosa (§7.3).
5. **Classe fora da estrutura**: `com.letraaletra.api.infrastructure.persistence.ProcedureExceptionTranslator` (fora de `features/` e `shared/`).
6. **Ausência de testes dedicados** nas features `transaction` e `queue`.

### 2.4 Estado do build e das ferramentas

- Build package com sucesso (jar de 91 MB em `target/`, 23/10/2026; recompilação em 29/12/2026).
- CI (`.github/workflows/ci.yml`): só dispara em **push para `develop`**; roda `mvnw clean package` + suíte E2E Node com perfil `test` e MailHog como service container; health probe em `http://localhost:8080/actuator/health`.
- `docs/` está **vazio e no `.gitignore`** — este documento não será versionado pelo Git (Pendência P10).
- `docker/postgres/*.sql` (schema real: 25 CREATE TABLE, 16 functions, 9 procedures, 35 indexes) também está no `.gitignore` — **existe apenas localmente** (Pendência P9).

---

## 3. Inventário de tecnologias

### 3.1 Dependências ativas (pom.xml)

| Dependência | Versão | Papel | Uso verificado no código |
|---|---|---|---|
| `spring-boot-starter-parent` | 4.1.2 | Build/BOM | pom |
| `spring-boot-starter-webmvc` | (BOM) | HTTP server | 81 controllers |
| `spring-boot-starter-security` | (BOM) | Filtro de segurança | `SecurityConfig`, `JwtAuthenticationFilter` |
| `spring-boot-starter-data-jpa` | (BOM) | Persistência | 25 repositórios, 25 entidades |
| `spring-boot-starter-websocket` | (BOM) | WebSocket cru | `/ws/game`, `/ws/admin` |
| `spring-boot-starter-validation` | (BOM) | Bean Validation | 157 imports `jakarta.validation` |
| `spring-boot-starter-mail` | (BOM) | SMTP | `SpringEmailSender` + 3 templates HTML inline |
| `spring-boot-starter-actuator` | (BOM) | Health | `/actuator/health` (usado por CI, scripts e painel) |
| `jjwt-api/impl/jackson` | 0.12.6 | JWT HMAC | `JsonWebTokenService` |
| `org.postgresql:postgresql` | (BOM) | Driver | datasource |
| `com.google.api-client:google-api-client` | 2.3.0 | Google ID token | `GoogleConfig`, `GoogleAuthTokenService` |
| `software.amazon.awssdk:s3` | 2.31.74 | Cloudflare R2 (S3 API) | `CloudflareR2ItemAssetStorage` |
| `org.sejda.imageio:webp-imageio` | 0.1.6 | Conversão WebP | `WebpItemImageConverter` |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | 3.0.3 | Swagger UI | `OpenApiConfig`; **desabilitado em prod** |
| `org.projectlombok:lombok` | 1.18.42 | Boilerplate | 173 arquivos, todos em infrastructure |
| `com.google.guava:guava` | 33.7.2-jre | util (depMgmt) | uso a verificar (Pendência P6) |
| `jakarta.validation-api` | 4.0.0-M1 | validação (depMgmt) | via starter |
| `com.h2database:h2` | (BOM) | teste | perfil `test` |
| `logback.version` (property) | 1.6.5 | logging | `logback-spring.xml` customizado |
| `jackson-2-bom` 2.21.8 / `jackson-bom` 3.1.8 | — | JSON | **ambas presentes no jar** (Jackson 2 e 3 em uso) |

**Não presentes:** Flyway, Liquibase, Redis, MQ, MapStruct, Testcontainers, QueryDSL, Spring Retry, OAuth2 resource server (o JWT é manual).

### 3.2 Configuração (4 arquivos `.properties`, sem YAML)

| Grupo | Base | dev | prod | test |
|---|---|---|---|---|
| Porta | `${PORT:8080}` | 8080 | `${PORT}` | 8080 |
| Datasource | `${DB_URL/DB_USER/DB_PASSWORD}` | igual | igual | H2 mem `create-drop`, `H2Dialect` |
| JPA | — | `ddl-auto=validate` | `ddl-auto=validate`, `open-in-view=false` | `create-drop` |
| JWT | secret/exp/refresh via env | — | — | valores hardcoded |
| Google | `client-id=${CLIENT_ID}` | — | — | dummy |
| R2 | 5 props `${CLOUDFLARE_*}` | — | — | dummy |
| Mail | — | MailHog `mail:1025` | SMTP Gmail 587 STARTTLS | `localhost:1025` |
| CORS | `${CORS_ALLOWED_ORIGINS}` | — | — | `http://localhost:5173` |
| Actuator | `health.mail=false` | default | expõe só `health`, details never | expõe `health` |
| springdoc | — | `/index.html`, `/docs` | **desabilitado** | como dev |
| `.env` import | — | — | `spring.config.import=optional:file:.env[.properties]` | — |

**19 variáveis de ambiente referenciadas:** `PORT`, `JWT_SECRET`, `JWT_EXPIRATION`, `REFRESH_EXPIRATION`, `REFRESH_RECOVERY_WINDOW`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `CLIENT_ID`, `CLOUDFLARE_TOKEN`, `CLOUDFLARE_ACCESS_KEY_ID`, `CLOUDFLARE_SECRET_ACCESS_KEY`, `CLOUDFLARE_BUCKET_NAME`, `CLOUDFLARE_PUBLIC_URL`, `CORS_ALLOWED_ORIGINS`, `ADMIN_BOOTSTRAP_PASSWORD`, `RATE_LIMIT_ENABLED`, `MAIL_USERNAME`, `MAIL_PASSWORD` (+ `SPRING_PROFILES_ACTIVE` e `DB_NAME` usados só pelo compose).

**Sem configuração Hikari, sem batch de Hibernate, sem dialeto Postgres explícito.**

### 3.3 Logging

`logback-spring.xml` (68 linhas) com:
- Appender customizado **`WebSocketAppender`** (`features/admin/infrastructure/logging`) — envia log ao painel via `/ws/admin`.
- **`AUDIT_ADMIN_FILE`** → `logs/admin/latest.log` com rollover diário, `maxHistory=90`.
- **`AUDIT_GAME_SIFT`** → `SiftingAppender` por MDC `gameLogPath` → `logs/game/<uuid>/...`.
- Console com padrão ISO-8601. **Sem `AsyncAppender`.**
- Endpoints HTTP de leitura de logs: 6 em `FindGameLogsController` + 2 em `FindAdminLogsController` (servem arquivos de `logs/`).

### 3.4 Deploy atual

- **Dockerfile**: 2 estágios (`maven:3.9-eclipse-temurin-21` → `eclipse-temurin:21-jdk`), `java -jar app.jar`, **sem flags de JVM, sem HEALTHCHECK, sem USER, sem EXPOSE**.
- **docker-compose.yml**: `postgres:16` (init via `docker/postgres/*.sql`), `mailhog`, `app` (perfil dev, sem healthcheck).
- **Produção**: `scripts/start.sh` → `docker run -d --restart unless-stopped --env-file .env -p 8080:8080` (container `letra-a-letra-api`).
- **Cloudflare Tunnel, painel administrativo e demais serviços não estão neste repositório** (Pendência P7: o painel é consumidor externo desta API).

---

## 4. Inventário funcional

### 4.1 Controllers e endpoints (87)

> Success envelope padrão: `{"success": true, "data": ...}` (`SuccessResponse`). Page: `{"content","page","size","totalElements","totalPages","first","last"}` (`PageResponse`). Errors: `{"success": false, "code", "message"}` (`ErrorResponse`).

**user (17)** — base `/user`
| Método/Path | Obs | Status |
|---|---|---|
| POST `/user` | registro | **201** |
| POST `/user/auth` | login | 200 |
| POST `/user/auth/google` | Google ID token | 200 |
| POST `/user/auth/refresh` | rotação de refresh | 200 |
| POST `/user/auth/logout` | | **204** |
| POST `/user/auth/forgot-password` \| `verify-reset-code` \| `reset-password` | | **204** |
| GET `/user/me`, GET `/user` (Pageable), GET `/user/username/{username}`, GET `/user/transactions` | | 200 |
| PATCH `/user/nickname` | | 200 |
| PATCH `/user/{userId}/ban` \| `unban` \| `grant-reward` \| `wallet/revoke` | | **204** |

**admin (13)** — `POST/GET/PUT/DELETE /admin...`
`PATCH /admin/activate` (204, permitAll, QP `token`), `POST /admin/auth` (200), `POST /admin` (200, `synchronized`), `PUT /admin/{adminId}` (200, `synchronized`), `DELETE /admin/{adminId}` (200), `GET /admin` (PageResponse), `GET /admin/me`, `GET /admin/email/{email}`, `POST /admin/auth/forgot-password|verify-reset-token|reset-password` (204), `GET /admin/logs/admin` + `/{file}` e `GET /admin/logs/game` + 5 sub-rotas (List&lt;String&gt; / Resource).

**audit (3)** — `/admin/audit`: `GET /admin/audit` (13 query params + paginação), `GET /admin/audit/resource/{type}/{id}`, `GET /admin/audit/user/{userId}`.

**friend (8)** — `/friend`: `POST /request`, `PATCH /accept|reject|remove|cancel`, `GET /`, `/pending`, `/pending/sent`.

**game (5)** — `GET /game`, `/game/public`, `/game/active`, `/game/code/{code}`, `/game/active/room-name/{roomName}` (nota: mappings sem barra inicial `path = "game"`).

**inventory (5)** — base `/user`: `GET /user/items`, `GET /user/{userId}/items`, `POST /user/items/{itemId}/equip|consume`, `DELETE /user/items/{itemId}` (204).

**items (7)** — `/admin/items`: `POST` (multipart), `PUT /{itemId}` (multipart), `DELETE`, `GET /{itemId}`, `GET /`, `PATCH /{itemId}/enable|disable`.

**levels (5)** — `/level`: `POST`, `GET /{levelId}`, `GET /value/{value}`, `GET /` (Page), `PUT /{levelId}`.

**offers (6)** — `/offer`: `POST`, `GET /{offerId}`, `GET /` (Page), `PATCH /enable/{offerId}|disable/{offerId}`, `DELETE /{offerId}`.

**shop (2)** — `/shop/offers`: `GET /`, `POST /{offerId}/buy`.

**ticket (6)** — `POST /ticket`, `GET /ticket/my`, `GET /ticket/{ticketId}`, `GET /admin/ticket` (filtros), `GET /admin/ticket/user/username/{username}`, `PATCH /admin/ticket/{ticketId}/resolve`.

**transaction (4)** — `/transaction`: `GET /` (Page), `GET /{transactionId}`, `GET /user/{userId}`, `GET /user/username/{username}`.

**12 endpoints retornam 204, 1 retorna 201, 2 retornam `List<String>` cru, 3 retornam `Resource` (download).**

### 4.2 WebSocket (protocolo cru — sem STOMP)

| | `/ws/game` | `/ws/admin` |
|---|---|---|
| Config | `GameWebSocketConfig` (`@EnableWebSocket`) | `AdminWebSocketConfig` |
| Handler | `MainWebSocketEndpoint` (TextWebSocketHandler) | `AdminWebSocketHandler` (push apenas) |
| Auth | `AuthHandshakeInterceptor` — JWT em `?token=` | `AuthHandshakeAdminInterceptor` — exige role ADMIN |
| Origins | `*` | `${cors.allowed-origins:*}` |
| Roteamento | `WsRequestRouter` → mapa `Class → RoomRequestHandler` | — |
| Validação | `jakarta.validation.Validator` no inbound | — |

- **Inbound** (`@JsonTypeInfo(property="type")`): `CREATE_GAME`, `JOIN_GAME`, `LEFT_GAME`, `START_GAME`, `PLAYER_ACTION` (+11 sub-ações via `PlayerActionRequestDispatcher`: Blind, Block, DetectTraps, Freeze, Immunity, Lantern, Reveal, Spy, Trap, Unblock, Unfreeze), `DISCARD_POWER`, `BAN_PARTICIPANT`, `KICK_PARTICIPANT`, `SWAP_POSITION`, `UNBAN_PARTICIPANT`, `MATCHMAKING_GAME`, `EXIT_MATCHMAKING`, `RANKING_GAME`, `EXIT_RANKING`.
- **Outbound** (`@JsonTypeInfo(property="event")`, 25+ tipos): `GAME_CREATED`, `PARTICIPANT_JOIN/LEAVE/BANNED/KICKED/DISCONNECTED/RECONNECTED`, `GAME_STARTED`, `GAME_OVER`, `PLAYER_ACTION_RESULT`, `POWER_DISCARDED`, `MATCHMAKING_GAME`, `EXIT_MATCHMAKING`, `RANKING_GAME`, `EXIT_RANKING`, `POSITIONS_UPDATED`, `MODERATION_MESSAGE`, `METRICS`, `LOG`, `ERROR`, etc.
- **Semânticas críticas a preservar:**
  - `WsMessageSender` injeta **`eventId` (UUID)** em cada frame (exceto `FriendBroadcastService` e `AdminBroadcastService`, que serializam por conta própria **sem** `eventId`).
  - Sessão única por usuário: anterior é fechada; sessão envolvida em `ConcurrentWebSocketSessionDecorator(bufferSize=8192, sendTimeLimit=10s)`.
  - Subtipos WS registrados em `JacksonConfig` a partir dos beans `RoomRequestHandler` (falha no startup se faltar `@JsonTypeName`).
  - `AfterCommitRunner` envia notificações **após commit** da transação.
  - Listeners de ciclo de vida: `ParticipantDisconnectListener`, `ParticipantReconnectListener`; `DisconnectManager` com pool próprio (10 threads).
  - Erros → frame `{"event":"ERROR","message":...}` apenas para usuários conhecidos.

### 4.3 Segurança (detalhamento)

- **`SecurityConfig`**: `SecurityFilterChain` stateless, CSRF off, `permitAll`: `POST /user`, `/user/auth/**`, `/admin/auth/**`, `/ws/**`, `/actuator/health`, `/admin/activate` (+ `/h2-console/**`, `/index.html`, `/swagger-ui/**`, `/docs` fora de prod). Demais: `authenticated()`. **Sem regras de role na URL.** Entry point: `sendError(401/403)` (dispatch do container, **não** JSON do advice).
- **`JwtAuthenticationFilter`**: lê Bearer, decodifica via `JsonWebTokenService` (jjwt HMAC), resolve principal por claim `role` (`UserPrincipalResolver`/`AdminPrincipalResolver`), seta `SecurityContextHolder` com `AuthenticatedUser` e **lista de authorities vazia**. **Falhas são engolidas** (`catch (Exception ignored)`) — token inválido = anônimo.
- **JWT**: claims `sub` (UUID), `role`, `tokenVersion` (UUID), `iat`, `exp`. Segredo e expiração via env. Invalidação por comparação de `tokenVersion` (rotacionada em `AuthAdminUseCase`, `ResetAdminPasswordUseCase`, `ResetPasswordUseCase` — **não** em login de usuário).
- **Refresh tokens (não-JWT)**: 32 bytes `SecureRandom` → Base64URL; armazenado como **SHA-256 hex** em `UserSession` (entidade JPA) com janela de recuperação e rotação; reuso = revogação `TOKEN_REUSE`. Locks pessimistas (`PESSIMISTIC_WRITE`) em `findByUserIdForUpdate`/`findByTokenHashForUpdate`.
- **Senhas**: `BCryptPasswordEncoder` instanciado diretamente (força 10) em `BCryptPasswordService`.
- **Reset de senha**: código de 6 dígitos com SHA-256, expiração 15 min, máx. 5 tentativas; serviço alternativo `@Profile("test")` sempre retorna `123456`.
- **Autorização**: sem anotações de método. Modelo `PermissionKey` × `PermissionAction` aplicado pelo port `AdminChecker` → `CheckIfIsAdminService` chamado **dentro dos use cases** (e em 2 controllers de logs).
- **Google**: só verificação de ID token (`GoogleIdTokenVerifier`, audience = client-id).
- **CORS**: `CorsConfig` separado (não encadeado no Security): origens de `${cors.allowed-origins}`, `allowCredentials=true` (ou `*` patterns sem credentials), 6 métodos, headers `*`.
- **Rate limit**: `RateLimitFilter` `@Order(1)`, janela fixa 30 req/60s por `remoteAddr:URI` em mapa (máx. 2000 janelas), em ~30 rotas específicas → **429** + `Retry-After` + JSON próprio.
- **Filtros/interceptadores**: `RequestCorrelationFilter` (MDC requestId), `AuditInterceptor` (HandlerInterceptor global, log de auditoria por request), handshake interceptors WS.

### 4.4 Agendamento e assincronismo

| Componente | Mecanismo | Frequência |
|---|---|---|
| `MetricsScheduler` | `@Scheduled(fixedRate)` | 1000 ms → push `METRICS` p/ admin WS |
| `OfferExpirationScheduler` | `@Scheduled(fixedRate)` | 60000 ms |
| `MatchmakingScheduler` | `@Scheduled(fixedDelay)` | 10 ms |
| `DelayQueueTurnTimeoutManager.processLoop` (privado) | `@Scheduled(fixedDelay)` | 10 ms |
| `ScheduledRoomTimeoutManager` | `ScheduledExecutorService` próprio (pool 10) | timeout 5 min |
| `DisconnectManager` (participant) | `ScheduledExecutorService` próprio (pool 10) | — |
| Executor global | `ThreadPoolExecutor(cores, cores*2, 60s, Queue 10k, CallerRunsPolicy)` | — |
| Modelo de atores | `GameActorManager` + `CompletableFuture` | por comando |

- `@Async`: **0**. `ApplicationEventPublisher`: **0**. `@EventListener`: **1** (`ShutdownListener` → `ContextClosedEvent`).
- `CommandLineRunner`: `AdminBootstrap` (super-admin se tabela vazia) e `TransactionAuditBackfillRunner` (`@ConditionalOnProperty audit.backfill.enabled`).

### 4.5 Persistência (detalhamento)

- **25 entidades**, **sem `@GeneratedValue`** (IDs aplicados, majoritariamente UUID), **sem `@Version`**, **sem relacionamentos JPA** (tudo FK escalar), **sem `@Converter`**, **sem listeners de ciclo de vida**. Tabelas com nomes aspas (`"user"`).
- **25 repositórios Spring Data** (`SpringData*Repository`), ~25 queries derivadas, **39 `@Query`** (28 JPQL / 11 nativas em ticket), **5 `@Modifying`**, **2 `@Lock(PESSIMISTIC_WRITE)`** (UserSession), `JpaSpecificationExecutor` declarado mas **não usado** (ticket).
- **16 adaptadores Jpa\*** implementando os contratos do domínio; **6 deles chamam stored procedures via `JdbcTemplate`** (`sp_user_save`, `sp_admin_save`, `sp_game_save`, `sp_level_save`, `sp_offer_save`, purchase da shop) com **fallback JPA** se a procedure não existir.
- **JPQL dinâmico** com `StringBuilder` + `EntityManager.createQuery(Tuple)` em `JpaAuditEventRepository` (paginação manual `setFirstResult/setMaxResults`).
- **5 projeções de interface** (User, Ticket, AuditEvent, Transaction, UserItem).
- **Persistência em memória (não é estratégia dual)**: `InMemoryAdminSessionRepository` (sessões WS admin), `InMemoryThemeRepository` (themes.json), `InMemoryGameQueryService` (jogos ativos → `PageImpl`), `InMemoryQueueRepository` (fila de matchmaking), `InMemoryWsConnectionRegistry`.
- **Migrations**: **não há Flyway/Liquibase**. O schema vive em `docker/postgres/01..05*.sql`, executado **apenas na primeira criação do volume** (`docker-entrypoint-initdb.d`). `ddl-auto=validate` em dev/prod. **A migração para Quarkus não toca no schema — validação de schema é o mecanismo de segurança.**
- **Transações**: programáticas. `TransactionExecutor` (Spring `TransactionTemplate`) → decorator `TransactionalUseCase` (98 wirings). `@Transactional` só em 8 pontos (6 arquivos, todos infrastructure). `PersistedAuditRecorder` usa `PROPAGATION_REQUIRES_NEW`. `AfterCommitRunner` usa `TransactionSynchronizationManager`.
- **`ProcedureExceptionTranslator`**: traduz `DataAccessException`/`SQLException` (SQLStates `P0001`–`P0024`, `23505`, `23514`) para exceções de domínio — **depende da tradução de exceções do Spring** (tratado na Fase 4).

### 4.6 Integrações externas

| Integração | Classe | Observação |
|---|---|---|
| SMTP (Gmail/MailHog) | `SpringEmailSender` + `JavaMailSender` | 3 templates HTML inline em Java |
| Google ID token | `GoogleConfig`/`GoogleAuthTokenService` | só client-id/audience |
| Cloudflare R2 (S3) | `CloudflareR2ItemAssetStorage` (`@Profile("!prod")` → `LocalItemAssetStorage` em dev) | AWS SDK v2 |
| WebP | `WebpItemImageConverter` (webp-imageio) | |
| SpringDoc/OpenAPI | `OpenApiConfig`, `@Tag` em 81 controllers | desabilitado em prod |
| Logs → painel | `WebSocketAppender` → `/ws/admin` | |

### 4.7 Validação e erros

- Bean Validation apenas em **infrastructure** (DTOs/requests): 116 arquivos, `@NotNull`×57, 32 `@Valid` em controllers, **0 validadores customizados**. Validação programática também no inbound WS (`Validator`).
- `GlobalExceptionHandler` (`@RestControllerAdvice`, 560 linhas, **21 handlers**): mapeia `DomainException` → status via `DomainExceptionHttpMapper` (400/401/403/404/409/413/429/502), validação → 400 `INVALID_REQUEST`, `HttpMessageNotReadable` → 400 `INVALID_INPUT`, 404 `RESOURCE_NOT_FOUND`, 405, 409 `CONFLICT`, 413, 415, 406, `AccessDeniedException` → 403, `AuthenticationException` → 401, `ResponseStatusException` preserva status, `Exception` → 500 `INTERNAL_ERROR`. Cada handler grava atributo `AUDIT_EXCEPTION` e chama `HttpCommandFailureAuditor.recordFailure`.
- **Fora do advice**: 401/403 do Security (`sendError` do container) e 429 do rate limit (JSON próprio).

---

## 5. Mapeamento Spring Boot → Quarkus

| Spring Boot atual | Quarkus equivalente | Justificativa / ressalva |
|---|---|---|
| `spring-boot-starter-webmvc` (servlet, Tomcat) | **Quarkus REST (RESTEasy Reactive)** | Modelo JAX-RS; alta concorrência com menos threads/memória. Ver Pendência P2 (servlet vs JAX-RS). |
| `@RestController` + `@RequestMapping` | `@Path` + `@GET/@POST/...` + `@QueryParam/@PathParam` | Mapeamento 1:1 dos 87 endpoints; envelope e statuses idênticos. |
| `@Valid`/Bean Validation | **`quarkus-hibernate-validator`** | Implementação Jakarta standard; exige `ExceptionMapper` para reproduzir 400 genérico `INVALID_REQUEST`. |
| `spring-boot-starter-security` + filtro manual | **`quarkus-security`** + **`HttpAuthenticationMechanism` customizado** | A autenticação é 100% manual (jjwt + resolvers); reproduzir o mecanismo preserva o comportamento. Ver Pendência P3. |
| `jjwt` 0.12.6 | **manter jjwt 0.12.6** | Tokens existentes continuam válidos; trocar de lib evita divergência de claims/algoritmo. Em Native exige reflection (§11). |
| `SecurityConfig` (regras de URL) | `HttpSecurityPolicy` ou filtro no mecanismo | Reproduzir exatamente a lista `permitAll` + `authenticated`. |
| `CorsConfig` (`CorsConfigurationSource`) | `quarkus-vertx-http` (`quarkus.http.cors.*`) ou filtro próprio | Replicar `allowCredentials` por origem e defaults atuais. |
| `RateLimitFilter` (in-memory) | **Filtro próprio** (mesma lógica) | Lógica 100% própria — copiar sem alterações. |
| `spring-boot-starter-data-jpa` + Spring Data | **`quarkus-hibernate-orm`** + `quarkus-spring-data-jpa` (validação obrigatória, §6.3) | Ver matriz de validação na Fase 4 — não usar Panache. |
| `JdbcTemplate` (stored procedures) | **JDBC puro sobre Agroal** | Já é JDBC procedimental; tradução de erro reimplementada (Fase 4). |
| `TransactionTemplate` / `@Transactional` | **Narayana JTA** + `TransactionManager` programático | `TransactionExecutor` reimplementado (suspend/begin/commit p/ REQUIRES_NEW). |
| `TransactionSynchronizationManager` (`AfterCommitRunner`) | **`TransactionSynchronizationRegistry`** | API standard equivalente. |
| `spring-boot-starter-websocket` (raw) | **`quarkus-websockets-next`** (candidato preferencial) **ou `quarkus-websockets`** | Decisão após spike (§6.7). |
| `ConcurrentWebSocketSessionDecorator` | reimplementar wrapper (buffer + limites) | Sem equivalente direto; comportamento documentado e testável. |
| `@Scheduled` + `ThreadPoolTaskScheduler` | **`quarkus-scheduler`** | Suporta os 4 usos; timers de 10 ms exigem validação de carga (Pendência P4). |
| `ScheduledExecutorService` próprio | **manter** (`java.util.concurrent`) | Já é JDK puro — nenhuma mudança. |
| `CommandLineRunner` | **`@Observes StartupEvent`** | Ordem de inicialização equivalente; `@Transactional` → JTA. |
| `spring-boot-starter-mail` (`JavaMailSender`) | **`quarkus-mailer`** | Assíncrono por padrão — envolver em síncrono para preservar `EmailSendException` → 502. |
| `spring-boot-starter-actuator` (`/actuator/health`) | **`quarkus-smallrye-health`** com `quarkus.smallrye-health.root-path=/actuator/health` | **Caminho deve permanecer** `/actuator/health` (CI, scripts e painel fazem probe lá). |
| `GlobalExceptionHandler` (`@RestControllerAdvice`) | **`ExceptionMapper` JAX-RS** | Reproduzir os 21 handlers e o JSON `ErrorResponse` exatamente. |
| `sendError(401/403)` do container Spring | **reproduzir status + corpo exato** | **Corpo do erro de segurança precisa de caracterização** (Pendência P5). |
| `logback-spring.xml` (Sifting, WebSocket appender) | **JBoss LogManager + config equivalente** | Sifting → `RoutingAppender`; `WebSocketAppender` → reimplementar. Trabalho relevante (Fase 3/8). |
| `springdoc` | **`quarkus-smallrye-openapi`** | Só dev/test (prod já desabilita); path `/index.html` exige config. |
| Jackson 2 **e** 3 (mistura) | **Jackson 2 via `quarkus-rest-jackson`** (+ Jackson 3 se necessário) | Ver Pendência P8. |
| `spring-boot-starter-test`/`@DataJpaTest`/H2 | **JUnit 5 + Mockito + `quarkus-junit5` + `@QuarkusTest`** | Testes de domínio/application rodam **sem mudança** (POJOs). |
| Profiles (`@Profile`, `%prod`) | **MicroProfile Config + `%test`/`%prod`** | Mapear `@Profile("!test")`, `@ConditionalOnProperty`. |
| `${...}` em `.properties` | **MicroProfile Config** (mesmas chaves de env) | `spring.config.import=.env` **não existe** — usar `env_file` do Docker ou `smallrye-config-source-dotenv`. |
| Lombok | **manter** (só infrastructure) | Processado em compile-time; compatível. |
| Guava / webp-imageio / AWS SDK v2 / google-api-client | **manter no modo JVM**; Native exige análise | Riscos em Native listados em §11. |

---

## 6. Arquitetura de destino

### 6.1 Princípios mantidos

```
Quarkus REST (JAX-RS resources)  ─┐
Quarkus Security (mecanismo)      │  Infrastructure (adaptadores concretos)
Filters/Interceptors             │  - implementa ports do domain/application
Persistência (Hibernate ORM)     │  - única camada com anotações de framework
Scheduler/Mailer/WS               ─┘
            ↓ dependências apontam para dentro
Application (casos de uso — POJOs, sem framework)
            ↓
Domain (entidades, value objects, contratos — sem framework)
            ↓
[após Fase 1] zero imports de org.springframework / jakarta.annotation / websocket em ambas
```

- **Feature First preservado**: mesma árvore `features/<f>/{domain,application,infrastructure}`.
- **Wiring por CDI**: as 16 classes `*Config` atuais serão adaptadas para beans CDI (`@ApplicationScoped`) produzindo os mesmos use cases — **sem alterar os use cases**.
- **Injeção**: `@Inject` em infrastructure apenas; domain/application continuam sem anotação.
- **Testes de arquitetura existentes** continuam válidos e devem ser executados em toda fase, com **novos gates** adicionados (grep de imports proibidos — ver Fase 1).

### 6.2 Dependências Quarkus propostas

| Dependência Quarkus | Papel |
|---|---|
| `quarkus-rest` (+ `quarkus-rest-jackson`, `quarkus-rest-multipart`) | HTTP/JSON/multipart |
| `quarkus-hibernate-validator` | `@Valid` |
| `quarkus-security` | mecanismo de autenticação/autorização |
| `quarkus-hibernate-orm` + `quarkus-jdbc-postgresql` + `quarkus-agroal` | persistência |
| `quarkus-spring-data-jpa` | transição/compatibilidade (sujeito à matriz da Fase 4) |
| `quarkus-narayana-jta` | transações |
| `quarkus-scheduler` | 4 `@Scheduled` |
| `quarkus-websockets-next` **ou** `quarkus-websockets` | `/ws/game`, `/ws/admin` — decisão via spike (§6.7) |
| `quarkus-mailer` | e-mails |
| `quarkus-smallrye-health` | `/actuator/health` |
| `quarkus-smallrye-openapi` + `quarkus-openapi` | docs (dev) |
| `quarkus-junit5` + `quarkus-junit5-mockito` + H2 | testes |

**Não usar:** Panache (regra do enunciado — a persistência passa pelos contratos existentes), modularização por feature (§6.6).

### 6.3 Decisão de persistência e compatibilidade Spring Data

Os 16 adaptadores `Jpa*Repository` já isolam o Spring Data atrás de contratos do domínio. Estratégia em dois tempos:

**Etapa 1 (transição): `quarkus-spring-data-jpa`** para manter os 25 repositórios `SpringData*Repository` funcionando sem reescrita.
**Etapa 2 (após matriz de validação da Fase 4):** decidir, **repositório por repositório**, entre:
- **(A) manter** a extensão de compatibilidade como definitiva, ou
- **(B) substituir** o repositório por implementação própria sobre `EntityManager`/JDBC em infrastructure (mantendo o **contrato do domínio intacto**).

**Matriz de validação obrigatória (entregável da Fase 4 — preencher durante a migração, nunca presumir):**

| Recurso | Ocorrências | Como validar | Status |
|---|---|---|---|
| Queries derivadas (`existsByX`, `findByXIn`...) | ~25 | teste unitário por repositório | a validar |
| `@Query` JPQL (incl. text blocks, JOINs multi-entidade) | 28 | executar contra Postgres real | a validar |
| `@Query` nativa (ticket) | 11 | idem | a validar |
| `@Modifying` | 5 | teste de escrita + rollback | a validar |
| `@Lock(PESSIMISTIC_WRITE)` | 2 (UserSession) | teste de concorrência (2 transações) | a validar |
| Projeções de interface | 5 | comparação de resultados | a validar |
| Paginação (`Pageable`/`Page`/`Sort`) | 12+ controllers | contrato de paginação (Fase 1 + Fase 9) | a validar |
| JPQL dinâmico (`StringBuilder` + `Tuple`) | 1 (audit) | fora do Spring Data — validar em Hibernate ORM puro | a validar |
| Stored procedures via `JdbcTemplate` | 6 | JDBC Agroal + fallback (teste com/sem procedure) | a validar |
| Transações: `REQUIRES_NEW` (audit recorder) | 1 | teste de isolamento de rollback | a validar |
| Rollback e commit-on-exception (`TransactionalUseCase`) | 98 wirings | teste de exceção → rollback | a validar |
| Tradução de exceções (`ProcedureExceptionTranslator`) | 1 classe | portar captura p/ `SQLException`/`PersistenceException` — **mesmos SQLStates** | a validar |
| `JpaSpecificationExecutor` | declarado, **sem uso** | nenhum — remover só se provado inócuo | sem impacto |

**Regras:** preservar ports e contratos de persistência do domínio; **não introduzir Panache**; nenhum detalhe de persistência pode vazar para Domain/Application; a extensão Spring Data é **ferramenta de transição** — mantê-la como definitiva exige que 100% da matriz esteja verde e a decisão ser registrada.

### 6.4 Segurança de destino

- Mecanismo `HttpAuthenticationMechanism` customizado que **porta o `JwtAuthenticationFilter`**: mesmo fluxo (Bearer → jjwt → resolvers → principal `AuthenticatedUser` → falhas engolidas → anônimo).
- Política reproduzindo a lista `permitAll` exata.
- Manter **jjwt, BCrypt, SHA-256 de refresh tokens, `UserSession` JPA com locks** — todo o domínio de autenticação já é puro e permanece intacto.
- CORS, rate limit, `sendError(401/403)` — reimplementados com **paridade de status e corpo** (caracterização obrigatória, Pendência P5).

### 6.5 Eliminação dos acoplamentos externos no núcleo (Domain/Application)

> **Etapa específica anterior à migração** (Fase 1). Objetivo: Domain e Application sem **nenhuma** referência a framework, para que o núcleo seja compartilhável e portável (§6.6).

#### 6.5.1 Mapeamento de pontos afetados (antes de qualquer alteração)

| # | Ponto afetado | Camada | Arquivos | Como é usado hoje | Dependências do uso |
|---|---|---|---|---|---|
| 1 | Contratos de repositório que retornam `Page<T>` (`FindUsers`, `GetLevels`, `ItemRepository`, ~17 similares) | Domain | ~17 | retorno de listagem paginada | adaptadores constroem via `PageRequest.of(...)`; controllers leem via `PageResponse` |
| 2 | Records `*Page` (`UsersPage`, `LevelsPage`, `OffersPage`, `GamesPage`, `AdminsPage`, `FriendsPage`, `TicketsPage`, `TransactionsPage`, `ItemsPage`) que carregam `Sort` | Domain | 9 | transporte de página+ordenação dentro do domínio | usados por use cases e mappers |
| 3 | Use cases, Inputs, Outputs e ports que manipulam `Page<T>` (`getContent()`, `map()`, `getTotalElements()`...) | Application | ~53 | paginação de entrada/saída | leitura de dados da página + conversão para Output |
| 4 | Port `AdminSessionRepository` com `WebSocketSession` | Application | 1 | registro de sessões WS admin | implementação em memória + `AdminBroadcastService` |
| 5 | Port `AuditService` com `@Nullable` | Application | 1 | anotação de nulidade | implementação SLF4J |

**Antes de propor a substituição (atividade obrigatória da Fase 0):** extrair, por arquivo, o conjunto exato de membros de `Page`/`Sort` utilizados (ex.: `getContent`, `map`, `getTotalElements`, `getTotalPages`, `getNumber`, `getSize`, `hasNext`, `isEmpty`, `getSort`, `getDirection`) e os pontos onde `WebSocketSession` é passado entre camadas. **Não fazer substituição mecânica** — o design dos tipos próprios depende desse levantamento.

#### 6.5.2 Abstrações propostas

**Paginação e ordenação — tipos próprios em `shared/domain` (nível domínio, Java puro):**

```text
shared/domain/pagination/
├── PageResult<T>      // content, page, size, totalElements, totalPages, first, last
├── SortSpec           // lista de ordenações (property, direction)
└── SortDirection      // ASC | DESC
```

Justificativa da localização:
- Os **contratos de domínio** consomem o tipo → ele precisa estar no nível de domínio (`domain → application` é dependência proibida; `features → shared` já é permitido).
- **Zero dependências de framework** (records Java) — não introduz conceito de infraestrutura no domínio; a *paginação é um conceito de consulta do domínio*, não de infraestrutura.
- A infraestrutura (`Pageables`, adaptadores, `PageResponse`) continua responsável por **mapear** `PageResult` ↔ Spring `Page` (hoje) e `PageResult` ↔ tipos do Quarkus (depois) — o JSON `PageResponse` permanece **idêntico**.
- Alternativa descartada: colocar em `shared/application` — incompatível com o uso nos contratos de domínio.

**`WebSocketSession` — abstração própria em `shared/application/port` (ou port da feature admin):**

- Criar, por exemplo, `AdminSessionHandle` (port) com os métodos efetivamente usados (envio de frame, id, flag de conexão), implementada em infrastructure envolvendo a sessão concreta.
- A Application passa a depender apenas do port; a implementação Spring (hoje) e Quarkus (depois) fica inteira em infrastructure.
- Levantar antes: todos os chamadores de `AdminSessionRepository` e quais membros de `WebSocketSession` trafegam.

**`@Nullable`:**
- Avaliar caso a caso: se o valor ausente é parte do contrato → `Optional` (quando semanticamente adequado) ou remoção da anotação com contrato documentado no Javadoc do port.
- `jakarta.annotation` é biblioteca de anotações sem runtime de framework, mas a meta é **0 dependência externa** no núcleo — decisão registrada na Fase 0.

#### 6.5.3 Regras desta etapa

1. Mapear **todos** os pontos e dependências antes de propor alteração (6.5.1).
2. Preservar integralmente comportamento e contratos públicos (JSON, statuses, paginação).
3. Alterações em Domain/Application **somente nesta fase** (autorizada explicitamente por este plano).
4. Um commit por categoria (paginação → WS → `@Nullable`), com suíte completa verde após cada um.
5. Adicionar **gate de arquitetura**: teste que falha se `domain/` ou `application/` importarem `org.springframework.*`, `jakarta.*` (exceto decidido), `lombok`, `com.fasterxml.*` — reforço permanente dos testes existentes.
6. **Não** alterar endpoints, DTOs de entrada/saída ou o shape de `PageResponse`.

### 6.6 Estratégia de compartilhamento do núcleo entre Spring Boot e Quarkus

> Objetivo: **uma única cópia** de Domain/Application durante a transição — sem divergência, sem reescrita dupla. A auditoria mostrou 821 imports cruzados e 12+ pares de features cíclicos; portanto **18 módulos Maven por feature são inviáveis** (ciclos quebram ordenação de build).

#### Opções avaliadas

| Opção | Descrição | Esforço | Risco | Divergência | Veredito |
|---|---|---|---|---|---|
| **A — módulo único + cópia** | Manter o módulo atual e copiar domain/application para a árvore Quarkus | Baixo inicial | Alto (divergência silenciosa; 821 imports cruzados duplicados) | **Sim — alta** | **Rejeitada** |
| **B — módulo `core` compartilhado** | Extrair `domain/`, `application/` e camadas internas de `shared/` para um módulo Maven `lal-core`, consumido pelo app Spring **e** pelo app Quarkus | Médio | Médio (reestruturação de build; mitigável — dependências já apontam para dentro) | **Não** | **Recomendada** |
| **C — compartilhamento por fonte** | Módulo Quarkus adiciona os mesmos diretórios-fonte via `build-helper-maven-plugin` | Baixo | Médio (acoplamento oculto, testes duplicados, IDE/CI frágeis) | Não | Fallback se B falhar |
| **D — módulos por feature (18)** | Um Maven module por feature | Muito alto | **Inviável**: ciclos (game↔participant, user↔inventory, matchmaking↔queue...) | n/a | **Rejeitada — modularização excessiva** |

#### Estratégia recomendada: **B, em etapas**

1. **Pré-requisito (Fase 1):** eliminar os 75 acoplamentos — o `core` precisa ser 100% Java puro para ter **zero dependências externas**.
2. **Extração (Fase 2):**
   - Criar módulo `lal-core` contendo: `features/*/domain`, `features/*/application`, `shared/domain`, `shared/application` (+ testes de domínio/application correspondentes).
   - O módulo atual (app Spring) passa a depender de `lal-core`; infraestrutura permanece no app.
   - Criar o módulo app Quarkus dependendo do **mesmo** `lal-core`.
   - Packages permanecem `com.letraaletra.api` (sem mudança de namespace).
3. **Durante a transição:** CI mantém **as duas builds verdes** (Spring continua sendo o que roda em produção); qualquer mudança de negócio entra uma única vez, no `core`.
4. **Após cutover:** o `core` permanece como módulo (mantém testes e portabilidade) — reinlinear é opcional e fora do escopo.

**Comparação de impacto:**

| Aspecto | Antes (módulo único) | Com `lal-core` |
|---|---|---|
| Cópias do núcleo | 2 (se A fosse usada) | **1** |
| Testes de domínio/application | rodariam 2× | rodam 1× |
| Risco de divergência | alto | nulo |
| Esforço de extração | 0 | médio (mover fontes + ajustar poms/CI) |
| Acoplamento real | — | respeitado (deps já apontam para dentro; 0 imports infra→core indevidos) |

**Não forçar mais granularidade que as dependências reais:** nada de módulos por feature, por camada adicional ou por port. Um `core` + dois apps é o suficiente.

### 6.7 Estratégia de WebSockets

A API usa WebSocket **cru** (sem STOMP) com arquitetura própria de atores (`GameActorManager`) e dois endpoints. Comparação das opções Quarkus:

| Requisito real (auditoria) | `quarkus-websockets` (clássico) | `quarkus-websockets-next` |
|---|---|---|
| API Jakarta (`@ServerEndpoint`, `Session`) | ✔ nativa | ✖ API própria (`@WebSocket`, `WsConnection`) — mais próxima do modelo atual de sessão própria |
| Handlers bloqueantes despachando para atores (`CompletableFuture`) | ✔ `@OnMessage` bloqueante | ✔ suporte a blocking (`@Blocking`) e retorno `Uni` |
| Handshake com JWT em `?token=` + origin check | ✔ `Configurator`/`ServerEndpointConfig` | ✔ configuração de handshake/origem nativa |
| Envio concorrente ao mesmo cliente (Metrics 1 s + eventos de jogo) | sessão não é thread-safe por padrão — precisa wrapper (hoje existe o `ConcurrentWebSocketSessionDecorator`) | mecanismo de envio com backpressure/buffer próprio — **validar** |
| Sessão única por usuário (fecha a anterior) | ✔ lógica própria no registry | ✔ lógica própria no registry |
| Buffer 8192 / timeout 10 s | wrapper manual | verificar limites configuráveis |
| Reconexão / ciclo de vida (`onConnected`/`onDisconnected`) | ✔ `@OnOpen/@OnClose/@OnError` | ✔ eventos de conexão explícitos |
| Erro → frame `{"event":"ERROR"}` só para usuários conhecidos | lógica própria (mantida) | lógica própria (mantida) |
| Integração com ports existentes (`WsMessageSender`, `WsConnectionRegistry`) | ✔ adapter | ✔ adapter |
| Carga (1000 conexões) e latência | ✔ | ✔ (sobre Vert.x — potencialmente melhor) |

**Posição do plano:** `quarkus-websockets-next` é o **candidato preferencial** (API moderna, ciclo de vida explícito, backpressure), **mas sua adoção não é decidida aqui** — depende do spike da Fase 6, que valida os requisitos reais contra a implementação atual.

**Spike (Fase 6) — checklist mínimo:**

1. Conexão `/ws/game` com `?token=` válido e inválido (401 no handshake).
2. Repasse de mensagem JSON → handler stub → resposta com `eventId`.
3. **Envio concorrente** de 2 threads para a mesma sessão (sem interleave/exceção) — equivalente ao decorator atual.
4. Cliente lento: comportamento do buffer (overflow fecha? bloqueia?) — comparar com `bufferSize=8192, sendTimeLimit=10s`.
5. Sessão única: nova conexão fecha a anterior.
6. Reconexão e listeners de ciclo de vida.
7. Origin check (`/ws/game` `*`, `/ws/admin` origens configuradas).
8. Validação inbound com `jakarta.validation.Validator`.
9. Carga: 1.000 conexões, latência e estabilidade por 5 min.
10. Encerramento limpo (drain no shutdown).

**Critério de decisão:** a biblioteca que cobrir 10/10 sem mudanças de protocolo vence; empate → `websockets-next`; se nenhum cobrir → clássico + wrapper próprio. Resultado registrado em P18 antes da Fase 7.

---

## 7. Estratégia de migração

### 7.1 Abordagem: extração do núcleo + substituição incremental da casca

1. **Núcleo compartilhado único** (`lal-core`, §6.6) — nunca duas cópias de Domain/Application.
2. **A implementação Quarkus é a substituta da atual** — não é uma segunda API paralela: durante a transição existe apenas um *ambiente de comparação temporário* (Fase 9), removido após o cutover. Ao fim, **permanece apenas a API Quarkus**.
3. **Execução dual apenas para validação**: API Spring (produção) e API Quarkus (staging) contra **snapshots equivalentes** do mesmo banco — comparação semântica de respostas (§9).
4. **Rollback por release**: enquanto a migração não conclui, produção continua 100% no Spring. Cutover único na Fase 13.

**Alternativa avaliada e descartada:** migração in-place arquivo a arquivo — inviável porque o bootstrap Spring e o CDI do Quarkus disputam o mesmo classpath.

### 7.2 Regras inegociáveis da migração

1. **Domain e Application**: alterações somente na Fase 1 (eliminação de acoplamentos, §6.5) e nenhuma outra.
2. **Nenhum endpoint novo, removido ou renomeado.** Mesmos paths, verbos, query params, statuses, envelopes JSON.
3. **Schema e dados do banco inalterados** — nenhum script de migração de dados; validação de schema no startup.
4. **Nenhuma regra de negócio simplificada.**
5. Cada fase só conclui com **suíte de caracterização verde**.
6. **Não assumir compatibilidade** (Spring Data, bibliotecas, Alpine) sem validação executada.

### 7.3 Ordem de migração das features (Fase 7)

| Onda | Features | Motivo |
|---|---|---|
| 1 | **user** (202 classes) | maior feature; base de auth/usuários para todas |
| 2 | admin, audit, ticket, transaction | CRUDs simples sobre user |
| 3 | items, inventory, levels, offers, shop, friend | domínio econômico (depende de user/items) |
| 4 | queue, matchmaking, ranking, reward | estado em memória + schedulers |
| 5 | game, participant, player | WebSocket + atores + maior complexidade |

Integrações transversais (mail, R2, Google, logs) são validadas junto com a onda que as utiliza.

---

## 8. Plano detalhado por fases

> **Ordem ajustada em relação à lista sugerida, com justificativa técnica:** segurança (item 8 da lista) foi movida para **antes** da migração de features porque todo teste E2E depende de autenticação; tarefas agendadas/logging (item 9) ficam **depois** das features porque são validações transversais sobre componentes já migrados. Spike de WebSockets (item 6) foi posicionado antes das features justamente para desbloquear a onda 5.
>
> Cada fase declara: **Objetivo · Atividades · Dependências · Riscos · Critérios de conclusão · Testes · Entregáveis**.

---

### Fase 0 — Auditoria e preparação

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Fechar o levantamento e capturar o comportamento atual como referência absoluta. |
| **Atividades** | Executar `./mvnw clean package` (763 testes) e `scripts/test.sh` (17 E2E); gerar snapshots HTTP/WS semânticos (§9.2); **capturar o corpo exato dos erros 401/403 do `sendError`** (P5); executar benchmark baseline Spring (§10); **extrair o mapeamento completo de usos de `Page`/`Sort`/`WebSocketSession`/`@Nullable` por arquivo** (§6.5.1); registrar configuração JVM/container atual. |
| **Dependências** | Nenhuma. |
| **Riscos** | Baixo. Snapshot incompleto compromete as fases posteriores. |
| **Critérios de conclusão** | Suítes verdes; snapshot dos 87 endpoints + protocolo WS gravado; matriz de usos dos acoplamentos preenchida (arquivo → membros usados); baseline de benchmark com números medidos; erros 401/403 caracterizados. |
| **Testes** | Unitários + E2E existentes (sem alteração). |
| **Entregáveis** | `docs/baseline/` (snapshots, matriz de acoplamentos, relatório de baseline). |

---

### Fase 1 — Eliminação dos acoplamentos externos em Domain e Application

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Domain e Application com **zero** referência a framework (§6.5). |
| **Atividades** | (1) Definir `PageResult<T>`, `SortSpec`, `SortDirection` em `shared/domain/pagination` (Java puro); (2) substituir nos ~17 contratos de domínio, 9 records `*Page` e ~53 arquivos de application, **usando a matriz da Fase 0** (sem substituição mecânica); (3) criar port `AdminSessionHandle` substituindo `WebSocketSession` na port de sessões admin; (4) resolver `@Nullable` (`Optional` ou contrato documentado); (5) mapear `PageResult` ↔ Spring `Page` nos adaptadores (infra) mantendo `PageResponse` idêntico; (6) adicionar gate de arquitetura (grep de imports proibidos em domain/application). |
| **Dependências** | Fase 0. |
| **Riscos** | Semântica de paginação (membros usados de `Page`, `map()` lazy, `hasNext`); regressão silenciosa em listagens; quebra de testes que referenciam tipos Spring. |
| **Critérios de conclusão** | `grep` de `org.springframework.*` e `websocket` em `domain/`+`application/` = **0 ocorrências**; 763 testes verdes; E2E verdes; **diff semântico zero** em todos os endpoints paginados; gate de arquitetura commitado. |
| **Testes** | Suíte completa + novos testes unitários para `PageResult`/`SortSpec` + teste do gate de arquitetura. |
| **Entregáveis** | Refator (a ser executado em sessão de implementação futura — **não faz parte deste planejamento**), gate de arquitetura, registro da decisão de `@Nullable`. |

> **Esta é a única fase autorizada a alterar Domain/Application.** Ela antecede qualquer extração de módulo para que o `core` nasça puro.

---

### Fase 2 — Estratégia de compartilhamento do núcleo (Maven)

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Uma única cópia do núcleo consumida pelas duas builds (Opção B, §6.6). |
| **Atividades** | Criar módulo `lal-core` (domain + application + camadas internas de shared + seus testes); app Spring passa a depender dele; preparar o esqueleto do app Quarkus apontando para o mesmo `lal-core`; ajustar poms, surefire e CI (duas builds verdes); validar que nenhum import de infraestrutura entrou no core. **Se a extração apresentar risco excessivo → fallback Opção C (compartilhamento por fonte) com registro em P15.** |
| **Dependências** | Fase 1 (core precisa estar puro). |
| **Riscos** | Quebra de build/CI; resolução de dependências (Lombok em infra); caminhos de teste; IDE. |
| **Critérios de conclusão** | `mvn clean package` verde nos dois apps; 763 testes executam **uma vez** no core; nenhuma fonte duplicada entre apps (verificação por script); CI do Spring inalterada e verde. |
| **Testes** | Unitários + E2E + teste de estrutura (ausência de duplicação). |
| **Entregáveis** | Estrutura multi-módulo funcional; nota de decisão B/C em P15. |

---

### Fase 3 — Criação da estrutura Quarkus (esqueleto)

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Aplicação Quarkus que sobe, responde `/actuator/health` e devolve os envelopes de erro idênticos. |
| **Atividades** | Pom Quarkus + dependências (§6.2); mapear os 4 perfis `.properties` para MicroProfile Config (mesmas 19 env vars; substituir `spring.config.import=.env` por `env_file`/dotenv); portar os 21 `@ExceptionHandler` → `ExceptionMapper` (mesmos códigos/JSON); portar `logback-spring.xml` (console pattern, `logs/admin` rollover 90 d, sifting `logs/game`, `WebSocketAppender`); servir `static/ui`; `ShutdownListener` → `StartupEvent`/shutdown observer; health em `/actuator/health`. |
| **Dependências** | Fase 2. |
| **Riscos** | **Alto**: paridade de erros (401/403 do security — P5, 405/406/413/415); logging custom é trabalho significativo. |
| **Critérios de conclusão** | App sobe; health byte-idêntico; 100% dos cenários de erro do snapshot batendo (comparação semântica); arquivos de log com mesmo formato/conteúdo; CI consegue probe. |
| **Testes** | Contrato de erro por código HTTP; verificação de arquivos de log; gates de arquitetura. |
| **Entregáveis** | Esqueleto Quarkus funcional + mappers de erro + config de logging. |

---

### Fase 4 — Validação de persistência e compatibilidade JPA

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Provar cada recurso Spring Data/Hibernate usado, com a matriz da §6.3 **preenchida com evidências**. |
| **Atividades** | Implementar `TransactionExecutor` sobre `TransactionManager` (incl. `REQUIRES_NEW` do audit); `AfterCommitRunner` → `TransactionSynchronizationRegistry`; rodar a **matriz de validação linha a linha** (queries derivadas, 39 `@Query`, 5 `@Modifying`, 2 `@Lock`, 5 projeções, paginação, stored procedures via Agroal + fallback, tradução de exceções do `ProcedureExceptionTranslator`); decidir, por repositório, manter `quarkus-spring-data-jpa` (A) ou substituir por EntityManager próprio (B); portar `@DataJpaTest` → `@QuarkusTest` contra **Postgres 16 real** (não H2); validar `ddl-auto=validate` equivalente no startup. |
| **Dependências** | Fases 2 e 3. |
| **Riscos** | **Alto**: cobertura parcial da extensão Spring Data; stored procedures; locks; transação REQUIRES_NEW; nenhum schema pode mudar. |
| **Critérios de conclusão** | Matriz **100% preenchida** com status verde ou decisão registrada (A/B por repositório); testes de persistência verdes em Postgres real; schema validado sem alteração; E2E da feature `user` (protótipo) verde. |
| **Testes** | Adaptar os 16 `@DataJpaTest`; `JpaUserSessionRepositoryTest` (locks/rotação); `InventoryDualWriteTest`; `ProcedureExceptionTranslatorTest`; teste de concorrência de refresh; rollback/commit-on-exception. |
| **Entregáveis** | Matriz preenchida (`docs/`), decisão por repositório, adaptadores de transação funcionando. |

---

### Fase 5 — Migração de segurança e autenticação

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Autenticação/autorização comportamentalmente idêntica (desbloqueia todos os E2E). |
| **Atividades** | Portar `SecurityConfig` (lista `permitAll` exata); mecanismo de autenticação com o mesmo `JwtAuthenticationFilter` (jjwt mantido, falhas engolidas); CORS; rate limit (30/60s, mesmo JSON 429); `RequestCorrelationFilter`; `AuditInterceptor`; `AdminBootstrap` → `StartupEvent`; `BCryptPasswordService` mantido; `sendError(401/403)` com corpo idêntico ao capturado na Fase 0. |
| **Dependências** | Fases 3 e 4 (sessões de refresh são JPA). |
| **Riscos** | **Alto**: paridade 401/403; ordem dos filtros; CORS preflight. |
| **Critérios de conclusão** | Fluxos E2E de auth verdes (registro, login, refresh com rotação/reuso, logout, forgot/reset com MailHog, Google mock, ban, tokenVersion, admin auth/activate/reset); 401/403/429 semanticamente idênticos; rate limit com mesmos thresholds; preflight idêntico. |
| **Testes** | E2E `user*`, `admin*`; matriz de segurança (§9.4); teste de concorrência de refresh. |
| **Entregáveis** | Segurança funcional + relatório de paridade de erros. |

---

### Fase 6 — Spike de WebSockets

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Validar `quarkus-websockets-next` vs `quarkus-websockets` contra os requisitos reais (§6.7) **antes** de migrar features. |
| **Atividades** | Executar o checklist de 10 itens do §6.7 em projeto spike (não na API); medir envio concorrente, buffer, reconexão, carga 1.000 conexões; registrar evidências; decidir a biblioteca (P18). **Pode rodar em paralelo às Fases 4–5.** |
| **Dependências** | Fase 3 (esqueleto). Não bloqueia Fases 4–5; **bloqueia a onda 5 da Fase 7**. |
| **Riscos** | Nenhuma das opções cobrir semântica atual → wrapper próprio (escopo extra). |
| **Critérios de conclusão** | Checklist 10/10 executado com resultado documentado; biblioteca escolhida e registrada; estimativa de esforço do adapter `WsMessageSender`/registry. |
| **Testes** | Os 10 cenários do spike + carga de 5 min. |
| **Entregáveis** | Relatório do spike + decisão P18. |

---

### Fase 7 — Migração incremental das features

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Migrar controllers, adaptadores e WS das 18 features pelas 5 ondas (§7.3), **sem alterar domínio/aplicação**. |
| **Atividades** | Por onda: portar controllers (81) para JAX-RS mantendo paths/status/envelopes; portar `*Config` wiring para CDI; portar adaptadores restantes; portar handlers WS (usando a biblioteca da Fase 6); multipart (10 MB); downloads (`Resource`); `synchronized` dos controllers admin (avaliar lock dedicado); após cada onda: E2E da onda + diff semântico. **Os schedulers migram junto com suas features** (offers, matchmaking, game) com validação consolidada na Fase 8. |
| **Dependências** | Fases 1–6 (ondas 1–4 exigem 4–5; onda 5 exige 6). |
| **Riscos** | Acoplamentos cíclicos entre features (ordem das ondas); multipart; downloads; `synchronized`; protocolo WS completo (onda 5). |
| **Critérios de conclusão** | Após cada onda: E2E verde + diff semântico zero nos endpoints da onda; ao final: 87/87 endpoints paridade + 14+11 inbound e 25+ outbound WS paridade. |
| **Testes** | E2E `tools/` completo por onda; gates de arquitetura; contratos HTTP/WS. |
| **Entregáveis** | API Quarkus funcional em staging com todas as features. |

---

### Fase 8 — Migração de tarefas agendadas e logging

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Validação transversal e isolamento dos 4 `@Scheduled`, pools e do sistema de logging. |
| **Atividades** | Validar `quarkus-scheduler` nos 4 casos (especialmente `fixedDelay=10ms` × 2); validar pools próprios (`ScheduledRoomTimeoutManager`, `DisconnectManager`) e `ConcurrencyExecutorConfig` (CallerRunsPolicy); validar `AdminBootstrap` e `TransactionAuditBackfillRunner`; consolidar logging: `logs/admin` rollover 90 d, sifting `logs/game`, `WebSocketAppender` → painel, padrão de console, MDC de correlação; validar encerramento ordenado (drain de schedulers + WS + pools). |
| **Dependências** | Fase 7. |
| **Riscos** | Timing de 10 ms (P4); perda de eventos no shutdown; divergência de formato de log. |
| **Critérios de conclusão** | 10 min de carga sem par perdido/duplicado (matchmaking); logs com formato idêntico e WS appender entregando ao painel; shutdown limpo sem erro em log. |
| **Testes** | E2E de matchmaking/ranking/turn; teste de carga dos schedulers; verificação de arquivos de log; teste de shutdown. |
| **Entregáveis** | Scheduling e logging validados. |

---

### Fase 9 — Testes de regressão (comparação dual-run)

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Prova sistemática de equivalência Spring vs Quarkus. |
| **Atividades** | Executar a mesma suíte de requisições contra Spring e Quarkus com snapshots equivalentes do banco; diff **semântico** (§9.3); validar efeitos colaterais no PostgreSQL (contagens/checksums por tabela); executar 763 testes + gates de arquitetura; testes de concorrência; regressão completa. |
| **Dependências** | Fases 7 e 8. |
| **Riscos** | Divergência entre ambientes de teste (mitigação: mesmo snapshot + checksum); diff semântico esconder regressão (mitigação: comparação de conjunto de chaves + allowlist revisada). |
| **Critérios de conclusão** | Diff semântico **zero** (ou aprovado item a item) em 87 endpoints + WS; efeitos no banco idênticos; 763 testes + E2E verdes nas duas builds. |
| **Testes** | Toda a pirâmide (§9). |
| **Entregáveis** | Relatório de paridade assinado; lista de divergências aprovadas (idealmente vazia). |

---

### Fase 10 — Benchmarks comparativos

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Medir A (Spring), B (Quarkus JVM) e C (Quarkus Native, se viável) com metodologia rigorosa (§10). |
| **Atividades** | Executar os cenários §10.4 com as condições §10.5; coletar memória (cgroup v2, RSS/PSS, heap), latência (P50/95/99), throughput, CPU, erros; carga sustentada ≥ 30 min; aplicar critérios §10.6. |
| **Dependências** | Fase 9 (só medir código funcional). |
| **Riscos** | Contaminação da medição (load gen na mesma máquina); números incompletos levando a decisão errada. |
| **Critérios de conclusão** | Relatório com **todos os valores medidos** (nada de estimativas); veredito Aprovado/Rejeitado por variante segundo §10.6; decisão JVM vs Native registrada (P12). |
| **Testes** | Cenários de carga (§10.4). |
| **Entregáveis** | `docs/benchmark/` com dados brutos + análise. |

---

### Fase 11 — Validação no Alpine Linux (JVM)

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Garantir que o Quarkus JVM roda em produção (Alpine/musl) **antes** de considerar Native (§11.1). |
| **Atividades** | Build da imagem runtime Alpine/JRE; validar: inicialização, banco, autenticação, WebSockets, bibliotecas (jjwt, google-api-client, AWS SDK, webp-imageio), logging em volume, healthcheck; comparar imagens e consumo vs baseline; testar scripts de start/stop/restart. |
| **Dependências** | Fase 9. |
| **Riscos** | Incompatibilidade musl de alguma lib (P17); JRE Alpine indisponível para a versão alvo. |
| **Critérios de conclusão** | Suíte E2E 100% verde **dentro do container Alpine**; todas as integrações funcionando; consumo medido registrado. |
| **Testes** | E2E completo + smoke de integrações no container. |
| **Entregáveis** | Imagem Alpine validada; registro de qualquer incompatibilidade. |

---

### Fase 12 — Avaliação de Quarkus Native (opcional)

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Avaliar Native **sem torná-lo requisito** da migração (§11.2). |
| **Atividades** | Build Mandrel em container **musl** (compatível com Alpine); resolver reflection (jjwt, Jackson subtypes em build time, AWS/google/webp); rodar suíte E2E completa no binário; testar init/DB/auth/WS/bibliotecas; comparar imagem e recursos com a Fase 11. |
| **Dependências** | Fases 10 e 11. |
| **Riscos** | musl (não presumir compatibilidade com binário glibc); libs incompatíveis (webp/AWS) → fallback JVM. |
| **Critérios de conclusão** | E2E 100% verde no binário nativo Alpine **ou** registro formal de inviabilidade com fallback para JVM aprovado. |
| **Testes** | E2E completo + smoke no binário. |
| **Entregáveis** | Relatório Native vs JVM (medido) + recomendação final. |

---

### Fase 13 — Deploy controlado, rollback e estabilização

| Campo | Conteúdo |
|---|---|
| **Objetivo** | Cutover seguro em produção com rollback testado (§12). |
| **Atividades** | Dockerfile final (JRE Alpine ou nativo conforme Fase 12; flags de container; healthcheck; USER não-root); atualizar `scripts/` mantendo nomes/comandos; staging completo; **backup pré-cutover**; cutover (troca de container — mesmo banco, mesmo volume de logs, mesmas 19 env vars); verificação pós-cutover; reter tag Spring por ≥ 1 semana; atualizar `readme.md`/`CHANGELOG.md`. |
| **Dependências** | Fases 9–11 (12 se aplicável). |
| **Riscos** | Perda de dados (crítico — backup obrigatório); regressão pós-cutover (rollback por troca de container, sem migração de schema). |
| **Critérios de conclusão** | Produção no Quarkus; smoke pós-cutover (health, login, partida WS, compra, e-mail); rollback testado em staging; estabilidade ≥ 1 semana; variante Spring arquivada. |
| **Testes** | Smoke pós-cutover; monitoramento de erros/latência por 1 semana. |
| **Entregáveis** | Produção estabilizada; runbook de rollback; docs atualizados. |

---

## 9. Estratégia de testes

### 9.1 Pirâmide existente (manter)

| Camada | Existente | Migração |
|---|---|---|
| Unitária (domain) | 27 arquivos | **sem mudança** (POJOs) |
| Unitária (application) | 90 arquivos | **sem mudança** (exceto Fase 1, revisada) |
| Infraestrutura | 109 arquivos (16 `@DataJpaTest`) | adaptar para `@QuarkusTest` (Postgres real) |
| Arquitetura | 3 testes | manter + **novo gate** de imports proibidos (Fase 1) |
| E2E Node (`tools/`) | 17 testes + 17 flows | **executar contra a API Quarkus sem alteração** (principal ativo de paridade) |

### 9.2 Testes de caracterização (Fase 0)

- **Snapshot HTTP semântico** por endpoint (87): status, headers relevantes (`Content-Type`, `Retry-After`), corpo normalizado (§9.3).
- **Matriz de erro**: 21 handlers do `GlobalExceptionHandler` + 401/403 do security + 429 do rate limit + 404/405/406/413/415/500.
- **Validação**: payloads inválidos em 57 `@NotNull` e 32 `@Valid` → mesmo 400 genérico.
- **Snapshot WS**: handshake válido/inválido, todos os 14+11 inbound, 25+ outbound, erro `ERROR`, pós-commit.

### 9.3 Comparação semântica de JSON (não byte-a-byte)

A comparação valida o **comportamento observável**, não detalhes acidentais de serialização:

1. Parsear ambos os corpos.
2. **Canonicalizar**: ordenar chaves; normalizar valores voláteis (UUIDs, timestamps, `eventId`, durações, campos de tempo) por *allowlist* revisada manualmente.
3. **Deep-equal** estrutural — **incluindo igualdade do conjunto de chaves** (um campo extra/faltante é falha, mesmo que a ordem difira).
4. Status HTTP e headers relevantes comparados separadamente (exatamente).
5. Divergências entram em lista de revisão humana — nada é aceito automaticamente.

**Regra:** ordem de campos e formatação numérica/decimal equivalente são irrelevantes; presença/ausência de campos, valores e status são críticos.

### 9.4 Escopo obrigatório da regressão (Fase 9)

- Contrato HTTP dos 87 endpoints (status + headers + corpo semântico).
- Autenticação e autorização (incl. `permitAll` exato e 401/403).
- Refresh tokens rotativos (rotação, janela de recuperação, reuso → revogação, concorrência).
- Rate limiting (thresholds, `Retry-After`, corpo 429).
- Google Auth (com verificador mockado).
- Segurança administrativa (`AdminChecker`, permissões, `tokenVersion`).
- WebSockets: todos os tipos inbound/outbound, `eventId`, pós-commit, sessão única, reconexão.
- Transações: rollback, `commitOn`, `REQUIRES_NEW`.
- **Efeitos colaterais no PostgreSQL**: snapshot de contagens/checksums das 25 tabelas antes/depois de cada fluxo crítico.
- Tarefas agendadas: expiração de offers, matchmaking, timeout de turno, métricas.
- Logging: formato, rotação, sifting, `WebSocketAppender`.
- Tratamento de exceções: matriz completa (9.2).

### 9.5 Comparação dual-run (Fase 9)

```
snapshot Postgres ──► banco A ──► API Spring  ─┐
                └──► banco B ──► API Quarkus ──┤──► diff semântico (§9.3)
mesma suíte de requisições (tools/) ───────────┘
```

- Mesmo schema, mesmo seed, mesmos dados de entrada; ambientes verificados por checksum.
- **Não considerar a migração concluída por compilar ou iniciar.**

---

## 10. Estratégia de benchmarks

### 10.1 Variantes

| Variante | Descrição |
|---|---|
| **A — Spring Boot atual** | Dockerfile atual, `java -jar` (baseline) |
| **B — Quarkus JVM** | Imagem Alpine/JRE, flags registradas |
| **C — Quarkus Native** | Binário Mandrel musl — **somente se viável** (Fase 12) |

### 10.2 Métricas de memória (além de `docker stats` — este é apenas suplementar)

| Métrica | Fonte |
|---|---|
| Memória atual do cgroup | `/sys/fs/cgroup/memory.current` (cgroup v2) |
| Pico de memória do cgroup | `/sys/fs/cgroup/memory.peak` (resetar antes de cada execução) |
| RSS por processo | `ps`/`/proc/<pid>/status` (`VmRSS`) |
| **PSS** (proporcional, evita dupla contagem) | `/proc/<pid>/smaps_rollup` (`Pss`) |
| Heap (JVM) | `jcmd GC.heap_info` + `-Xlog:gc*` |
| Memória não-heap/metaspace (JVM) | `jcmd` / `MemoryMXBean` |
| Memória em repouso | amostra após 15 min idle (3 amostras) |
| Memória sob carga concorrente | amostra durante os cenários §10.4 |
| Evolução longa | `memory.current` + PSS às 1h/6h/24h (procura de leak) |

### 10.3 Métricas de desempenho

- Tempo de inicialização (até health UP; 10 execuções, mediana).
- Latência média e **P50/P95/P99** por endpoint e global.
- Throughput (req/s e msgs/s WS).
- CPU (`/proc/stat` + `docker stats` % médio/pico, repouso e carga).
- **Erros e timeouts** por cenário (devem ser 0 para aprovação).
- Comportamento sob concorrência (degradação de P99 com conexões simultâneas).
- Memória por conexão: (PSS_final − PSS_base) / conexões WS (100/500/1000).
- Tamanho da imagem.

### 10.4 Cenários

1. Inicialização + estado ocioso (15 min).
2. Requisições HTTP de leitura (`GET /user/me`, `GET /game` paginado, `GET /admin/audit`).
3. Autenticação (login + refresh sustentados).
4. Operações de banco (escrita transacional: compra `POST /shop/offers/{id}/buy`).
5. Consultas complexas (audit com filtros + paginação).
6. WebSockets: 100/500/1000 conexões (`tools/bot.js`).
7. **Carga concorrente sustentada de mix realista por ≥ 30 minutos.**

### 10.5 Condições de comparação

- Mesma máquina, **mesmos limites de recursos** (`--memory`, `--cpus` idênticos; `memory.peak` resetado por execução).
- Mesmo snapshot de dados e mesmas operações/payloads.
- **Warm-up** explícito antes de medir (excluir as primeiras N requisições).
- Mínimo **3 execuções** por cenário; mediana reportada.
- Registrar **todas** as configurações: flags de JVM, limites de container, versões, GC.
- **Gerador de carga em máquina separada** da que hospeda a API (evitar contaminação de CPU/rede).
- Separar claramente: **valores medidos** vs quaisquer projeções (estas devem ser rotuladas como expectativa teórica).

### 10.6 Critérios objetivos de aprovação (limiares propostos — confirmar em P16)

| Variante | Aprovar se | Rejeitar se |
|---|---|---|
| **B — Quarkus JVM** | Memória ociosa (cgroup) **≥ 25% menor** que A; P99 **≤ +10%** de A; throughput **≥ 95%** de A; **0 erros/timeouts** em 30 min; WS estável | qualquer contrato funcional quebrar (independente das métricas); P99 > +10%; erros > 0 |
| **C — Quarkus Native** | Além de B: 100% E2E verde no binário; compatibilidade musl comprovada (Fase 12); ganho adicional de memória medido | qualquer teste falhando; incompatibilidade musl; sem ganho relevante justificando a complexidade |
| Qualquer variante | — | **Rejeição automática** se paridade funcional (Fase 9) não for 100% |

**Se B rejeitar** → a migração é reavaliada (não seguir custo por ganho). **Se C rejeitar** → fallback declarado para B (JVM), sem bloquear o cutover.

---

## 11. Alpine Linux e compilação Native

### 11.1 Sequência obrigatória (musl vs glibc)

> **Não presumir que binário glibc funciona no Alpine.** musl e glibc são incompatíveis entre si: um binário Native compilado contra glibc **não roda** em Alpine.

1. **Primeiro: Quarkus JVM no Alpine** (Fase 11) — validação completa do runtime antes de qualquer Native:
   - Imagem JRE compatível com musl (verificar disponibilidade — P17).
   - Testes de: inicialização, banco (Postgres), autenticação, WebSockets, bibliotecas (jjwt, google-api-client, AWS SDK, webp-imageio), logging em volume, healthcheck, scripts de lifecycle.
   - Comparação de imagens e consumo com o baseline Spring.
2. **Depois: avaliação de Native** (Fase 12), com build **em container Mandrel musl** para gerar binário compatível com Alpine — nunca copiar binário glibc para o servidor.
3. **Validação explícita de musl no binário**: suíte E2E completa + smoke das integrações no binário nativo rodando em Alpine.
4. **Fallback**: se qualquer incompatibilidade aparecer → permanecer em **Quarkus JVM** (já validado na Fase 11). **Native não é requisito obrigatório da migração.**

### 11.2 Pontos de atenção Native (por dependência)

| Componente | Risco Native | Ação |
|---|---|---|
| jjwt 0.12.6 | reflection | config de reflection (manter jjwt p/ paridade) |
| Jackson subtypes dinâmicos (`JacksonConfig`, `WsRequestRouter`) | registro em runtime | mover para **build time** (`@RegisterForReflection`/introspected) |
| AWS SDK v2 (S3/R2) | alto | verificar; fallback: R2 só em JVM |
| google-api-client | reflection + transport | verificar; **não trocar** a lib (mudaria behavior) |
| webp-imageio (ImageIO) | plugins dinâmicos | provável incompatível → gate: WebP só em JVM |
| Logback | **não suportado** | Fase 3 já porta a config (JBoss LogManager) |
| Hibernate ORM / Agroal / scheduler / mailer | suportados | ok |
| Lombok | compile-time | ok |

### 11.3 Limitações operacionais do Native (registrar)

- Recompilação obrigatória para mudanças de configuração/reflection.
- Heap gerenciado por GC do SubstrateVM (tuning diferente do JVM).
- Ferramentas de diagnóstico (jcmd, heap dump) indisponíveis.
- Todos os números vêm da Fase 10/12 **medidos** — sem estimativas.

---

## 12. Plano de deploy

> Esta etapa é **plano apenas** — nenhuma configuração de produção é alterada agora.

### 12.1 Mudanças necessárias (para execução futura)

| Item | Atual | Planejado |
|---|---|---|
| Dockerfile | temurin-21-jdk, `java -jar`, sem flags | build Quarkus → runtime **Alpine/JRE** (ou nativo, conforme Fase 12); flags de container (`-XX:MaxRAMPercentage`, `+UseContainerSupport`); `USER` não-root; `EXPOSE 8080`; `HEALTHCHECK` em `/actuator/health` |
| JVM flags | nenhuma | heap limitado (% do container), GC registrado na Fase 10 |
| `.env` | prod importa `file:.env` via Spring | **`env_file` do Docker/Compose** ou dotenv SmallRye — **mesmas 19 variáveis, mesmos nomes** |
| Health | `/actuator/health` | **inalterado** (`quarkus.smallrye-health.root-path`) |
| Logs | `logs/admin`, `logs/game` em volume bind | manter paths e volume; `WebSocketAppender` → painel |
| Multipart | 10 MB | reproduzir (`quarkus.http.limits.max-body-size`) |
| `scripts/start.sh` etc. | imagem `letra-a-letra-api` | mesmo nome/comando; tag nova + rollback para tag Spring |
| Cloudflare Tunnel | fora do repo | **nada muda** (mesma porta 8080) |
| Painel admin | fora do repo | **nada muda** (contratos idênticos) |
| docker-compose (dev) | app build local | adicionar serviço Quarkus para dual-run (temporário, Fase 9) |
| CI | `mvnw package` + E2E | adicionar build/teste Quarkus (mantendo o Spring até o cutover) |

### 12.2 Sequência de cutover e rollback

1. Deploy Quarkus em **staging** com snapshot de banco → suíte E2E completa + Fase 9.
2. **Backup do banco pré-cutover** (obrigatório).
3. Cutover: parar container Spring → subir Quarkus (mesmo volume de `logs/`, mesmas env vars, mesmo banco — **dados preservados**).
4. Verificação pós-cutover: health, login, uma partida WS, uma compra, um e-mail.
5. **Rollback**: parar Quarkus → subir tag Spring anterior (o schema nunca mudou → rollback imediato, sem migração de dados).
6. Manter a variante Spring arquivada e pronta por ≥ 1 semana.

### 12.3 Inicialização e encerramento

- `AdminBootstrap` (StartupEvent) idêntico; validação de schema no boot.
- Shutdown limpo: sinalizar `shuttingDown` (hoje `ShutdownListener`), drain de schedulers, fechar WS e pools — reproduzir a ordem do `ContextClosedEvent`.
- `restart: unless-stopped` e healthcheck mantidos.

---

## 13. Riscos e mitigações

| # | Risco | Impacto | Prob. | Mitigação |
|---|---|---|---|---|
| R1 | Paridade de erros HTTP (401/403, validação, 500) | Alto | Alta | Caracterização na Fase 0 (P5); mappers dedicados (Fase 3); diff semântico (Fase 9) |
| R2 | `quarkus-spring-data-jpa` não cobre algum recurso | Alto | Média | Matriz granular Fase 4 **antes** de decidir; fallback: EntityManager próprio por repositório (contratos intactos) |
| R3 | WebSocket: sessão única, buffer, pós-commit, shutdown | Alto | Média | Spike Fase 6 antes das features; snapshots de frames; testes de reconexão |
| R4 | Logging custom (Sifting + WebSocketAppender) não portado | Médio | Alta | Escopo explícito na Fase 3 + validação Fase 8; teste de formato |
| R5 | Native: reflection (jjwt, AWS, google, webp, Jackson dinâmico) | Alto | Alta | Fase 12 iterativa; critério de aprovação = **E2E 100% no binário**; fallback JVM (Fase 11 já validado) |
| R6 | musl/Alpine incompatível com lib ou binário | Alto | Média | Sequência JVM-primeiro (§11.1); P17; fallback declarado |
| R7 | Timing dos schedulers de 10 ms | Médio | Média | Carga 10 min na Fase 8; ajuste de pool registrado |
| R8 | `synchronized` em controllers e atomicidade in-memory | Médio | Baixa | Lock dedicado equivalente na Fase 7; testes de concorrência |
| R9 | Mailer assíncrono altera propagação de erro (502) | Médio | Média | Wrapper síncrono + teste de falha SMTP (Fase 7) |
| R10 | Fase 1 introduce regressão em paginação | Alto | Média | Matriz de membros usados (Fase 0); diff semântico focado em endpoints paginados; commit por categoria |
| R11 | Extração do `core` quebra build/CI | Médio | Média | CI mantém Spring verde durante Fase 2; fallback Opção C (P15) |
| R12 | `docs/` e `docker/postgres/` no `.gitignore` | Alto | Alta | Pendências P9/P10 — decisão humana |
| R13 | Perda de dados no cutover | Crítico | Baixa | Schema intocado; backup obrigatório (Fase 13); rollback por troca de container |
| R14 | Diff semântico esconder regressão (campo extra, allowlist errada) | Alto | Média | Comparação do **conjunto de chaves** (9.3) + allowlist revisada manualmente + revisão humana de toda divergência |
| R15 | Ambientes de dual-run divergentes (dados) | Alto | Baixa | Mesmo snapshot + checksum de tabelas (9.5) |
| R16 | Acoplamento cíclico entre features quebrar ordem de migração | Médio | Média | Ondas por dependência (7.3); E2E por onda |
| R17 | Spike indicar que nenhuma biblioteca WS cobre | Médio | Baixa | Wrapper próprio já é plano de contingência (6.7) |
| R18 | SpringDoc/OpenAPI divergente (só dev) | Baixo | Média | Revisar na Fase 7 (prod já desabilita) |
| R19 | Jackson 2 vs 3 (código usa ambos) | Médio | Média | P8: escolher geração suportada e adaptar serializadores de infra |
| R20 | Benchmarks contaminados (load gen na mesma máquina) | Médio | Média | Gerador em máquina separada (10.5); warm-up; 3 execuções |

---

## 14. Critérios de aceitação

A migração será considerada concluída somente quando **todos** forem verdadeiros:

1. **100% dos 87 endpoints** com paridade semântica (status + headers + JSON) ao snapshot.
2. **Protocolo WebSocket íntegro**: 14+11 inbound e 25+ outbound idênticos (incl. `eventId`, pós-commit).
3. **Núcleo puro**: `grep` de `org.springframework.*`/`websocket` em `domain/`+`application/` = 0 (gate commitado).
4. **Cópia única do núcleo**: `lal-core` compartilhado pelas duas builds, sem fontes duplicadas.
5. **Suíte E2E Node (17 testes) 100% verde** contra a API Quarkus, sem alteração dos testes.
6. **763 testes unitários verdes**; Domain/Application alterados **apenas** na Fase 1, com diff revisado.
7. **Testes de arquitetura + novo gate** verdes.
8. **Matriz Spring Data (§6.3) 100% preenchida** com decisão por repositório registrada.
9. **Schema do banco inalterado** e **dados preservados** (contagens/checksums pós-cutover).
10. **Auth**: fluxos idênticos; 401/403/429 semanticamente idênticos.
11. **Health**: `/actuator/health` idêntico (CI, scripts e painel funcionando).
12. **Logs**: formatos, rotação, sifting e WebSocketAppender equivalentes.
13. **Alpine/JVM validado** (Fase 11); **Native decidido** com números medidos (Fase 12, opcional).
14. **Benchmarks executados** com valores medidos e veredito por variante (§10.6).
15. **Rollback testado** em staging (troca Quarkus → Spring sem perda).
16. **Pendências P1–P18 decididas** e registradas.

---

## 15. Checklist de conclusão

- [ ] Fase 0: baseline (suítes verdes, snapshots HTTP/WS semânticos, matriz de acoplamentos, benchmark Spring, erros 401/403 capturados)
- [ ] Fase 1: acoplamentos eliminados (Page/Sort, WebSocketSession, @Nullable) + gate de arquitetura
- [ ] Fase 2: `lal-core` extraído; duas builds verdes; sem duplicação
- [ ] Fase 3: esqueleto Quarkus (health, erros, logging, config, perfis)
- [ ] Fase 4: matriz Spring Data preenchida; transações/locks/procs validados em Postgres real
- [ ] Fase 5: segurança (JWT, CORS, rate limit, bootstrap) — fluxos E2E verdes
- [x] Fase 6: spike WS concluído; biblioteca decidida (P18) — `quarkus-websockets-next` (ver `docs/FASE-6-WEBSOCKETS-SPIKE.md`)
- [ ] Fase 7: 5 ondas de features migradas; 87 endpoints + WS com paridade
- [x] Fase 8: schedulers (10 ms) e logging consolidados; shutdown limpo (P4 resolvido com `FastLoopScheduler` dedicado + contexto CDI por execução; `/ws/admin` + `MetricsScheduler`; handlers JBoss LogManager `AUDIT_ADMIN_FILE`/`AUDIT_GAME_SIFT`/`WebSocketLogHandler` via attach programático no `StartupEvent` com logger obtido por SLF4J — duas correções JAR-only: instância do LogContext ≠ adapter SLF4J e principal lido do ThreadLocal no headers-end antes do worker de auth; reactor 696+434+143 verde; E2E vs JAR empacotado OK — audit/profile/matchmaking/ranking/game-lobby/game-match/matchmaking-exit/ranking-exit/room/casual/friends, `admin` fluxo 12 dirty-base pré-existente)
- [x] Fase 9: regressão dual-run concluída — snapshots adaptados (87 endpoints + 5 WS) contra bancos gêmeos pristine (`lal_db_spring`/`lal_db_quarkus` de um único dump); diff semântico 1171→301→47→40→**30 divergências, zero funcionais** (todas classificadas/aprovadas: METRICS `system.*` voláteis, handshake game 200×101+close 1000, ordem de `Set` em `permissions.actions`, nickname do harness); correções aplicadas no Quarkus (headers Spring Security + `vary`, remoção do charset no `Content-Type`, 204 com content-type, `PATCH /admin/activate` sem token 500→400, guarda UUID pré-matching via rotas Vert.x `:param` + whitelist de literais + exceção multipart `PUT /admin/items` após 415, checagem de primitivos obrigatórios no stream para `POST /offer` → `INVALID_INPUT`, NPE de sessão WS anônima); contagens por tabela idênticas nas 25 tabelas exceto `audit_event` COMMAND_FAILED (Spring=1 via `HttpFailureAuditor` não portado, Quarkus=0 — aprovado, sem efeito sobre endpoints); E2E 14/14 OK nas duas builds (exceto `turn`, instável por delay WS); reator 696+434+143 verde. Ver `docs/fase9/parity-report.md`.
- [x] Fase 10: benchmarks A/B concluídos em containers Linux (Docker Desktop, `--memory=1g --cpus=2`, mesmos bancos do schema dump da Fase 9; harness `tools/benchmark/bench-phase10.mjs`, brutos em `docs/benchmark/raw-phase10.json`). **Veredito B (Quarkus JVM): APROVADO** (§10.6) — memória ociosa 361→196 MB (**−45,6%** cgroup; limiar ≥25%), startup 8,33s→2,44s (−70,7%), P99 do mix −40%, throughput +23%, 0 erros; WS 100 conns a 36,8 KB/conn vs 129,7 KB/conn do Spring; imagens 630→588 MB. Desvios documentados: load gen na mesma máquina (sem host separado), sustentado reduzido a 60s/variante (carga longa/massiva adiadas para a Fase 13 por decisão do usuário), idle de 20s (não 15 min), cenários 4/5 cobertos pelo E2E da Fase 9, heap via RSS/PSS/cgroup (JRE sem `jcmd`). **C (Native) adiado para a Fase 12** (P12, sequência §11.1). Ver `docs/benchmark/FASE-10-REPORT.md`.
- [x] Fase 11: Quarkus JVM validado em Alpine **local isolado** (decisão do usuário — nada no servidor de produção; ele só entra na Fase 13): imagem `eclipse-temurin:21-jre-alpine` (557 MB vs 588 MB glibc), container em rede privada com Postgres efêmero do schema dump da Fase 9, porta só em loopback, usuário não-root. **E2E completo 14/14 dentro do container musl** (profile com o assert benigno `UV_HANDLE_CLOSING` conhecido; `turn` excluído), WS/jjwt/google-auth(400 p/ token inválido)/webp-imageio exercitados em musl, logging em `logs/` (admin + sifting de jogo), restart limpo com login pós-boot; memória 193 MB idle / pico cgroup ~200 MB (mesmo patamar da Fase 10). Nenhuma incompatibilidade musl; resíduo: execução real S3/R2 só em staging (Fase 13). Dockerfile de teste em `docker/phase11/Dockerfile.quarkus-alpine`; relatório `docs/FASE-11-ALPINE-REPORT.md`.
- [x] Fase 12: Native musl-static avaliado e medido (opcional) — binário GraalVM CE 21.0.2 (`--libc=musl --static`, builder Fedora+musl+zlib musl+shim `fstat64`; Mandrel não suporta musl) roda em Alpine: startup **0,203s** (vs 2,455s JVM Fase 11), **68,1 MiB idle** pós-restart (vs 193,4 MiB), imagem 430 MB (vs 557 MB); **E2E 12/14 no binário** (profile/admin/admin-routes/friends/matchmaking/matchmaking-exit/game-lobby/room/game-match/casual/ranking/ranking-exit OK; `audit`/`user` falham só em `IMAGE_CONVERSION_FAILED`). Causa WebP estrutural (prevista §11.2): ImageIO em Native exige `quarkus-awt` e o `webp-imageio` embarca `.so` glibc incompatível com musl-static → **gate: WebP só em JVM**. Correções JVM-neutras: `Random`→`ThreadLocalRandom`/`SecureRandom` por chamada + `--initialize-at-run-time` (points-to), `NativeReflectionRegistration` (~180 tipos: DTOs, `UserStats`, outputs METRICS, `Event`/`EventData`/`Position`, jjwt), `resources.includes` (jjwt services + `themes.json`), `JavaTimeModule` explícito no mapper WS, reflexão em `Slf4jLogger`; limpeza das 5 chaves de config mortas da Fase 3 (swagger/openapi/schema-management removidas; mailer `smtp.*`→`start-tls`/`login`/`auth-methods`). Reator 696+434+143 verde. **Recomendação P12: produção em Quarkus JVM Alpine (Fase 11)**; Native viável exceto WebP. Ver `docs/FASE-12-NATIVE-REPORT.md`; Dockerfiles/script em `docker/phase12/`.
  - **Adendo (variante mista, decisão do usuário)**: Native + conversor WebP **externo** — `webpconv` mínimo (stb_image decode + libwebp 1.6.0 estático, ~3 MB, sem INTERP) invocado via `ProcessBuilder` (stdin/stdout) por `CwebpProcessItemImageConverter`, selecionado em runtime por `ItemImageConverterRouter` (qualifiers `@ExternalItemImageConverter`/`@ImageIoItemImageConverter`, validações de domínio antes da delegação na ordem JVM: nulo/5MB → tipo → vazio; chaves `app.items.webp.cwebp-path`/`timeout-seconds`). **E2E 14/14 no binário misto** (exceto `turn`); startup 0,127 s, 103 MiB sob E2E, imagem 434 MB; `api-quarkus` 148/148 (5 testes novos), reator verde. Becos documentados no relatório §9 (cwebp autotools dinâmico-musl, `-lpng16` ausente, `--static` inexistente no libwebp/libpng). **Recomendação revisada**: mista cobre 100% das features; decisão final produção × JVM Alpine na Fase 13 (staging S3/R2 real).
- [x] Fase 13 (Parte A — preparação local): **variante Native mista decidida** (usuário); `Dockerfile` final de produção (3 estágios: builder GraalVM+musl → binário nativo → runtime Alpine mínimo não-root com HEALTHCHECK; flags idênticas às validadas da Fase 12) + `.dockerignore`; imagem `letra-a-letra-api:2.0.0` (434 MB) construída do zero localmente; **staging 14/14 E2E** (exceto `turn`) na imagem final sobre DB pristine do dump da Fase 9; **rollback testado**: imagem Spring da tag `v_1.3` sobe no mesmo banco com `ddl-auto=validate` sem erro e responde health (prova de rollback por troca de container); scripts `start.sh|bat [TAG]`/`smoke.sh|bat` versionados; `.env` inalterado (as 19 vars já são lidas pelo `%prod` sem tradução); carga longa (≥30 min / WS 500-1000) adiada para a estabilização por decisão do usuário. Ver `docs/FASE-13-REPORT.md`.
- [x] Fase 13 (Parte B — produção executada no servidor próprio, 2026-12-30): backup do Neon via endpoint direto (sem `-pooler`; senha embutida na `DB_URL`) → **migração para Postgres 16 local via `docker-compose.prod.yml`** (volume `postgres_data`, sem porta no host; dump restaurado: 25 tabelas/2 usuários/3 admins; Neon aposentado por decisão do usuário — era o banco da era pré-servidor-próprio e suas consultas eram lentas) → imagem `2.0.1` importada via `docker save`/`load` com SHA-256 (build no servidor travou a 0% CPU por ~47 min em host de 2 CPUs) → cutover: API saudável (health `UP`, protegido sem token `401`, login inválido `404 USER_NOT_FOUND` provando o banco local, `cwebp -version` OK; `logs/` corrigido via `chown` ao `appuser`) → imagem Spring retida como `v_1.3-spring` p/ rollback. **Incidente corrigido no caminho** (commit `96c12a78`): `AdminPermissionId` sem `@Column` → coluna literal `adminId` quebrava o boot em `generation=validate` (a suíte usa `none`); fix + `AdminPermissionSchemaTest`. Pendentes: smoke manual com usuário real (partida WS/compra/e-mail/upload WebP), estabilização ≥1 semana, remoção da variante Spring do repo. Runbook: `docs/FASE-13-CUTOVER.md`; relatório: `docs/FASE-13-REPORT.md`.
- [ ] Documentos atualizados (`readme.md`, `CHANGELOG.md`); CI com as duas suítes
- [ ] Variante Spring arquivada por ≥ 1 semana

---

## 16. Pendências de investigação e decisões humanas

> Itens que **não podem ser resolvidos pelo código atual** ou exigem decisão humana. Nenhum comportamento foi inventado para preenchê-los.

| ID | Pendência | Impacto | Status/Tipo |
|---|---|---|---|
| **P1** | Design final de `PageResult`/`SortSpec` após o levantamento de membros usados (Fase 0) — a **decisão de eliminar** os vazamentos já está tomada por este plano | Fase 1 | Detalhe de design na Fase 0 |
| **P2** | Servidor: JAX-RS/RESTEasy Reactive (recomendado) vs camada servlet | Escopo Fase 7 | **Decisão humana** (Fase 0/1) |
| **P3** | Mecanismo de segurança: `HttpAuthenticationMechanism` custom vs filtro JAX-RS vs `quarkus-spring-security` | Fase 5 | Decisão + verificação |
| **P4** | Estabilidade do `quarkus-scheduler` em `fixedDelay=10ms` sob carga | Fases 8 | Investigação técnica |
| **P5** | Corpo exato dos erros 401/403 do `sendError` do Spring — capturar empiricamente | Fases 0/3 | **Captura empírica (Fase 0)** |
| **P6** | Uso real de Guava e necessidade no Quarkus | Build | Investigação |
| **P7** | Localização/contrato do **painel administrativo** e do Cloudflare Tunnel | Cutover | Info do time |
| **P8** | Versão-alvo do Quarkus e geração Jackson (código usa Jackson 2 **e** 3) | Fase 3 | **Decisão humana** + pesquisa |
| **P9** | Schema real (`docker/postgres/*.sql`) no `.gitignore` — fonte de verdade não versionada | Risco | **Decisão humana** (versionar) |
| **P10** | `docs/` no `.gitignore` — este plano não é versionado | Governança | **Decisão humana** |
| **P11** | Cobertura real de `quarkus-spring-data-jpa` — linha a linha da matriz §6.3 | Fase 4 | **Investigação obrigatória** |
| **P12** | Native em Alpine: Mandrel musl — manter como opcional pós-benchmark | Fases 10–12 | **Decisão humana após números** |
| **P13** | `JURISDICTION_SPECIFIC` só em `.env.dev`, sem referências — lixo ou feature oculta? | Limpeza | Investigação |
| **P14** | Divergências `readme.md` vs realidade (CI, versões) | Docs | Atualização futura |
| **P15** | Estratégia de compartilhamento: **Opção B confirmada e executada na Fase 2** (2026-12-29) — módulo `lal-core` criado (735 fontes main domain/application + 118 testes; 2 testes de infra de `Get*StatusService` permanecem no app `api`), app Spring consome o core, reactor verde (696+434=1130 testes, uma execução cada). Adaptações mínimas: (a) `MeterChecker.find()` → `Double` (null = gauge ausente; só `value()` era usado); (b) remoção do `@NonNull` jspecify em `GameTurn.compareTo`. `slf4j-api` permanece no core apenas pelo `Level` de `AuditService` (facade presente nos dois stacks). Esqueleto Quarkus adiado para a Fase 3 (evita pom vazio sem runtime). | Fase 2 | **Confirmada B** |
| **P16** | Limiares de aprovação de benchmark (§10.6 — 25%/10%/95% são **propostos**, não medidos) | Fase 10 | **Confirmação humana** |
| **P17** | Disponibilidade de imagem JRE Alpine/musl para a versão Java alvo | Fase 11 | Verificação |
| **P18** | Escolha final `quarkus-websockets-next` vs clássico | Fases 6/7 | **Decidido na Fase 6 (2026-12-29): `quarkus-websockets-next` 3.20.3** — spike cobriu 10/10 do checklist §6.7 sem mudança de protocolo (item 4 parcial: sem backpressure nativo na 3.20.3, mitigação no adapter; item 9 em escala reduzida 30s). Evidências em `docs/FASE-6-WEBSOCKETS-SPIKE.md`; clássico só como fallback se a onda 5 da Fase 7 revelar gap. |

---

*Fim do plano (v2). Execução futura deve seguir as fases na ordem, sem pular critérios de conclusão. Alterações em Domain/Application restritas à Fase 1. Banco de dados intocado. Native opcional. Nenhuma implementação foi realizada na elaboração deste documento.*
