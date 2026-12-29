package com.letraaletra.api.features.participant.infrastructure.websocket.handlers;

import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.participant.application.input.ReconnectParticipantInput;
import com.letraaletra.api.features.participant.application.output.ReconnectParticipantOutput;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.ReconnectParticipantResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.mapper.ReconnectParticipantMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.domain.DomainException;
import com.letraaletra.api.shared.infrastructure.websocket.WsLifecycleListener;
import lombok.extern.slf4j.Slf4j;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
@Slf4j
public class ParticipantReconnectListener implements WsLifecycleListener {
    @Inject
    UseCase<ReconnectParticipantInput, Optional<ReconnectParticipantOutput>> useCase;
    @Inject
    ParticipantNotifier participantNotifier;

    @Override
    public void onConnected(WsSessionContext session) {
        String userId = session.getUserId();

        if (userId == null) {
            log.warn("ParticipantReconnectListener.onConnected without userId, session={}", session.getId());
            return;
        }

        try {
            ReconnectParticipantInput command = ReconnectParticipantMapper.toInput(userId, session.getId());

            Optional<ReconnectParticipantOutput> output = useCase.execute(command);

            output.ifPresent(out -> {
                try {
                    ReconnectParticipantResponse dto = ReconnectParticipantMapper.toResponse(out);

                    List<String> socketIds = out.game().getParticipants().getParticipants().stream()
                            .map(Participant::getSocketId)
                            .toList();

                    participantNotifier.notifyAll(socketIds, dto);
                    log.info("participant reconnected user={} game={} status={}", userId, out.game().getId(), out.game().getGameStatus());
                } catch (DomainException e) {
                    log.warn("failed to map reconnect response user={} game={}: {}", userId, out.game().getId(), e.getMessage());
                } catch (Exception e) {
                    log.error("unexpected error mapping reconnect user={} game={}", userId, out.game().getId(), e);
                }
            });
        } catch (Exception e) {
            log.error("reconnect useCase failed user={} session={}", userId, session.getId(), e);
        }
    }

    @Override
    public void onDisconnected(WsSessionContext session) {
    }
}

