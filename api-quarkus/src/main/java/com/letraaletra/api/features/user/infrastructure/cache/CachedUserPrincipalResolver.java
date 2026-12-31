package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.exception.UserBannedFromGameException;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.exception.SessionExpiredException;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Decorador cache-aside do resolver de principal de usuario
 * (REDIS_CACHE_PLAN.md §6.6/Fase 3).
 *
 * <p>Hit valida {@code tokenVersion} do snapshot contra o token da
 * requisicao e aplica a regra de expiracao de ban no momento do hit —
 * token velho ⇒ {@link SessionExpiredException} mesmo com hit, ban
 * expirado ⇒ liberado sem esperar o TTL. Miss delega ao resolver cru
 * (Postgres) e grava o snapshot com {@code tokenVersion} do banco.
 * TTL 30 s + jitter no adapter; eviccao after-commit em toda escrita
 * do agregado (ver {@code CachedUserRepository}). Fail-open: falha de
 * cache vira miss, nunca erro de autenticacao.</p>
 */
public class CachedUserPrincipalResolver implements RolePrincipalResolver {

    static final Duration PRINCIPAL_TTL = Duration.ofSeconds(30);

    private final RolePrincipalResolver delegate;
    private final UserRepository userRepository;
    private final CachePort cache;

    public CachedUserPrincipalResolver(
            RolePrincipalResolver delegate,
            UserRepository userRepository,
            CachePort cache
    ) {
        this.delegate = Objects.requireNonNull(delegate);
        this.userRepository = Objects.requireNonNull(userRepository);
        this.cache = Objects.requireNonNull(cache);
    }

    @Override
    public Roles role() {
        return delegate.role();
    }

    @Override
    public AuthenticatedUser resolve(TokenContent content) {
        if (content == null || content.id() == null || content.tokenVersion() == null) {
            return delegate.resolve(content);
        }
        String key = PrincipalCacheKeys.userKey(content.id());
        Optional<UserPrincipalSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            UserPrincipalSnapshot snapshot = hit.get();
            if (!Objects.equals(snapshot.tokenVersion(), content.tokenVersion())) {
                throw new SessionExpiredException();
            }
            if (snapshot.isBannedAt(LocalDateTime.now())) {
                throw new UserBannedFromGameException();
            }
            return snapshot.toPrincipal();
        }

        AuthenticatedUser resolved = delegate.resolve(content);
        User user = userRepository.find(content.id()).orElseThrow(UserNotFoundException::new);
        UserPrincipalSnapshot snapshot = new UserPrincipalSnapshot(
                user.getUserId(),
                user.getUsername(),
                user.getTokenVersion(),
                user.getBanInfo() == null ? null : user.getBanInfo().type(),
                user.getBanInfo() == null ? null : user.getBanInfo().expiresAt());
        cache.set(key, CacheJson.write(snapshot), PRINCIPAL_TTL);
        return resolved;
    }

    private Optional<UserPrincipalSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, UserPrincipalSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }
}
