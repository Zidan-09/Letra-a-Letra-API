package com.letraaletra.api.features.ticket.infrastructure.cache;

import com.letraaletra.api.features.ticket.domain.Ticket;
import com.letraaletra.api.features.ticket.domain.TicketDetails;
import com.letraaletra.api.features.ticket.domain.TicketFilter;
import com.letraaletra.api.features.ticket.domain.TicketsPage;
import com.letraaletra.api.features.ticket.domain.repository.TicketRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador somente-escrita de {@link TicketRepository} (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Leituras delegam sem cachear. {@code save} e o ponto unico de
 * convergencia de criar/resolver ticket: bumpa after-commit a versao de
 * tickets do dono.</p>
 */
public class CachedTicketRepository implements TicketRepository {

    private final TicketRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedTicketRepository(TicketRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public void save(Ticket ticket) {
        delegate.save(ticket);
        if (ticket == null) {
            return;
        }
        UUID ownerId = ticket.getUserId();
        afterCommit.run(() -> cache.increment(SocialCacheKeys.ticketsVersionKey(ownerId)));
    }

    @Override
    public Optional<TicketDetails> findDetailsById(UUID ticketId) {
        return delegate.findDetailsById(ticketId);
    }

    @Override
    public PageResult<TicketDetails> findUserTickets(UUID userId, TicketsPage page) {
        return delegate.findUserTickets(userId, page);
    }

    @Override
    public PageResult<TicketDetails> findTickets(TicketFilter filter, TicketsPage page) {
        return delegate.findTickets(filter, page);
    }

    @Override
    public PageResult<TicketDetails> findByUsername(String username, TicketsPage page) {
        return delegate.findByUsername(username, page);
    }

    @Override
    public Optional<Ticket> findById(UUID ticketId) {
        return delegate.findById(ticketId);
    }
}
