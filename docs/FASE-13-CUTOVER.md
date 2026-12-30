# Fase 13 — Cutover em produção (runbook)

> **Status**: Parte A (preparação local) concluída e commitada. Parte B
> **executada em 2026-12-30** no servidor próprio do usuário: API Quarkus
> Native mista `2.0.1` no ar com **Postgres local via Docker Compose**
> (sem Neon). Ver §"Execução registrada" abaixo e o relatório da fase.

## Decisão registrada

- **Variante de produção**: Quarkus **Native mista** (binário musl-static +
  `webpconv` externo) — decisão do usuário nesta fase; números no relatório
  da Fase 12 (§9) e adendo §9.1.
- **Dockerfile final**: `Dockerfile` (raiz) — 3 estágios (builder musl →
  binário nativo → runtime Alpine 3.19 mínimo, usuário não-root,
  `HEALTHCHECK /actuator/health`, porta 8080).
- **Tags**: `2.0.0` (release `v_2.0`, commit `19ac40da`) e **`2.0.1`**
  (correção de schema `AdminPermissionId`, commit `96c12a78`) — a imagem em
  produção é a `2.0.1`.
- **Banco de dados**: Postgres 16 **local no servidor** via
  `docker-compose.prod.yml` (volume `postgres_data`, sem porta no host, rede
  interna `postgres:5432`). O Neon foi aposentado neste cutover: era o banco
  da era anterior ao servidor próprio e suas consultas eram lentas. Os dados
  foram migrados a partir do dump pré-cutover (ver sequência abaixo).

## Pré-condições (locais, já feitas)

- [x] Reator verde (696+434+148) e E2E 14/14 no binário misto (exceto `turn`,
      instável por delay de WebSocket, conforme decisão registrada).
- [x] `Dockerfile` final + `.dockerignore`; imagem construída localmente e
      smoke executado (`scripts/smoke.sh`).
- [x] `scripts/start.sh|bat [TAG]` com tag versionada; volume `logs:` bind
      (mesmos paths `/app/logs` do Spring); `--env-file .env`.

## Sequência no servidor (Parte B) — como foi executada

> O **build no servidor foi inviável**: o buildx travou (Maven a 0% de CPU por
> ~47 min num host de 2 CPUs). A imagem foi construída localmente, exportada
> com `docker save`, transferida por SCP e verificada por SHA-256 no servidor
> (`docker load`). É o caminho recomendado para as próximas releases.

1. **Backup do banco Neon** (obrigatório, risco R13):
   - O endpoint `-pooler` (PgBouncer, transaction mode) **rejeita** os `SET`
     de sessão do `pg_dump` (`FATAL: invalid server parameter`). Usar o
     **endpoint direto** (remover `-pooler` do host) + `PGSSLMODE=require`.
   - A senha do Neon está **embutida na `DB_URL`** (`?password=...`), não em
     `DB_PASSWORD`.
   - Artefato: `backup-pre-cutover-2026-12-30-1318.dump` (122.026 B, formato
     CUSTOM, 195 entradas TOC).
2. **Imagem de rollback**: tag da imagem Spring então em produção como
   `letra-a-letra-api:v_1.3-spring` (897 MB).
3. **Postgres local** via compose de produção:
   ```bash
   docker compose -f docker-compose.prod.yml --env-file .env up -d postgres
   scripts/migrate-db.sh   # restaura o dump mais recente no banco local
   ```
   Resultado: 25 tabelas, 2 usuários, 3 admins.
4. **`.env` de produção**: `DB_URL` reescrito para
   `jdbc:postgresql://postgres:5432/lal_db` (CRLF sanitizado; original
   preservado em `.env.neon.bak`).
5. **Cutover**:
   ```bash
   docker compose -f docker-compose.prod.yml --env-file .env up -d
   ```
6. **Smoke pós-cutover**: health `UP`, endpoint protegido sem token → `401`,
   login inválido → `404 USER_NOT_FOUND` (prova a leitura do banco local),
   `cwebp -version` OK.
7. **Estabilização ≥ 1 semana**: manter a imagem Spring
   `letra-a-letra-api:v_1.3-spring` no servidor para rollback.

## Incidente resolvido no cutover (schema)

A primeira tentativa com a imagem `2.0.0` falhou no boot:
`Schema-validation: missing column [adminId] in table [admin_permission]`.
Causa: `AdminPermissionId.adminId` não tinha `@Column` e o Hibernate do
Quarkus usava o nome literal do campo (`adminId`) em vez do snake_case físico
do schema (`admin_id`) — o Spring resolvia via naming strategy física. Os
testes não pegavam porque a suíte roda com `database.generation=none`.
Correção commitada em `96c12a78` (`@Column(name="admin_id"/"permission_key"/"action")`
+ teste `AdminPermissionSchemaTest`); imagem `2.0.1` reconstruída e reimportada.
As outras 4 chaves compostas (`FriendId`, `UserItemId`, `MatchPlayerId`,
`MatchSpectatorId`) já tinham `@Column` explícito.

## Rollback (schema nunca mudou → troca de container, sem migração)

```bash
docker compose -f docker-compose.prod.yml --env-file .env stop app
docker compose -f docker-compose.prod.yml --env-file .env rm -f app
docker run -d --name letra-a-letra-api --restart unless-stopped \
  --env-file .env -v "$PWD/logs:/app/logs" -p 8080:8080 letra-a-letra-api:v_1.3-spring
```

> O Spring lê o **mesmo banco local** (o `DB_URL` do `.env` já aponta para
> `postgres:5432` e o compose mantém a rede `letra-a-letra_default`; o
> container avulso precisa estar na mesma rede). Validado em staging local na
> Parte A: a imagem Spring sobe no mesmo banco com `ddl-auto=validate`.
>
> **Rede do painel (obrigatória)**: o nginx (`adminlal`) resolve a API pelo
> nome `letra-a-letra-api:8080` na rede **externa `proxy`** (onde `adminlal`
> e `cloudflared` já vivem). O compose de produção declara essa rede como
> `external: true` e conecta o serviço `app` nela — sem isso o painel toma
> **502 Bad Gateway** (foi o que aconteceu na primeira subida). O container
> de rollback avulso também precisa dela: adicione
> `--network proxy` (e, para alcançar o Postgres, conecte também à rede do
> compose: `docker network connect letra-a-letra_default letra-a-letra-api`).

## Notas operacionais

- O binário foi compilado no profile `prod`: **não** defina
  `QUARKUS_PROFILE` no `.env` de produção (os valores `%prod` baked-in já
  cobrem datasource/mailer/limites; só os segredos vêm do `.env`).
- Logs continuam em `logs/admin` e `logs/game` (bind-mount), paths idênticos
  aos do Spring — painel admin e Cloudflare Tunnel não mudam (porta 8080).
  **Permissão**: o diretório `logs/` montado precisa pertencer ao `appuser`
  (uid 100) para o app criar `admin/` e `game/` — senão
  `AccessDeniedException: /app/logs/game` nos handlers de auditoria. Correção
  aplicada: `docker exec -u root letra-a-letra-api chown 100:101 /app/logs`.
- Conversão de imagem em produção usa o `webpconv` em `/usr/local/bin/cwebp`
  (path default `app.items.webp.cwebp-path`); confira
  `docker exec letra-a-letra-api /usr/local/bin/cwebp -version` após o cutover.
- Resíduo conhecido: S3/R2 (Cloudflare) com credenciais reais só é
  confirmável **neste** cutover (upload de item no smoke manual).
- Smoke manual pendente pós-go-live: 1 partida WS, 1 compra, 1 e-mail de
  recovery, 1 upload de item (WebP) usando um usuário real.
