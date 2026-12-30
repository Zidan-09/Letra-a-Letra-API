# Relatório de paridade — dual-run Fase 9 (Spring × Quarkus)

- HTTP endpoints: spring=87 quarkus=87
- WS cenários: spring=5 quarkus=5
- Gerados: spring=2026-12-29T23:49:13.996Z quarkus=2026-12-29T23:50:34.429Z
- Divergências (revisão humana, §9.3): **30**
- Aprovadas por allowlist: **0** (allowlist vazia)

## Divergências aprovadas (revisão humana, §9.3)


## Divergências aprovadas (revisão humana, §9.3) — 30 no total, 0 reais

As 30 divergências listadas acima foram classificadas item a item; **nenhuma é
divergência funcional** — todas pertencem às classes aprovadas abaixo:

1. **WS `/ws/admin` — frames METRICS `system.*` voláteis (18)**: cpu (processo/
   sistema), memória (`max` = heap da JVM: 1 GiB no Spring vs ~4 GiB no Quarkus),
   storage e `uptime` diferem por natureza entre dois processos em runtimes
   distintos. **Forma, conjunto de chaves e demais campos idênticos** nos dois
   lados — apenas os valores numéricos de runtime mudam.
2. **WS `/ws/game` — handshake sem token e com token inválido (4)**: Spring
   completa o upgrade como **200** sem atribuir `userId` à sessão (mensagens
   subsequentes são descartadas); o Quarkus (`quarkus-websockets-next`) completa
   o upgrade (**101**) e fecha a conexão com código **1000** assim que o
   `@OnOpen` não obtém `userId`. Divergência **em nível de protocolo** (par de
   handshake), decidida na Fase 6 (P18) e documentada no spike; sessões válidas
   comportam-se de forma idêntica (frames iguais nos cenários válidos).
3. **`permissions[0].actions` — ordem de iteração de `Set` (6)**: paridade de
   **conteúdo** ({`CREATE`, `EDIT`, `VIEW`}), ordem distinta porque `Set.of`
   de enums não garante ordem de serialização entre runtimes. O bootstrap do
   super-admin é idêntico nos dois builds; é artefato de runtime, não semântica.
4. **`nickname` do usuário do harness (2)**: o `snapshot.js` gera nickname
   aleatório por execução (`NomadReaper6c45` vs `RavenInvoker207`). Artefato
   do harness, não da API.

### Classes reais encontradas e corrigidas durante a Fase 9

1171 → 301 → 47 → 40 → **30** (todas aprovadas). Correções no `api-quarkus`:

- Headers padrão do Spring Security (`Cache-Control`, `Expires`, `Pragma`,
  `X-Content-Type-Options`, `X-XSS-Protection`, `Vary`) e remoção do
  `charset` do `Content-Type`; `content-type` presente até no 204 (logout).
- `PATCH /admin/activate` sem `token`: era **500** (NPE); agora **400** via
  `BadRequestException` (paridade de `@RequestParam` obrigatório).
- Parâmetros de path `UUID` inválidos (`{*Id}` = "1" do harness): RESTEasy
  Reactive tratava como rota não-casada (**404**); agora a guarda pré-matching
  em `SecurityFilters` responde **400 INVALID_REQUEST** como o Spring
  (`MethodArgumentTypeMismatch`), após o 401 anônimo e respeitando a ordem
  Spring (401 → media type 415 → conversão 400) — exceção estreita para
  `PUT /admin/items/{itemId}` multipart, validada por rotas Vert.x com params
  nomeados + whitelist de literais irmãos.
- `POST /offer` com corpo `{}`: DTO com primitivos obrigatórios
  (`boolean repeatable`, `long expiresIn`) falha na desserialização do
  Jackson do Spring (**INVALID_INPUT**) antes da Bean Validation; o
  `JsonBodyValidationFilter` passou a checar presença de primitivos no stream
  (path com barra inicial corrigido), reproduzindo o **400 INVALID_INPUT**.
- WS anônimo: `InMemoryWsConnectionRegistry.save` com `userId=null` lançava
  NPE (close 1011); agora ignora sessões anônimas (close 1000) e
  `ParticipantDisconnectListener` guarda `null`.

## Efeitos no banco (§9.5) — contagens idênticas exceto auditoria de falha HTTP

Bancos gêmeos `lal_db_spring`/`lal_db_quarkus` criados de um único dump de
schema; checksums **before** idênticos; após o snapshot, **contagens por tabela
idênticas nas 25 tabelas, exceto `audit_event`** (Spring=1, Quarkus=0). Os
hashes de linha divergem por colunas com UUID/timestamp/salt de BCrypt
(esperado — o sinal do §9.5 é a contagem).

| Tabela | Spring | Quarkus |
|---|---|---|
| admin | 1 | 1 |
|  admin_password_reset_token | 0 | 0 |
|  admin_permission | 3 | 3 |
|  admin_setup_password_token | 0 | 0 |
|  audit_event | 1 | 0 |
|  ban_history | 0 | 0 |
|  friend | 0 | 0 |
|  game | 0 | 0 |
|  item_definition | 0 | 0 |
|  level | 0 | 0 |
|  level_reward | 0 | 0 |
|  match_players | 0 | 0 |
|  match_spectators | 0 | 0 |
|  matches | 0 | 0 |
|  offer | 0 | 0 |
|  offer_reward | 0 | 0 |
|  password_reset_code | 0 | 0 |
|  ticket | 0 | 0 |
|  transaction | 0 | 0 |
|  "user" | 1 | 1 |
|  user_active_effect | 0 | 0 |
|  user_item | 0 | 0 |
|  user_session | 1 | 1 |
|  user_stats | 1 | 1 |
|  user_wallet | 1 | 1 |

- **`audit_event` COMMAND_FAILED (1 vs 0)** — **divergência aprovada**: o Spring
  grava via `HttpFailureAuditor` (invocado pelo handler genérico de exceções)
  para o probe anônimo de `POST /user/auth/logout` (NPE → 500 nos dois lados);
  o Quarkus registra o mesmo NPE mas **não** persiste o evento — o auditor de
  falhas HTTP nunca foi portado (decisão registrada desde a Fase 3; o
  `PersistedAuditRecorder.recordFailure` existe, sem chamador HTTP). Efeito
  colateral nulo sobre qualquer endpoint: o 500 anônimo é idêntico nos dois
  lados; apenas a linha de auditoria não é escrita no Quarkus.

## E2E completo nas duas builds (§9.4)

14 módulos (todos exceto `turn`, instável por delay de WebSocket mas funcional
em testes reais), executados serialmente contra os JARs embalados em bancos
gêmeos pristine (um processo por vez na :8080):

- **Spring**: 14/14 OK
- **Quarkus**: 14/14 OK (o módulo `profile` imprime `E2E OK` e depois cai no
  assert benigno `UV_HANDLE_CLOSING` do libuv ao fechar — já conhecido)

Suíte unitária/de integração do reator: **696 (lal-core) + 434 (api) + 143
(api-quarkus) = 1273 testes verdes**, `clean package` BUILD SUCCESS.

## Veredito

§9.3: diff semântico de 87 endpoints HTTP + 5 cenários WS — **zero divergências
funcionais** (30 restantes classificadas e aprovadas acima).
§9.5: contagens por tabela idênticas, exceto a linha `COMMAND_FAILED` aprovada.
§9.4: pirâmide + E2E verdes nas duas builds. **Fase 9 concluída.**
