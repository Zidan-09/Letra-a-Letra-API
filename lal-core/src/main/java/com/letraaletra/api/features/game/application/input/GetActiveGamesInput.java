package com.letraaletra.api.features.game.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record GetActiveGamesInput(
        AuthenticatedUser principal,
        int page,
        int size,
        SortSpec sort
) {
}
