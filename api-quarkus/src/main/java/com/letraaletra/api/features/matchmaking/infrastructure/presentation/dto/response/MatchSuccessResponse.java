package com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.game.GameStateResponse;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;

import java.time.Instant;

@JsonTypeName("MATCHMAKING_GAME")
public record MatchSuccessResponse(
        MatchmakingStatus status,
        Instant turnEndsAt,
        String gameId,
        Instant preparationDeadline,
        GameStateResponse data
) implements WsResponse {
}
