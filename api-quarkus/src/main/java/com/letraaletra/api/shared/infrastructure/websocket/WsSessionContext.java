package com.letraaletra.api.shared.infrastructure.websocket;

import io.quarkus.websockets.next.Connection;
import io.quarkus.websockets.next.UserData;

import java.util.UUID;

/**
 * Sessao Quarkus do canal /ws/game: encapsula a {@link Connection} do
 * websockets-next expondo userId + connectionId (substitui os
 * session attributes / id do WebSocketSession Spring).
 * Materializada por callback a partir do proxy @SessionScoped.
 */
public final class WsSessionContext {

    public static final UserData.TypedKey<String> USER_ID_KEY = UserData.TypedKey.forString("userId");

    private final String id;
    private final String userId;

    public WsSessionContext(String id, String userId) {
        this.id = id;
        this.userId = userId;
    }

    public static WsSessionContext of(Connection connection) {
        return new WsSessionContext(connection.id(), userIdOf(connection));
    }

    public static String userIdOf(Connection connection) {
        if (connection == null) {
            return null;
        }
        return connection.userData().get(USER_ID_KEY);
    }

    public String getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public UUID getUserIdUuid() {
        return userId == null ? null : UUID.fromString(userId);
    }
}
