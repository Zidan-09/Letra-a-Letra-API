package com.letraaletra.api.features.game.application.output;

import com.letraaletra.api.features.game.domain.Game;

import java.util.List;
import java.util.UUID;

public record CancelPreparationOutput(
        Game game,
        boolean canceled,
        List<UUID> participantIds
) {
}
