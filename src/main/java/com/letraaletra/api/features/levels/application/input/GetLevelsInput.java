package com.letraaletra.api.features.levels.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record GetLevelsInput(
        int page,
        int size,
        SortSpec sort
) {
}
