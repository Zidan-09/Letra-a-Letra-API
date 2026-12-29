package com.letraaletra.api.features.game.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.JoinGameInput;
import com.letraaletra.api.features.game.application.output.JoinGameOutput;
import com.letraaletra.api.features.game.application.port.GameNotifier;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.JoinGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.JoinGameResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.JoinGameMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

@ApplicationScoped
public class JoinGameHandler implements RoomRequestHandler<JoinGameWsRequest> {
    @Inject
    UseCase<JoinGameInput, JoinGameOutput> useCase;
    @Inject
    GameNotifier gameNotifier;

    @Override
    public void handle(JoinGameWsRequest request, WsSessionContext session) {
        String userId = session.getUserId();

        JoinGameInput input = JoinGameMapper.toInput(request, session.getId(), userId);

        JoinGameOutput output = useCase.execute(input);

        JoinGameResponse dto = JoinGameMapper.toResponse(output);

        gameNotifier.notifierAll(output.game(), dto);
    }

    @Override
    public Class<JoinGameWsRequest> getType() {
        return JoinGameWsRequest.class;
    }
}


