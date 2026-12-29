package com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.shared.infrastructure.presentation.dto.request.WsRequest;
/**
 * Port Quarkus (Fase 7, onda 4) do {@code JoinRankingGameWsRequest} Spring.
 * Sem {@code implements WsRequest} ate a onda 5 (roteador WS).
 */
@JsonTypeName("RANKING_GAME")
public record JoinRankingGameWsRequest() implements WsRequest {

    @Override
    public String getAudit() {
        return "joined in ranking queue";
    }
}
