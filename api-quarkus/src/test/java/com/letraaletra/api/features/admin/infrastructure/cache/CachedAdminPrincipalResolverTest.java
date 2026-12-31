package com.letraaletra.api.features.admin.infrastructure.cache;

import com.letraaletra.api.features.admin.domain.Admin;
import com.letraaletra.api.features.admin.domain.AdminsPage;
import com.letraaletra.api.features.admin.domain.exception.AdminNotFoundException;
import com.letraaletra.api.features.admin.domain.exception.PermissionDeniedException;
import com.letraaletra.api.features.admin.domain.permission.Permission;
import com.letraaletra.api.features.admin.domain.permission.Permissions;
import com.letraaletra.api.features.admin.domain.repository.AdminRepository;
import com.letraaletra.api.shared.application.port.AdminChecker;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.exception.SessionExpiredException;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.security.PermissionAction;
import com.letraaletra.api.shared.domain.security.PermissionKey;
import com.letraaletra.api.shared.domain.security.RolePrincipalResolver;
import com.letraaletra.api.shared.domain.security.Roles;
import com.letraaletra.api.shared.domain.security.TokenContent;
import com.letraaletra.api.shared.domain.security.exceptions.UserIsNotAdminException;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.cache.ImmediateTransactionSynchronizationRegistry;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedAdminPrincipalResolver/Checker Security Tests (REDIS_CACHE_PLAN §11.2)")
class CachedAdminPrincipalResolverTest {

    private InMemoryCachePort cache;
    private FakeRawResolver rawResolver;
    private FakeRawChecker rawChecker;
    private FakeAdminRepository repository;
    private CachedAdminPrincipalResolver resolver;
    private CachedCheckIfIsAdminService checker;

    private final UUID adminId = UUID.randomUUID();
    private final UUID tokenVersion = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        rawResolver = new FakeRawResolver();
        repository = new FakeAdminRepository();
        rawChecker = new FakeRawChecker(repository);
        resolver = new CachedAdminPrincipalResolver(rawResolver, repository, cache);
        checker = new CachedCheckIfIsAdminService(rawChecker, repository, cache);
    }

    private Admin adminWith(Permission permission) {
        Permissions permissions = new Permissions();
        if (permission != null) {
            permissions.set(permission);
        }
        return Admin.restore(adminId, "root", "root@example.com", "hash", tokenVersion, false,
                permissions, LocalDateTime.now());
    }

    private TokenContent token(UUID version) {
        return new TokenContent(adminId, Roles.ADMIN, version);
    }

    @Test
    @DisplayName("hit nao chama o delegate e preserva isSuper do snapshot")
    void hitShouldSkipDelegate() {
        cache.set(PrincipalCacheKeys.adminKey(adminId),
                CacheJson.write(AdminPrincipalSnapshot.of(adminId, "root", tokenVersion, true, Map.of())),
                Duration.ofSeconds(30));

        AuthenticatedUser principal = resolver.resolve(token(tokenVersion));

        assertEquals(0, rawResolver.calls.get());
        assertEquals(adminId, principal.auth());
        assertTrue(principal.isAdmin());
        assertTrue(principal.isSuper());
    }

    @Test
    @DisplayName("§11.2 token com tokenVersion velha + snapshot em cache ⇒ SessionExpired no hit")
    void staleTokenShouldFailOnHit() {
        cache.set(PrincipalCacheKeys.adminKey(adminId),
                CacheJson.write(AdminPrincipalSnapshot.of(adminId, "root", tokenVersion, false, Map.of())),
                Duration.ofSeconds(30));

        assertThrows(SessionExpiredException.class,
                () -> resolver.resolve(token(UUID.randomUUID())));
        assertEquals(0, rawResolver.calls.get());
    }

    @Test
    @DisplayName("miss grava snapshot sem passwordHash/e-mail")
    void missShouldStoreSecretFreeSnapshot() {
        repository.admin.set(adminWith(new Permission(PermissionKey.USER, Set.of(PermissionAction.VIEW))));

        resolver.resolve(token(tokenVersion));

        assertEquals(1, rawResolver.calls.get());
        String json = cache.get(PrincipalCacheKeys.adminKey(adminId)).orElseThrow();
        assertFalse(json.contains("hash"));
        assertFalse(json.contains("passwordHash"));
        assertFalse(json.contains("root@example.com"));
    }

    @Test
    @DisplayName("§11.2 permissao revogada ⇒ AdminChecker nega apos eviccao (hit e miss)")
    void revokedPermissionShouldDeny() {
        repository.admin.set(adminWith(new Permission(PermissionKey.USER, Set.of(PermissionAction.VIEW))));
        AuthenticatedUser principal = new AuthenticatedUser(adminId, "root", true, false);

        checker.check(principal, PermissionKey.USER, PermissionAction.VIEW);
        assertEquals(1, rawChecker.calls.get());

        checker.check(principal, PermissionKey.USER, PermissionAction.VIEW);
        assertEquals(1, rawChecker.calls.get());

        repository.admin.set(adminWith(null));
        cache.evict(PrincipalCacheKeys.adminKey(adminId));

        assertThrows(PermissionDeniedException.class,
                () -> rawChecker.check(principal, PermissionKey.USER, PermissionAction.VIEW));
        assertThrows(PermissionDeniedException.class,
                () -> checker.check(principal, PermissionKey.USER, PermissionAction.VIEW));
    }

    @Test
    @DisplayName("checker nega nao-admin antes de qualquer hit")
    void nonAdminShouldBeDeniedBeforeHit() {
        AuthenticatedUser principal = new AuthenticatedUser(adminId, "x", false, false);

        assertThrows(UserIsNotAdminException.class,
                () -> checker.check(principal, PermissionKey.USER, PermissionAction.VIEW));
        assertEquals(0, rawChecker.calls.get());
    }

    @Test
    @DisplayName("CachedAdminRepository.save/delete evictam o snapshot de principal")
    void adminWritesShouldEvictPrincipal() {
        AfterCommitRunner afterCommit = new AfterCommitRunner(new ImmediateTransactionSynchronizationRegistry());
        CachedAdminRepository repositoryWithEviction = new CachedAdminRepository(repository, cache, afterCommit);
        Admin admin = adminWith(null);

        cache.set(PrincipalCacheKeys.adminKey(adminId), "x", Duration.ofSeconds(30));
        repositoryWithEviction.save(admin);
        assertFalse(cache.contains(PrincipalCacheKeys.adminKey(adminId)));
        assertEquals(1, repository.saveCalls.get());

        cache.set(PrincipalCacheKeys.adminKey(adminId), "x", Duration.ofSeconds(30));
        repositoryWithEviction.delete(admin);
        assertFalse(cache.contains(PrincipalCacheKeys.adminKey(adminId)));
    }

    @Test
    @DisplayName("admin inexistente propaga AdminNotFoundException sem gravar cache")
    void unknownAdminShouldNotCache() {
        repository.admin.set(null);

        assertThrows(AdminNotFoundException.class, () -> resolver.resolve(token(tokenVersion)));
        assertFalse(cache.contains(PrincipalCacheKeys.adminKey(adminId)));
    }

    private static final class FakeRawResolver implements RolePrincipalResolver {
        private final AtomicInteger calls = new AtomicInteger();

        @Override public Roles role() { return Roles.ADMIN; }

        @Override public AuthenticatedUser resolve(TokenContent content) {
            calls.incrementAndGet();
            return new AuthenticatedUser(content.id(), "root", true, false);
        }
    }

    private static final class FakeRawChecker implements AdminChecker {
        private final AtomicInteger calls = new AtomicInteger();
        private final FakeAdminRepository repository;

        FakeRawChecker() {
            this(null);
        }

        FakeRawChecker(FakeAdminRepository repository) {
            this.repository = repository;
        }

        @Override public void check(AuthenticatedUser principal, PermissionKey key, PermissionAction action) {
            calls.incrementAndGet();
            if (!principal.isAdmin()) {
                throw new UserIsNotAdminException();
            }
            if (repository != null) {
                Admin admin = repository.find(principal.auth()).orElseThrow(AdminNotFoundException::new);
                if (!admin.getPermissions().can(key, action)) {
                    throw new PermissionDeniedException();
                }
            }
        }
    }

    private static final class FakeAdminRepository implements AdminRepository {
        private final AtomicReference<Admin> admin = new AtomicReference<>();
        private final AtomicInteger saveCalls = new AtomicInteger();

        @Override public void save(Admin a) { saveCalls.incrementAndGet(); admin.set(a); }
        @Override public void delete(Admin a) { admin.set(null); }
        @Override public Optional<Admin> find(UUID id) { return Optional.ofNullable(admin.get()); }
        @Override public Optional<Admin> findByEmail(String email) { return Optional.empty(); }
        @Override public boolean existsByEmail(String email) { return false; }
        @Override public PageResult<Admin> getAdmins(AdminsPage page) { return null; }
        @Override public long count() { return 0; }
    }
}
