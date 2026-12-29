package com.letraaletra.api.features.participant.infrastructure.websocket.handlers.roomrequest;

import com.letraaletra.api.features.participant.application.input.KickParticipantInput;
import com.letraaletra.api.features.participant.application.output.KickParticipantOutput;
import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.KickParticipantWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.KickParticipantResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.ModerationResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.mapper.KickParticipantMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class KickParticipantHandler implements RoomRequestHandler<KickParticipantWsRequest> {
    @Inject
    UseCase<KickParticipantInput, KickParticipantOutput> useCase;
    @Inject
    ParticipantNotifier participantNotifier;

    public KickParticipantHandler(
            UseCase<KickParticipantInput, KickParticipantOutput> useCase,
            ParticipantNotifier participantNotifier
    ) {
        this.useCase = useCase;
        this.participantNotifier = participantNotifier;
    }

    @Override
    public void handle(KickParticipantWsRequest request, WsSessionContext session) {
        String userId = session.getUserId();

        KickParticipantInput input = KickParticipantMapper.toInput(request, userId);

        KickParticipantOutput output = useCase.execute(input);

        KickParticipantResponse dto = KickParticipantMapper.toResponse(output);

        List<String> socketIds = output.game().getParticipants().getParticipants().stream()
                .map(Participant::getSocketId)
                .toList();

        participantNotifier.notifyAll(socketIds, dto);

        ModerationResponse dtoForKicked = new ModerationResponse("Kicked from game");

        participantNotifier.notifyUser(UUID.fromString(request.participantId()), dtoForKicked);
    }

    @Override
    public Class<KickParticipantWsRequest> getType() {
        return KickParticipantWsRequest.class;
    }
}

