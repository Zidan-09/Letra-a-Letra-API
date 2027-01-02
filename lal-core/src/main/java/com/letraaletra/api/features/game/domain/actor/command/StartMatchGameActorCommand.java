package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.board.Board;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;

/**
 * @deprecated O pareamento de matchmaking agora usa
 * {@link PrepareMatchGameActorCommand} (estado PREPARING) e so inicia apos o
 * handshake READY dos dois jogadores (ver MarkPlayerReadyActorCommand).
 * Mantido apenas para compatibilidade com testes legados.
 */
@Deprecated(forRemoval = true)
public class StartMatchGameActorCommand implements ActorCommand<Game> {
    private final Board board;
    private final TurnTimeoutManager turnTimeoutManager;

    public StartMatchGameActorCommand(Board board, TurnTimeoutManager turnTimeoutManager) {
        this.board = board;
        this.turnTimeoutManager = turnTimeoutManager;
    }

    @Override
    public Game execute(Game game) {
        if (game.isPreparing()) {
            if (game.tryStartPreparation()) {
                turnTimeoutManager.start(game);
                return game;
            }
            return game;
        }

        game.start(board);

        turnTimeoutManager.start(game);

        return game;
    }
}
