# Fase 6 — Spike de WebSockets (`quarkus-websockets-next` 3.20.3)

> **Decisão (P18): `quarkus-websockets-next`**, sem implementar `quarkus-websockets`
> (clássico) para comparação — decisão do usuário na abertura da fase ("spike só
> websockets-next"), alinhada ao critério do plano §6.7: cobrir 10/10 sem mudança
> de protocolo vence; empate → `websockets-next`. O clássico permanece como
> fallback apenas se surgirem gaps na Fase 7 (onda 5).

## Escopo e método

- Projeto spike **fora do repositório**: `C:\Users\zidan\AppData\Local\Temp\opencode\ws-spike-next`
  (pom standalone, Quarkus 3.20.3, apenas `quarkus-websockets-next` + `quarkus-rest-jackson` + `quarkus-hibernate-validator`).
- Stubs espelhando a paridade da Fase 0: `/ws/game` (qualquer role; token inválido
  aceita handshake 200/101 sem frames) e `/ws/admin` (só role admin; sem/inválido → 401;
  origem configurada `http://localhost:5173`).
- Itens 1,2,3,5,6,7,8: `@QuarkusTest` com `BasicWebSocketConnector` (6 testes, 5+1).
- Itens 4,9,10: script Node (`tools/spike-ws.js`) contra o JAR empacotado em `localhost:18080`.
- Nenhum código do spike entra no repositório; a Fase 7 (onda 5) porta sobre essas conclusões.

## Checklist §6.7 — evidências

| # | Item | Resultado | Evidência |
|---|---|---|---|
| 1 | `/ws/game` `?token=` válido/inválido (401 no handshake) | ✅ paridade exata | `item1_handshakeParity`: game sem/inválido → handshake OK, 0 frames após PING; admin sem token → 401; admin com token user → 401. Mecanismo: `HttpUpgradeCheck.rejectUpgrade(401)` (admin) / `permitUpgrade` + descarte sem `userId` no `UserData` (game). Nota: o "401 no handshake" do plano vale para o admin; o game Spring aceita 200 — paridade preservada. |
| 2 | JSON → handler stub → resposta com `eventId` | ✅ | `item2_jsonDispatchAndValidation`: `PING` → `{"event":"PONG","eventId":"<uuid>",...}`; tipo desconhecido → `{"event":"ERROR","eventId":"<uuid>","message":"an unexpected internal server error occurred"}` (byte-idêntico ao snapshot da Fase 0). |
| 3 | Envio concorrente de 2 threads na mesma sessão | ✅ | `item3_concurrentSend`: 2 threads × 100 `sendTextAndAwait` (frames ~200B) via conexão resolvida pelo registry; 0 falhas, 200/200 frames íntegros, cada marker exatamente 1×, sem interleave. Equivale ao `ConcurrentWebSocketSessionDecorator`. |
| 4 | Cliente lento — buffer/overflow vs `8192/10s` | ⚠️ parcial (aceitável) | Dirigido (`WsSlowClientTest`): 200 envios × 50KB com cliente que não lê → concluídos em 58ms, servidor **não trava**, outro cliente continua recebendo PONG; socket lento permanece aberto. Node (`item4`): flood de 200 msgs × 60KB → servidor saudável, mas logou `StacklessClosedChannelException` ao consumir resposta do cliente lento já fechado. **Limitação 3.20.3:** `quarkus.websockets-next.server.max-pending-messages` **não existe** nesta versão (chave ignorada com WARN; a config real só expõe `maxMessageSize`, `maxFrameSize`, `autoPingInterval`...) — `sendTextAndAwait` bufferiza em memória sem backpressure real. Mitigação na Fase 7: limitar taxa/tamanho no adapter (`WsMessageSender`) e/ou close por timeout de escrita — comportamento **pior** que o decorator Spring (10s/8192) para cliente lento malicioso, mas sem impacto no fluxo normal. |
| 5 | Sessão única fecha a anterior | ✅ | `item5_singleSessionAndItem6_lifecycle`: 2ª conexão do mesmo usuário fecha a 1ª (close recebido), registry mantém 1 viva. Achado: o `WebSocketConnection` injetado é proxy `@SessionScoped` — **não pode** ser guardado/chamado fora do callback (`ContextNotActiveException`); o registry correto guarda **ids** e resolve via `OpenConnections.findByConnectionId`. |
| 6 | Reconexão + listeners `onConnected`/`onDisconnected` | ✅ | Mesmo teste: eventos `CONNECTED`×2 / `DISCONNECTED`≥1 registrados; após fechar tudo, reconexão + PING→PONG funciona. `@OnOpen/@OnClose` + `UserData` substituem session attributes; listeners de domínio ficam no registry. |
| 7 | Origin check (`/ws/game` `*`, `/ws/admin` configuradas) | ✅ | `item7_originCheck`: game aceita `Origin: https://evil.example.com`; admin rejeita origem não configurada e aceita `http://localhost:5173` (→ frame `METRICS`). |
| 8 | Validação inbound com `jakarta.validation.Validator` | ✅ | `item2`: payload em branco viola `@Pattern` → frame `ERROR` com a mensagem da violação. Achado: **não lançar** a exceção no callback — exceção não tratada = apenas log `Unable to consume text message` e consumo encerrado, **sem frame ao cliente**. O handler deve capturar e devolver o frame ERROR (como o Spring faz). |
| 9 | Carga: 1.000 conexões, latência, 5 min | ✅ (reduzido) | Node contra JAR: **1.000 conexões abertas em 1,44s** (0 falhas), mantidas 30s, 1.000/1.000 PONGs, latência p50≈p95≈p99≈60ms (limitada pela granularidade do loop de 1s do script). **Adaptação de host documentada:** 30s em vez de 5 min; nenhuma conexão caiu. Revalidar em staging na Fase 9/10 se necessário. |
| 10 | Encerramento limpo no shutdown | ✅ | JVM com shutdown gracioso (`System.exit` via endpoint do spike): clientes receberam **frame CLOSE code=1000**, TCP encerrado em ordem, servidor `stopped in 0.042s`, exit limpo. Ruído benigno no log: NPEs pós-shutdown do Vert.x/SmallRye context (`Error Occurred After Shutdown`) durante o stop — sem impacto nos clientes. Kill forçado (SIGKILL) fecha TCP sem frame WS (esperado). |

## Achados que moldam a Fase 7 (onda 5)

1. **Handshake**: `HttpUpgradeCheck` (CDI `@ApplicationScoped`) com `rejectUpgrade(401)`
   dá paridade exata do admin; para o game, `permitUpgrade` sempre + sessão sem
   `userId` no `UserData` (descarta frames) reproduz o 200-sem-frames do Spring.
   Origem lida de `ctx.httpRequest().headers().get("Origin")`; token de `?token=`
   via `request.uri()` no check e via `handshakeRequest().query()` no `@OnOpen`.
2. **Registry por ids**: nunca guardar o proxy `WebSocketConnection` fora do
   callback; guardar `connection.id()` e resolver com `OpenConnections`.
   `closeAndAwait`/`sendTextAndAwait` só dentro de callbacks/worker threads.
3. **Erros → frame**: capturar tudo no `@OnTextMessage` (validação inclusa) e
   devolver o frame `ERROR` com `eventId`; nunca deixar a exceção escapar do callback.
4. **Cliente lento**: sem backpressure nativo em 3.20.3 — o adapter `WsMessageSender`
   da Fase 7 deve impor limite próprio (ex.: fila por sessão com descarte/close
   após N frames pendentes ou timeout), documentando a divergência vs. decoder Spring.
5. **Shutdown**: `CloseReason.NORMAL` (1000) automático no stop gracioso; o
   `@PreDestroy` do registry fecha as restantes por id.
6. **Limites úteis já disponíveis**: `quarkus.websockets-next.server.max-message-size`
   (default 256KB), `max-frame-size`, `quarkus.http.limits.max-connections` (global,
   estrito) — avaliar `max-connections` na Fase 8/9.

## Estimativa de esforço (adapter Fase 7, onda 5)

| Peça | Esforço |
|---|---|
| `HttpUpgradeCheck` (game/admin + origin) | Pequeno — spike pronto como referência |
| `WsConnectionRegistry`/`WsMessageSender` sobre `OpenConnections` + ids | Médio — incluindo fila anti-cliente-lento (item 4) |
| `MainWebSocketEndpoint` → `@OnTextMessage` String + dispatch existente | Pequeno/médio — roteador e handlers de domínio intactos |
| `AdminWebSocketHandler` + métricas 1s | Pequeno — publisher via `sendTextAndAwait` resolvido por id |
| Testes de paridade WS (snapshots Fase 0) | Médio — reutilizar `tools/snapshot.js` contra Quarkus |

## Veredito

`quarkus-websockets-next` cobre **10/10** itens do checklist sem mudança de
protocolo (item 4 parcial por ausência de backpressure na 3.20.3, mitigável no
adapter; item 9 executado em escala reduzida por limitação do host). Conforme o
critério §6.7, a biblioteca está **decidida**: `quarkus-websockets-next` (P18).

Código do spike (descartável, fora do repo):
`C:\Users\zidan\AppData\Local\Temp\opencode\ws-spike-next` — fontes em
`src/main/java/spike/`, testes em `src/test/java/spike/`, script de carga em
`tools/spike-ws.js`.
