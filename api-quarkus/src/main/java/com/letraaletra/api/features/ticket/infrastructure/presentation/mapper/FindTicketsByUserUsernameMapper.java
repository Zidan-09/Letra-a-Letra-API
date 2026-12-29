package com.letraaletra.api.features.ticket.infrastructure.presentation.mapper;

import com.letraaletra.api.features.ticket.application.input.FindTicketsByUserUsernameInput;
import com.letraaletra.api.features.ticket.application.output.FindTicketsByUserUsernameOutput;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.infrastructure.presentation.dto.response.ticket.TicketResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public class FindTicketsByUserUsernameMapper {

    public static FindTicketsByUserUsernameInput toInput(AuthenticatedUser principal, String username, PageQuery.Sanitized pages) {
        return new FindTicketsByUserUsernameInput(
                principal,
                username,
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<TicketResponse> toResponse(FindTicketsByUserUsernameOutput output) {
        PageResult<TicketDetails> page = output.tickets();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(TicketResponseMapper::toResponse)
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
