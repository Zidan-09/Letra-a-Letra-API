package com.letraaletra.api.features.ticket.infrastructure.cache;

import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/** Snapshot serializavel de {@link TicketDetails} (REDIS_CACHE_PLAN.md Fase 5). */
public record TicketSnapshot(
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

    public static TicketSnapshot fromDomain(TicketDetails details) {
        return new TicketSnapshot(
                details.ticketId(),
                details.userId(),
                details.username(),
                details.category(),
                details.status(),
                details.subject(),
                details.description(),
                details.resolutionNote(),
                details.resolvedByAdminId(),
                details.adminName(),
                details.resolvedAt(),
                details.createdAt());
    }

    public TicketDetails toDomain() {
        return new TicketDetails(
                ticketId,
                userId,
                username,
                category,
                status,
                subject,
                description,
                resolutionNote,
                resolvedByAdminId,
                adminName,
                resolvedAt,
                createdAt);
    }
}
