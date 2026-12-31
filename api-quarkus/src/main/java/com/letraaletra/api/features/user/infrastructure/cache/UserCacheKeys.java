package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.items.infrastructure.cache.CachedItemRepository;
import com.letraaletra.api.shared.application.port.CachePort;

import java.util.Optional;
import java.util.UUID;

/**
 * Convencao de chaves por usuario (REDIS_CACHE_PLAN.md §5.5/§6.5).
 *
 * <p>Perfil e inventario incluem a versao do namespace de itens: um bump
 * de {@code items:version} (escrita de catalogo) invalida em cascata os
 * snapshots que embutem definicoes de item, sem varredura de chaves.</p>
 */
public final class UserCacheKeys {

    public static final String PROFILE = "profile";
    public static final String INVENTORY = "inventory";

    private UserCacheKeys() {
    }

    public static String itemsVersion(CachePort cache) {
        Optional<String> hit = cache.get(CachedItemRepository.VERSION_KEY);
        return hit.isPresent() ? hit.get() : "0";
    }

    public static String profileKey(UUID userId, String itemsVersion) {
        return "users:v" + itemsVersion + ":" + userId + ":profile";
    }

    public static String inventoryKey(UUID userId, String itemsVersion) {
        return "users:v" + itemsVersion + ":" + userId + ":inventory";
    }

    /** Eviccao after-commit aplicavel a qualquer escrita do proprio usuario. */
    public static void evictUser(CachePort cache, UUID userId) {
        if (userId == null) {
            return;
        }
        String version = itemsVersion(cache);
        cache.evict(profileKey(userId, version), inventoryKey(userId, version));
    }

    public static void evictProfile(CachePort cache, UUID userId) {
        if (userId == null) {
            return;
        }
        cache.evict(profileKey(userId, itemsVersion(cache)));
    }

    public static void evictInventoryAndProfile(CachePort cache, UUID userId) {
        evictUser(cache, userId);
    }
}
