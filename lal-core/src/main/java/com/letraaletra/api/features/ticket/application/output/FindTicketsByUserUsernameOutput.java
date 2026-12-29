package com.letraaletra.api.features.ticket.application.output;

import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record FindTicketsByUserUsernameOutput(
        PageResult<TicketDetails> tickets
) {
}