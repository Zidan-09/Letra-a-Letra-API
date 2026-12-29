package com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code ExitRankingGameWsRequest} Spring.
 * Sem {@code implements WsRequest} ate a onda 5 (roteador WS).
 */
@JsonTypeName("EXIT_RANKING")
public record ExitRankingGameWsRequest() {

    public String getAudit() {
        return "exited from ranking queue";
    }
}
