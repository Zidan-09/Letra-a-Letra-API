package com.letraaletra.api.features.game.infrastructure.service;

import com.letraaletra.api.features.game.application.output.HandledGameOver;
import com.letraaletra.api.features.game.application.port.ActorManager;
import com.letraaletra.api.features.game.application.port.GameOverFinalizer;
import com.letraaletra.api.features.game.application.port.GameOverService;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.GameOver;
import com.letraaletra.api.features.game.domain.GameStatus;
import com.letraaletra.api.features.game.domain.repository.GameRepository;
import com.letraaletra.api.features.game.domain.room.port.RoomTimeoutManager;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class GameOverFinalizerService implements GameOverFinalizer {
    
    @jakarta.inject.Inject
    GameOverService gameOverService;
    
    @jakarta.inject.Inject
    GameRepository gameRepository;
    
    @jakarta.inject.Inject
    ActorManager<Game> actorManager;
    
    @jakarta.inject.Inject
    RoomTimeoutManager roomTimeoutManager;

    @Override
    public HandledGameOver finish(Game game, GameOver gameOver) {
        HandledGameOver handled = gameOverService.handle(game, gameOver);

        if (game.getGameStatus().equals(GameStatus.WAITING)) {
            roomTimeoutManager.start(game);
        } else if (game.getGameStatus().equals(GameStatus.CLOSED)) {
            actorManager.remove(game.getId());
        }

        gameRepository.save(game);

        return handled;
    }
}
