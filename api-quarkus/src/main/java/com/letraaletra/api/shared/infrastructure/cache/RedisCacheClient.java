package com.letraaletra.api.shared.infrastructure.cache;

/**
 * Abstrai o cliente Redis do adapter para permitir testes unitarios sem
 * servidor real. A implementacao de producao usa o ReactiveRedisClient do
 * Quarkus; nenhuma excecao de transporte deve escapar da implementacao.
 */
public interface RedisCacheClient {

    String get(String key);

    void set(String key, String value, long ttlSeconds);

    void del(java.util.List<String> keys);

    long incr(String key);
}
