package com.letraaletra.api.shared.infrastructure.websocket.handlers;

import com.letraaletra.api.shared.infrastructure.presentation.dto.request.WsRequest;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

public interface RoomRequestHandler<T extends WsRequest> {
    void handle(T request, WsSessionContext session);

    Class<T> getType();
}
