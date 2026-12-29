# Fase 4 — Matriz de validação de persistência (§6.3) e decisão por repositório

**Data:** 2026-12-29 · **Branch:** `feature/quarkus-migration` · **Commit:** ver `git log`

## Decisão de estratégia (supersedeia a "Etapa 1" do plano)

Por decisão do usuário registrada na sessão da Fase 4: **swap total Spring → Quarkus (opção B)** —
sem `quarkus-spring-data-jpa`. Todos os repositórios foram substituídos por implementações
próprias sobre `EntityManager` (Hibernate ORM) + JDBC (Agroal) em `api-quarkus`, mantendo os
contratos de domínio intactos e **sem Panache**. Piloto = feature `user` + slice `audit`;
replicado para todas as features.

Consequência prática: as 39 linhas `@Query`, 5 `@Modifying` e 2 `@Lock` do Spring Data foram
traduzidas manualmente (JPQL nativa do EM / `executeUpdate` com `flush()` prévio +
`clear()` posterior, espelhando `flushAutomatically=true` + clear do Spring Data) e as
projeções de interface viraram `Tuple`/`Object[]` → records locais que alimentam os mappers
intactos.

## Ambiente de validação

- **Postgres 16 real** (container `lal-postgres-test`, `localhost:55432`, db `lal_db`) —
  Dev Services/Testcontainers inutilizáveis neste host Windows (docker-java/pipe do Docker
  Desktop; ver `docs/QUARKUS_MIGRATION_PLAN.md` dificuldades registradas nas Fases 0–3).
  O profile `%test` mantém Dev Services como default; a validação usou o override por env
  (`QUARKUS_DATASOURCE_JDBC_URL/USERNAME/PASSWORD`, `DEVSERVICES_ENABLED=false`).
- `quarkus.hibernate-orm.database.generation=none` + `schema-management.strategy=validate`
  — startup validou o schema **sem nenhuma alteração** (31 rotinas `sp_%`, FKs reais).
- Bateria completa `api-quarkus`: **48 testes verdes, 0 falhas** (ver §Evidência).

## Matriz §6.3

| Recurso | Ocorrências | Como validado | Status |
|---|---|---|---|
| Queries derivadas (`existsByX`, `findByXIn`...) | ~25 | Traduzidas para JPQL explícita no EM; cobertas pelos testes `@QuarkusTest` por repositório (admin/friend/inventory/items/levels/offers/ticket/transaction/game/shop + user) contra Postgres 16 | ✅ verde |
| `@Query` JPQL (incl. text blocks, JOINs multi-entidade) | 28 | JPQL preservada no EM, incl. FIND_DETAILS de transaction (JOIN user/offer/level/admin) e friend (CASE PENDING-first) — executadas contra Postgres real | ✅ verde |
| `@Query` nativa (ticket) | 11 | SQL nativo no EM com contagem separada (`COUNT_BASE`); projeção via `Object[]` → record (mapper intacto); timestamps do driver (`OffsetDateTime`/`Z`) normalizados | ✅ verde |
| `@Modifying` | 5 | `executeUpdate` com `flush()` prévio + `clear()` posterior (espelha defaults do Spring Data): `PasswordResetCode.invalidateAllByUserId`, `AdminPasswordResetToken.invalidateAllByAdminId`, `UserItem.deleteItemsByOwner`, `Offer.expireOffers` — testados | ✅ verde |
| `@Lock(PESSIMISTIC_WRITE)` | 2 (UserSession) | `setLockMode(PESSIMISTIC_WRITE)` no EM; `UserSessionLockConcurrencyTest` (2 transações concorrentes) verde | ✅ verde |
| Projeções de interface | 5 | `Tuple`/`Object[]` → records locais alimentando os `*JpaMapper`/`*Mapper` intactos (user FIND_DETAILS, inventory, ticket, transaction) | ✅ verde |
| Paginação (`Pageable`/`Page`/`Sort`) | 12+ controllers | `PageResult<T>` (Fase 1, math idêntica ao Spring Data) construído manualmente nos adapters; sorts com whitelist lançando `IllegalArgumentException` (delete+recreate de item no inventory expôs FK real `user_item_item_id_fkey` — resolvido no teste) | ✅ verde |
| JPQL dinâmico (`StringBuilder` + `Tuple`) | 1 (audit) | `JpaAuditEventRepository` portado com JPQL/Tuple idênticos; `AuditPersistenceQuarkusTest` verde | ✅ verde |
| Stored procedures via `JdbcTemplate` | 6 | JDBC Agroal (`sp_user_*`, `sp_admin_*`, `sp_level_*`, `sp_offer_*`, `sp_game_save`, `sp_buy_offer`) com fallback EM quando ausentes; guarda explícita: erros de domínio/constraint (Pxxxx/23505/23514/23503/22001) **não** caem no fallback (evita tx abortada dentro do `@Transactional`, paridade com `JdbcTemplate` fora da tx JPA no Spring); `CHECK price > 0` respeitado nos testes | ✅ verde |
| Transações: `REQUIRES_NEW` (audit recorder) | 1 | `PersistedAuditRecorder` via suspend/begin/commit/resume do `UserTransaction` (Narayana); `AuditPersistenceQuarkusTest` verde | ✅ verde |
| Rollback e commit-on-exception (`TransactionalUseCase`) | 98 wirings | `TransactionExecutor` (REQUIRED sobre Narayana `UserTransaction`, falhas de commit embrulhadas em `IllegalStateException`); `AfterCommitRunner` via `TransactionSynchronizationRegistry` (`STATUS_COMMITTED`); cobertura em `TransactionInfrastructureTest` | ✅ verde |
| Tradução de exceções (`ProcedureExceptionTranslator`) | 1 classe | Portado com mesmos SQLStates P0001–P0024 + 23505/23514 + fallbacks por mensagem, sobre `SQLException`/`PersistenceException` e `translateGeneric` para erros JDBC crus; `ProcedureExceptionTranslatorTest` verde | ✅ verde |
| `JpaSpecificationExecutor` | declarado, **sem uso** | Não portado (nenhum uso no código-fonte; Spring também não o exercita) | sem impacto ✅ |

## Decisão por repositório (A = manter spring-data-jpa · B = EM/JDBC próprio)

**Decisão global: (B) para todos** — nenhum `quarkus-spring-data-jpa` no `api-quarkus/pom.xml`.

| Adapter (Quarkus) | Estratégia | Evidência |
|---|---|---|
| `JpaUserRepository` | `sp_user_*` JDBC + fallback EM (Tuple FIND_DETAILS) | `JpaUserRepositoryTest` (5) |
| `JpaUserSessionRepository` | EM + `PESSIMISTIC_WRITE` | `JpaUserSessionRepositoryTest` (4) + concorrência (1) |
| `JpaBanHistoryRepository` / `JpaPasswordResetCodeRepository` | EM (bulk com flush/clear) | `UserBanAndResetRepositoryTest` (2) |
| `JpaAuditEventRepository` | JPQL/Tuple dinâmico preservado | `AuditPersistenceQuarkusTest` (2) |
| `JpaAdminRepository` | `sp_admin_*` JDBC + fallback EM + permissões | `JpaAdminRepositoriesTest` (4) |
| `JpaAdminPasswordResetTokenRepository` / `JpaAdminTokenRepository` | EM (bulk com flush/clear) | idem (4) |
| `JpaFriendRepository` | JPQLs preservadas | `JpaFriendRepositoryTest` (2) |
| `JpaInventoryRepository` | Tuple → projection record (mapper intacto) | `JpaInventoryRepositoryTest` (1) |
| `JpaItemRepository` | Filtros dinâmicos + sort whitelist | `JpaItemRepositoryTest` (2) |
| `JpaLevelRepository` | `sp_level_*` JDBC + fallback EM, sort em memória por página | `JpaLevelRepositoryTest` (2) |
| `JpaOfferRepository` | `sp_offer_*` + bulk `expireOffers` flush/clear | `JpaOfferRepositoryTest` (3) |
| `ShopPurchaseAdapter` | `sp_buy_offer` JDBC + Jackson | `ShopPurchaseAdapterTest` (2) |
| `JpaTicketRepository` | 11 queries nativas → SQL nativo EM + COUNT separado | `JpaTicketRepositoryTest` (2) |
| `JpaTransactionRepository` | JPQL FIND_DETAILS Tuple preservada | `JpaTransactionRepositoryTest` (2) |
| `JpaGameRepository` | `sp_game_save` JDBC + fallback EM, histórico agrupado | `JpaGameRepositoryTest` (1) |
| `InMemoryGameQueryService` / `InMemoryThemeRepository`+`ThemeLoader` | CDI (memory, sem JDBC) | startup sobe (loader lê `/data/themes.json` copiado p/ `api-quarkus/src/main/resources/data/`) |
| `InMemoryAdminSessionRepository` | CDI; wrapping `ConcurrentWebSocketSessionDecorator` é específico do handle Spring — handle Quarkus define o próprio mecanismo (Fase 6) | compila; uso real na Fase 6 |
| `GameActorManager`/`GameActor` + `ConcurrencyExecutorProducer` | CDI `@Alternative @Priority(1)` (Quarkus já expõe um `ExecutorService` default) | startup sem ambiguidade; params idênticos ao Spring (cores, 2×, 60s, fila 10k, CallerRuns) |

**Justificativa do (B) total:** a matriz inteira ficou verde sem a extensão de compatibilidade;
os adapters Spring já isolavam o Spring Data atrás dos contratos, então a troca foi mecânica e
localizada; manter (A) só onde "não compila" não se aplicou a nenhum repositório.

## Evidência (execução)

```
api-quarkus: Tests run: 48, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS
  ErrorContractTest 8 · JpaAdminRepositoriesTest 4 · AuditPersistenceQuarkusTest 2
  JpaFriendRepositoryTest 2 · JpaGameRepositoryTest 1 · JpaInventoryRepositoryTest 1
  JpaItemRepositoryTest 2 · JpaLevelRepositoryTest 2 · JpaOfferRepositoryTest 3
  ShopPurchaseAdapterTest 2 · JpaTicketRepositoryTest 2 · JpaTransactionRepositoryTest 2
  JpaUserRepositoryTest 5 · JpaUserSessionRepositoryTest 4 · UserBanAndResetRepositoryTest 2
  UserSessionLockConcurrencyTest 1 · TransactionInfrastructureTest 3
  ProcedureExceptionTranslatorTest 2
```

Reactor completo (`mvnw clean package`): ver saída da sessão (root + lal-core + api + api-quarkus).

## Pendências registradas (fora do escopo da Fase 4)

- E2E `user` (protótipo): endpoints Quarkus chegam nas Fases 6+ (WebSocket/`@QuarkusTest` HTTP);
  o piloto de persistência está verde, o E2E HTTP depende da Fase 6.
- `InventoryDualWriteTest` (Spring, H2): não portado — o dual-write é comportamento do módulo
  Spring; no Quarkus o inventory é EM-only (sem JDBC), coberto por `JpaInventoryRepositoryTest`.
- `JpaSpecificationExecutor` no repositório Spring de ticket: declarado sem uso — não portado.
