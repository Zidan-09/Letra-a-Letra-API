package com.letraaletra.api.features.game.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.CreateGameInput;
import com.letraaletra.api.features.game.application.output.CreateGameOutput;
import com.letraaletra.api.features.game.application.port.GameNotifier;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.CreateGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.CreateGameResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.CreateGameMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

@ApplicationScoped
public class CreateGameHandler implements RoomRequestHandler<CreateGameWsRequest> {
    @Inject
    UseCase<CreateGameInput, CreateGameOutput> useCase;
    @Inject
    GameNotifier gameNotifier;

    @Override
    public void handle(CreateGameWsRequest request, WsSessionContext session) {
        String userId = session.getUserId();

        CreateGameInput input = CreateGameMapper.toInput(request, session.getId(), userId);

        CreateGameOutput output = useCase.execute(input);

        CreateGameResponse dto = CreateGameMapper.toResponse(output);

        gameNotifier.notifierAll(output.game(), dto);
    }

    @Override
    public Class<CreateGameWsRequest> getType() {
        return CreateGameWsRequest.class;
    }
}

