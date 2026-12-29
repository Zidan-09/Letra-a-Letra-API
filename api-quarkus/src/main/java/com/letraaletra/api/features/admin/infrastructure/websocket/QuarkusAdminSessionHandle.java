package com.letraaletra.api.features.admin.infrastructure.websocket;

import com.letraaletra.api.features.admin.application.port.AdminSessionHandle;
import io.quarkus.websockets.next.Connection;
import io.quarkus.websockets.next.OpenConnections;
import io.quarkus.websockets.next.UserData;

import java.util.HashMap;
import java.util.Map;

/**
 * Handle de sessao admin do canal {@code /ws/admin} (Fase 8), equivalente
 * ao {@code SpringAdminSessionHandle} sobre o websockets-next.
 *
 * <p>Mesma restricao da Fase 6: o proxy {@code @SessionScoped} nao pode
 * ser guardado/chamado fora do callback; o handle guarda apenas ids e
 * resolve a conexao viva via {@link OpenConnections} (injetado no
 * endpoint e passado aqui). {@code getId()} devolve o id da conexao,
 * como no {@code WebSocketSession} Spring.
 */
public final class QuarkusAdminSessionHandle implements AdminSessionHandle {

    public static final UserData.TypedKey<String> ADMIN_ID_KEY = UserData.TypedKey.forString("adminId");

    private final String connectionId;
    private final String adminId;
    private final OpenConnections openConnections;

    public QuarkusAdminSessionHandle(String connectionId, String adminId, OpenConnections openConnections) {
        this.connectionId = connectionId;
        this.adminId = adminId;
        this.openConnections = openConnections;
    }

    public static QuarkusAdminSessionHandle of(Connection connection, OpenConnections openConnections) {
        String adminId = connection.userData().get(ADMIN_ID_KEY);
        return new QuarkusAdminSessionHandle(connection.id(), adminId, openConnections);
    }

    @Override
    public String getId() {
        return connectionId;
    }

    @Override
    public Map<String, Object> getAttributes() {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("adminId", adminId);
        return attributes;
    }

    public String getAdminId() {
        return adminId;
    }

    @Override
    public boolean isOpen() {
        if (openConnections == null) {
            return true;
        }
        return openConnections.findByConnectionId(connectionId)
                .filter(c -> !c.isClosed())
                .isPresent();
    }

    @Override
    public void sendText(String text) {
        if (openConnections == null) {
            return;
        }
        openConnections.findByConnectionId(connectionId)
                .filter(c -> !c.isClosed())
                .ifPresent(c -> c.sendTextAndAwait(text));
    }

    @Override
    public void close() {
        if (openConnections == null) {
            return;
        }
        openConnections.findByConnectionId(connectionId)
                .filter(c -> !c.isClosed())
                .ifPresent(c -> c.closeAndAwait());
    }
}
