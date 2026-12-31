package com.letraaletra.api.features.friend.infrastructure.cache;

import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.BanInfo;
import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.features.user.domain.effect.ActiveEffects;
import com.letraaletra.api.features.user.domain.stats.UserStats;
import com.letraaletra.api.features.user.domain.wallet.Wallet;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Snapshot serializavel de um {@code User} listado nas telas sociais
 * (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>Mapeia fielmente o que {@code FriendProfileMapper} le:
 * id/username/currentGameId (via {@code inGame})/stats/ban. Nunca inclui
 * {@code passwordHash}, {@code googleId} nem {@code tokenVersion}:
 * reconstrucao passa {@code null} para os tres.</p>
 *
 * <p>O ban e achatado em primitivos ({@code banType}/{@code banReason}/
 * {@code banExpiresAt}) como no {@code UserProfileSnapshot}: embutir o
 * {@code BanInfo} de dominio quebrava a serializacao Jackson na imagem
 * nativa (sem reflection registrada, "No serializer found for class
 * ...BanInfo" -> 500 em GET /friend).</p>
 */
public record FriendUserSnapshot(
        UUID userId,
        String username,
        UUID currentGameId,
        int totalMatches,
        int totalWins,
        int winStreak,
        int level,
        int experience,
        int rankingPoints,
        BanType banType,
        String banReason,
        LocalDateTime banExpiresAt
) {

    public BanInfo banInfo() {
        return banType == null && banReason == null && banExpiresAt == null
                ? BanInfo.create()
                : BanInfo.restore(banType, banReason, banExpiresAt);
    }

    public UserStats stats() {
        return UserStats.restore(totalMatches, totalWins, winStreak, level, experience, rankingPoints);
    }

    public static FriendUserSnapshot fromDomain(User user) {
        UserStats stats = user.getStats();
        BanInfo ban = user.getBanInfo();
        return new FriendUserSnapshot(
                user.getUserId(),
                user.getUsername(),
                user.getCurrentGameId(),
                stats == null ? 0 : stats.getTotalMatches(),
                stats == null ? 0 : stats.getTotalWins(),
                stats == null ? 0 : stats.getWinStreak(),
                stats == null ? 1 : stats.getLevel(),
                stats == null ? 0 : stats.getExperience(),
                stats == null ? 0 : stats.getRankingPoints(),
                ban == null ? null : ban.type(),
                ban == null ? null : ban.reason(),
                ban == null ? null : ban.expiresAt());
    }

    public User toDomain() {
        return User.restore(
                userId,
                username,
                null,
                null,
                null,
                null,
                currentGameId,
                banInfo(),
                stats(),
                Wallet.create(),
                ActiveEffects.create(),
                LocalDateTime.now());
    }
}
