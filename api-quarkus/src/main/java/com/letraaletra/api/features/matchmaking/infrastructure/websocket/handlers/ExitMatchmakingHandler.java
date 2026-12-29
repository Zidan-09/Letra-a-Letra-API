package com.letraaletra.api.features.matchmaking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.matchmaking.application.input.ExitMatchmakingQueueInput;
import com.letraaletra.api.features.matchmaking.domain.MatchmakingMessages;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.ExitMatchmakingGameWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response.ExitMatchmakingResponse;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper.ExitMatchmakingMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsMessageSender;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.UUID;

@ApplicationScoped
public class ExitMatchmakingHandler implements RoomRequestHandler<ExitMatchmakingGameWsRequest> {
    @jakarta.inject.Inject
    UseCase<ExitMatchmakingQueueInput, Void> useCase;
    @jakarta.inject.Inject
    WsMessageSender messageSender;

    @Override
    public void handle(ExitMatchmakingGameWsRequest request, WsSessionContext session) {
        UUID userId = UUID.fromString(session.getUserId());

        ExitMatchmakingQueueInput input = ExitMatchmakingMapper.toInput(userId);

        useCase.execute(input);

        messageSender.sendToUser(userId, new ExitMatchmakingResponse(MatchmakingMessages.USER_LEFT_QUEUE));
    }

    @Override
    public Class<ExitMatchmakingGameWsRequest> getType() {
        return ExitMatchmakingGameWsRequest.class;
    }
}
