package com.letraaletra.api.features.ranking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.ranking.application.input.JoinRankingInput;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request.JoinRankingGameWsRequest;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response.JoinRankingResponse;
import com.letraaletra.api.features.ranking.infrastructure.presentation.mapper.JoinRankingMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsMessageSender;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.UUID;

@ApplicationScoped
public class JoinRankingHandler implements RoomRequestHandler<JoinRankingGameWsRequest> {
    @jakarta.inject.Inject
    UseCase<JoinRankingInput, Void> useCase;
    @jakarta.inject.Inject
    WsMessageSender messageSender;

    @Override
    public void handle(JoinRankingGameWsRequest request, WsSessionContext session) {
        UUID userId = UUID.fromString(session.getUserId());

        JoinRankingInput input = JoinRankingMapper.toInput(userId, session.getId());

        useCase.execute(input);

        JoinRankingResponse dto = JoinRankingMapper.toResponse();

        messageSender.sendToUser(userId, dto);
    }

    @Override
    public Class<JoinRankingGameWsRequest> getType() {
        return JoinRankingGameWsRequest.class;
    }
}
