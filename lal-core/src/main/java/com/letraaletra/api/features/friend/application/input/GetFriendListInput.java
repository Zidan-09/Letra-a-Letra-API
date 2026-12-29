package com.letraaletra.api.features.friend.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.UUID;

public record GetFriendListInput(
        UUID userId,
        int page,
        int size,
        SortSpec sort
) {
}
