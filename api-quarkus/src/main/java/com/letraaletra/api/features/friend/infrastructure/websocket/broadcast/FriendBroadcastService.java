package com.letraaletra.api.features.friend.infrastructure.websocket.broadcast;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.letraaletra.api.features.friend.application.port.FriendNotifier;
import com.letraaletra.api.features.friend.infrastructure.presentation.dto.response.FriendRequestEvent;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;
import io.quarkus.websockets.next.Connection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.UUID;

/** Port Quarkus (Fase 7, onda 5) do {@code FriendBroadcastService} Spring (sem eventId, apos commit). */
@ApplicationScoped
public class FriendBroadcastService implements FriendNotifier {

    private static final Logger logger = Logger.getLogger(FriendBroadcastService.class);

    @Inject
    WsConnectionRegistry connectionRegistry;

    @Inject
    @jakarta.inject.Named("wsObjectMapper")
    ObjectMapper objectMapper;

    @Inject
    AfterCommitRunner afterCommitRunner;

    @Override
    public void notifierUser(UUID userId) {
        dispatchAfterCommit(userId, "RECEIVE_FRIEND_REQUEST");
    }

    @Override
    public void notifyFriendshipAccepted(UUID userId) {
        dispatchAfterCommit(userId, "FRIEND_REQUEST_ACCEPTED");
    }

    @Override
    public void notifyFriendshipDeclined(UUID userId) {
        dispatchAfterCommit(userId, "FRIEND_REQUEST_DECLINED");
    }

    @Override
    public void notifyFriendshipRemoved(UUID userId) {
        dispatchAfterCommit(userId, "FRIENDSHIP_REMOVED");
    }

    @Override
    public void notifyFriendshipCancelled(UUID userId) {
        dispatchAfterCommit(userId, "FRIEND_REQUEST_CANCELLED");
    }

    private void dispatchAfterCommit(UUID userId, String event) {
        if (userId == null) {
            return;
        }

        afterCommitRunner.run(() -> sendEvent(userId, event));
    }

    private void sendEvent(UUID userId, String event) {
        connectionRegistry.findByUserId(userId).ifPresent(session -> {
            try {
                String json = objectMapper.writeValueAsString(new FriendRequestEvent(event));
                send(session, json);
            } catch (Exception e) {
                logger.warnf(e, "Error serializing %s message for user %s", event, userId);
            }
        });
    }

    private void send(Connection session, String json) {
        if (session == null || session.isClosed()) return;

        try {
            session.sendTextAndAwait(json);
        } catch (Exception e) {
            logger.warnf(e, "Error sending message to %s: %s", session.id(), e.getMessage());
        }
    }
}
