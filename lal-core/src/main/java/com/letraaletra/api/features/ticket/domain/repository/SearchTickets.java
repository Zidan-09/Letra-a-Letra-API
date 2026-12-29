package com.letraaletra.api.features.ticket.domain.repository;

import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketFilter;
import com.letraaletra.api.features.ticket.domain.TicketsPage;
import com.letraaletra.api.shared.domain.pagination.PageResult;

import java.util.UUID;

public interface SearchTickets {
    PageResult<TicketDetails> findUserTickets(UUID userId, TicketsPage page);

    PageResult<TicketDetails> findTickets(TicketFilter filter, TicketsPage page);

    PageResult<TicketDetails> findByUsername(String username, TicketsPage page);
}
