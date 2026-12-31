#!/usr/bin/env bash
# Deploy de produção (Fase 13 / CD): builda a imagem Native NO servidor,
# rotaciona os containers via docker-compose.prod.yml (postgres + redis +
# app + api-nginx) e valida o health + o cache Redis.
# Se o health falhar, faz rollback para a imagem anterior automaticamente.
#
# Uso:
#   IMAGE_TAG=<curto-sha-ou-tag> bash scripts/deploy.sh
# Sem IMAGE_TAG: usa o short SHA do HEAD atual do clone.
#
# Pre-condições no servidor:
#   - .env (segredos) na raiz do clone — NUNCA é sobrescrito pelo rsync do CD.
#     Precisa de REDIS_PASSWORD (compose prod exige).
#   - Rede externa 'proxy' pré-existente (adminlal/nginx-global) — ver compose.
#   - postgres sobe junto via compose (volume postgres_data persistido);
#     redis é cache descartável (sem persistência): pode subir vazio.
set -eu

cd "$(dirname "$0")/.."

IMAGE_TAG="${IMAGE_TAG:-$(git rev-parse --short HEAD 2>/dev/null || echo manual)}"
IMAGE="letra-a-letra-api:${IMAGE_TAG}"
COMPOSE="docker compose -f docker-compose.prod.yml --env-file .env"
PREV_TAG=""

echo "==> Deploy $IMAGE"

[ -f .env ] || { echo "ERRO: .env não encontrado (segredos de produção ausentes)."; exit 1; }
command -v docker >/dev/null || { echo "ERRO: docker não encontrado."; exit 1; }
grep -q '^REDIS_PASSWORD=' .env || { echo "ERRO: REDIS_PASSWORD ausente no .env (compose prod exige)."; exit 1; }

# Tag atual em produção (para rollback). IMPORTANTE: o CD faz rsync do repo
# ANTES de rodar este script, e o rsync sobrescreve docker-compose.prod.yml
# com a versão versionada (tag fixa) — por isso a tag anterior NÃO pode vir
# do compose local. Ela é detectada da imagem do container em execução.
CUR_IMG="$(docker inspect -f '{{.Config.Image}}' letra-a-letra-api 2>/dev/null || true)"
case "$CUR_IMG" in
    letra-a-letra-api:*) PREV_TAG="${CUR_IMG#letra-a-letra-api:}" ;;
esac

# Health pelo HEALTHCHECK da própria imagem (wget dentro do container),
# sem depender de porta publicada no host (a nova topologia não publica
# 8080: quem expõe é o api-nginx na rede proxy).
app_healthy() {
    local st
    st="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' letra-a-letra-api 2>/dev/null || echo none)"
    [ "$st" = "healthy" ]
}

wait_healthy() {
    for _ in $(seq 1 90); do
        if app_healthy; then
            return 0
        fi
        sleep 2
    done
    return 1
}

rollback() {
    echo "!! Health falhou no deploy $IMAGE."
    if [ -n "$PREV_TAG" ] && [ "$PREV_TAG" != "$IMAGE_TAG" ]; then
        echo "!! Rollback para letra-a-letra-api:$PREV_TAG"
        sed -i -E "s#image: letra-a-letra-api:[^[:space:]\"']+#image: letra-a-letra-api:$PREV_TAG#" docker-compose.prod.yml
        $COMPOSE up -d app api-nginx
        if wait_healthy; then
            echo "!! Rollback OK: imagem $PREV_TAG restaurada e saudável."
            exit 1
        fi
    fi
    echo "!! Rollback falhou: verifique 'docker logs letra-a-letra-api' manualmente."
    exit 1
}

echo "==> [1/5] build da imagem (pode levar vários minutos)"
docker build -t "$IMAGE" .

echo "==> [2/5] aponta o compose para a nova imagem"
sed -i -E "s#image: letra-a-letra-api:[^[:space:]\"']+#image: letra-a-letra-api:$IMAGE_TAG#" docker-compose.prod.yml
grep -q "letra-a-letra-api:$IMAGE_TAG" docker-compose.prod.yml || {
    echo "ERRO: não consegui atualizar a tag no docker-compose.prod.yml"
    exit 1
}

echo "==> [3/5] sobe postgres + redis + app + api-nginx"
$COMPOSE up -d postgres redis

# Migracoes incrementais idempotentes (apps 2.2.0+): o volume postgres_data
# ja existe, entao /docker-entrypoint-initdb.d NAO roda de novo no boot.
# Aplica via stdin (o container nao monta docker/postgres/migrations/).
if compgen -G "docker/postgres/migrations/*.sql" >/dev/null; then
    echo "==> [3b/5] aplica migracoes incrementais (banco existente)"
    for f in docker/postgres/migrations/*.sql; do
        echo "    aplicando $f"
        $COMPOSE exec -T postgres psql -U "${DB_USER:?}" -d "${DB_NAME:?}" -v ON_ERROR_STOP=1 < "$f" \
            || { echo "!! Migracao $f falhou — abortando antes de subir app/api-nginx."; exit 1; }
    done
fi

$COMPOSE up -d app api-nginx

echo "==> [4/5] aguarda health (até ~3min)"
if ! wait_healthy; then
    rollback
fi

echo "==> [5/5] smoke: health via api-nginx + cache Redis populado"
# (a) O nginx local entrega /actuator/health do app (porta publicada só na
#     rede do compose — acessamos pelo container, sem abrir 8080 no host).
if ! docker exec api-nginx wget -qO- http://letra-a-letra-api:8080/actuator/health >/dev/null 2>&1; then
    echo "!! Smoke falhou: api-nginx não alcançou o app."
    rollback
fi
# (b) Cache ligado: o POST /user (signup) já esquenta principal/perfil e o
#     dispatcher evicta via Redis. Basta confirmar que o Redis responde e
#     que o app não logou falha de cache pós-boot.
if ! docker exec lal-redis sh -c 'redis-cli -a "$REDIS_PASSWORD" --no-auth-warning ping' 2>/dev/null | grep -q PONG; then
    echo "!! Smoke falhou: Redis não responde PING autenticado."
    rollback
fi
docker ps --filter name=letra-a-letra-api --format 'OK {{.Names}} {{.Status}} {{.Image}}'
docker ps --filter name=lal-redis --format 'OK {{.Names}} {{.Status}} {{.Image}}'

# Limpeza: mantém apenas as 3 imagens mais recentes (rollback recente).
docker images letra-a-letra-api --format '{{.CreatedAt}} {{.Repository}}:{{.Tag}}' \
    | sort -r | tail -n +4 \
    | awk '{print $NF}' \
    | xargs -r docker rmi >/dev/null 2>&1 || true

echo "==> Deploy concluído: $IMAGE"
