package com.letraaletra.api.shared.infrastructure.cache;

import java.util.UUID;

/**
 * Convencao de chaves do snapshot de principal (REDIS_CACHE_PLAN.md §5.5/§6.6).
 *
 * <p>Formato consagrado no plano: {@code security:principal:user:{id}} e
 * {@code security:principal:admin:{id}}. Sem versao de namespace de itens:
 * o snapshot de principal nao embute definicao de item.</p>
 */
public final class PrincipalCacheKeys {

    private PrincipalCacheKeys() {
    }

    public static String userKey(UUID userId) {
        return "security:principal:user:" + userId;
    }

    public static String adminKey(UUID adminId) {
        return "security:principal:admin:" + adminId;
    }
}
