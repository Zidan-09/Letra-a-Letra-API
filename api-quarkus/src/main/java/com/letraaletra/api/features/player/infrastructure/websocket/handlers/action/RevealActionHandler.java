package com.letraaletra.api.features.player.infrastructure.websocket.handlers.action;

import com.letraaletra.api.features.player.application.input.PlayerActionInput;
import com.letraaletra.api.features.player.application.output.PlayerActionOutput;
import com.letraaletra.api.features.game.domain.board.power.action.GameAction;
import com.letraaletra.api.features.game.domain.board.power.action.RevealCellAction;
import com.letraaletra.api.features.game.domain.board.position.Position;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.RevealActionRequest;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class RevealActionHandler extends AbstractPlayerActionHandler<RevealActionRequest> {

    @Override
    protected GameAction createAction(RevealActionRequest request) {
        return new RevealCellAction(
                new Position(request.position().x(), request.position().y())
        );
    }

    @Override
    public Class<RevealActionRequest> getType() {
        return RevealActionRequest.class;
    }
}
