package com.letraaletra.api.shared.infrastructure.cache;

import jakarta.enterprise.context.ApplicationScoped;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import java.util.Map;

/**
 * Contadores em memoria do adapter de cache (§10.1 do
 * REDIS_CACHE_PLAN.md). Decisao D3 pendente na Fase 0: exposicao externa
 * (SmallRye Metrics vs MXBeans) fica para uma fase posterior — por ora os
 * contadores sao apenas observaveis programaticamente e nao alteram
 * comportamento nenhum.
 */
@ApplicationScoped
public class CacheMetrics {

    private final ConcurrentHashMap<String, LongAdder> counters = new ConcurrentHashMap<>();
    private final AtomicLong lastLatencyNanos = new AtomicLong();

    public void increment(String name) {
        counters.computeIfAbsent(name, ignored -> new LongAdder()).increment();
    }

    public long value(String name) {
        LongAdder counter = counters.get(name);
        return counter == null ? 0L : counter.sum();
    }

    public void recordLatency(long nanos) {
        lastLatencyNanos.set(nanos);
    }

    public long lastLatencyNanos() {
        return lastLatencyNanos.get();
    }

    public Map<String, Long> snapshot() {
        Map<String, Long> copy = new ConcurrentHashMap<>();
        counters.forEach((name, counter) -> copy.put(name, counter.sum()));
        return Map.copyOf(copy);
    }

    public void reset() {
        counters.clear();
        lastLatencyNanos.set(0);
    }
}
