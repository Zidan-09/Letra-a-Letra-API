package com.letraaletra.api.features.user.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record FindUserByUsernameInput(
        AuthenticatedUser principal,
        String username,
        int page,
        int size,
        SortSpec sort
) {
}
