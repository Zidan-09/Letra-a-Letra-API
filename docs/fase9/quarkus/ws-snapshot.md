# Snapshot WS — quarkus

Gerado por `tools/snapshot.js` em 2026-12-29T23:50:34.430Z.

## game — handshake sem token

- URL: `ws://localhost:8080/ws/game`
- Handshake: 101
- Close: code=1000 reason=``
- Frames recebidos: 0

## game — handshake token inválido

- URL: `ws://localhost:8080/ws/game?token=<token>`
- Handshake: 101
- Close: code=1000 reason=``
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
  - `{"application":{"games":0,"users":1,"usersOnline":0},"event":"METRICS","system":{"cpu":{"processUsage":0.0028852667979586675,"systemUsage":0.21544223002875373},"health":"UP","memory":{"max":4060086272,"usage":3.2525517231176706,"used":132056406},"storage":{"free":153213755392,"total":498838007808,"usage":69.28586976256005,"used":345624252416},"uptime":17}}`
  - `{"application":{"games":0,"users":1,"usersOnline":0},"event":"METRICS","system":{"cpu":{"processUsage":0.004890275059741165,"systemUsage":0.2161853555269445},"health":"UP","memory":{"max":4060086272,"usage":3.2525517231176706,"used":132056406},"storage":{"free":153213755392,"total":498838007808,"usage":69.28586976256005,"used":345624252416},"uptime":18}}`
