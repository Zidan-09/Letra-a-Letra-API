package com.letraaletra.api.features.items.domain.catalog;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record ItemsPage(
        int page,
        int size,
        SortSpec sort
) {
}
