package com.letraaletra.api.features.participant.infrastructure.websocket.handlers.roomrequest;

import com.letraaletra.api.features.participant.application.input.SwapPositionInput;
import com.letraaletra.api.features.participant.application.output.SwapPositionOutput;
import com.letraaletra.api.features.participant.application.port.ParticipantNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.request.SwapPositionWsRequest;
import com.letraaletra.api.features.participant.infrastructure.presentation.dto.response.SwapPositionResponse;
import com.letraaletra.api.features.participant.infrastructure.presentation.mapper.SwapPositionMapper;
import java.util.List;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

@ApplicationScoped
public class SwapRoomPlaceHandler implements RoomRequestHandler<SwapPositionWsRequest> {
    @Inject
    UseCase<SwapPositionInput, SwapPositionOutput> useCase;
    @Inject
    ParticipantNotifier participantNotifier;

    private SwapRoomPlaceHandler(
            UseCase<SwapPositionInput, SwapPositionOutput> useCase,
            ParticipantNotifier participantNotifier
    ) {
        this.useCase = useCase;
        this.participantNotifier = participantNotifier;
    }

    @Override
    public void handle(SwapPositionWsRequest request, WsSessionContext session) {
        String userId = session.getUserId();

        SwapPositionInput input = SwapPositionMapper.toInput(request, userId);

        SwapPositionOutput output = useCase.execute(input);

        SwapPositionResponse dto = SwapPositionMapper.toResponse(output);

        List<String> socketIds = output.game().getParticipants().getParticipants().stream()
                .map(Participant::getSocketId)
                .toList();

        participantNotifier.notifyAll(socketIds, dto);
    }

    @Override
    public Class<SwapPositionWsRequest> getType() {
        return SwapPositionWsRequest.class;
    }
}

