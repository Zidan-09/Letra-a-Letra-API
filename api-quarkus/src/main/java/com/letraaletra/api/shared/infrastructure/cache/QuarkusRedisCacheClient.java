package com.letraaletra.api.shared.infrastructure.cache;

import io.quarkus.redis.client.reactive.ReactiveRedisClient;
import io.vertx.mutiny.redis.client.Response;

import java.time.Duration;
import java.util.List;

/**
 * Cliente de producao sobre o {@link ReactiveRedisClient} do Quarkus.
 * Falhas de transporte/serializacao de resposta viram {@link CacheUnavailableException},
 * que o adapter traduz para miss/no-op (fail-open).
 */
class QuarkusRedisCacheClient implements RedisCacheClient {

    private final ReactiveRedisClient client;
    private final Duration commandTimeout;

    QuarkusRedisCacheClient(ReactiveRedisClient client, Duration commandTimeout) {
        this.client = client;
        this.commandTimeout = commandTimeout;
    }

    @Override
    public String get(String key) {
        Response response = await(client.get(key));
        if (response == null) {
            return null;
        }
        String value = response.toString();
        return value == null || value.isBlank() ? null : value;
    }

    @Override
    public void set(String key, String value, long ttlSeconds) {
        await(client.setex(key, Long.toString(ttlSeconds), value));
    }

    @Override
    public void del(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        await(client.del(keys));
    }

    @Override
    public long incr(String key) {
        Response response = await(client.incr(key));
        if (response == null) {
            throw new CacheUnavailableException("Redis INCR sem resposta para " + key);
        }
        Long value = response.toLong();
        if (value == null) {
            throw new CacheUnavailableException("Redis INCR sem valor numerico para " + key);
        }
        return value;
    }

    private Response await(io.smallrye.mutiny.Uni<Response> uni) {
        try {
            return uni.await().atMost(commandTimeout);
        } catch (RuntimeException ex) {
            throw new CacheUnavailableException("Falha ao comunicar com o Redis", ex);
        }
    }
}
