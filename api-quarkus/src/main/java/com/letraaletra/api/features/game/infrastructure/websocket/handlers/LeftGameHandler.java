package com.letraaletra.api.features.game.infrastructure.websocket.handlers;

import com.letraaletra.api.features.game.application.input.LeftGameInput;
import com.letraaletra.api.features.game.application.output.LeftGameOutput;
import com.letraaletra.api.features.game.application.port.GameNotifier;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.request.LeftGameWsRequest;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.LeftGameResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.mapper.game.LeftGameMapper;
import com.letraaletra.api.features.game.infrastructure.websocket.assembler.GameResponseAssembler;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;
import com.letraaletra.api.shared.infrastructure.websocket.handlers.RoomRequestHandler;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import com.letraaletra.api.shared.infrastructure.websocket.WsSessionContext;

import java.util.UUID;

@ApplicationScoped
public class LeftGameHandler implements RoomRequestHandler<LeftGameWsRequest> {
    @Inject
    UseCase<LeftGameInput, LeftGameOutput> useCase;
    @Inject
    GameResponseAssembler gameResponseAssembler;
    @Inject
    GameNotifier gameNotifier;

    @Override
    public void handle(LeftGameWsRequest request, WsSessionContext session) {
        UUID userId = resolveUserId(session);

        LeftGameInput input = LeftGameMapper.toInput(request, session.getId(), userId);

        LeftGameOutput output = useCase.execute(input);

        LeftGameResponse dto = LeftGameMapper.toResponse(output);

        gameNotifier.notifierAll(output.game(), dto);

        output.gameOver().ifPresent(gameOver -> {
            WsResponse gameOverDto = gameResponseAssembler.assembleGameOver(
                    output.game(),
                    gameOver,
                    output.handledGameOver()
            );

            gameNotifier.notifierGameOver(output.game(), gameOverDto);
        });
    }

    private UUID resolveUserId(WsSessionContext session) {
        String userId = session.getUserId();

        if (userId == null) {
            throw new IllegalStateException("User is not authenticated");
        }

        return UUID.fromString(userId.toString());
    }

    @Override
    public Class<LeftGameWsRequest> getType() {
        return LeftGameWsRequest.class;
    }
}

