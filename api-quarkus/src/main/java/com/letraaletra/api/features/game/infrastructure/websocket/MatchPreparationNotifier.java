package com.letraaletra.api.features.game.infrastructure.websocket;

import com.letraaletra.api.features.game.application.port.GameNotifier;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.MatchStartedResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.PreparationExpiredResponse;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;

@ApplicationScoped
public class MatchPreparationNotifier {

    @jakarta.inject.Inject
    GameNotifier gameNotifier;

    public void notifyStarted(Game game, Instant startAt) {
        gameNotifier.notifierAll(game,
                new MatchStartedResponse(game.getId().toString(), startAt));
    }

    public void notifyPreparationExpired(Game game) {
        gameNotifier.notifierAll(game,
                new PreparationExpiredResponse(game.getId().toString(), "TIMEOUT"));
    }
}
