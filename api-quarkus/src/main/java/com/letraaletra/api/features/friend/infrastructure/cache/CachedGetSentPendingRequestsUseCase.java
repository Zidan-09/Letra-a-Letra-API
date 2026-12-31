package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.application.input.GetSentPendingRequestsInput;
import com.letraaletra.api.features.friend.application.output.GetSentPendingRequestsOutput;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorador cache-aside das pendencias enviadas (REDIS_CACHE_PLAN.md Fase 5).
 * TTL 30 s; chave por viewer + versao de amizades do viewer.
 */
public class CachedGetSentPendingRequestsUseCase implements UseCase<GetSentPendingRequestsInput, GetSentPendingRequestsOutput> {

    static final Duration FRIENDS_TTL = Duration.ofSeconds(30);

    private final UseCase<GetSentPendingRequestsInput, GetSentPendingRequestsOutput> delegate;
    private final CachePort cache;

    public CachedGetSentPendingRequestsUseCase(
            UseCase<GetSentPendingRequestsInput, GetSentPendingRequestsOutput> delegate,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public GetSentPendingRequestsOutput execute(GetSentPendingRequestsInput input) {
        if (input == null || input.userId() == null) {
            return delegate.execute(input);
        }
        String version = SocialCacheKeys.version(cache, SocialCacheKeys.friendsVersionKey(input.userId()));
        String key = SocialCacheKeys.sentKey(input.userId(), version);
        Optional<FriendViewsSnapshot.PendingSent> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return hit.get().toOutput();
        }
        GetSentPendingRequestsOutput output = delegate.execute(input);
        writeSnapshot(key, output);
        return output;
    }

    private void writeSnapshot(String key, GetSentPendingRequestsOutput output) {
        try {
            cache.set(key, CacheJson.write(FriendViewsSnapshot.PendingSent.fromOutput(output)), FRIENDS_TTL);
        } catch (RuntimeException ignored) {
        }
    }

    private Optional<FriendViewsSnapshot.PendingSent> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, FriendViewsSnapshot.PendingSent.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
