package com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper;

import com.letraaletra.api.features.game.domain.state.GameMode;
import com.letraaletra.api.features.matchmaking.application.input.JoinMatchmakingInput;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingStatus;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response.JoinMatchmakingResponse;
import com.letraaletra.api.features.queue.domain.OnlineUser;

import java.util.UUID;

/**
 * Port Quarkus (Fase 7, onda 4) do {@code JoinMatchmakingMapper} Spring.
 */
public class JoinMatchmakingMapper {

    private JoinMatchmakingMapper() {
    }

    public static JoinMatchmakingInput toInput(UUID user, String session, GameMode gameMode) {
        OnlineUser onlineUser = new OnlineUser(user, session);

        return new JoinMatchmakingInput(onlineUser, gameMode);
    }

    public static JoinMatchmakingResponse toResponse() {
        return new JoinMatchmakingResponse(
                MatchmakingStatus.SEARCHING
        );
    }
}
