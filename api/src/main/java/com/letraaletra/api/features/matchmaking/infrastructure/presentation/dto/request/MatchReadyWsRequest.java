package com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.letraaletra.api.shared.infrastructure.presentation.dto.request.WsRequest;
import jakarta.validation.constraints.NotBlank;

@JsonTypeName("READY")
public record MatchReadyWsRequest(
        @NotBlank
        String gameId
) implements WsRequest {
    @Override
    public String getAudit() {
        return "confirmed match preparation";
    }
}
