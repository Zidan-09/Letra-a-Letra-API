package com.letraaletra.api.features.ticket.infrastructure.presentation.dto.response.ticket;

import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record TicketResponse(
        UUID ticketId,
        UUID userId,
        String username,
        TicketCategory category,
        TicketStatus status,
        String subject,
        String description,
        String resolutionNote,
        UUID resolvedByAdminId,
        String adminName,
        LocalDateTime resolvedAt,
        LocalDateTime createdAt
) {
}
