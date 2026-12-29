package com.letraaletra.api.shared.infrastructure.websocket;

public interface WsLifecycleListener {
    void onConnected(WsSessionContext session);

    void onDisconnected(WsSessionContext session);
}
