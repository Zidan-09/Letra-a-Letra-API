package com.letraaletra.api.features.ticket.application.input;

import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.UUID;

public record GetMyTicketsInput(
        UUID userId,
        int page,
        int size,
        SortSpec sort
) {
}
