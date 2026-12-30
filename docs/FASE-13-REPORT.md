# Fase 13 — Deploy controlado, rollback e estabilização

## 1. Escopo e divisão de trabalho

A Fase 13 (plano §12) foi dividida por decisão do usuário:

- **Parte A — preparação local** (executada pelo agente): Dockerfile final de
  produção, scripts de lifecycle versionados, smoke reutilizável, staging
  local completo (E2E + rollback testado), carga longa adiada, docs.
- **Parte B — produção** (executada no servidor próprio do usuário em
  2026-12-30): backup do Neon (endpoint direto) → migração para **Postgres
  local via Docker Compose** → `docker load` da imagem Quarkus → cutover →
  smoke. Runbook: `docs/FASE-13-CUTOVER.md`.

## 2. Decisão de variante

Recomendação da Fase 12 (§9.1): mista × JVM Alpine decidida nesta fase.
**Usuário escolheu a Native mista** (startup 0,127 s, 68 MiB idle, imagem
434 MB) aceitando o rebuild via builder GraalVM custom e o fork por conversão
de imagem. O Dockerfile JVM da Fase 11 permanece em `docker/phase11/` como
referência/fallback documentado.

## 3. Banco de dados: Neon → Postgres local (decisão do usuário no cutover)

Correção importante sobre a premissa original da Parte B ("mesmo banco"):
o Neon era o banco da era anterior ao servidor próprio e suas consultas
eram lentas. Decisão registrada: **produção passa a usar Postgres 16 local
no servidor, via `docker-compose.prod.yml`** (volume `postgres_data`, sem
porta no host — acesso só pela rede interna `postgres:5432`). Os dados do
Neon foram migrados integralmente a partir do dump pré-cutover
(`backup-pre-cutover-2026-12-30-1318.dump`, endpoint direto sem `-pooler`,
122.026 B): **25 tabelas, 2 usuários, 3 admins** restaurados via
`scripts/migrate-db.sh`. O `.env` de produção passou a apontar
`DB_URL=jdbc:postgresql://postgres:5432/lal_db`, com o original preservado
em `.env.neon.bak`.

## 4. Entregues na Parte A

| Item | Artefato |
|---|---|
| Dockerfile final (3 estágios: builder musl → binário nativo → runtime Alpine mínimo, não-root, HEALTHCHECK) | `Dockerfile` (raiz), flags **idênticas** às validadas em `docker/phase12/run-native.sh` |
| Contexto de build enxuto (sem `.git`, `target`, `.env`, logs) | `.dockerignore` |
| Cutover com tag versionada (default `2.0.0`), volume `logs:` idêntico ao Spring | `scripts/start.sh`, `scripts/start.bat` |
| Compose de produção (Postgres local + API, imagem importada) | `docker-compose.prod.yml` |
| Restauração do dump do Neon no Postgres local | `scripts/migrate-db.sh` |
| Smoke pós-cutover (health UP + login com `SMOKE_USER/PASS`) | `scripts/smoke.sh`, `scripts/smoke.bat` |
| Runbook Parte B (backup → migração → cutover → smoke → rollback → estabilização) | `docs/FASE-13-CUTOVER.md` |
| `.env` de produção | `DB_URL` reescrito p/ o Postgres local no cutover (Neon aposentado; backup em `.env.neon.bak`) |

## 5. Staging local (resultados)

- Build da imagem final `letra-a-letra-api:2.0.0` a partir do `Dockerfile`
  novo (builder musl completo dentro do build — sem reutilizar
  `lal-musl-builder:phase12`): binário + `webpconv` produzidos nos estágios.
- Container em rede privada com Postgres do dump da Fase 9 (`lal_stage`),
  envs completas de teste, porta só em loopback.
- **E2E completo 14/14** (exceto `turn`) contra a imagem de produção;
  `/actuator/health` byte-idêntico; startup ~0,13–0,20 s.
- **Rollback testado em staging**: container Spring (imagem da tag `v_1.3`,
  buildada do `Dockerfile` antigo) sobe no **mesmo** banco `lal_stage` sem
  erro de schema e responde health/login — prova de que o rollback é troca
  de container, sem migração de dados.
- Conversão WebP em runtime exercitada no fluxo de criação de item com asset
  (E2E `audit`/`user` verdes) via `/usr/local/bin/cwebp` (`webpconv 1.0`).

## 6. Incidente de schema no primeiro cutover (corrigido)

A imagem `2.0.0` falhou no boot em produção:
`Schema-validation: missing column [adminId] in table [admin_permission]`.
`AdminPermissionId` não declarava `@Column` nos campos do `@Embeddable`; o
Hibernate do Quarkus usa o nome literal do campo (`adminId`, quoted) em vez
do snake_case físico (`admin_id`) — o Spring resolvia via naming strategy
física. A suíte passava porque roda com `database.generation=none`.
Correção (commit `96c12a78`, imagem `2.0.1`):
`@Column(name="admin_id"/"permission_key"/"action")` + teste de regressão
`AdminPermissionSchemaTest`. As outras 4 chaves compostas já tinham
`@Column` explícito.

Adicional: o build no servidor travou (buildx/Maven a 0% de CPU por ~47 min
em host de 2 CPUs); cancelado e substituído por `docker save` local + SCP +
`docker load` com SHA-256 conferido. Caminho recomendado para releases.

## 7. Estado atual em produção (2026-12-30)

- `letra-a-letra-api:2.0.1` saudável (health `UP`), startup ~0,20 s.
- `lal-postgres` (Postgres 16) saudável no volume `letra-a-letra_postgres_data`.
- Smoke: endpoint protegido sem token → `401`; login inválido →
  `404 USER_NOT_FOUND` (prova a leitura do banco local restaurado);
  `cwebp -version` OK; logs `game/` sendo escritos após `chown` do
  diretório `logs/` ao `appuser`.
- Rollback retido: `letra-a-letra-api:v_1.3-spring` (897 MB) no servidor.
- Containers preexistentes (`adminlal`, `cloudflared`) intactos.
- **Painel admin**: o nginx `adminlal` resolve `letra-a-letra-api:8080` na
  rede externa `proxy`; o compose liga o serviço `app` nessa rede
  (`external: true`). Sem ela, o painel toma 502 — corrigido e verificado
  ponta a ponta (`/api/actuator/health` via nginx = `UP`).
- **Matchmaking "infinitamente na fila" (commit `c0930a1d`)**: no Quarkus o
  fechamento da sessão substituída é síncrono (`closeAndAwait` dentro do
  `save` da sessão nova), então o `@OnClose` atrasado executava o
  `DisconnectUseCase`, que removia o jogador da fila mesmo já reconectado —
  e o cliente (que se achava na fila) nunca era pareado. Correção em 3
  camadas: `QueueRepository` ganhou `findOnQueue`/`updateSession`
  (preserva tipo e posição FIFO), `DisconnectUseCase` só remove quando a
  sessão que fechou é a da fila, `ReconnectUseCase` atualiza a sessão de
  quem está apenas na fila, e o `ParticipantDisconnectListener` do Quarkus
  ignora `@OnClose` de sessão substituída. No Spring o `close()` era
  assíncrono e a corrida não ocorria; o fix no core beneficia as duas
  builds. Reator verde (697 + 434 + 150) e imagem `2.0.2` reconstruída.

## 8. Carga longa (adiada da Fase 10, decisão do usuário)

Sustentada ≥30 min e WS 500/1000 conexões **não** executadas nesta fase —
ficam para a janela de estabilização pós-cutover, conforme decisão
registrada na Fase 10 ("primeiro a primeira opção..."). Nenhum bloqueio
técnico: harness e metodologia em `docs/benchmark/FASE-10-REPORT.md`.

## 9. Critérios de conclusão

- [x] Dockerfile final + scripts versionados + smoke (Parte A)
- [x] Staging local: E2E 14/14 + rollback testado no mesmo banco
- [x] Backup pré-cutover (dump do Neon, endpoint direto)
- [x] Migração Neon → Postgres local no servidor próprio (Compose, volume `postgres_data`)
- [x] Cutover no servidor (imagem `2.0.1` via `docker load`, SHA-256 conferido)
- [x] Smoke pós-cutover parcial em produção (health/login inválido/`cwebp`)
- [ ] Smoke manual com usuário real (partida WS, compra, e-mail de recovery, upload WebP)
- [ ] Estabilização ≥1 semana com imagem Spring `v_1.3-spring` retida
- [ ] Remoção da variante Spring do repo + readme/CHANGELOG finais (pós-estabilização)

## 10. Reexecução do build final

```bash
docker build -t letra-a-letra-api:2.0.2 .
docker save -o api-2.0.2.tar letra-a-letra-api:2.0.2   # build no servidor travou: importar
scp api-2.0.2.tar samuel@192.168.0.9:/opt/projects/
ssh samuel@192.168.0.9 "docker load -i /opt/projects/api-2.0.2.tar"
docker compose -f docker-compose.prod.yml --env-file .env up -d
SMOKE_USER=... SMOKE_PASS=... scripts/smoke.sh
```
