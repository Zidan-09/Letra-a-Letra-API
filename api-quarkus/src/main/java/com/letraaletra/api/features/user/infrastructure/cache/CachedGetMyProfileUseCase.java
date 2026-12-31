package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.user.application.input.GetMyProfileInput;
import com.letraaletra.api.features.user.application.output.GetMyProfileOutput;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.application.usecase.UseCase;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador cache-aside de {@code GET /user/me} (REDIS_CACHE_PLAN.md Fase 4).
 *
 * <p>O {@code id} do input ja vem do principal validado e o delegate nao
 * tem checagem interna a pular, entao o hit e seguro (autorizacao antes do
 * hit, §5.1). TTL 30 s (§6.5); a chave inclui {@code items:version} e o
 * snapshot nao contem segredos (§6.4-B). Fail-open: qualquer falha de cache
 * vira miss.</p>
 */
public class CachedGetMyProfileUseCase implements UseCase<GetMyProfileInput, GetMyProfileOutput> {

    static final Duration PROFILE_TTL = Duration.ofSeconds(30);

    private final UseCase<GetMyProfileInput, GetMyProfileOutput> delegate;
    private final CachePort cache;

    public CachedGetMyProfileUseCase(
            UseCase<GetMyProfileInput, GetMyProfileOutput> delegate,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public GetMyProfileOutput execute(GetMyProfileInput input) {
        UUID userId = input == null ? null : input.id();
        if (userId == null) {
            return delegate.execute(input);
        }
        String key = UserCacheKeys.profileKey(userId, UserCacheKeys.itemsVersion(cache));
        Optional<UserProfileSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return hit.get().toOutput();
        }
        GetMyProfileOutput output = delegate.execute(input);
        cache.set(key, CacheJson.write(UserProfileSnapshot.fromOutput(output)), PROFILE_TTL);
        return output;
    }

    private Optional<UserProfileSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, UserProfileSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
