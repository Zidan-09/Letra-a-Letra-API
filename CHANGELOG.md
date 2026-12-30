# Changelog

Todas as mudanças relevantes deste projeto serão documentadas neste arquivo.

O formato segue as convenções do [Keep a Changelog](https://keepachangelog.com/). O projeto ainda
**não possui releases tagueadas** no Git; por isso, abaixo existe apenas a seção `[Unreleased]`,
que consolida as mudanças da branch de release atual (`release/1.0`) em relação à `main`
(`origin/main..HEAD`). Quando a primeira versão for tagueada, esta seção deverá ser renomeada com
a versão e a data reais.

## [Unreleased]

### Added — Migração Spring Boot → Quarkus (Fases 0–13)
- Runtime de produção substituído pelo **Quarkus 3.20.3 LTS** em binário
  **Native musl-static** (+ `webpconv` externo p/ conversão de imagens, já que
  ImageIO/webp-imageio não roda em Native): startup ~0,13–0,20 s (vs ~8 s do
  Spring), ~68 MiB idle (vs ~360 MiB), imagem 434 MB. Contratos HTTP/WS,
  payloads de erro e schema do banco **inalterados** (diff semântico zero na
  Fase 9; E2E 14/14 no binário).
- Núcleo extraído para o módulo `lal-core` (domínio + aplicação,
  Feature First/DDD/Clean Architecture preservados); persistência própria
  sobre Agroal/Hibernate sem Panache; segurança JWT portada para filtros
  Vert.x; WebSockets via `quarkus-websockets-next`; logging JBoss LogManager
  com handlers de arquivo/sifting equivalentes.
- Scripts de produção versionados (`scripts/start.sh|bat [TAG]`, default
  `2.0.0`), smoke pós-cutover (`scripts/smoke.sh|bat`) e runbook de cutover/
  rollback (`docs/FASE-13-CUTOVER.md`). Rollback testado em staging: a imagem
  Spring da tag `v_1.3` sobe no mesmo banco sem migração de schema.

### Added
- Cobertura de testes unitários para as funcionalidades de tickets e de auditoria.
- Testes arquiteturais automatizados garantindo que o núcleo `shared` não dependa de nenhuma feature.
- Testes do handler global de exceções, fixando os payloads de erro HTTP.

### Fixed
- URL do CDN dos itens: o nome cadastrado agora é convertido em slug (minúsculas e espaços
  substituídos por `-`) ao montar o caminho do asset (`BANNER/letra-a-letra-banner.webp`),
  sem alterar o campo `name` do item.
- `GET /offer` (e `GET /level`) com 500 `function sp_*_find_page(integer, integer)
  is not unique`: removidos os overloads obsoletos de 2 args em
  `docker/postgres/03_functions.sql` (conflitavam com as versões de 4 args com
  defaults); callers passam sort explicitamente (`created_at`/`level` default,
  `expires_at` incluído na whitelist da offer) — sort do painel passa a valer
  no banco em vez de ser ignorado.
- `GET /offer` (e leitura de níveis) com 500 quando uma recompensa `ITEM` ficava órfã
  (`reward_reference` nulo via `ON DELETE SET NULL` após `DELETE /admin/items/{id}`):
  `OfferProcedureMapper`/`LevelProcedureMapper` e os loaders JPA passam a ignorar a
  recompensa órfã em vez de lançar `ItemNotFoundException`/`RuntimeException`;
  a linha órfã é limpa no próximo save (`sp_*_save`/`legacySave` fazem delete+reinsert).
- Corrigidos os percentuais de raridade dos poderes no modo Cataclysm.
- Corrigida a seleção do arquivo `.env` incorreta no script de start.

### Refactored
- Separação de `items` e `inventory` (ver `docs/refactor.md`): o catálogo de definições
  (`ItemDefinition`, vocabulário `ItemKind`/`ItemCategory`/`ItemContext`, `ItemEffect`,
  storage de assets R2, conversor WebP, `POST /admin/items`, `PUT /admin/items/{itemId}`)
  passa a viver em `features/items/`; a posse e utilização (`Inventory`, `UserItem`,
  policies, grant/revoke/consume/equip/consultas) permanece em `features/inventory/`,
  consumindo o catálogo via `ItemDefinitionLookup` (direção única `inventory → items`).
  Contrato HTTP inalterado; sem mudança de schema (tabelas `item_definition`/`user_item`).
- CRUD completo do catálogo em `features/items/`: `GET /admin/items/{itemId}` (item
  específico), `GET /admin/items` (paginado com filtros `kind`/`category`/`available`,
  resposta `PageResponse`), `DELETE /admin/items/{itemId}` (remove definição e asset
  R2; `user_item` removidos em cascata pela FK) — permissões `ITEMS:VIEW`/`DELETE`,
  sem novos padrões (mesmos UseCase/ports/adapters/paginação `Pageables`).
- Concluída a reorganização arquitetural do núcleo `shared`: componentes específicos de features
  (bootstrap de admin, verificação de permissões, exceções e DTOs de reward) foram movidos para suas
  features proprietárias, ports invertidos para as camadas de aplicação corretas e o filtro de
  autenticação JWT passou a delegar resolução de principal às features via SPI — eliminando todas as
  dependências de `shared` para `features.*`.
- Atualização mecânica de imports nos testes após a movimentação das permissões e dos actors.
- Remoção de imports não utilizados.
- Inventário genérico de itens (`features/inventory/`, em paralelo ao legado): catálogo
  `ItemDefinition` (`kind`/`category`/`applicability`), posse `UserItem` com quantidade, agregado
  `Inventory` com policies, UseCases (`grant`/`consume`/`equip`/`revoke`/consultas), API
  (`GET /user/items`, `POST …/consume`, `POST …/equip`, catálogo em `/admin/items`), `Reward`
  genérico (`ItemGrantReward`, `RewardType.ITEM`) e eventos de auditoria `ITEM_*` — com
  compatibilidade total das rotas/respostas legadas, dual-write JPA + procedures (`09`, `10` e
  `11_*` validados em Postgres 16) e remoção do fallback silencioso `AVATAR`. Remoção integral
  do legado pendente de `User` migrado + janela estável (ver `docs/plan.md`).
- **Remoção integral do inventário legado (Etapa 8b, ver `docs/step18.md`):** removidas as
  tabelas `user_inventory`/`cosmetic` (script `docker/postgres/12_drop_legacy_inventory.sql`,
  com migração `COSMETIC → ITEM` em `offer_reward`/`level_reward`), as procedures
  `sp_grant_cosmetic`/`sp_revoke_cosmetic`, o ramo `COSMETIC` de `sp_buy_offer` e a coluna
  `inventory` de `sp_user_save`/`sp_user_find_*`; removida a feature `features/cosmetic/`
  (catálogo passa a ser gerido em `/admin/items`), o pacote `user/domain/inventory/`, os
  UseCases/controllers/DTOs legados (`ChangeCosmetic`, `RevokeUserCosmetic`, `GetMy/GetUserInventory`,
  rotas `/user/inventory`, `/user/cosmetic/*`), `CosmeticReward`/`RewardType.COSMETIC` e os
  aliases `cosmeticId`/`type`/`unlockedAt` (payloads passam a usar `itemId`/`category`/`quantity`/`context`,
  eventos `ITEM_*`). **Breaking changes:** rotas `/cosmetic/*`, `/user/inventory`,
  `/user/{id}/inventory`, `PATCH /user/cosmetic/*` removidas; `rewardType=COSMETIC` não é mais
  aceito (usar `ITEM`); `ParticipantResponse`/`PlayerResponse` expõem `EquippedCosmetic`
  (`itemId`, `name`, `category`, `equipped`, `assetPath`).

### Infrastructure
- `.gitignore` atualizado para ignorar logs de teste da API e o diretório `docs/`.
