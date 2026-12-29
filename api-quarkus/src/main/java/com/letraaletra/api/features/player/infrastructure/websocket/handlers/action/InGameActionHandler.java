package com.letraaletra.api.features.player.infrastructure.websocket.handlers.action;

import com.letraaletra.api.features.player.domain.HandlerResult;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.PlayerActionRequest;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

public interface InGameActionHandler<T extends PlayerActionRequest> {
    HandlerResult handle(T request, WsSessionContext session, String gameId);

    Class<T> getType();
}

