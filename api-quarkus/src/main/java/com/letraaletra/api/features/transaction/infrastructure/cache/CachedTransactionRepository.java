package com.letraaletra.api.features.transaction.infrastructure.cache;

import com.letraaletra.api.features.transaction.domain.Transaction;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionsPage;
import com.letraaletra.api.features.transaction.domain.repository.TransactionRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador somente-escrita de {@link TransactionRepository} (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Leituras delegam sem cachear. {@code save} (grant/revoke admin)
 * bumpa after-commit a versao de transacoes do dono; compras via
 * {@code sp_buy_offer} sao cobertas pelo {@code CachedShopPurchasePort}.</p>
 */
public class CachedTransactionRepository implements TransactionRepository {

    private final TransactionRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedTransactionRepository(TransactionRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public Transaction save(Transaction transaction) {
        Transaction saved = delegate.save(transaction);
        if (saved != null) {
            UUID ownerId = saved.userId();
            afterCommit.run(() -> cache.increment(SocialCacheKeys.transactionsVersionKey(ownerId)));
        }
        return saved;
    }

    @Override
    public Optional<TransactionDetails> find(UUID id) {
        return delegate.find(id);
    }

    @Override
    public PageResult<TransactionDetails> get(TransactionsPage page) {
        return delegate.get(page);
    }

    @Override
    public PageResult<TransactionDetails> getByUserId(UUID userId, TransactionsPage page) {
        return delegate.getByUserId(userId, page);
    }

    @Override
    public boolean existsOfferPurchase(UUID userId, UUID referenceId) {
        return delegate.existsOfferPurchase(userId, referenceId);
    }
}
