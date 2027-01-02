package com.letraaletra.api.features.game.application.input;

import java.util.UUID;

public record CancelPreparationInput(
        UUID gameId
) {
}
