package com.letraaletra.api.features.ticket.application.input;

import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

public record FindTicketsByUserUsernameInput(
        AuthenticatedUser principal,
        String username,
        int page,
        int size,
        SortSpec sort
) {
}