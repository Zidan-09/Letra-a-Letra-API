package com.letraaletra.api.features.game.application.output;

import com.letraaletra.api.features.game.domain.Game;

import java.time.Instant;

public record MarkPlayerReadyOutput(
        Game game,
        boolean newlyReady,
        boolean startedNow,
        Instant startAt
) {
}
