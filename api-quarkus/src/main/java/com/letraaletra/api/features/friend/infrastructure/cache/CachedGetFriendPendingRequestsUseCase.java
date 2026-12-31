package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.application.input.GetFriendPendingRequestsInput;
import com.letraaletra.api.features.friend.application.output.GetFriendPendingRequestsOutput;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorador cache-aside das pendencias recebidas (REDIS_CACHE_PLAN.md Fase 5).
 * TTL 30 s; chave por viewer + versao de amizades do viewer.
 */
public class CachedGetFriendPendingRequestsUseCase implements UseCase<GetFriendPendingRequestsInput, GetFriendPendingRequestsOutput> {

    static final Duration FRIENDS_TTL = Duration.ofSeconds(30);

    private final UseCase<GetFriendPendingRequestsInput, GetFriendPendingRequestsOutput> delegate;
    private final CachePort cache;

    public CachedGetFriendPendingRequestsUseCase(
            UseCase<GetFriendPendingRequestsInput, GetFriendPendingRequestsOutput> delegate,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public GetFriendPendingRequestsOutput execute(GetFriendPendingRequestsInput input) {
        if (input == null || input.userId() == null) {
            return delegate.execute(input);
        }
        String version = SocialCacheKeys.version(cache, SocialCacheKeys.friendsVersionKey(input.userId()));
        String key = SocialCacheKeys.pendingKey(input.userId(), version);
        Optional<FriendViewsSnapshot.PendingReceived> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return hit.get().toOutput();
        }
        GetFriendPendingRequestsOutput output = delegate.execute(input);
        writeSnapshot(key, output);
        return output;
    }

    private void writeSnapshot(String key, GetFriendPendingRequestsOutput output) {
        try {
            cache.set(key, CacheJson.write(FriendViewsSnapshot.PendingReceived.fromOutput(output)), FRIENDS_TTL);
        } catch (RuntimeException ignored) {
        }
    }

    private Optional<FriendViewsSnapshot.PendingReceived> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, FriendViewsSnapshot.PendingReceived.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
