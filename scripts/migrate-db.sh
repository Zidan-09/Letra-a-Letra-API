#!/usr/bin/env bash
# Fase 13 — restaura o dump do Neon (backup-pre-cutover-*.dump, o mais recente)
# no Postgres LOCAL do compose de produção.
#
# Pre-condicao: servico postgres do docker-compose.prod.yml no ar e saudavel:
#   docker compose -f docker-compose.prod.yml --env-file .env up -d postgres
#
# Uso: ./scripts/migrate-db.sh [caminho-do-dump]
set -eu

cd "$(dirname "$0")/.."

DUMP="${1:-}"
if [ -z "$DUMP" ]; then
    DUMP=$(ls -t backup-pre-cutover-*.dump 2>/dev/null | head -1 || true)
fi
if [ -z "$DUMP" ] || [ ! -f "$DUMP" ]; then
    echo "Erro: nenhum dump encontrado (passe o caminho como argumento)." >&2
    exit 1
fi

# Leitura do .env linha-a-linha (tolera CRLF e valores com espaco —
# o `source` do bash nao tolera; mesma semantica do --env-file do Docker).
while IFS='=' read -r k v; do
    case "$k" in ''|'#'*) continue ;; esac
    case "$k" in *[[:space:]]*) continue ;; esac
    v=${v%$'\r'}
    export "$k=$v"
done < .env

: "${DB_NAME:?DB_NAME ausente no .env}"
: "${DB_USER:?DB_USER ausente no .env}"
: "${DB_PASSWORD:?DB_PASSWORD ausente no .env}"

echo "[migrate-db] dump: $DUMP ($(stat -c%s "$DUMP") bytes)"
echo "[migrate-db] destino: postgres local (db=$DB_NAME user=$DB_USER)"

PSQL=(docker compose -f docker-compose.prod.yml --env-file .env exec -T postgres
      psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1)

"${PSQL[@]}" -c "SELECT count(*) AS tabelas_antes FROM information_schema.tables WHERE table_schema='public';"

echo "[migrate-db] restaurando (os erros de GRANT p/ roles neon_* sao ignorados)..."
docker compose -f docker-compose.prod.yml --env-file .env exec -T postgres \
    pg_restore -U "$DB_USER" -d "$DB_NAME" --no-owner --no-privileges < "$DUMP" \
    || true

"${PSQL[@]}" -c "SELECT count(*) AS tabelas_depois FROM information_schema.tables WHERE table_schema='public';"
"${PSQL[@]}" -c "SELECT (SELECT count(*) FROM \"user\") AS users, (SELECT count(*) FROM admin) AS admins, (SELECT count(*) FROM item_definition) AS items;"

echo "[migrate-db] OK"
