package com.letraaletra.api.features.friend.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record FriendsPage(
        int page,
        int size,
        SortSpec sort
) {
}
