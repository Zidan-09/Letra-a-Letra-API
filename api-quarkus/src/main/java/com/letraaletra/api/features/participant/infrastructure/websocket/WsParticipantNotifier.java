package com.letraaletra.api.features.participant.infrastructure.websocket;

import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.shared.infrastructure.websocket.WsMessageSender;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.UUID;

/** Port Quarkus (Fase 7, onda 5) do {@code WsParticipantNotifier} Spring. */
@ApplicationScoped
public class WsParticipantNotifier implements ParticipantNotifier {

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
}
