package com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code ExitMatchmakingGameWsRequest} Spring.
 * Sem {@code implements WsRequest} ate a onda 5 (roteador WS).
 */
@JsonTypeName("EXIT_MATCHMAKING")
public record ExitMatchmakingGameWsRequest() {

    public String getAudit() {
        return "exited of matchmaking queue";
    }
}
