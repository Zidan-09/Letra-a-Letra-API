package com.letraaletra.api.features.game.infrastructure.websocket;

import com.letraaletra.api.features.game.application.port.GameNotifier;
import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.MatchStartedResponse;
import com.letraaletra.api.features.game.infrastructure.presentation.dto.response.PreparationExpiredResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@RequiredArgsConstructor
public class MatchPreparationNotifier {
    private final GameNotifier gameNotifier;

    public void notifyStarted(Game game, Instant startAt) {
        gameNotifier.notifierAll(game,
                new MatchStartedResponse(game.getId().toString(), startAt));
    }

    public void notifyPreparationExpired(Game game) {
        gameNotifier.notifierAll(game,
                new PreparationExpiredResponse(game.getId().toString(), "TIMEOUT"));
    }
}
