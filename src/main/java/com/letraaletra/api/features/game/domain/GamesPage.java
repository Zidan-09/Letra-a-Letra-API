package com.letraaletra.api.features.game.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record GamesPage(
        int page,
        int size,
        SortSpec sort
) {
}
