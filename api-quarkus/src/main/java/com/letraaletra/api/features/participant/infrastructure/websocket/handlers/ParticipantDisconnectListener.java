package com.letraaletra.api.features.participant.infrastructure.websocket.handlers;

import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.participant.application.input.DisconnectParticipantInput;
import com.letraaletra.api.features.participant.application.output.DisconnectParticipantOutput;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.DisconnectParticipantResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.mapper.DisconnectParticipantMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsLifecycleListener;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ParticipantDisconnectListener implements WsLifecycleListener {
    @Inject
    UseCase<DisconnectParticipantInput, Optional<DisconnectParticipantOutput>> useCase;
    @Inject
    ParticipantNotifier participantNotifier;

    @Override
    public void onConnected(WsSessionContext session) {
    }

    @Override
    public void onDisconnected(WsSessionContext session) {
        String userId = session.getUserId();

        // Mesma guarda do ParticipantReconnectListener: sessao anonima
        // (handshake sem token valido) nao tem o que desconectar; sem ela
        // o use case lancava NPE (paridade Fase 9).
        if (userId == null) {
            return;
        }

        DisconnectParticipantInput input = DisconnectParticipantMapper.toInput(userId, session.getId());

        Optional<DisconnectParticipantOutput> output = useCase.execute(input);

        output.ifPresent(out -> {
            DisconnectParticipantResponse dto = DisconnectParticipantMapper.toResponse(out);

            List<String> socketIds = out.game().getParticipants().getParticipants().stream()
                    .map(Participant::getSocketId)
                    .toList();

            participantNotifier.notifyAll(socketIds, dto);
        });
    }
}

