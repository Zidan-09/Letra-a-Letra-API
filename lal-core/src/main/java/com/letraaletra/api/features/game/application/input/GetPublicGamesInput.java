package com.letraaletra.api.features.game.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record GetPublicGamesInput(
        int page,
        int size,
        SortSpec sort
) {
}
