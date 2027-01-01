package com.letraaletra.api.features.levels.infrastructure.cache;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelReward;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.shared.infrastructure.cache.ImmediateTransactionSynchronizationRegistry;
import com.letraaletra.api.shared.infrastructure.cache.InMemoryCachePort;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("CachedLevelRepository Unit Tests")
class CachedLevelRepositoryTest {

    private InMemoryCachePort cache;
    private FakeLevelRepository delegate;
    private CachedLevelRepository repository;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCachePort();
        delegate = new FakeLevelRepository();
        repository = new CachedLevelRepository(delegate, cache,
                new AfterCommitRunner(new ImmediateTransactionSynchronizationRegistry()));
    }

    private Level sampleLevel(int value) {
        return new Level(
                UUID.randomUUID(),
                value,
                List.of(new LevelReward(UUID.randomUUID(), new SoftCoinsReward(50))));
    }

    @Test
    @DisplayName("find em hit nao chama o delegate")
    void findHitShouldSkipDelegate() {
        Level level = sampleLevel(3);
        cache.set(CachedLevelRepository.levelKey(level.getLevelId()),
                com.letraaletra.api.shared.infrastructure.cache.CacheJson.write(
                        LevelSnapshot.fromDomain(level)),
                CachedLevelRepository.LEVEL_TTL);

        Optional<Level> result = repository.find(level.getLevelId());

        assertTrue(result.isPresent());
        assertEquals(3, result.get().getLevel());
        assertEquals(0, delegate.findCalls.get());
    }

    @Test
    @DisplayName("find em miss grava por id e por valor")
    void findMissShouldStoreByIdAndValue() {
        Level level = sampleLevel(7);
        delegate.put(level);

        repository.find(level.getLevelId());

        assertEquals(1, delegate.findCalls.get());
        assertTrue(cache.contains(CachedLevelRepository.levelKey(level.getLevelId())));
        assertTrue(cache.contains(CachedLevelRepository.valueKey(7)));
    }

    @Test
    @DisplayName("findBiggestLevel em hit devolve valor cacheado sem delegate")
    void biggestHitShouldSkipDelegate() {
        cache.set(CachedLevelRepository.BIGGEST_KEY, "42", CachedLevelRepository.LEVEL_TTL);

        int result = repository.findBiggestLevel();

        assertEquals(42, result);
        assertEquals(0, delegate.biggestCalls.get());
    }

    @Test
    @DisplayName("save deve evictar id, valor, maior nivel e bumpar versao de paginas")
    void saveShouldEvictKeysAndBumpVersion() {
        Level level = sampleLevel(9);
        delegate.put(level);
        cache.set(CachedLevelRepository.levelKey(level.getLevelId()), "x", CachedLevelRepository.LEVEL_TTL);
        cache.set(CachedLevelRepository.valueKey(9), "y", CachedLevelRepository.LEVEL_TTL);
        cache.set(CachedLevelRepository.BIGGEST_KEY, "9", CachedLevelRepository.LEVEL_TTL);
        String pageKeyBefore = CachedLevelRepository.pageKey(
                new LevelsPage(0, 20, SortSpec.unsorted()), repository.currentVersion());

        repository.save(level);

        assertFalse(cache.contains(CachedLevelRepository.levelKey(level.getLevelId())));
        assertFalse(cache.contains(CachedLevelRepository.valueKey(9)));
        assertFalse(cache.contains(CachedLevelRepository.BIGGEST_KEY));
        assertEquals("1", cache.get(CachedLevelRepository.VERSION_KEY).orElseThrow());
        assertEquals("levels:page:v1:0:20:", CachedLevelRepository.pageKey(
                new LevelsPage(0, 20, SortSpec.unsorted()), repository.currentVersion()));
        assertFalse(pageKeyBefore.equals(CachedLevelRepository.pageKey(
                new LevelsPage(0, 20, SortSpec.unsorted()), repository.currentVersion())));
    }

    @Test
    @DisplayName("get paginado em hit devolve conteudo e total sem delegate")
    void getHitShouldReturnPage() {
        Level level = sampleLevel(5);
        LevelsPage page = new LevelsPage(0, 20, SortSpec.unsorted());
        String key = CachedLevelRepository.pageKey(page, repository.currentVersion());
        cache.set(key,
                com.letraaletra.api.shared.infrastructure.cache.CacheJson.write(
                        new CachedLevelRepository.PageSnapshot(
                                List.of(LevelSnapshot.fromDomain(level)), 1, 0, 20)),
                CachedLevelRepository.LEVEL_TTL);

        PageResult<Level> result = repository.get(page);

        assertEquals(1, result.getContent().size());
        assertEquals(1, result.getTotalElements());
        assertEquals(0, delegate.getCalls.get());
    }

    @Test
    @DisplayName("get paginado em miss grava snapshot e devolve conteudo sem delegate na 2a chamada")
    void getMissShouldStorePageAndServeSecondCallFromCache() {
        Level level = sampleLevel(5);
        delegate.put(level);

        PageResult<Level> first = repository.get(new LevelsPage(0, 20, SortSpec.unsorted()));
        PageResult<Level> second = repository.get(new LevelsPage(0, 20, SortSpec.unsorted()));

        assertEquals(1, delegate.getCalls.get());
        assertEquals(1, first.getContent().size());
        assertEquals(1, second.getContent().size());
        assertEquals(5, second.getContent().get(0).getLevel());
        assertEquals(1, second.getTotalElements());
    }

    private static final class FakeLevelRepository implements LevelRepository {

        private final Map<UUID, Level> levels = new ConcurrentHashMap<>();
        private final AtomicInteger findCalls = new AtomicInteger();
        private final AtomicInteger biggestCalls = new AtomicInteger();
        private final AtomicInteger getCalls = new AtomicInteger();

        void put(Level level) {
            levels.put(level.getLevelId(), level);
        }

        @Override
        public PageResult<Level> get(LevelsPage page) {
            getCalls.incrementAndGet();
            List<Level> content = List.copyOf(levels.values());
            return new PageResult<>(content, content.size(), page.page(), page.size(), page.sort());
        }

        @Override
        public boolean existsByLevel(int level) {
            return levels.values().stream().anyMatch(candidate -> candidate.getLevel() == level);
        }

        @Override
        public void delete(Level level) {
            levels.remove(level.getLevelId());
        }

        @Override
        public Optional<Level> find(UUID id) {
            findCalls.incrementAndGet();
            return Optional.ofNullable(levels.get(id));
        }

        @Override
        public Optional<Level> findByLevel(int level) {
            return levels.values().stream().filter(candidate -> candidate.getLevel() == level).findFirst();
        }

        @Override
        public int findBiggestLevel() {
            biggestCalls.incrementAndGet();
            return levels.values().stream().mapToInt(Level::getLevel).max().orElse(0);
        }

        @Override
        public void save(Level level) {
            levels.put(level.getLevelId(), level);
        }
    }
}
