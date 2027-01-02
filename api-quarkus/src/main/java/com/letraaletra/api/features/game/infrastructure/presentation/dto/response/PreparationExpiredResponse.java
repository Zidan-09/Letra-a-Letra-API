package com.letraaletra.api.features.game.infrastructure.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;

@JsonTypeName("PREPARATION_EXPIRED")
public record PreparationExpiredResponse(
        String gameId,
        String reason
) implements WsResponse {
}
