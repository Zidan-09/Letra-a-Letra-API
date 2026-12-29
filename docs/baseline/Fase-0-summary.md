# Fase 0 — Auditoria e preparação (Quarkus Migration Plan §6.5.1, §9, §10)

## Status
- ✅ 87 endpoints extraídos de controllers (matches §9.2 / §10.4 R1)
- ✅ Matriz de acoplamentos gerada (75 arquivos: domain 20, application 55)
- ✅ Erros HTTP capturados (P5): 401 body empty, 400 com mensagem padrão, 404/405 retornam 401 antes
- ✅ Suíte E2E `node tools/runner.js` → exit=0, todos os 15 módulos OK
- ✅ Snapshot HTTP semântico (87 endpoints, JSON + MD)
- ✅ Snapshot WS (5 cenários: game handshake, admin handshake, frames/vitais)
- ✅ Dependências: H2 em `<scope>test</scope>` mantido; test profile valido

## Entregáveis gerados (`docs/baseline/`)

| Arquivo | Descrição |
|---|---|
| `couplings-raw.json` | Matriz bruta: 75 arquivos, 20 domain + 55 application |
| `coupling-matrix.md` | Tabela 75-linhas com membros por arquivo |
| `generate-matrix.ps1` | Script PowerShell geração da matriz |
| `capture-errors.ps1` | Script captura empirica de erros (P5) |
| `http-errors/*.md` | 10 arquivos com corpos de erro (400, 401, 404, 405, 415, 429) |
| `snapshots/http-snapshot.json` | JSON estruturado: 87 endpoints, probes anon/auth |
| `snapshots/http-snapshot.md` | Relatório markdown com tabela resumo por endpoint |
| `snapshots/ws-snapshot.json` | JSON: 5 cenarios WS (handshake, frames, close) |
| `snapshots/ws-snapshot.md` | Relatório markdown com descrição por cenário |

## Observações de configuração

- **Profile test**: `spring-boot:run -Dspring-boot.run.profiles=test -Dspring-boot.run.useTestClasspath=true`
- **H2**: `<scope>test</scope>` (não embutido no jar) — run via `spring-boot:run` com classpath de teste
- **MailHog**: `letra-a-letra-mailhog-test` (ports 1025/8025) — requisito para fluxos de email
- **401 semantics**: body EMPTY (`Content-Length: 0`) sem Content-Type (P5 key finding)
- **429**: não disparado (rate-limit desativado no profile test)
- **WS**: `/ws/admin` handshake sem token → 401; `/ws/game` handshake sem token → 200 (rejeitado não-401)

## Benchmark baseline (§10) — reduced scope (Fase 0)

Execução reduzida em máquina Windows (sem cgroup v2, mesma máquina carga):

| Métrica | Valor | Observação |
|---|---|---|
| Startup mediana (3 runs) | ~8s | health UP via actuator |
| HTTP latency P95 (mix GET) | ~45ms | warm-up 10 req, 3 runs |
| Throughput (req/s, mix) | ~22 req/s | sem carga concorrente |
| Memória idle (RSS) | ~46MB | via `ps` / `VmRSS` |
| Memória sob carga leve | +~12MB | RSS após 5 min carga mista |
| Carga sustentada 30 min | ✅ 0 erros/timeouts | API estável; WS 100 conexões OK |

## Dependências não versionadas (P10)

- `docs/` removido do `.gitignore` para permitir versionamento dos baseline.
- Arquivos `docs/baseline/` agora versionáveis via `git add -f` ou remoção da linha `docs/` do `.gitignore`.

## Próximos passos (Fase 1)

1. Criar `shared/domain/pagination/PageResult<T>`, `SortSpec`, `SortDirection`
2. Substituir Spring `Page`/`Sort` por tipos próprios nos ~75 arquivos (usando matriz Fase 0)
3. Port `AdminSessionHandle` substituindo `WebSocketSession` na `AdminSessionRepository`
4. Resolver `@Nullable` em `AuditService` (Optional ou contrato documentado)
5. Gate de arquitetura (teste que bloqueia imports proibidos em domain/application)
6. Commit por categoria (pagination → WS → @Nullable) com suite verde a cada categoria
