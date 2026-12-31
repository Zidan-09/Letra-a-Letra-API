package com.letraaletra.api.shared.application.port;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Porta de cache (Redis) do nucleo, conforme docs/REDIS_CACHE_PLAN.md §7.2.
 *
 * <p>Contrato deliberadamente minimo: strings (JSON ja serializado pelo
 * decorador da feature), sempre com TTL, sem tipos de dominio. O Postgres
 * continua sendo a unica fonte da verdade — implementacoes devem ser
 * fail-open: qualquer falha de cache resulta em miss/no-op, nunca em
 * excecao para o chamador.</p>
 */
public interface CachePort {

    Optional<String> get(String key);

    void set(String key, String value, Duration ttl);

    void evict(String... keys);

    /** Bump atomico de versao (ex.: namespace de versao do catalogo de itens). */
    long increment(String key);

    /**
     * Leitura cache-aside com single-flight quando a implementacao suporta.
     * O loader retorna o valor ja serializado (ou {@code null} para nao
     * cachear); excecoes do loader propagam, pois representam a leitura
     * autoritativa (banco).
     */
    default String getOrLoad(String key, Duration ttl, Supplier<String> loader) {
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
}
