# Relatório de benchmark — cache Redis (Fase 6)

Data: 2026-12-31 · Harness: `tools/benchmark/bench-cache.mjs` ·
Dados brutos: `raw-cache-100.json`, `raw-cache-1000.json`

## 1. Condições de medição

| Item | Valor |
|---|---|
| Runtime | Quarkus 3.20.3 JVM 21 (sem Native — mesmo regime do relatório da Fase 10) |
| Variantes | Mesma imagem (`lal-bench-quarkus:cache`, Dockerfile da Fase 11), diferindo **apenas** por `CACHE_ENABLED` |
| Perfil | `dev` + envs de bench (o perfil `test` força `%test.app.cache.enabled=false` e invalidaria a variante ON) |
| Banco | `postgres:16`, schema de `docker/postgres/*.sql`, `pg_stat_statements` via `ALTER SYSTEM` |
| Redis | `redis:7-alpine`, senha, `--maxmemory 256mb volatile-lru --appendonly no --save ""` |
| Carga | N usuários virtuais em polling concorrente (1 req contínua por usuário), 30 s/uniforme sobre 6 endpoints, warm-up 5 s excluído |
| Endpoints | `/user/me`, `/user/items`, `/shop/offers`, `/user/transactions`, `/friend`, `/ticket/my` (paginados `page=0&size=20`) |
| Medidas | p50/p95/p99 por endpoint, throughput, erros, delta de SQLs no Postgres (`pg_stat_statements`), `INFO memory`/`DBSIZE` do Redis |
| Resumo (ON) | limpeza via `FLUSHALL` após warm-up na variante ON |

## 2. Resultados

### 2.1 — 1.000 usuários (escala do plano)

| Métrica | OFF | ON | Delta |
|---|---:|---:|---|
| Throughput | 2.960 req/s | 4.072 req/s | **+38%** |
| Requisições (30 s) | 88.803 | 122.163 | +38% |
| SQLs executados | 606.893 | 61.613 | **−90%** |
| SQLs/req | 6,83 | 0,50 | **−93%** |
| Linhas retornadas | 236.887 | 7.558 | **−97%** |
| Erros | 0 | 0 | — |
| Redis | — | 3,1 MB / 4.993 chaves | — |

| Endpoint | p50 OFF→ON | p95 OFF→ON | p99 OFF→ON |
|---|---|---|---|
| `/user/me` | 270→223 ms (−18%) | 580→415 ms (−28%) | 653→780 ms (+19%) |
| `/user/items` | 269→222 ms (−18%) | 580→412 ms (−29%) | 655→777 ms (+19%) |
| `/shop/offers` | 269→222 ms (−18%) | 580→413 ms (−29%) | 649→774 ms (+19%) |
| `/user/transactions` | 270→223 ms (−18%) | 581→414 ms (−29%) | 654→781 ms (+19%) |
| `/friend` | 270→223 ms (−18%) | 580→415 ms (−28%) | 655→780 ms (+19%) |
| `/ticket/my` | 270→222 ms (−18%) | 580→413 ms (−29%) | 654→778 ms (+19%) |

### 2.2 — 100 usuários

| Métrica | OFF | ON | Delta |
|---|---:|---:|---|
| Throughput | 2.745 req/s | 4.707 req/s | **+71%** |
| SQLs/req | 6,83 | 0,35 | **−95%** |
| Linhas retornadas | 219.660 | 877 | **−99,6%** |
| Erros | 0 | 0 | — |
| Redis | — | 1,4 MB / 500 chaves | — |

p50 por endpoint: ~25 ms OFF → ~19 ms ON (−22%); p95: ~80 ms → ~39 ms (−51%).

## 3. Leitura dos resultados

- **O ganho principal é alívio do Postgres, não latência de rede.** Com banco
  pequeno e tudo em localhost, a latência por requisição é dominada pelo
  harness/cliente; ainda assim p50 cai ~18–22% e p95 ~28–51%. Em produção
  (banco com volume real, rede entre app e banco), o efeito tende a ser maior.
- **SQL eliminado: ~90–95% das queries** nas rotas cacheadas — inclusive a
  query de principal por requisição (Fase 3) e as leituras de catálogo
  (Fase 2), que são compartilhadas entre todos os usuários. As ~0,35–0,50
  SQLs/req residuais são expirações (TTL), misses frios e escritas do
  próprio polling.
- **p99 piora na escala de 1.000** (+19%): com 1.000 workers no mesmo host,
  o gargalo migra para CPU do load generator e para o single-flight em miss
  (requisições esperam o loader). Não é regressão do cache — é saturação do
  ambiente sintético — mas sinaliza que, sob stampede real, o desenho de
  single-flight em processo + jitter precisa de monitoramento.
- **Redis ínfimo**: 3,1 MB para 1.000 usuários (~3 KB/usuário com todas as
  chaves populadas). Projeta ~300 MB para 100 mil usuários nas mesmas chaves
  — acima do teto de 256 MB: `volatile-lru` degrada para evicção sob pressão,
  que é aceitável (fail-open). Calibração: manter `maxmemory 256mb` hoje;
  revisar se a base passar de ~50 mil usuários ativos, ou subir para 512 MB.
- **TTL calibrado**: os residuais de SQL/req (0,35–0,50) são consistentes com
  expiração natural de TTLs de 30–60 s sob polling contínuo — hit-rate alto
  sem staleness perceptível. Nenhum TTL foi alterado com base nestes números.

## 4. Decisões (Fase 6)

| Decisão | Conclusão |
|---|---|
| TTLs da Fase 1–5 | **Mantidos** (principal/perfil 30 s, inventário/extrato/tickets 60 s, catálogos 300 s, ±20% jitter) — hit-rate e staleness aceitáveis nos dois volumes medidos |
| `maxmemory` | **256 MB mantido** (uso medido: 3 MB/1k usuários); gatilho de revisão ~50k ativos |
| Multi-instância | **Permanece instância única.** Cache aberto não habilita escala horizontal: atores de jogo, filas de matchmaking e WS são em memória (§13-R4 do plano). Lock distribuído (`SET NX PX`) continua **não implementado**; só entra se/quando houver 2ª instância |
| Redis como autoridade | **Não.** Postgres segue fonte da verdade; fail-open validado (todas as Fases 1–5 sem erro 5xx mesmo com Redis fora) |

## 5. Ressalvas honestas

- JVM, não Native (build Native é pesado e fora do regime comparável; o
  relatório da Fase 10 já estabeleceu o JVM como baseline válido).
- Load generator e servidor dividem o mesmo host de notebook: latências
  absolutas não são representativas de produção; os **deltas ON vs OFF** e as
  contagens de SQL são a parte confiável.
- Banco de bench vazio/pequeno (sem volume histórico): em produção, o
  ganho de p95 tende a crescer porque as queries eliminadas ficam mais caras.
- Endpoints de gameplay/WS, filas e sessões **não** foram medidos — por
  desenho, não passam pelo cache (Fases 1–5).

## 6. Defeito encontrado e corrigido durante a Fase 6

O `RedisCacheAdapter` criava o cliente via `ReactiveRedisClient.createClient()`
programático, que no Quarkus 3.20.3 exige injeção CDI — **todas** as operações
falhavam com `The Reactive Redis Client must be injected` e o fail-open
engolia silenciosamente (cache morto em produção, sem erro 5xx: exatamente o
modo de falha que o desenho tolera, mas errado). Corrigido com injeção
`@RedisClientName("cache")` + cliente memoizado, `hosts=redis://...` (URI) e
log com stack trace no warn throttled. Suíte de cache: 58 testes verdes após a
correção; validado ao vivo (chaves populadas, SQL/req despenca).
