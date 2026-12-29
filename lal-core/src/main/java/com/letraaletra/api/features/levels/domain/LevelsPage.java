package com.letraaletra.api.features.levels.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record LevelsPage(
        int page,
        int size,
        SortSpec sort
) {
}
