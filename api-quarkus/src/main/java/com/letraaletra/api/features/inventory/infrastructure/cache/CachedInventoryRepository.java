package com.letraaletra.api.features.inventory.infrastructure.cache;

import com.letraaletra.api.features.inventory.domain.UserItem;
import com.letraaletra.api.features.inventory.domain.repository.InventoryRepository;
import com.letraaletra.api.features.user.infrastructure.cache.UserCacheKeys;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Decorador somente-escrita de {@link InventoryRepository} (REDIS_CACHE_PLAN.md Fase 4).
 *
 * <p>Leituras delegam sem cachear (o cache de inventario proprio vive no
 * decorador do caso de uso, para nunca servir a rota S1 de outro usuario).
 * Toda escrita — ponto de convergencia de consume/equip/revoke/grant,
 * compra e rewards via {@code InventoryPersistence} — evicta after-commit
 * inventario + perfil do dono (equipados mudam o perfil).</p>
 */
public class CachedInventoryRepository implements InventoryRepository {

    private final InventoryRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedInventoryRepository(InventoryRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public List<UserItem> findItemsByOwner(UUID ownerId) {
        return delegate.findItemsByOwner(ownerId);
    }

    @Override
    public Map<UUID, List<UserItem>> findItemsByOwners(java.util.Collection<UUID> ownerIds) {
        return delegate.findItemsByOwners(ownerIds);
    }

    @Override
    public void saveItem(UUID ownerId, UserItem item) {
        delegate.saveItem(ownerId, item);
        afterCommit.run(() -> UserCacheKeys.evictInventoryAndProfile(cache, ownerId));
    }

    @Override
    public void saveItems(UUID ownerId, List<UserItem> items) {
        delegate.saveItems(ownerId, items);
        afterCommit.run(() -> UserCacheKeys.evictInventoryAndProfile(cache, ownerId));
    }

    @Override
    public void deleteItemsByOwner(UUID ownerId) {
        delegate.deleteItemsByOwner(ownerId);
        afterCommit.run(() -> UserCacheKeys.evictInventoryAndProfile(cache, ownerId));
    }
}
