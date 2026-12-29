# Snapshot WS — baseline Spring (Fase 0)

Gerado por `tools/snapshot.js` em 2026-12-29T15:08:39.521Z.

## game — handshake sem token

- URL: `ws://localhost:8080/ws/game`
- Handshake: 200
- Frames recebidos: 0

## game — handshake token inválido

- URL: `ws://localhost:8080/ws/game?token=<token>`
- Handshake: 200
- Frames recebidos: 0

## game — sessão válida + tipo desconhecido

- URL: `ws://localhost:8080/ws/game?token=<token>`
- Handshake: 101
- Close: code=1000 reason=``
- Frames recebidos: 1
  - `{"event":"ERROR","eventId":"<uuid>","message":"an unexpected internal server error occurred"}`

## admin — handshake sem token

- URL: `ws://localhost:8080/ws/admin`
- Handshake: 401
- Frames recebidos: 0

## admin — sessão válida + tipo desconhecido

- URL: `ws://localhost:8080/ws/admin?token=<token>`
- Handshake: 101
- Frames recebidos: 2
  - `{"application":{"games":0,"users":28,"usersOnline":0},"event":"METRICS","system":{"cpu":{"processUsage":0.001948201699485231,"systemUsage":0.02098724864173951},"health":"UP","memory":{"max":1073741824,"usage":4.296875,"used":46137344},"storage":{"free":154663636992,"total":498838007808,"usage":68.99521797233838,"used":344174370816},"uptime":1330}}`
  - `{"application":{"games":0,"users":28,"usersOnline":0},"event":"METRICS","system":{"cpu":{"processUsage":0.014597498070732372,"systemUsage":0.0888318367126758},"health":"UP","memory":{"max":1073741824,"usage":4.296875,"used":46137344},"storage":{"free":154663636992,"total":498838007808,"usage":68.99521797233838,"used":344174370816},"uptime":1331}}`
