package com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;
/**
 * Port Quarkus (Fase 7, onda 4) do {@code JoinMatchmakingResponse} Spring.
 * Sem {@code implements WsResponse} ate a onda 5 (roteador/registry WS).
 */
@JsonTypeName("MATCHMAKING_GAME")
public record JoinMatchmakingResponse(
        MatchmakingStatus status
) implements WsResponse {
}
