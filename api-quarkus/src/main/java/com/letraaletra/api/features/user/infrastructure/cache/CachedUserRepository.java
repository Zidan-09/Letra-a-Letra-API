package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.UsersPage;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador somente-escrita de {@link UserRepository} (REDIS_CACHE_PLAN.md Fases 3-4).
 *
 * <p>Todas as leituras delegam sem cachear. Em {@code save}/{@code saveAll}
 * (ponto de convergencia de stats fim de partida, ban, nickname, wallet,
 * senha e rotacao de token) evicta after-commit o perfil do usuario
 * (Fase 4) e o snapshot de principal (Fase 3, §6.6.2).</p>
 */
public class CachedUserRepository implements UserRepository {

    private final UserRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedUserRepository(UserRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public void save(User user) {
        delegate.save(user);
        if (user != null) {
            UUID userId = user.getUserId();
            afterCommit.run(() -> {
                UserCacheKeys.evictProfile(cache, userId);
                cache.evict(PrincipalCacheKeys.userKey(userId));
            });
        }
    }

    @Override
    public void saveAll(List<User> users) {
        delegate.saveAll(users);
        if (users == null || users.isEmpty()) {
            return;
        }
        List<UUID> ids = users.stream().map(User::getUserId).toList();
        afterCommit.run(() -> ids.forEach(id -> {
            UserCacheKeys.evictProfile(cache, id);
            cache.evict(PrincipalCacheKeys.userKey(id));
        }));
    }

    @Override
    public Optional<User> find(UUID id) {
        return delegate.find(id);
    }

    @Override
    public Optional<User> findByIdForUpdate(UUID id) {
        return delegate.findByIdForUpdate(id);
    }

    @Override
    public boolean linkEmailPassword(UUID userId, String email, String passwordHash) {
        boolean linked = delegate.linkEmailPassword(userId, email, passwordHash);
        if (linked) {
            afterCommit.run(() -> {
                UserCacheKeys.evictProfile(cache, userId);
                cache.evict(PrincipalCacheKeys.userKey(userId));
            });
        }
        return linked;
    }

    @Override
    public boolean linkGoogle(UUID userId, String email, String googleId) {
        boolean linked = delegate.linkGoogle(userId, email, googleId);
        if (linked) {
            afterCommit.run(() -> {
                UserCacheKeys.evictProfile(cache, userId);
                cache.evict(PrincipalCacheKeys.userKey(userId));
            });
        }
        return linked;
    }

    @Override
    public boolean exists(UUID id) {
        return delegate.exists(id);
    }

    @Override
    public List<User> findUsersById(List<UUID> ids) {
        return delegate.findUsersById(ids);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return delegate.findByUsername(username);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return delegate.findByEmail(email);
    }

    @Override
    public Optional<User> findByGoogleId(String googleId) {
        return delegate.findByGoogleId(googleId);
    }

    @Override
    public boolean existsByNickname(String nickname) {
        return delegate.existsByNickname(nickname);
    }

    @Override
    public boolean existsByEmail(String email) {
        return delegate.existsByEmail(email);
    }

    @Override
    public long countUsers() {
        return delegate.countUsers();
    }

    @Override
    public PageResult<User> get(UsersPage page) {
        return delegate.get(page);
    }

    @Override
    public PageResult<User> search(String search, UsersPage page) {
        return delegate.search(search, page);
    }
}
