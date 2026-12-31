package com.letraaletra.api.features.levels.infrastructure.cache;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelsPage;
import com.letraaletra.api.features.levels.domain.repository.LevelRepository;
import com.letraaletra.api.shared.application.port.CachePort;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import com.letraaletra.api.shared.infrastructure.cache.CacheJson;
import com.letraaletra.api.shared.infrastructure.websocket.AfterCommitRunner;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Decorador cache-aside de {@link LevelRepository} (REDIS_CACHE_PLAN.md
 * Fase 2): lista paginada por chave normalizada, detalhe por id e por
 * valor, e maior nivel — TTL 300 s.
 *
 * <p>{@code existsByLevel} nao e cacheado (checagem de escrita admin,
 * precisa ser autoritativa).</p>
 */
public class CachedLevelRepository implements LevelRepository {

    static final Duration LEVEL_TTL = Duration.ofSeconds(300);
    static final String BIGGEST_KEY = "levels:biggest";
    static final String LIST_PREFIX = "levels:page:";
    static final String VERSION_KEY = "levels:version";

    private final LevelRepository delegate;
    private final CachePort cache;
    private final AfterCommitRunner afterCommit;

    public CachedLevelRepository(LevelRepository delegate, CachePort cache, AfterCommitRunner afterCommit) {
        this.delegate = Objects.requireNonNull(delegate);
        this.cache = Objects.requireNonNull(cache);
        this.afterCommit = Objects.requireNonNull(afterCommit);
    }

    @Override
    public PageResult<Level> get(LevelsPage page) {
        String key = pageKey(page, currentVersion());
        Optional<PageSnapshot> hit = readPage(key);
        if (hit.isPresent()) {
            return hit.get().toPageResult(page.sort());
        }
        PageResult<Level> loaded = delegate.get(page);
        cache.set(key, CacheJson.write(PageSnapshot.fromDomain(loaded)), LEVEL_TTL);
        loaded.getContent().forEach(level -> cache.set(levelKey(level.getLevelId()),
                CacheJson.write(LevelSnapshot.fromDomain(level)), LEVEL_TTL));
        return loaded;
    }

    @Override
    public boolean existsByLevel(int level) {
        return delegate.existsByLevel(level);
    }

    @Override
    public Optional<Level> find(UUID id) {
        if (id == null) {
            return delegate.find(id);
        }
        String key = levelKey(id);
        Optional<LevelSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return Optional.of(hit.get().toDomain());
        }
        Optional<Level> loaded = delegate.find(id);
        loaded.ifPresent(level -> {
            cache.set(key, CacheJson.write(LevelSnapshot.fromDomain(level)), LEVEL_TTL);
            cache.set(valueKey(level.getLevel()), CacheJson.write(LevelSnapshot.fromDomain(level)), LEVEL_TTL);
        });
        return loaded;
    }

    @Override
    public Optional<Level> findByLevel(int level) {
        String key = valueKey(level);
        Optional<LevelSnapshot> hit = readSnapshot(key);
        if (hit.isPresent()) {
            return Optional.of(hit.get().toDomain());
        }
        Optional<Level> loaded = delegate.findByLevel(level);
        loaded.ifPresent(found -> {
            cache.set(key, CacheJson.write(LevelSnapshot.fromDomain(found)), LEVEL_TTL);
            cache.set(levelKey(found.getLevelId()), CacheJson.write(LevelSnapshot.fromDomain(found)), LEVEL_TTL);
        });
        return loaded;
    }

    @Override
    public int findBiggestLevel() {
        Optional<String> hit = cache.get(BIGGEST_KEY);
        if (hit.isPresent()) {
            try {
                return Integer.parseInt(hit.get());
            } catch (NumberFormatException ex) {
                cache.evict(BIGGEST_KEY);
            }
        }
        int biggest = delegate.findBiggestLevel();
        cache.set(BIGGEST_KEY, Integer.toString(biggest), LEVEL_TTL);
        return biggest;
    }

    @Override
    public void save(Level level) {
        delegate.save(level);
        UUID levelId = level.getLevelId();
        int value = level.getLevel();
        afterCommit.run(() -> {
            cache.evict(levelKey(levelId), valueKey(value), BIGGEST_KEY);
            cache.increment(VERSION_KEY);
        });
    }

    @Override
    public void delete(Level level) {
        delegate.delete(level);
        UUID levelId = level.getLevelId();
        int value = level.getLevel();
        afterCommit.run(() -> {
            cache.evict(levelKey(levelId), valueKey(value), BIGGEST_KEY);
            cache.increment(VERSION_KEY);
        });
    }

    static String levelKey(UUID id) {
        return "levels:id:" + id;
    }

    static String valueKey(int level) {
        return "levels:value:" + level;
    }

    static String pageKey(LevelsPage page, String version) {
        return LIST_PREFIX + "v" + version + ":" + page.page() + ":" + page.size() + ":" + CacheJson.sortKey(page.sort());
    }

    String currentVersion() {
        Optional<String> hit = cache.get(VERSION_KEY);
        return hit.isPresent() ? hit.get() : "0";
    }

    private Optional<LevelSnapshot> readSnapshot(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, LevelSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }

    private Optional<PageSnapshot> readPage(String key) {
        try {
            return cache.get(key).map(json -> CacheJson.read(json, PageSnapshot.class));
        } catch (RuntimeException ex) {
            cache.evict(key);
            return Optional.empty();
        }
    }

    /** Snapshot paginado: conteudo + metadados (sort reconstruido do input). */
    record PageSnapshot(
            List<LevelSnapshot> content,
            long totalElements,
            int pageNumber,
            int pageSize
    ) {
        static PageSnapshot fromDomain(PageResult<Level> page) {
            return new PageSnapshot(
                    page.getContent().stream().map(LevelSnapshot::fromDomain).toList(),
                    page.getTotalElements(),
                    page.getNumber(),
                    page.getSize());
        }

        PageResult<Level> toPageResult(SortSpec sort) {
            return new PageResult<>(
                    content.stream().map(LevelSnapshot::toDomain).toList(),
                    totalElements,
                    pageNumber,
                    pageSize,
                    sort);
        }
    }
}
