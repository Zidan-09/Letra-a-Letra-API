package com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper;

import com.letraaletra.api.features.matchmaking.application.input.ExitMatchmakingQueueInput;

import java.util.UUID;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code ExitMatchmakingMapper} Spring.
 */
public class ExitMatchmakingMapper {

    private ExitMatchmakingMapper() {
    }

    public static ExitMatchmakingQueueInput toInput(UUID userId) {
        return new ExitMatchmakingQueueInput(
                userId
        );
    }
}
