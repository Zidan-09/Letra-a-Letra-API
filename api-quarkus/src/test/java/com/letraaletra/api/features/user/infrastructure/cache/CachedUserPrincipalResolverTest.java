package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.UsersPage;
import com.letraaletra.api.features.user.domain.ban.BanInfo;
import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.features.user.domain.ban.exception.UserBannedFromGameException;
import com.letraaletra.api.features.user.domain.exception.UserNotFoundException;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.exception.SessionExpiredException;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedUserPrincipalResolver Security Tests (REDIS_CACHE_PLAN §11.2)")
class CachedUserPrincipalResolverTest {

    private InMemoryCachePort cache;
    private FakeRawResolver raw;
    private FakeUserRepository repository;
    private CachedUserPrincipalResolver resolver;

    private final UUID userId = UUID.randomUUID();
    private final UUID tokenVersion = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        repository = new FakeUserRepository();
        raw = new FakeRawResolver(repository);
        resolver = new CachedUserPrincipalResolver(raw, repository, cache);
    }

    private User activeUser() {
        return User.restore(userId, "nick", "n@example.com", "hash", tokenVersion, null, null,
                BanInfo.create(), null, null, null, LocalDateTime.now());
    }

    private TokenContent token(UUID version) {
        return new TokenContent(userId, Roles.USER, version);
    }

    @Test
    @DisplayName("hit nao chama o delegate e devolve o principal do snapshot")
    void hitShouldSkipDelegate() {
        repository.user.set(activeUser());
        cache.set(PrincipalCacheKeys.userKey(userId),
                CacheJson.write(new UserPrincipalSnapshot(userId, "nick", tokenVersion, null, null)),
                Duration.ofSeconds(30));

        AuthenticatedUser principal = resolver.resolve(token(tokenVersion));

        assertEquals(0, raw.calls.get());
        assertEquals(userId, principal.auth());
        assertEquals("nick", principal.name());
        assertFalse(principal.isAdmin());
    }

    @Test
    @DisplayName("§11.2 token com tokenVersion velha + snapshot em cache ⇒ SessionExpired no hit")
    void staleTokenShouldFailOnHit() {
        repository.user.set(activeUser());
        cache.set(PrincipalCacheKeys.userKey(userId),
                CacheJson.write(new UserPrincipalSnapshot(userId, "nick", tokenVersion, null, null)),
                Duration.ofSeconds(30));

        assertThrows(SessionExpiredException.class,
                () -> resolver.resolve(token(UUID.randomUUID())));
        assertEquals(0, raw.calls.get());
    }

    @Test
    @DisplayName("§11.2 banido no snapshot ⇒ UserBannedFromGameException no hit")
    void bannedSnapshotShouldRejectOnHit() {
        cache.set(PrincipalCacheKeys.userKey(userId),
                CacheJson.write(new UserPrincipalSnapshot(
                        userId, "nick", tokenVersion, BanType.PERMANENT, null)),
                Duration.ofSeconds(30));

        assertThrows(UserBannedFromGameException.class,
                () -> resolver.resolve(token(tokenVersion)));
        assertEquals(0, raw.calls.get());
    }

    @Test
    @DisplayName("§11.2/§6.6.4 ban expirado no snapshot ⇒ nao banido (regra dentro do hit)")
    void expiredBanShouldNotBeBannedOnHit() {
        cache.set(PrincipalCacheKeys.userKey(userId),
                CacheJson.write(new UserPrincipalSnapshot(
                        userId, "nick", tokenVersion, BanType.TEMPORARY, LocalDateTime.now().minusMinutes(5))),
                Duration.ofSeconds(30));

        AuthenticatedUser principal = resolver.resolve(token(tokenVersion));

        assertEquals(userId, principal.auth());
        assertEquals(0, raw.calls.get());
    }

    @Test
    @DisplayName("miss delega 1x, grava snapshot sem segredos e hit seguinte nao chama o delegate")
    void missShouldStoreSecretFreeSnapshot() {
        repository.user.set(activeUser());

        resolver.resolve(token(tokenVersion));

        assertEquals(1, raw.calls.get());
        String key = PrincipalCacheKeys.userKey(userId);
        assertTrue(cache.contains(key));
        String json = cache.get(key).orElseThrow();
        assertFalse(json.contains("hash"));
        assertFalse(json.contains("passwordHash"));
        assertFalse(json.contains("googleId"));

        resolver.resolve(token(tokenVersion));
        assertEquals(1, raw.calls.get());
    }

    @Test
    @DisplayName("rotacao de tokenVersion no banco + eviccao ⇒ token antigo recusado no reload")
    void rotationAfterEvictionShouldRejectOldToken() {
        repository.user.set(activeUser());
        resolver.resolve(token(tokenVersion));
        assertTrue(cache.contains(PrincipalCacheKeys.userKey(userId)));

        UUID newVersion = UUID.randomUUID();
        repository.user.set(User.restore(userId, "nick", "n@example.com", "hash", newVersion, null, null,
                BanInfo.create(), null, null, null, LocalDateTime.now()));
        cache.evict(PrincipalCacheKeys.userKey(userId));
        raw.calls.set(0);

        assertThrows(SessionExpiredException.class, () -> resolver.resolve(token(tokenVersion)));
        assertEquals(1, raw.calls.get());
    }

    @Test
    @DisplayName("usuario inexistente propaga UserNotFoundException sem gravar cache")
    void unknownUserShouldNotCache() {
        repository.user.set(null);

        assertThrows(UserNotFoundException.class, () -> resolver.resolve(token(tokenVersion)));
        assertFalse(cache.contains(PrincipalCacheKeys.userKey(userId)));
    }

    private static final class FakeRawResolver implements RolePrincipalResolver {
        private final AtomicInteger calls = new AtomicInteger();
        private final FakeUserRepository repository;

        FakeRawResolver(FakeUserRepository repository) {
            this.repository = repository;
        }

        @Override
        public Roles role() {
            return Roles.USER;
        }

        @Override
        public AuthenticatedUser resolve(TokenContent content) {
            calls.incrementAndGet();
            User user = repository.find(content.id()).orElseThrow(UserNotFoundException::new);
            if (user.isBanned()) {
                throw new UserBannedFromGameException();
            }
            if (!user.getTokenVersion().equals(content.tokenVersion())) {
                throw new SessionExpiredException();
            }
            return new AuthenticatedUser(user.getUserId(), user.getUsername(), false, false);
        }
    }

    private static final class FakeUserRepository implements UserRepository {
        private final AtomicReference<User> user = new AtomicReference<>();

        @Override public void save(User u) { user.set(u); }
        @Override public void saveAll(List<User> users) { }
        @Override public Optional<User> find(UUID id) { return Optional.ofNullable(user.get()); }
        @Override public Optional<User> findByIdForUpdate(UUID id) { return Optional.ofNullable(user.get()); }
        @Override public boolean linkEmailPassword(UUID u, String email, String passwordHash) { return false; }
        @Override public boolean linkGoogle(UUID u, String email, String googleId) { return false; }
        @Override public boolean exists(UUID id) { return user.get() != null; }
        @Override public List<User> findUsersById(List<UUID> ids) { return List.of(); }
        @Override public Optional<User> findByUsername(String username) { return Optional.empty(); }
        @Override public Optional<User> findByEmail(String email) { return Optional.empty(); }
        @Override public Optional<User> findByGoogleId(String googleId) { return Optional.empty(); }
        @Override public boolean existsByNickname(String nickname) { return false; }
        @Override public boolean existsByEmail(String email) { return false; }
        @Override public long countUsers() { return 0; }
        @Override public PageResult<User> get(UsersPage page) { return null; }
        @Override public PageResult<User> search(String search, UsersPage page) { return null; }
    }
}
