package com.letraaletra.api.features.participant.infrastructure.websocket.handlers.roomrequest;

import com.letraaletra.api.features.participant.application.input.UnbanParticipantInput;
import com.letraaletra.api.features.participant.application.output.UnbanParticipantOutput;
import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.UnbanParticipantWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.UnbanParticipantResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.mapper.UnbanParticipantMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class UnbanParticipantHandler implements RoomRequestHandler<UnbanParticipantWsRequest> {
    @Inject
    UseCase<UnbanParticipantInput, UnbanParticipantOutput> useCase;
    @Inject
    ParticipantNotifier participantNotifier;

    public UnbanParticipantHandler(
            UseCase<UnbanParticipantInput, UnbanParticipantOutput> unbanUser,
            ParticipantNotifier participantNotifier
    ) {
        this.useCase = unbanUser;
        this.participantNotifier = participantNotifier;
    }

    @Override
    public void handle(UnbanParticipantWsRequest request, WsSessionContext session) {
        UUID userId = UUID.fromString(session.getUserId());

        UnbanParticipantInput input = UnbanParticipantMapper.toInput(request, userId);

        UnbanParticipantOutput output = useCase.execute(input);

        UnbanParticipantResponse dto = UnbanParticipantMapper.toResponse(output);

        participantNotifier.notifyUser(userId, dto);
    }

    @Override
    public Class<UnbanParticipantWsRequest> getType() {
        return UnbanParticipantWsRequest.class;
    }
}

