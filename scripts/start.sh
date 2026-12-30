#!/usr/bin/env bash
# Fase 13 — sobe a API de produção (Quarkus Native mista).
# Uso: scripts/start.sh [TAG]   (default: 2.0.0)
# Rollback: scripts/start.sh v_1.3-spring  (requer a imagem antiga buildada;
# ver RUNBOOK em docs/FASE-13-CUTOVER.md)
set -e

cd "$(dirname "$0")/.."

IMAGE="${1:-2.0.0}"

echo "=========================="
echo "Starting Production API (Quarkus Native)"
echo "Image tag: $IMAGE"
echo "=========================="

if docker container inspect letra-a-letra-api >/dev/null 2>&1; then
    echo "Erro: o container 'letra-a-letra-api' já existe."
    echo "Use 'restart' para reiniciá-lo, 'stop' para pará-lo."
    exit 1
fi

echo "[1] Construindo imagem Docker (pode levar vários minutos)..."
docker build -t "letra-a-letra-api:$IMAGE" .

echo "[2] Iniciando container..."
docker run -d \
    --name letra-a-letra-api \
    --restart unless-stopped \
    --env-file .env \
    -v "$(pwd)/logs:/app/logs" \
    -p 8080:8080 \
    "letra-a-letra-api:$IMAGE"

echo
echo "API de produção iniciada (tag $IMAGE)."
echo "Verificar: scripts/smoke.sh"
