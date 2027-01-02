package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.board.Board;

public class PrepareMatchGameActorCommand implements ActorCommand<Game> {
    private final Board board;

    public PrepareMatchGameActorCommand(Board board) {
        this.board = board;
    }

    @Override
    public Game execute(Game game) {
        game.prepare(board);

        return game;
    }
}
