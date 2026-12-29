package com.letraaletra.api.features.ranking.infrastructure.presentation.mapper;

import com.letraaletra.api.features.ranking.application.input.ExitRankingQueueInput;

import java.util.UUID;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code ExitRankingMapper} Spring.
 */
public class ExitRankingMapper {

    private ExitRankingMapper() {
    }

    public static ExitRankingQueueInput toInput(UUID userId) {
        return new ExitRankingQueueInput(
                userId
        );
    }
}
