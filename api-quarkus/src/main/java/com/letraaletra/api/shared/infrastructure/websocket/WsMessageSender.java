package com.letraaletra.api.shared.infrastructure.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.websockets.next.Connection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.Collection;
import java.util.UUID;

/**
 * Port Quarkus (Fase 7, onda 5) do {@code WsMessageSender} Spring.
 * Buffer ilimitadro: {@code sendTextAndAwait} bloqueante (decisao onda 5);
 * o websockets-next 3.20.3 nao oferece max-pending-messages.
 */
@ApplicationScoped
public class WsMessageSender {

    private static final Logger logger = Logger.getLogger(WsMessageSender.class);

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Inject
    @jakarta.inject.Named("wsObjectMapper")
    ObjectMapper objectMapper;

    public void sendToSessions(Collection<String> sessionIds, Object payload) {
        final String json = encode(payload);
        if (json == null) return;

        for (String sessionId : sessionIds) {
            connectionRegistry.find(sessionId).ifPresent(connection -> send(connection, json));
        }
    }

    public void sendToUser(UUID userId, Object payload) {
        sendToUser(userId, payload, UUID.randomUUID());
    }

    public void sendToUser(UUID userId, Object payload, UUID eventId) {
        connectionRegistry.findByUserId(userId).ifPresent(connection -> {
            String json = encode(payload, eventId.toString());
            if (json != null) {
                send(connection, json);
            }
        });
    }

    private String encode(Object payload) {
        return encode(payload, UUID.randomUUID().toString());
    }

    private String encode(Object payload, String eventId) {
        try {
            ObjectNode message = (ObjectNode) objectMapper.valueToTree(payload);
            message.put("eventId", eventId);
            return objectMapper.writeValueAsString(message);
        } catch (Exception e) {
            logger.warnf(e, "Error serializing broadcast message: %s", e.getMessage());
            return null;
        }
    }

    private void send(Connection connection, String json) {
        if (connection == null || connection.isClosed()) return;
        try {
            connection.sendTextAndAwait(json);
        } catch (Exception e) {
            logger.warnf(e, "Error sending message to %s: %s", connection.id(), e.getMessage());
        }
    }
}
