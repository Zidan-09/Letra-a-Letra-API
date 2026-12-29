package com.letraaletra.api.features.user.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.UUID;

public record GetMyTransactionsInput(
        UUID id,
        int page,
        int size,
        SortSpec sort
) {
}
