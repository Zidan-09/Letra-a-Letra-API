package com.letraaletra.api.features.user.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record UsersPage(
        int page,
        int size,
        SortSpec sort
) {
    public static UsersPage create(
            int page,
            int size,
            SortSpec sort
    ) {
        return new UsersPage(
                page,
                size,
                sort
        );
    }
}
