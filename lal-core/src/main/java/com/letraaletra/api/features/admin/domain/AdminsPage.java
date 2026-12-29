package com.letraaletra.api.features.admin.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record AdminsPage(
        int page,
        int size,
        SortSpec sort
) {
}
