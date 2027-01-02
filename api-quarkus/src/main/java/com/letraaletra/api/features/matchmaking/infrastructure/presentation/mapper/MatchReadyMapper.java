package com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper;

import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.MatchReadyWsRequest;

import java.util.UUID;

public class MatchReadyMapper {
    public static MarkPlayerReadyInput toInput(MatchReadyWsRequest request, UUID userId) {
        return new MarkPlayerReadyInput(UUID.fromString(request.gameId()), userId);
    }
}
