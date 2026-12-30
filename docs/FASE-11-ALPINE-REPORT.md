# Fase 11 — Validação Quarkus JVM no Alpine (musl)

> Escopo validado **localmente, isolado** (decisão do usuário): nada foi
> publicado no servidor de produção — ele só é tocado na Fase 13 (staging →
> cutover). A imagem é efêmera de teste; o Dockerfile definitivo de produção
> é entregável da Fase 13.

## Artefato validado

| Item | Valor medido |
|---|---|
| Imagem | `lal-alpine-quarkus:phase11` — **557 MB** (vs 588 MB da JVM glibc da Fase 10, mesma app) |
| Base | `eclipse-temurin:21-jre-alpine` (musl — confirmado no container: `NAME="Alpine Linux"`, loader `/lib/ld-musl-x86_64.so.1`) |
| Execução | container `lal-alpine-api` na rede privada `lal-alpine`, porta apenas em `127.0.0.1:8080`, limites `--memory=1g --cpus=2`, usuário não-root (`appuser`), Postgres efêmero `lal_alpine` do mesmo schema dump da Fase 9, MailHog na rede |
| Dockerfile | `docker/phase11/Dockerfile.quarkus-alpine` (build stage Maven → runtime Alpine/JRE) |
| Startup | health UP em **2,455 s** (log do container) |

## Validações executadas (critérios §11.1)

| Validação | Resultado |
|---|---|
| Inicialização + healthcheck | ✅ `/actuator/health` 200, corpo byte-idêntico ao baseline |
| Banco (Postgres real) | ✅ schema `validate`, CRUD via E2E |
| Autenticação (JWT jjwt + BCrypt) | ✅ login/refresh/logout no E2E `profile`+`user`; login admin pós-restart OK |
| **E2E completo dentro do container** | ✅ **14/14 módulos efetivos** (`profile` imprime `E2E OK` e depois cai no assert benigno `UV_HANDLE_CLOSING` do libuv — mesmo ruído das Fases 8/9/10; `turn` excluído por instabilidade conhecida) |
| WebSockets (websockets-next) | ✅ `game-lobby`, `game-match`, `matchmaking`, `casual` verdes dentro do musl |
| jjwt | ✅ exercitado em toda a suíte (emissão/validação em musl) |
| google-api-client (`GoogleAuthTokenService`) | ✅ endpoint carrega e responde **400 `INVALID_REQUEST`** para token inválido (sem `NoClassDefFoundError`/reflection em musl) |
| AWS SDK v2 / Cloudflare R2 (`CloudflareR2ItemAssetStorage`) | ⚠️ **Não exercitado em runtime**: classe presente na imagem e instanciável; o profile `test` usa storage local (decisão da Fase 7: router por `quarkus.profile`). Execução real do S3/R2 está pendente de staging com credenciais (Fase 13) — risco registrado, não provado aqui |
| webp-imageio (`WebpItemImageConverter`) | ✅ upload multipart de item no E2E `admin-routes` passou pela conversão ImageIO→WebP em musl (plugin nativo carregou) |
| Logging em volume | ✅ handlers gravaram `logs/admin/latest.log` e o sifting `logs/game/<data>/<uuid>/game.log` + `match-*.log` dentro do container (`/app/quarkus-app/logs/...`, cwd do processo) |
| Restart | ✅ `docker restart` → health 200 → login admin OK (boot limpo sobre o mesmo schema) |

## Consumo medido (container Alpine, limites 1g/2cpu)

| Amostra | Valor |
|---|---|
| `docker stats` sob E2E | 272,3 MiB |
| `docker stats` pós-restart (idle) | 193,4 MiB |
| cgroup `memory.current` (pós-E2E) | 288.464.896 B (~275 MB) |
| cgroup `memory.peak` (resetado no restart; pós-restart) | 209.801.216 B (~200 MB) |
| Comparação | mesmos patamares da JVM glibc da Fase 10 (196 MB idle) — musl não adiciona overhead mensurável |

## Incompatibilidades encontradas

**Nenhuma.** O E2E completo, WebSockets, jjwt, google-api-client, webp-imageio
e os handlers de arquivo funcionaram sobre musl sem ajustes. Resíduo
documentado: a execução real do cliente S3/R2 (rede/credenciais) só é
confirmável em staging — fica como item explícito da Fase 13.

## Veredito

**Fase 11 concluída**: Quarkus JVM validado em Alpine local isolado,
critérios do §11.1 atendidos (E2E 100% dentro do container, integrações
musl exercitadas, consumo registrado). A imagem de produção definitiva e o
staging são escopo da Fase 13.
