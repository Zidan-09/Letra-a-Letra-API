package com.letraaletra.api.features.ticket.infrastructure.cache;

import com.letraaletra.api.features.ticket.application.output.GetMyTicketsOutput;
import com.letraaletra.api.shared.infrastructure.cache.PageSnapshot;

/** Snapshot serializavel dos tickets proprios (REDIS_CACHE_PLAN.md Fase 5). */
public record MyTicketsSnapshot(
        PageSnapshot<TicketSnapshot> tickets
) {

    public static MyTicketsSnapshot fromOutput(GetMyTicketsOutput output) {
        return new MyTicketsSnapshot(
                PageSnapshot.fromPage(output.tickets().map(TicketSnapshot::fromDomain)));
    }

    public GetMyTicketsOutput toOutput() {
        return new GetMyTicketsOutput(tickets.toPageResult(TicketSnapshot::toDomain));
    }
}
