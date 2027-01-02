package com.letraaletra.api.shared.infrastructure.websocket;

import io.quarkus.websockets.next.Connection;

import java.util.Optional;
import java.util.UUID;

public interface WsConnectionRegistry {
    void save(WsSessionContext session);

    Optional<Connection> findByUserId(UUID userId);

    Optional<Connection> find(String sessionId);

    void remove(WsSessionContext session);

    long playersOnline();

    boolean isOnline(UUID userID);
}
