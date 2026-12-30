# Fase 13 — Cutover em produção (runbook)

> **Status**: Parte A (preparação local) concluída e commitada na branch
> `feature/quarkus-migration`. Este documento é a Parte B — execução **sua**,
> no servidor de produção (Alpine). Nada aqui foi executado remotamente.

## Decisão registrada

- **Variante de produção**: Quarkus **Native mista** (binário musl-static +
  `webpconv` externo) — decisão do usuário nesta fase; números e becos no
  relatório da Fase 12 (§9) e adendo §9.1.
- **Dockerfile final**: `Dockerfile` (raiz) — 3 estágios (builder musl →
  binário nativo → runtime Alpine 3.19 mínimo, usuário não-root,
  `HEALTHCHECK /actuator/health`, porta 8080).
- **Tag da versão**: `2.0.0` (release `v_2.0` via git-flow).

## Pré-condições (locais, já feitas)

- [x] Reator verde (696+434+148) e E2E 14/14 no binário misto (exceto `turn`).
- [x] `Dockerfile` final + `.dockerignore`; imagem `letra-a-letra-api:2.0.0`
      construída localmente e smoke executado (`scripts/smoke.sh`).
- [x] `scripts/start.sh|bat [TAG]` com tag versionada; volume `logs:` bind
      (mesmos paths `/app/logs` do Spring); `--env-file .env` inalterado —
      as 19 vars do `.env` já são lidas pelo `%prod` do Quarkus **sem
      tradução** (`DB_URL`, `JWT_SECRET`, `CLOUDFLARE_*`, `MAIL_*`, ...).

## Sequência no servidor (Parte B)

1. **Backup do banco** (obrigatório, risco R13):
   ```bash
   docker exec lal-postgres pg_dump -U "$DB_USER" -d "$DB_NAME" -Fc \
     > backup-pre-cutover-$(date +%F).dump
   # conferir: pg_restore --list backup-pre-cutover-*.dump | head
   ```
2. **Build da imagem nova no servidor** (demora: builder musl + GraalVM):
   ```bash
   docker build -t letra-a-letra-api:2.0.0 .
   ```
3. **Cutover** (mesmo banco, mesmo volume de logs, mesmas env vars):
   ```bash
   docker stop letra-a-letra-api && docker rm letra-a-letra-api
   scripts/start.sh 2.0.0        # ou docker run equivalente (ver o script)
   ```
4. **Smoke pós-cutover**:
   ```bash
   SMOKE_USER=... SMOKE_PASS=... scripts/smoke.sh
   # manual: 1 partida ws/game, 1 compra, 1 e-mail de recovery, 1 upload de item (WebP)
   ```
5. **Estabilização ≥ 1 semana**: manter a imagem Spring `letra-a-letra-api:v_1.3`
   (buildada a partir da tag `v_1.3`) disponível no servidor.

## Rollback (schema nunca mudou → troca de container, sem migração)

```bash
docker stop letra-a-letra-api && docker rm letra-a-letra-api
docker build -t letra-a-letra-api:v_1.3-spring --build-arg ... # Dockerfile da tag v_1.3
docker run -d --name letra-a-letra-api --restart unless-stopped \
  --env-file .env -v "$PWD/logs:/app/logs" -p 8080:8080 letra-a-letra-api:v_1.3-spring
```

## Notas operacionais

- O binário foi compilado no profile `prod`: **não** defina
  `QUARKUS_PROFILE` no `.env` de produção (os valores `%prod` baked-in já
  cobrem datasource/mailer/limites; só os segredos vêm do `.env`).
- Logs continuam em `logs/admin` e `logs/game` (bind-mount), paths idênticos
  aos do Spring — painel admin e Cloudflare Tunnel não mudam (porta 8080).
- Conversão de imagem em produção usa o `webpconv` em `/usr/local/bin/cwebp`
  (path default `app.items.webp.cwebp-path`); sem ele, o fallback é o ImageIO
  (inoperante em Native) — confira `docker exec letra-a-letra-api cwebp -version`
  após o cutover.
- Resíduo conhecido: S3/R2 (Cloudflare) com credenciais reais só é
  confirmável **neste** cutover (upload de item no smoke manual).
