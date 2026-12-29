package com.letraaletra.api.features.game.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.StartGameInput;
import com.letraaletra.api.features.game.application.output.StartGameOutput;
import com.letraaletra.api.features.game.application.port.GameNotifier;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.StartGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.StartGameResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.StartGameMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

@ApplicationScoped
public class StartGameHandler implements RoomRequestHandler<StartGameWsRequest> {
    @Inject
    UseCase<StartGameInput, StartGameOutput> useCase;
    @Inject
    GameNotifier gameNotifier;

    @Override
    public void handle(StartGameWsRequest request, WsSessionContext session) {
        StartGameInput input = StartGameMapper.toInput(request, session.getId());

        StartGameOutput output = useCase.execute(input);

        StartGameResponse dto = StartGameMapper.toResponse(output);

        gameNotifier.notifierAll(output.game(), dto);
    }

    @Override
    public Class<StartGameWsRequest> getType() {
        return StartGameWsRequest.class;
    }
}

