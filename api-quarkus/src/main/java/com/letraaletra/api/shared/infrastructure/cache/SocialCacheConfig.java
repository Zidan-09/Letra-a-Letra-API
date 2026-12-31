package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.features.friend.domain.repository.FriendRepository;
import com.letraaletra.api.features.friend.infrastructure.cache.CachedFriendRepository;
import com.letraaletra.api.features.friend.infrastructure.persistence.postgres.adapter.JpaFriendRepository;
import com.letraaletra.api.features.ticket.domain.repository.TicketRepository;
import com.letraaletra.api.features.ticket.infrastructure.cache.CachedTicketRepository;
import com.letraaletra.api.features.ticket.infrastructure.persistence.postgres.adapter.JpaTicketRepository;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.features.transaction.infrastructure.cache.CachedTransactionRepository;
import com.letraaletra.api.features.transaction.infrastructure.persistence.postgres.adapter.JpaTransactionRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

/**
 * Wiring CDI dos ganchos de escrita sociais (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Produtores {@code @Alternative} sobre os beans {@code Jpa*} concretos,
 * mesmo padrao das Fases 2-4: os chamadores enxergam o decorador sem
 * mudanca. Os decoradores sao somente-escrita (leituras delegam) e
 * bumpam a versao do dono after-commit em {@code save}.</p>
 */
@ApplicationScoped
public class SocialCacheConfig {

    @Inject
    CachePort cache;

    @Inject
    AfterCommitRunner afterCommit;

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public FriendRepository friendRepository(JpaFriendRepository delegate) {
        return new CachedFriendRepository(delegate, cache, afterCommit);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public TicketRepository ticketRepository(JpaTicketRepository delegate) {
        return new CachedTicketRepository(delegate, cache, afterCommit);
    }

    @Produces
    @Alternative
    @Priority(10)
    @ApplicationScoped
    public TransactionRepository transactionRepository(JpaTransactionRepository delegate) {
        return new CachedTransactionRepository(delegate, cache, afterCommit);
    }
}
