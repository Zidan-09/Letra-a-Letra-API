# Fase 0 - Matriz de acoplamentos do nucleo (secao 6.5.1)

> Gerado em 29/12/2026 por varredura de `src/main/java` nos caminhos `**/domain/**` e `**/application/**`.
> Total: **75 arquivos** (domain 20 - application 55). Corresponde a auditoria do plano (secao 1.1).

## Resumo por tipo de vazamento

| Vazamento | Arquivos |
|---|---|
| org.springframework.data.domain.Page<T> | 46 |
| org.springframework.data.domain.Sort | 39 |
| `org.springframework.web.socket.WebSocketSession` | 1 (`features/admin/application/port/AdminSessionRepository`) |
| `jakarta.annotation.Nullable` | 1 (`shared/application/port/AuditService`) |

## Membros de Page/Sort chamados no nucleo (uniao)

```text
getContent, isEmpty, map, stream
```

> Observacao: mappers de infrastructure tambem chamam getNumber/getSize/getTotalElements/getTotalPages/getSort,
> mas ficam fora do nucleo e fazem o mapeamento PageResult x Page na Fase 1.

## Matriz arquivo a arquivo

| # | Camada | Arquivo | Tipos usados | Imports proibidos | Membros chamados |
|---|---|---|---|---|---|
| 1 | application | `shared/application/port/AuditService.java` | @Nullable | `jakarta.annotation.Nullable` |  |
| 2 | application | `features/admin/application/output/GetAdminsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 3 | application | `features/audit/application/output/GetAuditEventsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 4 | application | `features/friend/application/output/GetFriendListOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 5 | application | `features/game/application/output/FindActiveGameByRoomNameOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 6 | application | `features/game/application/output/GetActiveGamesOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 7 | application | `features/game/application/output/GetGamesOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 8 | application | `features/game/application/output/GetPublicGamesOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 9 | application | `features/game/application/port/GameQueryService.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 10 | application | `features/game/application/usecase/FindActiveGameByRoomNameUseCase.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 11 | application | `features/game/application/usecase/GetActiveGamesUseCase.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 12 | application | `features/game/application/usecase/GetPublicGamesUseCase.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 13 | application | `features/items/application/output/ListItemsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 14 | application | `features/levels/application/output/GetLevelsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 15 | application | `features/offers/application/output/GetOffersOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 16 | application | `features/ticket/application/output/FindTicketsByUserUsernameOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 17 | application | `features/ticket/application/output/GetMyTicketsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 18 | application | `features/ticket/application/output/GetTicketsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 19 | application | `features/transaction/application/output/FindTransactionsByUserOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 20 | application | `features/transaction/application/output/FindTransactionsByUserUsernameOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 21 | application | `features/transaction/application/output/GetTransactionsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 22 | application | `features/user/application/output/FindUserByUsernameOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 23 | application | `features/user/application/output/GetMyTransactionsOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 24 | application | `features/user/application/output/GetUsersOutput.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 25 | application | `features/admin/application/usecase/GetAdminsUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 26 | application | `features/friend/application/usecase/GetFriendListUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` | getContent, isEmpty, map, stream |
| 27 | application | `features/game/application/usecase/GetGamesUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 28 | application | `features/items/application/usecase/ListItemsUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 29 | application | `features/levels/application/usecase/GetLevelsUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 30 | application | `features/offers/application/usecase/GetOffersUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 31 | application | `features/transaction/application/usecase/FindTransactionByUserUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 32 | application | `features/transaction/application/usecase/FindTransactionsByUserUsernameUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 33 | application | `features/transaction/application/usecase/GetTransactionsUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 34 | application | `features/user/application/usecase/FindUserByUsernameUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` | getContent, map, stream |
| 35 | application | `features/user/application/usecase/GetMyTransactionsUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` |  |
| 36 | application | `features/user/application/usecase/GetUsersUseCase.java` | Page<T> + Sort | `org.springframework.data.domain.Page` | getContent, map, stream |
| 37 | application | `features/admin/application/input/GetAdminsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 38 | application | `features/friend/application/input/GetFriendListInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 39 | application | `features/game/application/input/FindActiveGameByRoomNameInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 40 | application | `features/game/application/input/GetActiveGamesInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 41 | application | `features/game/application/input/GetGamesInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 42 | application | `features/game/application/input/GetPublicGamesInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 43 | application | `features/items/application/input/ListItemsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 44 | application | `features/levels/application/input/GetLevelsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 45 | application | `features/offers/application/input/GetOffersInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 46 | application | `features/ticket/application/input/FindTicketsByUserUsernameInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 47 | application | `features/ticket/application/input/GetMyTicketsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 48 | application | `features/ticket/application/input/GetTicketsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 49 | application | `features/transaction/application/input/FindTransactionsByUserInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 50 | application | `features/transaction/application/input/FindTransactionsByUserUsernameInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 51 | application | `features/transaction/application/input/GetTransactionsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 52 | application | `features/user/application/input/FindUserByUsernameInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 53 | application | `features/user/application/input/GetMyTransactionsInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 54 | application | `features/user/application/input/GetUsersInput.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 55 | application | `features/admin/application/port/AdminSessionRepository.java` | WebSocketSession | `org.springframework.web.socket.WebSocketSession` |  |
| 56 | domain | `features/admin/domain/repository/GetAdmins.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 57 | domain | `features/audit/domain/repository/FindAuditEvents.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 58 | domain | `features/friend/domain/repository/GetFriends.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 59 | domain | `features/game/domain/repository/GetGames.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 60 | domain | `features/items/domain/repository/ItemRepository.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 61 | domain | `features/levels/domain/repository/GetLevels.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 62 | domain | `features/offers/domain/repository/GetOffers.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 63 | domain | `features/ticket/domain/repository/SearchTickets.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 64 | domain | `features/transaction/domain/repository/GetTransactions.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 65 | domain | `features/user/domain/repository/GetUsers.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 66 | domain | `features/user/domain/repository/SearchUser.java` | Page<T> | `org.springframework.data.domain.Page` |  |
| 67 | domain | `features/admin/domain/AdminsPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 68 | domain | `features/friend/domain/FriendsPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 69 | domain | `features/game/domain/GamesPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 70 | domain | `features/items/domain/catalog/ItemsPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 71 | domain | `features/levels/domain/LevelsPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 72 | domain | `features/offers/domain/OffersPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 73 | domain | `features/ticket/domain/TicketsPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 74 | domain | `features/transaction/domain/TransactionsPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
| 75 | domain | `features/user/domain/UsersPage.java` | Sort | `org.springframework.data.domain.Sort` |  |
