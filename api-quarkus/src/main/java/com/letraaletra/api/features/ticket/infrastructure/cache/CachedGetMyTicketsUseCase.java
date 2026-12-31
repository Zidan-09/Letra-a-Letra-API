package com.letraaletra.api.features.ticket.infrastructure.cache;

import com.letraaletra.api.features.ticket.application.input.GetMyTicketsInput;
import com.letraaletra.api.features.ticket.application.output.GetMyTicketsOutput;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorador cache-aside de {@code GET /ticket/my} (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>O {@code userId} do input vem do principal ({@code GetMyTicketsMapper})
 * e o delegate nao tem checagem interna a pular. TTL 60 s.</p>
 */
public class CachedGetMyTicketsUseCase implements UseCase<GetMyTicketsInput, GetMyTicketsOutput> {

    static final Duration TICKETS_TTL = Duration.ofSeconds(60);

    private final UseCase<GetMyTicketsInput, GetMyTicketsOutput> delegate;
    private final CachePort cache;

    public CachedGetMyTicketsUseCase(
            UseCase<GetMyTicketsInput, GetMyTicketsOutput> delegate,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public GetMyTicketsOutput execute(GetMyTicketsInput input) {
        if (input == null || input.userId() == null) {
            return delegate.execute(input);
        }
        String version = SocialCacheKeys.version(cache, SocialCacheKeys.ticketsVersionKey(input.userId()));
        String key = SocialCacheKeys.ticketsKey(
                input.userId(), version, input.page(), input.size(), CacheJson.sortKey(input.sort()));
        Optional<MyTicketsSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return hit.get().toOutput();
        }
        GetMyTicketsOutput output = delegate.execute(input);
        cache.set(key, CacheJson.write(MyTicketsSnapshot.fromOutput(output)), TICKETS_TTL);
        return output;
    }

    private Optional<MyTicketsSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, MyTicketsSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
