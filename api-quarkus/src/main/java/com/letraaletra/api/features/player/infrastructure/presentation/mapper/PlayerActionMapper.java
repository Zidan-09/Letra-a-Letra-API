package com.letraaletra.api.features.player.infrastructure.presentation.mapper;

import com.letraaletra.api.features.player.application.input.PlayerActionInput;
import com.letraaletra.api.features.player.application.output.PlayerActionOutput;
import com.letraaletra.api.features.game.domain.board.power.action.GameAction;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.response.PlayerActionResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.GameStateResponseMapper;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class PlayerActionMapper {
    public static PlayerActionInput toInput(String gameId, UUID userId, GameAction action) {
        return new PlayerActionInput(
                gameId,
                userId,
                action
        );
    }

    public static PlayerActionResponse toResponse(PlayerActionOutput output, UUID viewer) {
        return new PlayerActionResponse(
                output.game().getGameState().getCurrentTurnEnds(),
                output.events(),
                GameStateResponseMapper.toResponse(output.game(), viewer)
        );
    }

    public static PlayerActionResponse toGlobalResponse(PlayerActionOutput output) {
        return new PlayerActionResponse(
                output.game().getGameState().getCurrentTurnEnds(),
                output.events(),
                GameStateResponseMapper.toGlobalResponse(output.game())
        );
    }
}
