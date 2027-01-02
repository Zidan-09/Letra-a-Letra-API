package com.letraaletra.api.features.game.domain.actor.result;

import com.letraaletra.api.features.game.domain.Game;

import java.util.List;
import java.util.UUID;

public record CancelPreparationResult(
        Game game,
        boolean canceled,
        List<UUID> participantIds
) {
}
