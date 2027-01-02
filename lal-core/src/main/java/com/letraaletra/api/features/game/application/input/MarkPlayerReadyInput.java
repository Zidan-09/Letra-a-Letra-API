package com.letraaletra.api.features.game.application.input;

import java.util.UUID;

public record MarkPlayerReadyInput(
        UUID gameId,
        UUID userId
) {
}
