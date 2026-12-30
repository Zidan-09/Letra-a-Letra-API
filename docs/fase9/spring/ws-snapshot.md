# Snapshot WS — spring

Gerado por `tools/snapshot.js` em 2026-12-29T23:49:13.997Z.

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
  - `{"application":{"games":0,"users":1,"usersOnline":0},"event":"METRICS","system":{"cpu":{"processUsage":0.007794695356865846,"systemUsage":0.27243458807218746},"health":"UP","memory":{"max":1073741824,"usage":8.984375,"used":96468992},"storage":{"free":153217040384,"total":498838007808,"usage":69.28521123374938,"used":345620967424},"uptime":20}}`
  - `{"application":{"games":0,"users":1,"usersOnline":0},"event":"METRICS","system":{"cpu":{"processUsage":0.004923232236663003,"systemUsage":0.23125273717339756},"health":"UP","memory":{"max":1073741824,"usage":8.984375,"used":96468992},"storage":{"free":153216974848,"total":498838007808,"usage":69.28522437148126,"used":345621032960},"uptime":21}}`
