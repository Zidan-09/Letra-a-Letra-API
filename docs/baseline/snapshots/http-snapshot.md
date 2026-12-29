# Snapshot HTTP semântico — baseline Spring (Fase 0)

Gerado por `tools/snapshot.js` em 2026-12-29T15:08:39.520Z — API http://localhost:8080 (profile test, H2 em memória).

Cada endpoint é sondado duas vezes: **anon** (sem `Authorization`) e **auth** (Bearer do usuário snapshot; endpoints `/admin` usam o super-admin).
Corpos são normalizados (UUID → `<uuid>`, timestamps → `<timestamp>`) e ordenados por chave; `bodySchema` resume a estrutura.

## /admin

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/admin` | 401 | 200 | `application/json` |
| POST | `/admin` | 401 | 400 | `application/json` |
| DELETE | `/admin/1` | 401 | 400 | `application/json` |
| PUT | `/admin/1` | 401 | 400 | `application/json` |
| PATCH | `/admin/activate` | 400 | 400 | `application/json` |
| GET | `/admin/audit` | 401 | 403 | `application/json` |
| GET | `/admin/audit/resource/1/1` | 401 | 403 | `application/json` |
| GET | `/admin/audit/user/1` | 401 | 400 | `application/json` |
| POST | `/admin/auth` | 400 | 400 | `application/json` |
| POST | `/admin/auth/forgot-password` | 400 | 400 | `application/json` |
| POST | `/admin/auth/reset-password` | 400 | 400 | `application/json` |
| POST | `/admin/auth/verify-reset-token` | 400 | 400 | `application/json` |
| GET | `/admin/email/1` | 401 | 404 | `application/json` |
| GET | `/admin/items` | 401 | 403 | `application/json` |
| POST | `/admin/items` | 401 | 415 | `application/json` |
| DELETE | `/admin/items/1` | 401 | 400 | `application/json` |
| GET | `/admin/items/1` | 401 | 400 | `application/json` |
| PUT | `/admin/items/1` | 401 | 415 | `application/json` |
| PATCH | `/admin/items/1/disable` | 401 | 400 | `application/json` |
| PATCH | `/admin/items/1/enable` | 401 | 400 | `application/json` |
| GET | `/admin/logs/admin` | 401 | 403 | `application/json` |
| GET | `/admin/logs/admin/1` | 401 | 403 | `application/json` |
| GET | `/admin/logs/game` | 401 | 403 | `application/json` |
| GET | `/admin/logs/game/1` | 401 | 403 | `application/json` |
| GET | `/admin/logs/game/1/1` | 401 | 403 | `application/json` |
| GET | `/admin/logs/game/1/1/1` | 401 | 403 | `application/json` |
| GET | `/admin/logs/game/untracked` | 401 | 403 | `application/json` |
| GET | `/admin/logs/game/untracked/1` | 401 | 403 | `application/json` |
| GET | `/admin/me` | 401 | 200 | `application/json` |
| GET | `/admin/ticket` | 401 | 403 | `application/json` |
| PATCH | `/admin/ticket/1/resolve` | 401 | 400 | `application/json` |
| GET | `/admin/ticket/user/username/snapshooter` | 401 | 403 | `application/json` |

## /friend

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/friend` | 401 | 200 | `application/json` |
| PATCH | `/friend/accept` | 401 | 400 | `application/json` |
| PATCH | `/friend/cancel` | 401 | 400 | `application/json` |
| GET | `/friend/pending` | 401 | 200 | `application/json` |
| GET | `/friend/pending/sent` | 401 | 200 | `application/json` |
| PATCH | `/friend/reject` | 401 | 400 | `application/json` |
| PATCH | `/friend/remove` | 401 | 400 | `application/json` |
| POST | `/friend/request` | 401 | 400 | `application/json` |

## /game

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/game` | 401 | 403 | `application/json` |
| GET | `/game/active` | 401 | 403 | `application/json` |
| GET | `/game/active/room-name/1` | 401 | 200 | `application/json` |
| GET | `/game/code/SNAP` | 401 | 404 | `application/json` |
| GET | `/game/public` | 401 | 200 | `application/json` |

## /level

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/level` | 401 | 200 | `application/json` |
| POST | `/level` | 401 | 400 | `application/json` |
| GET | `/level/1` | 401 | 400 | `application/json` |
| PUT | `/level/1` | 401 | 400 | `application/json` |
| GET | `/level/value/1` | 401 | 404 | `application/json` |

## /offer

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/offer` | 401 | 200 | `application/json` |
| POST | `/offer` | 401 | 400 | `application/json` |
| DELETE | `/offer/1` | 401 | 400 | `application/json` |
| GET | `/offer/1` | 401 | 400 | `application/json` |
| PATCH | `/offer/disable/1` | 401 | 400 | `application/json` |
| PATCH | `/offer/enable/1` | 401 | 400 | `application/json` |

## /shop

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/shop/offers` | 401 | 200 | `application/json` |
| POST | `/shop/offers/1/buy` | 401 | 400 | `application/json` |

## /ticket

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| POST | `/ticket` | 401 | 400 | `application/json` |
| GET | `/ticket/1` | 401 | 400 | `application/json` |
| GET | `/ticket/my` | 401 | 200 | `application/json` |

## /transaction

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/transaction` | 401 | 403 | `application/json` |
| GET | `/transaction/1` | 401 | 400 | `application/json` |
| GET | `/transaction/user/1` | 401 | 400 | `application/json` |
| GET | `/transaction/user/username/snapshooter` | 401 | 403 | `application/json` |

## /user

| Método | Path | anon | auth | Content-Type (auth) |
|---|---|---|---|---|
| GET | `/user` | 401 | 200 | `application/json` |
| POST | `/user` | 400 | 400 | `application/json` |
| PATCH | `/user/1/ban` | 401 | 400 | `application/json` |
| PATCH | `/user/1/grant-reward` | 401 | 400 | `application/json` |
| GET | `/user/1/items` | 401 | 400 | `application/json` |
| PATCH | `/user/1/unban` | 401 | 400 | `application/json` |
| PATCH | `/user/1/wallet/revoke` | 401 | 400 | `application/json` |
| POST | `/user/auth` | 400 | 400 | `application/json` |
| POST | `/user/auth/forgot-password` | 400 | 400 | `application/json` |
| POST | `/user/auth/google` | 400 | 400 | `application/json` |
| POST | `/user/auth/logout` | 500 | 204 | `application/json` |
| POST | `/user/auth/refresh` | 400 | 400 | `application/json` |
| POST | `/user/auth/reset-password` | 400 | 400 | `application/json` |
| POST | `/user/auth/verify-reset-code` | 400 | 400 | `application/json` |
| GET | `/user/items` | 401 | 200 | `application/json` |
| DELETE | `/user/items/1` | 401 | 400 | `application/json` |
| POST | `/user/items/1/consume` | 401 | 400 | `application/json` |
| POST | `/user/items/1/equip` | 401 | 400 | `application/json` |
| GET | `/user/me` | 401 | 200 | `application/json` |
| PATCH | `/user/nickname` | 401 | 400 | `application/json` |
| GET | `/user/transactions` | 401 | 200 | `application/json` |
| GET | `/user/username/snapshooter` | 401 | 200 | `application/json` |

Total: **87 endpoints**.