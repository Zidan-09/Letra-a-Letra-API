package com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.features.ranking.domain.RankingMessages;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code ExitRankingResponse} Spring.
 * Sem {@code implements WsResponse} ate a onda 5 (roteador/registry WS).
 */
@JsonTypeName("EXIT_RANKING")
public record ExitRankingResponse(
        RankingMessages message
) {
}
