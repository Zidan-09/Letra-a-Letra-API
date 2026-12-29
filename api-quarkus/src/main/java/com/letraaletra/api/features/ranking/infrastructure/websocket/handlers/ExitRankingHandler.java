package com.letraaletra.api.features.ranking.infrastructure.websocket.handlers;

import com.letraaletra.api.features.ranking.application.input.ExitRankingQueueInput;
import com.letraaletra.api.features.ranking.domain.RankingMessages;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.request.ExitRankingGameWsRequest;
import com.letraaletra.api.features.ranking.infrastructure.presentation.dto.response.ExitRankingResponse;
import com.letraaletra.api.features.ranking.infrastructure.presentation.mapper.ExitRankingMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.WsMessageSender;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.UUID;

@ApplicationScoped
public class ExitRankingHandler implements RoomRequestHandler<ExitRankingGameWsRequest> {
    @jakarta.inject.Inject
    UseCase<ExitRankingQueueInput, Void> useCase;
    @jakarta.inject.Inject
    WsMessageSender messageSender;

    @Override
    public void handle(ExitRankingGameWsRequest request, WsSessionContext session) {
        UUID userId = UUID.fromString(session.getUserId());

        ExitRankingQueueInput input = ExitRankingMapper.toInput(userId);

        useCase.execute(input);

        messageSender.sendToUser(userId, new ExitRankingResponse(RankingMessages.USER_LEFT_QUEUE));
    }

    @Override
    public Class<ExitRankingGameWsRequest> getType() {
        return ExitRankingGameWsRequest.class;
    }
}
