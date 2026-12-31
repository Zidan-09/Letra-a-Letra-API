package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.shared.application.port.CachePort;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** CachePort fake em memoria para testes dos decoradores. */
public class InMemoryCachePort implements CachePort {

    private final ConcurrentHashMap<String, String> values = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> counters = new ConcurrentHashMap<>();

    @Override
    public Optional<String> get(String key) {
        return Optional.ofNullable(values.get(key));
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        values.put(key, value);
    }

    @Override
    public void evict(String... keys) {
        if (keys == null) {
            return;
        }
        for (String key : keys) {
            values.remove(key);
        }
    }

    @Override
    public long increment(String key) {
        long value = counters.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
        values.put(key, Long.toString(value));
        return value;
    }

    @Override
    public String getOrLoad(String key, Duration ttl, Supplier<String> loader) {
        Optional<String> hit = get(key);
        if (hit.isPresent()) {
            return hit.get();
        }
        String loaded = loader.get();
        if (loaded != null) {
            set(key, loaded, ttl);
        }
        return loaded;
    }

    public boolean contains(String key) {
        return values.containsKey(key);
    }
}
