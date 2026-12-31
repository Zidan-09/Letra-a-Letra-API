package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.transaction.domain.OperationType;
import com.letraaletra.api.features.transaction.domain.TransactionDetails;
import com.letraaletra.api.features.transaction.domain.TransactionReason;
import com.letraaletra.api.features.user.application.input.GetMyTransactionsInput;
import com.letraaletra.api.features.user.application.output.GetMyTransactionsOutput;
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

@DisplayName("CachedGetMyTransactionsUseCase (REDIS_CACHE_PLAN Fase 5)")
class CachedGetMyTransactionsUseCaseTest {

    private InMemoryCachePort cache;
    private final UUID owner = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
    }

    private TransactionDetails details(UUID userId, long amount) {
        return new TransactionDetails(UUID.randomUUID(), userId, "nick", CoinType.SOFT,
                amount, 0, amount, OperationType.CREDIT, TransactionReason.SHOP_PURCHASE,
                UUID.randomUUID(), "OFFER", "offer", LocalDateTime.now());
    }

    private CachedGetMyTransactionsUseCase useCase(AtomicInteger calls, UUID resultUser) {
        return new CachedGetMyTransactionsUseCase(input -> {
            calls.incrementAndGet();
            return new GetMyTransactionsOutput(PageResult.of(List.of(details(resultUser, 100)), 1, 0, 10));
        }, cache);
    }

    @Test
    @DisplayName("hit nao chama delegate; isolamento entre donos")
    void hitAndIsolation() {
        AtomicInteger calls = new AtomicInteger();
        CachedGetMyTransactionsUseCase useCase = useCase(calls, owner);

        useCase.execute(new GetMyTransactionsInput(owner, 0, 10, null));
        GetMyTransactionsOutput hit = useCase.execute(new GetMyTransactionsInput(owner, 0, 10, null));

        assertEquals(1, calls.get());
        assertEquals(owner, hit.transactions().getContent().get(0).userId());
        assertEquals(100, hit.transactions().getContent().get(0).amount());

        GetMyTransactionsOutput forOther = useCase.execute(new GetMyTransactionsInput(other, 0, 10, null));
        assertEquals(2, calls.get());
        assertEquals(owner, forOther.transactions().getContent().get(0).userId());
    }

    @Test
    @DisplayName("bump de versao (save/compra) invalida a pagina seguinte")
    void versionBumpShouldInvalidate() {
        AtomicInteger calls = new AtomicInteger();
        CachedGetMyTransactionsUseCase useCase = useCase(calls, owner);

        useCase.execute(new GetMyTransactionsInput(owner, 0, 10, null));
        assertEquals(1, calls.get());

        cache.increment(SocialCacheKeys.transactionsVersionKey(owner));

        useCase.execute(new GetMyTransactionsInput(owner, 0, 10, null));
        assertEquals(2, calls.get());

        String key = SocialCacheKeys.transactionsKey(owner,
                SocialCacheKeys.version(cache, SocialCacheKeys.transactionsVersionKey(owner)), 0, 10, "");
        assertTrue(cache.contains(key));
    }
}
