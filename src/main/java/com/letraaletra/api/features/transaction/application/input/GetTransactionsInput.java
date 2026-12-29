package com.letraaletra.api.features.transaction.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.UUID;

public record GetTransactionsInput(
        AuthenticatedUser principal,
        int page,
        int size,
        SortSpec sort
) {
}
