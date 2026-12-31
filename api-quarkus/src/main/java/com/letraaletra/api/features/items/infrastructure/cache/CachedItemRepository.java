package com.letraaletra.api.features.items.infrastructure.cache;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.features.items.domain.exception.ItemNotFoundException;
import com.letraaletra.api.features.items.domain.repository.ItemLookup;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Decorador cache-aside de {@link ItemRepository}/{@link ItemLookup}
 * (REDIS_CACHE_PLAN.md §6.4-A/Fase 2).
 *
 * <p>TTL 300 s ±20% (jitter no adapter). A chave de cada item inclui a
 * versao do namespace {@code items:version}: escritas de catalogo fazem
 * INCR da versao (sem varrer chaves) e invalida tambem os snapshots de
 * perfil/inventario das fases seguintes. Falhas de cache = miss (fail-open).</p>
 */
public class CachedItemRepository implements ItemRepository, ItemLookup {

    static final Duration ITEM_TTL = Duration.ofSeconds(300);
    public static final String VERSION_KEY = "items:version";

    private final ItemRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedItemRepository(ItemRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public Optional<Item> findById(UUID itemId) {
        if (itemId == null) {
            return delegate.findById(itemId);
        }
        String key = itemKey(itemId, currentVersion());
        Optional<ItemSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return Optional.of(hit.get().toDomain());
        }
        Optional<Item> loaded = delegate.findById(itemId);
        loaded.ifPresent(item -> cache.set(key, CacheJson.write(ItemSnapshot.fromDomain(item)), ITEM_TTL));
        return loaded;
    }

    @Override
    public List<Item> findByIds(Collection<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return List.of();
        }
        String version = currentVersion();
        Set<UUID> distinct = new LinkedHashSet<>(itemIds);
        Map<UUID, Item> found = new LinkedHashMap<>();
        List<UUID> missing = new ArrayList<>();
        for (UUID itemId : distinct) {
            Optional<ItemSnapshot> hit = readSnapshot(itemKey(itemId, version));
            if (hit.isPresent()) {
                found.put(itemId, hit.get().toDomain());
            } else {
                missing.add(itemId);
            }
        }
        if (!missing.isEmpty()) {
            for (Item item : delegate.findByIds(missing)) {
                found.put(item.getId(), item);
                cache.set(itemKey(item.getId(), version), CacheJson.write(ItemSnapshot.fromDomain(item)), ITEM_TTL);
            }
        }
        List<Item> result = new ArrayList<>(found.size());
        for (UUID itemId : distinct) {
            Item item = found.get(itemId);
            if (item != null) {
                result.add(item);
            }
        }
        return result;
    }

    @Override
    public Map<UUID, Item> getByIds(Collection<UUID> itemIds) {
        Map<UUID, Item> result = new LinkedHashMap<>();
        if (itemIds == null || itemIds.isEmpty()) {
            return result;
        }
        String version = currentVersion();
        Set<UUID> distinct = new LinkedHashSet<>(itemIds);
        List<UUID> missing = new ArrayList<>();
        for (UUID itemId : distinct) {
            Optional<ItemSnapshot> hit = readSnapshot(itemKey(itemId, version));
            if (hit.isPresent()) {
                result.put(itemId, hit.get().toDomain());
            } else {
                missing.add(itemId);
            }
        }
        if (!missing.isEmpty()) {
            Map<UUID, Item> loaded = new LinkedHashMap<>();
            for (Item item : delegate.findByIds(missing)) {
                loaded.put(item.getId(), item);
            }
            for (UUID missingId : missing) {
                if (!loaded.containsKey(missingId)) {
                    throw new ItemNotFoundException();
                }
            }
            for (Map.Entry<UUID, Item> entry : loaded.entrySet()) {
                result.put(entry.getKey(), entry.getValue());
                cache.set(itemKey(entry.getKey(), version),
                        CacheJson.write(ItemSnapshot.fromDomain(entry.getValue())), ITEM_TTL);
            }
        }
        return result;
    }

    @Override
    public Item getById(UUID itemId) {
        return findById(itemId).orElseThrow(ItemNotFoundException::new);
    }

    @Override
    public Optional<Item> findByName(String name) {
        return delegate.findByName(name);
    }

    @Override
    public PageResult<Item> findAll(ItemFilter filter, ItemsPage page) {
        return delegate.findAll(filter, page);
    }

    @Override
    public void save(Item item) {
        delegate.save(item);
        afterCommit.run(() -> {
            cache.evict(itemKey(item.getId(), currentVersion()));
            cache.increment(VERSION_KEY);
        });
    }

    @Override
    public void delete(Item item) {
        delegate.delete(item);
        afterCommit.run(() -> {
            cache.evict(itemKey(item.getId(), currentVersion()));
            cache.increment(VERSION_KEY);
        });
    }

    static String itemKey(UUID itemId, String version) {
        return "items:v" + version + ":id:" + itemId;
    }

    String currentVersion() {
        Optional<String> hit = cache.get(VERSION_KEY);
        if (hit.isPresent()) {
            return hit.get();
        }
        return "0";
    }

    private Optional<ItemSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, ItemSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }

}
