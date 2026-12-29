package com.letraaletra.api.features.player.infrastructure.websocket.handlers.roomrequest;

import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.PlayerActionWsRequest;
import com.letraaletra.api.features.player.infrastructure.websocket.dispatcher.PlayerActionRequestDispatcher;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

@ApplicationScoped
public class PlayerActionHandler implements RoomRequestHandler<PlayerActionWsRequest> {
    @Inject
    PlayerActionRequestDispatcher dispatcher;

    public PlayerActionHandler(
            PlayerActionRequestDispatcher dispatcher
    ) {
        this.dispatcher = dispatcher;
    }

    @Override
    public void handle(PlayerActionWsRequest request, WsSessionContext session) {
        dispatcher.dispatch(request.gameId(), request.action(), session);
    }

    @Override
    public Class<PlayerActionWsRequest> getType() {
        return PlayerActionWsRequest.class;
    }
}

