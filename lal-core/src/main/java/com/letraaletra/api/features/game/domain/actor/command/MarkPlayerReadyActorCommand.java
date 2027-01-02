package com.letraaletra.api.features.game.domain.actor.command;

import com.letraaletra.api.features.game.domain.Game;
import com.letraaletra.api.features.game.domain.actor.result.MarkPlayerReadyResult;
import com.letraaletra.api.features.game.domain.turn.port.TurnTimeoutManager;

import java.util.UUID;

public class MarkPlayerReadyActorCommand implements ActorCommand<MarkPlayerReadyResult> {
    private final UUID userId;
    private final TurnTimeoutManager turnTimeoutManager;

    public MarkPlayerReadyActorCommand(UUID userId, TurnTimeoutManager turnTimeoutManager) {
        this.userId = userId;
        this.turnTimeoutManager = turnTimeoutManager;
    }

    @Override
    public MarkPlayerReadyResult execute(Game game) {
        boolean newlyReady = game.markPlayerReady(userId);

        boolean startedNow = false;
        java.time.Instant startAt = null;

        if (game.tryStartPreparation()) {
            startedNow = true;
            startAt = game.getPreparation() != null ? game.getPreparation().getStartedAt() : null;

            if (turnTimeoutManager != null) {
                turnTimeoutManager.start(game);
            }
        }

        return new MarkPlayerReadyResult(game, newlyReady, startedNow, startAt);
    }
}
