package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.transaction.infrastructure.cache.MyTransactionsSnapshot;
import com.letraaletra.api.features.user.application.input.GetMyTransactionsInput;
import com.letraaletra.api.features.user.application.output.GetMyTransactionsOutput;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorador cache-aside do extrato do dono (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>O {@code id} do input vem do principal ({@code GetMyTransactionsMapper})
 * e o delegate nao tem checagem interna a pular — diferente das leituras
 * admin de transacoes, que seguem nao cacheadas. TTL 60 s.</p>
 */
public class CachedGetMyTransactionsUseCase implements UseCase<GetMyTransactionsInput, GetMyTransactionsOutput> {

    static final Duration TRANSACTIONS_TTL = Duration.ofSeconds(60);

    private final UseCase<GetMyTransactionsInput, GetMyTransactionsOutput> delegate;
    private final CachePort cache;

    public CachedGetMyTransactionsUseCase(
            UseCase<GetMyTransactionsInput, GetMyTransactionsOutput> delegate,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public GetMyTransactionsOutput execute(GetMyTransactionsInput input) {
        if (input == null || input.id() == null) {
            return delegate.execute(input);
        }
        String version = SocialCacheKeys.version(cache, SocialCacheKeys.transactionsVersionKey(input.id()));
        String key = SocialCacheKeys.transactionsKey(
                input.id(), version, input.page(), input.size(), CacheJson.sortKey(input.sort()));
        Optional<MyTransactionsSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return hit.get().toOutput();
        }
        GetMyTransactionsOutput output = delegate.execute(input);
        cache.set(key, CacheJson.write(MyTransactionsSnapshot.fromOutput(output)), TRANSACTIONS_TTL);
        return output;
    }

    private Optional<MyTransactionsSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, MyTransactionsSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
