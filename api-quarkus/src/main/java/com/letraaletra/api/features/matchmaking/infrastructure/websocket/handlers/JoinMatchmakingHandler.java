package com.letraaletra.api.features.matchmaking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.matchmaking.application.input.JoinMatchmakingInput;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.request.JoinMatchmakingGameWsRequest;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.dto.response.JoinMatchmakingResponse;
import com.letraaletra.api.features.matchmaking.infrastructure.presentation.mapper.JoinMatchmakingMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsMessageSender;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.UUID;

@ApplicationScoped
public class JoinMatchmakingHandler implements RoomRequestHandler<JoinMatchmakingGameWsRequest> {
    @jakarta.inject.Inject
    UseCase<JoinMatchmakingInput, Void> useCase;
    @jakarta.inject.Inject
    WsMessageSender messageSender;

    @Override
    public void handle(JoinMatchmakingGameWsRequest request, WsSessionContext session) {
        UUID userId = UUID.fromString(session.getUserId());

        JoinMatchmakingInput input = JoinMatchmakingMapper.toInput(userId, session.getId(), request.gameMode());

        useCase.execute(input);

        JoinMatchmakingResponse dto = JoinMatchmakingMapper.toResponse();

        messageSender.sendToUser(userId, dto);
    }

    @Override
    public Class<JoinMatchmakingGameWsRequest> getType() {
        return JoinMatchmakingGameWsRequest.class;
    }
}
