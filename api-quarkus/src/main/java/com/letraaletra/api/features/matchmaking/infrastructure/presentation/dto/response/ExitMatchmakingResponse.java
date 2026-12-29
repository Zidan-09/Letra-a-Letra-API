package com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingMessages;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code ExitMatchmakingResponse} Spring.
 * Sem {@code implements WsResponse} ate a onda 5 (roteador/registry WS).
 */
@JsonTypeName("EXIT_MATCHMAKING")
public record ExitMatchmakingResponse(
        MatchmakingMessages message
) {
}
