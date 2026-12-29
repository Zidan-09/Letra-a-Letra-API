package com.letraaletra.api.features.player.infrastructure.websocket;

import com.letraaletra.api.features.player.application.port.PlayerNotifier;
import com.letraaletra.api.shared.infrastructure.websocket.WsMessageSender;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.UUID;

/** Port Quarkus (Fase 7, onda 5) do {@code WsPlayerNotifier} Spring. */
@ApplicationScoped
public class WsPlayerNotifier implements PlayerNotifier {

    @Inject
    WsMessageSender messageSender;

    @Override
    public void notifyAll(Collection<String> socketIds, Object dto) {
        messageSender.sendToSessions(socketIds, dto);
    }

    @Override
    public void notifyUser(UUID userId, Object dto) {
        messageSender.sendToUser(userId, dto);
    }

    @Override
    public void notifyUser(UUID userId, Object dto, UUID eventId) {
        messageSender.sendToUser(userId, dto, eventId);
    }
}
