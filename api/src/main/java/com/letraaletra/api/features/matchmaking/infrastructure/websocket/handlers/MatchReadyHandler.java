package com.letraaletra.api.features.matchmaking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.MarkPlayerReadyInput;
import com.letraaletra.api.features.game.application.output.MarkPlayerReadyOutput;
import com.letraaletra.api.features.game.infrastructure.websocket.MatchPreparationNotifier;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.MatchReadyWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper.MatchReadyMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class MatchReadyHandler implements RoomRequestHandler<MatchReadyWsRequest> {
    private final UseCase<MarkPlayerReadyInput, MarkPlayerReadyOutput> useCase;
    private final MatchPreparationNotifier preparationNotifier;

    @Override
    public void handle(MatchReadyWsRequest request, WebSocketSession session) {
        UUID userId = UUID.fromString((String) session.getAttributes().get("userId"));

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
