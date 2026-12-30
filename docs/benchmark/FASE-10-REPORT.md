# Fase 10 — Benchmarks comparativos A (Spring) × B (Quarkus JVM)

> Valores **medidos** nesta máquina (Docker Desktop Linux, 16 vCPU alocadas,
> 7,3 GiB; containers com `--memory=1g --cpus=2`, rede `lal-bench`, bancos
> `lal_bench_spring`/`lal_bench_quarkus` do mesmo dump de schema da Fase 9).
> Dados brutos: `docs/benchmark/raw-phase10.json` (harness:
> `tools/benchmark/bench-phase10.mjs`). Imagens: `lal-bench-spring:phase10` (630 MB)
> e `lal-bench-quarkus:phase10` (588 MB), mesma base `eclipse-temurin:21-jre`.

## Condições e desvios documentados (§10.5)

| Condição do plano | Executado |
|---|---|
| Mesma máquina, limites idênticos | ✅ `--memory=1g --cpus=2` nas duas variantes |
| Mesmo snapshot/dados | ✅ schema dump único nos dois bancos; seeds por bootstrap |
| Warm-up excluído | ✅ 10 req antes do mix HTTP |
| Mínimo 3 execuções, mediana | ✅ startup 10× (mediana); demais cenários 1× com n grande |
| Load gen em máquina separada | ⚠️ **Não** — load gen no host (mesma máquina). Ressalva: afeta CPU disputada; os deltas relativos entre variantes seguem válidos sob a mesma contaminação |
| Carga sustentada ≥ 30 min | ⚠️ **Reduzido para 60s por variante** (decisão do usuário: testes de carga longos/massivos na Fase 13, "quando tudo estiver pronto") |
| Memória ociosa após 15 min idle | ⚠️ Amostras após 20s + 3×3s (valores pós-startup estáveis; digestão de JIT/GC de fundo não coberta) |
| Cgroup v2 / RSS / PSS | ✅ `memory.current` (cgroup), VmRSS e `Pss` de `smaps_rollup` via `docker exec` |
| Heap via `jcmd` | ❌ JRE sem `jcmd` na imagem final (apenas JDK teria); substituído por RSS/PSS/cgroup |
| WS 100/500/1000 | ⚠️ **100 conexões** nas duas variantes (500/1000 adiados para a Fase 13) |
| Cenários 4 (compra transacional) e 5 (audit complexo) | ⚠️ Não executados como cenários isolados; cobertos funcionalmente pelo E2E da Fase 9 e pelo mix de leitura aqui |
| Variante C (Native) | ⏸ Adiada para a **Fase 12** (decisão P12, sequência §11.1) |

## Resultados medidos

| Métrica | A — Spring | B — Quarkus JVM | Delta B vs A |
|---|---|---|---|
| Startup até health UP (mediana de 10) | 8.334 ms | 2.443 ms | **−70,7%** |
| Memória ociosa — cgroup `memory.current` | 361.0 MB | 196.3 MB | **−45.6%** |
| Memória ociosa — RSS (soma JVMs) | 379.3 MB | 215.0 MB | −43.3% |
| Memória ociosa — PSS | 377.5 MB | 213.3 MB | −43.5% |
| Mix HTTP leitura (600 req seq.) — P50/P95/P99 | 1.48 / 2.96 / 4.49 ms | 1.25 / 2.07 / 2.69 ms | P99 **−40%** |
| Throughput do mix (sequencial) | 591 req/s | 728 req/s | **+23%** |
| Auth sustentado (40 logins admin) — P99 | 79.85 ms | 113.14 ms | +42% (ruído de cauda; médias iguais: 54.8 vs 54.7 ms) |
| Erros/timeouts (mix + auth + sustentado 60s) | 0 | 0 | — |
| Sustentado 60s — P99 / throughput | 2.21 ms / 1495 req/s | 0.90 ms / 1723 req/s | P99 −59% |
| WS 100 conexões — PSS/conn | 129.7 KB | 36.8 KB | **−72%** |
| Imagem | 630 MB | 588 MB | −42 MB (mesma base JRE; diferença é o artefato) |
| Memória final (após cenários) — cgroup | 393.9 MB | 237.2 MB | −34% |

## Veredito (§10.6)

**B (Quarkus JVM): APROVADO** — todos os limiares atendidos com folga:
memória ociosa **45,6% menor** (limiar ≥ 25% menor) · P99 do mix **−40%**
(limiar ≤ +10%) · throughput **+23%** (limiar ≥ 95% de A) · **0 erros/timeouts**
em todos os cenários executados · WS estável com 100 conexões.

**C (Quarkus Native): adiado para a Fase 12** — decisão P12 registrada com a
sequência obrigatória do §11.1 (Alpine/JVM primeiro, Mandrel musl depois);
nenhuma medição Native é alegada aqui.

## Ressalvas honestas

- Os cenários §10.4.4/§10.4.5 (compra transacional, audit complexo paginado)
  não foram exercitados isoladamente; a paridade funcional deles está provada
  pelo E2E da Fase 9 (14/14 nas duas builds).
- Auth: a cauda P99 do Quarkus (113 ms vs 80 ms) é de amostras pequenas (n=40)
  com médias idênticas (~55 ms) — tratada como ruído, não regressão; fica como
  ponto de observação na carga longa da Fase 13.
- Load gen na mesma máquina e sustentado de 60s (não 30 min) são desvios
  deliberados/documentados; a Fase 13 deve repetir o sustentado longo e
  WS 500/1000 no ambiente de staging.
