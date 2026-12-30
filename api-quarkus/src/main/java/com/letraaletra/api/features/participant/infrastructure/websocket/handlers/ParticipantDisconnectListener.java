package com.letraaletra.api.features.participant.infrastructure.websocket.handlers;

import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.participant.application.input.DisconnectParticipantInput;
import com.letraaletra.api.features.participant.application.output.DisconnectParticipantOutput;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.DisconnectParticipantResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.mapper.DisconnectParticipantMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsConnectionRegistry;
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
    @Inject
    WsConnectionRegistry connectionRegistry;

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

        // Sessao substituida: o closeAndAwait sincrono do save() da sessao
        // nova dispara o @OnClose da antiga ainda dentro do @OnOpen. Se o
        // registro ja aponta para outra sessao, o jogador nao desconectou
        // de verdade — ignorar o evento (correcao pos-Fase 13; no Spring o
        // close era assincrono e nao gerava esta corrida).
        boolean superseded = connectionRegistry.findByUserId(parseUserId(userId))
                .map(current -> !session.getId().equals(current.id()))
                .orElse(false);
        if (superseded) {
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

    private java.util.UUID parseUserId(String userId) {
        try {
            return java.util.UUID.fromString(userId);
        } catch (Exception e) {
            return null;
        }
    }
}

