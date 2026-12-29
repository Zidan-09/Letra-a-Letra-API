package com.letraaletra.api.features.friend.infrastructure.websocket.broadcast;

import com.letraaletra.api.features.friend.application.port.FriendNotifier;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/**
 * Stub temporario de {@code FriendNotifier} ate a onda 5 (registry /ws/game
 * com {@code quarkus-websockets-next}): eventos de amizade nao sao
 * entregues, mesma forma do {@code NoopWsSessionCloser}. Substituir por
 * broadcast real (mesmos eventos do {@code FriendBroadcastService} Spring).
 */
@ApplicationScoped
public class NoopFriendNotifier implements FriendNotifier {

    @Override
    public void notifierUser(UUID userId) {
    }
}
