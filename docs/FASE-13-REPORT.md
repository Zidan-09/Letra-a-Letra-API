# Fase 13 — Deploy controlado, rollback e estabilização

## 1. Escopo e divisão de trabalho

A Fase 13 (plano §12) foi dividida por decisão do usuário:

- **Parte A — preparação local** (executada pelo agente): Dockerfile final de
  produção, scripts de lifecycle versionados, smoke reutilizável, staging
  local completo (E2E + rollback testado), carga longa adiada, docs.
- **Parte B — produção** (execução do usuário no servidor Alpine): backup →
  cutover → smoke manual → estabilização ≥1 semana. Runbook:
  `docs/FASE-13-CUTOVER.md`. **Nada foi publicado/executado remotamente.**

## 2. Decisão de variante

Recomendação da Fase 12 (§9.1): mista × JVM Alpine decidida nesta fase.
**Usuário escolheu a Native mista** (startup 0,127 s, 68 MiB idle, imagem
434 MB) aceitando o rebuild via builder GraalVM custom e o fork por conversão
de imagem. O Dockerfile JVM da Fase 11 permanece em `docker/phase11/` como
referência/fallback documentado.

## 3. Entregues na Parte A

| Item | Artefato |
|---|---|
| Dockerfile final (3 estágios: builder musl → binário nativo → runtime Alpine mínimo, não-root, HEALTHCHECK) | `Dockerfile` (raiz), flags **idênticas** às validadas em `docker/phase12/run-native.sh` |
| Contexto de build enxuto (sem `.git`, `target`, `.env`, logs) | `.dockerignore` |
| Cutover com tag versionada (default `2.0.0`), volume `logs:` idêntico ao Spring | `scripts/start.sh`, `scripts/start.bat` |
| Smoke pós-cutover (health UP + login com `SMOKE_USER/PASS`) | `scripts/smoke.sh`, `scripts/smoke.bat` |
| Runbook Parte B (backup → cutover → smoke → rollback → estabilização) | `docs/FASE-13-CUTOVER.md` |
| `.env` de produção | **inalterado** — as 19 vars já são lidas pelo `%prod` sem tradução |

## 4. Staging local (resultados)

- Build da imagem final `letra-a-letra-api:2.0.0` a partir do `Dockerfile`
  novo (builder musl completo dentro do build — sem reutilizar
  `lal-musl-builder:phase12`): binário + `webpconv` produzidos nos estágios.
- Container em rede privada com Postgres do dump da Fase 9 (`lal_stage`),
  envs completas de teste, porta só em loopback.
- **E2E completo 14/14** (exceto `turn`) contra a imagem de produção;
  `/actuator/health` byte-idêntico; startup ~0,13–0,20 s.
- **Rollback testado em staging**: container Spring (imagem da tag `v_1.3`,
  buildada do `Dockerfile` antigo) sobe no **mesmo** banco `lal_stage` sem
  erro de schema e responde health/login — prova de que o rollback é troca
  de container, sem migração de dados.
- Conversão WebP em runtime exercitada no fluxo de criação de item com asset
  (E2E `audit`/`user` verdes) via `/usr/local/bin/cwebp` (`webpconv 1.0`).

## 5. Carga longa (adiada da Fase 10, decisão do usuário)

Sustentada ≥30 min e WS 500/1000 conexões **não** executadas nesta fase —
ficam para a janela de estabilização pós-cutover (Parte B), conforme
decisão registrada na Fase 10 ("primeiro a primeira opção..."). Nenhum
bloqueio técnico: harness e metodologia em `docs/benchmark/FASE-10-REPORT.md`.

## 6. Critérios de conclusão

- [x] Dockerfile final + scripts versionados + smoke (Parte A)
- [x] Staging local: E2E 14/14 + rollback testado no mesmo banco
- [ ] Backup pré-cutover + cutover no servidor (Parte B — usuário)
- [ ] Smoke pós-cutover em produção (health/login/WS/compra/e-mail/upload)
- [ ] Estabilização ≥1 semana com tag Spring retida
- [ ] Remoção da variante Spring do repo + readme/CHANGELOG finais (pós-estabilização)

## 7. Reexecução do build final

```bash
docker build -t letra-a-letra-api:2.0.0 .
scripts/start.sh 2.0.0
SMOKE_USER=... SMOKE_PASS=... scripts/smoke.sh
```
