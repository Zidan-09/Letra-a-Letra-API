package com.letraaletra.api.features.user.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

import com.letraaletra.api.shared.domain.AuthenticatedUser;

public record GetUsersInput(
        AuthenticatedUser principal,
        int page,
        int size,
        SortSpec sort
) {
}
