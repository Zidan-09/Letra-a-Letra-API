package com.letraaletra.api.features.player.infrastructure.websocket.handlers.action;

import com.letraaletra.api.features.player.application.input.PlayerActionInput;
import com.letraaletra.api.features.player.application.output.PlayerActionOutput;
import com.letraaletra.api.features.player.application.port.PlayerNotifier;
import com.letraaletra.api.features.participant.domain.Participant;
import com.letraaletra.api.features.player.domain.HandlerResult;
import com.letraaletra.api.features.player.domain.Player;
import com.letraaletra.api.features.game.domain.board.power.action.GameAction;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.request.PlayerActionRequest;
import com.letraaletra.api.features.game.infrastructure.websocket.assembler.GameResponseAssembler;
import com.letraaletra.api.features.player.infrastructure.presentation.dto.response.PlayerActionResponse;
import com.letraaletra.api.features.player.infrastructure.presentation.mapper.PlayerActionMapper;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.WsResponse;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.UUID;

public abstract class AbstractPlayerActionHandler<T extends PlayerActionRequest>
        implements InGameActionHandler<T> {

    protected final UseCase<PlayerActionInput, PlayerActionOutput> useCase;
    protected final PlayerNotifier notifier;
    protected final GameResponseAssembler gameResponseAssembler;

    public AbstractPlayerActionHandler(
            UseCase<PlayerActionInput, PlayerActionOutput> useCase,
            PlayerNotifier notifier,
            GameResponseAssembler gameResponseAssembler
    ) {
        this.useCase = useCase;
        this.notifier = notifier;
        this.gameResponseAssembler = gameResponseAssembler;
    }

    @Override
    public HandlerResult handle(T request, WebSocketSession session, String gameId) {
        UUID userId = UUID.fromString((String) session.getAttributes().get("userId"));

        GameAction action = createAction(request);

        PlayerActionInput input =
                PlayerActionMapper.toInput(gameId, userId, action);

        PlayerActionOutput output = useCase.execute(input);

        send(output);

        afterHandle(output);

        return new HandlerResult(output.game(), output.gameOver());
    }

    protected abstract GameAction createAction(T request);

    protected void afterHandle(PlayerActionOutput output) {
        output.gameOver().ifPresent(gameOver -> {
            WsResponse dto = gameResponseAssembler.assembleGameOver(
                    output.game(),
                    gameOver,
                    output.handledGameOver()
            );

            List<String> socketIds = output.game().getParticipants().getParticipants().stream()
                    .map(Participant::getSocketId)
                    .toList();

            notifier.notifyAll(socketIds, dto);
        });
    }

    private void send(PlayerActionOutput output) {
        List<Player> players = output.game().getGameState()
                .getPlayers().values()
                .stream().toList();

        List<Participant> spectators = output.game().getParticipants().getParticipants().stream()
                .filter(Participant::isSpectator)
                .toList();

        UUID eventId = UUID.randomUUID();

        for (Player player : players) {
            PlayerActionResponse dto = PlayerActionMapper.toResponse(output, player.getUserId());

            notifier.notifyUser(player.getUserId(), dto, eventId);
        }

        for (Participant spectator : spectators) {
            PlayerActionResponse dto = PlayerActionMapper.toGlobalResponse(output);

            notifier.notifyUser(spectator.getUserId(), dto, eventId);
        }
    }
}