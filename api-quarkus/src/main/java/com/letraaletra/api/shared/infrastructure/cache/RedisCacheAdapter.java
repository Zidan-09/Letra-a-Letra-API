package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.shared.application.port.CachePort;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Adapter fail-open do cache Redis (§7.2/§8 do REDIS_CACHE_PLAN.md).
 *
 * <p>Regras: qualquer falha de conexao/timeout/serializacao em leitura vira
 * miss; em escrita/eviccao, log warn (com throttling) + metrica + segue o
 * fluxo. O adapter nunca lanca para o chamador. Inclui circuit-breaker
 * caseiro, jitter de TTL e single-flight por chave em {@link #getOrLoad}.</p>
 *
 * <p>Esta fase NAO cacheia endpoint nenhum: apenas a infraestrutura.</p>
 */
@ApplicationScoped
public class RedisCacheAdapter implements CachePort {

    private static final Logger LOG = Logger.getLogger(RedisCacheAdapter.class);

    private static final long WARN_THROTTLE_NANOS = Duration.ofSeconds(10).toNanos();

    private final RedisCacheConfig config;
    private final CacheMetrics metrics;
    private final Supplier<RedisCacheClient> clientSupplier;

    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final AtomicLong breakerOpenUntilNanos = new AtomicLong();
    private final AtomicLong lastWarnNanos = new AtomicLong();
    private final ConcurrentHashMap<String, Object> inFlight = new ConcurrentHashMap<>();

    @Inject
    public RedisCacheAdapter(RedisCacheConfig config, CacheMetrics metrics,
                             @io.quarkus.redis.client.RedisClientName("cache") io.quarkus.redis.client.reactive.ReactiveRedisClient reactiveClient) {
        this(config, metrics, memoizedClient(config, () -> reactiveClient));
    }

    private static Supplier<RedisCacheClient> memoizedClient(RedisCacheConfig config,
                                                             Supplier<io.quarkus.redis.client.reactive.ReactiveRedisClient> reactiveSupplier) {
        java.util.concurrent.atomic.AtomicReference<RedisCacheClient> ref =
                new java.util.concurrent.atomic.AtomicReference<>();
        return () -> {
            if (!config.enabled()) {
                return null;
            }
            return ref.updateAndGet(client -> client != null ? client
                    : reactiveSupplier.get() == null ? null
                    : new QuarkusRedisCacheClient(reactiveSupplier.get(), config.redis().commandTimeout()));
        };
    }

    RedisCacheAdapter(RedisCacheConfig config, CacheMetrics metrics, Supplier<RedisCacheClient> clientSupplier) {
        this.config = config;
        this.metrics = metrics;
        this.clientSupplier = clientSupplier;
    }

    @PostConstruct
    void init() {
        if (!config.enabled()) {
            LOG.info("Cache Redis desabilitado (app.cache.enabled=false): adapter no-op");
        }
    }

    @Override
    public Optional<String> get(String key) {
        long started = System.nanoTime();
        try {
            RedisCacheClient client = availableClient();
            if (client == null) {
                metrics.increment("cache_misses_total");
                return Optional.empty();
            }
            String value = client.get(fullKey(key));
            onSuccess();
            if (value == null) {
                metrics.increment("cache_misses_total");
                return Optional.empty();
            }
            metrics.increment("cache_hits_total");
            metrics.increment("cache_db_queries_avoided_total");
            return Optional.of(value);
        } catch (RuntimeException ex) {
            onFailure("get", ex);
            metrics.increment("cache_misses_total");
            return Optional.empty();
        } finally {
            metrics.recordLatency(System.nanoTime() - started);
        }
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        if (value == null || ttl == null || ttl.isNegative() || ttl.isZero()) {
            return;
        }
        if (value.length() > config.redis().maxValueBytes()) {
            metrics.increment("cache_oversized_total");
            return;
        }
        try {
            RedisCacheClient client = availableClient();
            if (client == null) {
                return;
            }
            long ttlSeconds = Math.max(1L, jittered(ttl).toSeconds());
            client.set(fullKey(key), value, ttlSeconds);
            onSuccess();
        } catch (RuntimeException ex) {
            onFailure("set", ex);
        }
    }

    @Override
    public void evict(String... keys) {
        if (keys == null || keys.length == 0) {
            return;
        }
        try {
            RedisCacheClient client = availableClient();
            if (client == null) {
                return;
            }
            List<String> fullKeys = new ArrayList<>(keys.length);
            for (String key : keys) {
                fullKeys.add(fullKey(key));
            }
            client.del(fullKeys);
            metrics.increment("cache_evictions_total");
            onSuccess();
        } catch (RuntimeException ex) {
            onFailure("evict", ex);
        }
    }

    @Override
    public long increment(String key) {
        try {
            RedisCacheClient client = availableClient();
            if (client == null) {
                return 0L;
            }
            long value = client.incr(fullKey(key));
            onSuccess();
            return value;
        } catch (RuntimeException ex) {
            onFailure("incr", ex);
            return 0L;
        }
    }

    @Override
    public String getOrLoad(String key, Duration ttl, Supplier<String> loader) {
        Optional<String> hit = get(key);
        if (hit.isPresent()) {
            return hit.get();
        }
        Object lock = inFlight.computeIfAbsent(key, ignored -> new Object());
        synchronized (lock) {
            try {
                Optional<String> again = get(key);
                if (again.isPresent()) {
                    return again.get();
                }
                String loaded = loader.get();
                if (loaded != null) {
                    set(key, loaded, ttl);
                }
                return loaded;
            } finally {
                inFlight.remove(key, lock);
            }
        }
    }

    public boolean isEnabled() {
        return config.enabled();
    }

    public String prefix() {
        return config.enabled() ? config.redis().keyPrefix() : config.redis().keyPrefix();
    }

    private RedisCacheClient availableClient() {
        if (!config.enabled() || breakerOpen()) {
            return null;
        }
        RedisCacheClient client = clientSupplier.get();
        return client;
    }

    private boolean breakerOpen() {
        long until = breakerOpenUntilNanos.get();
        return until > 0 && System.nanoTime() < until;
    }

    private void onSuccess() {
        consecutiveFailures.set(0);
    }

    private void onFailure(String operation, RuntimeException ex) {
        metrics.increment("cache_errors_total." + operation);
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= config.redis().breakerFailureThreshold()) {
            breakerOpenUntilNanos.set(System.nanoTime() + config.redis().breakerOpenDuration().toNanos());
            consecutiveFailures.set(0);
        }
        warnThrottled(operation, ex);
    }

    private void warnThrottled(String operation, RuntimeException ex) {
        long now = System.nanoTime();
        long last = lastWarnNanos.get();
        if (last == 0 || now - last > WARN_THROTTLE_NANOS) {
            if (lastWarnNanos.compareAndSet(last, now)) {
                LOG.warnf(ex, "Cache Redis falhou em %s (fail-open): %s", operation, ex.getMessage());
            }
        }
    }

    private Duration jittered(Duration ttl) {
        int percent = config.redis().jitterPercent();
        if (percent <= 0 || ttl.isZero()) {
            return ttl;
        }
        long millis = ttl.toMillis();
        long delta = millis * percent / 100L;
        long jitter = ThreadLocalRandom.current().nextLong(-delta, delta + 1);
        return Duration.ofMillis(Math.max(1L, millis + jitter));
    }

    private String fullKey(String key) {
        String prefix = config.redis().keyPrefix();
        if (prefix == null || prefix.isEmpty() || key.startsWith(prefix)) {
            return key;
        }
        return prefix + key;
    }
}
