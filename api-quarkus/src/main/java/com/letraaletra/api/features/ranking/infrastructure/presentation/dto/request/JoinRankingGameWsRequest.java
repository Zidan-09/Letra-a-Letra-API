package com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code JoinRankingGameWsRequest} Spring.
 * Sem {@code implements WsRequest} ate a onda 5 (roteador WS).
 */
@JsonTypeName("RANKING_GAME")
public record JoinRankingGameWsRequest() {

    public String getAudit() {
        return "joined in ranking queue";
    }
}
