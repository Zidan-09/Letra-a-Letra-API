package com.letraaletra.api.features.transaction.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record TransactionsPage(
        int page,
        int size,
        SortSpec sort
) {
}
