package com.letraaletra.api.features.game.domain.actor.result;

import com.letraaletra.api.features.game.domain.Game;

import java.time.Instant;

public record MarkPlayerReadyResult(
        Game game,
        boolean newlyReady,
        boolean startedNow,
        Instant startAt
) {
}
