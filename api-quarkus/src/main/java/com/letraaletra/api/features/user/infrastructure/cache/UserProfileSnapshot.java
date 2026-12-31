package com.letraaletra.api.features.user.infrastructure.cache;

import com.letraaletra.api.features.inventory.infrastructure.cache.UserItemSnapshot;
import com.letraaletra.api.features.user.application.output.EquippedItem;
import com.letraaletra.api.features.user.application.output.GetMyProfileOutput;
import com.letraaletra.api.features.user.domain.AccountType;
import com.letraaletra.api.features.user.domain.User;
import com.letraaletra.api.features.user.domain.ban.BanInfo;
import com.letraaletra.api.features.user.domain.ban.BanType;
import com.letraaletra.api.features.user.domain.effect.ActiveEffects;
import com.letraaletra.api.features.user.domain.effect.TimeBasedEffect;
import com.letraaletra.api.features.user.domain.effect.UsageBasedEffect;
import com.letraaletra.api.features.user.domain.effect.UserEffect;
import com.letraaletra.api.features.user.domain.effect.effects.CoinBonusEffect;
import com.letraaletra.api.features.user.domain.effect.effects.ExperienceBonusEffect;
import com.letraaletra.api.features.user.domain.effect.effects.RankProtectionEffect;
import com.letraaletra.api.features.user.domain.effect.effects.RankingPointsBonusEffect;
import com.letraaletra.api.features.user.domain.stats.UserStats;
import com.letraaletra.api.features.user.domain.wallet.Balance;
import com.letraaletra.api.features.user.domain.wallet.Wallet;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Snapshot serializavel do perfil proprio (REDIS_CACHE_PLAN.md §6.4-B/Fase 4).
 *
 * <p>Contem somente os campos expostos por {@code GET /user/me} (username,
 * email, ban, stats, wallet, efeitos ativos e equipados). Nunca inclui
 * {@code passwordHash}, {@code googleId} nem {@code tokenVersion}: a
 * reconstrucao passa {@code null} para os tres, entao um hit jamais pode
 * sustentar autenticacao (isso e a Fase 3, com gate proprio).</p>
 */
public record UserProfileSnapshot(
        UUID userId,
        String username,
        String email,
        String accountType,
        LocalDateTime createdAt,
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
        List<EffectSnapshot> activeEffects,
        List<UserItemSnapshot> equipped
) {

    public record EffectSnapshot(
            String type,
            Integer bonusPercentage,
            Instant expiresAt,
            Integer remainingUses
    ) {
        public static EffectSnapshot fromDomain(UserEffect effect) {
            if (effect instanceof CoinBonusEffect coin) {
                return new EffectSnapshot("COIN_BONUS", coin.getBonusPercentage(), coin.getExpiresAt(), null);
            }
            if (effect instanceof ExperienceBonusEffect experience) {
                return new EffectSnapshot("EXPERIENCE_BONUS", experience.getBonusPercentage(), experience.getExpiresAt(), null);
            }
            if (effect instanceof RankingPointsBonusEffect ranking) {
                return new EffectSnapshot("RANKING_POINTS_BONUS", ranking.getBonusPercentage(), ranking.getExpiresAt(), null);
            }
            if (effect instanceof RankProtectionEffect protection) {
                return new EffectSnapshot("RANK_PROTECTION", null, null, protection.getRemainingUses());
            }
            if (effect instanceof TimeBasedEffect timeBased) {
                return new EffectSnapshot("TIME_BASED", null, timeBased.getExpiresAt(), null);
            }
            if (effect instanceof UsageBasedEffect usageBased) {
                return new EffectSnapshot("USAGE_BASED", null, null, usageBased.getRemainingUses());
            }
            return new EffectSnapshot("UNKNOWN", null, null, null);
        }

        public UserEffect toDomain() {
            return switch (type == null ? "UNKNOWN" : type) {
                case "COIN_BONUS" -> new CoinBonusEffect(bonusPercentage, expiresAt);
                case "EXPERIENCE_BONUS" -> new ExperienceBonusEffect(bonusPercentage, expiresAt);
                case "RANKING_POINTS_BONUS" -> new RankingPointsBonusEffect(bonusPercentage, expiresAt);
                case "RANK_PROTECTION" -> RankProtectionEffect.restore(remainingUses);
                default -> null;
            };
        }
    }

    public static UserProfileSnapshot fromOutput(GetMyProfileOutput output) {
        User user = output.user();
        Balance balance = user.getWallet().getBalance();
        BanInfo ban = user.getBanInfo();

        List<EffectSnapshot> effects = new ArrayList<>();
        if (user.getActiveEffects() != null) {
            for (UserEffect effect : user.getActiveEffects().getEffects()) {
                effects.add(EffectSnapshot.fromDomain(effect));
            }
        }

        List<UserItemSnapshot> equipped = output.equipped() == null
                ? List.of()
                : output.equipped().stream().map(UserItemSnapshot::fromEquipped).toList();

        UserStats stats = user.getStats();
        return new UserProfileSnapshot(
                user.getUserId(),
                user.getUsername(),
                user.getEmail(),
                output.accountType() != null ? output.accountType().name() : user.getAccountType().name(),
                user.getCreatedAt(),
                ban == null ? null : ban.type(),
                ban == null ? null : ban.reason(),
                ban == null ? null : ban.expiresAt(),
                stats == null ? 0 : stats.getTotalMatches(),
                stats == null ? 0 : stats.getTotalWins(),
                stats == null ? 0 : stats.getWinStreak(),
                stats == null ? 1 : stats.getLevel(),
                stats == null ? 0 : stats.getExperience(),
                stats == null ? 0 : stats.getRankingPoints(),
                balance.coins(),
                balance.gems(),
                effects,
                equipped);
    }

    public GetMyProfileOutput toOutput() {
        List<UserEffect> effects = new ArrayList<>();
        if (activeEffects != null) {
            for (EffectSnapshot snapshot : activeEffects) {
                UserEffect effect = snapshot.toDomain();
                if (effect != null) {
                    effects.add(effect);
                }
            }
        }

        AccountType resolvedAccountType = accountType != null
                ? AccountType.valueOf(accountType)
                : AccountType.of(email, null, null);

        User user = User.restore(
                userId,
                username,
                email,
                null,
                null,
                null,
                null,
                BanInfo.restore(banType, banReason, banExpiresAt),
                UserStats.restore(totalMatches, totalWins, winStreak, level, experience, rankingPoints),
                Wallet.restore(softCoins, hardGems),
                ActiveEffects.restore(effects),
                createdAt);

        List<EquippedItem> equippedItems = equipped == null
                ? List.of()
                : equipped.stream().map(UserItemSnapshot::toEquipped).toList();

        return new GetMyProfileOutput(user, equippedItems, resolvedAccountType);
    }
}
