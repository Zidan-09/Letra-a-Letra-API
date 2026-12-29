package com.letraaletra.api.features.ranking.infrastructure.presentation.mapper;

import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.features.queue.domain.OnlineUser;
import com.letraaletra.api.features.ranking.application.input.JoinRankingInput;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response.JoinRankingResponse;

import java.util.UUID;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code JoinRankingMapper} Spring.
 */
public class JoinRankingMapper {

    private JoinRankingMapper() {
    }

    public static JoinRankingInput toInput(UUID user, String session) {
        return new JoinRankingInput(
                new OnlineUser(user, session)
        );
    }

    public static JoinRankingResponse toResponse() {
        return new JoinRankingResponse(
                MatchmakingStatus.SEARCHING
        );
    }
}
