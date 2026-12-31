package com.letraaletra.api.features.ticket.infrastructure.cache;

import com.letraaletra.api.features.ticket.application.input.GetMyTicketsInput;
import com.letraaletra.api.features.ticket.application.output.GetMyTicketsOutput;
import com.letraaletra.api.features.ticket.domain.TicketCategory;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketStatus;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedGetMyTicketsUseCase (REDIS_CACHE_PLAN Fase 5)")
class CachedGetMyTicketsUseCaseTest {

    private InMemoryCachePort cache;
    private final UUID owner = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
    }

    private TicketDetails details(TicketStatus status) {
        return new TicketDetails(UUID.randomUUID(), owner, "nick", TicketCategory.BUG, status,
                "subject here", "description here", null, null, null, null, LocalDateTime.now());
    }

    @Test
    @DisplayName("hit nao chama delegate; bump apos resolver invalida")
    void hitAndVersionBump() {
        AtomicInteger calls = new AtomicInteger();
        var useCase = new CachedGetMyTicketsUseCase(input -> {
            calls.incrementAndGet();
            TicketStatus status = calls.get() == 1 ? TicketStatus.PENDING : TicketStatus.RESOLVED;
            return new GetMyTicketsOutput(PageResult.of(List.of(details(status)), 1, 0, 10));
        }, cache);

        GetMyTicketsOutput first = useCase.execute(new GetMyTicketsInput(owner, 0, 10, null));
        GetMyTicketsOutput hit = useCase.execute(new GetMyTicketsInput(owner, 0, 10, null));

        assertEquals(1, calls.get());
        assertEquals(TicketStatus.PENDING, first.tickets().getContent().get(0).status());
        assertEquals(TicketStatus.PENDING, hit.tickets().getContent().get(0).status());

        cache.increment(SocialCacheKeys.ticketsVersionKey(owner));

        GetMyTicketsOutput afterResolve = useCase.execute(new GetMyTicketsInput(owner, 0, 10, null));
        assertEquals(2, calls.get());
        assertEquals(TicketStatus.RESOLVED, afterResolve.tickets().getContent().get(0).status());

        String key = SocialCacheKeys.ticketsKey(owner,
                SocialCacheKeys.version(cache, SocialCacheKeys.ticketsVersionKey(owner)), 0, 10, "");
        assertTrue(cache.contains(key));
    }
}
