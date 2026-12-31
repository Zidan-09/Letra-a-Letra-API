package com.letraaletra.api.shared.infrastructure.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("RedisCacheAdapter Unit Tests")
class RedisCacheAdapterTest {

    private CacheMetrics metrics;
    private FakeRedisCacheClient fake;
    private RedisCacheAdapter adapter;

    @BeforeEach
    void setUp() {
        metrics = new CacheMetrics();
        fake = new FakeRedisCacheClient();
        adapter = new RedisCacheAdapter(testConfig(true), metrics, () -> fake);
    }

    @Test
    @DisplayName("get em hit deve prefixar a chave e contar hit")
    void getHitShouldPrefixKeyAndCountHit() {
        fake.values.put("lal:test:key", "valor");

        Optional<String> result = adapter.get("key");

        assertTrue(result.isPresent());
        assertEquals("valor", result.get());
        assertEquals(1, metrics.value("cache_hits_total"));
        assertEquals(1, metrics.value("cache_db_queries_avoided_total"));
    }

    @Test
    @DisplayName("get em miss deve retornar vazio e contar miss")
    void getMissShouldReturnEmptyAndCountMiss() {
        Optional<String> result = adapter.get("ausente");

        assertTrue(result.isEmpty());
        assertEquals(1, metrics.value("cache_misses_total"));
    }

    @Test
    @DisplayName("falha no get deve ser fail-open (miss) sem lancar")
    void getFailureShouldFailOpenAsMiss() {
        fake.failGet = true;

        Optional<String> result = adapter.get("key");

        assertTrue(result.isEmpty());
        assertEquals(1, metrics.value("cache_errors_total.get"));
    }

    @Test
    @DisplayName("set deve aplicar jitter dentro da faixa configurada")
    void setShouldApplyJitterWithinRange() {
        adapter.set("key", "valor", Duration.ofSeconds(100));

        assertEquals(1, fake.setCalls.get());
        assertEquals("lal:test:key", fake.lastSetKey);
        long ttl = fake.lastSetTtlSeconds;
        assertTrue(ttl >= 80 && ttl <= 120, "ttl fora da faixa com jitter: " + ttl);
    }

    @Test
    @DisplayName("falha no set deve ser fail-open (sem lancar)")
    void setFailureShouldFailOpen() {
        fake.failSet = true;

        adapter.set("key", "valor", Duration.ofSeconds(60));

        assertEquals(1, metrics.value("cache_errors_total.set"));
    }

    @Test
    @DisplayName("evict deve remover com prefixo e contar eviccao")
    void evictShouldDeletePrefixedKeys() {
        fake.values.put("lal:test:a", "1");
        fake.values.put("lal:test:b", "2");

        adapter.evict("a", "b");

        assertFalse(fake.values.containsKey("lal:test:a"));
        assertFalse(fake.values.containsKey("lal:test:b"));
        assertEquals(1, metrics.value("cache_evictions_total"));
    }

    @Test
    @DisplayName("increment deve delegar ao INCR com prefixo")
    void incrementShouldDelegateWithPrefix() {
        long value = adapter.increment("items:version");

        assertEquals(1, value);
        assertEquals("lal:test:items:version", fake.lastIncrKey);
    }

    @Test
    @DisplayName("breaker abre apos N falhas e barra chamadas seguintes")
    void breakerShouldOpenAfterThresholdFailures() {
        fake.failGet = true;

        for (int i = 0; i < 5; i++) {
            adapter.get("key");
        }
        int callsAfterOpen = fake.getCalls.get();

        adapter.get("key");

        assertEquals(callsAfterOpen, fake.getCalls.get(),
                "com o breaker aberto a chamada nao deve alcancar o Redis");
        assertTrue(metrics.value("cache_errors_total.get") >= 5);
    }

    @Test
    @DisplayName("getOrLoad em miss chama loader uma vez e grava")
    void getOrLoadMissShouldLoadOnceAndStore() {
        AtomicInteger loads = new AtomicInteger();

        String value = adapter.getOrLoad("k", Duration.ofSeconds(30), () -> {
            loads.incrementAndGet();
            return "carregado";
        });

        assertEquals("carregado", value);
        assertEquals(1, loads.get());
        assertEquals("carregado", fake.values.get("lal:test:k"));
    }

    @Test
    @DisplayName("getOrLoad em hit nao chama o loader")
    void getOrLoadHitShouldSkipLoader() {
        fake.values.put("lal:test:k", "quente");

        String value = adapter.getOrLoad("k", Duration.ofSeconds(30),
                () -> {
                    throw new IllegalStateException("loader nao deveria rodar");
                });

        assertEquals("quente", value);
    }

    @Test
    @DisplayName("adapter desabilitado nao toca o Redis")
    void disabledAdapterShouldBeNoOp() {
        FakeRedisCacheClient off = new FakeRedisCacheClient();
        RedisCacheAdapter disabled = new RedisCacheAdapter(testConfig(false), new CacheMetrics(), () -> off);

        assertTrue(disabled.get("k").isEmpty());
        disabled.set("k", "v", Duration.ofSeconds(10));
        disabled.evict("k");
        assertEquals(0, disabled.increment("items:version"));

        assertEquals(0, off.getCalls.get());
        assertEquals(0, off.setCalls.get());
        assertEquals(0, off.delCalls.get());
    }

    private RedisCacheConfig testConfig(boolean enabled) {
        return new RedisCacheConfig() {
            @Override
            public boolean enabled() {
                return enabled;
            }

            @Override
            public RedisSection redis() {
                return new RedisSection() {
                    @Override
                    public String host() {
                        return "redis";
                    }

                    @Override
                    public int port() {
                        return 6379;
                    }

                    @Override
                    public String password() {
                        return "";
                    }

                    @Override
                    public String keyPrefix() {
                        return "lal:test:";
                    }

                    @Override
                    public long connectTimeoutMs() {
                        return 200;
                    }

                    @Override
                    public long commandTimeoutMs() {
                        return 250;
                    }

                    @Override
                    public int breakerFailureThreshold() {
                        return 5;
                    }

                    @Override
                    public Duration breakerOpenDuration() {
                        return Duration.ofSeconds(30);
                    }

                    @Override
                    public int jitterPercent() {
                        return 20;
                    }

                    @Override
                    public int maxValueBytes() {
                        return 262144;
                    }
                };
            }
        };
    }

    private static final class FakeRedisCacheClient implements RedisCacheClient {
        private final java.util.Map<String, String> values = new java.util.concurrent.ConcurrentHashMap<>();
        private final AtomicInteger getCalls = new AtomicInteger();
        private final AtomicInteger setCalls = new AtomicInteger();
        private final AtomicInteger delCalls = new AtomicInteger();
        private volatile boolean failGet;
        private volatile boolean failSet;
        private volatile String lastSetKey;
        private volatile long lastSetTtlSeconds = -1;
        private volatile String lastIncrKey;

        @Override
        public String get(String key) {
            getCalls.incrementAndGet();
            if (failGet) {
                throw new IllegalStateException("redis fora");
            }
            return values.get(key);
        }

        @Override
        public void set(String key, String value, long ttlSeconds) {
            setCalls.incrementAndGet();
            if (failSet) {
                throw new IllegalStateException("redis fora");
            }
            lastSetKey = key;
            lastSetTtlSeconds = ttlSeconds;
            values.put(key, value);
        }

        @Override
        public void del(List<String> keys) {
            delCalls.incrementAndGet();
            keys.forEach(values::remove);
        }

        @Override
        public long incr(String key) {
            lastIncrKey = key;
            values.merge(key, "1", (a, b) -> Long.toString(Long.parseLong(a) + 1));
            return Long.parseLong(values.get(key));
        }
    }
}
