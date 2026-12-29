package com.letraaletra.api.features.transaction.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record FindTransactionsByUserUsernameInput(
        AuthenticatedUser principal,
        String username,
        int page,
        int size,
        SortSpec sort
) {
}
