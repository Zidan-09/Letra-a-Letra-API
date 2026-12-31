package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.shared.application.port.CachePort;

import java.util.Optional;
import java.util.UUID;

/**
 * Convencao de chaves sociais/extrato/tickets (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Listas paginadas nao sao enumeraveis na eviccao (paginas infinitas),
 * entao cada dono tem uma chave de versao propria ({@code INCR} na
 * escrita): {@code users:{id}:friends:version},
 * {@code users:{id}:transactions:version} e
 * {@code users:{id}:tickets:version}. Toda chave de leitura embute a
 * versao corrente — a escrita torna obsoletas todas as paginas de uma
 * vez, sem varredura. TTL continua como rede de seguranca.</p>
 */
public final class SocialCacheKeys {

    private SocialCacheKeys() {
    }

    public static String friendsVersionKey(UUID userId) {
        return "users:" + userId + ":friends:version";
    }

    public static String transactionsVersionKey(UUID userId) {
        return "users:" + userId + ":transactions:version";
    }

    public static String ticketsVersionKey(UUID userId) {
        return "users:" + userId + ":tickets:version";
    }

    public static String version(CachePort cache, String versionKey) {
        Optional<String> hit = cache.get(versionKey);
        return hit.isPresent() ? hit.get() : "0";
    }

    public static String friendsKey(UUID viewerId, String version, int page, int size, String sortKey) {
        return "users:v" + version + ":" + viewerId + ":friends:page:" + page + ":" + size + ":" + sortKey;
    }

    public static String pendingKey(UUID viewerId, String version) {
        return "users:v" + version + ":" + viewerId + ":friends:pending";
    }

    public static String sentKey(UUID viewerId, String version) {
        return "users:v" + version + ":" + viewerId + ":friends:sent";
    }

    public static String transactionsKey(UUID ownerId, String version, int page, int size, String sortKey) {
        return "users:v" + version + ":" + ownerId + ":transactions:page:" + page + ":" + size + ":" + sortKey;
    }

    public static String ticketsKey(UUID ownerId, String version, int page, int size, String sortKey) {
        return "users:v" + version + ":" + ownerId + ":tickets:page:" + page + ":" + size + ":" + sortKey;
    }
}
