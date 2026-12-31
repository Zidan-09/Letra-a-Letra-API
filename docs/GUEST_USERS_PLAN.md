# Plano de Implementação — Usuários Convidados (Guest Users)

> **Status:** planejamento (nenhum código alterado nesta etapa).
> **Escopo deste documento:** diagnóstico da arquitetura real, decisões técnicas fechadas (com alternativas registradas) e plano faseado para implementar (1) criação de conta convidada, (2) vinculação por email+senha e (3) vinculação por Google, preservando `userId`, progresso, carteira, inventário e estatísticas.
> **Runtime de produção:** Quarkus Native (`api-quarkus`, Fase 13 — ver `docs/FASE-13-CUTOVER.md`). O módulo Spring (`api/`) é mantido como referência/rollback. O núcleo compartilhado é `lal-core` (domínio + aplicação). Toda a implementação nova nasce em `lal-core` + `api-quarkus`; a paridade com o módulo Spring é uma decisão explícita (ver D7, §12).

---

## 1. Visão geral e objetivos

### 1.1 Objetivo

Permitir que o jogador entre no jogo imediatamente como **convidado** (sem email, sem senha, sem Google), receba um `userId` permanente e tokens de sessão reutilizando o mecanismo JWT + refresh token já existente, e posteriormente **vincule uma identidade permanente à mesma conta** (email+senha ou Google), sem criar um novo jogador e sem perder dados.

### 1.2 Regras de negócio centrais (inegociáveis)

| # | Regra |
|---|---|
| R1 | Conta convidada **não** tem email, **não** tem senha, **não** tem `googleId`. Tem `userId` (UUID), username gerado, access token e refresh token. |
| R2 | Somente conta convidada pode vincular identidade permanente. Conta que já tem email+senha **ou** Google nunca pode usar os fluxos de vinculação (`409`). |
| R3 | A condição "é convidado" é derivada **exclusivamente** do estado real da linha no banco, carregada sob lock dentro da transação, a partir do `userId` do principal autenticado. Nunca de campos enviados pelo cliente. |
| R4 | Vinculação é uma **operação atômica** sobre a mesma linha: ou vincula e a conta deixa de ser convidada, ou nada muda. Sem criação de novo `User`, sem merge de contas. |
| R5 | Após vincular, o jogador **continua autenticado** na mesma sessão (não rotacionar `tokenVersion`, não revogar a sessão, não exigir novo login). |
| R6 | Perda dos dados locais (desinstalar/limpar dados) = perda definitiva da conta convidada. **Não** haverá endpoint de recuperação de convidado por `userId` (isso seria um backdoor de enumeração/tomada de conta). |
| R7 | Compatibilidade total: login email+senha e login Google atuais continuam funcionando; contas existentes não são alteradas; sessões ativas respeitam as regras atuais de revogação/rotação. |

### 1.3 Fora de escopo (registrado para não virar decisão implícita)

- Verificação de posse do email antes de ativar a credencial (ver D4/Risco R-2 — v1 segue o mesmo modelo de confiança do cadastro atual, que também não verifica).
- Limpeza/expiração automática de contas convidadas abandonadas (ver D8).
- Múltiplas sessões simultâneas (hoje a sessão é única por usuário — `user_session.user_id UNIQUE`).
- Login de convidado em segundo dispositivo (impossível por construção: sem credencial reutilizável).

---

## 2. Diagnóstico da arquitetura atual

### 2.1 Módulos e camadas (estado real)

- Raiz Maven (`pom.xml`): `lal-core` (domínio+aplicação, Java 21), `api` (Spring Boot legado), `api-quarkus` (produção, Quarkus 3.20.3, Native musl-static desde a Fase 13).
- Convenção Feature First + DDD + Clean Architecture (`AGENTS.md`): `features/<feature>/domain|application|infrastructure`; dependência `infrastructure → application → domain`; casos de uso `*UseCase`, entradas `*Input`, saídas `*Output`; repositórios são interfaces segregadas no domínio (ex.: `features/user/domain/repository/` contém `SaveUser.java`, `FindUser.java`, `CheckIfExists.java`, ...).
- Injeção de dependências: no Quarkus, beans `@Produces` em `features/user/infrastructure/config/UserConfig.java`, cada caso de uso embrulhado em `TransactionalUseCase` (`lal-core/.../shared/application/usecase/TransactionalUseCase.java`), que aceita um conjunto `commitOn` de exceções que devem **confirmar** a transação antes de propagar (mecanismo já usado por `RefreshSessionUseCase` e `ResetPasswordUseCase`).

### 2.2 Modelo de usuário atual

`lal-core/.../features/user/domain/User.java` (linhas 15–27):

```java
private final UUID userId;
private String username;
private final String email;          // final — não pode ser vinculada depois
private String passwordHash;         // mutável via changePassword(...)
private UUID tokenVersion;
private final String googleId;       // final — não pode ser vinculada depois
```

- Fábrica `UserFactory.java` expõe apenas `createLocal(nickname,email,hash)` e `createGoogle(nickname,email,googleId)` — sempre com email e sempre com um método permanente.
- `User.create(...)` (linhas 57–77) inicializa `stats`, `wallet`, `activeEffects` e `BanInfo` vazios. **Convidado reusará exatamente essa inicialização** (progresso nasce zerado e evolui normalmente).
- Não existe enum de tipo de conta, flag de convidado ou claim de convidado no JWT.

`api-quarkus/.../persistence/postgres/entity/UserJpaEntity.java`: `email @Column(nullable=false, unique=true)`, `username nullable=false unique`, `passwordHash` e `googleId` anuláveis.

Banco (`docker/postgres/02_tables.sql`, tabela `"user"`):

```sql
"email" VARCHAR(50) UNIQUE NOT NULL,
"password_hash" VARCHAR(100),
"google_id" VARCHAR(100) UNIQUE,
CONSTRAINT check_auth_method CHECK ("password_hash" IS NOT NULL OR "google_id" IS NOT NULL)
```

> **Conclusão do diagnóstico:** hoje um convidado é **irrepresentável**: `email NOT NULL` + `CHECK` exigindo credencial permanente. A mudança de schema é pequena e localizada (ver §7), mas é obrigatória.

### 2.3 Autenticação e sessão (o que será reusado sem alteração)

| Componente | Arquivo | Comportamento relevante |
|---|---|---|
| Access token | `api-quarkus/.../shared/infrastructure/service/JsonWebTokenService.java` | JWT HS256 com claims `subject=userId`, `role`, `tokenVersion`; expiração `app.security.token.expiration` (prod: 15 min). Sem claim de tipo de conta. |
| Emissão de sessão | `lal-core/.../user/application/usecase/IssueSessionUseCase.java` | Sessão **única** por usuário (`findByUserIdForUpdate` → `renew` ou `create`); refresh token opaco, persiste só o hash (`TokenHashService`), expiração deslizante configurável (90 dias). |
| Refresh | `lal-core/.../user/application/usecase/RefreshSessionUseCase.java` | `POST /user/auth/refresh`: bloqueia a sessão `FOR UPDATE`, rotaciona (`current→previous`), janela de recuperação do token anterior (`REFRESH_RECOVERY_WINDOW`, 5 min) para retries, reuso indevido revoga com `TOKEN_REUSE`. **Não olha método de autenticação** → funciona para convidado sem nenhuma mudança. |
| Login email+senha | `AuthUserUseCase.java` | `findByEmail` → ban check → `PasswordService.matches` (BCrypt, `BCryptPasswordService`) → `IssueSessionUseCase` + `generateUserToken`. `hash==null` → `InvalidPasswordException` (guest com email nulo jamais chega aqui, pois não há login por id). |
| Login Google | `GoogleAuthUseCase.java` | `GoogleTokenService.verify(token)` → `findByGoogleId` ou **cria** usuário via `UserFactory.createGoogle` (username de `NicknameService`) → sessão. Verificação em `GoogleAuthTokenService` com `GoogleIdTokenVerifier` (audiência = `CLIENT_ID`, issuers `accounts.google.com`, config em `GoogleConfig.java`). |
| Principal (autorização) | `UserPrincipalResolver.java` + `CachedUserPrincipalResolver.java` | Resolve `userId+tokenVersion+ban` do banco (ou snapshot Redis de 30s). `AuthenticatedUser` = `(UUID auth, String name, boolean isAdmin, boolean isSuper)` — **não carrega tipo de conta**, e não deve carregar (§5). |
| Acesso ao principal no resource | `JwtPrincipalIdentityAccessor.current(RoutingContext)` | Padrão já usado em `UserQueryResource.getMyProfile` e `AuthUserResource.logout`: `principal.auth()` é o `userId`. |
| Segurança HTTP | `JwtHttpSecurityPolicy.isPermitAll` + `SecurityFilters` + `application.properties` (`quarkus.http.auth.permission.*`) | `POST /user/auth/**` já é `permitAll`; todo o resto exige Bearer. `@Authenticated` nos métodos do resource reforça a exigência quando a rota está sob prefixo `permitAll` (precedente: `logout`). |
| Rate limit | `RateLimitFilter.java` | 30 req/60s por `remoteAddr:URI` em caminhos protegidos (inclui `POST /user/auth*` e `POST /user`). Em memória, por instância. |
| Auditoria | `BusinessAuditRecorder` (port em `lal-core/.../features/audit/application/port/`) + `AuditEventType` | Enum atual não tem eventos de conta/linking; `AuditCategory.ACCOUNT` já existe. Padrão de uso em `CommandFailureWsAuditor` (`builder().category().eventType().actor().resourceType().sourceType(HTTP)...`). |
| Senha | `BCryptPasswordService` (`PasswordService.hash/matches`) | Hash BCrypt padrão do `BCryptPasswordEncoder`. Validação atual de entrada: `CreateUserRequest` usa `@Email` + `@Size(min=8,max=16)` (ver D5). |
| Username | `SelectNicknameService.java` (`NicknameService.get()`) | Gera `Primeira+Segunda+sufixoHex` ≤15 chars com loop `existsByNickname`. Será reusado para o convidado (username continua `NOT NULL UNIQUE`). |
| Reset de senha | `ForgotPasswordUseCase`, `ResetPasswordUseCase`, `PasswordResetCode` | Código por email (hash, 5 tentativas, 15 min). `ResetPasswordUseCase` rotaciona `tokenVersion`, revoga sessão e fecha WS — comportamento que **não** deve ser copiado pela vinculação (R5). Após vincular por email, o fluxo passa a funcionar para a conta naturalmente. |

### 2.4 Persistência de usuários — ponto de atenção crítico para a atomicidade

`JpaUserRepository` (Quarkus) tem **dois caminhos de escrita**:

1. **Procedimento**: `saveUser()` abre uma **nova conexão JDBC** do pool Agroal (`dataSource.getConnection()`) e executa `CALL sp_user_save(...)` (`docker/postgres/04_procedures.sql`). Essa escrita **não participa da transação do `TransactionalUseCase`/Hibernate** — commit/rollback do caso de uso não a controla.
2. **Fallback EntityManager**: `legacySave()` usa `persistOrMerge` via `EntityManager` (transacional, dentro da tx do caso de uso).

Leituras seguem o mesmo padrão (`sp_user_find_by_*` em `03_functions.sql` com fallback JPQL `FIND_DETAILS`). Erros de procedure/constraint são traduzidos por `ProcedureExceptionTranslator` (SQLState `23505` + substring `email`/`username` → exceções de domínio; códigos `P00xx` dedicados).

> **Implicação direta para a vinculação (§5):** o caminho "ler `User`, mutar em memória, chamar `save(user)`" é **inadequado** como garantia de atomicidade da vinculação: (a) entre a leitura e a escrita via procedure em conexão separada, outra requisição pode concluir a vinculação e uma sobrescreve a outra silenciosamente; (b) rollback do caso de uso não desfaz a procedure já executada.
> A solução (§6.3) usa um **UPDATE condicional com predicado de convidado** (`... WHERE user_id=? AND email IS NULL AND password_hash IS NULL AND google_id IS NULL`) executado dentro da transação do caso de uso — atômico por construção no banco, independentemente do lock pessimista — somado à leitura `FOR UPDATE` da linha para checagens de ban/auditoria, no mesmo padrão já provado para sessões (`JpaUserSessionRepository.findByUserIdForUpdate`, `findByTokenHashForUpdate`; teste `UserSessionLockConcurrencyTest`).

### 2.5 Cache de usuário/perfil

- `CachedUserRepository` decora `UserRepository`: **leituras delegam sem cachear**; `save/saveAll` evictam perfil + snapshot de principal **after-commit** (`AfterCommitRunner`).
- `UserProfileSnapshot` (perfil de `GET /user/me`): guarda `email`, mas reconstrói o domínio com `passwordHash=null, googleId=null, tokenVersion=null` (comentário explícito no arquivo: um hit jamais sustenta autenticação).
- `CachedUserPrincipalResolver`: snapshot TTL 30s valida `tokenVersion` e ban; fail-open para o banco.

> **Implicação:** qualquer escrita nova de identidade que contorne `CachedUserRepository.save` **não evictará** o cache. A operação de vinculação (§6.3) deve passar pelo decorator (como método novo da porta) para herdar a evicção after-commit — senão `GET /user/me` pode servir perfil "convidado" por até o TTL após a vinculação.

### 2.6 Erros e mapeamento HTTP

- Hierarquia em `lal-core/.../shared/domain/exception/`: `ConflictDomainException→409`, `ForbiddenDomainException→403`, `UnauthorizedDomainException→401`, `BadRequestDomainException→400`, `NotFoundDomainException→404` (mapeados por `DomainExceptionHttpMapper` no Quarkus; respostas JSON `{success:false, code, message}` via handlers em `shared/infrastructure/presentation/dto/handlers/`).
- Mensagens centralizadas em enums `MessageCode` (ex.: `UserMessages.EMAIL_ALREADY_IN_USE`). Novas exceções de domínio devem seguir esse padrão (uma classe por exceção, em `features/user/domain/exception/` ou subpacote apropriado, estendendo a categoria certa).
- Atenção a homônimos: já existem **dois** `EmailAlreadyInUseException` (um em `features/user/domain/exception/` — `409` — e um em `features/admin/domain/exception/`, usado por `ProcedureExceptionTranslator` para `P0014`/`23505`). O tradutor mapeia para o de **admin**; nos fluxos de usuário isso já acontece hoje no `23505` de email. A vinculação deve preferir a checagem prévia de domínio (`existsByEmail` → exceção de **user**) e tratar o `23505` residual como a mesma exceção de user no adaptador (ver §8.4), sem introduzir um terceiro tipo.

### 2.7 Cliente do jogo — Godot Engine (APK Android)

**Não há código do cliente do jogo neste repositório.** O repo contém apenas a API (Quarkus/Spring), scripts SQL, ferramentas Node de E2E em `tools/` e uma UI de teste estática em `api-quarkus/src/main/resources/META-INF/resources/ui/` (`index.html`+`script.js`), que está **defasada** (posta em `/user/login`, rota inexistente; guarda token só em memória).

O cliente de produção é um **APK Android construído com Godot Engine** (informado pelo responsável do produto; o projeto Godot vive em repositório separado). Portanto:

- A §9 é um **contrato de integração** para esse repositório Godot externo, escrito com primitives reais da engine (GDScript/C#, `HTTPRequest`, `user://`, plugin Android) — não com estratégias genéricas por classe de plataforma.
- A única pendência de cliente que resta é **implementacional** (D9, §12): como persistir o refresh token num storage Android protegido por Keystore a partir do Godot (plugin Android nativo próprio ou plugin de secure storage). Isso é um gate da Fase 5 (§13), não uma dúvida de plataforma — plataforma e engine já estão decididas.
- O login Google no cliente usa o fluxo nativo Android (Credential Manager / Sign-In SDK via plugin Godot), que entrega o ID token à API; o servidor jamais confia num email montado no cliente (§4.3, §9.1).

### 2.8 Schema/migração — como o banco evolui hoje (sem Flyway/Liquibase)

- **Não há Flyway, Liquibase nem qualquer ferramenta externa de migrations** — e este plano **não introduz nenhuma** (§7, D11): sem dependência nova no `pom.xml`, sem serviço/container de migration no Compose, sem tabela de histórico de migrations. O projeto administra o PostgreSQL com Docker Compose + scripts SQL próprios, e a guest users segue exatamente esse modelo.
- Estrutura preservada, com dois papéis distintos que **não se substituem**:
  - `docker/postgres/01_extensions.sql … 05_indexes.sql` — **schema consolidado para bancos novos**. É o estado completo e corrente do schema, montado em `/docker-entrypoint-initdb.d` no Compose de desenvolvimento e reusado nos testes Quarkus (`%test.quarkus.datasource.devservices.init-script-path=db/01…,05…`, com cópias em `src/test/resources/db/`).
  - `docker/postgres/migrations/` — **scripts incrementais para bancos existentes** (um arquivo SQL por mudança, aplicado manualmente no deploy — §7.4). Este plano cria um único arquivo novo: `docker/postgres/migrations/2026_guest_users.sql`.
  - Toda mudança de schema da feature entra nos **dois** lugares: nos consolidados `02/05` (para quem cria banco do zero) **e** no incremental (para quem já tem volume com dados). Nenhum dos dois, sozinho, está completo.
- **Limite operacional crítico do `initdb`:** os scripts de `/docker-entrypoint-initdb.d` rodam **somente na primeira inicialização de um volume vazio**. Quando o volume `postgres_data` já existe (todo servidor real), **adicionar ou editar scripts em `docker/postgres/` não reexecuta nada** — o container sobe com o volume intacto e o schema antigo. É por isso que banco existente só é atualizado pelo script de `migrations/` aplicado explicitamente via `docker compose exec` (§7.4) — nunca "subindo o container outra vez".
- Em produção (`docker-compose.prod.yml`), o serviço `postgres` (container `lal-postgres`, volume `postgres_data`) **nem sequer monta** `./docker/postgres` e não publica porta no host: o único acesso é `docker compose exec` no serviço, com as credenciais do `.env` (`DB_NAME`/`DB_USER`/`DB_PASSWORD`) — mesmo padrão já usado por `scripts/migrate-db.sh` para restaurar o dump do cutover (§7.4).
- O Hibernate roda com `validate` (prod): a aplicação **não** cria/altera schema sozinha. Schema novo sem migration aplicada = API quebrada na subida/validação; migration sem a imagem nova = banco já aceitando convidados que a API antiga não sabe criar (inócuo — §7.5). A ordem do deploy é backup → migration → imagem nova (§10.2).
- Estratégia adotada (§7): alterar os consolidados `02`/`05` para instalações novas **e** entregar o incremental idempotente para bancos existentes, com auditoria prévia, backup obrigatório, parada em erro de SQL, verificações pós-execução e rollback que não destrói convidados.

---

## 3. Funcionamento do sistema de convidados

### 3.1 Definição formal (fonte única de verdade no domínio)

Uma conta é convidada **se e somente se** os três campos de identidade estão nulos:

```java
user.getEmail() == null && user.getPasswordHash() == null && user.getGoogleId() == null
```

O tipo de conta é um conceito **derivado**, nunca armazenado como coluna sincronizada (decisão D1, §12):

```java
// lal-core/.../features/user/domain/AccountType.java (novo)
public enum AccountType { GUEST, EMAIL_PASSWORD, GOOGLE }

public static AccountType of(String email, String passwordHash, String googleId) {
    if (passwordHash != null) return EMAIL_PASSWORD;
    if (googleId != null)     return GOOGLE;
    return GUEST; // invariante do banco garante email==null neste ramo
}
```

E no agregado `User`: `isGuest()`, `getAccountType()`, e os métodos de transição `linkEmailPassword(email, passwordHash)` e `linkGoogle(email, googleId)` (ver §6.1) que lançam exceção de domínio se chamados sobre conta não-convidada — a invariante vive no domínio, não só no controller/use case.

> **Por que derivado e não coluna `account_type`?** (detalhe em §12/D1) Não há como representar "convidado" sem derivar dos campos que já existem; uma coluna redundante exigiria sincronização em `sp_user_save`, nos dois fallbacks EM, nos mappers de procedure/tuple e no snapshot de cache — quatro lugares para divergir, com benefício zero de integridade (o `CHECK` do banco já expressa a mesma regra). Se um dia houver relatório que precise filtrar convidados em massa, a resposta é a **consulta parcial indexada** (§7), não uma segunda fonte de verdade.

### 3.2 Ciclo de vida

1. **Criação** (`POST /user/auth/guest`): gera username via `NicknameService`, cria `User` convidado (email/senha/google nulos), persiste (stats/wallet zerados, `tokenVersion` novo), emite sessão (`IssueSessionUseCase`) e access token (`TokenService.generateUserToken`) — espelhando `GoogleAuthUseCase.execute` (linhas 56–61), sem a parte de Google.
2. **Uso normal**: convidado autentica em tudo (HTTP + WebSocket `/ws/game?token=...`, pois principal e handshake só dependem de `userId+tokenVersion`+ban). Jogabilidade, loja com moedas, inventário, amigos, tickets — tudo funciona, pois nada no domínio condiciona comportamento ao método de autenticação (verificado por inspeção dos use cases; nenhum checa `email/passwordHash/googleId` além de login/reset).
3. **Persistência de sessão**: refresh token (90 dias deslizantes) guardado localmente (§9); a cada abertura, refresh rotaciona e o cliente persiste o **novo** par imediatamente.
4. **Vinculação** (email+senha ou Google): transição única, irreversível por estes fluxos (R2–R5). A partir daí a conta é permanente e se comporta exatamente como uma conta criada pelo fluxo atual equivalente.
5. **Perda de dados locais**: conta convidada torna-se inalcançável (órfã no banco). Não há recuperação (R6). Órfãs são apenas desperdício de linhas; limpeza é trabalho operacional futuro (D8), nunca um endpoint de "retomar conta".

### 3.3 O que o convidado **não** pode fazer (por construção, não por checagem extra)

- Login por email+senha (`AuthUserUseCase` busca por email; email é `null`, e a guarda `hash==null → InvalidPasswordException` cobre qualquer tentativa de forjar um email igual ao username etc.).
- Login Google que "caia" na conta convidada: `GoogleAuthUseCase.findByGoogleId` não encontra (googleId nulo) e criaria uma **conta nova separada** — comportamento correto e que motiva o endpoint de **vinculação** (§4.2) em vez de reusar o login Google.
- Reset de senha antes de vincular (não há email para onde enviar; `ForgotPasswordUseCase.findByEmail` nunca retorna um convidado).
- "Continuar como convidado" por `userId` informado pelo cliente: nenhum endpoint aceita `userId` como credencial (R6). O refresh token é a única credencial — quem o possui, possui a sessão (mesma confiança de qualquer conta atual).

---

## 4. Fluxos

### 4.1 Criação de convidado e renovação de sessão

```
Cliente                API (Quarkus)                                    Postgres
  │  POST /user/auth/guest     │                                            │
  │ ─────────────────────────► │ AuthUserResource.guest()                   │
  │                            │  └─ CreateGuestUserUseCase                 │
  │                            │     ├─ NicknameService.get()               │
  │                            │     ├─ UserFactory.createGuest(nick)      │
  │                            │     ├─ userRepository.save(user) ────────► │ INSERT "user" (email NULL...)
  │                            │     ├─ IssueSessionUseCase ──────────────► │ INSERT user_session (hash)
  │                            │     └─ TokenService.generateUserToken      │
  │  201 {id, token, refreshToken}                                         │
  │ ◄───────────────────────── │                                            │
  │ persiste refreshToken em armazenamento seguro (§9.2)                   │
  │                            │                                            │
  │  (reabertura) POST /user/auth/refresh {refreshToken}                   │
  │ ─────────────────────────► │ RefreshSessionUseCase (inalterado) ──────► │ SELECT ... FOR UPDATE; rotate
  │  200 {id, token, refreshToken'}                                        │
```

- **Reuso total**: resposta `AuthUserResponse{id,token,refreshToken}` (mesmo DTO de login/refresh/Google) e saída `SignInOutput` reutilizados — o cliente trata guest, login email e login Google pelo mesmo contrato de sessão. O estado "sou convidado?" vem de `GET /user/me` (§8.5), nunca do corpo do login.
- **Status**: `201 Created` (cria recurso `User` + sessão), como `POST /user` hoje (`UserQueryResource.createUser` → `ApiResponseHandler.success(dto, 201)`).
- **Rate limit**: rota sob `/user/auth/*` já entra em `RateLimitFilter.isProtected` (30/min/IP+URI). Limitação conhecida: abuso por troca de IP/NAT e concentração atrás de proxy (ver Risco R-1 e D10).

### 4.2 Vinculação por email + senha

```
Cliente (autenticado como convidado)          API                               Postgres
  │ Bearer <accessToken do convidado>           │                                  │
  │ POST /user/link/email {email, password} ──► │ UserLinkResource.linkEmail()     │
  │   (principal → userId; body NÃO tem userId) │  └─ LinkEmailAccountUseCase      │
  │                                             │     ├─ findByIdForUpdate(userId)►│ SELECT ... FOR UPDATE
  │                                             │     ├─ user.isGuest()? ── não ──►│ (409 ACCOUNT_NOT_GUEST + auditoria)
  │                                             │     ├─ existsByEmail(email)? ──► │ (409 EMAIL_ALREADY_IN_USE)
  │                                             │     ├─ PasswordService.hash(pw)  │
  │                                             │     └─ link UPDATE condicional ─►│ UPDATE "user" SET email=?,password_hash=?
  │                                             │                                  │ WHERE user_id=? AND email IS NULL
  │                                             │                                  │   AND password_hash IS NULL AND google_id IS NULL
  │                                             │     └─ audit ACCOUNT_LINKED      │
  │  200 {accountType:"EMAIL_PASSWORD", email}  │                                  │
  │ GET /user/me para atualizar estado local    │                                  │
```

### 4.3 Vinculação pelo Google

```
Cliente (autenticado como convidado)          API                               Postgres / Google
  │ SDK Google → idToken                         │                                  │
  │ POST /user/link/google {token} + Bearer ───► │ UserLinkResource.linkGoogle()    │
  │                                             │  └─ LinkGoogleAccountUseCase     │
  │                                             │     ├─ GoogleTokenService.verify(token)
  │                                             │     │   └─ GoogleIdTokenVerifier ─►│ (audiência CLIENT_ID, issuer, exp)
  │                                             │     ├─ payload={email, sub=googleId, emailVerified}
  │                                             │     ├─ findByIdForUpdate(principal.auth())
  │                                             │     ├─ isGuest()? ── não ──► 409  │
  │                                             │     ├─ findByGoogleId(sub)? ──► outra conta? (409 GOOGLE_ALREADY_IN_USE)
  │                                             │     ├─ existsByEmail(payload.email)? ──► (409 EMAIL_ALREADY_IN_USE)
  │                                             │     └─ UPDATE condicional SET google_id=?, email=? WHERE convidado ─► Postgres
  │  200 {accountType:"GOOGLE", email}           │
```

O cliente **nunca** é confiável quanto ao conteúdo do idToken: email/`sub` só são aceitos do resultado de `GoogleTokenService.verify` (assinatura, audiência, issuer e expiração validados pela lib oficial já configurada em `GoogleConfig`). O email exibido/associado é o do payload verificado, não um campo do body.

### 4.4 Fluxos que **não** mudam

- `POST /user` (cadastro local), `POST /user/auth`, `POST /user/auth/google`, `POST /user/auth/refresh`, `POST /user/auth/logout`, forgot/verify/reset: **nenhuma alteração de contrato**. Em particular, `GoogleAuthUseCase` continua criando conta nova quando o `googleId` é desconhecido — a vinculação é um endpoint separado, chamado com Bearer de convidado.
- WebSocket de jogo/admin: token de convidado é um JWT de usuário comum.

---

## 5. Regras de segurança (detalhamento da regra crítica)

### 5.1 Identificação do convidado no backend — somente estado real do banco

1. O `userId` vem **exclusivamente** do principal autenticado: `JwtPrincipalIdentityAccessor.current(context).auth()` (validado por `SecurityFilters` → `JsonWebTokenService.getTokenContent` → `UserPrincipalResolver`/`CachedUserPrincipalResolver`, que conferem `tokenVersion` e ban contra o banco). Os DTOs de vinculação **não possuem campo `userId`**; se um cliente migrado enviar um campo extra, ele é ignorado pela desserialização e jamais lido.
2. O caso de uso carrega a linha **do banco, com lock** (`findByIdForUpdate`, novo método da porta — §6.2), dentro da transação do `TransactionalUseCase`. Não usa snapshot de cache (`CachedUserRepository.find` delega direto ao banco; mas mesmo que usasse, o snapshot de principal não contém email/senha/google e o de perfil reconstrói esses campos como `null` — por isso a decisão de guest **nunca** pode partir de cache).
3. A decisão é `user.isGuest()` sobre essa linha materializada — predicado no domínio (§3.1), não comparação de strings nem claim de JWT (claim ficaria stale após a vinculação e é controlado pelo cliente, logo inaceitável).

### 5.2 Atomicidade e concorrência (três camadas, qualquer uma sozinha já impede duplicidade)

| Camada | Mecanismo | O que impede |
|---|---|---|
| L1 — Lock pessimista | `findByIdForUpdate` (`SELECT … FOR UPDATE`, padrão já provado em `JpaUserSessionRepository` + `UserSessionLockConcurrencyTest`) serializa duas vinculações simultâneas do **mesmo** usuário: a segunda lê a linha já vinculada e recebe `409 ACCOUNT_NOT_GUEST`. | Corrida intra-usuário (duplo clique, retry, dois devices) |
| L2 — UPDATE condicional (CAS) | `UPDATE "user" SET … WHERE user_id=:id AND email IS NULL AND password_hash IS NULL AND google_id IS NULL`; `rowCount==0` ⇒ tratar como `409` | Corrida que escape do lock (ex.: escrita via procedure em conexão separada em `sp_user_save` por outro fluxo concorrente, §2.4) |
| L3 — Constraints do banco | `UNIQUE(email)`, `UNIQUE(google_id)` + novo `CHECK` de identidade (§7) | Dois convidados vinculando o **mesmo** email/Google; qualquer escrita que viole o invariante |
| (tradução) | `23505` residual traduzido para `EMAIL_ALREADY_IN_USE`/`GOOGLE_ALREADY_IN_USE` (`409`) no adaptador/`ProcedureExceptionTranslator` | Erro de corrida virar `500` |

A escrita de vinculação é **um único UPDATE** (sem `INSERT` em `user_stats`/`user_wallet` — essas linhas já existem desde a criação do convidado e **não são tocadas**; progresso, moedas, itens e conquistas estão em tabelas filhas referenciando o mesmo `user_id` e permanecem intactas por construção). Não existe "mesclar contas" em nenhum ponto do desenho.

### 5.3 Tentativas sobre conta permanente = evento de segurança

- Conta permanente (email ou Google) que chama `/user/link/*`: `409 ACCOUNT_NOT_GUEST` + auditoria `ACCOUNT_LINK_DENIED` (outcome `FAILURE`, `category=ACCOUNT`, `actor=USER(principal)`, `resource=USER`, `source=HTTP`, metadados `{method, reason}` — **sem** senha, **sem** idToken, **sem** email bruto).
- A auditoria da falha precisa **sobreviver ao rollback**: registrar o bean do caso de uso com `commitOn = {AccountNotGuestException, EmailAlreadyInUseException, GoogleAlreadyInUseException}` no `TransactionalUseCase` (mecanismo existente, §2.1) e gravar via `BusinessAuditRecorder.recordFailure(...)` dentro do caso de uso antes de lançar. Confirmar na implementação que `PersistedAuditRecorder` participa da mesma tx.
- Sem tokenVersion rotation e sem revogar sessão em tentativa negada: punir lockout criaria vetor de DoS contra a própria conta; o sinal de abuso é a trilha de auditoria + rate limit (§5.4). Threshold/alerta é operação futura (D10).

### 5.4 Rate limiting e abuso na criação de convidados

- Criação de convidado é anônima e barata ⇒ vetor de spam de contas (também gera consumo de usernames). Mitigações na v1: reusar `RateLimitFilter` (30/min/IP+URI cobre `POST /user/auth/guest` pela regra `/user/auth*`), adicionar `POST /user/link/*` a `isProtected` (hoje só cobre `POST /user` exato e `/user/auth*`), e monitorar contagem de convidados criados/vinculados (auditoria).
- Limitações assumidas e registradas: rate limit é em memória/por instância e chaveado por `remoteAddr` (atrás do proxy reverso/túnel, vários jogadores podem compartilhar IP). CAPTCHA/attestation de dispositivo estão **fora** da v1 (D10); se virarem requisito, o ponto de extensão é um filtro/validador no `CreateGuestUserUseCase` via nova porta de aplicação — não mudar o desenho atual por especulação.

### 5.5 Propriedade da conta e sessão pós-vinculação

- A prova de propriedade da conta convidada é a posse do par access+refresh (mesmo modelo de confiança de todas as contas hoje). Quem tem o Bearer do convidado pode vincular — é exatamente o dono da sessão, que já pode jogar, gastar moedas etc. Não há senha atual para reautenticar (convidado não tem senha) — exigir uma "senha atual" seria impossível por construção.
- Pós-vinculação: **não** rotacionar `tokenVersion` (diferente de `ResetPasswordUseCase`, que rotaciona porque a credencial foi trocada sob suspeita), **não** revogar/rotacionar a sessão refresh, **não** fechar WS. O access token corrente continua válido até expirar (15 min) e o refresh segue com a mesma sessão única. O cliente apenas atualiza o estado local via `GET /user/me`.
- Banimento continua soberano: principal de usuário banido é rejeitado (`UserPrincipalResolver`), refresh revoga com `USER_BANNED`, e os casos de uso de vinculação repetem a checagem de ban sobre a linha bloqueada (`UserBannedFromGameException` → `403`), consistente com `AuthUserUseCase`/`GoogleAuthUseCase`.

---

## 6. Modelo de domínio e portas (alterações em `lal-core`)

### 6.1 Agregado `User` e fábrica

Arquivo: `lal-core/src/main/java/com/letraaletra/api/features/user/domain/User.java`

- `email`: `final` → mutável (apenas pelos métodos de vinculação); `googleId`: `final` → mutável (apenas por `linkGoogle`).
- Novo: `isGuest()`, `getAccountType()` (via `AccountType.of(...)`), `linkEmailPassword(String email, String passwordHash)`, `linkGoogle(String email, String googleId)`.
  - Ambos os métodos: se `!isGuest()` → `AccountNotGuestException`; se argumento obrigatório nulo/em branco → `BadRequestDomainException` (exceção específica `InvalidUserDataException` se criado um tipo para isso, seguindo `UserMessages.INVALID_USER_DATA` já existente). Não fazem hash (responsabilidade do caso de uso, via `PasswordService`) nem tocam `stats/wallet/tokenVersion`.
- `User.restore(...)`: assinatura **inalterada** (todos os mappers/construtores de teste existentes continuam compilando); `restore` não valida invariante (é reconstrução fiel do banco, como hoje).

Arquivo: `.../domain/UserFactory.java`

- Novo: `createGuest(String nickname)` → `User.create(nickname, null, null, null)`.

Arquivo novo: `.../domain/AccountType.java` (enum conforme §3.1).

### 6.2 Portas de repositório — `FindUser` e operação de vinculação

Padrão atual: interfaces segregadas compostas por `UserRepository extends SaveUser, FindUser, CheckIfExists, CountUsers, GetUsers, SearchUser`.

Alterações propostas:

1. `FindUser`: novo `Optional<User> findByIdForUpdate(UUID id)` — espelho do padrão de sessão (`FindUserSession.findByUserIdForUpdate`). Contrato: requer tx ativa; implementações usam `PESSIMISTIC_WRITE`.
2. Novo arquivo `.../domain/repository/LinkUserIdentity.java` (interface segregada, no mesmo estilo):

```java
public interface LinkUserIdentity {
    /** UPDATE condicional de convidado; true se 1 linha foi atualizada. */
    boolean linkEmailPassword(UUID userId, String email, String passwordHash);
    boolean linkGoogle(UUID userId, String email, String googleId);
}
```

`UserRepository extends …, LinkUserIdentity`. Retornar `boolean` (rowcount) em vez de `void` é o que permite ao caso de uso distinguir "perdi a corrida" (`409`) de sucesso sem reler a linha.

> Alternativa rejeitada: expor `save(user)` genérico e mutar o agregado carregado com lock. Motivo: §2.4 — o caminho principal de `save` executa procedure em conexão separada fora da tx, anulando o lock e o rollback. Um método dedicado com UPDATE condicional via `EntityManager` (transacional) elimina a classe inteira de problemas.

### 6.3 Exceções e mensagens (novas)

Em `.../features/user/domain/exception/` (+ códigos em `UserMessages.java`):

| Exceção | Base | HTTP | `code` | Quando |
|---|---|---|---|---|
| `AccountNotGuestException` | `ConflictDomainException` | 409 | `ACCOUNT_NOT_GUEST` | Vinculação tentada por conta permanente (ou corrida perdida, L2) |
| `GoogleAlreadyInUseException` | `ConflictDomainException` | 409 | `GOOGLE_ALREADY_IN_USE` | `googleId` (ou email do Google) já pertence a outro usuário |
| (reuso) `EmailAlreadyInUseException` (de user) | `ConflictDomainException` | 409 | `EMAIL_ALREADY_IN_USE` | Email informado já cadastrado (checagem prévia ou `23505`) |

### 6.4 Casos de uso novos (todos com `*UseCase`/`*Input`/`*Output` per `AGENTS.md`)

| Caso de uso | Entrada | Saída | Dependências (ports) | Transacional? |
|---|---|---|---|---|
| `CreateGuestUserUseCase` | `CreateGuestUserInput()` (vazia — só identidade do caso de uso; idem `GetUsersInput` com principal quando houver) | `SignInOutput` (reuso) | `UserRepository`, `NicknameService`, `TokenService`, `UseCase<IssueSessionInput,IssueSessionOutput>` | Sim |
| `LinkEmailAccountUseCase` | `LinkEmailAccountInput(UUID userId, String email, String password)` — `userId` **somente** do principal | `LinkAccountOutput(AccountType accountType, String email)` | `UserRepository` (findForUpdate + `LinkUserIdentity` + existsByEmail), `PasswordService`, `BusinessAuditRecorder` | Sim, `commitOn={AccountNotGuest, EmailAlreadyInUse}` (persistir auditoria da negação) |
| `LinkGoogleAccountUseCase` | `LinkGoogleAccountInput(UUID userId, String token)` | `LinkAccountOutput` | `UserRepository`, `GoogleTokenService`, `BusinessAuditRecorder` | Sim, `commitOn={AccountNotGuest, GoogleAlreadyInUse, EmailAlreadyInUse}` |

Fluxo interno (ambos os links):

1. `user = findByIdForUpdate(userId)` → ausente: `UserNotFoundException` (404; deve ser inalcançável com principal válido, mas é o padrão dos demais use cases).
2. `user.isBanned()` → `UserBannedFromGameException` (403).
3. `!user.isGuest()` → auditar `ACCOUNT_LINK_DENIED` (`recordFailure`) → `AccountNotGuestException` (409).
4. Unicidade: email → `existsByEmail` (pré-checagem amigável); Google → `findByGoogleId(sub)` presente (é sempre **outro** usuário, pois guest tem `googleId=null`) → `GoogleAlreadyInUseException`; email do payload Google ocupado por conta local → `EmailAlreadyInUseException`.
5. (Email) `hash = passwordService.hash(password)`; (Google) exigir `payload.emailVerified()==true` — ver §6.5.
6. `updated = link…(userId, …)` (UPDATE condicional). `!updated` → auditar negação → `AccountNotGuestException` (corrida L2/L3). `23505` do banco → traduzir no adaptador para a exceção de domínio correspondente (409), nunca 500.
7. Auditar sucesso `ACCOUNT_LINKED` (`record`, metadata `{method, accountType}`) e retornar `LinkAccountOutput`.

Observação de normalização de email (D3): `UserRepository.existsByEmail`/`findByEmail` hoje são **case-sensitive exatos** e `CreateUserUseCase` não normaliza. Decisão recomendada na §12: normalizar (`trim`+lowercase) **nos mappers de apresentação** de entrada (auth, create e os dois links novos) e auditar duplicados case-insensitive antes de apertar — registrar como ajuste de compatibilidade com teste próprio, ou manter comportamento exato na v1. A vinculação grava o email já normalizado pelo mapper; o login subsequente passa pelo mesmo mapper normalizador.

### 6.5 Google: endurecer o retorno de `verify`

`GoogleAuthData(email, googleId)` hoje não expõe `emailVerified`. Alterações:

- `GoogleAuthData` ganha componente `boolean emailVerified` (record em `lal-core/.../application/output/`).
- `GoogleAuthTokenService.verify` preenche com `Boolean.TRUE.equals(payload.getEmailVerified())` (payload pode trazer `null`).
- `GoogleAuthUseCase` (login) **mantém** o comportamento atual na v1 (não rejeitar por `emailVerified`, para não quebrar logins existentes) — registrado como dívida/decisão separada.
- `LinkGoogleAccountUseCase` **exige** `emailVerified==true`, senão `InvalidTokenException` (401, exceção já existente em `shared/domain/security/exceptions/`). Motivo: na vinculação, o email do Google passa a ser o email da conta (login futuro + reset de senha); aceitá-lo sem verificação permitiria reivindicar email alheio não confirmado.
- Impacto de compilação: todos os lugares que constroem `GoogleAuthData` (serviço + fakes/stubs em testes de `GoogleAuthUseCase`/`GoogleAuthTokenService`) — inventariados em §11.

---

## 7. Alterações no banco de dados

### 7.1 DDL alvo (tabela `"user"`)

```sql
-- email deixa de ser obrigatório (convidados têm NULL; unicidade preservada:
-- no PostgreSQL, múltiplos NULLs não colidem em índice UNIQUE)
ALTER TABLE "user" ALTER COLUMN email DROP NOT NULL;

-- invariante nova substitui check_auth_method
ALTER TABLE "user" DROP CONSTRAINT check_auth_method;
ALTER TABLE "user" ADD CONSTRAINT check_account_identity CHECK (
       (email IS NULL AND password_hash IS NULL AND google_id IS NULL)                    -- GUEST
    OR (email IS NOT NULL AND password_hash IS NOT NULL AND google_id IS NULL)             -- EMAIL_PASSWORD
    OR (email IS NOT NULL AND password_hash IS NULL AND google_id IS NOT NULL)             -- GOOGLE
);
```

Notas:

- A nova `CHECK` é **mais estrita** que a atual num ponto: hoje `password_hash` **e** `google_id` simultâneos são permitidos pelo banco (embora nenhuma factory os produza). A regra de produto ("um único método permanente", §1/R2) pede o XOR acima. **Pré-condição obrigatória:** auditoria (abaixo) confirmar zero linhas com ambos preenchidos; se houver, tratar como incidente de dados antes da migração (não forçar a constraint por cima).
- O `UNIQUE(email)` e o `UNIQUE(google_id)` permanecem — são a camada L3 (§5.2). O nome padrão do constraint de `google_id` (`user_google_id_key`) deve ser preservado/explicitado para a tradução de `23505` por nome de constraint (§8.4).
- Índices: manter `idx_user_email`, `idx_user_username`. Opcional (recomendado): índice parcial para operação/relatórios de convidados órfãos:
  ```sql
  CREATE INDEX IF NOT EXISTS idx_user_guest ON "user" ("created_at")
      WHERE email IS NULL AND password_hash IS NULL AND google_id IS NULL;
  ```

### 7.2 Procedures/functions — impacto

- `sp_user_save` (`04_procedures.sql`): recebe `p_email VARCHAR(50)` — aceita `NULL` sem alteração. Nenhuma mudança de assinatura (evita tocar o `CALL` de 16 parâmetros em `JpaUserRepository.saveUser` e no módulo Spring).
- `sp_user_find_by_*` (`03_functions.sql`): as colunas `email`/`password_hash`/`google_id` já são selecionadas; `NULL` propaga naturalmente para `UserProcedureMapper` (`rs.getString` → `null`). Nenhuma mudança.
- `sp_change_nickname`, `sp_refresh_token`, `sp_ban_user`, `sp_unban_user`: intocadas.
- **Nenhuma procedure nova** é criada (a vinculação usa UPDATE condicional via JPQL no adaptador — §6.2/§8.3). Se a Fase 0 concluir que se quer paridade procedure-first, o desenho equivalente é `sp_user_link_email(p_user_id,p_email,p_hash)` / `sp_user_link_google(...)` com `UPDATE … WHERE` + `RAISE EXCEPTION … P0025/P0026` e mapeamento novo no `ProcedureExceptionTranslator` — alternativa documentada, não adotada (risco da conexão separada, §2.4).

### 7.3 Scripts — onde mexer (sem Flyway/Liquibase, sem dependência nova)

Estrutura **preservada** (§2.8): consolidados `01…05` para bancos novos + incrementais em `migrations/` para bancos existentes. Nenhum serviço/container de migration é criado no Compose e nenhuma biblioteca entra no `pom.xml` (D11).

| Arquivo | Mudança |
|---|---|
| `docker/postgres/02_tables.sql` | `email` sem `NOT NULL`; substituir `check_auth_method` por `check_account_identity`; (opcional) nomear uniques |
| `docker/postgres/05_indexes.sql` | Adicionar `idx_user_guest` parcial (se aprovado) |
| `docker/postgres/03_functions.sql`, `04_procedures.sql` | Sem mudança (verificar `sp_user_save` com email nulo em teste) |
| **Novo** `docker/postgres/migrations/2026_guest_users.sql` | Script **incremental e idempotente** (§7.4) para bancos existentes (prod/staging). Fica **fora** de `/docker-entrypoint-initdb.d`: só `01…05` sobem na criação do volume; `migrations/` roda **uma vez, manualmente, no deploy** — justamente para não rodar duas vezes num banco novo (que já nasce do consolidado atualizado) nem fingir que roda num volume existente (não roda — §2.8) |
| `api-quarkus/src/test/resources/db/` (cópias de `01..05`) | Ressincronizar `02`/`05` (o `%test` usa Dev Services Postgres 16 com esses scripts e `generation=none`) |
| Restaurar dump `scripts/migrate-db.sh` | Sem mudança (dump já traz o schema vigente à época; a migration incremental é aplicada depois, §10.2) |

### 7.4 Migration incremental — auditoria, aplicação e verificações

O arquivo `docker/postgres/migrations/2026_guest_users.sql` é **SQL puro, idempotente**, executado explicitamente durante o deploy (§10.2) — nunca na subida automática de container algum. Estrutura do script:

```sql
-- 2026_guest_users.sql — convidados: email anulável + invariante de identidade.
-- Idempotente: pode ser reexecutado após falha parcial sem erro.
-- Aplicar com ON_ERROR_STOP=1 (ver §7.4.2): qualquer erro aborta o deploy.

-- 0) Auditoria PRÉ (esperado: 0 linhas em todas; se alguma retornar >0, PARAR e tratar como incidente de dados)
SELECT count(*) FROM "user" WHERE email IS NULL OR btrim(email) = '';
SELECT count(*) FROM "user" WHERE password_hash IS NOT NULL AND google_id IS NOT NULL;
SELECT lower(email), count(*) FROM "user" GROUP BY 1 HAVING count(*) > 1;

-- 1) DDL (idempotente)
ALTER TABLE "user" ALTER COLUMN email DROP NOT NULL;
ALTER TABLE "user" DROP CONSTRAINT IF EXISTS check_auth_method;
ALTER TABLE "user" DROP CONSTRAINT IF EXISTS check_account_identity;
ALTER TABLE "user" ADD CONSTRAINT check_account_identity CHECK (
       (email IS NULL AND password_hash IS NULL AND google_id IS NULL)
    OR (email IS NOT NULL AND password_hash IS NOT NULL AND google_id IS NULL)
    OR (email IS NOT NULL AND password_hash IS NULL AND google_id IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS idx_user_guest ON "user" ("created_at")
    WHERE email IS NULL AND password_hash IS NULL AND google_id IS NULL;
```

#### 7.4.1 Procedimento operacional (produção, via serviço `postgres` do Compose)

Pré-condições: serviço `postgres` do `docker-compose.prod.yml` no ar e saudável; `.env` do servidor com `DB_NAME`/`DB_USER`/`DB_PASSWORD`; apenas o Postgres sobe nesta etapa (a API ainda é a imagem antiga ou está parada — o schema novo é compatível com ela, §7.5).

1. **Backup obrigatório antes de qualquer DDL** (mesma disciplina do cutover): dump CUSTOM do banco atual, guardado fora do volume, com verificação de integridade:
   ```bash
   docker compose -f docker-compose.prod.yml --env-file .env exec -T postgres \
       pg_dump -U "$DB_USER" -d "$DB_NAME" -Fc > "backup-pre-guest-users-$(date +%Y%m%d%H%M%S).dump"
   pg_restore -l "backup-pre-guest-users-*.dump" > /dev/null   # falha aqui = abortar o deploy
   ```
   Sem backup válido, **não** se aplica a migration. (É o mesmo padrão de `scripts/migrate-db.sh`, que restaura dumps `backup-pre-*.dump`.)
2. **Auditoria pré-execução** (§7.4, bloco 0): rodar as três consultas de contagem; qualquer resultado diferente de `0` aborta o deploy (dado legado incompatível com a nova `CHECK`, R-5) — corrigir os dados primeiro, nunca relaxar a constraint.
3. **Aplicação explícita, parando em erro**, com o mesmo `psql` do container do serviço `postgres` (não há porta publicada nem serviço de migration):
   ```bash
   docker compose -f docker-compose.prod.yml --env-file .env exec -T postgres \
       psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1 \
       < docker/postgres/migrations/2026_guest_users.sql
   ```
   Para **desenvolvimento local** (`docker-compose.yml`, que também monta `./docker/postgres` em `/docker-entrypoint-initdb.d`): o comando é o mesmo, sem `-f docker-compose.prod.yml`, **e é obrigatório mesmo assim** quando o volume `postgres_data` já existe — editar `02_tables.sql` não reexecuta nada num volume populado (§2.8). Em volume **novo/vazio**, o consolidado atualizado já cria o schema certo e o incremental **não** deve ser aplicado (rodaria idempotente, sem efeito, mas o procedimento correto é: banco novo ← consolidados; banco existente ← incremental).
4. **Verificações pós-execução** (todas devem passar antes de subir a API nova):
   ```sql
   SELECT is_nullable FROM information_schema.columns
    WHERE table_name='user' AND column_name='email';            -- esperado: YES
   SELECT conname FROM pg_constraint
    WHERE conname IN ('check_auth_method','check_account_identity');
                                                                    -- esperado: só check_account_identity
   SELECT count(*) FROM "user";                                     -- total de linhas INALTERADO vs. pré-migration
   SELECT pg_get_constraintdef(oid) FROM pg_constraint
    WHERE conname='check_account_identity';                       -- confere o predicado com §7.1
   ```
   Divergência em qualquer item ⇒ **não** subir a imagem nova; volta ao passo de rollback (§7.5).
5. **Só então** subir a imagem da API com a feature (procedimento de imagem/`docker load` da Fase 13) e rodar o smoke de §10.2.

Observações operacionais:

- `ON_ERROR_STOP=1` é inegociável: sem ele, o `psql` continua após erro de SQL e o deploy seguiria com schema parcial. É o mesmo flag já usado em `scripts/migrate-db.sh`.
- O script é idempotente de propósito: se o passo 3 falhar no meio (constraint criada, índice não), corrigir a causa e **reexecutar o arquivo inteiro** — ele converge sem erro de "já existe".
- Em erro de aplicação da DDL: a API antiga continua compatível com o schema parcial/novo (§7.5); o rollback de schema só é necessário se a migration tiver sido aplicada **e** se decida abandonar a feature — e mesmo assim não apaga convidados (ver §7.5).

### 7.5 Rollback de schema

Seguro **sem apagar convidados** se feito nesta ordem: (1) rollback do código para a imagem anterior; (2) manter `email` anulável e a `CHECK` nova (o código antigo só escreve linhas com email+credencial, que satisfazem a `CHECK` nova; `DROP NOT NULL` é retrocompatível — coluna anulável aceita tudo que a `NOT NULL` aceitava); (3) só restaurar `NOT NULL`/`check_auth_method` original por **novo script incremental explícito** depois de purgar/converter convidados — decisão operacional registrada no runbook do deploy (§10), nunca automática e nunca como efeito de "recarregar o container" (scripts de init não reexecutam em volume existente, §2.8).

---

## 8. Alterações na API (Quarkus — primário; Spring — espelho, ver D7)

### 8.1 Endpoints (contrato completo)

Envelope de sucesso atual: `{success:true, message, data}`; erro: `{success:false, code, message}`. `401` sem token em rota protegida tem **corpo vazio** (paridade Spring, `SecurityFilters`) — clientes devem tratar `401` vazio em `/user/link/*` como "sessão expirada → refresh → retry ou tela de login".

| Método e rota | Auth | Body | Sucesso | Erros principais |
|---|---|---|---|---|
| `POST /user/auth/guest` | Nenhuma (`permitAll` por prefixo `/user/auth/`) | — (vazio) | `201` `AuthUserResponse{id,token,refreshToken}` | `429 RATE_LIMIT_EXCEEDED` |
| `POST /user/link/email` | Bearer de convidado (`@Authenticated`) | `{email, password}` (`@Email`, `@Size(8,16)` — mesma política de `CreateUserRequest`) | `200` `{accountType:"EMAIL_PASSWORD", email}` | `400 INVALID_REQUEST` (validação) · `401` vazio (sem/expirado) · `403 USER_BANNED_FROM_GAME` · `409 ACCOUNT_NOT_GUEST` · `409 EMAIL_ALREADY_IN_USE` · `429` |
| `POST /user/link/google` | Bearer de convidado (`@Authenticated`) | `{token}` (idToken Google, `@NotBlank`) | `200` `{accountType:"GOOGLE", email}` | `400 INVALID_REQUEST` · `401` vazio/`401 INVALID_TOKEN` (idToken inválido ou email não verificado) · `403 USER_BANNED_FROM_GAME` · `409 ACCOUNT_NOT_GUEST` · `409 GOOGLE_ALREADY_IN_USE` · `409 EMAIL_ALREADY_IN_USE` · `429` |
| `POST /user/auth/refresh` *(existente)* | refreshToken no body | `{refreshToken}` | `200` novo par | `401 INVALID_TOKEN`/`SESSION_*` — vale para convidado sem mudança |
| `GET /user/me` *(existente, estendido)* | Bearer | — | `200` perfil + `user.accountType` | — |

**Escolha de namespace `POST /user/link/*`** (em vez de `/user/auth/link/*`): `/user/auth/**` é `permitAll` em `JwtHttpSecurityPolicy` e no `application.properties`; colocar links ali dependeria só do `@Authenticated` do método (precedente existe — `logout` — mas é uma armadilha de manutenção: qualquer método novo sem a anotação nasce público). Sob `/user/link/*`, a política default já exige Bearer e só `POST /user` (exato) é `permit` (`create-user` permission). O custo é adicionar as rotas ao rate limit (§8.6). Nome simétrico ao já existente `PATCH /user/nickname` (`ChangeNicknameResource`).

### 8.2 Novos arquivos (Quarkus)

Em `api-quarkus/src/main/java/com/letraaletra/api/features/user/infrastructure/`:

| Arquivo | Papel |
|---|---|
| `controller/UserLinkResource.java` | `@Path("/user/link")`, métodos `linkEmail`/`linkGoogle` com `@Authenticated @Blocking`, principal via `JwtPrincipalIdentityAccessor.current(context)`. Segue o padrão de `ChangeNicknameResource` (resource dedicado por operação de conta) |
| `presentation/dto/request/LinkEmailAccountRequest.java` | `record(email @NotBlank @Email, password @NotBlank @Size(min=8,max=16))` |
| `presentation/dto/request/LinkGoogleAccountRequest.java` | `record(token @NotBlank)` (espelha `GoogleAuthRequest`) |
| `presentation/dto/response/LinkAccountResponse.java` | `record(accountType, email)` |
| `presentation/mapper/LinkEmailAccountMapper.java` | `toInput(UUID userId, LinkEmailAccountRequest)` (normalização de email conforme D3) |
| `presentation/mapper/LinkGoogleAccountMapper.java` | `toInput(UUID userId, LinkGoogleAccountRequest)` |

### 8.3 Arquivos existentes alterados (Quarkus)

| Arquivo | Alteração |
|---|---|
| `controller/AuthUserResource.java` | Novo método `@POST @Path("/guest") guest()` → `CreateGuestUserUseCase` → `AuthUserMapper.toResponse` com `201`. Sem `@Authenticated` (criação anônima), como `auth`/`googleAuth` |
| `config/UserConfig.java` | `@Produces` para os 3 casos de uso (§6.4), embrulhados em `TransactionalUseCase` (links com `commitOn` de negação para persistir auditoria) |
| `persistence/postgres/entity/UserJpaEntity.java` | `email`: remover `nullable=false` |
| `persistence/postgres/adapter/JpaUserRepository.java` | `findByIdForUpdate` (EM `PESSIMISTIC_WRITE`, espelho de `JpaUserSessionRepository`); `linkEmailPassword`/`linkGoogle` via JPQL `UPDATE UserJpaEntity … WHERE id=:id AND email IS NULL AND passwordHash IS NULL AND googleId IS NULL` retornando `executeUpdate()==1`; traduzir `23505` residual (email/google) para exceções de domínio de user. **Atenção:** se a procedure `sp_user_save` estiver presente no ambiente, ela continua sendo o caminho de `save` genérico — os métodos de link **não** passam por ela (UPDATE direto transacional) |
| `cache/CachedUserRepository.java` | Implementar os métodos novos delegando + evicção after-commit de perfil/principal (mesmo bloco de `save`) |
| `cache/UserProfileSnapshot.java` | Novo campo `accountType` (derivado em `fromOutput`, aplicado em `toOutput` — reconstruir via `User.restore` preservando email nulo para guest, para que o predicado continue válido em hit de cache) |
| `presentation/dto/response/user/UserResponse.java` | Novo campo `accountType` (`String`) |
| `presentation/mapper/UserResponseMapper.java` | Preencher `accountType` a partir de `user.getAccountType().name()` |
| `service/GoogleAuthTokenService.java` | Preencher `emailVerified` em `GoogleAuthData` (§6.5) |
| `shared/infrastructure/filter/RateLimitFilter.java` | `isProtected`: incluir `POST /user/link/email` e `POST /user/link/google` (ou prefixo `/user/link/`) |
| `shared/infrastructure/filter/SecurityFilters.java` | Adicionar `"link"` e `"guest"` a `LITERAL_SEGMENTS` (evitar que o template `/user/:userId/…` capture esses literais como UUID e responda `400` indevido — mesmo motivo de `"nickname"`/`"me"` já estarem lá) |
| `resources/application.properties` | **Sem mudança necessária**: `/user/auth/guest` cai no `permitall.paths=/user/auth/*`; `/user/link/*` cai na política default autenticada. (Conferir em teste de contrato que `POST /user/link/email` sem token retorna `401`, e com token de convidado `200/409` conforme o caso.) |

Módulo Spring (`api/`): espelhar `UserJpaEntity`, `JpaUserRepository`, `CachedUserRepository` (se aplicável à config de cache do Spring), `UserConfig` (beans equivalentes), controllers/DTOs/mappers, `GoogleAuthTokenService`, `RateLimitFilter`, `SecurityFilters` — **somente se** a decisão D7 for manter paridade total durante a estabilização. O mínimo para não quebrar o rollback é: `lal-core` (compartilhado) + schema compatível (§7.5). Registrar a decisão antes da Fase 3.

### 8.4 Tradução de erros de constraint

Em `api-quarkus/.../infrastructure/persistence/ProcedureExceptionTranslator.java` (e espelho Spring, se houver):

- `23505` com mensagem contendo `google` → `GoogleAlreadyInUseException` (de **user**).
- `23505` com `email` → hoje mapeia para a exceção de **admin**; para os fluxos de link, o adaptador `JpaUserRepository` deve traduzir localmente para `features.user.domain.exception.EmailAlreadyInUseException` (a pré-checagem `existsByEmail` cobre o caso comum; a tradução cobre a corrida L3). Não alterar o mapeamento global para não mudar contrato de endpoints admin existentes.
- Ideal: renomear/manter constraints com nomes estáveis (`uq_user_email`, `uq_user_google_id`) no `02_tables.sql` **somente para bancos novos**; em bancos existentes os nomes padrão (`user_email_key`, `user_google_id_key`) já contêm as substrings usadas.

### 8.5 `GET /user/me` — expor o tipo de conta

- `UserResponse` ganha `accountType: "GUEST" | "EMAIL_PASSWORD" | "GOOGLE"` (aditivo — clientes antigos ignoram; clientes novos usam para decidir mostrar "Atrelar conta" e o aviso de perda de dados).
- Não expor `googleId`, `passwordHash`, `tokenVersion` (como hoje).
- O mesmo `UserResponseMapper` é usado em listagem admin (`GET /user`) → convidados aparecem com `email:null, accountType:"GUEST"`; ordenação por email aceita nulos no Postgres/JPQL sem erro (verificar no teste de contrato da listagem).

### 8.6 Auditoria — novos tipos de evento

Em `lal-core/.../features/audit/domain/AuditEventType.java`: `GUEST_ACCOUNT_CREATED`, `ACCOUNT_LINKED`, `ACCOUNT_LINK_DENIED`. (A coluna `audit_event.event_type` é `VARCHAR(30)` sem `CHECK` — sem DDL.) Uso via `BusinessAuditRecorder` com `category=ACCOUNT`, `resourceType=USER`, `resourceId=userId`, `sourceType=HTTP`, ator `USER`. `PersistedAuditRecorder` já enriquece com MDC; nenhum arquivo novo de infraestrutura de auditoria é necessário.

---

## 9. Cliente do jogo — Godot Engine, APK Android (contrato — repositório externo)

> Cliente real: **APK Android Godot Engine** (§2.7). Toda esta seção é escrita contra primitives do Godot (GDScript/C#, `HTTPRequest`, `user://`) e do Android (Keystore, Credential Manager). Repositório do cliente é separado; este repo define apenas o contrato HTTP (§8) que ele consome.

### 9.1 Telas e estados (Godot)

1. **Tela de autenticação** (scene inicial): botão secundário **"Entrar como convidado"** (abaixo de email/Google), sem formulário. Toque ⇒ `HTTPRequest` para `POST /user/auth/guest` ⇒ persiste sessão (§9.2) ⇒ entra na home. Estados: loading no botão e **botão desabilitado durante a requisição** — cada toque sem guarda criaria uma conta nova; no Godot, guardar um sinal/fl​ag `guest_request_in_flight` (ou a `HTTPRequest` ainda processando) e ignorar toques repetidos até a resposta chegar.
2. **Bootstrap de sessão na abertura**: antes de decidir a cena inicial, se houver refresh token persistido, chamar `POST /user/auth/refresh` uma única vez (§9.3). Sucesso ⇒ home já autenticada; `401` (`INVALID_TOKEN`/`SESSION_*`) ⇒ apagar o refresh token do storage seguro e voltar à tela de autenticação (para convidado, isso significa conta perdida — mostrar o aviso de que era convidado sempre que aplicável, gravado em cache local não-sensível; para permanente, oferecer login normal).
3. **Configurações → "Atrelar conta"**: visível **somente** se `GET /user/me.accountType == "GUEST"`. Inclui aviso permanente e não dispensável até vincular: *"Conta convidada — se você desinstalar o jogo ou apagar os dados, perderá todo o progresso. Vincule um email ou o Google para proteger sua conta."*
4. **Tela de vinculação por email**: campos email+senha (mesmas regras do cadastro: senha 8–16), confirmação de senha local, loading, erros mapeados (§9.4). Botão alternativo **"Continuar com Google"** na mesma tela.
5. **Vinculação Google no Android**: obter o ID token pelo fluxo nativo Android — **Credential Manager** (Google ID) ou o Sign-In SDK do Google — via plugin Android do projeto Godot, e chamar `POST /user/link/google {token}` com o Bearer do convidado. O email/`sub` aceitos são os do payload verificado no servidor (§4.3); a UI do Godot nunca monta identidade a partir de texto digitado.
6. **Pós-vinculação**: sucesso ⇒ refazer `GET /user/me`, esconder "Atrelar conta" e o aviso, mostrar estado permanente. Sem logout, sem troca de sessão.

### 9.2 Armazenamento das credenciais no Android (Godot)

Regra: **access token** só em memória (variável GDScript/C#, 15 min); **refresh token** é a credencial de longa duração (90 dias) e exige persistência **criptografada com chave do Android Keystore**. Consequências diretas do Godot:

- `user://` (`user://save.cfg`, `ConfigFile`, arquivos em `user://`) e `ProjectSettings`/preferências comuns **NÃO servem** para o refresh token: no APK são arquivos comuns do app (texto claro ou ofuscação trivial), legíveis por backup forense/root e extraíveis do dispositivo. A sessão do convidado deve ser tratada como perdida se só existir ali.
- Mecanismo exigido: storage Android com chave **Keystore-backed** (chave AES gerada no Keystore, não exportável; dado cifrado em `EncryptedSharedPreferences`/Jetpack Security ou equivalente), acessado a partir do Godot por **plugin Android** (Java/Kotlin compilado para o APK):

  | Abordagem no projeto Godot | Avaliação |
  |---|---|
  | **Plugin Android próprio** (recomendada) | `AndroidPlugin` que expõe `save_refresh_token/get_refresh_token/clear` ao GDScript via singleton; internamente usa Keystore + `EncryptedSharedPreferences`. Controle total, sem dependência externa nova além do próprio plugin já empacotado no APK |
  | Plugin comunitário de secure storage/keystore para Godot | Aceitável se auditado (mesma exigência: chave não-exportável no Keystore, `allowBackup` tratado abaixo) e mantido no repo do cliente; avaliar antes de adotar |
  | Cifrar com chave hardcoded no projeto Godot | **Proibido**: chave dentro do APK/repo é pública para qualquer apktool — equivale a texto claro |

- **Backup do Android**: o APK deve declarar `android:allowBackup="false"` (ou regra de exclusão do storage de tokens no `backup_rules`), para o refresh token **não** vazar em backup (`adb backup`/Auto Backup do Google) para outro dispositivo — vazamento tornaria a regra R6 letra morta e permitiria "clonar" sessão de convidado.
- Dados não-sensíveis (pode ir para `ConfigFile` comum em `user://`): cache local de `accountType` (para mostrar o aviso de convidado na tela de auth quando aplicável — **sempre revalidado** via `GET /user/me` após refresh), `userId` e username exibido. Nada disso autentica ninguém.

> **Gate D9 (Fase 5, §12):** confirmar no repositório Godot real qual plugin Android de Keystore está disponível/adotado e homologar `save → matar app → reabrir → refresh` em device. Não é dúvida de plataforma (Android/Godot já decididos) — é a única pendência implementacional do cliente, e ela é **bloqueante** para liberar o botão de convidado: sem storage seguro, o primeiro passo perde a sessão silenciosamente.

### 9.3 Renovação, concorrência e expiração no cliente Godot

- **Single-flight**: um único refresh em andamento por vez (flag + fila de callbacks na camada de rede do Godot — ex.: `AuthClient` com `refresh_in_flight` e lista de requisições aguardando); chamadas HTTP paralelas (`HTTPRequest` é por-nó no Godot: cada chamada usa seu próprio nó/sinal, e o lock é da camada `AuthClient`, não do nó) aguardam o mesmo resultado. O servidor tolera retry dentro da janela de recuperação de 5 min (`REFRESH_RECOVERY_WINDOW`), mas o cliente não deve depender disso como fluxo normal.
- **Persistir imediatamente** o novo refresh token retornado (§9.2, no mesmo handler da resposta, antes de qualquer outra cena) — o refresh antigo é rotacionado no servidor; perdê-lo = sessão perdida (com janela de recuperação de 5 min apenas como rede de segurança, R-8).
- Access token expirado (`401` vazio em rota protegida) ⇒ refresh ⇒ retry único da chamada original.
- Refresh expirado (90 dias sem abrir) ou revogado ⇒ apagar do storage seguro ⇒ tela de autenticação. Para convidado, não oferecer "recuperar conta" (R6) — oferecer cadastro/login permanente novo.
- WebSocket: conectar com o access token corrente (`/ws/game?token=`). Refresh posterior não derruba a conexão existente (token stateless até expirar; `tokenVersion` não muda em refresh nem em vinculação).

### 9.4 Mapeamento de erros (cliente Godot)

| `code`/status | Ação no cliente |
|---|---|
| `409 ACCOUNT_NOT_GUEST` | Atualizar estado via `GET /user/me`; mostrar "Esta conta já está vinculada" (ex.: vinculação concluída em outro device/sessão) |
| `409 EMAIL_ALREADY_IN_USE` | "Este email já está em uso. Faça login com ele ou use outro email." |
| `409 GOOGLE_ALREADY_IN_USE` | "Esta conta Google já está vinculada a outro jogador." |
| `401 INVALID_TOKEN` (link Google) | "Não foi possível validar o Google. Tente novamente." |
| `400 INVALID_REQUEST` | Erro de validação de formulário (email/senha) |
| `403 USER_BANNED_FROM_GAME` | Tela de conta suspensa (comportamento atual para banidos) |
| `401` vazio | Sessão expirada ⇒ fluxo de refresh/relogin (9.3) |
| `429 RATE_LIMIT_EXCEEDED` | Respeitar `Retry-After` |

---

## 10. Migração, compatibilidade e rollout

### 10.1 Compatibilidade (verificado por desenho)

- **Contas existentes**: a migration (§7.4) não altera dados; linhas atuais satisfazem a nova `CHECK` (email+senha ou email+google). `User.restore` e todos os mappers tratam os campos como hoje.
- **Login tradicional/Google**: contratos intactos; `GoogleAuthData` ganha campo (interno), sem mudança de HTTP.
- **Sessões existentes**: nenhuma sessão é tocada; `tokenVersion` de ninguém muda; refresh continua rotacionando igual.
- **Admin/painel**: listagem de usuários passa a poder mostrar `email=null` + `accountType=GUEST` (campo aditivo); filtros por email exato simplesmente não casam convidados.
- **Rollback**: imagem anterior sobe no schema novo (§7.5) — desde que nenhum código antigo seja chamado para escrever convidado (ele nunca escreve: convidados só nascem pelo endpoint novo, que sai do ar no rollback; convidados já criados ficam inacessíveis para escrita pelo código antigo apenas se ele tentar `save`-los via `sp_user_save` com email nulo — que é **permitido** pela `CHECK` nova e pelo `DROP NOT NULL`; ou seja, até o progresso deles continua gravável por stats/wallet, apenas não há como "entrar" neles sem o refresh token do cliente).

### 10.2 Sequência de deploy

1. Auditoria §7.4 em staging (cópia do dump de prod) — confirmar zeros.
2. Aplicar `2026_guest_users.sql` em staging **com o procedimento de §7.4.1** (backup → auditoria → `psql -v ON_ERROR_STOP=1` via `docker compose exec postgres` → verificações pós-execução; em banco **novo**, o schema vem dos consolidados `01…05` atualizados e o incremental não é aplicado); subir build Quarkus com a feature; rodar suíte (`mvnw clean package` no módulo afetado + contrato de guest) e smoke manual: criar convidado → jogar/movimentar carteira → vincular email → login com email cai no mesmo `userId`; repetir com Google em ambiente com `CLIENT_ID` válido.
3. Em produção, **nesta ordem, sem atalhos** (nenhum passo é automático — não há Flyway/Liquibase nem init que rode em volume existente, §2.8):
   1. Subir/si confirmar saudável apenas o serviço `postgres` (`docker compose -f docker-compose.prod.yml --env-file .env up -d postgres`).
   2. **Backup** com verificação de integridade (§7.4.1 passo 1) — sem backup válido, abortar.
   3. **Auditoria pré** (§7.4 bloco 0) — qualquer contagem ≠ 0 aborta (tratar dados legados antes).
   4. **Migration explícita**: `docker compose -f docker-compose.prod.yml --env-file .env exec -T postgres psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1 < docker/postgres/migrations/2026_guest_users.sql` — erro de SQL interrompe o deploy; corrigida a causa, reexecutar (idempotente).
   5. **Verificações pós-execução** (§7.4.1 passo 4): `email` anulável, só `check_account_identity` presente, contagem total de linhas inalterada, definição da constraint confere.
   6. Subir a **nova imagem da API** (mesmo procedimento `docker save`/SCP/`.env` de `FASE-13-CUTOVER.md`) e o restante da stack.
   7. Smoke: health, `401` sem token em `/user/link/email`, criação de convidado descartável, vinculação email dessa conta de teste, login com o email no mesmo `userId`.
4. Janela de observação: volume de `GUEST_ACCOUNT_CREATED`/`ACCOUNT_LINKED`/`ACCOUNT_LINK_DENIED` na auditoria; alerta se `ACCOUNT_LINK_DENIED` disparar (possível abuso ou cliente chamando link fora de hora).
5. Cliente Godot: liberar o botão "Entrar como convidado" (remote config/feature flag do cliente, se houver) após a API estável **e** com o gate D9 homologado (§9.2).

**Rollback** (qualquer etapa): erro em login/refresh de contas existentes ⇒ voltar a imagem anterior da API (§7.5) — o schema novo é compatível com o código antigo, então rollback de código **não** exige rollback de schema; só desfazer a DDL (script incremental explícito) se a feature for abandonada de vez, e nunca apagando convidados criados. Falha **no meio** da migration: API antiga segue funcionando sobre o schema parcial/novo; corrigir a causa e reexecutar o incremental idempotente (§7.4.1).

---

## 11. Plano de testes

Padrão atual a seguir: unitários de domínio/aplicação em `lal-core/src/test` (JUnit 5 + Mockito, um `*UseCaseTest` por caso de uso, fakes de repositório manuais como em `UserCacheHooksTest.FakeUserRepository`); contrato HTTP + Postgres real em `api-quarkus/src/test` (`@QuarkusTest`, Dev Services, modelo `UserContractTest`); concorrência com `CountDownLatch` (modelo `UserSessionLockConcurrencyTest`); E2E Node em `tools/` pelo runner existente.

### 11.1 Domínio (`lal-core`, novos/estendidos)

- `UserTest` (estender): `isGuest/getAccountType` para os três tipos; `linkEmailPassword`/`linkGoogle` em convidado movem o tipo; ambos lançam `AccountNotGuestException` em conta permanente (email **e** Google, cruzados); argumentos nulos → erro de validação.
- `UserFactoryTest` (estender): `createGuest` produz email/senha/google nulos, stats/wallet zerados, `tokenVersion` não-nulo.

### 11.2 Aplicação (`lal-core`, novos)

- `CreateGuestUserUseCaseTest`: username vem de `NicknameService`; persiste convidado; emite sessão + token; retorno é `SignInOutput` com o `userId` criado.
- `LinkEmailAccountUseCaseTest`: convidado → sucesso (mesmo `userId`, hash aplicado via `PasswordService`, auditoria `ACCOUNT_LINKED`); já permanente → `AccountNotGuestException` + auditoria de negação (e **nenhuma** escrita); email ocupado → `EmailAlreadyInUseException`; banido → `UserBannedFromGameException`; `link…` retornando `false` (corrida) → `AccountNotGuestException`; usuário inexistente → `UserNotFoundException`.
- `LinkGoogleAccountUseCaseTest`: idem para Google — token verificado via `GoogleTokenService` (mock); `googleId` de outro usuário → `GoogleAlreadyInUseException`; email do Google ocupado → `EmailAlreadyInUseException`; `emailVerified=false` → `InvalidTokenException`; permanente → negação auditada.
- Atualizar fakes existentes afetados por `GoogleAuthData.emailVerified` e pelos métodos novos de `UserRepository` (`UserCacheHooksTest`, `CachedUserPrincipalResolverTest`, testes de `GoogleAuthUseCase`).

### 11.3 Infraestrutura/contrato (Quarkus, Postgres real)

Novo `GuestUserContractTest` em `api-quarkus/src/test/java/.../features/user/` (mesmo estilo de `UserContractTest`), cobrindo:

1. `POST /user/auth/guest` → `201`, corpo `{id,token,refreshToken}`; `GET /user/me` com o token → `200`, `accountType="GUEST"`, `email=null`.
2. Refresh do convidado rotaciona e mantém `id`; reuso do refresh antigo após janela → `401` (comportamento já coberto para permanentes — revalidar para guest).
3. `POST /user/link/email` como convidado → `200 {accountType:"EMAIL_PASSWORD"}`; em seguida `POST /user/auth` com email+senha retorna **o mesmo `id`**; carteira/stats/inventário semeados antes da vinculação persistem iguais; socket/refresh continuam válidos sem novo login.
4. `POST /user/link/email` como conta permanente (email) → `409 ACCOUNT_NOT_GUEST`; como conta Google → `409 ACCOUNT_NOT_GUEST`; repetir qualquer link após vincular → `409`. Body com campo `userId` forjado apontando para outro convidado → é ignorado (a vinculação ocorre na conta do principal; a outra conta permanece convidada).
5. Email já cadastrado → `409 EMAIL_ALREADY_IN_USE`; senha curta/validação → `400 INVALID_REQUEST`; sem token → `401` (corpo vazio); token expirado/revogado (após logout) → `401`.
6. `POST /user/link/google`: com idToken válido de teste (mock do `GoogleTokenService`/verifier no perfil de teste — definir stub, pois não há Google real no CI) → `200 GOOGLE` e login Google subsequente cai no mesmo `id`; `googleId` já usado por outro usuário → `409 GOOGLE_ALREADY_IN_USE`; idToken inválido → `401`.
7. Concorrência: duas requisições simultâneas de link (email e Google, e duas de email) para o mesmo convidado → exatamente uma `200`, a outra `409`; estado final consistente (um único método permanente). Modelo: `UserSessionLockConcurrencyTest` (transações/latch) + versão HTTP com `ExecutorService`.
8. Constraint: `INSERT` direto de linha violando `check_account_identity` (ex.: email preenchido sem credencial) → erro de constraint; múltiplos convidados com `email=NULL` coexistem (unique com nulos).
9. Cache: com cache ligado no teste aplicável, após vincular, `GET /user/me` não serve `accountType=GUEST` stale (evicção do decorator — modelo `UserCacheHooksTest`/`CachedGetMyProfileUseCaseTest`).
10. Rate limit: rajada em `/user/link/email` → `429` (modelo `RateLimitContractTest`); criação de guest também limitada.
11. Regressão: suíte atual (`UserContractTest` etc.) verde sem alteração de contratos de login/Google/refresh/logout/reset.

### 11.4 E2E (`tools/`, Node)

- Novo cenário no runner existente: criar convidado → abrir WS e jogar partida mínima → fechar/reabrir sessão só com refresh → vincular email → login email → mesmo progresso; cenário Google fica manual/stub (sem credencial Google real no CI).

### 11.5 Cliente Godot/Android (repositório externo)

- **Storage seguro (gate D9):** matar/reabrir o APK mantém a sessão do convidado — refresh rotation salva no storage Keystore-backed do plugin Android (§9.2); inspecionar que **nenhum** refresh token existe em claro em `user://` (`ConfigFile`/arquivos do app) nem na Keystore de backup.
- Apagar dados do app ⇒ volta à tela de auth e a conta convidada antiga **não** é recuperável (comportamento esperado, R6); `android:allowBackup`/regras de backup não restauram o token em outro device.
- Duplo toque em "Entrar como convidado" cria **uma única** conta (guarda de requisição em andamento, §9.1-1).
- Expiração do access token no meio de uma partida ⇒ refresh single-flight transparente, sem derrubar WS nem duplicar chamadas; refresh expirado (90 dias) ⇒ tela de auth.
- Vinculação não desloga nem fecha o WS; UI some com "Atrelar conta" após sucesso; diálogos de erro conforme §9.4; fluxo Google via Credential Manager/SDK entrega ID token e vincula na mesma conta (§9.1-5).
- Testar em **device/emulador Android real** (o comportamento de Keystore e de `allowBackup` não se valida no editor Godot desktop).

---

## 12. Riscos técnicos e decisões arquiteturais

### Decisões (fechadas neste plano, com alternativa registrada)

| ID | Decisão | Alternativa rejeitada / motivo |
|---|---|---|
| D1 | Tipo de conta **derivado** dos campos de identidade (`AccountType.of(email,passwordHash,googleId)`), sem coluna nova | Coluna `account_type` sincronizada: redundante, exigiria tocar `sp_user_save`, dois fallbacks EM, mappers procedure/tuple e snapshot com risco de divergência. Filtro/relatório via índice parcial (§7.1) |
| D2 | Links em `POST /user/link/email` e `POST /user/link/google` (namespace autenticado), guest em `POST /user/auth/guest` | `/user/auth/link/*`: colide com `permitAll` por prefixo — dependeria apenas de `@Authenticated` por método (armadilha) |
| D3 | Normalizar email (trim+lowercase) nos mappers de entrada (create/auth/link) — **condicionado** à auditoria de duplicados §7.4; se houver duplicado case-insensitive, a normalização entra só nos links novos e o create/auth ficam para PR separado | Manter exato como hoje: preserva duplicados possíveis (`A@x` vs `a@x`) e permite vincular email que "parece" ocupado sem estar. Registrar a escolha final com o resultado da auditoria |
| D4 | v1 **sem** verificação de posse do email (paridade com `POST /user` atual) | Verificação por código antes de ativar: usaria o maquinário de `PasswordResetCode`, mas adiciona estado "email pendente" e quebra a UX de continuar autenticado. Vira fase seguinte se o produto exigir (Risco R-2) |
| D5 | Política de senha da vinculação = atual (`@Size(min=8,max=16)`) | Elevar o máximo agora criaria duas políticas (cadastro vs link) para o mesmo campo |
| D6 | Vinculação via UPDATE condicional JPQL transacional (não via `save`/procedure) | Store procedure dedicada no padrão atual: roda em conexão separada (`JpaUserRepository.saveUser`), fora da tx do caso de uso — incompatible com lock/auditoria atômicos (§2.4) |
| D7 | Implementar em `lal-core` + `api-quarkus`; espelhar no Spring **somente** se a estabilização da Fase 13 ainda exigir paridade funcional completa | Reimplementar nos dois runtimes de saída duplica custo; o rollback continua viável pelo schema compatível (§7.5/§10.1). Decisão a confirmar com o responsável pelo release antes da Fase 3 |
| D8 | Sem limpeza automática de convidados órfãos na v1; apenas índice parcial para consulta operacional futura | Job de expurgo agora: risco de apagar conta de jogador que só não abre o jogo há muito tempo (refresh de 90 dias já expira a sessão, mas a conta existir é inócuo) |
| D9 | Cliente **Godot Engine (APK Android)**: refresh token **somente** em storage Android com chave não-exportável do **Android Keystore**, acessado por plugin Android do projeto Godot (próprio ou comunitário auditado — §9.2); `android:allowBackup` desabilitado/excluído para tokens. Gate único restante: homologar o plugin no repo Godot real | `user://`/`ConfigFile`/preferências comuns para refresh token: arquivo comum do APK, legível por backup/root; cifrar com chave hardcoded no projeto: chave pública dentro do APK. (As alternativas web/iOS/desktop da versão anterior saíram de cena: o cliente é só este APK) |
| D10 | Abuso de criação de guest: rate limit existente + auditoria na v1 | CAPTCHA/attestation: custo/integração desproporcionais sem evidência de abuso |
| D11 | Migrations continuam **SQL puro do projeto**: consolidados `docker/postgres/01…05` para bancos novos + incrementais em `docker/postgres/migrations/` aplicados manualmente via `docker compose exec postgres psql -v ON_ERROR_STOP=1` no deploy (§7.4) | Flyway/Liquibase (ou qualquer ferramenta/serviço externo de migration): dependência e container novos para gerenciar o que dois arquivos SQL e um comando `psql` já resolvem no modelo operacional atual; uma tabela de histórico de migrations não agrega sobre auditoria pré/pós + backup do runbook |

### Riscos

| ID | Risco | Mitigação no plano |
|---|---|---|
| R-1 | Criação anônima em massa (bots) inflando `user` e usernames; rate limit por IP é falho atrás de NAT/proxy e por instância | Rate limit + auditoria/contagem desde o dia 1; índice parcial para TV de operação; D10 se escalar |
| R-2 | Vincular email de terceiros: dono do email usa "esqueci minha senha" e toma a conta (reset rotaciona `tokenVersion` e derruba a sessão — `ResetPasswordUseCase`). Mesmo risco já existe no cadastro atual (que também não verifica) | Aceito na v1 (D4) com registro explícito; fase seguinte: verificação por código **antes** de concluir o link |
| R-3 | Roubo do refresh token do convidado = posse total (vincular e trancar o dono para fora) | Inerente ao modelo bearer atual de todas as contas; secure storage no cliente (§9.2); sem rotação de `tokenVersion` na vinculação para não criar falso senso de proteção |
| R-4 | Divergência Quarkus×Spring durante a estabilização se D7 optar por não espelhar | `lal-core` é a fonte única de regra; schema compatível; contrato HTTP novo só existe no runtime novo até a paridade ser decidida |
| R-5 | Linhas legadas com `password_hash` **e** `google_id` (permitidas hoje pelo banco) bloqueiam a nova `CHECK` | Auditoria pré-migração (§7.4) como gate; nenhuma factory produz esse estado — se existir, é incidente de dados a tratar antes |
| R-6 | Cache de perfil servindo `GUEST` stale pós-link se a escrita furar o decorator | Métodos de link obrigatoriamente via `CachedUserRepository` com evicção after-commit + teste (§11.3-9) |
| R-7 | Dexadência de email no cadastro/login atual (case-sensitive) interagindo com a normalização (D3) | Auditoria + mappers nos três fluxos juntos (§6.4) |
| R-8 | Refresh token rotacionado perdido por crash entre resposta e persistência no cliente | Janela de recuperação de 5 min já existente no servidor (`previousTokenHash`) + persistência imediata/single-flight no cliente (§9.3) |

---

## 13. Plano de implementação por fases

> Ordem de dependência: domínio → aplicação → persistência Quarkus → HTTP → testes → cliente. Cada fase termina com build verde no(s) módulo(s) tocado(s) (`./mvnw clean package` na raiz ao final de cada fase que toque `lal-core`, conforme `AGENTS.md`) e testes novos da fase passando. Nenhuma fase altera os contratos HTTP existentes.

### Fase 0 — Decisões e auditorias (sem código)
- Confirmar D3 (resultado da auditoria de emails duplicados case-insensitive em staging/prod), D7 (paridade Spring); política de senha (D5) com o produto. Cliente já decidido: **Godot Engine (APK Android)** — D9 reduzida a homologar o plugin Android de Keystore no repo Godot real (§9.2), sem dúvida de plataforma/engine pendente.
- Confirmar D11 (sem Flyway/Liquibase): procedimento de §7.4.1 (backup → auditoria → `psql -v ON_ERROR_STOP=1` via `docker compose exec postgres` → verificações pós) ensaiado **em staging sobre cópia do dump de prod**, incluindo a reexecução idempotente após falha simulada; registrar no runbook que volume existente **não** reexecuta `01…05` (§2.8).
- Rodar auditoria §7.4 em staging; confirmar zero linhas bloqueantes para a nova `CHECK`.
- Spike de 1 dia: validar em Dev Services que (a) `UPDATE` JPQL condicional dentro de `TransactionalUseCase` respeita a tx e o lock; (b) múltiplos `email=NULL` sob o `UNIQUE` atual; (c) o `23505` de email/google chega traduzível ao adaptador.

### Fase 1 — Banco + domínio (lal-core + scripts)
- `docker/postgres/02_tables.sql` (email anulável, `check_account_identity`), `05_indexes.sql` (parcial) — bancos novos; **e** novo `docker/postgres/migrations/2026_guest_users.sql` (incremental idempotente, §7.4) — bancos existentes. Ressincronizar `api-quarkus/src/test/resources/db/`. **Nenhum** Flyway/Liquibase, nenhum serviço de migration no Compose, nenhuma dependência nova (D11).
- `User` (`isGuest`, `getAccountType`, `link*`), `AccountType`, `UserFactory.createGuest`, `UserMessages` + exceções `AccountNotGuestException`/`GoogleAlreadyInUseException`.
- Testes §11.1 + ensaio da migration incremental sobre volume populado (staging): aplicar, reverter imagem, reaplicar (idempotência) sem perda. Gate: `lal-core` verde + Dev Services sobe com schema novo.

### Fase 2 — Aplicação (lal-core)
- Portas: `FindUser.findByIdForUpdate`, nova `LinkUserIdentity` (composta em `UserRepository`).
- `GoogleAuthData.emailVerified` + preenchimento no serviço (Quarkus, na Fase 3, junto do adaptador — o record muda já aqui).
- `CreateGuestUserUseCase`, `LinkEmailAccountUseCase`, `LinkGoogleAccountUseCase` + inputs/outputs (§6.4).
- Testes §11.2 (inclui consertar fakes existentes).

### Fase 3 — Infraestrutura Quarkus
- `JpaUserRepository` (`findByIdForUpdate`, UPDATEs condicionais, tradução `23505`), `UserJpaEntity` (email anulável), `CachedUserRepository` (delegate + evicção), `UserProfileSnapshot.accountType`.
- HTTP: `AuthUserResource.guest`, novo `UserLinkResource`, DTOs/mappers de link, `UserResponse.accountType` + `UserResponseMapper`.
- Segurança transversal: `RateLimitFilter` (`/user/link/*`), `SecurityFilters.LITERAL_SEGMENTS` (`"link"`,`"guest"`), `UserConfig` (3 beans com `commitOn` nos links), `AuditEventType` (3 valores), `GoogleAuthTokenService.emailVerified`.
- Espelho Spring conforme D7.
- Testes §11.3. Gate: `mvnw clean package` verde na raiz; smoke local com Docker (`docker compose` dev) criando convidado e vinculando.

### Fase 4 — E2E e hardening
- Cenário em `tools/` (§11.4); verificação manual de WS com convidado; revisão de logs de auditoria (`ACCOUNT_*`) e do comportamento sob `Cache` ligado (`CACHE_ENABLED=true`).

### Fase 5 — Cliente Godot/Android (repositório externo; gate D9)
- Plugin Android de Keystore homologado (save/get/clear de refresh token, `allowBackup` tratado — §9.2); botão "Entrar como convidado" com guarda anti-duplo-toque, bootstrap de sessão com refresh single-flight, tela "Atrelar conta" com aviso de perda, formulário email+senha, botão Google via Credential Manager/SDK (§9.1-5), mapeamento de erros §9.4.
- Critério de pronto: testes §11.5 verdes em device/emulador Android real; fluxo completo guest→vincular→relogin sem perda de `userId`/progresso, com nenhum refresh token em claro em `user://`.

### Fase 6 — Rollout
- Sequência §10.2 detalhada: subir só `postgres` → backup verificado → auditoria pré → migration explícita `docker compose exec … psql -v ON_ERROR_STOP=1` (banco novo: consolidados, sem incremental) → verificações pós → imagem nova → smoke → observação. **Sem** Flyway/Liquibase nem etapa automática de migration (§7.4/D11).
- Critério de rollback: erro em login/refresh de contas existentes (qualquer regressão nos contratos antigos) ⇒ imagem anterior sobre o schema novo, sem desfazer DDL (§10.1/§7.5); falha no meio da migration ⇒ corrigir causa e reexecutar o incremental idempotente.

---

## 14. Critérios de aceitação

**Convidado**
- [ ] `POST /user/auth/guest` cria conta sem email/senha/Google, retorna `201 {id,token,refreshToken}` e a conta joga normalmente (HTTP+WS) com progresso persistido no servidor.
- [ ] Reabrir o jogo recupera a sessão via refresh token (com rotação persistida); refresh expirado/revogado volta à tela de auth sem erro `500`.
- [ ] Nenhum endpoint permite retomar convidado por `userId` (perda de dados locais = conta inacessível, sem mensagem de recuperação).

**Vinculação**
- [ ] Convidado vincula email+senha: mesmo `userId`, carteira/stats/inventário/conquistas intactos, continua autenticado, e login email+senha subsequente cai na mesma conta. Idem Google (login Google subsequente cai na mesma conta).
- [ ] Conta permanente (email ou Google) recebe `409 ACCOUNT_NOT_GUEST` em **ambos** os links, com auditoria `ACCOUNT_LINK_DENIED`; corpo forjado com outro `userId` não altera a conta do principal nem a de terceiro.
- [ ] Email já usado → `409 EMAIL_ALREADY_IN_USE`; Google já vinculado a outro → `409 GOOGLE_ALREADY_IN_USE`; idToken inválido/não verificado → `401`; sem token → `401`; banido → `403`.
- [ ] Duas vinculações simultâneas (qualquer combinação de métodos) ⇒ exatamente um sucesso; estado final com um único método permanente íntegro.
- [ ] `GET /user/me` reflete `accountType` correto antes/depois (inclusive via cache), e o cliente esconde "Atrelar conta" após vincular.

**Compatibilidade e qualidade**
- [ ] Suíte existente (`./mvnw clean package`) verde sem quebra de contrato em cadastro/login/Google/refresh/logout/reset; nenhuma conta/sessão existente alterada pela migration.
- [ ] Migration incremental aplicada em banco populado (staging cópia de prod) **somente** pelo procedimento de §7.4.1 — backup verificado antes, `ON_ERROR_STOP=1`, auditoria pré zerada, verificações pós conferidas, contagem de linhas inalterada — **sem** Flyway/Liquibase, sem serviço/container de migration e sem dependência nova (D11); volume existente **não** depende de reexecução de `01…05`; banco novo nasce correto só pelos consolidados atualizados.
- [ ] Rollback de código demonstrado sobre o schema novo (imagem anterior funcional; DDL mantida, sem apagar convidados) e reexecução idempotente da migration após falha simulada.
- [ ] Todos os casos de §11 executados (domínio, aplicação, contrato, concorrência, constraint, cache, rate limit, cliente Godot/Android §11.5) e o E2E de guest verde no runner de `tools/`.

---

### Apêndice A — Inventário de arquivos (resumo executivo)

**Criar:** `AccountType.java`, `exception/AccountNotGuestException.java`, `exception/GoogleAlreadyInUseException.java`, `repository/LinkUserIdentity.java`, `usecase/CreateGuestUserUseCase.java`, `usecase/LinkEmailAccountUseCase.java`, `usecase/LinkGoogleAccountUseCase.java` (+ inputs/outputs correspondentes) em `lal-core`; `UserLinkResource.java`, DTOs e mappers de link em `api-quarkus`; `docker/postgres/migrations/2026_guest_users.sql`; `GuestUserContractTest` + testes de use case novos; cenário E2E em `tools/`.

**Modificar:** `User.java`, `UserFactory.java`, `UserMessages.java`, `FindUser.java`, `UserRepository.java`, `GoogleAuthData.java` (lal-core); `AuthUserResource.java`, `UserConfig.java`, `UserJpaEntity.java`, `JpaUserRepository.java`, `CachedUserRepository.java`, `UserProfileSnapshot.java`, `UserResponse.java`, `UserResponseMapper.java`, `GoogleAuthTokenService.java`, `RateLimitFilter.java`, `SecurityFilters.java`, `ProcedureExceptionTranslator.java` (api-quarkus); `02_tables.sql`, `05_indexes.sql` (+ cópias de teste); `AuditEventType.java`; espelhos no módulo Spring conforme D7.

**Não criar/alterar por causa desta feature:** nenhuma dependência de migration (Flyway/Liquibase) no `pom.xml`, nenhum serviço/container de migration no Compose, nenhuma tabela de histórico — a migration é o SQL incremental de `docker/postgres/migrations/2026_guest_users.sql` aplicado manualmente via `docker compose exec postgres psql -v ON_ERROR_STOP=1` (§7.4/D11). No repositório Godot do cliente (externo): plugin Android de Keystore para o refresh token (§9.2/D9).
