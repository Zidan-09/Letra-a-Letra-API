package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.shared.domain.AuthenticatedUser;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Snapshot minimo de seguranca do principal de usuario
 * (REDIS_CACHE_PLAN.md §6.6/Fase 3).
 *
 * <p>Replica apenas {@code tokenVersion} (do banco no load) e o ban
 * (tipo + expiracao). Nunca inclui {@code passwordHash} nem {@code googleId}.
 * A comparacao token×snapshot e a regra de expiracao de ban acontecem em
 * todo hit (§6.6.1/§6.6.4): ban expirado nao fica congelado ate o TTL.</p>
 */
public record UserPrincipalSnapshot(
        UUID userId,
        String username,
        UUID tokenVersion,
        BanType banType,
        LocalDateTime banExpiresAt
) {

    public boolean isBannedAt(LocalDateTime now) {
        return banType != null && (banExpiresAt == null || banExpiresAt.isAfter(now));
    }

    public AuthenticatedUser toPrincipal() {
        return new AuthenticatedUser(userId, username, false, false);
    }
}
