package com.letraaletra.api.features.items.infrastructure.cache;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.catalog.ItemFilter;
import com.letraaletra.api.features.items.domain.catalog.ItemsPage;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.effect.NicknameChangeEffect;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;
import com.letraaletra.api.features.items.domain.repository.ItemRepository;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedItemRepository Unit Tests")
class CachedItemRepositoryTest {

    private InMemoryCachePort cache;
    private FakeItemRepository delegate;
    private CachedItemRepository repository;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        delegate = new FakeItemRepository();
        repository = new CachedItemRepository(delegate, cache,
                new AfterCommitRunner(new ImmediateTransactionSynchronizationRegistry()));
    }

    @Test
    @DisplayName("hit nao deve chamar o delegate")
    void hitShouldSkipDelegate() {
        EquippableItem avatar = EquippableItem.create(
                "Avatar", EquippableContext.PROFILE, EquippableCategory.AVATAR, "/assets/avatar.png");
        delegate.put(avatar);
        cache.set(CachedItemRepository.itemKey(avatar.getId(), "0"),
                com.letraaletra.api.shared.infrastructure.cache.CacheJson.write(
                        ItemSnapshot.fromDomain(avatar)),
                CachedItemRepository.ITEM_TTL);

        Item result = repository.getById(avatar.getId());

        assertEquals(avatar.getId(), result.getId());
        assertEquals(0, delegate.findByIdCalls.get());
    }

    @Test
    @DisplayName("miss deve carregar delegado e gravar snapshot")
    void missShouldLoadAndStore() {
        ConsumableItem boost = ConsumableItem.create(
                "XP Boost", new PercentageTimedEffect(EffectType.XP_BOOST_PCT, 50, 60));
        delegate.put(boost);

        Item result = repository.getById(boost.getId());

        assertEquals(boost.getId(), result.getId());
        assertEquals(1, delegate.findByIdCalls.get());
        assertTrue(cache.contains(CachedItemRepository.itemKey(boost.getId(), "0")));
        assertEquals("XP Boost", result.getName());
    }

    @Test
    @DisplayName("save deve evictar item e bumpa versao do namespace")
    void saveShouldEvictAndBumpVersion() {
        ConsumableItem boost = ConsumableItem.create(
                "XP Boost", new PercentageTimedEffect(EffectType.XP_BOOST_PCT, 50, 60));
        delegate.put(boost);
        cache.set(CachedItemRepository.itemKey(boost.getId(), "0"), "x", CachedItemRepository.ITEM_TTL);

        repository.save(boost);

        assertEquals(1, delegate.saveCalls.get());
        assertEquals("1", cache.get(CachedItemRepository.VERSION_KEY).orElseThrow());
    }

    @Test
    @DisplayName("findByIds deve resolver hits e carregar so ausentes")
    void findByIdsShouldLoadOnlyMissing() {
        EquippableItem avatar = EquippableItem.create(
                "Avatar", EquippableContext.PROFILE, EquippableCategory.AVATAR, "/assets/avatar.png");
        ConsumableItem boost = ConsumableItem.create(
                "XP Boost", new NicknameChangeEffect());
        delegate.put(avatar);
        delegate.put(boost);
        cache.set(CachedItemRepository.itemKey(avatar.getId(), "0"),
                com.letraaletra.api.shared.infrastructure.cache.CacheJson.write(
                        ItemSnapshot.fromDomain(avatar)),
                CachedItemRepository.ITEM_TTL);

        List<Item> result = repository.findByIds(List.of(avatar.getId(), boost.getId()));

        assertEquals(2, result.size());
        assertEquals(1, delegate.findByIdsCalls.get());
    }

    private static final class FakeItemRepository implements ItemRepository {

        private final Map<UUID, Item> items = new java.util.concurrent.ConcurrentHashMap<>();
        private final AtomicInteger findByIdCalls = new AtomicInteger();
        private final AtomicInteger findByIdsCalls = new AtomicInteger();
        private final AtomicInteger saveCalls = new AtomicInteger();

        void put(Item item) {
            items.put(item.getId(), item);
        }

        @Override
        public void save(Item item) {
            saveCalls.incrementAndGet();
            items.put(item.getId(), item);
        }

        @Override
        public Optional<Item> findById(UUID itemId) {
            findByIdCalls.incrementAndGet();
            return Optional.ofNullable(items.get(itemId));
        }

        @Override
        public List<Item> findByIds(Collection<UUID> itemIds) {
            findByIdsCalls.incrementAndGet();
            return itemIds.stream().map(items::get).filter(java.util.Objects::nonNull).toList();
        }

        @Override
        public Optional<Item> findByName(String name) {
            return items.values().stream().filter(item -> item.getName().equals(name)).findFirst();
        }

        @Override
        public PageResult<Item> findAll(ItemFilter filter, ItemsPage page) {
            return new PageResult<>(List.copyOf(items.values()), items.size(), page.page(), page.size(), page.sort());
        }

        @Override
        public void delete(Item item) {
            items.remove(item.getId());
        }
    }
}
