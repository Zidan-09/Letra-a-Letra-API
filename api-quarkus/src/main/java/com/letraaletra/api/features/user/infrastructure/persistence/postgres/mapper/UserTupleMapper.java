package com.letraaletra.api.features.user.infrastructure.persistence.postgres.mapper;

import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.features.user.infrastructure.persistence.postgres.projection.UserProjection;
import jakarta.persistence.Tuple;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Converte {@link Tuple} da JPQL FIND_DETAILS (opcao B) para
 * {@link UserProjection}, preservando {@code UserJpaMapper.toDomain}.
 * Novo no pilot porque o Spring Data gerava a projecao de interface.
 */
public final class UserTupleMapper {

    private UserTupleMapper() {
    }

    public static UserProjection toProjection(Tuple t) {
        return new UserProjectionRecord(
                t.get("userId", UUID.class),
                t.get("username", String.class),
                t.get("email", String.class),
                t.get("passwordHash", String.class),
                t.get("googleId", String.class),
                t.get("tokenVersion", UUID.class),
                t.get("currentGameId", UUID.class),
                t.get("banType", BanType.class),
                t.get("banReason", String.class),
                t.get("banExpiresAt", LocalDateTime.class),
                orZero(t.get("totalMatches", Integer.class)),
                orZero(t.get("totalWins", Integer.class)),
                orZero(t.get("winStreak", Integer.class)),
                orZero(t.get("level", Integer.class)),
                orZero(t.get("experience", Integer.class)),
                orZero(t.get("rankingPoints", Integer.class)),
                orZeroLong(t.get("softCoins", Long.class)),
                orZeroLong(t.get("hardGems", Long.class)),
                t.get("createdAt", LocalDateTime.class)
        );
    }

    private static int orZero(Integer v) {
        return v == null ? 0 : v;
    }

    private static long orZeroLong(Long v) {
        return v == null ? 0L : v;
    }

    private record UserProjectionRecord(
            UUID userId,
            String username,
            String email,
            String passwordHash,
            String googleId,
            UUID tokenVersion,
            UUID currentGameId,
            BanType banType,
            String banReason,
            LocalDateTime banExpiresAt,
            int totalMatches,
            int totalWins,
            int winStreak,
            int level,
            int experience,
            int rankingPoints,
            long softCoins,
            long hardGems,
            LocalDateTime createdAt
    ) implements UserProjection {
        @Override public UUID getUserId() { return userId; }
        @Override public String getUsername() { return username; }
        @Override public String getEmail() { return email; }
        @Override public String getPasswordHash() { return passwordHash; }
        @Override public String getGoogleId() { return googleId; }
        @Override public UUID getTokenVersion() { return tokenVersion; }
        @Override public UUID getCurrentGameId() { return currentGameId; }
        @Override public BanType getBanType() { return banType; }
        @Override public String getBanReason() { return banReason; }
        @Override public LocalDateTime getBanExpiresAt() { return banExpiresAt; }
        @Override public int getTotalMatches() { return totalMatches; }
        @Override public int getTotalWins() { return totalWins; }
        @Override public int getWinStreak() { return winStreak; }
        @Override public int getLevel() { return level; }
        @Override public int getExperience() { return experience; }
        @Override public int getRankingPoints() { return rankingPoints; }
        @Override public long getSoftCoins() { return softCoins; }
        @Override public long getHardGems() { return hardGems; }
        @Override public LocalDateTime getCreatedAt() { return createdAt; }
    }
}
