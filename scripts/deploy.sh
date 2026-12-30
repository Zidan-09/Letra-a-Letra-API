#!/usr/bin/env bash
# Deploy de produção (Fase 13 / CD): builda a imagem Native NO servidor,
# rotaciona o container via docker-compose.prod.yml e valida o health.
# Se o health falhar, faz rollback para a imagem anterior automaticamente.
#
# Uso:
#   IMAGE_TAG=<curto-sha-ou-tag> bash scripts/deploy.sh
# Sem IMAGE_TAG: usa o short SHA do HEAD atual do clone.
#
# Pre-condições no servidor:
#   - .env (segredos) na raiz do clone — NUNCA é sobrescrito pelo rsync do CD.
#   - Rede externa 'proxy' pré-existente (adminlal/cloudflared) — ver compose.
#   - postgres sobe junto via compose (volume postgres_data persistido).
set -eu

cd "$(dirname "$0")/.."

IMAGE_TAG="${IMAGE_TAG:-$(git rev-parse --short HEAD 2>/dev/null || echo manual)}"
IMAGE="letra-a-letra-api:${IMAGE_TAG}"
COMPOSE="docker compose -f docker-compose.prod.yml --env-file .env"
PREV_TAG=""

echo "==> Deploy $IMAGE"

[ -f .env ] || { echo "ERRO: .env não encontrado (segredos de produção ausentes)."; exit 1; }
command -v docker >/dev/null || { echo "ERRO: docker não encontrado."; exit 1; }

# Tag atual em produção (para rollback), se houver compose anterior.
if [ -f docker-compose.prod.yml ]; then
    PREV_TAG="$($COMPOSE config --format json 2>/dev/null \
        | sed -n 's/.*"image": *"letra-a-letra-api:\([^"]*\)".*/\1/p' | head -n1 || true)"
fi

wait_healthy() {
    for _ in $(seq 1 90); do
        if curl -sf http://localhost:8080/actuator/health >/dev/null 2>&1; then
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
        $COMPOSE up -d app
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

echo "==> [3/5] sobe postgres + app"
$COMPOSE up -d

echo "==> [4/5] aguarda health (até ~3min)"
if ! wait_healthy; then
    rollback
fi

echo "==> [5/5] smoke"
curl -sf http://localhost:8080/actuator/health >/dev/null || rollback
docker ps --filter name=letra-a-letra-api --format 'OK {{.Names}} {{.Status}} {{.Image}}'

# Limpeza: mantém apenas as 3 imagens mais recentes (rollback recente).
docker images letra-a-letra-api --format '{{.CreatedAt}} {{.Repository}}:{{.Tag}}' \
    | sort -r | tail -n +4 \
    | awk '{print $NF}' \
    | xargs -r docker rmi >/dev/null 2>&1 || true

echo "==> Deploy concluído: $IMAGE"
