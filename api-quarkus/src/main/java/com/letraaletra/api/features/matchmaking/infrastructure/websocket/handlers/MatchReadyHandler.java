package com.letraaletra.api.features.matchmaking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.infrastructure.websocket.MatchPreparationNotifier;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.MatchReadyWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper.MatchReadyMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class MatchReadyHandler implements RoomRequestHandler<MatchReadyWsRequest> {
    @jakarta.inject.Inject
    UseCase<MarkPlayerReadyInput, MarkPlayerReadyOutput> useCase;

    @jakarta.inject.Inject
    MatchPreparationNotifier preparationNotifier;

    @Override
    public void handle(MatchReadyWsRequest request, WsSessionContext session) {
        UUID userId = UUID.fromString(session.getUserId());

        MarkPlayerReadyInput input = MatchReadyMapper.toInput(request, userId);

        MarkPlayerReadyOutput output = useCase.execute(input);

        if (output.startedNow()) {
            preparationNotifier.notifyStarted(output.game(), output.startAt());
        }
    }

    @Override
    public Class<MatchReadyWsRequest> getType() {
        return MatchReadyWsRequest.class;
    }
}
