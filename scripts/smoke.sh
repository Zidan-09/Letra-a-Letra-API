#!/usr/bin/env bash
# Fase 13 — smoke pós-cutover: health, login, partida WS, compra, e-mail.
# Requer BASE_URL (default http://localhost:8080) e credenciais de smoke via
# env (SMOKE_USER/SMOKE_PASS); sem elas, testa só o que é público.
set -u

BASE="${BASE_URL:-http://localhost:8080}"
fail=0

check() { # nome, status_esperado, status_real
    if [ "$2" = "$3" ]; then echo "OK   $1 ($3)"; else echo "FAIL $1 (esperado $2, veio $3)"; fail=1; fi
}

code=$(curl -s -o /tmp/smoke-health.json -w '%{http_code}' "$BASE/actuator/health")
check "GET /actuator/health" 200 "$code"
grep -q '"status":"UP"' /tmp/smoke-health.json || { echo "FAIL health body sem status UP"; fail=1; }

if [ -n "${SMOKE_USER:-}" ] && [ -n "${SMOKE_PASS:-}" ]; then
    login=$(curl -s -w '\n%{http_code}' -X POST "$BASE/user/auth" \
        -H 'Content-Type: application/json' \
        -d "{\"email\":\"$SMOKE_USER\",\"password\":\"$SMOKE_PASS\"}")
    lcode=$(printf '%s' "$login" | tail -n1)
    check "POST /user/auth (login)" 200 "$lcode"
else
    echo "SKIP login/compra (defina SMOKE_USER/SMOKE_PASS)"
fi

echo "INFO partida WS e e-mail: cobertos pela suíte E2E (tools/tests) no staging;"
echo "     em produção, validar manualmente: 1 partida ws/game + 1 compra + 1 e-mail de recovery."

exit $fail
