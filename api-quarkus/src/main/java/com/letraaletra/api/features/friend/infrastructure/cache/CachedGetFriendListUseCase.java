package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.friend.application.input.GetFriendListInput;
import com.letraaletra.api.features.friend.application.output.GetFriendListOutput;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.SocialCacheKeys;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorador cache-aside de {@code GET /friend} (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>O {@code viewerId} do input ja vem do principal nos mappers e o
 * delegate nao tem checagem interna a pular, entao o hit e seguro
 * (autorizacao antes do hit, §5.1). TTL 30 s; mudancas de
 * perfil/inventario dos listados entram via TTL (aceito, §6.5).</p>
 */
public class CachedGetFriendListUseCase implements UseCase<GetFriendListInput, GetFriendListOutput> {

    static final Duration FRIENDS_TTL = Duration.ofSeconds(30);

    private final UseCase<GetFriendListInput, GetFriendListOutput> delegate;
    private final CachePort cache;

    public CachedGetFriendListUseCase(
            UseCase<GetFriendListInput, GetFriendListOutput> delegate,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public GetFriendListOutput execute(GetFriendListInput input) {
        if (input == null || input.userId() == null) {
            return delegate.execute(input);
        }
        String version = SocialCacheKeys.version(cache, SocialCacheKeys.friendsVersionKey(input.userId()));
        String key = SocialCacheKeys.friendsKey(
                input.userId(), version, input.page(), input.size(), CacheJson.sortKey(input.sort()));
        Optional<FriendViewsSnapshot.FriendList> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return hit.get().toOutput();
        }
        GetFriendListOutput output = delegate.execute(input);
        writeSnapshot(key, output);
        return output;
    }

    private void writeSnapshot(String key, GetFriendListOutput output) {
        try {
            cache.set(key, CacheJson.write(FriendViewsSnapshot.FriendList.fromOutput(output)), FRIENDS_TTL);
        } catch (RuntimeException ignored) {
        }
    }

    private Optional<FriendViewsSnapshot.FriendList> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, FriendViewsSnapshot.FriendList.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
