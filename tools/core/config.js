// Destino dos testes E2E (tools/runner.js).
// Default: API local (CI e dev). Para rodar contra outro ambiente, defina:
//   API_BASE_URL=https://...   API_WS_URL=wss://.../ws/game?token=
const endpoint = process.env.API_BASE_URL ?? "http://localhost:8080";
const websocket =
    process.env.API_WS_URL ?? "ws://localhost:8080/ws/game?token=";

export { endpoint, websocket };
