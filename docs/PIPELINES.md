# Pipelines CI/CD — GitHub Actions

> **Status**: ativos desde `bugfix/pipelines` (dez/2026), atualizados para a
> versão atual da API: **Quarkus Native + Redis + nginx local**
> (`docker-compose.prod.yml` novo, sem porta 8080 no host).
> Deploy 100% automatizado em push na `main` verde.

## Visão geral

```
push/PR ──► CI pipeline (.github/workflows/ci.yml)
              ├─ build + testes JVM (lal-core, api, api-quarkus)  ← Dev Services sobe Postgres real
              ├─ E2E tools/ contra Quarkus JVM + Redis (profile dev, CACHE_ENABLED=true)
              └─ docker build Native + smoke completo (só push main)
              │     postgres + redis + app + api-nginx; exercita cache e confere chaves
              ▼
        workflow_run success (branch main)
              ▼
        CD (.github/workflows/cd.yml)
              ├─ SSH com chave dedicada
              ├─ rsync do código (sem .env/logs/target)
              └─ scripts/deploy.sh no servidor
                   build Native → compose up (pg+redis+app+nginx)
                   → health (HEALTHCHECK do container) + smoke → [rollback auto se falhar]
```

## CI — `.github/workflows/ci.yml`

| Job | Quando | O que faz |
|---|---|---|
| `build-and-unit-tests` | push/PR `main`+`develop` | `./mvnw clean package` (reactor inteiro, incl. `@QuarkusTest` com Dev Services) |
| `integration-tests` | após job 1 | Sobe Quarkus JVM (**profile dev + `CACHE_ENABLED=true`**, Postgres+Redis+MailHog services, schema de `docker/postgres/*.sql`) e roda `tools/runner.js` |
| `docker-image` | só push `main` verde | `docker build` do `Dockerfile` **Native** + smoke da topologia completa: signup/login + rota cacheada + `DBSIZE > 0` no Redis |

Notas:

- O job E2E usa **profile `dev` + envs** (não `test`) porque `%test.app.cache.enabled=false` desligaria o cache — o E2E deve validar HTTP/WS/jogo **sobre o cache ativo** (principal, perfil, ofertas, amigos…).
- O smoke Native exercita o cache no binário: `POST /user` + `/user/auth` + `GET /user/me` 2× e confere `DBSIZE > 0` no Redis. É a guarda contra regressões de reflexão (`NativeReflectionRegistration`) e de fiação do cliente Redis (`@RedisClientName("cache")`).
- O job E2E **não** roda `turn.test.js` (flaky de WS, ~35–60s — ver `docs/FASE-13-REPORT.md`). É removido em runtime via `sed` no `runner.ci.js`; o arquivo original não é tocado.
- `tools/core/config.js` lê `API_BASE_URL`/`API_WS_URL` (default `localhost:8080`). Para rodar os testes contra outro host: `API_BASE_URL=https://… node tools/runner.js`.
- Artefatos nomeados explicitamente: JAR Spring (`api-<versao>.jar`) e app Quarkus em layout **fast-jar** (diretório `api-quarkus/target/quarkus-app/` com `quarkus-run.jar` + `app/` + `lib/` — o Quarkus 3.20 não gera `*-runner.jar`; o Job 2 roda `java -jar api-quarkus/target/quarkus-app/quarkus-run.jar`).

## CD — `.github/workflows/cd.yml`

Disparo: `workflow_run` concluído com sucesso na branch `main`
(nunca em PR). Concorrência serializada (`cancel-in-progress: false`).

Fluxo no servidor (via `scripts/deploy.sh`, idempotente):

1. Valida `.env` (segredos, incl. `REDIS_PASSWORD`), Docker e rede `proxy`.
2. `docker build -t letra-a-letra-api:<short-sha> .` (imagem **Native**).
3. Atualiza a tag em `docker-compose.prod.yml` (`sed`) e `docker compose up -d`
   (sobe postgres + redis + app + api-nginx; cache ligado via compose).
4. Aguarda o **HEALTHCHECK** do container do app por ~3 min (sem porta no
   host: a 8080 não é publicada; quem expõe é o `api-nginx` na rede `proxy`);
   falha ⇒ **rollback automático** para a imagem anterior.
5. Smoke: `/actuator/health` via `api-nginx` (por dentro da rede do compose)
   + Redis respondendo `PING` autenticado.
6. Limpa imagens antigas (mantém as 3 mais recentes).

Detalhe de rollback: o rsync do CD sobrescreve `docker-compose.prod.yml`
com a versão versionada **antes** de rodar o deploy — por isso a tag
anterior é detectada da **imagem do container em execução**
(`docker inspect`), não do arquivo local.

O build roda **no servidor** (escolha registrada): o `git pull`/build manual
deixa de existir, mas builds Native demoram — monitore a primeira execução.

## Deploy manual (build local → exportação via SSH/SCP) — fluxo oficial

> **Nunca buildar no servidor**: ele tem pouca capacidade computacional e o
> build Native (GraalVM musl) trava a máquina. O fluxo oficial é buildar
> **localmente**, exportar a imagem como tarball e apenas dar `docker load`
> + `compose up` no servidor. O `scripts/deploy.sh` (build no servidor)
> **não** deve ser usado para produção — ele existe apenas para o CD.

Passos (na máquina de desenvolvimento):

```powershell
# 1) Docker Desktop precisa estar rodando (daemon local):
docker version

# 2) Build local da imagem Native (mesmo Dockerfile do servidor)
docker build -t letra-a-letra-api:2.1.1 .

# 3) Smoke local rápido da imagem (health via HEALTHCHECK)
docker run -d --name lal-smoke -e CACHE_ENABLED=false letra-a-letra-api:2.1.1
docker logs -f lal-smoke   # aguardar "healthy"; Ctrl+C
docker rm -f lal-smoke

# 4) Exporta a imagem para tarball
docker save letra-a-letra-api:2.1.1 -o api-2.1.1.tar

# 5) Envia ao servidor via SSH/SCP (sem segredos no tarball)
scp api-2.1.1.tar samuel@192.168.0.8:/opt/projects/Letra-a-Letra-API/
```

No servidor (clone em `/opt/projects/Letra-a-Letra-API`):

```bash
cd /opt/projects/Letra-a-Letra-API
docker load < api-2.1.1.tar          # imagem letra-a-letra-api:2.1.1
sed -i -E 's#image: letra-a-letra-api:[^[:space:]"]+#image: letra-a-letra-api:2.1.1#' docker-compose.prod.yml
docker compose -f docker-compose.prod.yml --env-file .env up -d app api-nginx
docker ps --filter name=letra-a-letra-api   # aguardar "(healthy)"
docker logs letra-a-letra-api --tail 50     # conferir boot/cache sem erros
```

Notas:

- A tag da imagem segue o versionamento do `docker-compose.prod.yml`
  (ex.: `2.1.1`, tag git `v_2.1.1`); a cada release, bumpar os dois.
- O tarball da imagem **não contém segredos**: `.env`/`.dockerignore`
  excluem credenciais do contexto de build e o binário não embute envs.
- Rollback: basta voltar a tag no compose para a imagem anterior
  (mantida no servidor) e `docker compose up -d app api-nginx`.

## Secrets necessários (GitHub → Settings → Secrets and variables → Actions)

| Secret | Descrição |
|---|---|
| `SERVER_HOST` | Host/IP do servidor (ex.: `1.2.3.4`) |
| `SERVER_USER` | Usuário SSH com Docker (ex.: `ubuntu`) |
| `SERVER_SSH_KEY` | Chave privada (OpenSSH) **dedicada ao CI** |
| `SERVER_PATH` | *(opcional)* Diretório do clone no servidor; default `~/app` |

Nada de senha/credenciais de banco/Redis no GitHub: os segredos da aplicação
(incl. `REDIS_PASSWORD`) ficam só no `.env` do servidor (o rsync exclui
`.env`/`.env.*`, `logs/`, `target/`). O `.dockerignore` também exclui
`.env`/`.env.dev` do contexto de build da imagem Native.

## Setup único no servidor

```bash
# 1) Chave dedicada ao CI (no seu PC, uma vez):
ssh-keygen -t ed25519 -f ~/.ssh/lal-ci -C "github-cd"
ssh-copy-id -i ~/.ssh/lal-ci.pub <user>@<host>     # ou cole a .pub no authorized_keys
# cadastre o conteúdo de ~/.ssh/lal-ci em SERVER_SSH_KEY

# 2) Clone + .env de produção (uma vez; depois o CD só sincroniza o código):
git clone https://github.com/Zidan-09/Letra-a-Letra-API.git ~/app
#    garanta ~/app/.env com os segredos reais (incl. REDIS_PASSWORD) — nunca commite

# 3) Rede externa usada pelo nginx-global (já existe no servidor atual):
docker network create proxy 2>/dev/null || true

# 4) (Opcional) Environment 'production' no GitHub com reviewers,
#    se você quiser aprovação manual antes de cada deploy.
```

## Rollback manual

```bash
cd ~/app
export IMAGE_TAG=<tag-anterior>
bash scripts/deploy.sh
```

Ou, direto: edite a tag em `docker-compose.prod.yml` e
`docker compose -f docker-compose.prod.yml --env-file .env up -d app api-nginx`.
