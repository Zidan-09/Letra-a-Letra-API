package com.letraaletra.api.features.ticket.domain;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record TicketsPage(
        int page,
        int size,
        SortSpec sort
) {
}