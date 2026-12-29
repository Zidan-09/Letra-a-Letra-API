package com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code JoinRankingResponse} Spring.
 * Sem {@code implements WsResponse} ate a onda 5 (roteador/registry WS).
 */
@JsonTypeName("RANKING_GAME")
public record JoinRankingResponse(
        MatchmakingStatus status
) {
}
