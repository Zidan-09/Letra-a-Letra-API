package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.inventory.infrastructure.cache.CachedInventoryRepository;
import com.letraaletra.api.features.shop.infrastructure.cache.CachedShopPurchasePort;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.shop.application.port.ShopPurchasePort;
import com.letraaletra.api.features.shop.application.port.ShopPurchaseResult;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.UsersPage;
import com.letraaletra.api.features.user.domain.repository.UserRepository;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.cache.ImmediateTransactionSynchronizationRegistry;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("User cache write hooks Unit Tests")
class UserCacheHooksTest {

    private InMemoryCachePort cache;
    private AfterCommitRunner afterCommit;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        afterCommit = new AfterCommitRunner(new ImmediateTransactionSynchronizationRegistry());
    }

    private String profileKey(UUID userId) {
        return UserCacheKeys.profileKey(userId, UserCacheKeys.itemsVersion(cache));
    }

    private String inventoryKey(UUID userId) {
        return UserCacheKeys.inventoryKey(userId, UserCacheKeys.itemsVersion(cache));
    }

    @Test
    @DisplayName("CachedUserRepository.save/saveAll evictam perfil e principal; leituras nao tocam o cache")
    void userRepositoryWritesShouldEvictProfileAndPrincipal() {
        FakeUserRepository delegate = new FakeUserRepository();
        CachedUserRepository repository = new CachedUserRepository(delegate, cache, afterCommit);
        User user = User.create("nick", "n@example.com", "hash", null);
        UUID id = user.getUserId();
        String principalKey = com.letraaletra.api.shared.infrastructure.cache.PrincipalCacheKeys.userKey(id);
        cache.set(profileKey(id), "x", java.time.Duration.ofSeconds(30));
        cache.set(principalKey, "p", java.time.Duration.ofSeconds(30));
        cache.set(inventoryKey(id), "y", java.time.Duration.ofSeconds(60));

        repository.save(user);

        assertEquals(1, delegate.saveCalls.get());
        assertFalse(cache.contains(profileKey(id)));
        assertFalse(cache.contains(principalKey));
        assertTrue(cache.contains(inventoryKey(id)));

        cache.set(profileKey(id), "x", java.time.Duration.ofSeconds(30));
        cache.set(principalKey, "p", java.time.Duration.ofSeconds(30));
        repository.saveAll(List.of(user));

        assertEquals(1, delegate.saveAllCalls.get());
        assertFalse(cache.contains(profileKey(id)));
        assertFalse(cache.contains(principalKey));

        cache.set(profileKey(id), "x", java.time.Duration.ofSeconds(30));
        cache.set(principalKey, "p", java.time.Duration.ofSeconds(30));
        repository.find(id);
        assertEquals(1, delegate.findCalls.get());
        assertTrue(cache.contains(profileKey(id)));
        assertTrue(cache.contains(principalKey));
    }

    @Test
    @DisplayName("CachedInventoryRepository escritas evictam inventario e perfil")
    void inventoryWritesShouldEvictInventoryAndProfile() {
        CachedInventoryRepository repository = new CachedInventoryRepository(
                new FakeInventoryRepository(), cache, afterCommit);
        UUID ownerId = UUID.randomUUID();
        UserItem item = UserItem.create(ownerId, UUID.randomUUID(), 1);

        cache.set(inventoryKey(ownerId), "y", java.time.Duration.ofSeconds(60));
        cache.set(profileKey(ownerId), "x", java.time.Duration.ofSeconds(30));
        repository.saveItem(ownerId, item);
        assertFalse(cache.contains(inventoryKey(ownerId)));
        assertFalse(cache.contains(profileKey(ownerId)));

        cache.set(inventoryKey(ownerId), "y", java.time.Duration.ofSeconds(60));
        repository.saveItems(ownerId, List.of(item));
        assertFalse(cache.contains(inventoryKey(ownerId)));

        cache.set(inventoryKey(ownerId), "y", java.time.Duration.ofSeconds(60));
        repository.deleteItemsByOwner(ownerId);
        assertFalse(cache.contains(inventoryKey(ownerId)));
    }

    @Test
    @DisplayName("CachedShopPurchasePort.purchase bem-sucedido evicta perfil e inventario")
    void purchaseShouldEvictAfterSuccess() {
        ShopPurchasePort port = new CachedShopPurchasePort(
                (userId, offerId) -> new ShopPurchaseResult(List.of(UUID.randomUUID()), 10, 5),
                cache, afterCommit);
        UUID userId = UUID.randomUUID();
        cache.set(profileKey(userId), "x", java.time.Duration.ofSeconds(30));
        cache.set(inventoryKey(userId), "y", java.time.Duration.ofSeconds(60));

        ShopPurchaseResult result = port.purchase(userId, UUID.randomUUID());

        assertEquals(10, result.newSoftCoins());
        assertFalse(cache.contains(profileKey(userId)));
        assertFalse(cache.contains(inventoryKey(userId)));
    }

    private static final class FakeUserRepository implements UserRepository {
        private final AtomicInteger saveCalls = new AtomicInteger();
        private final AtomicInteger saveAllCalls = new AtomicInteger();
        private final AtomicInteger findCalls = new AtomicInteger();

        @Override public void save(User user) { saveCalls.incrementAndGet(); }
        @Override public void saveAll(List<User> users) { saveAllCalls.incrementAndGet(); }
        @Override public Optional<User> find(UUID id) { findCalls.incrementAndGet(); return Optional.empty(); }
        @Override public Optional<User> findByIdForUpdate(UUID id) { return Optional.empty(); }
        @Override public boolean linkEmailPassword(UUID userId, String email, String passwordHash) { return false; }
        @Override public boolean linkGoogle(UUID userId, String email, String googleId) { return false; }
        @Override public boolean exists(UUID id) { return false; }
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

    private static final class FakeInventoryRepository implements InventoryRepository {
        @Override public List<UserItem> findItemsByOwner(UUID ownerId) { return List.of(); }
        @Override public Map<UUID, List<UserItem>> findItemsByOwners(Collection<UUID> ownerIds) { return Map.of(); }
        @Override public void saveItem(UUID ownerId, UserItem item) { }
        @Override public void deleteItemsByOwner(UUID ownerId) { }
    }
}
